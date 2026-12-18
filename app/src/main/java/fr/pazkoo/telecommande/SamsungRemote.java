package fr.pazkoo.telecommande;

import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

/** Télé Samsung Smart TV (Tizen, 2016 et après) : WebSocket sécurisé sur le port 8002. */
final class SamsungRemote {
    private final SharedPreferences prefs;
    private OkHttpClient client;
    private WebSocket ws;
    private volatile boolean open;
    private String ip;

    SamsungRemote(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    synchronized void ensure(String ip) throws Exception {
        if (open && ws != null && ip.equals(this.ip)) return;
        close();
        this.ip = ip;
        if (client == null) {
            client = new OkHttpClient.Builder()
                    .sslSocketFactory(Certs.plainContext().getSocketFactory(), Certs.TRUST_ALL)
                    .hostnameVerifier((h, s) -> true)
                    .connectTimeout(6, TimeUnit.SECONDS)
                    .readTimeout(0, TimeUnit.MILLISECONDS)
                    .pingInterval(20, TimeUnit.SECONDS)
                    .build();
        }
        String token = prefs.getString("sam_token", "");
        String name = URLEncoder.encode(
                Base64.encodeToString("Telecommande".getBytes("UTF-8"), Base64.NO_WRAP), "UTF-8");
        String url = "wss://" + ip + ":8002/api/v2/channels/samsung.remote.control?name=" + name
                + (token.isEmpty() ? "" : "&token=" + token);
        final CountDownLatch latch = new CountDownLatch(1);
        final boolean[] refused = {false};
        ws = client.newWebSocket(new Request.Builder().url(url).build(), new WebSocketListener() {
            @Override
            public void onMessage(WebSocket w, String text) {
                try {
                    JSONObject o = new JSONObject(text);
                    String ev = o.optString("event");
                    if ("ms.channel.connect".equals(ev)) {
                        JSONObject d = o.optJSONObject("data");
                        if (d != null) {
                            String t = d.optString("token", "");
                            if (!t.isEmpty()) prefs.edit().putString("sam_token", t).apply();
                        }
                        open = true;
                        latch.countDown();
                    } else if ("ms.channel.unauthorized".equals(ev) || "ms.channel.timeOut".equals(ev)) {
                        refused[0] = true;
                        latch.countDown();
                    }
                } catch (Exception ignored) {
                }
            }

            @Override
            public void onFailure(WebSocket w, Throwable t, Response r) {
                open = false;
                latch.countDown();
            }

            @Override
            public void onClosed(WebSocket w, int code, String reason) {
                open = false;
            }
        });
        boolean got = latch.await(25, TimeUnit.SECONDS);
        if (!got || !open) {
            close();
            if (refused[0]) throw new IOException("Demande refusée sur la télé");
            throw new IOException("La télé ne répond pas. Allumée ? Sur le même wifi ? Accepte la demande à l'écran.");
        }
    }

    synchronized void key(String samsungKey) throws Exception {
        JSONObject p = new JSONObject()
                .put("Cmd", "Click")
                .put("DataOfCmd", samsungKey)
                .put("Option", "false")
                .put("TypeOfRemote", "SendRemoteKey");
        send(new JSONObject().put("method", "ms.remote.control").put("params", p));
    }

    synchronized void launch(String appId) throws Exception {
        JSONObject data = new JSONObject().put("action_type", "DEEP_LINK").put("appId", appId);
        JSONObject p = new JSONObject().put("event", "ed.apps.launch").put("to", "host").put("data", data);
        send(new JSONObject().put("method", "ms.channel.emit").put("params", p));
    }

    private void send(JSONObject o) throws IOException {
        if (ws == null || !ws.send(o.toString())) {
            open = false;
            throw new IOException("Connexion à la télé perdue");
        }
    }

    synchronized void close() {
        open = false;
        if (ws != null) {
            try {
                ws.cancel();
            } catch (Exception ignored) {
            }
            ws = null;
        }
    }
}
