cmake_minimum_required(VERSION 3.22.1)
project(snakeaudio_native LANGUAGES C CXX)

set(ALSOFT_UTILS OFF CACHE BOOL "" FORCE)
set(ALSOFT_EXAMPLES OFF CACHE BOOL "" FORCE)
set(ALSOFT_TESTS OFF CACHE BOOL "" FORCE)
set(ALSOFT_BACKEND_OPENSL ON CACHE BOOL "" FORCE)
set(ALSOFT_REQUIRE_OPENSL ON CACHE BOOL "" FORCE)
set(ALSOFT_BACKEND_OBOE OFF CACHE BOOL "" FORCE)
set(ALSOFT_BACKEND_WAVE OFF CACHE BOOL "" FORCE)
set(ALSOFT_EMBED_HRTF_DATA ON CACHE BOOL "" FORCE)
set(ALSOFT_INSTALL OFF CACHE BOOL "" FORCE)
set(ALSOFT_UPDATE_BUILD_VERSION OFF CACHE BOOL "" FORCE)

add_subdirectory(third_party/openal-soft openal-soft-build EXCLUDE_FROM_ALL)

add_library(snakeaudio_native SHARED SnakeAudioNative.cpp)

target_compile_features(snakeaudio_native PRIVATE cxx_std_17)
target_include_directories(snakeaudio_native PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}/third_party/openal-soft/include
)
target_link_libraries(snakeaudio_native PRIVATE OpenAL log android)

# OpenAL Soft uses its embedded HRTF dataset, so no runtime asset download is required.
target_compile_definitions(snakeaudio_native PRIVATE SNAKEAUDIO_OPENAL_HRTF=1)
