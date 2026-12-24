-- mode: --3d
local failures = 0
local function check(name, ok, got)
	if not ok then
		failures += 1
		print("FAILED", name, got)
	end
end
local p = Instance.new("Part")
p.Anchored = true
p.Parent = workspace
for _, c in { "ParticleEmitter", "Fire", "Smoke", "Sparkles", "PointLight", "SpotLight", "SurfaceLight", "Highlight", "SelectionBox", "SpecialMesh", "Decal", "Texture" } do
	Instance.new(c).Parent = p
end
p.ParticleEmitter:Emit(10)
local a, b = Instance.new("Attachment", p), Instance.new("Attachment", p)
b.Position = Vector3.new(4, 0, 0)
for _, c in { "Beam", "Trail" } do
	local x = Instance.new(c)
	x.Attachment0, x.Attachment1 = a, b
	x.Parent = p
end
local s = Instance.new("Sound")
s.SoundId = "rbxasset://sounds/electronicpingshort.wav"
s.Parent = p
local ended = false
s.Ended:Connect(function()
	ended = true
end)
s:Play()
check("playing", s.IsPlaying)
task.wait(0.6)
check("ended", ended and not s.IsPlaying)
local cam = workspace.CurrentCamera
cam.CameraType = Enum.CameraType.Scriptable
cam.CFrame = CFrame.lookAt(Vector3.new(0, 10, 20), Vector3.zero)
local at, on = cam:WorldToViewportPoint(Vector3.zero)
check("middle", on and math.abs(at.X - cam.ViewportSize.X / 2) < 0.01 and math.abs(at.Y - cam.ViewportSize.Y / 2) < 0.01, at)
local r = cam:ViewportPointToRay(at.X, at.Y)
check("ray", r.Direction:Dot((Vector3.zero - cam.CFrame.Position).Unit) > 0.9999, r)
local l = game.Lighting
l.TimeOfDay = "06:30:00"
check("clock", l.ClockTime == 6.5 and l:GetMinutesAfterMidnight() == 390, l.ClockTime)
l:SetMinutesAfterMidnight(12 * 60)
check("sun", l:GetSunDirection().Y > 0.9, l:GetSunDirection())
print(failures == 0 and "all good" or failures .. " failed")
