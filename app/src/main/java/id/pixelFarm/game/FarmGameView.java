package id.pixelFarm.game;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

public class FarmGameView extends View implements NetworkClient.Listener {
    public interface Host {
        void requestOnline();
        void requestOffline();
        void showMessage(String message);
    }

    private static final int WORLD_W = 36;
    private static final int WORLD_H = 30;
    private static final int[] PLOT_X = {14, 15, 16, 14, 15, 16};
    private static final int[] PLOT_Y = {14, 14, 14, 15, 15, 15};

    // 16x24 pixel sprites. Each character is drawn as crisp Canvas rectangles.
    // Bima: short dark hair, blue work shirt and navy trousers.
    // Saru: long chestnut hair with ribbon, rose shirt and dark plum trousers.
    private static final String[] BIMA = {
            ".......HH.......",
            "......hHHH......",
            ".....HHHHHH.....",
            "....HHHHhHHH....",
            "....HHSSSSHH....",
            "...HHSSSSSSHH...",
            "...HSSSSSSSSSH..",
            "....WEE..WEE....",
            "....SSSNNSSS....",
            ".....SSMMSS.....",
            "......SSSS......",
            ".....TTCCCC.....",
            "..LLLLTTTTLLLL..",
            "..LLLLTttTLLLL..",
            "...LLTTuTTTLL...",
            "....TTTTTTTT....",
            "....TTTBBTTT....",
            "....PPPPPPPP....",
            "....PPPPPPPP....",
            ".....PPppPP.....",
            ".....PP..PP.....",
            ".....AA..AA.....",
            "....Dd..Dd......",
            "....DDDDDDDD...."
    };

    private static final String[] SARU = {
            "......HHHH......",
            ".....hHHHHH.....",
            "....RRHHHHHH....",
            "...HHHHHHHHHH...",
            "...HHSSSSSSHH...",
            "...HHSSSSSSHH...",
            "...HSSSSSSSSSH..",
            "....WEE..WEE....",
            "....SSSNNSSS....",
            ".....SSMMSS.....",
            "...H..SSSS..H...",
            ".....TTCCCC.....",
            "H.LLLLTTTTLLLL.H",
            "H.LLLLTttTLLLL.H",
            ".H.LLTTuTTTLL.H.",
            "..H.TTTTTTTT.H..",
            "...H.TTBBTT.H...",
            "...HPPPPPPPPH...",
            "...HPPPPPPPPH...",
            ".....PPppPP.....",
            ".....PP..PP.....",
            ".....AA..AA.....",
            "....Dd..Dd......",
            "....DDDDDDDD...."
    };

    private final Paint paint = new Paint();
    private final Host host;
    private final SharedPreferences prefs;
    private final int[] crops = new int[6]; // 0 soil, 1 planted, 2 watered, 3 ready
    private final long[] readyAt = new long[6];

    private float playerX = 12.5f;
    private float playerY = 15.5f;
    private float remoteX = 17.0f;
    private float remoteY = 15.5f;
    private float remoteTargetX = 17.0f;
    private float remoteTargetY = 15.5f;
    private float localWalkPhase;
    private float remoteWalkPhase;
    private int localFacing = CharacterAnimator.FACE_DOWN;
    private int remoteFacing = CharacterAnimator.FACE_DOWN;
    private boolean localMoving;
    private boolean wasLocalMoving;
    private boolean remoteMoving;
    private float cameraX;
    private float cameraY;
    private float tileSize = 20f;
    private float sceneTop = 54f;
    private float sceneBottom;
    private float touchDirectionX;
    private float touchDirectionY;
    private long lastFrameNs;
    private long lastNetworkSend;
    private int coins = 50;
    private int day = 1;
    private int selectedPlot = 1;
    private boolean remotePresent;
    private boolean localFemale;
    private boolean remoteFemale = true;
    private boolean online;
    private boolean running = true;
    private String playerName = "Bima";
    private String remoteName = "Saru";
    private String connectionStatus = "OFFLINE";
    private NetworkClient network;

    public FarmGameView(Context context, Host host) {
        super(context);
        this.host = host;
        this.prefs = context.getSharedPreferences("pixel_farm_save", Context.MODE_PRIVATE);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        setFocusable(true);
        loadGame();
    }

