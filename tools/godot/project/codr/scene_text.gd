extends RefCounted
## Scenes, written the way the Scene panel shows them, one node on a line, children further in:
##
##   Main: Node2D (main.gd)
##     Player: CharacterBody2D (player.gd)  position=Vector2(100, 200) groups=heroes
##       Sprite2D  texture=hero.png scale=Vector2(4, 4)
##       CollisionShape2D  shape=RectangleShape2D(size=Vector2(40, 60))
##     Coin: coin.tscn  position=Vector2(300, 200)
##     Button.pressed -> _on_button_pressed
##
## This turns them into the .tscn files that Godot has. The last kind of line connects a signal to the root's script.

var mistake := ""
var line := 0
var outside: Array[String] = []
var inside: Array[String] = []
var ids := {}


func convert_text(text: String) -> String:
	var nodes: PackedStringArray = []
	var links: Array[Array] = []
	var root := ""
	var path: Array[String] = []   # the names on the way to the last node
	var depths: Array[int] = []
	var used := {}
	for raw in text.split("\n"):
		line += 1
		var s := raw.strip_edges()
		if s.is_empty() or s.begins_with("#"):
			continue
		var link := RegEx.create_from_string("^([\\w/%. ]+)\\.(\\w+)\\s*->\\s*(?:([\\w/]+)\\.)?(\\w+)$").search(s)
		if link:
			links.append([link.get_string(2), link.get_string(1), link.get_string(3), link.get_string(4), line])
			continue
		var m := RegEx.create_from_string("^(?:(\\w+)\\s*:\\s*)?([\\w./]+)(?:\\s*\\(([\\w./]+\\.gd)\\))?(?:\\s+(.*))?$").search(s)
		if m == null:
			mistake = "I can't read this line: %s" % s
			return ""
		var depth := raw.replace("\t", "    ").length() - raw.replace("\t", "    ").strip_edges(true, false).length()
		while depths and depths.back() >= depth:
			depths.pop_back()
			path.pop_back()
		if path.is_empty() and not nodes.is_empty():
			mistake = "A scene has only one root. Move this node further in."
			return ""
		var kind := m.get_string(2)
		var name := m.get_string(1) if m.get_string(1) else kind.get_file().get_basename().to_pascal_case() if kind.ends_with(".tscn") else kind
		var parent := "" if path.is_empty() else "." if path.size() == 1 else "/".join(path.slice(1))
		var base := name
		var n := 1
		while used.has(parent + "/" + name):
			n += 1
			name = base + str(n)
		used[parent + "/" + name] = true
		if path.is_empty():
			root = name
		var head := '[node name="%s"' % name
		if kind.ends_with(".tscn"):
			head += ' parent="%s" instance=%s' % [parent, file(kind)]
		else:
			if not ClassDB.class_exists(kind):
				mistake = "There's no node called %s" % kind
				return ""
			head += ' type="%s"' % kind + (' parent="%s"' % parent if parent else "")
		var props: PackedStringArray = []
		# (the script first: the values after it can be its own)
		if m.get_string(3):
			props.append("script = " + file(m.get_string(3)))
		for pair in pairs(m.get_string(4)):
			if mistake:
				return ""
			if pair[0] == "groups":
				head += " groups=[%s]" % ", ".join(Array(pair[1].split(",")).map(func(g: String) -> String: return '"%s"' % g.strip_edges()))
			else:
				props.append("%s = %s" % [pair[0], value(pair[1])])
		nodes.append(head + "]\n" + "\n".join(props) + "\n")
		path.append(name)
		depths.append(depth)
	var connections: PackedStringArray = []
	for link: Array in links:
		for i: int in [1, 2]:
			var who: String = link[i]
			if who in ["", ".", root]:
				link[i] = "."
			elif not used.has(("./" + who) if not "/" in who else who):
				line = link[4]
				mistake = "There's no %s in this scene" % who
				return ""
		connections.append('[connection signal="%s" from="%s" to="%s" method="%s"]' % link.slice(0, 4))
	return "[gd_scene format=3]\n\n%s\n%s\n%s\n%s\n" % ["\n".join(outside), "\n".join(inside), "\n".join(nodes), "\n".join(connections)]


## a=1 b=Vector2(1, 2) c="x y" as pairs
func pairs(text: String) -> Array:
	var all := []
	var i := 0
	while i < text.length():
		if text[i] == " " or text[i] == "\t":
			i += 1
			continue
		var eq := text.find("=", i)
		if eq < 0:
			mistake = "This should be name=value: %s" % text.substr(i)
			return []
		var open := 0
		var quoted := false
		var j := eq + 1
		while j < text.length() and (open > 0 or quoted or text[j] != " "):
			if text[j] == '"':
				quoted = not quoted
			elif not quoted and text[j] in "([{":
				open += 1
			elif not quoted and text[j] in ")]}":
				open -= 1
			j += 1
		all.append([text.substr(i, eq - i).strip_edges(), text.substr(eq + 1, j - eq - 1).strip_edges()])
		i = j
	return all


func value(v: String) -> String:
	# files want all four numbers of a colour
	if v.begins_with("Color(") and v.count(",") == 2:
		return v.trim_suffix(")") + ", 1)"
	if RegEx.create_from_string("^[\\w/]+\\.(png|wav|ogg|tscn|gd)$").search(v):
		return file(v)
	var m := RegEx.create_from_string("^(\\w+)\\((.*)\\)$").search(v)
	if m and ClassDB.class_exists(m.get_string(1)):
		# a resource made on the spot
		var props: PackedStringArray = []
		var inner := RegEx.create_from_string(",\\s*(?=\\w+=)").sub(m.get_string(2), " ", true)
		for pair in pairs(inner):
			props.append("%s = %s" % [pair[0], value(pair[1])])
		var id := str(inside.size() + 1)
		inside.append('[sub_resource type="%s" id="s%s"]\n%s\n' % [m.get_string(1), id, "\n".join(props)])
		return 'SubResource("s%s")' % id
	if ClassDB.class_exists(v):
		return value(v + "()")
	if v.is_valid_identifier() and v not in ["true", "false", "null"]:
		var named := Color.from_string(v, Color(0, 0, 0, 0))
		if named.a > 0:
			return "Color(%f, %f, %f, 1)" % [named.r, named.g, named.b]
		mistake = "I don't know the value %s. Text goes in quotes." % v
	return v


func file(path: String) -> String:
	if not ids.has(path):
		ids[path] = str(ids.size() + 1)
		var kind: String = { gd = "Script", tscn = "PackedScene", png = "Texture2D", wav = "AudioStream", ogg = "AudioStream" }[path.get_extension()]
		outside.append('[ext_resource type="%s" path="res://%s" id="%s"]' % [kind, path, ids[path]])
	return 'ExtResource("%s")' % ids[path]
