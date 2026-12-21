-- A wall of blocks with a colour wave moving through it
local RunService = game:GetService("RunService")

local blocks = {}
for x = 1, 10 do
    for y = 1, 6 do
        local b = Instance.new("Part")
        b.Size = Vector3.new(2, 2, 2)
        b.Position = Vector3.new(x * 2.2 - 12, y * 2.2, -10)
        b.Anchored = true
        b.Parent = workspace
        table.insert(blocks, { part = b, x = x, y = y })
    end
end

local t = 0
RunService.Heartbeat:Connect(function(dt)
    t += dt
    for _, info in blocks do
        local hue = (info.x / 10 + info.y / 20 + t * 0.2) % 1
        info.part.Color = Color3.fromHSV(hue, 0.7, 1)
    end
end)
