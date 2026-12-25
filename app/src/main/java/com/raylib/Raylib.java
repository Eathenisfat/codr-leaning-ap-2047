package com.raylib;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/** raylib for Java: draw, play sounds and make games. Written by tools/raylib/bind.py; names are those of Jaylib. */
public class Raylib {
    // everything goes through one piece of memory: arguments in, result out. raylib works on one thread only anyway.
    private static final ByteBuffer mem = ByteBuffer.allocateDirect(1 << 20).order(ByteOrder.nativeOrder());
    static { Native.load(mem); }
    private static int text(int at, String s) { byte[] t = (s == null ? "" : s).getBytes(StandardCharsets.UTF_8); mem.position(at); mem.put(t, 0, Math.min(t.length, 60000)); mem.put((byte) 0); return (mem.position() + 15) & ~15; }
    private static String text() { int n = 0; while (mem.get(n) != 0) n++; byte[] t = new byte[n]; mem.position(0); mem.get(t); return new String(t, StandardCharsets.UTF_8); }

    public static class Vector2 {
        public float x;
        public float y;
        public Vector2() {}
        public Vector2(float x, float y) { this.x = x; this.y = y; }
        public float x() { return x; }
        public Vector2 x(float x) { this.x = x; return this; }
        public float y() { return y; }
        public Vector2 y(float y) { this.y = y; return this; }
        void put(int at) { mem.putFloat(at + 0, x); mem.putFloat(at + 4, y); }
        Vector2 get(int at) { x = mem.getFloat(at + 0); y = mem.getFloat(at + 4); return this; }
        @Override public String toString() { return "Vector2(" + "x=" + x + ", " + "y=" + y + ")"; }
    }
    public static class Vector3 {
        public float x;
        public float y;
        public float z;
        public Vector3() {}
        public Vector3(float x, float y, float z) { this.x = x; this.y = y; this.z = z; }
        public float x() { return x; }
        public Vector3 x(float x) { this.x = x; return this; }
        public float y() { return y; }
        public Vector3 y(float y) { this.y = y; return this; }
        public float z() { return z; }
        public Vector3 z(float z) { this.z = z; return this; }
        void put(int at) { mem.putFloat(at + 0, x); mem.putFloat(at + 4, y); mem.putFloat(at + 8, z); }
        Vector3 get(int at) { x = mem.getFloat(at + 0); y = mem.getFloat(at + 4); z = mem.getFloat(at + 8); return this; }
        @Override public String toString() { return "Vector3(" + "x=" + x + ", " + "y=" + y + ", " + "z=" + z + ")"; }
    }
    public static class Vector4 {
        public float x;
        public float y;
        public float z;
        public float w;
        public Vector4() {}
        public Vector4(float x, float y, float z, float w) { this.x = x; this.y = y; this.z = z; this.w = w; }
        public float x() { return x; }
        public Vector4 x(float x) { this.x = x; return this; }
        public float y() { return y; }
        public Vector4 y(float y) { this.y = y; return this; }
        public float z() { return z; }
        public Vector4 z(float z) { this.z = z; return this; }
        public float w() { return w; }
        public Vector4 w(float w) { this.w = w; return this; }
        void put(int at) { mem.putFloat(at + 0, x); mem.putFloat(at + 4, y); mem.putFloat(at + 8, z); mem.putFloat(at + 12, w); }
        Vector4 get(int at) { x = mem.getFloat(at + 0); y = mem.getFloat(at + 4); z = mem.getFloat(at + 8); w = mem.getFloat(at + 12); return this; }
        @Override public String toString() { return "Vector4(" + "x=" + x + ", " + "y=" + y + ", " + "z=" + z + ", " + "w=" + w + ")"; }
    }
    public static class Matrix {
        public float m0;
        public float m4;
        public float m8;
        public float m12;
        public float m1;
        public float m5;
        public float m9;
        public float m13;
        public float m2;
        public float m6;
        public float m10;
        public float m14;
        public float m3;
        public float m7;
        public float m11;
        public float m15;
        public Matrix() {}
        public Matrix(float m0, float m4, float m8, float m12, float m1, float m5, float m9, float m13, float m2, float m6, float m10, float m14, float m3, float m7, float m11, float m15) { this.m0 = m0; this.m4 = m4; this.m8 = m8; this.m12 = m12; this.m1 = m1; this.m5 = m5; this.m9 = m9; this.m13 = m13; this.m2 = m2; this.m6 = m6; this.m10 = m10; this.m14 = m14; this.m3 = m3; this.m7 = m7; this.m11 = m11; this.m15 = m15; }
        public float m0() { return m0; }
        public Matrix m0(float m0) { this.m0 = m0; return this; }
        public float m4() { return m4; }
        public Matrix m4(float m4) { this.m4 = m4; return this; }
        public float m8() { return m8; }
        public Matrix m8(float m8) { this.m8 = m8; return this; }
        public float m12() { return m12; }
        public Matrix m12(float m12) { this.m12 = m12; return this; }
        public float m1() { return m1; }
        public Matrix m1(float m1) { this.m1 = m1; return this; }
        public float m5() { return m5; }
        public Matrix m5(float m5) { this.m5 = m5; return this; }
        public float m9() { return m9; }
        public Matrix m9(float m9) { this.m9 = m9; return this; }
        public float m13() { return m13; }
        public Matrix m13(float m13) { this.m13 = m13; return this; }
        public float m2() { return m2; }
        public Matrix m2(float m2) { this.m2 = m2; return this; }
        public float m6() { return m6; }
        public Matrix m6(float m6) { this.m6 = m6; return this; }
        public float m10() { return m10; }
        public Matrix m10(float m10) { this.m10 = m10; return this; }
        public float m14() { return m14; }
        public Matrix m14(float m14) { this.m14 = m14; return this; }
        public float m3() { return m3; }
        public Matrix m3(float m3) { this.m3 = m3; return this; }
        public float m7() { return m7; }
        public Matrix m7(float m7) { this.m7 = m7; return this; }
        public float m11() { return m11; }
        public Matrix m11(float m11) { this.m11 = m11; return this; }
        public float m15() { return m15; }
        public Matrix m15(float m15) { this.m15 = m15; return this; }
        void put(int at) { mem.putFloat(at + 0, m0); mem.putFloat(at + 4, m4); mem.putFloat(at + 8, m8); mem.putFloat(at + 12, m12); mem.putFloat(at + 16, m1); mem.putFloat(at + 20, m5); mem.putFloat(at + 24, m9); mem.putFloat(at + 28, m13); mem.putFloat(at + 32, m2); mem.putFloat(at + 36, m6); mem.putFloat(at + 40, m10); mem.putFloat(at + 44, m14); mem.putFloat(at + 48, m3); mem.putFloat(at + 52, m7); mem.putFloat(at + 56, m11); mem.putFloat(at + 60, m15); }
        Matrix get(int at) { m0 = mem.getFloat(at + 0); m4 = mem.getFloat(at + 4); m8 = mem.getFloat(at + 8); m12 = mem.getFloat(at + 12); m1 = mem.getFloat(at + 16); m5 = mem.getFloat(at + 20); m9 = mem.getFloat(at + 24); m13 = mem.getFloat(at + 28); m2 = mem.getFloat(at + 32); m6 = mem.getFloat(at + 36); m10 = mem.getFloat(at + 40); m14 = mem.getFloat(at + 44); m3 = mem.getFloat(at + 48); m7 = mem.getFloat(at + 52); m11 = mem.getFloat(at + 56); m15 = mem.getFloat(at + 60); return this; }
        @Override public String toString() { return "Matrix(" + "m0=" + m0 + ", " + "m4=" + m4 + ", " + "m8=" + m8 + ", " + "m12=" + m12 + ", " + "m1=" + m1 + ", " + "m5=" + m5 + ", " + "m9=" + m9 + ", " + "m13=" + m13 + ", " + "m2=" + m2 + ", " + "m6=" + m6 + ", " + "m10=" + m10 + ", " + "m14=" + m14 + ", " + "m3=" + m3 + ", " + "m7=" + m7 + ", " + "m11=" + m11 + ", " + "m15=" + m15 + ")"; }
    }
    public static class Color {
        public int r;
        public int g;
        public int b;
        public int a;
        public Color() {}
        public Color(int r, int g, int b, int a) { this.r = r; this.g = g; this.b = b; this.a = a; }
        public Color(int r, int g, int b) { this(r, g, b, 255); }
        public int r() { return r; }
        public Color r(int r) { this.r = r; return this; }
        public int g() { return g; }
        public Color g(int g) { this.g = g; return this; }
        public int b() { return b; }
        public Color b(int b) { this.b = b; return this; }
        public int a() { return a; }
        public Color a(int a) { this.a = a; return this; }
        void put(int at) { mem.put(at + 0, (byte) r); mem.put(at + 1, (byte) g); mem.put(at + 2, (byte) b); mem.put(at + 3, (byte) a); }
        Color get(int at) { r = mem.get(at + 0) & 255; g = mem.get(at + 1) & 255; b = mem.get(at + 2) & 255; a = mem.get(at + 3) & 255; return this; }
        @Override public String toString() { return "Color(" + "r=" + r + ", " + "g=" + g + ", " + "b=" + b + ", " + "a=" + a + ")"; }
    }
    public static class Rectangle {
        public float x;
        public float y;
        public float width;
        public float height;
        public Rectangle() {}
        public Rectangle(float x, float y, float width, float height) { this.x = x; this.y = y; this.width = width; this.height = height; }
        public float x() { return x; }
        public Rectangle x(float x) { this.x = x; return this; }
        public float y() { return y; }
        public Rectangle y(float y) { this.y = y; return this; }
        public float width() { return width; }
        public Rectangle width(float width) { this.width = width; return this; }
        public float height() { return height; }
        public Rectangle height(float height) { this.height = height; return this; }
        void put(int at) { mem.putFloat(at + 0, x); mem.putFloat(at + 4, y); mem.putFloat(at + 8, width); mem.putFloat(at + 12, height); }
        Rectangle get(int at) { x = mem.getFloat(at + 0); y = mem.getFloat(at + 4); width = mem.getFloat(at + 8); height = mem.getFloat(at + 12); return this; }
        @Override public String toString() { return "Rectangle(" + "x=" + x + ", " + "y=" + y + ", " + "width=" + width + ", " + "height=" + height + ")"; }
    }
    public static class Image {
        public long data;
        public int width;
        public int height;
        public int mipmaps;
        public int format;
        public Image() {}
        public Image(long data, int width, int height, int mipmaps, int format) { this.data = data; this.width = width; this.height = height; this.mipmaps = mipmaps; this.format = format; }
        public long data() { return data; }
        public Image data(long data) { this.data = data; return this; }
        public int width() { return width; }
        public Image width(int width) { this.width = width; return this; }
        public int height() { return height; }
        public Image height(int height) { this.height = height; return this; }
        public int mipmaps() { return mipmaps; }
        public Image mipmaps(int mipmaps) { this.mipmaps = mipmaps; return this; }
        public int format() { return format; }
        public Image format(int format) { this.format = format; return this; }
        void put(int at) { mem.putLong(at + 0, data); mem.putInt(at + 8, width); mem.putInt(at + 12, height); mem.putInt(at + 16, mipmaps); mem.putInt(at + 20, format); }
        Image get(int at) { data = mem.getLong(at + 0); width = mem.getInt(at + 8); height = mem.getInt(at + 12); mipmaps = mem.getInt(at + 16); format = mem.getInt(at + 20); return this; }
        @Override public String toString() { return "Image(" + "data=" + data + ", " + "width=" + width + ", " + "height=" + height + ", " + "mipmaps=" + mipmaps + ", " + "format=" + format + ")"; }
    }
    public static class Texture {
        public int id;
        public int width;
        public int height;
        public int mipmaps;
        public int format;
        public Texture() {}
        public Texture(int id, int width, int height, int mipmaps, int format) { this.id = id; this.width = width; this.height = height; this.mipmaps = mipmaps; this.format = format; }
        public int id() { return id; }
        public Texture id(int id) { this.id = id; return this; }
        public int width() { return width; }
        public Texture width(int width) { this.width = width; return this; }
        public int height() { return height; }
        public Texture height(int height) { this.height = height; return this; }
        public int mipmaps() { return mipmaps; }
        public Texture mipmaps(int mipmaps) { this.mipmaps = mipmaps; return this; }
        public int format() { return format; }
        public Texture format(int format) { this.format = format; return this; }
        void put(int at) { mem.putInt(at + 0, id); mem.putInt(at + 4, width); mem.putInt(at + 8, height); mem.putInt(at + 12, mipmaps); mem.putInt(at + 16, format); }
        Texture get(int at) { id = mem.getInt(at + 0); width = mem.getInt(at + 4); height = mem.getInt(at + 8); mipmaps = mem.getInt(at + 12); format = mem.getInt(at + 16); return this; }
        @Override public String toString() { return "Texture(" + "id=" + id + ", " + "width=" + width + ", " + "height=" + height + ", " + "mipmaps=" + mipmaps + ", " + "format=" + format + ")"; }
    }
    public static class RenderTexture {
        public int id;
        public Texture texture = new Texture();
        public Texture depth = new Texture();
        public RenderTexture() {}
        public RenderTexture(int id, Texture texture, Texture depth) { this.id = id; this.texture = texture; this.depth = depth; }
        public int id() { return id; }
        public RenderTexture id(int id) { this.id = id; return this; }
        public Texture texture() { return texture; }
        public RenderTexture texture(Texture texture) { this.texture = texture; return this; }
        public Texture depth() { return depth; }
        public RenderTexture depth(Texture depth) { this.depth = depth; return this; }
        void put(int at) { mem.putInt(at + 0, id); texture.put(at + 4); depth.put(at + 24); }
        RenderTexture get(int at) { id = mem.getInt(at + 0); texture.get(at + 4); depth.get(at + 24); return this; }
        @Override public String toString() { return "RenderTexture(" + "id=" + id + ", " + "texture=" + texture + ", " + "depth=" + depth + ")"; }
    }
    public static class NPatchInfo {
        public Rectangle source = new Rectangle();
        public int left;
        public int top;
        public int right;
        public int bottom;
        public int layout;
        public NPatchInfo() {}
        public NPatchInfo(Rectangle source, int left, int top, int right, int bottom, int layout) { this.source = source; this.left = left; this.top = top; this.right = right; this.bottom = bottom; this.layout = layout; }
        public Rectangle source() { return source; }
        public NPatchInfo source(Rectangle source) { this.source = source; return this; }
        public int left() { return left; }
        public NPatchInfo left(int left) { this.left = left; return this; }
        public int top() { return top; }
        public NPatchInfo top(int top) { this.top = top; return this; }
        public int right() { return right; }
        public NPatchInfo right(int right) { this.right = right; return this; }
        public int bottom() { return bottom; }
        public NPatchInfo bottom(int bottom) { this.bottom = bottom; return this; }
        public int layout() { return layout; }
        public NPatchInfo layout(int layout) { this.layout = layout; return this; }
        void put(int at) { source.put(at + 0); mem.putInt(at + 16, left); mem.putInt(at + 20, top); mem.putInt(at + 24, right); mem.putInt(at + 28, bottom); mem.putInt(at + 32, layout); }
        NPatchInfo get(int at) { source.get(at + 0); left = mem.getInt(at + 16); top = mem.getInt(at + 20); right = mem.getInt(at + 24); bottom = mem.getInt(at + 28); layout = mem.getInt(at + 32); return this; }
        @Override public String toString() { return "NPatchInfo(" + "source=" + source + ", " + "left=" + left + ", " + "top=" + top + ", " + "right=" + right + ", " + "bottom=" + bottom + ", " + "layout=" + layout + ")"; }
    }
    public static class Font {
        public int baseSize;
        public int glyphCount;
        public int glyphPadding;
        public Texture texture = new Texture();
        public long recs;
        public long glyphs;
        public Font() {}
        public Font(int baseSize, int glyphCount, int glyphPadding, Texture texture, long recs, long glyphs) { this.baseSize = baseSize; this.glyphCount = glyphCount; this.glyphPadding = glyphPadding; this.texture = texture; this.recs = recs; this.glyphs = glyphs; }
        public int baseSize() { return baseSize; }
        public Font baseSize(int baseSize) { this.baseSize = baseSize; return this; }
        public int glyphCount() { return glyphCount; }
        public Font glyphCount(int glyphCount) { this.glyphCount = glyphCount; return this; }
        public int glyphPadding() { return glyphPadding; }
        public Font glyphPadding(int glyphPadding) { this.glyphPadding = glyphPadding; return this; }
        public Texture texture() { return texture; }
        public Font texture(Texture texture) { this.texture = texture; return this; }
        public long recs() { return recs; }
        public Font recs(long recs) { this.recs = recs; return this; }
        public long glyphs() { return glyphs; }
        public Font glyphs(long glyphs) { this.glyphs = glyphs; return this; }
        void put(int at) { mem.putInt(at + 0, baseSize); mem.putInt(at + 4, glyphCount); mem.putInt(at + 8, glyphPadding); texture.put(at + 12); mem.putLong(at + 32, recs); mem.putLong(at + 40, glyphs); }
        Font get(int at) { baseSize = mem.getInt(at + 0); glyphCount = mem.getInt(at + 4); glyphPadding = mem.getInt(at + 8); texture.get(at + 12); recs = mem.getLong(at + 32); glyphs = mem.getLong(at + 40); return this; }
        @Override public String toString() { return "Font(" + "baseSize=" + baseSize + ", " + "glyphCount=" + glyphCount + ", " + "glyphPadding=" + glyphPadding + ", " + "texture=" + texture + ", " + "recs=" + recs + ", " + "glyphs=" + glyphs + ")"; }
    }
    public static class Camera3D {
        public Vector3 position = new Vector3();
        public Vector3 target = new Vector3();
        public Vector3 up = new Vector3();
        public float fovy;
        public int projection;
        public Camera3D() {}
        public Camera3D(Vector3 position, Vector3 target, Vector3 up, float fovy, int projection) { this.position = position; this.target = target; this.up = up; this.fovy = fovy; this.projection = projection; }
        public Vector3 position() { return position; }
        public Camera3D position(Vector3 position) { this.position = position; return this; }
        public Vector3 target() { return target; }
        public Camera3D target(Vector3 target) { this.target = target; return this; }
        public Vector3 up() { return up; }
        public Camera3D up(Vector3 up) { this.up = up; return this; }
        public float fovy() { return fovy; }
        public Camera3D fovy(float fovy) { this.fovy = fovy; return this; }
        public int projection() { return projection; }
        public Camera3D projection(int projection) { this.projection = projection; return this; }
        void put(int at) { position.put(at + 0); target.put(at + 12); up.put(at + 24); mem.putFloat(at + 36, fovy); mem.putInt(at + 40, projection); }
        Camera3D get(int at) { position.get(at + 0); target.get(at + 12); up.get(at + 24); fovy = mem.getFloat(at + 36); projection = mem.getInt(at + 40); return this; }
        @Override public String toString() { return "Camera3D(" + "position=" + position + ", " + "target=" + target + ", " + "up=" + up + ", " + "fovy=" + fovy + ", " + "projection=" + projection + ")"; }
    }
    public static class Camera2D {
        public Vector2 offset = new Vector2();
        public Vector2 target = new Vector2();
        public float rotation;
        public float zoom;
        public Camera2D() {}
        public Camera2D(Vector2 offset, Vector2 target, float rotation, float zoom) { this.offset = offset; this.target = target; this.rotation = rotation; this.zoom = zoom; }
        public Vector2 offset() { return offset; }
        public Camera2D offset(Vector2 offset) { this.offset = offset; return this; }
        public Vector2 target() { return target; }
        public Camera2D target(Vector2 target) { this.target = target; return this; }
        public float rotation() { return rotation; }
        public Camera2D rotation(float rotation) { this.rotation = rotation; return this; }
        public float zoom() { return zoom; }
        public Camera2D zoom(float zoom) { this.zoom = zoom; return this; }
        void put(int at) { offset.put(at + 0); target.put(at + 8); mem.putFloat(at + 16, rotation); mem.putFloat(at + 20, zoom); }
        Camera2D get(int at) { offset.get(at + 0); target.get(at + 8); rotation = mem.getFloat(at + 16); zoom = mem.getFloat(at + 20); return this; }
        @Override public String toString() { return "Camera2D(" + "offset=" + offset + ", " + "target=" + target + ", " + "rotation=" + rotation + ", " + "zoom=" + zoom + ")"; }
    }
    public static class Mesh {
        public int vertexCount;
        public int triangleCount;
        public long vertices;
        public long texcoords;
        public long texcoords2;
        public long normals;
        public long tangents;
        public long colors;
        public long indices;
        public long animVertices;
        public long animNormals;
        public long boneIds;
        public long boneWeights;
        public long boneMatrices;
        public int boneCount;
        public int vaoId;
        public long vboId;
        public Mesh() {}
        public Mesh(int vertexCount, int triangleCount, long vertices, long texcoords, long texcoords2, long normals, long tangents, long colors, long indices, long animVertices, long animNormals, long boneIds, long boneWeights, long boneMatrices, int boneCount, int vaoId, long vboId) { this.vertexCount = vertexCount; this.triangleCount = triangleCount; this.vertices = vertices; this.texcoords = texcoords; this.texcoords2 = texcoords2; this.normals = normals; this.tangents = tangents; this.colors = colors; this.indices = indices; this.animVertices = animVertices; this.animNormals = animNormals; this.boneIds = boneIds; this.boneWeights = boneWeights; this.boneMatrices = boneMatrices; this.boneCount = boneCount; this.vaoId = vaoId; this.vboId = vboId; }
        public int vertexCount() { return vertexCount; }
        public Mesh vertexCount(int vertexCount) { this.vertexCount = vertexCount; return this; }
        public int triangleCount() { return triangleCount; }
        public Mesh triangleCount(int triangleCount) { this.triangleCount = triangleCount; return this; }
        public long vertices() { return vertices; }
        public Mesh vertices(long vertices) { this.vertices = vertices; return this; }
        public long texcoords() { return texcoords; }
        public Mesh texcoords(long texcoords) { this.texcoords = texcoords; return this; }
        public long texcoords2() { return texcoords2; }
        public Mesh texcoords2(long texcoords2) { this.texcoords2 = texcoords2; return this; }
        public long normals() { return normals; }
        public Mesh normals(long normals) { this.normals = normals; return this; }
        public long tangents() { return tangents; }
        public Mesh tangents(long tangents) { this.tangents = tangents; return this; }
        public long colors() { return colors; }
        public Mesh colors(long colors) { this.colors = colors; return this; }
        public long indices() { return indices; }
        public Mesh indices(long indices) { this.indices = indices; return this; }
        public long animVertices() { return animVertices; }
        public Mesh animVertices(long animVertices) { this.animVertices = animVertices; return this; }
        public long animNormals() { return animNormals; }
        public Mesh animNormals(long animNormals) { this.animNormals = animNormals; return this; }
        public long boneIds() { return boneIds; }
        public Mesh boneIds(long boneIds) { this.boneIds = boneIds; return this; }
        public long boneWeights() { return boneWeights; }
        public Mesh boneWeights(long boneWeights) { this.boneWeights = boneWeights; return this; }
        public long boneMatrices() { return boneMatrices; }
        public Mesh boneMatrices(long boneMatrices) { this.boneMatrices = boneMatrices; return this; }
        public int boneCount() { return boneCount; }
        public Mesh boneCount(int boneCount) { this.boneCount = boneCount; return this; }
        public int vaoId() { return vaoId; }
        public Mesh vaoId(int vaoId) { this.vaoId = vaoId; return this; }
        public long vboId() { return vboId; }
        public Mesh vboId(long vboId) { this.vboId = vboId; return this; }
        void put(int at) { mem.putInt(at + 0, vertexCount); mem.putInt(at + 4, triangleCount); mem.putLong(at + 8, vertices); mem.putLong(at + 16, texcoords); mem.putLong(at + 24, texcoords2); mem.putLong(at + 32, normals); mem.putLong(at + 40, tangents); mem.putLong(at + 48, colors); mem.putLong(at + 56, indices); mem.putLong(at + 64, animVertices); mem.putLong(at + 72, animNormals); mem.putLong(at + 80, boneIds); mem.putLong(at + 88, boneWeights); mem.putLong(at + 96, boneMatrices); mem.putInt(at + 104, boneCount); mem.putInt(at + 108, vaoId); mem.putLong(at + 112, vboId); }
        Mesh get(int at) { vertexCount = mem.getInt(at + 0); triangleCount = mem.getInt(at + 4); vertices = mem.getLong(at + 8); texcoords = mem.getLong(at + 16); texcoords2 = mem.getLong(at + 24); normals = mem.getLong(at + 32); tangents = mem.getLong(at + 40); colors = mem.getLong(at + 48); indices = mem.getLong(at + 56); animVertices = mem.getLong(at + 64); animNormals = mem.getLong(at + 72); boneIds = mem.getLong(at + 80); boneWeights = mem.getLong(at + 88); boneMatrices = mem.getLong(at + 96); boneCount = mem.getInt(at + 104); vaoId = mem.getInt(at + 108); vboId = mem.getLong(at + 112); return this; }
        @Override public String toString() { return "Mesh(" + "vertexCount=" + vertexCount + ", " + "triangleCount=" + triangleCount + ", " + "vertices=" + vertices + ", " + "texcoords=" + texcoords + ", " + "texcoords2=" + texcoords2 + ", " + "normals=" + normals + ", " + "tangents=" + tangents + ", " + "colors=" + colors + ", " + "indices=" + indices + ", " + "animVertices=" + animVertices + ", " + "animNormals=" + animNormals + ", " + "boneIds=" + boneIds + ", " + "boneWeights=" + boneWeights + ", " + "boneMatrices=" + boneMatrices + ", " + "boneCount=" + boneCount + ", " + "vaoId=" + vaoId + ", " + "vboId=" + vboId + ")"; }
    }
    public static class Shader {
        public int id;
        public long locs;
        public Shader() {}
        public Shader(int id, long locs) { this.id = id; this.locs = locs; }
        public int id() { return id; }
        public Shader id(int id) { this.id = id; return this; }
        public long locs() { return locs; }
        public Shader locs(long locs) { this.locs = locs; return this; }
        void put(int at) { mem.putInt(at + 0, id); mem.putLong(at + 8, locs); }
        Shader get(int at) { id = mem.getInt(at + 0); locs = mem.getLong(at + 8); return this; }
        @Override public String toString() { return "Shader(" + "id=" + id + ", " + "locs=" + locs + ")"; }
    }
    public static class Material {
        public Shader shader = new Shader();
        public long maps;
        public float[] params = new float[4];
        public Material() {}
        public Material(Shader shader, long maps, float[] params) { this.shader = shader; this.maps = maps; this.params = params; }
        public Shader shader() { return shader; }
        public Material shader(Shader shader) { this.shader = shader; return this; }
        public long maps() { return maps; }
        public Material maps(long maps) { this.maps = maps; return this; }
        public float[] params() { return params; }
        public Material params(float[] params) { this.params = params; return this; }
        void put(int at) { shader.put(at + 0); mem.putLong(at + 16, maps); mem.putFloat(at + 24, params[0]); mem.putFloat(at + 28, params[1]); mem.putFloat(at + 32, params[2]); mem.putFloat(at + 36, params[3]); }
        Material get(int at) { shader.get(at + 0); maps = mem.getLong(at + 16); params[0] = mem.getFloat(at + 24); params[1] = mem.getFloat(at + 28); params[2] = mem.getFloat(at + 32); params[3] = mem.getFloat(at + 36); return this; }
        @Override public String toString() { return "Material(" + "shader=" + shader + ", " + "maps=" + maps + ", " + "params=" + java.util.Arrays.toString(params) + ")"; }
    }
    public static class Model {
        public Matrix transform = new Matrix();
        public int meshCount;
        public int materialCount;
        public long meshes;
        public long materials;
        public long meshMaterial;
        public int boneCount;
        public long bones;
        public long bindPose;
        public Model() {}
        public Model(Matrix transform, int meshCount, int materialCount, long meshes, long materials, long meshMaterial, int boneCount, long bones, long bindPose) { this.transform = transform; this.meshCount = meshCount; this.materialCount = materialCount; this.meshes = meshes; this.materials = materials; this.meshMaterial = meshMaterial; this.boneCount = boneCount; this.bones = bones; this.bindPose = bindPose; }
        public Matrix transform() { return transform; }
        public Model transform(Matrix transform) { this.transform = transform; return this; }
        public int meshCount() { return meshCount; }
        public Model meshCount(int meshCount) { this.meshCount = meshCount; return this; }
        public int materialCount() { return materialCount; }
        public Model materialCount(int materialCount) { this.materialCount = materialCount; return this; }
        public long meshes() { return meshes; }
        public Model meshes(long meshes) { this.meshes = meshes; return this; }
        public long materials() { return materials; }
        public Model materials(long materials) { this.materials = materials; return this; }
        public long meshMaterial() { return meshMaterial; }
        public Model meshMaterial(long meshMaterial) { this.meshMaterial = meshMaterial; return this; }
        public int boneCount() { return boneCount; }
        public Model boneCount(int boneCount) { this.boneCount = boneCount; return this; }
        public long bones() { return bones; }
        public Model bones(long bones) { this.bones = bones; return this; }
        public long bindPose() { return bindPose; }
        public Model bindPose(long bindPose) { this.bindPose = bindPose; return this; }
        void put(int at) { transform.put(at + 0); mem.putInt(at + 64, meshCount); mem.putInt(at + 68, materialCount); mem.putLong(at + 72, meshes); mem.putLong(at + 80, materials); mem.putLong(at + 88, meshMaterial); mem.putInt(at + 96, boneCount); mem.putLong(at + 104, bones); mem.putLong(at + 112, bindPose); }
        Model get(int at) { transform.get(at + 0); meshCount = mem.getInt(at + 64); materialCount = mem.getInt(at + 68); meshes = mem.getLong(at + 72); materials = mem.getLong(at + 80); meshMaterial = mem.getLong(at + 88); boneCount = mem.getInt(at + 96); bones = mem.getLong(at + 104); bindPose = mem.getLong(at + 112); return this; }
        @Override public String toString() { return "Model(" + "transform=" + transform + ", " + "meshCount=" + meshCount + ", " + "materialCount=" + materialCount + ", " + "meshes=" + meshes + ", " + "materials=" + materials + ", " + "meshMaterial=" + meshMaterial + ", " + "boneCount=" + boneCount + ", " + "bones=" + bones + ", " + "bindPose=" + bindPose + ")"; }
    }
    public static class Ray {
        public Vector3 position = new Vector3();
        public Vector3 direction = new Vector3();
        public Ray() {}
        public Ray(Vector3 position, Vector3 direction) { this.position = position; this.direction = direction; }
        public Vector3 position() { return position; }
        public Ray position(Vector3 position) { this.position = position; return this; }
        public Vector3 direction() { return direction; }
        public Ray direction(Vector3 direction) { this.direction = direction; return this; }
        void put(int at) { position.put(at + 0); direction.put(at + 12); }
        Ray get(int at) { position.get(at + 0); direction.get(at + 12); return this; }
        @Override public String toString() { return "Ray(" + "position=" + position + ", " + "direction=" + direction + ")"; }
    }
    public static class RayCollision {
        public boolean hit;
        public float distance;
        public Vector3 point = new Vector3();
        public Vector3 normal = new Vector3();
        public RayCollision() {}
        public RayCollision(boolean hit, float distance, Vector3 point, Vector3 normal) { this.hit = hit; this.distance = distance; this.point = point; this.normal = normal; }
        public boolean hit() { return hit; }
        public RayCollision hit(boolean hit) { this.hit = hit; return this; }
        public float distance() { return distance; }
        public RayCollision distance(float distance) { this.distance = distance; return this; }
        public Vector3 point() { return point; }
        public RayCollision point(Vector3 point) { this.point = point; return this; }
        public Vector3 normal() { return normal; }
        public RayCollision normal(Vector3 normal) { this.normal = normal; return this; }
        void put(int at) { mem.put(at + 0, (byte) (hit ? 1 : 0)); mem.putFloat(at + 4, distance); point.put(at + 8); normal.put(at + 20); }
        RayCollision get(int at) { hit = mem.get(at + 0) != 0; distance = mem.getFloat(at + 4); point.get(at + 8); normal.get(at + 20); return this; }
        @Override public String toString() { return "RayCollision(" + "hit=" + hit + ", " + "distance=" + distance + ", " + "point=" + point + ", " + "normal=" + normal + ")"; }
    }
    public static class BoundingBox {
        public Vector3 min = new Vector3();
        public Vector3 max = new Vector3();
        public BoundingBox() {}
        public BoundingBox(Vector3 min, Vector3 max) { this.min = min; this.max = max; }
        public Vector3 min() { return min; }
        public BoundingBox min(Vector3 min) { this.min = min; return this; }
        public Vector3 max() { return max; }
        public BoundingBox max(Vector3 max) { this.max = max; return this; }
        void put(int at) { min.put(at + 0); max.put(at + 12); }
        BoundingBox get(int at) { min.get(at + 0); max.get(at + 12); return this; }
        @Override public String toString() { return "BoundingBox(" + "min=" + min + ", " + "max=" + max + ")"; }
    }
    public static class Wave {
        public int frameCount;
        public int sampleRate;
        public int sampleSize;
        public int channels;
        public long data;
        public Wave() {}
        public Wave(int frameCount, int sampleRate, int sampleSize, int channels, long data) { this.frameCount = frameCount; this.sampleRate = sampleRate; this.sampleSize = sampleSize; this.channels = channels; this.data = data; }
        public int frameCount() { return frameCount; }
        public Wave frameCount(int frameCount) { this.frameCount = frameCount; return this; }
        public int sampleRate() { return sampleRate; }
        public Wave sampleRate(int sampleRate) { this.sampleRate = sampleRate; return this; }
        public int sampleSize() { return sampleSize; }
        public Wave sampleSize(int sampleSize) { this.sampleSize = sampleSize; return this; }
        public int channels() { return channels; }
        public Wave channels(int channels) { this.channels = channels; return this; }
        public long data() { return data; }
        public Wave data(long data) { this.data = data; return this; }
        void put(int at) { mem.putInt(at + 0, frameCount); mem.putInt(at + 4, sampleRate); mem.putInt(at + 8, sampleSize); mem.putInt(at + 12, channels); mem.putLong(at + 16, data); }
        Wave get(int at) { frameCount = mem.getInt(at + 0); sampleRate = mem.getInt(at + 4); sampleSize = mem.getInt(at + 8); channels = mem.getInt(at + 12); data = mem.getLong(at + 16); return this; }
        @Override public String toString() { return "Wave(" + "frameCount=" + frameCount + ", " + "sampleRate=" + sampleRate + ", " + "sampleSize=" + sampleSize + ", " + "channels=" + channels + ", " + "data=" + data + ")"; }
    }
    public static class AudioStream {
        public long buffer;
        public long processor;
        public int sampleRate;
        public int sampleSize;
        public int channels;
        public AudioStream() {}
        public AudioStream(long buffer, long processor, int sampleRate, int sampleSize, int channels) { this.buffer = buffer; this.processor = processor; this.sampleRate = sampleRate; this.sampleSize = sampleSize; this.channels = channels; }
        public long buffer() { return buffer; }
        public AudioStream buffer(long buffer) { this.buffer = buffer; return this; }
        public long processor() { return processor; }
        public AudioStream processor(long processor) { this.processor = processor; return this; }
        public int sampleRate() { return sampleRate; }
        public AudioStream sampleRate(int sampleRate) { this.sampleRate = sampleRate; return this; }
        public int sampleSize() { return sampleSize; }
        public AudioStream sampleSize(int sampleSize) { this.sampleSize = sampleSize; return this; }
        public int channels() { return channels; }
        public AudioStream channels(int channels) { this.channels = channels; return this; }
        void put(int at) { mem.putLong(at + 0, buffer); mem.putLong(at + 8, processor); mem.putInt(at + 16, sampleRate); mem.putInt(at + 20, sampleSize); mem.putInt(at + 24, channels); }
        AudioStream get(int at) { buffer = mem.getLong(at + 0); processor = mem.getLong(at + 8); sampleRate = mem.getInt(at + 16); sampleSize = mem.getInt(at + 20); channels = mem.getInt(at + 24); return this; }
        @Override public String toString() { return "AudioStream(" + "buffer=" + buffer + ", " + "processor=" + processor + ", " + "sampleRate=" + sampleRate + ", " + "sampleSize=" + sampleSize + ", " + "channels=" + channels + ")"; }
    }
    public static class Sound {
        public AudioStream stream = new AudioStream();
        public int frameCount;
        public Sound() {}
        public Sound(AudioStream stream, int frameCount) { this.stream = stream; this.frameCount = frameCount; }
        public AudioStream stream() { return stream; }
        public Sound stream(AudioStream stream) { this.stream = stream; return this; }
        public int frameCount() { return frameCount; }
        public Sound frameCount(int frameCount) { this.frameCount = frameCount; return this; }
        void put(int at) { stream.put(at + 0); mem.putInt(at + 32, frameCount); }
        Sound get(int at) { stream.get(at + 0); frameCount = mem.getInt(at + 32); return this; }
        @Override public String toString() { return "Sound(" + "stream=" + stream + ", " + "frameCount=" + frameCount + ")"; }
    }
    public static class Music {
        public AudioStream stream = new AudioStream();
        public int frameCount;
        public boolean looping;
        public int ctxType;
        public long ctxData;
        public Music() {}
        public Music(AudioStream stream, int frameCount, boolean looping, int ctxType, long ctxData) { this.stream = stream; this.frameCount = frameCount; this.looping = looping; this.ctxType = ctxType; this.ctxData = ctxData; }
        public AudioStream stream() { return stream; }
        public Music stream(AudioStream stream) { this.stream = stream; return this; }
        public int frameCount() { return frameCount; }
        public Music frameCount(int frameCount) { this.frameCount = frameCount; return this; }
        public boolean looping() { return looping; }
        public Music looping(boolean looping) { this.looping = looping; return this; }
        public int ctxType() { return ctxType; }
        public Music ctxType(int ctxType) { this.ctxType = ctxType; return this; }
        public long ctxData() { return ctxData; }
        public Music ctxData(long ctxData) { this.ctxData = ctxData; return this; }
        void put(int at) { stream.put(at + 0); mem.putInt(at + 32, frameCount); mem.put(at + 36, (byte) (looping ? 1 : 0)); mem.putInt(at + 40, ctxType); mem.putLong(at + 48, ctxData); }
        Music get(int at) { stream.get(at + 0); frameCount = mem.getInt(at + 32); looping = mem.get(at + 36) != 0; ctxType = mem.getInt(at + 40); ctxData = mem.getLong(at + 48); return this; }
        @Override public String toString() { return "Music(" + "stream=" + stream + ", " + "frameCount=" + frameCount + ", " + "looping=" + looping + ", " + "ctxType=" + ctxType + ", " + "ctxData=" + ctxData + ")"; }
    }
    public static class Quaternion extends Vector4 {
        public Quaternion() {}
        public Quaternion(float x, float y, float z, float w) { super(x, y, z, w); }
    }
    public static class Texture2D extends Texture {
        public Texture2D() {}
        public Texture2D(int id, int width, int height, int mipmaps, int format) { super(id, width, height, mipmaps, format); }
    }
    public static class TextureCubemap extends Texture {
        public TextureCubemap() {}
        public TextureCubemap(int id, int width, int height, int mipmaps, int format) { super(id, width, height, mipmaps, format); }
    }
    public static class RenderTexture2D extends RenderTexture {
        public RenderTexture2D() {}
        public RenderTexture2D(int id, Texture texture, Texture depth) { super(id, texture, depth); }
    }
    public static class Camera extends Camera3D {
        public Camera() {}
        public Camera(Vector3 position, Vector3 target, Vector3 up, float fovy, int projection) { super(position, target, up, fovy, projection); }
    }