    public void connectOnline(String url, String name, String room) {
        disconnectOnline();
        playerName = name;
        connectionStatus = "MENGHUBUNGKAN...";
        network = new NetworkClient(this);
        network.connect(url, name, room);
        invalidate();
    }

    public void disconnectOnline() {
        if (network != null) {
            network.close();
            network = null;
        }
        online = false;
        remotePresent = false;
        remoteMoving = false;
        connectionStatus = "OFFLINE";
        invalidate();
    }

    @Override
    public void onConnected() {
        post(() -> {
            online = true;
            connectionStatus = "ONLINE";
            invalidate();
        });
    }

    @Override
    public void onDisconnected(String reason) {
        post(() -> {
            online = false;
            remotePresent = false;
            connectionStatus = "OFFLINE";
            invalidate();
            if (reason != null && !reason.isEmpty()) host.showMessage("Koneksi terputus: " + reason);
        });
    }

    @Override
    public void onConnectionError(String reason) {
        post(() -> {
            online = false;
            connectionStatus = "GAGAL TERHUBUNG";
            invalidate();
            host.showMessage("Tidak dapat terhubung ke server. Periksa URL, jaringan, dan apakah server sudah berjalan.\n\n" + reason);
        });
    }

    @Override
    public void onState(JSONObject state) {
        post(() -> applyNetworkState(state));
    }

    private void applyNetworkState(JSONObject state) {
        try {
            JSONArray list = state.optJSONArray("players");
            String selfId = state.optString("selfId", "");
            remotePresent = false;
            remoteMoving = false;
            if (list != null) {
                for (int i = 0; i < list.length(); i++) {
                    JSONObject p = list.optJSONObject(i);
                    if (p == null) continue;
                    if (p.optString("id", "").equals(selfId)) {
                        localFemale = p.optBoolean("female", false);
                        continue;
                    }
                    remoteTargetX = (float) p.optDouble("x", remoteTargetX);
                    remoteTargetY = (float) p.optDouble("y", remoteTargetY);
                    remoteFacing = safeFacing(p.optInt("facing", remoteFacing));
                    remoteMoving = p.optBoolean("moving", false);
                    remoteName = p.optString("name", "Pemain 2");
                    remoteFemale = p.optBoolean("female", true);
                    remotePresent = true;
                    break;
                }
            }
            JSONArray sharedCrops = state.optJSONArray("crops");
            if (sharedCrops != null && sharedCrops.length() == crops.length) {
                for (int i = 0; i < crops.length; i++) {
                    int next = sharedCrops.optInt(i, crops[i]);
                    if (next >= 0 && next <= 3 && next != crops[i]) {
                        crops[i] = next;
                        readyAt[i] = next == 2 ? System.currentTimeMillis() + 25000L : 0L;
                    }
                }
            }
            online = true;
            connectionStatus = "ONLINE";
        } catch (Exception ignored) {
            // Ignore a malformed update; the last valid game state remains usable.
        }
        invalidate();
    }

    public void saveGame() {
        SharedPreferences.Editor editor = prefs.edit()
                .putFloat("player_x", playerX)
                .putFloat("player_y", playerY)
                .putInt("coins", coins)
                .putInt("day", day);
        for (int i = 0; i < crops.length; i++) {
            editor.putInt("crop_" + i, crops[i]);
            editor.putLong("ready_" + i, readyAt[i]);
        }
        editor.apply();
    }

