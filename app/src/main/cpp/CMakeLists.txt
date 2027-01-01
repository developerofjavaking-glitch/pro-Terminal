cmake_minimum_required(VERSION 3.22.1)

project(terminalpro LANGUAGES C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(
    terminalpro
    SHARED
    pty_native.c
    terminal_core.cpp
)

target_include_directories(
    terminalpro
    PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
)

target_compile_options(
    terminalpro
    PRIVATE
    -O2
    -Wall
    -Wextra
    -fvisibility=hidden
    -fstack-protector-strong
    -D_FORTIFY_SOURCE=2
)

# 16 KB page-size alignment for Android 15+ / 16+ compatibility
target_link_options(
    terminalpro
    PRIVATE
    -Wl,-z,max-page-size=16384
)

find_library(log-lib log)

target_link_libraries(
    terminalpro
    ${log-lib}
)
