// Connects com.codr.app.run.LuauNative to codr::runScript.
#include <jni.h>

#include <atomic>
#include <string>
#include <vector>

#include "codr_luau.h"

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
        mPos = env->GetMethodID(c, "partPosition", "(I)[D");
        mPoll = env->GetMethodID(c, "pollTouches", "()[I");
        mChar = env->GetMethodID(c, "charCommand", "(Ljava/lang/String;[D)[D");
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

    bool partPosition(int id, double& x, double& y, double& z) override {
        auto arr = (jdoubleArray)env->CallObjectMethod(host, mPos, (jint)id);
        if (clearException() || !arr)
            return false;
        jdouble v[3];
        env->GetDoubleArrayRegion(arr, 0, 3, v);
        env->DeleteLocalRef(arr);
        x = v[0];
        y = v[1];
        z = v[2];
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

    std::vector<double> charCommand(const std::string& cmd, const std::vector<double>& args) override {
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
    opts.mode = mode;
    opts.budgetSeconds = budget;
    auto* cancel = reinterpret_cast<std::atomic<bool>*>(token);
    return codr::runScript(h, toStd(env, shim), toStd(env, code), opts, *cancel, toStd(env, project)) ? JNI_TRUE : JNI_FALSE;
}

} // extern "C"
