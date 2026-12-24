#include "world.h"

#include <Jolt/Jolt.h>

#include <Jolt/Core/Factory.h>
#include <Jolt/Core/JobSystemSingleThreaded.h>
#include <Jolt/Core/TempAllocator.h>
#include <Jolt/Physics/Body/BodyCreationSettings.h>
#include <Jolt/Physics/Body/BodyLock.h>
#include <Jolt/Physics/Character/CharacterVirtual.h>
#include <Jolt/Physics/Collision/CastResult.h>
#include <Jolt/Physics/Collision/CollideShape.h>
#include <Jolt/Physics/Collision/CollisionCollectorImpl.h>
#include <Jolt/Physics/Collision/RayCast.h>
#include <Jolt/Physics/Collision/ShapeCast.h>
#include <Jolt/Physics/Collision/Shape/BoxShape.h>
#include <Jolt/Physics/Collision/Shape/ConvexHullShape.h>
#include <Jolt/Physics/Collision/Shape/CylinderShape.h>
#include <Jolt/Physics/Collision/Shape/MeshShape.h>
#include <Jolt/Physics/Collision/Shape/RotatedTranslatedShape.h>
#include <Jolt/Physics/Collision/Shape/SphereShape.h>
#include <Jolt/Physics/Collision/Shape/StaticCompoundShape.h>
#include <Jolt/Physics/Constraints/DistanceConstraint.h>
#include <Jolt/Physics/Constraints/HingeConstraint.h>
#include <Jolt/Physics/Constraints/PointConstraint.h>
#include <Jolt/Physics/Constraints/SixDOFConstraint.h>
#include <Jolt/Physics/Constraints/SliderConstraint.h>
#include <Jolt/Physics/Constraints/SwingTwistConstraint.h>
#include <Jolt/Physics/PhysicsSystem.h>
#include <Jolt/RegisterTypes.h>

#include <algorithm>
#include <cmath>
#include <cstdarg>
#include <map>
#include <mutex>
#include <set>
#include <unordered_map>

#include "terrain.h"

using namespace JPH;

namespace codr {
namespace {

constexpr ObjectLayer STATIC_LAYER = 0;
constexpr ObjectLayer MOVING_LAYER = 1;
constexpr int TERRAIN_ID = -2;     // "part" id reported for terrain
constexpr int CHARACTER_ID = -3;   // the player's inner body
constexpr float HUGE_FORCE = 1.0e12f;

class BroadPhase final : public BroadPhaseLayerInterface {
public:
    uint GetNumBroadPhaseLayers() const override { return 2; }
    BroadPhaseLayer GetBroadPhaseLayer(ObjectLayer l) const override { return BroadPhaseLayer((BroadPhaseLayer::Type)l); }
#if defined(JPH_EXTERNAL_PROFILE) || defined(JPH_PROFILE_ENABLED)
    const char* GetBroadPhaseLayerName(BroadPhaseLayer) const override { return "layer"; }
#endif
};
class ObjectVsBroad final : public ObjectVsBroadPhaseLayerFilter {
public:
    bool ShouldCollide(ObjectLayer a, BroadPhaseLayer b) const override { return a == MOVING_LAYER || b == BroadPhaseLayer(MOVING_LAYER); }
};
class ObjectPairs final : public ObjectLayerPairFilter {
public:
    bool ShouldCollide(ObjectLayer a, ObjectLayer b) const override { return a == MOVING_LAYER || b == MOVING_LAYER; }
};

void startJolt() {
    static std::once_flag once;
    std::call_once(once, [] {
        RegisterDefaultAllocator();
        Factory::sInstance = new Factory();
        RegisterTypes();
    });
}

float finite(double v, float fallback = HUGE_FORCE) {
    return std::isfinite(v) ? (float)std::clamp(v, -(double)HUGE_FORCE, (double)HUGE_FORCE) : fallback;
}

// position + row-major 3x3, the way the Luau side writes a CFrame
Mat44 fromCF(const double* v) {
    return Mat44(Vec4((float)v[3], (float)v[6], (float)v[9], 0), Vec4((float)v[4], (float)v[7], (float)v[10], 0),
                 Vec4((float)v[5], (float)v[8], (float)v[11], 0), Vec4((float)v[0], (float)v[1], (float)v[2], 1));
}
void toCF(Mat44Arg m, double* out) {
    for (int i = 0; i < 3; i++)
        out[i] = m(i, 3);
    for (int r = 0; r < 3; r++)
        for (int c = 0; c < 3; c++)
            out[3 + r * 3 + c] = m(r, c);
}
// scripts can hand over slightly skewed matrices; physics needs clean ones
Quat rotationOf(Mat44Arg m) {
    Vec3 x = m.GetAxisX().NormalizedOr(Vec3::sAxisX());
    Vec3 y = m.GetAxisY();
    y = (y - x * x.Dot(y)).NormalizedOr(x.GetNormalizedPerpendicular());
    Mat44 clean(Vec4(x, 0), Vec4(y, 0), Vec4(x.Cross(y), 0), Vec4(0, 0, 0, 1));
    return clean.GetQuaternion().Normalized();
}

struct Part {
    int id = 0;
    int shape = 1;
    Vec3 size = Vec3(4, 1, 2);
    Mat44 at = Mat44::sIdentity(); // world transform
    bool anchored = false, collide = true, touch = true, massless = false, query = true, truss = false;
    float density = 0.7f, friction = 0.3f, elasticity = 0.5f, frictionWeight = 1, elasticityWeight = 1;
    int group = 0;
    Vec3 surface = Vec3::sZero(); // velocity given to an anchored part: a conveyor belt
    int assembly = 0;
    bool offAxisCenter() const { return shape == 3 || shape == 4; }
};

struct Assembly {
    BodyID body;
    std::vector<int> members;
    std::vector<Mat44> local; // member relative to the body's origin
    bool fixed = false;
    bool upright = false; // an NPC: may turn but not tip over
    int carriedBy = 0;    // body part of the player this is welded to
    Mat44 carryOffset = Mat44::sIdentity();
};

// A weld from one of the player's body parts to something it holds or wears.
struct Carry {
    int body, part;
    Mat44 offset;
};

// An NPC's arm or leg, swung while walking (only for looks).
struct Limb {
    int root;
    float sign;
    float pivot;
};

struct WeldDesc {
    int a, b;
    Mat44 offset; // b relative to a
};

enum ConType { CON_WELD = 0, CON_HINGE = 1, CON_SLIDER = 2, CON_CYLINDER = 3, CON_ROPE = 4, CON_ROD = 5, CON_SPRING = 6, CON_BALL = 7, CON_UNIVERSAL = 8 };
struct ConDesc {
    int type = 0, a = 0, b = 0;
    Mat44 cfA = Mat44::sIdentity(), cfB = Mat44::sIdentity();
    std::vector<double> p;
    Ref<TwoBodyConstraint> live;
    double param(size_t i, double d = 0) const { return i < p.size() ? p[i] : d; }
};

enum MoverType { MOVE_POSITION = 0, MOVE_ORIENTATION = 1, MOVE_LINEAR_VELOCITY = 2, MOVE_ANGULAR_VELOCITY = 3, MOVE_FORCE = 4, MOVE_TORQUE = 5 };
struct Mover {
    int type = 0, part = 0;
    Mat44 at = Mat44::sIdentity(); // attachment relative to the part
    std::vector<double> p;
    double param(size_t i, double d = 0) const { return i < p.size() ? p[i] : d; }
};

struct Npc {
    int root = 0;
    Vec3 move = Vec3::sZero();
    float speed = 16, jumpPower = 50;
    bool jump = false, grounded = false;
    float cycle = 0, swing = 0;
};

struct Player {
    Ref<CharacterVirtual> body;
    int ids[7] = {};
    float walkSpeed = 16, jumpPower = 50, facing = 0, vy = 0;
    Vec3 push = Vec3::sZero(); // extra sideways speed from knockback
    double inX = 0, inZ = 0;
    bool jumpHeld = false, alive = true, grounded = false, fell = false, climbing = false;
    int floorId = 0;
    double autoX = 0, autoZ = 0; // Humanoid:MoveTo and Move, used when the joystick is idle
    bool autoJump = false, holding = false, swimming = false, jumped = false;
    int seat = 0;
    Mat44 seatOffset = Mat44::sIdentity();
    float cycle = 0, swing = 0;
};

using Pair = std::pair<int, int>;
Pair pairOf(int a, int b) { return a < b ? Pair(a, b) : Pair(b, a); }

} // namespace

struct World::Impl final : public ContactListener, public CharacterContactListener {
    BroadPhase broad;
    ObjectVsBroad objectVsBroad;
    ObjectPairs objectPairs;
    PhysicsSystem physics;
    TempAllocatorImplWithMallocFallback temp{16 * 1024 * 1024};
    JobSystemSingleThreaded jobs{cMaxPhysicsJobs};

    std::map<int, Part> parts;
    std::unordered_map<int, Assembly> assemblies; // keyed by first member's id
    std::map<int, WeldDesc> welds;
    std::map<int, ConDesc> cons;
    std::map<int, Mover> movers;
    std::map<int, Npc> npcs; // keyed by root part
    std::map<int, Carry> carries;
    std::map<int, Limb> limbs;
    std::set<Pair> noCollide;
    std::set<Pair> groupsOff;
    std::set<int> dirtyParts;
    std::map<Pair, int> contacts; // number of touching shapes per pair of parts
    std::set<Pair> parked;        // touching pairs whose bodies fell asleep
    std::vector<std::pair<Pair, bool>> changes;
    std::set<Pair> charTouching;
    std::vector<int> touchLog;
    std::unique_ptr<Player> player;
    Terrain terrain;
    std::map<int, BodyID> terrainBodies;
    float gravity = 196.2f;
    double leftover = 0;

    BodyInterface& bodies() { return physics.GetBodyInterfaceNoLock(); }

    Impl() {
        physics.Init(16384, 0, 65536, 16384, broad, objectVsBroad, objectPairs);
        PhysicsSettings s = physics.GetPhysicsSettings();
        // Jolt's defaults assume metres and 9.8; everything here is about 20 times faster
        s.mMinVelocityForRestitution = 6;
        s.mPointVelocitySleepThreshold = 0.15f;
        s.mNumVelocitySteps = 12;
        s.mNumPositionSteps = 4;
        physics.SetPhysicsSettings(s);
        physics.SetContactListener(this);
        setGravity(196.2f);
    }
    ~Impl() override { clear(); }

    void setGravity(float g) {
        gravity = g;
        physics.SetGravity(Vec3(0, -g, 0));
    }

    void clear() {
        player.reset();
        for (auto& [id, c] : cons)
            if (c.live)
                physics.RemoveConstraint(c.live);
        cons.clear();
        for (auto& [k, a] : assemblies)
            dropBody(a.body);
        assemblies.clear();
        for (auto& [k, b] : terrainBodies)
            dropBody(b);
        terrainBodies.clear();
        terrain.clear();
        parts.clear();
        welds.clear();
        movers.clear();
        npcs.clear();
        carries.clear();
        limbs.clear();
        noCollide.clear();
        groupsOff.clear();
        dirtyParts.clear();
        contacts.clear();
        parked.clear();
        changes.clear();
        charTouching.clear();
        touchLog.clear();
        setGravity(196.2f);
        leftover = 0;
    }

    void dropBody(BodyID& b) {
        if (!b.IsInvalid()) {
            bodies().RemoveBody(b);
            bodies().DestroyBody(b);
            b = BodyID();
        }
    }

