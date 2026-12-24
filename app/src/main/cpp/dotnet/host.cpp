// Starts .NET inside this process, and hands C# programs to tools/csharp/Host.cs.
// Built into the app as libcodrnet.so, and on a computer as a program (tools/csharp/build.sh).
#include <dlfcn.h>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <fcntl.h>
#include <string>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>

using Say = void (*)(int kind, const char* text, int length);
using Run = int (*)(const char* code, const char* input, Say say);

static void* clr;
static void* host;
static unsigned domain;

template <typename F> static F find(const char* name) { return reinterpret_cast<F>(dlsym(clr, name)); }

static std::string core;

/** .NET looks for its core library beside libcoreclr.so, where an app can't put it. So it asks here for it. */
static bool probe(const char* path, void** data, int64_t* size) {
    if (std::string(path) != "System.Private.CoreLib.dll") return false;
    int fd = open(core.c_str(), O_RDONLY);
    struct stat st;
    if (fd < 0 || fstat(fd, &st)) return false;
    *data = mmap(nullptr, static_cast<size_t>(st.st_size), PROT_READ | PROT_WRITE, MAP_PRIVATE, fd, 0);
    *size = st.st_size;
    close(fd);
    return *data != MAP_FAILED;
}

/** host_runtime_contract.h of the .NET runtime. */
static struct {
    size_t size;
    void* context;
    size_t (*property)(const char*, char*, size_t, void*);
    bool (*bundle)(const char*, int64_t*, int64_t*, int64_t*);
    const void* (*pinvoke)(const char*, const char*);
    bool (*assembly)(const char*, void**, int64_t*);
} contract = {sizeof contract, nullptr, nullptr, nullptr, nullptr, probe};

/** [files]: every .dll, with ':' between them. [libs]: the folder with the native libraries. Gives 0, or what went wrong. */
static int startNet(const char* files, const char* libs, const char* home) {
    // W^X maps memory twice, which Android doesn't let apps do
    setenv("DOTNET_EnableWriteXorExecute", "0", 1);
    setenv("DOTNET_TieredCompilation", "1", 1);
    setenv("DOTNET_EnableDiagnostics", "0", 1);
    setenv("DOTNET_DefaultStackSize", "400000", 1);
    setenv("HOME", home, 1);
    setenv("TMPDIR", home, 1);
    std::string where = std::string(libs) + "/libcoreclr.so";
    clr = dlopen(where.c_str(), RTLD_NOW | RTLD_GLOBAL);
    if (!clr) clr = dlopen("libcoreclr.so", RTLD_NOW | RTLD_GLOBAL);
    if (!clr) { fprintf(stderr, "%s\n", dlerror()); return -1; }
    std::string all = files;
    size_t end = all.find("/System.Private.CoreLib.dll"), begin = all.rfind(':', end);
    core = all.substr(begin == std::string::npos ? 0 : begin + 1, end - (begin == std::string::npos ? 0 : begin + 1)) + "/System.Private.CoreLib.dll";
    char hooks[32];
    snprintf(hooks, sizeof hooks, "%p", static_cast<void*>(&contract));
    const char* keys[] = {"TRUSTED_PLATFORM_ASSEMBLIES", "NATIVE_DLL_SEARCH_DIRECTORIES", "APP_CONTEXT_BASE_DIRECTORY",
                          "System.Runtime.Serialization.EnableUnsafeBinaryFormatterSerialization", "System.Globalization.PredefinedCulturesOnly", "HOST_RUNTIME_CONTRACT"};
    const char* values[] = {files, libs, home, "false", "false", hooks};
    auto init = find<int (*)(const char*, const char*, int, const char**, const char**, void**, unsigned*)>("coreclr_initialize");
    return init(home, "codr", 6, keys, values, &host, &domain);
}

static void* managed(const char* method) {
    void* f = nullptr;
    auto make = find<int (*)(void*, unsigned, const char*, const char*, const char*, void**)>("coreclr_create_delegate");
    int e = make(host, domain, "CodrHost", "Codr.Host", method, &f);
    if (e < 0) fprintf(stderr, "%s: %x\n", method, e);
    return f;
}

