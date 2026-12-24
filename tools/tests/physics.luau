-- mode: --3d
local failures = 0
local function check(name, ok, got)
	if not ok then
		failures += 1
		print("FAILED", name, got)
	end
end
local function part(props)
	local p = Instance.new("Part")
	for k, v in props do
		p[k] = v
	end
	p.Parent = workspace
	return p
end

-- falling and landing
local box = part({ Size = Vector3.new(4, 2, 4), Position = Vector3.new(0, 8, 0), Name = "Box" })
local touched, ended
box.Touched:Connect(function(o)
	touched = o
end)
box.TouchEnded:Connect(function(o)
	ended = o
end)
task.wait(1)
check("landed", math.abs(box.Position.Y - 1) < 0.2, box.Position)
check("touched", touched == workspace.Baseplate, touched)
check("mass", box.Mass > 20, box.Mass)
box:ApplyImpulse(Vector3.new(0, box.AssemblyMass * 60, 0))
task.wait(0.1)
check("going up", box.AssemblyLinearVelocity.Y > 20, box.AssemblyLinearVelocity)
check("touch ended", ended == workspace.Baseplate, ended)

-- welds
local a = part({ Position = Vector3.new(20, 20, 0), Anchored = true })
local b = part({ Position = Vector3.new(20, 25, 0) })
local w = Instance.new("WeldConstraint")
w.Part0, w.Part1 = a, b
w.Parent = a
task.wait(0.3)
check("weld holds", math.abs(b.Position.Y - 25) < 0.01, b.Position)
a.CFrame *= CFrame.new(5, 0, 0)
check("weld follows", math.abs(b.Position.X - 25) < 0.01, b.Position)
b.Position = Vector3.new(25, 30, 0)
check("Position moves one part", math.abs(a.Position.Y - 20) < 0.01 and math.abs(b.Position.Y - 30) < 0.01, a.Position)
check("connected", #a:GetConnectedParts() == 2)
w:Destroy()
task.wait(0.3)
check("weld broken", b.Position.Y < 29.5, b.Position)

-- a hinge with a motor
local post = part({ Position = Vector3.new(40, 20, 0), Anchored = true, Size = Vector3.new(1, 1, 1), CanCollide = false })
local wheel = part({ Position = Vector3.new(40, 20, 0), Size = Vector3.new(1, 6, 6) })
local a0, a1 = Instance.new("Attachment"), Instance.new("Attachment")
a0.Parent, a1.Parent = post, wheel
local hinge = Instance.new("HingeConstraint")
hinge.Attachment0, hinge.Attachment1 = a0, a1
hinge.ActuatorType = Enum.ActuatorType.Motor
hinge.AngularVelocity = 3
hinge.MotorMaxTorque = math.huge
hinge.Parent = post
task.wait(0.5)
check("hinge turns", math.abs(wheel.AssemblyAngularVelocity.X) > 2.5, wheel.AssemblyAngularVelocity)
check("hinge holds", (wheel.Position - post.Position).Magnitude < 0.3, wheel.Position)

-- a platform that floats to a place
local plate = part({ Position = Vector3.new(60, 5, 0), Size = Vector3.new(6, 1, 6) })
local pa = Instance.new("Attachment")
pa.Parent = plate
local align = Instance.new("AlignPosition")
align.Mode = Enum.PositionAlignmentMode.OneAttachment
align.Attachment0 = pa
align.MaxForce = math.huge
align.Responsiveness = 20
align.Position = Vector3.new(60, 15, 0)
align.Parent = plate
task.wait(1)
check("align", (plate.Position - align.Position).Magnitude < 0.5, plate.Position)

-- looking around
local hit = workspace:Raycast(Vector3.new(60, 50, 0), Vector3.new(0, -100, 0))
check("ray", hit and hit.Instance == plate and hit.Normal.Y > 0.99, hit and hit.Instance)
local params = RaycastParams.new()
params.FilterDescendantsInstances = { plate }
check("ray filter", workspace:Raycast(Vector3.new(60, 50, 0), Vector3.new(0, -100, 0), params).Instance == workspace.Baseplate)
check("box query", #workspace:GetPartBoundsInBox(CFrame.new(60, 15, 0), Vector3.new(2, 2, 2)) == 1)
check("sphere cast", workspace:Spherecast(Vector3.new(60, 50, 0), 1, Vector3.new(0, -100, 0)).Instance == plate)

-- collision groups
local ps = game:GetService("PhysicsService")
ps:RegisterCollisionGroup("Ghosts")
ps:CollisionGroupSetCollidable("Ghosts", "Default", false)
local ghost = part({ Position = Vector3.new(80, 3, 0), CollisionGroup = "Ghosts" })
task.wait(0.6)
check("ghost falls through", ghost.Position.Y < -1, ghost.Position)

-- terrain
workspace.Terrain:FillBlock(CFrame.new(100, 10, 0), Vector3.new(24, 8, 24), Enum.Material.Grass)
local t = workspace:Raycast(Vector3.new(100, 40, 0), Vector3.new(0, -100, 0))
check("terrain ray", t and t.Instance == workspace.Terrain and t.Material == Enum.Material.Grass and math.abs(t.Position.Y - 14) < 0.2, t and t.Position)
local mats = workspace.Terrain:ReadVoxels(Region3.new(Vector3.new(96, 8, 0), Vector3.new(104, 12, 4)), 4)
check("voxels", mats[1][1][1] == Enum.Material.Grass and mats.Size == Vector3.new(2, 1, 1), mats[1][1][1])

-- an NPC walks round a wall
local rig = game.Players:CreateHumanoidModelFromDescription()
rig:PivotTo(CFrame.new(-40, 3, 0))
rig.Parent = workspace
part({ Anchored = true, Size = Vector3.new(1, 10, 16), Position = Vector3.new(-32, 5, 0) })
local human = rig.Humanoid
local path = game:GetService("PathfindingService"):CreatePath()
path:ComputeAsync(rig.PrimaryPart.Position, Vector3.new(-24, 3, 0))
check("path", path.Status == Enum.PathStatus.Success, path.Status)
human.WalkSpeed = 30
for _, point in path:GetWaypoints() do
	human:MoveTo(point.Position)
	human.MoveToFinished:Wait()
end
check("npc arrived", (rig.PrimaryPart.Position - Vector3.new(-24, 3, 0)).Magnitude < 2.5, rig.PrimaryPart.Position)
local died = false
human.Died:Connect(function()
	died = true
end)
local e = Instance.new("Explosion")
e.Position = rig.PrimaryPart.Position
e.Parent = workspace
task.wait(0.2)
check("explosion kills", died)

-- models keep their turn
local m = Instance.new("Model")
for i = 1, 3 do
	part({ Anchored = true, Position = Vector3.new(i * 4, 50, 0) }).Parent = m
end
m.Parent = workspace
m:PivotTo(CFrame.new(0, 60, 0) * CFrame.Angles(0, 1, 0))
local _, y = m:GetPivot():ToOrientation()
check("pivot turn", math.abs(y - 1) < 1e-3, y)
m:ScaleTo(2)
check("scale", m:GetScale() == 2 and m:GetExtentsSize().X > 20, m:GetExtentsSize())

print(failures == 0 and "all good" or failures .. " failed")
