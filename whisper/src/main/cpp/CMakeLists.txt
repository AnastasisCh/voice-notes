cmake_minimum_required(VERSION 3.18)
project(notes_whisper C CXX)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

# Everything is linked statically into one .so, so this copy of ggml can never clash
# with the copy that the embedder module links.
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)
if(NOTES_ARM_ARCH)
  set(GGML_CPU_ARM_ARCH ${NOTES_ARM_ARCH} CACHE STRING "" FORCE)
endif()

include(FetchContent)
FetchContent_Declare(whisper_cpp
  GIT_REPOSITORY https://github.com/ggml-org/whisper.cpp
  GIT_TAG v1.9.6
  GIT_SHALLOW TRUE)
FetchContent_MakeAvailable(whisper_cpp)

add_library(notes_whisper SHARED whisper_jni.cpp)
target_link_libraries(notes_whisper PRIVATE whisper)
target_compile_options(notes_whisper PRIVATE -fvisibility=hidden)
target_link_options(notes_whisper PRIVATE -Wl,--exclude-libs,ALL -Wl,-z,max-page-size=16384)
if(ANDROID)
  target_link_libraries(notes_whisper PRIVATE log)
endif()
