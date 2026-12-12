package com.gpsstamp.camera;

import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Surface;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * OpenGL pipeline used in video mode. Camera frames arrive in a {@link SurfaceTexture}; each frame is drawn
 * to the on-screen preview surface and, while recording, to the video encoder's input surface with the
 * GPS stamp bitmap blended on top, so the stamp is burned into the recorded video.
 */
final class VideoPipeline {
    private static final int EGL_RECORDABLE_ANDROID = 0x3142;

    private static final String VS =
            "uniform mat4 uTex;\n" +
            "attribute vec4 aPos;\n" +
            "attribute vec4 aTex;\n" +
            "varying vec2 vTex;\n" +
            "void main() { gl_Position = aPos; vTex = (uTex * aTex).xy; }\n";
    private static final String FS_OES =
            "#extension GL_OES_EGL_image_external : require\n" +
            "precision mediump float;\n" +
            "varying vec2 vTex;\n" +
            "uniform samplerExternalOES sTex;\n" +
            "void main() { gl_FragColor = texture2D(sTex, vTex); }\n";
    private static final String FS_2D =
            "precision mediump float;\n" +
            "varying vec2 vTex;\n" +
            "uniform sampler2D sTex;\n" +
            "void main() { gl_FragColor = texture2D(sTex, vTex); }\n";

