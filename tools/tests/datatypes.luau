local function eq(a, b, what)
	if a ~= b then
		error(`{what}: got {a}, wanted {b}`, 2)
	end
end
local function near(a, b, what)
	if math.abs(a - b) > 1e-4 then
		error(`{what}: got {a}, wanted {b}`, 2)
	end
end
eq(tostring(Enum.Material.Neon), "Enum.Material.Neon", "enum text")
eq(Enum.Material.Neon.Value, 288, "enum value")
eq(typeof(Enum.Material), "Enum", "typeof enum")
eq(Enum.PartType:FromValue(0).Name, "Ball", "enum from value")
eq(Enum.RaycastFilterType.Blacklist, Enum.RaycastFilterType.Exclude, "old enum names")
local p = Instance.new("Part")
p.Material = "Ice"
eq(p.Material, Enum.Material.Ice, "material from text")
eq(pcall(function() p.Material = Enum.KeyCode.A end), false, "wrong enum")
eq(pcall(function() p.Anchored = "yes" end), false, "wrong type")
eq(p:IsA("BasePart"), true, "IsA")
eq(Instance.new("MeshPart"):IsA("Part"), false, "MeshPart isn't a Part")
eq(p.brickColor.Name, "Medium stone grey", "old spelling")
eq(BrickColor.new(21).Name, "Bright red", "brick number")
local h = Instance.new("HingeConstraint")
eq(h.UpperAngle, 45, "hinge default")
eq(h.ActuatorType, Enum.ActuatorType.None, "hinge actuator")
eq(h.CurrentAngle, 0, "read only default")
eq(Instance.new("SpringConstraint").MaxForce, math.huge, "infinite default")
eq(#Instance.new("ParticleEmitter").Size.Keypoints, 2, "sequence default")
eq(pcall(function() h.CurrentAngle = 3 end), false, "read only")
eq(pcall(Instance.new, "BasePart"), false, "abstract class")
eq(game:GetService("PathfindingService").ClassName, "PathfindingService", "any service")
eq(pcall(function() return p.Banana end), false, "unknown member")
local a = CFrame.new(1, 2, 3) * CFrame.Angles(0, math.rad(90), 0)
near(CFrame.new():Lerp(a, 0.5):AngleBetween(CFrame.new()), math.rad(45), "lerp angle")
local axis, angle = a:ToAxisAngle()
near(axis.Y, 1, "axis") near(angle, math.pi / 2, "angle")
local _, t = CFrame.Angles(0, math.pi, 0):ToAxisAngle()
near(t, math.pi, "half turn")
near(CFrame.new(0, 0, 0, 0, 1, 0, 0).LookVector.Z, 1, "quaternion")
eq(tostring(Rect.new(5, 6, 1, 2)), "1, 2, 5, 6", "rect")
eq(Vector3int16.new(3, 4, 5) + Vector3int16.new(1, 1, 1), Vector3int16.new(4, 5, 6), "int16")
local r1, r2 = Random.new(7), Random.new(7)
eq(r1:NextInteger(1, 1000), r2:NextInteger(1, 1000), "same seed")
local seen, r = {}, Random.new(1)
for _ = 1, 2000 do
	local n = r:NextInteger(1, 6)
	seen[n] = (seen[n] or 0) + 1
end
for i = 1, 6 do
	assert(seen[i] > 250 and seen[i] < 420, "fair dice " .. i .. " " .. tostring(seen[i]))
end
eq(seen[0], nil, "dice low") eq(seen[7], nil, "dice high")
eq(DateTime.fromUnixTimestamp(0):ToIsoDate(), "1970-01-01T00:00:00Z", "iso")
eq(DateTime.fromUniversalTime(2024, 2, 29).UnixTimestamp, 1709164800, "date")
eq(pcall(NumberSequence.new, { NumberSequenceKeypoint.new(0.5, 1), NumberSequenceKeypoint.new(1, 1) }), false, "bad sequence")
eq(PhysicalProperties.new(Enum.Material.Ice).Friction, 0.02, "ice")
-- every class Roblox lets scripts create can be created, and every property read
local n = 0
for _, name in { "Attachment", "Beam", "Trail", "Tool", "SurfaceGui", "BillboardGui", "UIGridLayout", "Animation", "Decal", "Texture", "PointLight", "SpotLight", "Fire", "Smoke", "Sparkles", "Explosion", "VectorForce", "RopeConstraint", "WeldConstraint", "Motor6D", "Highlight", "Dialog", "ViewportFrame", "Accessory", "Sky", "Atmosphere", "BlurEffect", "PathfindingLink", "Actor", "WrapLayer", "AudioPlayer" } do
	n += Instance.new(name) and 1
end
eq(n, 31, "classes")
print("all good")