    public static final int FLAG_VSYNC_HINT = 64;
    public static final int FLAG_FULLSCREEN_MODE = 2;
    public static final int FLAG_WINDOW_RESIZABLE = 4;
    public static final int FLAG_WINDOW_UNDECORATED = 8;
    public static final int FLAG_WINDOW_HIDDEN = 128;
    public static final int FLAG_WINDOW_MINIMIZED = 512;
    public static final int FLAG_WINDOW_MAXIMIZED = 1024;
    public static final int FLAG_WINDOW_UNFOCUSED = 2048;
    public static final int FLAG_WINDOW_TOPMOST = 4096;
    public static final int FLAG_WINDOW_ALWAYS_RUN = 256;
    public static final int FLAG_WINDOW_TRANSPARENT = 16;
    public static final int FLAG_WINDOW_HIGHDPI = 8192;
    public static final int FLAG_WINDOW_MOUSE_PASSTHROUGH = 16384;
    public static final int FLAG_BORDERLESS_WINDOWED_MODE = 32768;
    public static final int FLAG_MSAA_4X_HINT = 32;
    public static final int FLAG_INTERLACED_HINT = 65536;
    public static final int LOG_ALL = 0;
    public static final int LOG_TRACE = 1;
    public static final int LOG_DEBUG = 2;
    public static final int LOG_INFO = 3;
    public static final int LOG_WARNING = 4;
    public static final int LOG_ERROR = 5;
    public static final int LOG_FATAL = 6;
    public static final int LOG_NONE = 7;
    public static final int KEY_NULL = 0;
    public static final int KEY_APOSTROPHE = 39;
    public static final int KEY_COMMA = 44;
    public static final int KEY_MINUS = 45;
    public static final int KEY_PERIOD = 46;
    public static final int KEY_SLASH = 47;
    public static final int KEY_ZERO = 48;
    public static final int KEY_ONE = 49;
    public static final int KEY_TWO = 50;
    public static final int KEY_THREE = 51;
    public static final int KEY_FOUR = 52;
    public static final int KEY_FIVE = 53;
    public static final int KEY_SIX = 54;
    public static final int KEY_SEVEN = 55;
    public static final int KEY_EIGHT = 56;
    public static final int KEY_NINE = 57;
    public static final int KEY_SEMICOLON = 59;
    public static final int KEY_EQUAL = 61;
    public static final int KEY_A = 65;
    public static final int KEY_B = 66;
    public static final int KEY_C = 67;
    public static final int KEY_D = 68;
    public static final int KEY_E = 69;
    public static final int KEY_F = 70;
    public static final int KEY_G = 71;
    public static final int KEY_H = 72;
    public static final int KEY_I = 73;
    public static final int KEY_J = 74;
    public static final int KEY_K = 75;
    public static final int KEY_L = 76;
    public static final int KEY_M = 77;
    public static final int KEY_N = 78;
    public static final int KEY_O = 79;
    public static final int KEY_P = 80;
    public static final int KEY_Q = 81;
    public static final int KEY_R = 82;
    public static final int KEY_S = 83;
    public static final int KEY_T = 84;
    public static final int KEY_U = 85;
    public static final int KEY_V = 86;
    public static final int KEY_W = 87;
    public static final int KEY_X = 88;
    public static final int KEY_Y = 89;
    public static final int KEY_Z = 90;
    public static final int KEY_LEFT_BRACKET = 91;
    public static final int KEY_BACKSLASH = 92;
    public static final int KEY_RIGHT_BRACKET = 93;
    public static final int KEY_GRAVE = 96;
    public static final int KEY_SPACE = 32;
    public static final int KEY_ESCAPE = 256;
    public static final int KEY_ENTER = 257;
    public static final int KEY_TAB = 258;
    public static final int KEY_BACKSPACE = 259;
    public static final int KEY_INSERT = 260;
    public static final int KEY_DELETE = 261;
    public static final int KEY_RIGHT = 262;
    public static final int KEY_LEFT = 263;
    public static final int KEY_DOWN = 264;
    public static final int KEY_UP = 265;
    public static final int KEY_PAGE_UP = 266;
    public static final int KEY_PAGE_DOWN = 267;
    public static final int KEY_HOME = 268;
    public static final int KEY_END = 269;
    public static final int KEY_CAPS_LOCK = 280;
    public static final int KEY_SCROLL_LOCK = 281;
    public static final int KEY_NUM_LOCK = 282;
    public static final int KEY_PRINT_SCREEN = 283;
    public static final int KEY_PAUSE = 284;
    public static final int KEY_F1 = 290;
    public static final int KEY_F2 = 291;
    public static final int KEY_F3 = 292;
    public static final int KEY_F4 = 293;
    public static final int KEY_F5 = 294;
    public static final int KEY_F6 = 295;
    public static final int KEY_F7 = 296;
    public static final int KEY_F8 = 297;
    public static final int KEY_F9 = 298;
    public static final int KEY_F10 = 299;
    public static final int KEY_F11 = 300;
    public static final int KEY_F12 = 301;
    public static final int KEY_LEFT_SHIFT = 340;
    public static final int KEY_LEFT_CONTROL = 341;
    public static final int KEY_LEFT_ALT = 342;
    public static final int KEY_LEFT_SUPER = 343;
    public static final int KEY_RIGHT_SHIFT = 344;
    public static final int KEY_RIGHT_CONTROL = 345;
    public static final int KEY_RIGHT_ALT = 346;
    public static final int KEY_RIGHT_SUPER = 347;
    public static final int KEY_KB_MENU = 348;
    public static final int KEY_KP_0 = 320;
    public static final int KEY_KP_1 = 321;
    public static final int KEY_KP_2 = 322;
    public static final int KEY_KP_3 = 323;
    public static final int KEY_KP_4 = 324;
    public static final int KEY_KP_5 = 325;
    public static final int KEY_KP_6 = 326;
    public static final int KEY_KP_7 = 327;
    public static final int KEY_KP_8 = 328;
    public static final int KEY_KP_9 = 329;
    public static final int KEY_KP_DECIMAL = 330;
    public static final int KEY_KP_DIVIDE = 331;
    public static final int KEY_KP_MULTIPLY = 332;
    public static final int KEY_KP_SUBTRACT = 333;
    public static final int KEY_KP_ADD = 334;
    public static final int KEY_KP_ENTER = 335;
    public static final int KEY_KP_EQUAL = 336;
    public static final int KEY_BACK = 4;
    public static final int KEY_MENU = 5;
    public static final int KEY_VOLUME_UP = 24;
    public static final int KEY_VOLUME_DOWN = 25;
    public static final int MOUSE_BUTTON_LEFT = 0;
    public static final int MOUSE_BUTTON_RIGHT = 1;
    public static final int MOUSE_BUTTON_MIDDLE = 2;
    public static final int MOUSE_BUTTON_SIDE = 3;
    public static final int MOUSE_BUTTON_EXTRA = 4;
    public static final int MOUSE_BUTTON_FORWARD = 5;
    public static final int MOUSE_BUTTON_BACK = 6;
    public static final int MOUSE_CURSOR_DEFAULT = 0;
    public static final int MOUSE_CURSOR_ARROW = 1;
    public static final int MOUSE_CURSOR_IBEAM = 2;
    public static final int MOUSE_CURSOR_CROSSHAIR = 3;
    public static final int MOUSE_CURSOR_POINTING_HAND = 4;
    public static final int MOUSE_CURSOR_RESIZE_EW = 5;
    public static final int MOUSE_CURSOR_RESIZE_NS = 6;
    public static final int MOUSE_CURSOR_RESIZE_NWSE = 7;
    public static final int MOUSE_CURSOR_RESIZE_NESW = 8;
    public static final int MOUSE_CURSOR_RESIZE_ALL = 9;
    public static final int MOUSE_CURSOR_NOT_ALLOWED = 10;
    public static final int GAMEPAD_BUTTON_UNKNOWN = 0;
    public static final int GAMEPAD_BUTTON_LEFT_FACE_UP = 1;
    public static final int GAMEPAD_BUTTON_LEFT_FACE_RIGHT = 2;
    public static final int GAMEPAD_BUTTON_LEFT_FACE_DOWN = 3;
    public static final int GAMEPAD_BUTTON_LEFT_FACE_LEFT = 4;
    public static final int GAMEPAD_BUTTON_RIGHT_FACE_UP = 5;
    public static final int GAMEPAD_BUTTON_RIGHT_FACE_RIGHT = 6;
    public static final int GAMEPAD_BUTTON_RIGHT_FACE_DOWN = 7;
    public static final int GAMEPAD_BUTTON_RIGHT_FACE_LEFT = 8;
    public static final int GAMEPAD_BUTTON_LEFT_TRIGGER_1 = 9;
    public static final int GAMEPAD_BUTTON_LEFT_TRIGGER_2 = 10;
    public static final int GAMEPAD_BUTTON_RIGHT_TRIGGER_1 = 11;
    public static final int GAMEPAD_BUTTON_RIGHT_TRIGGER_2 = 12;
    public static final int GAMEPAD_BUTTON_MIDDLE_LEFT = 13;
    public static final int GAMEPAD_BUTTON_MIDDLE = 14;
    public static final int GAMEPAD_BUTTON_MIDDLE_RIGHT = 15;
    public static final int GAMEPAD_BUTTON_LEFT_THUMB = 16;
    public static final int GAMEPAD_BUTTON_RIGHT_THUMB = 17;
    public static final int GAMEPAD_AXIS_LEFT_X = 0;
    public static final int GAMEPAD_AXIS_LEFT_Y = 1;
    public static final int GAMEPAD_AXIS_RIGHT_X = 2;
    public static final int GAMEPAD_AXIS_RIGHT_Y = 3;
    public static final int GAMEPAD_AXIS_LEFT_TRIGGER = 4;
    public static final int GAMEPAD_AXIS_RIGHT_TRIGGER = 5;
    public static final int MATERIAL_MAP_ALBEDO = 0;
    public static final int MATERIAL_MAP_METALNESS = 1;
    public static final int MATERIAL_MAP_NORMAL = 2;
    public static final int MATERIAL_MAP_ROUGHNESS = 3;
    public static final int MATERIAL_MAP_OCCLUSION = 4;
    public static final int MATERIAL_MAP_EMISSION = 5;
    public static final int MATERIAL_MAP_HEIGHT = 6;
    public static final int MATERIAL_MAP_CUBEMAP = 7;
    public static final int MATERIAL_MAP_IRRADIANCE = 8;
    public static final int MATERIAL_MAP_PREFILTER = 9;
    public static final int MATERIAL_MAP_BRDF = 10;
    public static final int SHADER_LOC_VERTEX_POSITION = 0;
    public static final int SHADER_LOC_VERTEX_TEXCOORD01 = 1;
    public static final int SHADER_LOC_VERTEX_TEXCOORD02 = 2;
    public static final int SHADER_LOC_VERTEX_NORMAL = 3;
    public static final int SHADER_LOC_VERTEX_TANGENT = 4;
    public static final int SHADER_LOC_VERTEX_COLOR = 5;
    public static final int SHADER_LOC_MATRIX_MVP = 6;
    public static final int SHADER_LOC_MATRIX_VIEW = 7;
    public static final int SHADER_LOC_MATRIX_PROJECTION = 8;
    public static final int SHADER_LOC_MATRIX_MODEL = 9;
    public static final int SHADER_LOC_MATRIX_NORMAL = 10;
    public static final int SHADER_LOC_VECTOR_VIEW = 11;
    public static final int SHADER_LOC_COLOR_DIFFUSE = 12;
    public static final int SHADER_LOC_COLOR_SPECULAR = 13;
    public static final int SHADER_LOC_COLOR_AMBIENT = 14;
    public static final int SHADER_LOC_MAP_ALBEDO = 15;
    public static final int SHADER_LOC_MAP_METALNESS = 16;
    public static final int SHADER_LOC_MAP_NORMAL = 17;
    public static final int SHADER_LOC_MAP_ROUGHNESS = 18;
    public static final int SHADER_LOC_MAP_OCCLUSION = 19;
    public static final int SHADER_LOC_MAP_EMISSION = 20;
    public static final int SHADER_LOC_MAP_HEIGHT = 21;
    public static final int SHADER_LOC_MAP_CUBEMAP = 22;
    public static final int SHADER_LOC_MAP_IRRADIANCE = 23;
    public static final int SHADER_LOC_MAP_PREFILTER = 24;
    public static final int SHADER_LOC_MAP_BRDF = 25;
    public static final int SHADER_LOC_VERTEX_BONEIDS = 26;
    public static final int SHADER_LOC_VERTEX_BONEWEIGHTS = 27;
    public static final int SHADER_LOC_BONE_MATRICES = 28;
    public static final int SHADER_UNIFORM_FLOAT = 0;
    public static final int SHADER_UNIFORM_VEC2 = 1;
    public static final int SHADER_UNIFORM_VEC3 = 2;
    public static final int SHADER_UNIFORM_VEC4 = 3;
    public static final int SHADER_UNIFORM_INT = 4;
    public static final int SHADER_UNIFORM_IVEC2 = 5;
    public static final int SHADER_UNIFORM_IVEC3 = 6;
    public static final int SHADER_UNIFORM_IVEC4 = 7;
    public static final int SHADER_UNIFORM_SAMPLER2D = 8;
    public static final int SHADER_ATTRIB_FLOAT = 0;
    public static final int SHADER_ATTRIB_VEC2 = 1;
    public static final int SHADER_ATTRIB_VEC3 = 2;
    public static final int SHADER_ATTRIB_VEC4 = 3;
    public static final int PIXELFORMAT_UNCOMPRESSED_GRAYSCALE = 1;
    public static final int PIXELFORMAT_UNCOMPRESSED_GRAY_ALPHA = 2;
    public static final int PIXELFORMAT_UNCOMPRESSED_R5G6B5 = 3;
    public static final int PIXELFORMAT_UNCOMPRESSED_R8G8B8 = 4;
    public static final int PIXELFORMAT_UNCOMPRESSED_R5G5B5A1 = 5;
    public static final int PIXELFORMAT_UNCOMPRESSED_R4G4B4A4 = 6;
    public static final int PIXELFORMAT_UNCOMPRESSED_R8G8B8A8 = 7;
    public static final int PIXELFORMAT_UNCOMPRESSED_R32 = 8;
    public static final int PIXELFORMAT_UNCOMPRESSED_R32G32B32 = 9;
    public static final int PIXELFORMAT_UNCOMPRESSED_R32G32B32A32 = 10;
    public static final int PIXELFORMAT_UNCOMPRESSED_R16 = 11;
    public static final int PIXELFORMAT_UNCOMPRESSED_R16G16B16 = 12;
    public static final int PIXELFORMAT_UNCOMPRESSED_R16G16B16A16 = 13;
    public static final int PIXELFORMAT_COMPRESSED_DXT1_RGB = 14;
    public static final int PIXELFORMAT_COMPRESSED_DXT1_RGBA = 15;
    public static final int PIXELFORMAT_COMPRESSED_DXT3_RGBA = 16;
    public static final int PIXELFORMAT_COMPRESSED_DXT5_RGBA = 17;
    public static final int PIXELFORMAT_COMPRESSED_ETC1_RGB = 18;
    public static final int PIXELFORMAT_COMPRESSED_ETC2_RGB = 19;
    public static final int PIXELFORMAT_COMPRESSED_ETC2_EAC_RGBA = 20;
    public static final int PIXELFORMAT_COMPRESSED_PVRT_RGB = 21;
    public static final int PIXELFORMAT_COMPRESSED_PVRT_RGBA = 22;
    public static final int PIXELFORMAT_COMPRESSED_ASTC_4x4_RGBA = 23;
    public static final int PIXELFORMAT_COMPRESSED_ASTC_8x8_RGBA = 24;
    public static final int TEXTURE_FILTER_POINT = 0;
    public static final int TEXTURE_FILTER_BILINEAR = 1;
    public static final int TEXTURE_FILTER_TRILINEAR = 2;
    public static final int TEXTURE_FILTER_ANISOTROPIC_4X = 3;
    public static final int TEXTURE_FILTER_ANISOTROPIC_8X = 4;
    public static final int TEXTURE_FILTER_ANISOTROPIC_16X = 5;
    public static final int TEXTURE_WRAP_REPEAT = 0;
    public static final int TEXTURE_WRAP_CLAMP = 1;
    public static final int TEXTURE_WRAP_MIRROR_REPEAT = 2;
    public static final int TEXTURE_WRAP_MIRROR_CLAMP = 3;
    public static final int CUBEMAP_LAYOUT_AUTO_DETECT = 0;
    public static final int CUBEMAP_LAYOUT_LINE_VERTICAL = 1;
    public static final int CUBEMAP_LAYOUT_LINE_HORIZONTAL = 2;
    public static final int CUBEMAP_LAYOUT_CROSS_THREE_BY_FOUR = 3;
    public static final int CUBEMAP_LAYOUT_CROSS_FOUR_BY_THREE = 4;
    public static final int FONT_DEFAULT = 0;
    public static final int FONT_BITMAP = 1;
    public static final int FONT_SDF = 2;
    public static final int BLEND_ALPHA = 0;
    public static final int BLEND_ADDITIVE = 1;
    public static final int BLEND_MULTIPLIED = 2;
    public static final int BLEND_ADD_COLORS = 3;
    public static final int BLEND_SUBTRACT_COLORS = 4;
    public static final int BLEND_ALPHA_PREMULTIPLY = 5;
    public static final int BLEND_CUSTOM = 6;
    public static final int BLEND_CUSTOM_SEPARATE = 7;
    public static final int GESTURE_NONE = 0;
    public static final int GESTURE_TAP = 1;
    public static final int GESTURE_DOUBLETAP = 2;
    public static final int GESTURE_HOLD = 4;
    public static final int GESTURE_DRAG = 8;
    public static final int GESTURE_SWIPE_RIGHT = 16;
    public static final int GESTURE_SWIPE_LEFT = 32;
    public static final int GESTURE_SWIPE_UP = 64;
    public static final int GESTURE_SWIPE_DOWN = 128;
    public static final int GESTURE_PINCH_IN = 256;
    public static final int GESTURE_PINCH_OUT = 512;
    public static final int CAMERA_CUSTOM = 0;
    public static final int CAMERA_FREE = 1;
    public static final int CAMERA_ORBITAL = 2;
    public static final int CAMERA_FIRST_PERSON = 3;
    public static final int CAMERA_THIRD_PERSON = 4;
    public static final int CAMERA_PERSPECTIVE = 0;
    public static final int CAMERA_ORTHOGRAPHIC = 1;
    public static final int NPATCH_NINE_PATCH = 0;
    public static final int NPATCH_THREE_PATCH_VERTICAL = 1;
    public static final int NPATCH_THREE_PATCH_HORIZONTAL = 2;
    public static final int MOUSE_LEFT_BUTTON = 0;
    public static final int MOUSE_RIGHT_BUTTON = 1;
    public static final int MOUSE_MIDDLE_BUTTON = 2;
    public static final int MATERIAL_MAP_DIFFUSE = 0;
    public static final int MATERIAL_MAP_SPECULAR = 1;
    public static final float PI = 3.14159265f, DEG2RAD = PI / 180, RAD2DEG = 180 / PI;

