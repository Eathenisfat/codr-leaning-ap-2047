# Codr

An Android app for learning to code, from first line to advanced, in several languages.
Not published anywhere; build it yourself and sideload the APK.

## What's in it

| Language | Lessons | Runs on the phone? |
|---|---|---|
| Luau (Roblox) | 259 | Yes: real Luau 0.751 plus a Roblox API that knows every class and enum |
| Python | 120 | Yes: Python 3.13 through Chaquopy |
| JavaScript | 103 | Yes: the phone's built-in JavaScript engine (Android System WebView), in a worker that can be stopped, and in web pages |
| HTML & CSS | 40 | Yes: live preview, with a console; exercises are checked on the page itself |
| Java | 97 | Yes: Java 25, compiled on the phone |
| C++ | 138 | Yes: C++23 with Clang 22, compiled on the phone |
| C# | 95 | Yes: C# 15 on .NET 11, compiled on the phone |
| Godot (GDScript) | 65 | Yes: the real Godot 4.8, on Android 11 or newer |

- Beginner, intermediate and advanced lessons per language, each with an exercise that gets checked and a short quiz
- The Luau course covers the whole language, every library function and Roblox from the first lesson, and ends with
  21 games built step by step: an obby, a tycoon, a simulator, a round-based game, a pet game, a shop that saves, tower
  defense, horror, racing, fighting, a murder mystery, fishing, farming, mining, zombie survival, capture the flag, tag,
  a restaurant, block building, a dungeon and party minigames
- Games with raylib in Python, JavaScript, Java, C++ and C#: 39 lessons in each, from a first window to pong, a shooter, a
  platformer, 3D and shaders, with real windows, touch, keys and sound on the phone. The playground can start a game too
- A Godot course: GDScript, nodes and scenes, physics, sound, menus, 3D, a space shooter in five steps and six whole games.
  In the playground you choose between raylib and Godot
- Lessons can hold several scripts (server, client, modules), with the server and the client kept apart as in Roblox
- A reference of the whole Roblox API: every class, property, method, event and enum, offline
- Bug hunts: 8 broken programs per language to repair
- Step through a program line by line and see the variables change (every language except HTML and CSS)
- Review: questions from finished lessons come back after 1, 3, 7, 16, 35 and 90 days, and a map shows how well each unit has stuck
- Other players in Play mode: add bots that walk around, chat and leave, to try out multiplayer scripts
- A placement quiz per language that suggests where to start
- Daily streak (any finished lesson, passed exercise or placement quiz counts)
- Playground for every runnable language, with a symbol bar for phone keyboards
- 3D Workspace: run Luau scripts that build parts in a 3D view with physics (Jolt), constraints and `Touched` events,
  particles, sound, terrain and meshes,
  then export to a Roblox place file (`.rbxlx`) or publish straight to one of your Roblox games through Open Cloud
- Play mode in the 3D Workspace: walk around your build as a blocky character (thumbstick + jump). Scripts see a
  `Player`, a character `Model` with a `Humanoid` (Health, WalkSpeed, JumpPower, Died) and body parts, so kill bricks,
  checkpoints and speed pads work the way they do in Roblox. Falling off the map or reaching 0 health respawns you
  after `Players.RespawnTime`
