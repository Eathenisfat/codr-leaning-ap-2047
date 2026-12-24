// Connects com.codr.app.run.LuauNative to codr::runScript.
#include <jni.h>

#include <atomic>
#include <string>
#include <vector>

#include "codr_luau.h"
#include "world.h"

namespace {

std::string toStd(JNIEnv* env, jstring s) {
    if (!s)
        return {};
    // Real UTF-8 (GetStringUTFChars gives "modified UTF-8", which breaks emoji).
    jclass strClass = env->GetObjectClass(s);
    jmethodID getBytes = env->GetMethodID(strClass, "getBytes", "(Ljava/lang/String;)[B");
    jstring enc = env->NewStringUTF("UTF-8");
    auto bytes = (jbyteArray)env->CallObjectMethod(s, getBytes, enc);
    jsize n = env->GetArrayLength(bytes);
    std::string out((size_t)n, '\0');
    if (n > 0)
        env->GetByteArrayRegion(bytes, 0, n, reinterpret_cast<jbyte*>(&out[0]));
    env->DeleteLocalRef(bytes);
    env->DeleteLocalRef(enc);
    env->DeleteLocalRef(strClass);
    return out;
}

// Builds a Java String from UTF-8 bytes safely (NewStringUTF rejects some valid UTF-8 such as emoji).
jstring toJava(JNIEnv* env, const std::string& s) {
    jbyteArray bytes = env->NewByteArray((jsize)s.size());
    env->SetByteArrayRegion(bytes, 0, (jsize)s.size(), reinterpret_cast<const jbyte*>(s.data()));
    jclass strClass = env->FindClass("java/lang/String");
    jmethodID ctor = env->GetMethodID(strClass, "<init>", "([BLjava/lang/String;)V");
    jstring enc = env->NewStringUTF("UTF-8");
    auto result = (jstring)env->NewObject(strClass, ctor, bytes, enc);
    env->DeleteLocalRef(bytes);
    env->DeleteLocalRef(enc);
    env->DeleteLocalRef(strClass);
    return result;
}

class JniHost : public codr::Host {
public:
    JniHost(JNIEnv* env, jobject host) : env(env), host(host) {
        jclass c = env->GetObjectClass(host);
        mOut = env->GetMethodID(c, "onOutput", "(ILjava/lang/String;)V");
        mPart = env->GetMethodID(c, "onPartUpdate", "(I[D)V");
        mRemove = env->GetMethodID(c, "onPartRemove", "(I)V");
        mPos = env->GetMethodID(c, "partTransform", "(I)[D");
        mPoll = env->GetMethodID(c, "pollTouches", "()[I");
        mChar = env->GetMethodID(c, "worldCommand", "(Ljava/lang/String;[D)[D");
        mEvents = env->GetMethodID(c, "pollEvents", "()[Ljava/lang/String;");
        mGui = env->GetMethodID(c, "onGui", "(Ljava/lang/String;Ljava/lang/String;)V");
        mStore = env->GetMethodID(c, "store", "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;");
        env->DeleteLocalRef(c);
    }

    void out(int kind, const std::string& text) override {
        jstring s = toJava(env, text);
        env->CallVoidMethod(host, mOut, (jint)kind, s);
        env->DeleteLocalRef(s);
        clearException();
    }

    void partUpdate(int id, const double* fields) override {
        jdoubleArray arr = env->NewDoubleArray(codr::PART_FIELDS);
        env->SetDoubleArrayRegion(arr, 0, codr::PART_FIELDS, fields);
        env->CallVoidMethod(host, mPart, (jint)id, arr);
        env->DeleteLocalRef(arr);
        clearException();
    }

    void partRemove(int id) override {
        env->CallVoidMethod(host, mRemove, (jint)id);
        clearException();
    }

    bool partTransform(int id, double* out) override {
        auto arr = (jdoubleArray)env->CallObjectMethod(host, mPos, (jint)id);
        if (clearException() || !arr)
            return false;
        env->GetDoubleArrayRegion(arr, 0, 12, out);
        env->DeleteLocalRef(arr);
        return true;
    }

