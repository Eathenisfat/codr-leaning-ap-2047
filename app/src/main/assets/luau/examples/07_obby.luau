--== World
local grey, red = Color3.fromRGB(200, 200, 210), Color3.fromRGB(230, 40, 40)
part("Start", Vector3.new(10, 1, 10), Vector3.new(0, 0.5, 29), nil, { ClassName = "SpawnLocation" })
-- each gap is 3 studs, each step 1.5 higher
for i = 1, 5 do
    part("Step" .. i, Vector3.new(6, 1, 6), Vector3.new(0, 3 + i * 1.5, 20 - (i - 1) * 9), grey)
end
part("Checkpoint", Vector3.new(10, 1, 10), Vector3.new(0, 10.5, -30), Color3.fromRGB(70, 140, 255))
part("Beam", Vector3.new(2, 1, 30), Vector3.new(0, 10.5, -50), grey)
part("Finish", Vector3.new(10, 1, 10), Vector3.new(0, 10.5, -72), Color3.fromRGB(255, 205, 60), { Material = Enum.Material.Neon })
local kill = Instance.new("Folder")
kill.Name = "KillBricks"
kill.Parent = workspace
part("Lava", Vector3.new(40, 0.2, 100), Vector3.new(0, 0.6, -30), red, { Material = Enum.Material.Neon, Parent = kill })
for i = 1, 2 do
    part("Bar" .. i, Vector3.new(16, 1, 1), Vector3.new(0, 12, -44 - (i - 1) * 12), red, { Material = Enum.Material.Neon, CanCollide = false, Parent = kill })
end
--== Main
-- A small obby. Press Play (not Run) to walk through it yourself.
-- Red parts are kill bricks, the blue pad is a checkpoint, the gold pad is the finish.
local Players = game:GetService("Players")
local RunService = game:GetService("RunService")

-- anything you put in the KillBricks folder resets whoever touches it
local kill = workspace.KillBricks
for _, part in kill:GetChildren() do
    part.Touched:Connect(function(hit)
        local humanoid = hit.Parent:FindFirstChild("Humanoid")
        if humanoid then
            humanoid.Health = 0
        end
    end)
end

local checkpoint = workspace.Checkpoint
checkpoint.Touched:Connect(function(hit)
    local player = Players:GetPlayerFromCharacter(hit.Parent)
    if player and player.RespawnLocation ~= checkpoint then
        player.RespawnLocation = checkpoint
        print("Checkpoint!")
    end
end)
-- respawning at a Part (not a SpawnLocation) works in Codr; in Roblox use a SpawnLocation for checkpoints

-- the bars above the beam spin around their own middle
local bars = { kill.Bar1, kill.Bar2 }
local starts = { kill.Bar1.CFrame, kill.Bar2.CFrame }
RunService.Heartbeat:Connect(function()
    for i, bar in bars do
        bar.CFrame = starts[i] * CFrame.Angles(0, os.clock() * 1.6 + i * 1.5, 0)
    end
end)

local done = false
workspace.Finish.Touched:Connect(function(hit)
    local player = Players:GetPlayerFromCharacter(hit.Parent)
    if player and not done then
        done = true
        print(player.Name .. " finished the obby!")
    end
end)

Players.PlayerAdded:Connect(function(player)
    print("Welcome, " .. player.Name .. "! Reach the gold pad.")
end)
