--== World
local stone = Color3.fromRGB(120, 110, 100)
part("WallLeft", Vector3.new(6, 12, 2), Vector3.new(-7, 6, 0), stone)
part("WallRight", Vector3.new(6, 12, 2), Vector3.new(7, 6, 0), stone)
part("Door", Vector3.new(8, 12, 1), Vector3.new(0, 6, 0), Color3.fromRGB(70, 130, 220))
--== Main
-- A door that slides open and closed with TweenService
local TweenService = game:GetService("TweenService")
local door = workspace.Door
local closed = door.Position
local open = closed + Vector3.new(0, 11, 0)

local info = TweenInfo.new(1.2, Enum.EasingStyle.Quad, Enum.EasingDirection.InOut)
local openTween = TweenService:Create(door, info, { Position = open, Transparency = 0.6 })
local closeTween = TweenService:Create(door, info, { Position = closed, Transparency = 0 })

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
