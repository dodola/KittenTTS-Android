cmake_minimum_required(VERSION 3.22.1)

project("espeak_jni")

# Find espeak-ng shared library in jniLibs
find_library(log-lib log)

# espeak-ng precompiled library (keep original filename libttsespeak.so to match SONAME)
add_library(ttsespeak SHARED IMPORTED)
set_target_properties(ttsespeak PROPERTIES
    IMPORTED_LOCATION "${CMAKE_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libttsespeak.so"
)

# JNI glue layer
add_library(
    espeak_jni
    SHARED
    espeak_jni.cpp
)

target_include_directories(espeak_jni PRIVATE
    ${CMAKE_SOURCE_DIR}/include
)

target_link_libraries(
    espeak_jni
    ttsespeak
    ${log-lib}
)
