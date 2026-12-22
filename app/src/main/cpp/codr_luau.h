// Runs a Luau script with Codr's small Roblox-style layer on top.
// Platform independent: the Android JNI bridge and the desktop test tool both use it.
#pragma once

#include <atomic>
#include <string>
#include <vector>

namespace codr {

enum OutKind { OUT_PRINT = 0, OUT_WARN = 1, OUT_ERROR = 2, OUT_INFO = 3 };

// Number of floats sent per part update, see shim.luau `emitPart`.
// shape, px,py,pz, sx,sy,sz, r00..r22, cr,cg,cb, transparency, anchored, canCollide, setPos
constexpr int PART_FIELDS = 23;

class Host {
public:
    virtual ~Host() = default;
    virtual void out(int kind, const std::string& text) = 0;

    // Only used when running in 3D mode.
    virtual void partUpdate(int id, const double* fields) {}
    virtual void partRemove(int id) {}
    // Current simulated position. Return false if the part is unknown.
    virtual bool partPosition(int id, double& x, double& y, double& z) { return false; }
    // Pairs of part ids that started touching since the last call (flattened a,b,a,b...).
    virtual std::vector<int> pollTouches() { return {}; }
    // Play mode: commands for the walking character (see shim.luau `CHAR`).
    virtual std::vector<double> charCommand(const std::string& cmd, const std::vector<double>& args) { return {}; }
    // Input from the app since the last call, e.g. "click 12", "prompt 40", "gui 7", "promptdown 40".
    virtual std::vector<std::string> pollEvents() { return {}; }
    // Things for the app to show: leaderstats, GUI trees, proximity prompts.
    virtual void gui(const std::string& cmd, const std::string& data) {}
    // Saved game data (DataStoreService). op is "get", "set" or "remove". Returns the stored JSON or "".
    virtual std::string store(const std::string& op, const std::string& name, const std::string& key, const std::string& value) { return ""; }
};

enum Mode { MODE_TEXT = 0, MODE_3D = 1, MODE_PLAY = 2 };

struct RunOptions {
    int mode = MODE_TEXT;
    // Max seconds a script may run without yielding (task.wait etc).
    double budgetSeconds = 5.0;
    // Max bytes the script may allocate.
    size_t memoryLimit = 192u * 1024u * 1024u;
};

// Blocks until the script (and anything it scheduled) finishes, errors or is cancelled.
// Returns true if it finished without an uncaught error in the main chunk.
// projectSource, if not empty, is a Luau chunk describing an instance tree (see LuauTreeWriter.kt).
// Its scripts run instead of userSource.
bool runScript(Host& host, const std::string& shimSource, const std::string& userSource,
               const RunOptions& options, std::atomic<bool>& cancel, const std::string& projectSource = "");

} // namespace codr
