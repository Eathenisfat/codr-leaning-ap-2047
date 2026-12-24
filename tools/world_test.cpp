// Checks the physics world without a phone. Built by tools/luau_host/CMakeLists.txt.
#include <cmath>
#include <cstdio>
#include <vector>

#include "world.h"

static int failures = 0;
#define CHECK(cond, ...) do { if (!(cond)) { failures++; printf("FAILED line %d: ", __LINE__); printf(__VA_ARGS__); printf("\n"); } } while (0)

struct W : codr::World {
    void part(int id, double x, double y, double z, double sx, double sy, double sz, bool anchored, int shape = 1, double elastic = 0, double friction = 0.5) {
        double f[codr::PF_COUNT] = {(double)shape, x, y, z, sx, sy, sz, 1, 0, 0, 0, 1, 0, 0, 0, 1, .5, .5, .5, 0, anchored ? 1.0 : 0.0, 1, 1, 256, 0.7, friction, elastic, 1, 1, 5, 0, 0};
        setPart(id, f, codr::PF_COUNT);
    }
    void run(double s) { for (int i = 0; i < s * 60; i++) step(1.0 / 60); }
    double pos(int id, int k) { double t[12] = {}; transform(id, t); return t[k]; }
    std::vector<double> cf(double x, double y, double z) { return {x, y, z, 1, 0, 0, 0, 1, 0, 0, 0, 1}; }
};
using V = std::vector<double>;
static V operator+(V a, const V& b) { a.insert(a.end(), b.begin(), b.end()); return a; }
static bool touched(const std::vector<int>& t, int a, int b, int on) {
    for (size_t i = 0; i + 2 < t.size(); i += 3)
        if (((t[i] == a && t[i + 1] == b) || (t[i] == b && t[i + 1] == a)) && t[i + 2] == on)
            return true;
    return false;
}

