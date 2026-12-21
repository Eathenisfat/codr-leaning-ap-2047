-- Builds a tower out of coloured blocks, one at a time
local height = 12

for i = 1, height do
    local block = Instance.new("Part")
    block.Name = "Floor" .. i
    block.Size = Vector3.new(8, 2, 8)
    block.Position = Vector3.new(0, i * 2 - 1, 0)
    block.Orientation = Vector3.new(0, i * 8, 0)
    block.Color = Color3.fromHSV(i / height, 0.65, 0.95)
    block.Anchored = true
    block.Parent = workspace
    task.wait(0.15)
end

print("Built a tower with", height, "floors")