#ifdef __ANDROID__
#include <jni.h>

static JavaVM* vm;
static jobject screen;
static jmethodID sayMethod;

/** Called on whichever thread is printing. */
static void sayToJava(int kind, const char* text, int length) {
    JNIEnv* env;
    bool attached = vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) == JNI_OK;
    if (!attached) vm->AttachCurrentThread(&env, nullptr);
    jbyteArray bytes = env->NewByteArray(length);
    env->SetByteArrayRegion(bytes, 0, length, reinterpret_cast<const jbyte*>(text));
    env->CallVoidMethod(screen, sayMethod, kind, bytes);
    env->DeleteLocalRef(bytes);
    if (!attached) vm->DetachCurrentThread();
}

extern "C" JNIEXPORT jint JNICALL
Java_com_codr_app_csharp_CSharpService_startNet(JNIEnv* env, jobject self, jstring files, jstring libs, jstring home) {
    env->GetJavaVM(&vm);
    screen = env->NewGlobalRef(self);
    sayMethod = env->GetMethodID(env->GetObjectClass(self), "say", "(I[B)V");
    const char* f = env->GetStringUTFChars(files, nullptr);
    const char* l = env->GetStringUTFChars(libs, nullptr);
    const char* h = env->GetStringUTFChars(home, nullptr);
    return startNet(f, l, h);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_codr_app_csharp_CSharpService_runNet(JNIEnv* env, jobject, jbyteArray code, jbyteArray input) {
    static Run run = reinterpret_cast<Run>(managed("Run"));
    if (!run) return -1;
    auto text = [&](jbyteArray a) {
        std::string s(env->GetArrayLength(a), 0);
        env->GetByteArrayRegion(a, 0, static_cast<jsize>(s.size()), reinterpret_cast<jbyte*>(&s[0]));
        return s;
    };
    return run(text(code).c_str(), text(input).c_str(), sayToJava);
}
#else
#include <dirent.h>
#include <fstream>
#include <iostream>
#include <iterator>
#include <unistd.h>

// host <.NET folder> <folder of Host.dll> exec program.dll args...     runs a .NET program (the C# compiler, to build Host.dll)
// host <.NET folder> <folder of Host.dll> run                         runs C# programs: "code length, input length\n" and both, again and again
int main(int argc, char** argv) {
    std::string files;
    for (const char* folder : {argv[1], argv[2]}) {
        DIR* d = opendir(folder);
        while (dirent* e = readdir(d)) {
            std::string n = e->d_name;
            if (n.size() > 4 && n.substr(n.size() - 4) == ".dll") files += std::string(folder) + "/" + n + ":";
        }
        closedir(d);
    }
    std::string home = "/tmp/";
    if (int e = startNet(files.c_str(), argv[1], home.c_str())) { fprintf(stderr, "start: %x\n", e); return 1; }
    if (std::string(argv[3]) == "exec") {
        unsigned code = 0;
        auto go = find<int (*)(void*, unsigned, int, const char**, const char*, unsigned*)>("coreclr_execute_assembly");
        int e = go(host, domain, argc - 5, const_cast<const char**>(argv + 5), argv[4], &code);
        if (e < 0) fprintf(stderr, "exec: %x\n", e);
        return static_cast<int>(code);
    }
    Run run = reinterpret_cast<Run>(managed("Run"));
    if (!run) return 1;
    size_t a, b;
    while (std::cin >> a >> b) {
        std::cin.get();
        std::string code(a, 0), input(b, 0);
        std::cin.read(&code[0], static_cast<long>(a));
        std::cin.read(&input[0], static_cast<long>(b));
        run(code.c_str(), input.c_str(), [](int kind, const char* text, int length) {
            printf("%d %d\n", kind, length);
            fwrite(text, 1, static_cast<size_t>(length), stdout);
            fflush(stdout);
        });
    }
    _exit(0);
}
#endif
