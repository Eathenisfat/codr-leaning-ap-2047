--== Part
local part = Instance.new("Part")
part.Size = Vector3.new(6, 1, 6)
part.Position = Vector3.new(0, 10, 0)
part.Color = Color3.fromRGB(80, 170, 255)
part.Material = Enum.Material.Wood
part.Anchored = true
part.Parent = workspace
--== WedgePart
local ramp = Instance.new("WedgePart")
ramp.Size = Vector3.new(8, 4, 12)
ramp.Position = Vector3.new(0, 2, 0)
ramp.Anchored = true
ramp.Parent = workspace
--== BasePart
local part = Instance.new("Part")
part.Position = Vector3.new(0, 15, 0)
part.Parent = workspace

part.Touched:Connect(function(other)
	print("Touched", other.Name)
end)
part:ApplyImpulse(Vector3.new(0, 0, -30) * part:GetMass())
task.wait(2)
print("It ended up at", part.Position)
--== Model
local model = Instance.new("Model")
model.Name = "Table"
for x = -1, 1, 2 do
	for z = -1, 1, 2 do
		local leg = Instance.new("Part")
		leg.Anchored = true
		leg.Size = Vector3.new(1, 4, 1)
		leg.Position = Vector3.new(x * 3, 2, z * 2)
		leg.Parent = model
	end
end
local top = Instance.new("Part")
top.Anchored = true
top.Size = Vector3.new(8, 1, 6)
top.Position = Vector3.new(0, 4.5, 0)
top.Parent = model
model.PrimaryPart = top
model.Parent = workspace

task.wait(1)
model:PivotTo(CFrame.new(0, 4.5, 10) * CFrame.Angles(0, math.rad(45), 0))
print("Size of the whole table:", model:GetExtentsSize())
--== WeldConstraint
local a = Instance.new("Part")
a.Position = Vector3.new(0, 12, 0)
a.Parent = workspace
local b = Instance.new("Part")
b.Position = Vector3.new(4, 12, 0)
b.BrickColor = BrickColor.new("Bright red")
b.Parent = workspace

local weld = Instance.new("WeldConstraint")
weld.Part0 = a
weld.Part1 = b
weld.Parent = a
-- they fall as one piece
--== HingeConstraint
local post = Instance.new("Part")
post.Anchored = true
post.Size = Vector3.new(1, 10, 1)
post.Position = Vector3.new(0, 5, 0)
post.Parent = workspace
local blade = Instance.new("Part")
blade.Size = Vector3.new(12, 1, 1)
blade.Position = Vector3.new(0, 9, 1.2)
blade.Parent = workspace

local a0 = Instance.new("Attachment")
a0.CFrame = CFrame.new(0, 4, 0.6) * CFrame.Angles(0, math.rad(90), 0)
a0.Parent = post
local a1 = Instance.new("Attachment")
a1.CFrame = CFrame.new(0, 0, -0.6) * CFrame.Angles(0, math.rad(90), 0)
a1.Parent = blade

local hinge = Instance.new("HingeConstraint")
hinge.Attachment0 = a0
hinge.Attachment1 = a1
hinge.ActuatorType = Enum.ActuatorType.Motor
hinge.MotorMaxTorque = 100000
hinge.AngularVelocity = 3
hinge.Parent = post
--== SpringConstraint
local top = Instance.new("Part")
top.Anchored = true
top.Position = Vector3.new(0, 20, 0)
top.Parent = workspace
local ball = Instance.new("Part")
ball.Shape = Enum.PartType.Ball
ball.Size = Vector3.new(3, 3, 3)
ball.Position = Vector3.new(0, 12, 0)
ball.Parent = workspace

local spring = Instance.new("SpringConstraint")
spring.Attachment0 = Instance.new("Attachment", top)
spring.Attachment1 = Instance.new("Attachment", ball)
spring.FreeLength = 6
spring.Stiffness = 800
spring.Damping = 10
spring.Visible = true
spring.Parent = top
--== RopeConstraint
local top = Instance.new("Part")
top.Anchored = true
top.Position = Vector3.new(0, 20, 0)
top.Parent = workspace
local weight = Instance.new("Part")
weight.Size = Vector3.new(3, 3, 3)
weight.Position = Vector3.new(9, 18, 0)
weight.Parent = workspace

