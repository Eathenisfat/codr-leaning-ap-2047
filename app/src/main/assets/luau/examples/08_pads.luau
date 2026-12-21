-- Speed pad, jump pad and a healing pad. Press Play and walk onto them.
local function pad(name, x, color)
    local p = Instance.new("Part")
    p.Name = name
    p.Size = Vector3.new(8, 1, 8)
    p.Position = Vector3.new(x, 0.5, -12)
    p.Color = color
    p.Anchored = true
    p.Parent = workspace
    return p
end

local function humanoidFrom(hit)
    return hit.Parent:FindFirstChild("Humanoid")
end

pad("SpeedPad", -12, Color3.fromRGB(60, 200, 255)).Touched:Connect(function(hit)
    local h = humanoidFrom(hit)
    if h and h.WalkSpeed < 40 then
        h.WalkSpeed = 40
        print("Speed boost for 5 seconds")
        task.delay(5, function()
            h.WalkSpeed = 16
        end)
    end
end)

pad("JumpPad", 0, Color3.fromRGB(120, 230, 90)).Touched:Connect(function(hit)
    local h = humanoidFrom(hit)
    if h then
        h.JumpPower = 110
        print("Super jump! Hold jump")
    end
end)

local hurt = pad("Spikes", 12, Color3.fromRGB(230, 70, 60))
hurt.Touched:Connect(function(hit)
    local h = humanoidFrom(hit)
    if h then
        h:TakeDamage(25)
        print("Ouch! Health:", h.Health)
    end
end)

-- a high platform to test the jump pad on
local ledge = Instance.new("Part")
ledge.Size = Vector3.new(10, 1, 10)
ledge.Position = Vector3.new(0, 22, -30)
ledge.Anchored = true
ledge.Parent = workspace

game:GetService("Players").PlayerAdded:Connect(function(player)
    player.CharacterAdded:Connect(function(character)
        local h = character:WaitForChild("Humanoid")
        h.HealthChanged:Connect(function(health)
            if health < h.MaxHealth then
                -- slowly heal back up
                task.wait(1)
                if h.Health > 0 then
                    h.Health = math.min(h.MaxHealth, h.Health + 10)
                end
            end
        end)
    end)
end)
