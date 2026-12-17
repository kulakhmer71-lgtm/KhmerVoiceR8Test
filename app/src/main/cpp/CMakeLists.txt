cmake_minimum_required(VERSION 3.22.1)
project(khmer_tts_runtime LANGUAGES CXX)

# OpenFst's 1.8.4 release tag predates its CMake build system. Pin the
# upstream CMake-enabled source revision so Android builds real native targets.
include(FetchContent)
set(OPENFST_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(OPENFST_ENABLE_BIN OFF CACHE BOOL "" FORCE)
set(OPENFST_ENABLE_FAR ON CACHE BOOL "" FORCE)
set(OPENFST_ENABLE_INSTALL OFF CACHE BOOL "" FORCE)
set(OPENFST_ENABLE_COMPACT_FSTS ON CACHE BOOL "" FORCE)
FetchContent_Declare(
    openfst
    GIT_REPOSITORY https://github.com/google-research/openfst.git
    GIT_TAG a3ddf5795fc3a94846d764b8a17d5dc3a251e025
    GIT_SHALLOW FALSE
)
FetchContent_MakeAvailable(openfst)

add_library(khmer_tts_runtime SHARED
    khmer_tts_runtime.cpp
)

# OpenFst's CMake targets export their own include paths; these source roots
# cover the public headers used by the FAR reader across upstream layouts.
target_include_directories(khmer_tts_runtime SYSTEM PRIVATE
    "${openfst_SOURCE_DIR}"
    "${openfst_SOURCE_DIR}/openfst"
)

target_compile_features(khmer_tts_runtime PRIVATE cxx_std_17)
target_compile_options(khmer_tts_runtime PRIVATE
    -Wall
    -Wextra
    -Werror
)

# These are real CMake targets from the pinned upstream source, not -l flags.
# IMPORTANT: fst-types.cc contains self-registering FST factories (including
# VectorFst<StdArc>) used when FarReader loads embedded FAR entries. When fst is
# a static library, the linker may otherwise discard that object because no
# ordinary symbol reference pulls it in. Force-load the core FST archive so
# the registration constructors are retained in the Android shared library.
target_link_libraries(khmer_tts_runtime PRIVATE
    fstfar
    "-Wl,--whole-archive"
    fst
    "-Wl,--no-whole-archive"
)

find_library(android-log log)
if(android-log)
    target_link_libraries(khmer_tts_runtime PRIVATE ${android-log})
endif()
