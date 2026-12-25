extends SceneTree
# godot --headless --path tools/godot/project -s ../pack.gd -- out.pck   packs the pictures and sounds as Godot keeps them
func _init() -> void:
	var packer := PCKPacker.new()
	packer.pck_start(OS.get_cmdline_user_args()[0])
	for file in DirAccess.get_files_at("res://"):
		if file.ends_with(".import"):
			packer.add_file("res://" + file, "res://" + file)
	for file in DirAccess.get_files_at("res://.godot/imported"):
		if not file.ends_with(".md5"):
			packer.add_file("res://.godot/imported/" + file, "res://.godot/imported/" + file)
	packer.flush()
	quit()