    /** Initialize window and OpenGL context */
    public static void InitWindow(int width, int height, String title) { mem.putInt(0, width); mem.putInt(8, height); int at = 32; mem.putInt(16, at); at = text(at, title); Native.call(0, 0); }
    /** Close window and unload OpenGL context */
    public static void CloseWindow() { Native.call(1, 0); }
    /** Check if application should close (KEY_ESCAPE pressed or windows close icon clicked) */
    public static boolean WindowShouldClose() { Native.call(2, 0); return mem.get(0) != 0; }
    /** Check if window has been initialized successfully */
    public static boolean IsWindowReady() { Native.call(3, 0); return mem.get(0) != 0; }
    /** Check if window is currently fullscreen */
    public static boolean IsWindowFullscreen() { Native.call(4, 0); return mem.get(0) != 0; }
    /** Check if window is currently hidden */
    public static boolean IsWindowHidden() { Native.call(5, 0); return mem.get(0) != 0; }
    /** Check if window is currently minimized */
    public static boolean IsWindowMinimized() { Native.call(6, 0); return mem.get(0) != 0; }
    /** Check if window is currently maximized */
    public static boolean IsWindowMaximized() { Native.call(7, 0); return mem.get(0) != 0; }
    /** Check if window is currently focused */
    public static boolean IsWindowFocused() { Native.call(8, 0); return mem.get(0) != 0; }
    /** Check if window has been resized last frame */
    public static boolean IsWindowResized() { Native.call(9, 0); return mem.get(0) != 0; }
    /** Check if one specific window flag is enabled */
    public static boolean IsWindowState(int flag) { mem.putInt(0, flag); Native.call(10, 0); return mem.get(0) != 0; }
    /** Set window configuration state using flags */
    public static void SetWindowState(int flags) { mem.putInt(0, flags); Native.call(11, 0); }
    /** Clear window configuration state flags */
    public static void ClearWindowState(int flags) { mem.putInt(0, flags); Native.call(12, 0); }
    /** Toggle window state: fullscreen/windowed, resizes monitor to match window resolution */
    public static void ToggleFullscreen() { Native.call(13, 0); }
    /** Toggle window state: borderless windowed, resizes window to match monitor resolution */
    public static void ToggleBorderlessWindowed() { Native.call(14, 0); }
    /** Set window state: maximized, if resizable */
    public static void MaximizeWindow() { Native.call(15, 0); }
    /** Set window state: minimized, if resizable */
    public static void MinimizeWindow() { Native.call(16, 0); }
    /** Set window state: not minimized/maximized */
    public static void RestoreWindow() { Native.call(17, 0); }
    /** Set icon for window (single image, RGBA 32bit) */
    public static void SetWindowIcon(Image image) { image.put(0); Native.call(18, 0); }
    /** Set title for window */
    public static void SetWindowTitle(String title) { int at = 16; mem.putInt(0, at); at = text(at, title); Native.call(19, 0); }
    /** Set window position on screen */
    public static void SetWindowPosition(int x, int y) { mem.putInt(0, x); mem.putInt(8, y); Native.call(20, 0); }
    /** Set monitor for the current window */
    public static void SetWindowMonitor(int monitor) { mem.putInt(0, monitor); Native.call(21, 0); }
    /** Set window minimum dimensions (for FLAG_WINDOW_RESIZABLE) */
    public static void SetWindowMinSize(int width, int height) { mem.putInt(0, width); mem.putInt(8, height); Native.call(22, 0); }
    /** Set window maximum dimensions (for FLAG_WINDOW_RESIZABLE) */
    public static void SetWindowMaxSize(int width, int height) { mem.putInt(0, width); mem.putInt(8, height); Native.call(23, 0); }
    /** Set window dimensions */
    public static void SetWindowSize(int width, int height) { mem.putInt(0, width); mem.putInt(8, height); Native.call(24, 0); }
    /** Set window opacity [0.0f..1.0f] */
    public static void SetWindowOpacity(float opacity) { mem.putFloat(0, opacity); Native.call(25, 0); }
    /** Set window focused */
    public static void SetWindowFocused() { Native.call(26, 0); }
    /** Get current screen width */
    public static int GetScreenWidth() { Native.call(27, 0); return mem.getInt(0); }
    /** Get current screen height */
    public static int GetScreenHeight() { Native.call(28, 0); return mem.getInt(0); }
    /** Get current render width (it considers HiDPI) */
    public static int GetRenderWidth() { Native.call(29, 0); return mem.getInt(0); }
    /** Get current render height (it considers HiDPI) */
    public static int GetRenderHeight() { Native.call(30, 0); return mem.getInt(0); }
    /** Get number of connected monitors */
    public static int GetMonitorCount() { Native.call(31, 0); return mem.getInt(0); }
    /** Get current monitor where window is placed */
    public static int GetCurrentMonitor() { Native.call(32, 0); return mem.getInt(0); }
    /** Get specified monitor position */
    public static Vector2 GetMonitorPosition(int monitor) { mem.putInt(0, monitor); Native.call(33, 0); return new Vector2().get(0); }
    /** Get specified monitor width (current video mode used by monitor) */
    public static int GetMonitorWidth(int monitor) { mem.putInt(0, monitor); Native.call(34, 0); return mem.getInt(0); }
    /** Get specified monitor height (current video mode used by monitor) */
    public static int GetMonitorHeight(int monitor) { mem.putInt(0, monitor); Native.call(35, 0); return mem.getInt(0); }
    /** Get specified monitor physical width in millimetres */
    public static int GetMonitorPhysicalWidth(int monitor) { mem.putInt(0, monitor); Native.call(36, 0); return mem.getInt(0); }
    /** Get specified monitor physical height in millimetres */
    public static int GetMonitorPhysicalHeight(int monitor) { mem.putInt(0, monitor); Native.call(37, 0); return mem.getInt(0); }
    /** Get specified monitor refresh rate */
    public static int GetMonitorRefreshRate(int monitor) { mem.putInt(0, monitor); Native.call(38, 0); return mem.getInt(0); }
    /** Get window position XY on monitor */
    public static Vector2 GetWindowPosition() { Native.call(39, 0); return new Vector2().get(0); }
    /** Get window scale DPI factor */
    public static Vector2 GetWindowScaleDPI() { Native.call(40, 0); return new Vector2().get(0); }
    /** Get the human-readable, UTF-8 encoded name of the specified monitor */
    public static String GetMonitorName(int monitor) { mem.putInt(0, monitor); Native.call(41, 0); return text(); }
    /** Set clipboard text content */
    public static void SetClipboardText(String text) { int at = 16; mem.putInt(0, at); at = text(at, text); Native.call(42, 0); }
    /** Get clipboard text content */
    public static String GetClipboardText() { Native.call(43, 0); return text(); }
    /** Get clipboard image content */
    public static Image GetClipboardImage() { Native.call(44, 0); return new Image().get(0); }
    /** Enable waiting for events on EndDrawing(), no automatic event polling */
    public static void EnableEventWaiting() { Native.call(45, 0); }
    /** Disable waiting for events on EndDrawing(), automatic events polling */
    public static void DisableEventWaiting() { Native.call(46, 0); }
    /** Shows cursor */
    public static void ShowCursor() { Native.call(47, 0); }
    /** Hides cursor */
    public static void HideCursor() { Native.call(48, 0); }
    /** Check if cursor is not visible */
    public static boolean IsCursorHidden() { Native.call(49, 0); return mem.get(0) != 0; }
    /** Enables cursor (unlock cursor) */
    public static void EnableCursor() { Native.call(50, 0); }
    /** Disables cursor (lock cursor) */
    public static void DisableCursor() { Native.call(51, 0); }
    /** Check if cursor is on the screen */
    public static boolean IsCursorOnScreen() { Native.call(52, 0); return mem.get(0) != 0; }
    /** Set background color (framebuffer clear color) */
    public static void ClearBackground(Color color) { color.put(0); Native.call(53, 0); }
    /** Setup canvas (framebuffer) to start drawing */
    public static void BeginDrawing() { Native.call(54, 0); }
    /** End canvas drawing and swap buffers (double buffering) */
    public static void EndDrawing() { Native.call(55, 0); }
    /** Begin 2D mode with custom camera (2D) */
    public static void BeginMode2D(Camera2D camera) { camera.put(0); Native.call(56, 0); }
    /** Ends 2D mode with custom camera */
    public static void EndMode2D() { Native.call(57, 0); }
    /** Begin 3D mode with custom camera (3D) */
    public static void BeginMode3D(Camera3D camera) { camera.put(0); Native.call(58, 0); }
    /** Ends 3D mode and returns to default 2D orthographic mode */
    public static void EndMode3D() { Native.call(59, 0); }
    /** Begin drawing to render texture */
    public static void BeginTextureMode(RenderTexture target) { target.put(0); Native.call(60, 0); }
    /** Ends drawing to render texture */
    public static void EndTextureMode() { Native.call(61, 0); }
    /** Begin custom shader drawing */
    public static void BeginShaderMode(Shader shader) { shader.put(0); Native.call(62, 0); }
    /** End custom shader drawing (use default shader) */
    public static void EndShaderMode() { Native.call(63, 0); }
    /** Begin blending mode (alpha, additive, multiplied, subtract, custom) */
    public static void BeginBlendMode(int mode) { mem.putInt(0, mode); Native.call(64, 0); }
    /** End blending mode (reset to default: alpha blending) */
    public static void EndBlendMode() { Native.call(65, 0); }
    /** Begin scissor mode (define screen area for following drawing) */
    public static void BeginScissorMode(int x, int y, int width, int height) { mem.putInt(0, x); mem.putInt(8, y); mem.putInt(16, width); mem.putInt(24, height); Native.call(66, 0); }
    /** End scissor mode */
    public static void EndScissorMode() { Native.call(67, 0); }
    /** Load shader from files and bind default locations */
    public static Shader LoadShader(String vsFileName, String fsFileName) { int at = 16; mem.putInt(0, vsFileName == null ? 0 : at); at = text(at, vsFileName); mem.putInt(8, fsFileName == null ? 0 : at); at = text(at, fsFileName); Native.call(68, 0); return new Shader().get(0); }
    /** Load shader from code strings and bind default locations */
    public static Shader LoadShaderFromMemory(String vsCode, String fsCode) { int at = 16; mem.putInt(0, vsCode == null ? 0 : at); at = text(at, vsCode); mem.putInt(8, fsCode == null ? 0 : at); at = text(at, fsCode); Native.call(69, 0); return new Shader().get(0); }
    /** Check if a shader is valid (loaded on GPU) */
    public static boolean IsShaderValid(Shader shader) { shader.put(0); Native.call(70, 0); return mem.get(0) != 0; }
    /** Get shader uniform location */
    public static int GetShaderLocation(Shader shader, String uniformName) { shader.put(0); int at = 32; mem.putInt(16, at); at = text(at, uniformName); Native.call(71, 0); return mem.getInt(0); }
    /** Get shader attribute location */
    public static int GetShaderLocationAttrib(Shader shader, String attribName) { shader.put(0); int at = 32; mem.putInt(16, at); at = text(at, attribName); Native.call(72, 0); return mem.getInt(0); }
    /** Set shader uniform value */
    public static void SetShaderValue(Shader shader, int locIndex, float[] value, int uniformType) { shader.put(0); mem.putInt(16, locIndex); mem.putInt(24, uniformType); int at = 48; mem.putInt(32, at); for (int i = 0; i < value.length; i++) mem.putFloat(at + i * 4, value[i]); at = (at + value.length * 4 + 15) & ~15; Native.call(73, 0); }
    /** Set shader uniform value vector */
    public static void SetShaderValueV(Shader shader, int locIndex, float[] value, int uniformType, int count) { shader.put(0); mem.putInt(16, locIndex); mem.putInt(24, uniformType); mem.putInt(32, count); int at = 48; mem.putInt(40, at); for (int i = 0; i < value.length; i++) mem.putFloat(at + i * 4, value[i]); at = (at + value.length * 4 + 15) & ~15; Native.call(74, 0); }
    /** Set shader uniform value (matrix 4x4) */
    public static void SetShaderValueMatrix(Shader shader, int locIndex, Matrix mat) { shader.put(0); mem.putInt(16, locIndex); mat.put(24); Native.call(75, 0); }
    /** Set shader uniform value for texture (sampler2d) */
    public static void SetShaderValueTexture(Shader shader, int locIndex, Texture texture) { shader.put(0); mem.putInt(16, locIndex); texture.put(24); Native.call(76, 0); }
    /** Unload shader from GPU memory (VRAM) */
    public static void UnloadShader(Shader shader) { shader.put(0); Native.call(77, 0); }
    /** Get a ray trace from screen position (i.e mouse) */
    public static Ray GetScreenToWorldRay(Vector2 position, Camera3D camera) { position.put(0); camera.put(8); Native.call(78, 0); return new Ray().get(0); }
    /** Get a ray trace from screen position (i.e mouse) in a viewport */
    public static Ray GetScreenToWorldRayEx(Vector2 position, Camera3D camera, int width, int height) { position.put(0); camera.put(8); mem.putInt(56, width); mem.putInt(64, height); Native.call(79, 0); return new Ray().get(0); }
    /** Get the screen space position for a 3d world space position */
    public static Vector2 GetWorldToScreen(Vector3 position, Camera3D camera) { position.put(0); camera.put(16); Native.call(80, 0); return new Vector2().get(0); }
    /** Get size position for a 3d world space position */
    public static Vector2 GetWorldToScreenEx(Vector3 position, Camera3D camera, int width, int height) { position.put(0); camera.put(16); mem.putInt(64, width); mem.putInt(72, height); Native.call(81, 0); return new Vector2().get(0); }
    /** Get the screen space position for a 2d camera world space position */
    public static Vector2 GetWorldToScreen2D(Vector2 position, Camera2D camera) { position.put(0); camera.put(8); Native.call(82, 0); return new Vector2().get(0); }
    /** Get the world space position for a 2d camera screen space position */
    public static Vector2 GetScreenToWorld2D(Vector2 position, Camera2D camera) { position.put(0); camera.put(8); Native.call(83, 0); return new Vector2().get(0); }
    /** Get camera transform matrix (view matrix) */
    public static Matrix GetCameraMatrix(Camera3D camera) { camera.put(0); Native.call(84, 0); return new Matrix().get(0); }
    /** Get camera 2d transform matrix */
    public static Matrix GetCameraMatrix2D(Camera2D camera) { camera.put(0); Native.call(85, 0); return new Matrix().get(0); }
    /** Set target FPS (maximum) */
    public static void SetTargetFPS(int fps) { mem.putInt(0, fps); Native.call(86, 0); }
    /** Get time in seconds for last frame drawn (delta time) */
    public static float GetFrameTime() { Native.call(87, 0); return mem.getFloat(0); }
    /** Get elapsed time in seconds since InitWindow() */
    public static double GetTime() { Native.call(88, 0); return mem.getDouble(0); }
    /** Get current FPS */
    public static int GetFPS() { Native.call(89, 0); return mem.getInt(0); }
    /** Swap back buffer with front buffer (screen drawing) */
    public static void SwapScreenBuffer() { Native.call(90, 0); }
    /** Register all input events */
    public static void PollInputEvents() { Native.call(91, 0); }
    /** Wait for some time (halt program execution) */
    public static void WaitTime(double seconds) { mem.putDouble(0, seconds); Native.call(92, 0); }
    /** Set the seed for the random number generator */
    public static void SetRandomSeed(int seed) { mem.putInt(0, seed); Native.call(93, 0); }
    /** Get a random value between min and max (both included) */
    public static int GetRandomValue(int min, int max) { mem.putInt(0, min); mem.putInt(8, max); Native.call(94, 0); return mem.getInt(0); }
    /** Takes a screenshot of current screen (filename extension defines format) */
    public static void TakeScreenshot(String fileName) { int at = 16; mem.putInt(0, at); at = text(at, fileName); Native.call(95, 0); }
    /** Setup init configuration flags (view FLAGS) */
    public static void SetConfigFlags(int flags) { mem.putInt(0, flags); Native.call(96, 0); }
    /** Open URL with default system browser (if available) */
    public static void OpenURL(String url) { int at = 16; mem.putInt(0, at); at = text(at, url); Native.call(97, 0); }
    /** Set the current threshold (minimum) log level */
    public static void SetTraceLogLevel(int logLevel) { mem.putInt(0, logLevel); Native.call(98, 0); }
    /** Check if file exists */
    public static boolean FileExists(String fileName) { int at = 16; mem.putInt(0, at); at = text(at, fileName); Native.call(99, 0); return mem.get(0) != 0; }
    /** Check if a directory path exists */
    public static boolean DirectoryExists(String dirPath) { int at = 16; mem.putInt(0, at); at = text(at, dirPath); Native.call(100, 0); return mem.get(0) != 0; }
    /** Check file extension (including point: .png, .wav) */
    public static boolean IsFileExtension(String fileName, String ext) { int at = 16; mem.putInt(0, at); at = text(at, fileName); mem.putInt(8, at); at = text(at, ext); Native.call(101, 0); return mem.get(0) != 0; }
    /** Get file length in bytes (NOTE: GetFileSize() conflicts with windows.h) */
    public static int GetFileLength(String fileName) { int at = 16; mem.putInt(0, at); at = text(at, fileName); Native.call(102, 0); return mem.getInt(0); }
    /** Get pointer to extension for a filename string (includes dot: '.png') */
    public static String GetFileExtension(String fileName) { int at = 16; mem.putInt(0, at); at = text(at, fileName); Native.call(103, 0); return text(); }
    /** Get pointer to filename for a path string */
    public static String GetFileName(String filePath) { int at = 16; mem.putInt(0, at); at = text(at, filePath); Native.call(104, 0); return text(); }
    /** Get filename string without extension (uses static string) */
    public static String GetFileNameWithoutExt(String filePath) { int at = 16; mem.putInt(0, at); at = text(at, filePath); Native.call(105, 0); return text(); }
    /** Get full path for a given fileName with path (uses static string) */
    public static String GetDirectoryPath(String filePath) { int at = 16; mem.putInt(0, at); at = text(at, filePath); Native.call(106, 0); return text(); }
    /** Get previous directory path for a given path (uses static string) */
    public static String GetPrevDirectoryPath(String dirPath) { int at = 16; mem.putInt(0, at); at = text(at, dirPath); Native.call(107, 0); return text(); }
    /** Get current working directory (uses static string) */
    public static String GetWorkingDirectory() { Native.call(108, 0); return text(); }
    /** Get the directory of the running application (uses static string) */
    public static String GetApplicationDirectory() { Native.call(109, 0); return text(); }
    /** Create directories (including full path requested), returns 0 on success */
    public static int MakeDirectory(String dirPath) { int at = 16; mem.putInt(0, at); at = text(at, dirPath); Native.call(110, 0); return mem.getInt(0); }
    /** Change working directory, return true on success */
    public static boolean ChangeDirectory(String dir) { int at = 16; mem.putInt(0, at); at = text(at, dir); Native.call(111, 0); return mem.get(0) != 0; }
    /** Check if a given path is a file or a directory */
    public static boolean IsPathFile(String path) { int at = 16; mem.putInt(0, at); at = text(at, path); Native.call(112, 0); return mem.get(0) != 0; }
    /** Check if fileName is valid for the platform/OS */
    public static boolean IsFileNameValid(String fileName) { int at = 16; mem.putInt(0, at); at = text(at, fileName); Native.call(113, 0); return mem.get(0) != 0; }
    /** Check if a file has been dropped into window */
    public static boolean IsFileDropped() { Native.call(114, 0); return mem.get(0) != 0; }
    /** Get file modification time (last write time) */
    public static long GetFileModTime(String fileName) { int at = 16; mem.putInt(0, at); at = text(at, fileName); Native.call(115, 0); return mem.getLong(0); }
    /** Check if a key has been pressed once */
    public static boolean IsKeyPressed(int key) { mem.putInt(0, key); Native.call(116, 0); return mem.get(0) != 0; }
    /** Check if a key has been pressed again */
    public static boolean IsKeyPressedRepeat(int key) { mem.putInt(0, key); Native.call(117, 0); return mem.get(0) != 0; }
    /** Check if a key is being pressed */
    public static boolean IsKeyDown(int key) { mem.putInt(0, key); Native.call(118, 0); return mem.get(0) != 0; }
    /** Check if a key has been released once */
    public static boolean IsKeyReleased(int key) { mem.putInt(0, key); Native.call(119, 0); return mem.get(0) != 0; }
    /** Check if a key is NOT being pressed */
    public static boolean IsKeyUp(int key) { mem.putInt(0, key); Native.call(120, 0); return mem.get(0) != 0; }
    /** Get key pressed (keycode), call it multiple times for keys queued, returns 0 when the queue is empty */
    public static int GetKeyPressed() { Native.call(121, 0); return mem.getInt(0); }
    /** Get char pressed (unicode), call it multiple times for chars queued, returns 0 when the queue is empty */
    public static int GetCharPressed() { Native.call(122, 0); return mem.getInt(0); }
    /** Get name of a QWERTY key on the current keyboard layout (eg returns string 'q' for KEY_A on an AZERTY keyboard) */
    public static String GetKeyName(int key) { mem.putInt(0, key); Native.call(123, 0); return text(); }
    /** Set a custom key to exit program (default is ESC) */
    public static void SetExitKey(int key) { mem.putInt(0, key); Native.call(124, 0); }
    /** Check if a gamepad is available */
    public static boolean IsGamepadAvailable(int gamepad) { mem.putInt(0, gamepad); Native.call(125, 0); return mem.get(0) != 0; }
    /** Get gamepad internal name id */
    public static String GetGamepadName(int gamepad) { mem.putInt(0, gamepad); Native.call(126, 0); return text(); }
    /** Check if a gamepad button has been pressed once */
    public static boolean IsGamepadButtonPressed(int gamepad, int button) { mem.putInt(0, gamepad); mem.putInt(8, button); Native.call(127, 0); return mem.get(0) != 0; }
    /** Check if a gamepad button is being pressed */
    public static boolean IsGamepadButtonDown(int gamepad, int button) { mem.putInt(0, gamepad); mem.putInt(8, button); Native.call(128, 0); return mem.get(0) != 0; }
    /** Check if a gamepad button has been released once */
    public static boolean IsGamepadButtonReleased(int gamepad, int button) { mem.putInt(0, gamepad); mem.putInt(8, button); Native.call(129, 0); return mem.get(0) != 0; }
    /** Check if a gamepad button is NOT being pressed */
    public static boolean IsGamepadButtonUp(int gamepad, int button) { mem.putInt(0, gamepad); mem.putInt(8, button); Native.call(130, 0); return mem.get(0) != 0; }
    /** Get the last gamepad button pressed */
    public static int GetGamepadButtonPressed() { Native.call(131, 0); return mem.getInt(0); }
    /** Get gamepad axis count for a gamepad */
    public static int GetGamepadAxisCount(int gamepad) { mem.putInt(0, gamepad); Native.call(132, 0); return mem.getInt(0); }
    /** Get axis movement value for a gamepad axis */
    public static float GetGamepadAxisMovement(int gamepad, int axis) { mem.putInt(0, gamepad); mem.putInt(8, axis); Native.call(133, 0); return mem.getFloat(0); }
    /** Set internal gamepad mappings (SDL_GameControllerDB) */
    public static int SetGamepadMappings(String mappings) { int at = 16; mem.putInt(0, at); at = text(at, mappings); Native.call(134, 0); return mem.getInt(0); }
    /** Set gamepad vibration for both motors (duration in seconds) */
    public static void SetGamepadVibration(int gamepad, float leftMotor, float rightMotor, float duration) { mem.putInt(0, gamepad); mem.putFloat(8, leftMotor); mem.putFloat(16, rightMotor); mem.putFloat(24, duration); Native.call(135, 0); }
    /** Check if a mouse button has been pressed once */
    public static boolean IsMouseButtonPressed(int button) { mem.putInt(0, button); Native.call(136, 0); return mem.get(0) != 0; }
    /** Check if a mouse button is being pressed */
    public static boolean IsMouseButtonDown(int button) { mem.putInt(0, button); Native.call(137, 0); return mem.get(0) != 0; }
    /** Check if a mouse button has been released once */
    public static boolean IsMouseButtonReleased(int button) { mem.putInt(0, button); Native.call(138, 0); return mem.get(0) != 0; }
    /** Check if a mouse button is NOT being pressed */
    public static boolean IsMouseButtonUp(int button) { mem.putInt(0, button); Native.call(139, 0); return mem.get(0) != 0; }
    /** Get mouse position X */
    public static int GetMouseX() { Native.call(140, 0); return mem.getInt(0); }
    /** Get mouse position Y */
    public static int GetMouseY() { Native.call(141, 0); return mem.getInt(0); }
    /** Get mouse position XY */
    public static Vector2 GetMousePosition() { Native.call(142, 0); return new Vector2().get(0); }
    /** Get mouse delta between frames */
    public static Vector2 GetMouseDelta() { Native.call(143, 0); return new Vector2().get(0); }
    /** Set mouse position XY */
    public static void SetMousePosition(int x, int y) { mem.putInt(0, x); mem.putInt(8, y); Native.call(144, 0); }
    /** Set mouse offset */
    public static void SetMouseOffset(int offsetX, int offsetY) { mem.putInt(0, offsetX); mem.putInt(8, offsetY); Native.call(145, 0); }
    /** Set mouse scaling */
    public static void SetMouseScale(float scaleX, float scaleY) { mem.putFloat(0, scaleX); mem.putFloat(8, scaleY); Native.call(146, 0); }
    /** Get mouse wheel movement for X or Y, whichever is larger */
    public static float GetMouseWheelMove() { Native.call(147, 0); return mem.getFloat(0); }
    /** Get mouse wheel movement for both X and Y */
    public static Vector2 GetMouseWheelMoveV() { Native.call(148, 0); return new Vector2().get(0); }
    /** Set mouse cursor */
    public static void SetMouseCursor(int cursor) { mem.putInt(0, cursor); Native.call(149, 0); }
    /** Get touch position X for touch point 0 (relative to screen size) */
    public static int GetTouchX() { Native.call(150, 0); return mem.getInt(0); }
    /** Get touch position Y for touch point 0 (relative to screen size) */
    public static int GetTouchY() { Native.call(151, 0); return mem.getInt(0); }
    /** Get touch position XY for a touch point index (relative to screen size) */
    public static Vector2 GetTouchPosition(int index) { mem.putInt(0, index); Native.call(152, 0); return new Vector2().get(0); }
    /** Get touch point identifier for given index */
    public static int GetTouchPointId(int index) { mem.putInt(0, index); Native.call(153, 0); return mem.getInt(0); }
    /** Get number of touch points */
    public static int GetTouchPointCount() { Native.call(154, 0); return mem.getInt(0); }
    /** Enable a set of gestures using flags */
    public static void SetGesturesEnabled(int flags) { mem.putInt(0, flags); Native.call(155, 0); }
    /** Check if a gesture have been detected */
    public static boolean IsGestureDetected(int gesture) { mem.putInt(0, gesture); Native.call(156, 0); return mem.get(0) != 0; }
    /** Get latest detected gesture */
    public static int GetGestureDetected() { Native.call(157, 0); return mem.getInt(0); }
    /** Get gesture hold time in seconds */
    public static float GetGestureHoldDuration() { Native.call(158, 0); return mem.getFloat(0); }
    /** Get gesture drag vector */
    public static Vector2 GetGestureDragVector() { Native.call(159, 0); return new Vector2().get(0); }
    /** Get gesture drag angle */
    public static float GetGestureDragAngle() { Native.call(160, 0); return mem.getFloat(0); }
    /** Get gesture pinch delta */
    public static Vector2 GetGesturePinchVector() { Native.call(161, 0); return new Vector2().get(0); }
    /** Get gesture pinch angle */
    public static float GetGesturePinchAngle() { Native.call(162, 0); return mem.getFloat(0); }
    /** Update camera position for selected mode */
    public static void UpdateCamera(Camera3D camera, int mode) { camera.put(0); mem.putInt(48, mode); Native.call(163, 0); camera.get(0); }
    /** Update camera movement/rotation */
    public static void UpdateCameraPro(Camera3D camera, Vector3 movement, Vector3 rotation, float zoom) { camera.put(0); movement.put(48); rotation.put(64); mem.putFloat(80, zoom); Native.call(164, 0); camera.get(0); }
    /** Set texture and rectangle to be used on shapes drawing */
    public static void SetShapesTexture(Texture texture, Rectangle source) { texture.put(0); source.put(24); Native.call(165, 0); }
    /** Get texture that is used for shapes drawing */
    public static Texture GetShapesTexture() { Native.call(166, 0); return new Texture().get(0); }
    /** Get texture source rectangle that is used for shapes drawing */
    public static Rectangle GetShapesTextureRectangle() { Native.call(167, 0); return new Rectangle().get(0); }
    /** Draw a pixel using geometry [Can be slow, use with care] */
    public static void DrawPixel(int posX, int posY, Color color) { mem.putInt(0, posX); mem.putInt(8, posY); color.put(16); Native.call(168, 0); }
    /** Draw a pixel using geometry (Vector version) [Can be slow, use with care] */
    public static void DrawPixelV(Vector2 position, Color color) { position.put(0); color.put(8); Native.call(169, 0); }
    /** Draw a line */
    public static void DrawLine(int startPosX, int startPosY, int endPosX, int endPosY, Color color) { mem.putInt(0, startPosX); mem.putInt(8, startPosY); mem.putInt(16, endPosX); mem.putInt(24, endPosY); color.put(32); Native.call(170, 0); }
    /** Draw a line (using gl lines) */
    public static void DrawLineV(Vector2 startPos, Vector2 endPos, Color color) { startPos.put(0); endPos.put(8); color.put(16); Native.call(171, 0); }
    /** Draw a line (using triangles/quads) */
    public static void DrawLineEx(Vector2 startPos, Vector2 endPos, float thick, Color color) { startPos.put(0); endPos.put(8); mem.putFloat(16, thick); color.put(24); Native.call(172, 0); }
    /** Draw lines sequence (using gl lines) */
    public static void DrawLineStrip(Vector2[] points, int pointCount, Color color) { mem.putInt(0, pointCount); color.put(8); int at = 32; mem.putInt(16, at); for (int i = 0; i < points.length; i++) points[i].put(at + i * 8); at = (at + points.length * 8 + 15) & ~15; Native.call(173, 0); }
    /** Draw line segment cubic-bezier in-out interpolation */
    public static void DrawLineBezier(Vector2 startPos, Vector2 endPos, float thick, Color color) { startPos.put(0); endPos.put(8); mem.putFloat(16, thick); color.put(24); Native.call(174, 0); }
    /** Draw a color-filled circle */
    public static void DrawCircle(int centerX, int centerY, float radius, Color color) { mem.putInt(0, centerX); mem.putInt(8, centerY); mem.putFloat(16, radius); color.put(24); Native.call(175, 0); }
    /** Draw a piece of a circle */
    public static void DrawCircleSector(Vector2 center, float radius, float startAngle, float endAngle, int segments, Color color) { center.put(0); mem.putFloat(8, radius); mem.putFloat(16, startAngle); mem.putFloat(24, endAngle); mem.putInt(32, segments); color.put(40); Native.call(176, 0); }
    /** Draw circle sector outline */
    public static void DrawCircleSectorLines(Vector2 center, float radius, float startAngle, float endAngle, int segments, Color color) { center.put(0); mem.putFloat(8, radius); mem.putFloat(16, startAngle); mem.putFloat(24, endAngle); mem.putInt(32, segments); color.put(40); Native.call(177, 0); }
    /** Draw a gradient-filled circle */
    public static void DrawCircleGradient(int centerX, int centerY, float radius, Color inner, Color outer) { mem.putInt(0, centerX); mem.putInt(8, centerY); mem.putFloat(16, radius); inner.put(24); outer.put(32); Native.call(178, 0); }
    /** Draw a color-filled circle (Vector version) */
    public static void DrawCircleV(Vector2 center, float radius, Color color) { center.put(0); mem.putFloat(8, radius); color.put(16); Native.call(179, 0); }
    /** Draw circle outline */
    public static void DrawCircleLines(int centerX, int centerY, float radius, Color color) { mem.putInt(0, centerX); mem.putInt(8, centerY); mem.putFloat(16, radius); color.put(24); Native.call(180, 0); }
    /** Draw circle outline (Vector version) */
    public static void DrawCircleLinesV(Vector2 center, float radius, Color color) { center.put(0); mem.putFloat(8, radius); color.put(16); Native.call(181, 0); }
    /** Draw ellipse */
    public static void DrawEllipse(int centerX, int centerY, float radiusH, float radiusV, Color color) { mem.putInt(0, centerX); mem.putInt(8, centerY); mem.putFloat(16, radiusH); mem.putFloat(24, radiusV); color.put(32); Native.call(182, 0); }
    /** Draw ellipse outline */
    public static void DrawEllipseLines(int centerX, int centerY, float radiusH, float radiusV, Color color) { mem.putInt(0, centerX); mem.putInt(8, centerY); mem.putFloat(16, radiusH); mem.putFloat(24, radiusV); color.put(32); Native.call(183, 0); }
    /** Draw ring */
    public static void DrawRing(Vector2 center, float innerRadius, float outerRadius, float startAngle, float endAngle, int segments, Color color) { center.put(0); mem.putFloat(8, innerRadius); mem.putFloat(16, outerRadius); mem.putFloat(24, startAngle); mem.putFloat(32, endAngle); mem.putInt(40, segments); color.put(48); Native.call(184, 0); }
    /** Draw ring outline */
    public static void DrawRingLines(Vector2 center, float innerRadius, float outerRadius, float startAngle, float endAngle, int segments, Color color) { center.put(0); mem.putFloat(8, innerRadius); mem.putFloat(16, outerRadius); mem.putFloat(24, startAngle); mem.putFloat(32, endAngle); mem.putInt(40, segments); color.put(48); Native.call(185, 0); }
    /** Draw a color-filled rectangle */
    public static void DrawRectangle(int posX, int posY, int width, int height, Color color) { mem.putInt(0, posX); mem.putInt(8, posY); mem.putInt(16, width); mem.putInt(24, height); color.put(32); Native.call(186, 0); }
    /** Draw a color-filled rectangle (Vector version) */
    public static void DrawRectangleV(Vector2 position, Vector2 size, Color color) { position.put(0); size.put(8); color.put(16); Native.call(187, 0); }
    /** Draw a color-filled rectangle */
    public static void DrawRectangleRec(Rectangle rec, Color color) { rec.put(0); color.put(16); Native.call(188, 0); }
    /** Draw a color-filled rectangle with pro parameters */
    public static void DrawRectanglePro(Rectangle rec, Vector2 origin, float rotation, Color color) { rec.put(0); origin.put(16); mem.putFloat(24, rotation); color.put(32); Native.call(189, 0); }
    /** Draw a vertical-gradient-filled rectangle */
    public static void DrawRectangleGradientV(int posX, int posY, int width, int height, Color top, Color bottom) { mem.putInt(0, posX); mem.putInt(8, posY); mem.putInt(16, width); mem.putInt(24, height); top.put(32); bottom.put(40); Native.call(190, 0); }
    /** Draw a horizontal-gradient-filled rectangle */
    public static void DrawRectangleGradientH(int posX, int posY, int width, int height, Color left, Color right) { mem.putInt(0, posX); mem.putInt(8, posY); mem.putInt(16, width); mem.putInt(24, height); left.put(32); right.put(40); Native.call(191, 0); }
    /** Draw a gradient-filled rectangle with custom vertex colors */
    public static void DrawRectangleGradientEx(Rectangle rec, Color topLeft, Color bottomLeft, Color topRight, Color bottomRight) { rec.put(0); topLeft.put(16); bottomLeft.put(24); topRight.put(32); bottomRight.put(40); Native.call(192, 0); }
    /** Draw rectangle outline */
    public static void DrawRectangleLines(int posX, int posY, int width, int height, Color color) { mem.putInt(0, posX); mem.putInt(8, posY); mem.putInt(16, width); mem.putInt(24, height); color.put(32); Native.call(193, 0); }
    /** Draw rectangle outline with extended parameters */
    public static void DrawRectangleLinesEx(Rectangle rec, float lineThick, Color color) { rec.put(0); mem.putFloat(16, lineThick); color.put(24); Native.call(194, 0); }
    /** Draw rectangle with rounded edges */
    public static void DrawRectangleRounded(Rectangle rec, float roundness, int segments, Color color) { rec.put(0); mem.putFloat(16, roundness); mem.putInt(24, segments); color.put(32); Native.call(195, 0); }
    /** Draw rectangle lines with rounded edges */
    public static void DrawRectangleRoundedLines(Rectangle rec, float roundness, int segments, Color color) { rec.put(0); mem.putFloat(16, roundness); mem.putInt(24, segments); color.put(32); Native.call(196, 0); }
    /** Draw rectangle with rounded edges outline */
    public static void DrawRectangleRoundedLinesEx(Rectangle rec, float roundness, int segments, float lineThick, Color color) { rec.put(0); mem.putFloat(16, roundness); mem.putInt(24, segments); mem.putFloat(32, lineThick); color.put(40); Native.call(197, 0); }
    /** Draw a color-filled triangle (vertex in counter-clockwise order!) */
    public static void DrawTriangle(Vector2 v1, Vector2 v2, Vector2 v3, Color color) { v1.put(0); v2.put(8); v3.put(16); color.put(24); Native.call(198, 0); }
    /** Draw triangle outline (vertex in counter-clockwise order!) */
    public static void DrawTriangleLines(Vector2 v1, Vector2 v2, Vector2 v3, Color color) { v1.put(0); v2.put(8); v3.put(16); color.put(24); Native.call(199, 0); }
    /** Draw a triangle fan defined by points (first vertex is the center) */
    public static void DrawTriangleFan(Vector2[] points, int pointCount, Color color) { mem.putInt(0, pointCount); color.put(8); int at = 32; mem.putInt(16, at); for (int i = 0; i < points.length; i++) points[i].put(at + i * 8); at = (at + points.length * 8 + 15) & ~15; Native.call(200, 0); }
    /** Draw a triangle strip defined by points */
    public static void DrawTriangleStrip(Vector2[] points, int pointCount, Color color) { mem.putInt(0, pointCount); color.put(8); int at = 32; mem.putInt(16, at); for (int i = 0; i < points.length; i++) points[i].put(at + i * 8); at = (at + points.length * 8 + 15) & ~15; Native.call(201, 0); }
    /** Draw a regular polygon (Vector version) */
    public static void DrawPoly(Vector2 center, int sides, float radius, float rotation, Color color) { center.put(0); mem.putInt(8, sides); mem.putFloat(16, radius); mem.putFloat(24, rotation); color.put(32); Native.call(202, 0); }
    /** Draw a polygon outline of n sides */
    public static void DrawPolyLines(Vector2 center, int sides, float radius, float rotation, Color color) { center.put(0); mem.putInt(8, sides); mem.putFloat(16, radius); mem.putFloat(24, rotation); color.put(32); Native.call(203, 0); }
    /** Draw a polygon outline of n sides with extended parameters */
    public static void DrawPolyLinesEx(Vector2 center, int sides, float radius, float rotation, float lineThick, Color color) { center.put(0); mem.putInt(8, sides); mem.putFloat(16, radius); mem.putFloat(24, rotation); mem.putFloat(32, lineThick); color.put(40); Native.call(204, 0); }
    /** Draw spline: Linear, minimum 2 points */
    public static void DrawSplineLinear(Vector2[] points, int pointCount, float thick, Color color) { mem.putInt(0, pointCount); mem.putFloat(8, thick); color.put(16); int at = 32; mem.putInt(24, at); for (int i = 0; i < points.length; i++) points[i].put(at + i * 8); at = (at + points.length * 8 + 15) & ~15; Native.call(205, 0); }
    /** Draw spline: B-Spline, minimum 4 points */
    public static void DrawSplineBasis(Vector2[] points, int pointCount, float thick, Color color) { mem.putInt(0, pointCount); mem.putFloat(8, thick); color.put(16); int at = 32; mem.putInt(24, at); for (int i = 0; i < points.length; i++) points[i].put(at + i * 8); at = (at + points.length * 8 + 15) & ~15; Native.call(206, 0); }
    /** Draw spline: Catmull-Rom, minimum 4 points */
    public static void DrawSplineCatmullRom(Vector2[] points, int pointCount, float thick, Color color) { mem.putInt(0, pointCount); mem.putFloat(8, thick); color.put(16); int at = 32; mem.putInt(24, at); for (int i = 0; i < points.length; i++) points[i].put(at + i * 8); at = (at + points.length * 8 + 15) & ~15; Native.call(207, 0); }
    /** Draw spline: Quadratic Bezier, minimum 3 points (1 control point): [p1, c2, p3, c4...] */
    public static void DrawSplineBezierQuadratic(Vector2[] points, int pointCount, float thick, Color color) { mem.putInt(0, pointCount); mem.putFloat(8, thick); color.put(16); int at = 32; mem.putInt(24, at); for (int i = 0; i < points.length; i++) points[i].put(at + i * 8); at = (at + points.length * 8 + 15) & ~15; Native.call(208, 0); }
    /** Draw spline: Cubic Bezier, minimum 4 points (2 control points): [p1, c2, c3, p4, c5, c6...] */
    public static void DrawSplineBezierCubic(Vector2[] points, int pointCount, float thick, Color color) { mem.putInt(0, pointCount); mem.putFloat(8, thick); color.put(16); int at = 32; mem.putInt(24, at); for (int i = 0; i < points.length; i++) points[i].put(at + i * 8); at = (at + points.length * 8 + 15) & ~15; Native.call(209, 0); }
    /** Draw spline segment: Linear, 2 points */
    public static void DrawSplineSegmentLinear(Vector2 p1, Vector2 p2, float thick, Color color) { p1.put(0); p2.put(8); mem.putFloat(16, thick); color.put(24); Native.call(210, 0); }
    /** Draw spline segment: B-Spline, 4 points */
    public static void DrawSplineSegmentBasis(Vector2 p1, Vector2 p2, Vector2 p3, Vector2 p4, float thick, Color color) { p1.put(0); p2.put(8); p3.put(16); p4.put(24); mem.putFloat(32, thick); color.put(40); Native.call(211, 0); }
    /** Draw spline segment: Catmull-Rom, 4 points */
    public static void DrawSplineSegmentCatmullRom(Vector2 p1, Vector2 p2, Vector2 p3, Vector2 p4, float thick, Color color) { p1.put(0); p2.put(8); p3.put(16); p4.put(24); mem.putFloat(32, thick); color.put(40); Native.call(212, 0); }
    /** Draw spline segment: Quadratic Bezier, 2 points, 1 control point */
    public static void DrawSplineSegmentBezierQuadratic(Vector2 p1, Vector2 c2, Vector2 p3, float thick, Color color) { p1.put(0); c2.put(8); p3.put(16); mem.putFloat(24, thick); color.put(32); Native.call(213, 0); }
    /** Draw spline segment: Cubic Bezier, 2 points, 2 control points */
    public static void DrawSplineSegmentBezierCubic(Vector2 p1, Vector2 c2, Vector2 c3, Vector2 p4, float thick, Color color) { p1.put(0); c2.put(8); c3.put(16); p4.put(24); mem.putFloat(32, thick); color.put(40); Native.call(214, 0); }
    /** Get (evaluate) spline point: Linear */
    public static Vector2 GetSplinePointLinear(Vector2 startPos, Vector2 endPos, float t) { startPos.put(0); endPos.put(8); mem.putFloat(16, t); Native.call(215, 0); return new Vector2().get(0); }
    /** Get (evaluate) spline point: B-Spline */
    public static Vector2 GetSplinePointBasis(Vector2 p1, Vector2 p2, Vector2 p3, Vector2 p4, float t) { p1.put(0); p2.put(8); p3.put(16); p4.put(24); mem.putFloat(32, t); Native.call(216, 0); return new Vector2().get(0); }
    /** Get (evaluate) spline point: Catmull-Rom */
    public static Vector2 GetSplinePointCatmullRom(Vector2 p1, Vector2 p2, Vector2 p3, Vector2 p4, float t) { p1.put(0); p2.put(8); p3.put(16); p4.put(24); mem.putFloat(32, t); Native.call(217, 0); return new Vector2().get(0); }
    /** Get (evaluate) spline point: Quadratic Bezier */
    public static Vector2 GetSplinePointBezierQuad(Vector2 p1, Vector2 c2, Vector2 p3, float t) { p1.put(0); c2.put(8); p3.put(16); mem.putFloat(24, t); Native.call(218, 0); return new Vector2().get(0); }
    /** Get (evaluate) spline point: Cubic Bezier */
    public static Vector2 GetSplinePointBezierCubic(Vector2 p1, Vector2 c2, Vector2 c3, Vector2 p4, float t) { p1.put(0); c2.put(8); c3.put(16); p4.put(24); mem.putFloat(32, t); Native.call(219, 0); return new Vector2().get(0); }
    /** Check collision between two rectangles */
    public static boolean CheckCollisionRecs(Rectangle rec1, Rectangle rec2) { rec1.put(0); rec2.put(16); Native.call(220, 0); return mem.get(0) != 0; }
    /** Check collision between two circles */
    public static boolean CheckCollisionCircles(Vector2 center1, float radius1, Vector2 center2, float radius2) { center1.put(0); mem.putFloat(8, radius1); center2.put(16); mem.putFloat(24, radius2); Native.call(221, 0); return mem.get(0) != 0; }
    /** Check collision between circle and rectangle */
    public static boolean CheckCollisionCircleRec(Vector2 center, float radius, Rectangle rec) { center.put(0); mem.putFloat(8, radius); rec.put(16); Native.call(222, 0); return mem.get(0) != 0; }
    /** Check if circle collides with a line created betweeen two points [p1] and [p2] */
    public static boolean CheckCollisionCircleLine(Vector2 center, float radius, Vector2 p1, Vector2 p2) { center.put(0); mem.putFloat(8, radius); p1.put(16); p2.put(24); Native.call(223, 0); return mem.get(0) != 0; }
    /** Check if point is inside rectangle */
    public static boolean CheckCollisionPointRec(Vector2 point, Rectangle rec) { point.put(0); rec.put(8); Native.call(224, 0); return mem.get(0) != 0; }
    /** Check if point is inside circle */
    public static boolean CheckCollisionPointCircle(Vector2 point, Vector2 center, float radius) { point.put(0); center.put(8); mem.putFloat(16, radius); Native.call(225, 0); return mem.get(0) != 0; }
    /** Check if point is inside a triangle */
    public static boolean CheckCollisionPointTriangle(Vector2 point, Vector2 p1, Vector2 p2, Vector2 p3) { point.put(0); p1.put(8); p2.put(16); p3.put(24); Native.call(226, 0); return mem.get(0) != 0; }
    /** Check if point belongs to line created between two points [p1] and [p2] with defined margin in pixels [threshold] */
    public static boolean CheckCollisionPointLine(Vector2 point, Vector2 p1, Vector2 p2, int threshold) { point.put(0); p1.put(8); p2.put(16); mem.putInt(24, threshold); Native.call(227, 0); return mem.get(0) != 0; }
    /** Check if point is within a polygon described by array of vertices */
    public static boolean CheckCollisionPointPoly(Vector2 point, Vector2[] points, int pointCount) { point.put(0); mem.putInt(8, pointCount); int at = 32; mem.putInt(16, at); for (int i = 0; i < points.length; i++) points[i].put(at + i * 8); at = (at + points.length * 8 + 15) & ~15; Native.call(228, 0); return mem.get(0) != 0; }
    /** Check the collision between two lines defined by two points each, returns collision point by reference */
    public static boolean CheckCollisionLines(Vector2 startPos1, Vector2 endPos1, Vector2 startPos2, Vector2 endPos2, Vector2 collisionPoint) { startPos1.put(0); endPos1.put(8); startPos2.put(16); endPos2.put(24); collisionPoint.put(32); Native.call(229, 0); collisionPoint.get(32); return mem.get(1048000) != 0; }
    /** Get collision rectangle for two rectangles collision */
    public static Rectangle GetCollisionRec(Rectangle rec1, Rectangle rec2) { rec1.put(0); rec2.put(16); Native.call(230, 0); return new Rectangle().get(0); }
    /** Load image from file into CPU memory (RAM) */
    public static Image LoadImage(String fileName) { int at = 16; mem.putInt(0, at); at = text(at, fileName); Native.call(231, 0); return new Image().get(0); }
    /** Load image from RAW file data */
    public static Image LoadImageRaw(String fileName, int width, int height, int format, int headerSize) { mem.putInt(0, width); mem.putInt(8, height); mem.putInt(16, format); mem.putInt(24, headerSize); int at = 48; mem.putInt(32, at); at = text(at, fileName); Native.call(232, 0); return new Image().get(0); }
    /** Load image sequence from file (frames appended to image.data) */
    public static Image LoadImageAnim(String fileName, int[] frames) { int at = 16; mem.putInt(0, at); at = text(at, fileName); mem.putInt(8, at); int framesAt = at; for (int i = 0; i < frames.length; i++) mem.putInt(at + i * 4, frames[i]); at = (at + frames.length * 4 + 15) & ~15; Native.call(233, 0); for (int i = 0; i < frames.length; i++) frames[i] = mem.getInt(framesAt + i * 4); return new Image().get(1048000); }
    /** Load image sequence from memory buffer */
    public static Image LoadImageAnimFromMemory(String fileType, float[] fileData, int dataSize, int[] frames) { mem.putInt(0, dataSize); int at = 32; mem.putInt(8, at); at = text(at, fileType); mem.putInt(16, at); for (int i = 0; i < fileData.length; i++) mem.putFloat(at + i * 4, fileData[i]); at = (at + fileData.length * 4 + 15) & ~15; mem.putInt(24, at); int framesAt = at; for (int i = 0; i < frames.length; i++) mem.putInt(at + i * 4, frames[i]); at = (at + frames.length * 4 + 15) & ~15; Native.call(234, 0); for (int i = 0; i < frames.length; i++) frames[i] = mem.getInt(framesAt + i * 4); return new Image().get(1048000); }
    /** Load image from memory buffer, fileType refers to extension: i.e. '.png' */
    public static Image LoadImageFromMemory(String fileType, float[] fileData, int dataSize) { mem.putInt(0, dataSize); int at = 32; mem.putInt(8, at); at = text(at, fileType); mem.putInt(16, at); for (int i = 0; i < fileData.length; i++) mem.putFloat(at + i * 4, fileData[i]); at = (at + fileData.length * 4 + 15) & ~15; Native.call(235, 0); return new Image().get(0); }
    /** Load image from GPU texture data */
    public static Image LoadImageFromTexture(Texture texture) { texture.put(0); Native.call(236, 0); return new Image().get(0); }
    /** Load image from screen buffer and (screenshot) */
    public static Image LoadImageFromScreen() { Native.call(237, 0); return new Image().get(0); }
    /** Check if an image is valid (data and parameters) */
    public static boolean IsImageValid(Image image) { image.put(0); Native.call(238, 0); return mem.get(0) != 0; }
    /** Unload image from CPU memory (RAM) */
    public static void UnloadImage(Image image) { image.put(0); Native.call(239, 0); }
    /** Export image data to file, returns true on success */
    public static boolean ExportImage(Image image, String fileName) { image.put(0); int at = 32; mem.putInt(24, at); at = text(at, fileName); Native.call(240, 0); return mem.get(0) != 0; }
    /** Export image as code file defining an array of bytes, returns true on success */
    public static boolean ExportImageAsCode(Image image, String fileName) { image.put(0); int at = 32; mem.putInt(24, at); at = text(at, fileName); Native.call(241, 0); return mem.get(0) != 0; }
    /** Generate image: plain color */
    public static Image GenImageColor(int width, int height, Color color) { mem.putInt(0, width); mem.putInt(8, height); color.put(16); Native.call(242, 0); return new Image().get(0); }
    /** Generate image: linear gradient, direction in degrees [0..360], 0=Vertical gradient */
    public static Image GenImageGradientLinear(int width, int height, int direction, Color start, Color end_) { mem.putInt(0, width); mem.putInt(8, height); mem.putInt(16, direction); start.put(24); end_.put(32); Native.call(243, 0); return new Image().get(0); }
    /** Generate image: radial gradient */
    public static Image GenImageGradientRadial(int width, int height, float density, Color inner, Color outer) { mem.putInt(0, width); mem.putInt(8, height); mem.putFloat(16, density); inner.put(24); outer.put(32); Native.call(244, 0); return new Image().get(0); }
    /** Generate image: square gradient */
    public static Image GenImageGradientSquare(int width, int height, float density, Color inner, Color outer) { mem.putInt(0, width); mem.putInt(8, height); mem.putFloat(16, density); inner.put(24); outer.put(32); Native.call(245, 0); return new Image().get(0); }
    /** Generate image: checked */
    public static Image GenImageChecked(int width, int height, int checksX, int checksY, Color col1, Color col2) { mem.putInt(0, width); mem.putInt(8, height); mem.putInt(16, checksX); mem.putInt(24, checksY); col1.put(32); col2.put(40); Native.call(246, 0); return new Image().get(0); }
    /** Generate image: white noise */
    public static Image GenImageWhiteNoise(int width, int height, float factor) { mem.putInt(0, width); mem.putInt(8, height); mem.putFloat(16, factor); Native.call(247, 0); return new Image().get(0); }
    /** Generate image: perlin noise */
    public static Image GenImagePerlinNoise(int width, int height, int offsetX, int offsetY, float scale) { mem.putInt(0, width); mem.putInt(8, height); mem.putInt(16, offsetX); mem.putInt(24, offsetY); mem.putFloat(32, scale); Native.call(248, 0); return new Image().get(0); }
    /** Generate image: cellular algorithm, bigger tileSize means bigger cells */
    public static Image GenImageCellular(int width, int height, int tileSize) { mem.putInt(0, width); mem.putInt(8, height); mem.putInt(16, tileSize); Native.call(249, 0); return new Image().get(0); }
    /** Generate image: grayscale image from text data */
    public static Image GenImageText(int width, int height, String text) { mem.putInt(0, width); mem.putInt(8, height); int at = 32; mem.putInt(16, at); at = text(at, text); Native.call(250, 0); return new Image().get(0); }
    /** Create an image duplicate (useful for transformations) */
    public static Image ImageCopy(Image image) { image.put(0); Native.call(251, 0); return new Image().get(0); }
    /** Create an image from another image piece */
    public static Image ImageFromImage(Image image, Rectangle rec) { image.put(0); rec.put(24); Native.call(252, 0); return new Image().get(0); }
    /** Create an image from a selected channel of another image (GRAYSCALE) */
    public static Image ImageFromChannel(Image image, int selectedChannel) { image.put(0); mem.putInt(24, selectedChannel); Native.call(253, 0); return new Image().get(0); }
    /** Create an image from text (default font) */
    public static Image ImageText(String text, int fontSize, Color color) { mem.putInt(0, fontSize); color.put(8); int at = 32; mem.putInt(16, at); at = text(at, text); Native.call(254, 0); return new Image().get(0); }
    /** Create an image from text (custom sprite font) */
    public static Image ImageTextEx(Font font, String text, float fontSize, float spacing, Color tint) { font.put(0); mem.putFloat(48, fontSize); mem.putFloat(56, spacing); tint.put(64); int at = 80; mem.putInt(72, at); at = text(at, text); Native.call(255, 0); return new Image().get(0); }
    /** Convert image data to desired format */
    public static void ImageFormat(Image image, int newFormat) { image.put(0); mem.putInt(24, newFormat); Native.call(256, 0); image.get(0); }
    /** Convert image to POT (power-of-two) */
    public static void ImageToPOT(Image image, Color fill) { image.put(0); fill.put(24); Native.call(257, 0); image.get(0); }
    /** Crop an image to a defined rectangle */
    public static void ImageCrop(Image image, Rectangle crop) { image.put(0); crop.put(24); Native.call(258, 0); image.get(0); }
    /** Crop image depending on alpha value */
    public static void ImageAlphaCrop(Image image, float threshold) { image.put(0); mem.putFloat(24, threshold); Native.call(259, 0); image.get(0); }
    /** Clear alpha channel to desired color */
    public static void ImageAlphaClear(Image image, Color color, float threshold) { image.put(0); color.put(24); mem.putFloat(32, threshold); Native.call(260, 0); image.get(0); }
    /** Apply alpha mask to image */
    public static void ImageAlphaMask(Image image, Image alphaMask) { image.put(0); alphaMask.put(24); Native.call(261, 0); image.get(0); }
    /** Premultiply alpha channel */
    public static void ImageAlphaPremultiply(Image image) { image.put(0); Native.call(262, 0); image.get(0); }
    /** Apply Gaussian blur using a box blur approximation */
    public static void ImageBlurGaussian(Image image, int blurSize) { image.put(0); mem.putInt(24, blurSize); Native.call(263, 0); image.get(0); }
    /** Apply custom square convolution kernel to image */
    public static void ImageKernelConvolution(Image image, float[] kernel, int kernelSize) { image.put(0); mem.putInt(24, kernelSize); int at = 48; mem.putInt(32, at); for (int i = 0; i < kernel.length; i++) mem.putFloat(at + i * 4, kernel[i]); at = (at + kernel.length * 4 + 15) & ~15; Native.call(264, 0); image.get(0); }
    /** Resize image (Bicubic scaling algorithm) */
    public static void ImageResize(Image image, int newWidth, int newHeight) { image.put(0); mem.putInt(24, newWidth); mem.putInt(32, newHeight); Native.call(265, 0); image.get(0); }
    /** Resize image (Nearest-Neighbor scaling algorithm) */
    public static void ImageResizeNN(Image image, int newWidth, int newHeight) { image.put(0); mem.putInt(24, newWidth); mem.putInt(32, newHeight); Native.call(266, 0); image.get(0); }
    /** Resize canvas and fill with color */
    public static void ImageResizeCanvas(Image image, int newWidth, int newHeight, int offsetX, int offsetY, Color fill) { image.put(0); mem.putInt(24, newWidth); mem.putInt(32, newHeight); mem.putInt(40, offsetX); mem.putInt(48, offsetY); fill.put(56); Native.call(267, 0); image.get(0); }
    /** Compute all mipmap levels for a provided image */
    public static void ImageMipmaps(Image image) { image.put(0); Native.call(268, 0); image.get(0); }
    /** Dither image data to 16bpp or lower (Floyd-Steinberg dithering) */
    public static void ImageDither(Image image, int rBpp, int gBpp, int bBpp, int aBpp) { image.put(0); mem.putInt(24, rBpp); mem.putInt(32, gBpp); mem.putInt(40, bBpp); mem.putInt(48, aBpp); Native.call(269, 0); image.get(0); }
    /** Flip image vertically */
    public static void ImageFlipVertical(Image image) { image.put(0); Native.call(270, 0); image.get(0); }
    /** Flip image horizontally */
    public static void ImageFlipHorizontal(Image image) { image.put(0); Native.call(271, 0); image.get(0); }
    /** Rotate image by input angle in degrees (-359 to 359) */
    public static void ImageRotate(Image image, int degrees) { image.put(0); mem.putInt(24, degrees); Native.call(272, 0); image.get(0); }
    /** Rotate image clockwise 90deg */
    public static void ImageRotateCW(Image image) { image.put(0); Native.call(273, 0); image.get(0); }
    /** Rotate image counter-clockwise 90deg */
    public static void ImageRotateCCW(Image image) { image.put(0); Native.call(274, 0); image.get(0); }
    /** Modify image color: tint */
    public static void ImageColorTint(Image image, Color color) { image.put(0); color.put(24); Native.call(275, 0); image.get(0); }
    /** Modify image color: invert */
    public static void ImageColorInvert(Image image) { image.put(0); Native.call(276, 0); image.get(0); }
    /** Modify image color: grayscale */
    public static void ImageColorGrayscale(Image image) { image.put(0); Native.call(277, 0); image.get(0); }
    /** Modify image color: contrast (-100 to 100) */
    public static void ImageColorContrast(Image image, float contrast) { image.put(0); mem.putFloat(24, contrast); Native.call(278, 0); image.get(0); }
    /** Modify image color: brightness (-255 to 255) */
    public static void ImageColorBrightness(Image image, int brightness) { image.put(0); mem.putInt(24, brightness); Native.call(279, 0); image.get(0); }
    /** Modify image color: replace color */
    public static void ImageColorReplace(Image image, Color color, Color replace) { image.put(0); color.put(24); replace.put(32); Native.call(280, 0); image.get(0); }
    /** Get image alpha border rectangle */
    public static Rectangle GetImageAlphaBorder(Image image, float threshold) { image.put(0); mem.putFloat(24, threshold); Native.call(281, 0); return new Rectangle().get(0); }
    /** Get image pixel color at (x, y) position */
    public static Color GetImageColor(Image image, int x, int y) { image.put(0); mem.putInt(24, x); mem.putInt(32, y); Native.call(282, 0); return new Color().get(0); }
    /** Clear image background with given color */
    public static void ImageClearBackground(Image dst, Color color) { dst.put(0); color.put(24); Native.call(283, 0); dst.get(0); }
    /** Draw pixel within an image */
    public static void ImageDrawPixel(Image dst, int posX, int posY, Color color) { dst.put(0); mem.putInt(24, posX); mem.putInt(32, posY); color.put(40); Native.call(284, 0); dst.get(0); }
    /** Draw pixel within an image (Vector version) */
    public static void ImageDrawPixelV(Image dst, Vector2 position, Color color) { dst.put(0); position.put(24); color.put(32); Native.call(285, 0); dst.get(0); }
    /** Draw line within an image */
    public static void ImageDrawLine(Image dst, int startPosX, int startPosY, int endPosX, int endPosY, Color color) { dst.put(0); mem.putInt(24, startPosX); mem.putInt(32, startPosY); mem.putInt(40, endPosX); mem.putInt(48, endPosY); color.put(56); Native.call(286, 0); dst.get(0); }
    /** Draw line within an image (Vector version) */
    public static void ImageDrawLineV(Image dst, Vector2 start, Vector2 end_, Color color) { dst.put(0); start.put(24); end_.put(32); color.put(40); Native.call(287, 0); dst.get(0); }
    /** Draw a line defining thickness within an image */
    public static void ImageDrawLineEx(Image dst, Vector2 start, Vector2 end_, int thick, Color color) { dst.put(0); start.put(24); end_.put(32); mem.putInt(40, thick); color.put(48); Native.call(288, 0); dst.get(0); }
    /** Draw a filled circle within an image */
    public static void ImageDrawCircle(Image dst, int centerX, int centerY, int radius, Color color) { dst.put(0); mem.putInt(24, centerX); mem.putInt(32, centerY); mem.putInt(40, radius); color.put(48); Native.call(289, 0); dst.get(0); }
    /** Draw a filled circle within an image (Vector version) */
    public static void ImageDrawCircleV(Image dst, Vector2 center, int radius, Color color) { dst.put(0); center.put(24); mem.putInt(32, radius); color.put(40); Native.call(290, 0); dst.get(0); }
    /** Draw circle outline within an image */
    public static void ImageDrawCircleLines(Image dst, int centerX, int centerY, int radius, Color color) { dst.put(0); mem.putInt(24, centerX); mem.putInt(32, centerY); mem.putInt(40, radius); color.put(48); Native.call(291, 0); dst.get(0); }
    /** Draw circle outline within an image (Vector version) */
    public static void ImageDrawCircleLinesV(Image dst, Vector2 center, int radius, Color color) { dst.put(0); center.put(24); mem.putInt(32, radius); color.put(40); Native.call(292, 0); dst.get(0); }
    /** Draw rectangle within an image */
    public static void ImageDrawRectangle(Image dst, int posX, int posY, int width, int height, Color color) { dst.put(0); mem.putInt(24, posX); mem.putInt(32, posY); mem.putInt(40, width); mem.putInt(48, height); color.put(56); Native.call(293, 0); dst.get(0); }
    /** Draw rectangle within an image (Vector version) */
    public static void ImageDrawRectangleV(Image dst, Vector2 position, Vector2 size, Color color) { dst.put(0); position.put(24); size.put(32); color.put(40); Native.call(294, 0); dst.get(0); }
    /** Draw rectangle within an image */
    public static void ImageDrawRectangleRec(Image dst, Rectangle rec, Color color) { dst.put(0); rec.put(24); color.put(40); Native.call(295, 0); dst.get(0); }
    /** Draw rectangle lines within an image */
    public static void ImageDrawRectangleLines(Image dst, Rectangle rec, int thick, Color color) { dst.put(0); rec.put(24); mem.putInt(40, thick); color.put(48); Native.call(296, 0); dst.get(0); }
    /** Draw triangle within an image */
    public static void ImageDrawTriangle(Image dst, Vector2 v1, Vector2 v2, Vector2 v3, Color color) { dst.put(0); v1.put(24); v2.put(32); v3.put(40); color.put(48); Native.call(297, 0); dst.get(0); }
    /** Draw triangle with interpolated colors within an image */
    public static void ImageDrawTriangleEx(Image dst, Vector2 v1, Vector2 v2, Vector2 v3, Color c1, Color c2, Color c3) { dst.put(0); v1.put(24); v2.put(32); v3.put(40); c1.put(48); c2.put(56); c3.put(64); Native.call(298, 0); dst.get(0); }
    /** Draw triangle outline within an image */
    public static void ImageDrawTriangleLines(Image dst, Vector2 v1, Vector2 v2, Vector2 v3, Color color) { dst.put(0); v1.put(24); v2.put(32); v3.put(40); color.put(48); Native.call(299, 0); dst.get(0); }
    /** Draw a triangle fan defined by points within an image (first vertex is the center) */
    public static void ImageDrawTriangleFan(Image dst, Vector2[] points, int pointCount, Color color) { dst.put(0); mem.putInt(24, pointCount); color.put(32); int at = 48; mem.putInt(40, at); for (int i = 0; i < points.length; i++) points[i].put(at + i * 8); at = (at + points.length * 8 + 15) & ~15; Native.call(300, 0); dst.get(0); }
    /** Draw a triangle strip defined by points within an image */
    public static void ImageDrawTriangleStrip(Image dst, Vector2[] points, int pointCount, Color color) { dst.put(0); mem.putInt(24, pointCount); color.put(32); int at = 48; mem.putInt(40, at); for (int i = 0; i < points.length; i++) points[i].put(at + i * 8); at = (at + points.length * 8 + 15) & ~15; Native.call(301, 0); dst.get(0); }
    /** Draw a source image within a destination image (tint applied to source) */
    public static void ImageDraw(Image dst, Image src, Rectangle srcRec, Rectangle dstRec, Color tint) { dst.put(0); src.put(24); srcRec.put(48); dstRec.put(64); tint.put(80); Native.call(302, 0); dst.get(0); }
    /** Draw text (using default font) within an image (destination) */
    public static void ImageDrawText(Image dst, String text, int posX, int posY, int fontSize, Color color) { dst.put(0); mem.putInt(24, posX); mem.putInt(32, posY); mem.putInt(40, fontSize); color.put(48); int at = 64; mem.putInt(56, at); at = text(at, text); Native.call(303, 0); dst.get(0); }
    /** Draw text (custom sprite font) within an image (destination) */
    public static void ImageDrawTextEx(Image dst, Font font, String text, Vector2 position, float fontSize, float spacing, Color tint) { dst.put(0); font.put(24); position.put(72); mem.putFloat(80, fontSize); mem.putFloat(88, spacing); tint.put(96); int at = 112; mem.putInt(104, at); at = text(at, text); Native.call(304, 0); dst.get(0); }
    /** Load texture from file into GPU memory (VRAM) */
    public static Texture LoadTexture(String fileName) { int at = 16; mem.putInt(0, at); at = text(at, fileName); Native.call(305, 0); return new Texture().get(0); }
    /** Load texture from image data */
    public static Texture LoadTextureFromImage(Image image) { image.put(0); Native.call(306, 0); return new Texture().get(0); }
    /** Load cubemap from image, multiple image cubemap layouts supported */
    public static Texture LoadTextureCubemap(Image image, int layout) { image.put(0); mem.putInt(24, layout); Native.call(307, 0); return new Texture().get(0); }
    /** Load texture for rendering (framebuffer) */
    public static RenderTexture LoadRenderTexture(int width, int height) { mem.putInt(0, width); mem.putInt(8, height); Native.call(308, 0); return new RenderTexture().get(0); }
    /** Check if a texture is valid (loaded in GPU) */
    public static boolean IsTextureValid(Texture texture) { texture.put(0); Native.call(309, 0); return mem.get(0) != 0; }
    /** Unload texture from GPU memory (VRAM) */
    public static void UnloadTexture(Texture texture) { texture.put(0); Native.call(310, 0); }
    /** Check if a render texture is valid (loaded in GPU) */
    public static boolean IsRenderTextureValid(RenderTexture target) { target.put(0); Native.call(311, 0); return mem.get(0) != 0; }
    /** Unload render texture from GPU memory (VRAM) */
    public static void UnloadRenderTexture(RenderTexture target) { target.put(0); Native.call(312, 0); }
    /** Update GPU texture with new data */
    public static void UpdateTexture(Texture texture, float[] pixels) { texture.put(0); int at = 32; mem.putInt(24, at); for (int i = 0; i < pixels.length; i++) mem.putFloat(at + i * 4, pixels[i]); at = (at + pixels.length * 4 + 15) & ~15; Native.call(313, 0); }
    /** Update GPU texture rectangle with new data */
    public static void UpdateTextureRec(Texture texture, Rectangle rec, float[] pixels) { texture.put(0); rec.put(24); int at = 48; mem.putInt(40, at); for (int i = 0; i < pixels.length; i++) mem.putFloat(at + i * 4, pixels[i]); at = (at + pixels.length * 4 + 15) & ~15; Native.call(314, 0); }
    /** Generate GPU mipmaps for a texture */
    public static void GenTextureMipmaps(Texture texture) { texture.put(0); Native.call(315, 0); texture.get(0); }
    /** Set texture scaling filter mode */
    public static void SetTextureFilter(Texture texture, int filter) { texture.put(0); mem.putInt(24, filter); Native.call(316, 0); }
    /** Set texture wrapping mode */
    public static void SetTextureWrap(Texture texture, int wrap) { texture.put(0); mem.putInt(24, wrap); Native.call(317, 0); }
    /** Draw a Texture2D */
    public static void DrawTexture(Texture texture, int posX, int posY, Color tint) { texture.put(0); mem.putInt(24, posX); mem.putInt(32, posY); tint.put(40); Native.call(318, 0); }
    /** Draw a Texture2D with position defined as Vector2 */
    public static void DrawTextureV(Texture texture, Vector2 position, Color tint) { texture.put(0); position.put(24); tint.put(32); Native.call(319, 0); }
    /** Draw a Texture2D with extended parameters */
    public static void DrawTextureEx(Texture texture, Vector2 position, float rotation, float scale, Color tint) { texture.put(0); position.put(24); mem.putFloat(32, rotation); mem.putFloat(40, scale); tint.put(48); Native.call(320, 0); }
    /** Draw a part of a texture defined by a rectangle */
    public static void DrawTextureRec(Texture texture, Rectangle source, Vector2 position, Color tint) { texture.put(0); source.put(24); position.put(40); tint.put(48); Native.call(321, 0); }
    /** Draw a part of a texture defined by a rectangle with 'pro' parameters */
    public static void DrawTexturePro(Texture texture, Rectangle source, Rectangle dest, Vector2 origin, float rotation, Color tint) { texture.put(0); source.put(24); dest.put(40); origin.put(56); mem.putFloat(64, rotation); tint.put(72); Native.call(322, 0); }
    /** Draws a texture (or part of it) that stretches or shrinks nicely */
    public static void DrawTextureNPatch(Texture texture, NPatchInfo nPatchInfo, Rectangle dest, Vector2 origin, float rotation, Color tint) { texture.put(0); nPatchInfo.put(24); dest.put(64); origin.put(80); mem.putFloat(88, rotation); tint.put(96); Native.call(323, 0); }
    /** Check if two colors are equal */
    public static boolean ColorIsEqual(Color col1, Color col2) { col1.put(0); col2.put(8); Native.call(324, 0); return mem.get(0) != 0; }
    /** Get color with alpha applied, alpha goes from 0.0f to 1.0f */
    public static Color Fade(Color color, float alpha) { color.put(0); mem.putFloat(8, alpha); Native.call(325, 0); return new Color().get(0); }
    /** Get hexadecimal value for a Color (0xRRGGBBAA) */
    public static int ColorToInt(Color color) { color.put(0); Native.call(326, 0); return mem.getInt(0); }
    /** Get Color normalized as float [0..1] */
    public static Vector4 ColorNormalize(Color color) { color.put(0); Native.call(327, 0); return new Vector4().get(0); }
    /** Get Color from normalized values [0..1] */
    public static Color ColorFromNormalized(Vector4 normalized) { normalized.put(0); Native.call(328, 0); return new Color().get(0); }
    /** Get HSV values for a Color, hue [0..360], saturation/value [0..1] */
    public static Vector3 ColorToHSV(Color color) { color.put(0); Native.call(329, 0); return new Vector3().get(0); }
    /** Get a Color from HSV values, hue [0..360], saturation/value [0..1] */
    public static Color ColorFromHSV(float hue, float saturation, float value) { mem.putFloat(0, hue); mem.putFloat(8, saturation); mem.putFloat(16, value); Native.call(330, 0); return new Color().get(0); }
    /** Get color multiplied with another color */
    public static Color ColorTint(Color color, Color tint) { color.put(0); tint.put(8); Native.call(331, 0); return new Color().get(0); }
    /** Get color with brightness correction, brightness factor goes from -1.0f to 1.0f */
    public static Color ColorBrightness(Color color, float factor) { color.put(0); mem.putFloat(8, factor); Native.call(332, 0); return new Color().get(0); }
    /** Get color with contrast correction, contrast values between -1.0f and 1.0f */
    public static Color ColorContrast(Color color, float contrast) { color.put(0); mem.putFloat(8, contrast); Native.call(333, 0); return new Color().get(0); }
    /** Get color with alpha applied, alpha goes from 0.0f to 1.0f */
    public static Color ColorAlpha(Color color, float alpha) { color.put(0); mem.putFloat(8, alpha); Native.call(334, 0); return new Color().get(0); }
    /** Get src alpha-blended into dst color with tint */
    public static Color ColorAlphaBlend(Color dst, Color src, Color tint) { dst.put(0); src.put(8); tint.put(16); Native.call(335, 0); return new Color().get(0); }
    /** Get color lerp interpolation between two colors, factor [0.0f..1.0f] */
    public static Color ColorLerp(Color color1, Color color2, float factor) { color1.put(0); color2.put(8); mem.putFloat(16, factor); Native.call(336, 0); return new Color().get(0); }
    /** Get Color structure from hexadecimal value */
    public static Color GetColor(int hexValue) { mem.putInt(0, hexValue); Native.call(337, 0); return new Color().get(0); }
    /** Get pixel data size in bytes for certain format */
    public static int GetPixelDataSize(int width, int height, int format) { mem.putInt(0, width); mem.putInt(8, height); mem.putInt(16, format); Native.call(338, 0); return mem.getInt(0); }
    /** Get the default Font */
    public static Font GetFontDefault() { Native.call(339, 0); return new Font().get(0); }
    /** Load font from file into GPU memory (VRAM) */
    public static Font LoadFont(String fileName) { int at = 16; mem.putInt(0, at); at = text(at, fileName); Native.call(340, 0); return new Font().get(0); }
    /** Load font from file with extended parameters, use NULL for codepoints and 0 for codepointCount to load the default character set, font size is provided in pixels height */
    public static Font LoadFontEx(String fileName, int fontSize, int[] codepoints, int codepointCount) { mem.putInt(0, fontSize); mem.putInt(8, codepointCount); int at = 32; mem.putInt(16, at); at = text(at, fileName); mem.putInt(24, at); for (int i = 0; i < codepoints.length; i++) mem.putInt(at + i * 4, codepoints[i]); at = (at + codepoints.length * 4 + 15) & ~15; Native.call(341, 0); return new Font().get(0); }
    /** Load font from Image (XNA style) */
    public static Font LoadFontFromImage(Image image, Color key, int firstChar) { image.put(0); key.put(24); mem.putInt(32, firstChar); Native.call(342, 0); return new Font().get(0); }
    /** Load font from memory buffer, fileType refers to extension: i.e. '.ttf' */
    public static Font LoadFontFromMemory(String fileType, float[] fileData, int dataSize, int fontSize, int[] codepoints, int codepointCount) { mem.putInt(0, dataSize); mem.putInt(8, fontSize); mem.putInt(16, codepointCount); int at = 48; mem.putInt(24, at); at = text(at, fileType); mem.putInt(32, at); for (int i = 0; i < fileData.length; i++) mem.putFloat(at + i * 4, fileData[i]); at = (at + fileData.length * 4 + 15) & ~15; mem.putInt(40, at); for (int i = 0; i < codepoints.length; i++) mem.putInt(at + i * 4, codepoints[i]); at = (at + codepoints.length * 4 + 15) & ~15; Native.call(343, 0); return new Font().get(0); }
    /** Check if a font is valid (font data loaded, WARNING: GPU texture not checked) */
    public static boolean IsFontValid(Font font) { font.put(0); Native.call(344, 0); return mem.get(0) != 0; }
    /** Unload font from GPU memory (VRAM) */
    public static void UnloadFont(Font font) { font.put(0); Native.call(345, 0); }
    /** Export font as code file, returns true on success */
    public static boolean ExportFontAsCode(Font font, String fileName) { font.put(0); int at = 64; mem.putInt(48, at); at = text(at, fileName); Native.call(346, 0); return mem.get(0) != 0; }
    /** Draw current FPS */
    public static void DrawFPS(int posX, int posY) { mem.putInt(0, posX); mem.putInt(8, posY); Native.call(347, 0); }
    /** Draw text (using default font) */
    public static void DrawText(String text, int posX, int posY, int fontSize, Color color) { mem.putInt(0, posX); mem.putInt(8, posY); mem.putInt(16, fontSize); color.put(24); int at = 48; mem.putInt(32, at); at = text(at, text); Native.call(348, 0); }
    /** Draw text using font and additional parameters */
    public static void DrawTextEx(Font font, String text, Vector2 position, float fontSize, float spacing, Color tint) { font.put(0); position.put(48); mem.putFloat(56, fontSize); mem.putFloat(64, spacing); tint.put(72); int at = 96; mem.putInt(80, at); at = text(at, text); Native.call(349, 0); }
    /** Draw text using Font and pro parameters (rotation) */
    public static void DrawTextPro(Font font, String text, Vector2 position, Vector2 origin, float rotation, float fontSize, float spacing, Color tint) { font.put(0); position.put(48); origin.put(56); mem.putFloat(64, rotation); mem.putFloat(72, fontSize); mem.putFloat(80, spacing); tint.put(88); int at = 112; mem.putInt(96, at); at = text(at, text); Native.call(350, 0); }
    /** Draw one character (codepoint) */
    public static void DrawTextCodepoint(Font font, int codepoint, Vector2 position, float fontSize, Color tint) { font.put(0); mem.putInt(48, codepoint); position.put(56); mem.putFloat(64, fontSize); tint.put(72); Native.call(351, 0); }
    /** Draw multiple character (codepoint) */
    public static void DrawTextCodepoints(Font font, int[] codepoints, int codepointCount, Vector2 position, float fontSize, float spacing, Color tint) { font.put(0); mem.putInt(48, codepointCount); position.put(56); mem.putFloat(64, fontSize); mem.putFloat(72, spacing); tint.put(80); int at = 96; mem.putInt(88, at); for (int i = 0; i < codepoints.length; i++) mem.putInt(at + i * 4, codepoints[i]); at = (at + codepoints.length * 4 + 15) & ~15; Native.call(352, 0); }
    /** Set vertical line spacing when drawing with line-breaks */
    public static void SetTextLineSpacing(int spacing) { mem.putInt(0, spacing); Native.call(353, 0); }
    /** Measure string width for default font */
    public static int MeasureText(String text, int fontSize) { mem.putInt(0, fontSize); int at = 16; mem.putInt(8, at); at = text(at, text); Native.call(354, 0); return mem.getInt(0); }
    /** Measure string size for Font */
    public static Vector2 MeasureTextEx(Font font, String text, float fontSize, float spacing) { font.put(0); mem.putFloat(48, fontSize); mem.putFloat(56, spacing); int at = 80; mem.putInt(64, at); at = text(at, text); Native.call(355, 0); return new Vector2().get(0); }
    /** Get glyph index position in font for a codepoint (unicode character), fallback to '?' if not found */
    public static int GetGlyphIndex(Font font, int codepoint) { font.put(0); mem.putInt(48, codepoint); Native.call(356, 0); return mem.getInt(0); }
    /** Get glyph rectangle in font atlas for a codepoint (unicode character), fallback to '?' if not found */
    public static Rectangle GetGlyphAtlasRec(Font font, int codepoint) { font.put(0); mem.putInt(48, codepoint); Native.call(357, 0); return new Rectangle().get(0); }
    /** Get total number of codepoints in a UTF-8 encoded string */
    public static int GetCodepointCount(String text) { int at = 16; mem.putInt(0, at); at = text(at, text); Native.call(358, 0); return mem.getInt(0); }
    /** Get next codepoint in a UTF-8 encoded string, 0x3f('?') is returned on failure */
    public static int GetCodepoint(String text, int[] codepointSize) { int at = 16; mem.putInt(0, at); at = text(at, text); mem.putInt(8, at); int codepointSizeAt = at; for (int i = 0; i < codepointSize.length; i++) mem.putInt(at + i * 4, codepointSize[i]); at = (at + codepointSize.length * 4 + 15) & ~15; Native.call(359, 0); for (int i = 0; i < codepointSize.length; i++) codepointSize[i] = mem.getInt(codepointSizeAt + i * 4); return mem.getInt(1048000); }
    /** Get next codepoint in a UTF-8 encoded string, 0x3f('?') is returned on failure */
    public static int GetCodepointNext(String text, int[] codepointSize) { int at = 16; mem.putInt(0, at); at = text(at, text); mem.putInt(8, at); int codepointSizeAt = at; for (int i = 0; i < codepointSize.length; i++) mem.putInt(at + i * 4, codepointSize[i]); at = (at + codepointSize.length * 4 + 15) & ~15; Native.call(360, 0); for (int i = 0; i < codepointSize.length; i++) codepointSize[i] = mem.getInt(codepointSizeAt + i * 4); return mem.getInt(1048000); }
    /** Get previous codepoint in a UTF-8 encoded string, 0x3f('?') is returned on failure */
    public static int GetCodepointPrevious(String text, int[] codepointSize) { int at = 16; mem.putInt(0, at); at = text(at, text); mem.putInt(8, at); int codepointSizeAt = at; for (int i = 0; i < codepointSize.length; i++) mem.putInt(at + i * 4, codepointSize[i]); at = (at + codepointSize.length * 4 + 15) & ~15; Native.call(361, 0); for (int i = 0; i < codepointSize.length; i++) codepointSize[i] = mem.getInt(codepointSizeAt + i * 4); return mem.getInt(1048000); }
    /** Encode one codepoint into UTF-8 byte array (array length returned as parameter) */
    public static String CodepointToUTF8(int codepoint, int[] utf8Size) { mem.putInt(0, codepoint); int at = 16; mem.putInt(8, at); int utf8SizeAt = at; for (int i = 0; i < utf8Size.length; i++) mem.putInt(at + i * 4, utf8Size[i]); at = (at + utf8Size.length * 4 + 15) & ~15; Native.call(362, 0); for (int i = 0; i < utf8Size.length; i++) utf8Size[i] = mem.getInt(utf8SizeAt + i * 4); return text(); }
    /** Check if two text string are equal */
    public static boolean TextIsEqual(String text1, String text2) { int at = 16; mem.putInt(0, at); at = text(at, text1); mem.putInt(8, at); at = text(at, text2); Native.call(363, 0); return mem.get(0) != 0; }
    /** Get text length, checks for '\0' ending */
    public static int TextLength(String text) { int at = 16; mem.putInt(0, at); at = text(at, text); Native.call(364, 0); return mem.getInt(0); }
    /** Get a piece of a text string */
    public static String TextSubtext(String text, int position, int length) { mem.putInt(0, position); mem.putInt(8, length); int at = 32; mem.putInt(16, at); at = text(at, text); Native.call(365, 0); return text(); }
    /** Find first text occurrence within a string */
    public static int TextFindIndex(String text, String find) { int at = 16; mem.putInt(0, at); at = text(at, text); mem.putInt(8, at); at = text(at, find); Native.call(366, 0); return mem.getInt(0); }
    /** Get upper case version of provided string */
    public static String TextToUpper(String text) { int at = 16; mem.putInt(0, at); at = text(at, text); Native.call(367, 0); return text(); }
    /** Get lower case version of provided string */
    public static String TextToLower(String text) { int at = 16; mem.putInt(0, at); at = text(at, text); Native.call(368, 0); return text(); }
    /** Get Pascal case notation version of provided string */
    public static String TextToPascal(String text) { int at = 16; mem.putInt(0, at); at = text(at, text); Native.call(369, 0); return text(); }
    /** Get Snake case notation version of provided string */
    public static String TextToSnake(String text) { int at = 16; mem.putInt(0, at); at = text(at, text); Native.call(370, 0); return text(); }
    /** Get Camel case notation version of provided string */
    public static String TextToCamel(String text) { int at = 16; mem.putInt(0, at); at = text(at, text); Native.call(371, 0); return text(); }
    /** Get integer value from text (negative values not supported) */
    public static int TextToInteger(String text) { int at = 16; mem.putInt(0, at); at = text(at, text); Native.call(372, 0); return mem.getInt(0); }
    /** Get float value from text (negative values not supported) */
    public static float TextToFloat(String text) { int at = 16; mem.putInt(0, at); at = text(at, text); Native.call(373, 0); return mem.getFloat(0); }
    /** Draw a line in 3D world space */
    public static void DrawLine3D(Vector3 startPos, Vector3 endPos, Color color) { startPos.put(0); endPos.put(16); color.put(32); Native.call(374, 0); }
    /** Draw a point in 3D space, actually a small line */
    public static void DrawPoint3D(Vector3 position, Color color) { position.put(0); color.put(16); Native.call(375, 0); }
    /** Draw a circle in 3D world space */
    public static void DrawCircle3D(Vector3 center, float radius, Vector3 rotationAxis, float rotationAngle, Color color) { center.put(0); mem.putFloat(16, radius); rotationAxis.put(24); mem.putFloat(40, rotationAngle); color.put(48); Native.call(376, 0); }
    /** Draw a color-filled triangle (vertex in counter-clockwise order!) */
    public static void DrawTriangle3D(Vector3 v1, Vector3 v2, Vector3 v3, Color color) { v1.put(0); v2.put(16); v3.put(32); color.put(48); Native.call(377, 0); }
    /** Draw a triangle strip defined by points */
    public static void DrawTriangleStrip3D(Vector3[] points, int pointCount, Color color) { mem.putInt(0, pointCount); color.put(8); int at = 32; mem.putInt(16, at); for (int i = 0; i < points.length; i++) points[i].put(at + i * 12); at = (at + points.length * 12 + 15) & ~15; Native.call(378, 0); }
    /** Draw cube */
    public static void DrawCube(Vector3 position, float width, float height, float length, Color color) { position.put(0); mem.putFloat(16, width); mem.putFloat(24, height); mem.putFloat(32, length); color.put(40); Native.call(379, 0); }
    /** Draw cube (Vector version) */
    public static void DrawCubeV(Vector3 position, Vector3 size, Color color) { position.put(0); size.put(16); color.put(32); Native.call(380, 0); }
    /** Draw cube wires */
    public static void DrawCubeWires(Vector3 position, float width, float height, float length, Color color) { position.put(0); mem.putFloat(16, width); mem.putFloat(24, height); mem.putFloat(32, length); color.put(40); Native.call(381, 0); }
    /** Draw cube wires (Vector version) */
    public static void DrawCubeWiresV(Vector3 position, Vector3 size, Color color) { position.put(0); size.put(16); color.put(32); Native.call(382, 0); }
    /** Draw sphere */
    public static void DrawSphere(Vector3 centerPos, float radius, Color color) { centerPos.put(0); mem.putFloat(16, radius); color.put(24); Native.call(383, 0); }
    /** Draw sphere with extended parameters */
    public static void DrawSphereEx(Vector3 centerPos, float radius, int rings, int slices, Color color) { centerPos.put(0); mem.putFloat(16, radius); mem.putInt(24, rings); mem.putInt(32, slices); color.put(40); Native.call(384, 0); }
    /** Draw sphere wires */
    public static void DrawSphereWires(Vector3 centerPos, float radius, int rings, int slices, Color color) { centerPos.put(0); mem.putFloat(16, radius); mem.putInt(24, rings); mem.putInt(32, slices); color.put(40); Native.call(385, 0); }
    /** Draw a cylinder/cone */
    public static void DrawCylinder(Vector3 position, float radiusTop, float radiusBottom, float height, int slices, Color color) { position.put(0); mem.putFloat(16, radiusTop); mem.putFloat(24, radiusBottom); mem.putFloat(32, height); mem.putInt(40, slices); color.put(48); Native.call(386, 0); }
    /** Draw a cylinder with base at startPos and top at endPos */
    public static void DrawCylinderEx(Vector3 startPos, Vector3 endPos, float startRadius, float endRadius, int sides, Color color) { startPos.put(0); endPos.put(16); mem.putFloat(32, startRadius); mem.putFloat(40, endRadius); mem.putInt(48, sides); color.put(56); Native.call(387, 0); }
    /** Draw a cylinder/cone wires */
    public static void DrawCylinderWires(Vector3 position, float radiusTop, float radiusBottom, float height, int slices, Color color) { position.put(0); mem.putFloat(16, radiusTop); mem.putFloat(24, radiusBottom); mem.putFloat(32, height); mem.putInt(40, slices); color.put(48); Native.call(388, 0); }
    /** Draw a cylinder wires with base at startPos and top at endPos */
    public static void DrawCylinderWiresEx(Vector3 startPos, Vector3 endPos, float startRadius, float endRadius, int sides, Color color) { startPos.put(0); endPos.put(16); mem.putFloat(32, startRadius); mem.putFloat(40, endRadius); mem.putInt(48, sides); color.put(56); Native.call(389, 0); }
    /** Draw a capsule with the center of its sphere caps at startPos and endPos */
    public static void DrawCapsule(Vector3 startPos, Vector3 endPos, float radius, int slices, int rings, Color color) { startPos.put(0); endPos.put(16); mem.putFloat(32, radius); mem.putInt(40, slices); mem.putInt(48, rings); color.put(56); Native.call(390, 0); }
    /** Draw capsule wireframe with the center of its sphere caps at startPos and endPos */
    public static void DrawCapsuleWires(Vector3 startPos, Vector3 endPos, float radius, int slices, int rings, Color color) { startPos.put(0); endPos.put(16); mem.putFloat(32, radius); mem.putInt(40, slices); mem.putInt(48, rings); color.put(56); Native.call(391, 0); }
    /** Draw a plane XZ */
    public static void DrawPlane(Vector3 centerPos, Vector2 size, Color color) { centerPos.put(0); size.put(16); color.put(24); Native.call(392, 0); }
    /** Draw a ray line */
    public static void DrawRay(Ray ray, Color color) { ray.put(0); color.put(24); Native.call(393, 0); }
    /** Draw a grid (centered at (0, 0, 0)) */
    public static void DrawGrid(int slices, float spacing) { mem.putInt(0, slices); mem.putFloat(8, spacing); Native.call(394, 0); }
    /** Load model from files (meshes and materials) */
    public static Model LoadModel(String fileName) { int at = 16; mem.putInt(0, at); at = text(at, fileName); Native.call(395, 0); return new Model().get(0); }
    /** Load model from generated mesh (default material) */
    public static Model LoadModelFromMesh(Mesh mesh) { mesh.put(0); Native.call(396, 0); return new Model().get(0); }
    /** Check if a model is valid (loaded in GPU, VAO/VBOs) */
    public static boolean IsModelValid(Model model) { model.put(0); Native.call(397, 0); return mem.get(0) != 0; }
    /** Unload model (including meshes) from memory (RAM and/or VRAM) */
    public static void UnloadModel(Model model) { model.put(0); Native.call(398, 0); }
    /** Compute model bounding box limits (considers all meshes) */
    public static BoundingBox GetModelBoundingBox(Model model) { model.put(0); Native.call(399, 0); return new BoundingBox().get(0); }
    /** Draw a model (with texture if set) */
    public static void DrawModel(Model model, Vector3 position, float scale, Color tint) { model.put(0); position.put(120); mem.putFloat(136, scale); tint.put(144); Native.call(400, 0); }
    /** Draw a model with extended parameters */
    public static void DrawModelEx(Model model, Vector3 position, Vector3 rotationAxis, float rotationAngle, Vector3 scale, Color tint) { model.put(0); position.put(120); rotationAxis.put(136); mem.putFloat(152, rotationAngle); scale.put(160); tint.put(176); Native.call(401, 0); }
    /** Draw a model wires (with texture if set) */
    public static void DrawModelWires(Model model, Vector3 position, float scale, Color tint) { model.put(0); position.put(120); mem.putFloat(136, scale); tint.put(144); Native.call(402, 0); }
    /** Draw a model wires (with texture if set) with extended parameters */
    public static void DrawModelWiresEx(Model model, Vector3 position, Vector3 rotationAxis, float rotationAngle, Vector3 scale, Color tint) { model.put(0); position.put(120); rotationAxis.put(136); mem.putFloat(152, rotationAngle); scale.put(160); tint.put(176); Native.call(403, 0); }
    /** Draw a model as points */
    public static void DrawModelPoints(Model model, Vector3 position, float scale, Color tint) { model.put(0); position.put(120); mem.putFloat(136, scale); tint.put(144); Native.call(404, 0); }
    /** Draw a model as points with extended parameters */
    public static void DrawModelPointsEx(Model model, Vector3 position, Vector3 rotationAxis, float rotationAngle, Vector3 scale, Color tint) { model.put(0); position.put(120); rotationAxis.put(136); mem.putFloat(152, rotationAngle); scale.put(160); tint.put(176); Native.call(405, 0); }
    /** Draw bounding box (wires) */
    public static void DrawBoundingBox(BoundingBox box, Color color) { box.put(0); color.put(24); Native.call(406, 0); }
    /** Draw a billboard texture */
    public static void DrawBillboard(Camera3D camera, Texture texture, Vector3 position, float scale, Color tint) { camera.put(0); texture.put(48); position.put(72); mem.putFloat(88, scale); tint.put(96); Native.call(407, 0); }
    /** Draw a billboard texture defined by source */
    public static void DrawBillboardRec(Camera3D camera, Texture texture, Rectangle source, Vector3 position, Vector2 size, Color tint) { camera.put(0); texture.put(48); source.put(72); position.put(88); size.put(104); tint.put(112); Native.call(408, 0); }
    /** Draw a billboard texture defined by source and rotation */
    public static void DrawBillboardPro(Camera3D camera, Texture texture, Rectangle source, Vector3 position, Vector3 up, Vector2 size, Vector2 origin, float rotation, Color tint) { camera.put(0); texture.put(48); source.put(72); position.put(88); up.put(104); size.put(120); origin.put(128); mem.putFloat(136, rotation); tint.put(144); Native.call(409, 0); }
    /** Upload mesh vertex data in GPU and provide VAO/VBO ids */
    public static void UploadMesh(Mesh mesh, boolean dynamic) { mesh.put(0); mem.put(120, (byte) (dynamic ? 1 : 0)); Native.call(410, 0); mesh.get(0); }
    /** Update mesh vertex data in GPU for a specific buffer index */
    public static void UpdateMeshBuffer(Mesh mesh, int index, float[] data, int dataSize, int offset) { mesh.put(0); mem.putInt(120, index); mem.putInt(128, dataSize); mem.putInt(136, offset); int at = 160; mem.putInt(144, at); for (int i = 0; i < data.length; i++) mem.putFloat(at + i * 4, data[i]); at = (at + data.length * 4 + 15) & ~15; Native.call(411, 0); }
    /** Unload mesh data from CPU and GPU */
    public static void UnloadMesh(Mesh mesh) { mesh.put(0); Native.call(412, 0); }
    /** Draw a 3d mesh with material and transform */
    public static void DrawMesh(Mesh mesh, Material material, Matrix transform) { mesh.put(0); material.put(120); transform.put(160); Native.call(413, 0); }
    /** Draw multiple mesh instances with material and different transforms */
    public static void DrawMeshInstanced(Mesh mesh, Material material, Matrix[] transforms, int instances) { mesh.put(0); material.put(120); mem.putInt(160, instances); int at = 176; mem.putInt(168, at); for (int i = 0; i < transforms.length; i++) transforms[i].put(at + i * 64); at = (at + transforms.length * 64 + 15) & ~15; Native.call(414, 0); }
    /** Compute mesh bounding box limits */
    public static BoundingBox GetMeshBoundingBox(Mesh mesh) { mesh.put(0); Native.call(415, 0); return new BoundingBox().get(0); }
    /** Compute mesh tangents */
    public static void GenMeshTangents(Mesh mesh) { mesh.put(0); Native.call(416, 0); mesh.get(0); }
    /** Export mesh data to file, returns true on success */
    public static boolean ExportMesh(Mesh mesh, String fileName) { mesh.put(0); int at = 128; mem.putInt(120, at); at = text(at, fileName); Native.call(417, 0); return mem.get(0) != 0; }
    /** Export mesh as code file (.h) defining multiple arrays of vertex attributes */
    public static boolean ExportMeshAsCode(Mesh mesh, String fileName) { mesh.put(0); int at = 128; mem.putInt(120, at); at = text(at, fileName); Native.call(418, 0); return mem.get(0) != 0; }
    /** Generate polygonal mesh */
    public static Mesh GenMeshPoly(int sides, float radius) { mem.putInt(0, sides); mem.putFloat(8, radius); Native.call(419, 0); return new Mesh().get(0); }
    /** Generate plane mesh (with subdivisions) */
    public static Mesh GenMeshPlane(float width, float length, int resX, int resZ) { mem.putFloat(0, width); mem.putFloat(8, length); mem.putInt(16, resX); mem.putInt(24, resZ); Native.call(420, 0); return new Mesh().get(0); }
    /** Generate cuboid mesh */
    public static Mesh GenMeshCube(float width, float height, float length) { mem.putFloat(0, width); mem.putFloat(8, height); mem.putFloat(16, length); Native.call(421, 0); return new Mesh().get(0); }
    /** Generate sphere mesh (standard sphere) */
    public static Mesh GenMeshSphere(float radius, int rings, int slices) { mem.putFloat(0, radius); mem.putInt(8, rings); mem.putInt(16, slices); Native.call(422, 0); return new Mesh().get(0); }
    /** Generate half-sphere mesh (no bottom cap) */
    public static Mesh GenMeshHemiSphere(float radius, int rings, int slices) { mem.putFloat(0, radius); mem.putInt(8, rings); mem.putInt(16, slices); Native.call(423, 0); return new Mesh().get(0); }
    /** Generate cylinder mesh */
    public static Mesh GenMeshCylinder(float radius, float height, int slices) { mem.putFloat(0, radius); mem.putFloat(8, height); mem.putInt(16, slices); Native.call(424, 0); return new Mesh().get(0); }
    /** Generate cone/pyramid mesh */
    public static Mesh GenMeshCone(float radius, float height, int slices) { mem.putFloat(0, radius); mem.putFloat(8, height); mem.putInt(16, slices); Native.call(425, 0); return new Mesh().get(0); }
    /** Generate torus mesh */
    public static Mesh GenMeshTorus(float radius, float size, int radSeg, int sides) { mem.putFloat(0, radius); mem.putFloat(8, size); mem.putInt(16, radSeg); mem.putInt(24, sides); Native.call(426, 0); return new Mesh().get(0); }
    /** Generate trefoil knot mesh */
    public static Mesh GenMeshKnot(float radius, float size, int radSeg, int sides) { mem.putFloat(0, radius); mem.putFloat(8, size); mem.putInt(16, radSeg); mem.putInt(24, sides); Native.call(427, 0); return new Mesh().get(0); }
    /** Generate heightmap mesh from image data */
    public static Mesh GenMeshHeightmap(Image heightmap, Vector3 size) { heightmap.put(0); size.put(24); Native.call(428, 0); return new Mesh().get(0); }
    /** Generate cubes-based map mesh from image data */
    public static Mesh GenMeshCubicmap(Image cubicmap, Vector3 cubeSize) { cubicmap.put(0); cubeSize.put(24); Native.call(429, 0); return new Mesh().get(0); }
    /** Load default material (Supports: DIFFUSE, SPECULAR, NORMAL maps) */
    public static Material LoadMaterialDefault() { Native.call(430, 0); return new Material().get(0); }
    /** Check if a material is valid (shader assigned, map textures loaded in GPU) */
    public static boolean IsMaterialValid(Material material) { material.put(0); Native.call(431, 0); return mem.get(0) != 0; }
    /** Unload material from GPU memory (VRAM) */
    public static void UnloadMaterial(Material material) { material.put(0); Native.call(432, 0); }
    /** Set texture for a material map type (MATERIAL_MAP_DIFFUSE, MATERIAL_MAP_SPECULAR...) */
    public static void SetMaterialTexture(Material material, int mapType, Texture texture) { material.put(0); mem.putInt(40, mapType); texture.put(48); Native.call(433, 0); material.get(0); }
    /** Set material for a mesh */
    public static void SetModelMeshMaterial(Model model, int meshId, int materialId) { model.put(0); mem.putInt(120, meshId); mem.putInt(128, materialId); Native.call(434, 0); model.get(0); }
    /** Check collision between two spheres */
    public static boolean CheckCollisionSpheres(Vector3 center1, float radius1, Vector3 center2, float radius2) { center1.put(0); mem.putFloat(16, radius1); center2.put(24); mem.putFloat(40, radius2); Native.call(435, 0); return mem.get(0) != 0; }
    /** Check collision between two bounding boxes */
    public static boolean CheckCollisionBoxes(BoundingBox box1, BoundingBox box2) { box1.put(0); box2.put(24); Native.call(436, 0); return mem.get(0) != 0; }
    /** Check collision between box and sphere */
    public static boolean CheckCollisionBoxSphere(BoundingBox box, Vector3 center, float radius) { box.put(0); center.put(24); mem.putFloat(40, radius); Native.call(437, 0); return mem.get(0) != 0; }
    /** Get collision info between ray and sphere */
    public static RayCollision GetRayCollisionSphere(Ray ray, Vector3 center, float radius) { ray.put(0); center.put(24); mem.putFloat(40, radius); Native.call(438, 0); return new RayCollision().get(0); }
    /** Get collision info between ray and box */
    public static RayCollision GetRayCollisionBox(Ray ray, BoundingBox box) { ray.put(0); box.put(24); Native.call(439, 0); return new RayCollision().get(0); }
    /** Get collision info between ray and mesh */
    public static RayCollision GetRayCollisionMesh(Ray ray, Mesh mesh, Matrix transform) { ray.put(0); mesh.put(24); transform.put(144); Native.call(440, 0); return new RayCollision().get(0); }
    /** Get collision info between ray and triangle */
    public static RayCollision GetRayCollisionTriangle(Ray ray, Vector3 p1, Vector3 p2, Vector3 p3) { ray.put(0); p1.put(24); p2.put(40); p3.put(56); Native.call(441, 0); return new RayCollision().get(0); }
    /** Get collision info between ray and quad */
    public static RayCollision GetRayCollisionQuad(Ray ray, Vector3 p1, Vector3 p2, Vector3 p3, Vector3 p4) { ray.put(0); p1.put(24); p2.put(40); p3.put(56); p4.put(72); Native.call(442, 0); return new RayCollision().get(0); }
    /** Initialize audio device and context */
    public static void InitAudioDevice() { Native.call(443, 0); }
    /** Close the audio device and context */
    public static void CloseAudioDevice() { Native.call(444, 0); }
    /** Check if audio device has been initialized successfully */
    public static boolean IsAudioDeviceReady() { Native.call(445, 0); return mem.get(0) != 0; }
    /** Set master volume (listener) */
    public static void SetMasterVolume(float volume) { mem.putFloat(0, volume); Native.call(446, 0); }
    /** Get master volume (listener) */
    public static float GetMasterVolume() { Native.call(447, 0); return mem.getFloat(0); }
    /** Load wave data from file */
    public static Wave LoadWave(String fileName) { int at = 16; mem.putInt(0, at); at = text(at, fileName); Native.call(448, 0); return new Wave().get(0); }
    /** Load wave from memory buffer, fileType refers to extension: i.e. '.wav' */
    public static Wave LoadWaveFromMemory(String fileType, float[] fileData, int dataSize) { mem.putInt(0, dataSize); int at = 32; mem.putInt(8, at); at = text(at, fileType); mem.putInt(16, at); for (int i = 0; i < fileData.length; i++) mem.putFloat(at + i * 4, fileData[i]); at = (at + fileData.length * 4 + 15) & ~15; Native.call(449, 0); return new Wave().get(0); }
    /** Checks if wave data is valid (data loaded and parameters) */
    public static boolean IsWaveValid(Wave wave) { wave.put(0); Native.call(450, 0); return mem.get(0) != 0; }
    /** Load sound from file */
    public static Sound LoadSound(String fileName) { int at = 16; mem.putInt(0, at); at = text(at, fileName); Native.call(451, 0); return new Sound().get(0); }
    /** Load sound from wave data */
    public static Sound LoadSoundFromWave(Wave wave) { wave.put(0); Native.call(452, 0); return new Sound().get(0); }
    /** Create a new sound that shares the same sample data as the source sound, does not own the sound data */
    public static Sound LoadSoundAlias(Sound source) { source.put(0); Native.call(453, 0); return new Sound().get(0); }
    /** Checks if a sound is valid (data loaded and buffers initialized) */
    public static boolean IsSoundValid(Sound sound) { sound.put(0); Native.call(454, 0); return mem.get(0) != 0; }
    /** Update sound buffer with new data */
    public static void UpdateSound(Sound sound, float[] data, int sampleCount) { sound.put(0); mem.putInt(40, sampleCount); int at = 64; mem.putInt(48, at); for (int i = 0; i < data.length; i++) mem.putFloat(at + i * 4, data[i]); at = (at + data.length * 4 + 15) & ~15; Native.call(455, 0); }
    /** Unload wave data */
    public static void UnloadWave(Wave wave) { wave.put(0); Native.call(456, 0); }
    /** Unload sound */
    public static void UnloadSound(Sound sound) { sound.put(0); Native.call(457, 0); }
    /** Unload a sound alias (does not deallocate sample data) */
    public static void UnloadSoundAlias(Sound alias) { alias.put(0); Native.call(458, 0); }
    /** Export wave data to file, returns true on success */
    public static boolean ExportWave(Wave wave, String fileName) { wave.put(0); int at = 32; mem.putInt(24, at); at = text(at, fileName); Native.call(459, 0); return mem.get(0) != 0; }
    /** Export wave sample data to code (.h), returns true on success */
    public static boolean ExportWaveAsCode(Wave wave, String fileName) { wave.put(0); int at = 32; mem.putInt(24, at); at = text(at, fileName); Native.call(460, 0); return mem.get(0) != 0; }
    /** Play a sound */
    public static void PlaySound(Sound sound) { sound.put(0); Native.call(461, 0); }
    /** Stop playing a sound */
    public static void StopSound(Sound sound) { sound.put(0); Native.call(462, 0); }
    /** Pause a sound */
    public static void PauseSound(Sound sound) { sound.put(0); Native.call(463, 0); }
    /** Resume a paused sound */
    public static void ResumeSound(Sound sound) { sound.put(0); Native.call(464, 0); }
    /** Check if a sound is currently playing */
    public static boolean IsSoundPlaying(Sound sound) { sound.put(0); Native.call(465, 0); return mem.get(0) != 0; }
    /** Set volume for a sound (1.0 is max level) */
    public static void SetSoundVolume(Sound sound, float volume) { sound.put(0); mem.putFloat(40, volume); Native.call(466, 0); }
    /** Set pitch for a sound (1.0 is base level) */
    public static void SetSoundPitch(Sound sound, float pitch) { sound.put(0); mem.putFloat(40, pitch); Native.call(467, 0); }
    /** Set pan for a sound (0.5 is center) */
    public static void SetSoundPan(Sound sound, float pan) { sound.put(0); mem.putFloat(40, pan); Native.call(468, 0); }
    /** Copy a wave to a new wave */
    public static Wave WaveCopy(Wave wave) { wave.put(0); Native.call(469, 0); return new Wave().get(0); }
    /** Crop a wave to defined frames range */
    public static void WaveCrop(Wave wave, int initFrame, int finalFrame) { wave.put(0); mem.putInt(24, initFrame); mem.putInt(32, finalFrame); Native.call(470, 0); wave.get(0); }
    /** Convert wave data to desired format */
    public static void WaveFormat(Wave wave, int sampleRate, int sampleSize, int channels) { wave.put(0); mem.putInt(24, sampleRate); mem.putInt(32, sampleSize); mem.putInt(40, channels); Native.call(471, 0); wave.get(0); }
    /** Load music stream from file */
    public static Music LoadMusicStream(String fileName) { int at = 16; mem.putInt(0, at); at = text(at, fileName); Native.call(472, 0); return new Music().get(0); }
    /** Load music stream from data */
    public static Music LoadMusicStreamFromMemory(String fileType, float[] data, int dataSize) { mem.putInt(0, dataSize); int at = 32; mem.putInt(8, at); at = text(at, fileType); mem.putInt(16, at); for (int i = 0; i < data.length; i++) mem.putFloat(at + i * 4, data[i]); at = (at + data.length * 4 + 15) & ~15; Native.call(473, 0); return new Music().get(0); }
    /** Checks if a music stream is valid (context and buffers initialized) */
    public static boolean IsMusicValid(Music music) { music.put(0); Native.call(474, 0); return mem.get(0) != 0; }
    /** Unload music stream */
    public static void UnloadMusicStream(Music music) { music.put(0); Native.call(475, 0); }
    /** Start music playing */
    public static void PlayMusicStream(Music music) { music.put(0); Native.call(476, 0); }
    /** Check if music is playing */
    public static boolean IsMusicStreamPlaying(Music music) { music.put(0); Native.call(477, 0); return mem.get(0) != 0; }
    /** Updates buffers for music streaming */
    public static void UpdateMusicStream(Music music) { music.put(0); Native.call(478, 0); }
    /** Stop music playing */
    public static void StopMusicStream(Music music) { music.put(0); Native.call(479, 0); }
    /** Pause music playing */
    public static void PauseMusicStream(Music music) { music.put(0); Native.call(480, 0); }
    /** Resume playing paused music */
    public static void ResumeMusicStream(Music music) { music.put(0); Native.call(481, 0); }
    /** Seek music to a position (in seconds) */
    public static void SeekMusicStream(Music music, float position) { music.put(0); mem.putFloat(56, position); Native.call(482, 0); }
    /** Set volume for music (1.0 is max level) */
    public static void SetMusicVolume(Music music, float volume) { music.put(0); mem.putFloat(56, volume); Native.call(483, 0); }
    /** Set pitch for a music (1.0 is base level) */
    public static void SetMusicPitch(Music music, float pitch) { music.put(0); mem.putFloat(56, pitch); Native.call(484, 0); }
    /** Set pan for a music (0.5 is center) */
    public static void SetMusicPan(Music music, float pan) { music.put(0); mem.putFloat(56, pan); Native.call(485, 0); }
    /** Get music time length (in seconds) */
    public static float GetMusicTimeLength(Music music) { music.put(0); Native.call(486, 0); return mem.getFloat(0); }
    /** Get current music time played (in seconds) */
    public static float GetMusicTimePlayed(Music music) { music.put(0); Native.call(487, 0); return mem.getFloat(0); }
    /** Load audio stream (to stream raw audio pcm data) */
    public static AudioStream LoadAudioStream(int sampleRate, int sampleSize, int channels) { mem.putInt(0, sampleRate); mem.putInt(8, sampleSize); mem.putInt(16, channels); Native.call(488, 0); return new AudioStream().get(0); }
    /** Checks if an audio stream is valid (buffers initialized) */
    public static boolean IsAudioStreamValid(AudioStream stream) { stream.put(0); Native.call(489, 0); return mem.get(0) != 0; }
    /** Unload audio stream and free memory */
    public static void UnloadAudioStream(AudioStream stream) { stream.put(0); Native.call(490, 0); }
    /** Update audio stream buffers with data */
    public static void UpdateAudioStream(AudioStream stream, float[] data, int frameCount) { stream.put(0); mem.putInt(32, frameCount); int at = 48; mem.putInt(40, at); for (int i = 0; i < data.length; i++) mem.putFloat(at + i * 4, data[i]); at = (at + data.length * 4 + 15) & ~15; Native.call(491, 0); }
    /** Check if any audio stream buffers requires refill */
    public static boolean IsAudioStreamProcessed(AudioStream stream) { stream.put(0); Native.call(492, 0); return mem.get(0) != 0; }
    /** Play audio stream */
    public static void PlayAudioStream(AudioStream stream) { stream.put(0); Native.call(493, 0); }
    /** Pause audio stream */
    public static void PauseAudioStream(AudioStream stream) { stream.put(0); Native.call(494, 0); }
    /** Resume audio stream */
    public static void ResumeAudioStream(AudioStream stream) { stream.put(0); Native.call(495, 0); }
    /** Check if audio stream is playing */
    public static boolean IsAudioStreamPlaying(AudioStream stream) { stream.put(0); Native.call(496, 0); return mem.get(0) != 0; }
    /** Stop audio stream */
    public static void StopAudioStream(AudioStream stream) { stream.put(0); Native.call(497, 0); }
    /** Set volume for audio stream (1.0 is max level) */
    public static void SetAudioStreamVolume(AudioStream stream, float volume) { stream.put(0); mem.putFloat(32, volume); Native.call(498, 0); }
    /** Set pitch for audio stream (1.0 is base level) */
    public static void SetAudioStreamPitch(AudioStream stream, float pitch) { stream.put(0); mem.putFloat(32, pitch); Native.call(499, 0); }
    /** Set pan for audio stream (0.5 is centered) */
    public static void SetAudioStreamPan(AudioStream stream, float pan) { stream.put(0); mem.putFloat(32, pan); Native.call(500, 0); }
    /** Default size for new audio streams */
    public static void SetAudioStreamBufferSizeDefault(int size) { mem.putInt(0, size); Native.call(501, 0); }

