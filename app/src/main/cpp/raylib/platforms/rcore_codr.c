// raylib on Codr's game screen, and a player that tests a program by pressing keys and looking at the picture.
// Included by rcore.c.
#include "codr_host.h"

static char codrTitle[64];
static HostInput codrLater[32];          // a tap that came and went within one frame: its end waits for the next
static int codrLaterCount = 0;
static bool codrClosing = false;
static double codrStart = 0;
static unsigned char codrWanted[MAX_KEYBOARD_KEYS];

//---------------------------------------------------------------------------------- the player
// Every line of a script is "<seconds> <what> [| message]", in order of time. While one plays, the clock isn't the real
// one: every frame takes as long as SetTargetFPS asks for (or 1/60), so the same program always does the same.
typedef struct { double at; char what[96]; const char *why; } CodrLine;
static struct {
    bool on, over;
    double clock;
    char text[8192], drawn[4096];
    CodrLine lines[128];
    int count, next, heard;
    unsigned char *seen, *kept;          // this frame's picture, and the one from "remember"
} play;

static const struct { const char *name; Color c; } codrColors[] = {
    { "LIGHTGRAY", LIGHTGRAY }, { "GRAY", GRAY }, { "DARKGRAY", DARKGRAY }, { "YELLOW", YELLOW }, { "GOLD", GOLD }, { "ORANGE", ORANGE },
    { "PINK", PINK }, { "RED", RED }, { "MAROON", MAROON }, { "GREEN", GREEN }, { "LIME", LIME }, { "DARKGREEN", DARKGREEN },
    { "SKYBLUE", SKYBLUE }, { "BLUE", BLUE }, { "DARKBLUE", DARKBLUE }, { "PURPLE", PURPLE }, { "VIOLET", VIOLET }, { "DARKPURPLE", DARKPURPLE },
    { "BEIGE", BEIGE }, { "BROWN", BROWN }, { "DARKBROWN", DARKBROWN }, { "WHITE", WHITE }, { "BLACK", BLACK }, { "MAGENTA", MAGENTA }, { "RAYWHITE", RAYWHITE },
};
static const struct { const char *name; int key; } codrKeys[] = {
    { "RIGHT", KEY_RIGHT }, { "LEFT", KEY_LEFT }, { "UP", KEY_UP }, { "DOWN", KEY_DOWN }, { "SPACE", KEY_SPACE }, { "ENTER", KEY_ENTER },
    { "ESCAPE", KEY_ESCAPE }, { "BACKSPACE", KEY_BACKSPACE }, { "TAB", KEY_TAB }, { "SHIFT", KEY_LEFT_SHIFT }, { "CONTROL", KEY_LEFT_CONTROL },
};

static int CodrKey(const char *name)
{
    for (int i = 0; i < (int)(sizeof(codrKeys)/sizeof(*codrKeys)); i++) if (!strcmp(name, codrKeys[i].name)) return codrKeys[i].key;
    return name[0];
}

static bool CodrColor(const char *name, Color *to)
{
    for (int i = 0; i < (int)(sizeof(codrColors)/sizeof(*codrColors)); i++) if (!strcmp(name, codrColors[i].name)) { *to = codrColors[i].c; return true; }
    int r, g, b;
    if (sscanf(name, "%d,%d,%d", &r, &g, &b) != 3) return false;
    *to = (Color){ (unsigned char)r, (unsigned char)g, (unsigned char)b, 255 };
    return true;
}

static void CodrStartPlay(void)
{
    HostScript(play.text, sizeof(play.text));
    play.on = play.text[0] != 0;
    play.count = 0;
    for (char *p = play.text; *p && play.count < 128;)
    {
        char *end = strchr(p, '\n'), *next = end? end + 1 : p + strlen(p);
        if (end) *end = 0;
        CodrLine *line = &play.lines[play.count];
        char *rest, *bar = strstr(p, " | ");
        line->why = bar? bar + 3 : "";
        if (bar) *bar = 0;
        line->at = strtod(p, &rest);
        if (rest != p)
        {
            while (*rest == ' ') rest++;
            snprintf(line->what, sizeof(line->what), "%s", rest);
            for (int n = (int)strlen(line->what); n > 0 && line->what[n - 1] == ' ';) line->what[--n] = 0;
            play.count++;
        }
        p = next;
    }
}

