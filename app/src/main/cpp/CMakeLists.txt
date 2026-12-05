cmake_minimum_required(VERSION 3.22.1)
project(agpty LANGUAGES C)

add_library(
    agpty
    SHARED
    ag_pty.c
)

target_compile_options(
    agpty
    PRIVATE
    -Wall
    -Wextra
    -O2
)

find_library(log-lib log)
target_link_libraries(agpty ${log-lib})