    // ---- shapes and assemblies --------------------------------------------------------------

    static ShapeRefC shapeOf(const Part& p) {
        Vec3 h = Vec3::sMax(p.size * 0.5f, Vec3::sReplicate(0.01f));
        float round = std::min(0.05f, h.ReduceMin() * 0.2f);
        ShapeRefC s;
        float density = std::max(p.massless ? 0.0001f : p.density, 0.0001f);
        switch (p.shape) {
        case 0: {
            auto* ball = new SphereShape(h.ReduceMin());
            ball->SetDensity(density);
            return ball;
        }
        case 2: { // Roblox cylinders lie along X, Jolt's stand along Y
            float r = std::min(h.GetY(), h.GetZ());
            auto* cyl = new CylinderShape(h.GetX(), r, std::min(round, std::min(h.GetX(), r) * 0.5f));
            cyl->SetDensity(density);
            return new RotatedTranslatedShape(Vec3::sZero(), Quat::sRotation(Vec3::sAxisZ(), JPH_PI * 0.5f), cyl);
        }
        case 3:
        case 4: {
            float x = h.GetX(), y = h.GetY(), z = h.GetZ();
            Array<Vec3> pts;
            if (p.shape == 3) // tall at the back (+Z)
                pts = {Vec3(-x, -y, -z), Vec3(x, -y, -z), Vec3(-x, -y, z), Vec3(x, -y, z), Vec3(-x, y, z), Vec3(x, y, z)};
            else // corner wedge: one tall corner at +X, -Z
                pts = {Vec3(-x, -y, -z), Vec3(x, -y, -z), Vec3(-x, -y, z), Vec3(x, -y, z), Vec3(x, y, -z)};
            ConvexHullShapeSettings hull(pts, round);
            hull.SetDensity(density);
            auto r = hull.Create();
            if (r.IsValid())
                return r.Get();
            break;
        }
        }
        auto* box = new BoxShape(h, round);
        box->SetDensity(density);
        return box;
    }

    Part* find(int id) {
        auto it = parts.find(id);
        return it == parts.end() ? nullptr : &it->second;
    }
    Assembly* assemblyOf(int id) {
        Part* p = find(id);
        if (!p)
            return nullptr;
        auto it = assemblies.find(p->assembly);
        return it == assemblies.end() ? nullptr : &it->second;
    }

    void destroyAssembly(int key) {
        auto it = assemblies.find(key);
        if (it == assemblies.end())
            return;
        for (auto& [id, c] : cons) {
            if (!c.live)
                continue;
            Part *a = find(c.a), *b = find(c.b);
            if ((a && a->assembly == key) || (b && b->assembly == key) || !a || !b) {
                physics.RemoveConstraint(c.live);
                c.live = nullptr;
            }
        }
        dropBody(it->second.body);
        assemblies.erase(it);
    }

    // Rebuilds whatever changed since the last call. Cheap when nothing did.
    void flush() {
        if (dirtyParts.empty())
            return;
        std::set<int> todo;
        todo.swap(dirtyParts);
        // everything joined to a changed part by welds, before and after the change
        std::map<int, std::vector<std::pair<int, const WeldDesc*>>> joined;
        for (auto& [id, w] : welds)
            if (find(w.a) && find(w.b) && w.a != w.b) {
                joined[w.a].push_back({w.b, &w});
                joined[w.b].push_back({w.a, &w});
            }
        std::map<int, std::pair<Vec3, Vec3>> speeds;
        std::set<int> oldKeys;
        for (int id : std::set<int>(todo)) {
            if (Part* p = find(id))
                oldKeys.insert(p->assembly);
        }
        for (int key : oldKeys) {
            auto it = assemblies.find(key);
            if (it == assemblies.end())
                continue;
            Vec3 lin = Vec3::sZero(), ang = Vec3::sZero();
            if (!it->second.fixed)
                bodies().GetLinearAndAngularVelocity(it->second.body, lin, ang);
            for (int m : it->second.members) {
                todo.insert(m);
                speeds[m] = {lin, ang};
            }
            destroyAssembly(key);
        }
        std::set<int> done;
        std::vector<int> queue(todo.begin(), todo.end());
        for (size_t qi = 0; qi < queue.size(); qi++) {
            int root = queue[qi];
            Part* rp = find(root);
            if (!rp || done.count(root))
                continue;
            // walk the welds from here; welded parts snap to where the weld says they belong
            std::vector<int> members{root};
            done.insert(root);
            for (size_t i = 0; i < members.size(); i++) {
                auto j = joined.find(members[i]);
                if (j == joined.end())
                    continue;
                for (auto& [other, w] : j->second) {
                    if (!done.insert(other).second)
                        continue;
                    Part *from = find(members[i]), *to = find(other);
                    if (to->assembly != root && assemblies.count(to->assembly)) {
                        // joined to something that wasn't in the list: take it apart as well
                        for (int m : assemblies[to->assembly].members)
                            queue.push_back(m);
                        destroyAssembly(to->assembly);
                    }
                    if (!to->anchored || from->anchored)
                        to->at = from->at * (w->a == members[i] ? w->offset : w->offset.InversedRotationTranslation());
                    members.push_back(other);
                }
            }
            build(root, members, speeds.count(root) ? speeds[root] : std::pair<Vec3, Vec3>(Vec3::sZero(), Vec3::sZero()));
        }
        for (auto& [id, c] : cons)
            if (!c.live)
                connect(c);
        optimizeSoon = true;
    }
    bool optimizeSoon = false;

    void build(int key, const std::vector<int>& members, std::pair<Vec3, Vec3> speed) {
        Assembly a;
        a.members = members;
        Part& root = parts[key];
        Mat44 origin = Mat44::sRotationTranslation(rotationOf(root.at), root.at.GetTranslation());
        Mat44 inverse = origin.InversedRotationTranslation();
        ShapeRefC shape;
        if (members.size() == 1) {
            shape = shapeOf(root);
            a.local.push_back(Mat44::sIdentity());
            a.fixed = root.anchored;
        } else {
            StaticCompoundShapeSettings all;
            for (int m : members) {
                Part& p = parts[m];
                Mat44 local = inverse * p.at;
                local = Mat44::sRotationTranslation(rotationOf(local), local.GetTranslation());
                a.local.push_back(local);
                all.AddShape(local.GetTranslation(), local.GetQuaternion().Normalized(), shapeOf(p), (uint32)m);
                a.fixed |= p.anchored;
            }
            auto r = all.Create();
            shape = r.IsValid() ? r.Get() : shapeOf(root);
        }
        for (int m : members) {
            parts[m].assembly = key;
            a.upright |= npcs.count(m) != 0;
        }
        for (auto& [id, c] : carries)
            for (size_t i = 0; i < members.size(); i++)
                if (members[i] == c.part && isPlayer(c.body) && player->alive) {
                    a.carriedBy = c.body;
                    a.carryOffset = c.offset * a.local[i].InversedRotationTranslation();
                    a.fixed = false;
                }
        if (a.carriedBy) {
            double cf[12];
            transformNow(a.carriedBy, cf);
            origin = fromCF(cf) * a.carryOffset;
            for (size_t i = 0; i < members.size(); i++)
                parts[members[i]].at = origin * a.local[i];
        }
        BodyCreationSettings s(shape, origin.GetTranslation(), origin.GetQuaternion().Normalized(),
                               a.fixed ? EMotionType::Static : EMotionType::Dynamic, a.fixed ? STATIC_LAYER : MOVING_LAYER);
        s.mUserData = (uint64)(int64_t)key;
        s.mMaxLinearVelocity = 5000;
        s.mMaxAngularVelocity = 200;
        s.mLinearDamping = 0.02f;
        s.mAngularDamping = 0.05f;
        s.mUseManifoldReduction = false; // keeps contacts apart per part, for Touched
        if (a.upright && !a.fixed)
            s.mAllowedDOFs = EAllowedDOFs::TranslationX | EAllowedDOFs::TranslationY | EAllowedDOFs::TranslationZ | EAllowedDOFs::RotationY;
        if (a.carriedBy) { // follows the body and touches things, but doesn't push them
            s.mMotionType = EMotionType::Kinematic;
            s.mIsSensor = true;
            s.mCollideKinematicVsNonDynamic = true;
            s.mAllowSleeping = false;
        }
        Body* b = bodies().CreateBody(s);
        if (!b)
            return; // over the limit: the part is still drawn, it just isn't solid
        a.body = b->GetID();
        bodies().AddBody(a.body, a.fixed ? EActivation::DontActivate : EActivation::Activate);
        if (!a.fixed && !a.carriedBy)
            bodies().SetLinearAndAngularVelocity(a.body, speed.first, speed.second);
        assemblies[key] = std::move(a);
        wakeAround(key);
    }

    void wakeAround(int key) {
        auto it = assemblies.find(key);
        if (it == assemblies.end())
            return;
        AABox box;
        {
            BodyLockRead lock(physics.GetBodyLockInterfaceNoLock(), it->second.body);
            if (!lock.Succeeded())
                return;
            box = lock.GetBody().GetWorldSpaceBounds();
        }
        box.ExpandBy(Vec3::sReplicate(0.5f));
        bodies().ActivateBodiesInAABox(box, {}, SpecifiedObjectLayerFilter(MOVING_LAYER));
    }

    void setPart(int id, const double* f, int n) {
        auto get = [&](int i, double d) { return i < n ? f[i] : d; };
        bool isNew = !parts.count(id);
        Part& p = parts[id];
        Part old = p;
        p.id = id;
        p.shape = (int)f[PF_SHAPE];
        p.size = Vec3((float)f[PF_SIZE], (float)f[PF_SIZE + 1], (float)f[PF_SIZE + 2]);
        p.anchored = f[PF_ANCHORED] != 0;
        p.collide = f[PF_COLLIDE] != 0;
        p.density = (float)get(PF_DENSITY, 0.7);
        p.friction = (float)get(PF_FRICTION, 0.3);
        p.elasticity = (float)get(PF_ELASTICITY, 0.5);
        p.frictionWeight = (float)get(PF_FRICTION_WEIGHT, 1);
        p.elasticityWeight = (float)get(PF_ELASTICITY_WEIGHT, 1);
        int flags = (int)get(PF_FLAGS, FLAG_TOUCH | FLAG_QUERY);
        p.touch = flags & FLAG_TOUCH;
        p.massless = flags & FLAG_MASSLESS;
        p.query = flags & FLAG_QUERY;
        p.truss = flags & FLAG_TRUSS;
        p.group = (int)get(PF_GROUP, 0);
        bool move = isNew || f[PF_SETPOS] != 0;
        if (move) {
            double cf[12];
            for (int i = 0; i < 3; i++)
                cf[i] = f[PF_POS + i];
            for (int i = 0; i < 9; i++)
                cf[3 + i] = f[PF_ROT + i];
            p.at = fromCF(cf);
        }
        bool rebuild = isNew || old.shape != p.shape || old.size != p.size || old.anchored != p.anchored || old.density != p.density || old.massless != p.massless;
        if (rebuild) {
            dirtyParts.insert(id);
            return;
        }
        bool loose = old.collide != p.collide || old.group != p.group || old.friction != p.friction || old.elasticity != p.elasticity || old.touch != p.touch;
        if (!move && !loose)
            return;
        if (dirtyParts.count(id))
            return;
        Assembly* a = assemblyOf(id);
        if (!a) {
            dirtyParts.insert(id);
            return;
        }
        if (move) {
            wakeAround(p.assembly);
            // moving one part of an assembly moves all of it
            Mat44 body = p.at;
            for (size_t i = 0; i < a->members.size(); i++)
                if (a->members[i] == id)
                    body = p.at * a->local[i].InversedRotationTranslation();
            bodies().SetPositionAndRotation(a->body, body.GetTranslation(), rotationOf(body), a->fixed ? EActivation::DontActivate : EActivation::Activate);
            for (size_t i = 0; i < a->members.size(); i++)
                if (a->members[i] != id)
                    parts[a->members[i]].at = body * a->local[i];
        }
        if (loose)
            bodies().InvalidateContactCache(a->body);
        wakeAround(p.assembly);
    }

