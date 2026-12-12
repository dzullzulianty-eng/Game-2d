package id.pixelFarm.game;

import org.json.JSONObject;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

public final class NetworkClient {
    public interface Listener {
        void onConnected();
        void onDisconnected(String reason);
        void onConnectionError(String reason);
        void onState(JSONObject state);
    }

    private final Listener listener;
    private final OkHttpClient client;
    private WebSocket socket;
    private String playerName = "Petani";
    private String roomName = "desa-1";
    private boolean closedByUser;

    public NetworkClient(Listener listener) {
        this.listener = listener;
        this.client = new OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .pingInterval(20, TimeUnit.SECONDS)
                .build();
    }

    public void connect(String url, String name, String room) {
        playerName = name;
        roomName = room;
        closedByUser = false;
        try {
            Request request = new Request.Builder().url(url).build();
            socket = client.newWebSocket(request, new WebSocketListener() {
                @Override
                public void onOpen(WebSocket webSocket, Response response) {
                    try {
                        JSONObject join = new JSONObject();
                        join.put("type", "join");
                        join.put("name", playerName);
                        join.put("room", roomName);
                        webSocket.send(join.toString());
                        listener.onConnected();
                    } catch (Exception e) {
                        listener.onConnectionError(e.getMessage());
                    }
                }

                @Override
                public void onMessage(WebSocket webSocket, String text) {
                    try {
                        JSONObject message = new JSONObject(text);
                        if ("state".equals(message.optString("type"))) listener.onState(message);
                        else if ("error".equals(message.optString("type"))) {
                            listener.onConnectionError(message.optString("message", "Server menolak koneksi."));
                        }
                    } catch (Exception ignored) {
                        // Invalid messages are ignored; they do not crash the game loop.
                    }
                }

                @Override
                public void onClosed(WebSocket webSocket, int code, String reason) {
                    if (!closedByUser) listener.onDisconnected(reason);
                }

                @Override
                public void onFailure(WebSocket webSocket, Throwable t, Response response) {
                    if (!closedByUser) listener.onConnectionError(
                            t.getMessage() == null ? "Koneksi gagal." : t.getMessage());
                }
            });
        } catch (Exception e) {
            listener.onConnectionError(e.getMessage() == null ? "URL tidak valid." : e.getMessage());
        }
    }

    public void sendPosition(float x, float y, int facing, boolean moving) {
        JSONObject message = new JSONObject();
        try {
            message.put("type", "move");
            message.put("x", x);
            message.put("y", y);
            message.put("facing", facing);
            message.put("moving", moving);
            send(message);
        } catch (Exception ignored) { }
    }

    public void sendFarmAction(int plot, String action) {
        JSONObject message = new JSONObject();
        try {
            message.put("type", "farm");
            message.put("plot", plot);
            message.put("action", action);
            send(message);
        } catch (Exception ignored) { }
    }

    public void sendCropReady(int plot) {
        JSONObject message = new JSONObject();
        try {
            message.put("type", "ready");
            message.put("plot", plot);
            send(message);
        } catch (Exception ignored) { }
    }

    private void send(JSONObject message) {
        WebSocket current = socket;
        if (current != null) current.send(message.toString());
    }

    public void close() {
        closedByUser = true;
        WebSocket current = socket;
        socket = null;
        if (current != null) current.close(1000, "Kembali ke mode offline");
        client.dispatcher().executorService().shutdown();
    }
}
