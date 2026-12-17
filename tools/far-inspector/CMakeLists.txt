cmake_minimum_required(VERSION 3.22)
project(khm_r8_far_inspector LANGUAGES CXX)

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

add_executable(khm_r8_far_inspector far_inspector.cpp)
target_compile_features(khm_r8_far_inspector PRIVATE cxx_std_17)
target_compile_options(khm_r8_far_inspector PRIVATE -Wall -Wextra -Werror)
# This OpenFst revision uses the openfst/... header namespace at the repository root.
target_include_directories(khm_r8_far_inspector SYSTEM PRIVATE
    "${openfst_SOURCE_DIR}"
)
target_link_libraries(khm_r8_far_inspector PRIVATE fstfar fst)
