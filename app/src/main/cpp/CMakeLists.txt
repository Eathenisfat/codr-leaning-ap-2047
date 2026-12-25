cmake_minimum_required(VERSION 3.22.1)
project(codr_luau C CXX)

set(CMAKE_CXX_STANDARD 17)
set(L ${CMAKE_CURRENT_SOURCE_DIR}/luau)

file(GLOB LUAU_SRC
    ${L}/Common/src/*.cpp
    ${L}/Ast/src/*.cpp
    ${L}/Bytecode/src/*.cpp
    ${L}/Compiler/src/*.cpp
    ${L}/VM/src/*.cpp)

file(GLOB_RECURSE JOLT_SRC ${CMAKE_CURRENT_SOURCE_DIR}/jolt/Jolt/*.cpp)

add_library(codrluau SHARED codr_luau.cpp jni_bridge.cpp world.cpp terrain.cpp place_codec.cpp zstd/zstddeclib.c ${LUAU_SRC} ${JOLT_SRC})
target_include_directories(codrluau PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR} ${CMAKE_CURRENT_SOURCE_DIR}/jolt
    ${L}/Common/include ${L}/Ast/include ${L}/Bytecode/include
    ${L}/Compiler/include ${L}/VM/include ${L}/VM/src)
target_link_libraries(codrluau log)

# starts .NET for C#
add_library(codrnet SHARED dotnet/host.cpp)
target_link_libraries(codrnet dl)

# raylib, for games in Python, Java and C#. C++ and JavaScript use the WebAssembly version from tools/raylib
set(R ${CMAKE_CURRENT_SOURCE_DIR}/raylib)
add_library(raylib SHARED ${R}/rcore.c ${R}/rshapes.c ${R}/rtextures.c ${R}/rtext.c ${R}/rmodels.c ${R}/raudio.c ${R}/utils.c ${R}/codr_native.c ${R}/codr_java.c)
target_compile_definitions(raylib PRIVATE PLATFORM_CODR GRAPHICS_API_OPENGL_ES3 _GNU_SOURCE)
target_compile_options(raylib PRIVATE -O2 -w)
target_link_libraries(raylib android log EGL GLESv3 OpenSLES m)
