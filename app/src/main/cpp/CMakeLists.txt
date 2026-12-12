cmake_minimum_required(VERSION 3.22.1)
project(khmer_tts_runtime LANGUAGES CXX)

add_library(khmer_tts_runtime SHARED
    khmer_tts_runtime.cpp
)

target_compile_features(khmer_tts_runtime PRIVATE cxx_std_17)
target_compile_options(khmer_tts_runtime PRIVATE
    -Wall
    -Wextra
    -Werror
)

find_library(android-log log)
if(android-log)
    target_link_libraries(khmer_tts_runtime PRIVATE ${android-log})
endif()
