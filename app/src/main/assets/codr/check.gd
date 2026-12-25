extends Node
## What a check can use. A check is the inside of run(): it plays the game, looks at it, and calls check().

var boot: Node
var game: Node


func check(fine: bool, message: String) -> void:
	if not fine and not boot.over:
		boot.out.store_line("no " + message)
		boot.finish()
		await tree_exited # nothing after this counts


func wait(seconds: float) -> void:
	await get_tree().create_timer(seconds, true, true).timeout


func frames(count := 1) -> void:
	for i in count:
		await get_tree().physics_frame


## Holds a key down for a while.
func hold(action: String, seconds: float) -> void:
	press(action)
	await wait(seconds)
	release(action)
	await frames(2)


func press(action: String) -> void:
	send(action, true)


func release(action: String) -> void:
	send(action, false)


func send(action: String, down: bool) -> void:
	var event := InputEventAction.new()
	event.action = action
	event.pressed = down
	event.strength = 1.0 if down else 0.0
	Input.parse_input_event(event)


func tap(at: Vector2) -> void:
	for down: bool in [true, false]:
		var event := InputEventMouseButton.new()
		event.button_index = MOUSE_BUTTON_LEFT
		event.position = get_viewport().get_screen_transform() * at
		event.global_position = event.position
		event.pressed = down
		Input.parse_input_event(event)
		await frames(3)


## The first node of a kind, or with a name, somewhere in the game.
func find(what: String) -> Node:
	var found := find_all(what)
	return found[0] if found else null


func find_all(what: String) -> Array:
	var found: Array = []
	if game and is_instance_valid(game):
		for node: Node in [game] + game.find_children("*", "", true, false):
			var script: Script = node.get_script()
			if node.name == what or node.is_class(what) or script and script.get_global_name() == what:
				found.append(node)
	return found


## All the text there is to read.
func texts() -> String:
	var all := ""
	for kind: String in ["Label", "Button", "RichTextLabel"]:
		for node: Node in get_tree().root.find_children("*", kind, true, false):
			if node.is_visible_in_tree():
				all += str(node.get("text")) + "\n"
	return all