    public static float Clamp(float value, float min, float max) { mem.putFloat(0, value); mem.putFloat(8, min); mem.putFloat(16, max); Native.call(502, 0); return mem.getFloat(0); }

    public static float Lerp(float start, float end_, float amount) { mem.putFloat(0, start); mem.putFloat(8, end_); mem.putFloat(16, amount); Native.call(503, 0); return mem.getFloat(0); }

    public static float Normalize(float value, float start, float end_) { mem.putFloat(0, value); mem.putFloat(8, start); mem.putFloat(16, end_); Native.call(504, 0); return mem.getFloat(0); }

    public static float Remap(float value, float inputStart, float inputEnd, float outputStart, float outputEnd) { mem.putFloat(0, value); mem.putFloat(8, inputStart); mem.putFloat(16, inputEnd); mem.putFloat(24, outputStart); mem.putFloat(32, outputEnd); Native.call(505, 0); return mem.getFloat(0); }

    public static float Wrap(float value, float min, float max) { mem.putFloat(0, value); mem.putFloat(8, min); mem.putFloat(16, max); Native.call(506, 0); return mem.getFloat(0); }

    public static int FloatEquals(float x, float y) { mem.putFloat(0, x); mem.putFloat(8, y); Native.call(507, 0); return mem.getInt(0); }

