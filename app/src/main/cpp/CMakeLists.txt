cmake_minimum_required(VERSION 3.22.1)
project(aerobridge C)

add_library(aerobridge SHARED
        aero_bridge.c)

find_library(log-lib log)
find_library(android-lib android)

target_link_libraries(aerobridge
        ${log-lib}
        ${android-lib})
