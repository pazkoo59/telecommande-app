package fr.pazkoo.telecommande;

import android.content.SharedPreferences;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLSocket;

/**
 * Décodeur Android TV (Bbox Miami, etc.) : protocole « Android TV Remote v2 ».
 * Association par code à 6 caractères sur le port 6467, puis commandes sur le port 6466.
 */
final class AndroidTvRemote {
    private final SharedPreferences prefs;
    private SSLSocket sock;
    private OutputStream os;
    private volatile boolean ready;
    private String ip;
    private volatile AppListener appListener;

    interface AppListener {
        void onApp(String packageName);
    }

    void setAppListener(AppListener l) {
        appListener = l;
    }

    AndroidTvRemote(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    // ---------- Association (une seule fois) ----------

    static final class Pairing {
        SSLSocket socket;
        X509Certificate serverCert;
    }

    private static Proto.Out pm() {
        return new Proto.Out().varint(1, 2).varint(2, 200);
    }

    private static Map<Integer, List<Object>> readPairing(InputStream is) throws Exception {
        Map<Integer, List<Object>> m = Proto.parse(Proto.readFramed(is));
        if (Proto.firstInt(m, 2, 200) != 200) throw new IOException("Association refusée par le décodeur");
        return m;
    }

    private SSLSocket open(String ip, int port) throws Exception {
        Certs.load(prefs);
        SSLSocket s = (SSLSocket) Certs.clientContext().getSocketFactory().createSocket();
        s.connect(new InetSocketAddress(ip, port), 6000);
        s.setSoTimeout(0);
        s.startHandshake();
        return s;
    }

    /** Étape 1 : le décodeur affiche un code à l'écran. */
    Pairing beginPairing(String ip) throws Exception {
        Pairing p = new Pairing();
        p.socket = open(ip, 6467);
        p.serverCert = (X509Certificate) p.socket.getSession().getPeerCertificates()[0];
        OutputStream o = p.socket.getOutputStream();
        InputStream i = p.socket.getInputStream();

        Proto.writeFramed(o, pm().msg(10, new Proto.Out().str(1, "androidtvremote2").str(2, "Telecommande")).toBytes());
        readPairing(i);

        Proto.Out enc = new Proto.Out().varint(1, 3).varint(2, 6);   // hexadécimal, 6 caractères
        Proto.writeFramed(o, pm().msg(20, new Proto.Out().msg(1, enc).varint(3, 1)).toBytes());
        readPairing(i);

        Proto.writeFramed(o, pm().msg(30, new Proto.Out().msg(1, enc).varint(2, 1)).toBytes());
        readPairing(i);
        return p;
    }

    private static byte[] strip(byte[] b) {
        if (b.length > 1 && b[0] == 0) {
            byte[] r = new byte[b.length - 1];
            System.arraycopy(b, 1, r, 0, r.length);
            return r;
        }
        return b;
    }

    private static byte[] hex(String s) {
        byte[] r = new byte[s.length() / 2];
        for (int k = 0; k < r.length; k++) r[k] = (byte) Integer.parseInt(s.substring(2 * k, 2 * k + 2), 16);
        return r;
    }

    /** Étape 2 : on envoie le code lu à l'écran. */
    void finishPairing(Pairing p, String code) throws Exception {
        code = code.trim().toUpperCase();
        if (!code.matches("[0-9A-F]{6}")) throw new IOException("Le code fait 6 caractères (0-9 et A-F)");
        RSAPublicKey c = (RSAPublicKey) Certs.clientCert().getPublicKey();
        RSAPublicKey s = (RSAPublicKey) p.serverCert.getPublicKey();
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        md.update(strip(c.getModulus().toByteArray()));
        md.update(strip(c.getPublicExponent().toByteArray()));
        md.update(strip(s.getModulus().toByteArray()));
        md.update(strip(s.getPublicExponent().toByteArray()));
        md.update(hex(code.substring(2)));
        byte[] digest = md.digest();
        if ((digest[0] & 0xFF) != Integer.parseInt(code.substring(0, 2), 16)) {
            closeQuietly(p.socket);
            throw new IOException("Code incorrect");
        }
        Proto.writeFramed(p.socket.getOutputStream(), pm().msg(40, new Proto.Out().bytes(1, digest)).toBytes());
        readPairing(p.socket.getInputStream());
        closeQuietly(p.socket);
    }

    static void closeQuietly(SSLSocket s) {
        try {
            if (s != null) s.close();
        } catch (Exception ignored) {
        }
    }

    // ---------- Commandes ----------

    synchronized void connect(String ip) throws Exception {
        if (ready && sock != null && !sock.isClosed() && ip.equals(this.ip)) return;
        close();
        this.ip = ip;
        final SSLSocket s;
        try {
            s = open(ip, 6466);
        } catch (IOException e) {
            throw new IOException("Décodeur injoignable. Allumé ? Sur le même wifi ? Déjà associé ?");
        }
        sock = s;
        os = s.getOutputStream();
        final CountDownLatch latch = new CountDownLatch(1);
        final InputStream is = s.getInputStream();
        Thread t = new Thread(() -> {
            try {
                while (true) {
                    Map<Integer, List<Object>> m = Proto.parse(Proto.readFramed(is));
                    if (m.containsKey(1)) {            // le décodeur demande notre configuration
                        Proto.Out info = new Proto.Out().str(1, "Telecommande").str(2, "Pazkoo")
                                .varint(3, 1).str(4, "1").str(5, "fr.pazkoo.telecommande").str(6, "1.0.0");
                        write(new Proto.Out().msg(1, new Proto.Out().varint(1, 622).msg(2, info)));
                    } else if (m.containsKey(2)) {     // « actif »
                        write(new Proto.Out().msg(2, new Proto.Out().varint(1, 622)));
                        ready = true;
                        latch.countDown();
                    } else if (m.containsKey(8)) {     // ping
                        Map<Integer, List<Object>> pi = Proto.parse(Proto.first(m, 8));
                        write(new Proto.Out().msg(9, new Proto.Out().varint(1, Proto.firstInt(pi, 1, 0))));
                    } else if (m.containsKey(20)) {    // infos sur l'application au premier plan
                        try {
                            Map<Integer, List<Object>> ime = Proto.parse(Proto.first(m, 20));
                            byte[] ai = Proto.first(ime, 1);
                            if (ai != null) {
                                byte[] pkg = Proto.first(Proto.parse(ai), 12);
                                AppListener al = appListener;
                                if (pkg != null && al != null) {
                                    al.onApp(new String(pkg, java.nio.charset.StandardCharsets.UTF_8));
                                }
                            }
                        } catch (Exception ignored) {
                        }
                    } else if (m.containsKey(40)) {
                        ready = true;
                        latch.countDown();
                    } else if (m.containsKey(3)) {     // erreur
                        break;
                    }
                }
            } catch (Exception ignored) {
            }
            ready = false;
            latch.countDown();
            closeQuietly(s);
        }, "atv-reader");
        t.setDaemon(true);
        t.start();
        if (!latch.await(10, TimeUnit.SECONDS) || !ready) {
            close();
            throw new IOException("Le décodeur ne répond pas. Faut-il l'associer à nouveau (⚙) ?");
        }
    }

    private final Object wlock = new Object();

    private void write(Proto.Out o) throws IOException {
        synchronized (wlock) {
            Proto.writeFramed(os, o.toBytes());
        }
    }

    void key(int androidKeyCode) throws Exception {
        write(new Proto.Out().msg(10, new Proto.Out().varint(1, androidKeyCode).varint(2, 3)));
    }

    void launch(String link) throws Exception {
        write(new Proto.Out().msg(90, new Proto.Out().str(1, link)));
    }

    synchronized void close() {
        ready = false;
        closeQuietly(sock);
        sock = null;
    }
}