    void removePart(int id) {
        Part* p = find(id);
        if (!p)
            return;
        Assembly* a = assemblyOf(id);
        if (a) {
            wakeAround(p->assembly);
            for (int m : a->members)
                if (m != id)
                    dirtyParts.insert(m);
            if (a->members.size() > 1) {
                // the rest keep moving as they were
                Vec3 lin = Vec3::sZero(), ang = Vec3::sZero();
                if (!a->fixed)
                    bodies().GetLinearAndAngularVelocity(a->body, lin, ang);
                flushKeeping(id, lin, ang);
            } else
                destroyAssembly(p->assembly);
        }
        dirtyParts.erase(id);
        npcs.erase(id);
        limbs.erase(id);
        for (auto it = carries.begin(); it != carries.end();)
            it = it->second.part == id ? carries.erase(it) : std::next(it);
        if (player && player->seat == id)
            player->seat = 0;
        parts.erase(id);
        for (auto it = welds.begin(); it != welds.end();)
            it = it->second.a == id || it->second.b == id ? welds.erase(it) : std::next(it);
        for (auto it = contacts.begin(); it != contacts.end();)
            it = it->first.first == id || it->first.second == id ? contacts.erase(it) : std::next(it);
        for (auto it = parked.begin(); it != parked.end();)
            it = it->first == id || it->second == id ? parked.erase(it) : std::next(it);
        for (auto it = charTouching.begin(); it != charTouching.end();)
            it = it->first == id || it->second == id ? charTouching.erase(it) : std::next(it);
    }

    void flushKeeping(int without, Vec3 lin, Vec3 ang) {
        int key = parts[without].assembly;
        std::vector<int> rest;
        for (int m : assemblies[key].members)
            if (m != without)
                rest.push_back(m);
        destroyAssembly(key);
        for (auto it = welds.begin(); it != welds.end();)
            it = it->second.a == without || it->second.b == without ? welds.erase(it) : std::next(it);
        dirtyParts.insert(rest.begin(), rest.end());
        parts[without].assembly = 0;
        flush();
        for (int m : rest)
            if (Assembly* a = assemblyOf(m))
                if (!a->fixed)
                    bodies().SetLinearAndAngularVelocity(a->body, lin, ang);
    }

    // ---- constraints ------------------------------------------------------------------------

    void connect(ConDesc& c) {
        Assembly *a = assemblyOf(c.a), *b = assemblyOf(c.b);
        if (!a || !b || a == b || (a->fixed && b->fixed) || a->body.IsInvalid() || b->body.IsInvalid())
            return;
        Mat44 wa = parts[c.a].at * c.cfA, wb = parts[c.b].at * c.cfB;
        auto limits = [](double lo, double hi, float& outLo, float& outHi, float most) {
            outLo = std::clamp(finite(lo, -most), -most, 0.0f);
            outHi = std::clamp(finite(hi, most), 0.0f, most);
        };
        auto free = [] { return SpringSettings(); };
        Ref<TwoBodyConstraintSettings> settings;
        switch (c.type) {
        case CON_HINGE: { // limits on, low, high (degrees), friction...
            auto* s = new HingeConstraintSettings;
            s->mPoint1 = wa.GetTranslation();
            s->mPoint2 = wb.GetTranslation();
            s->mHingeAxis1 = wa.GetAxisX().Normalized();
            s->mHingeAxis2 = wb.GetAxisX().Normalized();
            s->mNormalAxis1 = wa.GetAxisY().Normalized();
            s->mNormalAxis2 = wb.GetAxisY().Normalized();
            if (c.param(0) != 0)
                limits(c.param(1) * JPH_PI / 180, c.param(2) * JPH_PI / 180, s->mLimitsMin, s->mLimitsMax, JPH_PI);
            settings = s;
            break;
        }
        case CON_SLIDER: {
            auto* s = new SliderConstraintSettings;
            s->mPoint1 = wa.GetTranslation();
            s->mPoint2 = wb.GetTranslation();
            s->mSliderAxis1 = wa.GetAxisX().Normalized();
            s->mSliderAxis2 = wb.GetAxisX().Normalized();
            s->mNormalAxis1 = wa.GetAxisY().Normalized();
            s->mNormalAxis2 = wb.GetAxisY().Normalized();
            if (c.param(0) != 0)
                limits(c.param(1), c.param(2), s->mLimitsMin, s->mLimitsMax, 1.0e6f);
            settings = s;
            break;
        }
        case CON_CYLINDER:
        case CON_UNIVERSAL: {
            auto* s = new SixDOFConstraintSettings;
            s->mPosition1 = wa.GetTranslation();
            s->mPosition2 = wb.GetTranslation();
            s->mAxisX1 = wa.GetAxisX().Normalized();
            s->mAxisX2 = wb.GetAxisX().Normalized();
            s->mAxisY1 = wa.GetAxisY().Normalized();
            s->mAxisY2 = wb.GetAxisY().Normalized();
            using A = SixDOFConstraintSettings::EAxis;
            s->MakeFixedAxis(A::TranslationY);
            s->MakeFixedAxis(A::TranslationZ);
            if (c.type == CON_CYLINDER) {
                if (c.param(0) != 0) {
                    float lo, hi;
                    limits(c.param(1), c.param(2), lo, hi, 1.0e6f);
                    s->SetLimitedAxis(A::TranslationX, lo, hi);
                }
                s->MakeFixedAxis(A::RotationY);
                s->MakeFixedAxis(A::RotationZ);
            } else {
                s->MakeFixedAxis(A::TranslationX);
                s->MakeFixedAxis(A::RotationX);
            }
            settings = s;
            break;
        }
        case CON_ROPE:
        case CON_ROD:
        case CON_SPRING: {
            auto* s = new DistanceConstraintSettings;
            s->mPoint1 = wa.GetTranslation();
            s->mPoint2 = wb.GetTranslation();
            float length = std::max(0.0f, finite(c.param(0, 1), 1));
            s->mMinDistance = c.type == CON_ROPE ? 0 : length;
            s->mMaxDistance = length;
            if (c.type == CON_SPRING) // stiffness, damping
                s->mLimitsSpringSettings = SpringSettings(ESpringMode::StiffnessAndDamping, std::max(0.001f, finite(c.param(1))), std::max(0.0f, finite(c.param(2))));
            else
                s->mLimitsSpringSettings = free();
            settings = s;
            break;
        }
        case CON_BALL: {
            if (c.param(0) != 0) { // limits: cone angle, and optionally twist low and high
                auto* s = new SwingTwistConstraintSettings;
                s->mPosition1 = wa.GetTranslation();
                s->mPosition2 = wb.GetTranslation();
                s->mTwistAxis1 = wa.GetAxisX().Normalized();
                s->mTwistAxis2 = wb.GetAxisX().Normalized();
                s->mPlaneAxis1 = wa.GetAxisY().Normalized();
                s->mPlaneAxis2 = wb.GetAxisY().Normalized();
                s->mNormalHalfConeAngle = s->mPlaneHalfConeAngle = std::clamp((float)c.param(1, 45), 0.0f, 180.0f) * JPH_PI / 180;
                s->mTwistMinAngle = -JPH_PI;
                s->mTwistMaxAngle = JPH_PI;
                if (c.param(2) != 0)
                    limits(c.param(3) * JPH_PI / 180, c.param(4) * JPH_PI / 180, s->mTwistMinAngle, s->mTwistMaxAngle, JPH_PI);
                settings = s;
            } else {
                auto* s = new PointConstraintSettings;
                s->mPoint1 = wa.GetTranslation();
                s->mPoint2 = wb.GetTranslation();
                settings = s;
            }
            break;
        }
        default:
            return;
        }
        c.live = bodies().CreateConstraint(settings, a->body, b->body);
        if (c.live)
            physics.AddConstraint(c.live);
        bodies().ActivateConstraint(c.live);
    }

    // Motors: params from index 3 are actuator (0 none, 1 motor, 2 servo), speed, strength, target, servo speed.
    void drive(ConDesc& c) {
        if (!c.live)
            return;
        int actuator = (int)c.param(3);
        auto servo = [&](double target, double now) {
            double speed = std::abs(c.param(7));
            return (float)std::clamp((target - now) * 15, -speed, speed);
        };
        float strength = std::abs(finite(c.param(5)));
        if (c.type == CON_HINGE) {
            auto* h = static_cast<HingeConstraint*>(c.live.GetPtr());
            h->GetMotorSettings().SetTorqueLimit(strength);
            h->SetMotorState(actuator ? EMotorState::Velocity : EMotorState::Off);
            if (actuator)
                h->SetTargetAngularVelocity(actuator == 1 ? finite(c.param(4)) : servo(c.param(6) * JPH_PI / 180, h->GetCurrentAngle()));
        } else if (c.type == CON_SLIDER) {
            auto* s = static_cast<SliderConstraint*>(c.live.GetPtr());
            s->GetMotorSettings().SetForceLimit(strength);
            s->SetMotorState(actuator ? EMotorState::Velocity : EMotorState::Off);
            if (actuator)
                s->SetTargetVelocity(actuator == 1 ? finite(c.param(4)) : servo(c.param(6), s->GetCurrentPosition()));
        } else if (c.type == CON_CYLINDER) {
            auto* s = static_cast<SixDOFConstraint*>(c.live.GetPtr());
            using A = SixDOFConstraintSettings::EAxis;
            s->GetMotorSettings(A::TranslationX).SetForceLimit(strength);
            s->SetMotorState(A::TranslationX, actuator ? EMotorState::Velocity : EMotorState::Off);
            if (actuator)
                s->SetTargetVelocityCS(Vec3(actuator == 1 ? finite(c.param(4)) : servo(c.param(6), distanceAlong(c)), 0, 0));
            int spin = (int)c.param(8);
            s->GetMotorSettings(A::RotationX).SetTorqueLimit(std::abs(finite(c.param(10))));
            s->SetMotorState(A::RotationX, spin == 1 ? EMotorState::Velocity : EMotorState::Off);
            if (spin == 1)
                s->SetTargetAngularVelocityCS(Vec3(finite(c.param(9)), 0, 0));
        } else
            return;
        if (actuator || c.param(8) != 0)
            bodies().ActivateConstraint(c.live);
    }

    double distanceAlong(const ConDesc& c) {
        Part *a = find(c.a), *b = find(c.b);
        if (!a || !b)
            return 0;
        Mat44 wa = a->at * c.cfA, wb = b->at * c.cfB;
        return (wb.GetTranslation() - wa.GetTranslation()).Dot(wa.GetAxisX());
    }

    // ---- movers and NPCs --------------------------------------------------------------------

    static Vec3 capped(Vec3 v, float most) {
        float len = v.Length();
        return len > most && len > 0 ? v * (most / len) : v;
    }

