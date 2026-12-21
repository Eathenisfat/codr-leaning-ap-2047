-- Drops balls from the sky. Unanchored parts fall because of gravity.
for i = 1, 25 do
    local ball = Instance.new("Part")
    ball.Shape = Enum.PartType.Ball
    ball.Size = Vector3.new(3, 3, 3)
    ball.Position = Vector3.new(math.random(-12, 12), 60, math.random(-12, 12))
    ball.BrickColor = BrickColor.random()
    ball.Parent = workspace
    task.wait(0.25)
end
print("Done dropping")
