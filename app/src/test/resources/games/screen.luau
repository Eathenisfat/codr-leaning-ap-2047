local player = game.Players.PlayerAdded:Wait()
local gui = Instance.new("ScreenGui")
gui.Parent = player:WaitForChild("PlayerGui")
local function make(class, props, parent)
	local x = Instance.new(class)
	for k, v in props do
		x[k] = v
	end
	x.Parent = parent
	return x
end
local shop = make("Frame", { Size = UDim2.fromScale(0.8, 0.5), Position = UDim2.fromScale(0.5, 0.45), AnchorPoint = Vector2.new(0.5, 0.5), BackgroundColor3 = Color3.fromRGB(38, 40, 52) }, gui)
make("UICorner", { CornerRadius = UDim.new(0, 14) }, shop)
make("UIStroke", { Thickness = 3, Color = Color3.fromRGB(255, 200, 70) }, shop)
make("TextLabel", { Size = UDim2.new(1, 0, 0, 40), BackgroundTransparency = 1, Text = "Pet <font color=\"#FFC846\">Shop</font>", RichText = true, TextSize = 26, Font = Enum.Font.GothamBold, TextColor3 = Color3.new(1, 1, 1) }, shop)
local list = make("ScrollingFrame", { Position = UDim2.new(0, 10, 0, 50), Size = UDim2.new(1, -20, 1, -110), BackgroundTransparency = 1, CanvasSize = UDim2.new(), AutomaticCanvasSize = Enum.AutomaticSize.Y, ScrollBarThickness = 6, ScrollBarImageColor3 = Color3.new(1, 1, 1) }, shop)
make("UIGridLayout", { CellSize = UDim2.fromOffset(84, 84), CellPadding = UDim2.fromOffset(8, 8), HorizontalAlignment = Enum.HorizontalAlignment.Center, SortOrder = Enum.SortOrder.LayoutOrder }, list)
for i, name in { "Dog", "Cat", "Bunny", "Dragon", "Fox", "Panda", "Owl", "Shark" } do
	local b = make("TextButton", { LayoutOrder = i, Text = name, TextSize = 16, BackgroundColor3 = Color3.fromHSV(i / 9, 0.55, 0.8), TextColor3 = Color3.new(1, 1, 1), TextYAlignment = Enum.TextYAlignment.Bottom, Font = Enum.Font.FredokaOne }, list)
	make("UICorner", {}, b)
	make("UIPadding", { PaddingBottom = UDim.new(0, 6) }, b)
	make("ImageLabel", { Image = "rbxassetid://123456", Size = UDim2.fromScale(0.6, 0.6), Position = UDim2.fromScale(0.2, 0.05), BackgroundTransparency = 1 }, b)
end
local buy = make("TextButton", { Size = UDim2.new(0, 160, 0, 44), Position = UDim2.new(0.5, 0, 1, -10), AnchorPoint = Vector2.new(0.5, 1), Text = "BUY  $500", TextScaled = true, BackgroundColor3 = Color3.new(1, 1, 1), TextColor3 = Color3.new(1, 1, 1), TextStrokeTransparency = 0 }, shop)
make("UICorner", { CornerRadius = UDim.new(0.5, 0) }, buy)
make("UIGradient", { Rotation = 90, Color = ColorSequence.new(Color3.fromRGB(90, 220, 110), Color3.fromRGB(30, 140, 60)) }, buy)
make("UIPadding", { PaddingTop = UDim.new(0, 8), PaddingBottom = UDim.new(0, 8) }, buy)
make("TextLabel", { Size = UDim2.fromOffset(90, 24), Position = UDim2.fromOffset(20, 60), Rotation = -12, Text = "Rotated", BackgroundColor3 = Color3.fromRGB(230, 70, 80), TextColor3 = Color3.new(1, 1, 1) }, gui)
