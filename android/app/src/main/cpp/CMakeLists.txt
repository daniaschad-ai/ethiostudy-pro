cmake_minimum_required(VERSION 3.31.6)
project("offline-engine" LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

include(FetchContent)
FetchContent_Declare(
    llama.cpp
    GIT_REPOSITORY https://github.com/ggerganov/llama.cpp.git
    GIT_TAG master
)
FetchContent_MakeAvailable(llama.cpp)
set(LLAMA_SRC ${llama.cpp_SOURCE_DIR})

add_library(offline-engine SHARED offline_engine.cpp)
target_include_directories(offline-engine PRIVATE
    ${LLAMA_SRC}/include
    ${LLAMA_SRC}/ggml/include
)
target_link_libraries(offline-engine PRIVATE llama android log)
