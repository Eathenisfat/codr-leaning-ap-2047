local function part(props)
	local p = Instance.new("Part")
	p.Anchored = true
	for k, v in props do
		p[k] = v
	end
	p.Parent = workspace
	return p
end
local materials = { "Plastic", "Wood", "Brick", "Grass", "Metal", "DiamondPlate", "Concrete", "Cobblestone", "Ice", "Fabric", "Neon", "Glass" }
for i, name in materials do
	local p = part({ Size = Vector3.new(4, 4, 4), Position = Vector3.new(-15 + ((i - 1) % 6) * 6, 2 + ((i - 1) // 6) * 5, -12), Material = Enum.Material[name], Color = Color3.fromHSV(i / 13, 0.45, 0.85) })
	if name == "Glass" then
		p.Transparency = 0.5
	end
end
part({ Shape = Enum.PartType.Ball, Size = Vector3.new(4, 4, 4), Position = Vector3.new(-10, 2, 4), Color = Color3.fromRGB(200, 60, 60) })
part({ Shape = Enum.PartType.Cylinder, Size = Vector3.new(5, 3, 3), Position = Vector3.new(-10, 2, 10), Reflectance = 0.4 })
local wedge = Instance.new("WedgePart")
wedge.Anchored, wedge.Size, wedge.Position, wedge.Parent = true, Vector3.new(4, 4, 6), Vector3.new(-16, 2, 4), workspace
local corner = Instance.new("CornerWedgePart")
corner.Anchored, corner.Size, corner.Position, corner.Parent = true, Vector3.new(4, 4, 4), Vector3.new(-16, 2, 11), workspace
local function on(class, props, parent)
	local e = Instance.new(class)
	for k, v in props do
		e[k] = v
	end
	e.Parent = parent
	return e
end
local torch = part({ Size = Vector3.new(1, 3, 1), Position = Vector3.new(8, 1.5, 4), Material = Enum.Material.Wood, Color = Color3.fromRGB(110, 80, 50) })
on("Fire", { Size = 4 }, torch)
on("PointLight", { Range = 22, Brightness = 2, Color = Color3.fromRGB(255, 170, 80) }, torch)
on("Smoke", { Opacity = 0.4, RiseVelocity = 4 }, part({ Size = Vector3.new(2, 1, 2), Position = Vector3.new(14, 0.5, 0) }))
on("Sparkles", {}, part({ Size = Vector3.new(2, 2, 2), Position = Vector3.new(8, 1, 11) }))
local chest = part({ Size = Vector3.new(3, 2, 2), Position = Vector3.new(14, 1, 9), Color = Color3.fromRGB(240, 190, 60) })
on("Highlight", { FillTransparency = 0.8, OutlineColor = Color3.new(1, 1, 0) }, chest)
local post1, post2 = part({ Size = Vector3.new(1, 6, 1), Position = Vector3.new(-4, 3, 14) }), part({ Size = Vector3.new(1, 6, 1), Position = Vector3.new(5, 3, 16) })
local a, b = on("Attachment", { Position = Vector3.new(0, 3, 0) }, post1), on("Attachment", { Position = Vector3.new(0, 3, 0) }, post2)
on("Beam", { Attachment0 = a, Attachment1 = b, FaceCamera = true, Width0 = 0.6, Width1 = 0.6, LightEmission = 1, Transparency = NumberSequence.new(0), Color = ColorSequence.new(Color3.new(0.2, 1, 1), Color3.new(1, 0.2, 1)) }, post1)
local mover = part({ Size = Vector3.new(1, 1, 1), Color = Color3.new(1, 1, 1), Material = Enum.Material.Neon })
local t0, t1 = on("Attachment", { Position = Vector3.new(0, 0.5, 0) }, mover), on("Attachment", { Position = Vector3.new(0, -0.5, 0) }, mover)
on("Trail", { Attachment0 = t0, Attachment1 = t1, Lifetime = 1, Color = ColorSequence.new(Color3.new(0, 1, 0.5)), LightEmission = 1 }, mover)
local sign = part({ Size = Vector3.new(8, 4, 0.5), CFrame = CFrame.new(0, 14, -12) * CFrame.Angles(0, math.pi, 0), Color = Color3.fromRGB(60, 60, 70) })
local sg = on("SurfaceGui", { Face = Enum.NormalId.Front, SizingMode = Enum.SurfaceGuiSizingMode.PixelsPerStud, PixelsPerStud = 50 }, sign)
on("TextLabel", { Size = UDim2.fromScale(1, 1), BackgroundTransparency = 1, Text = "SHOP", TextScaled = true, TextColor3 = Color3.new(1, 0.9, 0.3), Font = Enum.Font.GothamBold }, sg)
local bb = on("BillboardGui", { Size = UDim2.fromOffset(110, 30), StudsOffset = Vector3.new(0, 3, 0) }, chest)
local tag = on("TextLabel", { Size = UDim2.fromScale(1, 1), Text = "Chest", TextSize = 18, BackgroundColor3 = Color3.new(0, 0, 0), BackgroundTransparency = 0.4, TextColor3 = Color3.new(1, 1, 1) }, bb)
on("UICorner", {}, tag)
task.spawn(function()
	while true do
		local t = os.clock() * 3
		mover.CFrame = CFrame.new(math.cos(t) * 5 - 2, 8 + math.sin(t * 2), math.sin(t) * 5 + 6)
		task.wait()
	end
end)