    private void loadGame() {
        playerX = prefs.getFloat("player_x", playerX);
        playerY = prefs.getFloat("player_y", playerY);
        coins = prefs.getInt("coins", coins);
        day = prefs.getInt("day", day);
        for (int i = 0; i < crops.length; i++) {
            crops[i] = prefs.getInt("crop_" + i, 0);
            readyAt[i] = prefs.getLong("ready_" + i, 0L);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        long nowNs = System.nanoTime();
        float dt = lastFrameNs == 0 ? 0.016f : Math.min(0.05f, (nowNs - lastFrameNs) / 1_000_000_000f);
        lastFrameNs = nowNs;

        updatePlayer(dt);
        updateCropGrowth();
        drawWorld(canvas);
        drawHud(canvas);
        drawControls(canvas);

        if (running) postInvalidateDelayed(16);
    }

    private void updatePlayer(float dt) {
        float length = (float) Math.sqrt(
                touchDirectionX * touchDirectionX + touchDirectionY * touchDirectionY);
        localMoving = length > 0.01f;

        if (localMoving) {
            // Choose a stable cardinal facing from the dominant input axis.
            if (Math.abs(touchDirectionX) > Math.abs(touchDirectionY)) {
                localFacing = touchDirectionX < 0
                        ? CharacterAnimator.FACE_LEFT : CharacterAnimator.FACE_RIGHT;
            } else {
                localFacing = touchDirectionY < 0
                        ? CharacterAnimator.FACE_UP : CharacterAnimator.FACE_DOWN;
            }

            float speed = 3.0f * dt;
            playerX += (touchDirectionX / length) * speed;
            playerY += (touchDirectionY / length) * speed;
            playerX = Math.max(1f, Math.min(WORLD_W - 2f, playerX));
            playerY = Math.max(1f, Math.min(WORLD_H - 2f, playerY));

            // About five footfalls per second, with a two-step repeating cycle.
            localWalkPhase = wrapPhase(localWalkPhase + dt * 2.5f * 6.2831853f);

            long now = System.currentTimeMillis();
            if (online && network != null && now - lastNetworkSend > 110L) {
                network.sendPosition(playerX, playerY, localFacing, true);
                lastNetworkSend = now;
            }
        } else if (wasLocalMoving && online && network != null) {
            // Explicitly tell the other player when the walking animation stops.
            network.sendPosition(playerX, playerY, localFacing, false);
            lastNetworkSend = System.currentTimeMillis();
        }
        wasLocalMoving = localMoving;

        if (remoteMoving) {
            remoteWalkPhase = wrapPhase(remoteWalkPhase + dt * 2.5f * 6.2831853f);
        }

        // Smooth network position updates so the other player's steps don't snap.
        float interpolation = Math.min(1f, dt * 14f);
        remoteX += (remoteTargetX - remoteX) * interpolation;
        remoteY += (remoteTargetY - remoteY) * interpolation;
    }

    private static float wrapPhase(float phase) {
        final float fullTurn = 6.2831853f;
        return phase >= fullTurn ? phase % fullTurn : phase;
    }

    private static int safeFacing(int facing) {
        return facing >= CharacterAnimator.FACE_DOWN && facing <= CharacterAnimator.FACE_RIGHT
                ? facing : CharacterAnimator.FACE_DOWN;
    }

    private void updateCropGrowth() {
        long now = System.currentTimeMillis();
        for (int i = 0; i < crops.length; i++) {
            if (crops[i] == 2 && readyAt[i] > 0 && now >= readyAt[i]) {
                crops[i] = 3;
                readyAt[i] = 0;
                if (online && network != null) network.sendCropReady(i);
                saveGame();
            }
        }
    }

    /**
     * Temporary movement-test map: a completely open grassy field.
     * No buildings, trees, water, crops, fences or collision props are drawn.
     */
    private void drawWorld(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        sceneTop = 54f;
        sceneBottom = h - 152f;
        float sceneHeight = Math.max(120f, sceneBottom - sceneTop);

        tileSize = Math.max(12f, Math.min(w / 22f, sceneHeight / 11f));
        float visibleW = w / tileSize;
        float visibleH = sceneHeight / tileSize;

        cameraX = Math.max(0f, Math.min(WORLD_W - visibleW, playerX - visibleW / 2f));
        cameraY = Math.max(0f, Math.min(WORLD_H - visibleH, playerY - visibleH / 2f));

        // Flat grass with a very soft grid so movement and scale are easy to judge.
        c.drawColor(0xFF78B85C);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f);
        paint.setColor(0x22709E55);

        float firstGridX = -(cameraX % 1f) * tileSize;
        float firstGridY = sceneTop - (cameraY % 1f) * tileSize;

        for (float gx = firstGridX; gx <= w; gx += tileSize) {
            c.drawLine(gx, sceneTop, gx, sceneBottom, paint);
        }
        for (float gy = firstGridY; gy <= sceneBottom; gy += tileSize) {
            if (gy >= sceneTop) c.drawLine(0, gy, w, gy, paint);
        }
        paint.setStyle(Paint.Style.FILL);

        // Draw only the two test characters. Their feet define their world position.
        float localScreenX = (playerX - cameraX) * tileSize;
        float localFeetY = sceneTop + (playerY - cameraY) * tileSize;
        CharacterAnimator.draw(c, paint, tileSize, localScreenX, localFeetY,
                localFemale, playerName, localFacing, localMoving, localWalkPhase);

        if (remotePresent) {
            float remoteScreenX = (remoteX - cameraX) * tileSize;
            float remoteFeetY = sceneTop + (remoteY - cameraY) * tileSize;
            CharacterAnimator.draw(c, paint, tileSize, remoteScreenX, remoteFeetY,
                    remoteFemale, remoteName, remoteFacing, remoteMoving, remoteWalkPhase);
        }
    }

