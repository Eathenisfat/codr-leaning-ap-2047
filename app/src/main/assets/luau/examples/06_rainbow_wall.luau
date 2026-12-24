--== World
local wall = Instance.new("Folder")
wall.Name = "Wall"
wall.Parent = workspace
for x = 1, 10 do
    for y = 1, 6 do
        part("Block", Vector3.new(2, 2, 2), Vector3.new(x * 2.2 - 12, y * 2.2, -10), nil, { Parent = wall })
    end
end
--== Main
-- A wall of blocks with a colour wave moving through it
local RunService = game:GetService("RunService")
local blocks = workspace.Wall:GetChildren()

local t = 0
RunService.Heartbeat:Connect(function(dt)
    t += dt
    for _, block in blocks do
        local hue = (block.Position.X / 22 + block.Position.Y / 44 + t * 0.2) % 1
        block.Color = Color3.fromHSV(hue, 0.7, 1)
    end
end)
