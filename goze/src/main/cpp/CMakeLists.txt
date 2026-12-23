cmake_minimum_required(VERSION 3.22.1)
project(goze C CXX)

# The app is written and tested against this version; when upgrading, rebuild and test goze_jni.cpp.
set(LLAMA_COMMIT 0a59041a37667478c8dd35f5b37ed264455372ef)
# Checksum of the GitHub archive of that commit: the build stops if the downloaded source changes.
set(LLAMA_SHA256 3bf15cc13e3aca95c80210bed96ca28aa3b52b5947d98343e639949b7b80591e)

# The fastest ggml-cpu variant for the processor is picked at run time (armv8.0 ... armv9.2). With a fixed -march the
# app would crash on old phones without dotprod.
set(BUILD_SHARED_LIBS ON)
set(GGML_BACKEND_DL ON)
set(GGML_CPU_ALL_VARIANTS ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(LLAMA_BUILD_COMMON OFF)
set(LLAMA_BUILD_TESTS OFF)
set(LLAMA_BUILD_TOOLS OFF)
set(LLAMA_BUILD_EXAMPLES OFF)
set(LLAMA_BUILD_SERVER OFF)
set(LLAMA_BUILD_APP OFF)
set(GGML_NATIVE OFF)
set(GGML_OPENMP OFF)

include(FetchContent)
FetchContent_Declare(llama URL https://github.com/ggml-org/llama.cpp/archive/${LLAMA_COMMIT}.tar.gz
    URL_HASH SHA256=${LLAMA_SHA256}
    INACTIVITY_TIMEOUT 60) # do not wait forever for a stalled download; CMake retries

# The git submodule third_party/llama.cpp is the same commit (scripts/verify-release.py checks it). When it is checked
# out (git submodule update --init), the build uses it and needs no network; otherwise CMake downloads the archive.
set(LLAMA_SUBMODULE ${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party/llama.cpp)
if(NOT FETCHCONTENT_SOURCE_DIR_LLAMA AND EXISTS ${LLAMA_SUBMODULE}/CMakeLists.txt)
    get_filename_component(LLAMA_SUBMODULE ${LLAMA_SUBMODULE} ABSOLUTE)
    set(FETCHCONTENT_SOURCE_DIR_LLAMA ${LLAMA_SUBMODULE})
endif()

# Keep folder names of the build computer out of __FILE__ and debug records (the APK is shared).
set(LLAMA_PATHS ${FETCHCONTENT_BASE_DIR}/llama-src ${CMAKE_BINARY_DIR}/_deps/llama-src)
if(FETCHCONTENT_SOURCE_DIR_LLAMA)
    list(APPEND LLAMA_PATHS ${FETCHCONTENT_SOURCE_DIR_LLAMA})
endif()
foreach(path ${LLAMA_PATHS})
    add_compile_options(-ffile-prefix-map=${path}=llama.cpp)
endforeach()
add_compile_options(-ffile-prefix-map=${CMAKE_CURRENT_SOURCE_DIR}=goze)
# Reproducible build: the linker computes the GNU build-id from the unstripped library, whose debug records hold the
# build and NDK folders, so two computers gave the same stripped libraries with different build-ids. Comes after the
# NDK's --build-id=sha1 on the link line, so it wins.
add_link_options(-Wl,--build-id=none)

# Reproducible build: ggml writes `git rev-parse --short HEAD` of its source folder into libggml-base.so. That is the
# submodule commit when the submodule is checked out, the Goze commit when the archive was unpacked inside this
# repository, and nothing elsewhere. With GIT_DIR pointing nowhere git fails the same way everywhere ("unknown");
# the llama.cpp commit is LLAMA_COMMIT above.
set(ENV{GIT_DIR} ${CMAKE_BINARY_DIR}/no-git)
FetchContent_MakeAvailable(llama)
unset(ENV{GIT_DIR})

add_library(goze SHARED goze_jni.cpp)
target_link_libraries(goze PRIVATE llama)

if(NOT ANDROID) # only for tests on a computer
    find_package(JNI REQUIRED)
    target_include_directories(goze PRIVATE ${JNI_INCLUDE_DIRS})
endif()
