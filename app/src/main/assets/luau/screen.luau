
------------------------------------------------------------------------------------------
-- screen.luau: works out where every GuiObject goes, the way Roblox does, and hands the app
-- a flat list to draw. Also touch input, chat, notifications, purchases and other services.
------------------------------------------------------------------------------------------
;(function()
	local function join(...)
		return table.concat({ ... }, "\t")
	end
	local function flag(v)
		return v and 1 or 0
	end
	local function rgb(c)
		return num(c[1]) .. "," .. num(c[2]) .. "," .. num(c[3])
	end
	local size = Vector2.new(400, 800)
	local dirty = true

	-- Defaults the published data leaves out -------------------------------------------------
	local function default(class, values)
		for k, v in values do
			local p = classes[class].props[k]
			if p then
				p.default = function()
					return v
				end
			end
		end
	end
	for _, name in { "TextLabel", "TextButton", "TextBox" } do
		default(name, { TextXAlignment = Enum.TextXAlignment.Center, TextYAlignment = Enum.TextYAlignment.Center, TextTransparency = 0, TextStrokeTransparency = 1, TextStrokeColor3 = c3(0, 0, 0), RichText = false, LineHeight = 1, MaxVisibleGraphemes = -1 })
	end
	default("TextBox", { Text = "TextBox", PlaceholderText = "", ClearTextOnFocus = true, MultiLine = false, TextEditable = true, PlaceholderColor3 = c3(0.7, 0.7, 0.7) })
	for _, name in { "ImageLabel", "ImageButton" } do
		default(name, { ImageColor3 = c3(1, 1, 1), ImageTransparency = 0, ScaleType = Enum.ScaleType.Stretch })
	end
	default("ScrollingFrame", { CanvasSize = UDim2.new(0, 0, 2, 0), CanvasPosition = Vector2.new(0, 0), ScrollingEnabled = true, ScrollBarThickness = 12, ScrollBarImageColor3 = c3(0, 0, 0), AutomaticCanvasSize = Enum.AutomaticSize.None, ScrollingDirection = Enum.ScrollingDirection.XY })
	default("UICorner", { CornerRadius = UDim.new(0, 8) })
	default("UIStroke", { Thickness = 1, Color = c3(0, 0, 0), Transparency = 0, Enabled = true, ApplyStrokeMode = Enum.ApplyStrokeMode.Contextual })
	default("UIGradient", { Color = ColorSequence.new(c3(1, 1, 1)), Transparency = NumberSequence.new(0), Rotation = 0, Enabled = true })
	default("UIScale", { Scale = 1 })
	default("UIAspectRatioConstraint", { AspectRatio = 1, AspectType = Enum.AspectType.FitWithinMaxSize, DominantAxis = Enum.DominantAxis.Width })
	default("UISizeConstraint", { MinSize = Vector2.new(0, 0), MaxSize = Vector2.new(math.huge, math.huge) })
	default("UITextSizeConstraint", { MinTextSize = 1, MaxTextSize = 100 })
	default("UIGridLayout", { CellSize = UDim2.fromOffset(100, 100), CellPadding = UDim2.fromOffset(5, 5), FillDirectionMaxCells = 0, StartCorner = Enum.StartCorner.TopLeft })
	default("BillboardGui", { Size = UDim2.new(0, 0, 0, 0), StudsOffset = v3(0, 0, 0), StudsOffsetWorldSpace = v3(0, 0, 0), ExtentsOffset = v3(0, 0, 0), MaxDistance = math.huge, AlwaysOnTop = false, Enabled = true })
	default("SurfaceGui", { CanvasSize = Vector2.new(800, 600), PixelsPerStud = 50, SizingMode = Enum.SurfaceGuiSizingMode.FixedSize, Enabled = true, AlwaysOnTop = false })
	default("GuiObject", { SizeConstraint = Enum.SizeConstraint.RelativeXY, AutomaticSize = Enum.AutomaticSize.None, Rotation = 0, ClipsDescendants = false })
	for _, name in { "UIListLayout", "UIGridLayout" } do
		default(name, { HorizontalAlignment = Enum.HorizontalAlignment.Left, VerticalAlignment = Enum.VerticalAlignment.Top, SortOrder = Enum.SortOrder.Name })
	end
	for _, name in { "PaddingTop", "PaddingBottom", "PaddingLeft", "PaddingRight" } do
		default("UIPadding", { [name] = UDim.new(0, 0) })
	end
	for _, name in { "MouseButton1Click", "MouseButton1Down", "MouseButton1Up", "Activated", "MouseButton2Click" } do
		classes.GuiButton.events[name] = true
	end

	-- Text ----------------------------------------------------------------------------------
	local NARROW, WIDE = "[ijltfr%.,:;'!|%(%)%[%] ]", "[mwMW@%%%u]"
	local function textWidth(s, px)
		local w = 0
		for _, code in utf8.codes(s) do
			local ch = utf8.char(code)
			w += string.find(ch, NARROW) and 0.27 or string.find(ch, WIDE) and 0.66 or 0.5
		end
		return w * px
	end
	local function plain(s)
		return (string.gsub(s, "<[^>]*>", ""))
	end
	local function textBounds(s, px, wrap, width)
		local widest, lines = 0, 0
		for line in string.gmatch(s .. "\n", "(.-)\n") do
			local w = textWidth(line, px)
			if wrap and width > 0 and w > width then
				local x = 0
				lines += 1
				for word in string.gmatch(line, "%S+%s*") do
					local ww = textWidth(word, px)
					if x > 0 and x + ww > width then
						lines += 1
						x = 0
					end
					x += ww
					widest = math.max(widest, math.min(x, width))
				end
			else
				lines += 1
				widest = math.max(widest, w)
			end
		end
		return Vector2.new(math.ceil(widest), math.ceil(lines * px * 1.17))
	end

	-- Layout --------------------------------------------------------------------------------
	local lines
	local function childOf(st, name)
		for _, c in st.children do
			if state[c].cls.name == name then
				return c
			end
		end
	end
	local function pads(st, w, h)
		local p = childOf(st, "UIPadding")
		if not p then
			return 0, 0, 0, 0
		end
		local l, r, t, b = p.PaddingLeft, p.PaddingRight, p.PaddingTop, p.PaddingBottom
		return l.Scale * w + l.Offset, r.Scale * w + r.Offset, t.Scale * h + t.Offset, b.Scale * h + b.Offset
	end
	local function guiChildren(st)
		local out = {}
		for i, c in st.children do
			if isA(state[c].cls, "GuiObject") then
				table.insert(out, c)
				state[c].order = i
			end
		end
		return out
	end
	local extent
	-- how big an object wants to be inside a parent of pw x ph
	local function measure(inst, pw, ph)
		local st = state[inst]
		local s = inst.Size
		local rx, ry = pw, ph
		local how = inst.SizeConstraint.Name
		if how == "RelativeXX" then
			ry = pw
		elseif how == "RelativeYY" then
			rx = ph
		end
		local w, h = s[1] * rx + s[2], s[3] * ry + s[4]
		local auto = inst.AutomaticSize.Name
		if auto ~= "None" then
			local l, r, t, b = pads(st, w, h)
			local aw, ah = 0, 0
			if st.props.Text ~= nil or lookupProp(st.cls, "Text") then
				local bounds = textBounds(plain(inst.Text), inst.TextSize, inst.TextWrapped and auto == "Y", w - l - r)
				aw, ah = bounds.X, bounds.Y
			end
			local ew, eh = extent(st, w - l - r, h - t - b)
			aw, ah = math.max(aw, ew) + l + r, math.max(ah, eh) + t + b
			if string.find(auto, "X") then
				w = math.max(w, aw)
			end
			if string.find(auto, "Y") then
				h = math.max(h, ah)
			end
		end
		local scale = childOf(st, "UIScale")
		if scale then
			w, h = w * scale.Scale, h * scale.Scale
		end
		local aspect = childOf(st, "UIAspectRatioConstraint")
		if aspect and w > 0 and h > 0 then
			local ratio = math.max(aspect.AspectRatio, 0.01)
			if aspect.AspectType == Enum.AspectType.ScaleWithParentSize then
				if aspect.DominantAxis == Enum.DominantAxis.Width then
					w = math.min(pw, ph * ratio)
					h = w / ratio
				else
					h = math.min(ph, pw / ratio)
					w = h * ratio
				end
			elseif w / h > ratio then
				w = h * ratio
			else
				h = w / ratio
			end
		end
		local limit = childOf(st, "UISizeConstraint")
		if limit then
			w = math.clamp(w, limit.MinSize.X, math.max(limit.MinSize.X, limit.MaxSize.X))
			h = math.clamp(h, limit.MinSize.Y, math.max(limit.MinSize.Y, limit.MaxSize.Y))
		end
		return w, h
	end
	local function align(name, room, used)
		if name == "Center" then
			return (room - used) / 2
		elseif name == "Right" or name == "Bottom" then
			return room - used
		end
		return 0
	end
	-- places children relative to the content area: { inst, x, y, w, h }, and how much room they take
	local function arrange(st, w, h)
		local kids = guiChildren(st)
		local list, grid = childOf(st, "UIListLayout"), childOf(st, "UIGridLayout")
		local out, usedW, usedH = {}, 0, 0
		local layout = list or grid
		if not layout then
			for _, k in kids do
				local kw, kh = measure(k, w, h)
				local p, a = k.Position, k.AnchorPoint
				local x, y = p[1] * w + p[2] - a[1] * kw, p[3] * h + p[4] - a[2] * kh
				table.insert(out, { k, x, y, kw, kh })
				if k.Visible then
					usedW, usedH = math.max(usedW, x + kw), math.max(usedH, y + kh)
				end
			end
			return out, usedW, usedH
		end
		local seen = {}
		for _, k in kids do
			if k.Visible then
				table.insert(seen, k)
			else
				table.insert(out, { k, 0, 0, measure(k, w, h) })
			end
		end
		local byName = layout.SortOrder == Enum.SortOrder.Name
		table.sort(seen, function(a, b)
			local x, y
			if byName then
				x, y = state[a].Name, state[b].Name
			else
				x, y = a.LayoutOrder, b.LayoutOrder
			end
			if x == y then
				return state[a].order < state[b].order
			end
			return x < y
		end)
		local ha, va = layout.HorizontalAlignment.Name, layout.VerticalAlignment.Name
		local across = layout.FillDirection == Enum.FillDirection.Horizontal
		if list then
			local pad = list.Padding
			local gap = pad.Scale * (across and w or h) + pad.Offset
			local wraps = list.Wraps == true
			local rows, row, total = {}, { items = {}, long = 0, thick = 0 }, 0
			table.insert(rows, row)
			for _, k in seen do
				local kw, kh = measure(k, w, h)
				local long, thick = across and kw or kh, across and kh or kw
				if wraps and #row.items > 0 and row.long + gap + long > (across and w or h) + 0.01 then
					total += row.thick + gap
					row = { items = {}, long = 0, thick = 0 }
					table.insert(rows, row)
				end
				row.long += (#row.items > 0 and gap or 0) + long
				row.thick = math.max(row.thick, thick)
				table.insert(row.items, { k, kw, kh })
			end
			total += row.thick
			local depth = align(across and va or ha, across and h or w, total)
			for _, r in rows do
				local at = align(across and ha or va, across and w or h, r.long)
				for _, it in r.items do
					local slack = r.thick - (across and it[3] or it[2])
					local off = depth + align(across and va or ha, slack, 0)
					table.insert(out, across and { it[1], at, off, it[2], it[3] } or { it[1], off, at, it[2], it[3] })
					at += (across and it[2] or it[3]) + gap
				end
				depth += r.thick + gap
				usedW, usedH = math.max(usedW, across and r.long or total), math.max(usedH, across and total or r.long)
			end
		else
			local cs, cpad = grid.CellSize, grid.CellPadding
			local cw, ch = cs[1] * w + cs[2], cs[3] * h + cs[4]
			local px, py = cpad[1] * w + cpad[2], cpad[3] * h + cpad[4]
			local room = across and w or h
			local each, pad = across and cw or ch, across and px or py
			local per = math.max(1, math.floor((room + pad + 0.01) / math.max(each + pad, 1)))
			if grid.FillDirectionMaxCells > 0 then
				per = math.min(per, grid.FillDirectionMaxCells)
			end
			local n = #seen
			local rows = math.ceil(n / per)
			local cols, down = across and math.min(per, n) or rows, across and rows or math.min(per, n)
			usedW, usedH = math.max(0, cols * (cw + px) - px), math.max(0, down * (ch + py) - py)
			local ox, oy = align(ha, w, usedW), align(va, h, usedH)
			local corner = grid.StartCorner.Name
			for i, k in seen do
				local a, b = (i - 1) % per, (i - 1) // per
				local cx, cy = across and a or b, across and b or a
				if string.find(corner, "Right") then
					cx = cols - 1 - cx
				end
				if string.find(corner, "Bottom") then
					cy = down - 1 - cy
				end
				table.insert(out, { k, ox + cx * (cw + px), oy + cy * (ch + py), cw, ch })
			end
		end
		state[layout].content = Vector2.new(usedW, usedH)
		return out, usedW, usedH
	end
	extent = function(st, w, h)
		local _, uw, uh = arrange(st, math.max(w, 0), math.max(h, 0))
		return uw, uh
	end

	local function intersect(a, x, y, w, h)
		local x1, y1 = math.max(a[1], x), math.max(a[2], y)
		return { x1, y1, math.max(0, math.min(a[1] + a[3], x + w) - x1), math.max(0, math.min(a[2] + a[4], y + h) - y1) }
	end
	local function keep(inst, st, x, y, w, h)
		local old = st.abs
		st.abs = { x, y, w, h }
		if st.propSignals and old then
			if old[1] ~= x or old[2] ~= y then
				propChanged(inst, st, "AbsolutePosition")
			end
			if old[3] ~= w or old[4] ~= h then
				propChanged(inst, st, "AbsoluteSize")
			end
		end
	end
	local function font(inst)
		local f = inst.Font.Name
		local family, weight, italic = f, 400, 0
		local face = state[inst].props.FontFace
		if face then
			family = string.match(face.Family or "", "([^/]+)%.json$") or f
			weight = face.Weight and face.Weight.Value or 400
			italic = flag(face.Style and face.Style.Name == "Italic")
		else
			if string.find(f, "Bold") then
				weight = 700
			elseif string.find(f, "Semibold") or string.find(f, "SemiBold") or string.find(f, "Medium") then
				weight = 600
			elseif string.find(f, "Black") or f == "FredokaOne" or f == "LuckiestGuy" then
				weight = 900
			elseif string.find(f, "Light") then
				weight = 300
			end
			italic = flag(string.find(f, "Italic"))
		end
		return family .. "," .. weight .. "," .. italic
	end
	local place
	local function placeChildren(inst, st, x, y, w, h, clip, turn, drawn)
		local kids = arrange(st, w, h)
		table.sort(kids, function(a, b)
			local za, zb = a[1].ZIndex, b[1].ZIndex
			if za == zb then
				return (state[a[1]].order or 0) < (state[b[1]].order or 0)
			end
			return za < zb
		end)
		for _, k in kids do
			place(k[1], x + k[2], y + k[3], k[4], k[5], clip, turn, drawn)
		end
	end
	place = function(inst, x, y, w, h, clip, turn, drawn)
		local st = state[inst]
		keep(inst, st, x, y, w, h)
		drawn = drawn and inst.Visible
		turn += inst.Rotation
		local name = st.cls.name
		local hasText = lookupProp(st.cls, "Text") ~= nil
		local hasImage = lookupProp(st.cls, "Image") ~= nil
		local isButton = isA(st.cls, "GuiButton")
		if drawn then
			local corner = childOf(st, "UICorner")
			local radius = 0
			if corner then
				local r = corner.CornerRadius
				radius = math.min(r.Scale * math.min(w, h) + r.Offset, math.min(w, h) / 2)
			end
			local stroke, textStroke = "", ""
			for _, c in st.children do
				if state[c].cls.name == "UIStroke" and c.Enabled then
					local text = num(c.Thickness) .. "," .. rgb(c.Color) .. "," .. num(c.Transparency)
					if hasText and c.ApplyStrokeMode == Enum.ApplyStrokeMode.Contextual then
						textStroke = text
					else
						stroke = text
					end
				end
			end
			if textStroke == "" and hasText and inst.TextStrokeTransparency < 1 then
				textStroke = "1," .. rgb(inst.TextStrokeColor3) .. "," .. num(inst.TextStrokeTransparency)
			end
			local gradient = ""
			local g = childOf(st, "UIGradient")
			if g and g.Enabled then
				local stops = {}
				for _, k in g.Color.Keypoints do
					table.insert(stops, num(k.Time) .. ":" .. num(k.Value[1]) .. ":" .. num(k.Value[2]) .. ":" .. num(k.Value[3]))
				end
				local fades = {}
				for _, k in g.Transparency.Keypoints do
					table.insert(fades, num(k.Time) .. ":" .. num(k.Value))
				end
				gradient = num(g.Rotation) .. "|" .. table.concat(stops, ";") .. "|" .. table.concat(fades, ";")
			end
			local text, textStyle = "", ""
			if hasText then
				local shown = inst.Text
				local color, fade = inst.TextColor3, inst.TextTransparency
				if name == "TextBox" and shown == "" then
					shown, color = inst.PlaceholderText, inst.PlaceholderColor3
				end
				if inst.MaxVisibleGraphemes >= 0 then
					local rich = inst.RichText and plain(shown) or shown
					shown = string.sub(rich, 1, (utf8.offset(rich, inst.MaxVisibleGraphemes + 1) or #rich + 1) - 1)
				end
				text = string.gsub(string.gsub(shown, "\\", "\\\\"), "[\n\t\r]", { ["\n"] = "\\n", ["\t"] = "    ", ["\r"] = "" })
				local l, r, t, b = pads(st, w, h)
				local limit = childOf(st, "UITextSizeConstraint")
				textStyle = table.concat({ rgb(color), num(fade), num(inst.TextSize), flag(inst.TextScaled), flag(inst.TextWrapped), flag(inst.RichText), inst.TextXAlignment.Value, inst.TextYAlignment.Value, font(inst), num(inst.LineHeight), num(l), num(r), num(t), num(b), num(limit and limit.MaxTextSize or 100) }, ",")
			end
			local image = ""
			if hasImage and inst.Image ~= "" then
				image = table.concat({ clean(inst.Image), rgb(inst.ImageColor3), num(inst.ImageTransparency), inst.ScaleType.Name }, "|")
			end
			local kind = isButton and "button" or name == "TextBox" and "box" or name == "ScrollingFrame" and "scroll" or inst.Active and "active" or "plain"
			local bar = ""
			if name == "ScrollingFrame" and st.canvas then
				local at = inst.CanvasPosition
				bar = table.concat({ num(st.canvas[1]), num(st.canvas[2]), num(at.X), num(at.Y), num(inst.ScrollBarThickness), rgb(inst.ScrollBarImageColor3), flag(inst.ScrollingEnabled) }, ",")
			end
			if isButton and lookupProp(st.cls, "AutoButtonColor") and inst.AutoButtonColor ~= false then
				kind = "button+"
			end
			table.insert(lines, join(
				guiId(inst), kind, num(x) .. "," .. num(y) .. "," .. num(w) .. "," .. num(h), table.concat({ num(clip[1]), num(clip[2]), num(clip[3]), num(clip[4]) }, ","),
				num(turn), rgb(inst.BackgroundColor3), num(inst.BackgroundTransparency), num(radius), inst.BorderSizePixel > 0 and not corner and num(inst.BorderSizePixel) .. "," .. rgb(inst.BorderColor3) or "", stroke, gradient, text, textStyle, textStroke, image, bar
			))
		end
		if hasText then
			st.bounds = textBounds(plain(inst.Text), inst.TextSize, inst.TextWrapped, w)
		end
		local l, r, t, b = pads(st, w, h)
		local cx, cy, cw, ch = x + l, y + t, w - l - r, h - t - b
		if inst.ClipsDescendants or name == "ScrollingFrame" or name == "CanvasGroup" then
			clip = intersect(clip, x, y, w, h)
		end
		if name == "ScrollingFrame" then
			local c = inst.CanvasSize
			local canvasW, canvasH = math.max(c[1] * w + c[2], 0), math.max(c[3] * h + c[4], 0)
			local auto = inst.AutomaticCanvasSize.Name
			if auto ~= "None" then
				local ew, eh = extent(st, cw, ch)
				if string.find(auto, "X") then
					canvasW = math.max(canvasW, ew + l + r)
				end
				if string.find(auto, "Y") then
					canvasH = math.max(canvasH, eh + t + b)
				end
			end
			canvasW, canvasH = math.max(canvasW, w), math.max(canvasH, h)
			st.canvas = { canvasW, canvasH }
			local at = inst.CanvasPosition
			local sx, sy = math.clamp(at.X, 0, canvasW - w), math.clamp(at.Y, 0, canvasH - h)
			if sx ~= at.X or sy ~= at.Y then
				st.props.CanvasPosition = Vector2.new(sx, sy)
			end
			cx, cy, cw, ch = cx - sx, cy - sy, canvasW - l - r, canvasH - t - b
		end
		placeChildren(inst, st, cx, cy, cw, ch, clip, turn, drawn)
	end

	-- every gui on screen, then the ones stuck to parts
	local inWorld = {} -- BillboardGui and SurfaceGui anywhere they show
	local function layoutAll()
		dirty = false
		lines = {}
		local pg = localPlayer and localPlayer:FindFirstChildOfClass("PlayerGui")
		if pg then
			local screens = {}
			for i, g in state[pg].children do
				if state[g].cls.name == "ScreenGui" then
					state[g].order = i
					table.insert(screens, g)
				end
			end
			table.sort(screens, function(a, b)
				if a.DisplayOrder == b.DisplayOrder then
					return state[a].order < state[b].order
				end
				return a.DisplayOrder < b.DisplayOrder
			end)
			for _, g in screens do
				keep(g, state[g], 0, 0, size.X, size.Y)
				if g.Enabled then
					table.insert(lines, "=screen")
				end
				placeChildren(g, state[g], 0, 0, size.X, size.Y, { 0, 0, size.X, size.Y }, 0, g.Enabled)
			end
		end
		for g in inWorld do
			local st = state[g]
			local anchor = g.Adornee or st.Parent
			local offset = v3(0, 0, 0)
			if anchor and isA(state[anchor].cls, "Attachment") then
				offset = anchor.Position
				anchor = state[anchor].Parent
			elseif anchor and isA(state[anchor].cls, "Model") then
				anchor = anchor.PrimaryPart or anchor:FindFirstChildWhichIsA("BasePart", true)
			end
			local visible = not st.destroyed and (inWorkspace(g) or (localPlayer and g:IsDescendantOf(localPlayer))) and g.Enabled and anchor and state[anchor].partId and inWorkspace(anchor)
			if visible then
				local w, h
				if st.cls.name == "BillboardGui" then
					-- sizes in studs are laid out at 50 pixels a stud; the app shrinks them with distance
					local s = g.Size
					local inStuds = s[1] ~= 0 or s[3] ~= 0
					w, h = s[1] * 50 + s[2], s[3] * 50 + s[4]
					local o, ow, e = g.StudsOffset, g.StudsOffsetWorldSpace, g.ExtentsOffset
					local half = anchor.Size / 2
					table.insert(lines, join("=billboard", guiId(g), state[anchor].partId, num(offset[1]) .. "," .. num(offset[2]) .. "," .. num(offset[3]), num(o[1]) .. "," .. num(o[2]) .. "," .. num(o[3]), num(ow[1] + e[1] * half[1]) .. "," .. num(ow[2] + e[2] * half[2]) .. "," .. num(ow[3] + e[3] * half[3]), num(w), num(h), flag(inStuds), flag(g.AlwaysOnTop), g.MaxDistance > 1e6 and 0 or num(g.MaxDistance)))
				else
					local ps, face = anchor.Size, g.Face.Name
					local fw, fh = ps[1], ps[2]
					if face == "Left" or face == "Right" then
						fw = ps[3]
					elseif face == "Top" or face == "Bottom" then
						fh = ps[3]
					end
					if g.SizingMode == Enum.SurfaceGuiSizingMode.PixelsPerStud then
						w, h = fw * g.PixelsPerStud, fh * g.PixelsPerStud
					else
						w, h = g.CanvasSize.X, g.CanvasSize.Y
					end
					table.insert(lines, join("=surface", guiId(g), state[anchor].partId, g.Face.Value, num(w), num(h)))
				end
				keep(g, st, 0, 0, w, h)
				placeChildren(g, st, 0, 0, w, h, { 0, 0, w, h }, 0, true)
			elseif st.destroyed then
				inWorld[g] = nil
			end
		end
		return table.concat(lines, "\n")
	end
	local function measured(st)
		if dirty then
			hooks.guiText = layoutAll()
		end
		return st.abs or { 0, 0, 0, 0 }
	end
	hooks.resized = function()
		size = hooks.viewSize
		dirty = true
	end
	for _, name in { "GuiObject", "LayerCollector" } do
		local props = classes[name].props
		props.AbsoluteSize = { readonly = true, get = function(inst, st)
			local a = measured(st)
			return Vector2.new(a[3], a[4])
		end }
		props.AbsolutePosition = { readonly = true, get = function(inst, st)
			local a = measured(st)
			return Vector2.new(a[1], a[2])
		end }
	end
	classes.ScrollingFrame.props.AbsoluteCanvasSize = { readonly = true, get = function(inst, st)
		measured(st)
		return Vector2.new(st.canvas and st.canvas[1] or 0, st.canvas and st.canvas[2] or 0)
	end }
	classes.ScrollingFrame.props.AbsoluteWindowSize = classes.GuiObject.props.AbsoluteSize
	for _, name in { "UIListLayout", "UIGridLayout" } do
		classes[name].props.AbsoluteContentSize = { readonly = true, get = function(inst, st)
			measured(st)
			return st.content or Vector2.new(0, 0)
		end }
	end
	for _, name in { "TextLabel", "TextButton", "TextBox" } do
		classes[name].props.TextBounds = { readonly = true, get = function(inst, st)
			measured(st)
			return st.bounds or Vector2.new(0, 0)
		end }
		classes[name].props.TextFits = { readonly = true, get = function(inst, st)
			local a = measured(st)
			return not st.bounds or (st.bounds.X <= a[3] and st.bounds.Y <= a[4])
		end }
	end
	classes.GuiObject.props.AbsoluteRotation = { readonly = true, get = function(inst)
		return inst.Rotation
	end }

	local function matters(cls)
		return isA(cls, "GuiBase2d") or isA(cls, "UIBase")
	end
	table.insert(hooks.tree, function(inst)
		local st = state[inst]
		if st.cls.name == "BillboardGui" or st.cls.name == "SurfaceGui" then
			inWorld[inst] = true
		end
		if matters(st.cls) or (st.partId and next(inWorld)) then
			dirty = true
		end
	end)
	table.insert(hooks.prop, function(inst, st, k)
		if matters(st.cls) or (k == "Size" and next(inWorld)) then
			dirty = true
		end
	end)
	local lastGui, lastGuiAt = nil, 0
	table.insert(hooks.frame, function(now)
		if now - lastGuiAt < 1 / 30 then
			return
		end
		lastGuiAt = now
		if dirty then
			hooks.guiText = layoutAll()
		end
		if hooks.guiText ~= lastGui then
			lastGui = hooks.guiText
			GUI("gui", lastGui)
		end
	end)

	-- the old quick helpers on GuiObject
	local function tween(goal)
		return function(self, a, b, c, d, e, f, g)
			local goals, dir, style, time, override, done
			if goal == "both" then
				goals, dir, style, time, override, done = { Size = a, Position = b }, c, d, e, f, g
			else
				goals, dir, style, time, override, done = { [goal] = a }, b, c, d, e, f
			end
			local t = services.TweenService:Create(self, TweenInfo.new(time or 1, style or Enum.EasingStyle.Quad, dir or Enum.EasingDirection.Out), goals)
			if done then
				t.Completed:Connect(done)
			end
			t:Play()
			return true
		end
	end
	classes.GuiObject.methods.TweenSize = tween("Size")
	classes.GuiObject.methods.TweenPosition = tween("Position")
	classes.GuiObject.methods.TweenSizeAndPosition = tween("both")
	local page = classes.UIPageLayout.methods
	page.JumpTo = function(self, p)
		state[self].page = p
		for _, c in state[self.Parent].children do
			if isA(state[c].cls, "GuiObject") then
				c.Visible = c == p
				c.Position = UDim2.new(0, 0, 0, 0)
			end
		end
	end
	local function flip(by)
		return function(self)
			local pages = {}
			for _, c in state[self.Parent].children do
				if isA(state[c].cls, "GuiObject") then
					table.insert(pages, c)
				end
			end
			table.sort(pages, function(a, b)
				return a.LayoutOrder < b.LayoutOrder
			end)
			local at = table.find(pages, state[self].page or pages[1]) or 1
			page.JumpTo(self, pages[math.clamp(at + by, 1, #pages)])
		end
	end
	page.Next, page.Previous = flip(1), flip(-1)
	page.JumpToIndex = function(self, i)
		state[self].page = nil
		flip(i)(self)
	end

	-- Input ---------------------------------------------------------------------------------
	local uis = services.UserInputService
	local keysDown = {}
	local actions = {} -- name -> { fn, keys, button, title, priority }
	local function inputObject(kind, key, x, y, phase)
		local o, st = newInstance("InputObject")
		st.props.UserInputType = Enum.UserInputType[kind]
		st.props.KeyCode = key or Enum.KeyCode.Unknown
		st.props.Position = v3(x or 0, y or 0, 0)
		st.props.Delta = v3(0, 0, 0)
		st.props.UserInputState = Enum.UserInputState[phase]
		return o
	end
	local function runAction(name, phase, input)
		local a = actions[name]
		if not a then
			return false
		end
		local answer
		resume(coroutine.create(function()
			answer = a.fn(name, Enum.UserInputState[phase], input)
		end))
		return answer ~= Enum.ContextActionResult.Pass
	end
	local function pressKey(name, on)
		local key = enumFind("KeyCode", name)
		if not key then
			return
		end
		keysDown[key] = on or nil
		local phase = on and "Begin" or "End"
		local input = inputObject("Keyboard", key, 0, 0, phase)
		local used = false
		local list = {}
		for n, a in actions do
			if table.find(a.keys, key) then
				table.insert(list, n)
			end
		end
		table.sort(list, function(a, b)
			return actions[a].priority > actions[b].priority
		end)
		for _, n in list do
			if runAction(n, phase, input) then
				used = true
				break
			end
		end
		fireIf(state[uis], on and "InputBegan" or "InputEnded", input, used)
	end
	hooks.event.key = function(text)
		local name, on = string.match(text, "^(%S+) (%d)")
		pressKey(name, on == "1")
	end
	defineClass("UserInputService", "Instance", {
		methods = {
			IsKeyDown = function(self, key)
				if typeof(key) ~= "EnumItem" then
					key = enumFind("KeyCode", key)
				end
				return keysDown[key] == true
			end,
			GetKeysPressed = function()
				local out = {}
				for key in keysDown do
					table.insert(out, inputObject("Keyboard", key, 0, 0, "Begin"))
				end
				return out
			end,
			GetMouseLocation = function()
				return hooks.lastTouch or Vector2.new(0, 0)
			end,
			GetLastInputType = function()
				return Enum.UserInputType.Touch
			end,
			IsMouseButtonPressed = function()
				return hooks.touching == true
			end,
			GetFocusedTextBox = function()
				return hooks.focused
			end,
			GetStringForKeyCode = function(self, key)
				return #key.Name == 1 and key.Name or ""
			end,
		},
	})
	local mouse
	local function getMouse()
		if mouse then
			return mouse
		end
		mouse = newInstance("PlayerMouse")
		return mouse
	end
	local function mouseHit()
		local at = hooks.lastTouch or size / 2
		local r = hooks.cameraRay(nil, at.X, at.Y)
		local params = RaycastParams.new()
		params.FilterDescendantsInstances = { localPlayer and localPlayer.Character, mouse and state[mouse].props.TargetFilter }
		local hit = IS3D and workspaceProxy:Raycast(r.Origin, r.Direction * 1000, params)
		return hit, r
	end
	defineClass("Mouse", "Instance", {
		events = { Button1Down = true, Button1Up = true, Button2Down = true, Button2Up = true, Move = true, Idle = true, KeyDown = true },
		props = {
			X = { readonly = true, get = function()
				return (hooks.lastTouch or size / 2).X
			end },
			Y = { readonly = true, get = function()
				return (hooks.lastTouch or size / 2).Y
			end },
			ViewSizeX = { readonly = true, get = function()
				return size.X
			end },
			ViewSizeY = { readonly = true, get = function()
				return size.Y
			end },
			Hit = { readonly = true, get = function()
				local hit, r = mouseHit()
				local p = hit and hit.Position or r.Origin + r.Direction * 1000
				return CFrame.lookAt(p, p + r.Direction)
			end },
			Target = { readonly = true, get = function()
				local hit = mouseHit()
				return hit and hit.Instance or nil
			end },
			TargetSurface = { readonly = true, get = function()
				local hit = mouseHit()
				local best, most = Enum.NormalId.Top, -2
				if hit and state[hit.Instance].partId then
					local n = hit.Instance.CFrame:VectorToObjectSpace(hit.Normal)
					for _, id in Enum.NormalId:GetEnumItems() do
						local d = Vector3.fromNormalId(id):Dot(n)
						if d > most then
							best, most = id, d
						end
					end
				end
				return best
			end },
			UnitRay = { readonly = true, get = function()
				local _, r = mouseHit()
				return r
			end },
			Origin = { readonly = true, get = function()
				return workspaceProxy.CurrentCamera.CFrame
			end },
			TargetFilter = { kind = "Instance" },
		},
	})
	classes.Player.methods.GetMouse = getMouse

	local touches = {}
	hooks.event.touch = function(text)
		local id, phase, x, y, used, hitId = string.match(text, "^(%d+) (%a) (%S+) (%S+) (%d) ?(%-?%d*)")
		x, y, used = tonumber(x), tonumber(y), used == "1"
		if not x then
			return
		end
		local old = hooks.lastTouch
		hooks.lastTouch = Vector2.new(x, y)
		local gui = guiById[tonumber(hitId) or 0]
		local gst = gui and state[gui]
		local us = state[uis]
		if phase == "b" then
			local input = inputObject("Touch", nil, x, y, "Begin")
			touches[id] = { input = input, gui = gui }
			hooks.touching = true
			if gst then
				fireIf(gst, "InputBegan", input)
				fireIf(gst, "MouseEnter", x, y)
			end
			fireIf(us, "InputBegan", input, used)
			fireIf(us, "TouchStarted", input, used)
			if not used and mouse then
				fireIf(state[mouse], "Button1Down")
			end
			return
		end
		local t = touches[id]
		if not t then
			return
		end
		local input, ist = t.input, state[t.input]
		ist.props.Position = v3(x, y, 0)
		ist.props.Delta = old and v3(x - old.X, y - old.Y, 0) or v3(0, 0, 0)
		if phase == "c" then
			ist.props.UserInputState = Enum.UserInputState.Change
			propChanged(input, ist, "Position")
			fireIf(us, "InputChanged", input, used)
			fireIf(us, "TouchMoved", input, used)
			if t.gui then
				fireIf(state[t.gui], "InputChanged", input)
			end
			if mouse then
				fireIf(state[mouse], "Move")
			end
		else
			touches[id] = nil
			hooks.touching = next(touches) ~= nil
			ist.props.UserInputState = Enum.UserInputState.End
			propChanged(input, ist, "UserInputState")
			if t.gui then
				fireIf(state[t.gui], "InputEnded", input)
				fireIf(state[t.gui], "MouseLeave", x, y)
			end
			fireIf(us, "InputEnded", input, used)
			fireIf(us, "TouchEnded", input, used)
			if not used and mouse then
				fireIf(state[mouse], "Button1Up")
			end
		end
	end
	hooks.event.taps = function(text)
		local x, y, used = string.match(text, "^(%S+) (%S+) (%d)")
		fireIf(state[uis], "TouchTap", { Vector2.new(tonumber(x), tonumber(y)) }, used == "1")
	end
	-- a button on screen or on a sign: "g id down|up|click"
	hooks.event.g = function(text)
		local id, what = string.match(text, "^(%d+) (%a+)")
		local g = guiById[tonumber(id)]
		if not g or state[g].destroyed then
			return
		end
		local st = state[g]
		local a = st.abs or { 0, 0, 0, 0 }
		local x, y = a[1] + a[3] / 2, a[2] + a[4] / 2
		if what == "down" then
			fireIf(st, "MouseButton1Down", x, y)
		elseif what == "up" then
			fireIf(st, "MouseButton1Up", x, y)
		elseif what == "click" then
			fireIf(st, "MouseButton1Click")
			fireIf(st, "TouchTap", { Vector2.new(x, y) })
			fireIf(st, "Activated", inputObject("Touch", nil, x, y, "End"), 1)
		end
	end
	hooks.event.scroll = function(text)
		local id, dx, dy = string.match(text, "^(%d+) (%S+) (%S+)")
		local g = guiById[tonumber(id)]
		if g and state[g].canvas and g.ScrollingEnabled then
			local way = g.ScrollingDirection.Name
			local at, st = g.CanvasPosition, state[g]
			g.CanvasPosition = Vector2.new(
				math.clamp(at.X + (string.find(way, "X") and tonumber(dx) or 0), 0, st.canvas[1] - st.abs[3]),
				math.clamp(at.Y + (string.find(way, "Y") and tonumber(dy) or 0), 0, st.canvas[2] - st.abs[4])
			)
		end
	end
	hooks.event.focus = function(id)
		local g = guiById[tonumber(id)]
		if g then
			hooks.focused = g
			if g.ClearTextOnFocus then
				g.Text = ""
			end
			fireIf(state[g], "Focused")
			fireIf(state[uis], "TextBoxFocused", g)
		end
	end
	hooks.event.text = function(rest)
		local id, text = string.match(rest, "^(%d+) (.*)$")
		local g = guiById[tonumber(id)]
		if g then
			g.Text = (string.gsub(string.gsub(text, "\\n", "\n"), "\\\\", "\\"))
		end
	end
	hooks.event.blur = function(rest)
		local id, enter = string.match(rest, "^(%d+) (%d)")
		local g = guiById[tonumber(id)]
		if g then
			hooks.focused = nil
			fireIf(state[g], "FocusLost", enter == "1", nil)
			fireIf(state[uis], "TextBoxFocusReleased", g)
		end
	end
	classes.TextBox.methods.CaptureFocus = function(self)
		GUI("focus", tostring(guiId(self)))
	end
	classes.TextBox.methods.ReleaseFocus = function(self, submitted)
		GUI("focus", "0")
		if hooks.focused == self then
			hooks.event.blur(guiId(self) .. " " .. flag(submitted))
		end
	end
	classes.TextBox.methods.IsFocused = function(self)
		return hooks.focused == self
	end
	for _, e in { "Focused", "FocusLost", "ReturnPressedFromOnScreenKeyboard" } do
		classes.TextBox.events[e] = true
	end

	local function sendActions()
		local out = {}
		for name, a in actions do
			if a.button then
				table.insert(out, join(clean(name), clean(a.title or name), a.seq))
			end
		end
		table.sort(out)
		GUI("actions", table.concat(out, "\n"))
	end
	local actionSeq = 0
	defineClass("ContextActionService", "Instance", {
		creatable = false,
		methods = {
			BindAction = function(self, name, fn, button, ...)
				self:BindActionAtPriority(name, fn, button, 2000, ...)
			end,
			BindActionAtPriority = function(self, name, fn, button, priority, ...)
				local keys = {}
				for _, k in { ... } do
					table.insert(keys, typeof(k) == "EnumItem" and k or enumFind("KeyCode", k))
				end
				actionSeq += 1
				actions[name] = { fn = fn, keys = keys, button = button, priority = priority, seq = actionSeq }
				sendActions()
			end,
			UnbindAction = function(self, name)
				actions[name] = nil
				sendActions()
			end,
			UnbindAllActions = function()
				actions = {}
				sendActions()
			end,
			SetTitle = function(self, name, title)
				if actions[name] then
					actions[name].title = title
					sendActions()
				end
			end,
			SetPosition = function() end,
			SetImage = function() end,
			SetDescription = function() end,
			GetButton = function()
				return nil
			end,
			GetBoundActionInfo = function(self, name)
				local a = actions[name]
				return a and { inputTypes = a.keys, createTouchButton = a.button, priorityLevel = a.priority } or {}
			end,
		},
	})
	hooks.event.action = function(text)
		local on, name = string.match(text, "^(%d) (.*)$")
		if actions[name] then
			runAction(name, on == "1" and "Begin" or "End", inputObject("Touch", nil, 0, 0, on == "1" and "Begin" or "End"))
		end
	end
	table.insert(hooks.frame, function()
		if charState and charState.info and charState.info[11] == 1 then
			if not hooks.jumping then
				hooks.jumping = true
				fireIf(state[uis], "JumpRequest")
			end
		else
			hooks.jumping = false
		end
	end)

	-- Chat ----------------------------------------------------------------------------------
	local function bubble(target, text)
		if target and state[target].partId == nil and isA(state[target].cls, "Model") then
			target = target:FindFirstChild("Head") or target.PrimaryPart
		end
		if target and state[target].partId then
			GUI("bubble", join(state[target].partId, clean(text)))
		end
	end
	defineClass("Chat", "Instance", {
		methods = {
			Chat = function(self, part, text)
				bubble(part, text)
			end,
			FilterStringAsync = function(self, text)
				return text
			end,
			FilterStringForBroadcast = function(self, text)
				return text
			end,
		},
	})
	local tcs = services.TextChatService
	local channels = newInstance("Folder")
	state[channels].Name = "TextChannels"
	setParent(channels, tcs)
	for _, name in { "RBXGeneral", "RBXSystem" } do
		local c = newInstance("TextChannel")
		state[c].Name = name
		setParent(c, channels)
	end
	local function say(channel, player, text)
		local m, ms = newInstance("TextChatMessage")
		ms.props.Text, ms.props.Timestamp, ms.props.TextChannel = text, DateTime.now(), channel
		ms.props.Status = Enum.TextChatMessageStatus.Success
		if player then
			local source, ss = newInstance("TextSource")
			ss.Name = player.Name
			ss.props.UserId = player.UserId
			ms.props.TextSource = source
		end
		local prefix = player and player.DisplayName .. ":" or ""
		for _, callback in { state[tcs].props.OnIncomingMessage, state[channel].props.OnIncomingMessage } do
			local ok, extra = pcall(callback, m)
			if ok and extra then
				if extra.Text ~= "" then
					ms.props.Text = extra.Text
				end
				if extra.PrefixText ~= "" then
					prefix = extra.PrefixText
				end
			end
		end
		GUI("chat", join(clean(plain(prefix)), clean(plain(m.Text))))
		fireIf(state[channel], "MessageReceived", m)
		fireIf(state[tcs], "MessageReceived", m)
		return m
	end
	classes.TextChannel.methods.SendAsync = function(self, text)
		return say(self, localPlayer, text)
	end
	classes.TextChannel.methods.DisplaySystemMessage = function(self, text)
		return say(self, nil, text)
	end
	classes.TextChatService.methods.DisplayBubble = function(self, target, text)
		bubble(target, text)
	end
	hooks.event.chat = function(text)
		if not localPlayer then
			return
		end
		fireIf(state[localPlayer], "Chatted", text)
		local word = string.match(text, "^(%S+)")
		for _, d in tcs:GetDescendants() do
			if state[d].cls.name == "TextChatCommand" and word and (string.lower(d.PrimaryAlias) == string.lower(word) or string.lower(d.SecondaryAlias) == string.lower(word)) then
				local source, ss = newInstance("TextSource")
				ss.props.UserId = localPlayer.UserId
				fireIf(state[d], "Triggered", source, text)
				return
			end
		end
		say(channels:FindFirstChild("RBXGeneral"), localPlayer, text)
		if localPlayer.Character then
			bubble(localPlayer.Character, text)
		end
	end
	classes.Player.events.Chatted = true
	hooks.chat = function(player, text)
		fireIf(state[player], "Chatted", text)
		say(channels:FindFirstChild("RBXGeneral"), player, text)
		if player.Character then
			bubble(player.Character, text)
		end
	end

	-- StarterGui:SetCore --------------------------------------------------------------------
	local cores = {}
	classes.StarterGui.methods.SetCore = function(self, name, value)
		if name == "SendNotification" then
			GUI("notify", join(clean(value.Title or ""), clean(value.Text or ""), num(value.Duration or 5)))
		elseif name == "ChatMakeSystemMessage" then
			GUI("chat", join("", clean(value.Text or "")))
		else
			cores[name] = value
		end
	end
	classes.StarterGui.methods.GetCore = function(self, name)
		return cores[name]
	end
	local coreGui = {}
	classes.StarterGui.methods.SetCoreGuiEnabled = function(self, what, on)
		coreGui[what.Name] = on
		local off = {}
		for name, v in coreGui do
			if not v then
				table.insert(off, name)
			end
		end
		table.sort(off)
		GUI("coregui", table.concat(off, " "))
	end
	classes.StarterGui.methods.GetCoreGuiEnabled = function(self, what)
		return coreGui[what.Name] ~= false and coreGui.All ~= false
	end
	classes.GuiService.methods.GetGuiInset = function()
		return Vector2.new(0, 0), Vector2.new(0, 0)
	end

	-- Purchases: a practice prompt, no Robux ------------------------------------------------
	local market = services.MarketplaceService
	local owned = {}
	local waiting = {} -- "product 12" -> player
	local function prompt(kind)
		return function(self, player, id)
			waiting[kind .. " " .. id] = player
			GUI("purchase", join(kind, id))
		end
	end
	defineClass("MarketplaceService", "Instance", {
		events = { PromptProductPurchaseFinished = true, PromptGamePassPurchaseFinished = true, PromptPurchaseFinished = true },
		methods = {
			PromptProductPurchase = prompt("product"),
			PromptGamePassPurchase = prompt("pass"),
			PromptPurchase = prompt("item"),
			UserOwnsGamePassAsync = function(self, userId, id)
				return owned["pass " .. id] == true
			end,
			PlayerOwnsAsset = function(self, player, id)
				return owned["item " .. id] == true
			end,
			GetProductInfo = function(self, id)
				return { Name = "Practice item " .. tostring(id), Description = "Codr can't look up real products.", PriceInRobux = 100, AssetId = id, ProductId = id, IsForSale = true, Creator = { Name = "You", Id = 1 } }
			end,
		},
	})
	classes.MarketplaceService.methods.GetProductInfoAsync = classes.MarketplaceService.methods.GetProductInfo
	hooks.event.bought = function(text)
		local kind, id, yes = string.match(text, "^(%a+) (%d+) (%d)")
		local key = kind .. " " .. id
		local player = waiting[key]
		id = tonumber(id)
		yes = yes == "1"
		if not player then
			return
		end
		waiting[key] = nil
		if kind == "product" then
			if yes then
				local callback = market.ProcessReceipt
				if callback then
					task.spawn(function()
						local answer = callback({ PlayerId = player.UserId, PlaceIdWherePurchased = 0, PurchaseId = services.HttpService:GenerateGUID(false), ProductId = id, CurrencySpent = 100, CurrencyType = Enum.CurrencyType.Robux })
						if answer ~= Enum.ProductPurchaseDecision.PurchaseGranted then
							warn("ProcessReceipt didn't return PurchaseGranted, so Roblox would ask again later")
						end
					end)
				else
					warn("Nothing handles this purchase: set MarketplaceService.ProcessReceipt")
				end
			end
			fireIf(state[market], "PromptProductPurchaseFinished", player.UserId, id, yes)
		else
			owned[key] = owned[key] or yes
			fireIf(state[market], kind == "pass" and "PromptGamePassPurchaseFinished" or "PromptPurchaseFinished", player, id, yes)
		end
	end

	-- Other services ------------------------------------------------------------------------
	classes.BadgeService.methods.AwardBadge = function(self, userId, id)
		owned["badge " .. id] = true
		GUI("notify", join("Badge earned", "Badge " .. id .. " (practice)", 5))
		return true
	end
	classes.BadgeService.methods.UserHasBadgeAsync = function(self, userId, id)
		return owned["badge " .. id] == true
	end
	classes.BadgeService.methods.GetBadgeInfoAsync = function(self, id)
		return { Name = "Badge " .. id, Description = "", IsEnabled = true, IconImageId = 0 }
	end
	classes.TextService.methods.GetTextSize = function(self, text, px, _, box)
		return textBounds(text, px, true, box and box.X or 0)
	end
	classes.TextService.methods.GetTextBoundsAsync = function(self, params)
		return textBounds(params.Text, params.Size, params.Width > 0, params.Width)
	end
	classes.TextService.methods.FilterStringAsync = function(self, text)
		local r, st = newInstance("TextFilterResult")
		st.text = text
		return r
	end
	for _, m in { "GetNonChatStringForBroadcastAsync", "GetNonChatStringForUserAsync", "GetChatForUserAsync" } do
		classes.TextFilterResult.methods[m] = function(self)
			return state[self].text
		end
	end
	classes.ContentProvider.methods.PreloadAsync = function(self, list, callback)
		for _, item in list do
			if callback then
				callback(tostring(item), Enum.AssetFetchStatus.Success)
			end
		end
	end
	classes.HttpService.methods.UrlEncode = function(self, s)
		return (string.gsub(s, "[^%w%-_%.~]", function(ch)
			return string.format("%%%02X", string.byte(ch))
		end))
	end
	local function noHttp()
		error("Http requests are not enabled. Codr keeps games offline; on Roblox, turn on Allow HTTP Requests in Game Settings.", 2)
	end
	for _, m in { "GetAsync", "PostAsync", "RequestAsync" } do
		classes.HttpService.methods[m] = noHttp
	end
	local function noTeleport()
		error("Teleporting between places only works on Roblox", 2)
	end
	for _, m in { "Teleport", "TeleportAsync", "TeleportToPlaceInstance", "ReserveServer", "ReserveServerAsync" } do
		classes.TeleportService.methods[m] = noTeleport
	end
	classes.Players.methods.GetNameFromUserIdAsync = function(self, id)
		return id == 1 and "Player1" or "User" .. id
	end
	classes.Players.methods.GetUserIdFromNameAsync = function(self, name)
		return 1
	end
	classes.Players.methods.GetUserThumbnailAsync = function(self, id)
		return "rbxthumb://type=AvatarHeadShot&id=" .. id .. "&w=150&h=150", true
	end
	classes.Players.methods.GetPlayerByUserId = function(self, id)
		for _, p in self:GetPlayers() do
			if p.UserId == id then
				return p
			end
		end
	end
	local messages = {} -- topic -> signal
	classes.MessagingService.methods.SubscribeAsync = function(self, topic, fn)
		messages[topic] = messages[topic] or newSignal(topic)
		return messages[topic]:Connect(fn)
	end
	classes.MessagingService.methods.PublishAsync = function(self, topic, data)
		if messages[topic] then
			task.defer(function()
				messages[topic]:_fire({ Data = data, Sent = os.time() })
			end)
		end
	end

	-- MemoryStoreService: lasts until you press Stop, like a server's
	local memory = {}
	local function box(kind, name)
		local key = kind .. name
		memory[key] = memory[key] or {}
		return memory[key]
	end
	local function fresh(t, k)
		local e = t[k]
		if e and e.ends < CLOCK() then
			t[k] = nil
			return nil
		end
		return e
	end
	local mm = classes.MemoryStoreService.methods
	local function store(class, kind)
		return function(self, name)
			local m, st = newInstance(class)
			st.box = box(kind, name)
			return m
		end
	end
	mm.GetSortedMap, mm.GetHashMap, mm.GetQueue = store("MemoryStoreSortedMap", "s"), store("MemoryStoreHashMap", "h"), store("MemoryStoreQueue", "q")
	for _, class in { "MemoryStoreSortedMap", "MemoryStoreHashMap" } do
		local m = classes[class].methods
		m.GetAsync = function(self, k)
			local e = fresh(state[self].box, k)
			return e and e.value, e and e.sort
		end
		m.SetAsync = function(self, k, v, seconds, sort)
			state[self].box[k] = { value = v, ends = CLOCK() + seconds, sort = sort }
			return true
		end
		m.UpdateAsync = function(self, k, fn, seconds)
			local e = fresh(state[self].box, k)
			local v, sort = fn(e and e.value, e and e.sort)
			if v ~= nil then
				state[self].box[k] = { value = v, ends = CLOCK() + seconds, sort = sort }
			end
			return v, sort
		end
		m.RemoveAsync = function(self, k)
			state[self].box[k] = nil
		end
	end
	classes.MemoryStoreSortedMap.methods.GetRangeAsync = function(self, direction, count)
		local t, out = state[self].box, {}
		for k in t do
			local e = fresh(t, k)
			if e then
				table.insert(out, { key = k, value = e.value, sortKey = e.sort })
			end
		end
		local down = direction == Enum.SortDirection.Descending
		table.sort(out, function(a, b)
			local x, y = a.sortKey or a.key, b.sortKey or b.key
			if type(x) ~= type(y) then
				x, y = tostring(x), tostring(y)
			end
			if down then
				return x > y
			end
			return x < y
		end)
		while #out > count do
			table.remove(out)
		end
		return out
	end
	local q = classes.MemoryStoreQueue.methods
	q.AddAsync = function(self, v, seconds, priority)
		local t = state[self].box
		local at = #t + 1
		for i, e in t do
			if (priority or 0) > e.priority then
				at = i
				break
			end
		end
		table.insert(t, at, { value = v, priority = priority or 0, ends = CLOCK() + seconds })
	end
	q.ReadAsync = function(self, count)
		local t, out = state[self].box, {}
		for _, e in t do
			if #out < count and e.ends > CLOCK() then
				table.insert(out, e.value)
			end
		end
		state[self].last = out
		return out, #out > 0 and "read" or nil
	end
	q.RemoveAsync = function(self)
		local t = state[self].box
		for _, v in state[self].last or {} do
			for i, e in t do
				if e.value == v then
					table.remove(t, i)
					break
				end
			end
		end
	end

	-- RunService extras
	local bound = {}
	classes.RunService.methods.BindToRenderStep = function(self, name, priority, fn)
		table.insert(bound, { name = name, priority = priority, fn = fn })
		table.sort(bound, function(a, b)
			return a.priority < b.priority
		end)
	end
	classes.RunService.methods.UnbindFromRenderStep = function(self, name)
		for i = #bound, 1, -1 do
			if bound[i].name == name then
				table.remove(bound, i)
			end
		end
	end
	classes.RunService.methods.IsRunning = function()
		return true
	end
	table.insert(hooks.frame, function(_, dt)
		for _, b in table.clone(bound) do
			resume(coroutine.create(b.fn), dt)
		end
	end)
	if IS_PLAY then
		-- anything the app should forget from the last run
		GUI("actions", "")
	end
end)()
