
------------------------------------------------------------------------------------------
-- stage.luau: what you see and hear. Effects, lights, meshes, lighting, camera and sound are
-- described to the app as lines of text; SceneRenderer.kt and SoundPlayer.kt do the rest.
------------------------------------------------------------------------------------------
;(function()
	local function join(...)
		return table.concat({ ... }, "\t")
	end
	local function n3(v)
		return num(v[1]) .. "," .. num(v[2]) .. "," .. num(v[3])
	end
	local function frame(c)
		local out = { flat(c) }
		for i, v in out do
			out[i] = num(v)
		end
		return table.concat(out, ",")
	end
	local function numbers(seq)
		local out = {}
		for _, k in seq.Keypoints do
			table.insert(out, num(k.Time) .. ":" .. num(k.Value) .. ":" .. num(k.Envelope or 0))
		end
		return table.concat(out, ";")
	end
	local function colors(seq)
		local out = {}
		for _, k in seq.Keypoints do
			table.insert(out, num(k.Time) .. ":" .. num(k.Value[1]) .. ":" .. num(k.Value[2]) .. ":" .. num(k.Value[3]))
		end
		return table.concat(out, ";")
	end
	local function flag(v)
		return v and 1 or 0
	end
	-- published defaults don't cover these
	local function default(class, values)
		for k, v in values do
			local p = classes[class].props[k]
			if p then
				p.default = function()
					return v
				end
			end
		end
	end
	default("ParticleEmitter", { Enabled = true, Size = NumberSequence.new(1), Transparency = NumberSequence.new(0), Color = ColorSequence.new(c3(1, 1, 1)), Lifetime = NumberRange.new(5, 10), Speed = NumberRange.new(5, 5), Rate = 20, Rotation = NumberRange.new(0, 0), RotSpeed = NumberRange.new(0, 0), SpreadAngle = Vector2.new(0, 0), Acceleration = v3(0, 0, 0), EmissionDirection = Enum.NormalId.Top, Texture = "rbxasset://textures/particles/sparkles_main.dds" })
	default("Fire", { Enabled = true, Heat = 9, Size = 5, Color = c3(236 / 255, 139 / 255, 70 / 255), SecondaryColor = c3(139 / 255, 80 / 255, 55 / 255) })
	default("Smoke", { Enabled = true, Opacity = 0.5, RiseVelocity = 1, Size = 1, Color = c3(1, 1, 1) })
	default("Sparkles", { Enabled = true, SparkleColor = c3(144 / 255, 25 / 255, 1) })
	default("Beam", { Enabled = true, Width0 = 1, Width1 = 1, Segments = 10, Color = ColorSequence.new(c3(1, 1, 1)), Transparency = NumberSequence.new(0.5) })
	default("Trail", { Enabled = true, Lifetime = 2, Color = ColorSequence.new(c3(1, 1, 1)), Transparency = NumberSequence.new(0.5) })
	default("PointLight", { Range = 8 })
	default("SpotLight", { Range = 16, Angle = 90 })
	default("SurfaceLight", { Range = 16, Angle = 90 })
	default("Highlight", { Enabled = true, FillColor = c3(1, 0, 0), FillTransparency = 0.5, OutlineColor = c3(1, 1, 1), OutlineTransparency = 0 })
	default("SelectionBox", { Color3 = c3(0.05, 0.41, 0.67), LineThickness = 0.15, Visible = true })
	default("ForceField", { Visible = true })
	default("Decal", { Color3 = c3(1, 1, 1), Transparency = 0 })
	default("Sound", { Volume = 0.5, PlaybackSpeed = 1 })
	default("Lighting", { Brightness = 2, ClockTime = 14, Ambient = c3(0.54, 0.54, 0.54), OutdoorAmbient = c3(0.5, 0.5, 0.5), FogColor = c3(0.75, 0.75, 0.75), FogStart = 0, FogEnd = 100000, GlobalShadows = true, ExposureCompensation = 0 })
	default("ColorCorrectionEffect", { Brightness = 0, Contrast = 0, Saturation = 0, TintColor = c3(1, 1, 1) })
	default("Atmosphere", { Density = 0.395, Offset = 0, Color = c3(0.78, 0.78, 0.78), Decay = c3(0.36, 0.24, 0.05), Glare = 0, Haze = 0 })

	-- the part something is in, and where it is in that part; volume is true for a whole part
	local function home(inst)
		local parent = state[inst].Parent
		if not parent then
			return nil
		end
		local ps = state[parent]
		if ps.partId then
			return ps.partId, cf(0, 0, 0), true
		elseif isA(ps.cls, "Attachment") and ps.Parent and state[ps.Parent].partId then
			return state[ps.Parent].partId, parent.CFrame, false
		end
		return nil
	end
	local function attachment(att)
		if att and kindOf[att] == "Instance" and state[att].Parent and state[state[att].Parent].partId then
			return state[state[att].Parent].partId, att.CFrame
		end
		return nil
	end
	local function particles(inst, part, at, volume, p)
		return join(guiId(inst), "P", part, frame(at), flag(volume), flag(p.on), num(p.rate), num(p.life[1]), num(p.life[2]), num(p.speed[1]), num(p.speed[2]), num(p.spread[1]), num(p.spread[2]), n3(p.accel), num(p.drag or 0), p.size, p.fade, p.color, num(p.glow or 0), p.dir or 1, num(p.spin and p.spin[1] or 0), num(p.spin and p.spin[2] or 0), flag(p.locked), p.look)
	end
	local DESCRIBE = {}
	DESCRIBE.ParticleEmitter = function(e)
		local part, at, volume = home(e)
		if not part then
			return nil
		end
		return particles(e, part, at, volume, {
			on = e.Enabled, rate = e.Rate, life = { e.Lifetime.Min, e.Lifetime.Max }, speed = { e.Speed.Min, e.Speed.Max },
			spread = { e.SpreadAngle.X, e.SpreadAngle.Y }, accel = e.Acceleration, drag = e.Drag, size = numbers(e.Size), fade = numbers(e.Transparency),
			color = colors(e.Color), glow = e.LightEmission, dir = e.EmissionDirection.Value, spin = { e.RotSpeed.Min, e.RotSpeed.Max }, locked = e.LockedToPart, look = clean(e.Texture),
		})
	end
	DESCRIBE.Fire = function(f)
		local part, at = home(f)
		if not part then
			return nil
		end
		local s = f.Size
		return particles(f, part, at, false, {
			on = f.Enabled, rate = 45, life = { 0.5, 1.1 }, speed = { f.Heat * 0.5, f.Heat * 0.9 }, spread = { 12, 12 }, accel = v3(0, f.Heat * 0.3, 0),
			size = "0:" .. num(s * 0.35) .. ":0.3;0.3:" .. num(s * 0.45) .. ":0.3;1:" .. num(s * 0.05) .. ":0", fade = "0:0.3:0;0.6:0.45:0;1:1:0",
			color = colors(ColorSequence.new(f.Color, f.SecondaryColor)), glow = 1, look = "fire",
		})
	end
	DESCRIBE.Smoke = function(f)
		local part, at = home(f)
		if not part then
			return nil
		end
		local s = f.Size
		return particles(f, part, at, false, {
			on = f.Enabled, rate = 14, life = { 2.5, 4 }, speed = { f.RiseVelocity, f.RiseVelocity * 1.4 }, spread = { 14, 14 }, accel = v3(0, 0.4, 0),
			size = "0:" .. num(0.8 + s) .. ":0.3;1:" .. num(2.5 + s * 3) .. ":0.6", fade = "0:" .. num(1 - f.Opacity * 0.7) .. ":0;1:1:0", color = colors(ColorSequence.new(f.Color)), look = "smoke", spin = { -20, 20 },
		})
	end
	DESCRIBE.Sparkles = function(f)
		local part, at = home(f)
		if not part then
			return nil
		end
		return particles(f, part, at, true, {
			on = f.Enabled, rate = 25, life = { 0.6, 1.4 }, speed = { 3, 7 }, spread = { 180, 180 }, accel = v3(0, -6, 0), size = "0:0.5:0.2;1:0.1:0", fade = "0:0:0;0.7:0.1:0;1:1:0",
			color = colors(ColorSequence.new(f.SparkleColor)), glow = 1, look = "sparkle", spin = { -180, 180 },
		})
	end
	DESCRIBE.Beam = function(b)
		local p0, c0 = attachment(b.Attachment0)
		local p1, c1 = attachment(b.Attachment1)
		if not (p0 and p1) or not b.Enabled then
			return nil
		end
		return join(guiId(b), "B", p0, frame(c0), p1, frame(c1), num(b.Width0), num(b.Width1), num(b.CurveSize0), num(b.CurveSize1), b.Segments, colors(b.Color), numbers(b.Transparency), num(b.LightEmission), flag(b.FaceCamera))
	end
	DESCRIBE.Trail = function(t)
		local p0, c0 = attachment(t.Attachment0)
		local p1, c1 = attachment(t.Attachment1)
		if not (p0 and p1) then
			return nil
		end
		return join(guiId(t), "T", p0, frame(c0), p1, frame(c1), num(t.Lifetime), colors(t.Color), numbers(t.Transparency), num(t.LightEmission), flag(t.Enabled))
	end
	local function light(kind)
		return function(l)
			local part, at = home(l)
			if not part or not l.Enabled then
				return nil
			end
			local dir = v3(0, 0, 0)
			if kind > 0 then
				local face = l.Face
				dir = Vector3.fromNormalId(face)
				if kind == 2 then
					at = cf(0, 0, 0) + dir * (partById[part].Size / 2)
				end
			end
			return join(guiId(l), "L", part, n3(at.Position), kind, n3(dir), num(l.Range), num(kind > 0 and l.Angle or 360), num(l.Brightness), n3(l.Color))
		end
	end
	DESCRIBE.PointLight = light(0)
	DESCRIBE.SpotLight = light(1)
	DESCRIBE.SurfaceLight = light(2)
	local function partIds(target)
		local ids = {}
		if target and kindOf[target] == "Instance" then
			if state[target].partId then
				table.insert(ids, state[target].partId)
			end
			for _, d in target:GetDescendants() do
				if state[d].partId and d.Transparency < 1 then
					table.insert(ids, state[d].partId)
				end
			end
		end
		return table.concat(ids, ",")
	end
	DESCRIBE.Highlight = function(h)
		if not h.Enabled then
			return nil
		end
		return join(guiId(h), "H", partIds(h.Adornee or h.Parent), n3(h.FillColor), num(h.FillTransparency), n3(h.OutlineColor), num(h.OutlineTransparency))
	end
	DESCRIBE.SelectionBox = function(h)
		if not h.Visible then
			return nil
		end
		return join(guiId(h), "H", partIds(h.Adornee or h.Parent), "0,0,0", 1, n3(h.Color3), num(h.Transparency))
	end
	DESCRIBE.ForceField = function(f)
		if not f.Visible or not f.Parent or f.Parent == workspaceProxy then
			return nil
		end
		return join(guiId(f), "H", partIds(f.Parent), "0.45,0.7,1", 0.65, "0.7,0.85,1", 0.2)
	end
	local function meshLine(inst, part, kind, scale, offset, mesh, texture, tint)
		return join(guiId(inst), "M", part, kind, n3(scale), n3(offset), clean(mesh), clean(texture), n3(tint))
	end
	DESCRIBE.SpecialMesh = function(m)
		local part = m.Parent and state[m.Parent].partId
		return part and meshLine(m, part, m.MeshType.Name, m.Scale, m.Offset, m.MeshId, m.TextureId, m.VertexColor)
	end
	DESCRIBE.BlockMesh = function(m)
		local part = m.Parent and state[m.Parent].partId
		return part and meshLine(m, part, "Brick", m.Scale, m.Offset, "", "", m.VertexColor)
	end
	DESCRIBE.CylinderMesh = function(m)
		local part = m.Parent and state[m.Parent].partId
		return part and meshLine(m, part, "Cylinder", m.Scale, m.Offset, "", "", m.VertexColor)
	end
	DESCRIBE.MeshPart = function(m)
		local id = m.MeshId
		return id ~= "" and meshLine(m, state[m].partId, "MeshPart", v3(1, 1, 1), v3(0, 0, 0), id, m.TextureID, v3(1, 1, 1)) or nil
	end
	local function picture(d)
		local part = d.Parent and state[d.Parent].partId
		local tile = state[d].cls.name == "Texture"
		return part and join(guiId(d), "D", part, d.Face.Value, n3(d.Color3), num(d.Transparency), clean(d.Texture), tile and num(d.StudsPerTileU) or 0, tile and num(d.StudsPerTileV) or 0) or nil
	end
	DESCRIBE.Decal = picture
	DESCRIBE.Texture = picture
	-- MeshParts with an address need their address to arrive from place files and scripts alike
	classes.MeshPart.props.MeshId = { kind = "string", loose = true, default = function()
		return ""
	end }
	classes.MeshPart.props.TextureID = { kind = "string", loose = true, default = function()
		return ""
	end }

	local shown = {} -- effects in the workspace
	local changed, lastText, lastSent = false, "", 0
	table.insert(hooks.tree, function(inst)
		local st = state[inst]
		if DESCRIBE[st.cls.name] then
			shown[inst] = not st.destroyed and inWorkspace(inst) or nil
			changed = true
		elseif next(shown) then
			changed = true
		end
	end)
	table.insert(hooks.prop, function(inst, st, k)
		if DESCRIBE[st.cls.name] or isA(st.cls, "Attachment") then
			changed = true
		end
	end)
	classes.ParticleEmitter.methods.Emit = function(self, n)
		changed, lastSent = true, 0
		state[self].emit = (state[self].emit or 0) + (n or 16)
	end
	classes.ParticleEmitter.methods.Clear = function(self)
		GUI("emit", guiId(self) .. "\t-1")
	end
	classes.Trail.methods.Clear = classes.ParticleEmitter.methods.Clear

	-- Lighting ------------------------------------------------------------------------------
	local lighting = services.Lighting
	local lp = classes.Lighting.props
	lp.TimeOfDay = { kind = "string", get = function(inst)
		local t = inst.ClockTime
		return string.format("%02d:%02d:%02d", t // 1, t * 60 % 60, t * 3600 % 60)
	end, set = function(inst, st, v)
		local h, m, s = string.match(v, "^(%d+):?(%d*):?(%d*)")
		if h then
			st.props.ClockTime = (tonumber(h) + (tonumber(m) or 0) / 60 + (tonumber(s) or 0) / 3600) % 24
		end
	end }
	classes.Lighting.methods.GetMinutesAfterMidnight = function(self)
		return self.ClockTime * 60
	end
	classes.Lighting.methods.SetMinutesAfterMidnight = function(self, m)
		self.ClockTime = m / 60 % 24
	end
	local function sun(self)
		local a = (self.ClockTime - 6) / 12 * math.pi
		return v3(math.cos(a), math.sin(a), 0.35).Unit
	end
	classes.Lighting.methods.GetSunDirection = sun
	classes.Lighting.methods.GetMoonDirection = function(self)
		return -sun(self)
	end
	local lastLighting
	local function sendLighting()
		local l = lighting
		local cc = { 0, 0, 0, 1, 1, 1 }
		local fogColor, fogStart, fogEnd, blur = l.FogColor, l.FogStart, l.FogEnd, 0
		for _, c in state[l].children do
			local cls = state[c].cls.name
			if cls == "ColorCorrectionEffect" and c.Enabled then
				local t = c.TintColor
				cc = { cc[1] + c.Brightness, cc[2] + c.Contrast, cc[3] + c.Saturation, cc[4] * t[1], cc[5] * t[2], cc[6] * t[3] }
			elseif cls == "Atmosphere" and fogEnd > 5000 then
				fogColor, fogStart, fogEnd = c.Color, 0, math.clamp(900 / math.max(c.Density + c.Haze * 0.1, 0.02), 200, 5000)
			end
		end
		for i, v in cc do
			cc[i] = num(v)
		end
		local text = join(num(l.ClockTime), n3(sun(l)), num(l.Brightness), n3(l.Ambient), n3(l.OutdoorAmbient), n3(fogColor), num(fogStart), num(fogEnd), num(l.ExposureCompensation), table.concat(cc, ","))
		if text ~= lastLighting then
			lastLighting = text
			GUI("lighting", text)
		end
	end

	-- Camera --------------------------------------------------------------------------------
	local camera, cameraState = newInstance("Camera")
	cameraState.Name = "Camera"
	setParent(camera, workspaceProxy)
	workspaceProxy.CurrentCamera = camera
	cameraState.props.CFrame = CFrame.lookAt(v3(0, 20, 30), v3(0, 4, 0))
	local view = Vector2.new(400, 800)
	default("Camera", { FieldOfView = 70, CameraType = Enum.CameraType.Custom })
	cameraState.props.FieldOfView, cameraState.props.CameraType = 55, Enum.CameraType.Custom
	local cp = classes.Camera.props
	cp.CFrame = { kind = "CFrame" }
	cp.ViewportSize = { readonly = true, get = function()
		return view
	end }
	cp.CoordinateFrame = { kind = "CFrame", get = function(inst)
		return inst.CFrame
	end, set = function(inst, st, v)
		st.props.CFrame = v
	end }
	local function project(p)
		local l = camera.CFrame:PointToObjectSpace(p)
		local tall = math.tan(math.rad(camera.FieldOfView) / 2)
		local depth = -l[3]
		local d = math.max(math.abs(depth), 1e-3)
		local x = view.X / 2 + l[1] / d / tall * view.Y / 2
		local y = view.Y / 2 - l[2] / d / tall * view.Y / 2
		return v3(x, y, depth), depth > 0 and x >= 0 and x <= view.X and y >= 0 and y <= view.Y
	end
	local function ray(_, x, y, depth)
		local c = camera.CFrame
		local tall = math.tan(math.rad(camera.FieldOfView) / 2)
		local dir = c:VectorToWorldSpace(v3((x - view.X / 2) / (view.Y / 2) * tall, -(y - view.Y / 2) / (view.Y / 2) * tall, -1)).Unit
		return Ray.new(c.Position + dir * (depth or 0), dir)
	end
	defineClass("Camera", "PVInstance", {
		methods = {
			WorldToViewportPoint = function(self, p)
				return project(p)
			end,
			WorldToScreenPoint = function(self, p)
				return project(p)
			end,
			ViewportPointToRay = ray,
			ScreenPointToRay = ray,
			GetPivot = function(self)
				return self.CFrame
			end,
			PivotTo = function(self, c)
				if typeof(c) ~= "CFrame" then error("PivotTo needs a CFrame, not " .. typeof(c), 2) end
				self.CFrame = c
			end,
			GetRenderCFrame = function(self)
				return self.CFrame
			end,
		},
	})
	hooks.cameraRay = ray
	local lastCamera
	local function sendCamera()
		local kind = camera.CameraType.Name
		local text
		if kind == "Scriptable" or kind == "Fixed" then
			text = join("script", num(camera.FieldOfView), frame(camera.CFrame))
		else
			local subject = camera.CameraSubject
			local id = ""
			if subject and kindOf[subject] == "Instance" and state[subject].partId and not state[subject].charRole then
				id = state[subject].partId
			end
			local first = localPlayer and localPlayer.CameraMode == Enum.CameraMode.LockFirstPerson
			text = join("follow", num(camera.FieldOfView), id, flag(first), localPlayer and num(localPlayer.CameraMinZoomDistance) or 0.5, localPlayer and num(math.min(localPlayer.CameraMaxZoomDistance, 400)) or 400)
		end
		if text ~= lastCamera then
			lastCamera = text
			GUI("camera", text)
		end
	end
	local CAMERA_RULES = { CameraMode = Enum.CameraMode.Classic, CameraMinZoomDistance = 0.5, CameraMaxZoomDistance = 128 }
	default("Player", CAMERA_RULES)
	default("StarterPlayer", CAMERA_RULES)
	hooks.firstSpawn = { function(player)
		for k in CAMERA_RULES do
			if state[player].props[k] == nil or state[player].props[k] == CAMERA_RULES[k] then
				player[k] = services.StarterPlayer[k]
			end
		end
	end }
	hooks.event.view = function(text)
		local v = {}
		for n in string.gmatch(text, "%S+") do
			table.insert(v, tonumber(n) or 0)
		end
		if #v >= 14 then
			local size = Vector2.new(v[1], v[2])
			if size ~= view then
				view = size
				hooks.viewSize = size
				propChanged(camera, cameraState, "ViewportSize")
				if hooks.resized then
					hooks.resized()
				end
			end
			local kind = camera.CameraType.Name
			if kind ~= "Scriptable" and kind ~= "Fixed" then
				cameraState.props.CFrame = cf(v[3], v[4], v[5], { v[6], v[7], v[8], v[9], v[10], v[11], v[12], v[13], v[14] })
				propChanged(camera, cameraState, "CFrame")
			end
		end
	end

	-- Sound ---------------------------------------------------------------------------------
	-- Files on Roblox need the player's own key to download, so the app has a few sounds of its own.
	local BUILT_IN = {
		electronicpingshort = "ping", ["electronicpingshort.wav"] = "ping", ["bass.wav"] = "bass", ["bass.mp3"] = "bass", ["swordslash.wav"] = "slash", ["swordlunge.wav"] = "lunge",
		["unsheath.wav"] = "unsheath", ["uuhhh.mp3"] = "oof", ["uuhhh.wav"] = "oof", ["button.wav"] = "button", ["clickfast.wav"] = "click", ["snap.mp3"] = "snap", ["snap.wav"] = "snap",
		["collide.wav"] = "thud", ["explosion.wav"] = "boom", ["rocket shot.wav"] = "launch", ["rocket whoosh 01.wav"] = "whoosh", ["victory.wav"] = "victory", ["splat.wav"] = "splat",
		["hit.wav"] = "hit", ["switch.wav"] = "click", ["action_jump.mp3"] = "jump", ["action_get_up.mp3"] = "click", ["impact_water.mp3"] = "splash",
	}
	local LENGTHS = { ping = 0.35, bass = 0.7, slash = 0.25, lunge = 0.35, unsheath = 0.5, oof = 0.35, button = 0.12, click = 0.06, snap = 0.08, thud = 0.25, boom = 1.4, launch = 0.6, whoosh = 0.8, victory = 1.3, splat = 0.3, hit = 0.15, jump = 0.25, splash = 0.6, tune = 4 }
	local toldSounds = false
	local function soundName(id)
		local file = string.lower(string.match(id, "([^/\\]+)$") or "")
		if string.find(id, "^rbxasset://") then
			return BUILT_IN[file] or "ping"
		end
		return string.match(id, "(%d+)") and "asset " .. string.match(id, "(%d+)") or ""
	end
	local function soundHome(inst)
		return home(inst) or -1
	end
	local function soundLength(st)
		return st.length or LENGTHS[soundName(st.props.SoundId or "")] or 1
	end
	local function send(inst, action)
		local group = inst.SoundGroup
		local volume = inst.Volume * (group and group.Volume or 1)
		GUI("sound", join(guiId(inst), action, soundName(inst.SoundId), num(volume), num(inst.PlaybackSpeed), flag(inst.Looped), soundHome(inst), num(inst.RollOffMinDistance), num(inst.RollOffMaxDistance), num(state[inst].from or 0)))
	end
	local function now(st)
		return st.playing and (CLOCK() - st.startedAt) * st.props.PlaybackSpeed + (st.from or 0) or st.from or 0
	end
	local function finish(inst, st)
		local token = {}
		st.token = token
		local wait = (soundLength(st) - (st.from or 0)) / math.max(st.props.PlaybackSpeed, 0.01)
		task.delay(math.max(wait, 0.02), function()
			if st.token ~= token or not st.playing then
				return
			end
			if inst.Looped then
				st.from, st.startedAt = 0, CLOCK()
				fireIf(st, "DidLoop", inst.SoundId, 1)
				finish(inst, st)
			else
				st.playing, st.from = false, 0
				fireIf(st, "Ended", inst.SoundId)
			end
		end)
	end
	local function play(inst, st, from)
		if inst.SoundId == "" then
			return
		end
		st.playing, st.from, st.startedAt = true, from, CLOCK()
		send(inst, "play")
		finish(inst, st)
	end
	defineClass("Sound", "Instance", {
		events = { Ended = true, Played = true, Stopped = true, Paused = true, Resumed = true, DidLoop = true, Loaded = true },
		props = {
			SoundId = { kind = "string", loose = true, default = function()
				return ""
			end },
			RollOffMinDistance = { kind = "number", default = function()
				return 10
			end },
			RollOffMaxDistance = { kind = "number", default = function()
				return 10000
			end },
			SoundGroup = { kind = "Instance" },
			Playing = { kind = "boolean", get = function(inst, st)
				return st.playing == true
			end, set = function(inst, st, v)
				if v then
					inst:Play()
				else
					inst:Stop()
				end
			end },
			IsPlaying = { readonly = true, get = function(inst, st)
				return st.playing == true
			end },
			IsPaused = { readonly = true, get = function(inst, st)
				return not st.playing
			end },
			IsLoaded = { readonly = true, get = function()
				return true
			end },
			TimeLength = { readonly = true, get = function(inst, st)
				return soundLength(st)
			end },
			TimePosition = { kind = "number", get = function(inst, st)
				return now(st)
			end, set = function(inst, st, v)
				st.from = v
				if st.playing then
					play(inst, st, v)
				end
			end },
			PlaybackLoudness = { readonly = true, get = function(inst, st)
				return st.playing and 200 * inst.Volume or 0
			end },
		},
		methods = {
			Play = function(self)
				local st = state[self]
				play(self, st, 0)
				fireIf(st, "Played", self.SoundId)
			end,
			Resume = function(self)
				local st = state[self]
				if not st.playing then
					play(self, st, st.from or 0)
					fireIf(st, "Resumed", self.SoundId)
				end
			end,
			Pause = function(self)
				local st = state[self]
				if st.playing then
					st.from = now(st)
					st.playing = false
					send(self, "stop")
					fireIf(st, "Paused", self.SoundId)
				end
			end,
			Stop = function(self)
				local st = state[self]
				local was = st.playing
				st.playing, st.from = false, 0
				send(self, "stop")
				if was then
					fireIf(st, "Stopped", self.SoundId)
				end
			end,
		},
	})
	classes.SoundService.methods.PlayLocalSound = function(self, sound)
		sound:Play()
	end
	hooks.event.soundlength = function(text)
		local id, seconds = string.match(text, "^(%d+) (%S+)")
		local inst = guiById[tonumber(id)]
		if inst then
			local st = state[inst]
			st.length = tonumber(seconds)
			fireIf(st, "Loaded", inst.SoundId)
			if st.playing then
				finish(inst, st)
			end
		end
	end
	hooks.event.nosound = function()
		if not toldSounds then
			toldSounds = true
			OUT(3, "That sound is stored on Roblox, so you hear a stand-in here. Add your Roblox key in Settings to let Codr download sounds and pictures.")
		end
	end
	table.insert(hooks.prop, function(inst, st, k)
		if st.cls.name == "Sound" and st.playing and (k == "Volume" or k == "PlaybackSpeed" or k == "Looped") then
			send(inst, "change")
		elseif st.cls.name == "SoundGroup" then
			for _, s in guiById do
				if state[s].playing and state[s].cls.name == "Sound" then
					send(s, "change")
				end
			end
		end
	end)
	table.insert(hooks.tree, function(inst)
		local st = state[inst]
		if st.cls.name == "Sound" then
			if st.playing and (st.destroyed or not st.Parent) then
				inst:Stop()
			elseif st.props.Playing then
				st.props.Playing = nil
				inst:Play()
			end
		end
	end)

	-- Sending it all ------------------------------------------------------------------------
	table.insert(hooks.frame, function(t)
		if t - lastSent < 1 / 30 then
			return
		end
		lastSent = t
		if changed then
			changed = false
			local lines = {}
			for inst in shown do
				if state[inst].destroyed or not inWorkspace(inst) then
					shown[inst] = nil
				else
					local ok, line = pcall(DESCRIBE[state[inst].cls.name], inst)
					if ok and line then
						table.insert(lines, line)
					end
				end
			end
			table.sort(lines)
			local text = table.concat(lines, "\n")
			if text ~= lastText then
				lastText = text
				GUI("effects", text)
			end
			for inst in shown do
				local n = state[inst].emit
				if n then
					state[inst].emit = nil
					GUI("emit", guiId(inst) .. "\t" .. n)
				end
			end
		end
		sendLighting()
		sendCamera()
	end)
end)()

-- Library functions that only Roblox adds
do
	local d = table.clone(debug)
	local category = "Script"
	function d.profilebegin(label) assert(type(label) == "string", "missing argument #1 to 'profilebegin' (string expected)") end
	function d.profileend() end
	function d.getmemorycategory() return category end
	function d.setmemorycategory(name) local old = category category = tostring(name) return old end
	function d.resetmemorycategory() category = "Script" end
	debug = table.freeze(d)

	local b = table.clone(buffer)
	for _, n in { 2, 3 } do
		if not b["readvectorf32x" .. n] then
			b["readvectorf32x" .. n] = function(buf, at)
				return Vector3.new(buffer.readf32(buf, at), buffer.readf32(buf, at + 4), if n == 3 then buffer.readf32(buf, at + 8) else 0)
			end
			b["writevectorf32x" .. n] = function(buf, at, v)
				buffer.writef32(buf, at, v.X)
				buffer.writef32(buf, at + 4, v.Y)
				if n == 3 then buffer.writef32(buf, at + 8, v.Z) end
			end
		end
	end
	buffer = table.freeze(b)

	local u = table.clone(utf8)
	-- Codes that belong to the symbol before them: accents, joiners, variation selectors, skin tones
	local function extends(c)
		return (c >= 0x300 and c <= 0x36F) or (c >= 0x1AB0 and c <= 0x1AFF) or (c >= 0x20D0 and c <= 0x20FF)
			or (c >= 0xFE00 and c <= 0xFE0F) or (c >= 0xFE20 and c <= 0xFE2F) or c == 0x200D
			or (c >= 0x1F3FB and c <= 0x1F3FF) or (c >= 0xE0020 and c <= 0xE007F)
	end
	function u.graphemes(s, i, j)
		local spans, before, flags = {}, nil, 0
		for at, c in utf8.codes(s) do
			if at >= (i or 1) and at <= (j or #s) then
				local size = #utf8.char(c)
				local flag = c >= 0x1F1E6 and c <= 0x1F1FF
				flags = if flag then flags + 1 else 0
				if #spans > 0 and (extends(c) or before == 0x200D or (flag and flags % 2 == 0) or (before == 13 and c == 10)) then
					spans[#spans][2] = at + size - 1
				else
					table.insert(spans, { at, at + size - 1 })
				end
				before = c
			end
		end
		local n = 0
		return function()
			n += 1
			if spans[n] then return spans[n][1], spans[n][2] end
			return nil
		end
	end
	utf8 = table.freeze(u)
end
