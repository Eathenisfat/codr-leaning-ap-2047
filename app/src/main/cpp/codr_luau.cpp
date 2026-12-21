#include "codr_luau.h"

#include "lua.h"
#include "lualib.h"
#include "luacode.h"

#include <chrono>
#include <cstdlib>
#include <cstring>
#include <thread>

namespace codr {
namespace {

using Clock = std::chrono::steady_clock;

struct Context {
    Host* host = nullptr;
    std::atomic<bool>* cancel = nullptr;
    RunOptions options;
    Clock::time_point start;
    Clock::time_point deadline;
    bool killed = false;          // set once a timeout fired, stays set
    const char* killReason = nullptr;
    size_t allocated = 0;
};

Context* ctxOf(lua_State* L) {
    return static_cast<Context*>(lua_callbacks(L)->userdata);
}

void resetBudget(Context* ctx) {
    ctx->deadline = Clock::now() + std::chrono::milliseconds((long long)(ctx->options.budgetSeconds * 1000));
}

void* limitedAlloc(void* ud, void* ptr, size_t osize, size_t nsize) {
    auto* ctx = static_cast<Context*>(ud);
    if (nsize == 0) {
        ctx->allocated -= osize;
        free(ptr);
        return nullptr;
    }
    if (nsize > osize && ctx->allocated + (nsize - osize) > ctx->options.memoryLimit)
        return nullptr; // Luau turns this into "not enough memory"
    void* p = realloc(ptr, nsize);
    if (p)
        ctx->allocated = ctx->allocated - osize + nsize;
    return p;
}

void onInterrupt(lua_State* L, int gc) {
    if (gc >= 0)
        return;
    Context* ctx = ctxOf(L);
    if (!ctx->killed) {
        if (ctx->cancel->load()) {
            ctx->killed = true;
            ctx->killReason = "Script stopped";
        } else if (Clock::now() > ctx->deadline) {
            ctx->killed = true;
            ctx->killReason = "Script timeout: exhausted allowed execution time (did you forget a task.wait() in a loop?)";
        }
    }
    if (ctx->killed) {
        lua_rawcheckstack(L, 1);
        luaL_error(L, "%s", ctx->killReason);
    }
}

// ---- native functions used by shim.luau -------------------------------------------------

int n_out(lua_State* L) {
    int kind = luaL_checkinteger(L, 1);
    size_t len = 0;
    const char* s = luaL_checklstring(L, 2, &len);
    ctxOf(L)->host->out(kind, std::string(s, len));
    return 0;
}

int n_clock(lua_State* L) {
    Context* ctx = ctxOf(L);
    double t = std::chrono::duration<double>(Clock::now() - ctx->start).count();
    lua_pushnumber(L, t);
    return 1;
}

int n_sleep(lua_State* L) {
    Context* ctx = ctxOf(L);
    double secs = luaL_optnumber(L, 1, 0);
    if (secs > 0) {
        auto until = Clock::now() + std::chrono::microseconds((long long)(secs * 1e6));
        while (Clock::now() < until) {
            if (ctx->cancel->load())
                break;
            auto left = until - Clock::now();
            auto slice = std::chrono::milliseconds(5);
            std::this_thread::sleep_for(left < slice ? left : slice);
        }
    }
    if (ctx->cancel->load() && !ctx->killed) {
        ctx->killed = true;
        ctx->killReason = "Script stopped";
    }
    if (ctx->killed)
        luaL_error(L, "%s", ctx->killReason);
    resetBudget(ctx);
    return 0;
}

int n_mode(lua_State* L) {
    int m = ctxOf(L)->options.mode;
    lua_pushstring(L, m == MODE_PLAY ? "play" : m == MODE_3D ? "3d" : "text");
    return 1;
}

int n_char(lua_State* L) {
    std::string cmd = luaL_checkstring(L, 1);
    int top = lua_gettop(L);
    std::vector<double> args;
    for (int i = 2; i <= top; i++)
        args.push_back(luaL_checknumber(L, i));
    std::vector<double> out = ctxOf(L)->host->charCommand(cmd, args);
    lua_createtable(L, (int)out.size(), 0);
    for (size_t i = 0; i < out.size(); i++) {
        lua_pushnumber(L, out[i]);
        lua_rawseti(L, -2, (int)i + 1);
    }
    return 1;
}

int n_part(lua_State* L) {
    int id = luaL_checkinteger(L, 1);
    double f[PART_FIELDS];
    for (int i = 0; i < PART_FIELDS; i++)
        f[i] = luaL_optnumber(L, i + 2, 0);
    ctxOf(L)->host->partUpdate(id, f);
    return 0;
}

int n_partdel(lua_State* L) {
    ctxOf(L)->host->partRemove(luaL_checkinteger(L, 1));
    return 0;
}

int n_partpos(lua_State* L) {
    double x, y, z;
    if (!ctxOf(L)->host->partPosition(luaL_checkinteger(L, 1), x, y, z))
        return 0;
    lua_pushnumber(L, x);
    lua_pushnumber(L, y);
    lua_pushnumber(L, z);
    return 3;
}

int n_poll(lua_State* L) {
    std::vector<int> pairs = ctxOf(L)->host->pollTouches();
    lua_createtable(L, (int)pairs.size(), 0);
    for (size_t i = 0; i < pairs.size(); i++) {
        lua_pushinteger(L, pairs[i]);
        lua_rawseti(L, -2, (int)i + 1);
    }
    return 1;
}

void reg(lua_State* L, const char* name, lua_CFunction fn) {
    lua_pushcfunction(L, fn, name);
    lua_setglobal(L, name);
}

// Compiles and pushes a chunk. On failure pushes the error message and returns false.
bool loadChunk(lua_State* L, const std::string& src, const char* chunkname, int optLevel) {
    size_t bcSize = 0;
    lua_CompileOptions opts = {};
    // Level 0 keeps the compiler from inlining builtins like typeof, which the runtime overrides.
    opts.optimizationLevel = optLevel;
    opts.debugLevel = 1;
    char* bc = luau_compile(src.data(), src.size(), &opts, &bcSize);
    int status = luau_load(L, chunkname, bc, bcSize, 0);
    free(bc);
    return status == 0;
}

} // namespace

bool runScript(Host& host, const std::string& shimSource, const std::string& userSource,
               const RunOptions& options, std::atomic<bool>& cancel) {
    Context ctx;
    ctx.host = &host;
    ctx.cancel = &cancel;
    ctx.options = options;
    ctx.start = Clock::now();
    resetBudget(&ctx);

    lua_State* L = lua_newstate(limitedAlloc, &ctx);
    if (!L) {
        host.out(OUT_ERROR, "Could not start Luau (out of memory)");
        return false;
    }
    lua_callbacks(L)->userdata = &ctx;
    lua_callbacks(L)->interrupt = onInterrupt;

    luaL_openlibs(L);
    reg(L, "__out", n_out);
    reg(L, "__clock", n_clock);
    reg(L, "__sleep", n_sleep);
    reg(L, "__mode", n_mode);
    reg(L, "__part", n_part);
    reg(L, "__partdel", n_partdel);
    reg(L, "__partpos", n_partpos);
    reg(L, "__poll", n_poll);
    reg(L, "__char", n_char);

    // The shim defines globals (print, task, Instance, Vector3...) and __codr_run.
    if (!loadChunk(L, shimSource, "=CodrRuntime", 1) || lua_pcall(L, 0, 0, 0) != 0) {
        host.out(OUT_ERROR, std::string("Internal error in runtime: ") + lua_tostring(L, -1));
        lua_close(L);
        return false;
    }

    luaL_sandbox(L);

    lua_State* T = lua_newthread(L);
    luaL_sandboxthread(T);

    bool ok = true;
    if (!loadChunk(T, userSource, "=Script", 0)) {
        host.out(OUT_ERROR, lua_tostring(T, -1));
        ok = false;
    } else {
        lua_getglobal(T, "__codr_run");
        lua_insert(T, -2); // __codr_run(userChunk)
        if (lua_pcall(T, 1, 1, 0) != 0) {
            host.out(OUT_ERROR, lua_tostring(T, -1));
            ok = false;
        } else {
            ok = lua_toboolean(T, -1) != 0;
        }
    }

    lua_close(L);
    return ok;
}

} // namespace codr
