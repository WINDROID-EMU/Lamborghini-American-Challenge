package com.retroporting.lamborghini;

import android.content.pm.ActivityInfo;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import org.libsdl.app.SDLActivity;

public class MainActivity extends SDLActivity {
    @Override
    protected String[] getLibraries() {
        return new String[] { "main" };
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        stageEmbeddedAssets();
        super.onCreate(savedInstanceState);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        overlay = new FrameLayout(this);
        overlay.setVisibility(View.VISIBLE);
        menuTouchOverlay = createMenuTouchOverlay();
        addContentView(menuTouchOverlay, new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        addContentView(overlay, new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        addNitroOverlay();
        addOverlayButton("dpad_left.png", Gravity.BOTTOM | Gravity.LEFT, 20, 24, 92, 92, KeyEvent.KEYCODE_DPAD_LEFT);
        addOverlayButton("dpad_right.png", Gravity.BOTTOM | Gravity.LEFT, 120, 24, 92, 92, KeyEvent.KEYCODE_DPAD_RIGHT);
        addOverlayButton("btn_select.png", Gravity.TOP | Gravity.CENTER_HORIZONTAL, -48, 12, 76, 30, KeyEvent.KEYCODE_SHIFT_RIGHT);
        addOverlayButton("btn_start.png", Gravity.TOP | Gravity.CENTER_HORIZONTAL, 48, 12, 76, 30, KeyEvent.KEYCODE_ENTER);
        addControlsToggleButton();
        android.content.SharedPreferences prefs = getSharedPreferences("ra_prefs", MODE_PRIVATE);
        String raUser = prefs.getString("ra_user", "");
        String raToken = prefs.getString("ra_token", "");
        if (!raUser.isEmpty() && !raToken.isEmpty()) {
            nativeSetRaCredentials(raUser, raToken);
        }
        hideSystemUI();
    }

    private FrameLayout overlay;
    private View menuTouchOverlay;
    private boolean controlsVisible = true;
    private final Handler racePollHandler = new Handler(Looper.getMainLooper());
    private native boolean nativeIsInRace();
    private native void nativeSetRaCredentials(String user, String token);

    private void addControlsToggleButton() {
        android.widget.TextView toggle = new android.widget.TextView(this);
        toggle.setText("PAD");
        toggle.setTextColor(0xFFFFFFFF);
        toggle.setTextSize(11);
        toggle.setBackgroundColor(0x66000000);
        int pad = (int) (8 * getResources().getDisplayMetrics().density);
        toggle.setPadding(pad, pad / 2, pad, pad / 2);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP | Gravity.LEFT);
        lp.leftMargin = (int) (14 * getResources().getDisplayMetrics().density);
        lp.topMargin = (int) (12 * getResources().getDisplayMetrics().density);
        toggle.setOnClickListener(v -> {
            controlsVisible = !controlsVisible;
            if (overlay != null) {
                overlay.setVisibility(controlsVisible ? View.VISIBLE : View.GONE);
            }
        });
        addContentView(toggle, lp);
    }

    private void pulseKey(int keyCode) {
        SDLActivity.onNativeKeyDown(keyCode);
        racePollHandler.postDelayed(() -> SDLActivity.onNativeKeyUp(keyCode), 75);
    }

    private View createMenuTouchOverlay() {
        View v = new View(this);
        final float stepPx = 44f * getResources().getDisplayMetrics().density;
        final float[] last = new float[2];
        final boolean[] moved = new boolean[1];
        v.setOnTouchListener((view, ev) -> {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                last[0] = ev.getX();
                last[1] = ev.getY();
                moved[0] = false;
                return true;
            } else if (action == MotionEvent.ACTION_POINTER_DOWN && ev.getPointerCount() == 2) {
                moved[0] = true;
                pulseKey(KeyEvent.KEYCODE_X);
                return true;
            } else if (action == MotionEvent.ACTION_MOVE) {
                float dx = ev.getX() - last[0];
                float dy = ev.getY() - last[1];
                if (Math.abs(dx) >= stepPx) {
                    moved[0] = true;
                    pulseKey(dx > 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT);
                    last[0] = ev.getX();
                }
                if (Math.abs(dy) >= stepPx) {
                    moved[0] = true;
                    pulseKey(dy > 0 ? KeyEvent.KEYCODE_DPAD_DOWN : KeyEvent.KEYCODE_DPAD_UP);
                    last[1] = ev.getY();
                }
                return true;
            } else if (action == MotionEvent.ACTION_UP && !moved[0]) {
                pulseKey(KeyEvent.KEYCODE_Z);
                pulseKey(KeyEvent.KEYCODE_ENTER);
                return true;
            }
            return true;
        });
        return v;
    }

