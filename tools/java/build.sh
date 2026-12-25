#!/bin/bash
# Makes app/src/main/assets/java/library.bin: the classes of java.* and javax.* as Android has them, to compile against.
#   ANDROID_HOME=... tools/java/build.sh
# and with a folder as well, what's needed to run programs on a computer (tools/java/run.py uses it).
set -e
here=$(cd "$(dirname "$0")" && pwd); root=$here/../..; SDK=${ANDROID_HOME:?}
if [ -n "$1" ]; then
  ECJ=3.47.0 R8=9.6.3; mkdir -p "$1"; cd "$1"
  [ -f ecj.jar ] || curl -sSfLo ecj.jar https://repo1.maven.org/maven2/org/eclipse/jdt/ecj/$ECJ/ecj-$ECJ.jar
  [ -f r8.jar ] || curl -sSfLo r8.jar https://dl.google.com/android/maven2/com/android/tools/r8/$R8/r8-$R8.jar
  for j in asm asm-commons asm-tree; do [ -f $j.jar ] || curl -sSfLo $j.jar https://repo1.maven.org/maven2/org/ow2/asm/$j/9.8/$j-9.8.jar; done
  javac -nowarn -d classes -cp 'ecj.jar:r8.jar:asm.jar:asm-commons.jar:asm-tree.jar' "$root"/app/src/main/java/com/codr/app/javarun/{HexFormat,IO,JavaBuild,JavaLaunch,JavaSteps,JavaStepWriter,Newer,Older}.java "$root"/app/src/main/java/com/raylib/*.java "$here/Run.java"
  exit
fi
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT; cd "$work"; mkdir lib
unzip -qo "$SDK/platforms/android-36/android.jar" 'java/*' 'javax/*' 'org/w3c/*' 'org/xml/*' -d lib
unzip -qo "$SDK/build-tools/36.0.0/core-lambda-stubs.jar" 'java/*' -d lib
rm -rf lib/javax/microedition lib/java/awt
javac -nowarn --patch-module java.base="$here/stubs" -d io "$here/stubs/java/lang/IO.java"
cp io/java/lang/IO.class lib/java/lang/ 2>/dev/null || cp io/java.base/java/lang/IO.class lib/java/lang/
javac -nowarn --release 11 -d lib "$root"/app/src/main/java/com/raylib/*.java   # for games
cd lib; find . -name '*.class' -exec touch -d 2020-01-01 {} +; find . -name '*.class' | sort | sed 's#^./##' | zip -q9X ../library.zip -@
mkdir -p "$root/app/src/main/assets/java"; cp ../library.zip "$root/app/src/main/assets/java/library.bin"; ls -la "$root/app/src/main/assets/java"
