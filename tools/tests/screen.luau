-- mode: --play
local failures = 0
local function check(name, ok, got)
	if not ok then
		failures += 1
		print("FAILED", name, got)
	end
end
local player = game.Players.PlayerAdded:Wait()
local pg = player:WaitForChild("PlayerGui")
local gui = Instance.new("ScreenGui", pg)
local function make(class, props, parent)
	local x = Instance.new(class)
	for k, v in props do
		x[k] = v
	end
	x.Parent = parent
	return x
end
local W, H = workspace.CurrentCamera.ViewportSize.X, workspace.CurrentCamera.ViewportSize.Y
local f = make("Frame", { Size = UDim2.new(0.5, 0, 0, 200), Position = UDim2.fromScale(0.5, 0.5), AnchorPoint = Vector2.new(0.5, 0.5) }, gui)
check("size", f.AbsoluteSize == Vector2.new(W / 2, 200), f.AbsoluteSize)
check("position", f.AbsolutePosition == Vector2.new(W / 4, H / 2 - 100), f.AbsolutePosition)
local list = make("UIListLayout", { Padding = UDim.new(0, 10), SortOrder = Enum.SortOrder.LayoutOrder, HorizontalAlignment = Enum.HorizontalAlignment.Center }, f)
make("UIPadding", { PaddingTop = UDim.new(0, 5) }, f)
local b = make("TextButton", { Size = UDim2.new(0, 100, 0, 30), LayoutOrder = 2, Text = "Second" }, f)
local a = make("TextLabel", { Size = UDim2.new(0, 60, 0, 20), LayoutOrder = 1, Text = "First" }, f)
check("list order", a.AbsolutePosition.Y == H / 2 - 95 and b.AbsolutePosition.Y == H / 2 - 65, b.AbsolutePosition)
check("centered", b.AbsolutePosition.X == W / 2 - 50, b.AbsolutePosition)
check("content", list.AbsoluteContentSize == Vector2.new(100, 60), list.AbsoluteContentSize)
local s = make("ScrollingFrame", { Size = UDim2.fromOffset(110, 100), CanvasSize = UDim2.new(), AutomaticCanvasSize = Enum.AutomaticSize.Y }, gui)
make("UIGridLayout", { CellSize = UDim2.fromOffset(50, 50), CellPadding = UDim2.fromOffset(5, 5) }, s)
for i = 1, 7 do
	make("Frame", { Name = "Cell" .. i }, s)
end
check("canvas", s.AbsoluteCanvasSize == Vector2.new(110, 215), s.AbsoluteCanvasSize)
check("grid", s.Cell4.AbsolutePosition == Vector2.new(55, 55), s.Cell4.AbsolutePosition)
s.CanvasPosition = Vector2.new(0, 50)
check("scrolled", s.Cell4.AbsolutePosition.Y == 5, s.Cell4.AbsolutePosition)
local r = make("Frame", { Size = UDim2.fromOffset(200, 100) }, gui)
make("UIAspectRatioConstraint", { AspectRatio = 1 }, r)
check("aspect", r.AbsoluteSize == Vector2.new(100, 100), r.AbsoluteSize)
local t = make("TextLabel", { AutomaticSize = Enum.AutomaticSize.XY, TextSize = 20, Text = "Hello there" }, gui)
check("auto size", t.AbsoluteSize.X > 60 and t.AbsoluteSize.X < 130, t.AbsoluteSize)

local clicks, acts, chats, bought = 0, 0, nil, nil
b.Activated:Connect(function()
	clicks += 1
end)
game:GetService("ContextActionService"):BindAction("Dash", function(_, state)
	if state == Enum.UserInputState.Begin then
		acts += 1
	end
end, true, Enum.KeyCode.Q)
player.Chatted:Connect(function(m)
	chats = m
end)
local market = game:GetService("MarketplaceService")
market.ProcessReceipt = function(info)
	bought = info.ProductId
	return Enum.ProductPurchaseDecision.PurchaseGranted
end
market:PromptProductPurchase(player, 77)
-- the test tool plays these events in: see EVENTS below
local store = game:GetService("MemoryStoreService"):GetSortedMap("scores")
store:SetAsync("a", 5, 60, 5)
store:SetAsync("b", 9, 60, 9)
check("sorted map", store:GetRangeAsync(Enum.SortDirection.Descending, 1)[1].key == "b")
task.wait(1)
check("clicks", clicks == 1, clicks)
check("actions", acts == 2, acts)
check("chat", chats == "hello all", chats)
check("bought", bought == 77, bought)
print(failures == 0 and "all good" or failures .. " failed")
-- EVENTS: 30:action 1 Dash,32:key Q 1,34:chat hello all,36:bought product 77 1,38:g 2 click