    private void startRacePoll() {
        racePollHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                boolean inRace = nativeIsInRace();
                if (overlay != null) {
                    overlay.setVisibility(inRace ? View.VISIBLE : View.GONE);
                }
                if (menuTouchOverlay != null) {
                    menuTouchOverlay.setVisibility(inRace ? View.GONE : View.VISIBLE);
                }
                racePollHandler.postDelayed(this, 250);
            }
        }, 250);
    }

    private void addNitroOverlay() {
        addOverlayButton("gas_btn.png", Gravity.BOTTOM | Gravity.RIGHT, 24, 24, 96, 96, KeyEvent.KEYCODE_Z);
        addOverlayButton("nitro_btn.png", Gravity.BOTTOM | Gravity.RIGHT, 132, 34, 80, 80, KeyEvent.KEYCODE_X);
    }

    private void addOverlayButton(String assetName, int gravity, int hMarginDp, int vMarginDp, int wDp, int hDp, int keyCode) {
        if (overlay == null) return;
        ImageView btn = new ImageView(this);
        try (InputStream is = getAssets().open(assetName)) {
            Bitmap bmp = BitmapFactory.decodeStream(is);
            btn.setImageBitmap(bmp);
        } catch (IOException ignored) {
            return;
        }
        btn.setAlpha(0.65f);
        float d = getResources().getDisplayMetrics().density;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (wDp * d), (int) (hDp * d), gravity);
        if ((gravity & Gravity.LEFT) == Gravity.LEFT) {
            lp.leftMargin = (int) (hMarginDp * d);
        } else if ((gravity & Gravity.RIGHT) == Gravity.RIGHT) {
            lp.rightMargin = (int) (hMarginDp * d);
        } else {
            lp.leftMargin = (int) (hMarginDp * d);
        }
        if ((gravity & Gravity.TOP) == Gravity.TOP) {
            lp.topMargin = (int) (vMarginDp * d);
        } else {
            lp.bottomMargin = (int) (vMarginDp * d);
        }
        btn.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                v.setAlpha(1.0f);
                v.setScaleX(0.92f);
                v.setScaleY(0.92f);
                SDLActivity.onNativeKeyDown(keyCode);
                return true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                    || action == MotionEvent.ACTION_POINTER_UP) {
                v.setAlpha(0.65f);
                v.setScaleX(1.0f);
                v.setScaleY(1.0f);
                SDLActivity.onNativeKeyUp(keyCode);
                return true;
            }
            return false;
        });
        overlay.addView(btn, lp);
    }

    @Override
    protected void onResume() {
        super.onResume();
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        hideSystemUI();
    }

    @Override
    public void setOrientationBis(int w, int h, boolean resizable, String hint) {
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemUI();
        }
    }

    @SuppressWarnings("deprecation")
    private void hideSystemUI() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                controller.setSystemBarsBehavior(
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN);
        }
    }

    private void stageEmbeddedAssets() {
        File internalDir = getFilesDir();
        copyAssetIfMissing("LA.smc", new File(internalDir, "LA.smc"));
        copyAssetIfMissing("rom.cfg", new File(internalDir, "rom.cfg"));
        copyAssetIfMissing("config.ini", new File(internalDir, "config.ini"));
        File imgDir = new File(internalDir, "assets/img");
        if (!imgDir.exists()) {
            imgDir.mkdirs();
        }
        copyAssetIfMissing("assets/img/boxart.tga", new File(imgDir, "boxart.tga"));
    }

    private void copyAssetIfMissing(String assetPath, File dst) {
        if (dst.exists() && dst.length() > 0) {
            return;
        }
        AssetManager am = getAssets();
        try (InputStream in = am.open(assetPath);
             FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        } catch (IOException ignored) {
        }
    }
}
