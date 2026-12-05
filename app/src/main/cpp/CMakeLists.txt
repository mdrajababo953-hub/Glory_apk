cmake_minimum_required(VERSION 3.22.1)
project("ariyan_shield" LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(
    ariyan_shield
    SHARED
    ariyan_shield.cpp
)

target_compile_options(
    ariyan_shield
    PRIVATE
    -O3
    -fvisibility=hidden
    -fvisibility-inlines-hidden
    -ffunction-sections
    -fdata-sections
    -fno-rtti
    -fno-exceptions
)

target_link_options(
    ariyan_shield
    PRIVATE
    -Wl,--gc-sections
    -Wl,--exclude-libs,ALL
    -Wl,-s
)

find_library(log-lib log)
target_link_libraries(ariyan_shield ${log-lib})
