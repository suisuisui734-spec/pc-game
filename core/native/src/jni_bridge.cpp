#include <jni.h>
#include "pcgame/host_probe.hpp"

namespace {
jstring to_java_string(JNIEnv* env, const std::string& value) {
    return env->NewStringUTF(value.c_str());
}
}

extern "C" JNIEXPORT jstring JNICALL
Java_dev_pcgame_NativeBridge_nativeBuildInfo(JNIEnv* env, jobject) {
    return to_java_string(env, "PC Game native core / C++20 / JNI");
}

extern "C" JNIEXPORT jstring JNICALL
Java_dev_pcgame_NativeBridge_nativeHostAbi(JNIEnv* env, jobject) {
    return to_java_string(env, pcgame::host::abi());
}

extern "C" JNIEXPORT jboolean JNICALL
Java_dev_pcgame_NativeBridge_nativeHasVulkanLoader(JNIEnv*, jobject) {
    return pcgame::host::has_vulkan_loader() ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_dev_pcgame_NativeBridge_nativeVulkanDeviceSummary(JNIEnv* env, jobject) {
    return to_java_string(env, pcgame::host::vulkan_device_summary());
}