    public static Vector2 Vector2Zero() { Native.call(508, 0); return new Vector2().get(0); }

    public static Vector2 Vector2One() { Native.call(509, 0); return new Vector2().get(0); }

    public static Vector2 Vector2Add(Vector2 v1, Vector2 v2) { v1.put(0); v2.put(8); Native.call(510, 0); return new Vector2().get(0); }

    public static Vector2 Vector2AddValue(Vector2 v, float add) { v.put(0); mem.putFloat(8, add); Native.call(511, 0); return new Vector2().get(0); }

    public static Vector2 Vector2Subtract(Vector2 v1, Vector2 v2) { v1.put(0); v2.put(8); Native.call(512, 0); return new Vector2().get(0); }

    public static Vector2 Vector2SubtractValue(Vector2 v, float sub) { v.put(0); mem.putFloat(8, sub); Native.call(513, 0); return new Vector2().get(0); }

    public static float Vector2Length(Vector2 v) { v.put(0); Native.call(514, 0); return mem.getFloat(0); }

    public static float Vector2LengthSqr(Vector2 v) { v.put(0); Native.call(515, 0); return mem.getFloat(0); }

    public static float Vector2DotProduct(Vector2 v1, Vector2 v2) { v1.put(0); v2.put(8); Native.call(516, 0); return mem.getFloat(0); }