static void CodrVerdict(const char *why)
{
    if (play.over) return;
    play.over = true;
    codrClosing = true;
    char line[600];
    snprintf(line, sizeof(line), "say \1%s\n", why);
    HostTell(line);
}

static void CodrInput(HostInput e);

// Keys and touches of the script wait here until the program asks for input
static HostInput codrSoon[32];
static int codrSoonCount = 0, codrSoonNext = 0;
static void CodrPress(int type, int id, float x, float y) { if (codrSoonCount < 32) codrSoon[codrSoonCount++] = (HostInput){ type, id, x, y }; }
static bool CodrNext(HostInput *e)
{
    if (!play.on) return HostNext(e);
    if (codrSoonNext == codrSoonCount) { codrSoonNext = codrSoonCount = 0; return false; }
    *e = codrSoon[codrSoonNext++];
    return true;
}

static bool CodrNear(const unsigned char *p, Color c)
{
    return abs(p[0] - c.r) < 26 && abs(p[1] - c.g) < 26 && abs(p[2] - c.b) < 26;
}

// How many pixels have this colour within x, y, w, h, and where their middle is
static int CodrCount(Color c, int x, int y, int w, int h, Vector2 *middle)
{
    int W = CORE.Window.render.width, H = CORE.Window.render.height, n = 0;
    double sx = 0, sy = 0;
    for (int j = y < 0? 0 : y; j < H && j < y + h; j++) for (int i = x < 0? 0 : x; i < W && i < x + w; i++)
        if (CodrNear(play.seen + (j*W + i)*4, c)) { n++; sx += i; sy += j; }
    if (middle) *middle = n? (Vector2){ (float)(sx/n), (float)(sy/n) } : (Vector2){ -9999, -9999 };
    return n;
}

