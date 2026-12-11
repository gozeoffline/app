cmake_minimum_required(VERSION 3.22.1)
project(goze C CXX)

# Bu sürüme karşı yazılıp sınandı; yükseltirken goze_jni.cpp'yi yeniden derleyip dene.
set(LLAMA_COMMIT 0a59041a37667478c8dd35f5b37ed264455372ef)

# İşlemciye göre en hızlı ggml-cpu sürümü çalışma anında seçilir (armv8.0 ... armv9.2).
# Sabit -march verilseydi dotprod'suz eski telefonlarda uygulama çökerdi.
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
FetchContent_Declare(llama URL https://github.com/ggml-org/llama.cpp/archive/${LLAMA_COMMIT}.tar.gz)
FetchContent_MakeAvailable(llama)

add_library(goze SHARED goze_jni.cpp)
target_link_libraries(goze PRIVATE llama)

if(NOT ANDROID) # yalnızca bilgisayarda sınama için
    find_package(JNI REQUIRED)
    target_include_directories(goze PRIVATE ${JNI_INCLUDE_DIRS})
endif()
