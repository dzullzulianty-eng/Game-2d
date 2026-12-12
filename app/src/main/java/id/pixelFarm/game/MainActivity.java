package id.pixelFarm.game;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity implements FarmGameView.Host {
    private FarmGameView gameView;
    private Bima3DView bima3DView;
    private static final int REQUEST_BIMA_GLB = 3107;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(0xFF173D2D);
        getWindow().setNavigationBarColor(0xFF173D2D);
        FrameLayout root = new FrameLayout(this);
        gameView = new FarmGameView(this, this);
        bima3DView = new Bima3DView(this);

        root.addView(gameView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        FrameLayout.LayoutParams modelParams = new FrameLayout.LayoutParams(
                1, 1, Gravity.TOP | Gravity.LEFT);
        root.addView(bima3DView, modelParams);

        gameView.setCharacterFrameListener(bima3DView::updateCharacterFrame);
        bima3DView.setModelLoadListener(new Bima3DView.ModelLoadListener() {
            @Override
            public void onModelReady() {
                gameView.setUse3dCharacter(true);
            }

            @Override
            public void onModelError(String message) {
                gameView.setUse3dCharacter(false);
                showMessage("Model 3D Bima gagal dimuat. Karakter 2D tetap dapat dimainkan.\\n\\n" + message);
            }
        });

        TextView loadModelButton = new TextView(this);
        loadModelButton.setText("MUAT MODEL 3D");
        loadModelButton.setTextColor(0xFFFFFFFF);
        loadModelButton.setTextSize(12f);
        loadModelButton.setTypeface(null, android.graphics.Typeface.BOLD);
        loadModelButton.setGravity(Gravity.CENTER);
        int buttonPadding = Math.round(12f * getResources().getDisplayMetrics().density);
        loadModelButton.setPadding(buttonPadding, 0, buttonPadding, 0);
        loadModelButton.setBackgroundColor(0xDD173D2D);
        loadModelButton.setClickable(true);
        loadModelButton.setOnClickListener(v -> chooseBimaModel());
        FrameLayout.LayoutParams buttonParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Math.round(40f * getResources().getDisplayMetrics().density),
                Gravity.TOP | Gravity.RIGHT);
        int buttonMargin = Math.round(10f * getResources().getDisplayMetrics().density);
        // Leave the existing OFFLINE / ONLINE buttons at the far right visible.
        buttonParams.setMargins(0, buttonMargin,
                buttonMargin + Math.round(205f * getResources().getDisplayMetrics().density), 0);
        root.addView(loadModelButton, buttonParams);

        setContentView(root);
        bima3DView.post(bima3DView::initializeRenderer);
        hideSystemUi();
    }

    private void hideSystemUi() {
        Window window = getWindow();
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    @Override
    public void requestOnline() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(28, 12, 28, 8);

        TextView hint = new TextView(this);
        hint.setText("Masukkan alamat server WebSocket. Untuk internet gunakan wss://. Untuk Wi-Fi/hotspot gunakan ws://IP-SERVER:8080.");
        panel.addView(hint);

        EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setHint("Nama pemain");
        name.setText("Bima");
        panel.addView(name);

        EditText room = new EditText(this);
        room.setSingleLine(true);
        room.setHint("Nama room");
        room.setText("desa-1");
        panel.addView(room);

        EditText url = new EditText(this);
        url.setSingleLine(true);
        url.setHint("ws://192.168.1.10:8080 atau wss://...");
        url.setText(getPreferences(MODE_PRIVATE).getString("server_url", ""));
        panel.addView(url);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Main Online — 2 Pemain")
                .setView(panel)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Hubungkan", (d, which) -> {
                    String playerName = name.getText().toString().trim();
                    String roomName = room.getText().toString().trim();
                    String serverUrl = url.getText().toString().trim();
                    if (playerName.isEmpty()) playerName = "Petani";
                    if (roomName.isEmpty()) roomName = "desa-1";
                    if (!serverUrl.isEmpty()) {
                        getPreferences(MODE_PRIVATE).edit().putString("server_url", serverUrl).apply();
                        gameView.connectOnline(serverUrl, playerName, roomName);
                    } else {
                        showMessage("Alamat server belum diisi.");
                    }
                })
                .create();
        dialog.show();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    @Override
    public void requestOffline() {
        if (gameView != null) gameView.disconnectOnline();
    }

    @Override
    public void showMessage(String message) {
        if (isFinishing()) return;
        new AlertDialog.Builder(this)
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }

    private void chooseBimaModel() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES,
                new String[]{"model/gltf-binary", "application/octet-stream"});
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, REQUEST_BIMA_GLB);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_BIMA_GLB || resultCode != RESULT_OK
                || data == null || data.getData() == null) return;

        Uri modelUri = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(
                    modelUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException ignored) {
            // Some document providers provide a one-time permission only.
        }
        if (gameView != null) gameView.setUse3dCharacter(false);
        if (bima3DView != null) bima3DView.loadModelFromUri(modelUri);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (bima3DView != null) bima3DView.startRendering();
    }

    @Override
    protected void onPause() {
        if (bima3DView != null) bima3DView.stopRendering();
        if (gameView != null) gameView.saveGame();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (gameView != null) gameView.disconnectOnline();
        if (bima3DView != null) bima3DView.destroyRenderer();
        super.onDestroy();
    }
}
