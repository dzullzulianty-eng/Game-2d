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
            if (list != null) {
                for (int i = 0; i < list.length(); i++) {
                    JSONObject p = list.optJSONObject(i);
                    if (p == null) continue;
                    if (p.optString("id", "").equals(selfId)) {
                        localFemale = p.optBoolean("female", false);
                        continue;
                    }
                    remoteX = (float) p.optDouble("x", remoteX);
                    remoteY = (float) p.optDouble("y", remoteY);
                    remoteName = p.optString("name", "Pemain 2");
                    remoteFemale = p.optBoolean("female", true);
                    remotePresent = true;
                    break;
                }
            }
            JSONArray sharedCrops = state.optJSONArray("crops");
            if (sharedCrops != null && sharedCrops.length() == crops.length()) {
                for (int i = 0; i < crops.length(); i++) {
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
        float length = (float) Math.sqrt(touchDirectionX * touchDirectionX + touchDirectionY * touchDirectionY);
        if (length > 0.01f) {
            float speed = 3.0f * dt;
            playerX += (touchDirectionX / length) * speed;
            playerY += (touchDirectionY / length) * speed;
            playerX = Math.max(1f, Math.min(WORLD_W - 2f, playerX));
            playerY = Math.max(1f, Math.min(WORLD_H - 2f, playerY));

            long now = System.currentTimeMillis();
            if (online && network != null && now - lastNetworkSend > 130L) {
                network.sendPosition(playerX, playerY);
                lastNetworkSend = now;
            }
        }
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

    private void drawWorld(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        sceneTop = 54f;
        sceneBottom = h - 142f;
        float sceneHeight = Math.max(120f, sceneBottom - sceneTop);
        tileSize = Math.max(12f, Math.min(w / 22f, sceneHeight / 11f));
        float visibleW = w / tileSize;
        float visibleH = sceneHeight / tileSize;
        cameraX = Math.max(0, Math.min(WORLD_W - visibleW, playerX - visibleW / 2f));
        cameraY = Math.max(0, Math.min(WORLD_H - visibleH, playerY - visibleH / 2f));

        c.drawColor(0xFF79B957);
        int startX = Math.max(0, (int) cameraX);
        int endX = Math.min(WORLD_W, (int) Math.ceil(cameraX + visibleW) + 1);
        int startY = Math.max(0, (int) cameraY);
        int endY = Math.min(WORLD_H, (int) Math.ceil(cameraY + visibleH) + 1);

        for (int y = startY; y < endY; y++) {
            for (int x = startX; x < endX; x++) {
                float sx = (x - cameraX) * tileSize;
                float sy = sceneTop + (y - cameraY) * tileSize;
                boolean path = isPath(x, y);
                int base = path ? 0xFFC5A66C : (((x * 17 + y * 31) % 7 == 0) ? 0xFF73AD50 : 0xFF79B957);
                fill(c, sx, sy, sx + tileSize + 1, sy + tileSize + 1, base);
                if (!path && (x + y) % 5 == 0) {
                    fill(c, sx + tileSize * .25f, sy + tileSize * .66f,
                            sx + tileSize * .38f, sy + tileSize * .79f, 0xFF4F963F);
                }
                if (isWater(x, y)) {
                    fill(c, sx, sy, sx + tileSize + 1, sy + tileSize + 1, 0xFF4E9FC0);
                    fill(c, sx + tileSize * .18f, sy + tileSize * .28f,
                            sx + tileSize * .72f, sy + tileSize * .38f, 0xFF9BD8E3);
                }
                if (isTree(x, y)) drawTree(c, sx, sy);
            }
        }

        drawHouse(c);
        for (int i = 0; i < crops.length; i++) drawPlot(c, i);
        drawPlayer(c, playerX, playerY, localFemale, playerName);
        if (remotePresent) drawPlayer(c, remoteX, remoteY, remoteFemale, remoteName);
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

    private void drawPlayer(Canvas c, float worldX, float worldY, boolean female, String name) {
        String[] sprite = female ? SARU : BIMA;

        // Keep the sprite anchored to its feet so it walks naturally on the ground.
        float pixel = Math.max(1.15f, tileSize / 12f);
        float spriteWidth = 16f * pixel;
        float spriteHeight = sprite.length * pixel;
        float centerX = (worldX - cameraX) * tileSize;
        float footY = sceneTop + (worldY - cameraY) * tileSize;
        float left = centerX - spriteWidth * 0.5f;
        float top = footY - spriteHeight;

        // A soft ground shadow separates the character from the grass.
        paint.setAntiAlias(true);
        paint.setColor(0x660D2418);
        c.drawOval(left + pixel * 2.2f, footY - pixel * 1.1f,
                left + spriteWidth - pixel * 2.2f, footY + pixel * 0.35f, paint);
        paint.setAntiAlias(false);

        // Draw a one-pixel dark outline first, then the coloured pixel.
        for (int row = 0; row < sprite.length; row++) {
            String line = sprite[row];
            for (int col = 0; col < 16; col++) {
                char symbol = line.charAt(col);
                if (symbol == '.') continue;

                int color = spritePixelColor(symbol, female);
                if (color == 0) continue;

                float px = left + col * pixel;
                float py = top + row * pixel;
                fill(c, px - pixel * 0.08f, py - pixel * 0.08f,
                        px + pixel * 1.08f, py + pixel * 1.08f, 0xFF29232A);
                fill(c, px + pixel * 0.08f, py + pixel * 0.08f,
                        px + pixel * 0.92f, py + pixel * 0.92f, color);
            }
        }

        // Name tag has a restrained shadow for readability over bright scenery.
        paint.setColor(0xFFFFFFFF);
        paint.setTextSize(Math.max(10f, tileSize * 0.52f));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setShadowLayer(2f, 1f, 1f, 0xCC17251B);
        c.drawText(name, centerX, top - 3f, paint);
        paint.clearShadowLayer();
    }

    private int spritePixelColor(char pixel, boolean female) {
        switch (pixel) {
            case 'H': return female ? 0xFF4C2928 : 0xFF30231F; // hair
            case 'h': return female ? 0xFF805044 : 0xFF6A4735; // hair highlight
            case 'R': return 0xFFEA86A0;                       // hair ribbon
            case 'S': return 0xFFF2BD91;                       // face / skin
            case 's': return 0xFFD8946E;                       // skin shade
            case 'W': return 0xFFFFF8E9;                       // eye white
            case 'E': return 0xFF29212A;                       // pupils
            case 'N': return 0xFFB96F5B;                       // nose
            case 'M': return 0xFF923D50;                       // visible mouth
            case 'T': return female ? 0xFFC45F78 : 0xFF397EB5; // shirt
            case 't': return female ? 0xFFF08EA3 : 0xFF72B7E3; // shirt highlight
            case 'u': return female ? 0xFF8E3F59 : 0xFF244E7A; // shirt shade
            case 'L': return female ? 0xFFAD4E69 : 0xFF2D6598; // sleeves
            case 'C': return 0xFFFFE9C5;                       // collar
            case 'B': return 0xFFFFD46B;                       // shirt buttons
            case 'P': return female ? 0xFF51445F : 0xFF34445F; // trousers
            case 'p': return female ? 0xFF392E49 : 0xFF243149; // trouser shade
            case 'A': return 0xFFE6A77E;                       // visible ankles
            case 'D': return 0xFF49352C;                       // sandal sole
            case 'd': return 0xFFC18A58;                       // sandal straps
            case 'q': return 0xFFE3B77E;                       // sandal detail
            default: return 0;
        }
    }

    private void drawHud(Canvas c) {
        float w = getWidth();
        fill(c, 0, 0, w, 52, 0xE9224935);
        paint.setColor(0xFFFFFFFF);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTextSize(17f);
        c.drawText("PIXEL FARM", 14, 23, paint);
        paint.setTextSize(11f);
        c.drawText("Hari " + day + "   Koin " + coins, 15, 42, paint);
        paint.setTextAlign(Paint.Align.RIGHT);
        paint.setTextSize(12f);
        paint.setColor(online ? 0xFFB9F2A4 : 0xFFFFE2A5);
        c.drawText(connectionStatus, w - 14, 21, paint);
        paint.setColor(0xFFFFFFFF);
        c.drawText("ONLINE", w - 84, 42, paint);
        c.drawText("OFFLINE", w - 158, 42, paint);
    }

    private void drawControls(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        fill(c, 0, h - 137, w, h, 0xD91A382A);
        float cx = 77f;
        float cy = h - 68f;
        drawButton(c, cx - 27, cy - 28, cx + 27, cy + 26, "●");
        drawButton(c, cx - 27, cy - 82, cx + 27, cy - 30, "▲");
        drawButton(c, cx - 82, cy - 28, cx - 30, cy + 26, "◀");
        drawButton(c, cx + 30, cy - 28, cx + 82, cy + 26, "▶");
        float bx = w - 62f;
        drawButton(c, bx - 49, h - 132, bx + 49, h - 94, "TANAM");
        drawButton(c, bx - 49, h - 89, bx + 49, h - 51, "SIRAM");
        drawButton(c, bx - 49, h - 46, bx + 49, h - 8, "PANEN");
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(10f);
        paint.setColor(0xFFE5F0DE);
        c.drawText("Sentuh petak lalu pilih aksi", w * .5f, h - 17, paint);
    }

    private void drawButton(Canvas c, float left, float top, float right, float bottom, String label) {
        paint.setColor(0xCC315B42);
        c.drawRoundRect(new RectF(left, top, right, bottom), 9, 9, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f);
        paint.setColor(0xFFB8D7A9);
        c.drawRoundRect(new RectF(left, top, right, bottom), 9, 9, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        paint.setTextSize(label.length() > 2 ? 11f : 20f);
        paint.setTextAlign(Paint.Align.CENTER);
        c.drawText(label, (left + right) / 2f, (top + bottom) / 2f + 4f, paint);
    }

    private void fill(Canvas c, float left, float top, float right, float bottom, int color) {
        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);
        c.drawRect(left, top, right, bottom, paint);
    }

    private void choosePlot(float sx, float sy) {
        float worldX = cameraX + sx / tileSize;
        float worldY = cameraY + (sy - sceneTop) / tileSize;
        float best = Float.MAX_VALUE;
        for (int i = 0; i < crops.length; i++) {
            float dx = worldX - (PLOT_X[i] + .5f);
            float dy = worldY - (PLOT_Y[i] + .5f);
            float distance = dx * dx + dy * dy;
            if (distance < best) {
                best = distance;
                selectedPlot = i;
            }
        }
        invalidate();
    }

    private void doFarmAction(int action) {
        int index = selectedPlot;
        boolean changed = false;
        if (action == 0 && crops[index] == 0) {
            crops[index] = 1;
            changed = true;
        } else if (action == 1 && crops[index] == 1) {
            crops[index] = 2;
            readyAt[index] = System.currentTimeMillis() + 25000L;
            changed = true;
        } else if (action == 2 && crops[index] == 3) {
            crops[index] = 0;
            readyAt[index] = 0;
            coins += 10;
            changed = true;
        } else if (action == 0) {
            host.showMessage("Petak ini sudah terisi. Pilih petak kosong untuk menanam.");
        } else if (action == 1) {
            host.showMessage("Tanaman harus ditanam terlebih dahulu.");
        } else {
            host.showMessage("Tanaman belum siap dipanen. Siram dan tunggu sampai tumbuh.");
        }

        if (changed) {
            if (online && network != null) {
                String actionName = action == 0 ? "plant" : action == 1 ? "water" : "harvest";
                network.sendFarmAction(index, actionName);
            }
            saveGame();
            invalidate();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();
        float h = getHeight();
        float w = getWidth();

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                if (y > h - 137 && x < 180) {
                    float cx = 77f;
                    float cy = h - 68f;
                    float dx = x - cx;
                    float dy = y - cy;
                    touchDirectionX = 0;
                    touchDirectionY = 0;
                    if (Math.abs(dx) < 18 && Math.abs(dy) < 18) {
                        touchDirectionX = 0;
                        touchDirectionY = 0;
                    } else if (Math.abs(dx) > Math.abs(dy)) touchDirectionX = dx < 0 ? -1 : 1;
                    else touchDirectionY = dy < 0 ? -1 : 1;
                    return true;
                }
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    touchDirectionX = 0;
                    touchDirectionY = 0;
                    if (y < 52 && x > w - 110) {
                        host.requestOnline();
                    } else if (y < 52 && x > w - 205 && x <= w - 110) {
                        host.requestOffline();
                    } else if (y > h - 137 && x > w - 120) {
                        if (y > h - 52) doFarmAction(2);
                        else if (y > h - 95) doFarmAction(1);
                        else doFarmAction(0);
                    } else if (y >= sceneTop && y <= sceneBottom) {
                        choosePlot(x, y);
                    }
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                touchDirectionX = 0;
                touchDirectionY = 0;
                return true;
        }
        return true;
    }
}