    private boolean isPath(int x, int y) {
        return (y == 17 && x >= 8 && x <= 19) || (x == 13 && y >= 10 && y <= 19);
    }

    private boolean isWater(int x, int y) {
        return x >= 25 && x <= 28 && y >= 4 && y <= 7;
    }

    private boolean isTree(int x, int y) {
        if (x < 1 || y < 1 || x > 34 || y > 28 || isPath(x, y) || isWater(x, y)) return false;
        if (x >= 4 && x <= 11 && y >= 4 && y <= 10) return false;
        if (x >= 13 && x <= 17 && y >= 13 && y <= 16) return false;
        return (x * 13 + y * 7) % 31 == 0;
    }

    private void drawTree(Canvas c, float x, float y) {
        float s = tileSize;
        fill(c, x + s * .43f, y + s * .48f, x + s * .61f, y + s, 0xFF80512F);
        fill(c, x + s * .12f, y + s * .02f, x + s * .86f, y + s * .68f, 0xFF286C3C);
        fill(c, x + s * .25f, y + s * .10f, x + s * .69f, y + s * .52f, 0xFF3F9148);
        fill(c, x + s * .28f, y + s * .16f, x + s * .40f, y + s * .27f, 0xFF75B957);
    }

    private void drawHouse(Canvas c) {
        float x = (6 - cameraX) * tileSize;
        float y = sceneTop + (6 - cameraY) * tileSize;
        float s = tileSize;
        fill(c, x - s * .1f, y + s * .45f, x + s * 5.1f, y + s * 4.1f, 0xFFB97843);
        fill(c, x - s * .35f, y - s * .25f, x + s * 5.35f, y + s * 1.25f, 0xFF8D4438);
        fill(c, x + s * .45f, y + s * 1.25f, x + s * 1.45f, y + s * 2.35f, 0xFF83C7D5);
        fill(c, x + s * 3.55f, y + s * 1.3f, x + s * 4.45f, y + s * 2.35f, 0xFF83C7D5);
        fill(c, x + s * 2.1f, y + s * 2.1f, x + s * 3.0f, y + s * 4.1f, 0xFF68402C);
        fill(c, x + s * 2.55f, y + s * 3.05f, x + s * 2.70f, y + s * 3.2f, 0xFFFFD66B);
    }

    private void drawPlot(Canvas c, int index) {
        float x = (PLOT_X[index] - cameraX) * tileSize;
        float y = sceneTop + (PLOT_Y[index] - cameraY) * tileSize;
        float s = tileSize;
        int soil = selectedPlot == index ? 0xFF78502F : 0xFF93613A;
        fill(c, x + 1, y + 1, x + s - 1, y + s - 1, soil);
        int state = crops[index];
        if (state == 1 || state == 2) {
            fill(c, x + s * .43f, y + s * .34f, x + s * .57f, y + s * .86f, 0xFF3D843C);
            fill(c, x + s * .22f, y + s * .31f, x + s * .49f, y + s * .53f, 0xFF59AE4C);
            fill(c, x + s * .51f, y + s * .22f, x + s * .79f, y + s * .46f, 0xFF4D9A44);
            if (state == 2) fill(c, x + s * .72f, y + s * .08f, x + s * .84f, y + s * .20f, 0xFF9BD8F0);
        } else if (state == 3) {
            fill(c, x + s * .43f, y + s * .25f, x + s * .57f, y + s * .90f, 0xFF2D7535);
            fill(c, x + s * .13f, y + s * .27f, x + s * .48f, y + s * .57f, 0xFF54A94A);
            fill(c, x + s * .53f, y + s * .20f, x + s * .87f, y + s * .53f, 0xFF4A9840);
            fill(c, x + s * .35f, y + s * .40f, x + s * .66f, y + s * .72f, 0xFFF3C94E);
        }
    }