    public static float Vector2CrossProduct(Vector2 v1, Vector2 v2) { v1.put(0); v2.put(8); Native.call(517, 0); return mem.getFloat(0); }

    public static float Vector2Distance(Vector2 v1, Vector2 v2) { v1.put(0); v2.put(8); Native.call(518, 0); return mem.getFloat(0); }

    public static float Vector2DistanceSqr(Vector2 v1, Vector2 v2) { v1.put(0); v2.put(8); Native.call(519, 0); return mem.getFloat(0); }

    public static float Vector2Angle(Vector2 v1, Vector2 v2) { v1.put(0); v2.put(8); Native.call(520, 0); return mem.getFloat(0); }

    public static float Vector2LineAngle(Vector2 start, Vector2 end_) { start.put(0); end_.put(8); Native.call(521, 0); return mem.getFloat(0); }

    public static Vector2 Vector2Scale(Vector2 v, float scale) { v.put(0); mem.putFloat(8, scale); Native.call(522, 0); return new Vector2().get(0); }

    public static Vector2 Vector2Multiply(Vector2 v1, Vector2 v2) { v1.put(0); v2.put(8); Native.call(523, 0); return new Vector2().get(0); }

    public static Vector2 Vector2Negate(Vector2 v) { v.put(0); Native.call(524, 0); return new Vector2().get(0); }

