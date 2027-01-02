#include <jni.h>
#include <cstdint>

struct PlayerState { float x; float z; float yaw; float pitch; };
extern "C" int32_t scene_init(PlayerState* state);
extern "C" int32_t scene_update(PlayerState* state, float forward, float strafe,
                                float look_x, float look_y, float delta_seconds);

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_growstudio_house_NativeScene_createState(JNIEnv* env, jobject) {
    PlayerState state{};
    scene_init(&state);
    jfloat values[4] = {state.x, state.z, state.yaw, state.pitch};
    jfloatArray result = env->NewFloatArray(4);
    env->SetFloatArrayRegion(result, 0, 4, values);
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_com_growstudio_house_NativeScene_step(JNIEnv* env, jobject, jfloatArray input,
                                            jfloat forward, jfloat strafe,
                                            jfloat look_x, jfloat look_y, jfloat dt) {
    if (input == nullptr || env->GetArrayLength(input) < 4) return;
    jfloat values[4];
    env->GetFloatArrayRegion(input, 0, 4, values);
    PlayerState state{values[0], values[1], values[2], values[3]};
    scene_update(&state, forward, strafe, look_x, look_y, dt);
    values[0] = state.x; values[1] = state.z; values[2] = state.yaw; values[3] = state.pitch;
    env->SetFloatArrayRegion(input, 0, 4, values);
}
