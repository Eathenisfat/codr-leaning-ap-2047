-- A door that slides open and closed with TweenService
local TweenService = game:GetService("TweenService")

local function wall(x)
    local p = Instance.new("Part")
    p.Size = Vector3.new(6, 12, 2)
    p.Position = Vector3.new(x, 6, 0)
    p.Color = Color3.fromRGB(120, 110, 100)
    p.Anchored = true
    p.Parent = workspace
end
wall(-7)
wall(7)

local door = Instance.new("Part")
door.Name = "Door"
door.Size = Vector3.new(8, 12, 1)
door.Position = Vector3.new(0, 6, 0)
door.Color = Color3.fromRGB(70, 130, 220)
door.Anchored = true
door.Parent = workspace

local info = TweenInfo.new(1.2, Enum.EasingStyle.Quad, Enum.EasingDirection.InOut)
local openTween = TweenService:Create(door, info, { Position = Vector3.new(0, 17, 0), Transparency = 0.6 })
local closeTween = TweenService:Create(door, info, { Position = Vector3.new(0, 6, 0), Transparency = 0 })

for i = 1, 4 do
    print("Opening")
    openTween:Play()
    openTween.Completed:Wait()
    task.wait(0.6)
    print("Closing")
    closeTween:Play()
    closeTween.Completed:Wait()
    task.wait(0.6)
end
