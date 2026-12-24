-- mode: --play
-- EVENTS: 60:bot join	Zoe,120:bot fire	Zoe	ReplicatedStorage.Buy	-5,150:bot list	,160:bot chat	Zoe	hi,170:bot die	Zoe,190:bot leave	Zoe
local Players = game:GetService("Players")
local buy = Instance.new("RemoteEvent")
buy.Name = "Buy"
buy.Parent = game.ReplicatedStorage
local seen = {}
Players.PlayerAdded:Connect(function(p)
	if p.Name == "Zoe" then
		seen.join = true
		p.Chatted:Connect(function(text) seen.chat = text end)
		p.CharacterAdded:Connect(function(c)
			c:WaitForChild("Humanoid").Died:Connect(function() seen.died = true end)
		end)
		buy:FireClient(p, "welcome", { 1, 2 }, 5)
	end
end)
Players.PlayerRemoving:Connect(function(p) seen.left = p.Name end)
buy.OnServerEvent:Connect(function(p, n) seen.fire = `{p.Name} {n}` end)
task.wait(6)
local bad = 0
for name, want in { join = true, chat = "hi", died = true, left = "Zoe", fire = "Zoe -5" } do
	if seen[name] ~= want then
		bad += 1
		print("FAILED", name, seen[name])
	end
end
print(if bad == 0 then "all good" else bad .. " failed")