    public static Vector2 Vector2Divide(Vector2 v1, Vector2 v2) { v1.put(0); v2.put(8); Native.call(525, 0); return new Vector2().get(0); }

    public static Vector2 Vector2Normalize(Vector2 v) { v.put(0); Native.call(526, 0); return new Vector2().get(0); }

    public static Vector2 Vector2Transform(Vector2 v, Matrix mat) { v.put(0); mat.put(8); Native.call(527, 0); return new Vector2().get(0); }

    public static Vector2 Vector2Lerp(Vector2 v1, Vector2 v2, float amount) { v1.put(0); v2.put(8); mem.putFloat(16, amount); Native.call(528, 0); return new Vector2().get(0); }

    public static Vector2 Vector2Reflect(Vector2 v, Vector2 normal) { v.put(0); normal.put(8); Native.call(529, 0); return new Vector2().get(0); }

    public static Vector2 Vector2Min(Vector2 v1, Vector2 v2) { v1.put(0); v2.put(8); Native.call(530, 0); return new Vector2().get(0); }

    public static Vector2 Vector2Max(Vector2 v1, Vector2 v2) { v1.put(0); v2.put(8); Native.call(531, 0); return new Vector2().get(0); }

    public static Vector2 Vector2Rotate(Vector2 v, float angle) { v.put(0); mem.putFloat(8, angle); Native.call(532, 0); return new Vector2().get(0); }

