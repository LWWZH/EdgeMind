# EdgeMind JNI library: libedgemind_llama.so
# Builds the pinned llama.cpp submodule (third_party/llama.cpp) plus our thin JNI wrapper.
# Future engines (audio.cpp, stable-diffusion.cpp) must each ship as a separate .so with
# ggml symbols hidden, because all of them vendor ggml and linked copies would collide.
cmake_minimum_required(VERSION 3.22)

project("edgemind_llama" VERSION 1.0.0 LANGUAGES C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED true)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED true)

if(DEFINED ANDROID_ABI)
    message(STATUS "Detected Android ABI: ${ANDROID_ABI}")
    if(ANDROID_ABI STREQUAL "arm64-v8a")
        set(GGML_SYSTEM_ARCH "ARM")
        set(GGML_CPU_KLEIDIAI OFF)
        set(GGML_OPENMP OFF)
    else()
        message(FATAL_ERROR "Unsupported ABI: ${ANDROID_ABI} (EdgeMind v1 targets arm64-v8a only)")
    endif()
endif()

# app/src/main/cpp -> repo root is four levels up; llama.cpp lives in third_party/.
set(LLAMA_SRC ${CMAKE_CURRENT_LIST_DIR}/../../../../third_party/llama.cpp)
add_subdirectory(${LLAMA_SRC} llama-build)

add_library(${CMAKE_PROJECT_NAME} SHARED
        jni_llama.cpp)

target_compile_definitions(${CMAKE_PROJECT_NAME} PRIVATE
        GGML_SYSTEM_ARCH=${GGML_SYSTEM_ARCH}
        GGML_CPU_KLEIDIAI=$<BOOL:${GGML_CPU_KLEIDIAI}>
        GGML_OPENMP=$<BOOL:${GGML_OPENMP}>
)

target_include_directories(${CMAKE_PROJECT_NAME} PRIVATE
        ${LLAMA_SRC}
        ${LLAMA_SRC}/common
        ${LLAMA_SRC}/include
        ${LLAMA_SRC}/ggml/include
        ${LLAMA_SRC}/ggml/src)

target_link_libraries(${CMAKE_PROJECT_NAME}
        llama
        llama-common
        mtmd
        android
        log)

# ---------------------------------------------------------------------------
# audio.cpp engine: libedgemind_audio.so (thin JNI wrapper) + libaudiocpp.so.
#
# audio.cpp is built as an isolated ExternalProject sub-build: it vendors its
# own ggml and defines its own CMake targets, which would collide with the
# llama.cpp targets above if added via add_subdirectory in this project.
# Upstream's `audiocpp` shared target already restricts its exports to
# audiocpp_* (src/capi/audiocpp.map + --exclude-libs,ALL), and our wrapper
# restricts its own surface the same way (jni_audio.map), so the two bundled
# ggml copies can never interpose each other in one process.
# ---------------------------------------------------------------------------
include(ExternalProject)

set(AUDIO_SRC ${CMAKE_CURRENT_LIST_DIR}/../../../../third_party/audio.cpp)
set(AUDIO_BUILD_DIR ${CMAKE_CURRENT_BINARY_DIR}/audio-build)
set(AUDIO_LIB_OUT ${CMAKE_LIBRARY_OUTPUT_DIRECTORY})
if(NOT AUDIO_LIB_OUT)
    set(AUDIO_LIB_OUT ${CMAKE_CURRENT_BINARY_DIR})
endif()

if(NOT ANDROID_PLATFORM)
    set(ANDROID_PLATFORM android-26)
endif()
set(AUDIO_TOOLCHAIN "")
if(DEFINED ANDROID_NDK AND ANDROID_NDK)
    set(AUDIO_TOOLCHAIN ${ANDROID_NDK}/build/cmake/android.toolchain.cmake)
elseif(DEFINED CMAKE_TOOLCHAIN_FILE AND CMAKE_TOOLCHAIN_FILE)
    set(AUDIO_TOOLCHAIN ${CMAKE_TOOLCHAIN_FILE})
endif()

