cmake_minimum_required(VERSION 3.18)
project(notes_embedder C CXX)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

# See the note in the whisper module: static, so the two copies of ggml stay apart.
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
if(NOTES_ARM_ARCH)
  set(GGML_CPU_ARM_ARCH ${NOTES_ARM_ARCH} CACHE STRING "" FORCE)
endif()

include(FetchContent)
FetchContent_Declare(llama_cpp
  GIT_REPOSITORY https://github.com/ggml-org/llama.cpp
  GIT_TAG b7250
  GIT_SHALLOW TRUE)
FetchContent_MakeAvailable(llama_cpp)

add_library(notes_embedder SHARED embedder_jni.cpp)
target_link_libraries(notes_embedder PRIVATE llama)
target_compile_options(notes_embedder PRIVATE -fvisibility=hidden)
target_link_options(notes_embedder PRIVATE -Wl,--exclude-libs,ALL -Wl,-z,max-page-size=16384)
if(ANDROID)
  target_link_libraries(notes_embedder PRIVATE log)
endif()
