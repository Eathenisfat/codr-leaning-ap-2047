#include "terrain.h"

#include <algorithm>
#include <cmath>

namespace codr {

Terrain::Terrain() { clear(); }

void Terrain::clear() {
    // Enum.Material values with Roblox's own default terrain colours
    static const struct { int value, r, g, b; } defaults[] = {
        {1792, 0, 0, 0}, {2048, 12, 84, 91}, {1280, 106, 127, 63}, {800, 63, 127, 107}, {816, 127, 102, 63}, {848, 138, 86, 62},
        {1296, 143, 126, 95}, {528, 139, 109, 79}, {896, 102, 108, 111}, {1552, 101, 176, 234}, {1328, 195, 199, 218},
        {912, 137, 90, 71}, {1344, 58, 46, 36}, {788, 30, 30, 37}, {1360, 102, 92, 59}, {804, 232, 156, 74},
        {1376, 115, 123, 107}, {880, 132, 123, 90}, {1536, 129, 194, 224}, {1284, 115, 132, 74}, {1392, 198, 189, 181},
        {820, 206, 173, 148}, {836, 148, 148, 140},
    };
    kinds.clear();
    for (auto& d : defaults)
        kinds.push_back({d.value, d.r / 255.0f, d.g / 255.0f, d.b / 255.0f});
    waterAlpha = 0.65f;
    wet = false;
    version++;
    for (auto& [k, c] : chunks)
        dirty.insert(k);
    for (auto& [k, m] : meshes)
        dirty.insert(k);
    chunks.clear();
    meshes.clear();
    for (int k : dirty)
        meshVersion[k] = version;
    stale = dirty;
}

int Terrain::kindOf(int value) const {
    for (size_t i = 0; i < kinds.size(); i++)
        if (kinds[i].value == value)
            return (int)i;
    return -1;
}

Terrain::Voxel Terrain::get(int x, int y, int z) const {
    int cx = down(x), cy = down(y), cz = down(z);
    auto it = chunks.find(key(cx, cy, cz));
    if (it == chunks.end())
        return {};
    return it->second.v[((x - cx * N) * N + (y - cy * N)) * N + (z - cz * N)];
}

void Terrain::set(int x, int y, int z, Voxel v) {
    if (!inside(x) || !inside(y) || !inside(z))
        return;
    if (v.mat == 0 || v.full == 0)
        v = {};
    int cx = down(x), cy = down(y), cz = down(z);
    int k = key(cx, cy, cz);
    auto it = chunks.find(k);
    if (it == chunks.end()) {
        if (v.mat == 0)
            return;
        it = chunks.emplace(k, Chunk()).first;
    }
    Voxel& old = it->second.v[((x - cx * N) * N + (y - cy * N)) * N + (z - cz * N)];
    if (old.mat == v.mat && old.full == v.full)
        return;
    old = v;
    wet |= v.mat == 1;
    // the surface next door depends on voxels up to two away
    for (int i = down(x - 2); i <= down(x + 2); i++)
        for (int j = down(y - 2); j <= down(y + 2); j++)
            for (int l = down(z - 2); l <= down(z + 2); l++) {
                int n = key(i, j, l);
                if (dirty.insert(n).second || meshVersion[n] != version) {
                    stale.insert(n);
                    meshVersion[n] = version;
                }
            }
}

std::vector<int> Terrain::takeDirty() {
    std::vector<int> out(dirty.begin(), dirty.end());
    dirty.clear();
    return out;
}

std::vector<int> Terrain::changedSince(int since) const {
    std::vector<int> out;
    for (auto& [k, v] : meshVersion)
        if (v > since)
            out.push_back(k);
    return out;
}

const std::vector<float>& Terrain::mesh(int chunk) {
    std::vector<float>& m = meshes[chunk];
    if (stale.erase(chunk))
        build(chunk, m);
    return m;
}

int Terrain::materialAt(float x, float y, float z) const {
    if (!std::isfinite(x + y + z) || std::abs(x) > 30000 || std::abs(y) > 30000 || std::abs(z) > 30000)
        return 1792;
    Voxel v = get((int)std::floor(x / CELL), (int)std::floor(y / CELL), (int)std::floor(z / CELL));
    return kinds[v.mat].value;
}

void Terrain::recolor() {
    version++;
    for (auto& [k, m] : meshes) {
        stale.insert(k);
        meshVersion[k] = version;
    }
}

// Surface nets: one vertex per cell the surface passes through, one quad per crossed edge.
void Terrain::build(int chunk, std::vector<float>& out) const {
    out.clear();
    constexpr int P = N + 5; // voxels from -2 to N + 2
    int base[3] = {(((chunk >> 20) & 1023) - 512) * N, (((chunk >> 10) & 1023) - 512) * N, ((chunk & 1023) - 512) * N};
    std::vector<Voxel> v(P * P * P);
    auto at = [&](int x, int y, int z) -> Voxel& { return v[((x + 2) * P + y + 2) * P + z + 2]; };
    bool any = false;
    for (int x = -2; x < N + 3; x++)
        for (int y = -2; y < N + 3; y++)
            for (int z = -2; z < N + 3; z++) {
                Voxel q = get(base[0] + x, base[1] + y, base[2] + z);
                at(x, y, z) = q;
                any |= q.mat != 0;
            }
    if (!any)
        return;
    for (int pass = 0; pass < 2; pass++) { // ground, then water
        auto density = [&](int x, int y, int z) {
            Voxel q = at(x, y, z);
            if (q.mat == 0)
                return 0.0f;
            if (q.mat == 1)
                return pass ? q.full / 255.0f : 0.0f;
            return pass ? 1.0f : q.full / 255.0f; // water reaches in under the shore
        };
        struct Corner { float p[3], n[3], c[3]; };
        auto corner = [&](int x, int y, int z) { // the vertex of the cell from voxel x,y,z to the next ones
            Corner r{};
            float d[2][2][2], weight = 0;
            for (int i = 0; i < 8; i++) {
                int a = i >> 2, b = i >> 1 & 1, c = i & 1;
                d[a][b][c] = density(x + a, y + b, z + c);
                Voxel q = at(x + a, y + b, z + c);
                if (pass ? q.mat == 1 : q.mat > 1) {
                    const Kind& k = kinds[q.mat];
                    float w = q.full;
                    r.c[0] += k.r * w; r.c[1] += k.g * w; r.c[2] += k.b * w;
                    weight += w;
                }
            }
            for (float& c : r.c)
                c /= std::max(weight, 1.0f);
            int hits = 0;
            float sum[3] = {0, 0, 0};
            for (int axis = 0; axis < 3; axis++)
                for (int i = 0; i < 4; i++) {
                    int o[3];
                    o[axis] = 0;
                    o[(axis + 1) % 3] = i & 1;
                    o[(axis + 2) % 3] = i >> 1;
                    float s = d[o[0]][o[1]][o[2]];
                    int e[3] = {o[0], o[1], o[2]};
                    e[axis] = 1;
                    float t = d[e[0]][e[1]][e[2]];
                    if ((s >= 0.5f) == (t >= 0.5f))
                        continue;
                    float f = (0.5f - s) / (t - s);
                    for (int k = 0; k < 3; k++)
                        sum[k] += o[k] + (k == axis ? f : 0);
                    hits++;
                }
            float f[3];
            int cell[3] = {x, y, z};
            for (int k = 0; k < 3; k++) {
                f[k] = hits ? sum[k] / hits : 0.5f;
                r.p[k] = (base[k] + cell[k] + 0.5f + f[k]) * CELL;
            }
            for (int i = 0; i < 8; i++) { // slope of the density, pointing out of the ground
                int o[3] = {i >> 2, i >> 1 & 1, i & 1};
                float dv = d[o[0]][o[1]][o[2]];
                for (int k = 0; k < 3; k++) {
                    int a = (k + 1) % 3, b = (k + 2) % 3;
                    r.n[k] -= (o[k] ? 1 : -1) * dv * (o[a] ? f[a] : 1 - f[a]) * (o[b] ? f[b] : 1 - f[b]);
                }
            }
            float len = std::sqrt(r.n[0] * r.n[0] + r.n[1] * r.n[1] + r.n[2] * r.n[2]);
            for (int k = 0; k < 3; k++)
                r.n[k] = len > 1e-6f ? r.n[k] / len : (k == 1 ? 1.0f : 0.0f);
            return r;
        };
        float alpha = pass ? waterAlpha : 1.0f;
        auto put = [&](const Corner& c) {
            out.insert(out.end(), {c.p[0], c.p[1], c.p[2], c.n[0], c.n[1], c.n[2], c.c[0], c.c[1], c.c[2], alpha});
        };
        for (int x = 0; x < N; x++)
            for (int y = 0; y < N; y++)
                for (int z = 0; z < N; z++)
                    for (int axis = 0; axis < 3; axis++) {
                        int o[3] = {x, y, z}, e[3] = {x, y, z};
                        e[axis]++;
                        float s = density(o[0], o[1], o[2]), t = density(e[0], e[1], e[2]);
                        bool in0 = s >= 0.5f, in1 = t >= 0.5f;
                        if (in0 == in1)
                            continue;
                        if (pass) { // only where water meets air
                            Voxel q = in0 ? at(o[0], o[1], o[2]) : at(e[0], e[1], e[2]);
                            if (q.mat != 1)
                                continue;
                        }
                        int a = (axis + 1) % 3, b = (axis + 2) % 3;
                        Corner q[4];
                        for (int i = 0; i < 4; i++) {
                            int c[3] = {x, y, z};
                            c[a] -= (i == 0 || i == 3) ? 1 : 0;
                            c[b] -= (i == 0 || i == 1) ? 1 : 0;
                            q[i] = corner(c[0], c[1], c[2]);
                        }
                        static const int front[6] = {0, 1, 2, 0, 2, 3}, back[6] = {0, 2, 1, 0, 3, 2};
                        for (int i : in0 ? front : back)
                            put(q[i]);
                    }
    }
}

template <class F> void Terrain::fill(const float lo[3], const float hi[3], int mat, F coverage) {
    int a[3], b[3];
    double count = 1;
    for (int i = 0; i < 3; i++) {
        if (!std::isfinite(lo[i]) || !std::isfinite(hi[i]))
            return;
        a[i] = (int)std::floor(std::max(lo[i], -30000.0f) / CELL);
        b[i] = (int)std::floor(std::min(hi[i], 30000.0f) / CELL);
        count *= std::max(0, b[i] - a[i] + 1);
    }
    if (count > 8.0e6)
        return;
    version++;
    for (int x = a[0]; x <= b[0]; x++)
        for (int y = a[1]; y <= b[1]; y++)
            for (int z = a[2]; z <= b[2]; z++) {
                float c = std::clamp(coverage((x + 0.5f) * CELL, (y + 0.5f) * CELL, (z + 0.5f) * CELL), 0.0f, 1.0f);
                int full = (int)std::lround(c * 255);
                if (!full)
                    continue;
                Voxel v = get(x, y, z);
                if (mat == 0)
                    v.full = (uint8_t)std::min<int>(v.full, 255 - full);
                else {
                    if (v.mat == 0 || full >= 128 || full >= v.full)
                        v.mat = (uint8_t)mat;
                    v.full = (uint8_t)std::max<int>(v.full, full);
                }
                set(x, y, z, v);
            }
}

// Roblox's saved terrain. Layout from rbx-dom's docs/smooth-grid.md (pull request 444, MIT): chunks of 32^3 voxels,
// each a position relative to the last one and runs of [material and flags, fullness?, repeats?, water?].
bool Terrain::load(const std::vector<uint8_t>& b) {
    static const int GRID[] = {1792, 2048, 1280, 800, 816, 848, 1296, 528, 896, 1552, 1328, 912, 1344, 788, 1360, 804, 1376, 880, 1536, 1284, 1392, 820, 836};
    constexpr int SIDE = 32;
    if (b.size() < 2 || b[0] != 1 || b[1] != 5)
        return b.empty();
    int kindFor[64] = {};
    for (int i = 0; i < 23; i++)
        kindFor[i] = std::max(kindOf(GRID[i]), 0);
    for (int i = 23; i < 64; i++)
        kindFor[i] = kindOf(1360); // something newer than us: ground
    // Descriptions differ on the byte order of positions. The wrong one gives chunks millions of studs away.
    for (bool big : {true, false}) {
        std::unordered_map<int, Chunk> made;
        int64_t at[3] = {0, 0, 0};
        size_t p = 2;
        bool ok = true;
        while (ok && p < b.size()) {
            if (p + 12 > b.size()) {
                ok = false;
                break;
            }
            for (int axis = 0; axis < 3; axis++) {
                uint32_t v = 0;
                for (int k = 0; k < 4; k++)
                    v |= (uint32_t)b[p + k * 3 + axis] << (big ? 24 - 8 * k : 8 * k);
                at[axis] += (int32_t)v;
                ok &= std::llabs(at[axis]) <= 65536;
            }
            p += 12;
            for (int i = 0; ok && i < SIDE * SIDE * SIDE;) {
                if (p >= b.size()) {
                    ok = false;
                    break;
                }
                uint8_t flags = b[p++];
                if (p + ((flags >> 6) & 1) + (flags >> 7) > b.size()) {
                    ok = false;
                    break;
                }
                Voxel v{(uint8_t)kindFor[flags & 63], 255};
                if (flags & 64)
                    v.full = b[p++];
                int run = 1;
                if (flags & 128) {
                    int more = b[p++];
                    if (more)
                        run += more;
                    else if (p < b.size()) {
                        uint8_t water = b[p++];
                        // ours hold one thing each: keep whichever there is more of
                        if (water > v.full || v.mat == 0)
                            v = {1, water};
                    } else
                        ok = false;
                }
                if (v.mat == 0 || v.full == 0)
                    v = {};
                for (; run-- && i < SIDE * SIDE * SIDE; i++) {
                    int64_t x = at[0] * SIDE + i % SIDE, y = at[1] * SIDE + i / (SIDE * SIDE), z = at[2] * SIDE + i / SIDE % SIDE;
                    if (v.mat == 0 || std::llabs(x) >= 8000 || std::llabs(y) >= 8000 || std::llabs(z) >= 8000)
                        continue;
                    int cx = down((int)x), cy = down((int)y), cz = down((int)z);
                    made[key(cx, cy, cz)].v[((x - cx * N) * N + (y - cy * N)) * N + (z - cz * N)] = v;
                    wet |= v.mat == 1;
                }
            }
        }
        if (!ok)
            continue;
        version++;
        for (auto& [k, c] : made) {
            chunks[k] = c;
            int cx = ((k >> 20) & 1023) - 512, cy = ((k >> 10) & 1023) - 512, cz = (k & 1023) - 512;
            for (int i = -1; i <= 1; i++)
                for (int j = -1; j <= 1; j++)
                    for (int l = -1; l <= 1; l++) {
                        int n = key(cx + i, cy + j, cz + l);
                        dirty.insert(n);
                        stale.insert(n);
                        meshVersion[n] = version;
                    }
        }
        return true;
    }
    return false;
}

std::vector<double> Terrain::command(const std::string& name, const std::vector<double>& a) {
    // how much of a voxel centred at l is between -h and h
    auto cover = [](float l, float h) { return std::clamp(std::min(l + CELL / 2, h) - std::max(l - CELL / 2, -h), 0.0f, CELL) / CELL; };
    size_t n = a.size();
    if ((name == "block" || name == "wedge") && n >= 16) {
        int mat = kindOf((int)a[15]);
        if (mat < 0)
            return {0};
        float h[3] = {(float)a[12] / 2, (float)a[13] / 2, (float)a[14] / 2}, lo[3], hi[3];
        for (int i = 0; i < 3; i++) {
            float r = 0;
            for (int k = 0; k < 3; k++)
                r += std::abs((float)a[3 + i * 3 + k]) * h[k];
            lo[i] = (float)a[i] - r - 2;
            hi[i] = (float)a[i] + r + 2;
        }
        bool wedge = name == "wedge";
        fill(lo, hi, mat, [&](float x, float y, float z) {
            float d[3] = {x - (float)a[0], y - (float)a[1], z - (float)a[2]}, l[3];
            for (int k = 0; k < 3; k++)
                l[k] = d[0] * (float)a[3 + k] + d[1] * (float)a[6 + k] + d[2] * (float)a[9 + k];
            float c = cover(l[0], h[0]) * cover(l[1], h[1]) * cover(l[2], h[2]);
            if (wedge && c > 0) { // tall at +Z
                float top = h[2] > 0 ? l[2] / h[2] * h[1] : 0;
                c *= std::clamp((top - l[1]) / CELL + 0.5f, 0.0f, 1.0f);
            }
            return c;
        });
    } else if (name == "ball" && n >= 5) {
        int mat = kindOf((int)a[4]);
        if (mat < 0)
            return {0};
        float r = (float)a[3], lo[3], hi[3];
        for (int i = 0; i < 3; i++) {
            lo[i] = (float)a[i] - r - 2;
            hi[i] = (float)a[i] + r + 2;
        }
        fill(lo, hi, mat, [&](float x, float y, float z) {
            float dx = x - (float)a[0], dy = y - (float)a[1], dz = z - (float)a[2];
            return (r - std::sqrt(dx * dx + dy * dy + dz * dz)) / CELL + 0.5f;
        });
    } else if (name == "cylinder" && n >= 15) { // stands along its Y axis
        int mat = kindOf((int)a[14]);
        if (mat < 0)
            return {0};
        float h = (float)a[12] / 2, r = (float)a[13], reach = std::sqrt(h * h + r * r) + 2, lo[3], hi[3];
        for (int i = 0; i < 3; i++) {
            lo[i] = (float)a[i] - reach;
            hi[i] = (float)a[i] + reach;
        }
        fill(lo, hi, mat, [&](float x, float y, float z) {
            float d[3] = {x - (float)a[0], y - (float)a[1], z - (float)a[2]}, l[3];
            for (int k = 0; k < 3; k++)
                l[k] = d[0] * (float)a[3 + k] + d[1] * (float)a[6 + k] + d[2] * (float)a[9 + k];
            return cover(l[1], h) * std::clamp((r - std::sqrt(l[0] * l[0] + l[2] * l[2])) / CELL + 0.5f, 0.0f, 1.0f);
        });
    } else if (name == "replace" && n >= 8) {
        int from = kindOf((int)a[6]), to = kindOf((int)a[7]);
        if (from < 0 || to < 0)
            return {0};
        float lo[3] = {(float)a[0], (float)a[1], (float)a[2]}, hi[3] = {(float)a[3] - 0.01f, (float)a[4] - 0.01f, (float)a[5] - 0.01f};
        version++;
        int p[3], q[3];
        double count = 1;
        for (int i = 0; i < 3; i++) {
            p[i] = (int)std::floor(std::clamp(lo[i], -30000.0f, 30000.0f) / CELL);
            q[i] = (int)std::floor(std::clamp(hi[i], -30000.0f, 30000.0f) / CELL);
            count *= std::max(0, q[i] - p[i] + 1);
        }
        if (count > 8.0e6)
            return {0};
        for (int x = p[0]; x <= q[0]; x++)
            for (int y = p[1]; y <= q[1]; y++)
                for (int z = p[2]; z <= q[2]; z++) {
                    Voxel v = get(x, y, z);
                    if (v.mat == from) {
                        v.mat = (uint8_t)to;
                        if (from == 0)
                            v.full = 255;
                        set(x, y, z, v);
                    }
                }
    } else if (name == "clear")
        clear();
    else if (name == "read" && n >= 6) { // first voxel, how many; gives material, fullness...
        std::vector<double> out;
        if (a[3] * a[4] * a[5] > 4.2e6)
            return out;
        for (int x = 0; x < (int)a[3]; x++)
            for (int y = 0; y < (int)a[4]; y++)
                for (int z = 0; z < (int)a[5]; z++) {
                    Voxel v = get((int)a[0] + x, (int)a[1] + y, (int)a[2] + z);
                    out.push_back(kinds[v.mat].value);
                    out.push_back(v.full / 255.0);
                }
        return out;
    } else if (name == "write" && n >= 6) {
        version++;
        size_t i = 6;
        for (int x = 0; x < (int)a[3]; x++)
            for (int y = 0; y < (int)a[4]; y++)
                for (int z = 0; z < (int)a[5]; z++, i += 2) {
                    if (i + 1 >= n)
                        return {0};
                    int mat = kindOf((int)a[i]);
                    set((int)a[0] + x, (int)a[1] + y, (int)a[2] + z, {(uint8_t)std::max(mat, 0), (uint8_t)std::lround(std::clamp(a[i + 1], 0.0, 1.0) * 255)});
                }
    } else if (name == "load" && n >= 1) { // a place file's SmoothGrid: how many bytes, then six bytes per number
        size_t size = (size_t)std::max(a[0], 0.0);
        if (n < 1 + (size + 5) / 6)
            return {0};
        std::vector<uint8_t> bytes(size);
        for (size_t i = 0; i < size; i++)
            bytes[i] = (uint8_t)((uint64_t)a[1 + i / 6] >> (8 * (i % 6)));
        return {load(bytes) ? 1.0 : 0.0};
    } else if (name == "color" && n >= 4) {
        int mat = kindOf((int)a[0]);
        if (mat > 0) {
            kinds[mat].r = (float)a[1];
            kinds[mat].g = (float)a[2];
            kinds[mat].b = (float)a[3];
            recolor();
        }
    } else if (name == "getcolor" && n >= 1) {
        int mat = kindOf((int)a[0]);
        if (mat >= 0)
            return {kinds[mat].r, kinds[mat].g, kinds[mat].b};
    } else if (name == "water" && n >= 1) {
        waterAlpha = std::clamp(1 - (float)a[0], 0.05f, 0.95f);
        recolor();
    } else if (name == "count") {
        double total = 0;
        for (auto& [k, c] : chunks)
            for (auto& v : c.v)
                total += v.mat != 0;
        return {total};
    } else if (name == "at" && n >= 3)
        return {(double)materialAt((float)a[0], (float)a[1], (float)a[2])};
    return {1};
}

} // namespace codr
