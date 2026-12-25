#!/bin/bash
# Puts the project that the app's Godot starts with into the app:  GODOT=path/to/godot tools/godot/build.sh
# The pictures and sounds are those of the raylib games (assets/game).
set -e
here=$(cd "$(dirname "$0")" && pwd); assets=$here/../../app/src/main/assets; P=$here/project
cp "$assets"/game/*.{png,wav,ogg} "$P"
"${GODOT:-godot}" --headless --path "$P" --import > /dev/null 2>&1
mkdir -p "$assets/codr"; cp "$P/project.godot" "$assets"; cp "$P"/codr/*.{gd,tscn} "$assets/codr"
"${GODOT:-godot}" --headless --path "$P" -s "$here/pack.gd" -- "$assets/codr/base.pck"