// Does one line; gives false when what it looks for isn't so
static bool CodrDo(const char *what)
{
    char a[64] = "", b[64] = "";
    float x = 0, y = 0, far = 0;
    int W = CORE.Window.render.width, H = CORE.Window.render.height;
    Color c;
    if (sscanf(what, "hold %63s", a) == 1) { CodrPress(EV_KEY_DOWN, CodrKey(a), 0, 0); return true; }
    if (sscanf(what, "release %63s", a) == 1) { CodrPress(EV_KEY_UP, CodrKey(a), 0, 0); return true; }
    if (sscanf(what, "tap %63s", a) == 1) { CodrPress(EV_KEY_DOWN, CodrKey(a), 0, 0); CodrPress(EV_KEY_UP, CodrKey(a), 0, 0); return true; }
    if (!strncmp(what, "type ", 5)) { for (const char *p = what + 5; *p; p++) CodrPress(EV_CHAR, *p, 0, 0); return true; }
    if (sscanf(what, "touch %f %f", &x, &y) == 2) { CodrPress(EV_DOWN, 1, x, y); return true; }
    if (sscanf(what, "drag %f %f", &x, &y) == 2) { CodrPress(EV_MOVE, 1, x, y); return true; }
    if (!strcmp(what, "lift")) { CodrPress(EV_UP, 1, CORE.Input.Mouse.currentPosition.x, CORE.Input.Mouse.currentPosition.y); return true; }
    if (sscanf(what, "click %f %f", &x, &y) == 2) { CodrPress(EV_DOWN, 1, x, y); CodrPress(EV_UP, 1, x, y); return true; }
    if (!strncmp(what, "text ", 5)) return strstr(play.drawn, what + 5) != NULL;
    if (!strncmp(what, "no text ", 8)) return strstr(play.drawn, what + 8) == NULL;
    if (!strcmp(what, "sound")) { bool was = play.heard > 0; play.heard = 0; return was; }
    if (!strcmp(what, "no sound")) { bool was = play.heard == 0; play.heard = 0; return was; }
    if (!strcmp(what, "remember"))
    {
        free(play.kept);
        play.kept = malloc(W*H*4);
        memcpy(play.kept, play.seen, W*H*4);
        return true;
    }
    if (!strcmp(what, "changed") || !strcmp(what, "same"))
    {
        int n = 0;
        for (int i = 0; play.kept && i < W*H; i++) if (!CodrNear(play.kept + i*4, (Color){ play.seen[i*4], play.seen[i*4 + 1], play.seen[i*4 + 2], 255 })) n++;
        return (n > 12) == (what[0] == 'c');
    }
    int least, most, w = W, h = H, left = 0, top = 0;
    if (sscanf(what, "pixel %f %f %63s", &x, &y, a) == 3 && CodrColor(a, &c)) return x >= 0 && y >= 0 && x < W && y < H && CodrNear(play.seen + ((int)y*W + (int)x)*4, c);
    if (sscanf(what, "no pixel %f %f %63s", &x, &y, a) == 3 && CodrColor(a, &c)) return !CodrNear(play.seen + ((int)y*W + (int)x)*4, c);
    // the middle of everything in this colour
    if (sscanf(what, "at %63s %f %f %f", a, &x, &y, &far) == 4 && CodrColor(a, &c))
    {
        Vector2 middle;
        CodrCount(c, 0, 0, W, H, &middle);
        return fabsf(middle.x - x) <= far && fabsf(middle.y - y) <= far;
    }
    if (sscanf(what, "%63s of %63s", a, b) == 2 && CodrColor(b, &c))   // "left of", "right of": which side of x, or above and below y
    {
        Vector2 middle;
        int n = CodrCount(c, 0, 0, W, H, &middle);
        if (sscanf(what, "%*s of %*s %f", &x) == 1 && n > 0)
            return !strcmp(a, "left")? middle.x < x : !strcmp(a, "right")? middle.x > x : !strcmp(a, "above")? middle.y < x : middle.y > x;
        return false;
    }
    if (sscanf(what, "area %63s %d %d in %d %d %d %d", a, &least, &most, &left, &top, &w, &h) >= 3 && CodrColor(a, &c))
    {
        int n = CodrCount(c, left, top, w, h, NULL);
        return n >= least && n <= most;
    }
    if (!strncmp(what, "size ", 5)) return sscanf(what, "size %d %d", &least, &most) == 2 && least == W && most == H;
    char wrong[160];
    snprintf(wrong, sizeof(wrong), "This check has a mistake in it: %s", what);
    CodrVerdict(wrong);
    return true;
}

// Before every picture is shown: does everything in the script whose time has come
static void CodrPlayFrame(void)
{
    if (play.over || play.next >= play.count || play.lines[play.next].at > play.clock + 1e-6) { play.drawn[0] = 0; return; }
    int W = CORE.Window.render.width, H = CORE.Window.render.height;
    free(play.seen);
    play.seen = rlReadScreenPixels(W, H);
    while (!play.over && play.next < play.count && play.lines[play.next].at <= play.clock + 1e-6)
    {
        CodrLine *line = &play.lines[play.next++];
        if (!CodrDo(line->what)) CodrVerdict(line->why[0]? line->why : TextFormat("After %.1f seconds this should be so: %s", line->at, line->what));
        if (play.next == play.count) CodrVerdict("ok");
    }
    play.drawn[0] = 0;
}

void CodrDrawn(const char *text)
{
    if (!play.on || text == NULL) return;
    size_t n = strlen(play.drawn);
    snprintf(play.drawn + n, sizeof(play.drawn) - n, "%s\n", text);
}

void CodrHeard(void) { play.heard++; }

static unsigned int CodrSeed(void) { return play.on? 7 : (unsigned int)time(NULL); }

static void CodrWait(double seconds)
{
    if (play.on) play.clock += seconds;
    else HostWait(seconds);
}

