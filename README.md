# Codr

An Android app for learning to code, from first line to advanced, in several languages.
Not published anywhere; build it yourself and sideload the APK.

## What's in it

| Language | Lessons | Runs on the phone? |
|---|---|---|
| Luau (Roblox) | 17 | Yes: real Luau 0.751 plus a small Roblox-style API (Instance, Vector3, CFrame, task, events, TweenService) |
| Python | 14 | Yes: Python 3.13 through Chaquopy |
| JavaScript | 12 | Yes: the phone's built-in JavaScript engine (Android System WebView), in a worker that can be stopped |
| HTML & CSS | 10 | Yes: live preview |
| Java | 9 | No, reading and quizzes |
| C++ | 9 | No, reading and quizzes |
| C# | 8 | No, reading and quizzes |

- Beginner, intermediate and advanced lessons per language, each with an exercise that gets checked and/or a short quiz
- A 9-question placement quiz per language that suggests where to start
- Daily streak (any finished lesson, passed exercise or placement quiz counts)
- Playground for every runnable language, with a symbol bar for phone keyboards
- 3D Workspace: run Luau scripts that build parts in a 3D view with simple physics and `Touched` events,
  then export to a Roblox place file (`.rbxlx`) or publish straight to one of your Roblox games through Open Cloud
- Play mode in the 3D Workspace: walk around your build as a blocky character (thumbstick + jump). Scripts see a
  `Player`, a character `Model` with a `Humanoid` (Health, WalkSpeed, JumpPower, Died) and body parts, so kill bricks,
  checkpoints and speed pads work the way they do in Roblox. Falling off the map or reaching 0 health respawns you
  after `Players.RespawnTime`
- Light and dark theme follow the phone setting

All languages ship inside the APK; "Install" in the app sets a language up on the phone and tests it.
Nothing needs the internet except publishing to Roblox.

## Building

Needs JDK 17+ and the Android SDK (platform 36, build-tools 36, NDK 27.0.12077973, CMake 3.22.1),
and Python 3.13 on the build machine (Chaquopy uses it to compile the Python files).

```
./gradlew assembleRelease
```

The APK lands in `app/build/outputs/apk/release/`. Release builds are signed with the debug key,
which is fine for installing on your own phone.

## Course content

Lessons are written in `content/*.txt` (format described at the top of `tools/build_content.py`).
After editing, regenerate the JSON and check every exercise solution still passes:

```
cmake -S tools/luau_host -B /tmp/luauhost -G Ninja && ninja -C /tmp/luauhost
CODR_LUAU_HOST=/tmp/luauhost/codr_luau_host python3 tools/build_content.py --verify
```

## Screenshots of the UI without a phone

```
./gradlew :app:testDebugUnitTest
```

Renders the main screens with Robolectric into `app/build/screens/`.

## Publishing to Roblox

Roblox doesn't let apps create games or log in with your password. You need an existing experience,
an Open Cloud API key with `universe-places` write access for it, and its Universe and Place IDs.
The steps are in the app under Settings → Publish to Roblox. Publishing replaces that place's contents.

## Licenses

Luau: MIT (`app/src/main/cpp/luau/LICENSE.txt`). JetBrains Mono: SIL OFL (`licenses/`).
Chaquopy: MIT. Codr is not affiliated with Roblox.
