--== World
part("SpeedPad", Vector3.new(8, 1, 8), Vector3.new(-12, 0.5, -12), Color3.fromRGB(60, 200, 255))
part("JumpPad", Vector3.new(8, 1, 8), Vector3.new(0, 0.5, -12), Color3.fromRGB(120, 230, 90))
part("Spikes", Vector3.new(8, 1, 8), Vector3.new(12, 0.5, -12), Color3.fromRGB(230, 70, 60))
-- high up, to try the jump pad on
part("Ledge", Vector3.new(10, 1, 10), Vector3.new(0, 22, -30))
--== Main
-- Speed pad, jump pad and a pad that hurts. Press Play and walk onto them.
local function humanoidFrom(hit)
    return hit.Parent:FindFirstChild("Humanoid")
end

workspace.SpeedPad.Touched:Connect(function(hit)
    local h = humanoidFrom(hit)
    if h and h.WalkSpeed < 40 then
        h.WalkSpeed = 40
        print("Speed boost for 5 seconds")
        task.delay(5, function()
            h.WalkSpeed = 16
        end)
    end
end)

workspace.JumpPad.Touched:Connect(function(hit)
    local h = humanoidFrom(hit)
    if h then
        h.JumpPower = 110
        print("Super jump! Hold jump")
    end
end)

workspace.Spikes.Touched:Connect(function(hit)
    local h = humanoidFrom(hit)
    if h then
        h:TakeDamage(25)
        print("Ouch! Health:", h.Health)
    end
end)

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
