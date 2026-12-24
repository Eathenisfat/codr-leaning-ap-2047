#include <map>
#include <sstream>
#include "codr_luau.h"

#include "lua.h"
#include "lualib.h"
#include "luacode.h"

#include <chrono>
#include <ctime>
#include <cstdlib>
#include <cstring>
#include <thread>

namespace codr {
namespace {

using Clock = std::chrono::steady_clock;

double cpuSeconds() {
    timespec t;
    clock_gettime(CLOCK_THREAD_CPUTIME_ID, &t);
    return t.tv_sec + t.tv_nsec / 1e9;
}

struct Context {
    Host* host = nullptr;
    std::atomic<bool>* cancel = nullptr;
    RunOptions options;
    Clock::time_point start;
    double deadline; // in this thread's processor time, so a phone that pauses the app doesn't count
    bool killed = false;          // set once a timeout fired, stays set
    const char* killReason = nullptr;
    size_t allocated = 0;
    bool hasProject = false;
    int steps = 0;
    const void* wholeScript = nullptr; // the function that is the script itself
    std::map<lua_State*, std::vector<int>> lines; // the line each function on the stack was at
};

Context* ctxOf(lua_State* L) {
    return static_cast<Context*>(lua_callbacks(L)->userdata);
}

void resetBudget(Context* ctx) {
    ctx->deadline = cpuSeconds() + ctx->options.budgetSeconds;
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
        } else if (cpuSeconds() > ctx->deadline) {
            ctx->killed = true;
            ctx->killReason = "Script timeout: exhausted allowed execution time (did you forget a task.wait() in a loop?)";
        }
    }
    if (ctx->killed) {
        lua_rawcheckstack(L, 1);
        luaL_error(L, "%s", ctx->killReason);
    }
}

// ---- going through a script step by step -------------------------------------------------

constexpr int MAX_STEPS = 2000;

bool ofRuntime(lua_State* L, int level) {
    lua_Debug d;
    return !lua_getinfo(L, level, "s", &d) || strcmp(d.source, "=Script") != 0;
}

void showValue(lua_State* L, int index, std::string& out, int depth) {
    if (out.size() > 200) return;
    index = lua_absindex(L, index);
    luaL_checkstack(L, 6, "step");
    switch (lua_type(L, index)) {
    case LUA_TNIL: out += "nil"; return;
    case LUA_TBOOLEAN: out += lua_toboolean(L, index) ? "true" : "false"; return;
    case LUA_TSTRING: {
        size_t n = 0;
        const char* s = lua_tolstring(L, index, &n);
        out += '"' + std::string(s, n) + '"';
        return;
    }
    case LUA_TNUMBER:
        lua_pushvalue(L, index);
        out += lua_tostring(L, -1);
        lua_pop(L, 1);
        return;
    case LUA_TFUNCTION: out += "function"; return;
    case LUA_TTHREAD: out += "thread"; return;
    }
    // Vector3, Instance and so on know how to show themselves. The script's own __tostring isn't run: it could print.
    if (luaL_getmetafield(L, index, "__tostring")) {
        lua_Debug d;
        lua_pushvalue(L, -1);
        bool ours = lua_getinfo(L, -1, "s", &d) && strcmp(d.source, "=Script") != 0;
        lua_pop(L, 1);
        if (ours) {
            lua_pushvalue(L, index);
            if (lua_pcall(L, 1, 1, 0) == 0 && lua_isstring(L, -1)) {
                out += lua_tostring(L, -1);
                lua_pop(L, 1);
                return;
            }
        }
        lua_pop(L, 1);
    }
    if (!lua_istable(L, index)) { out += luaL_typename(L, index); return; }
    if (depth > 2) { out += "{…}"; return; }
    out += "{";
    int shown = 0, length = lua_objlen(L, index);
    for (int i = 1; i <= length && shown < 30; i++, shown++) {
        if (shown) out += ", ";
        lua_rawgeti(L, index, i);
        showValue(L, -1, out, depth + 1);
        lua_pop(L, 1);
    }
    lua_pushnil(L);
    while (lua_next(L, index)) {
        double k = lua_type(L, -2) == LUA_TNUMBER ? lua_tonumber(L, -2) : 0;
        if (!(k >= 1 && k <= length && k == (int)k) && !lua_isfunction(L, -1)) {
            if (shown++ > 30) { lua_pop(L, 2); break; }
            if (shown > 1) out += ", ";
            if (lua_type(L, -2) == LUA_TSTRING) out += lua_tostring(L, -2);
            else { out += "["; showValue(L, -2, out, depth + 1); out += "]"; }
            out += " = ";
            showValue(L, -1, out, depth + 1);
        }
        lua_pop(L, 1);
    }
    out += "}";
}

