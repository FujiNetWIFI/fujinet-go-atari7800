# liba7800.so -- the desktop's session layer (staged into ../cpp-generated/a7800
# by tools/core/stage-core.sh) over libmame_fngo.so, MAME's Atari 7800 with the
# FujiNet cartridge (built by tools/mame/build-mame.sh), plus the Android files here that stand in for the
# desktop's SDL audio device, SDL gamepads and debugger, and draw the picture.

cmake_minimum_required(VERSION 3.22.1)
project(a7800 C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

# AGP's debug build is -O0 unless told otherwise, and an unoptimised core
# makes every timing measured on it worthless. Before any target.
add_compile_options($<IF:$<CONFIG:Debug>,-O2,-O3>)
add_link_options(-Wl,-z,max-page-size=16384 -Wl,--gc-sections)
add_compile_options(-ffunction-sections -fdata-sections -fvisibility=hidden)

set(GEN "${CMAKE_CURRENT_SOURCE_DIR}/../cpp-generated/a7800")
set(CORE "${GEN}/core")
if(NOT EXISTS "${GEN}/.source-info")
  message(FATAL_ERROR "${GEN} is not staged: run tools/core/stage-core.sh")
endif()
set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS "${GEN}/.source-info")

set(MAME_LIB "${CMAKE_CURRENT_SOURCE_DIR}/../mameLibs/${ANDROID_ABI}/libmame_fngo.so")
if(NOT EXISTS "${MAME_LIB}")
  message(FATAL_ERROR "${MAME_LIB} is not there: run tools/mame/build-mame.sh")
endif()
add_library(mame_fngo SHARED IMPORTED)
set_target_properties(mame_fngo PROPERTIES IMPORTED_LOCATION "${MAME_LIB}")

# ---- the desktop's list (core/CMakeLists.txt) less audio_sdl.c, the debugger
# and the Help. gamepad_sdl.c is compiled over compat/SDL3/.
set(SESSION "${CORE}/src")
find_package(oboe REQUIRED CONFIG)
add_library(a7800 SHARED
  "${CORE}/mame/MameHost.cpp"
  "${SESSION}/a78info.c" "${SESSION}/bindings.c" "${SESSION}/controls.c"
  "${SESSION}/fujinet_runtime.c" "${SESSION}/gamepad_sdl.c" "${SESSION}/hid_keys.c"
  "${SESSION}/input.cpp" "${SESSION}/media.c" "${SESSION}/pad_assign.c"
  "${SESSION}/paths.c" "${SESSION}/roms.c" "${SESSION}/session.cpp"
  "${SESSION}/settings.c" "${GEN}/generated/roms_embedded.c"
  android_pads.cpp audio_android.cpp debug_none.cpp display.cpp jni_bridge.cpp)
target_compile_definitions(a7800 PRIVATE _GNU_SOURCE _DEFAULT_SOURCE)
target_include_directories(a7800 PRIVATE
  "${CMAKE_CURRENT_SOURCE_DIR}" "${CMAKE_CURRENT_SOURCE_DIR}/audio"
  "${CMAKE_CURRENT_SOURCE_DIR}/compat" "${CORE}/include" "${CORE}/mame" "${SESSION}" "${GEN}/fngo")
target_link_libraries(a7800 PRIVATE
  mame_fngo oboe::oboe android log EGL GLESv2 dl m)
