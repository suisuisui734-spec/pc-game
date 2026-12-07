#include <jni.h>
#include <string>

extern "C" JNIEXPORT jstring JNICALL
Java_dev_pcgame_MainActivity_nativeEngineStatus(JNIEnv* env, jobject) {
    const std::string status =
        "PC Game native core loaded (ARM64 host)\n"
        "Custom x86/x86-64 interpreter: bring-up prototype\n"
        "Implemented: NOP, MOV, register XOR/MOV, ADD, SUB, CMP, JZ/JNZ, RET-stop, HLT\n"
        "Flags: CF, PF, ZF, SF, OF\n"
        "Not yet available: guest memory, full ISA, ARM64 JIT, Wine, DXVK";
    return env->NewStringUTF(status.c_str());
}
