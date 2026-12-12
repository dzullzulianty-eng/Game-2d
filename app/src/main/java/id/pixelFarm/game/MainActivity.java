package id.pixelFarm.game;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity implements FarmGameView.Host {
    private FarmGameView gameView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(0xFF173D2D);
        getWindow().setNavigationBarColor(0xFF173D2D);
        gameView = new FarmGameView(this, this);
        setContentView(gameView);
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
        name.setText("Petani");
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

    @Override
    protected void onPause() {
        if (gameView != null) gameView.saveGame();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (gameView != null) gameView.disconnectOnline();
        super.onDestroy();
    }
}
