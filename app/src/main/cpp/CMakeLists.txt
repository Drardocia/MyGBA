cmake_minimum_required(VERSION 3.22.1)
project(freegba C CXX)

set(MGBA_DIR ${CMAKE_CURRENT_SOURCE_DIR}/mgba)
if(NOT EXISTS ${MGBA_DIR}/CMakeLists.txt)
    message(FATAL_ERROR "mGBA source missing. Run ./setup_mgba.sh from the project root first.")
endif()

# Trimmed, GBA-only, static mGBA (no frontends, debuggers, scripting or optional libs).
foreach(opt BUILD_SHARED BUILD_QT BUILD_SDL BUILD_GL BUILD_GLES2 BUILD_GLES3 BUILD_LIBRETRO
        BUILD_PERF BUILD_TEST BUILD_SUITE BUILD_CINEMA BUILD_ROM_TEST BUILD_EXAMPLE BUILD_PYTHON
        M_CORE_GB USE_DEBUGGERS USE_GDB_STUB USE_EDITLINE USE_FFMPEG USE_PNG USE_LIBZIP USE_MINIZIP
        USE_SQLITE3 USE_ELF USE_LUA USE_LZMA USE_DISCORD_RPC ENABLE_SCRIPTING USE_EPOXY)
    set(${opt} OFF CACHE BOOL "" FORCE)
endforeach()
set(BUILD_STATIC ON CACHE BOOL "" FORCE)
set(M_CORE_GBA ON CACHE BOOL "" FORCE)
set(USE_ZLIB ON CACHE BOOL "" FORCE)
set(DISABLE_FRONTENDS ON CACHE BOOL "" FORCE)

set(CMAKE_POSITION_INDEPENDENT_CODE ON)
add_subdirectory(${MGBA_DIR} mgba EXCLUDE_FROM_ALL)

add_library(freegba SHARED native_bridge.cpp emu_core.cpp)
target_include_directories(freegba PRIVATE ${MGBA_DIR}/include ${MGBA_DIR}/src ${CMAKE_CURRENT_BINARY_DIR}/mgba/include)
target_link_libraries(freegba mgba log android z)
