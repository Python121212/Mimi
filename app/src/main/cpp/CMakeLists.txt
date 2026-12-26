cmake_minimum_required(VERSION 3.22.1)
project(mimi_llama LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

find_library(log-lib log)

set(LLAMA_DIR "${CMAKE_CURRENT_SOURCE_DIR}/llama.cpp")
if(EXISTS "${LLAMA_DIR}/CMakeLists.txt")
    message(STATUS "Building with llama.cpp from ${LLAMA_DIR}")
    set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
    set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
    set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
    add_subdirectory(${LLAMA_DIR} ${CMAKE_CURRENT_BINARY_DIR}/llama_build)

    add_library(mimi_llama SHARED mimi_llama_jni.cpp)
    target_compile_definitions(mimi_llama PRIVATE MIMI_WITH_LLAMA_CPP=1)
    target_include_directories(mimi_llama PRIVATE
        ${LLAMA_DIR}/include
        ${LLAMA_DIR}/ggml/include
        ${LLAMA_DIR}/tools/mtmd
    )
    target_link_libraries(mimi_llama llama ggml ${log-lib})
else()
    message(STATUS "llama.cpp not found at ${LLAMA_DIR}; building mimi_llama stub")
    add_library(mimi_llama SHARED mimi_llama_jni.cpp)
    target_link_libraries(mimi_llama ${log-lib})
endif()
