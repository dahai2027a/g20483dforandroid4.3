package com.game.g20483d;

import android.content.Context;
import android.opengl.GLSurfaceView;
import android.view.MotionEvent;

/** GLSurfaceView：负责 GLES2 上下文与触控旋转视角。 */
class GameView extends GLSurfaceView {

    private final GameRenderer renderer;
    private float lastX, lastY;

    GameView(Context context, GameLogic logic) {
        super(context);
        setEGLContextClientVersion(2);
        setEGLConfigChooser(8, 8, 8, 8, 16, 0);
        renderer = new GameRenderer(logic);
        setRenderer(renderer);
        setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                lastX = x;
                lastY = y;
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = x - lastX;
                float dy = y - lastY;
                lastX = x;
                lastY = y;
                renderer.rotate(dx, dy);
                break;
        }
        return true;
    }
}
