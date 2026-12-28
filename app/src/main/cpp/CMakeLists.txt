cmake_minimum_required(VERSION 3.22.1)
project(digger_android C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_C_EXTENSIONS ON)

set(DIGGER_DIR ${CMAKE_CURRENT_SOURCE_DIR}/digger)

add_library(digger SHARED
    # Exact upstream Digger Remastered C engine & assets (sobomax/digger)
    ${DIGGER_DIR}/main.c
    ${DIGGER_DIR}/digger.c
    ${DIGGER_DIR}/drawing.c
    ${DIGGER_DIR}/sprite.c
    ${DIGGER_DIR}/scores.c
    ${DIGGER_DIR}/record.c
    ${DIGGER_DIR}/edrf.c
    ${DIGGER_DIR}/edrf_feed.c
    ${DIGGER_DIR}/sound.c
    ${DIGGER_DIR}/sound_backend.c
    ${DIGGER_DIR}/newsnd.c
    ${DIGGER_DIR}/ini.c
    ${DIGGER_DIR}/input.c
    ${DIGGER_DIR}/monster.c
    ${DIGGER_DIR}/bags.c
    ${DIGGER_DIR}/alpha.c
    ${DIGGER_DIR}/vgagrafx.c
    ${DIGGER_DIR}/cgagrafx.c
    ${DIGGER_DIR}/title_gz.c
    ${DIGGER_DIR}/digger_math.c
    ${DIGGER_DIR}/monster_obj.c
    ${DIGGER_DIR}/digger_obj.c
    ${DIGGER_DIR}/bullet_obj.c
    ${DIGGER_DIR}/title_anim.c
    ${DIGGER_DIR}/keyboard.c
    ${DIGGER_DIR}/soundgen.c
    ${DIGGER_DIR}/spinlock.c
    ${DIGGER_DIR}/digger_log.c
    ${DIGGER_DIR}/game.c
    ${DIGGER_DIR}/fbsd_sup.c
    ${DIGGER_DIR}/netsim_friends.c
    ${DIGGER_DIR}/netsim_debug.c
    ${DIGGER_DIR}/netsim_game.c
    ${DIGGER_DIR}/netsim_stubs.c
    ${DIGGER_DIR}/state_hash.c
    ${DIGGER_DIR}/microsippy/src/external/mackron_md5/md5.c

    # Android native backend & JNI bridge
    ${CMAKE_CURRENT_SOURCE_DIR}/android_vid.c
    ${CMAKE_CURRENT_SOURCE_DIR}/android_snd.c
    ${CMAKE_CURRENT_SOURCE_DIR}/android_kbd.c
    ${CMAKE_CURRENT_SOURCE_DIR}/android_timer.c
    ${CMAKE_CURRENT_SOURCE_DIR}/android_jni.c
)

target_include_directories(digger PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${DIGGER_DIR}
)

target_compile_definitions(digger PRIVATE
    _ANDROID_DIGGER=1
    _SDL_SOUND=1
    LINUX=1
    _REENTRANT=1
)

target_compile_options(digger PRIVATE
    -O2
    -Wall
    -Wno-unused-function
    -Wno-unused-variable
)

find_library(log-lib log)
find_library(jnigraphics-lib jnigraphics)
find_library(z-lib z)
find_library(m-lib m)

target_link_libraries(digger
    ${log-lib}
    ${jnigraphics-lib}
    ${z-lib}
    ${m-lib}
)
