extends CanvasLayer
## Buttons for the thumbs. Only those that the game asks for, by the names of its actions.

var code := ""


func _ready() -> void:
	layer = 100
	if not DisplayServer.is_touchscreen_available():
		return
	var asks := func(names: Array) -> bool: return names.any(func(n: String) -> bool: return '"%s"' % n in code)
	# a cross like on a gamepad: left, down, right, and up above the middle
	var up: bool = asks.call(["up", "ui_up"])
	var down: bool = asks.call(["down", "ui_down"])
	var x := 40.0
	if asks.call(["left", "ui_left"]):
		button(Vector2(x, 500), ["left", "ui_left", "◀"])
		x += 130
	var middle := x
	if down:
		button(Vector2(x, 500), ["down", "ui_down", "▼"])
		x += 130
	if asks.call(["right", "ui_right"]):
		button(Vector2(x, 500), ["right", "ui_right", "▶"])
	if up:
		button(Vector2(middle if down or middle == 40.0 else 105.0, 380), ["up", "ui_up", "▲"])
	x = 1152 - 150
	for act in [["jump", "ui_accept", "Jump"], ["shoot", "ui_select", "Shoot"], ["use", "ui_cancel", "Use"]]:
		if asks.call([act[0], act[1]]):
			button(Vector2(x, 500), act)
			x -= 130


func button(at: Vector2, what: Array) -> void:
	var b := TouchScreenButton.new()
	var shape := CircleShape2D.new()
	shape.radius = 60
	b.shape = shape
	b.position = at + Vector2(55, 55)      # its shape lies around this point, so the face does too
	b.passby_press = true
	b.modulate.a = 0.55
	var face := Label.new()
	face.text = what[2]
	face.size = Vector2(110, 110)
	face.position = Vector2(-55, -55)
	face.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	face.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	face.add_theme_font_size_override("font_size", 28)
	var round := StyleBoxFlat.new()
	round.bg_color = Color(0.1, 0.13, 0.13, 0.75)
	round.border_color = Color(1, 1, 1, 0.6)
	round.set_border_width_all(3)
	round.set_corner_radius_all(55)
	face.add_theme_stylebox_override("normal", round)
	face.mouse_filter = Control.MOUSE_FILTER_IGNORE
	b.add_child(face)
	for down: bool in [true, false]:
		(b.pressed if down else b.released).connect(func() -> void:
			b.modulate.a = 0.9 if down else 0.55
			for action: String in [what[0], what[1]]:
				var event := InputEventAction.new()
				event.action = action
				event.pressed = down
				event.strength = 1.0 if down else 0.0
				Input.parse_input_event(event))
	add_child(b)
