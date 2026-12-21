-- A pad that changes colour when something lands on it
local pad = Instance.new("Part")
pad.Name = "Pad"
pad.Size = Vector3.new(14, 1, 14)
pad.Position = Vector3.new(0, 0.5, 0)
pad.Color = Color3.fromRGB(220, 60, 50)
pad.Anchored = true
pad.Parent = workspace

local hits = 0
pad.Touched:Connect(function(otherPart)
    hits += 1
    pad.Color = Color3.fromRGB(60, 200, 110)
    print(otherPart.Name .. " landed on the pad (" .. hits .. ")")
end)

for i = 1, 5 do
    local box = Instance.new("Part")
    box.Name = "Box" .. i
    box.Size = Vector3.new(3, 3, 3)
    box.Position = Vector3.new(math.random(-4, 4), 40 + i * 6, math.random(-4, 4))
    box.Parent = workspace
    task.wait(0.8)
end