    // BodyVelocity, LinearVelocity and friends on the player's own character
    void movePlayer(const Mover& m, float dt) {
        Player& c = *player;
        Vec3 v(finite(m.param(0), 0), finite(m.param(1), 0), finite(m.param(2), 0));
        Vec3 walk((float)c.inX * c.walkSpeed, 0, (float)c.inZ * c.walkSpeed);
        auto go = [&](Vec3 want, bool x, bool y, bool z) {
            if (x)
                c.push.SetX(want.GetX() - walk.GetX());
            if (y)
                c.vy = want.GetY() + gravity * dt;
            if (z)
                c.push.SetZ(want.GetZ() - walk.GetZ());
        };
        if (m.type == MOVE_LINEAR_VELOCITY)
            go(v, m.param(3) != 0, std::abs(m.param(4)) > gravity * 15, m.param(5) != 0);
        else if (m.type == MOVE_POSITION && m.param(3) > 0)
            go(capped((v - c.body->GetPosition()) * std::min((float)m.param(5, 10), 30.0f), finite(m.param(4))), true, m.param(3) > gravity * 15, true);
        else if (m.type == MOVE_FORCE) {
            c.vy += v.GetY() / 15 * dt;
            c.push += Vec3(v.GetX(), 0, v.GetZ()) / 15 * dt;
        } else if (m.type == MOVE_ORIENTATION && m.param(9) > 0) {
            Vec3 back((float)m.param(2), 0, (float)m.param(8));
            if (back.LengthSq() > 0.01f)
                c.facing = std::atan2(back.GetX(), back.GetZ());
        }
    }

    void applyMovers(float dt) {
        for (auto& [id, m] : movers) {
            if (isPlayer(m.part)) {
                if (player->alive)
                    movePlayer(m, dt);
                continue;
            }
            Assembly* a = assemblyOf(m.part);
            if (!a || a->fixed || a->carriedBy || a->body.IsInvalid())
                continue;
            BodyLockWrite lock(physics.GetBodyLockInterfaceNoLock(), a->body);
            if (!lock.Succeeded())
                continue;
            Body& b = lock.GetBody();
            MotionProperties* mp = b.GetMotionProperties();
            float mass = 1 / std::max(mp->GetInverseMassUnchecked(), 1e-9f);
            Mat44 at = parts[m.part].at * m.at;
            Vec3 v(finite(m.param(0), 0), finite(m.param(1), 0), finite(m.param(2), 0));
            Vec3 lin = b.GetLinearVelocity(), ang = b.GetAngularVelocity();
            switch (m.type) {
            case MOVE_POSITION: { // target xyz, max force, max velocity, responsiveness
                Vec3 want = capped((v - at.GetTranslation()) * std::min((float)m.param(5, 10), 1 / dt * 0.5f), finite(m.param(4)));
                Vec3 force = (want - lin) * (mass / dt) + Vec3(0, gravity * mass, 0);
                lin += capped(force, finite(m.param(3))) * (dt / mass);
                break;
            }
            case MOVE_ORIENTATION: { // target rotation (9), max torque, max angular velocity, responsiveness
                double cf[12] = {0, 0, 0};
                for (int i = 0; i < 9; i++)
                    cf[3 + i] = m.param(i, i % 4 == 0);
                Quat diff = rotationOf(fromCF(cf)) * rotationOf(at).Conjugated();
                Vec3 axis;
                float angle;
                diff.EnsureWPositive().GetAxisAngle(axis, angle);
                Vec3 want = capped(axis * angle * std::min((float)m.param(11, 10), 1 / dt * 0.5f), finite(m.param(10)));
                Vec3 change = want - ang;
                float inertia = 1 / std::max(b.GetInverseInertia().GetDiagonal3().ReduceMax(), 1e-9f);
                ang += capped(change * (inertia / dt), finite(m.param(9))) * (dt / inertia);
                break;
            }
            case MOVE_LINEAR_VELOCITY: { // velocity, max force per axis (3)
                Vec3 force = (v - lin) * (mass / dt) + Vec3(0, gravity * mass, 0);
                for (int i = 0; i < 3; i++) {
                    float most = std::abs(finite(m.param(3 + i)));
                    lin.SetComponent(i, lin[i] + std::clamp(force[i], -most, most) * dt / mass);
                }
                break;
            }
            case MOVE_ANGULAR_VELOCITY: {
                float inertia = 1 / std::max(b.GetInverseInertia().GetDiagonal3().ReduceMax(), 1e-9f);
                ang += capped((v - ang) * (inertia / dt), finite(m.param(3))) * (dt / inertia);
                break;
            }
            case MOVE_FORCE: // force, 1 = push at the attachment rather than the middle
                if (m.param(3) != 0)
                    b.AddForce(v, at.GetTranslation());
                else
                    b.AddForce(v);
                break;
            case MOVE_TORQUE:
                b.AddTorque(v);
                break;
            }
            if (m.type <= MOVE_ANGULAR_VELOCITY) {
                b.SetLinearVelocityClamped(lin);
                b.SetAngularVelocityClamped(ang);
            }
            lock.ReleaseLock();
            bodies().ActivateBody(a->body);
        }
    }

    void applyNpcs(float dt) {
        for (auto& [root, n] : npcs) {
            Assembly* a = assemblyOf(root);
            if (!a || a->fixed || a->carriedBy || a->body.IsInvalid())
                continue;
            Mat44 at = parts[root].at;
            // standing on something? look just below the lowest part
            AABox box = bodies().GetShape(a->body)->GetWorldSpaceBounds(bodies().GetCenterOfMassTransform(a->body), Vec3::sReplicate(1));
            float y0 = box.GetCenter().GetY();
            float reach = y0 - box.mMin.GetY() + 0.35f;
            RayCastResult hit;
            IgnoreSingleBodyFilter others(a->body);
            n.grounded = false;
            for (Vec3 off : {Vec3(0, 0, 0), Vec3(0.8f, 0, 0), Vec3(-0.8f, 0, 0), Vec3(0, 0, 0.8f), Vec3(0, 0, -0.8f)}) {
                hit = RayCastResult();
                RRayCast ray(at.GetTranslation() * Vec3(1, 0, 1) + Vec3(0, y0, 0) + off, Vec3(0, -reach, 0));
                if (physics.GetNarrowPhaseQueryNoLock().CastRay(ray, hit, {}, {}, others)) {
                    Part* p = find(partAt(hit.mBodyID, hit.mSubShapeID2));
                    if (!p || p->collide)
                        n.grounded = true;
                }
            }
            Vec3 lin = bodies().GetLinearVelocity(a->body);
            Vec3 want = n.move * n.speed;
            lin.SetX(want.GetX());
            lin.SetZ(want.GetZ());
            if (n.jump && n.grounded)
                lin.SetY(n.jumpPower);
            n.jump = false;
            float turn = 0;
            if (n.move.LengthSq() > 0.01f) {
                float goal = std::atan2(-n.move.GetX(), -n.move.GetZ());
                Vec3 look = -at.GetAxisZ();
                float now = std::atan2(-look.GetX(), -look.GetZ());
                float diff = std::remainder(goal - now, 2 * JPH_PI);
                turn = std::clamp(diff / dt * 0.25f, -14.0f, 14.0f);
                if (n.grounded && lin.GetY() < 1 && blocked(a->body, at, n.move))
                    lin.SetY(std::max(lin.GetY(), 14.0f)); // step up small ledges
            }
            bool walking = n.move.LengthSq() > 0.01f;
            n.cycle += dt * n.speed * 0.55f;
            n.swing += ((walking ? 0.75f : 0.0f) - n.swing) * std::min(1.0f, dt * 12);
            bodies().SetLinearAndAngularVelocity(a->body, lin, Vec3(0, turn, 0));
        }
    }

    // a low obstacle in front of an NPC with room above it
    bool blocked(BodyID self, Mat44Arg at, Vec3Arg dir) {
        IgnoreSingleBodyFilter others(self);
        auto cast = [&](float y) {
            RayCastResult hit;
            return physics.GetNarrowPhaseQueryNoLock().CastRay(RRayCast(at.GetTranslation() + Vec3(0, y, 0), dir * 1.6f), hit, {}, {}, others);
        };
        return cast(-2.8f) && !cast(-1.0f);
    }

    // ---- the player's character ---------------------------------------------------------------

    void spawn(const std::vector<double>& a) {
        player = std::make_unique<Player>();
        for (int i = 0; i < 7; i++)
            player->ids[i] = (int)a[3 + i];
        // 5 studs tall, feet 3 below the root part
        ShapeRefC shape = new RotatedTranslatedShape(Vec3(0, -0.5f, 0), Quat::sIdentity(), new CylinderShape(2.5f, 1.0f, 0.1f));
        Ref<CharacterVirtualSettings> s = new CharacterVirtualSettings;
        s->mShape = shape;
        s->mMass = 15;
        s->mMaxStrength = 12000;
        s->mMaxSlopeAngle = 60 * JPH_PI / 180;
        s->mSupportingVolume = Plane(Vec3::sAxisY(), 2.5f);
        s->mCharacterPadding = 0.02f;
        s->mInnerBodyShape = shape;
        s->mInnerBodyLayer = MOVING_LAYER;
        player->body = new CharacterVirtual(s, RVec3((float)a[0], (float)a[1], (float)a[2]), Quat::sIdentity(), (uint64)(int64_t)CHARACTER_ID, &physics);
        player->body->SetListener(this);
        endCharTouches();
    }

    void dropCarried() {
        for (auto& [id, c] : carries)
            dirtyParts.insert(c.part);
        carries.clear();
    }

    void endCharTouches() {
        for (auto& t : charTouching) {
            touchLog.push_back(t.first);
            touchLog.push_back(t.second);
            touchLog.push_back(0);
        }
        charTouching.clear();
    }

