package com.game.g20483d;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.GLUtils;
import android.opengl.Matrix;
import android.util.Log;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.HashMap;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** OpenGL ES 2.0 渲染器：绘制 4x4x4 网格、彩色方块与数字 billboard。 */
class GameRenderer implements GLSurfaceView.Renderer {

    private static final String TAG = "G2048";

    private final GameLogic logic;

    // 相机
    volatile float azimuth = 0.9f;
    volatile float elevation = 0.5f;
    private final float distance = 9.5f;

    private int width, height;
    private final float[] projMatrix = new float[16];
    private final float[] viewMatrix = new float[16];
    private final float[] viewProjMatrix = new float[16];
    private final float[] modelMatrix = new float[16];
    private final float[] mvpMatrix = new float[16];

    // 着色器
    private int programCube;
    private int programLine;
    private int programTex;

    // cube 属性句柄
    private int aPosCube, aNormalCube;
    private int uMvpCube, uModelCube, uColorCube, uUseLightCube;

    // line 句柄
    private int aPosLine, uMvpLine, uColorLine;

    // tex 句柄
    private int aPosTex, aUvTex, uMvpTex, uTexTex;

    // 立方体静态缓冲（24 顶点：pos3 + normal3），36 索引
    private FloatBuffer cubeVerts;
    private ShortBuffer cubeIndex;

    // 网格线缓冲（GL_LINES）
    private FloatBuffer lineBuf;
    private int lineVertCount;

    // 数字纹理缓存
    private final HashMap<Integer, Integer> texMap = new HashMap<Integer, Integer>();

    // 每帧复用的 billboard 缓冲
    private FloatBuffer bbBuf;
    private final int bbCapacity = GameLogic.N * GameLogic.N * GameLogic.N * 6 * 5;

    GameRenderer(GameLogic logic) {
        this.logic = logic;
    }