void onStep(lua_State* L, lua_Debug* at) {
    Context* ctx = ctxOf(L);
    if (ctx->killed) return;
    std::vector<int>& lines = ctx->lines[L];
    int depth = lua_stackdepth(L);
    lines.resize(depth, -1);
    int line = at->currentline;
    if (line == lines[depth - 1] || ofRuntime(L, 0)) return;
    lines[depth - 1] = line;
    if (++ctx->steps > MAX_STEPS) {
        ctx->host->out(OUT_INFO, "Only the first 2000 steps are kept.");
        ctx->cancel->store(true);
        ctx->killed = true;
        ctx->killReason = "";
        return; // onInterrupt ends the script
    }
    lua_singlestep(L, false);
    int top = lua_gettop(L);
    luaL_checkstack(L, 10, "step");
    std::vector<std::string> path;
    lua_Debug d;
    for (int i = depth - 1; i >= 0; i--) {
        if (!lua_getinfo(L, i, "sf", &d)) continue;
        const void* f = lua_topointer(L, -1);
        lua_pop(L, 1);
        if (strcmp(d.source, "=Script") == 0 && !ctx->wholeScript) ctx->wholeScript = f;
        if (strcmp(d.source, "=Script") == 0 && f != ctx->wholeScript && lua_getinfo(L, i, "n", &d)) path.push_back(d.name ? d.name : "a function");
    }
    std::string row = std::to_string(line) + "\t";
    if (path.size() > 3) row += "… › ";
    for (size_t i = path.size() > 3 ? path.size() - 3 : 0; i < path.size(); i++) row += path[i] + (i + 1 < path.size() ? " › " : "");
    auto add = [&](const char* name) {
        if (name && *name && *name != '(' && !lua_isfunction(L, -1)) {
            std::string v;
            showValue(L, -1, v, 0);
            if (v.size() > 200) {
                size_t n = 200;
                while (n > 0 && (v[n] & 0xC0) == 0x80) n--; // not in the middle of a character
                v = v.substr(0, n) + "…";
            }
            row += std::string("\t") + name + "\t";
            for (char c : v) { if (c == '\n') row += "\\n"; else row += c == '\t' ? ' ' : c; }
        }
        lua_settop(L, top);
    };
    lua_getinfo(L, 0, "f", &d);
    int f = lua_gettop(L);
    top = f;
    for (int i = 1; const char* name = lua_getupvalue(L, f, i); i++) add(name);
    for (int i = 1; const char* name = lua_getlocal(L, 0, i); i++) add(name);
    lua_settop(L, f - 1);
    ctx->host->gui("step", row);
    lua_singlestep(L, true);
}

// ---- native functions used by shim.luau -------------------------------------------------

