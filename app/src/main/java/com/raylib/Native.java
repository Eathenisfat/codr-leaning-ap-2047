package com.raylib;

import java.nio.ByteBuffer;

/** The way from Raylib.java to raylib itself: cpp/raylib/codr_java.c. */
final class Native {
    static void load(ByteBuffer b) {
        String here = System.getenv("CODR_RAYLIB"); // on a computer, for tests
        if (here != null) System.load(here); else System.loadLibrary("raylib");
        memory(b);
    }

    private static native void memory(ByteBuffer b);
    static native void call(int what, int more);
}