    void stepPlayer(float dt) {
        Player& c = *player;
        if (!c.alive)
            return;
        CharacterVirtual& b = *c.body;
        float inX = (float)c.inX, inZ = (float)c.inZ;
        if (inX * inX + inZ * inZ < 0.01f)
            inX = (float)c.autoX, inZ = (float)c.autoZ;
        bool jump = c.jumpHeld || c.autoJump;
        c.autoJump = false;
        if (c.seat) {
            Part* seat = find(c.seat);
            if (seat && !jump) {
                Mat44 at = seat->at * c.seatOffset;
                b.SetPosition(at.GetTranslation());
                Vec3 back = at.GetAxisZ();
                c.facing = std::atan2(back.GetX(), back.GetZ());
                c.vy = 0;
                c.swing = 0;
                c.grounded = true;
                touchPlayer();
                return;
            }
            c.seat = 0;
            c.vy = c.jumpPower;
        }
        c.swimming = terrain.waterAt(b.GetPosition().GetX(), b.GetPosition().GetY() - 0.5f, b.GetPosition().GetZ());
        b.UpdateGroundVelocity();
        bool onGround = b.GetGroundState() == CharacterBase::EGroundState::OnGround;
        Vec3 carried = onGround ? b.GetGroundVelocity() : Vec3::sZero();
        Vec3 walk(inX * c.walkSpeed, 0, inZ * c.walkSpeed);
        bool walking = inX * inX + inZ * inZ > 0.01f;
        if (walking)
            c.facing = std::atan2(-inX, -inZ);
        c.cycle += dt * c.walkSpeed * 0.55f;
        c.swing += ((walking ? 0.75f : 0.0f) - c.swing) * std::min(1.0f, dt * 14);
        c.climbing = walking && touchingTruss(walk);
        float vy0 = c.vy;
        if (onGround && vy0 <= carried.GetY() + 0.1f)
            vy0 = carried.GetY();
        if (c.climbing)
            vy0 = c.walkSpeed * 0.7f;
        if (c.swimming) { // float near the surface, hold jump to swim up
            bool under = terrain.waterAt(b.GetPosition().GetX(), b.GetPosition().GetY() + 1, b.GetPosition().GetZ());
            float want = jump ? (under ? 14.0f : c.jumpPower * 0.8f) : under ? 5.0f : 0.0f;
            vy0 = c.vy + (want - c.vy) * std::min(1.0f, dt * (jump && !under ? 60 : 6));
            onGround = false;
        } else if ((onGround || c.climbing) && jump && c.jumpPower > 0) {
            c.jumped = true;
            vy0 = c.jumpPower + std::max(0.0f, carried.GetY());
            if (c.climbing)
                c.push = -walk;
            onGround = false;
        }
        float vy1 = c.climbing || c.swimming ? vy0 : std::max(vy0 - gravity * dt, -500.0f);
        // the average speed over the step makes jumps reach exactly the height they should
        Vec3 v = walk + c.push + Vec3(carried.GetX(), (vy0 + vy1) / 2, carried.GetZ());
        c.push *= std::max(0.0f, 1 - dt * (onGround ? 10 : 1.5f));
        b.SetLinearVelocity(v);
        CharacterVirtual::ExtendedUpdateSettings up;
        up.mWalkStairsStepUp = Vec3(0, 1.25f, 0);
        up.mWalkStairsMinStepForward = 0.05f;
        up.mWalkStairsStepForwardTest = 0.35f;
        up.mStickToFloorStepDown = onGround && vy0 <= carried.GetY() + 0.1f ? Vec3(0, -0.6f, 0) : Vec3::sZero();
        RVec3 before = b.GetPosition();
        b.ExtendedUpdate(dt, Vec3(0, -gravity, 0), up, physics.GetDefaultBroadPhaseLayerFilter(MOVING_LAYER), physics.GetDefaultLayerFilter(MOVING_LAYER), {}, {}, temp);
        c.vy = vy1;
        onGround = b.GetGroundState() == CharacterBase::EGroundState::OnGround && vy1 <= std::max(0.0f, carried.GetY()) + 0.1f;
        if (onGround)
            c.vy = 0;
        else if (v.GetY() > 1 && b.GetPosition().GetY() - before.GetY() < v.GetY() * dt * 0.2f)
            c.vy = 0; // bumped its head
        c.grounded = onGround;
        c.floorId = onGround ? partAt(b.GetGroundBodyID(), b.GetGroundSubShapeID()) : 0;
        if (b.GetPosition().GetY() < -500 || (!std::isfinite(b.GetPosition().GetY())))
            c.fell = true;
        touchPlayer();
    }

    bool touchingTruss(Vec3Arg walk) {
        Vec3 at = player->body->GetPosition();
        for (auto& [id, p] : parts) {
            if (!p.truss || !p.collide)
                continue;
            Vec3 local = p.at.InversedRotationTranslation() * at;
            Vec3 h = p.size * 0.5f;
            Vec3 near = Vec3::sClamp(local, -h, h);
            Vec3 gap = p.at.Multiply3x3(near - local);
            if (Vec3(gap.GetX(), 0, gap.GetZ()).Length() < 1.3f && std::abs(gap.GetY()) < 3 && gap.Dot(walk) > 0)
                return true;
        }
        return false;
    }

    // Body parts touch things: a leg for whatever is under the feet, the torso for the rest.
    void touchPlayer() {
        Player& c = *player;
        Vec3 at = c.body->GetPosition();
        std::set<Pair> now;
        AllHitCollisionCollector<CollideShapeCollector> hits;
        CollideShapeSettings cs;
        cs.mMaxSeparationDistance = 0.1f;
        Ref<CylinderShape> body = new CylinderShape(2.5f, 1.0f, 0.1f);
        body->SetEmbedded();
        physics.GetNarrowPhaseQueryNoLock().CollideShape(body, Vec3::sReplicate(1), RMat44::sTranslation(at + Vec3(0, -0.5f, 0)), cs, RVec3::sZero(), hits, {}, {}, NotPlayer(*this));
        for (auto& h : hits.mHits) {
            int id = partAt(h.mBodyID2, h.mSubShapeID2);
            Part* p = find(id);
            if (!p || !p->touch || (assemblyOf(id) && assemblyOf(id)->carriedBy))
                continue;
            bool feet = h.mContactPointOn2.GetY() <= at.GetY() - 2.5f;
            now.insert(Pair(feet ? c.ids[5] : c.ids[2], id));
        }
        for (auto& t : now)
            if (!charTouching.count(t))
                touchLog.insert(touchLog.end(), {t.first, t.second, 1});
        for (auto& t : charTouching)
            if (!now.count(t))
                touchLog.insert(touchLog.end(), {t.first, t.second, 0});
        charTouching.swap(now);
    }

    class NotPlayer final : public BodyFilter {
    public:
        explicit NotPlayer(Impl& w) : inner(w.player && w.player->body ? w.player->body->GetInnerBodyID() : BodyID()) {}
        bool ShouldCollide(const BodyID& b) const override { return b != inner; }
        BodyID inner;
    };

    bool OnContactValidate(const CharacterVirtual*, const BodyID& b, const SubShapeID& s) override {
        Part* p = find(partAt(b, s));
        if (!p)
            return true;
        auto it = assemblies.find(p->assembly);
        return p->collide && !groupsOff.count(pairOf(p->group, 0)) && (it == assemblies.end() || !it->second.carriedBy);
    }
    void OnAdjustBodyVelocity(const CharacterVirtual*, const Body& b, Vec3& lin, Vec3&) override {
        if (b.IsStatic()) {
            Part* p = find((int)(int64_t)b.GetUserData());
            if (p)
                lin += p->surface;
        }
    }

    // ---- contacts between parts ---------------------------------------------------------------

    int partIn(const Body& b, const SubShapeID& s) {
        int key = (int)(int64_t)b.GetUserData();
        if (b.GetShape()->GetSubType() == EShapeSubType::StaticCompound)
            return (int)b.GetShape()->GetSubShapeUserData(s) ? subPart(b.GetShape(), s) : key;
        return key;
    }
    static int subPart(const Shape* shape, const SubShapeID& s) {
        auto* c = static_cast<const StaticCompoundShape*>(shape);
        SubShapeID rest;
        uint32 i = c->GetSubShapeIndexFromID(s, rest);
        return (int)c->GetCompoundUserData(i);
    }
    int partAt(const BodyID& id, const SubShapeID& s) {
        BodyLockRead lock(physics.GetBodyLockInterfaceNoLock(), id);
        if (!lock.Succeeded())
            return 0;
        const Body& b = lock.GetBody();
        if (b.GetShape()->GetSubType() == EShapeSubType::StaticCompound)
            return subPart(b.GetShape(), s);
        return (int)(int64_t)b.GetUserData();
    }
    int partOn(const Body& b, const SubShapeID& s) {
        if (b.GetShape()->GetSubType() == EShapeSubType::StaticCompound)
            return subPart(b.GetShape(), s);
        return (int)(int64_t)b.GetUserData();
    }

    std::map<SubShapeIDPair, Pair> livePairs;

    bool ignores(int a, int b) {
        if (noCollide.count(pairOf(a, b)))
            return true;
        Part *pa = find(a), *pb = find(b);
        int ga = pa ? pa->group : 0, gb = pb ? pb->group : 0;
        return !groupsOff.empty() && groupsOff.count(pairOf(ga, gb));
    }

    void settle(const Body& b1, const Body& b2, const ContactManifold& m, ContactSettings& s, int a, int b) {
        Part *pa = find(a), *pb = find(b);
        if ((pa && !pa->collide) || (pb && !pb->collide) || ignores(a, b))
            s.mIsSensor = true;
        static const Part ground;
        const Part &x = pa ? *pa : ground, &y = pb ? *pb : ground;
        float fw = std::max(x.frictionWeight + y.frictionWeight, 1e-4f), ew = std::max(x.elasticityWeight + y.elasticityWeight, 1e-4f);
        s.mCombinedFriction = (x.friction * x.frictionWeight + y.friction * y.frictionWeight) / fw;
        s.mCombinedRestitution = (x.elasticity * x.elasticityWeight + y.elasticity * y.elasticityWeight) / ew;
        if (npcs.count(x.assembly) || npcs.count(y.assembly))
            s.mCombinedFriction = 0; // NPCs set their own speed
        s.mRelativeLinearSurfaceVelocity = (b2.IsStatic() ? y.surface : Vec3::sZero()) - (b1.IsStatic() ? x.surface : Vec3::sZero());
    }

    void OnContactAdded(const Body& b1, const Body& b2, const ContactManifold& m, ContactSettings& s) override {
        int a = partOn(b1, m.mSubShapeID1), b = partOn(b2, m.mSubShapeID2);
        if (a == CHARACTER_ID || b == CHARACTER_ID) {
            Part* p = find(a == CHARACTER_ID ? b : a);
            if ((p && !p->collide) || (player && !player->alive))
                s.mIsSensor = true;
            return;
        }
        settle(b1, b2, m, s, a, b);
        Pair k = pairOf(a, b);
        livePairs[SubShapeIDPair(b1.GetID(), m.mSubShapeID1, b2.GetID(), m.mSubShapeID2)] = k;
        changes.push_back({k, true});
    }
    void OnContactPersisted(const Body& b1, const Body& b2, const ContactManifold& m, ContactSettings& s) override {
        int a = partOn(b1, m.mSubShapeID1), b = partOn(b2, m.mSubShapeID2);
        if (a == CHARACTER_ID || b == CHARACTER_ID) {
            Part* p = find(a == CHARACTER_ID ? b : a);
            if ((p && !p->collide) || (player && !player->alive))
                s.mIsSensor = true;
            return;
        }
        settle(b1, b2, m, s, a, b);
    }
    void OnContactRemoved(const SubShapeIDPair& p) override {
        auto it = livePairs.find(p);
        if (it == livePairs.end())
            return;
        changes.push_back({it->second, false});
        livePairs.erase(it);
    }

    bool awake(int id) {
        Assembly* a = assemblyOf(id);
        return a && !a->fixed && bodies().IsActive(a->body);
    }
    void touch(Pair k, bool on) {
        Part *a = find(k.first), *b = find(k.second);
        if (!a || !b || !a->touch || !b->touch)
            return;
        touchLog.insert(touchLog.end(), {k.first, k.second, on ? 1 : 0});
    }
    void collectTouches() {
        std::set<Pair> seen;
        for (auto& [k, on] : changes) {
            seen.insert(k);
            int& n = contacts[k];
            int before = n;
            n = std::max(0, n + (on ? 1 : -1));
            if (before == 0 && n == 1 && !parked.erase(k))
                touch(k, true);
        }
        changes.clear();
        for (auto& k : seen) {
            auto it = contacts.find(k);
            if (it->second > 0)
                continue;
            contacts.erase(it);
            if (!find(k.first) || !find(k.second))
                continue;
            // a body that falls asleep loses its contacts, but it's still touching
            if (!awake(k.first) && !awake(k.second))
                parked.insert(k);
            else
                touch(k, false);
        }
        for (auto it = parked.begin(); it != parked.end();) {
            if ((awake(it->first) || awake(it->second)) && !contacts.count(*it)) {
                touch(*it, false);
                it = parked.erase(it);
            } else
                ++it;
        }
    }

    // ---- stepping ---------------------------------------------------------------------------

