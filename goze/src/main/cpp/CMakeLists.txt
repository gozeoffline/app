cmake_minimum_required(VERSION 3.22.1)
project(goze C CXX)

# Bu sürüme karşı yazılıp sınandı; yükseltirken goze_jni.cpp'yi yeniden derleyip dene.
set(LLAMA_COMMIT 0a59041a37667478c8dd35f5b37ed264455372ef)
# O commit'in GitHub arşivinin özeti: indirilen kaynak değişirse derleme durur.
set(LLAMA_SHA256 3bf15cc13e3aca95c80210bed96ca28aa3b52b5947d98343e639949b7b80591e)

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
FetchContent_Declare(llama URL https://github.com/ggml-org/llama.cpp/archive/${LLAMA_COMMIT}.tar.gz
    URL_HASH SHA256=${LLAMA_SHA256}
    INACTIVITY_TIMEOUT 60) # duran indirme sonsuza kadar beklemesin; CMake yeniden dener

# __FILE__ ve hata ayıklama kayıtları derleyen bilgisayarın klasör adlarını taşımasın (APK paylaşılıyor).
set(LLAMA_YOLLARI ${FETCHCONTENT_BASE_DIR}/llama-src ${CMAKE_BINARY_DIR}/_deps/llama-src)
if(FETCHCONTENT_SOURCE_DIR_LLAMA)
    list(APPEND LLAMA_YOLLARI ${FETCHCONTENT_SOURCE_DIR_LLAMA})
endif()
foreach(yol ${LLAMA_YOLLARI})
    add_compile_options(-ffile-prefix-map=${yol}=llama.cpp)
endforeach()
add_compile_options(-ffile-prefix-map=${CMAKE_CURRENT_SOURCE_DIR}=goze)

FetchContent_MakeAvailable(llama)

add_library(goze SHARED goze_jni.cpp)
target_link_libraries(goze PRIVATE llama)

if(NOT ANDROID) # yalnızca bilgisayarda sınama için
    find_package(JNI REQUIRED)
    target_include_directories(goze PRIVATE ${JNI_INCLUDE_DIRS})
endif()
