cmake_minimum_required(VERSION 3.22.1)
project("cricket_physics" LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

add_library(
    cricket_physics
    SHARED
    cricket_physics.cpp
    jni_bridge.cpp
)

target_compile_options(cricket_physics PRIVATE -O3 -Wall -Wextra -fno-exceptions -fno-rtti)

find_library(log-lib log)

target_link_libraries(
    cricket_physics
    ${log-lib}
    m
)