    void step(double dt) {
        flush();
        syncTerrain();
        if (optimizeSoon && parts.size() > 200) {
            physics.OptimizeBroadPhase();
            optimizeSoon = false;
        }
        // fixed steps keep the simulation the same on fast and slow phones
        constexpr double tick = 1.0 / 120;
        leftover = std::min(leftover + dt, 0.1);
        while (leftover >= tick - 1e-9) {
            leftover -= tick;
            for (auto& [id, c] : cons)
                drive(c);
            applyMovers((float)tick);
            applyNpcs((float)tick);
            floatParts((float)tick);
            physics.Update((float)tick, 1, &temp, &jobs);
            readBack();
            collectTouches();
            if (player && player->body) {
                stepPlayer((float)tick);
                moveCarried((float)tick);
            }
        }
    }

    // Things the player holds or wears follow the body part they're welded to.
    void moveCarried(float dt) {
        if (carries.empty())
            return;
        for (auto& [key, a] : assemblies) {
            if (!a.carriedBy || a.body.IsInvalid())
                continue;
            double cf[12];
            if (!transformNow(a.carriedBy, cf))
                continue;
            Mat44 at = fromCF(cf) * a.carryOffset;
            Vec3 now = bodies().GetPosition(a.body);
            if ((at.GetTranslation() - now).LengthSq() > 400)
                bodies().SetPositionAndRotation(a.body, at.GetTranslation(), rotationOf(at), EActivation::Activate);
            else
                bodies().MoveKinematic(a.body, at.GetTranslation(), rotationOf(at), dt);
            for (size_t i = 0; i < a.members.size(); i++)
                parts[a.members[i]].at = at * a.local[i];
        }
    }

    // Parts lighter than water float in terrain water.
    void floatParts(float dt) {
        if (!terrain.hasWater())
            return;
        BodyIDVector active;
        physics.GetActiveBodies(EBodyType::RigidBody, active);
        for (BodyID id : active) {
            auto it = assemblies.find((int)(int64_t)bodies().GetUserData(id));
            if (it == assemblies.end() || it->second.carriedBy || it->second.fixed)
                continue;
            BodyLockWrite lock(physics.GetBodyLockInterfaceNoLock(), id);
            if (!lock.Succeeded())
                continue;
            Body& b = lock.GetBody();
            AABox box = b.GetWorldSpaceBounds();
            Vec3 mid = box.GetCenter();
            float tall = box.GetExtent().GetY() * 2, under = 0;
            for (int i = 0; i < 4; i++)
                if (terrain.waterHeightAt(mid.GetX(), mid.GetZ(), box.mMin.GetY() + tall * (i + 0.5f) / 4))
                    under += 0.25f;
            if (under == 0)
                continue;
            float volume = 0;
            for (int m : it->second.members)
                volume += b.GetShape()->GetVolume(), (void)m;
            volume /= (float)it->second.members.size();
            float inv = b.GetMotionProperties()->GetInverseMass();
            Vec3 v = b.GetLinearVelocity();
            v += Vec3(0, gravity * volume * under * inv * dt, 0);
            v *= std::max(0.0f, 1 - dt * 3 * under);
            b.SetLinearVelocityClamped(v);
            b.SetAngularVelocityClamped(b.GetAngularVelocity() * std::max(0.0f, 1 - dt * 3 * under));
        }
    }

    void readBack() {
        BodyIDVector active;
        physics.GetActiveBodies(EBodyType::RigidBody, active);
        for (BodyID id : active) {
            int key = (int)(int64_t)bodies().GetUserData(id);
            auto it = assemblies.find(key);
            if (it == assemblies.end())
                continue;
            Mat44 body = bodies().GetWorldTransform(id);
            if (body.GetTranslation().GetY() < -500) { // off the bottom of the world
                lost.insert(it->second.members.begin(), it->second.members.end());
                bodies().DeactivateBody(id);
            }
            if (!it->second.carriedBy)
                for (size_t i = 0; i < it->second.members.size(); i++)
                    parts[it->second.members[i]].at = body * it->second.local[i];
        }
    }
    std::set<int> lost;

    void syncTerrain() {
        for (int chunk : terrain.takeDirty()) {
            auto it = terrainBodies.find(chunk);
            if (it != terrainBodies.end()) {
                dropBody(it->second);
                terrainBodies.erase(it);
            }
            const std::vector<float>& v = terrain.mesh(chunk);
            if (v.empty())
                continue;
            TriangleList tris;
            for (size_t i = 0; i + 30 <= v.size(); i += 30)
                if (v[i + 9] > 0.99f || terrain.solidWater)
                    tris.push_back(Triangle(Float3(v[i], v[i + 1], v[i + 2]), Float3(v[i + 10], v[i + 11], v[i + 12]), Float3(v[i + 20], v[i + 21], v[i + 22])));
            if (tris.empty())
                continue;
            auto r = MeshShapeSettings(tris).Create();
            if (!r.IsValid())
                continue;
            BodyCreationSettings s(r.Get(), RVec3::sZero(), Quat::sIdentity(), EMotionType::Static, STATIC_LAYER);
            s.mUserData = (uint64)(int64_t)TERRAIN_ID;
            terrainBodies[chunk] = bodies().CreateAndAddBody(s, EActivation::DontActivate);
            bodies().ActivateBodiesInAABox(AABox(r.Get()->GetLocalBounds().mMin, r.Get()->GetLocalBounds().mMax + Vec3(0, 2, 0)), {}, SpecifiedObjectLayerFilter(MOVING_LAYER));
        }
    }

    // ---- questions --------------------------------------------------------------------------

    std::vector<double> raycast(Vec3 o, Vec3 dir) {
        flush();
        syncTerrain();
        AllHitCollisionCollector<CastRayCollector> hits;
        RayCastSettings rs;
        physics.GetNarrowPhaseQueryNoLock().CastRay(RRayCast(o, dir), rs, hits, {}, {}, NotPlayer(*this));
        hits.Sort();
        std::vector<double> out;
        std::set<int> seen;
        for (auto& h : hits.mHits) {
            int id = partAt(h.mBodyID, h.mSubShapeID2);
            if (!seen.insert(id).second)
                continue;
            BodyLockRead lock(physics.GetBodyLockInterfaceNoLock(), h.mBodyID);
            Vec3 at = o + dir * h.mFraction;
            Vec3 n = lock.GetBody().GetWorldSpaceSurfaceNormal(h.mSubShapeID2, at);
            if (n.Dot(dir) > 0 && id == TERRAIN_ID)
                n = -n;
            double mat = id == TERRAIN_ID ? terrain.materialAt(at.GetX() - n.GetX(), at.GetY() - n.GetY(), at.GetZ() - n.GetZ()) : 0;
            out.insert(out.end(), {(double)id, h.mFraction, n.GetX(), n.GetY(), n.GetZ(), mat});
        }
        if (player && player->alive) { // the character's body parts are simple boxes
            for (int i = 1; i < 7; i++) {
                double cf[12];
                transform(player->ids[i], cf);
                Vec3 half = i == 1 ? Vec3(1, 0.5f, 0.5f) : i == 2 ? Vec3(1, 1, 0.5f) : Vec3(0.5f, 1, 0.5f);
                Mat44 inv = fromCF(cf).InversedRotationTranslation();
                BoxShape box(half, 0);
                box.SetEmbedded();
                RayCastResult hit;
                SubShapeIDCreator ids;
                RayCast local(inv * o, inv.Multiply3x3(dir));
                if (box.CastRay(local, ids, hit)) {
                    Vec3 n = fromCF(cf).Multiply3x3(box.GetSurfaceNormal(hit.mSubShapeID2, local.mOrigin + local.mDirection * hit.mFraction));
                    out.insert(out.end(), {(double)player->ids[i], hit.mFraction, n.GetX(), n.GetY(), n.GetZ(), 0});
                }
            }
        }
        return out;
    }

    std::vector<double> overlap(const Shape* shape, Mat44Arg at) {
        flush();
        syncTerrain();
        AllHitCollisionCollector<CollideShapeCollector> hits;
        physics.GetNarrowPhaseQueryNoLock().CollideShape(shape, Vec3::sReplicate(1), RMat44(at).PreTranslated(shape->GetCenterOfMass()), CollideShapeSettings(), RVec3::sZero(), hits, {}, {}, NotPlayer(*this));
        std::vector<double> out;
        std::set<int> seen;
        for (auto& h : hits.mHits) {
            int id = partAt(h.mBodyID2, h.mSubShapeID2);
            if (seen.insert(id).second)
                out.push_back(id);
        }
        if (player && player->alive)
            for (int i = 0; i < 7; i++) {
                double cf[12];
                transform(player->ids[i], cf);
                if (shape->GetWorldSpaceBounds(RMat44(at).PreTranslated(shape->GetCenterOfMass()), Vec3::sReplicate(1)).Contains(Vec3((float)cf[0], (float)cf[1], (float)cf[2])))
                    out.push_back(player->ids[i]);
            }
        return out;
    }

    // Moves a shape along a line and reports what it hits first, nearest first.
    std::vector<double> shapecast(const Shape* shape, Mat44Arg at, Vec3 dir) {
        flush();
        syncTerrain();
        AllHitCollisionCollector<CastShapeCollector> hits;
        RShapeCast cast = RShapeCast::sFromWorldTransform(shape, Vec3::sReplicate(1), RMat44(at), dir);
        ShapeCastSettings cs;
        cs.mReturnDeepestPoint = true;
        physics.GetNarrowPhaseQueryNoLock().CastShape(cast, cs, RVec3::sZero(), hits, {}, {}, NotPlayer(*this));
        hits.Sort();
        std::vector<double> out;
        std::set<int> seen;
        for (auto& h : hits.mHits) {
            int id = partAt(h.mBodyID2, h.mSubShapeID2);
            if (h.mFraction <= 0 || !seen.insert(id).second)
                continue; // like Roblox, things already overlapping at the start don't count
            Vec3 n = -h.mPenetrationAxis.NormalizedOr(Vec3::sAxisY());
            Vec3 p = h.mContactPointOn2;
            out.insert(out.end(), {(double)id, h.mFraction, n.GetX(), n.GetY(), n.GetZ(), p.GetX(), p.GetY(), p.GetZ()});
        }
        return out;
    }

    // The player's body part i with arms and legs posed: swinging, jumping, sitting or holding a tool.
    Mat44 pose(int i) {
        static const float offs[7][3] = {{0, 0, 0}, {0, 1.5f, 0}, {0, 0, 0}, {-1.5f, 0, 0}, {1.5f, 0, 0}, {-0.5f, -2, 0}, {0.5f, -2, 0}};
        Player& c = *player;
        Mat44 root = Mat44::sRotationTranslation(Quat::sRotation(Vec3::sAxisY(), c.facing), c.body->GetPosition());
        Vec3 at(offs[i][0], offs[i][1], offs[i][2]);
        if (i < 3)
            return root * Mat44::sTranslation(at);
        float s = std::sin(c.cycle) * c.swing * (i == 3 || i == 6 ? 1.0f : -1.0f);
        bool arm = i < 5;
        if (c.seat)
            s = arm ? 0.6f : 1.5f;
        else if (c.climbing)
            s = arm ? 2.4f + std::sin(c.cycle) * 0.4f * (i == 3 ? 1.0f : -1.0f) : s * 0.6f;
        else if (!c.grounded && arm)
            s = c.swimming ? 1.2f + std::sin(c.cycle * 0.6f) * 0.8f : 2.9f;
        if (i == 4 && c.holding)
            s = JPH_PI * 0.5f;
        Vec3 joint = at + Vec3(0, 1, 0);
        return root * Mat44::sRotationTranslation(Quat::sRotation(Vec3::sAxisX(), s), joint) * Mat44::sTranslation(Vec3(0, -1, 0));
    }

