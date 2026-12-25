
------------------------------------------------------------------------------------------
-- world.luau: physics, joints, humanoids, tools, seats, terrain, pathfinding, teams.
-- Same chunk as shim.luau; the function keeps its locals out of the way.
------------------------------------------------------------------------------------------
local function flat(c)
	local r = c[4]
	return c[1], c[2], c[3], r[1], r[2], r[3], r[4], r[5], r[6], r[7], r[8], r[9]
end
local flushJoints = function() end
local toolOf -- (character) the Tool it holds

;(function()
	local IDENTITY = cf(0, 0, 0)
	local ZERO = v3(0, 0, 0)

	-- What parts are made of ----------------------------------------------------------------
	local materialNumbers = {}
	hooks.material = function(st)
		local custom = st.props.CustomPhysicalProperties
		if custom then
			return custom.Density, custom.Friction, custom.Elasticity, custom.FrictionWeight, custom.ElasticityWeight
		end
		local m = st.props.Material
		local known = materialNumbers[m or 0]
		if not known then
			known = PhysicalProperties.new(m or Enum.Material.Plastic)
			materialNumbers[m or 0] = known
		end
		return known.Density, known.Friction, known.Elasticity, known.FrictionWeight, known.ElasticityWeight
	end

	local groups, groupNames = { Default = 0 }, { [0] = "Default" }
	local apart = {} -- "a,b" -> true when two groups pass through each other
	hooks.group = function(name)
		return groups[name or "Default"] or 0
	end
	local function groupKey(a, b)
		return math.min(a, b) .. "," .. math.max(a, b)
	end
	local function groupNamed(name)
		local g = groups[name]
		if not g then
			error("Collision group \"" .. tostring(name) .. "\" isn't registered. Call PhysicsService:RegisterCollisionGroup first.", 3)
		end
		return g
	end
	defineClass("PhysicsService", "Instance", {
		creatable = false,
		methods = {
			RegisterCollisionGroup = function(self, name)
				if groups[name] then
					error("Could not register collision group, one with that name already exists.", 2)
				end
				local n = #groupNames + 1
				if n > 31 then
					error("Cannot register more than 32 collision groups.", 2)
				end
				groups[name], groupNames[n] = n, name
			end,
			UnregisterCollisionGroup = function(self, name)
				local g = groups[name]
				if g and g > 0 then
					groups[name] = nil
				end
			end,
			IsCollisionGroupRegistered = function(self, name)
				return groups[name] ~= nil
			end,
			CollisionGroupSetCollidable = function(self, a, b, on)
				local x, y = groupNamed(a), groupNamed(b)
				apart[groupKey(x, y)] = not on or nil
				CHAR("groups", x, y, on and 1 or 0)
			end,
			CollisionGroupsAreCollidable = function(self, a, b)
				return not apart[groupKey(groupNamed(a), groupNamed(b))]
			end,
			GetRegisteredCollisionGroups = function()
				local out = {}
				for name in groups do
					table.insert(out, { name = name, mask = -1 })
				end
				return out
			end,
			GetMaxCollisionGroups = function()
				return 32
			end,
			CreateCollisionGroup = function(self, name)
				self:RegisterCollisionGroup(name)
				return groups[name]
			end,
			SetPartCollisionGroup = function(self, part, name)
				part.CollisionGroup = name
			end,
		},
	})

	-- Parts ---------------------------------------------------------------------------------
	local function ready(st)
		if not IS3D then
			return false
		end
		flushJoints()
		return st.partId and (st.rendered or (st.charRole and st.charAlive))
	end
	local function vecProp(readCmd, writeCmd, first)
		return {
			kind = "Vector3",
			noRender = true,
			default = function()
				return ZERO
			end,
			get = function(inst, st)
				if ready(st) then
					local v = CHAR(readCmd, st.partId)
					return v3(v[first], v[first + 1], v[first + 2])
				end
				return st.props[writeCmd] or ZERO
			end,
			set = function(inst, st, v)
				st.props[writeCmd] = v
				if ready(st) then
					CHAR(writeCmd, st.partId, v[1], v[2], v[3])
				end
			end,
		}
	end
	-- a speed set before the part is in the workspace applies when it gets there
	table.insert(hooks.tree, function(inst)
		local st = state[inst]
		if st.partId and st.rendered and not st.speedSent then
			st.speedSent = true
			for _, cmd in { "setvel", "setang" } do
				local v = st.props[cmd]
				if v then
					CHAR(cmd, st.partId, v[1], v[2], v[3])
				end
			end
		end
	end)

	local function ownMass(st)
		local s = st.props.Size
		local volume = s[1] * s[2] * s[3]
		local shape = st.cls.fixedShape or (st.props.Shape and st.props.Shape.Value) or 1
		if shape == 0 then
			volume = math.pi / 6 * math.min(s[1], s[2], s[3]) ^ 3
		elseif shape == 2 then
			volume = math.pi / 4 * math.min(s[2], s[3]) ^ 2 * s[1]
		elseif shape == 3 then
			volume /= 2
		elseif shape == 4 then
			volume /= 3
		end
		return volume * (hooks.material(st))
	end
	local function assembly(inst)
		local st = state[inst]
		if ready(st) then
			local m = CHAR("mass", st.partId)
			if m[2] and m[2] ~= 0 then
				return m[1], partById[m[2]]
			end
		end
		return ownMass(st), inst
	end

	local function partsFrom(ids, params, self)
		local out = {}
		for _, id in ids do
			local p = partById[id]
			if p and p ~= self and state[p].props.CanQuery ~= false and not filtered(p, params) and not (params and params.RespectCanCollide and not state[p].props.CanCollide) then
				table.insert(out, p)
				if params and (params.MaxParts or 0) > 0 and #out >= params.MaxParts then
					break
				end
			end
		end
		return out
	end

	defineClass("BasePart", "PVInstance", {
		props = {
			AssemblyLinearVelocity = vecProp("vel", "setvel", 1),
			AssemblyAngularVelocity = vecProp("vel", "setang", 4),
			Velocity = vecProp("vel", "setvel", 1),
			RotVelocity = vecProp("vel", "setang", 4),
			Mass = { readonly = true, get = function(inst, st)
				return ownMass(st)
			end },
			AssemblyMass = { readonly = true, get = function(inst)
				return (assembly(inst))
			end },
			AssemblyRootPart = { readonly = true, get = function(inst, st)
				if st.charRole then
					return charState and charState.root
				end
				local _, root = assembly(inst)
				return root
			end },
			AssemblyCenterOfMass = { readonly = true, get = function(inst)
				local sum, total = ZERO, 0
				for _, p in inst:GetConnectedParts() do
					local m = ownMass(state[p])
					sum, total = sum + p.Position * m, total + m
				end
				return sum / total
			end },
			CenterOfMass = { readonly = true, get = function()
				return ZERO
			end },
			CurrentPhysicalProperties = { readonly = true, get = function(inst, st)
				return PhysicalProperties.new(hooks.material(st))
			end },
			CustomPhysicalProperties = { kind = "any" },
			CollisionGroup = { kind = "string", default = function()
				return "Default"
			end },
			Massless = { kind = "boolean", default = function()
				return false
			end },
			CanQuery = { kind = "boolean", default = function()
				return true
			end, noRender = true },
			PivotOffset = { kind = "CFrame", default = function()
				return IDENTITY
			end, noRender = true },
			ExtentsCFrame = { readonly = true, get = function(inst)
				return inst.CFrame
			end },
			ExtentsSize = { readonly = true, get = function(inst)
				return inst.Size
			end },
		},
		methods = {
			ApplyImpulse = function(self, v)
				if ready(state[self]) then
					CHAR("impulse", state[self].partId, v[1], v[2], v[3])
				end
			end,
			ApplyImpulseAtPosition = function(self, v, at)
				if ready(state[self]) then
					CHAR("impulse", state[self].partId, v[1], v[2], v[3], at[1], at[2], at[3])
				end
			end,
			ApplyAngularImpulse = function(self, v)
				if ready(state[self]) then
					CHAR("angimpulse", state[self].partId, v[1], v[2], v[3])
				end
			end,
			GetVelocityAtPosition = function(self, at)
				return self.AssemblyLinearVelocity + self.AssemblyAngularVelocity:Cross(at - self.AssemblyCenterOfMass)
			end,
			GetMass = function(self)
				return self.Mass
			end,
			GetTouchingParts = function(self)
				local st = state[self]
				return ready(st) and partsFrom(CHAR("inpart", st.partId), nil, self) or {}
			end,
			GetPivot = function(self)
				return self.CFrame * self.PivotOffset
			end,
			PivotTo = function(self, c)
				if typeof(c) ~= "CFrame" then error("PivotTo needs a CFrame, not " .. typeof(c), 2) end
				self.CFrame = c * self.PivotOffset:Inverse()
			end,
			SetNetworkOwner = function() end,
			SetNetworkOwnershipAuto = function() end,
			GetNetworkOwner = function()
				return nil
			end,
			CanSetNetworkOwnership = function(self)
				if self.Anchored then
					return false, "Network Ownership API cannot be called on Anchored parts or parts welded to Anchored parts."
				end
				return true
			end,
			GetClosestPointOnSurface = function(self, at)
				local l, h = self.CFrame:PointToObjectSpace(at), self.Size / 2
				return self.CFrame * v3(math.clamp(l[1], -h[1], h[1]), math.clamp(l[2], -h[2], h[2]), math.clamp(l[3], -h[3], h[3]))
			end,
			Resize = function(self, side, by)
				local n = Vector3.fromNormalId(side)
				self.Size += v3(math.abs(n[1]), math.abs(n[2]), math.abs(n[3])) * by
				self.CFrame *= cf(n[1] * by / 2, n[2] * by / 2, n[3] * by / 2)
				return true
			end,
		},
	})

	-- Joints, constraints and movers ----------------------------------------------------------
	local jointId = 0
	local joints = {} -- inst -> { id, off } when it's working
	local using = setmetatable({}, { __mode = "k" }) -- part or attachment -> { joints }
	local dirty = {}

	local function use(thing, joint)
		if thing then
			using[thing] = using[thing] or setmetatable({}, { __mode = "k" })
			using[thing][joint] = true
		end
	end
	local function alive(part)
		return part and state[part].partId and not state[part].destroyed and inWorkspace(part)
	end
	-- the part an attachment sits in, and its place in that part
	local function anchorOf(att)
		if not att or kindOf[att] ~= "Instance" then
			return nil
		end
		local offset = att.CFrame
		local parent = state[att].Parent
		if parent and state[parent].partId then
			return parent, offset
		end
		return nil
	end

	local function weld(id, a, b, offset)
		local sa, sb = state[a], state[b]
		if sa.charRole and sb.charRole then
			return "unweld"
		elseif sa.charRole then
			CHAR("carry", id, sa.partId, sb.partId, flat(offset))
		elseif sb.charRole then
			CHAR("carry", id, sb.partId, sa.partId, flat(offset:Inverse()))
		else
			CHAR("weld", id, sa.partId, sb.partId, flat(offset))
		end
		sa.jointed, sb.jointed = true, true
		return "unweld"
	end

	-- each gives the command that undoes it, or nil if it isn't complete yet
	local MAKE = {}
	MAKE.WeldConstraint = function(inst, st, id)
		local a, b = st.props.Part0, st.props.Part1
		if not (alive(a) and alive(b)) or a == b then
			return
		end
		if not st.offset then
			st.offset = a.CFrame:ToObjectSpace(b.CFrame)
		end
		return weld(id, a, b, st.offset)
	end
	local function classicWeld(inst, st, id)
		local a, b = inst.Part0, inst.Part1
		if not (alive(a) and alive(b)) or a == b then
			return
		end
		local turn = st.cls.name == "Motor6D" and st.props.Transform or IDENTITY
		return weld(id, a, b, inst.C0 * turn * inst.C1:Inverse())
	end
	for _, name in { "Weld", "Snap", "ManualWeld", "Motor6D", "Motor", "Glue" } do
		MAKE[name] = classicWeld
	end
	MAKE.NoCollisionConstraint = function(inst, st, id)
		local a, b = inst.Part0, inst.Part1
		if alive(a) and alive(b) then
			CHAR("nocollide", state[a].partId, state[b].partId, 1)
			return "nocollide", state[a].partId, state[b].partId, 0
		end
	end

	local function between(inst)
		local a, ca = anchorOf(inst.Attachment0)
		local b, cb = anchorOf(inst.Attachment1)
		if alive(a) and alive(b) and a ~= b then
			return a, ca, b, cb
		end
	end
	MAKE.RigidConstraint = function(inst, st, id)
		local a, ca, b, cb = between(inst)
		if a then
			return weld(id, a, b, ca * cb:Inverse())
		end
	end
	local function constraint(kind, settings)
		return function(inst, st, id)
			local a, ca, b, cb = between(inst)
			if a then
				local args = { id, kind, state[a].partId, state[b].partId, flat(ca) }
				for _, v in { flat(cb) } do
					table.insert(args, v)
				end
				for _, v in settings(inst) do
					table.insert(args, type(v) == "boolean" and (v and 1 or 0) or type(v) == "number" and v or v.Value)
				end
				CHAR("con", args)
				return "uncon"
			end
		end
	end
	local function strength(kind, motor, servo)
		return kind == Enum.ActuatorType.Servo and servo or motor
	end
	MAKE.HingeConstraint = constraint(1, function(h)
		return { h.LimitsEnabled, h.LowerAngle, h.UpperAngle, h.ActuatorType, h.AngularVelocity, strength(h.ActuatorType, h.MotorMaxTorque, h.ServoMaxTorque), h.TargetAngle, h.AngularSpeed }
	end)
	local function slide(s)
		return { s.LimitsEnabled, s.LowerLimit, s.UpperLimit, s.ActuatorType, s.Velocity, strength(s.ActuatorType, s.MotorMaxForce, s.ServoMaxForce), s.TargetPosition, s.Speed }
	end
	MAKE.PrismaticConstraint = constraint(2, slide)
	MAKE.CylindricalConstraint = constraint(3, function(s)
		local out = slide(s)
		table.insert(out, s.AngularActuatorType)
		table.insert(out, s.AngularVelocity)
		table.insert(out, s.MotorMaxTorque)
		return out
	end)
	MAKE.RopeConstraint = constraint(4, function(r)
		return { r.Length }
	end)
	MAKE.RodConstraint = constraint(5, function(r)
		return { r.Length }
	end)
	MAKE.SpringConstraint = constraint(6, function(s)
		return { s.FreeLength, s.Stiffness, s.Damping }
	end)
	MAKE.BallSocketConstraint = constraint(7, function(b)
		return { b.LimitsEnabled, b.UpperAngle, b.TwistLimitsEnabled, b.TwistLowerAngle, b.TwistUpperAngle }
	end)
	MAKE.UniversalConstraint = constraint(8, function()
		return {}
	end)

	local function mover(kind, id, part, at, ...)
		local args = { id, kind, state[part].partId, flat(at) }
		for _, v in { ... } do
			table.insert(args, v)
		end
		CHAR("mover", args)
		return "unmover"
	end
	local BIG = 1e12
	local function limit(on, v)
		return on and BIG or v
	end
	MAKE.AlignPosition = function(inst, st, id)
		local a, ca = anchorOf(inst.Attachment0)
		if not alive(a) then
			return
		end
		local goal = inst.Position
		if inst.Mode == Enum.PositionAlignmentMode.TwoAttachment then
			local b, cb = anchorOf(inst.Attachment1)
			if not b then
				return
			end
			goal = (b.CFrame * cb).Position
			st.follows = true
		end
		local rigid = inst.RigidityEnabled
		local force = inst.MaxForce
		if inst.ForceLimitMode == Enum.ForceLimitMode.PerAxis then
			force = inst.MaxAxesForce.Magnitude
		end
		return mover(0, id, a, ca, goal[1], goal[2], goal[3], limit(rigid, force), limit(rigid, inst.MaxVelocity), rigid and 60 or inst.Responsiveness)
	end
	MAKE.AlignOrientation = function(inst, st, id)
		local a, ca = anchorOf(inst.Attachment0)
		if not alive(a) then
			return
		end
		local goal = inst.CFrame
		if inst.Mode == Enum.OrientationAlignmentMode.TwoAttachment then
			local b, cb = anchorOf(inst.Attachment1)
			if not b then
				return
			end
			goal = b.CFrame * cb
			st.follows = true
		end
		local r = goal[4]
		local rigid = inst.RigidityEnabled
		return mover(1, id, a, ca, r[1], r[2], r[3], r[4], r[5], r[6], r[7], r[8], r[9], limit(rigid, inst.MaxTorque), limit(rigid, inst.MaxAngularVelocity), rigid and 60 or inst.Responsiveness)
	end
	-- a vector given relative to the world, or to one of the attachments
	local function toWorld(inst, v, ca, a)
		local how = inst.RelativeTo
		if how == Enum.ActuatorRelativeTo.World then
			return v, false
		end
		if how == Enum.ActuatorRelativeTo.Attachment1 then
			local b, cb = anchorOf(inst.Attachment1)
			if not b then
				return v, false
			end
			return (b.CFrame * cb):VectorToWorldSpace(v), true
		end
		return (a.CFrame * ca):VectorToWorldSpace(v), true
	end
	MAKE.LinearVelocity = function(inst, st, id)
		local a, ca = anchorOf(inst.Attachment0)
		if not alive(a) then
			return
		end
		local mode = inst.VelocityConstraintMode.Name
		local v, fx, fy, fz
		local most = inst.ForceLimitsEnabled == false and BIG or inst.MaxForce
		fx, fy, fz = most, most, most
		if mode == "Line" then
			local dir = toWorld(inst, inst.LineDirection, ca, a).Unit
			v = dir * inst.LineVelocity
			fx, fy, fz = most * math.abs(dir[1]), most * math.abs(dir[2]), most * math.abs(dir[3])
		elseif mode == "Plane" then
			local p = inst.PlaneVelocity
			local x, y = toWorld(inst, inst.PrimaryTangentAxis, ca, a).Unit, toWorld(inst, inst.SecondaryTangentAxis, ca, a).Unit
			v = x * p.X + y * p.Y
			fx, fy, fz = most * (math.abs(x[1]) + math.abs(y[1])), most * (math.abs(x[2]) + math.abs(y[2])), most * (math.abs(x[3]) + math.abs(y[3]))
		else
			v = toWorld(inst, inst.VectorVelocity, ca, a)
			if inst.ForceLimitMode == Enum.ForceLimitMode.PerAxis and inst.ForceLimitsEnabled ~= false then
				local m = inst.MaxAxesForce
				fx, fy, fz = m[1], m[2], m[3]
			end
		end
		st.follows = inst.RelativeTo ~= Enum.ActuatorRelativeTo.World
		return mover(2, id, a, ca, v[1], v[2], v[3], fx, fy, fz)
	end
	MAKE.AngularVelocity = function(inst, st, id)
		local a, ca = anchorOf(inst.Attachment0)
		if not alive(a) then
			return
		end
		local v
		v, st.follows = toWorld(inst, inst.AngularVelocity, ca, a)
		return mover(3, id, a, ca, v[1], v[2], v[3], inst.MaxTorque)
	end
	MAKE.VectorForce = function(inst, st, id)
		local a, ca = anchorOf(inst.Attachment0)
		if not alive(a) then
			return
		end
		local v
		v, st.follows = toWorld(inst, inst.Force, ca, a)
		return mover(4, id, a, ca, v[1], v[2], v[3], inst.ApplyAtCenterOfMass and 0 or 1)
	end
	MAKE.Torque = function(inst, st, id)
		local a, ca = anchorOf(inst.Attachment0)
		if not alive(a) then
			return
		end
		local v
		v, st.follows = toWorld(inst, inst.Torque, ca, a)
		return mover(5, id, a, ca, v[1], v[2], v[3])
	end
	MAKE.LineForce = function(inst, st, id)
		local a, ca, b, cb = between(inst)
		if not a then
			return
		end
		local d = (b.CFrame * cb).Position - (a.CFrame * ca).Position
		local size = inst.InverseSquareLaw and math.min(inst.MaxForce, inst.Magnitude / math.max(d:Dot(d), 0.01)) or inst.Magnitude
		local v = d.Magnitude > 0.01 and d.Unit * size or ZERO
		st.follows = true
		return mover(4, id, a, ca, v[1], v[2], v[3], inst.ApplyAtCenterOfMass and 0 or 1)
	end
	-- the old movers sit straight in a part
	local function classicMover(fn)
		return function(inst, st, id)
			local part = st.Parent
			if part and alive(part) then
				return fn(inst, id, part, st)
			end
		end
	end
	MAKE.BodyVelocity = classicMover(function(inst, id, part)
		local v, m = inst.Velocity, inst.MaxForce
		return mover(2, id, part, IDENTITY, v[1], v[2], v[3], m[1], m[2], m[3])
	end)
	MAKE.BodyPosition = classicMover(function(inst, id, part)
		local v, m = inst.Position, inst.MaxForce
		return mover(0, id, part, IDENTITY, v[1], v[2], v[3], m.Magnitude, BIG, math.clamp(inst.P / math.max(inst.D, 1), 0.5, 40))
	end)
	MAKE.BodyGyro = classicMover(function(inst, id, part)
		local r = inst.CFrame[4]
		return mover(1, id, part, IDENTITY, r[1], r[2], r[3], r[4], r[5], r[6], r[7], r[8], r[9], inst.MaxTorque.Magnitude, BIG, 15)
	end)
	MAKE.BodyForce = classicMover(function(inst, id, part)
		local v = inst.Force
		return mover(4, id, part, IDENTITY, v[1], v[2], v[3], 0)
	end)
	MAKE.BodyAngularVelocity = classicMover(function(inst, id, part)
		local v = inst.AngularVelocity
		return mover(3, id, part, IDENTITY, v[1], v[2], v[3], inst.MaxTorque.Magnitude)
	end)
	MAKE.BodyThrust = classicMover(function(inst, id, part, st)
		local v, l = part.CFrame:VectorToWorldSpace(inst.Force), inst.Location
		st.follows = true
		return mover(4, id, part, cf(l[1], l[2], l[3]), v[1], v[2], v[3], 1)
	end)

	-- Roblox's published defaults leave this one out
	for _, name in { "WeldConstraint", "NoCollisionConstraint" } do
		classes[name].props.Enabled = { kind = "boolean", default = function()
			return true
		end }
	end

	local function refresh(inst)
		local st = state[inst]
		local was = joints[inst]
		local id = was and was.id
		if not id then
			jointId += 1
			id = jointId
		end
		local undo
		local on = not st.destroyed and inWorkspace(inst)
		if on then
			local enabled = lookupProp(st.cls, "Enabled")
			if enabled and inst.Enabled == false then
				on = false
			end
		end
		st.follows = false
		if on then
			for _, p in { "Part0", "Part1", "Attachment0", "Attachment1" } do
				if lookupProp(st.cls, p) then
					local thing = inst[p]
					use(thing, inst)
					if thing and string.sub(p, 1, 1) == "A" then
						use(state[thing].Parent, inst)
					end
				end
			end
			undo = table.pack(MAKE[st.cls.name](inst, st, id))
		end
		if undo and undo[1] then
			if undo.n == 1 then
				undo = { undo[1], id }
			end
			joints[inst] = { id = id, undo = undo }
		else
			if was then
				CHAR(table.unpack(was.undo))
			end
			joints[inst] = nil
			if not on then
				st.offset = nil
			end
		end
	end
	flushJoints = function()
		while next(dirty) do
			local list = dirty
			dirty = {}
			for inst in list do
				refresh(inst)
			end
		end
	end
	table.insert(hooks.idle, function()
		for inst in joints do
			if state[inst].follows then
				dirty[inst] = true
			end
		end
		flushJoints()
	end)
	table.insert(hooks.tree, function(inst)
		local st = state[inst]
		if MAKE[st.cls.name] then
			dirty[inst] = true
		end
		if using[inst] then
			for j in using[inst] do
				dirty[j] = true
			end
		end
	end)
	table.insert(hooks.prop, function(inst, st, k)
		if MAKE[st.cls.name] then
			if k == "Part0" or k == "Part1" then
				st.offset = nil
			end
			dirty[inst] = true
		elseif using[inst] and not st.partId then
			for j in using[inst] do
				dirty[j] = true
			end
		end
	end)
	-- setting Position or Orientation moves only that part; its welds remember the new distance
	hooks.moveAlone = function(inst, st)
		if not using[inst] or st.charRole then
			return
		end
		flushJoints()
		for j in using[inst] do
			if state[j].cls.name == "WeldConstraint" and joints[j] then
				CHAR("unweld", joints[j].id)
				joints[j] = nil
				state[j].offset = nil
				dirty[j] = true
			end
		end
	end

	local function infoProp(name, i)
		return { readonly = true, get = function(inst)
			flushJoints()
			local j = joints[inst]
			return j and CHAR("coninfo", j.id)[i] or 0
		end }
	end
	classes.HingeConstraint.props.CurrentAngle = infoProp("CurrentAngle", 1)
	classes.PrismaticConstraint.props.CurrentPosition = infoProp("CurrentPosition", 2)
	classes.CylindricalConstraint.props.CurrentPosition = infoProp("CurrentPosition", 2)
	for _, name in { "RopeConstraint", "RodConstraint" } do
		classes[name].props.CurrentDistance = infoProp("CurrentDistance", 3)
	end
	classes.SpringConstraint.props.CurrentLength = infoProp("CurrentLength", 3)
	classes.Constraint.props.Active = { readonly = true, get = function(inst)
		flushJoints()
		return joints[inst] ~= nil
	end }
	classes.WeldConstraint.props.Active = classes.Constraint.props.Active

	local function jointsOn(part)
		local out = {}
		for j in using[part] or {} do
			if joints[j] then
				table.insert(out, j)
			end
		end
		return out
	end
	local WELDS = { WeldConstraint = true, Weld = true, Snap = true, ManualWeld = true, Motor6D = true, Motor = true, Glue = true }
	local part = classes.BasePart.methods
	part.GetJoints = function(self)
		flushJoints()
		return jointsOn(self)
	end
	part.GetNoCollisionConstraints = function(self)
		flushJoints()
		local out = {}
		for _, j in jointsOn(self) do
			if state[j].cls.name == "NoCollisionConstraint" then
				table.insert(out, j)
			end
		end
		return out
	end
	part.GetConnectedParts = function(self)
		flushJoints()
		local seen, out = { [self] = true }, { self }
		for i = 1, 1e6 do
			local p = out[i]
			if not p then
				break
			end
			for _, j in jointsOn(p) do
				if WELDS[state[j].cls.name] then
					for _, other in { j.Part0, j.Part1 } do
						if not seen[other] then
							seen[other] = true
							table.insert(out, other)
						end
					end
				end
			end
		end
		return out
	end
	part.BreakJoints = function(self)
		flushJoints()
		for _, j in jointsOn(self) do
			if WELDS[state[j].cls.name] then
				j:Destroy()
			end
		end
	end
	part.IsGrounded = function(self)
		for _, p in self:GetConnectedParts() do
			if state[p].props.Anchored then
				return true
			end
		end
		return false
	end

	-- Attachments: CFrame is where they are in their part
	local function part0(att)
		local parent = state[att].Parent
		if parent and state[parent].partId then
			return parent.CFrame
		elseif parent and isA(state[parent].cls, "Attachment") then
			return parent.WorldCFrame
		end
		return IDENTITY
	end
	local function turned(c)
		local x, y, z = toOrientation(c[4])
		return v3(math.deg(x), math.deg(y), math.deg(z))
	end
	local function withOrientation(c, v)
		return cf(c[1], c[2], c[3], CFrame.fromOrientation(math.rad(v[1]), math.rad(v[2]), math.rad(v[3]))[4])
	end
	local function onCF(get, set)
		return function(kind, read, write)
			return {
				kind = kind,
				get = function(inst, st)
					return read(get(inst, st))
				end,
				set = write and function(inst, st, v)
					set(inst, st, write(get(inst, st), v))
				end,
			}
		end
	end
	local here = onCF(function(inst, st)
		return st.props.CFrame or IDENTITY
	end, function(inst, st, c)
		st.props.CFrame = c
	end)
	local there = onCF(function(inst, st)
		return part0(inst) * (st.props.CFrame or IDENTITY)
	end, function(inst, st, c)
		st.props.CFrame = part0(inst):ToObjectSpace(c)
	end)
	local function position(c)
		return c.Position
	end
	local function setPosition(c, v)
		return cf(v[1], v[2], v[3], c[4])
	end
	local function same(c)
		return c
	end
	local function replace(_, v)
		return v
	end
	local function axisX(c)
		return c.XVector
	end
	local function axisY(c)
		return c.YVector
	end
	local function setAxis(c, x)
		x = x.Unit
		local y = c.YVector - x * c.YVector:Dot(x)
		if y.Magnitude < 1e-3 then
			y = math.abs(x[2]) < 0.9 and v3(0, 1, 0) or v3(0, 0, 1)
			y = y - x * y:Dot(x)
		end
		return CFrame.fromMatrix(c.Position, x, y.Unit, x:Cross(y.Unit))
	end
	local function setAxis2(c, y)
		local x = c.XVector
		y = (y - x * y:Dot(x)).Unit
		return CFrame.fromMatrix(c.Position, x, y, x:Cross(y))
	end
	defineClass("Attachment", "Instance", {
		props = {
			CFrame = here("CFrame", same, replace),
			Position = here("Vector3", position, setPosition),
			Orientation = here("Vector3", turned, withOrientation),
			Axis = here("Vector3", axisX, setAxis),
			SecondaryAxis = here("Vector3", axisY, setAxis2),
			WorldCFrame = there("CFrame", same, replace),
			WorldPosition = there("Vector3", position, setPosition),
			WorldOrientation = there("Vector3", turned, withOrientation),
			WorldAxis = there("Vector3", axisX, setAxis),
			WorldSecondaryAxis = there("Vector3", axisY, setAxis2),
		},
		methods = {
			GetConstraints = function(self)
				flushJoints()
				return jointsOn(self)
			end,
			SetAxes = function(self, x, y)
				self.Axis = x
				self.SecondaryAxis = y
			end,
		},
	})

	-- Models --------------------------------------------------------------------------------
	local function baseParts(model)
		local out = {}
		for _, d in model:GetDescendants() do
			if state[d].partId then
				table.insert(out, d)
			end
		end
		return out
	end
	local function boxAround(parts, frame)
		local lo, hi
		for _, p in parts do
			local c = frame:ToObjectSpace(p.CFrame)
			local r, h = c[4], p.Size / 2
			local e = v3(
				math.abs(r[1]) * h[1] + math.abs(r[2]) * h[2] + math.abs(r[3]) * h[3],
				math.abs(r[4]) * h[1] + math.abs(r[5]) * h[2] + math.abs(r[6]) * h[3],
				math.abs(r[7]) * h[1] + math.abs(r[8]) * h[2] + math.abs(r[9]) * h[3]
			)
			local a, b = c.Position - e, c.Position + e
			lo = lo and lo:Min(a) or a
			hi = hi and hi:Max(b) or b
		end
		return lo or ZERO, hi or ZERO
	end
	local function modelPivot(self)
		local st = state[self]
		local primary = st.props.PrimaryPart
		if primary and not state[primary].destroyed then
			return primary:GetPivot()
		end
		-- remembered relative to a part, so it keeps its turn when the model moves
		local ref = st.pivotPart
		if ref and not state[ref].destroyed and ref:IsDescendantOf(self) then
			return ref.CFrame * st.pivotOffset
		end
		local parts = baseParts(self)
		if #parts == 0 then
			return st.loosePivot or IDENTITY
		end
		local lo, hi = boxAround(parts, IDENTITY)
		local mid = (lo + hi) / 2
		local c = cf(mid[1], mid[2], mid[3])
		st.pivotPart, st.pivotOffset = parts[1], parts[1].CFrame:ToObjectSpace(c)
		return c
	end
	local function modelPivotTo(self, target)
		if typeof(target) ~= "CFrame" then error("PivotTo needs a CFrame, not " .. typeof(target), 2) end
		local st = state[self]
		local pivot = modelPivot(self)
		local parts = baseParts(self)
		if #parts == 0 then
			st.loosePivot = target
			return
		end
		local delta = target * pivot:Inverse()
		local goals = {}
		for i, p in parts do
			goals[i] = delta * p.CFrame
		end
		for i, p in parts do
			if state[p].charRole == nil or state[p].charRole == "root" then
				p.CFrame = goals[i]
			end
		end
	end
	defineClass("PVInstance", "Instance", {})
	defineClass("Model", "PVInstance", {
		props = {
			PrimaryPart = { kind = "Instance" },
			WorldPivot = { kind = "CFrame", get = function(inst)
				return modelPivot(inst)
			end, set = function(inst, st, c)
				local parts = baseParts(inst)
				if parts[1] then
					st.pivotPart, st.pivotOffset = parts[1], parts[1].CFrame:ToObjectSpace(c)
				else
					st.loosePivot = c
				end
			end },
		},
		methods = {
			GetPivot = modelPivot,
			PivotTo = modelPivotTo,
			TranslateBy = function(self, by)
				modelPivotTo(self, modelPivot(self) + by)
			end,
			MoveTo = function(self, pos)
				-- like Roblox, goes up until it isn't inside something
				local parts = baseParts(self)
				local pivot = modelPivot(self)
				local move = pos - pivot.Position
				if IS3D and #parts > 0 and inWorkspace(self) then
					local lo, hi = boxAround(parts, IDENTITY)
					local size, mid = hi - lo - v3(0.1, 0.1, 0.1), (lo + hi) / 2 + move
					for step = 0, 200 do
						local hit = false
						for _, p in workspaceProxy:GetPartBoundsInBox(cf(mid[1], mid[2] + step * 2, mid[3]), size) do
							if state[p].props.CanCollide and not p:IsDescendantOf(self) then
								hit = true
								break
							end
						end
						if not hit then
							move += v3(0, step * 2, 0)
							break
						end
					end
				end
				modelPivotTo(self, pivot + move)
			end,
			GetBoundingBox = function(self)
				local pivot = modelPivot(self)
				local lo, hi = boxAround(baseParts(self), pivot)
				local mid = (lo + hi) / 2
				return pivot * cf(mid[1], mid[2], mid[3]), hi - lo
			end,
			GetExtentsSize = function(self)
				local lo, hi = boxAround(baseParts(self), modelPivot(self))
				return hi - lo
			end,
			GetScale = function(self)
				return state[self].scale or 1
			end,
			ScaleTo = function(self, scale)
				if type(scale) ~= "number" or scale <= 0 then
					error("Scale must be greater than 0", 2)
				end
				local st = state[self]
				local by = scale / (st.scale or 1)
				local pivot = modelPivot(self)
				for _, d in self:GetDescendants() do
					local ds = state[d]
					if ds.partId then
						local l = pivot:ToObjectSpace(d.CFrame)
						d.Size *= by
						d.CFrame = pivot * cf(l[1] * by, l[2] * by, l[3] * by, l[4])
					elseif isA(ds.cls, "Attachment") then
						d.Position *= by
					end
				end
				for _, d in self:GetDescendants() do
					state[d].offset = nil
					if MAKE[state[d].cls.name] then
						dirty[d] = true
					end
				end
				st.scale = scale
			end,
			BreakJoints = function(self)
				for _, p in baseParts(self) do
					p:BreakJoints()
				end
			end,
			MakeJoints = function() end,
			GetPrimaryPartCFrame = function(self)
				return self.PrimaryPart.CFrame
			end,
		},
	})

	-- Looking around ------------------------------------------------------------------------
	if IS3D then
		local function result(id, at, normal, distance, material)
			local inst = partById[id]
			local r = { Instance = inst, Position = at, Normal = normal, Distance = distance, Material = material or inst.Material }
			kindOf[r] = "RaycastResult"
			return r
		end
		local function allowed(id, params)
			local inst = partById[id]
			if not inst then
				return false
			end
			local st = state[inst]
			if filtered(inst, params) or st.props.CanQuery == false and not (params and params.RespectCanCollide) then
				return false
			end
			if params and params.RespectCanCollide and not st.props.CanCollide then
				return false
			end
			if params and params.CollisionGroup and params.CollisionGroup ~= "Default" and groups[params.CollisionGroup] then
				if apart[groupKey(groups[params.CollisionGroup], hooks.group(st.props.CollisionGroup))] then
					return false
				end
			end
			return true
		end
		local function castFirst(hits, params, step, origin, dir)
			for i = 1, #hits, step do
				if allowed(hits[i], params) then
					local f = hits[i + 1]
					local normal = v3(hits[i + 2], hits[i + 3], hits[i + 4])
					local at = step == 6 and origin + dir * f or v3(hits[i + 5], hits[i + 6], hits[i + 7])
					local material = step == 6 and hits[i] == -2 and Enum.Material:FromValue(hits[i + 5]) or nil
					return result(hits[i], at, normal, dir.Magnitude * f, material)
				end
			end
			return nil
		end
		local w = classes.WorldRoot.methods
		w.Raycast = function(self, o, d, params)
			if typeof(o) ~= "Vector3" or typeof(d) ~= "Vector3" then
				error("Raycast needs a Vector3 origin and a Vector3 direction", 2)
			end
			flushJoints()
			return castFirst(CHAR("ray", o[1], o[2], o[3], d[1], d[2], d[3]), params, 6, o, d)
		end
		w.Blockcast = function(self, c, size, d, params)
			flushJoints()
			return castFirst(CHAR("castbox", { flat(c) }, size[1], size[2], size[3], d[1], d[2], d[3]), params, 8, c.Position, d)
		end
		w.Spherecast = function(self, o, radius, d, params)
			flushJoints()
			return castFirst(CHAR("castball", o[1], o[2], o[3], radius, d[1], d[2], d[3]), params, 8, o, d)
		end
		w.Shapecast = function(self, p, d, params)
			local own = params or RaycastParams.new()
			local c, size = p.CFrame, p.Size
			flushJoints()
			local hits = CHAR("castbox", { flat(c) }, size[1], size[2], size[3], d[1], d[2], d[3])
			for i = #hits - 7, 1, -8 do
				if hits[i] == state[p].partId then
					for _ = 1, 8 do
						table.remove(hits, i)
					end
				end
			end
			return castFirst(hits, own, 8, c.Position, d)
		end
		w.GetPartBoundsInBox = function(self, c, size, params)
			flushJoints()
			return partsFrom(CHAR("box", { flat(c) }, size[1], size[2], size[3]), params)
		end
		w.GetPartBoundsInRadius = function(self, at, radius, params)
			flushJoints()
			return partsFrom(CHAR("ball", at[1], at[2], at[3], radius), params)
		end
		w.GetPartsInPart = function(self, p, params)
			flushJoints()
			if not state[p].rendered then
				local s = p.Size
				return partsFrom(CHAR("box", { flat(p.CFrame) }, s[1], s[2], s[3]), params, p)
			end
			return partsFrom(CHAR("inpart", state[p].partId), params, p)
		end
		w.ArePartsTouchingOthers = function(self, list)
			for _, p in list do
				if #p:GetTouchingParts() > 0 then
					return true
				end
			end
			return false
		end
		w.BulkMoveTo = function(self, parts, frames)
			for i, p in parts do
				p.CFrame = frames[i]
			end
		end
		local function oldRay(self, ray, params)
			local hit = w.Raycast(self, ray.Origin, ray.Direction, params)
			if hit then
				return hit.Instance, hit.Position, hit.Normal, hit.Material
			end
			return nil, ray.Origin + ray.Direction, ZERO, Enum.Material.Air
		end
		local function listed(kind)
			return function(self, ray, list)
				local params = RaycastParams.new()
				params.FilterType = kind
				params.FilterDescendantsInstances = type(list) == "table" and kindOf[list] == nil and list or { list }
				return oldRay(self, ray, params)
			end
		end
		w.FindPartOnRay = listed(Enum.RaycastFilterType.Exclude)
		w.FindPartOnRayWithIgnoreList = listed(Enum.RaycastFilterType.Exclude)
		w.FindPartOnRayWithWhitelist = listed(Enum.RaycastFilterType.Include)
		w.FindPartsInRegion3 = function(self, region, ignore, most)
			local params = OverlapParams.new()
			params.FilterDescendantsInstances = { ignore }
			params.MaxParts = most or 20
			return w.GetPartBoundsInBox(self, region.CFrame, region.Size, params)
		end
		classes.Workspace.methods.Raycast = nil
		classes.Workspace.methods.FindPartOnRay = nil
	end
	classes.Workspace.props.Gravity.set = function(inst, st, v)
		st.props.Gravity = v
		CHAR("gravity", v)
	end
	classes.Workspace.props.DistributedGameTime = { readonly = true, get = function()
		return CLOCK()
	end }
	classes.Workspace.methods.GetServerTimeNow = function()
		return tick()
	end
	table.insert(hooks.frame, function()
		for _, id in CHAR("lost") do
			local p = partById[id]
			if p then
				p:Destroy()
			end
		end
	end)

	-- Terrain -------------------------------------------------------------------------------
	local terrain, terrainState = newInstance("Terrain")
	partById[terrainState.partId] = nil
	terrainState.partId = nil
	terrainState.Name = "Terrain"
	partById[-2] = terrain
	setParent(terrain, workspaceProxy)
	defineClass("Workspace", "WorldRoot", { props = { Terrain = { readonly = true, get = function()
		return terrain
	end } } })
	local function matValue(m, what)
		if typeof(m) ~= "EnumItem" then
			local item = enumFind("Material", m)
			if not item then
				error("Terrain:" .. what .. " needs an Enum.Material", 3)
			end
			return item.Value
		end
		return m.Value
	end
	local function filled(what, r)
		if r[1] == 0 then
			error("Terrain:" .. what .. " can't use this material, or the area is too big", 3)
		end
	end
	defineClass("Terrain", "BasePart", {
		methods = {
			FillBlock = function(self, c, size, m)
				filled("FillBlock", CHAR("terrainblock", { flat(c) }, size[1], size[2], size[3], matValue(m, "FillBlock")))
			end,
			FillBall = function(self, at, radius, m)
				filled("FillBall", CHAR("terrainball", at[1], at[2], at[3], radius, matValue(m, "FillBall")))
			end,
			FillCylinder = function(self, c, height, radius, m)
				filled("FillCylinder", CHAR("terraincylinder", { flat(c) }, height, radius, matValue(m, "FillCylinder")))
			end,
			FillWedge = function(self, c, size, m)
				filled("FillWedge", CHAR("terrainwedge", { flat(c) }, size[1], size[2], size[3], matValue(m, "FillWedge")))
			end,
			FillRegion = function(self, region, resolution, m)
				local s = region.Size
				filled("FillRegion", CHAR("terrainblock", { flat(region.CFrame) }, s[1], s[2], s[3], matValue(m, "FillRegion")))
			end,
			ReplaceMaterial = function(self, region, resolution, from, to)
				local lo, hi = region.CFrame.Position - region.Size / 2, region.CFrame.Position + region.Size / 2
				CHAR("terrainreplace", lo[1], lo[2], lo[3], hi[1], hi[2], hi[3], matValue(from, "ReplaceMaterial"), matValue(to, "ReplaceMaterial"))
			end,
			Clear = function()
				CHAR("terrainclear")
			end,
			CountCells = function()
				return CHAR("terraincount")[1] or 0
			end,
			SetMaterialColor = function(self, m, c)
				CHAR("terraincolor", m.Value, c[1], c[2], c[3])
			end,
			GetMaterialColor = function(self, m)
				local c = CHAR("terraingetcolor", m.Value)
				return c3(c[1] or 0, c[2] or 0, c[3] or 0)
			end,
			CellCenterToWorld = function(self, x, y, z)
				return v3(x * 4 + 2, y * 4 + 2, z * 4 + 2)
			end,
			CellCornerToWorld = function(self, x, y, z)
				return v3(x * 4, y * 4, z * 4)
			end,
			WorldToCell = function(self, p)
				return v3(p[1] // 4, p[2] // 4, p[3] // 4)
			end,
			WorldToCellPreferSolid = function(self, p)
				return v3(p[1] // 4, p[2] // 4, p[3] // 4)
			end,
			WorldToCellPreferEmpty = function(self, p)
				return v3(p[1] // 4, p[2] // 4, p[3] // 4)
			end,
			ReadVoxels = function(self, region)
				local lo, s = region.CFrame.Position - region.Size / 2, region.Size
				local nx, ny, nz = math.round(s[1] / 4), math.round(s[2] / 4), math.round(s[3] / 4)
				local data = CHAR("terrainread", math.round(lo[1] / 4), math.round(lo[2] / 4), math.round(lo[3] / 4), nx, ny, nz)
				local mats, full, i = { Size = v3(nx, ny, nz) }, { Size = v3(nx, ny, nz) }, 1
				for x = 1, nx do
					mats[x], full[x] = {}, {}
					for y = 1, ny do
						local m, f = {}, {}
						for z = 1, nz do
							m[z], f[z] = Enum.Material:FromValue(data[i] or 1792), data[i + 1] or 0
							i += 2
						end
						mats[x][y], full[x][y] = m, f
					end
				end
				return mats, full
			end,
			WriteVoxels = function(self, region, resolution, mats, full)
				local lo = region.CFrame.Position - region.Size / 2
				local data = {}
				for x = 1, #mats do
					for y = 1, #mats[x] do
						for z = 1, #mats[x][y] do
							table.insert(data, mats[x][y][z].Value)
							table.insert(data, full[x][y][z])
						end
					end
				end
				CHAR("terrainwrite", math.round(lo[1] / 4), math.round(lo[2] / 4), math.round(lo[3] / 4), #mats, #mats[1], #mats[1][1], data)
			end,
		},
		props = {
			MaxExtents = { readonly = true, get = function()
				return Region3int16.new(Vector3int16.new(-8000, -8000, -8000), Vector3int16.new(8000, 8000, 8000))
			end },
		},
	})
	-- terrain saved in a place file, as base64
	local GRID_ORDER = { 1280, 800, 816, 848, 1296, 528, 896, 1552, 1328, 912, 1344, 788, 1360, 804, 1376, 880, 1536, 1284, 1392, 820, 836 }
	function hooks.terrain(name, text)
		local value = {}
		for i, c in { string.byte("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/", 1, 64) } do
			value[c] = i - 1
		end
		local size = #text // 4 * 3 - #string.match(text, "=*$")
		local bytes = buffer.create(size + 8)
		local at = 0
		for i = 1, #text, 4 do
			local a, b, c, d = string.byte(text, i, i + 3)
			local v = value[a] * 262144 + value[b] * 4096 + (value[c] or 0) * 64 + (value[d] or 0)
			buffer.writeu8(bytes, at, v // 65536)
			buffer.writeu8(bytes, at + 1, v // 256 % 256)
			buffer.writeu8(bytes, at + 2, v % 256)
			at += 3
		end
		if name == "MaterialColors" then
			if size == 69 then
				for i, m in GRID_ORDER do
					CHAR("terraincolor", m, buffer.readu8(bytes, i * 3 + 3) / 255, buffer.readu8(bytes, i * 3 + 4) / 255, buffer.readu8(bytes, i * 3 + 5) / 255)
				end
			end
			return
		end
		local packed = table.create(size // 6 + 1)
		for i = 0, size - 1, 6 do
			packed[i // 6 + 1] = buffer.readu32(bytes, i) + buffer.readu16(bytes, i + 4) * 4294967296
		end
		if CHAR("terrainload", size, packed)[1] == 0 then
			OUT(2, "Codr couldn't read this place's terrain. Everything else is loaded.")
		end
	end
	table.insert(hooks.prop, function(inst, st, k)
		if inst == terrain then
			if k == "WaterColor" then
				CHAR("terraincolor", 2048, inst.WaterColor[1], inst.WaterColor[2], inst.WaterColor[3])
			elseif k == "WaterTransparency" then
				CHAR("terrainwater", inst.WaterTransparency)
			end
		end
	end)

	-- Humanoids -----------------------------------------------------------------------------
	local npcs = {} -- humanoid -> { root, sent }
	local LIMBS = { ["Left Arm"] = 1, ["Right Arm"] = -1, ["Left Leg"] = -1, ["Right Leg"] = 1 }
	local function isPlayers(humanoid)
		return charState ~= nil and charState.humanoid == humanoid
	end
	local function enterState(humanoid, name)
		local st = state[humanoid]
		local now = Enum.HumanoidStateType[name]
		local old = st.state or Enum.HumanoidStateType.Running
		if old == now then
			return
		end
		st.state = now
		fireIf(st, "StateChanged", old, now)
		if name == "Jumping" then
			fireIf(st, "Jumping", true)
		elseif name == "Freefall" then
			fireIf(st, "FreeFalling", true)
		elseif name == "Climbing" then
			fireIf(st, "Climbing", 0)
		elseif name == "Swimming" then
			fireIf(st, "Swimming", 0)
		end
		if old.Name == "Freefall" then
			fireIf(st, "FreeFalling", false)
		end
	end
	local function findRoot(humanoid)
		local model = state[humanoid].Parent
		if not model or not isA(state[model].cls, "Model") then
			return nil
		end
		local root = model:FindFirstChild("HumanoidRootPart") or state[model].props.PrimaryPart or model:FindFirstChild("Torso") or model:FindFirstChildWhichIsA("BasePart")
		return root and state[root].partId and root or nil
	end
	table.insert(hooks.tree, function(inst)
		local st = state[inst]
		if st.cls.name ~= "Humanoid" or isPlayers(inst) then
			return
		end
		if st.destroyed or not inWorkspace(inst) then
			if npcs[inst] and npcs[inst].id then
				CHAR("npc", npcs[inst].id, 0, 0, 0, 0, 0, 0)
				npcs[inst] = nil
			end
		elseif not npcs[inst] then
			npcs[inst] = {}
		end
	end)

	-- where MoveTo or Move wants a humanoid to go, as a direction
	local function wants(humanoid, st, at)
		local goal = st.goalPart and st.goalPart.Position + (st.goal or ZERO) or st.goal
		if goal then
			local d = goal - at
			d = v3(d[1], 0, d[3])
			if d.Magnitude < 1 then
				st.goal, st.goalPart = nil, nil
				st.moveVec = nil
				fireIf(st, "MoveToFinished", true)
			elseif CLOCK() - st.goalAt > 8 then
				st.goal, st.goalPart = nil, nil
				fireIf(st, "MoveToFinished", false)
			else
				return d.Unit
			end
			return ZERO
		end
		return st.moveVec or ZERO
	end

	local function runningSpeed(st, speed)
		if math.abs((st.lastSpeed or 0) - speed) > 0.5 then
			st.lastSpeed = speed
			fireIf(st, "Running", speed)
		end
	end
	-- a script that waits for somebody to arrive isn't finished yet
	hooks.walking = function()
		for humanoid in npcs do
			if state[humanoid].goal and state[humanoid].props.Health > 0 then
				return true
			end
		end
		return false
	end
	table.insert(hooks.frame, function(now, dt)
		for humanoid, n in npcs do
			local st = state[humanoid]
			local root = n.root
			if not root or state[root].destroyed or not inWorkspace(root) then
				root = findRoot(humanoid)
				n.root = root
				n.id = root and state[root].partId
				if root then
					for _, d in st.Parent:GetChildren() do
						local side = LIMBS[state[d].Name]
						if side and state[d].partId then
							CHAR("limb", state[d].partId, n.id, side, d.Size[2] / 2)
						end
					end
				end
			end
			if root and st.props.Health > 0 and not humanoid.PlatformStand then
				local dir = wants(humanoid, st, root.Position)
				st.moveDir = dir
				local jump = st.props.Jump and 1 or 0
				if jump == 1 then
					st.props.Jump = false
				end
				local ground = CHAR("npc", n.id, dir[1], dir[3], st.props.WalkSpeed, st.props.JumpPower, jump, 1)[1] == 1
				n.on = true
				if jump == 1 and ground then
					enterState(humanoid, "Jumping")
				elseif ground then
					enterState(humanoid, "Running")
				elseif not ground and root.AssemblyLinearVelocity[2] < -5 then
					enterState(humanoid, "Freefall")
				end
				runningSpeed(st, dir.Magnitude * st.props.WalkSpeed)
			elseif root and n.on then
				n.on = false
				CHAR("npc", n.id, 0, 0, 0, 0, 0, 0)
			end
		end
		-- the player's own
		if charState and charState.alive and charState.info then
			local humanoid, info = charState.humanoid, charState.info
			local st = state[humanoid]
			local dir = wants(humanoid, st, charState.root.Position)
			CHAR("auto", dir[1], dir[3], st.props.Jump and 1 or 0)
			st.props.Jump = false
			st.floorPart = partById[info[5] or 0]
			if info[10] and info[10] ~= 0 then
				enterState(humanoid, "Seated")
			elseif info[8] == 1 then
				enterState(humanoid, "Swimming")
			elseif info[6] == 1 then
				enterState(humanoid, "Climbing")
			elseif info[9] == 1 then
				enterState(humanoid, "Jumping")
			elseif info[4] == 1 then
				if st.state == Enum.HumanoidStateType.Freefall then
					enterState(humanoid, "Landed")
				end
				enterState(humanoid, "Running")
			elseif (info[7] or 0) < 0 then
				enterState(humanoid, "Freefall")
			end
			runningSpeed(st, math.min(1, math.sqrt((info[2] or 0) ^ 2 + (info[3] or 0) ^ 2)) * st.props.WalkSpeed)
			-- like Roblox's Health script: 1% a second
			if st.props.Health < st.props.MaxHealth and humanoid.Parent and not humanoid.Parent:FindFirstChild("Health") then
				st.regen = (st.regen or 0) + dt
				if st.regen >= 1 then
					st.regen = 0
					humanoid.Health += st.props.MaxHealth / 100
				end
			end
		end
	end)

	defineClass("Humanoid", "Instance", {
		events = { MoveToFinished = true, FreeFalling = true, Climbing = true, Swimming = true, Seated = true, Touched = true },
		props = {
			Jump = { kind = "boolean", default = function()
				return false
			end },
			FloorMaterial = { readonly = true, get = function(inst, st)
				local on = st.floorPart
				if isPlayers(inst) and charState.info and charState.info[4] == 1 then
					if on == terrain then
						local p = charState.root.Position
						return Enum.Material:FromValue(CHAR("terrainat", p[1], p[2] - 4, p[3])[1] or 1792)
					end
					return on and on.Material or Enum.Material.Plastic
				end
				local root = inst.RootPart
				local hit = root and not isPlayers(inst) and IS3D and workspaceProxy:Raycast(root.Position - v3(0, root.Size[2] / 2 + 0.1, 0), v3(0, -3, 0))
				return hit and hit.Material or Enum.Material.Air
			end },
			SeatPart = { readonly = true, get = function(inst, st)
				return st.seat
			end },
			Sit = { kind = "boolean", get = function(inst, st)
				return st.seat ~= nil
			end, set = function(inst, st, v)
				if not v and st.seat then
					CHAR("stand")
				end
			end },
			WalkToPoint = { kind = "Vector3", get = function(inst, st)
				return st.goal or ZERO
			end, set = function(inst, st, v)
				inst:MoveTo(v)
			end },
			JumpHeight = {
				kind = "number",
				get = function(inst, st)
					return st.props.JumpPower ^ 2 / (2 * workspaceProxy.Gravity)
				end,
				set = function(inst, st, v)
					st.props.JumpPower = math.sqrt(2 * workspaceProxy.Gravity * math.max(0, v))
					pushStats(inst)
				end,
			},
			RigType = { readonly = true, get = function()
				return Enum.HumanoidRigType.R6
			end },
		},
		methods = {
			TakeDamage = function(self, amount)
				local model = self.Parent
				if model and model:FindFirstChildOfClass("ForceField") then
					return
				end
				self.Health -= math.max(0, tonumber(amount) or 0)
			end,
			MoveTo = function(self, pos, part)
				local st = state[self]
				st.goal, st.goalPart, st.goalAt = pos, part, CLOCK()
			end,
			Move = function(self, dir)
				local st = state[self]
				st.goal, st.goalPart = nil, nil
				local flatDir = v3(dir[1], 0, dir[3])
				st.moveVec = flatDir.Magnitude > 1 and flatDir.Unit or flatDir
			end,
			GetState = function(self)
				if state[self].props.Health <= 0 then
					return Enum.HumanoidStateType.Dead
				end
				return state[self].state or Enum.HumanoidStateType.Running
			end,
			ChangeState = function(self, to)
				if typeof(to) ~= "EnumItem" then
					to = enumFind("HumanoidStateType", to)
				end
				if to.Name == "Jumping" then
					self.Jump = true
				elseif to.Name == "Dead" then
					self.Health = 0
				else
					enterState(self, to.Name)
				end
			end,
			SetStateEnabled = function(self, what, on)
				local st = state[self]
				st.off = st.off or {}
				st.off[what] = not on
				if what.Name == "Jumping" and isPlayers(self) then
					CHAR("stats", st.props.WalkSpeed, on and st.props.JumpPower or 0, st.props.Health, st.props.MaxHealth)
				end
			end,
			GetStateEnabled = function(self, what)
				local off = state[self].off
				return not (off and off[what])
			end,
			GetMoveVelocity = function(self)
				return self.MoveDirection * self.WalkSpeed
			end,
			GetLimb = function(self, p)
				return Enum.Limb[string.gsub(p.Name, " ", "")] or Enum.Limb.Unknown
			end,
			EquipTool = function(self, tool)
				local model = self.Parent
				local held = toolOf(model)
				if held and held ~= tool then
					self:UnequipTools()
				end
				tool.Parent = model
			end,
			UnequipTools = function(self)
				local held = toolOf(self.Parent)
				if held and localPlayer then
					held.Parent = localPlayer:FindFirstChildOfClass("Backpack")
				end
			end,
			AddAccessory = function(self, accessory)
				accessory.Parent = self.Parent
			end,
			GetAccessories = function(self)
				local out = {}
				for _, c in self.Parent:GetChildren() do
					if isA(state[c].cls, "Accoutrement") then
						table.insert(out, c)
					end
				end
				return out
			end,
			RemoveAccessories = function(self)
				for _, a in self:GetAccessories() do
					a:Destroy()
				end
			end,
			ApplyDescription = function(self, d)
				local model = self.Parent
				for name, prop in { Head = "HeadColor", Torso = "TorsoColor", ["Left Arm"] = "LeftArmColor", ["Right Arm"] = "RightArmColor", ["Left Leg"] = "LeftLegColor", ["Right Leg"] = "RightLegColor" } do
					local p = model:FindFirstChild(name)
					if p then
						-- one nobody has filled in is black in Roblox's own data, which would only look broken
						local c = d[prop]
						if c[1] + c[2] + c[3] > 0 then
							p.Color = c
						end
					end
				end
			end,
		},
	})
	-- NPCs fall apart when they die
	local died = humanoidDied
	humanoidDied = function(humanoid)
		if not isPlayers(humanoid) then
			enterState(humanoid, "Dead")
			local n = npcs[humanoid]
			if n and n.id then
				CHAR("npc", n.id, 0, 0, 0, 0, 0, 0)
			end
			npcs[humanoid] = nil
			if humanoid.BreakJointsOnDeath and humanoid.Parent then
				for _, p in humanoid.Parent:GetChildren() do
					if state[p].partId then
						p:BreakJoints()
						p.CanCollide = true
					end
				end
			end
		else
			enterState(humanoid, "Dead")
		end
		died(humanoid)
	end

	-- a ready-made body for NPCs: seven parts joined the way Roblox's R6 is
	local BODY = {
		{ "Torso", v3(2, 2, 1), v3(0, 0, 0), c3(0.35, 0.5, 0.62) },
		{ "Head", v3(2, 1, 1), v3(0, 1.5, 0), c3(0.93, 0.78, 0.62) },
		{ "Left Arm", v3(1, 2, 1), v3(-1.5, 0, 0), c3(0.93, 0.78, 0.62) },
		{ "Right Arm", v3(1, 2, 1), v3(1.5, 0, 0), c3(0.93, 0.78, 0.62) },
		{ "Left Leg", v3(1, 2, 1), v3(-0.5, -2, 0), c3(0.25, 0.27, 0.3) },
		{ "Right Leg", v3(1, 2, 1), v3(0.5, -2, 0), c3(0.25, 0.27, 0.3) },
	}
	local JOINTS = { Torso = "RootJoint", Head = "Neck", ["Left Arm"] = "Left Shoulder", ["Right Arm"] = "Right Shoulder", ["Left Leg"] = "Left Hip", ["Right Leg"] = "Right Hip" }
	local function makeRig()
		local model = newInstance("Model")
		model.Name = "Rig"
		local root = newInstance("Part")
		root.Name, root.Size, root.Transparency, root.CanCollide = "HumanoidRootPart", v3(2, 2, 1), 1, false
		root.CFrame = cf(0, 3, 0)
		root.Parent = model
		local torso
		for _, b in BODY do
			local p = newInstance("Part")
			p.Name, p.Size, p.Color = b[1], b[2], b[4]
			p.CFrame = cf(b[3][1], 3 + b[3][2], b[3][3])
			p.Parent = model
			torso = torso or p
			local j = newInstance("Motor6D")
			j.Name = JOINTS[b[1]]
			j.Part0, j.Part1 = p == torso and root or torso, p
			j.C0 = cf(b[3][1], b[3][2], b[3][3])
			j.Parent = p == torso and root or torso
		end
		local humanoid = newInstance("Humanoid")
		humanoid.Parent = model
		model.PrimaryPart = root
		return model
	end
	classes.Players.methods.CreateHumanoidModelFromDescription = function(self, description)
		local model = makeRig()
		if description then
			model:FindFirstChildOfClass("Humanoid"):ApplyDescription(description)
		end
		return model
	end
	classes.Players.methods.CreateHumanoidModelFromUserId = function()
		return makeRig()
	end

	-- Tools ---------------------------------------------------------------------------------
	toolOf = function(model)
		for _, c in model and state[model].children or {} do
			if isA(state[c].cls, "Tool") then
				return c
			end
		end
	end
	local function backpack()
		return localPlayer and localPlayer:FindFirstChildOfClass("Backpack")
	end
	local function toolMoved(tool)
		local st = state[tool]
		local model = st.Parent
		local held = charState and charState.alive and model == charState.model and not st.destroyed
		if held and not st.held then
			st.held = true
			local other = nil
			for _, c in state[model].children do
				if c ~= tool and isA(state[c].cls, "Tool") then
					other = c
				end
			end
			if other then
				other.Parent = backpack()
			end
			local handle = tool:FindFirstChild("Handle")
			if handle then
				local grip = newInstance("Weld")
				grip.Name = "RightGrip"
				grip.Part0, grip.Part1 = model:FindFirstChild("Right Arm"), handle
				grip.C0 = cf(0, -1, 0) * CFrame.Angles(-math.pi / 2, 0, 0)
				grip.C1 = tool.Grip
				grip.Parent = model:FindFirstChild("Right Arm")
				st.grip = grip
			end
			CHAR("hold", 1)
			fireIf(st, "Equipped", localPlayer:GetMouse())
		elseif not held and st.held then
			st.held = false
			if st.grip then
				st.grip:Destroy()
				st.grip = nil
			end
			if not (charState and toolOf(charState.model)) then
				CHAR("hold", 0)
			end
			if st.down then
				st.down = false
				fireIf(st, "Deactivated")
			end
			fireIf(st, "Unequipped")
		end
	end
	local shownTools
	local function toolList()
		local pack = backpack()
		if not pack then
			return
		end
		local list = {}
		local function add(tool, on)
			table.insert(list, { state[tool].toolOrder or 0, table.concat({ guiId(tool), clean(tool.Name), on and 1 or 0 }, "\t") })
		end
		for _, t in state[pack].children do
			if isA(state[t].cls, "Tool") then
				state[t].toolOrder = state[t].toolOrder or CLOCK()
				add(t, false)
			end
		end
		local held = charState and charState.alive and toolOf(charState.model)
		if held then
			state[held].toolOrder = state[held].toolOrder or CLOCK()
			add(held, true)
		end
		table.sort(list, function(a, b)
			return a[1] < b[1]
		end)
		local lines = {}
		for _, l in list do
			table.insert(lines, l[2])
		end
		local text = table.concat(lines, "\n")
		if text ~= shownTools then
			shownTools = text
			GUI("tools", text)
		end
	end
	local movedTools = {}
	table.insert(hooks.tree, function(inst)
		if isA(state[inst].cls, "Tool") then
			movedTools[inst] = true
		end
	end)
	table.insert(hooks.idle, function()
		for tool in movedTools do
			movedTools[tool] = nil
			toolMoved(tool)
		end
		flushJoints()
		if IS_PLAY then
			toolList()
		end
	end)
	hooks.event.tool = function(id)
		local tool = guiById[tonumber(id)]
		if tool and charState and charState.alive then
			local held = state[tool].Parent == charState.model
			if held then
				charState.humanoid:UnequipTools()
			else
				charState.humanoid:EquipTool(tool)
			end
		end
	end
	hooks.event.use = function(on)
		local tool = charState and charState.alive and toolOf(charState.model)
		if tool and state[tool].props.Enabled ~= false then
			local st = state[tool]
			if on == "1" and not st.down then
				st.down = true
				fireIf(st, "Activated")
			elseif on == "0" and st.down then
				st.down = false
				fireIf(st, "Deactivated")
			end
		end
	end
	classes.Tool.methods.Activate = function(self)
		fireIf(state[self], "Activated")
	end
	classes.Tool.methods.Deactivate = function(self)
		fireIf(state[self], "Deactivated")
	end

	-- hats and other accessories stick to the attachment with the same name, or the head
	table.insert(hooks.tree, function(inst)
		local st = state[inst]
		if isA(st.cls, "Accoutrement") and st.Parent and not st.destroyed and not st.worn then
			local model = st.Parent
			local handle, head = inst:FindFirstChild("Handle"), model:FindFirstChild("Head")
			if handle and head and model:FindFirstChildOfClass("Humanoid") then
				st.worn = true
				local att = handle:FindFirstChildOfClass("Attachment")
				local w = newInstance("Weld")
				w.Name = "AccessoryWeld"
				w.Part0, w.Part1 = head, handle
				w.C0 = cf(0, 0.5, 0)
				w.C1 = att and att.CFrame or cf(0, -handle.Size[2] / 2, 0)
				w.Parent = handle
				handle.CanCollide = false
				handle.Anchored = false
			end
		end
	end)

	-- Seats ---------------------------------------------------------------------------------
	local stoodAt = -10
	local function sit(seat, humanoid)
		local st, hs = state[seat], state[humanoid]
		if not isPlayers(humanoid) or not charState.alive or st.occupant or hs.seat or st.props.Disabled then
			return
		end
		st.occupant, hs.seat = humanoid, seat
		CHAR("sit", st.partId, flat(cf(0, seat.Size[2] / 2 + 2, 0)))
		propChanged(seat, st, "Occupant")
		propChanged(humanoid, hs, "SeatPart")
		propChanged(humanoid, hs, "Sit")
		fireIf(hs, "Seated", true, seat)
	end
	local function leave(humanoid)
		local hs = state[humanoid]
		local seat = hs.seat
		if seat then
			hs.seat = nil
			stoodAt = CLOCK()
			state[seat].occupant = nil
			if state[seat].cls.name == "VehicleSeat" then
				seat.ThrottleFloat, seat.SteerFloat = 0, 0
			end
			propChanged(seat, state[seat], "Occupant")
			propChanged(humanoid, hs, "SeatPart")
			propChanged(humanoid, hs, "Sit")
			fireIf(hs, "Seated", false, nil)
		end
	end
	for _, name in { "Seat", "VehicleSeat" } do
		local cls = classes[name]
		cls.props.Occupant = { readonly = true, get = function(inst, st)
			return st.occupant
		end }
		cls.methods.Sit = function(self, humanoid)
			sit(self, humanoid)
		end
	end
	local vs = classes.VehicleSeat.props
	for whole, part in { Throttle = "ThrottleFloat", Steer = "SteerFloat" } do
		vs[part] = { kind = "number", noRender = true, default = function()
			return 0
		end }
		vs[whole] = { kind = "number", noRender = true, get = function(inst, st)
			return math.sign(math.round(st.props[part] or 0))
		end, set = function(inst, st, v)
			st.props[part] = v
		end }
	end
	table.insert(hooks.frame, function(now)
		local c = charState
		if not c or not c.info then
			return
		end
		local seat = state[c.humanoid].seat
		if seat and (not c.alive or c.info[10] ~= state[seat].partId) and now - (state[seat].satAt or 0) > 0.2 then
			leave(c.humanoid)
		elseif seat and state[seat].cls.name == "VehicleSeat" then
			local look = seat.CFrame.LookVector
			local flatLook = v3(look[1], 0, look[3])
			if flatLook.Magnitude > 0.1 then
				flatLook = flatLook.Unit
				local move = v3(c.info[2], 0, c.info[3])
				for prop, v in { ThrottleFloat = move:Dot(flatLook), SteerFloat = move:Dot(flatLook:Cross(v3(0, 1, 0))) } do
					v = math.round(v * 10) / 10
					if seat[prop] ~= v then
						seat[prop] = v
						propChanged(seat, state[seat], prop == "SteerFloat" and "Steer" or "Throttle")
					end
				end
			end
		end
	end)

	-- called for both parts whenever two start touching
	hooks.touched = function(a, b)
		local sa, sb = state[a], state[b]
		if not sb.charRole or not charState or not charState.alive then
			return
		end
		fireIf(state[charState.humanoid], "Touched", a, b)
		if (sa.cls.name == "Seat" or sa.cls.name == "VehicleSeat") and CLOCK() - stoodAt > 1.5 then
			sa.satAt = CLOCK()
			sit(a, charState.humanoid)
			return
		end
		local parent = sa.Parent
		if parent and isA(state[parent].cls, "Tool") and sa.Name == "Handle" and state[parent].Parent == workspaceProxy and not toolOf(charState.model) then
			charState.humanoid:EquipTool(parent)
		elseif sa.cls.name == "SpawnLocation" and a.AllowTeamChangeOnTouch and localPlayer and not a.Neutral then
			for _, team in services.Teams:GetTeams() do
				if team.TeamColor == a.TeamColor and localPlayer.Team ~= team then
					localPlayer.Team = team
				end
			end
		end
	end

	-- Explosions ----------------------------------------------------------------------------
	table.insert(hooks.tree, function(inst)
		local st = state[inst]
		if st.cls.name ~= "Explosion" or st.gone or not inWorkspace(inst) then
			return
		end
		st.gone = true
		task.defer(function()
			local at, radius, pressure = inst.Position, inst.BlastRadius, inst.BlastPressure
			GUI("burst", table.concat({ num(at[1]), num(at[2]), num(at[3]), num(radius), inst.Visible and 1 or 0 }, "\t"))
			local hurt = {}
			for _, p in workspaceProxy:GetPartBoundsInRadius(at, radius) do
				local ps = state[p]
				local d = p.Position - at
				local distance = d.Magnitude
				if p ~= terrain then
					if inst.DestroyJointRadiusPercent > 0 and distance <= radius * inst.DestroyJointRadiusPercent then
						local model = p:FindFirstAncestorWhichIsA("Model")
						local humanoid = model and model:FindFirstChildOfClass("Humanoid")
						if humanoid then
							if not model:FindFirstChildOfClass("ForceField") then
								hurt[humanoid] = true
							end
						elseif not ps.props.Anchored then
							p:BreakJoints()
						end
					end
					if not ps.props.Anchored and pressure > 0 then
						local push = distance > 0.01 and d.Unit or v3(0, 1, 0)
						local s = p.Size
						local area = (s[1] * s[2] + s[2] * s[3] + s[1] * s[3]) / 3
						p:ApplyImpulse((push + v3(0, 0.3, 0)) * math.min(pressure * area / 9000, 150 * ownMass(ps)))
					end
				end
				fireIf(st, "Hit", p, distance)
			end
			for humanoid in hurt do
				humanoid.Health = 0
			end
			if inst.ExplosionType == Enum.ExplosionType.Craters then
				CHAR("terrainball", at[1], at[2], at[3], radius / 2, 1792)
			end
			task.delay(1.5, function()
				inst:Destroy()
			end)
		end)
	end)

	-- Pathfinding ---------------------------------------------------------------------------
	defineClass("PathfindingService", "Instance", {
		creatable = false,
		methods = {
			CreatePath = function(self, settings)
				local path = newInstance("Path")
				state[path].settings = settings or {}
				return path
			end,
			FindPathAsync = function(self, a, b)
				local path = self:CreatePath()
				path:ComputeAsync(a, b)
				return path
			end,
		},
	})
	defineClass("Path", "Instance", {
		creatable = false,
		events = { Blocked = true, Unblocked = true },
		props = { Status = { readonly = true, get = function(inst, st)
			return st.status or Enum.PathStatus.NoPath
		end } },
		methods = {
			ComputeAsync = function(self, a, b)
				local st = state[self]
				local s = st.settings or {}
				st.points = {}
				if not IS3D then
					error("Pathfinding needs the 3D Workspace", 2)
				end
				flushJoints()
				local spacing = s.WaypointSpacing or 4
				local r = CHAR("path", a[1], a[2], a[3], b[1], b[2], b[3], s.AgentRadius or 2, s.AgentHeight or 5, s.AgentCanJump ~= false and 1 or 0, math.min(spacing, 1e6))
				for i = 1, #r, 4 do
					table.insert(st.points, PathWaypoint.new(v3(r[i], r[i + 1], r[i + 2]), r[i + 3] == 1 and Enum.PathWaypointAction.Jump or Enum.PathWaypointAction.Walk))
				end
				st.status = #st.points > 0 and Enum.PathStatus.Success or Enum.PathStatus.NoPath
			end,
			GetWaypoints = function(self)
				return table.clone(state[self].points or {})
			end,
			CheckOcclusionAsync = function(self, start)
				local points = state[self].points or {}
				for i = start, #points - 1 do
					local a, b = points[i].Position + v3(0, 2, 0), points[i + 1].Position + v3(0, 2, 0)
					local hit = workspaceProxy:Raycast(a, b - a)
					if hit and hit.Instance.CanCollide and not state[hit.Instance].charRole then
						return i
					end
				end
				return -1
			end,
		},
	})

	-- Teams ---------------------------------------------------------------------------------
	local teams = services.Teams
	classes.Teams.methods.GetTeams = function(self)
		local out = {}
		for _, c in state[self].children do
			if state[c].cls.name == "Team" then
				table.insert(out, c)
			end
		end
		return out
	end
	classes.Team.methods.GetPlayers = function(self)
		local out = {}
		for _, p in players:GetPlayers() do
			if p.Team == self then
				table.insert(out, p)
			end
		end
		return out
	end
	defineClass("Player", "Instance", {
		props = {
			Team = { kind = "Instance", set = function(inst, st, team)
				local old = st.props.Team
				if old == team then
					return
				end
				st.props.Team = team
				if old then
					fireIf(state[old], "PlayerRemoved", inst)
				end
				if team then
					fireIf(state[team], "PlayerAdded", inst)
				end
			end },
			TeamColor = { kind = "BrickColor", get = function(inst, st)
				return st.props.Team and st.props.Team.TeamColor or BrickColor.new("White")
			end, set = function(inst, st, color)
				for _, team in teams:GetTeams() do
					if team.TeamColor == color then
						inst.Team = team
					end
				end
			end },
			Neutral = { kind = "boolean", get = function(inst, st)
				return st.props.Team == nil
			end, set = function(inst, st, v)
				if v then
					inst.Team = nil
				end
			end },
		},
		methods = {
			ClearCharacterAppearance = function() end,
			HasAppearanceLoaded = function()
				return true
			end,
			GetNetworkPing = function()
				return 0.05
			end,
			DistanceFromCharacter = function(self, at)
				local c = self.Character
				local root = c and c:FindFirstChild("HumanoidRootPart")
				return root and (root.Position - at).Magnitude or 0
			end,
			IsInGroup = function()
				return false
			end,
			IsInGroupAsync = function()
				return false
			end,
			GetRankInGroup = function()
				return 0
			end,
			GetRoleInGroup = function()
				return "Guest"
			end,
			IsFriendsWith = function()
				return false
			end,
		},
	})
	hooks.joined = function(player)
		local best
		for _, team in teams:GetTeams() do
			if team.AutoAssignable and (not best or #team:GetPlayers() < #best:GetPlayers()) then
				best = team
			end
		end
		if best and not player.Team then
			player.Team = best
		end
	end
	hooks.canSpawn = function(player, spot)
		if spot.Enabled == false then
			return false
		end
		return spot.Neutral or player.Team ~= nil and player.Team.TeamColor == spot.TeamColor
	end
	hooks.spawned = function(player, model)
		-- the joints every R6 character has, so scripts can find them
		local torso = model:FindFirstChild("Torso")
		for name, joint in JOINTS do
			local j = newInstance("Motor6D")
			state[j].Name = joint
			state[j].props.Part0 = name == "Torso" and model:FindFirstChild("HumanoidRootPart") or torso
			state[j].props.Part1 = model:FindFirstChild(name)
			setParent(j, name == "Torso" and model:FindFirstChild("HumanoidRootPart") or torso)
		end
		for _, child in model:GetChildren() do
			if state[child].charRole then
				state[child].jointed = true
			end
		end
		local animator = newInstance("Animator")
		setParent(animator, model:FindFirstChildOfClass("Humanoid"))
		-- a fresh backpack, filled from StarterPack
		local pack = backpack()
		if pack then
			pack:ClearAllChildren()
			for _, from in { services.StarterPack, player:FindFirstChild("StarterGear") } do
				for _, c in from and state[from].children or {} do
					local copy = c:Clone()
					setParent(copy, pack)
					runLocalScriptsIn(copy)
				end
			end
		end
	end

	-- Things that need Roblox's servers -----------------------------------------------------
	local toldAnimations = false
	local function loadAnimation(self, animation)
		if not toldAnimations then
			toldAnimations = true
			OUT(3, "Animations are stored on Roblox, so they don't play in Codr. The script carries on as if they did.")
		end
		local track, st = newInstance("AnimationTrack")
		st.Name = animation and animation.Name or "Animation"
		st.props.Animation = animation
		return track
	end
	classes.Animator.methods.LoadAnimation = loadAnimation
	classes.Humanoid.methods.LoadAnimation = loadAnimation
	classes.AnimationController.methods.LoadAnimation = loadAnimation
	defineClass("AnimationTrack", "Instance", {
		creatable = false,
		props = {
			IsPlaying = { readonly = true, get = function(inst, st)
				return st.playing == true
			end },
			Length = { readonly = true, get = function()
				return 1
			end },
			Speed = { readonly = true, get = function(inst, st)
				return st.speed or 1
			end },
		},
		methods = {
			Play = function(self, fade, weight, speed)
				local st = state[self]
				st.playing, st.speed = true, speed or st.speed or 1
				local token = {}
				st.token = token
				if not self.Looped then
					task.delay(1 / math.max(st.speed, 0.01), function()
						if st.token == token then
							self:Stop()
							fireIf(st, "Ended")
						end
					end)
				end
			end,
			Stop = function(self)
				local st = state[self]
				if st.playing then
					st.playing, st.token = false, nil
					fireIf(st, "Stopped")
				end
			end,
			AdjustSpeed = function(self, v)
				state[self].speed = v
			end,
			AdjustWeight = function() end,
			GetMarkerReachedSignal = function(self, name)
				return newSignal("MarkerReached")
			end,
			GetTimeOfKeyframe = function()
				return 0
			end,
		},
	})
end)()
