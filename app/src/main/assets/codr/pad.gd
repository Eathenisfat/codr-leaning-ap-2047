extends CanvasLayer
## Buttons for the thumbs. Only those that the game asks for, by the names of its actions.

var code := ""


func _ready() -> void:
	layer = 100
	if not DisplayServer.is_touchscreen_available():
		return
	var asks := func(names: Array) -> bool: return names.any(func(n: String) -> bool: return '"%s"' % n in code)
	var x := 40.0
	for side in [["left", "ui_left", "◀"], ["right", "ui_right", "▶"]]:
		if asks.call([side[0], side[1]]):
			button(Vector2(x, 500), side)
			x += 130
	var middle := x - 130 if x > 170 else 40.0
	if asks.call(["up", "ui_up"]):
		button(Vector2(middle / 2 + 20 if x > 170 else 40.0, 390), ["up", "ui_up", "▲"])
	if asks.call(["down", "ui_down"]):
		button(Vector2(x, 500), ["down", "ui_down", "▼"])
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
	b.position = at
	b.passby_press = true
	b.modulate.a = 0.55
	var face := Label.new()
	face.text = what[2]
	face.size = Vector2(110, 110)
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
