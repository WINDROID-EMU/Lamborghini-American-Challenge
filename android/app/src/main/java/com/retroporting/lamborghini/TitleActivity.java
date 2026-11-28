package com.retroporting.lamborghini;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;
import org.json.JSONArray;
import org.json.JSONObject;

public class TitleActivity extends Activity {
    private static final String PREFS_NAME = "ra_prefs";
    private static final String RA_API = "https://retroachievements.org/dorequest.php";
    private static final String USER_AGENT = "LamborghiniAmericanSNESRecomp/0.1.0";
    private boolean launched = false;
    private TextView raUserLabel;
    private MediaPlayer introPlayer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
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

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        ImageView bg = new ImageView(this);
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        try (InputStream is = getAssets().open("title_screen.png")) {
            Bitmap bmp = BitmapFactory.decodeStream(is);
            bg.setImageBitmap(bmp);
        } catch (IOException ignored) {
        }
        root.addView(bg, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT));

        TextView prompt = new TextView(this);
        prompt.setText("TOQUE NA TELA PARA JOGAR");
        prompt.setTextColor(Color.WHITE);
        prompt.setTextSize(20);
        prompt.setTypeface(Typeface.DEFAULT_BOLD);
        prompt.setShadowLayer(6f, 2f, 2f, Color.BLACK);
        prompt.setGravity(Gravity.CENTER);

        AlphaAnimation blink = new AlphaAnimation(1.0f, 0.25f);
        blink.setDuration(750);
        blink.setRepeatMode(Animation.REVERSE);
        blink.setRepeatCount(Animation.INFINITE);
        prompt.startAnimation(blink);

        FrameLayout.LayoutParams lpText = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lpText.bottomMargin = 48;
        root.addView(prompt, lpText);

        float d = getResources().getDisplayMetrics().density;
        LinearLayout raBox = new LinearLayout(this);
        raBox.setOrientation(LinearLayout.VERTICAL);
        raBox.setGravity(Gravity.CENTER_HORIZONTAL);

        ImageView trophy = new ImageView(this);
        try (InputStream is = getAssets().open("trophy.png")) {
            trophy.setImageBitmap(BitmapFactory.decodeStream(is));
        } catch (IOException ignored) {
        }
        int trophyPx = (int) (52 * d);
        raBox.addView(trophy, new LinearLayout.LayoutParams(trophyPx, trophyPx));

        raUserLabel = new TextView(this);
        raUserLabel.setTextColor(Color.WHITE);
        raUserLabel.setTextSize(12);
        raUserLabel.setTypeface(Typeface.DEFAULT_BOLD);
        raUserLabel.setShadowLayer(4f, 1f, 1f, Color.BLACK);
        raUserLabel.setGravity(Gravity.CENTER);
        raBox.addView(raUserLabel);

        updateRaButtonLabel();
        raBox.setOnClickListener(v -> onRaButtonClicked());
        FrameLayout.LayoutParams lpRa = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP | Gravity.RIGHT);
        lpRa.topMargin = (int) (14 * d);
        lpRa.rightMargin = (int) (18 * d);
        root.addView(raBox, lpRa);

        root.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                startGame();
                return true;
            }
            return false;
        });

        setContentView(root);
        playIntroMusicOnce();
        hideSystemUI();
    }

    private void playIntroMusicOnce() {
        try {
            AssetFileDescriptor afd = getAssets().openFd("title_intro.mp3");
            introPlayer = new MediaPlayer();
            introPlayer.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
            introPlayer.setLooping(false);
            introPlayer.setOnCompletionListener(mp -> stopIntroMusic());
            introPlayer.prepare();
            introPlayer.start();
        } catch (Exception ignored) {
            stopIntroMusic();
        }
    }

    private void stopIntroMusic() {
        if (introPlayer != null) {
            try {
                if (introPlayer.isPlaying()) introPlayer.stop();
            } catch (Exception ignored) {
            }
            try {
                introPlayer.release();
            } catch (Exception ignored) {
            }
            introPlayer = null;
        }
    }

    private void updateRaButtonLabel() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String user = prefs.getString("ra_user", "");
        String token = prefs.getString("ra_token", "");
        if (!user.isEmpty() && !token.isEmpty()) {
            raUserLabel.setText(user);
            raUserLabel.setVisibility(View.VISIBLE);
        } else {
            raUserLabel.setText("");
            raUserLabel.setVisibility(View.GONE);
        }
    }

    private void onRaButtonClicked() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String user = prefs.getString("ra_user", "");
        String token = prefs.getString("ra_token", "");
        if (!user.isEmpty() && !token.isEmpty()) {
            fetchAndShowAchievements(user, token);
        } else {
            showLoginDialog();
        }
    }

    private void showLoginDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (16 * getResources().getDisplayMetrics().density);
        box.setPadding(p, p, p, p);

        EditText userInput = new EditText(this);
        userInput.setHint("Usuário RetroAchievements");
        box.addView(userInput);

        EditText passInput = new EditText(this);
        passInput.setHint("Senha");
        passInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.addView(passInput);

        new AlertDialog.Builder(this)
            .setTitle("Login RetroAchievements")
            .setView(box)
            .setPositiveButton("Entrar", (d, w) -> {
                String u = userInput.getText().toString().trim();
                String pw = passInput.getText().toString();
                if (!u.isEmpty() && !pw.isEmpty()) {
                    performLogin(u, pw);
                }
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    private void performLogin(String user, String pass) {
        Toast.makeText(this, "Conectando ao RetroAchievements...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                String q = RA_API + "?r=login2&u=" + URLEncoder.encode(user, "UTF-8")
                    + "&p=" + URLEncoder.encode(pass, "UTF-8");
                JSONObject res = new JSONObject(httpGet(q));
                if (res.optBoolean("Success", false)) {
                    String canonUser = res.optString("User", user);
                    String token = res.optString("Token", "");
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putString("ra_user", canonUser)
                        .putString("ra_token", token)
                        .apply();
                    runOnUiThread(() -> {
                        updateRaButtonLabel();
                        fetchAndShowAchievements(canonUser, token);
                    });
                } else {
                    String err = res.optString("Error", "Falha no login");
                    runOnUiThread(() -> Toast.makeText(this, err, Toast.LENGTH_LONG).show());
                }
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Erro de rede: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void fetchAndShowAchievements(String user, String token) {
        Toast.makeText(this, "Carregando conquistas...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                String md5 = computeAssetMd5("LA.smc");
                JSONObject gidRes = new JSONObject(httpGet(RA_API + "?r=gameid&m=" + md5));
                int gameId = gidRes.optInt("GameID", 0);
                if (gameId <= 0) {
                    gameId = 989; /* Fallback para o set oficial USA (Lamborghini American Challenge SNES) */
                }
                String patchUrl = RA_API + "?r=patch&u=" + URLEncoder.encode(user, "UTF-8")
                    + "&t=" + URLEncoder.encode(token, "UTF-8") + "&g=" + gameId;
                JSONObject patchRes = new JSONObject(httpGet(patchUrl));
                JSONObject patchData = patchRes.optJSONObject("PatchData");
                String gameTitle = patchData != null ? patchData.optString("Title", "Lamborghini American") : "Lamborghini American";
                JSONArray ach = patchData != null ? patchData.optJSONArray("Achievements") : null;

                java.util.List<JSONObject> unlockedList = new java.util.ArrayList<>();
                java.util.List<JSONObject> lockedList = new java.util.ArrayList<>();
                if (ach != null) {
                    for (int i = 0; i < ach.length(); i++) {
                        JSONObject a = ach.getJSONObject(i);
                        boolean isUnlocked = a.optInt("Flags", 0) == 3 && a.optBoolean("Unlocked", false);
                        if (isUnlocked) {
                            unlockedList.add(a);
                        } else {
                            lockedList.add(a);
                        }
                    }
                }
                runOnUiThread(() -> showXbox360AchievementsDialog(gameTitle, user, unlockedList, lockedList));
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Erro ao buscar conquistas: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void showNoGamePopup(String user, String md5) {
        String msg = "Conectado como: " + user + "\n\n"
            + "Esta ROM traduzida (MD5: " + md5 + ") não possui um set oficial vinculado no RetroAchievements (GameID = 0).";
        new AlertDialog.Builder(this)
            .setTitle("RetroAchievements — Conquistas")
            .setMessage(msg)
            .setPositiveButton("Fechar", null)
            .show();
    }

    private GradientDrawable roundedBox(int bgColor, int strokeColor, int strokePx, float radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColor);
        gd.setCornerRadius(radiusPx);
        if (strokePx > 0) {
            gd.setStroke(strokePx, strokeColor);
        }
        return gd;
    }

    private void showXbox360AchievementsDialog(
            String gameTitle,
            String user,
            java.util.List<JSONObject> unlockedList,
            java.util.List<JSONObject> lockedList) {
        float d = getResources().getDisplayMetrics().density;

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundedBox(0xFF161B22, 0xFF52B043, (int) (2 * d), 18 * d));
        int p = (int) (14 * d);
        card.setPadding(p, p, p, p);

        // Xbox 360 Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackground(roundedBox(0xFF1F2733, 0, 0, 12 * d));
        header.setPadding((int) (12 * d), (int) (10 * d), (int) (12 * d), (int) (10 * d));

        TextView titleTv = new TextView(this);
        titleTv.setText(gameTitle + "  •  " + user);
        titleTv.setTextColor(Color.WHITE);
        titleTv.setTextSize(15);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lpTitle = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        header.addView(titleTv, lpTitle);

        TextView countTv = new TextView(this);
        countTv.setText(unlockedList.size() + " / " + (unlockedList.size() + lockedList.size()));
        countTv.setTextColor(0xFF7CE85B);
        countTv.setTextSize(14);
        countTv.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(countTv);
        card.addView(header);

        ScrollView sv = new ScrollView(this);
        LinearLayout.LayoutParams lpSv = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, (int) (220 * d));
        lpSv.topMargin = (int) (10 * d);
        lpSv.bottomMargin = (int) (10 * d);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);

        addSectionHeader(list, "DESBLOQUEADAS (" + unlockedList.size() + ")", 0xFF7CE85B, d);
        if (unlockedList.isEmpty()) {
            addEmptyRow(list, "Nenhuma conquista desbloqueada ainda.", d);
        } else {
            for (JSONObject a : unlockedList) {
                addAchievementRow(list, a, true, d);
            }
        }

        addSectionHeader(list, "FALTAM DESBLOQUEAR (" + lockedList.size() + ")", 0xFFB0BAC9, d);
        if (lockedList.isEmpty()) {
            addEmptyRow(list, "Todas as conquistas concluídas!", d);
        } else {
            for (JSONObject a : lockedList) {
                addAchievementRow(list, a, false, d);
            }
        }

        sv.addView(list);
        card.addView(sv, lpSv);

        // Footer buttons
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.RIGHT);

        AlertDialog dialog = new AlertDialog.Builder(this).create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        Button logoutBtn = new Button(this);
        logoutBtn.setText("Sair da Conta");
        logoutBtn.setTextColor(0xFFE0E6ED);
        logoutBtn.setTextSize(12);
        logoutBtn.setBackground(roundedBox(0xFF2B3340, 0, 0, 10 * d));
        logoutBtn.setOnClickListener(v -> {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().clear().apply();
            updateRaButtonLabel();
            dialog.dismiss();
        });
        LinearLayout.LayoutParams lpLogout = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, (int) (36 * d));
        lpLogout.rightMargin = (int) (10 * d);
        footer.addView(logoutBtn, lpLogout);

        Button closeBtn = new Button(this);
        closeBtn.setText("Fechar");
        closeBtn.setTextColor(Color.WHITE);
        closeBtn.setTextSize(12);
        closeBtn.setTypeface(Typeface.DEFAULT_BOLD);
        closeBtn.setBackground(roundedBox(0xFF3E9E2E, 0, 0, 10 * d));
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams lpClose = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, (int) (36 * d));
        footer.addView(closeBtn, lpClose);

        card.addView(footer);
        dialog.setView(card);
        dialog.show();
    }

    private void addSectionHeader(LinearLayout parent, String text, int color, float d) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTextSize(12);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) (6 * d);
        lp.bottomMargin = (int) (6 * d);
        parent.addView(tv, lp);
    }

    private void addEmptyRow(LinearLayout parent, String text, float d) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(0xFF8B949E);
        tv.setTextSize(12);
        tv.setPadding((int) (8 * d), (int) (4 * d), (int) (8 * d), (int) (8 * d));
        parent.addView(tv);
    }

    private void addAchievementRow(LinearLayout parent, JSONObject a, boolean unlocked, float d) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(roundedBox(
            unlocked ? 0xFF1F2D24 : 0xFF21262E,
            unlocked ? 0xFF52B043 : 0xFF30363D,
            (int) (1 * d),
            12 * d));
        int pad = (int) (8 * d);
        row.setPadding(pad, pad, pad, pad);

        ImageView badge = new ImageView(this);
        int bPx = (int) (44 * d);
        LinearLayout.LayoutParams lpBadge = new LinearLayout.LayoutParams(bPx, bPx);
        lpBadge.rightMargin = (int) (10 * d);
        row.addView(badge, lpBadge);

        String badgeName = a.optString("BadgeName", "");
        if (!badgeName.isEmpty()) {
            String url = "https://media.retroachievements.org/Badge/" + badgeName
                + (unlocked ? ".png" : "_lock.png");
            loadBadgeAsync(url, badge);
        }

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(a.optString("Title"));
        t.setTextColor(unlocked ? Color.WHITE : 0xFFC9D1D9);
        t.setTextSize(13);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        info.addView(t);

        TextView desc = new TextView(this);
        desc.setText(a.optString("Description"));
        desc.setTextColor(0xFF8B949E);
        desc.setTextSize(11);
        info.addView(desc);

        LinearLayout.LayoutParams lpInfo = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(info, lpInfo);

        TextView pts = new TextView(this);
        pts.setText(a.optInt("Points") + "G");
        pts.setTextColor(unlocked ? 0xFF7CE85B : 0xFFD29922);
        pts.setTextSize(12);
        pts.setTypeface(Typeface.DEFAULT_BOLD);
        pts.setPadding((int) (8 * d), (int) (4 * d), (int) (8 * d), (int) (4 * d));
        pts.setBackground(roundedBox(0xFF14181F, 0, 0, 8 * d));
        row.addView(pts);

        LinearLayout.LayoutParams lpRow = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lpRow.bottomMargin = (int) (6 * d);
        parent.addView(row, lpRow);
    }

    private void loadBadgeAsync(String urlStr, ImageView target) {
        new Thread(() -> {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setRequestProperty("User-Agent", USER_AGENT);
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                try (InputStream is = conn.getInputStream()) {
                    Bitmap bmp = BitmapFactory.decodeStream(is);
                    if (bmp != null) {
                        runOnUiThread(() -> target.setImageBitmap(bmp));
                    }
                }
            } catch (Exception ignored) {
            }
        }).start();
    }

    private String computeAssetMd5(String assetName) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        try (InputStream is = getAssets().open(assetName)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = is.read(buf)) > 0) {
                md.update(buf, 0, n);
            }
        }
        byte[] digest = md.digest();
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) {
            sb.append(String.format("%02x", b & 0xff));
        }
        return sb.toString();
    }

    private String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestProperty("User-Agent", USER_AGENT);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);
        try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            return sb.toString();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        startGame();
        return true;
    }

    private void startGame() {
        if (launched) return;
        launched = true;
        stopIntroMusic();
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    @Override
    protected void onDestroy() {
        stopIntroMusic();
        super.onDestroy();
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
}