//---------------------------------------------------------------------------------- input
// The app only shows buttons for the keys a program asks about
static void CodrWant(int key)
{
    if (key <= 0 || key >= MAX_KEYBOARD_KEYS || codrWanted[key] || !CORE.Window.ready) return;
    codrWanted[key] = 1;
    char line[32];
    snprintf(line, sizeof(line), "key %d", key);
    HostTell(line);
}

// Whoever asks which letters were typed gets a keyboard
static void CodrTyping(void)
{
    static double told = -1;
    if (!CORE.Window.ready || told == codrStart) return;
    told = codrStart;
    HostTell("typing");
}

static void CodrGesture(int action)
{
#if defined(SUPPORT_GESTURES_SYSTEM)
    GestureEvent g = { 0 };
    g.touchAction = action;
    g.pointCount = CORE.Input.Touch.pointCount;
    for (int i = 0; i < g.pointCount && i < MAX_TOUCH_POINTS; i++)
    {
        g.pointId[i] = CORE.Input.Touch.pointId[i];
        g.position[i].x = CORE.Input.Touch.position[i].x/(float)CORE.Window.screen.width;
        g.position[i].y = CORE.Input.Touch.position[i].y/(float)CORE.Window.screen.height;
    }
    ProcessGestureEvent(g);
#endif
}

static void CodrInput(HostInput e)
{
    if (e.type == EV_KEY_DOWN || e.type == EV_KEY_UP)
    {
        if (e.id <= 0 || e.id >= MAX_KEYBOARD_KEYS) return;
        CORE.Input.Keyboard.currentKeyState[e.id] = e.type == EV_KEY_DOWN;
        if (e.type == EV_KEY_DOWN && CORE.Input.Keyboard.keyPressedQueueCount < MAX_KEY_PRESSED_QUEUE)
            CORE.Input.Keyboard.keyPressedQueue[CORE.Input.Keyboard.keyPressedQueueCount++] = e.id;
        if (e.type == EV_KEY_DOWN && e.id == CORE.Input.Keyboard.exitKey) CORE.Window.shouldClose = true;
        return;
    }
    if (e.type == EV_CHAR)
    {
        if (CORE.Input.Keyboard.charPressedQueueCount < MAX_CHAR_PRESSED_QUEUE) CORE.Input.Keyboard.charPressedQueue[CORE.Input.Keyboard.charPressedQueueCount++] = e.id;
        return;
    }
    if (e.type == EV_CLOSE) { codrClosing = true; return; }

    int n = CORE.Input.Touch.pointCount, i = 0;
    while (i < n && CORE.Input.Touch.pointId[i] != e.id) i++;
    if (i == n)
    {
        if (e.type != EV_DOWN || n == MAX_TOUCH_POINTS) return;
        CORE.Input.Touch.pointCount = ++n;
        CORE.Input.Touch.pointId[i] = e.id;
    }
    CORE.Input.Touch.position[i] = (Vector2){ e.x, e.y };
    // the first finger is the mouse
    if (i == 0)
    {
        CORE.Input.Mouse.currentPosition = (Vector2){ e.x, e.y };
        if (e.type == EV_DOWN) CORE.Input.Mouse.previousPosition = CORE.Input.Mouse.currentPosition;   // a finger doesn't move there, it lands
        CORE.Input.Mouse.currentButtonState[MOUSE_BUTTON_LEFT] = e.type != EV_UP;
    }
    CORE.Input.Touch.currentTouchState[i] = e.type != EV_UP;
    CodrGesture(e.type == EV_DOWN? TOUCH_ACTION_DOWN : e.type == EV_MOVE? TOUCH_ACTION_MOVE : TOUCH_ACTION_UP);
    if (e.type == EV_UP)
    {
        for (int k = i; k + 1 < n; k++)
        {
            CORE.Input.Touch.pointId[k] = CORE.Input.Touch.pointId[k + 1];
            CORE.Input.Touch.position[k] = CORE.Input.Touch.position[k + 1];
            CORE.Input.Touch.currentTouchState[k] = CORE.Input.Touch.currentTouchState[k + 1];
        }
        CORE.Input.Touch.currentTouchState[n - 1] = 0;
        CORE.Input.Touch.pointCount = n - 1;
    }
}

