--== World
part("Pad", Vector3.new(14, 1, 14), Vector3.new(0, 0.5, 0), Color3.fromRGB(220, 60, 50))
part("Box", Vector3.new(3, 3, 3), Vector3.new(0, 40, 0), Color3.fromRGB(190, 150, 100), { Anchored = false, Parent = game:GetService("ServerStorage") })
--== Main
-- A pad that changes colour when something lands on it
local pad = workspace.Pad
local template = game:GetService("ServerStorage").Box

local hits = 0
pad.Touched:Connect(function(otherPart)
    hits += 1
    pad.Color = Color3.fromRGB(60, 200, 110)
    print(otherPart.Name .. " landed on the pad (" .. hits .. ")")
end)

for i = 1, 5 do
    local box = template:Clone()
    box.Name = "Box" .. i
    box.Position = Vector3.new(math.random(-4, 4), 40 + i * 6, math.random(-4, 4))
    box.Parent = workspace
    task.wait(0.8)
end
