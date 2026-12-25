// The game screen for programs that run as part of an Android process (Python, Java and C#): OpenGL ES on a Surface
// that the app sends over. On a computer there's no screen: the picture stays in memory, for tests.
#include "platforms/codr_host.h"
#include <EGL/egl.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <unistd.h>
#ifdef __ANDROID__
#include <android/native_window_jni.h>
#endif

#define API __attribute__((visibility("default")))
void CodrQuiet(bool quiet);
typedef void (*Teller)(const char *line);

static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t arrived;
static HostInput queue[256];
static int from = 0, count = 0;
static Teller teller = NULL;
static char script[8192];
static EGLNativeWindowType window, drawing;   // the app's newest screen, and the one there's a surface for
static int width, height;
static EGLDisplay display;
static EGLContext context;
static EGLConfig config;
static EGLSurface surface = EGL_NO_SURFACE;
static double held = 0;   // no time goes by for a game in the background
static bool open = false, hurry = false;

API void CodrTeller(Teller t) { teller = t; }
API void CodrPlay(const char *text) { snprintf(script, sizeof(script), "%s", text? text : ""); }
API void CodrEvent(int type, int id, float x, float y)
{
    pthread_mutex_lock(&lock);
    if (type == EV_MOVE && count && queue[(from + count - 1)%256].type == EV_MOVE && queue[(from + count - 1)%256].id == id) count--;
    if (count < 256) queue[(from + count++)%256] = (HostInput){ type, id, x, y };
    pthread_mutex_unlock(&lock);
}

bool HostNext(HostInput *event)
{
    pthread_mutex_lock(&lock);
    bool any = count > 0;
    if (any) { *event = queue[from]; from = (from + 1)%256; count--; }
    pthread_mutex_unlock(&lock);
    return any;
}

void HostTell(const char *line)
{
    if (teller) teller(line);
    else if (!strncmp(line, "say ", 4))
    {
        const char *file = getenv("CODR_SAY");   // for tests: where what the player found goes
        FILE *f = file? fopen(file, "a") : stdout;
        if (f) fputs(line + 4, f);
        if (f && file) fclose(f); else fflush(stdout);
    }
}

void HostStop(const char *why)
{
    char line[400];
    snprintf(line, sizeof(line), "stop %s", why);
    HostTell(line);
    if (!teller) { fflush(stdout); fprintf(stderr, "%s\n", why); _exit(1); }
    while (true) HostWait(1);   // the app ends this process
}

void HostScript(char *to, int most)
{
    const char *file = getenv("CODR_PLAY");
    FILE *f = file? fopen(file, "r") : NULL;
    if (f) { size_t n = fread(script, 1, sizeof(script) - 1, f); script[n] = 0; fclose(f); }
    snprintf(to, most, "%s", script);
    hurry = to[0] != 0;
}

double HostClock(void)
{
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return t.tv_sec + t.tv_nsec*1e-9 - held;
}

void HostWait(double seconds)
{
    struct timespec t = { (time_t)seconds, (long)((seconds - (time_t)seconds)*1e9) };
    while (nanosleep(&t, &t) == -1);
}

void *HostGl(const char *name) { return (void *)eglGetProcAddress(name); }

#ifdef __ANDROID__
// Waits until the app has a screen (it hasn't while it's in the background), and draws on it from then on
static void Attach(void)
{
    pthread_mutex_lock(&lock);
    if (!window)
    {
        double since = HostClock();
        if (open) CodrQuiet(true);
        while (!window) pthread_cond_wait(&arrived, &lock);
        if (open) CodrQuiet(false);
        held += HostClock() - since;
    }
    EGLNativeWindowType now = window;
    if (now != drawing) ANativeWindow_acquire(now);
    pthread_mutex_unlock(&lock);
    if (now == drawing) return;
    eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    if (surface != EGL_NO_SURFACE) eglDestroySurface(display, surface);
    if (drawing) ANativeWindow_release(drawing);
    drawing = now;
    EGLint format;
    eglGetConfigAttrib(display, config, EGL_NATIVE_VISUAL_ID, &format);
    if (width <= 0) width = ANativeWindow_getWidth(now);
    if (height <= 0) height = ANativeWindow_getHeight(now);
    ANativeWindow_setBuffersGeometry(now, width, height, format);
    surface = eglCreateWindowSurface(display, config, now, NULL);
    eglMakeCurrent(display, surface, surface, context);
    eglSwapInterval(display, hurry? 0 : 1);
}