void PollInputEvents(void)
{
#if defined(SUPPORT_GESTURES_SYSTEM)
    UpdateGestures();
#endif
    CORE.Input.Keyboard.keyPressedQueueCount = 0;
    CORE.Input.Keyboard.charPressedQueueCount = 0;
    memcpy(CORE.Input.Keyboard.previousKeyState, CORE.Input.Keyboard.currentKeyState, sizeof(CORE.Input.Keyboard.previousKeyState));
    memset(CORE.Input.Keyboard.keyRepeatInFrame, 0, sizeof(CORE.Input.Keyboard.keyRepeatInFrame));
    memcpy(CORE.Input.Mouse.previousButtonState, CORE.Input.Mouse.currentButtonState, sizeof(CORE.Input.Mouse.previousButtonState));
    memcpy(CORE.Input.Touch.previousTouchState, CORE.Input.Touch.currentTouchState, sizeof(CORE.Input.Touch.previousTouchState));
    CORE.Input.Mouse.previousPosition = CORE.Input.Mouse.currentPosition;
    CORE.Input.Mouse.previousWheelMove = CORE.Input.Mouse.currentWheelMove;
    CORE.Input.Mouse.currentWheelMove = (Vector2){ 0 };
    CORE.Input.Gamepad.lastButtonPressed = 0;

    int later = codrLaterCount;
    codrLaterCount = 0;
    HostInput old[32];
    memcpy(old, codrLater, sizeof(old));
    for (int i = 0; i < later; i++) CodrInput(old[i]);

    unsigned char fresh[MAX_KEYBOARD_KEYS] = { 0 };
    int freshIds[16], freshCount = 0;
    HostInput e;
    while (CodrNext(&e))
    {
        bool wait = false;
        if (e.type == EV_KEY_DOWN && e.id > 0 && e.id < MAX_KEYBOARD_KEYS) fresh[e.id] = 1;
        else if (e.type == EV_KEY_UP && e.id > 0 && e.id < MAX_KEYBOARD_KEYS) wait = fresh[e.id];
        else if (e.type == EV_DOWN && freshCount < 16) freshIds[freshCount++] = e.id;
        else if (e.type == EV_UP) for (int i = 0; i < freshCount; i++) wait |= freshIds[i] == e.id;
        if (wait && codrLaterCount < 32) codrLater[codrLaterCount++] = e;
        else CodrInput(e);
    }
}

//---------------------------------------------------------------------------------- window
void CodrNeedWindow(void)
{
    if (!CORE.Window.ready) HostStop("There's no game screen yet, or not any more. InitWindow has to come before drawing and loading, and CloseWindow last.");
}

bool WindowShouldClose(void)
{
    CodrNeedWindow();
    bool close = CORE.Window.shouldClose || codrClosing;
    CORE.Window.shouldClose = false;
    return close;
}

int InitPlatform(void)
{
    CodrStartPlay();
    codrClosing = false;
    codrLaterCount = 0;
    memset(codrWanted, 0, sizeof(codrWanted));
    int w = CORE.Window.screen.width, h = CORE.Window.screen.height;
    snprintf(codrTitle, sizeof(codrTitle), "%s", CORE.Window.title? CORE.Window.title : "");
    CORE.Window.title = codrTitle;
    char line[128];
    snprintf(line, sizeof(line), "open %d %d %s", w, h, codrTitle);
    HostTell(line);
    if (!HostOpen(&w, &h, CORE.Window.flags & FLAG_MSAA_4X_HINT))
    {
        TRACELOG(LOG_FATAL, "The game screen couldn't be opened");
        return -1;
    }
    CORE.Window.screen.width = CORE.Window.render.width = CORE.Window.currentFbo.width = CORE.Window.display.width = w;
    CORE.Window.screen.height = CORE.Window.render.height = CORE.Window.currentFbo.height = CORE.Window.display.height = h;
    CORE.Window.ready = true;
    rlLoadExtensions(HostGl);
    codrStart = 0;
    codrStart = HostClock();
    CORE.Time.previous = GetTime();
    CORE.Storage.basePath = GetWorkingDirectory();
    return 0;
}