    private void drawHud(Canvas c) {
        float w = getWidth();
        fill(c, 0, 0, w, 52, 0xE9224935);

        paint.setColor(0xFFFFFFFF);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTextSize(16f);
        c.drawText("PIXEL FARM — TEST GERAK", 14, 23, paint);

        paint.setTextSize(10f);
        paint.setColor(online ? 0xFFB9F2A4 : 0xFFFFE2A5);
        c.drawText(connectionStatus, 15, 41, paint);

        // Keep connection controls visible while the movement pad stays uncluttered.
        drawButton(c, w - 196f, 7f, w - 112f, 45f, "OFFLINE");
        drawButton(c, w - 104f, 7f, w - 12f, 45f, "ONLINE");
    }

    private void drawControls(Canvas c) {
        float w = getWidth();
        float h = getHeight();

        // One compact four-way pad; no farming or action buttons in this test build.
        fill(c, 0, h - 152f, w, h, 0xD91A382A);

        drawButton(c, 48f, h - 144f, 96f, h - 96f, "↑");
        drawButton(c, 4f, h - 96f, 48f, h - 48f, "←");
        drawButton(c, 96f, h - 96f, 140f, h - 48f, "→");
        drawButton(c, 48f, h - 48f, 96f, h, "↓");

        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTextSize(10f);
        paint.setColor(0xFFE5F0DE);
        c.drawText("GERAK", 154f, h - 82f, paint);
        c.drawText("Tekan dan tahan arah", 154f, h - 64f, paint);
        c.drawText("Lepas untuk berhenti", 154f, h - 48f, paint);
    }

    private void drawButton(Canvas c, float left, float top, float right, float bottom, String label) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xCC315B42);
        c.drawRoundRect(new RectF(left, top, right, bottom), 9f, 9f, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f);
        paint.setColor(0xFFB8D7A9);
        c.drawRoundRect(new RectF(left, top, right, bottom), 9f, 9f, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        paint.setTextSize(label.length() > 2 ? 10f : 21f);
        paint.setTextAlign(Paint.Align.CENTER);
        c.drawText(label, (left + right) / 2f, (top + bottom) / 2f + 7f, paint);
    }

    private void fill(Canvas c, float left, float top, float right, float bottom, int color) {
        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);
        c.drawRect(left, top, right, bottom, paint);
    }

    private void setDirectionFromTouch(float x, float y) {
        float h = getHeight();

        touchDirectionX = 0f;
        touchDirectionY = 0f;

        if (inside(x, y, 48f, h - 144f, 96f, h - 96f)) {
            touchDirectionY = -1f;
        } else if (inside(x, y, 4f, h - 96f, 48f, h - 48f)) {
            touchDirectionX = -1f;
        } else if (inside(x, y, 96f, h - 96f, 140f, h - 48f)) {
            touchDirectionX = 1f;
        } else if (inside(x, y, 48f, h - 48f, 96f, h)) {
            touchDirectionY = 1f;
        }
    }

    private boolean inside(float x, float y, float left, float top, float right, float bottom) {
        return x >= left && x <= right && y >= top && y <= bottom;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();
        float w = getWidth();
        float h = getHeight();

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                if (y >= h - 152f) {
                    setDirectionFromTouch(x, y);
                    return true;
                }

                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    touchDirectionX = 0f;
                    touchDirectionY = 0f;

                    if (y < 52f && x > w - 110f) {
                        host.requestOnline();
                    } else if (y < 52f && x > w - 205f && x <= w - 110f) {
                        host.requestOffline();
                    }
                }
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                touchDirectionX = 0f;
                touchDirectionY = 0f;
                return true;

            default:
                return true;
        }
    }

}
