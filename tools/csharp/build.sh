#!/bin/bash
# Everything C# needs, from Microsoft's packages on nuget.org.
#   tools/csharp/build.sh <work folder>             downloads (about 250 MB), builds CodrHost.dll, and what run.py needs on a computer
#   tools/csharp/build.sh <work folder> host        only builds CodrHost.dll again
# Then it fills assets/dotnet, jniLibs and libs, which are in git for phones. For the emulator, which isn't:
#   DOTNET_ABIS="arm64-v8a x86_64" tools/csharp/build.sh <work folder>
set -e
here=$(cd "$(dirname "$0")" && pwd); main=$here/../../app/src/main
mkdir -p "$1"; cd "$1"; W=$PWD
NET=11.0.1 ROSLYN=5.13.0 RAYLIB=7.0.2 BAND=net11.0 ABIS=${DOTNET_ABIS:-arm64-v8a}
get() { [ -d "$1" ] || { curl -sSfLo "$1.nupkg" "https://api.nuget.org/v3-flatcontainer/$1/$2/$1.$2.nupkg"; mkdir "$1"; unzip -qo "$1.nupkg" -d "$1"; rm "$1.nupkg"; }; }
rid() { [ "$1" = arm64-v8a ] && echo android-arm64 || echo android-x64; }
if [ "$2" != host ]; then
  get microsoft.netcore.app.runtime.linux-x64 $NET; get microsoft.netcore.app.ref $NET
  get microsoft.codeanalysis.common $ROSLYN; get microsoft.codeanalysis.csharp $ROSLYN; get microsoft.net.compilers.toolset $ROSLYN
  get raylib-cs $RAYLIB
  for abi in $ABIS; do get microsoft.netcore.app.runtime.$(rid $abi) $NET; done
  get microsoft.netcore.app.crossgen2.linux-x64 $NET; chmod +x microsoft.netcore.app.crossgen2.linux-x64/tools/crossgen2
  rm -rf net; mkdir -p net hostout
  cp microsoft.netcore.app.runtime.linux-x64/runtimes/linux-x64/{lib/$BAND,native}/* net/
  cp microsoft.codeanalysis.common/lib/net10.0/Microsoft.CodeAnalysis.dll microsoft.codeanalysis.csharp/lib/net10.0/Microsoft.CodeAnalysis.CSharp.dll hostout/
  rm -f ref.zip; (cd microsoft.netcore.app.ref/ref/$BAND && zip -qj9X "$W/ref.zip" *.dll -x WindowsBase.dll 'Microsoft.VisualBasic*'); zip -qj9 ref.zip raylib-cs/lib/net8.0/Raylib-cs.dll
  cp raylib-cs/lib/net8.0/Raylib-cs.dll hostout/
  [ -z "$CODR_RAYLIB" ] || ln -sf "$CODR_RAYLIB" net/libraylib.so
fi
g++ -O1 -o host "$main/cpp/dotnet/host.cpp" -ldl
echo 'global using System; global using System.Collections.Generic; global using System.IO; global using System.Linq; global using System.Threading;' > usings.cs
csc=$W/microsoft.net.compilers.toolset/tasks/netcore/bincore
./host "$W/net" "$csc" exec "$csc/csc.dll" -nologo -target:library -unsafe -nullable:enable -langversion:latest -o+ -deterministic -nowarn:CS1701 \
  -out:hostout/CodrHost.dll -res:ref.zip,ref.zip $(for r in microsoft.netcore.app.ref/ref/$BAND/*.dll hostout/Microsoft*.dll; do echo -r:$r; done) usings.cs "$here"/*.cs

mkdir -p "$main/assets/dotnet"
for abi in $ABIS; do
  p=microsoft.netcore.app.runtime.$(rid $abi)/runtimes/$(rid $abi)
  rm -f "$main/assets/dotnet/$abi.bin"
  (cd "$p/lib/$BAND" && zip -qj9X "$main/assets/dotnet/$abi.bin" *.dll)
  # translated to machine code already, or the first C# program takes seconds longer
  rm -rf ready; mkdir ready
  for dll in hostout/*.dll; do
    microsoft.netcore.app.crossgen2.linux-x64/tools/crossgen2 $dll -o:ready/$(basename $dll) -r:"$p/lib/$BAND/*.dll" -r:'hostout/*.dll' \
      --targetos:android --targetarch:$([ $abi = arm64-v8a ] && echo arm64 || echo x64) -O --parallelism 2 > /dev/null
  done
  zip -qj9X "$main/assets/dotnet/$abi.bin" ready/*.dll
  [ -f "$p/native/System.Private.CoreLib.dll" ] && zip -qj9X "$main/assets/dotnet/$abi.bin" "$p/native/System.Private.CoreLib.dll"
  mkdir -p "$main/jniLibs/$abi"; cp "$p"/native/lib{coreclr,clrjit,System.Native,System.Globalization.Native,System.IO.Compression.Native,System.Security.Cryptography.Native.Android}.so "$main/jniLibs/$abi/"
  mkdir -p "$main/../../libs"; cp "$p/native/libSystem.Security.Cryptography.Native.Android.jar" "$main/../../libs/"
done
echo "$NET $(cat "$main"/assets/dotnet/*.bin | md5sum | cut -c1-12)" > "$main/assets/dotnet/version"
ls -la "$main/assets/dotnet" "$main"/jniLibs/*