int n_out(lua_State* L) {
    int kind = luaL_checkinteger(L, 1);
    size_t len = 0;
    const char* s = luaL_checklstring(L, 2, &len);
    if (len == 0 && kind == OUT_ERROR && ctxOf(L)->killed) return 0; // it was enough steps, which isn't an error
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
    for (int i = 2; i <= top; i++) {
        if (lua_istable(L, i)) { // a table of numbers is spread out, for long lists
            int n = lua_objlen(L, i);
            for (int k = 1; k <= n; k++) {
                lua_rawgeti(L, i, k);
                args.push_back(lua_tonumber(L, -1));
                lua_pop(L, 1);
            }
        } else
            args.push_back(luaL_checknumber(L, i));
    }
    std::vector<double> out = ctxOf(L)->host->worldCommand(cmd, args);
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
    double cf[12];
    if (!ctxOf(L)->host->partTransform(luaL_checkinteger(L, 1), cf))
        return 0;
    for (double v : cf)
        lua_pushnumber(L, v);
    return 12;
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

// __compile(source, chunkname, env) -> function | nil, error
// Compiles one script of a project; env becomes its globals (holds `script`).
int n_compile(lua_State* L) {
    size_t len = 0;
    const char* src = luaL_checklstring(L, 1, &len);
    std::string name = std::string("=") + luaL_checkstring(L, 2);
    luaL_checktype(L, 3, LUA_TTABLE);
    size_t bcSize = 0;
    lua_CompileOptions opts = {};
    opts.optimizationLevel = 0;
    opts.debugLevel = 1;
    char* bc = luau_compile(src, len, &opts, &bcSize);
    int status = luau_load(L, name.c_str(), bc, bcSize, 0);
    free(bc);
    if (status != 0) {
        lua_pushnil(L);
        lua_insert(L, -2);
        return 2;
    }
    lua_pushvalue(L, 3);
    lua_setfenv(L, -2);
    return 1;
}

int n_events(lua_State* L) {
    std::vector<std::string> ev = ctxOf(L)->host->pollEvents();
    lua_createtable(L, (int)ev.size(), 0);
    for (size_t i = 0; i < ev.size(); i++) {
        lua_pushlstring(L, ev[i].data(), ev[i].size());
        lua_rawseti(L, -2, (int)i + 1);
    }
    return 1;
}

int n_gui(lua_State* L) {
    size_t a = 0, b = 0;
    const char* cmd = luaL_checklstring(L, 1, &a);
    const char* data = luaL_optlstring(L, 2, "", &b);
    ctxOf(L)->host->gui(std::string(cmd, a), std::string(data, b));
    return 0;
}

int n_store(lua_State* L) {
    std::string r = ctxOf(L)->host->store(luaL_checkstring(L, 1), luaL_checkstring(L, 2), luaL_checkstring(L, 3), luaL_optstring(L, 4, ""));
    lua_pushlstring(L, r.data(), r.size());
    return 1;
}

int n_hasproject(lua_State* L) {
    lua_pushboolean(L, ctxOf(L)->hasProject);
    return 1;
}

void reg(lua_State* L, const char* name, lua_CFunction fn) {
    lua_pushcfunction(L, fn, name);
    lua_setglobal(L, name);
}

// Compiles and pushes a chunk. On failure pushes the error message and returns false.
bool loadChunk(lua_State* L, const std::string& src, const char* chunkname, int optLevel, int debugLevel = 1) {
    size_t bcSize = 0;
    lua_CompileOptions opts = {};
    // Level 0 keeps the compiler from inlining builtins like typeof, which the runtime overrides.
    opts.optimizationLevel = optLevel;
    opts.debugLevel = debugLevel;
    char* bc = luau_compile(src.data(), src.size(), &opts, &bcSize);
    int status = luau_load(L, chunkname, bc, bcSize, 0);
    free(bc);
    return status == 0;
}

// A lesson can hold several scripts, each under a line such as
//   --== LocalScript in StarterGui called Shop
// They're handed over as __scripts. "--== Check" (or "Main") becomes the main script, and "World" makes the parts. Line numbers start again in each script.
bool splitScripts(lua_State* L, const std::string& source, std::string& main) {
    if (source.compare(0, 5, "--== ") != 0 && source.find("\n--== ") == std::string::npos) return false;
    main.clear();
    lua_newtable(L);
    int count = 0;
    std::string head, body;
    auto finish = [&] {
        if (head.empty()) return;
        std::istringstream words(head);
        std::string cls, word, place, name;
        words >> cls;
        while (words >> word) {
            if (word == "in") words >> place;
            else if (word == "called") words >> name;
        }
        if (cls == "Check" || cls == "Main") {
            main = body;
            return;
        }
        if (cls == "World") { // what's in the Workspace before anything runs
            lua_pushlstring(L, body.data(), body.size());
            lua_setglobal(L, "__world");
            return;
        }
        if (place.empty()) place = cls == "Script" ? "ServerScriptService" : cls == "ModuleScript" ? "ReplicatedStorage" : "StarterPlayerScripts";
        lua_createtable(L, 4, 0);
        int i = 0;
        for (const std::string* s : {&cls, &place, &name, &body}) {
            lua_pushlstring(L, s->data(), s->size());
            lua_rawseti(L, -2, ++i);
        }
        lua_rawseti(L, -2, ++count);
    };
    std::istringstream in(source);
    std::string text;
    while (std::getline(in, text)) {
        if (text.compare(0, 5, "--== ") == 0) {
            finish();
            head = text.substr(5);
            body.clear();
        } else {
            body += text;
            body += '\n';
        }
    }
    finish();
    if (count > 0) lua_setglobal(L, "__scripts");
    else lua_pop(L, 1);
    return true;
}

} // namespace

