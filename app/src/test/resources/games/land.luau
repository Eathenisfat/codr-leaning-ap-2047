workspace:FindFirstChild("Baseplate"):Destroy()
local t = workspace.Terrain
t:FillBlock(CFrame.new(0, -6, 0), Vector3.new(160, 12, 160), Enum.Material.Grass)
t:FillBall(Vector3.new(-40, 0, -40), 26, Enum.Material.Rock)
t:FillBall(Vector3.new(-40, 24, -40), 10, Enum.Material.Snow)
t:FillBall(Vector3.new(34, 0, 10), 22, Enum.Material.Air)
t:FillBlock(CFrame.new(34, -6, 10), Vector3.new(48, 8, 48), Enum.Material.Water)
t:FillBlock(CFrame.new(-10, 0, 30), Vector3.new(16, 3, 40), Enum.Material.Sand)
