cmake_minimum_required(VERSION 3.22.1)
project(khmer_tts_runtime LANGUAGES CXX)

# OpenFst supplies the standard FAR container reader. KHM's custom compact
# G2P FST and Phonetic Arts resources remain separate unsupported formats.
include(FetchContent)
set(OPENFST_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(OPENFST_ENABLE_BIN OFF CACHE BOOL "" FORCE)
set(OPENFST_ENABLE_FAR ON CACHE BOOL "" FORCE)
set(OPENFST_ENABLE_INSTALL OFF CACHE BOOL "" FORCE)
set(OPENFST_ENABLE_COMPACT_FSTS ON CACHE BOOL "" FORCE)
FetchContent_Declare(
    openfst
    GIT_REPOSITORY https://github.com/google-research/openfst.git
    GIT_TAG 1.8.4
    GIT_SHALLOW TRUE
)
FetchContent_MakeAvailable(openfst)

add_library(khmer_tts_runtime SHARED
    khmer_tts_runtime.cpp
)

# OpenFst's public headers live under src/include in its source tree.
# Treat third-party OpenFst headers as system headers so their own unused-parameter
# warnings do not become project errors under -Werror.
target_include_directories(khmer_tts_runtime SYSTEM PRIVATE
    "${openfst_SOURCE_DIR}/src/include"
)

target_compile_features(khmer_tts_runtime PRIVATE cxx_std_17)
target_compile_options(khmer_tts_runtime PRIVATE
    -Wall
    -Wextra
    -Werror
)

target_link_libraries(khmer_tts_runtime PRIVATE fstfar fst)

find_library(android-log log)
if(android-log)
    target_link_libraries(khmer_tts_runtime PRIVATE ${android-log})
endif()
