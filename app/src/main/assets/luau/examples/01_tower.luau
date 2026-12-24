--== World
part("Block", Vector3.new(8, 2, 8), Vector3.new(0, 1, 0), nil, { Parent = game:GetService("ServerStorage") })
--== Main
-- Builds a tower out of copies of one block, one at a time.
-- The block waits in ServerStorage. Change it there and the whole tower changes.
local template = game:GetService("ServerStorage").Block
local height = 12

for i = 1, height do
    local block = template:Clone()
    block.Name = "Floor" .. i
    block.Position = Vector3.new(0, i * 2 - 1, 0)
    block.Orientation = Vector3.new(0, i * 8, 0)
    block.Color = Color3.fromHSV(i / height, 0.65, 0.95)
    block.Parent = workspace
    task.wait(0.15)
end

print("Built a tower with", height, "floors")
