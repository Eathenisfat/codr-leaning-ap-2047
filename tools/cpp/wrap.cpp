// Runs the learner's main and says what an exception was if nothing caught it, the way a desktop computer does.
#include <cstdio>
#include <cstdlib>
#include <cxxabi.h>
#include <exception>
#include <format>
#include <optional>
#include <print>
#include <regex>
#include <typeinfo>

#define CODR_READY template
#include "codr_ready.inc"

extern "C" int __real___main_void();
// The check of an exercise, when there is one.
extern "C" __attribute__((weak)) void codr_check();

static const char* thrown() {
    const std::type_info* t = abi::__cxa_current_exception_type();
    if (!t) return "something unknown";
    int status = 0;
    char* name = abi::__cxa_demangle(t->name(), nullptr, nullptr, &status);
    return name ? name : t->name();
}

extern "C" int __wrap___main_void() {
    try {
        int code = __real___main_void();
        if (codr_check) codr_check();
        return code;
    } catch (const std::exception& e) {
        std::fflush(stdout);
        std::fprintf(stderr, "Nothing caught an exception of type %s\n  what(): %s\n", thrown(), e.what());
    } catch (...) {
        std::fflush(stdout);
        std::fprintf(stderr, "Nothing caught an exception of type %s\n", thrown());
    }
    std::_Exit(134);
}

// Threads. There's only one real one here, so each thread runs to its end the moment it's made. Any program that
// joins its threads and locks what they share can run in that order; one where threads wait for each other can't.
#include <errno.h>
#include <pthread.h>
#include <time.h>

namespace {
struct Thread { void* result = nullptr; const void* own[64] = {}; };
Thread first;
Thread* now = &first;
void (*endings[64])(void*);
unsigned keys = 0;
[[noreturn]] void stop(const char* why) {
    std::fflush(stdout);
    std::fprintf(stderr, "Crashed: %s\n", why);
    std::_Exit(134);
}
}

extern "C" {
int pthread_create(pthread_t* t, const pthread_attr_t*, void* (*body)(void*), void* arg) {
    Thread* made = new Thread;
    Thread* before = now;
    now = made;
    *t = (pthread_t)made;
    made->result = body(arg);
    for (unsigned k = 0; k < keys; k++)
        if (const void* v = made->own[k]) { made->own[k] = nullptr; if (endings[k]) endings[k]((void*)v); }
    now = before;
    return 0;
}
int pthread_join(pthread_t t, void** result) { if (result) *result = ((Thread*)t)->result; return 0; }
int pthread_detach(pthread_t) { return 0; }
pthread_t pthread_self() { return (pthread_t)now; }
int pthread_key_create(pthread_key_t* k, void (*end)(void*)) { if (keys == 64) return EAGAIN; endings[keys] = end; *k = keys++; return 0; }
int pthread_key_delete(pthread_key_t) { return 0; }
int pthread_setspecific(pthread_key_t k, const void* v) { now->own[k] = v; return 0; }
void* pthread_getspecific(pthread_key_t k) { return (void*)now->own[k]; }
int pthread_cond_wait(pthread_cond_t*, pthread_mutex_t*) {
    stop("this waits for another thread for ever. In Codr a thread runs to its end before the next line, so two threads can't wait for each other.");
}
int pthread_cond_timedwait(pthread_cond_t*, pthread_mutex_t*, const timespec* until) { clock_nanosleep(CLOCK_REALTIME, TIMER_ABSTIME, until, nullptr); return ETIMEDOUT; }

// Things C++ doesn't allow, which -fsanitize looks out for
#define NOT_ALLOWED(name, why) void __ubsan_handle_##name##_minimal_abort() { stop(why); }
NOT_ALLOWED(type_mismatch, "used a null pointer")
void __ubsan_handle_missing_return_minimal() { stop("a function that should return something reached its end without a return"); }
NOT_ALLOWED(divrem_overflow, "divided a whole number by zero")
NOT_ALLOWED(add_overflow, "a sum got too big for its type (signed overflow)")
NOT_ALLOWED(sub_overflow, "a subtraction got too small for its type (signed overflow)")
NOT_ALLOWED(mul_overflow, "a multiplication got too big for its type (signed overflow)")
NOT_ALLOWED(negate_overflow, "a number got too big for its type (signed overflow)")
NOT_ALLOWED(shift_out_of_bounds, "shifted by a negative number, or by more bits than there are")
NOT_ALLOWED(out_of_bounds, "used an index outside an array")
void __ubsan_handle_builtin_unreachable_minimal() { stop("reached code that was promised never to run"); }
}