    std::vector<int> pollTouches() override {
        auto arr = (jintArray)env->CallObjectMethod(host, mPoll);
        if (clearException() || !arr)
            return {};
        jsize n = env->GetArrayLength(arr);
        std::vector<int> out(n);
        if (n > 0)
            env->GetIntArrayRegion(arr, 0, n, reinterpret_cast<jint*>(out.data()));
        env->DeleteLocalRef(arr);
        return out;
    }

    std::vector<double> worldCommand(const std::string& cmd, const std::vector<double>& args) override {
        jstring jcmd = toJava(env, cmd);
        jdoubleArray jargs = env->NewDoubleArray((jsize)args.size());
        if (!args.empty())
            env->SetDoubleArrayRegion(jargs, 0, (jsize)args.size(), args.data());
        auto res = (jdoubleArray)env->CallObjectMethod(host, mChar, jcmd, jargs);
        env->DeleteLocalRef(jcmd);
        env->DeleteLocalRef(jargs);
        if (clearException() || !res)
            return {};
        jsize n = env->GetArrayLength(res);
        std::vector<double> out(n);
        if (n > 0)
            env->GetDoubleArrayRegion(res, 0, n, out.data());
        env->DeleteLocalRef(res);
        return out;
    }

    std::vector<std::string> pollEvents() override {
        auto arr = (jobjectArray)env->CallObjectMethod(host, mEvents);
        if (clearException() || !arr)
            return {};
        jsize n = env->GetArrayLength(arr);
        std::vector<std::string> out;
        for (jsize i = 0; i < n; i++) {
            auto s = (jstring)env->GetObjectArrayElement(arr, i);
            out.push_back(toStd(env, s));
            env->DeleteLocalRef(s);
        }
        env->DeleteLocalRef(arr);
        return out;
    }

    void gui(const std::string& cmd, const std::string& data) override {
        jstring a = toJava(env, cmd);
        jstring b = toJava(env, data);
        env->CallVoidMethod(host, mGui, a, b);
        env->DeleteLocalRef(a);
        env->DeleteLocalRef(b);
        clearException();
    }

    std::string store(const std::string& op, const std::string& name, const std::string& key, const std::string& value) override {
        jstring a = toJava(env, op), b = toJava(env, name), c = toJava(env, key), d = toJava(env, value);
        auto r = (jstring)env->CallObjectMethod(host, mStore, a, b, c, d);
        env->DeleteLocalRef(a); env->DeleteLocalRef(b); env->DeleteLocalRef(c); env->DeleteLocalRef(d);
        if (clearException() || !r)
            return "";
        std::string out = toStd(env, r);
        env->DeleteLocalRef(r);
        return out;
    }

private:
    bool clearException() {
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            return true;
        }
        return false;
    }

    JNIEnv* env;
    jobject host;
    jmethodID mOut, mPart, mRemove, mPos, mPoll, mChar, mEvents, mGui, mStore;
};

} // namespace