ExternalProject_Add(audiocpp_ext
        SOURCE_DIR ${AUDIO_SRC}
        BINARY_DIR ${AUDIO_BUILD_DIR}
        CMAKE_GENERATOR "Ninja"
        CMAKE_ARGS
            -DCMAKE_TOOLCHAIN_FILE=${AUDIO_TOOLCHAIN}
            -DCMAKE_MAKE_PROGRAM=${CMAKE_MAKE_PROGRAM}
            -DANDROID_ABI=${ANDROID_ABI}
            -DANDROID_PLATFORM=${ANDROID_PLATFORM}
            -DCMAKE_BUILD_TYPE=Release
            # sentencepiece's protobuf-lite references __android_log_write on
            # Android; upstream does not link liblog for the shared C API lib.
            -DCMAKE_SHARED_LINKER_FLAGS=-llog
            -DAUDIOCPP_BUILD_C_API=ON
            -DAUDIOCPP_DEPLOYMENT_BUILD=ON
            -DAUDIOCPP_MODEL_SET=custom
            -DAUDIOCPP_MODELS=moonshine_asr,parakeet_tdt,pocket_tts_small
            -DENGINE_ENABLE_CUDA=OFF
            -DENGINE_ENABLE_HIP=OFF
            -DENGINE_ENABLE_VULKAN=OFF
            -DENGINE_ENABLE_WEBGPU=OFF
            -DENGINE_ENABLE_SYCL=OFF
            -DENGINE_ENABLE_METAL=OFF
            -DENGINE_ENABLE_NATIVE_CPU=OFF
            -DENGINE_ENABLE_OPENMP=OFF
            -DENGINE_ENABLE_LLAMAFILE=OFF
            -DENGINE_ENABLE_CUDA_GRAPHS=OFF
            -DENGINE_BUILD_EXAMPLES=OFF
            -DENGINE_BUILD_TESTS=OFF
            -DENGINE_BUILD_EXTENDED_TESTS=OFF
            -DENGINE_BUILD_MODEL_TESTS=OFF
            -DAUDIOCPP_STATIC_ESPEAK=OFF
            -DGGML_NATIVE=OFF
            -DGGML_BACKEND_DL=OFF
            -DGGML_OPENMP=OFF
        BUILD_COMMAND ${CMAKE_COMMAND} --build ${AUDIO_BUILD_DIR} --target audiocpp
        BUILD_BYPRODUCTS ${AUDIO_BUILD_DIR}/bin/libaudiocpp.so
        INSTALL_COMMAND "")

# Stage libaudiocpp.so next to our own .so (its SONAME is libaudiocpp.so).
# AGP packages everything staged in the CMake library output directory for
# this ABI, and legacy packaging extracts libaudiocpp.so beside
# libedgemind_audio.so so its DT_NEEDED resolves in-process.
add_custom_command(
        OUTPUT ${AUDIO_LIB_OUT}/libaudiocpp.so
        COMMAND ${CMAKE_COMMAND} -E copy_if_different
            ${AUDIO_BUILD_DIR}/bin/libaudiocpp.so ${AUDIO_LIB_OUT}/libaudiocpp.so
        DEPENDS audiocpp_ext
        COMMENT "Staging libaudiocpp.so for packaging")
add_custom_target(audiocpp_stage
        DEPENDS ${AUDIO_LIB_OUT}/libaudiocpp.so)

add_library(edgemind_audio SHARED
        jni_audio.cpp)
add_dependencies(edgemind_audio audiocpp_stage)
target_include_directories(edgemind_audio PRIVATE
        ${AUDIO_SRC}/include)
# Link the ExternalProject product by path (its SONAME is libaudiocpp.so, which
# becomes our DT_NEEDED); an IMPORTED target would need the file to exist at
# configure time.
target_link_libraries(edgemind_audio
        ${AUDIO_BUILD_DIR}/bin/libaudiocpp.so
        android
        log)
target_link_options(edgemind_audio PRIVATE
        -Wl,--version-script=${CMAKE_CURRENT_SOURCE_DIR}/jni_audio.map
        -Wl,--exclude-libs,ALL)
