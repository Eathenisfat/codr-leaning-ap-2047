-- Spins a part every frame using RunService.Heartbeat
local RunService = game:GetService("RunService")

local spinner = Instance.new("Part")
spinner.Name = "Spinner"
spinner.Size = Vector3.new(20, 1, 2)
spinner.Color = Color3.fromRGB(255, 170, 0)
spinner.Anchored = true
spinner.CFrame = CFrame.new(0, 3, 0)
spinner.Parent = workspace

local center = Instance.new("Part")
center.Shape = Enum.PartType.Cylinder
center.Size = Vector3.new(6, 3, 3)
center.CFrame = CFrame.new(0, 3, 0) * CFrame.Angles(0, 0, math.rad(90))
center.Anchored = true
center.Parent = workspace

local angle = 0
RunService.Heartbeat:Connect(function(dt)
    angle += dt * 2 -- radians per second
    spinner.CFrame = CFrame.new(0, 3, 0) * CFrame.Angles(0, angle, 0)
end)