int main() {
    const V ids = {100, 101, 102, 103, 104, 105, 106};
    { // falling, landing, touching
        W w; w.part(1, 0, -8, 0, 512, 16, 512, true); w.part(2, 0, 10, 0, 4, 2, 4, false);
        w.step(1.0 / 60); w.run(0.2);
        CHECK(std::abs(w.pos(2, 1) - (10 - 0.5 * 196.2 * 0.2167 * 0.2167)) < 0.3, "free fall y=%f", w.pos(2, 1));
        w.run(3); CHECK(std::abs(w.pos(2, 1) - 1) < 0.1, "resting y=%f", w.pos(2, 1));
        auto t = w.pollTouches(); CHECK(touched(t, 1, 2, 1), "touch"); CHECK(!touched(t, 1, 2, 0), "sleep must not end a touch");
        w.command("impulse", {2, 0, 5000, 0}); w.run(0.3); CHECK(touched(w.pollTouches(), 1, 2, 0), "touch ended");
    }
    { // welds move together, one anchored holds all
        W w; w.part(1, 0, 20, 0, 2, 2, 2, false); w.part(2, 0, 25, 0, 2, 2, 2, false);
        w.command("weld", V{9, 1, 2} + w.cf(3, 0, 0)); w.run(0.3);
        CHECK(std::abs(w.pos(2, 0) - 3) < 0.05 && std::abs(w.pos(1, 1) - w.pos(2, 1)) < 0.05, "weld %f %f", w.pos(2, 0), w.pos(2, 1));
        w.command("unweld", {9}); w.command("setvel", {2, 20, 0, 0}); w.run(0.2); CHECK(w.pos(2, 0) > 5, "unwelded x=%f", w.pos(2, 0));
    }
    { // hinge motor, rope
        W w; w.part(1, 0, 50, 0, 2, 2, 2, true); w.part(2, 0, 50, 3, 2, 2, 2, false);
        w.command("con", V{5, 1, 1, 2} + w.cf(0, 0, 0) + w.cf(0, 0, -3) + V{0, 0, 0, 1, 3, 1e9, 0, 0}); w.run(1);
        double an = w.command("coninfo", {5})[0]; CHECK(std::abs(std::abs(an) - 172) < 12, "hinge angle %f", an);
        W r; r.part(1, 0, 50, 0, 2, 2, 2, true); r.part(2, 0, 45, 0, 2, 2, 2, false);
        r.command("con", V{5, 4, 1, 2} + r.cf(0, 0, 0) + r.cf(0, 0, 0) + V{10}); r.run(3);
        CHECK(std::abs(r.pos(2, 1) - 40) < 0.5, "rope y=%f", r.pos(2, 1));
    }
    { // AlignPosition holds against gravity
        W w; w.part(2, 0, 10, 0, 2, 2, 2, false);
        w.command("mover", V{1, 0, 2} + w.cf(0, 0, 0) + V{5, 15, 0, 1e30, 1e30, 20}); w.run(2);
        CHECK(std::abs(w.pos(2, 0) - 5) < 0.2 && std::abs(w.pos(2, 1) - 15) < 0.3, "align %f %f", w.pos(2, 0), w.pos(2, 1));
    }
    { // character: standing, jumping, walking, step, platform
        W w; w.part(1, 0, -8, 0, 512, 16, 512, true);
        w.command("spawn", V{0, 20, 0} + ids); w.run(2);
        CHECK(std::abs(w.pos(100, 1) - 3) < 0.06, "standing y=%f", w.pos(100, 1));
        CHECK(w.command("poll", {})[3] == 1, "grounded");
        w.command("input", {0, 0, 1}); double top = 0;
        for (int i = 0; i < 60; i++) { w.step(1.0 / 60); w.command("input", {0, 0, 0}); top = std::max(top, w.pos(100, 1)); }
        CHECK(std::abs(top - 9.37) < 0.3, "jump top %f", top);
        w.command("input", {1, 0, 0}); double x0 = w.pos(100, 0); w.run(1); CHECK(std::abs(w.pos(100, 0) - x0 - 16) < 0.6, "walked %f", w.pos(100, 0) - x0);
        w.command("input", {0, 0, 0});
        w.part(3, 30, 0.5, 0, 6, 1, 6, true); w.command("move", {30, 4.2, 0}); w.run(0.5);
        w.part(4, 40, 0.5, 0, 8, 1, 8, false); w.command("mover", V{7, 2, 4} + w.cf(0, 0, 0) + V{10, 0, 0, 1e30, 1e30, 1e30});
        w.command("move", {40, 4.2, 0}); w.run(1);
        CHECK(w.pos(4, 0) > 48, "platform x=%f", w.pos(4, 0));
        CHECK(std::abs(w.pos(100, 0) - w.pos(4, 0)) < 1, "carried: me %f platform %f", w.pos(100, 0), w.pos(4, 0));
        w.pollTouches(); w.part(6, 0, .5, -8, 4, 1, 4, true); w.command("move", {0, 3, 0}); w.command("input", {0, -1, 0}); w.run(0.5);
        CHECK(touched(w.pollTouches(), 105, 6, 1), "leg touch"); CHECK(std::abs(w.pos(100, 1) - 4) < 0.15, "stepped up y=%f", w.pos(100, 1));
    }
    { // walls stop you; not too steep; ray
        W w; w.part(1, 0, -8, 0, 512, 16, 512, true); w.part(2, 0, 5, -10, 20, 10, 2, true);
        w.command("spawn", V{0, 3, 0} + ids); w.command("input", {0, -1, 0}); w.run(2);
        CHECK(w.pos(100, 2) > -8.1 && w.pos(100, 2) < -7, "wall z=%f", w.pos(100, 2));
        auto r = w.command("ray", {0, 5, 20, 0, 0, -100}); CHECK(r.size() >= 6, "ray"); 
        bool wall = false; for (size_t i = 0; i + 5 < r.size(); i += 6) wall |= r[i] == 2 && std::abs(r[i + 1] - 0.29) < 0.001 && r[i + 4] > 0.99; CHECK(wall, "ray hits the wall");
        CHECK(w.command("ball", {0, 5, -10, 1}).size() == 1, "overlap");
        auto c = w.command("castball", {20, 20, 0, 1, 0, -40, 0}); CHECK(c.size() >= 8 && std::abs(c[1] - 19 / 40.0) < 0.01, "ball cast");
    }
    { // conveyor belt, NPC, bouncing
        W w; w.part(1, 0, -8, 0, 512, 16, 512, true); w.command("setvel", {1, 10, 0, 0}); w.part(2, 0, 1, 0, 2, 2, 2, false); w.run(1);
        CHECK(w.pos(2, 0) > 6, "belt x=%f", w.pos(2, 0));
        W n; n.part(1, 0, -8, 0, 512, 16, 512, true); n.part(2, 0, 3, 0, 2, 2, 1, false); n.part(3, 0, 1, 0, 2, 2, 1, false);
        n.command("weld", V{9, 2, 3} + n.cf(0, -2, 0)); n.command("npc", {2, 1, 0, 16, 50, 0, 1}); n.run(1);
        CHECK(std::abs(n.pos(2, 0) - 16) < 1.5, "npc x=%f", n.pos(2, 0)); CHECK(n.pos(2, 1) > 2.8 && n.pos(2, 1) < 3.3, "npc upright y=%f", n.pos(2, 1));
        W b; b.part(1, 0, -8, 0, 512, 16, 512, true, 1, 1); b.part(2, 0, 10, 0, 2, 2, 2, false, 0, 1); double top = 0; b.run(0.35);
        for (int i = 0; i < 60; i++) { b.step(1.0 / 60); top = std::max(top, b.pos(2, 1)); } CHECK(top > 7, "bounce %f", top);
    }
    { // terrain
        W w; w.command("terrainblock", w.cf(0, -8, 0) + V{128, 16, 128, 1280}); w.part(2, 0, 10, 0, 2, 2, 2, false); w.run(2);
        CHECK(std::abs(w.pos(2, 1) - 1) < 0.15, "on terrain y=%f", w.pos(2, 1));
        auto r = w.command("ray", {3, 20, 3, 0, -40, 0}); CHECK(r.size() == 6 && r[0] == -2 && r[5] == 1280 && std::abs(r[1] - 0.5) < 0.01, "terrain ray");
        size_t tris = 0; for (int c : w.terrainChanges(0)) tris += w.terrainMesh(c).size() / 30; CHECK(tris > 1000 && tris < 10000, "triangles %zu", tris);
        // outward winding
        for (int c : w.terrainChanges(0)) { auto m = w.terrainMesh(c); for (size_t i = 0; i < m.size(); i += 30) { double a[3], b[3], n[3]; for (int k = 0; k < 3; k++) { a[k] = m[i + 10 + k] - m[i + k]; b[k] = m[i + 20 + k] - m[i + k]; }
            for (int k = 0; k < 3; k++) n[k] = a[(k + 1) % 3] * b[(k + 2) % 3] - a[(k + 2) % 3] * b[(k + 1) % 3]; if (n[0] * m[i + 3] + n[1] * m[i + 4] + n[2] * m[i + 5] < -0.01) { CHECK(false, "winding"); goto out; } } } out:;
        w.command("terrainball", {0, 0, 0, 12, 1792}); w.run(1); CHECK(w.pos(2, 1) < -5, "dug out y=%f", w.pos(2, 1));
    }
    { // carried tool, sitting, swimming, floating, paths
        W w; w.part(1, 0, -8, 0, 512, 16, 512, true); w.command("spawn", V{0, 3, 0} + ids); w.part(2, 9, 9, 9, 1, 1, 4, false); w.part(3, 0, 2, -5, 3, 4, 1, true);
        w.command("carry", V{70, 104, 2} + w.cf(0, -1, -1)); w.command("hold", {1}); w.run(0.3);
        CHECK(std::abs(w.pos(2, 0) - 1.5) < 0.2 && w.pos(2, 2) < -1, "held at %f %f %f", w.pos(2, 0), w.pos(2, 1), w.pos(2, 2));
        w.pollTouches(); w.command("input", {0, -1, 0}); w.run(0.3); CHECK(touched(w.pollTouches(), 2, 3, 1), "tool touches an anchored part");
        w.command("unweld", {70}); w.command("input", {0, 0, 0}); w.run(1); CHECK(w.pos(2, 1) < 1, "dropped");
        w.part(4, 20, 1, 0, 4, 1, 4, true); w.command("sit", V{4} + w.cf(0, 2, 0)); w.run(0.2); CHECK(std::abs(w.pos(100, 0) - 20) < 0.01 && w.command("poll", {})[9] == 4, "sitting");
        w.command("input", {0, 0, 1}); w.run(0.1); CHECK(w.command("poll", {})[9] == 0 && w.pos(100, 1) > 3.5, "stood up");
        W s; s.command("terrainblock", s.cf(0, -16, 0) + V{64, 32, 64, 2048}); s.command("spawn", V{0, 5, 0} + ids); s.part(2, 10, 5, 0, 4, 4, 4, false); s.run(4);
        CHECK(s.pos(100, 1) > -4 && s.pos(100, 1) < 3, "swimming y=%f", s.pos(100, 1)); CHECK(s.command("poll", {})[7] == 1, "swim state"); CHECK(s.pos(2, 1) > -4 && s.pos(2, 1) < 3, "floats y=%f", s.pos(2, 1));
        W p; p.part(1, 0, -8, 0, 512, 16, 512, true); p.part(2, 0, 10, 0, 40, 20, 2, true);
        auto way = p.command("path", {0, 3, -10, 0, 3, 10, 2, 5, 1, 4}); CHECK(way.size() >= 12, "path size %zu", way.size());
        double wide = 0; for (size_t i = 0; i < way.size(); i += 4) wide = std::max(wide, std::abs(way[i])); CHECK(wide >= 20, "goes around, %f", wide);
        p.part(3, 0, 10, -30, 10, 1, 10, true); CHECK(p.command("path", {0, 3, -10, 0, 13, -30, 2, 5, 0, 4}).empty(), "no way up");
    }
    { // removal keeps things sane
        W w; w.part(1, 0, 10, 0, 2, 2, 2, true); w.part(2, 2, 10, 0, 2, 2, 2, false); w.command("weld", V{9, 1, 2} + w.cf(2, 0, 0)); w.run(0.5);
        CHECK(std::abs(w.pos(2, 1) - 10) < 0.01, "held"); w.removePart(1); w.run(0.5); CHECK(w.pos(2, 1) < 0, "fell y=%f", w.pos(2, 1)); w.clear(); w.run(0.1);
    }
    printf(failures ? "%d failures\n" : "world: all good\n", failures);
    return failures != 0;
}