local rope = Instance.new("RopeConstraint")
rope.Attachment0 = Instance.new("Attachment", top)
rope.Attachment1 = Instance.new("Attachment", weight)
rope.Length = 12
rope.Parent = top
--== LinearVelocity
local platform = Instance.new("Part")
platform.Size = Vector3.new(10, 1, 10)
platform.Position = Vector3.new(-20, 5, 0)
platform.Parent = workspace

local move = Instance.new("LinearVelocity")
move.Attachment0 = Instance.new("Attachment", platform)
move.MaxForce = math.huge
move.VectorVelocity = Vector3.new(6, 0, 0)
move.Parent = platform
--== AlignPosition
local ball = Instance.new("Part")
ball.Shape = Enum.PartType.Ball
ball.Size = Vector3.new(3, 3, 3)
ball.Position = Vector3.new(0, 2, 0)
ball.Parent = workspace

local pull = Instance.new("AlignPosition")
pull.Mode = Enum.PositionAlignmentMode.OneAttachment
pull.Attachment0 = Instance.new("Attachment", ball)
pull.Responsiveness = 10
pull.Position = Vector3.new(0, 14, 0)
pull.Parent = ball
--== Explosion
for i = 1, 20 do
	local brick = Instance.new("Part")
	brick.Size = Vector3.new(2, 2, 2)
	brick.Position = Vector3.new((i - 1) % 5 * 2 - 4, 1 + (i - 1) // 5 * 2, 0)
	brick.Parent = workspace
end
task.wait(1.5)
local boom = Instance.new("Explosion")
boom.Position = Vector3.new(0, 1, 2)
boom.BlastRadius = 12
boom.Parent = workspace
--== Workspace
local part = Instance.new("Part")
part.Name = "Target"
part.Anchored = true
part.Position = Vector3.new(0, 5, 0)
part.Parent = workspace

local hit = workspace:Raycast(Vector3.new(0, 50, 0), Vector3.new(0, -100, 0))
if hit then
	print("The ray hit", hit.Instance.Name, "at", hit.Position)
	print("Distance:", hit.Distance)
end
--== Terrain
local terrain = workspace.Terrain
terrain:FillBlock(CFrame.new(0, 0, 0), Vector3.new(80, 8, 80), Enum.Material.Grass)
terrain:FillBall(Vector3.new(-20, 4, -20), 14, Enum.Material.Rock)
terrain:FillBall(Vector3.new(15, 4, 10), 10, Enum.Material.Water)
--== Lighting
local Lighting = game:GetService("Lighting")
local pole = Instance.new("Part")
pole.Anchored = true
pole.Size = Vector3.new(1, 12, 1)
pole.Position = Vector3.new(0, 6, 0)
pole.Parent = workspace
for minute = 0, 24 * 60, 10 do
	Lighting:SetMinutesAfterMidnight(minute)
	task.wait()
end
print("Time now:", Lighting.TimeOfDay)
--== PointLight
game.Lighting.ClockTime = 0
local lamp = Instance.new("Part")
lamp.Anchored = true
lamp.Shape = Enum.PartType.Ball
lamp.Size = Vector3.new(2, 2, 2)
lamp.Position = Vector3.new(0, 5, 0)
lamp.Material = Enum.Material.Neon
lamp.Parent = workspace
local light = Instance.new("PointLight")
light.Range = 30
light.Brightness = 2
light.Color = Color3.fromRGB(255, 200, 120)
light.Parent = lamp
--== ParticleEmitter
local part = Instance.new("Part")
part.Anchored = true
part.Position = Vector3.new(0, 1, 0)
part.Parent = workspace
local bubbles = Instance.new("ParticleEmitter")
bubbles.Rate = 40
bubbles.Lifetime = NumberRange.new(2, 3)
bubbles.Speed = NumberRange.new(4, 8)
bubbles.SpreadAngle = Vector2.new(20, 20)
bubbles.Color = ColorSequence.new(Color3.fromRGB(90, 200, 255), Color3.fromRGB(255, 120, 220))
bubbles.Size = NumberSequence.new(0.8, 0)
bubbles.Parent = part
--== Fire
local log = Instance.new("Part")
log.Anchored = true
log.Position = Vector3.new(0, 0.5, 0)
log.Material = Enum.Material.Wood
log.Parent = workspace
local fire = Instance.new("Fire")
fire.Size = 6
fire.Heat = 12
fire.Parent = log
--== Beam
local function post(x)
	local p = Instance.new("Part")
	p.Anchored = true
	p.Size = Vector3.new(1, 8, 1)
	p.Position = Vector3.new(x, 4, 0)
	p.Parent = workspace
	local a = Instance.new("Attachment")
	a.Position = Vector3.new(0, 3, 0)
	a.Parent = p
	return a
end
local beam = Instance.new("Beam")
beam.Attachment0 = post(-8)
beam.Attachment1 = post(8)
beam.Width0, beam.Width1 = 0.5, 0.5
beam.FaceCamera = true
beam.LightEmission = 1
beam.Color = ColorSequence.new(Color3.new(1, 0, 0))
beam.Parent = workspace
--== Trail
local ball = Instance.new("Part")
ball.Anchored = true
ball.Shape = Enum.PartType.Ball
ball.Size = Vector3.new(2, 2, 2)
ball.Parent = workspace
local a, b = Instance.new("Attachment"), Instance.new("Attachment")
a.Position, b.Position = Vector3.new(0, 1, 0), Vector3.new(0, -1, 0)
a.Parent, b.Parent = ball, ball
local trail = Instance.new("Trail")
trail.Attachment0, trail.Attachment1 = a, b
trail.Lifetime = 1
trail.Color = ColorSequence.new(Color3.fromRGB(255, 220, 60))
trail.Parent = ball
for i = 1, 240 do
	ball.Position = Vector3.new(math.cos(i / 15) * 10, 6, math.sin(i / 15) * 10)
	task.wait()
end
--== Highlight
local part = Instance.new("Part")
part.Anchored = true
part.Position = Vector3.new(0, 4, 0)
part.Parent = workspace
local glow = Instance.new("Highlight")
glow.FillTransparency = 0.7
glow.OutlineColor = Color3.new(1, 1, 0)
glow.Parent = part
--== Sound
local sound = Instance.new("Sound")
sound.SoundId = "rbxasset://sounds/electronicpingshort.wav"
sound.Volume = 0.7
sound.Parent = workspace
for i = 0, 7 do
	sound.PlaybackSpeed = 1 + i / 8
	sound:Play()
	task.wait(0.25)
end
--== TweenService
local TweenService = game:GetService("TweenService")
local part = Instance.new("Part")
part.Anchored = true
part.Position = Vector3.new(-10, 3, 0)
part.Parent = workspace

local info = TweenInfo.new(1.5, Enum.EasingStyle.Bounce, Enum.EasingDirection.Out)
local tween = TweenService:Create(part, info, {
	Position = Vector3.new(10, 3, 0),
	Color = Color3.fromRGB(255, 90, 90),
})
tween:Play()
tween.Completed:Wait()
print("There!")
--== RunService
local RunService = game:GetService("RunService")
local part = Instance.new("Part")
part.Anchored = true
part.Position = Vector3.new(0, 5, 0)
part.Parent = workspace

local spin = RunService.Heartbeat:Connect(function(dt)
	part.CFrame *= CFrame.Angles(0, math.rad(180) * dt, 0)
end)
task.wait(3)
spin:Disconnect()
--== ClickDetector
local button = Instance.new("Part")
button.Anchored = true
button.Size = Vector3.new(6, 6, 1)
button.Position = Vector3.new(0, 4, 0)
button.Parent = workspace
local detector = Instance.new("ClickDetector")
detector.Parent = button

local clicks = 0
detector.MouseClick:Connect(function()
	clicks += 1
	button.Color = Color3.fromHSV(math.random(), 0.7, 1)
	print("Clicked", clicks, "times")
end)
print("Tap the block!")
--== ProximityPrompt play
local chest = Instance.new("Part")
chest.Anchored = true
chest.Position = Vector3.new(0, 1, -8)
chest.Color = Color3.fromRGB(230, 170, 50)
chest.Parent = workspace
local prompt = Instance.new("ProximityPrompt")
prompt.ObjectText = "Chest"
prompt.ActionText = "Open"
prompt.HoldDuration = 1
prompt.Parent = chest

prompt.Triggered:Connect(function(player)
	print(player.Name, "opened the chest")
	prompt.Enabled = false
end)
--== Players play
local Players = game:GetService("Players")
Players.PlayerAdded:Connect(function(player)
	print("Welcome", player.DisplayName)
	player.CharacterAdded:Connect(function(character)
		print(character.Name, "spawned")
	end)
end)
--== Player play
local Players = game:GetService("Players")
Players.PlayerAdded:Connect(function(player)
	local stats = Instance.new("Folder")
	stats.Name = "leaderstats"
	stats.Parent = player
	local coins = Instance.new("IntValue")
	coins.Name = "Coins"
	coins.Parent = stats
	while player.Parent do
		task.wait(1)
		coins.Value += 1
	end
end)
--== Humanoid play
local player = game.Players.PlayerAdded:Wait()
local character = player.CharacterAdded:Wait()
local humanoid = character:WaitForChild("Humanoid")
humanoid.WalkSpeed = 32
humanoid.JumpPower = 80
humanoid.StateChanged:Connect(function(_, new)
	print("Now", new.Name)
end)
humanoid:MoveTo(Vector3.new(0, 0, -30))
humanoid.MoveToFinished:Wait()
humanoid.Jump = true
--== Tool play
local tool = Instance.new("Tool")
tool.Name = "Wand"
local handle = Instance.new("Part")
handle.Name = "Handle"
handle.Size = Vector3.new(0.5, 0.5, 4)
handle.Material = Enum.Material.Neon
handle.Color = Color3.fromRGB(180, 90, 255)
handle.Parent = tool

tool.Activated:Connect(function()
	local ball = Instance.new("Part")
	ball.Shape = Enum.PartType.Ball
	ball.Size = Vector3.new(1.5, 1.5, 1.5)
	ball.CFrame = handle.CFrame * CFrame.new(0, 0, -4)
	ball.Parent = workspace
	ball.AssemblyLinearVelocity = -handle.CFrame.ZVector * 60
	game:GetService("Debris"):AddItem(ball, 5)
end)
tool.Parent = game:GetService("StarterPack")
print("Pick the wand at the bottom, then tap the world")
--== Seat play
local seat = Instance.new("Seat")
seat.Anchored = true
seat.Size = Vector3.new(4, 1, 4)
seat.Position = Vector3.new(0, 1, -10)
seat.Parent = workspace
seat:GetPropertyChangedSignal("Occupant"):Connect(function()
	print("In the seat:", seat.Occupant and seat.Occupant.Parent.Name or "nobody")
end)
--== SpawnLocation play
local spawnPoint = Instance.new("SpawnLocation")
spawnPoint.Anchored = true
spawnPoint.Size = Vector3.new(8, 1, 8)
spawnPoint.Position = Vector3.new(0, 20, 0)
spawnPoint.Parent = workspace
--== PathfindingService
local PathfindingService = game:GetService("PathfindingService")
local wall = Instance.new("Part")
wall.Anchored = true
wall.Size = Vector3.new(20, 10, 2)
wall.Position = Vector3.new(0, 5, 0)
wall.Parent = workspace

local path = PathfindingService:CreatePath()
path:ComputeAsync(Vector3.new(0, 1, -15), Vector3.new(0, 1, 15))
print(path.Status)
for _, point in path:GetWaypoints() do
	local dot = Instance.new("Part")
	dot.Anchored = true
	dot.CanCollide = false
	dot.Shape = Enum.PartType.Ball
	dot.Size = Vector3.new(1, 1, 1)
	dot.Material = Enum.Material.Neon
	dot.Position = point.Position
	dot.Parent = workspace
end
--== DataStoreService
local DataStoreService = game:GetService("DataStoreService")
local store = DataStoreService:GetDataStore("Coins")
local ok, total = pcall(function()
	return store:UpdateAsync("Player_1", function(old)
		return (old or 0) + 10
	end)
end)
if ok then
	print("Saved. Coins:", total)
else
	warn("Couldn't save:", total)
end
--== CollectionService
local CollectionService = game:GetService("CollectionService")
CollectionService:GetInstanceAddedSignal("Lava"):Connect(function(part)
	part.Color = Color3.fromRGB(255, 80, 20)
	part.Material = Enum.Material.Neon
end)
for i = 1, 3 do
	local part = Instance.new("Part")
	part.Anchored = true
	part.Position = Vector3.new(i * 6 - 12, 1, 0)
	part.Parent = workspace
	part:AddTag("Lava")
end
print(#CollectionService:GetTagged("Lava"), "lava parts")
--== Debris
local Debris = game:GetService("Debris")
for i = 1, 10 do
	local part = Instance.new("Part")
	part.Position = Vector3.new(0, 20, 0)
	part.Parent = workspace
	Debris:AddItem(part, 2) -- gone after 2 seconds
	task.wait(0.3)
end
--== HttpService
local HttpService = game:GetService("HttpService")
local text = HttpService:JSONEncode({ name = "Sword", damage = 12 })
print(text)
print(HttpService:JSONDecode(text).damage)
print(HttpService:GenerateGUID(false))
--== RemoteEvent
local remote = Instance.new("RemoteEvent")
remote.Name = "BuyItem"
remote.Parent = game:GetService("ReplicatedStorage")
-- on the server
remote.OnServerEvent:Connect(function(player, item)
	print(player.Name, "wants", item)
end)
-- in a LocalScript you would write:
-- ReplicatedStorage.BuyItem:FireServer("Sword")
print("Ready:", remote:GetFullName())
--== BindableEvent
local bell = Instance.new("BindableEvent")
bell.Event:Connect(function(who)
	print("Ding! It's", who)
end)
bell:Fire("the pizza")
--== MarketplaceService play
local MarketplaceService = game:GetService("MarketplaceService")
local player = game.Players.PlayerAdded:Wait()
MarketplaceService.ProcessReceipt = function(receipt)
	print("Give the player product", receipt.ProductId)
	return Enum.ProductPurchaseDecision.PurchaseGranted
end
task.wait(2)
MarketplaceService:PromptProductPurchase(player, 1234)
--== ScreenGui play
local player = game.Players.PlayerAdded:Wait()
local gui = Instance.new("ScreenGui")
gui.Parent = player:WaitForChild("PlayerGui")
local label = Instance.new("TextLabel")
label.Size = UDim2.new(1, 0, 0, 50)
label.Position = UDim2.fromScale(0, 0.2)
label.Text = "Welcome to my game!"
label.TextScaled = true
label.Parent = gui
--== TextButton play
local player = game.Players.PlayerAdded:Wait()
local gui = Instance.new("ScreenGui", player:WaitForChild("PlayerGui"))
local button = Instance.new("TextButton")
button.Size = UDim2.fromOffset(180, 50)
button.Position = UDim2.fromScale(0.5, 0.3)
button.AnchorPoint = Vector2.new(0.5, 0.5)
button.Text = "0 clicks"
button.TextSize = 22
button.Parent = gui
Instance.new("UICorner", button)
local clicks = 0
button.Activated:Connect(function()
	clicks += 1
	button.Text = clicks .. " clicks"
end)
--== UIListLayout play
local player = game.Players.PlayerAdded:Wait()
local gui = Instance.new("ScreenGui", player:WaitForChild("PlayerGui"))
local menu = Instance.new("Frame")
menu.Size = UDim2.fromOffset(200, 220)
menu.Position = UDim2.fromScale(0.5, 0.4)
menu.AnchorPoint = Vector2.new(0.5, 0.5)
menu.Parent = gui
local list = Instance.new("UIListLayout")
list.Padding = UDim.new(0, 8)
list.HorizontalAlignment = Enum.HorizontalAlignment.Center
list.VerticalAlignment = Enum.VerticalAlignment.Center
list.SortOrder = Enum.SortOrder.LayoutOrder
list.Parent = menu
for i, name in { "Play", "Shop", "Settings" } do
	local b = Instance.new("TextButton")
	b.LayoutOrder = i
	b.Size = UDim2.new(1, -20, 0, 44)
	b.Text = name
	b.TextSize = 20
	b.Parent = menu
end
--== BillboardGui
local npc = Instance.new("Part")
npc.Anchored = true
npc.Size = Vector3.new(3, 6, 3)
npc.Position = Vector3.new(0, 3, 0)
npc.Parent = workspace
local sign = Instance.new("BillboardGui")
sign.Size = UDim2.fromScale(8, 2)
sign.StudsOffset = Vector3.new(0, 5, 0)
sign.Parent = npc
local label = Instance.new("TextLabel")
label.Size = UDim2.fromScale(1, 1)
label.BackgroundTransparency = 1
label.TextColor3 = Color3.new(1, 1, 1)
label.TextStrokeTransparency = 0
label.TextScaled = true
label.Text = "Shopkeeper"
label.Parent = sign
--== SurfaceGui
local board = Instance.new("Part")
board.Anchored = true
board.Size = Vector3.new(12, 7, 1)
board.Position = Vector3.new(0, 5, 0)
board.Parent = workspace
local gui = Instance.new("SurfaceGui")
gui.Face = Enum.NormalId.Back
gui.Parent = board
local label = Instance.new("TextLabel")
label.Size = UDim2.fromScale(1, 1)
label.Text = "RULES\n1. Have fun"
label.TextScaled = true
label.Parent = gui
--== UserInputService play
local UserInputService = game:GetService("UserInputService")
UserInputService.InputBegan:Connect(function(input, used)
	if used then
		return -- a button took it
	end
	print(input.UserInputType.Name, input.Position.X, input.Position.Y)
end)
UserInputService.JumpRequest:Connect(function()
	print("Jump!")
end)
--== ContextActionService play
local ContextActionService = game:GetService("ContextActionService")
local player = game.Players.PlayerAdded:Wait()
local character = player.CharacterAdded:Wait()
ContextActionService:BindAction("Sprint", function(_, state)
	local fast = state == Enum.UserInputState.Begin
	character.Humanoid.WalkSpeed = fast and 40 or 16
end, true, Enum.KeyCode.LeftShift)
ContextActionService:SetTitle("Sprint", "Sprint")
--== Camera
local camera = workspace.CurrentCamera
camera.CameraType = Enum.CameraType.Scriptable
for i = 0, 180 do
	local angle = math.rad(i * 2)
	local eye = Vector3.new(math.sin(angle) * 30, 15, math.cos(angle) * 30)
	camera.CFrame = CFrame.lookAt(eye, Vector3.new(0, 2, 0))
	task.wait()
end
camera.CameraType = Enum.CameraType.Custom
--== TextChatService play
local TextChatService = game:GetService("TextChatService")
local command = Instance.new("TextChatCommand")
command.PrimaryAlias = "/jump"
command.Triggered:Connect(function(source)
	local player = game.Players:GetPlayerByUserId(source.UserId)
	player.Character.Humanoid.Jump = true
end)
command.Parent = TextChatService
print("Open the chat and type /jump")
--== StarterGui play
game.Players.PlayerAdded:Wait()
task.wait(1)
game:GetService("StarterGui"):SetCore("SendNotification", {
	Title = "Achievement!",
	Text = "You pressed Play",
	Duration = 4,
})
--== Teams play
local Teams = game:GetService("Teams")
for name, color in { Red = "Bright red", Blue = "Bright blue" } do
	local team = Instance.new("Team")
	team.Name = name
	team.TeamColor = BrickColor.new(color)
	team.Parent = Teams
end
local player = game.Players.PlayerAdded:Wait()
task.wait(1)
print(player.Name, "is on", player.Team.Name)
--== PhysicsService
local PhysicsService = game:GetService("PhysicsService")
PhysicsService:RegisterCollisionGroup("Ghosts")
PhysicsService:CollisionGroupSetCollidable("Ghosts", "Ghosts", false)
for i = 1, 4 do
	local ghost = Instance.new("Part")
	ghost.CollisionGroup = "Ghosts"
	ghost.Transparency = 0.5
	ghost.Size = Vector3.new(4, 4, 4)
	ghost.Position = Vector3.new(i, 4 + i * 5, 0)
	ghost.Parent = workspace
end
-- they pass through each other, but not through the floor
--== Vector3
local a = Vector3.new(3, 0, 4)
local b = Vector3.new(0, 10, 0)
print(a + b, a * 2)
print("Length:", a.Magnitude)
print("Direction:", a.Unit)
print("Distance:", (a - b).Magnitude)
print("Halfway:", a:Lerp(b, 0.5))
print("Dot:", a:Dot(b), "Cross:", a:Cross(b))
--== CFrame
local part = Instance.new("Part")
part.Anchored = true
part.Size = Vector3.new(2, 2, 6)
part.Parent = workspace
part.CFrame = CFrame.lookAt(Vector3.new(0, 5, 0), Vector3.new(10, 5, 10))
print("Facing:", part.CFrame.LookVector)
-- 8 studs in front of the part, whichever way it points
local front = part.CFrame * CFrame.new(0, 0, -8)
print("In front:", front.Position)
--== Color3
print(Color3.fromRGB(255, 128, 0))
print(Color3.fromHex("#3FA7D6"))
local red = Color3.new(1, 0, 0)
print(red:Lerp(Color3.new(0, 0, 1), 0.5))
print(red:ToHSV())
--== UDim2
local size = UDim2.new(0.5, 20, 0, 40)
print("Half the width plus 20 pixels, 40 high:", size)
print(size.X.Scale, size.X.Offset, size.Y.Offset)
--== Random
local dice = Random.new(42)
for i = 1, 5 do
	print(dice:NextInteger(1, 6))
end
print(dice:NextNumber())
--== TweenInfo
-- seconds, style, direction, repeats, reverses, delay
local info = TweenInfo.new(0.5, Enum.EasingStyle.Sine, Enum.EasingDirection.InOut, 3, true, 0)
local part = Instance.new("Part")
part.Anchored = true
part.Position = Vector3.new(0, 4, 0)
part.Parent = workspace
game:GetService("TweenService"):Create(part, info, { Size = Vector3.new(8, 8, 8) }):Play()
--== RaycastParams
local wall = Instance.new("Part")
wall.Name = "Wall"
wall.Anchored = true
wall.Position = Vector3.new(0, 5, 0)
wall.Parent = workspace
local params = RaycastParams.new()
params.FilterType = Enum.RaycastFilterType.Exclude
params.FilterDescendantsInstances = { wall }
local hit = workspace:Raycast(Vector3.new(0, 20, 0), Vector3.new(0, -50, 0), params)
print("Skipped the wall and hit", hit.Instance.Name)
--== Instance
local folder = Instance.new("Folder")
folder.Name = "Coins"
for i = 1, 3 do
	local coin = Instance.new("Part")
	coin.Name = "Coin" .. i
	coin.Parent = folder
	coin:SetAttribute("Worth", i * 10)
end
folder.Parent = workspace
print(folder:GetFullName(), #folder:GetChildren())
print(folder.Coin2:GetAttribute("Worth"), folder.Coin2:IsA("BasePart"))
folder.Coin1:Destroy()
print(folder:FindFirstChild("Coin1"))
--== math
print(math.floor(3.7), math.ceil(3.2), math.round(3.5))
print(math.clamp(120, 0, 100), math.sign(-4))
print(math.sqrt(81), math.pi)
print(math.random(1, 6), math.max(4, 9, 2))
print(math.lerp(0, 10, 0.25), math.map(5, 0, 10, 0, 100))
--== string
local s = "Hello, Roblox"
print(#s, string.upper(s), s:sub(1, 5))
print(s:find("Rob"), s:gsub("l", "L"))
print(string.format("%s has %d coins (%.1f%%)", "Sam", 12, 45.678))
for word in s:gmatch("%a+") do
	print(word)
end
print(table.concat(string.split("a,b,c", ","), " | "))
--== table
local t = { 5, 2, 9 }
table.insert(t, 7)
table.sort(t, function(a, b)
	return a > b
end)
print(table.concat(t, ", "), table.find(t, 9))
table.remove(t, 1)
print(#t, unpack(t))
--== task
task.spawn(function()
	print("1: runs at once")
end)
task.defer(function()
	print("3: runs after this")
end)
task.delay(1, function()
	print("4: a second later")
end)
print("2: carries on")
--== coroutine
local counter = coroutine.wrap(function()
	for i = 1, 3 do
		coroutine.yield(i)
	end
end)
print(counter(), counter(), counter())
--== buffer
local b = buffer.create(8)
buffer.writeu8(b, 0, 255)
buffer.writef32(b, 4, 1.5)
print(buffer.readu8(b, 0), buffer.readf32(b, 4), buffer.len(b))
--== bit32
print(bit32.band(12, 10), bit32.bor(12, 10), bit32.bxor(12, 10))
print(bit32.lshift(1, 4), string.format("%x", bit32.bnot(0)))
--== os
print(os.time(), os.date("%Y-%m-%d"))
local start = os.clock()
for i = 1, 100000 do end
print("Took", os.clock() - start, "seconds")
--== utf8
local s = "héllo"
print(#s, utf8.len(s))
for _, code in utf8.codes(s) do
	print(code, utf8.char(code))
end