    bool transformNow(int id, double* out) {
        if (player)
            for (int i = 0; i < 7; i++)
                if (player->ids[i] == id) {
                    toCF(pose(i), out);
                    return true;
                }
        return false;
    }

    bool transform(int id, double* out) {
        if (transformNow(id, out))
            return true;
        flush();
        Part* p = find(id);
        if (!p)
            return false;
        toCF(p->at, out);
        return true;
    }

    // For drawing: the same, with NPC arms and legs swinging.
    Mat44 shown(int id) {
        Mat44 at = parts[id].at;
        auto l = limbs.find(id);
        if (l == limbs.end())
            return at;
        auto n = npcs.find(l->second.root);
        if (n == npcs.end() || n->second.swing < 0.01f)
            return at;
        float s = std::sin(n->second.cycle) * n->second.swing * l->second.sign;
        Vec3 up(0, l->second.pivot, 0);
        return at * Mat44::sTranslation(up) * Mat44::sRotation(Quat::sRotation(Vec3::sAxisX(), s)) * Mat44::sTranslation(-up);
    }

    // ---- finding a way ------------------------------------------------------------------------

    // A* over a grid of standing spots. Returns x, y, z, 1 if you jump to get there; repeated.
    std::vector<double> findPath(Vec3 from, Vec3 to, float radius, float height, bool canJump, float spacing) {
        flush();
        syncTerrain();
        constexpr float CELL = 2;
        constexpr int MOST = 12000;
        struct Node { float y, cost; int parent, x, z; bool jump, closed; };
        std::vector<Node> nodes;
        std::map<std::tuple<int, int, int>, int> known;
        using Entry = std::pair<float, int>;
        std::vector<Entry> heap;
        std::map<std::pair<int, int>, std::vector<float>> floors;
        NotPlayer others(*this);
        auto solid = [&](int id) {
            Part* p = find(id);
            if (!p)
                return id == TERRAIN_ID;
            auto it = assemblies.find(p->assembly);
            return p->collide && (it == assemblies.end() || (!it->second.upright && !it->second.carriedBy));
        };
        // every height you could stand at in this column
        auto column = [&](int x, int z, float near) -> const std::vector<float>& {
            auto [it, fresh] = floors.try_emplace({x, z});
            if (!fresh)
                return it->second;
            AllHitCollisionCollector<CastRayCollector> hits;
            Vec3 o(x * CELL, near + 60, z * CELL), d(0, -160, 0);
            RayCastSettings rs;
            physics.GetNarrowPhaseQueryNoLock().CastRay(RRayCast(o, d), rs, hits, {}, {}, others);
            for (auto& h : hits.mHits) {
                if (!solid(partAt(h.mBodyID, h.mSubShapeID2)))
                    continue;
                float y = o.GetY() + d.GetY() * h.mFraction;
                BodyLockRead lock(physics.GetBodyLockInterfaceNoLock(), h.mBodyID);
                if (std::abs(lock.GetBody().GetWorldSpaceSurfaceNormal(h.mSubShapeID2, o + d * h.mFraction).GetY()) < 0.5f)
                    continue;
                CylinderShape body(std::max(0.2f, height / 2 - 0.65f), std::max(0.1f, radius * 0.9f), 0);
                body.SetEmbedded();
                AllHitCollisionCollector<CollideShapeCollector> in;
                physics.GetNarrowPhaseQueryNoLock().CollideShape(&body, Vec3::sReplicate(1), RMat44::sTranslation(Vec3(x * CELL, y + height / 2 + 0.6f, z * CELL)), CollideShapeSettings(), RVec3::sZero(), in, {}, {}, others);
                bool room = true;
                for (auto& c : in.mHits)
                    room &= !solid(partAt(c.mBodyID2, c.mSubShapeID2));
                if (room)
                    it->second.push_back(y);
            }
            return it->second;
        };
        auto nearest = [&](Vec3 p, float reach, int& bx, int& bz, float& by) {
            float best = 1e9f;
            int cx = (int)std::lround(p.GetX() / CELL), cz = (int)std::lround(p.GetZ() / CELL);
            for (int x = cx - 2; x <= cx + 2; x++)
                for (int z = cz - 2; z <= cz + 2; z++)
                    for (float y : column(x, z, p.GetY())) {
                        if (std::abs(y - p.GetY()) > reach)
                            continue;
                        Vec3 off(x * CELL - p.GetX(), (y - p.GetY()) * 0.3f, z * CELL - p.GetZ());
                        if (off.Length() < best)
                            best = off.Length(), bx = x, bz = z, by = y;
                    }
            return best < 1e8f;
        };
        int sx, sz, gx, gz;
        float sy, gy;
        if (!nearest(from, 12, sx, sz, sy) || !nearest(to, 12, gx, gz, gy))
            return {};
        auto guess = [&](int x, float y, int z) { return Vec3((x - gx) * CELL, y - gy, (z - gz) * CELL).Length(); };
        nodes.push_back({sy, 0, -1, sx, sz, false, false});
        known[{sx, (int)std::lround(sy), sz}] = 0;
        heap.push_back({guess(sx, sy, sz), 0});
        int found = -1;
        while (!heap.empty() && (int)nodes.size() < MOST) {
            std::pop_heap(heap.begin(), heap.end(), std::greater<Entry>());
            int i = heap.back().second;
            heap.pop_back();
            if (nodes[i].closed)
                continue;
            nodes[i].closed = true;
            Node n = nodes[i];
            if (n.x == gx && n.z == gz && std::abs(n.y - gy) < 1) {
                found = i;
                break;
            }
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++)
                    for (int far = 1; far <= (canJump ? 4 : 1); far++) {
                        if ((!dx && !dz) || (far > 1 && dx && dz))
                            continue;
                        int x = n.x + dx * far, z = n.z + dz * far;
                        bool any = false;
                        for (float y : column(x, z, n.y)) {
                            float up = y - n.y;
                            bool jump = up > 1.3f || far > 1;
                            if (up > (canJump ? 6.0f : 1.3f) || up < -30)
                                continue;
                            any |= std::abs(up) < 1.3f;
                            // nothing in the way at chest height
                            RayCastResult hit;
                            float eye = std::max(n.y, y) + 2;
                            Vec3 a(n.x * CELL, eye, n.z * CELL), b(x * CELL, eye, z * CELL);
                            if (physics.GetNarrowPhaseQueryNoLock().CastRay(RRayCast(a, b - a), hit, {}, {}, others) && solid(partAt(hit.mBodyID, hit.mSubShapeID2)))
                                continue;
                            float cost = n.cost + Vec3(dx * far * CELL, up, dz * far * CELL).Length() * (jump ? 1.6f : 1);
                            auto [it, fresh] = known.try_emplace({x, (int)std::lround(y), z}, (int)nodes.size());
                            if (fresh)
                                nodes.push_back({y, cost, i, x, z, jump, false});
                            else if (nodes[it->second].closed || nodes[it->second].cost <= cost)
                                continue;
                            else {
                                nodes[it->second].cost = cost;
                                nodes[it->second].parent = i;
                                nodes[it->second].jump = jump;
                            }
                            heap.push_back({cost + guess(x, y, z), it->second});
                            std::push_heap(heap.begin(), heap.end(), std::greater<Entry>());
                        }
                        if (any)
                            break; // no need to jump over plain floor
                    }
        }
        if (found < 0)
            return {};
        std::vector<int> way;
        for (int i = found; i >= 0; i = nodes[i].parent)
            way.push_back(i);
        std::reverse(way.begin(), way.end());
        std::vector<double> out{from.GetX(), sy, from.GetZ(), 0};
        float since = 0;
        for (size_t k = 1; k < way.size(); k++) {
            const Node &n = nodes[way[k]], &before = nodes[way[k - 1]];
            since += Vec3((n.x - before.x) * CELL, 0, (n.z - before.z) * CELL).Length();
            bool turns = k + 1 < way.size() && (nodes[way[k + 1]].x - n.x != n.x - before.x || nodes[way[k + 1]].z - n.z != n.z - before.z);
            bool jumpsNext = k + 1 < way.size() && nodes[way[k + 1]].jump;
            if (n.jump || jumpsNext || turns || since >= spacing) {
                out.insert(out.end(), {n.x * CELL, n.y, n.z * CELL, n.jump ? 1.0 : 0.0});
                since = 0;
            }
        }
        out.insert(out.end(), {to.GetX(), gy, to.GetZ(), 0});
        return out;
    }

    std::vector<double> velocity(int id) {
        if (isPlayer(id)) {
            Vec3 v = player->body->GetLinearVelocity();
            return {v.GetX(), player->vy, v.GetZ(), 0, 0, 0};
        }
        flush();
        Part* p = find(id);
        Assembly* a = assemblyOf(id);
        if (!p || !a)
            return {0, 0, 0, 0, 0, 0};
        if (a->fixed)
            return {p->surface.GetX(), p->surface.GetY(), p->surface.GetZ(), 0, 0, 0};
        Vec3 l, w;
        bodies().GetLinearAndAngularVelocity(a->body, l, w);
        return {l.GetX(), l.GetY(), l.GetZ(), w.GetX(), w.GetY(), w.GetZ()};
    }
    bool isPlayer(int id) {
        if (player)
            for (int i : player->ids)
                if (i == id)
                    return true;
        return false;
    }

    std::vector<double> command(const std::string& name, const std::vector<double>& a);
};

namespace {
Vec3 vec(const std::vector<double>& a, size_t i) {
    return a.size() >= i + 3 ? Vec3(finite(a[i], 0), finite(a[i + 1], 0), finite(a[i + 2], 0)) : Vec3::sZero();
}
} // namespace

