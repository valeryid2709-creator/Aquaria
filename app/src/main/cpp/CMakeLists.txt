cmake_minimum_required(VERSION 3.22.1)
project(house_scene_jni)
add_library(blood_scene STATIC IMPORTED)
set_target_properties(blood_scene PROPERTIES
    IMPORTED_LOCATION "\${CMAKE_CURRENT_LIST_DIR}/../jniLibs/arm64-v8a/libhouse_scene.a"
)
add_library(house_scene_jni SHARED native_bridge.cpp)
target_compile_features(house_scene_jni PRIVATE cxx_std_17)
target_link_libraries(house_scene_jni PRIVATE blood_scene log android)
