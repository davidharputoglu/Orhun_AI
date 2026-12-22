cmake_minimum_required(VERSION 3.22.1)
project("orhun")

set(LLAMA_DIR ${CMAKE_CURRENT_SOURCE_DIR}/llama)
set(PREBUILT_DIR ${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI})

# Bibliothèques llama.cpp précompilées (voir app/src/main/jniLibs/<abi>/libllama.so).
add_library(llama SHARED IMPORTED)
set_target_properties(llama PROPERTIES IMPORTED_LOCATION ${PREBUILT_DIR}/libllama.so)
add_library(ggml SHARED IMPORTED)
set_target_properties(ggml PROPERTIES IMPORTED_LOCATION ${PREBUILT_DIR}/libggml.so)
add_library(ggml-base SHARED IMPORTED)
set_target_properties(ggml-base PROPERTIES IMPORTED_LOCATION ${PREBUILT_DIR}/libggml-base.so)
add_library(ggml-cpu SHARED IMPORTED)
set_target_properties(ggml-cpu PROPERTIES IMPORTED_LOCATION ${PREBUILT_DIR}/libggml-cpu.so)

add_library(orhun SHARED
    native-lib.cpp
    llm_jni.cpp
)

target_include_directories(orhun PRIVATE ${LLAMA_DIR}/include)

find_library(log-lib log)

target_link_libraries(orhun
    ${log-lib}
    llama
    ggml
    ggml-base
    ggml-cpu
)
