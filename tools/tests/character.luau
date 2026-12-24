-- mode: --play
local failures = 0
local function check(name, ok, got)
	if not ok then
		failures += 1
		print("FAILED", name, got)
	end
end
local Players = game:GetService("Players")
local red = Instance.new("Team")
red.Name, red.TeamColor = "Red", BrickColor.new("Bright red")
red.Parent = game:GetService("Teams")

local sword = Instance.new("Tool")
sword.Name = "Sword"
local handle = Instance.new("Part")
handle.Name, handle.Size = "Handle", Vector3.new(1, 1, 4)
handle.Parent = sword
sword.Parent = game:GetService("StarterPack")

local player = Players.PlayerAdded:Wait()
local character = player.CharacterAdded:Wait()
local human, root = character:WaitForChild("Humanoid"), character:WaitForChild("HumanoidRootPart")
check("team", player.Team == red, player.Team)
task.wait(0.6)
check("standing", math.abs(root.Position.Y - 3) < 0.1, root.Position)
check("floor", human.FloorMaterial == Enum.Material.Plastic, human.FloorMaterial)
check("shoulder", character.Torso["Right Shoulder"].Part1 == character["Right Arm"])

-- walking to a place
local arrived
human:MoveTo(Vector3.new(16, 0, 0))
arrived = human.MoveToFinished:Wait()
check("arrived", arrived and math.abs(root.Position.X - 16) < 1.5, root.Position)

-- jumping
local states = {}
human.StateChanged:Connect(function(_, new)
	states[new.Name] = true
end)
human.Jump = true
task.wait(1)
check("states", states.Jumping and states.Freefall and states.Landed and states.Running)

-- tools
local tool = player.Backpack:FindFirstChild("Sword")
local events = {}
tool.Equipped:Connect(function()
	table.insert(events, "Equipped")
end)
tool.Unequipped:Connect(function()
	table.insert(events, "Unequipped")
end)
human:EquipTool(tool)
task.wait(0.2)
check("held", (tool.Handle.Position - character["Right Arm"].Position).Magnitude < 3, tool.Handle.Position)
local wall = Instance.new("Part")
wall.Size, wall.Anchored = Vector3.new(4, 6, 1), true
wall.CFrame = root.CFrame * CFrame.new(1.5, 0, -4)
local slashed
wall.Touched:Connect(function(p)
	slashed = slashed or p
end)
wall.Parent = workspace
task.wait(0.2)
check("sword touches", slashed == tool.Handle, slashed)
human:UnequipTools()
task.wait(0.1)
check("tool events", table.concat(events, " ") == "Equipped Unequipped" and tool.Parent == player.Backpack, table.concat(events, " "))

-- seats
wall:Destroy()
local seat = Instance.new("Seat")
seat.Anchored, seat.Position = true, root.Position + Vector3.new(0, -2, 8)
seat.Parent = workspace
seat:Sit(human)
task.wait(0.1)
check("sitting", human.Sit and seat.Occupant == human and human:GetState() == Enum.HumanoidStateType.Seated, human:GetState())
human.Jump = true
task.wait(0.5)
check("stood up", not human.Sit and seat.Occupant == nil)

-- a moving platform carries you
local plate = Instance.new("Part")
plate.Size, plate.Position = Vector3.new(10, 1, 10), Vector3.new(0, 0.5, 60)
local att = Instance.new("Attachment", plate)
local v = Instance.new("LinearVelocity", plate)
v.Attachment0, v.MaxForce, v.VectorVelocity = att, math.huge, Vector3.new(8, 0, 0)
plate.Parent = workspace
character:PivotTo(CFrame.new(0, 4.1, 60))
task.wait(1.2)
check("carried", root.Position.X > 6 and math.abs(root.Position.X - plate.Position.X) < 2, root.Position)

-- explosions and coming back
local again
player.CharacterAdded:Connect(function(c)
	again = c
end)
Players.RespawnTime = 0.3
human.Health = 50
task.wait(1.2)
check("heals", human.Health > 50 and human.Health < 60, human.Health)
local boom = Instance.new("Explosion")
boom.Position = root.Position
boom.Parent = workspace
task.wait(0.8)
check("respawned", again ~= nil and again ~= character and again.Humanoid.Health == 100)

-- terrain water
workspace.Terrain:FillBlock(CFrame.new(100, -10, 100), Vector3.new(40, 40, 40), Enum.Material.Water)
again:PivotTo(CFrame.new(100, 4, 100))
task.wait(0.4)
check("swimming", again.Humanoid:GetState() == Enum.HumanoidStateType.Swimming, again.Humanoid:GetState())
print(failures == 0 and "all good" or failures .. " failed")
