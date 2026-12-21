cmake_minimum_required(VERSION 3.22.1)
project(codr_luau CXX)

set(CMAKE_CXX_STANDARD 17)
set(L ${CMAKE_CURRENT_SOURCE_DIR}/luau)

file(GLOB LUAU_SRC
    ${L}/Common/src/*.cpp
    ${L}/Ast/src/*.cpp
    ${L}/Bytecode/src/*.cpp
    ${L}/Compiler/src/*.cpp
    ${L}/VM/src/*.cpp)

add_library(codrluau SHARED codr_luau.cpp jni_bridge.cpp ${LUAU_SRC})
target_include_directories(codrluau PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${L}/Common/include ${L}/Ast/include ${L}/Bytecode/include
    ${L}/Compiler/include ${L}/VM/include ${L}/VM/src)
target_link_libraries(codrluau log)
