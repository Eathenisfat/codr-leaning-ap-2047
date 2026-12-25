// The game screen for C++ and JavaScript: everything is asked of game.js, which runs in the same worker.
#include "platforms/codr_host.h"
#include <string.h>

#define FROM(name) __attribute__((import_module("codr_game"), import_name(#name)))
FROM(open) int gameOpen(int *size, int smooth);
FROM(show) void gameShow(int fast);       // these two let the page do its work meanwhile
FROM(wait) void gameWait(double seconds);
FROM(shut) void gameShut(void);
FROM(clock) double gameClock(void);
FROM(next) int gameNext(HostInput *event);
FROM(tell) void gameTell(const char *line, int length);
FROM(stop) void gameStop(const char *why, int length);
FROM(script) void gameScript(char *to, int most);
void CodrPump(void);

bool HostOpen(int *w, int *h, bool smooth)
{
    int size[2] = { *w, *h };
    bool ok = gameOpen(size, smooth);
    *w = size[0]; *h = size[1];
    return ok;
}
void HostShow(bool fast) { if (!fast) CodrPump(); gameShow(fast); }
void HostShut(void) { gameShut(); }
double HostClock(void) { return gameClock(); }
void HostWait(double seconds) { gameWait(seconds); }
bool HostNext(HostInput *event) { return gameNext(event); }
void HostTell(const char *line) { gameTell(line, (int)strlen(line)); }
void HostStop(const char *why) { gameStop(why, (int)strlen(why)); __builtin_trap(); }
void HostScript(char *to, int most) { gameScript(to, most); }
void *HostGl(const char *name) { return 0; }
