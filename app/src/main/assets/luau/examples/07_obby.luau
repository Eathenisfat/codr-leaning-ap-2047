-- A small obby: platforms you could jump across in a real Roblox game
local colors = { "Bright red", "Bright orange", "Bright yellow", "Bright green", "Bright blue", "Bright violet" }

local start = Instance.new("SpawnLocation")
start.Size = Vector3.new(8, 1, 8)
start.Position = Vector3.new(0, 0.5, 30)
start.Anchored = true
start.Parent = workspace

for i = 1, 12 do
    local step = Instance.new("Part")
    step.Name = "Step" .. i
    step.Size = Vector3.new(5, 1, 5)
    step.Position = Vector3.new(math.sin(i * 0.8) * 10, i * 2.5, 30 - i * 7)
    step.BrickColor = BrickColor.new(colors[(i - 1) % #colors + 1])
    step.Anchored = true
    step.Parent = workspace
end

local finish = Instance.new("Part")
finish.Name = "Finish"
finish.Size = Vector3.new(10, 1, 10)
finish.Position = Vector3.new(0, 33, -62)
finish.Material = Enum.Material.Neon
finish.Color = Color3.fromRGB(255, 220, 60)
finish.Anchored = true
finish.Parent = workspace

finish.Touched:Connect(function(hit)
    print("You made it!", hit.Name)
end)

print("Obby built. Export it to Roblox to play it for real.")