void ClosePlatform(void)
{
    if (play.on) CodrVerdict("The game closed before the check was done.");
    HostTell("close");
    HostShut();
}

void SwapScreenBuffer(void)
{
    if (play.on)
    {
        if (CORE.Time.target <= 0) play.clock += 1.0/60;
        CodrPlayFrame();
    }
    HostShow(play.on);
}

double GetTime(void) { return play.on? play.clock : HostClock() - codrStart; }

void SetWindowTitle(const char *title) { snprintf(codrTitle, sizeof(codrTitle), "%s", title); }
void SetWindowMinSize(int width, int height) { }
void SetWindowMaxSize(int width, int height) { }
void SetMousePosition(int x, int y) { CORE.Input.Mouse.previousPosition = CORE.Input.Mouse.currentPosition = (Vector2){ (float)x, (float)y }; }
void ShowCursor(void) { CORE.Input.Mouse.cursorHidden = false; }
void HideCursor(void) { CORE.Input.Mouse.cursorHidden = true; }
void EnableCursor(void) { CORE.Input.Mouse.cursorHidden = false; }
void DisableCursor(void) { CORE.Input.Mouse.cursorHidden = true; }

// A phone's game screen has one size and place, so these do nothing
void ToggleFullscreen(void) { }
void ToggleBorderlessWindowed(void) { }
void MaximizeWindow(void) { }
void MinimizeWindow(void) { }
void RestoreWindow(void) { }
void SetWindowState(unsigned int flags) { CORE.Window.flags |= flags; }
void ClearWindowState(unsigned int flags) { CORE.Window.flags &= ~flags; }
void SetWindowIcon(Image image) { }
void SetWindowIcons(Image *images, int count) { }
void SetWindowPosition(int x, int y) { }
void SetWindowMonitor(int monitor) { }
void SetWindowSize(int width, int height) { TRACELOG(LOG_WARNING, "The size can't change any more: give it to InitWindow"); }
void SetWindowOpacity(float opacity) { }
void SetWindowFocused(void) { }
void *GetWindowHandle(void) { return NULL; }
int GetMonitorCount(void) { return 1; }
int GetCurrentMonitor(void) { return 0; }
Vector2 GetMonitorPosition(int monitor) { return (Vector2){ 0, 0 }; }
int GetMonitorWidth(int monitor) { return CORE.Window.display.width; }
int GetMonitorHeight(int monitor) { return CORE.Window.display.height; }
int GetMonitorPhysicalWidth(int monitor) { return 0; }
int GetMonitorPhysicalHeight(int monitor) { return 0; }
int GetMonitorRefreshRate(int monitor) { return 60; }
const char *GetMonitorName(int monitor) { return "Codr"; }
Vector2 GetWindowPosition(void) { return (Vector2){ 0, 0 }; }
Vector2 GetWindowScaleDPI(void) { return (Vector2){ 1.0f, 1.0f }; }
static char codrClip[1024];
void SetClipboardText(const char *text) { snprintf(codrClip, sizeof(codrClip), "%s", text); }
const char *GetClipboardText(void) { return codrClip; }
Image GetClipboardImage(void) { return (Image){ 0 }; }
void OpenURL(const char *url) { TRACELOG(LOG_WARNING, "Codr doesn't open websites from a game"); }
int SetGamepadMappings(const char *mappings) { return 0; }
void SetGamepadVibration(int gamepad, float leftMotor, float rightMotor, float duration) { }
void SetMouseCursor(int cursor) { }
const char *GetKeyName(int key)
{
    static char one[2];
    for (int i = 0; i < (int)(sizeof(codrKeys)/sizeof(*codrKeys)); i++) if (key == codrKeys[i].key) return codrKeys[i].name;
    one[0] = (key > 32 && key < 127)? (char)key : 0;
    return one;
}