std::vector<double> World::Impl::command(const std::string& name, const std::vector<double>& a) {
    auto has = [&](size_t n) { return a.size() >= n; };
    // ---- the player
    if (name == "spawn" && has(10)) {
        flush();
        syncTerrain();
        spawn(a);
    } else if (name == "stats" && has(4)) {
        if (player) {
            player->walkSpeed = (float)a[0];
            player->jumpPower = (float)a[1];
        }
    } else if (name == "die") {
        if (player) {
            player->alive = false;
            endCharTouches();
            dropCarried();
        }
    } else if (name == "auto" && has(3)) {
        if (player) {
            player->autoX = a[0];
            player->autoZ = a[1];
            player->autoJump |= a[2] != 0;
        }
    } else if (name == "hold" && has(1)) {
        if (player)
            player->holding = a[0] != 0;
    } else if (name == "sit" && has(13)) {
        if (player) {
            player->seat = (int)a[0];
            player->seatOffset = fromCF(&a[1]);
        }
    } else if (name == "stand") {
        if (player)
            player->seat = 0;
    } else if (name == "body") { // for drawing: the seven body parts
        std::vector<double> out;
        if (player && player->alive)
            for (int i = 0; i < 7; i++) {
                double cf[12];
                toCF(pose(i), cf);
                out.push_back(player->ids[i]);
                out.insert(out.end(), cf, cf + 12);
            }
        return out;
    } else if (name == "carry" && has(15)) { // id, body part, part, offset
        carries[(int)a[0]] = Carry{(int)a[1], (int)a[2], fromCF(&a[3])};
        dirtyParts.insert((int)a[2]);
    } else if (name == "limb" && has(4)) { // part, NPC root, which way it swings, where it's joined
        limbs[(int)a[0]] = Limb{(int)a[1], (float)a[2], (float)a[3]};
    } else if (name == "path" && has(10)) {
        return findPath(vec(a, 0), vec(a, 3), (float)a[6], (float)a[7], a[8] != 0, (float)a[9]);
    } else if (name == "move" && has(3)) {
        if (player) {
            player->body->SetPosition(vec(a, 0));
            player->vy = 0;
            player->fell = false;
            player->seat = 0;
            if (has(4))
                player->facing = (float)a[3];
        }
    } else if (name == "input" && has(3)) {
        if (player) {
            player->inX = a[0];
            player->inZ = a[1];
            player->jumpHeld = a[2] != 0;
        }
    } else if (name == "poll") {
        if (!player)
            return {0, 0, 0, 0, 0};
        bool fell = player->fell;
        player->fell = false;
        bool jumped = player->jumped;
        player->jumped = false;
        bool still = player->inX * player->inX + player->inZ * player->inZ < 0.01;
        return {fell ? 1.0 : 0.0, still ? player->autoX : player->inX, still ? player->autoZ : player->inZ, player->grounded ? 1.0 : 0.0, (double)player->floorId, player->climbing ? 1.0 : 0.0, player->vy, player->swimming ? 1.0 : 0.0, jumped ? 1.0 : 0.0, (double)player->seat, player->jumpHeld ? 1.0 : 0.0};
    } else if (name == "player") { // for drawing
        if (!player)
            return {};
        Vec3 p = player->body->GetPosition();
        return {p.GetX(), p.GetY(), p.GetZ(), player->facing, player->vy, player->grounded ? 1.0 : 0.0, player->fell ? 1.0 : 0.0, player->climbing ? 1.0 : 0.0};
    }
    // ---- parts
    else if (name == "vel" && has(1))
        return velocity((int)a[0]);
    else if (name == "setvel" && has(4)) {
        int id = (int)a[0];
        if (isPlayer(id)) {
            player->vy = finite(a[2], 0);
            player->push = Vec3(finite(a[1], 0), 0, finite(a[3], 0));
            return {};
        }
        flush();
        Assembly* as = assemblyOf(id);
        if (as && as->fixed) {
            parts[id].surface = vec(a, 1);
            bodies().InvalidateContactCache(as->body);
            wakeAround(parts[id].assembly);
        } else if (as)
            bodies().SetLinearVelocity(as->body, vec(a, 1));
    } else if (name == "setang" && has(4)) {
        flush();
        Assembly* as = assemblyOf((int)a[0]);
        if (as && !as->fixed)
            bodies().SetAngularVelocity(as->body, vec(a, 1));
    } else if (name == "impulse" && has(4)) {
        int id = (int)a[0];
        if (isPlayer(id)) {
            Vec3 dv = vec(a, 1) / 15;
            player->vy += dv.GetY();
            player->push += Vec3(dv.GetX(), 0, dv.GetZ());
            return {};
        }
        flush();
        Assembly* as = assemblyOf(id);
        if (as && !as->fixed) {
            if (has(7))
                bodies().AddImpulse(as->body, vec(a, 1), vec(a, 4));
            else
                bodies().AddImpulse(as->body, vec(a, 1));
        }
    } else if (name == "angimpulse" && has(4)) {
        flush();
        Assembly* as = assemblyOf((int)a[0]);
        if (as && !as->fixed)
            bodies().AddAngularImpulse(as->body, vec(a, 1));
    } else if (name == "mass" && has(1)) {
        flush();
        Assembly* as = assemblyOf((int)a[0]);
        return {as ? (double)bodies().GetShape(as->body)->GetMassProperties().mMass : 0.0, as ? (double)as->members[0] : 0.0};
    } else if (name == "lost") {
        std::vector<double> out(lost.begin(), lost.end());
        lost.clear();
        return out;
    } else if (name == "gravity" && has(1))
        setGravity(finite(a[0], 196.2f));
    // ---- joints
    else if (name == "weld" && has(15)) { // id, a, b, offset of b from a
        WeldDesc w{(int)a[1], (int)a[2], fromCF(&a[3])};
        w.offset = Mat44::sRotationTranslation(rotationOf(w.offset), w.offset.GetTranslation());
        welds[(int)a[0]] = w;
        dirtyParts.insert({w.a, w.b});
    } else if (name == "unweld" && has(1)) {
        auto it = welds.find((int)a[0]);
        if (it != welds.end()) {
            dirtyParts.insert({it->second.a, it->second.b});
            welds.erase(it);
        }
        auto c = carries.find((int)a[0]);
        if (c != carries.end()) {
            dirtyParts.insert(c->second.part);
            carries.erase(c);
        }
    } else if (name == "con" && has(28)) { // id, type, a, b, attachment a, attachment b, settings...
        ConDesc c;
        c.type = (int)a[1];
        c.a = (int)a[2];
        c.b = (int)a[3];
        c.cfA = fromCF(&a[4]);
        c.cfB = fromCF(&a[16]);
        c.p.assign(a.begin() + 28, a.end());
        ConDesc& old = cons[(int)a[0]];
        // changing only a motor's numbers shouldn't rebuild the joint
        bool same = old.live && old.type == c.type && old.a == c.a && old.b == c.b && old.cfA == c.cfA && old.cfB == c.cfB && c.type <= CON_CYLINDER &&
            old.param(0) == c.param(0) && old.param(1) == c.param(1) && old.param(2) == c.param(2);
        if (same)
            old.p = c.p;
        else {
            if (old.live)
                physics.RemoveConstraint(old.live);
            old = c;
            flush();
            if (!old.live)
                connect(old);
        }
    } else if (name == "uncon" && has(1)) {
        auto it = cons.find((int)a[0]);
        if (it != cons.end()) {
            if (it->second.live) {
                physics.RemoveConstraint(it->second.live);
                for (int id : {it->second.a, it->second.b})
                    if (Part* p = find(id))
                        wakeAround(p->assembly);
            }
            cons.erase(it);
        }
    } else if (name == "coninfo" && has(1)) { // angle in degrees, position along the axis, distance
        auto it = cons.find((int)a[0]);
        if (it == cons.end())
            return {0, 0, 0};
        ConDesc& c = it->second;
        Part *pa = find(c.a), *pb = find(c.b);
        double angle = 0, dist = 0;
        if (c.live && c.type == CON_HINGE)
            angle = static_cast<HingeConstraint*>(c.live.GetPtr())->GetCurrentAngle() * 180 / JPH_PI;
        if (pa && pb)
            dist = (pa->at * c.cfA.GetTranslation() - pb->at * c.cfB.GetTranslation()).Length();
        return {angle, distanceAlong(c), dist};
    } else if (name == "mover" && has(15)) { // id, type, part, attachment, settings...
        Mover m;
        m.type = (int)a[1];
        m.part = (int)a[2];
        m.at = fromCF(&a[3]);
        m.p.assign(a.begin() + 15, a.end());
        movers[(int)a[0]] = m;
    } else if (name == "unmover" && has(1))
        movers.erase((int)a[0]);
    else if (name == "nocollide" && has(3)) {
        Pair k = pairOf((int)a[0], (int)a[1]);
        if (a[2] != 0)
            noCollide.insert(k);
        else
            noCollide.erase(k);
        for (int id : {k.first, k.second})
            if (Assembly* as = assemblyOf(id))
                bodies().InvalidateContactCache(as->body);
    } else if (name == "groups" && has(3)) {
        Pair k = pairOf((int)a[0], (int)a[1]);
        if (a[2] != 0)
            groupsOff.erase(k);
        else
            groupsOff.insert(k);
    }
    // ---- NPCs
    else if (name == "npc" && has(7)) { // root, x, z, speed, jump power, jump, alive
        int root = (int)a[0];
        if (a[6] == 0) {
            if (npcs.erase(root))
                dirtyParts.insert(root);
            return {};
        }
        bool isNew = !npcs.count(root);
        Npc& n = npcs[root];
        n.root = root;
        n.move = Vec3(finite(a[1], 0), 0, finite(a[2], 0));
        n.speed = (float)a[3];
        n.jumpPower = (float)a[4];
        n.jump |= a[5] != 0;
        if (isNew)
            dirtyParts.insert(root);
        else if (n.move.LengthSq() > 0 || n.jump)
            if (Assembly* as = assemblyOf(root))
                if (!as->fixed)
                    bodies().ActivateBody(as->body);
        return {n.grounded ? 1.0 : 0.0};
    }
    // ---- looking around
    else if (name == "ray" && has(6))
        return raycast(vec(a, 0), vec(a, 3));
    else if (name == "box" && has(15)) {
        BoxShape s(Vec3::sMax(vec(a, 12) * 0.5f, Vec3::sReplicate(0.001f)), 0);
        s.SetEmbedded();
        Mat44 m = fromCF(a.data());
        return overlap(&s, Mat44::sRotationTranslation(rotationOf(m), m.GetTranslation()));
    } else if (name == "ball" && has(4)) {
        SphereShape s(std::max(0.001f, (float)a[3]));
        s.SetEmbedded();
        return overlap(&s, Mat44::sTranslation(vec(a, 0)));
    } else if (name == "inpart" && has(1)) {
        flush();
        Part* p = find((int)a[0]);
        if (!p)
            return {};
        ShapeRefC s = shapeOf(*p);
        std::vector<double> out = overlap(s, Mat44::sRotationTranslation(rotationOf(p->at), p->at.GetTranslation()));
        out.erase(std::remove(out.begin(), out.end(), a[0]), out.end());
        return out;
    } else if (name == "castbox" && has(18)) {
        Vec3 h = Vec3::sMax(vec(a, 12) * 0.5f, Vec3::sReplicate(0.001f));
        BoxShape s(h, 0);
        s.SetEmbedded();
        Mat44 m = fromCF(a.data());
        return shapecast(&s, Mat44::sRotationTranslation(rotationOf(m), m.GetTranslation()), vec(a, 15));
    } else if (name == "castball" && has(7)) {
        SphereShape s(std::max(0.001f, (float)a[3]));
        s.SetEmbedded();
        return shapecast(&s, Mat44::sTranslation(vec(a, 0)), vec(a, 4));
    }
    // ---- terrain
    else if (name.rfind("terrain", 0) == 0)
        return terrain.command(name.substr(7), a);
    return {};
}

World::World() {
    startJolt();
    d = std::make_unique<Impl>();
}
World::~World() = default;
void World::setPart(int id, const double* f, int n) { d->setPart(id, f, n); }
void World::removePart(int id) { d->removePart(id); }
void World::clear() { d->clear(); }
void World::step(double dt) { d->step(dt); }
bool World::transform(int id, double* out) { return d->transform(id, out); }
void World::moving(std::vector<double>& out) {
    out.clear();
    d->flush();
    for (auto& [key, a] : d->assemblies) {
        if (a.fixed && a.members.size() == 1)
            continue;
        for (int m : a.members) {
            double cf[12];
            toCF(d->shown(m), cf);
            out.push_back(m);
            out.insert(out.end(), cf, cf + 12);
        }
    }
}
std::vector<int> World::pollTouches() {
    std::vector<int> out;
    out.swap(d->touchLog);
    return out;
}
std::vector<double> World::command(const std::string& n, const std::vector<double>& a) { return d->command(n, a); }
int World::terrainVersion() const { return d->terrain.version; }
std::vector<int> World::terrainChanges(int since) { return d->terrain.changedSince(since); }
std::vector<float> World::terrainMesh(int chunk) { return d->terrain.mesh(chunk); }

} // namespace codr
