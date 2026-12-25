extends Node
## Starts what the learner wrote. The app names a folder with a job (job.json): { code, check, window, seconds }.
## The code can hold several files, each under a line like "#== player.gd". Scenes are written as a tree, see scene_text.gd.
## What happens goes to out.txt, a line for each: "o text" printed, "e text" a mistake, "ok", "no message" and "end".

const Scenes := preload("res://codr/scene_text.gd")
const Check := preload("res://codr/check.gd")
const Pad := preload("res://codr/pad.gd")

class Listener extends Logger:
	var boot: Object
	func _log_message(message: String, error: bool) -> void:
		boot.say.call_deferred("e" if error else "o", message)
	func _log_error(where: String, file: String, line: int, code: String, why: String, _ed: bool, kind: int, _traces: Array) -> void:
		boot.trouble.call_deferred(where, file, line, code, why, kind)

var job := {}
var out: FileAccess
var files := {}
var order: Array[String] = []
var starts := {}
var before := {}
var troubles := 0
var over := false


func _ready() -> void:
	var folder := OS.get_cmdline_user_args()[0]
	job = JSON.parse_string(FileAccess.get_file_as_string(folder + "/job.json"))
	out = FileAccess.open(folder + "/out.txt", FileAccess.WRITE)
	var listener := Listener.new()
	listener.boot = self
	OS.add_logger(listener)
	process_mode = Node.PROCESS_MODE_ALWAYS
	if FileAccess.file_exists("res://codr/base.pck"):
		ProjectSettings.load_resource_pack("res://codr/base.pck")
	actions()
	split(job.code)
	if not unpack(folder + "/game.pck"):
		return finish()
	var ready := true
	for name in order:
		if name.ends_with(".gd") and ready:
			var script: GDScript = load("res://" + name)
			ready = script != null and script.can_instantiate()
	await get_tree().process_frame
	if troubles or not ready:
		return finish()
	var packed: PackedScene = load("res://main.tscn")
	if packed == null:
		say("e", "main.tscn couldn't be opened")
		return finish()
	var game := packed.instantiate()
	# taking its place as the scene that's running, so change_scene and reload work
	get_parent().remove_child.call_deferred(self)
	await tree_exited
	var tree: SceneTree = Engine.get_main_loop()
	tree.root.add_child(self)
	tree.root.add_child(game)
	tree.current_scene = game
	if job.get("check"):
		check(game)
	elif not job.get("window"):
		# a program that only prints is over when it calls quit, or after a while
		await tree.create_timer(job.get("seconds", 0.2), true, false, true).timeout
		finish()
	else:
		var pad := Pad.new()
		pad.code = job.code
		add_child(pad)


func check(game: Node) -> void:
	var script := GDScript.new()
	script.source_code = "extends \"res://codr/check.gd\"\nfunc run():\n" + String(job.check).replace("    ", "\t").indent("\t") + "\n\treturn\n"
	if script.reload() != OK:
		say("e", "The check of this exercise is broken")
		return finish()
	var c: Check = script.new()
	c.boot = self
	c.game = game
	c.name = "Check"
	add_child(c)
	await c.run()
	verdict("ok")


func verdict(line: String) -> void:
	if over:
		return
	await get_tree().process_frame
	out.store_line(line if troubles == 0 else "no There's a mistake, see above")
	finish()


## The actions that a new project has in Codr. In the editor you'd add them in Project Settings, Input Map.
func actions() -> void:
	var keys := { left = [KEY_LEFT, KEY_A], right = [KEY_RIGHT, KEY_D], up = [KEY_UP, KEY_W], down = [KEY_DOWN, KEY_S], jump = [KEY_SPACE], shoot = [KEY_X], use = [KEY_E] }
	for action in keys:
		InputMap.add_action(action)
		for key in keys[action]:
			var event := InputEventKey.new()
			event.physical_keycode = key
			InputMap.action_add_event(action, event)


func split(code: String) -> void:
	var name := "main.gd"
	var lines: PackedStringArray = []
	var at := 1
	var number := 0
	for line in code.split("\n") + PackedStringArray(["#== "]):
		number += 1
		if line.begins_with("#== "):
			if not "\n".join(lines).strip_edges().is_empty():
				files[name] = "\n".join(lines) + "\n"
				starts[name] = at
				order.append(name)
			name = line.substr(4).strip_edges()
			lines = []
			at = number + 1
		else:
			lines.append(line)


func unpack(path: String) -> bool:
	if not files.has("main.tscn"):
		var kind := "Node"
		for line in String(files.get("main.gd", "")).split("\n"):
			if line.begins_with("extends "):
				kind = line.substr(8).get_slice("#", 0).strip_edges()
				break
		files["main.tscn"] = "Main: %s (main.gd)" % (kind if ClassDB.class_exists(kind) else "Node")
	var classes: Array[Dictionary] = []
	var packer := PCKPacker.new()
	packer.pck_start(path)
	for name in files:
		var text: String = files[name]
		if name.ends_with(".tscn") and not text.begins_with("[gd_scene"):
			var scene := Scenes.new()
			text = scene.convert_text(text)
			if scene.mistake:
				say("e", "%s:%d: %s" % [name, scene.line, scene.mistake])
				return false
		if name.ends_with(".gd"):
			var kind := ""
			var base := "RefCounted"
			for line in text.split("\n"):
				if line.begins_with("class_name "):
					kind = line.substr(11).get_slice(" ", 0).strip_edges()
				if line.begins_with("extends ") or " extends " in line and line.begins_with("class_name "):
					base = line.get_slice("extends ", 1).get_slice("#", 0).strip_edges()
			if kind:
				classes.append({ "base": StringName(base), "class": StringName(kind), "icon": "", "is_abstract": false, "is_tool": false, "language": &"GDScript", "path": "res://" + name })
		packer.add_file_from_buffer("res://" + name, text.to_utf8_buffer())
	var list := ConfigFile.new()
	list.set_value("", "list", classes)
	packer.add_file_from_buffer("res://.godot/global_script_class_cache.cfg", list.encode_to_text().to_utf8_buffer())
	packer.flush()
	return ProjectSettings.load_resource_pack(path)


func say(kind: String, text: String) -> void:
	if over:
		return
	for line in text.trim_suffix("\n").split("\n"):
		out.store_line(kind + " " + line)
	out.flush()


func trouble(where: String, file: String, line: int, code: String, why: String, kind: int) -> void:
	var name := file.trim_prefix("res://")
	var text := (why if why else code).trim_prefix("Parse Error: ").trim_prefix("Compile Error: ")
	if file.begins_with("res://codr/") or not files.has(name):
		# the engine itself complains: worth showing, but it isn't on one of the learner's lines
		if kind == Logger.ERROR_TYPE_WARNING or "Failed to load script" in text or "global script cache" in text or over or file.contains("drivers/") or file.contains("servers/rendering/") or file.begins_with("platform/"):
			return
		say("w", text)
		return
	if before.has([name, line, text]):
		return
	before[[name, line, text]] = true
	if kind == Logger.ERROR_TYPE_WARNING:
		return say("w", "%s:%d: %s" % [name, line, text])
	troubles += 1
	say("e", "%s:%d: %s" % [name, line, text] if order.size() > 1 else "Line %d: %s" % [line, text])


func finish() -> void:
	if over:
		return
	over = true
	await Engine.get_main_loop().process_frame
	out.store_line("end")
	out.flush()
	Engine.get_main_loop().quit()


func _notification(what: int) -> void:
	if what == NOTIFICATION_PREDELETE and out and not over:
		out.store_line("end")
		out.flush()