- Projects in the 3D Workspace: the parts show before you press Run, an Explorer like Roblox Studio's, many scripts per game (Script, LocalScript,
  ModuleScript with `require`), everything saved automatically. Open `.rbxl`/`.rbxlx` files saved from Roblox Studio
  (what couldn't be loaded is listed afterwards) and export whole projects back
- Roblox features for making real games: ScreenGuis (Frame, TextLabel, TextButton), leaderstats, ClickDetector,
  ProximityPrompt, RemoteEvent/RemoteFunction, Bindables, DataStoreService (saved on the phone per project),
  CollectionService tags, `workspace:Raycast`, TweenService, Players and characters
- A game-style look: Bit the mascot, a lesson path, XP and levels, a daily XP goal, chunky buttons
- Explain buttons on quiz answers, exercise results and lesson code: written explanations offline, and follow-up
  questions to Claude when you add your own Anthropic API key (Settings → Claude)
- Ask Bit in the 3D Workspace: Claude reads and edits your project and runs it, using your API key
- An MCP server (Settings → Connect Claude) so Claude Desktop or Claude Code on the same Wi-Fi can build in the
  workspace, plus an experimental public tunnel for claude.ai connectors
- A backup file with all progress and projects (Settings → Progress)
- Light and dark theme follow the phone setting

All languages ship inside the APK. The internet is only needed for publishing to Roblox, Claude, and pictures,
sounds and meshes that a project loads from Roblox by id.

## Building

Needs JDK 17+ and the Android SDK (platform 36, build-tools 36, NDK 27.0.12077973, CMake 3.22.1),
and Python 3.13 on the build machine (Chaquopy uses it to compile the Python files).

```
./gradlew assembleRelease
```

The APK lands in `app/build/outputs/apk/release/`. Builds are signed with the key in
`signing/`, so a new APK installs over the last one, wherever it was built. That key is public: anyone could sign an
app that installs over yours, so only install APKs from someone you trust.

## Course content

Lessons are written in `content/*.txt`, or a folder of files such as `content/luau/` (format described at the top of `tools/build_content.py`).
After editing, regenerate the JSON and check every exercise solution still passes:

```
cmake -S tools/luau_host -B /tmp/luauhost -G Ninja && ninja -C /tmp/luauhost
CODR_LUAU_HOST=/tmp/luauhost/codr_luau_host python3 tools/build_content.py --verify
```

Parts a lesson needs go in a hidden ```` ```luau world ```` block, not in the script: they become real parts in the
project's Workspace. The examples in `assets/luau/examples` do the same with `--== World`.

Bug hunts are in `content/hunts/`, explanations in `content/whys/` and more questions in `content/quizzes/`. Python runs with the app's own runner (`tools/python_host.py`, which needs Python 3.13),
JavaScript and web pages in Chromium (`tools/web_host.js`, which needs Node.js with Playwright); every example runs, not only the solutions.
`--shots=folder` also saves pictures of all web pages. `@python` checks only that language.

Lesson ids (or how they start) after `--verify` check only those.

The runtime's own tests, and every example in the API reference:

```
CODR_LUAU_HOST=/tmp/luauhost/codr_luau_host tools/check.sh
```

The API data in the app comes from Roblox's API dump, rbx-dom and creator-docs through
`tools/build_api.py api.json rbxdom.json path/to/creator-docs`.

## Tests, and screenshots of the UI without a phone

```
CODR_NATIVE=/tmp/luauhost CODR_GLES=/lib/x86_64-linux-gnu ./gradlew :app:testDebugUnitTest
CODR_SHOTS=1 ... ./gradlew :app:testDebugUnitTest --tests '*LessonShots*'
```

Renders the main screens with Robolectric into `app/build/screens/`. `CODR_NATIVE` is the folder with `libcodrluau.so`,
and `CODR_GLES` the one with OpenGL ES (Mesa: `libegl1 libgles2 libegl-mesa0 libgl1-mesa-dri`); without them the
tests that run Luau or draw in 3D are skipped. `LessonsInAppTest` runs every Luau example and solution the way the
app does. With `CODR_SHOTS=1`, `LessonShots` draws them all into `lessons_*.png` to look through (the start of a
lesson's id instead of 1 draws only those; `CODR_FILE` draws a script of your own).

## C++

`assets/cpp` holds Clang 22 and LLD as WebAssembly, the C++ library, and two workers: one compiles, one runs the result
(so it can be stopped). `host.html` ties them together in an invisible WebView; `CompilerRunner` talks to it.
`tools/cpp/build.sh <folder>` makes those files again, and `node tools/cpp/run.mjs file.cpp` uses them on a computer.
The whole standard library is in a header compiled ahead of time, which makes a compile about ten times faster;
`includes.js` still asks for the right `#include` lines. Whole numbers that overflow, bad indexes, null pointers and
missing returns stop the program with a message. Not like a computer: a thread runs to its end as soon as it's made
(there's only one real one), so threads that wait for each other can't work, and there's no network.

## Java and C#

Both compile and run in a process of their own (`ProgramService`), which `ProcessRunner` ends when a program has to stop.

- **Java**: the Eclipse compiler (Java 25) makes class files, D8 turns them into what Android runs (`javarun/`).
  `assets/java/library.bin` is what programs compile against: `java.*` and `javax.*` as in Android 16
  (`tools/java/build.sh`). The phone's own Android runs it, and older ones don't have the newest library parts:
  `JavaBuild.Patch` sends calls to those to stand-ins in `Newer.java`, as far as they're in there. For the rest the
  program stops and says why. There's no `java.net.http`, Swing or JavaFX.
- **C#**: Microsoft's Roslyn compiler (C# 15) on .NET 11 for Android, started by `cpp/dotnet/host.cpp`. The compiling and
  running is in `tools/csharp/Host.cs`; `tools/csharp/build.sh` builds it, fetches .NET and translates the compiler to machine code ahead of time,
  so that the first run doesn't take as long. `Console` is Codr's own
  (`Console.cs`), because colours, the cursor and keys don't exist on a phone. Debug builds for the emulator need
  `DOTNET_ABIS="arm64-v8a x86_64"` there first.

`tools/java/run.py` and `tools/csharp/run.py` run a file on a computer the way the app does. `tools/on_phone.py` runs
files or a whole course in the debug app on a phone or emulator. `build_content.py --verify` compiles and runs every
example and solution of these three courses; set `CODR_JAVA` and `CODR_NET` to the folders given to the build scripts.
With `CODR_NEWER=1`, Java runs with the stand-ins everywhere, as it would on an old phone.

## raylib

raylib itself is in `cpp/raylib`, with a platform file of Codr's own (`platforms/`) that draws into `GameView`. Python, Java
and C# use it as a native library; for C++ and JavaScript it's WebAssembly (`tools/raylib/build.sh`), which needs a
WebView of version 137 or newer. `tools/raylib/bind.py` makes the names each language uses from raylib's own list.

The lessons are written **once**, in `content/raylib/*.txt`, in a small part of Python with types, and
`tools/raylib/lessons.py` turns them into the five languages. An exercise is checked by playing it: its `play:` lines
press keys, tap, and look at the picture and the text that's drawn (described in `build_content.py`). `--verify` plays every
example and every solution. The pictures and sounds are Codr's own, made by `tools/raylib/assets.py`.

## Godot

The engine is Godot's own Android library (`org.godotengine:godot-debug`, the build that explains mistakes while a program
runs), in a process of its own: `run/GodotRunner.kt`. It starts the small project in `tools/godot/project`, which loads what
the learner wrote, shows on-screen buttons for the actions it uses, and plays the checks. After changing that project, run
`GODOT=path/to/godot tools/godot/build.sh` to put it into the app's assets.

Lessons are in `content/gdscript`. Several files stand under lines such as `#== player.gd`, and scenes are written as a tree
(`scene_text.gd` turns it into a real `.tscn`). `CODR_GODOT=path/to/godot python3 tools/build_content.py --verify @gdscript`
runs every example, solution and starter; the path has to be Godot 4.8.

## Publishing to Roblox

Roblox doesn't let apps create games or log in with your password. You need an existing experience,
an Open Cloud API key with `universe-places` write access for it, and its Universe and Place IDs.
The steps are in the app under Settings → Publish to Roblox. Publishing replaces that place's contents.

## Licenses

Luau: MIT (`app/src/main/cpp/luau/LICENSE.txt`). zstd: BSD (`app/src/main/cpp/zstd/LICENSE`).
JetBrains Mono and Nunito: SIL OFL (`licenses/`). Test place files from rbx-test-files: MIT.
Jolt Physics: MIT. rbx-dom (property data): MIT. Roblox creator-docs: text CC BY 4.0, code MIT; descriptions in the API
reference come from there, shortened. rbx_mesh (mesh format): MIT/Apache.
Clang, LLD, libc++ and compiler-rt: Apache 2.0 with LLVM exceptions; built for WebAssembly by YoWASP (ISC). wasi-libc: MIT/Apache.
browser_wasi_shim: MIT/Apache.
Acorn: MIT (`licenses/`). Godot Engine: MIT (`licenses/godot-LICENSE.txt`). raylib: zlib (`app/src/main/cpp/raylib/LICENSE`).
Eclipse compiler for Java: EPL 2.0. D8/R8: BSD. .NET runtime and Roslyn: MIT.
Chaquopy: MIT. Codr is not affiliated with Roblox.
