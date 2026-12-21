// Desktop harness: runs a Luau file through the same runtime the app uses.
// usage: codr_luau_host <shim.luau> <script.luau> [--3d]
#include "codr_luau.h"
#include <array>
#include <cstdlib>
#include <cstdio>
#include <fstream>
#include <iostream>
#include <map>
#include <sstream>

struct StdoutHost : codr::Host {
    std::map<int, std::array<double, 3>> pos;
    void out(int kind, const std::string& text) override {
        static const char* prefix[] = {"", "[warn] ", "[error] ", "[info] "};
        std::cout << prefix[kind] << text << std::endl;
    }
    void partUpdate(int id, const double* f) override {
        if (f[22] != 0) pos[id] = {f[1], f[2], f[3]};
        std::cout << "[part " << id << "] pos=" << f[1] << "," << f[2] << "," << f[3]
                  << " size=" << f[4] << "," << f[5] << "," << f[6] << " anchored=" << f[20] << "\n";
    }
    void partRemove(int id) override { std::cout << "[part " << id << " removed]\n"; pos.erase(id); }
    std::vector<double> charCommand(const std::string& cmd, const std::vector<double>& a) override {
        if (cmd == "poll") {
            // simulate falling off the map once, after a short while, to test respawning
            static int polls = 0;
            polls++;
            return {getenv("CODR_FAKE_FALL") && polls == 30 ? 1.0 : 0.0, 0.0, 0.0};
        }
        std::cout << "[char " << cmd;
        for (double v : a) std::cout << " " << v;
        std::cout << "]" << std::endl;
        if (cmd == "spawn") pos[(int)a[3]] = {a[0], a[1], a[2]};
        return {};
    }
    bool partPosition(int id, double& x, double& y, double& z) override {
        auto it = pos.find(id); if (it == pos.end()) return false;
        x = it->second[0]; y = it->second[1]; z = it->second[2]; return true;
    }
};

static std::string slurp(const char* p) { std::ifstream f(p); std::stringstream s; s << f.rdbuf(); return s.str(); }

int main(int argc, char** argv) {
    if (argc < 3) { std::fprintf(stderr, "usage: %s shim.luau script.luau [--3d]\n", argv[0]); return 2; }
    StdoutHost host;
    codr::RunOptions opts;
    std::string m = argc > 3 ? argv[3] : "";
    opts.mode = m == "--play" ? codr::MODE_PLAY : m == "--3d" ? codr::MODE_3D : codr::MODE_TEXT;
    opts.budgetSeconds = 3;
    std::atomic<bool> cancel{false};
    bool ok = codr::runScript(host, slurp(argv[1]), slurp(argv[2]), opts, cancel);
    return ok ? 0 : 1;
}
