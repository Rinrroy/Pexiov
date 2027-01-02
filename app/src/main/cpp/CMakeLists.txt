cmake_minimum_required(VERSION 3.22)
project(pexiov_mt LANGUAGES C CXX)
include(FetchContent)

# Pull only build-time sources. No model files are part of the native target.
if(NOT LLAMA_ARCHIVE)
    set(LLAMA_ARCHIVE
        https://files.pythonhosted.org/packages/6c/50/e3eba8a25c3927659da15d80bdc3f5ce8692f4f7cda16eeabde5185e1164/llama_cpp_python-0.3.38.tar.gz
        https://mirrors.aliyun.com/pypi/packages/6c/50/e3eba8a25c3927659da15d80bdc3f5ce8692f4f7cda16eeabde5185e1164/llama_cpp_python-0.3.38.tar.gz)
endif()
FetchContent_Declare(llama_src
    URL ${LLAMA_ARCHIVE}
    URL_HASH SHA256=0570c9736b5e2a239b651da18687238eeba7fc2369dcdfd8cbb009dc1321e23f
    TLS_VERIFY ON
    SOURCE_SUBDIR vendor/llama.cpp)
foreach(opt BUILD_SHARED_LIBS LLAMA_BUILD_COMMON LLAMA_BUILD_TOOLS LLAMA_BUILD_TESTS
            LLAMA_BUILD_EXAMPLES LLAMA_BUILD_SERVER GGML_OPENMP GGML_NATIVE GGML_LLAMAFILE)
    set(${opt} OFF CACHE BOOL "" FORCE)
endforeach()
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(GGML_CPU_ARM_ARCH armv8-a CACHE STRING "" FORCE)
FetchContent_MakeAvailable(llama_src)
add_library(offline_mt SHARED offline_mt.cpp)
target_compile_features(offline_mt PRIVATE cxx_std_17)
target_link_libraries(offline_mt PRIVATE llama log android)
target_link_options(offline_mt PRIVATE -Wl,-z,max-page-size=16384,--exclude-libs,ALL)
