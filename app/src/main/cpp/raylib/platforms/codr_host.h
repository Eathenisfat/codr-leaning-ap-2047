// What rcore_codr.c needs from what it runs in: codr_native.c on a phone or computer, tools/raylib/web.c in a browser.
#ifndef CODR_HOST_H
#define CODR_HOST_H
#include <stdbool.h>

enum { EV_DOWN, EV_MOVE, EV_UP, EV_KEY_DOWN, EV_KEY_UP, EV_CHAR, EV_CLOSE };
typedef struct { int type, id; float x, y; } HostInput;

bool HostOpen(int *width, int *height, bool smooth);  // a window and OpenGL ES 3; 0 for a size means: as big as fits
void HostShow(bool fast);                             // what was drawn goes to the screen
void HostShut(void);
double HostClock(void);                               // seconds
void HostWait(double seconds);
bool HostNext(HostInput *event);
void HostTell(const char *line);                      // "open w h title", "keys 262 263", "say ...", "close"
void HostStop(const char *why);                        // ends the program; doesn't come back
void HostScript(char *to, int most);                  // the check to play, or ""
void *HostGl(const char *name);
#endif
