-- A small obby. Press Play (not Run) to walk through it yourself.
-- Red parts are kill bricks, the blue pad is a checkpoint, the gold pad is the finish.
local Players = game:GetService("Players")

local start = Instance.new("SpawnLocation")
start.Size = Vector3.new(10, 1, 10)
start.Position = Vector3.new(0, 0.5, 29)
start.Anchored = true
start.Parent = workspace

-- touching anything red resets you
local function makeKillBrick(part)
    part.Color = Color3.fromRGB(230, 40, 40)
    part.Material = Enum.Material.Neon
    part.Touched:Connect(function(hit)
        local humanoid = hit.Parent:FindFirstChild("Humanoid")
        if humanoid then
            humanoid.Health = 0
        end
    end)
end

local function platform(x, y, z, size)
    local p = Instance.new("Part")
    p.Size = size or Vector3.new(6, 1, 6)
    p.Position = Vector3.new(x, y, z)
    p.Anchored = true
    p.Color = Color3.fromRGB(200, 200, 210)
    p.Parent = workspace
    return p
end

-- a kill floor under the whole course
makeKillBrick(platform(0, 0.6, -30, Vector3.new(40, 0.2, 100)))

-- section 1: jump up the steps (each gap is 3 studs, each step 1.5 higher)
for i = 1, 5 do
    platform(0, 3 + i * 1.5, 20 - (i - 1) * 9)
end

-- checkpoint
local checkpoint = platform(0, 10.5, -30, Vector3.new(10, 1, 10))
checkpoint.Color = Color3.fromRGB(70, 140, 255)
checkpoint.Touched:Connect(function(hit)
    local player = Players:GetPlayerFromCharacter(hit.Parent)
    if player and player.RespawnLocation ~= checkpoint then
        player.RespawnLocation = checkpoint
        print("Checkpoint!")
    end
end)
-- respawning at a Part (not a SpawnLocation) works in Codr; in Roblox use a SpawnLocation for checkpoints

-- section 2: a narrow beam with spinning kill bars
platform(0, 10.5, -50, Vector3.new(2, 1, 30))
local RunService = game:GetService("RunService")
local bars = {}
for i = 1, 2 do
    local bar = Instance.new("Part")
    bar.Size = Vector3.new(16, 1, 1)
    bar.Anchored = true
    bar.CanCollide = false
    bar.Parent = workspace
    makeKillBrick(bar)
    table.insert(bars, { part = bar, z = -44 - (i - 1) * 12, offset = i * 1.5 })
end
RunService.Heartbeat:Connect(function()
    local t = os.clock()
    for _, b in bars do
        b.part.CFrame = CFrame.new(0, 12, b.z) * CFrame.Angles(0, t * 1.6 + b.offset, 0)
    end
end)

-- finish
local finish = platform(0, 10.5, -72, Vector3.new(10, 1, 10))
finish.Color = Color3.fromRGB(255, 205, 60)
finish.Material = Enum.Material.Neon
local done = false
finish.Touched:Connect(function(hit)
    local player = Players:GetPlayerFromCharacter(hit.Parent)
    if player and not done then
        done = true
        print(player.Name .. " finished the obby!")
    end
end)

Players.PlayerAdded:Connect(function(player)
    print("Welcome, " .. player.Name .. "! Reach the gold pad.")
end)
