#include <jni.h>

#include <string>

extern "C" JNIEXPORT jstring JNICALL
Java_dev_pcgame_MainActivity_nativeEngineStatus(JNIEnv* env, jobject) {
    constexpr char kStatus[] =
        "PC Game native host: ARM64 Android\n"
        "Primary x86-64 engine: Box64 (ARM64 Dynarec build)\n"
        "Box64 source: pinned Nex64 revision\n"
        "Windows game support: not ready; Wine and graphics stack are not integrated";
    return env->NewStringUTF(kStatus);
}
