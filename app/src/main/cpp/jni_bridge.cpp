#include <jni.h>
#include <string>

extern "C" JNIEXPORT jstring JNICALL
Java_dev_pcgame_MainActivity_nativeEngineStatus(JNIEnv* env, jobject) {
    const std::string status =
        "Native core loaded (ARM64 host)\n"
        "Custom x86/x86-64 interpreter: prototype\n"
        "Implemented: NOP, accumulator MOV/ADD, RET, HLT\n"
        "Wine / Windows runtime: not integrated";
    return env->NewStringUTF(status.c_str());
}