    private static final float[] POS = {-1, -1, 1, -1, -1, 1, 1, 1};
    private static final float[] TEX = {0, 0, 1, 0, 0, 1, 1, 1};
    /** Bitmaps are stored top row first, so the overlay samples with t flipped. */
    private static final float[] TEX_FLIP = {0, 1, 1, 1, 0, 0, 1, 0};
    private static final float[] IDENTITY = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};

    private final HandlerThread thread = new HandlerThread("video-gl");
    private final Handler gl;

    private EGLDisplay dpy = EGL14.EGL_NO_DISPLAY;
    private EGLContext ctx = EGL14.EGL_NO_CONTEXT;
    private EGLConfig config;
    private EGLSurface displaySurface = EGL14.EGL_NO_SURFACE;
    private EGLSurface encoderSurface = EGL14.EGL_NO_SURFACE;
    private int dispW, dispH, encW, encH;

    private int oesProgram, texProgram, oesTex, overlayTex;
    private boolean overlayReady;
    private SurfaceTexture surfaceTexture;
    private final float[] texMatrix = new float[16];
    private FloatBuffer posBuf, texBuf, texFlipBuf;
    private volatile Throwable error;

    VideoPipeline() {
        thread.start();
        gl = new Handler(thread.getLooper());
        posBuf = floats(POS);
        texBuf = floats(TEX);
        texFlipBuf = floats(TEX_FLIP);
    }

    /** Sets up EGL on the preview surface and returns the SurfaceTexture the camera should render into. */
    SurfaceTexture start(final Surface display, final int w, final int h) {
        runSync(new Runnable() {
            @Override public void run() {
                setupEgl();
                displaySurface = windowSurface(display);
                dispW = w;
                dispH = h;
                makeCurrent(displaySurface);
                oesProgram = program(VS, FS_OES);
                texProgram = program(VS, FS_2D);
                int[] t = new int[2];
                GLES20.glGenTextures(2, t, 0);
                oesTex = t[0];
                overlayTex = t[1];
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTex);
                texParams(GLES11Ext.GL_TEXTURE_EXTERNAL_OES);
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTex);
                texParams(GLES20.GL_TEXTURE_2D);
                surfaceTexture = new SurfaceTexture(oesTex);
                surfaceTexture.setOnFrameAvailableListener(new SurfaceTexture.OnFrameAvailableListener() {
                    @Override public void onFrameAvailable(SurfaceTexture st) { drawFrame(); }
                }, gl);
            }
        });
        if (error != null) throw new RuntimeException("Video preview failed: " + error.getMessage(), error);
        return surfaceTexture;
    }

    void setDisplaySize(final int w, final int h) {
        gl.post(new Runnable() {
            @Override public void run() { dispW = w; dispH = h; }
        });
    }

    /** Starts drawing frames into the encoder's input surface. */
    void setEncoder(final Surface s, final int w, final int h) {
        runSync(new Runnable() {
            @Override public void run() {
                encoderSurface = windowSurface(s);
                encW = w;
                encH = h;
            }
        });
        if (error != null) throw new RuntimeException("Encoder surface failed: " + error.getMessage(), error);
    }

    void clearEncoder() {
        runSync(new Runnable() {
            @Override public void run() {
                if (encoderSurface != EGL14.EGL_NO_SURFACE) {
                    makeCurrent(displaySurface);
                    EGL14.eglDestroySurface(dpy, encoderSurface);
                    encoderSurface = EGL14.EGL_NO_SURFACE;
                }
            }
        });
    }

    /** Replaces the stamp overlay (premultiplied ARGB, encoder-sized). The bitmap is recycled after upload. */
    void setOverlay(final Bitmap b) {
        gl.post(new Runnable() {
            @Override public void run() {
                if (dpy == EGL14.EGL_NO_DISPLAY || b.isRecycled()) return;
                makeCurrent(displaySurface);
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTex);
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0);
                overlayReady = true;
                b.recycle();
            }
        });
    }

    void release() {
        runSync(new Runnable() {
            @Override public void run() {
                if (surfaceTexture != null) {
                    surfaceTexture.setOnFrameAvailableListener(null);
                    surfaceTexture.release();
                    surfaceTexture = null;
                }
                if (dpy != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                    if (encoderSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(dpy, encoderSurface);
                    if (displaySurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(dpy, displaySurface);
                    EGL14.eglDestroyContext(dpy, ctx);
                    EGL14.eglReleaseThread();
                    EGL14.eglTerminate(dpy);
                }
                encoderSurface = displaySurface = EGL14.EGL_NO_SURFACE;
                ctx = EGL14.EGL_NO_CONTEXT;
                dpy = EGL14.EGL_NO_DISPLAY;
            }
        });
        thread.quitSafely();
    }

    // ---------------------------------------------------------------- GL thread

    private void drawFrame() {
        if (dpy == EGL14.EGL_NO_DISPLAY || surfaceTexture == null) return;
        try {
            makeCurrent(displaySurface);
            surfaceTexture.updateTexImage();
            surfaceTexture.getTransformMatrix(texMatrix);

            GLES20.glViewport(0, 0, dispW, dispH);
            drawCamera();
            EGL14.eglSwapBuffers(dpy, displaySurface);

            if (encoderSurface != EGL14.EGL_NO_SURFACE) {
                makeCurrent(encoderSurface);
                GLES20.glViewport(0, 0, encW, encH);
                drawCamera();
                if (overlayReady) drawOverlay();
                EGLExt.eglPresentationTimeANDROID(dpy, encoderSurface, surfaceTexture.getTimestamp());
                EGL14.eglSwapBuffers(dpy, encoderSurface);
            }
        } catch (RuntimeException e) {
            error = e;
        }
    }

    private void drawCamera() {
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glUseProgram(oesProgram);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTex);
        draw(oesProgram, texBuf, texMatrix);
    }

    private void drawOverlay() {
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glUseProgram(texProgram);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTex);
        draw(texProgram, texFlipBuf, IDENTITY);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    private void draw(int program, FloatBuffer tex, float[] matrix) {
        int aPos = GLES20.glGetAttribLocation(program, "aPos");
        int aTex = GLES20.glGetAttribLocation(program, "aTex");
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uTex"), 1, false, matrix, 0);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "sTex"), 0);
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, posBuf);
        GLES20.glEnableVertexAttribArray(aTex);
        GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 0, tex);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(aPos);
        GLES20.glDisableVertexAttribArray(aTex);
    }

    private void setupEgl() {
        dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] ver = new int[2];
        if (!EGL14.eglInitialize(dpy, ver, 0, ver, 1)) throw new RuntimeException("eglInitialize failed");
        int[] attribs = {
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL_RECORDABLE_ANDROID, 1,
                EGL14.EGL_NONE
        };
        EGLConfig[] configs = new EGLConfig[1];
        int[] num = new int[1];
        if (!EGL14.eglChooseConfig(dpy, attribs, 0, configs, 0, 1, num, 0) || num[0] == 0)
            throw new RuntimeException("No suitable EGL config");
        config = configs[0];
        ctx = EGL14.eglCreateContext(dpy, config, EGL14.EGL_NO_CONTEXT,
                new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        if (ctx == null || ctx == EGL14.EGL_NO_CONTEXT) throw new RuntimeException("eglCreateContext failed");
    }

    private EGLSurface windowSurface(Surface s) {
        EGLSurface es = EGL14.eglCreateWindowSurface(dpy, config, s, new int[]{EGL14.EGL_NONE}, 0);
        if (es == null || es == EGL14.EGL_NO_SURFACE)
            throw new RuntimeException("eglCreateWindowSurface failed: 0x" + Integer.toHexString(EGL14.eglGetError()));
        return es;
    }

    private void makeCurrent(EGLSurface s) {
        if (!EGL14.eglMakeCurrent(dpy, s, s, ctx)) throw new RuntimeException("eglMakeCurrent failed");
    }

    private static void texParams(int target) {
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
    }

    private static int program(String vs, String fs) {
        int v = shader(GLES20.GL_VERTEX_SHADER, vs), f = shader(GLES20.GL_FRAGMENT_SHADER, fs);
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, v);
        GLES20.glAttachShader(p, f);
        GLES20.glLinkProgram(p);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) throw new RuntimeException("Program link failed: " + GLES20.glGetProgramInfoLog(p));
        return p;
    }

    private static int shader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) throw new RuntimeException("Shader compile failed: " + GLES20.glGetShaderInfoLog(s));
        return s;
    }

    private static FloatBuffer floats(float[] a) {
        FloatBuffer b = ByteBuffer.allocateDirect(a.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        b.put(a).position(0);
        return b;
    }

    private void runSync(final Runnable r) {
        final CountDownLatch done = new CountDownLatch(1);
        error = null;
        boolean posted = gl.post(new Runnable() {
            @Override public void run() {
                try {
                    r.run();
                } catch (Throwable t) {
                    error = t;
                } finally {
                    done.countDown();
                }
            }
        });
        if (!posted) return;
        try {
            done.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
        }
    }
}