extern "C" {

JNIEXPORT jlong JNICALL Java_com_codr_app_run_LuauNative_newCancelToken(JNIEnv*, jclass) {
    return reinterpret_cast<jlong>(new std::atomic<bool>(false));
}

JNIEXPORT void JNICALL Java_com_codr_app_run_LuauNative_cancel(JNIEnv*, jclass, jlong token) {
    reinterpret_cast<std::atomic<bool>*>(token)->store(true);
}

JNIEXPORT void JNICALL Java_com_codr_app_run_LuauNative_freeCancelToken(JNIEnv*, jclass, jlong token) {
    delete reinterpret_cast<std::atomic<bool>*>(token);
}

JNIEXPORT jboolean JNICALL Java_com_codr_app_run_LuauNative_run(
    JNIEnv* env, jclass, jstring shim, jstring code, jint mode, jdouble budget, jlong token, jobject host, jstring project) {
    JniHost h(env, host);
    codr::RunOptions opts;
    opts.mode = mode & 15;
    opts.steps = (mode & 16) != 0;
    opts.budgetSeconds = budget;
    auto* cancel = reinterpret_cast<std::atomic<bool>*>(token);
    return codr::runScript(h, toStd(env, shim), toStd(env, code), opts, *cancel, toStd(env, project)) ? JNI_TRUE : JNI_FALSE;
}

// ---- com.codr.app.workspace.Physics ----

static codr::World* world(jlong h) { return reinterpret_cast<codr::World*>(h); }

static jdoubleArray doubles(JNIEnv* env, const std::vector<double>& v) {
    jdoubleArray arr = env->NewDoubleArray((jsize)v.size());
    if (arr && !v.empty())
        env->SetDoubleArrayRegion(arr, 0, (jsize)v.size(), v.data());
    return arr;
}

static jintArray ints(JNIEnv* env, const std::vector<int>& v) {
    jintArray arr = env->NewIntArray((jsize)v.size());
    if (arr && !v.empty())
        env->SetIntArrayRegion(arr, 0, (jsize)v.size(), reinterpret_cast<const jint*>(v.data()));
    return arr;
}

JNIEXPORT jlong JNICALL Java_com_codr_app_workspace_Physics_create(JNIEnv*, jclass) {
    return reinterpret_cast<jlong>(new codr::World());
}

JNIEXPORT void JNICALL Java_com_codr_app_workspace_Physics_destroy(JNIEnv*, jclass, jlong h) { delete world(h); }

JNIEXPORT void JNICALL Java_com_codr_app_workspace_Physics_setPart(JNIEnv* env, jclass, jlong h, jint id, jdoubleArray f) {
    std::vector<double> v(env->GetArrayLength(f));
    env->GetDoubleArrayRegion(f, 0, (jsize)v.size(), v.data());
    if (v.size() >= 23)
        world(h)->setPart(id, v.data(), (int)v.size());
}

JNIEXPORT void JNICALL Java_com_codr_app_workspace_Physics_removePart(JNIEnv*, jclass, jlong h, jint id) { world(h)->removePart(id); }

JNIEXPORT void JNICALL Java_com_codr_app_workspace_Physics_clear(JNIEnv*, jclass, jlong h) { world(h)->clear(); }

JNIEXPORT void JNICALL Java_com_codr_app_workspace_Physics_step(JNIEnv*, jclass, jlong h, jdouble dt) { world(h)->step(dt); }

JNIEXPORT jdoubleArray JNICALL Java_com_codr_app_workspace_Physics_transform(JNIEnv* env, jclass, jlong h, jint id) {
    std::vector<double> v(12);
    return world(h)->transform(id, v.data()) ? doubles(env, v) : nullptr;
}

JNIEXPORT jdoubleArray JNICALL Java_com_codr_app_workspace_Physics_moving(JNIEnv* env, jclass, jlong h) {
    std::vector<double> v;
    world(h)->moving(v);
    return doubles(env, v);
}

JNIEXPORT jintArray JNICALL Java_com_codr_app_workspace_Physics_pollTouches(JNIEnv* env, jclass, jlong h) {
    return ints(env, world(h)->pollTouches());
}

JNIEXPORT jdoubleArray JNICALL Java_com_codr_app_workspace_Physics_command(JNIEnv* env, jclass, jlong h, jstring name, jdoubleArray a) {
    std::vector<double> v(env->GetArrayLength(a));
    env->GetDoubleArrayRegion(a, 0, (jsize)v.size(), v.data());
    return doubles(env, world(h)->command(toStd(env, name), v));
}

JNIEXPORT jint JNICALL Java_com_codr_app_workspace_Physics_terrainVersion(JNIEnv*, jclass, jlong h) { return world(h)->terrainVersion(); }

JNIEXPORT jintArray JNICALL Java_com_codr_app_workspace_Physics_terrainChanges(JNIEnv* env, jclass, jlong h, jint since) {
    return ints(env, world(h)->terrainChanges(since));
}

JNIEXPORT jfloatArray JNICALL Java_com_codr_app_workspace_Physics_terrainMesh(JNIEnv* env, jclass, jlong h, jint chunk) {
    std::vector<float> v = world(h)->terrainMesh(chunk);
    jfloatArray arr = env->NewFloatArray((jsize)v.size());
    if (arr && !v.empty())
        env->SetFloatArrayRegion(arr, 0, (jsize)v.size(), v.data());
    return arr;
}

} // extern "C"
