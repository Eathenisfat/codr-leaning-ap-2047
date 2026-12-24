// Desktop harness: runs a Luau file through the same runtime the app uses.
// usage: codr_luau_host <shim.luau> <script.luau> [--3d]
#include "codr_luau.h"
#include "world.h"
#include <algorithm>
#include <chrono>
#include <cstdlib>
#include <cstdio>
#include <fstream>
#include <iostream>
#include <map>
#include <sstream>

struct StdoutHost : codr::Host {
    codr::World world;
    std::chrono::steady_clock::time_point last = std::chrono::steady_clock::now();
    bool verbose = getenv("CODR_VERBOSE") != nullptr;
    void out(int kind, const std::string& text) override {
        static const char* prefix[] = {"", "[warn] ", "[error] ", "[info] "};
        std::cout << prefix[kind] << text << std::endl;
    }
    void partUpdate(int id, const double* f) override {
        world.setPart(id, f, codr::PART_FIELDS);
        if (verbose)
            std::cout << "[part " << id << "] pos=" << f[1] << "," << f[2] << "," << f[3]
                      << " size=" << f[4] << "," << f[5] << "," << f[6] << " anchored=" << f[20] << "\n";
    }
    void partRemove(int id) override { world.removePart(id); }
    bool partTransform(int id, double* out) override { return world.transform(id, out); }
    std::vector<int> pollTouches() override { return world.pollTouches(); }
    std::vector<double> worldCommand(const std::string& cmd, const std::vector<double>& a) override {
        if (cmd == "idle") { // the app moves the world between frames; here it's done in between
            auto now = std::chrono::steady_clock::now();
            world.step(std::min(0.1, std::chrono::duration<double>(now - last).count()));
            last = now;
            return {};
        }
        return world.command(cmd, a);
    }
    // CODR_EVENTS="30:click 7,60:gui 1" sends events at the given poll counts
    int eventPolls = 0;
    std::vector<std::string> pollEvents() override {
        eventPolls++;
        std::vector<std::string> out;
        const char* spec = getenv("CODR_EVENTS");
        if (!spec) return out;
        std::stringstream ss(spec);
        std::string item;
        while (std::getline(ss, item, ',')) {
            auto colon = item.find(':');
            if (colon != std::string::npos && std::stoi(item.substr(0, colon)) == eventPolls)
                out.push_back(item.substr(colon + 1));
        }
        return out;
    }
    void gui(const std::string& cmd, const std::string& data) override {
        if (cmd == "step") std::cout << "[step] " << data << std::endl;
        if (!verbose) return;
        std::string d = data;
        for (auto& ch : d) if (ch == '\t') ch = '|';
        std::cout << "[gui " << cmd << "]\n" << d << std::endl;
    }
    std::map<std::string, std::string> saved;
    std::string store(const std::string& op, const std::string& name, const std::string& key, const std::string& value) override {
        std::string k = name + "/" + key;
        if (op == "set") { saved[k] = value; if (verbose) std::cout << "[store set " << k << " = " << value << "]" << std::endl; }
        else if (op == "remove") saved.erase(k);
        else if (saved.count(k)) return saved[k];
        return "";
    }
};

static std::string slurp(const char* p) { std::ifstream f(p); std::stringstream s; s << f.rdbuf(); return s.str(); }

int main(int argc, char** argv) {
    if (argc < 3) { std::fprintf(stderr, "usage: %s shim.luau script.luau [--3d]\n", argv[0]); return 2; }
    StdoutHost host;
    codr::RunOptions opts;
    std::string m = argc > 3 ? argv[3] : "";
    if (m == "--project") m = "--3d";
    opts.mode = m == "--play" ? codr::MODE_PLAY : m == "--3d" ? codr::MODE_3D : codr::MODE_TEXT;
    opts.budgetSeconds = 3;
    opts.steps = m == "--steps"; // tells about every line that runs
    std::atomic<bool> cancel{false};
    std::string project;
    for (int i = 3; i + 1 < argc; i++)
        if (std::string(argv[i]) == "--project") project = slurp(argv[i + 1]);
    // api.luau (the generated class list) sits next to the shim and runs first, as in the app
    std::string shim = argv[1];
    // the runtime is several files that make one chunk, as in LuauNative.shim
    auto slash = shim.find_last_of('/');
    std::string dir = slash == std::string::npos ? "" : shim.substr(0, slash + 1), all;
    for (const char* name : {"api", "shim", "world", "stage", "screen", "players"})
        all += slurp((dir + name + ".luau").c_str());
    bool ok = codr::runScript(host, all, slurp(argv[2]), opts, cancel, project);
    return ok ? 0 : 1;
}