    void rotate(float dx, float dy) {
        azimuth -= dx * 0.01f;
        elevation += dy * 0.01f;
        if (elevation > 1.45f) elevation = 1.45f;
        if (elevation < -1.45f) elevation = -1.45f;
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES20.glClearColor(0.06f, 0.06f, 0.10f, 1f);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glEnable(GLES20.GL_CULL_FACE);

        texMap.clear();

        programCube = createProgram(CUBE_VS, CUBE_FS);
        programLine = createProgram(LINE_VS, LINE_FS);
        programTex = createProgram(TEX_VS, TEX_FS);

        if (programCube != 0) {
            aPosCube = GLES20.glGetAttribLocation(programCube, "aPos");
            aNormalCube = GLES20.glGetAttribLocation(programCube, "aNormal");
            uMvpCube = GLES20.glGetUniformLocation(programCube, "uMVP");
            uModelCube = GLES20.glGetUniformLocation(programCube, "uModel");
            uColorCube = GLES20.glGetUniformLocation(programCube, "uColor");
            uUseLightCube = GLES20.glGetUniformLocation(programCube, "uUseLight");
        }
        if (programLine != 0) {
            aPosLine = GLES20.glGetAttribLocation(programLine, "aPos");
            uMvpLine = GLES20.glGetUniformLocation(programLine, "uMVP");
            uColorLine = GLES20.glGetUniformLocation(programLine, "uColor");
        }
        if (programTex != 0) {
            aPosTex = GLES20.glGetAttribLocation(programTex, "aPos");
            aUvTex = GLES20.glGetAttribLocation(programTex, "aUV");
            uMvpTex = GLES20.glGetUniformLocation(programTex, "uMVP");
            uTexTex = GLES20.glGetUniformLocation(programTex, "uTex");
        }

        buildCube();
        buildGridLines();

        bbBuf = ByteBuffer.allocateDirect(bbCapacity * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int w, int h) {
        width = w;
        height = h;
        GLES20.glViewport(0, 0, w, h);
        float ratio = (float) w / (float) h;
        Matrix.perspectiveM(projMatrix, 0, 45f, ratio, 0.1f, 100f);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);

        float az = azimuth;
        float el = elevation;
        float dirX = (float) (Math.cos(el) * Math.sin(az));
        float dirY = (float) Math.sin(el);
        float dirZ = (float) (Math.cos(el) * Math.cos(az));
        float eyeX = dirX * distance;
        float eyeY = dirY * distance;
        float eyeZ = dirZ * distance;
        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, 0, 0, 0, 0, 1, 0);
        Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0);

        // 相机在世界空间的 right / up
        float fx = -dirX, fy = -dirY, fz = -dirZ;
        float rx = -fz, rz = fx; // cross(fwd, (0,1,0)) = (-fz, 0, fx)
        float rl = (float) Math.sqrt(rx * rx + rz * rz);
        if (rl < 1e-6f) { rx = 1; rz = 0; rl = 1; }
        rx /= rl; rz /= rl;
        // up = cross(right, fwd) = (ry*fz - rz*fy, rz*fx - rx*fz, rx*fy - ry*fx)，ry=0
        float ux = -rz * fy;
        float uy = rz * fx - rx * fz;
        float uz = rx * fy;

        drawGrid();
        drawTiles(dirX, dirY, dirZ, rx, 0, rz, ux, uy, uz);
    }

    private void drawGrid() {
        if (programLine == 0 || lineBuf == null) return;
        GLES20.glUseProgram(programLine);
        GLES20.glUniformMatrix4fv(uMvpLine, 1, false, viewProjMatrix, 0);
        GLES20.glUniform3f(uColorLine, 0.35f, 0.35f, 0.45f);
        GLES20.glLineWidth(1f);

        lineBuf.position(0);
        GLES20.glEnableVertexAttribArray(aPosLine);
        GLES20.glVertexAttribPointer(aPosLine, 3, GLES20.GL_FLOAT, false, 0, lineBuf);
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, lineVertCount);
        GLES20.glDisableVertexAttribArray(aPosLine);
    }

    private void drawTiles(float camX, float camY, float camZ,
                           float rx, float ry, float rz, float ux, float uy, float uz) {
        final float tileSize = 0.86f;
        // 网格中心在原点，格子中心坐标 -1.5..1.5
        final float base = -1.5f;

        // 画立方体
        if (programCube != 0) {
            GLES20.glUseProgram(programCube);
            cubeVerts.position(0);
            GLES20.glEnableVertexAttribArray(aPosCube);
            GLES20.glVertexAttribPointer(aPosCube, 3, GLES20.GL_FLOAT, false, 6 * 4, cubeVerts);
            cubeVerts.position(3);
            GLES20.glEnableVertexAttribArray(aNormalCube);
            GLES20.glVertexAttribPointer(aNormalCube, 3, GLES20.GL_FLOAT, false, 6 * 4, cubeVerts);

            for (int x = 0; x < GameLogic.N; x++) {
                for (int y = 0; y < GameLogic.N; y++) {
                    for (int z = 0; z < GameLogic.N; z++) {
                        int v;
                        synchronized (logic) {
                            v = logic.board[x][y][z];
                        }
                        if (v == 0) continue;
                        float tx = base + x;
                        float ty = base + y;
                        float tz = base + z;
                        Matrix.setIdentityM(modelMatrix, 0);
                        Matrix.translateM(modelMatrix, 0, tx, ty, tz);
                        Matrix.scaleM(modelMatrix, 0, tileSize, tileSize, tileSize);
                        Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, modelMatrix, 0);
                        GLES20.glUniformMatrix4fv(uMvpCube, 1, false, mvpMatrix, 0);
                        GLES20.glUniformMatrix4fv(uModelCube, 1, false, modelMatrix, 0);
                        float[] col = colorFor(v);
                        GLES20.glUniform3f(uColorCube, col[0], col[1], col[2]);
                        GLES20.glUniform1f(uUseLightCube, 1f);
                        cubeIndex.position(0);
                        GLES20.glDrawElements(GLES20.GL_TRIANGLES, 36, GLES20.GL_UNSIGNED_SHORT, cubeIndex);
                    }
                }
            }
            GLES20.glDisableVertexAttribArray(aPosCube);
            GLES20.glDisableVertexAttribArray(aNormalCube);
        }

        // 画数字 billboard（带透明混合）
        if (programTex != 0) {
            GLES20.glUseProgram(programTex);
            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);

            bbBuf.clear();
            int baseVert = 0;
            for (int x = 0; x < GameLogic.N; x++) {
                for (int y = 0; y < GameLogic.N; y++) {
                    for (int z = 0; z < GameLogic.N; z++) {
                        int v;
                        synchronized (logic) {
                            v = logic.board[x][y][z];
                        }
                        if (v == 0) continue;
                        float tx = base + x;
                        float ty = base + y;
                        float tz = base + z;
                        // 朝相机方向偏移到方块外接球之外：方块半边长 0.43，
                        // 对角线顶点距中心 0.43*sqrt(3)≈0.745，取 0.8 确保斜视角时
                        // 数字不被方块自身的角遮挡，且深度测试能通过。
                        final float push = 0.8f;
                        float cx = tx + camX * push;
                        float cy = ty + camY * push;
                        float cz = tz + camZ * push;

                        float s = 0.40f;
                        // 两个三角形，顶点顺序：(x,y,z,u,v)
                        // 注意：Android Bitmap 原点在左上，GL 纹理 (0,0) 在左下，
                        // GLUtils.texImage2D 上传后纹理上下颠倒，故此处把 v 翻转
                        // （屏幕上方 +up 取 v=0 = Bitmap 顶部 = 文字顶部）。
                        // 三角1: 左下, 右下, 右上
                        putVert(cx - rx * s - ux * s, cy - ry * s - uy * s, cz - rz * s - uz * s, 0, 1);
                        putVert(cx + rx * s - ux * s, cy + ry * s - uy * s, cz + rz * s - uz * s, 1, 1);
                        putVert(cx + rx * s + ux * s, cy + ry * s + uy * s, cz + rz * s + uz * s, 1, 0);
                        // 三角2: 左下, 右上, 左上
                        putVert(cx - rx * s - ux * s, cy - ry * s - uy * s, cz - rz * s - uz * s, 0, 1);
                        putVert(cx + rx * s + ux * s, cy + ry * s + uy * s, cz + rz * s + uz * s, 1, 0);
                        putVert(cx - rx * s + ux * s, cy - ry * s + uy * s, cz - rz * s + uz * s, 0, 0);

                        baseVert += 6;
                    }
                }
            }
            bbBuf.flip();

            if (baseVert > 0) {
                // 设置属性指针（共享同一段缓冲，后续用 position 偏移）
                GLES20.glEnableVertexAttribArray(aPosTex);
                GLES20.glEnableVertexAttribArray(aUvTex);
                GLES20.glUniformMatrix4fv(uMvpTex, 1, false, viewProjMatrix, 0);
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
                GLES20.glUniform1i(uTexTex, 0);

                int vert = 0;
                for (int x = 0; x < GameLogic.N; x++) {
                    for (int y = 0; y < GameLogic.N; y++) {
                        for (int z = 0; z < GameLogic.N; z++) {
                            int v;
                            synchronized (logic) {
                                v = logic.board[x][y][z];
                            }
                            if (v == 0) continue;
                            int texId = getNumberTexture(v);
                            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId);
                            FloatBuffer sub = bbBuf.duplicate();
                            sub.position(vert * 5);
                            GLES20.glVertexAttribPointer(aPosTex, 3, GLES20.GL_FLOAT, false, 5 * 4, sub);
                            sub.position(vert * 5 + 3);
                            GLES20.glVertexAttribPointer(aUvTex, 2, GLES20.GL_FLOAT, false, 5 * 4, sub);
                            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6);
                            vert += 6;
                        }
                    }
                }
                GLES20.glDisableVertexAttribArray(aPosTex);
                GLES20.glDisableVertexAttribArray(aUvTex);
            }
            GLES20.glDisable(GLES20.GL_BLEND);
        }
    }

    private void putVert(float x, float y, float z, float u, float v) {
        bbBuf.put(x); bbBuf.put(y); bbBuf.put(z); bbBuf.put(u); bbBuf.put(v);
    }

    // ---------- 纹理 ----------

    private int getNumberTexture(int value) {
        Integer id = texMap.get(value);
        if (id != null) return id;
        int[] tex = new int[1];
        GLES20.glGenTextures(1, tex, 0);
        int tid = tex[0];
        Bitmap bmp = makeNumberBitmap(value);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tid);
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        bmp.recycle();
        texMap.put(value, tid);
        return tid;
    }

    private Bitmap makeNumberBitmap(int value) {
        int size = 128;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.drawARGB(0, 0, 0, 0);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(value <= 4 ? 0xFF776E65 : 0xFFFFFFFF);
        p.setTextSize(size * 0.44f);
        p.setTextAlign(Paint.Align.CENTER);
        String txt = String.valueOf(value);
        while (p.measureText(txt) > size * 0.92f && p.getTextSize() > 10f) {
            p.setTextSize(p.getTextSize() - 2f);
        }
        float y = size / 2f - (p.descent() + p.ascent()) / 2f;
        c.drawText(txt, size / 2f, y, p);
        return bmp;
    }

    // ---------- 颜色 ----------

    private float[] colorFor(int v) {
        int c;
        switch (v) {
            case 2: c = 0xeee4da; break;
            case 4: c = 0xede0c8; break;
            case 8: c = 0xf2b179; break;
            case 16: c = 0xf59563; break;
            case 32: c = 0xf67c5f; break;
            case 64: c = 0xf65e3b; break;
            case 128: c = 0xedcf72; break;
            case 256: c = 0xedcc61; break;
            case 512: c = 0xedc850; break;
            case 1024: c = 0xedc53f; break;
            case 2048: c = 0xedc22e; break;
            default: c = 0x3c3a32; break;
        }
        return new float[]{
                ((c >> 16) & 0xff) / 255f,
                ((c >> 8) & 0xff) / 255f,
                (c & 0xff) / 255f
        };
    }

    // ---------- 几何 ----------

    private void buildCube() {
        // 24 顶点，每顶点 pos(3)+normal(3)
        float[] v = new float[24 * 6];
        int p = 0;
        // +X
        p = face(v, p, 0.5f, -0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 1, 0, 0);
        // -X
        p = face(v, p, -0.5f, -0.5f, 0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, -0.5f, -0.5f, -0.5f, -0.5f, -1, 0, 0);
        // +Y
        p = face(v, p, -0.5f, 0.5f, -0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, -0.5f, 0, 1, 0);
        // -Y
        p = face(v, p, -0.5f, -0.5f, 0.5f, -0.5f, -0.5f, -0.5f, 0.5f, -0.5f, -0.5f, 0.5f, -0.5f, 0.5f, 0, -1, 0);
        // +Z
        p = face(v, p, -0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f, 0, 0, 1);
        // -Z
        p = face(v, p, 0.5f, -0.5f, -0.5f, -0.5f, -0.5f, -0.5f, -0.5f, 0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0, 0, -1);

        cubeVerts = ByteBuffer.allocateDirect(v.length * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        cubeVerts.put(v).position(0);

        short[] idx = {
                0, 1, 2, 0, 2, 3,
                4, 5, 6, 4, 6, 7,
                8, 9, 10, 8, 10, 11,
                12, 13, 14, 12, 14, 15,
                16, 17, 18, 16, 18, 19,
                20, 21, 22, 20, 22, 23
        };
        cubeIndex = ByteBuffer.allocateDirect(idx.length * 2)
                .order(ByteOrder.nativeOrder()).asShortBuffer();
        cubeIndex.put(idx).position(0);
    }

    private int face(float[] v, int p, float x0, float y0, float z0,
                     float x1, float y1, float z1,
                     float x2, float y2, float z2,
                     float x3, float y3, float z3,
                     float nx, float ny, float nz) {
        p = vert(v, p, x0, y0, z0, nx, ny, nz);
        p = vert(v, p, x1, y1, z1, nx, ny, nz);
        p = vert(v, p, x2, y2, z2, nx, ny, nz);
        p = vert(v, p, x3, y3, z3, nx, ny, nz);
        return p;
    }

    private int vert(float[] v, int p, float x, float y, float z, float nx, float ny, float nz) {
        v[p++] = x; v[p++] = y; v[p++] = z;
        v[p++] = nx; v[p++] = ny; v[p++] = nz;
        return p;
    }

    private void buildGridLines() {
        // 边界平面坐标：-2,-1,0,1,2
        float[] b = {-2f, -1f, 0f, 1f, 2f};
        java.util.ArrayList<Float> list = new java.util.ArrayList<Float>();
        // 沿 X 方向的线：固定 y,z
        for (int yi = 0; yi < b.length; yi++)
            for (int zi = 0; zi < b.length; zi++) {
                list.add(-2f); list.add(b[yi]); list.add(b[zi]);
                list.add(2f); list.add(b[yi]); list.add(b[zi]);
            }
        // 沿 Y 方向
        for (int xi = 0; xi < b.length; xi++)
            for (int zi = 0; zi < b.length; zi++) {
                list.add(b[xi]); list.add(-2f); list.add(b[zi]);
                list.add(b[xi]); list.add(2f); list.add(b[zi]);
            }
        // 沿 Z 方向
        for (int xi = 0; xi < b.length; xi++)
            for (int yi = 0; yi < b.length; yi++) {
                list.add(b[xi]); list.add(b[yi]); list.add(-2f);
                list.add(b[xi]); list.add(b[yi]); list.add(2f);
            }
        lineVertCount = list.size() / 3;
        float[] arr = new float[list.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = list.get(i);
        lineBuf = ByteBuffer.allocateDirect(arr.length * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        lineBuf.put(arr).position(0);
    }

    // ---------- 着色器源 ----------

    private static final String CUBE_VS =
            "attribute vec3 aPos;\n" +
            "attribute vec3 aNormal;\n" +
            "uniform mat4 uMVP;\n" +
            "uniform mat4 uModel;\n" +
            "varying vec3 vNormal;\n" +
            "void main(){\n" +
            "  vNormal = normalize(mat3(uModel) * aNormal);\n" +
            "  gl_Position = uMVP * vec4(aPos,1.0);\n" +
            "}\n";

    private static final String CUBE_FS =
            "precision mediump float;\n" +
            "varying vec3 vNormal;\n" +
            "uniform vec3 uColor;\n" +
            "uniform float uUseLight;\n" +
            "void main(){\n" +
            "  vec3 lightDir = normalize(vec3(0.5,0.8,0.6));\n" +
            "  float diff = uUseLight > 0.5 ? max(dot(normalize(vNormal), lightDir), 0.0) : 1.0;\n" +
            "  vec3 col = uColor * (0.35 + 0.65 * diff);\n" +
            "  gl_FragColor = vec4(col, 1.0);\n" +
            "}\n";

    private static final String LINE_VS =
            "attribute vec3 aPos;\n" +
            "uniform mat4 uMVP;\n" +
            "void main(){ gl_Position = uMVP * vec4(aPos,1.0); }\n";

    private static final String LINE_FS =
            "precision mediump float;\n" +
            "uniform vec3 uColor;\n" +
            "void main(){ gl_FragColor = vec4(uColor,1.0); }\n";

    private static final String TEX_VS =
            "attribute vec3 aPos;\n" +
            "attribute vec2 aUV;\n" +
            "uniform mat4 uMVP;\n" +
            "varying vec2 vUV;\n" +
            "void main(){ vUV = aUV; gl_Position = uMVP * vec4(aPos,1.0); }\n";

    private static final String TEX_FS =
            "precision mediump float;\n" +
            "varying vec2 vUV;\n" +
            "uniform sampler2D uTex;\n" +
            "void main(){ gl_FragColor = texture2D(uTex, vUV); }\n";

    // ---------- 着色器编译 ----------

    private int loadShader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        if (s == 0) return 0;
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] status = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) {
            Log.e(TAG, "shader compile error: " + GLES20.glGetShaderInfoLog(s));
            GLES20.glDeleteShader(s);
            return 0;
        }
        return s;
    }

    private int createProgram(String vsSrc, String fsSrc) {
        int vs = loadShader(GLES20.GL_VERTEX_SHADER, vsSrc);
        int fs = loadShader(GLES20.GL_FRAGMENT_SHADER, fsSrc);
        if (vs == 0 || fs == 0) return 0;
        int prog = GLES20.glCreateProgram();
        if (prog == 0) return 0;
        GLES20.glAttachShader(prog, vs);
        GLES20.glAttachShader(prog, fs);
        GLES20.glLinkProgram(prog);
        int[] status = new int[1];
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, status, 0);
        if (status[0] == 0) {
            Log.e(TAG, "program link error: " + GLES20.glGetProgramInfoLog(prog));
            GLES20.glDeleteProgram(prog);
            return 0;
        }
        return prog;
    }
}