bool runScript(Host& host, const std::string& shimSource, const std::string& userSource,
               const RunOptions& options, std::atomic<bool>& cancel, const std::string& projectSource) {
    Context ctx;
    ctx.host = &host;
    ctx.cancel = &cancel;
    ctx.options = options;
    ctx.start = Clock::now();
    ctx.hasProject = !projectSource.empty();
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
    reg(L, "__compile", n_compile);
    reg(L, "__events", n_events);
    reg(L, "__gui", n_gui);
    reg(L, "__store", n_store);
    reg(L, "__hasproject", n_hasproject);

    std::string mainScript;
    const std::string& user = splitScripts(L, userSource, mainScript) ? mainScript : userSource;

    // The shim defines globals (print, task, Instance, Vector3...) and __codr_run.
    if (!loadChunk(L, shimSource, "=CodrRuntime", 1) || lua_pcall(L, 0, 0, 0) != 0) {
        host.out(OUT_ERROR, std::string("Internal error in runtime: ") + lua_tostring(L, -1));
        lua_close(L);
        return false;
    }

    // Build the project's instances before locking the globals.
    if (!projectSource.empty()) {
        lua_getglobal(L, "__codr_load");
        if (!loadChunk(L, projectSource, "=Project", 1) || lua_pcall(L, 0, 1, 0) != 0 || lua_pcall(L, 1, 0, 0) != 0) {
            host.out(OUT_ERROR, std::string("Couldn't load the project: ") + lua_tostring(L, -1));
            lua_close(L);
            return false;
        }
    }

    luaL_sandbox(L);

    lua_State* T = lua_newthread(L);
    luaL_sandboxthread(T);

    bool ok = true;
    if (!loadChunk(T, user, "=Script", 0, options.steps ? 2 : 1)) {
        host.out(OUT_ERROR, lua_tostring(T, -1));
        ok = false;
    } else {
        if (options.steps) {
            lua_callbacks(L)->debugstep = onStep;
            lua_singlestep(L, true); // threads get it from the one that makes them
            lua_singlestep(T, true);
        }
        lua_getglobal(T, "__codr_run");
        lua_insert(T, -2); // __codr_run(userChunk)
        if (lua_pcall(T, 1, 1, 0) != 0) {
            if (*lua_tostring(T, -1)) host.out(OUT_ERROR, lua_tostring(T, -1));
            ok = false;
        } else {
            ok = lua_toboolean(T, -1) != 0;
        }
    }

    lua_close(L);
    return ok;
}

} // namespace codr
