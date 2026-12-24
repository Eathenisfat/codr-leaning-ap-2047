--== World
part("Spinner", Vector3.new(20, 1, 2), Vector3.new(0, 3, 0), Color3.fromRGB(255, 170, 0))
part("Post", Vector3.new(6, 3, 3), CFrame.new(0, 3, 0) * CFrame.Angles(0, 0, math.rad(90)), nil, { Shape = Enum.PartType.Cylinder })
--== Main
-- Spins a part every frame using RunService.Heartbeat
local RunService = game:GetService("RunService")
local spinner = workspace.Spinner
local start = spinner.CFrame

local angle = 0
RunService.Heartbeat:Connect(function(dt)
    angle += dt * 2 -- radians per second
    spinner.CFrame = start * CFrame.Angles(0, angle, 0)
end)
