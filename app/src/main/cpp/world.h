// The 3D Workspace's physical world: parts, assemblies, constraints, movers, the player's
// character and NPCs, on top of Jolt Physics. Units are Roblox's: studs, seconds, Y up.
// Not thread safe; the owner (Scene.kt, or the desktop test tool) serialises access.
#pragma once

#include <memory>
#include <string>
#include <vector>

namespace codr {

// Order of the numbers in a part update, see shim.luau `emitPart`. Shorter arrays are allowed.
enum PartField {
    PF_SHAPE = 0, PF_POS = 1, PF_SIZE = 4, PF_ROT = 7, PF_COLOR = 16, PF_TRANSPARENCY = 19,
    PF_ANCHORED = 20, PF_COLLIDE = 21, PF_SETPOS = 22, PF_MATERIAL = 23, PF_DENSITY = 24, PF_FRICTION = 25,
    PF_ELASTICITY = 26, PF_FRICTION_WEIGHT = 27, PF_ELASTICITY_WEIGHT = 28, PF_FLAGS = 29, PF_GROUP = 30, PF_REFLECTANCE = 31,
    PF_COUNT = 32
};
enum PartFlag { FLAG_TOUCH = 1, FLAG_MASSLESS = 2, FLAG_QUERY = 4, FLAG_TRUSS = 8 };

class World {
public:
    World();
    ~World();

    void setPart(int id, const double* fields, int count);
    void removePart(int id);
    void clear();

    void step(double dt);

    // 12 numbers: position, then rotation row by row. False if there's no such part.
    bool transform(int id, double* out);
    // Every part physics can move: id, then 12 numbers, repeated.
    void moving(std::vector<double>& out);
    // a, b, 1 (started touching) or 0 (stopped), repeated. Clears the list.
    std::vector<int> pollTouches();

    // Everything else scripts and the app ask for, by name. See World::command in world.cpp.
    std::vector<double> command(const std::string& name, const std::vector<double>& args);

    // Terrain surface for drawing. Bumped when it changes; vertices are x,y,z, nx,ny,nz, r,g,b,a.
    int terrainVersion() const;
    std::vector<int> terrainChanges(int sinceVersion);
    std::vector<float> terrainMesh(int chunk);

private:
    struct Impl;
    std::unique_ptr<Impl> d;
};

} // namespace codr