JNIEXPORT void JNICALL Java_com_codr_app_run_GameLink_surface(JNIEnv *env, jclass c, jobject s)
{
    ANativeWindow *w = s? ANativeWindow_fromSurface(env, s) : NULL;
    pthread_mutex_lock(&lock);
    ANativeWindow *old = window;
    window = w;
    pthread_cond_broadcast(&arrived);
    pthread_mutex_unlock(&lock);
    if (old) ANativeWindow_release(old);
}
JNIEXPORT void JNICALL Java_com_codr_app_run_GameLink_event(JNIEnv *env, jclass c, jint type, jint id, jfloat x, jfloat y) { CodrEvent(type, id, x, y); }
JNIEXPORT void JNICALL Java_com_codr_app_run_GameLink_play(JNIEnv *env, jclass c, jstring text, jstring folder)
{
    const char *where = (*env)->GetStringUTFChars(env, folder, NULL);
    chdir(where);
    (*env)->ReleaseStringUTFChars(env, folder, where);
    const char *t = (*env)->GetStringUTFChars(env, text, NULL);
    CodrPlay(t);
    (*env)->ReleaseStringUTFChars(env, text, t);
}

static JavaVM *vm;
static jclass linkClass;
static jmethodID told;
static void TellApp(const char *line)
{
    JNIEnv *env;
    bool here = (*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_6) == JNI_OK;
    if (!here && (*vm)->AttachCurrentThread(vm, &env, NULL) != JNI_OK) return;
    // text from a program can be anything, and NewStringUTF stops the process for bytes that aren't right
    jbyteArray b = (*env)->NewByteArray(env, (jsize)strlen(line));
    if (b)
    {
        (*env)->SetByteArrayRegion(env, b, 0, (jsize)strlen(line), (const jbyte *)line);
        (*env)->CallStaticVoidMethod(env, linkClass, told, b);
        (*env)->DeleteLocalRef(env, b);
    }
    if (!here) (*vm)->DetachCurrentThread(vm);
}
JNIEXPORT void JNICALL Java_com_codr_app_run_GameLink_listen(JNIEnv *env, jclass c)
{
    (*env)->GetJavaVM(env, &vm);
    linkClass = (*env)->NewGlobalRef(env, c);
    told = (*env)->GetStaticMethodID(env, c, "told", "([B)V");
    teller = TellApp;
}
#else
static void Attach(void)
{
    if (surface != EGL_NO_SURFACE) return;
    if (width <= 0) width = 800;
    if (height <= 0) height = 450;
    EGLint size[] = { EGL_WIDTH, width, EGL_HEIGHT, height, EGL_NONE };
    surface = eglCreatePbufferSurface(display, config, size);
    eglMakeCurrent(display, surface, surface, context);
}
#endif

bool HostOpen(int *w, int *h, bool smooth)
{
    width = *w; height = *h;
    display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (!eglInitialize(display, NULL, NULL)) return false;
    EGLint want[] = { EGL_RENDERABLE_TYPE, 0x40 /* ES 3 */, EGL_SURFACE_TYPE,
#ifdef __ANDROID__
        EGL_WINDOW_BIT,
#else
        EGL_PBUFFER_BIT,
#endif
        EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_DEPTH_SIZE, 24, EGL_SAMPLE_BUFFERS, smooth, EGL_SAMPLES, smooth? 4 : 0, EGL_NONE };
    EGLint found = 0;
    if ((!eglChooseConfig(display, want, &config, 1, &found) || !found) && smooth) { want[13] = want[15] = 0; eglChooseConfig(display, want, &config, 1, &found); }
    if (!found) return false;
    eglBindAPI(EGL_OPENGL_ES_API);
    const EGLint three[] = { EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE };
    context = eglCreateContext(display, config, EGL_NO_CONTEXT, three);
    if (context == EGL_NO_CONTEXT) return false;
    Attach();
    *w = width; *h = height;
    return open = surface != EGL_NO_SURFACE;
}

void HostShow(bool fast)
{
    static int n = 0;
    if (fast && ++n % 4) return;   // a test is quicker when not every picture gets shown
    eglSwapBuffers(display, surface);
    Attach();
}

void HostShut(void)
{
    if (!open) return;
    open = false;
    eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    eglDestroySurface(display, surface);
    eglDestroyContext(display, context);
    surface = EGL_NO_SURFACE;
#ifdef __ANDROID__
    if (drawing) ANativeWindow_release(drawing);
#endif
    drawing = 0;
}
