// Decompresses ZSTD chunks of Roblox binary place files (.rbxl). LZ4 is handled in Kotlin.
#include <jni.h>
#include <vector>

#define ZSTD_STATIC_LINKING_ONLY
#include "zstd/zstd.h"

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_codr_app_project_NativeZstd_decompress(JNIEnv* env, jclass, jbyteArray src, jint dstSize) {
    jsize n = env->GetArrayLength(src);
    std::vector<char> in((size_t)n);
    env->GetByteArrayRegion(src, 0, n, reinterpret_cast<jbyte*>(in.data()));
    std::vector<char> out((size_t)dstSize);
    size_t got = ZSTD_decompress(out.data(), out.size(), in.data(), in.size());
    if (ZSTD_isError(got) || got != (size_t)dstSize)
        return nullptr;
    jbyteArray result = env->NewByteArray(dstSize);
    env->SetByteArrayRegion(result, 0, dstSize, reinterpret_cast<const jbyte*>(out.data()));
    return result;
}
