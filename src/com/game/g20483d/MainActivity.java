package com.game.g20483d;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** 主界面：底层 GLSurfaceView + 顶层 UI（分数、方向按钮、重开）。 */
public class MainActivity extends Activity {

    private GameLogic logic;
    private GameView gameView;
    private TextView scoreView;
    private TextView bestView;
    private TextView statusView;
    private int best;
    private boolean winNotified;
    private SharedPreferences prefs;

    private static final String PREFS = "g2048_3d";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);

        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        best = prefs.getInt("best", 0);
        logic = new GameLogic();

        gameView = new GameView(this, logic);
        gameView.setKeepScreenOn(true);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        // 顶部信息条
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        topLp.gravity = Gravity.TOP;
        topBar.setLayoutParams(topLp);
        topBar.setPadding(16, 16, 16, 16);

        scoreView = makeInfoText("分数\n0", 18);
        bestView = makeInfoText("最高\n" + best, 18);
        Button newBtn = makeButton("重开");
        newBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                logic.reset();
                winNotified = false;
                updateScore();
                statusView.setText("");
                Toast.makeText(MainActivity.this, "新游戏开始", Toast.LENGTH_SHORT).show();
            }
        });

        topBar.addView(scoreView, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        topBar.addView(bestView, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        topBar.addView(newBtn);

        // 状态提示
        statusView = new TextView(this);
        statusView.setTextColor(Color.parseColor("#FFD54F"));
        statusView.setTextSize(22);
        statusView.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams statusLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        statusLp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        statusLp.topMargin = 90;
        statusView.setLayoutParams(statusLp);
        statusView.setShadowLayer(4, 2, 2, Color.BLACK);

        // 底部方向按钮区
        LinearLayout bottomPanel = new LinearLayout(this);
        bottomPanel.setOrientation(LinearLayout.VERTICAL);
        bottomPanel.setGravity(Gravity.CENTER_HORIZONTAL);
        bottomPanel.setPadding(16, 16, 16, 24);
        FrameLayout.LayoutParams botLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        botLp.gravity = Gravity.BOTTOM;
        bottomPanel.setLayoutParams(botLp);

        TextView hint = new TextView(this);
        hint.setText("拖拽旋转视角  |  按下方向移动方块");
        hint.setTextColor(Color.LTGRAY);
        hint.setTextSize(12);
        hint.setGravity(Gravity.CENTER);
        bottomPanel.addView(hint);

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setGravity(Gravity.CENTER);
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setGravity(Gravity.CENTER);

        row1.addView(makeDirButton("X-", 0));
        row1.addView(makeDirButton("X+", 1));
        row1.addView(makeDirButton("Y-", 2));
        row2.addView(makeDirButton("Y+", 3));
        row2.addView(makeDirButton("Z-", 4));
        row2.addView(makeDirButton("Z+", 5));

        bottomPanel.addView(row1);
        bottomPanel.addView(row2);

        root.addView(gameView);
        root.addView(topBar);
        root.addView(statusView);
        root.addView(bottomPanel);
        setContentView(root);

        updateScore();
    }

    private TextView makeInfoText(String text, float size) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(size);
        tv.setGravity(Gravity.CENTER);
        return tv;
    }

    private Button makeButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        return b;
    }

    private Button makeDirButton(String label, final int dir) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(18);
        b.setMinWidth(140);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doMove(dir);
            }
        });
        return b;
    }

    private void doMove(int dir) {
        if (logic.over) {
            Toast.makeText(this, "游戏结束，请点“重开”", Toast.LENGTH_SHORT).show();
            return;
        }
        if (logic.move(dir)) {
            updateScore();
            if (logic.won && !winNotified) {
                winNotified = true;
                statusView.setText("达成 2048！可继续挑战");
                Toast.makeText(this, "你赢了！达成 2048", Toast.LENGTH_LONG).show();
            }
            if (logic.over) {
                statusView.setText("游戏结束");
                Toast.makeText(this, "游戏结束", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void updateScore() {
        scoreView.setText("分数\n" + logic.score);
        if (logic.score > best) {
            best = logic.score;
            prefs.edit().putInt("best", best).apply();
        }
        bestView.setText("最高\n" + best);
    }

    @Override
    protected void onResume() {
        super.onResume();
        gameView.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        gameView.onPause();
        prefs.edit().putInt("best", best).apply();
    }
}
