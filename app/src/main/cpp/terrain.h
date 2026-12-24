// Smooth terrain: 4-stud voxels holding a material and how full they are, like Roblox's.
#pragma once

#include <cstdint>
#include <map>
#include <set>
#include <string>
#include <unordered_map>
#include <vector>

namespace codr {

class Terrain {
public:
    static constexpr int N = 16;      // voxels along a chunk
    static constexpr float CELL = 4;  // studs along a voxel
    static constexpr int FLOATS = 10; // x,y,z, nx,ny,nz, r,g,b,a

    int version = 0;
    bool solidWater = false;

    Terrain();
    void clear();
    std::vector<int> takeDirty();
    std::vector<int> changedSince(int since) const;
    // Triangles of a chunk's surface, three vertices each.
    const std::vector<float>& mesh(int chunk);
    // Roblox's Enum.Material number at a point (1792 is air).
    int materialAt(float x, float y, float z) const;
    bool waterAt(float x, float y, float z) const { return materialAt(x, y, z) == 2048; }
    bool hasWater() const { return wet; }
    bool waterHeightAt(float x, float z, float y) const { return waterAt(x, y, z); }
    std::vector<double> command(const std::string& name, const std::vector<double>& a);

private:
    struct Voxel {
        uint8_t mat = 0; // index into kinds, 0 is air
        uint8_t full = 0;
    };
    struct Chunk {
        Voxel v[N * N * N];
        int version = 0;
    };
    struct Kind {
        int value;
        float r, g, b;
    };
    std::vector<Kind> kinds;
    float waterAlpha = 0.65f;
    bool wet = false;
    std::unordered_map<int, Chunk> chunks;
    std::unordered_map<int, std::vector<float>> meshes;
    std::unordered_map<int, int> meshVersion;
    std::set<int> dirty, stale;

    static int key(int cx, int cy, int cz) { return ((cx + 512) & 1023) << 20 | ((cy + 512) & 1023) << 10 | ((cz + 512) & 1023); }
    static int down(int v) { return v >= 0 ? v / N : -((-v + N - 1) / N); }
    static bool inside(int v) { return v >= -8000 && v < 8000; }
    int kindOf(int value) const;
    Voxel get(int x, int y, int z) const;
    void set(int x, int y, int z, Voxel v);
    void recolor();
    bool load(const std::vector<uint8_t>& grid);
    template <class F> void fill(const float lo[3], const float hi[3], int mat, F coverage);
    void build(int chunk, std::vector<float>& out) const;
};

} // namespace codr
