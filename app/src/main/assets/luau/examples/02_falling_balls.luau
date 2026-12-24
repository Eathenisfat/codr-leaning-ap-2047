--== World
part("Ball", Vector3.new(3, 3, 3), Vector3.new(0, 60, 0), nil, { Shape = Enum.PartType.Ball, Anchored = false, Parent = game:GetService("ServerStorage") })
local wood = Color3.fromRGB(140, 100, 65)
part("SideA", Vector3.new(30, 4, 1), Vector3.new(0, 2, -15), wood)
part("SideB", Vector3.new(30, 4, 1), Vector3.new(0, 2, 15), wood)
part("SideC", Vector3.new(1, 4, 29), Vector3.new(-14.5, 2, 0), wood)
part("SideD", Vector3.new(1, 4, 29), Vector3.new(14.5, 2, 0), wood)
--== Main
-- Drops balls into the box. The ball isn't anchored, so gravity pulls it down.
local template = game:GetService("ServerStorage").Ball

for i = 1, 25 do
    local ball = template:Clone()
    ball.Position = Vector3.new(math.random(-12, 12), 60, math.random(-12, 12))
    ball.BrickColor = BrickColor.random()
    ball.Parent = workspace
    task.wait(0.25)
end
print("Done dropping")