    public static Vector2 Vector2MoveTowards(Vector2 v, Vector2 target, float maxDistance) { v.put(0); target.put(8); mem.putFloat(16, maxDistance); Native.call(533, 0); return new Vector2().get(0); }

    public static Vector2 Vector2Invert(Vector2 v) { v.put(0); Native.call(534, 0); return new Vector2().get(0); }

    public static Vector2 Vector2Clamp(Vector2 v, Vector2 min, Vector2 max) { v.put(0); min.put(8); max.put(16); Native.call(535, 0); return new Vector2().get(0); }

    public static Vector2 Vector2ClampValue(Vector2 v, float min, float max) { v.put(0); mem.putFloat(8, min); mem.putFloat(16, max); Native.call(536, 0); return new Vector2().get(0); }

    public static int Vector2Equals(Vector2 p, Vector2 q) { p.put(0); q.put(8); Native.call(537, 0); return mem.getInt(0); }

    public static Vector2 Vector2Refract(Vector2 v, Vector2 n, float r) { v.put(0); n.put(8); mem.putFloat(16, r); Native.call(538, 0); return new Vector2().get(0); }

    public static Vector3 Vector3Zero() { Native.call(539, 0); return new Vector3().get(0); }

    public static Vector3 Vector3One() { Native.call(540, 0); return new Vector3().get(0); }

    public static Vector3 Vector3Add(Vector3 v1, Vector3 v2) { v1.put(0); v2.put(16); Native.call(541, 0); return new Vector3().get(0); }

    public static Vector3 Vector3AddValue(Vector3 v, float add) { v.put(0); mem.putFloat(16, add); Native.call(542, 0); return new Vector3().get(0); }

    public static Vector3 Vector3Subtract(Vector3 v1, Vector3 v2) { v1.put(0); v2.put(16); Native.call(543, 0); return new Vector3().get(0); }

    public static Vector3 Vector3SubtractValue(Vector3 v, float sub) { v.put(0); mem.putFloat(16, sub); Native.call(544, 0); return new Vector3().get(0); }

    public static Vector3 Vector3Scale(Vector3 v, float scalar) { v.put(0); mem.putFloat(16, scalar); Native.call(545, 0); return new Vector3().get(0); }

    public static Vector3 Vector3Multiply(Vector3 v1, Vector3 v2) { v1.put(0); v2.put(16); Native.call(546, 0); return new Vector3().get(0); }

    public static Vector3 Vector3CrossProduct(Vector3 v1, Vector3 v2) { v1.put(0); v2.put(16); Native.call(547, 0); return new Vector3().get(0); }

    public static Vector3 Vector3Perpendicular(Vector3 v) { v.put(0); Native.call(548, 0); return new Vector3().get(0); }

    public static float Vector3Length(Vector3 v) { v.put(0); Native.call(549, 0); return mem.getFloat(0); }

    public static float Vector3LengthSqr(Vector3 v) { v.put(0); Native.call(550, 0); return mem.getFloat(0); }

    public static float Vector3DotProduct(Vector3 v1, Vector3 v2) { v1.put(0); v2.put(16); Native.call(551, 0); return mem.getFloat(0); }

    public static float Vector3Distance(Vector3 v1, Vector3 v2) { v1.put(0); v2.put(16); Native.call(552, 0); return mem.getFloat(0); }

    public static float Vector3DistanceSqr(Vector3 v1, Vector3 v2) { v1.put(0); v2.put(16); Native.call(553, 0); return mem.getFloat(0); }

    public static float Vector3Angle(Vector3 v1, Vector3 v2) { v1.put(0); v2.put(16); Native.call(554, 0); return mem.getFloat(0); }

    public static Vector3 Vector3Negate(Vector3 v) { v.put(0); Native.call(555, 0); return new Vector3().get(0); }

    public static Vector3 Vector3Divide(Vector3 v1, Vector3 v2) { v1.put(0); v2.put(16); Native.call(556, 0); return new Vector3().get(0); }

    public static Vector3 Vector3Normalize(Vector3 v) { v.put(0); Native.call(557, 0); return new Vector3().get(0); }

    public static Vector3 Vector3Project(Vector3 v1, Vector3 v2) { v1.put(0); v2.put(16); Native.call(558, 0); return new Vector3().get(0); }

    public static Vector3 Vector3Reject(Vector3 v1, Vector3 v2) { v1.put(0); v2.put(16); Native.call(559, 0); return new Vector3().get(0); }

    public static void Vector3OrthoNormalize(Vector3 v1, Vector3 v2) { v1.put(0); v2.put(16); Native.call(560, 0); v1.get(0); v2.get(16); }

    public static Vector3 Vector3Transform(Vector3 v, Matrix mat) { v.put(0); mat.put(16); Native.call(561, 0); return new Vector3().get(0); }

    public static Vector3 Vector3RotateByQuaternion(Vector3 v, Vector4 q) { v.put(0); q.put(16); Native.call(562, 0); return new Vector3().get(0); }

    public static Vector3 Vector3RotateByAxisAngle(Vector3 v, Vector3 axis, float angle) { v.put(0); axis.put(16); mem.putFloat(32, angle); Native.call(563, 0); return new Vector3().get(0); }

    public static Vector3 Vector3MoveTowards(Vector3 v, Vector3 target, float maxDistance) { v.put(0); target.put(16); mem.putFloat(32, maxDistance); Native.call(564, 0); return new Vector3().get(0); }

    public static Vector3 Vector3Lerp(Vector3 v1, Vector3 v2, float amount) { v1.put(0); v2.put(16); mem.putFloat(32, amount); Native.call(565, 0); return new Vector3().get(0); }

    public static Vector3 Vector3CubicHermite(Vector3 v1, Vector3 tangent1, Vector3 v2, Vector3 tangent2, float amount) { v1.put(0); tangent1.put(16); v2.put(32); tangent2.put(48); mem.putFloat(64, amount); Native.call(566, 0); return new Vector3().get(0); }

    public static Vector3 Vector3Reflect(Vector3 v, Vector3 normal) { v.put(0); normal.put(16); Native.call(567, 0); return new Vector3().get(0); }

    public static Vector3 Vector3Min(Vector3 v1, Vector3 v2) { v1.put(0); v2.put(16); Native.call(568, 0); return new Vector3().get(0); }

    public static Vector3 Vector3Max(Vector3 v1, Vector3 v2) { v1.put(0); v2.put(16); Native.call(569, 0); return new Vector3().get(0); }

    public static Vector3 Vector3Barycenter(Vector3 p, Vector3 a, Vector3 b_, Vector3 c) { p.put(0); a.put(16); b_.put(32); c.put(48); Native.call(570, 0); return new Vector3().get(0); }

    public static Vector3 Vector3Unproject(Vector3 source, Matrix projection, Matrix view) { source.put(0); projection.put(16); view.put(80); Native.call(571, 0); return new Vector3().get(0); }

    public static Vector3 Vector3Invert(Vector3 v) { v.put(0); Native.call(572, 0); return new Vector3().get(0); }

    public static Vector3 Vector3Clamp(Vector3 v, Vector3 min, Vector3 max) { v.put(0); min.put(16); max.put(32); Native.call(573, 0); return new Vector3().get(0); }

    public static Vector3 Vector3ClampValue(Vector3 v, float min, float max) { v.put(0); mem.putFloat(16, min); mem.putFloat(24, max); Native.call(574, 0); return new Vector3().get(0); }

    public static int Vector3Equals(Vector3 p, Vector3 q) { p.put(0); q.put(16); Native.call(575, 0); return mem.getInt(0); }

    public static Vector3 Vector3Refract(Vector3 v, Vector3 n, float r) { v.put(0); n.put(16); mem.putFloat(32, r); Native.call(576, 0); return new Vector3().get(0); }

    public static Vector4 Vector4Zero() { Native.call(577, 0); return new Vector4().get(0); }

    public static Vector4 Vector4One() { Native.call(578, 0); return new Vector4().get(0); }

    public static Vector4 Vector4Add(Vector4 v1, Vector4 v2) { v1.put(0); v2.put(16); Native.call(579, 0); return new Vector4().get(0); }

    public static Vector4 Vector4AddValue(Vector4 v, float add) { v.put(0); mem.putFloat(16, add); Native.call(580, 0); return new Vector4().get(0); }

    public static Vector4 Vector4Subtract(Vector4 v1, Vector4 v2) { v1.put(0); v2.put(16); Native.call(581, 0); return new Vector4().get(0); }

    public static Vector4 Vector4SubtractValue(Vector4 v, float add) { v.put(0); mem.putFloat(16, add); Native.call(582, 0); return new Vector4().get(0); }

    public static float Vector4Length(Vector4 v) { v.put(0); Native.call(583, 0); return mem.getFloat(0); }

    public static float Vector4LengthSqr(Vector4 v) { v.put(0); Native.call(584, 0); return mem.getFloat(0); }

    public static float Vector4DotProduct(Vector4 v1, Vector4 v2) { v1.put(0); v2.put(16); Native.call(585, 0); return mem.getFloat(0); }

    public static float Vector4Distance(Vector4 v1, Vector4 v2) { v1.put(0); v2.put(16); Native.call(586, 0); return mem.getFloat(0); }

    public static float Vector4DistanceSqr(Vector4 v1, Vector4 v2) { v1.put(0); v2.put(16); Native.call(587, 0); return mem.getFloat(0); }

    public static Vector4 Vector4Scale(Vector4 v, float scale) { v.put(0); mem.putFloat(16, scale); Native.call(588, 0); return new Vector4().get(0); }

    public static Vector4 Vector4Multiply(Vector4 v1, Vector4 v2) { v1.put(0); v2.put(16); Native.call(589, 0); return new Vector4().get(0); }

    public static Vector4 Vector4Negate(Vector4 v) { v.put(0); Native.call(590, 0); return new Vector4().get(0); }

    public static Vector4 Vector4Divide(Vector4 v1, Vector4 v2) { v1.put(0); v2.put(16); Native.call(591, 0); return new Vector4().get(0); }

    public static Vector4 Vector4Normalize(Vector4 v) { v.put(0); Native.call(592, 0); return new Vector4().get(0); }

    public static Vector4 Vector4Min(Vector4 v1, Vector4 v2) { v1.put(0); v2.put(16); Native.call(593, 0); return new Vector4().get(0); }

    public static Vector4 Vector4Max(Vector4 v1, Vector4 v2) { v1.put(0); v2.put(16); Native.call(594, 0); return new Vector4().get(0); }

    public static Vector4 Vector4Lerp(Vector4 v1, Vector4 v2, float amount) { v1.put(0); v2.put(16); mem.putFloat(32, amount); Native.call(595, 0); return new Vector4().get(0); }

    public static Vector4 Vector4MoveTowards(Vector4 v, Vector4 target, float maxDistance) { v.put(0); target.put(16); mem.putFloat(32, maxDistance); Native.call(596, 0); return new Vector4().get(0); }

    public static Vector4 Vector4Invert(Vector4 v) { v.put(0); Native.call(597, 0); return new Vector4().get(0); }

    public static int Vector4Equals(Vector4 p, Vector4 q) { p.put(0); q.put(16); Native.call(598, 0); return mem.getInt(0); }

    public static float MatrixDeterminant(Matrix mat) { mat.put(0); Native.call(599, 0); return mem.getFloat(0); }

    public static float MatrixTrace(Matrix mat) { mat.put(0); Native.call(600, 0); return mem.getFloat(0); }

    public static Matrix MatrixTranspose(Matrix mat) { mat.put(0); Native.call(601, 0); return new Matrix().get(0); }

    public static Matrix MatrixInvert(Matrix mat) { mat.put(0); Native.call(602, 0); return new Matrix().get(0); }

    public static Matrix MatrixIdentity() { Native.call(603, 0); return new Matrix().get(0); }

    public static Matrix MatrixAdd(Matrix left, Matrix right) { left.put(0); right.put(64); Native.call(604, 0); return new Matrix().get(0); }

    public static Matrix MatrixSubtract(Matrix left, Matrix right) { left.put(0); right.put(64); Native.call(605, 0); return new Matrix().get(0); }

    public static Matrix MatrixMultiply(Matrix left, Matrix right) { left.put(0); right.put(64); Native.call(606, 0); return new Matrix().get(0); }

    public static Matrix MatrixTranslate(float x, float y, float z) { mem.putFloat(0, x); mem.putFloat(8, y); mem.putFloat(16, z); Native.call(607, 0); return new Matrix().get(0); }

    public static Matrix MatrixRotate(Vector3 axis, float angle) { axis.put(0); mem.putFloat(16, angle); Native.call(608, 0); return new Matrix().get(0); }

    public static Matrix MatrixRotateX(float angle) { mem.putFloat(0, angle); Native.call(609, 0); return new Matrix().get(0); }

    public static Matrix MatrixRotateY(float angle) { mem.putFloat(0, angle); Native.call(610, 0); return new Matrix().get(0); }

    public static Matrix MatrixRotateZ(float angle) { mem.putFloat(0, angle); Native.call(611, 0); return new Matrix().get(0); }

    public static Matrix MatrixRotateXYZ(Vector3 angle) { angle.put(0); Native.call(612, 0); return new Matrix().get(0); }

    public static Matrix MatrixRotateZYX(Vector3 angle) { angle.put(0); Native.call(613, 0); return new Matrix().get(0); }

    public static Matrix MatrixScale(float x, float y, float z) { mem.putFloat(0, x); mem.putFloat(8, y); mem.putFloat(16, z); Native.call(614, 0); return new Matrix().get(0); }

    public static Matrix MatrixFrustum(double left, double right, double bottom, double top, double nearPlane, double farPlane) { mem.putDouble(0, left); mem.putDouble(8, right); mem.putDouble(16, bottom); mem.putDouble(24, top); mem.putDouble(32, nearPlane); mem.putDouble(40, farPlane); Native.call(615, 0); return new Matrix().get(0); }

    public static Matrix MatrixPerspective(double fovY, double aspect, double nearPlane, double farPlane) { mem.putDouble(0, fovY); mem.putDouble(8, aspect); mem.putDouble(16, nearPlane); mem.putDouble(24, farPlane); Native.call(616, 0); return new Matrix().get(0); }

    public static Matrix MatrixOrtho(double left, double right, double bottom, double top, double nearPlane, double farPlane) { mem.putDouble(0, left); mem.putDouble(8, right); mem.putDouble(16, bottom); mem.putDouble(24, top); mem.putDouble(32, nearPlane); mem.putDouble(40, farPlane); Native.call(617, 0); return new Matrix().get(0); }

    public static Matrix MatrixLookAt(Vector3 eye, Vector3 target, Vector3 up) { eye.put(0); target.put(16); up.put(32); Native.call(618, 0); return new Matrix().get(0); }

    public static Vector4 QuaternionAdd(Vector4 q1, Vector4 q2) { q1.put(0); q2.put(16); Native.call(619, 0); return new Vector4().get(0); }

    public static Vector4 QuaternionAddValue(Vector4 q, float add) { q.put(0); mem.putFloat(16, add); Native.call(620, 0); return new Vector4().get(0); }

    public static Vector4 QuaternionSubtract(Vector4 q1, Vector4 q2) { q1.put(0); q2.put(16); Native.call(621, 0); return new Vector4().get(0); }

    public static Vector4 QuaternionSubtractValue(Vector4 q, float sub) { q.put(0); mem.putFloat(16, sub); Native.call(622, 0); return new Vector4().get(0); }

    public static Vector4 QuaternionIdentity() { Native.call(623, 0); return new Vector4().get(0); }

    public static float QuaternionLength(Vector4 q) { q.put(0); Native.call(624, 0); return mem.getFloat(0); }

    public static Vector4 QuaternionNormalize(Vector4 q) { q.put(0); Native.call(625, 0); return new Vector4().get(0); }

    public static Vector4 QuaternionInvert(Vector4 q) { q.put(0); Native.call(626, 0); return new Vector4().get(0); }

    public static Vector4 QuaternionMultiply(Vector4 q1, Vector4 q2) { q1.put(0); q2.put(16); Native.call(627, 0); return new Vector4().get(0); }

    public static Vector4 QuaternionScale(Vector4 q, float mul) { q.put(0); mem.putFloat(16, mul); Native.call(628, 0); return new Vector4().get(0); }

    public static Vector4 QuaternionDivide(Vector4 q1, Vector4 q2) { q1.put(0); q2.put(16); Native.call(629, 0); return new Vector4().get(0); }

    public static Vector4 QuaternionLerp(Vector4 q1, Vector4 q2, float amount) { q1.put(0); q2.put(16); mem.putFloat(32, amount); Native.call(630, 0); return new Vector4().get(0); }

    public static Vector4 QuaternionNlerp(Vector4 q1, Vector4 q2, float amount) { q1.put(0); q2.put(16); mem.putFloat(32, amount); Native.call(631, 0); return new Vector4().get(0); }

    public static Vector4 QuaternionSlerp(Vector4 q1, Vector4 q2, float amount) { q1.put(0); q2.put(16); mem.putFloat(32, amount); Native.call(632, 0); return new Vector4().get(0); }

    public static Vector4 QuaternionCubicHermiteSpline(Vector4 q1, Vector4 outTangent1, Vector4 q2, Vector4 inTangent2, float t) { q1.put(0); outTangent1.put(16); q2.put(32); inTangent2.put(48); mem.putFloat(64, t); Native.call(633, 0); return new Vector4().get(0); }

    public static Vector4 QuaternionFromVector3ToVector3(Vector3 from, Vector3 to) { from.put(0); to.put(16); Native.call(634, 0); return new Vector4().get(0); }

    public static Vector4 QuaternionFromMatrix(Matrix mat) { mat.put(0); Native.call(635, 0); return new Vector4().get(0); }

    public static Matrix QuaternionToMatrix(Vector4 q) { q.put(0); Native.call(636, 0); return new Matrix().get(0); }

    public static Vector4 QuaternionFromAxisAngle(Vector3 axis, float angle) { axis.put(0); mem.putFloat(16, angle); Native.call(637, 0); return new Vector4().get(0); }

    public static void QuaternionToAxisAngle(Vector4 q, Vector3 outAxis, float[] outAngle) { q.put(0); outAxis.put(16); int at = 48; mem.putInt(32, at); int outAngleAt = at; for (int i = 0; i < outAngle.length; i++) mem.putFloat(at + i * 4, outAngle[i]); at = (at + outAngle.length * 4 + 15) & ~15; Native.call(638, 0); outAxis.get(16); for (int i = 0; i < outAngle.length; i++) outAngle[i] = mem.getFloat(outAngleAt + i * 4); }

    public static Vector4 QuaternionFromEuler(float pitch, float yaw, float roll) { mem.putFloat(0, pitch); mem.putFloat(8, yaw); mem.putFloat(16, roll); Native.call(639, 0); return new Vector4().get(0); }

    public static Vector3 QuaternionToEuler(Vector4 q) { q.put(0); Native.call(640, 0); return new Vector3().get(0); }

    public static Vector4 QuaternionTransform(Vector4 q, Matrix mat) { q.put(0); mat.put(16); Native.call(641, 0); return new Vector4().get(0); }

    public static int QuaternionEquals(Vector4 p, Vector4 q) { p.put(0); q.put(16); Native.call(642, 0); return mem.getInt(0); }

    public static void MatrixDecompose(Matrix mat, Vector3 translation, Vector4 rotation, Vector3 scale) { mat.put(0); translation.put(64); rotation.put(80); scale.put(96); Native.call(643, 0); translation.get(64); rotation.get(80); scale.get(96); }
    public static String TextFormat(String text, Object... args) { return String.format(text, args); }
}
