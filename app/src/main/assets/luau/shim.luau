--!nocheck
-- Codr's imitation of the Roblox engine API, for learning.
-- Every Roblox class, property and enum exists here (api.luau, generated from Roblox's API dump).
-- The ones written out below also do something; the rest only remember what you set.

local OUT, CLOCK, SLEEP, MODE = __out, __clock, __sleep, __mode
local PART, PARTDEL, PARTPOS, POLL, CHAR = __part, __partdel, __partpos, __poll, __char
local COMPILE, EVENTS, GUI, STORE = __compile, __events, __gui, __store
local HASPROJECT = __hasproject()
local HASSCRIPTS = HASPROJECT or __scripts ~= nil
local API = __codr_api
__codr_api = nil
__out, __clock, __sleep, __mode, __part, __partdel, __partpos, __poll, __char = nil, nil, nil, nil, nil, nil, nil, nil, nil
__compile, __events, __gui, __store, __hasproject = nil, nil, nil, nil, nil

-- "text": no 3D view. "3d": parts are drawn. "play": parts are drawn and you walk around as a character.
local IS_PLAY = MODE() == "play"
local IS3D = MODE() == "3d" or IS_PLAY
local rawtypeof = typeof
local type = type

local function fmtArgs(...)
	local n = select("#", ...)
	local parts = table.create(n)
	for i = 1, n do
		parts[i] = tostring((select(i, ...)))
	end
	return table.concat(parts, " ")
end

print = function(...)
	OUT(0, fmtArgs(...))
end
warn = function(...)
	OUT(1, fmtArgs(...))
end

-- which "kind" (Vector3, Instance...) a shim table is
local kindOf = setmetatable({}, { __mode = "k" })

typeof = function(v)
	local k = kindOf[v]
	if k then
		return k
	end
	return rawtypeof(v)
end

local function num(n)
	-- prints 1 instead of 1.0, keeps fractions short like Roblox does in Output
	if n == math.floor(n) and math.abs(n) < 1e15 then
		return string.format("%d", n)
	end
	local s = string.format("%.4f", n):gsub("0+$", ""):gsub("%.$", "")
	return s
end

local function expect(value, kind, what)
	if typeof(value) ~= kind then
		error(string.format("Unable to assign property %s. %s expected, got %s", what, kind, typeof(value)), 3)
	end
end

------------------------------------------------------------------------------------------
-- Vector3
------------------------------------------------------------------------------------------
local V3 = {}
local V3mt = {}
local function v3(x, y, z)
	local v = setmetatable({ x or 0, y or 0, z or 0 }, V3mt)
	kindOf[v] = "Vector3"
	return v
end
local function isV3(v)
	return kindOf[v] == "Vector3"
end

local v3methods = {}
function v3methods.Dot(a, b)
	return a[1] * b[1] + a[2] * b[2] + a[3] * b[3]
end
function v3methods.Cross(a, b)
	return v3(a[2] * b[3] - a[3] * b[2], a[3] * b[1] - a[1] * b[3], a[1] * b[2] - a[2] * b[1])
end
function v3methods.Lerp(a, b, t)
	return v3(a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, a[3] + (b[3] - a[3]) * t)
end
function v3methods.FuzzyEq(a, b, eps)
	eps = eps or 1e-5
	return math.abs(a[1] - b[1]) <= eps and math.abs(a[2] - b[2]) <= eps and math.abs(a[3] - b[3]) <= eps
end
function v3methods.Abs(a)
	return v3(math.abs(a[1]), math.abs(a[2]), math.abs(a[3]))
end
function v3methods.Floor(a)
	return v3(math.floor(a[1]), math.floor(a[2]), math.floor(a[3]))
end
function v3methods.Min(a, b)
	return v3(math.min(a[1], b[1]), math.min(a[2], b[2]), math.min(a[3], b[3]))
end
function v3methods.Max(a, b)
	return v3(math.max(a[1], b[1]), math.max(a[2], b[2]), math.max(a[3], b[3]))
end

V3mt.__index = function(v, k)
	if k == "X" or k == "x" then
		return v[1]
	elseif k == "Y" or k == "y" then
		return v[2]
	elseif k == "Z" or k == "z" then
		return v[3]
	elseif k == "Magnitude" or k == "magnitude" then
		return math.sqrt(v[1] * v[1] + v[2] * v[2] + v[3] * v[3])
	elseif k == "Unit" or k == "unit" then
		local m = math.sqrt(v[1] * v[1] + v[2] * v[2] + v[3] * v[3])
		if m == 0 then
			return v3(0 / 0, 0 / 0, 0 / 0)
		end
		return v3(v[1] / m, v[2] / m, v[3] / m)
	end
	local m = v3methods[k]
	if m then
		return m
	end
	error(tostring(k) .. " is not a valid member of Vector3", 2)
end
V3mt.__newindex = function(_, k)
	error(tostring(k) .. " cannot be assigned to", 2)
end
V3mt.__add = function(a, b)
	if not isV3(a) or not isV3(b) then
		error("attempt to perform arithmetic (add) on " .. typeof(a) .. " and " .. typeof(b), 2)
	end
	return v3(a[1] + b[1], a[2] + b[2], a[3] + b[3])
end
V3mt.__sub = function(a, b)
	if not isV3(a) or not isV3(b) then
		error("attempt to perform arithmetic (sub) on " .. typeof(a) .. " and " .. typeof(b), 2)
	end
	return v3(a[1] - b[1], a[2] - b[2], a[3] - b[3])
end
V3mt.__mul = function(a, b)
	if type(a) == "number" then
		return v3(a * b[1], a * b[2], a * b[3])
	elseif type(b) == "number" then
		return v3(a[1] * b, a[2] * b, a[3] * b)
	end
	return v3(a[1] * b[1], a[2] * b[2], a[3] * b[3])
end
V3mt.__div = function(a, b)
	if type(b) == "number" then
		return v3(a[1] / b, a[2] / b, a[3] / b)
	elseif type(a) == "number" then
		return v3(a / b[1], a / b[2], a / b[3])
	end
	return v3(a[1] / b[1], a[2] / b[2], a[3] / b[3])
end
V3mt.__unm = function(a)
	return v3(-a[1], -a[2], -a[3])
end
V3mt.__eq = function(a, b)
	return a[1] == b[1] and a[2] == b[2] and a[3] == b[3]
end
V3mt.__tostring = function(v)
	return num(v[1]) .. ", " .. num(v[2]) .. ", " .. num(v[3])
end

V3.new = function(x, y, z)
	return v3(tonumber(x) or 0, tonumber(y) or 0, tonumber(z) or 0)
end
V3.zero = v3(0, 0, 0)
V3.one = v3(1, 1, 1)
V3.xAxis = v3(1, 0, 0)
V3.yAxis = v3(0, 1, 0)
V3.zAxis = v3(0, 0, 1)
Vector3 = V3

------------------------------------------------------------------------------------------
-- Color3 / BrickColor
------------------------------------------------------------------------------------------
local C3mt = {}
local function c3(r, g, b)
	local c = setmetatable({ r, g, b }, C3mt)
	kindOf[c] = "Color3"
	return c
end
local c3methods = {}
function c3methods.Lerp(a, b, t)
	return c3(a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, a[3] + (b[3] - a[3]) * t)
end
function c3methods.ToHex(c)
	local function h(x)
		return string.format("%02X", math.clamp(math.floor(x * 255 + 0.5), 0, 255))
	end
	return h(c[1]) .. h(c[2]) .. h(c[3])
end
function c3methods.ToHSV(c)
	local r, g, b = c[1], c[2], c[3]
	local mx, mn = math.max(r, g, b), math.min(r, g, b)
	local d = mx - mn
	local hue = 0
	if d ~= 0 then
		if mx == r then
			hue = ((g - b) / d) % 6
		elseif mx == g then
			hue = (b - r) / d + 2
		else
			hue = (r - g) / d + 4
		end
		hue = hue / 6
	end
	return hue, (mx == 0) and 0 or d / mx, mx
end
C3mt.__index = function(c, k)
	if k == "R" or k == "r" then
		return c[1]
	elseif k == "G" or k == "g" then
		return c[2]
	elseif k == "B" or k == "b" then
		return c[3]
	end
	local m = c3methods[k]
	if m then
		return m
	end
	error(tostring(k) .. " is not a valid member of Color3", 2)
end
C3mt.__newindex = function(_, k)
	error(tostring(k) .. " cannot be assigned to", 2)
end
C3mt.__eq = function(a, b)
	return a[1] == b[1] and a[2] == b[2] and a[3] == b[3]
end
C3mt.__tostring = function(c)
	return num(c[1]) .. ", " .. num(c[2]) .. ", " .. num(c[3])
end

local function hsv(h, s, v)
	h = (h % 1) * 6
	local i = math.floor(h)
	local f = h - i
	local p, q, t = v * (1 - s), v * (1 - s * f), v * (1 - s * (1 - f))
	if i == 0 then
		return c3(v, t, p)
	elseif i == 1 then
		return c3(q, v, p)
	elseif i == 2 then
		return c3(p, v, t)
	elseif i == 3 then
		return c3(p, q, v)
	elseif i == 4 then
		return c3(t, p, v)
	end
	return c3(v, p, q)
end

Color3 = {
	new = function(r, g, b)
		return c3(tonumber(r) or 0, tonumber(g) or 0, tonumber(b) or 0)
	end,
	fromRGB = function(r, g, b)
		return c3((tonumber(r) or 0) / 255, (tonumber(g) or 0) / 255, (tonumber(b) or 0) / 255)
	end,
	fromHSV = hsv,
	fromHex = function(hex)
		hex = tostring(hex):gsub("#", "")
		local r, g, b = tonumber(hex:sub(1, 2), 16), tonumber(hex:sub(3, 4), 16), tonumber(hex:sub(5, 6), 16)
		if not (r and g and b) then
			error("Unable to convert characters to hex value", 2)
		end
		return c3(r / 255, g / 255, b / 255)
	end,
}

local brickColors = API.brickColors -- { name, r, g, b, number }
local brickByName, brickByNumber = {}, {}
for _, e in brickColors do
	brickByName[e[1]] = e
	brickByNumber[e[5]] = e
end
local GREY = brickByNumber[194]
local BCmt = {}
local function bc(entry)
	local b = setmetatable({ entry }, BCmt)
	kindOf[b] = "BrickColor"
	return b
end
BCmt.__index = function(b, k)
	local e = b[1]
	if k == "Name" then
		return e[1]
	elseif k == "Color" then
		return c3(e[2] / 255, e[3] / 255, e[4] / 255)
	elseif k == "Number" then
		return e[5]
	elseif k == "r" then
		return e[2] / 255
	elseif k == "g" then
		return e[3] / 255
	elseif k == "b" then
		return e[4] / 255
	end
	error(tostring(k) .. " is not a valid member of BrickColor", 2)
end
BCmt.__eq = function(a, b)
	return a[1] == b[1]
end
BCmt.__tostring = function(b)
	return b[1][1]
end
local function nearestBrick(c)
	local best, bestD = GREY, math.huge
	for _, e in brickColors do
		local d = (e[2] / 255 - c[1]) ^ 2 + (e[3] / 255 - c[2]) ^ 2 + (e[4] / 255 - c[3]) ^ 2
		if d < bestD then
			best, bestD = e, d
		end
	end
	return bc(best)
end
BrickColor = {
	new = function(a, g, b)
		if type(a) == "string" then
			return bc(brickByName[a] or GREY) -- Roblox falls back to grey too
		elseif kindOf[a] == "Color3" then
			return nearestBrick(a)
		elseif type(a) == "number" and g then
			return nearestBrick(c3(a, g, b))
		end
		return bc(brickByNumber[a] or GREY)
	end,
	random = function()
		return bc(brickColors[math.random(#brickColors)])
	end,
}
BrickColor.Random = BrickColor.random
for short, full in { Red = "Bright red", Green = "Dark green", Blue = "Bright blue", White = "White", Black = "Black", Yellow = "Bright yellow", Gray = "Medium stone grey", DarkGray = "Dark stone grey" } do
	BrickColor[short] = function()
		return bc(brickByName[full])
	end
end

------------------------------------------------------------------------------------------
-- CFrame (position + 3x3 rotation, row major)
------------------------------------------------------------------------------------------
local CFmt = {}
local function cf(x, y, z, r)
	local c = setmetatable({ x, y, z, r or { 1, 0, 0, 0, 1, 0, 0, 0, 1 } }, CFmt)
	kindOf[c] = "CFrame"
	return c
end
local function matmul(a, b)
	return {
		a[1] * b[1] + a[2] * b[4] + a[3] * b[7],
		a[1] * b[2] + a[2] * b[5] + a[3] * b[8],
		a[1] * b[3] + a[2] * b[6] + a[3] * b[9],
		a[4] * b[1] + a[5] * b[4] + a[6] * b[7],
		a[4] * b[2] + a[5] * b[5] + a[6] * b[8],
		a[4] * b[3] + a[5] * b[6] + a[6] * b[9],
		a[7] * b[1] + a[8] * b[4] + a[9] * b[7],
		a[7] * b[2] + a[8] * b[5] + a[9] * b[8],
		a[7] * b[3] + a[8] * b[6] + a[9] * b[9],
	}
end
local function rotX(a)
	local c, s = math.cos(a), math.sin(a)
	return { 1, 0, 0, 0, c, -s, 0, s, c }
end
local function rotY(a)
	local c, s = math.cos(a), math.sin(a)
	return { c, 0, s, 0, 1, 0, -s, 0, c }
end
local function rotZ(a)
	local c, s = math.cos(a), math.sin(a)
	return { c, -s, 0, s, c, 0, 0, 0, 1 }
end
local function transform(c, x, y, z)
	local r = c[4]
	return r[1] * x + r[2] * y + r[3] * z + c[1], r[4] * x + r[5] * y + r[6] * z + c[2], r[7] * x + r[8] * y + r[9] * z + c[3]
end
local function transpose(r)
	return { r[1], r[4], r[7], r[2], r[5], r[8], r[3], r[6], r[9] }
end
-- YXZ order, returns radians (same as Roblox ToOrientation)
local function toOrientation(r)
	local x = math.asin(math.clamp(-r[6], -1, 1))
	local y, z
	if math.abs(r[6]) < 0.99999 then
		y = math.atan2(r[3], r[9])
		z = math.atan2(r[4], r[5])
	else
		y = math.atan2(-r[7], r[1])
		z = 0
	end
	return x, y, z
end

local cfmethods = {}
function cfmethods.Inverse(c)
	local rt = transpose(c[4])
	local x = -(rt[1] * c[1] + rt[2] * c[2] + rt[3] * c[3])
	local y = -(rt[4] * c[1] + rt[5] * c[2] + rt[6] * c[3])
	local z = -(rt[7] * c[1] + rt[8] * c[2] + rt[9] * c[3])
	return cf(x, y, z, rt)
end
function cfmethods.Lerp(a, b, t)
	-- position is interpolated; rotation is interpolated per matrix entry and re-orthogonalised
	local r = {}
	for i = 1, 9 do
		r[i] = a[4][i] + (b[4][i] - a[4][i]) * t
	end
	local function norm(i)
		local m = math.sqrt(r[i] ^ 2 + r[i + 3] ^ 2 + r[i + 6] ^ 2)
		if m > 0 then
			r[i], r[i + 3], r[i + 6] = r[i] / m, r[i + 3] / m, r[i + 6] / m
		end
	end
	norm(1)
	norm(2)
	norm(3)
	return cf(a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, a[3] + (b[3] - a[3]) * t, r)
end
function cfmethods.ToOrientation(c)
	return toOrientation(c[4])
end
function cfmethods.ToEulerAnglesYXZ(c)
	return toOrientation(c[4])
end
function cfmethods.PointToWorldSpace(c, v)
	return v3(transform(c, v[1], v[2], v[3]))
end
function cfmethods.PointToObjectSpace(c, v)
	local inv = cfmethods.Inverse(c)
	return v3(transform(inv, v[1], v[2], v[3]))
end
function cfmethods.ToWorldSpace(a, b)
	return a * b
end
function cfmethods.ToObjectSpace(a, b)
	return cfmethods.Inverse(a) * b
end
function cfmethods.GetComponents(c)
	local r = c[4]
	return c[1], c[2], c[3], r[1], r[2], r[3], r[4], r[5], r[6], r[7], r[8], r[9]
end
cfmethods.components = cfmethods.GetComponents

CFmt.__index = function(c, k)
	if k == "Position" or k == "p" then
		return v3(c[1], c[2], c[3])
	elseif k == "X" then
		return c[1]
	elseif k == "Y" then
		return c[2]
	elseif k == "Z" then
		return c[3]
	elseif k == "LookVector" or k == "lookVector" then
		return v3(-c[4][3], -c[4][6], -c[4][9])
	elseif k == "RightVector" or k == "XVector" or k == "rightVector" then
		return v3(c[4][1], c[4][4], c[4][7])
	elseif k == "UpVector" or k == "YVector" or k == "upVector" then
		return v3(c[4][2], c[4][5], c[4][8])
	elseif k == "ZVector" then
		return v3(c[4][3], c[4][6], c[4][9])
	elseif k == "Rotation" then
		return cf(0, 0, 0, c[4])
	end
	local m = cfmethods[k]
	if m then
		return m
	end
	error(tostring(k) .. " is not a valid member of CFrame", 2)
end
CFmt.__newindex = function(_, k)
	error(tostring(k) .. " cannot be assigned to", 2)
end
CFmt.__mul = function(a, b)
	if kindOf[b] == "CFrame" then
		local x, y, z = transform(a, b[1], b[2], b[3])
		return cf(x, y, z, matmul(a[4], b[4]))
	elseif isV3(b) then
		return v3(transform(a, b[1], b[2], b[3]))
	end
	error("CFrame can only be multiplied by a CFrame or a Vector3", 2)
end
CFmt.__add = function(a, b)
	return cf(a[1] + b[1], a[2] + b[2], a[3] + b[3], a[4])
end
CFmt.__sub = function(a, b)
	return cf(a[1] - b[1], a[2] - b[2], a[3] - b[3], a[4])
end
CFmt.__eq = function(a, b)
	for i = 1, 3 do
		if a[i] ~= b[i] then
			return false
		end
	end
	for i = 1, 9 do
		if a[4][i] ~= b[4][i] then
			return false
		end
	end
	return true
end
CFmt.__tostring = function(c)
	local out = { num(c[1]), num(c[2]), num(c[3]) }
	for i = 1, 9 do
		out[#out + 1] = num(c[4][i])
	end
	return table.concat(out, ", ")
end

local function lookAt(px, py, pz, tx, ty, tz)
	local fx, fy, fz = tx - px, ty - py, tz - pz
	local m = math.sqrt(fx * fx + fy * fy + fz * fz)
	if m == 0 then
		return cf(px, py, pz)
	end
	fx, fy, fz = fx / m, fy / m, fz / m
	-- right = forward x up
	local rx, ry, rz = fy * 0 - fz * 1, fz * 0 - fx * 0, fx * 1 - fy * 0
	local rm = math.sqrt(rx * rx + ry * ry + rz * rz)
	if rm < 1e-6 then
		rx, ry, rz = 1, 0, 0
	else
		rx, ry, rz = rx / rm, ry / rm, rz / rm
	end
	local ux, uy, uz = ry * fz - rz * fy, rz * fx - rx * fz, rx * fy - ry * fx
	-- columns: right, up, back(-forward)
	return cf(px, py, pz, { rx, ux, -fx, ry, uy, -fy, rz, uz, -fz })
end

CFrame = {
	new = function(a, b, c, ...)
		if a == nil then
			return cf(0, 0, 0)
		elseif isV3(a) then
			if isV3(b) then
				return lookAt(a[1], a[2], a[3], b[1], b[2], b[3])
			end
			return cf(a[1], a[2], a[3])
		end
		local extra = { ... }
		if #extra == 9 then
			return cf(a, b, c, extra)
		end
		return cf(tonumber(a) or 0, tonumber(b) or 0, tonumber(c) or 0)
	end,
	Angles = function(rx, ry, rz)
		return cf(0, 0, 0, matmul(matmul(rotX(rx or 0), rotY(ry or 0)), rotZ(rz or 0)))
	end,
	fromOrientation = function(rx, ry, rz)
		return cf(0, 0, 0, matmul(matmul(rotY(ry or 0), rotX(rx or 0)), rotZ(rz or 0)))
	end,
	lookAt = function(at, target)
		return lookAt(at[1], at[2], at[3], target[1], target[2], target[3])
	end,
	identity = nil,
}
CFrame.fromEulerAnglesXYZ = CFrame.Angles
CFrame.fromEulerAnglesYXZ = CFrame.fromOrientation
CFrame.identity = cf(0, 0, 0)

------------------------------------------------------------------------------------------
-- Enum
------------------------------------------------------------------------------------------
local EnumItemMt = {}
EnumItemMt.__index = {
	IsA = function(self, enumName)
		return tostring(self.EnumType) == enumName
	end,
}
EnumItemMt.__tostring = function(e)
	return "Enum." .. tostring(e.EnumType) .. "." .. e.Name
end
local enumGroups = {}
local enumLists = {}
local function enumFind(name, key)
	-- by name or by number, the way properties accept them
	local _ = Enum[name]
	for _, item in enumLists[name] do
		if item.Name == key or item.Value == key then
			return item
		end
	end
	if type(key) == "string" then
		return rawget(enumGroups[name], key)
	end
	return nil
end
Enum = setmetatable({}, {
	__index = function(_, name)
		if name == "GetEnums" then
			return function()
				local all = {}
				for n in API.enums do
					table.insert(all, Enum[n])
				end
				return all
			end
		end
		local g = enumGroups[name]
		if g then
			return g
		end
		local text = API.enums[name]
		if not text then
			error(tostring(name) .. ' is not a valid member of "Enum"', 2)
		end
		g = {}
		local list, byValue = {}, {}
		for itemName, value in string.gmatch(text, "([^:;]+):(%-?%d+)") do
			value = tonumber(value)
			local item = byValue[value]
			if not item then
				item = table.freeze(setmetatable({ Name = itemName, Value = value, EnumType = g }, EnumItemMt))
				kindOf[item] = "EnumItem"
				byValue[value] = item
				table.insert(list, item)
			end
			g[itemName] = item
		end
		table.sort(list, function(a, b)
			return a.Value < b.Value
		end)
		local methods = {
			GetEnumItems = function()
				return table.clone(list)
			end,
			FromName = function(_, n)
				return rawget(g, n)
			end,
			FromValue = function(_, v)
				return byValue[v]
			end,
		}
		setmetatable(g, {
			__index = function(_, k)
				if methods[k] then
					return methods[k]
				end
				error(tostring(k) .. ' is not a valid member of "Enum.' .. name .. '"', 2)
			end,
			__newindex = function(_, k)
				error(tostring(k) .. " cannot be assigned to", 2)
			end,
			__tostring = function()
				return name
			end,
		})
		kindOf[g] = "Enum"
		enumGroups[name] = g
		enumLists[name] = list
		return g
	end,
	__tostring = function()
		return "Enums"
	end,
})
kindOf[Enum] = "Enums"

------------------------------------------------------------------------------------------
-- Scheduler (task library)
------------------------------------------------------------------------------------------
local sleeping = {} -- { co, wake, args }
local seq = 0
local heartbeatSignal -- set later
local touchListeners = 0

local function report(co, err)
	local msg = tostring(err)
	OUT(2, msg)
end

local function resume(co, ...)
	if coroutine.status(co) ~= "suspended" then
		return
	end
	local ok, err = coroutine.resume(co, ...)
	if not ok then
		report(co, err)
	end
end

local function park(co, wake, ...)
	seq += 1
	table.insert(sleeping, { co = co, wake = wake, seq = seq, args = table.pack(...) })
end

local function toThread(f)
	if type(f) == "thread" then
		return f
	elseif type(f) == "function" then
		return coroutine.create(f)
	end
	error("invalid argument #1 to 'spawn' (function or thread expected)", 3)
end

local function taskWait(t)
	t = tonumber(t) or 0
	local co = coroutine.running()
	local start = CLOCK()
	park(co, start + math.max(t, 1 / 60))
	coroutine.yield()
	return CLOCK() - start
end

task = {
	wait = taskWait,
	spawn = function(f, ...)
		local co = toThread(f)
		resume(co, ...)
		return co
	end,
	defer = function(f, ...)
		local co = toThread(f)
		park(co, CLOCK(), ...)
		return co
	end,
	delay = function(t, f, ...)
		local co = toThread(f)
		park(co, CLOCK() + (tonumber(t) or 0), ...)
		return co
	end,
	cancel = function(co)
		for i = #sleeping, 1, -1 do
			if sleeping[i].co == co then
				table.remove(sleeping, i)
			end
		end
		if coroutine.status(co) == "suspended" then
			coroutine.close(co)
		end
	end,
}
wait = function(t)
	local elapsed = taskWait(t)
	return elapsed, CLOCK()
end
spawn = function(f)
	task.defer(f)
end
delay = function(t, f)
	task.delay(t, f)
end
-- the time of day at CLOCK() == 0: two clocks read at once would jump when only one of them starts a new second
local dayStart = os.time() - CLOCK()
tick = function()
	return dayStart + CLOCK()
end
time = function()
	return CLOCK()
end
elapsedTime = time

------------------------------------------------------------------------------------------
-- Signals
------------------------------------------------------------------------------------------
local SignalMt = {}
SignalMt.__index = SignalMt
local ConnMt = {}
ConnMt.__index = ConnMt
function ConnMt:Disconnect()
	if self.Connected then
		self.Connected = false
		local list = self._signal._conns
		for i, c in list do
			if c == self then
				table.remove(list, i)
				break
			end
		end
		if self._signal._onChange then
			self._signal._onChange(-1)
		end
	end
end
ConnMt.disconnect = ConnMt.Disconnect

local function newSignal(name, onChange)
	local s = setmetatable({ _conns = {}, _waiting = {}, _name = name, _onChange = onChange }, SignalMt)
	kindOf[s] = "RBXScriptSignal"
	return s
end
function SignalMt:Connect(fn)
	if type(fn) ~= "function" then
		error("Attempt to connect failed: Passed value is not a function", 2)
	end
	local c = setmetatable({ Connected = true, _fn = fn, _signal = self }, ConnMt)
	kindOf[c] = "RBXScriptConnection"
	table.insert(self._conns, c)
	if self._onChange then
		self._onChange(1)
	end
	return c
end
SignalMt.connect = SignalMt.Connect
function SignalMt:Once(fn)
	local c
	c = self:Connect(function(...)
		c:Disconnect()
		fn(...)
	end)
	return c
end
function SignalMt:Wait()
	local co = coroutine.running()
	table.insert(self._waiting, co)
	return coroutine.yield()
end
function SignalMt:_fire(...)
	if #self._conns > 0 then
		for _, c in table.clone(self._conns) do
			if c.Connected then
				resume(coroutine.create(c._fn), ...)
			end
		end
	end
	if #self._waiting > 0 then
		local waiting = self._waiting
		self._waiting = {}
		for _, co in waiting do
			resume(co, ...)
		end
	end
end
SignalMt.__tostring = function(s)
	return "Signal " .. s._name
end

------------------------------------------------------------------------------------------
-- Instances
------------------------------------------------------------------------------------------
local state = setmetatable({}, { __mode = "k" }) -- proxy -> state
local partById = {}
local nextPartId = 0
local InstanceMt = {}

local classes = {}
local parseValue -- text from api.luau -> a value, defined with the datatypes
local KIND_NAMES = { b = "boolean", n = "number", i = "number", s = "string", O = "Instance" }
local NEUTRAL = { b = false, n = 0, i = 0, s = "" }
local toldAbout = {}

-- A method Roblox has but Codr doesn't act out. Scripts keep going, and say so once.
local function missingMethod(className, name, ret)
	return function()
		local key = className .. ":" .. name
		if not toldAbout[key] then
			toldAbout[key] = true
			warn(key .. "() does nothing in Codr. It works when the game runs on Roblox.")
		end
		if ret == "t" then
			return {}
		end
		return NEUTRAL[ret]
	end
end

local function properName(name)
	local first = string.sub(name, 1, 1)
	local upper = string.upper(first)
	return first ~= upper and upper .. string.sub(name, 2) or nil
end

local function buildClass(name)
	local superName, flags, props, methods, events, callbacks = string.match(API.classes[name], "^([^|]*)|([^|]*)|([^|]*)|([^|]*)|([^|]*)|([^|]*)$")
	local cls = {
		name = name,
		parent = superName ~= "" and classes[superName] or nil,
		props = {},
		events = {},
		methods = {},
		creatable = string.find(flags, "c") ~= nil,
		service = string.find(flags, "s") ~= nil,
	}
	for item in string.gmatch(props, "[^;]+") do
		local pname, kind, ro, default = string.match(item, "^([^:]+):([^:]+):([^:]*):?(.*)$")
		local p = { api = true, readonly = ro == "r", text = default }
		local proper = properName(pname)
		if proper then
			-- old spellings such as part.brickColor
			p.get = function(inst)
				return inst[proper]
			end
			p.set = function(inst, _, v)
				inst[proper] = v
			end
			p.kind = "any"
		else
			local c = string.sub(kind, 1, 1)
			if c == "E" then
				p.kind, p.enum = "EnumItem", string.sub(kind, 2)
			elseif c == "T" then
				p.kind = string.sub(kind, 2)
				p.loose = p.kind == "Content" or p.kind == "QDir" or p.kind == "QFont"
			else
				p.kind = KIND_NAMES[c]
				p.integer = c == "i"
			end
		end
		cls.props[pname] = p
	end
	for item in string.gmatch(methods, "[^;]+") do
		local mname, ret = string.match(item, "^([^:]+):(.)$")
		local proper = properName(mname)
		cls.methods[mname] = proper and function(self, ...)
			return self[proper](self, ...)
		end or missingMethod(name, mname, ret)
	end
	for e in string.gmatch(events, "[^;]+") do
		cls.events[e] = properName(e) or true
	end
	for c in string.gmatch(callbacks, "[^;]+") do
		cls.props[c] = { kind = "any", callback = true }
	end
	return cls
end
setmetatable(classes, {
	__index = function(t, name)
		if API.classes[name] then
			local cls = buildClass(name)
			rawset(t, name, cls)
			return cls
		end
		return nil
	end,
})

-- Gives a class behaviour. props: name -> { kind = "Vector3"|..., default = fn() }
local function defineClass(name, parent, def)
	def = def or {}
	local cls = classes[name]
	if not cls then
		cls = { name = name, parent = parent and classes[parent], props = {}, events = {}, methods = {}, creatable = def.creatable ~= false }
		classes[name] = cls
	end
	for k, p in def.props or {} do
		local old = cls.props[k]
		if old then
			p.enum = p.enum or old.enum
			if not p.default and not p.get then
				p.api, p.text = old.api, old.text
			end
		end
		cls.props[k] = p
	end
	for k, v in def.events or {} do
		cls.events[k] = v
	end
	for k, v in def.methods or {} do
		cls.methods[k] = v
	end
	return cls
end

local function lookupProp(cls, k)
	while cls do
		local p = cls.props[k]
		if p then
			return p
		end
		cls = cls.parent
	end
end
local function lookupMethod(cls, k)
	while cls do
		local m = cls.methods[k]
		if m then
			return m
		end
		cls = cls.parent
	end
end
-- the event's name (old lowercase spellings give the current one), or nil
local function hasEvent(cls, k)
	while cls do
		local e = cls.events[k]
		if e then
			return e == true and k or e
		end
		cls = cls.parent
	end
	return nil
end
-- what an untouched property starts as; subclasses can start differently from their parent
local overrides = {}
local function apiDefault(cls, k, p)
	local c = cls
	while c do
		local text = API.overrides[c.name]
		if text then
			local o = overrides[c.name]
			if not o then
				o = {}
				for prop, value in string.gmatch(text, "([^:;]+):([^;]*)") do
					o[prop] = value
				end
				overrides[c.name] = o
			end
			if o[k] then
				return parseValue(p, o[k])
			end
		end
		c = c.parent
	end
	return parseValue(p, p.text)
end
local function isA(cls, name)
	while cls do
		if cls.name == name then
			return true
		end
		cls = cls.parent
	end
	return false
end

local function fullName(inst)
	local names = {}
	local cur = inst
	while cur do
		local st = state[cur]
		if st.isRoot then
			break
		end
		table.insert(names, 1, st.Name)
		cur = st.Parent
	end
	return table.concat(names, ".")
end

local workspaceProxy -- set later

local function inWorkspace(inst)
	local cur = state[inst].Parent
	while cur do
		if cur == workspaceProxy then
			return true
		end
		cur = state[cur].Parent
	end
	return false
end

-- world.luau, stage.luau and screen.luau add themselves to these
local hooks = {
	tree = {}, -- (inst) something moved in or out of the tree
	prop = {}, -- (inst, st, name) a property was set
	frame = {}, -- (now, dt) about 60 times a second in 3D
	idle = {}, -- () just before scripts rest and physics runs
	event = {}, -- name -> (text) input from the app
	material = function() -- (st) density, friction, elasticity and their weights
		return 0.7, 0.3, 0.5, 1, 1
	end,
	group = function()
		return 0
	end,
}
local function runHooks(list, ...)
	for _, fn in list do
		fn(...)
	end
end

local function emitPart(inst, setPos)
	if not IS3D then
		return
	end
	local st = state[inst]
	if not st.partId then
		return
	end
	if st.charRole then
		-- the app draws and moves the character itself; scripts can only teleport it
		if setPos and st.charRole == "root" and st.charAlive then
			local c = st.props.CFrame
			local r = c[4]
			CHAR("move", c[1], c[2], c[3], math.atan2(r[3], r[9]))
		end
		local col = st.props.Color
		CHAR("paint", st.partId, col[1], col[2], col[3], st.props.Transparency)
		return
	end
	if st.destroyed or not inWorkspace(inst) then
		if st.rendered then
			st.rendered = false
			PARTDEL(st.partId)
		end
		return
	end
	local p = st.props
	local c = p.CFrame
	local r = c[4]
	local size = p.Size
	local col = p.Color
	local shape = st.cls.fixedShape or (p.Shape and p.Shape.Value) or 1
	local first = not st.rendered
	st.rendered = true
	local density, friction, elasticity, fw, ew = hooks.material(st)
	local flags = (p.CanTouch ~= false and 1 or 0) + (p.Massless and 2 or 0) + (p.CanQuery ~= false and 4 or 0) + (st.cls.name == "TrussPart" and 8 or 0)
	PART(
		st.partId,
		shape,
		c[1], c[2], c[3],
		size[1], size[2], size[3],
		r[1], r[2], r[3], r[4], r[5], r[6], r[7], r[8], r[9],
		col[1], col[2], col[3],
		p.Transparency,
		p.Anchored and 1 or 0,
		p.CanCollide and 1 or 0,
		(setPos or first) and 1 or 0,
		p.Material and p.Material.Value or 256,
		density, friction, elasticity, fw, ew,
		flags,
		hooks.group(p.CollisionGroup),
		p.Reflectance or 0
	)
end

local function emitTree(inst)
	if not IS3D then
		return
	end
	emitPart(inst, false)
	runHooks(hooks.tree, inst)
	for _, child in state[inst].children do
		emitTree(child)
	end
end

-- pulls the simulated position back into the part (3D mode, unanchored parts)
local function syncFromPhysics(st)
	if IS3D and st.partId and (st.rendered or (st.charRole and st.charAlive)) and (not st.props.Anchored or st.jointed) then
		local x, y, z, a, b, c, d, e, f, g, h, i = PARTPOS(st.partId)
		if x then
			st.props.CFrame = cf(x, y, z, { a, b, c, d, e, f, g, h, i })
		end
	end
end

local function getSignal(st, name)
	st.signals = st.signals or {}
	local s = st.signals[name]
	if not s then
		local onChange
		if name == "Touched" or name == "TouchEnded" then
			onChange = function(d)
				touchListeners += d
			end
		end
		s = newSignal(name, onChange)
		st.signals[name] = s
	end
	return s
end

local function fireIf(st, name, ...)
	if st.signals and st.signals[name] then
		st.signals[name]:_fire(...)
	end
end

local function propChanged(inst, st, prop)
	if st.propSignals and st.propSignals[prop] then
		st.propSignals[prop]:_fire()
	end
	if st.signals and st.signals.Changed then
		if st.cls.isValue and prop == "Value" then
			st.signals.Changed:_fire(st.props.Value)
		elseif not st.cls.isValue then
			st.signals.Changed:_fire(prop)
		end
	end
end

local function setParent(inst, newParent)
	local st = state[inst]
	if st.destroyed then
		error("The Parent property of " .. st.Name .. " is locked, current parent: NULL, new parent " .. (newParent and state[newParent].Name or "NULL"), 3)
	end
	if newParent ~= nil and kindOf[newParent] ~= "Instance" then
		error("Unable to assign property Parent. Instance expected, got " .. typeof(newParent), 3)
	end
	local cur = newParent
	while cur do
		if cur == inst then
			error("Attempt to set " .. fullName(inst) .. " as its own parent", 3)
		end
		cur = state[cur].Parent
	end
	local old = st.Parent
	if old == newParent then
		return
	end
	if old then
		local ost = state[old]
		for i, c in ost.children do
			if c == inst then
				table.remove(ost.children, i)
				break
			end
		end
		fireIf(ost, "ChildRemoved", inst)
	end
	st.Parent = newParent
	if newParent then
		table.insert(state[newParent].children, inst)
		fireIf(state[newParent], "ChildAdded", inst)
	end
	propChanged(inst, st, "Parent")
	emitTree(inst)
end

local function newInstance(className, isRoot)
	local cls = classes[className]
	local proxy = setmetatable({}, InstanceMt)
	kindOf[proxy] = "Instance"
	local st = { cls = cls, Name = className, children = {}, props = {}, attributes = {}, isRoot = isRoot }
	state[proxy] = st
	local c = cls
	local chain = {}
	while c do
		table.insert(chain, c)
		c = c.parent
	end
	for _, k in chain do
		for pname, p in k.props do
			if p.default and st.props[pname] == nil then
				st.props[pname] = p.default()
			end
		end
	end
	if isA(cls, "BasePart") then
		nextPartId += 1
		st.partId = nextPartId
		partById[nextPartId] = proxy
	end
	return proxy, st
end

InstanceMt.__index = function(inst, k)
	local st = state[inst]
	if k == "Name" then
		return st.Name
	elseif k == "Parent" then
		return st.Parent
	elseif k == "ClassName" then
		return st.cls.name
	end
	local p = lookupProp(st.cls, k)
	if p then
		if p.get then
			return p.get(inst, st)
		end
		local v = st.props[k]
		if v == nil and p.api then
			v = apiDefault(st.cls, k, p)
			st.props[k] = v
		end
		return v
	end
	local m = lookupMethod(st.cls, k)
	if m then
		return m
	end
	local e = hasEvent(st.cls, k)
	if e then
		return getSignal(st, e)
	end
	for _, child in st.children do
		if state[child].Name == k then
			return child
		end
	end
	error(tostring(k) .. " is not a valid member of " .. st.cls.name .. " \"" .. fullName(inst) .. "\"", 2)
end

InstanceMt.__newindex = function(inst, k, v)
	local st = state[inst]
	if k == "Name" then
		st.Name = tostring(v)
		propChanged(inst, st, "Name")
		return
	elseif k == "Parent" then
		setParent(inst, v)
		return
	end
	local p = lookupProp(st.cls, k)
	if not p then
		if lookupMethod(st.cls, k) or hasEvent(st.cls, k) or k == "ClassName" then
			error("Unable to assign property " .. tostring(k) .. ". Property is read only", 2)
		end
		error(tostring(k) .. " is not a valid member of " .. st.cls.name .. " \"" .. fullName(inst) .. "\"", 2)
	end
	if p.readonly then
		error("Unable to assign property " .. tostring(k) .. ". Property is read only", 2)
	end
	if p.kind then
		local kind = p.kind
		if kind == "any" or p.loose then
			-- anything goes
		elseif kind == "number" then
			local n = tonumber(v)
			if n == nil then
				error("Unable to assign property " .. k .. ". number expected, got " .. typeof(v), 2)
			end
			v = p.integer and math.round(n) or n
		elseif kind == "string" then
			if type(v) ~= "string" and type(v) ~= "number" then
				error("Unable to assign property " .. k .. ". string expected, got " .. typeof(v), 2)
			end
			v = tostring(v)
		elseif kind == "EnumItem" then
			local item = v
			if typeof(v) ~= "EnumItem" then
				item = p.enum and enumFind(p.enum, v)
			elseif p.enum and tostring(v.EnumType) ~= p.enum then
				item = nil
			end
			if not item then
				error("Unable to assign property " .. k .. ". EnumItem of type " .. tostring(p.enum) .. " expected, got " .. (typeof(v) == "EnumItem" and "an EnumItem of type " .. tostring(v.EnumType) or typeof(v)), 2)
			end
			v = item
		elseif kind == "Instance" then
			if v ~= nil and kindOf[v] ~= "Instance" then
				error("Unable to assign property " .. k .. ". Object expected, got " .. typeof(v), 2)
			end
		elseif typeof(v) ~= kind then
			error("Unable to assign property " .. k .. ". " .. kind .. " expected, got " .. typeof(v), 2)
		end
	end
	if p.set then
		p.set(inst, st, v)
	else
		st.props[k] = v
	end
	propChanged(inst, st, k)
	if st.partId and not p.noRender then
		emitPart(inst, p.movesPart)
	end
	if IS3D then
		runHooks(hooks.prop, inst, st, k)
	end
end

InstanceMt.__tostring = function(inst)
	return state[inst].Name
end

-- Instance base
defineClass("Instance", nil, {
	creatable = false,
	events = { Changed = true, ChildAdded = true, ChildRemoved = true, Destroying = true },
	methods = {
		Destroy = function(self)
			local st = state[self]
			if st.destroyed then
				return
			end
			fireIf(st, "Destroying")
			for _, child in table.clone(st.children) do
				child:Destroy()
			end
			setParent(self, nil)
			st.destroyed = true
			-- like Roblox, Destroy disconnects every connection on the instance
			for _, group in { st.signals or {}, st.propSignals or {}, st.attrSignals or {} } do
				for _, sig in group do
					for _, conn in table.clone(sig._conns) do
						conn:Disconnect()
					end
				end
			end
			if st.partId then
				if st.rendered then
					st.rendered = false
					PARTDEL(st.partId)
				end
				partById[st.partId] = nil
			end
		end,
		Clone = function(self)
			local st = state[self]
			local copy, cst = newInstance(st.cls.name)
			cst.Name = st.Name
			cst.source = st.source
			if st.tags then
				cst.tags = table.clone(st.tags)
			end
			for k, v in st.props do
				cst.props[k] = v
			end
			for k, v in st.attributes do
				cst.attributes[k] = v
			end
			for _, child in st.children do
				local cc = child:Clone()
				cc.Parent = copy
			end
			return copy
		end,
		FindFirstChild = function(self, name, recursive)
			for _, child in state[self].children do
				if state[child].Name == name then
					return child
				end
			end
			if recursive then
				for _, child in state[self].children do
					local found = child:FindFirstChild(name, true)
					if found then
						return found
					end
				end
			end
			return nil
		end,
		FindFirstChildOfClass = function(self, className)
			for _, child in state[self].children do
				if state[child].cls.name == className then
					return child
				end
			end
		end,
		FindFirstChildWhichIsA = function(self, className, recursive)
			for _, child in state[self].children do
				if isA(state[child].cls, className) then
					return child
				end
			end
			if recursive then
				for _, child in state[self].children do
					local f = child:FindFirstChildWhichIsA(className, true)
					if f then
						return f
					end
				end
			end
		end,
		FindFirstAncestor = function(self, name)
			local cur = state[self].Parent
			while cur and not state[cur].isRoot do
				if state[cur].Name == name then
					return cur
				end
				cur = state[cur].Parent
			end
		end,
		FindFirstAncestorWhichIsA = function(self, className)
			local cur = state[self].Parent
			while cur do
				if isA(state[cur].cls, className) then
					return cur
				end
				cur = state[cur].Parent
			end
		end,
		GetChildren = function(self)
			return table.clone(state[self].children)
		end,
		GetDescendants = function(self)
			local out = {}
			local function walk(i)
				for _, c in state[i].children do
					table.insert(out, c)
					walk(c)
				end
			end
			walk(self)
			return out
		end,
		ClearAllChildren = function(self)
			for _, c in table.clone(state[self].children) do
				c:Destroy()
			end
		end,
		IsA = function(self, className)
			return isA(state[self].cls, className)
		end,
		IsDescendantOf = function(self, other)
			local cur = state[self].Parent
			while cur do
				if cur == other then
					return true
				end
				cur = state[cur].Parent
			end
			return false
		end,
		IsAncestorOf = function(self, other)
			return other:IsDescendantOf(self)
		end,
		GetFullName = function(self)
			return fullName(self)
		end,
		WaitForChild = function(self, name, timeout)
			local started = CLOCK()
			while true do
				local c = self:FindFirstChild(name)
				if c then
					return c
				end
				if timeout and CLOCK() - started >= timeout then
					return nil
				end
				if not timeout and CLOCK() - started > 5 and not state[self].warned then
					state[self].warned = true
					warn('Infinite yield possible on \'' .. fullName(self) .. ':WaitForChild("' .. tostring(name) .. '")\'')
				end
				taskWait()
			end
		end,
		GetPropertyChangedSignal = function(self, prop)
			local st = state[self]
			st.propSignals = st.propSignals or {}
			local s = st.propSignals[prop]
			if not s then
				s = newSignal("Changed(" .. prop .. ")")
				st.propSignals[prop] = s
			end
			return s
		end,
		SetAttribute = function(self, name, value)
			local st = state[self]
			st.attributes[name] = value
			if st.attrSignals and st.attrSignals[name] then
				st.attrSignals[name]:_fire()
			end
			fireIf(st, "AttributeChanged", name)
		end,
		GetAttribute = function(self, name)
			return state[self].attributes[name]
		end,
		GetAttributes = function(self)
			return table.clone(state[self].attributes)
		end,
		GetAttributeChangedSignal = function(self, name)
			local st = state[self]
			st.attrSignals = st.attrSignals or {}
			local s = st.attrSignals[name]
			if not s then
				s = newSignal("AttributeChanged(" .. name .. ")")
				st.attrSignals[name] = s
			end
			return s
		end,
	},
})
classes.Instance.events.AttributeChanged = true

defineClass("Folder", "Instance")
defineClass("Configuration", "Instance")

defineClass("PVInstance", "Instance", { creatable = false })

local function setCFrame(inst, st, c)
	st.props.CFrame = c
end

defineClass("BasePart", "PVInstance", {
	creatable = false,
	events = { Touched = true, TouchEnded = true },
	props = {
		CFrame = {
			kind = "CFrame",
			default = function()
				return cf(0, 0.5, 0)
			end,
			movesPart = true,
			get = function(inst, st)
				syncFromPhysics(st)
				return st.props.CFrame
			end,
		},
		Position = {
			kind = "Vector3",
			movesPart = true,
			get = function(inst, st)
				syncFromPhysics(st)
				local c = st.props.CFrame
				return v3(c[1], c[2], c[3])
			end,
			set = function(inst, st, v)
				syncFromPhysics(st)
				if hooks.moveAlone then
					hooks.moveAlone(inst, st)
				end
				local c = st.props.CFrame
				st.props.CFrame = cf(v[1], v[2], v[3], c[4])
			end,
		},
		Orientation = {
			kind = "Vector3",
			movesPart = true,
			get = function(inst, st)
				syncFromPhysics(st)
				local x, y, z = toOrientation(st.props.CFrame[4])
				return v3(math.deg(x), math.deg(y), math.deg(z))
			end,
			set = function(inst, st, v)
				syncFromPhysics(st)
				local c = st.props.CFrame
				if hooks.moveAlone then
					hooks.moveAlone(inst, st)
				end
				local r = CFrame.fromOrientation(math.rad(v[1]), math.rad(v[2]), math.rad(v[3]))
				st.props.CFrame = cf(c[1], c[2], c[3], r[4])
			end,
		},
		Size = {
			kind = "Vector3",
			default = function()
				return v3(4, 1, 2)
			end,
			set = function(inst, st, v)
				local s = v3(math.max(v[1], 0.001), math.max(v[2], 0.001), math.max(v[3], 0.001))
				if st.props.Shape and st.props.Shape.Name == "Ball" then
					local m = math.min(s[1], s[2], s[3])
					s = v3(m, m, m)
				end
				st.props.Size = s
			end,
		},
		Color = {
			kind = "Color3",
			default = function()
				return c3(163 / 255, 162 / 255, 165 / 255)
			end,
		},
		BrickColor = {
			kind = "BrickColor",
			get = function(inst, st)
				return nearestBrick(st.props.Color)
			end,
			set = function(inst, st, v)
				st.props.Color = v.Color
			end,
		},
		Transparency = {
			kind = "number",
			default = function()
				return 0
			end,
		},
		Reflectance = {
			kind = "number",
			default = function()
				return 0
			end,
		},
		Anchored = {
			kind = "boolean",
			default = function()
				return false
			end,
			set = function(inst, st, v)
				syncFromPhysics(st)
				st.props.Anchored = v
			end,
		},
		CanCollide = {
			kind = "boolean",
			default = function()
				return true
			end,
		},
		CanTouch = {
			kind = "boolean",
			default = function()
				return true
			end,
		},
		Locked = {
			kind = "boolean",
			default = function()
				return false
			end,
			noRender = true,
		},
		Material = {
			kind = "EnumItem",
			default = function()
				return Enum.Material.Plastic
			end,
		},
		Mass = {
			readonly = true,
			get = function(inst, st)
				local s = st.props.Size
				return s[1] * s[2] * s[3] * 0.7
			end,
		},
		AssemblyLinearVelocity = {
			kind = "Vector3",
			default = function()
				return v3(0, 0, 0)
			end,
			noRender = true,
		},
	},
	methods = {
		GetMass = function(self)
			return self.Mass
		end,
		GetTouchingParts = function(self)
			return {}
		end,
		PivotTo = function(self, c)
			if typeof(c) ~= "CFrame" then error("PivotTo needs a CFrame, not " .. typeof(c), 2) end
			self.CFrame = c
		end,
		GetPivot = function(self)
			return self.CFrame
		end,
	},
})

defineClass("Part", "BasePart", {
	props = {
		Shape = {
			kind = "EnumItem",
			default = function()
				return Enum.PartType.Block
			end,
			set = function(inst, st, v)
				st.props.Shape = v
				if v.Name == "Ball" then
					local s = st.props.Size
					local m = math.min(s[1], s[2], s[3])
					st.props.Size = v3(m, m, m)
				end
			end,
		},
	},
})
defineClass("SpawnLocation", "Part")
classes.WedgePart.fixedShape = 3
classes.CornerWedgePart.fixedShape = 4

defineClass("Model", "PVInstance", {
	props = {
		PrimaryPart = { kind = "any" },
	},
	methods = {
		GetPivot = function(self)
			local st = state[self]
			if st.props.PrimaryPart then
				return st.props.PrimaryPart.CFrame
			end
			-- average position of parts
			local sum, n = v3(0, 0, 0), 0
			for _, d in self:GetDescendants() do
				if d:IsA("BasePart") then
					sum += d.Position
					n += 1
				end
			end
			if n == 0 then
				return cf(0, 0, 0)
			end
			local avg = sum / n
			return cf(avg[1], avg[2], avg[3])
		end,
		PivotTo = function(self, target)
			if typeof(target) ~= "CFrame" then error("PivotTo needs a CFrame, not " .. typeof(target), 2) end
			local pivot = self:GetPivot()
			local delta = target * pivot:Inverse()
			for _, d in self:GetDescendants() do
				if d:IsA("BasePart") then
					d.CFrame = delta * d.CFrame
				end
			end
		end,
		MoveTo = function(self, pos)
			local pivot = self:GetPivot()
			self:PivotTo(pivot + (pos - pivot.Position))
		end,
		SetPrimaryPartCFrame = function(self, c)
			self:PivotTo(c)
		end,
	},
})

local function valueClass(name, kind, default)
	defineClass(name, "Instance", {
		isValue = true,
		props = { Value = { kind = kind, default = default } },
	})
	classes[name].isValue = true
end
valueClass("IntValue", "number", function()
	return 0
end)
valueClass("NumberValue", "number", function()
	return 0
end)
valueClass("StringValue", "string", function()
	return ""
end)
valueClass("BoolValue", "boolean", function()
	return false
end)
valueClass("Vector3Value", "Vector3", function()
	return v3(0, 0, 0)
end)
valueClass("Color3Value", "Color3", function()
	return c3(0, 0, 0)
end)
valueClass("ObjectValue", "any", nil)
-- IntValue rounds
local intProp = classes.IntValue.props.Value
intProp.set = function(inst, st, v)
	st.props.Value = math.floor(v + 0.5)
end

defineClass("Script", "Instance")
defineClass("LocalScript", "Instance")
defineClass("ModuleScript", "Instance")
defineClass("Sound", "Instance", {
	props = {
		SoundId = { kind = "string", default = function()
			return ""
		end },
		Volume = { kind = "number", default = function()
			return 0.5
		end },
	},
	methods = {
		Play = function() end,
		Stop = function() end,
	},
})

-- Services
defineClass("ServiceProvider", "Instance", { creatable = false })
defineClass("DataModel", "ServiceProvider", { creatable = false })
defineClass("Workspace", "Model", {
	creatable = false,
	props = {
		Gravity = { kind = "number", default = function()
			return 196.2
		end },
	},
})
defineClass("RunService", "Instance", {
	creatable = false,
	events = { Heartbeat = true, Stepped = true, RenderStepped = true, PreSimulation = true, PostSimulation = true },
	methods = {
		IsClient = function()
			return false
		end,
		IsServer = function()
			return true
		end,
		IsStudio = function()
			return true
		end,
	},
})
local localPlayer = nil -- only exists in play mode
defineClass("Players", "Instance", {
	creatable = false,
	events = { PlayerAdded = true, PlayerRemoving = true },
	props = {
		LocalPlayer = { readonly = true, get = function()
			return localPlayer
		end },
		MaxPlayers = { kind = "number", default = function()
			return 1
		end },
		RespawnTime = { kind = "number", default = function()
			return 3
		end },
		CharacterAutoLoads = { kind = "boolean", default = function()
			return true
		end },
	},
	methods = {
		GetPlayers = function()
			return localPlayer and { localPlayer } or {}
		end,
		GetPlayerFromCharacter = function(self, model)
			if localPlayer and model ~= nil and localPlayer.Character == model then
				return localPlayer
			end
			return nil
		end,
	},
})
local loadCharacter -- defined after the DataModel exists
defineClass("Player", "Instance", {
	creatable = false,
	events = { CharacterAdded = true, CharacterRemoving = true, CharacterAppearanceLoaded = true },
	props = {
		Character = { kind = "any" },
		UserId = { readonly = true, get = function()
			return 1
		end },
		DisplayName = { readonly = true, get = function(inst, st)
			return st.Name
		end },
		RespawnLocation = { kind = "any" },
		Team = { kind = "any" },
	},
	methods = {
		LoadCharacter = function(self)
			loadCharacter(self)
		end,
		Kick = function(self, message)
			warn("Kicked: " .. tostring(message or ""))
		end,
	},
})

local humanoidDied -- defined with the character code
local pushStats
defineClass("Humanoid", "Instance", {
	events = { Died = true, HealthChanged = true, Jumping = true, Running = true, StateChanged = true },
	props = {
		Health = {
			kind = "number",
			default = function()
				return 100
			end,
			set = function(inst, st, v)
				local maxHealth = st.props.MaxHealth or 100
				local old = st.props.Health
				v = math.clamp(v, 0, maxHealth)
				st.props.Health = v
				if v ~= old then
					fireIf(st, "HealthChanged", v)
				end
				pushStats(inst)
				if v <= 0 and old > 0 then
					humanoidDied(inst)
				end
			end,
		},
		MaxHealth = { kind = "number", default = function()
			return 100
		end, set = function(inst, st, v)
			st.props.MaxHealth = v
			pushStats(inst)
		end },
		WalkSpeed = { kind = "number", default = function()
			return 16
		end, set = function(inst, st, v)
			st.props.WalkSpeed = math.max(0, v)
			pushStats(inst)
		end },
		JumpPower = { kind = "number", default = function()
			return 50
		end, set = function(inst, st, v)
			st.props.JumpPower = math.max(0, v)
			pushStats(inst)
		end },
		JumpHeight = {
			kind = "number",
			get = function(inst, st)
				local jp = st.props.JumpPower
				return jp * jp / (2 * 196.2)
			end,
			set = function(inst, st, v)
				st.props.JumpPower = math.sqrt(2 * 196.2 * math.max(0, v))
				pushStats(inst)
			end,
		},
		UseJumpPower = { kind = "boolean", default = function()
			return true
		end },
		Jump = { kind = "boolean", default = function()
			return false
		end },
		MoveDirection = { readonly = true, get = function(inst, st)
			return st.moveDir or v3(0, 0, 0)
		end },
		RootPart = { readonly = true, get = function(inst, st)
			return st.Parent and st.Parent:FindFirstChild("HumanoidRootPart")
		end },
		DisplayName = { kind = "string", default = function()
			return ""
		end },
	},
	methods = {
		TakeDamage = function(self, amount)
			self.Health = self.Health - (tonumber(amount) or 0)
		end,
		GetState = function(self)
			return state[self].props.Health > 0 and "Running" or "Dead"
		end,
		MoveTo = function(self, pos)
			warn("Humanoid:MoveTo isn't supported in Codr yet")
		end,
	},
})

defineClass("Lighting", "Instance", {
	creatable = false,
	props = {
		ClockTime = { kind = "number", default = function()
			return 14
		end },
		Brightness = { kind = "number", default = function()
			return 2
		end },
	},
})
defineClass("ReplicatedStorage", "Instance", { creatable = false })
defineClass("ServerStorage", "Instance", { creatable = false })
defineClass("ServerScriptService", "Instance", { creatable = false })
defineClass("StarterGui", "Instance", { creatable = false })
defineClass("Debris", "Instance", {
	creatable = false,
	methods = {
		AddItem = function(self, item, lifetime)
			task.delay(lifetime or 10, function()
				item:Destroy()
			end)
		end,
	},
})
defineClass("HttpService", "Instance", {
	creatable = false,
	methods = {
		GenerateGUID = function(self, braces)
			local s = string.gsub("xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx", "[xy]", function(c)
				local v = (c == "x") and math.random(0, 15) or math.random(8, 11)
				return string.format("%X", v)
			end)
			if braces == false then
				return s
			end
			return "{" .. s .. "}"
		end,
		JSONEncode = function(self, value)
			local function enc(v)
				local t = type(v)
				if t == "nil" then
					return "null"
				elseif t == "boolean" or t == "number" then
					return tostring(v)
				elseif t == "string" then
					return '"' .. v:gsub('[%c"\\]', function(ch)
						return string.format("\\u%04x", string.byte(ch))
					end) .. '"'
				elseif t == "table" then
					if #v > 0 or next(v) == nil then
						local out = {}
						for _, x in ipairs(v) do
							table.insert(out, enc(x))
						end
						return "[" .. table.concat(out, ",") .. "]"
					end
					local out = {}
					for k, x in v do
						table.insert(out, enc(tostring(k)) .. ":" .. enc(x))
					end
					table.sort(out)
					return "{" .. table.concat(out, ",") .. "}"
				end
				error("Can't convert " .. t .. " to JSON", 3)
			end
			return enc(value)
		end,
	},
})

-- TweenService
local EASE = {}
EASE.Linear = function(t)
	return t
end
EASE.Sine = function(t)
	return 1 - math.cos(t * math.pi / 2)
end
EASE.Quad = function(t)
	return t * t
end
EASE.Cubic = function(t)
	return t * t * t
end
EASE.Quart = function(t)
	return t ^ 4
end
EASE.Quint = function(t)
	return t ^ 5
end
EASE.Exponential = function(t)
	return t == 0 and 0 or 2 ^ (10 * t - 10)
end
EASE.Circular = function(t)
	return 1 - math.sqrt(1 - t * t)
end
EASE.Back = function(t)
	local s = 1.70158
	return t * t * ((s + 1) * t - s)
end
EASE.Bounce = function(t)
	local function out(x)
		if x < 1 / 2.75 then
			return 7.5625 * x * x
		elseif x < 2 / 2.75 then
			x -= 1.5 / 2.75
			return 7.5625 * x * x + 0.75
		elseif x < 2.5 / 2.75 then
			x -= 2.25 / 2.75
			return 7.5625 * x * x + 0.9375
		end
		x -= 2.625 / 2.75
		return 7.5625 * x * x + 0.984375
	end
	return 1 - out(1 - t)
end
EASE.Elastic = function(t)
	if t == 0 or t == 1 then
		return t
	end
	return -(2 ^ (10 * t - 10)) * math.sin((t * 10 - 10.75) * (2 * math.pi) / 3)
end

local function ease(style, dir, t)
	local f = EASE[style.Name] or EASE.Linear
	if dir.Name == "In" then
		return f(t)
	elseif dir.Name == "Out" then
		return 1 - f(1 - t)
	end
	if t < 0.5 then
		return f(t * 2) / 2
	end
	return 1 - f((1 - t) * 2) / 2
end

local function lerpValue(a, b, t)
	local k = typeof(a)
	if k == "number" then
		return a + (b - a) * t
	elseif k == "Vector3" or k == "Color3" then
		return a:Lerp(b, t)
	elseif k == "CFrame" then
		return a:Lerp(b, t)
	end
	return t < 1 and a or b
end

TweenInfo = {
	new = function(time, style, direction, repeatCount, reverses, delayTime)
		local ti = {
			Time = time or 1,
			EasingStyle = style or Enum.EasingStyle.Quad,
			EasingDirection = direction or Enum.EasingDirection.Out,
			RepeatCount = repeatCount or 0,
			Reverses = reverses or false,
			DelayTime = delayTime or 0,
		}
		kindOf[ti] = "TweenInfo"
		return ti
	end,
}

local TweenMt = {}
TweenMt.__index = TweenMt
function TweenMt:Play()
	if self.PlaybackState == Enum.PlaybackState.Playing then
		return
	end
	self.PlaybackState = Enum.PlaybackState.Playing
	local info = self.TweenInfo
	local token = {}
	self._token = token
	task.spawn(function()
		if info.DelayTime > 0 then
			taskWait(info.DelayTime)
		end
		local starts = {}
		for prop in self._goals do
			starts[prop] = self.Instance[prop]
		end
		local loops = info.RepeatCount < 0 and math.huge or info.RepeatCount + 1
		for _ = 1, loops do
			local passes = info.Reverses and 2 or 1
			for pass = 1, passes do
				local t0 = CLOCK()
				while true do
					if self._token ~= token then
						return
					end
					local alpha = info.Time <= 0 and 1 or math.min((CLOCK() - t0) / info.Time, 1)
					local a = ease(info.EasingStyle, info.EasingDirection, alpha)
					if pass == 2 then
						a = 1 - a
					end
					for prop, goal in self._goals do
						self.Instance[prop] = lerpValue(starts[prop], goal, a)
					end
					if alpha >= 1 then
						break
					end
					taskWait()
				end
			end
		end
		self.PlaybackState = Enum.PlaybackState.Completed
		self.Completed:_fire(Enum.PlaybackState.Completed)
	end)
end
function TweenMt:Cancel()
	self._token = nil
	self.PlaybackState = Enum.PlaybackState.Cancelled
	self.Completed:_fire(Enum.PlaybackState.Cancelled)
end
function TweenMt:Pause()
	self._token = nil
	self.PlaybackState = Enum.PlaybackState.Paused
end

defineClass("TweenService", "Instance", {
	creatable = false,
	methods = {
		Create = function(self, inst, info, goals)
			if kindOf[inst] ~= "Instance" then
				error("Unable to cast value to Object", 2)
			end
			local tw = setmetatable({
				Instance = inst,
				TweenInfo = info or TweenInfo.new(),
				_goals = goals,
				PlaybackState = Enum.PlaybackState.Begin,
				Completed = newSignal("Completed"),
			}, TweenMt)
			kindOf[tw] = "Instance"
			return tw
		end,
	},
})

-- The DataModel tree
local gameProxy, gameState = newInstance("DataModel", true)
gameState.Name = "Game"
local services = {}
local function addService(className, name)
	local s, st = newInstance(className)
	st.Name = name or className
	setParent(s, gameProxy)
	services[className] = s
	return s
end
workspaceProxy = addService("Workspace")
local runService = addService("RunService", "Run Service")
addService("Players")
addService("Lighting")
addService("ReplicatedStorage")
addService("ServerStorage")
addService("ServerScriptService")
addService("StarterGui")
addService("Debris")
addService("TweenService")
addService("HttpService")

classes.DataModel.methods.GetService = function(self, name)
	local s = services[name]
	if not s and type(name) == "string" and classes[name] and classes[name].service then
		s = addService(name)
	end
	if not s then
		error("'" .. tostring(name) .. "' is not a valid Service name", 2)
	end
	return s
end
classes.DataModel.methods.FindService = function(self, name)
	return services[name]
end

local heartbeatConns = 0
for _, ev in { "Heartbeat", "Stepped", "RenderStepped", "PreSimulation", "PostSimulation" } do
	state[runService].signals = state[runService].signals or {}
	state[runService].signals[ev] = newSignal(ev, function(d)
		heartbeatConns += d
	end)
end
heartbeatSignal = state[runService].signals

if not HASPROJECT then
	-- lessons and the playground get a default baseplate; projects bring their own
	local baseplate = newInstance("Part")
	baseplate.Name = "Baseplate"
	baseplate.Size = v3(512, 16, 512)
	baseplate.Position = v3(0, -8, 0)
	baseplate.Anchored = true
	baseplate.Color = Color3.fromRGB(91, 93, 105)
	baseplate.Locked = true
	baseplate.Parent = workspaceProxy
end

game = gameProxy
Game = gameProxy
workspace = workspaceProxy
Workspace = workspaceProxy

Instance = {
	new = function(className, parent)
		local cls = classes[className]
		if not cls or not cls.creatable then
			error("Unable to create an Instance of type \"" .. tostring(className) .. "\"", 2)
		end
		local inst = newInstance(className)
		if parent ~= nil then
			inst.Parent = parent
		end
		return inst
	end,
}

------------------------------------------------------------------------------------------
-- The player's character (play mode only)
------------------------------------------------------------------------------------------
local players = services.Players
local charState = nil -- { model, humanoid, root, alive }

local bodyLayout = {
	-- name, role, size
	{ "HumanoidRootPart", "root", v3(2, 2, 1), c3(0.929, 0.78, 0.62) },
	{ "Head", "head", v3(2, 1, 1), c3(0.929, 0.78, 0.62) },
	{ "Torso", "torso", v3(2, 2, 1), c3(0.878, 0.361, 0.2) },
	{ "Left Arm", "larm", v3(1, 2, 1), c3(0.929, 0.78, 0.62) },
	{ "Right Arm", "rarm", v3(1, 2, 1), c3(0.929, 0.78, 0.62) },
	{ "Left Leg", "lleg", v3(1, 2, 1), c3(0.2, 0.251, 0.329) },
	{ "Right Leg", "rleg", v3(1, 2, 1), c3(0.2, 0.251, 0.329) },
}

pushStats = function(humanoid)
	if not IS_PLAY or not charState or charState.humanoid ~= humanoid then
		return
	end
	local p = state[humanoid].props
	CHAR("stats", p.WalkSpeed, p.JumpPower, p.Health, p.MaxHealth)
end

local function spawnPoint(player)
	local spot = player.RespawnLocation
	if not (spot and kindOf[spot] == "Instance" and spot:IsDescendantOf(workspaceProxy)) then
		spot = nil
		for _, d in workspaceProxy:GetDescendants() do
			if d.ClassName == "SpawnLocation" then
				spot = d
				break
			end
		end
	end
	if spot and state[spot].cls.name == "SpawnLocation" and hooks.canSpawn and not hooks.canSpawn(player, spot) then
		-- another team's: use one of ours if there is one
		for _, d in workspaceProxy:GetDescendants() do
			if d.ClassName == "SpawnLocation" and hooks.canSpawn(player, d) then
				spot = d
				break
			end
		end
	end
	if spot then
		local p = spot.Position
		return p[1], p[2] + spot.Size[2] / 2 + 3, p[3]
	end
	return 0, 3, 0
end

local onCharacterAdded = nil -- set by the game features section
local onPlayerJoined = nil

loadCharacter = function(player)
	if not IS_PLAY then
		error("LoadCharacter only works when you press Play in the 3D Workspace", 2)
	end
	local pst = state[player]
	local old = pst.props.Character
	if old then
		fireIf(pst, "CharacterRemoving", old)
		if charState then
			for _, part in old:GetChildren() do
				local s = state[part]
				if s.charRole then
					s.charAlive = false
				end
			end
		end
		old:Destroy()
	end
	local x, y, z = spawnPoint(player)
	local model = newInstance("Model")
	state[model].Name = state[player].Name
	local ids = {}
	local root
	for _, info in bodyLayout do
		local part, st = newInstance("Part")
		st.Name = info[1]
		st.charRole = info[2]
		st.charAlive = true
		st.props.Size = info[3]
		st.props.CFrame = cf(x, y, z)
		st.props.CanCollide = info[2] ~= "root"
		st.props.Color = info[4]
		if info[2] == "root" then
			st.props.Transparency = 1
			root = part
		end
		setParent(part, model)
		table.insert(ids, st.partId)
	end
	local humanoid = newInstance("Humanoid")
	setParent(humanoid, model)
	state[model].props.PrimaryPart = root
	charState = { model = model, humanoid = humanoid, root = root, alive = true }
	charState.ids = ids
	CHAR("spawn", x, y, z, table.unpack(ids))
	for _, part in model:GetChildren() do
		if state[part].charRole then
			emitPart(part, false)
		end
	end
	pushStats(humanoid)
	pst.props.Character = model
	if hooks.spawned then
		hooks.spawned(player, model)
	end
	setParent(model, workspaceProxy)
	propChanged(player, pst, "Character")
	if onCharacterAdded then
		onCharacterAdded(player, model, humanoid)
	end
	fireIf(pst, "CharacterAdded", model)
end

humanoidDied = function(humanoid)
	if not charState or charState.humanoid ~= humanoid or not charState.alive then
		fireIf(state[humanoid], "Died")
		return
	end
	charState.alive = false
	for _, part in charState.model:GetChildren() do
		local s = state[part]
		if s.charRole then
			s.charAlive = false
		end
	end
	CHAR("die")
	fireIf(state[humanoid], "Died")
	local player = localPlayer
	local model = charState.model
	task.delay(players.RespawnTime, function()
		if player and players.CharacterAutoLoads and state[player].props.Character == model then
			loadCharacter(player)
		end
	end)
end

if IS_PLAY then
	local player = newInstance("Player")
	state[player].Name = "Player1"
	localPlayer = player
end

------------------------------------------------------------------------------------------
-- Game features: projects with many scripts, require, GUIs, prompts, clicks, remotes,
-- data stores, tags and raycasts. Enough of Roblox to build and learn real games with.
------------------------------------------------------------------------------------------
local GLOBALS = getfenv(0)
local sharedG = {}
local moduleCache = setmetatable({}, { __mode = "k" })
local moduleLoading = setmetatable({}, { __mode = "k" })

local function scriptEnv(inst)
	return setmetatable({ script = inst, _G = sharedG, shared = sharedG }, { __index = GLOBALS })
end

local function startScript(inst)
	local st = state[inst]
	if st.started or st.destroyed then
		return
	end
	if st.props.Disabled or (hooks.othersScript and hooks.othersScript(inst)) then
		return
	end
	st.started = true
	local fn, err = COMPILE(st.source or "", fullName(inst), scriptEnv(inst))
	if not fn then
		OUT(2, tostring(err))
		return
	end
	task.spawn(fn)
end

require = function(m)
	if type(m) == "number" then
		error("Codr can't download modules from the Roblox library. Put the ModuleScript in your project instead.", 2)
	end
	if kindOf[m] ~= "Instance" or state[m].cls.name ~= "ModuleScript" then
		error("Attempted to call require with invalid argument(s).", 2)
	end
	local cached = moduleCache[m]
	if cached then
		return cached[1]
	end
	if moduleLoading[m] then
		error("Requested module was required recursively", 2)
	end
	moduleLoading[m] = true
	local fn, err = COMPILE(state[m].source or "", fullName(m), scriptEnv(m))
	if not fn then
		moduleLoading[m] = nil
		error(err, 0)
	end
	local results = table.pack(pcall(fn))
	moduleLoading[m] = nil
	if not results[1] then
		error(results[2], 0)
	end
	if results.n ~= 2 then
		error("Module code did not return exactly one value", 2)
	end
	moduleCache[m] = { results[2] }
	return results[2]
end

------------------------------------------------------------------------------------------
-- Vector2, UDim, UDim2
------------------------------------------------------------------------------------------
local V2mt = {}
local function v2(x, y)
	local v = setmetatable({ x or 0, y or 0 }, V2mt)
	kindOf[v] = "Vector2"
	return v
end
V2mt.__index = function(v, k)
	if k == "X" or k == "x" then
		return v[1]
	elseif k == "Y" or k == "y" then
		return v[2]
	elseif k == "Magnitude" then
		return math.sqrt(v[1] * v[1] + v[2] * v[2])
	elseif k == "Unit" then
		local m = math.sqrt(v[1] * v[1] + v[2] * v[2])
		return v2(v[1] / m, v[2] / m)
	elseif k == "Lerp" then
		return function(a, b, t)
			return v2(a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t)
		end
	elseif k == "Dot" then
		return function(a, b)
			return a[1] * b[1] + a[2] * b[2]
		end
	end
	error(tostring(k) .. " is not a valid member of Vector2", 2)
end
V2mt.__newindex = function(_, k)
	error(tostring(k) .. " cannot be assigned to", 2)
end
V2mt.__add = function(a, b)
	return v2(a[1] + b[1], a[2] + b[2])
end
V2mt.__sub = function(a, b)
	return v2(a[1] - b[1], a[2] - b[2])
end
V2mt.__mul = function(a, b)
	if type(a) == "number" then
		return v2(a * b[1], a * b[2])
	elseif type(b) == "number" then
		return v2(a[1] * b, a[2] * b)
	end
	return v2(a[1] * b[1], a[2] * b[2])
end
V2mt.__div = function(a, b)
	if type(b) == "number" then
		return v2(a[1] / b, a[2] / b)
	end
	return v2(a[1] / b[1], a[2] / b[2])
end
V2mt.__unm = function(a)
	return v2(-a[1], -a[2])
end
V2mt.__eq = function(a, b)
	return a[1] == b[1] and a[2] == b[2]
end
V2mt.__tostring = function(v)
	return num(v[1]) .. ", " .. num(v[2])
end
Vector2 = {
	new = function(x, y)
		return v2(tonumber(x) or 0, tonumber(y) or 0)
	end,
	zero = v2(0, 0),
	one = v2(1, 1),
}

local UDmt = {}
local function udim(s, o)
	local u = setmetatable({ s or 0, o or 0 }, UDmt)
	kindOf[u] = "UDim"
	return u
end
UDmt.__index = function(u, k)
	if k == "Scale" then
		return u[1]
	elseif k == "Offset" then
		return u[2]
	end
	error(tostring(k) .. " is not a valid member of UDim", 2)
end
UDmt.__add = function(a, b)
	return udim(a[1] + b[1], a[2] + b[2])
end
UDmt.__sub = function(a, b)
	return udim(a[1] - b[1], a[2] - b[2])
end
UDmt.__eq = function(a, b)
	return a[1] == b[1] and a[2] == b[2]
end
UDmt.__tostring = function(u)
	return num(u[1]) .. ", " .. num(u[2])
end
UDim = {
	new = function(s, o)
		return udim(tonumber(s) or 0, tonumber(o) or 0)
	end,
}

local U2mt = {}
local function udim2(xs, xo, ys, yo)
	local u = setmetatable({ xs or 0, xo or 0, ys or 0, yo or 0 }, U2mt)
	kindOf[u] = "UDim2"
	return u
end
U2mt.__index = function(u, k)
	if k == "X" or k == "Width" then
		return udim(u[1], u[2])
	elseif k == "Y" or k == "Height" then
		return udim(u[3], u[4])
	elseif k == "Lerp" then
		return function(a, b, t)
			return udim2(a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, a[3] + (b[3] - a[3]) * t, a[4] + (b[4] - a[4]) * t)
		end
	end
	error(tostring(k) .. " is not a valid member of UDim2", 2)
end
U2mt.__newindex = function(_, k)
	error(tostring(k) .. " cannot be assigned to", 2)
end
U2mt.__add = function(a, b)
	return udim2(a[1] + b[1], a[2] + b[2], a[3] + b[3], a[4] + b[4])
end
U2mt.__sub = function(a, b)
	return udim2(a[1] - b[1], a[2] - b[2], a[3] - b[3], a[4] - b[4])
end
U2mt.__eq = function(a, b)
	return a[1] == b[1] and a[2] == b[2] and a[3] == b[3] and a[4] == b[4]
end
U2mt.__tostring = function(u)
	return "{" .. num(u[1]) .. ", " .. num(u[2]) .. "}, {" .. num(u[3]) .. ", " .. num(u[4]) .. "}"
end
UDim2 = {
	new = function(xs, xo, ys, yo)
		if kindOf[xs] == "UDim" then
			return udim2(xs[1], xs[2], xo[1], xo[2])
		end
		return udim2(tonumber(xs) or 0, tonumber(xo) or 0, tonumber(ys) or 0, tonumber(yo) or 0)
	end,
	fromScale = function(x, y)
		return udim2(x or 0, 0, y or 0, 0)
	end,
	fromOffset = function(x, y)
		return udim2(0, x or 0, 0, y or 0)
	end,
}

-- tweening UDim2 and Vector2 values
local oldLerp = lerpValue
lerpValue = function(a, b, t)
	local k = typeof(a)
	if k == "UDim2" or k == "Vector2" then
		return a:Lerp(b, t)
	end
	return oldLerp(a, b, t)
end

------------------------------------------------------------------------------------------
-- JSON decoding (HttpService:JSONDecode and data stores)
------------------------------------------------------------------------------------------
local function jsonDecode(s)
	local i = 1
	local function ws()
		i = string.find(s, "[^ \t\r\n]", i) or (#s + 1)
	end
	local value
	local function str()
		i += 1
		local out = {}
		while true do
			local c = string.sub(s, i, i)
			if c == "" then
				error("Can't parse JSON: unfinished string", 0)
			elseif c == '"' then
				i += 1
				break
			elseif c == "\\" then
				local e = string.sub(s, i + 1, i + 1)
				local map = { b = "\b", f = "\f", n = "\n", r = "\r", t = "\t", ['"'] = '"', ["\\"] = "\\", ["/"] = "/" }
				if e == "u" then
					table.insert(out, utf8.char(tonumber(string.sub(s, i + 2, i + 5), 16)))
					i += 6
				else
					table.insert(out, map[e] or e)
					i += 2
				end
			else
				table.insert(out, c)
				i += 1
			end
		end
		return table.concat(out)
	end
	value = function()
		ws()
		local c = string.sub(s, i, i)
		if c == "{" then
			i += 1
			local t = {}
			ws()
			if string.sub(s, i, i) == "}" then
				i += 1
				return t
			end
			while true do
				ws()
				local k = str()
				ws()
				i += 1 -- colon
				t[k] = value()
				ws()
				local d = string.sub(s, i, i)
				i += 1
				if d == "}" then
					return t
				end
			end
		elseif c == "[" then
			i += 1
			local t = {}
			ws()
			if string.sub(s, i, i) == "]" then
				i += 1
				return t
			end
			while true do
				table.insert(t, value())
				ws()
				local d = string.sub(s, i, i)
				i += 1
				if d == "]" then
					return t
				end
			end
		elseif c == '"' then
			return str()
		elseif string.sub(s, i, i + 3) == "true" then
			i += 4
			return true
		elseif string.sub(s, i, i + 4) == "false" then
			i += 5
			return false
		elseif string.sub(s, i, i + 3) == "null" then
			i += 4
			return nil
		else
			local numText = string.match(s, "^-?[%d%.eE+-]+", i)
			if not numText then
				error("Can't parse JSON at position " .. i, 0)
			end
			i += #numText
			return tonumber(numText)
		end
	end
	return value()
end
classes.HttpService.methods.JSONDecode = function(self, text)
	return jsonDecode(tostring(text))
end
local function jsonEncode(v)
	return classes.HttpService.methods.JSONEncode(nil, v)
end

------------------------------------------------------------------------------------------
-- The rest of Roblox's data types
------------------------------------------------------------------------------------------
do
	-- Makes a read-only value type. fields/methods are looked up by name; `show` is tostring.
	local function valueType(kind, methods, show, meta)
		local mt = meta or {}
		mt.__index = function(v, k)
			local m = methods[k]
			if m ~= nil then
				return m
			end
			error(tostring(k) .. " is not a valid member of " .. kind, 2)
		end
		mt.__newindex = function(_, k)
			error(tostring(k) .. " cannot be assigned to", 2)
		end
		mt.__tostring = show
		return function(fields)
			local v = setmetatable(fields, mt)
			kindOf[v] = kind
			return v
		end
	end
	local function nums(...)
		local out = { ... }
		for i, n in out do
			out[i] = num(n)
		end
		return table.concat(out, ", ")
	end
	local function need(v, kind, where)
		if typeof(v) ~= kind then
			error("invalid argument to " .. where .. " (" .. kind .. " expected, got " .. typeof(v) .. ")", 3)
		end
	end

	-- NumberRange, NumberSequence, ColorSequence
	local range = valueType("NumberRange", {}, function(r)
		return num(r.Min) .. " " .. num(r.Max)
	end, { __eq = function(a, b)
		return a.Min == b.Min and a.Max == b.Max
	end })
	NumberRange = {
		new = function(a, b)
			a = tonumber(a) or 0
			b = tonumber(b) or a
			if a > b then
				error("NumberRange: invalid range", 2)
			end
			return range({ Min = a, Max = b })
		end,
	}
	local nkey = valueType("NumberSequenceKeypoint", {}, function(k)
		return num(k.Time) .. " " .. num(k.Value) .. " " .. num(k.Envelope)
	end)
	NumberSequenceKeypoint = {
		new = function(t, v, e)
			return nkey({ Time = t or 0, Value = v or 0, Envelope = e or 0 })
		end,
	}
	local function checkKeys(keys, kind)
		if #keys < 2 then
			error(kind .. ": requires at least 2 keypoints", 3)
		elseif #keys > 20 then
			error(kind .. ": table is too long.", 3)
		elseif keys[1].Time ~= 0 then
			error(kind .. " must start at time=0.0", 3)
		elseif math.abs(keys[#keys].Time - 1) > 1e-4 then
			error(kind .. " must end at time=1.0", 3)
		end
		for i = 2, #keys do
			if keys[i].Time < keys[i - 1].Time then
				error(kind .. ": all keypoints must be ordered by time", 3)
			end
		end
	end
	local function showKeys(s)
		local out = {}
		for _, k in s.Keypoints do
			table.insert(out, tostring(k))
		end
		return table.concat(out, " ")
	end
	local nseq = valueType("NumberSequence", {}, showKeys)
	NumberSequence = {
		new = function(a, b)
			if type(a) == "table" and kindOf[a] == nil then
				checkKeys(a, "NumberSequence")
				return nseq({ Keypoints = table.clone(a) })
			end
			a = tonumber(a) or 0
			return nseq({ Keypoints = { NumberSequenceKeypoint.new(0, a), NumberSequenceKeypoint.new(1, tonumber(b) or a) } })
		end,
	}
	local ckey = valueType("ColorSequenceKeypoint", {}, function(k)
		return num(k.Time) .. " " .. nums(k.Value[1], k.Value[2], k.Value[3])
	end)
	ColorSequenceKeypoint = {
		new = function(t, c)
			need(c, "Color3", "ColorSequenceKeypoint.new")
			return ckey({ Time = t, Value = c })
		end,
	}
	local cseq = valueType("ColorSequence", {}, showKeys)
	ColorSequence = {
		new = function(a, b)
			if type(a) == "table" and kindOf[a] == nil then
				checkKeys(a, "ColorSequence")
				return cseq({ Keypoints = table.clone(a) })
			end
			need(a, "Color3", "ColorSequence.new")
			return cseq({ Keypoints = { ColorSequenceKeypoint.new(0, a), ColorSequenceKeypoint.new(1, b or a) } })
		end,
	}

	-- Rect, Ray, Region3
	local rect = valueType("Rect", {}, function(r)
		return nums(r.Min[1], r.Min[2], r.Max[1], r.Max[2])
	end)
	Rect = {
		new = function(a, b, c, d)
			if typeof(a) == "Vector2" then
				a, b, c, d = a[1], a[2], b[1], b[2]
			end
			a, b, c, d = a or 0, b or 0, c or 0, d or 0
			local x0, x1, y0, y1 = math.min(a, c), math.max(a, c), math.min(b, d), math.max(b, d)
			return rect({ Min = v2(x0, y0), Max = v2(x1, y1), Width = x1 - x0, Height = y1 - y0 })
		end,
	}
	local ray
	ray = valueType("Ray", {
		ClosestPoint = function(r, p)
			local u = r.Direction.Unit
			return r.Origin + u * math.max(0, (p - r.Origin):Dot(u))
		end,
		Distance = function(r, p)
			return (p - r:ClosestPoint(p)).Magnitude
		end,
	}, function(r)
		return "{" .. tostring(r.Origin) .. "}, {" .. tostring(r.Direction) .. "}"
	end)
	Ray = {
		new = function(o, d)
			need(o, "Vector3", "Ray.new")
			need(d, "Vector3", "Ray.new")
			local u = d.Magnitude > 0 and d.Unit or d
			return ray({ Origin = o, Direction = d, Unit = u == d and nil or ray({ Origin = o, Direction = u }) })
		end,
	}
	local region = valueType("Region3", {
		ExpandToGrid = function(r, res)
			local lo, hi = r.CFrame.Position - r.Size / 2, r.CFrame.Position + r.Size / 2
			local function snap(v, f)
				return v3(f(v[1] / res) * res, f(v[2] / res) * res, f(v[3] / res) * res)
			end
			return Region3.new(snap(lo, math.floor), snap(hi, math.ceil))
		end,
	}, function(r)
		return tostring(r.CFrame) .. "; " .. tostring(r.Size)
	end)
	Region3 = {
		new = function(a, b)
			a, b = a or v3(0, 0, 0), b or v3(0, 0, 0)
			local m = (a + b) / 2
			return region({ CFrame = cf(m[1], m[2], m[3]), Size = b - a })
		end,
	}

	-- the int16 vectors: whole numbers only
	local function int16(kind, axes)
		local make
		local function each(f)
			return function(a, b)
				local out = {}
				for _, ax in axes do
					local x = type(a) == "number" and a or a[ax]
					local y = type(b) == "number" and b or b[ax]
					out[ax] = math.modf(f(x, y))
				end
				return make(out)
			end
		end
		make = valueType(kind, {}, function(v)
			local out = {}
			for i, ax in axes do
				out[i] = v[ax]
			end
			return nums(table.unpack(out))
		end, {
			__add = each(function(a, b)
				return a + b
			end),
			__sub = each(function(a, b)
				return a - b
			end),
			__mul = each(function(a, b)
				return a * b
			end),
			__div = each(function(a, b)
				return a / b
			end),
			__eq = function(a, b)
				for _, ax in axes do
					if a[ax] ~= b[ax] then
						return false
					end
				end
				return true
			end,
		})
		return { new = function(...)
			local out, args = {}, { ... }
			for i, ax in axes do
				out[ax] = math.modf(tonumber(args[i]) or 0)
			end
			return make(out)
		end }
	end
	Vector3int16 = int16("Vector3int16", { "X", "Y", "Z" })
	Vector2int16 = int16("Vector2int16", { "X", "Y" })
	local region16 = valueType("Region3int16", {}, function(r)
		return tostring(r.Min) .. "; " .. tostring(r.Max)
	end)
	Region3int16 = { new = function(a, b)
		return region16({ Min = a, Max = b })
	end }

	-- Faces, Axes, PhysicalProperties
	local FACES = { "Right", "Top", "Back", "Left", "Bottom", "Front" }
	local AXES = { "X", "Y", "Z" }
	local function flags(kind, names)
		local function show(v)
			local on = {}
			for _, n in names do
				if v[n] then
					table.insert(on, n)
				end
			end
			return table.concat(on, ", ")
		end
		local make = valueType(kind, {}, show)
		return { new = function(...)
			local out = {}
			for _, n in names do
				out[n] = false
			end
			for _, item in { ... } do
				if out[item.Name] ~= nil then
					out[item.Name] = true
				end
			end
			return make(out)
		end }
	end
	Faces = flags("Faces", FACES)
	Axes = flags("Axes", AXES)
	local physical = valueType("PhysicalProperties", {}, function(p)
		return nums(p.Density, p.Friction, p.Elasticity, p.FrictionWeight, p.ElasticityWeight)
	end)
	-- density, friction, elasticity as Roblox documents them
	local MATERIAL_PHYSICS = {
		Plastic = { 0.7, 0.3, 0.5 }, SmoothPlastic = { 0.7, 0.2, 0.5 }, Neon = { 0.7, 0.3, 0.2 }, Wood = { 0.35, 0.48, 0.2 }, WoodPlanks = { 0.35, 0.48, 0.2 },
		Marble = { 2.563, 0.2, 0.17 }, Slate = { 2.691, 0.4, 0.2 }, Concrete = { 2.403, 0.7, 0.2 }, Granite = { 2.691, 0.4, 0.2 }, Brick = { 1.922, 0.8, 0.15 },
		Pebble = { 2.403, 0.4, 0.17 }, Cobblestone = { 2.691, 0.5, 0.17 }, CorrodedMetal = { 7.85, 0.7, 0.2 }, DiamondPlate = { 7.85, 0.35, 0.25 }, Foil = { 2.7, 0.4, 0.25 },
		Metal = { 7.85, 0.4, 0.25 }, Grass = { 0.9, 0.4, 0.1 }, Sand = { 1.602, 0.5, 0.05 }, Fabric = { 0.7, 0.35, 0.05 }, Ice = { 0.919, 0.02, 0.15 }, Glass = { 2.403, 0.25, 0.2 }, ForceField = { 2.403, 0.25, 0.2 },
	}
	PhysicalProperties = { new = function(a, friction, elasticity, fw, ew)
		if typeof(a) == "EnumItem" then
			local m = MATERIAL_PHYSICS[a.Name] or MATERIAL_PHYSICS.Plastic
			a, friction, elasticity, fw, ew = m[1], m[2], m[3], a.Name == "Ice" and 3 or 1, 1
		end
		return physical({
			Density = math.clamp(a or 0.7, 0.0001, 100),
			Friction = math.clamp(friction or 0.3, 0, 2),
			Elasticity = math.clamp(elasticity or 0.5, 0, 1),
			FrictionWeight = math.clamp(fw or 1, 0, 100),
			ElasticityWeight = math.clamp(ew or 1, 0, 100),
		})
	end }

	-- Font, Content
	local font = valueType("Font", {}, function(f)
		return "Font { Family = " .. f.Family .. ", Weight = " .. f.Weight.Name .. ", Style = " .. f.Style.Name .. " }"
	end)
	Font = {
		new = function(family, weight, style)
			weight = weight or Enum.FontWeight.Regular
			return font({ Family = family, Weight = weight, Style = style or Enum.FontStyle.Normal, Bold = weight.Value >= 600 })
		end,
		fromName = function(name, weight, style)
			return Font.new("rbxasset://fonts/families/" .. name .. ".json", weight, style)
		end,
		fromEnum = function(item)
			local family = string.gsub(string.gsub(item.Name, "Bold$", ""), "Black$", "")
			return Font.fromName(family, string.find(item.Name, "Bold$") and Enum.FontWeight.Bold or string.find(item.Name, "Black$") and Enum.FontWeight.Heavy or nil)
		end,
		fromId = function(id, weight, style)
			return Font.new("rbxassetid://" .. tostring(id), weight, style)
		end,
	}
	local content = valueType("Content", {}, function(c)
		return c.Uri or ""
	end)
	Content = {
		fromUri = function(uri)
			return content({ Uri = uri, SourceType = Enum.ContentSourceType.Uri })
		end,
		fromAssetId = function(id)
			return content({ Uri = "rbxassetid://" .. tostring(id), SourceType = Enum.ContentSourceType.Uri })
		end,
		none = content({ Uri = "", SourceType = Enum.ContentSourceType.None }),
	}

	-- Random: PCG, seeded, so the same seed always gives the same numbers
	local rng
	local function nextU32(r)
		-- 32-bit xorshift-multiply; plenty for games
		local x = bit32.band(r._s[1] + 0x6D2B79F5, 0xFFFFFFFF)
		r._s[1] = x
		local function imul(a, b)
			local ah, al = bit32.rshift(a, 16), bit32.band(a, 0xFFFF)
			return bit32.band(bit32.lshift(bit32.band(ah * b, 0xFFFF), 16) + al * b, 0xFFFFFFFF)
		end
		local t = imul(bit32.bxor(x, bit32.rshift(x, 15)), bit32.bor(x, 1) % 0x100000)
		t = bit32.bxor(t, bit32.band(t + imul(bit32.bxor(t, bit32.rshift(t, 7)), bit32.bor(t, 61) % 0x100000), 0xFFFFFFFF))
		return bit32.bxor(t, bit32.rshift(t, 14))
	end
	local function unit(r)
		return (nextU32(r) * 0x200000 + bit32.rshift(nextU32(r), 11)) / 0x20000000000000
	end
	rng = valueType("Random", {
		NextNumber = function(r, a, b)
			a, b = a or 0, b or 1
			return a + unit(r) * (b - a)
		end,
		NextInteger = function(r, a, b)
			if type(a) ~= "number" or type(b) ~= "number" then
				error("Random:NextInteger needs a minimum and a maximum", 2)
			elseif a > b then
				error("invalid argument #2 to 'NextInteger' (interval is empty)", 2)
			end
			return math.floor(a + unit(r) * (b - a + 1))
		end,
		NextUnitVector = function(r)
			local z, t = unit(r) * 2 - 1, unit(r) * math.pi * 2
			local m = math.sqrt(1 - z * z)
			return v3(m * math.cos(t), m * math.sin(t), z)
		end,
		Shuffle = function(r, list)
			for i = #list, 2, -1 do
				local j = math.floor(1 + unit(r) * i)
				list[i], list[j] = list[j], list[i]
			end
		end,
		Clone = function(r)
			return rng({ _s = { r._s[1] } })
		end,
	}, function()
		return "Random"
	end)
	Random = { new = function(seed)
		return rng({ _s = { bit32.band(math.floor(seed or math.random(0, 2147483647)), 0xFFFFFFFF) } })
	end }

	-- DateTime
	local dt
	local function parts(ms, fmt)
		local d = os.date(fmt, ms // 1000)
		return { Year = d.year, Month = d.month, Day = d.day, Hour = d.hour, Minute = d.min, Second = d.sec, Millisecond = ms % 1000 }
	end
	local TOKENS = {
		{ "YYYY", "%Y" }, { "YY", "%y" }, { "MMMM", "%B" }, { "MMM", "%b" }, { "MM", "%m" }, { "DD", "%d" }, { "dddd", "%A" }, { "ddd", "%a" },
		{ "HH", "%H" }, { "hh", "%I" }, { "mm", "%M" }, { "ss", "%S" }, { "A", "%p" },
	}
	local function format(ms, text, prefix)
		local out, i = {}, 1
		while i <= #text do
			local hit
			for _, tk in TOKENS do
				if string.sub(text, i, i + #tk[1] - 1) == tk[1] then
					hit = tk
					break
				end
			end
			if hit then
				table.insert(out, os.date(prefix .. hit[2], ms // 1000))
				i += #hit[1]
			else
				table.insert(out, string.sub(text, i, i))
				i += 1
			end
		end
		return table.concat(out)
	end
	dt = valueType("DateTime", {
		ToUniversalTime = function(d)
			return parts(d.UnixTimestampMillis, "!*t")
		end,
		ToLocalTime = function(d)
			return parts(d.UnixTimestampMillis, "*t")
		end,
		ToIsoDate = function(d)
			return os.date("!%Y-%m-%dT%H:%M:%SZ", d.UnixTimestamp)
		end,
		FormatUniversalTime = function(d, text)
			return format(d.UnixTimestampMillis, text, "!")
		end,
		FormatLocalTime = function(d, text)
			return format(d.UnixTimestampMillis, text, "")
		end,
	}, function(d)
		return tostring(d.UnixTimestampMillis)
	end)
	local function fromMs(ms)
		return dt({ UnixTimestamp = ms // 1000, UnixTimestampMillis = ms })
	end
	local function fromParts(y, mo, d, h, mi, s, ms)
		return fromMs(os.time({ year = y or 1970, month = mo or 1, day = d or 1, hour = h or 0, min = mi or 0, sec = s or 0 }) * 1000 + (ms or 0))
	end
	DateTime = {
		now = function()
			return fromMs(math.floor(tick() * 1000))
		end,
		fromUnixTimestamp = function(s)
			return fromMs(s * 1000)
		end,
		fromUnixTimestampMillis = fromMs,
		fromUniversalTime = fromParts,
		fromLocalTime = fromParts,
		fromIsoDate = function(text)
			local y, mo, d, h, mi, s = string.match(text, "^(%d+)-(%d+)-(%d+)T(%d+):(%d+):(%d+)")
			if not y then
				return nil
			end
			return fromParts(tonumber(y), tonumber(mo), tonumber(d), tonumber(h), tonumber(mi), tonumber(s))
		end,
	}

	-- PathWaypoint, OverlapParams, CatalogSearchParams
	local waypoint = valueType("PathWaypoint", {}, function(w)
		return "{" .. tostring(w.Position) .. "} " .. w.Action.Name
	end)
	PathWaypoint = { new = function(pos, action, label)
		return waypoint({ Position = pos or v3(0, 0, 0), Action = action or Enum.PathWaypointAction.Walk, Label = label or "" })
	end }
	OverlapParams = { new = function()
		local p = { FilterDescendantsInstances = {}, FilterType = Enum.RaycastFilterType.Exclude, MaxParts = 0, CollisionGroup = "Default", RespectCanCollide = false, BruteForceAllSlow = false }
		kindOf[p] = "OverlapParams"
		return p
	end }

	-- SharedTable: a plain table here, because Codr runs every script in one place
	local shared = {}
	SharedTable = {
		new = function(t)
			local s = t and table.clone(t) or {}
			kindOf[s] = "SharedTable"
			return s
		end,
		clear = table.clear,
		clone = function(t)
			return SharedTable.new(t)
		end,
		size = function(t)
			local n = 0
			for _ in t do
				n += 1
			end
			return n
		end,
		increment = function(t, k, d)
			local old = t[k] or 0
			t[k] = old + d
			return old
		end,
		update = function(t, k, f)
			t[k] = f(t[k])
		end,
	}

	-- more of Vector3, Vector2 and CFrame
	v3methods.Ceil = function(a)
		return v3(math.ceil(a[1]), math.ceil(a[2]), math.ceil(a[3]))
	end
	v3methods.Sign = function(a)
		return v3(math.sign(a[1]), math.sign(a[2]), math.sign(a[3]))
	end
	v3methods.Angle = function(a, b, axis)
		local c = a:Cross(b)
		local angle = math.atan2(c.Magnitude, a:Dot(b))
		return axis and axis:Dot(c) < 0 and -angle or angle
	end
	V3mt.__idiv = function(a, b)
		return (a / b):Floor()
	end
	local NORMALS = { Right = v3(1, 0, 0), Top = v3(0, 1, 0), Back = v3(0, 0, 1), Left = v3(-1, 0, 0), Bottom = v3(0, -1, 0), Front = v3(0, 0, -1) }
	V3.FromNormalId = function(id)
		return NORMALS[id.Name]
	end
	V3.fromNormalId = V3.FromNormalId
	V3.FromAxis = function(axis)
		return v3(axis.Name == "X" and 1 or 0, axis.Name == "Y" and 1 or 0, axis.Name == "Z" and 1 or 0)
	end
	V3.fromAxis = V3.FromAxis
	Vector2.xAxis, Vector2.yAxis = v2(1, 0), v2(0, 1)

	local function quatToMatrix(x, y, z, w)
		local m = math.sqrt(x * x + y * y + z * z + w * w)
		x, y, z, w = x / m, y / m, z / m, w / m
		return {
			1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w),
			2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w),
			2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y),
		}
	end
	local oldNew = CFrame.new
	CFrame.new = function(a, b, c, ...)
		if select("#", ...) == 4 then
			return cf(a, b, c, quatToMatrix(...))
		end
		return oldNew(a, b, c, ...)
	end
	CFrame.fromAxisAngle = function(axis, angle)
		local u, s = axis.Unit, math.sin(angle / 2)
		return cf(0, 0, 0, quatToMatrix(u[1] * s, u[2] * s, u[3] * s, math.cos(angle / 2)))
	end
	CFrame.fromMatrix = function(pos, x, y, z)
		z = z or x:Cross(y).Unit
		return cf(pos[1], pos[2], pos[3], { x[1], y[1], z[1], x[2], y[2], z[2], x[3], y[3], z[3] })
	end
	CFrame.fromRotationBetweenVectors = function(from, to)
		local axis = from:Cross(to)
		if axis.Magnitude < 1e-6 then
			if from:Dot(to) > 0 then
				return cf(0, 0, 0)
			end
			axis = math.abs(from.Unit[1]) < 0.9 and from:Cross(v3(1, 0, 0)) or from:Cross(v3(0, 1, 0))
		end
		return CFrame.fromAxisAngle(axis, math.atan2(from:Cross(to).Magnitude, from:Dot(to)))
	end
	CFrame.lookAt = function(at, target, up)
		local look = target - at
		if up == nil or look.Magnitude == 0 then
			return lookAt(at[1], at[2], at[3], target[1], target[2], target[3])
		end
		local back = -look.Unit
		local right = up:Cross(back).Unit
		return CFrame.fromMatrix(at, right, back:Cross(right), back)
	end
	CFrame.lookAlong = function(at, dir, up)
		return CFrame.lookAt(at, at + dir, up)
	end
	CFrame.fromEulerAngles = function(x, y, z, order)
		local r = { X = rotX(x), Y = rotY(y), Z = rotZ(z) }
		local o = order and order.Name or "XYZ"
		return cf(0, 0, 0, matmul(matmul(r[string.sub(o, 1, 1)], r[string.sub(o, 2, 2)]), r[string.sub(o, 3, 3)]))
	end
	local function toEulerXYZ(c)
		local r = c[4]
		local y = math.asin(math.clamp(r[3], -1, 1))
		if math.abs(r[3]) < 0.99999 then
			return math.atan2(-r[6], r[9]), y, math.atan2(-r[2], r[1])
		end
		return math.atan2(r[8], r[5]), y, 0
	end
	cfmethods.ToEulerAnglesXYZ = toEulerXYZ
	cfmethods.ToEulerAngles = function(c, order)
		if order and order.Name == "YXZ" then
			return toOrientation(c[4])
		end
		return toEulerXYZ(c)
	end
	cfmethods.ToAxisAngle = function(c)
		local r = c[4]
		local angle = math.acos(math.clamp((r[1] + r[5] + r[9] - 1) / 2, -1, 1))
		if angle < 1e-6 then
			return v3(1, 0, 0), 0
		end
		if math.pi - angle < 1e-4 then
			-- half a turn: read the axis off the diagonal
			local x, y, z = math.sqrt(math.max(0, (r[1] + 1) / 2)), math.sqrt(math.max(0, (r[5] + 1) / 2)), math.sqrt(math.max(0, (r[9] + 1) / 2))
			if r[2] < 0 then
				y = -y
			end
			if r[3] < 0 then
				z = -z
			end
			return v3(x, y, z).Unit, angle
		end
		return v3(r[8] - r[6], r[3] - r[7], r[4] - r[2]).Unit, angle
	end
	cfmethods.AngleBetween = function(a, b)
		local _, angle = (a:Inverse() * b):ToAxisAngle()
		return angle
	end
	cfmethods.VectorToWorldSpace = function(c, v)
		local r = c[4]
		return v3(r[1] * v[1] + r[2] * v[2] + r[3] * v[3], r[4] * v[1] + r[5] * v[2] + r[6] * v[3], r[7] * v[1] + r[8] * v[2] + r[9] * v[3])
	end
	cfmethods.VectorToObjectSpace = function(c, v)
		local r = c[4]
		return v3(r[1] * v[1] + r[4] * v[2] + r[7] * v[3], r[2] * v[1] + r[5] * v[2] + r[8] * v[3], r[3] * v[1] + r[6] * v[2] + r[9] * v[3])
	end
	cfmethods.Orthonormalize = function(c)
		local r = c[4]
		local x = v3(r[1], r[4], r[7]).Unit
		local y = v3(r[2], r[5], r[8])
		y = (y - x * x:Dot(y)).Unit
		return CFrame.fromMatrix(v3(c[1], c[2], c[3]), x, y)
	end
	cfmethods.FuzzyEq = function(a, b, eps)
		eps = eps or 1e-5
		for i = 1, 3 do
			if math.abs(a[i] - b[i]) > eps then
				return false
			end
		end
		for i = 1, 9 do
			if math.abs(a[4][i] - b[4][i]) > eps then
				return false
			end
		end
		return true
	end
	-- rotations blend around one axis, so a half-way door is half open
	cfmethods.Lerp = function(a, b, t)
		local axis, angle = (a:Inverse() * b):ToAxisAngle()
		local rot = angle == 0 and a[4] or matmul(a[4], CFrame.fromAxisAngle(axis, angle * t)[4])
		return cf(a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, a[3] + (b[3] - a[3]) * t, rot)
	end

	-- turns the text form used in api.luau into a value
	local function split(text)
		local out = {}
		for n in string.gmatch(text, "[^,]+") do
			table.insert(out, n == "inf" and math.huge or n == "-inf" and -math.huge or tonumber(n))
		end
		return out
	end
	local ZERO = {
		Vector3 = function()
			return v3(0, 0, 0)
		end,
		Vector2 = function()
			return v2(0, 0)
		end,
		Color3 = function()
			return c3(0, 0, 0)
		end,
		CFrame = function()
			return cf(0, 0, 0)
		end,
		UDim2 = function()
			return udim2(0, 0, 0, 0)
		end,
		UDim = function()
			return udim(0, 0)
		end,
		NumberRange = function()
			return NumberRange.new(0)
		end,
		Rect = function()
			return Rect.new(0, 0, 0, 0)
		end,
		Faces = function()
			return Faces.new()
		end,
		Axes = function()
			return Axes.new()
		end,
		Font = function()
			return Font.fromName("SourceSansPro")
		end,
	}
	parseValue = function(p, text)
		local kind = p.kind
		if kind == "boolean" then
			return text == "1"
		elseif kind == "string" then
			return text or ""
		elseif text == nil or text == "" then
			if kind == "number" then
				return 0
			elseif kind == "EnumItem" then
				return p.enum and enumFind(p.enum, 0) or nil
			end
			return ZERO[kind] and ZERO[kind]() or nil
		end
		if kind == "Font" or kind == "any" or p.loose then
			return ZERO[kind] and ZERO[kind]() or nil
		end
		local n = split(text)
		if kind == "number" then
			return n[1]
		elseif kind == "EnumItem" then
			return enumFind(p.enum, n[1])
		elseif kind == "Vector3" then
			return v3(n[1], n[2], n[3])
		elseif kind == "Vector2" then
			return v2(n[1], n[2])
		elseif kind == "Color3" then
			return c3(n[1], n[2], n[3])
		elseif kind == "UDim2" then
			return udim2(n[1], n[2], n[3], n[4])
		elseif kind == "UDim" then
			return udim(n[1], n[2])
		elseif kind == "Rect" then
			return Rect.new(n[1], n[2], n[3], n[4])
		elseif kind == "BrickColor" then
			return BrickColor.new(n[1])
		elseif kind == "NumberRange" then
			return NumberRange.new(n[1], n[2])
		elseif kind == "CFrame" then
			return cf(n[1], n[2], n[3], { table.unpack(n, 4, 12) })
		elseif kind == "NumberSequence" then
			local keys = {}
			for i = 1, #n, 3 do
				table.insert(keys, NumberSequenceKeypoint.new(n[i], n[i + 1], n[i + 2]))
			end
			return NumberSequence.new(keys)
		elseif kind == "ColorSequence" then
			local keys = {}
			for i = 1, #n, 4 do
				table.insert(keys, ColorSequenceKeypoint.new(n[i], c3(n[i + 1], n[i + 2], n[i + 3])))
			end
			return ColorSequence.new(keys)
		end
		return nil
	end
end

------------------------------------------------------------------------------------------
-- More instance classes
------------------------------------------------------------------------------------------
for _, name in { "Script", "LocalScript", "ModuleScript" } do
	local cls = classes[name]
	cls.props.Disabled = { kind = "boolean", default = function()
		return false
	end }
	cls.props.Enabled = {
		kind = "boolean",
		get = function(inst, st)
			return not st.props.Disabled
		end,
		set = function(inst, st, v)
			st.props.Disabled = not v
		end,
	}
	cls.props.Source = {
		readonly = true,
		get = function()
			error("The current thread cannot access 'Source' (lacking capability)", 3)
		end,
	}
end

defineClass("Team", "Instance", {
	props = {
		TeamColor = { kind = "BrickColor", default = function()
			return BrickColor.new("White")
		end },
		AutoAssignable = { kind = "boolean", default = function()
			return true
		end },
	},
})

-- GUI ---------------------------------------------------------------------------------
defineClass("GuiBase2d", "Instance", { creatable = false })
defineClass("LayerCollector", "GuiBase2d", { creatable = false })
defineClass("ScreenGui", "LayerCollector", {
	props = {
		Enabled = { kind = "boolean", default = function()
			return true
		end },
		ResetOnSpawn = { kind = "boolean", default = function()
			return true
		end },
		DisplayOrder = { kind = "number", default = function()
			return 0
		end },
		IgnoreGuiInset = { kind = "boolean", default = function()
			return false
		end },
	},
})
defineClass("GuiObject", "GuiBase2d", {
	creatable = false,
	events = { MouseEnter = true, MouseLeave = true, InputBegan = true },
	props = {
		Position = { kind = "UDim2", default = function()
			return udim2(0, 0, 0, 0)
		end },
		Size = { kind = "UDim2", default = function()
			return udim2(0, 0, 0, 0)
		end },
		AnchorPoint = { kind = "Vector2", default = function()
			return v2(0, 0)
		end },
		BackgroundColor3 = { kind = "Color3", default = function()
			return c3(163 / 255, 162 / 255, 165 / 255)
		end },
		BackgroundTransparency = { kind = "number", default = function()
			return 0
		end },
		BorderSizePixel = { kind = "number", default = function()
			return 1
		end },
		Visible = { kind = "boolean", default = function()
			return true
		end },
		ZIndex = { kind = "number", default = function()
			return 1
		end },
		LayoutOrder = { kind = "number", default = function()
			return 0
		end },
		AbsoluteSize = { readonly = true, get = function()
			return v2(0, 0)
		end },
	},
})
defineClass("Frame", "GuiObject")
defineClass("ScrollingFrame", "GuiObject")
defineClass("ImageLabel", "GuiObject", { props = { Image = { kind = "string", default = function()
	return ""
end } } })
local textProps = {
	Text = { kind = "string", default = function()
		return "Label"
	end },
	TextColor3 = { kind = "Color3", default = function()
		return c3(27 / 255, 42 / 255, 53 / 255)
	end },
	TextSize = { kind = "number", default = function()
		return 8
	end },
	TextScaled = { kind = "boolean", default = function()
		return false
	end },
	TextWrapped = { kind = "boolean", default = function()
		return false
	end },
	TextTransparency = { kind = "number", default = function()
		return 0
	end },
	Font = { kind = "EnumItem", default = function()
		return Enum.Font.SourceSans
	end },
}
defineClass("TextLabel", "GuiObject", { props = table.clone(textProps) })
local buttonEvents = { MouseButton1Click = true, MouseButton1Down = true, MouseButton1Up = true, Activated = true }
defineClass("TextButton", "GuiObject", { props = table.clone(textProps), events = buttonEvents })
classes.TextButton.props.Text = { kind = "string", default = function()
	return "Button"
end }
defineClass("ImageButton", "GuiObject", { events = buttonEvents, props = { Image = { kind = "string", default = function()
	return ""
end } } })
defineClass("TextBox", "GuiObject", { props = table.clone(textProps), events = { FocusLost = true } })
defineClass("UIListLayout", "Instance", {
	props = {
		Padding = { kind = "UDim", default = function()
			return udim(0, 0)
		end },
		FillDirection = { kind = "EnumItem", default = function()
			return Enum.FillDirection.Vertical
		end },
		HorizontalAlignment = { kind = "EnumItem" },
		SortOrder = { kind = "EnumItem" },
	},
})
defineClass("PlayerGui", "Instance", { creatable = false })
defineClass("PlayerScripts", "Instance", { creatable = false })
defineClass("Backpack", "Instance", { creatable = false })
defineClass("StarterGui", "Instance", { creatable = false })

-- clicks and prompts ----------------------------------------------------------------------
defineClass("ClickDetector", "Instance", {
	events = { MouseClick = true, RightMouseClick = true, MouseHoverEnter = true, MouseHoverLeave = true },
	props = { MaxActivationDistance = { kind = "number", default = function()
		return 32
	end } },
})
defineClass("ProximityPrompt", "Instance", {
	events = { Triggered = true, TriggerEnded = true, PromptShown = true, PromptHidden = true, PromptButtonHoldBegan = true, PromptButtonHoldEnded = true },
	props = {
		ActionText = { kind = "string", default = function()
			return "Interact"
		end },
		ObjectText = { kind = "string", default = function()
			return ""
		end },
		HoldDuration = { kind = "number", default = function()
			return 0
		end },
		MaxActivationDistance = { kind = "number", default = function()
			return 10
		end },
		Enabled = { kind = "boolean", default = function()
			return true
		end },
		RequiresLineOfSight = { kind = "boolean", default = function()
			return true
		end },
		KeyboardKeyCode = { kind = "EnumItem", default = function()
			return Enum.KeyCode.E
		end },
		Style = { kind = "EnumItem", default = function()
			return Enum.ProximityPromptStyle.Default
		end },
	},
})

-- remotes and bindables -------------------------------------------------------------------
-- There's no server/client split in Codr: everything runs together, so remotes deliver
-- messages straight to the other side.
defineClass("RemoteEvent", "Instance", {
	events = { OnServerEvent = true, OnClientEvent = true },
	methods = {
		FireServer = function(self, ...)
			fireIf(state[self], "OnServerEvent", localPlayer, ...)
		end,
		FireClient = function(self, player, ...)
			fireIf(state[self], "OnClientEvent", ...)
		end,
		FireAllClients = function(self, ...)
			fireIf(state[self], "OnClientEvent", ...)
		end,
	},
})
for _, m in { "FireServer", "FireClient", "FireAllClients" } do
	classes.UnreliableRemoteEvent.methods[m] = classes.RemoteEvent.methods[m]
end
defineClass("RemoteFunction", "Instance", {
	props = {
		OnServerInvoke = { kind = "any" },
		OnClientInvoke = { kind = "any" },
	},
	methods = {
		InvokeServer = function(self, ...)
			local cb = state[self].props.OnServerInvoke
			if not cb then
				error("RemoteFunction has no OnServerInvoke callback", 2)
			end
			return cb(localPlayer, ...)
		end,
		InvokeClient = function(self, player, ...)
			local cb = state[self].props.OnClientInvoke
			if not cb then
				error("RemoteFunction has no OnClientInvoke callback", 2)
			end
			return cb(...)
		end,
	},
})
defineClass("BindableEvent", "Instance", {
	events = { Event = true },
	methods = {
		Fire = function(self, ...)
			fireIf(state[self], "Event", ...)
		end,
	},
})
defineClass("BindableFunction", "Instance", {
	props = { OnInvoke = { kind = "any" } },
	methods = {
		Invoke = function(self, ...)
			local cb = state[self].props.OnInvoke
			if not cb then
				error("BindableFunction has no OnInvoke callback", 2)
			end
			return cb(...)
		end,
	},
})

-- services --------------------------------------------------------------------------------
local tagged = {} -- tag -> { list of instances }
local tagSignals = {} -- "added:tag"/"removed:tag" -> signal
local function tagSignal(kind, tag)
	local key = kind .. ":" .. tag
	tagSignals[key] = tagSignals[key] or newSignal(key)
	return tagSignals[key]
end
local function addTag(inst, tag)
	local st = state[inst]
	st.tags = st.tags or {}
	if st.tags[tag] then
		return
	end
	st.tags[tag] = true
	tagged[tag] = tagged[tag] or {}
	table.insert(tagged[tag], inst)
	tagSignal("added", tag):_fire(inst)
end
local function removeTag(inst, tag)
	local st = state[inst]
	if not (st.tags and st.tags[tag]) then
		return
	end
	st.tags[tag] = nil
	local list = tagged[tag]
	for i, x in list do
		if x == inst then
			table.remove(list, i)
			break
		end
	end
	tagSignal("removed", tag):_fire(inst)
end
local function getTags(inst)
	local out = {}
	for t in state[inst].tags or {} do
		table.insert(out, t)
	end
	table.sort(out)
	return out
end
defineClass("CollectionService", "Instance", {
	creatable = false,
	methods = {
		AddTag = function(self, inst, tag)
			addTag(inst, tag)
		end,
		RemoveTag = function(self, inst, tag)
			removeTag(inst, tag)
		end,
		HasTag = function(self, inst, tag)
			return (state[inst].tags or {})[tag] == true
		end,
		GetTagged = function(self, tag)
			local out = {}
			for _, inst in tagged[tag] or {} do
				if not state[inst].destroyed then
					table.insert(out, inst)
				end
			end
			return out
		end,
		GetTags = function(self, inst)
			return getTags(inst)
		end,
		GetInstanceAddedSignal = function(self, tag)
			return tagSignal("added", tag)
		end,
		GetInstanceRemovedSignal = function(self, tag)
			return tagSignal("removed", tag)
		end,
	},
})
classes.Instance.methods.AddTag = function(self, tag)
	addTag(self, tag)
end
classes.Instance.methods.RemoveTag = function(self, tag)
	removeTag(self, tag)
end
classes.Instance.methods.HasTag = function(self, tag)
	return (state[self].tags or {})[tag] == true
end
classes.Instance.methods.GetTags = function(self)
	return getTags(self)
end

-- Data stores save on this phone, per project, so progress survives between runs.
local DataStoreMt = {}
DataStoreMt.__index = DataStoreMt
local function storeKey(key)
	return tostring(key)
end
function DataStoreMt:GetAsync(key)
	local text = STORE("get", self._name, storeKey(key))
	if text == "" then
		return nil
	end
	return jsonDecode(text)
end
function DataStoreMt:SetAsync(key, value)
	if self._ordered and not (type(value) == "number" and value % 1 == 0) then
		error("An ordered data store only takes whole numbers", 2)
	end
	STORE("set", self._name, storeKey(key), jsonEncode(value))
	local keys = self:_keys()
	if not keys[storeKey(key)] then
		keys[storeKey(key)] = true
		STORE("set", self._name, "\1keys", jsonEncode(keys))
	end
end
-- the keys in use, for ListKeysAsync and GetSortedAsync
function DataStoreMt:_keys()
	local text = STORE("get", self._name, "\1keys")
	return text == "" and {} or jsonDecode(text)
end
local function pagesOf(list, size)
	local at = 1
	local pages = {}
	function pages:GetCurrentPage()
		return table.move(list, at, math.min(at + size - 1, #list), 1, {})
	end
	function pages:AdvanceToNextPageAsync()
		if self.IsFinished then
			error("No pages to advance to", 2)
		end
		at += size
		self.IsFinished = at + size > #list
	end
	pages.IsFinished = at + size > #list
	return pages
end
function DataStoreMt:ListKeysAsync(prefix, size)
	local list = {}
	for key in self:_keys() do
		if string.sub(key, 1, #(prefix or "")) == (prefix or "") then
			table.insert(list, { KeyName = key })
		end
	end
	table.sort(list, function(a, b)
		return a.KeyName < b.KeyName
	end)
	return pagesOf(list, if size and size > 0 then size else 50)
end
function DataStoreMt:GetSortedAsync(ascending, size, least, most)
	if not self._ordered then
		error("Only ordered data stores can be sorted: use GetOrderedDataStore", 2)
	end
	local list = {}
	for key in self:_keys() do
		local value = self:GetAsync(key)
		if value and value >= (least or -math.huge) and value <= (most or math.huge) then
			table.insert(list, { key = key, value = value })
		end
	end
	table.sort(list, function(a, b)
		if a.value == b.value then
			return a.key < b.key
		end
		return (a.value < b.value) == (ascending == true)
	end)
	return pagesOf(list, math.clamp(size or 50, 1, 100))
end
function DataStoreMt:UpdateAsync(key, fn)
	local new = fn(self:GetAsync(key))
	if new ~= nil then
		self:SetAsync(key, new)
	end
	return new
end
function DataStoreMt:IncrementAsync(key, delta)
	local v = (tonumber(self:GetAsync(key)) or 0) + (delta or 1)
	self:SetAsync(key, v)
	return v
end
function DataStoreMt:RemoveAsync(key)
	local old = self:GetAsync(key)
	STORE("remove", self._name, storeKey(key))
	local keys = self:_keys()
	keys[storeKey(key)] = nil
	STORE("set", self._name, "\1keys", jsonEncode(keys))
	return old
end
local function getStore(name, scope)
	local s = setmetatable({ _name = tostring(name) .. (scope and ("/" .. tostring(scope)) or "") }, DataStoreMt)
	kindOf[s] = "Instance"
	return s
end
defineClass("DataStoreService", "Instance", {
	creatable = false,
	methods = {
		GetDataStore = function(self, name, scope)
			return getStore(name, scope)
		end,
		GetGlobalDataStore = function(self)
			return getStore("global")
		end,
		GetOrderedDataStore = function(self, name, scope)
			local s = getStore("ordered:" .. tostring(name), scope)
			s._ordered = true
			return s
		end,
	},
})
defineClass("UserInputService", "Instance", {
	creatable = false,
	events = { InputBegan = true, InputEnded = true, InputChanged = true, TouchTap = true, JumpRequest = true },
	props = {
		TouchEnabled = { readonly = true, get = function()
			return true
		end },
		KeyboardEnabled = { readonly = true, get = function()
			return false
		end },
		MouseEnabled = { readonly = true, get = function()
			return false
		end },
	},
	methods = {
		IsKeyDown = function()
			return false
		end,
	},
})
defineClass("ProximityPromptService", "Instance", { creatable = false, events = { PromptTriggered = true, PromptShown = true, PromptHidden = true } })
defineClass("MarketplaceService", "Instance", {
	creatable = false,
	methods = {
		PromptProductPurchase = function()
			warn("Purchases aren't available in Codr")
		end,
		PromptGamePassPurchase = function()
			warn("Purchases aren't available in Codr")
		end,
		UserOwnsGamePassAsync = function()
			return false
		end,
	},
})
for _, name in { "StarterPlayer", "StarterPlayerScripts", "StarterCharacterScripts", "StarterPack", "ReplicatedFirst", "Teams", "SoundService", "Chat", "TextChatService" } do
	if not classes[name] then
		defineClass(name, "Instance", { creatable = false })
	end
end
classes.StarterPlayer.props.CharacterWalkSpeed = { kind = "number", default = function()
	return 16
end }
classes.StarterPlayer.props.CharacterJumpPower = { kind = "number", default = function()
	return 50
end }
for _, name in { "ReplicatedFirst", "StarterPlayer", "StarterPack", "Teams", "SoundService", "CollectionService", "DataStoreService", "UserInputService", "ProximityPromptService", "MarketplaceService", "Chat", "TextChatService" } do
	if not services[name] then
		addService(name)
	end
end
do
	local sp = services.StarterPlayer
	local a = newInstance("StarterPlayerScripts")
	state[a].Name = "StarterPlayerScripts"
	setParent(a, sp)
	local b = newInstance("StarterCharacterScripts")
	state[b].Name = "StarterCharacterScripts"
	setParent(b, sp)
end
local collection = services.CollectionService
local promptService = services.ProximityPromptService

------------------------------------------------------------------------------------------
-- Raycasting
------------------------------------------------------------------------------------------
RaycastParams = {
	new = function()
		local p = { FilterDescendantsInstances = {}, FilterType = Enum.RaycastFilterType.Exclude, IgnoreWater = true, CollisionGroup = "Default", RespectCanCollide = false }
		kindOf[p] = "RaycastParams"
		return p
	end,
}
local function filtered(inst, params)
	if not params then
		return false
	end
	local inList = false
	for _, f in params.FilterDescendantsInstances or {} do
		if inst == f or inst:IsDescendantOf(f) then
			inList = true
			break
		end
	end
	if params.FilterType == Enum.RaycastFilterType.Include then
		return not inList
	end
	return inList
end
-- ray against a rotated box: work in the box's own space (slab test)
local function rayBox(o, d, c, size)
	local r = c[4]
	local px, py, pz = o[1] - c[1], o[2] - c[2], o[3] - c[3]
	-- R transposed times vector
	local lo = { r[1] * px + r[4] * py + r[7] * pz, r[2] * px + r[5] * py + r[8] * pz, r[3] * px + r[6] * py + r[9] * pz }
	local ld = { r[1] * d[1] + r[4] * d[2] + r[7] * d[3], r[2] * d[1] + r[5] * d[2] + r[8] * d[3], r[3] * d[1] + r[6] * d[2] + r[9] * d[3] }
	local tmin, tmax, axis, sign = -math.huge, math.huge, 1, -1
	for k = 1, 3 do
		local h = size[k] / 2
		if math.abs(ld[k]) < 1e-9 then
			if lo[k] < -h or lo[k] > h then
				return nil
			end
		else
			local t1 = (-h - lo[k]) / ld[k]
			local t2 = (h - lo[k]) / ld[k]
			local s = -1
			if t1 > t2 then
				t1, t2 = t2, t1
				s = 1
			end
			if t1 > tmin then
				tmin, axis, sign = t1, k, s
			end
			tmax = math.min(tmax, t2)
			if tmin > tmax then
				return nil
			end
		end
	end
	if tmax < 0 then
		return nil
	end
	local t = math.max(tmin, 0)
	-- normal in world space: column `axis` of R, times sign
	local n = { r[axis] * sign, r[axis + 3] * sign, r[axis + 6] * sign }
	return t, n
end
classes.Workspace.methods.Raycast = function(self, origin, direction, params)
	local best, bestT, bestN = nil, math.huge, nil
	local len = direction.Magnitude
	if len == 0 then
		return nil
	end
	for _, inst in partById do
		local st = state[inst]
		if not st.destroyed and inWorkspace(inst) and not filtered(inst, params) and not (params and params.RespectCanCollide and not st.props.CanCollide) then
			syncFromPhysics(st)
			local t, n = rayBox(origin, direction, st.props.CFrame, st.props.Size)
			if t and t <= 1 and t < bestT then
				best, bestT, bestN = inst, t, n
			end
		end
	end
	if not best then
		return nil
	end
	local result = {
		Instance = best,
		Position = origin + direction * bestT,
		Normal = v3(bestN[1], bestN[2], bestN[3]),
		Distance = len * bestT,
		Material = state[best].props.Material,
	}
	kindOf[result] = "RaycastResult"
	return result
end
classes.Workspace.methods.FindPartOnRay = function(self, ray)
	warn("FindPartOnRay is deprecated; use workspace:Raycast")
	return nil
end

------------------------------------------------------------------------------------------
-- Loading a project's instance tree (called from C++ before the sandbox locks globals)
------------------------------------------------------------------------------------------
local function makeClass(name)
	if not classes[name] then
		defineClass(name, "Instance")
	end
	return classes[name]
end

local function applyProps(inst, props, pendingRefs)
	local st = state[inst]
	for name, value in props do
		if name == "Attributes" then
			for k, v in value do
				if type(v) == "table" and rawget(v, "__enum") then
					v = v.__type and Enum[v.__type]:FromValue(v.__enum)
				end
				st.attributes[k] = v
			end
			continue
		end
		if name == "SmoothGrid" or name == "MaterialColors" then
			if hooks.terrain then
				hooks.terrain(name, value)
			end
			continue
		end
		if name == "Tags" then
			for tag in string.gmatch(value, "[^%z]+") do
				addTag(inst, tag)
			end
			continue
		end
		local def = lookupProp(st.cls, name)
		if not def or def.readonly then
			continue
		end
		if type(value) == "table" and rawget(value, "__ref") then
			table.insert(pendingRefs, { inst, name, value.__ref })
			continue
		end
		if type(value) == "table" and rawget(value, "__enum") then
			local item = def.enum and enumFind(def.enum, value.__enum)
			if not item then
				continue
			end
			value = item
		end
		if def.kind == "Content" and type(value) == "string" then
			value = Content.fromUri(value)
		end
		if def.kind == "BrickColor" and type(value) == "number" then
			value = BrickColor.new(value)
		end
		if def.kind and def.kind ~= "any" and not def.loose and typeof(value) ~= def.kind then
			continue
		end
		if def.set then
			def.set(inst, st, value)
		else
			st.props[name] = value
		end
	end
end

local function buildNode(node, byId, pendingRefs)
	local cls = makeClass(node.c)
	local inst, st = newInstance(cls.name)
	st.Name = node.n
	st.source = node.s
	byId[node.i] = inst
	if node.p then
		applyProps(inst, node.p, pendingRefs)
	end
	for _, child in node.k or {} do
		setParent(buildNode(child, byId, pendingRefs), inst)
	end
	return inst
end

function __codr_load(builder)
	local tree = builder(
		v3,
		c3,
		function(x, y, z, ...)
			return cf(x, y, z, { ... })
		end,
		function(n)
			return { __enum = n }
		end,
		udim2,
		udim,
		v2,
		function(id)
			return { __ref = id }
		end,
		-- the rarer types, by name
		function(kind, ...)
			local a = { ... }
			if kind == "enum" then
				return { __type = a[1], __enum = a[2] }
			elseif kind == "ns" then
				local keys = {}
				for i = 1, #a, 3 do
					table.insert(keys, NumberSequenceKeypoint.new(a[i], a[i + 1], a[i + 2]))
				end
				return NumberSequence.new(keys)
			elseif kind == "cs" then
				local keys = {}
				for i = 1, #a, 4 do
					table.insert(keys, ColorSequenceKeypoint.new(a[i], c3(a[i + 1], a[i + 2], a[i + 3])))
				end
				return ColorSequence.new(keys)
			elseif kind == "nr" then
				return NumberRange.new(a[1], a[2])
			elseif kind == "rect" then
				return Rect.new(a[1], a[2], a[3], a[4])
			elseif kind == "phys" then
				return PhysicalProperties.new(a[1], a[2], a[3], a[4], a[5])
			elseif kind == "font" then
				return Font.new(a[1], Enum.FontWeight:FromValue(a[2]) or Enum.FontWeight.Regular, Enum.FontStyle:FromValue(a[3]) or Enum.FontStyle.Normal)
			end
			return nil
		end
	)
	local byId, pendingRefs = {}, {}
	for _, node in tree do
		local service = services[node.c]
		if not service then
			makeClass(node.c)
			service = addService(node.c, node.n)
		end
		if node.p then
			applyProps(service, node.p, pendingRefs)
		end
		byId[node.i] = service
		for _, child in node.k or {} do
			-- containers that already exist (StarterPlayerScripts...) are filled, not duplicated
			local existing = service:FindFirstChild(child.n)
			if existing and (child.c == "StarterPlayerScripts" or child.c == "StarterCharacterScripts" or child.c == "Terrain" or child.c == "Camera") and state[existing].cls.name == child.c then
				if child.p and child.c ~= "Camera" then
					applyProps(existing, child.p, pendingRefs)
				end
				byId[child.i] = existing
				for _, grandchild in child.k or {} do
					setParent(buildNode(grandchild, byId, pendingRefs), existing)
				end
			else
				local inst = buildNode(child, byId, pendingRefs)
				setParent(inst, service)
			end
		end
	end
	for _, r in pendingRefs do
		local target = byId[r[3]]
		if target then
			state[r[1]].props[r[2]] = target
		end
	end
	if IS3D then
		-- which part is which in the Explorer
		local out = {}
		for id, inst in byId do
			if state[inst].partId then
				table.insert(out, `{state[inst].partId} {id}`)
			end
		end
		GUI("partnodes", table.concat(out, "\n"))
	end
end

------------------------------------------------------------------------------------------
-- Things shown in play mode: GUIs, leaderstats, prompts
------------------------------------------------------------------------------------------
local nextGuiId = 0
local guiById = {}

local function guiId(inst)
	local st = state[inst]
	if not st.guiId then
		nextGuiId += 1
		st.guiId = nextGuiId
		guiById[nextGuiId] = inst
	end
	return st.guiId
end

local function clean(s)
	return (string.gsub(tostring(s), "[\t\n\r]", " "))
end

local lastLeaderstats = nil
local function updateLeaderstats(player)
	local folder = player and player:FindFirstChild("leaderstats")
	local text = ""
	if folder then
		local parts = {}
		for _, v in state[folder].children do
			local value = state[v].props.Value
			if value ~= nil then
				table.insert(parts, clean(state[v].Name) .. "\t" .. clean(tostring(value)))
			end
		end
		text = table.concat(parts, "\n")
	end
	if text ~= lastLeaderstats then
		lastLeaderstats = text
		GUI("leaderstats", text)
	end
end

local shownPrompts = {}
local lastPromptText = nil
local function promptPart(prompt)
	local parent = state[prompt].Parent
	while parent and not state[parent].partId do
		parent = state[parent].Parent
	end
	return parent
end
local function updatePrompts(player)
	local root = charState and charState.alive and charState.root
	local nowShown = {}
	local lines = {}
	if root then
		local rp = root.Position
		for _, part in partById do
			local pst = state[part]
			if not pst.destroyed and not pst.charRole then
				for _, c in pst.children do
					local cst = state[c]
					if cst.cls.name == "ProximityPrompt" and cst.props.Enabled and inWorkspace(part) then
						local d = (part.Position - rp).Magnitude
						if d <= cst.props.MaxActivationDistance then
							nowShown[c] = true
							table.insert(lines, table.concat({ guiId(c), clean(cst.props.ActionText), clean(cst.props.ObjectText), num(cst.props.HoldDuration) }, "\t"))
						end
					end
				end
			end
		end
	end
	for p in shownPrompts do
		if not nowShown[p] then
			fireIf(state[p], "PromptHidden")
			fireIf(state[promptService], "PromptHidden", p)
		end
	end
	for p in nowShown do
		if not shownPrompts[p] then
			fireIf(state[p], "PromptShown")
			fireIf(state[promptService], "PromptShown", p, player)
		end
	end
	shownPrompts = nowShown
	local text = table.concat(lines, "\n")
	if text ~= lastPromptText then
		lastPromptText = text
		GUI("prompts", text)
	end
end

local function handleEvents()
	for _, ev in EVENTS() do
		local word, rest = string.match(ev, "^(%a+) ?(.*)$")
		if hooks.event[word] then
			hooks.event[word](rest)
			continue
		end
		local kind, idText = string.match(ev, "^(%a+) (%-?%d+)")
		local id = tonumber(idText)
		if kind == "click" then
			local part = partById[id]
			-- the ClickDetector can be in the part or in a model above it
			local cur = part
			while cur do
				local cd = cur:FindFirstChildOfClass("ClickDetector")
				if cd then
					fireIf(state[cd], "MouseClick", localPlayer)
					break
				end
				cur = state[cur].Parent
				if cur == workspaceProxy then
					break
				end
			end
		elseif kind == "prompt" then
			local p = guiById[id]
			if p and state[p].cls.name == "ProximityPrompt" then
				fireIf(state[p], "Triggered", localPlayer)
				fireIf(state[p], "TriggerEnded", localPlayer)
				fireIf(state[promptService], "PromptTriggered", p, localPlayer)
			end
		end
	end
end

local function cloneInto(from, to)
	for _, c in state[from].children do
		local copy = c:Clone()
		setParent(copy, to)
	end
end

local function runLocalScriptsIn(root)
	for _, d in root:GetDescendants() do
		local cn = state[d].cls.name
		if cn == "LocalScript" or cn == "Script" then
			startScript(d)
		end
	end
end

onPlayerJoined = function(player)
	local pg = newInstance("PlayerGui")
	state[pg].Name = "PlayerGui"
	setParent(pg, player)
	local ps = newInstance("PlayerScripts")
	state[ps].Name = "PlayerScripts"
	setParent(ps, player)
	local bp = newInstance("Backpack")
	state[bp].Name = "Backpack"
	setParent(bp, player)
	local sg = newInstance("StarterGear")
	state[sg].Name = "StarterGear"
	setParent(sg, player)
	if hooks.joined then
		hooks.joined(player)
	end
	local sps = services.StarterPlayer:FindFirstChild("StarterPlayerScripts")
	if sps then
		cloneInto(sps, ps)
		task.defer(runLocalScriptsIn, ps) -- the server hears about the player first
	end
end

local firstSpawn = true
onCharacterAdded = function(player, model, humanoid)
	local sp = services.StarterPlayer
	state[humanoid].props.WalkSpeed = sp.CharacterWalkSpeed
	state[humanoid].props.JumpPower = sp.CharacterJumpPower
	pushStats(humanoid)
	local scs = sp:FindFirstChild("StarterCharacterScripts")
	if scs then
		cloneInto(scs, model)
		runLocalScriptsIn(model)
	end
	-- GUIs: ones with ResetOnSpawn are replaced on every spawn, others only added once
	local pg = player:FindFirstChildOfClass("PlayerGui")
	if pg then
		for _, g in pg:GetChildren() do
			if not firstSpawn and isA(state[g].cls, "LayerCollector") and g.ResetOnSpawn then
				g:Destroy()
			end
		end
		for _, g in services.StarterGui:GetChildren() do
			local resets = state[g].cls.name ~= "ScreenGui" or state[g].props.ResetOnSpawn
			if firstSpawn or resets then
				local copy = g:Clone()
				setParent(copy, pg)
				runLocalScriptsIn(copy)
			end
		end
	end
	if firstSpawn then
		runHooks(hooks.firstSpawn, player)
	end
	firstSpawn = false
end

------------------------------------------------------------------------------------------
-- Main loop
------------------------------------------------------------------------------------------
function __codr_run(main)
	if IS3D then
		CHAR("busy")
	end
	local co = coroutine.create(main)
	local ok, err = coroutine.resume(co)
	local mainOk = true
	if not ok then
		report(co, err)
		mainOk = false
	end
	if HASSCRIPTS then
		-- server scripts in Workspace and ServerScriptService start in tree order
		for _, root in { workspaceProxy, services.ServerScriptService } do
			for _, d in root:GetDescendants() do
				if state[d].cls.name == "Script" then
					startScript(d)
				end
			end
		end
	end
	if IS_PLAY then
		-- like Roblox: scripts start first, then the player joins and gets a character
		task.defer(function()
			setParent(localPlayer, players)
			if onPlayerJoined then
				onPlayerJoined(localPlayer)
			end
			fireIf(state[players], "PlayerAdded", localPlayer)
			if players.CharacterAutoLoads then
				loadCharacter(localPlayer)
			end
		end)
	end
	local last = CLOCK()
	local lastFrame = last
	local lastUi = 0
	while true do
		-- play mode keeps going until you press Stop
		local listening = IS_PLAY or (IS3D and (HASSCRIPTS or hooks.walking())) or heartbeatConns > 0 or (IS3D and touchListeners > 0)
		if #sleeping == 0 and not listening then
			break
		end
		local now = CLOCK()
		-- wake sleeping threads (in the order they were scheduled)
		local due = {}
		for i = #sleeping, 1, -1 do
			if sleeping[i].wake <= now then
				table.insert(due, table.remove(sleeping, i))
			end
		end
		table.sort(due, function(a, b)
			if a.wake == b.wake then
				return a.seq < b.seq
			end
			return a.wake < b.wake
		end)
		for _, entry in due do
			resume(entry.co, table.unpack(entry.args, 1, entry.args.n))
		end
		if IS3D then
			handleEvents()
			if hooks.closed() then
				break
			end
		end
		if IS_PLAY and now - lastUi > 0.1 then
			lastUi = now
			updateLeaderstats(localPlayer)
			updatePrompts(localPlayer)
		end
		if IS_PLAY and charState then
			local info = CHAR("poll") -- fell, moveX, moveZ, on ground, floor part, climbing, vy, swimming, jumped, seat, jump held
			charState.info = info
			state[charState.humanoid].moveDir = v3(info[2] or 0, 0, info[3] or 0)
			if info[1] == 1 and charState.alive then
				charState.humanoid.Health = 0
			end
		end
		if IS3D then
			local pairsList = POLL()
			for i = 1, #pairsList, 3 do
				local a, b = partById[pairsList[i]], partById[pairsList[i + 1]]
				if a and b then
					local ev = pairsList[i + 2] == 1 and "Touched" or "TouchEnded"
					if ev == "Touched" and hooks.touched then
						hooks.touched(a, b)
						hooks.touched(b, a)
					end
					fireIf(state[a], ev, b)
					fireIf(state[b], ev, a)
				end
			end
			runHooks(hooks.frame, now, now - lastFrame)
			lastFrame = now
		end
		if heartbeatConns > 0 then
			local dt = now - last
			last = now
			heartbeatSignal.Stepped:_fire(now, dt)
			heartbeatSignal.PreSimulation:_fire(dt)
			heartbeatSignal.Heartbeat:_fire(dt)
			heartbeatSignal.PostSimulation:_fire(dt)
			heartbeatSignal.RenderStepped:_fire(dt)
		end
		-- sleep until the next thing is due (at most one frame when listening to events)
		local nextWake = math.huge
		for _, entry in sleeping do
			nextWake = math.min(nextWake, entry.wake)
		end
		local pause = nextWake - CLOCK()
		if IS3D or heartbeatConns > 0 then
			pause = math.min(pause, 1 / 60)
		end
		if IS3D then
			runHooks(hooks.idle)
			CHAR("idle")
		end
		if pause > 0 and pause < math.huge then
			SLEEP(pause)
		else
			SLEEP(0)
		end
		if IS3D then
			CHAR("busy")
		end
	end
	return mainOk
end
