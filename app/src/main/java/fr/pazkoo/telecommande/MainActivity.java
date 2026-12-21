package fr.pazkoo.telecommande;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.net.Inet4Address;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int BG = 0xFF0E1320;
    private static final int KEY = 0xFF1F2A44;
    private static final int TXT = 0xFFE8ECF4;
    private static final int ACCENT = 0xFF4C7DFF;
    private static final int RED = 0xFFD64550;

    // Touches : nom logique -> code Samsung / code Android TV
    private static final Map<String, String> SAM = new HashMap<>();
    private static final Map<String, Integer> ATV = new HashMap<>();

    private static void k(String name, String sam, int atv) {
        SAM.put(name, sam);
        ATV.put(name, atv);
    }

    static {
        k("POWER", "KEY_POWER", 26);
        k("UP", "KEY_UP", 19);
        k("DOWN", "KEY_DOWN", 20);
        k("LEFT", "KEY_LEFT", 21);
        k("RIGHT", "KEY_RIGHT", 22);
        k("OK", "KEY_ENTER", 23);
        k("BACK", "KEY_RETURN", 4);
        k("HOME", "KEY_HOME", 3);
        k("MENU", "KEY_MENU", 82);
        k("SOURCE", "KEY_SOURCE", 178);
        k("TV", "KEY_TV", 170);
        k("VOL_UP", "KEY_VOLUP", 24);
        k("VOL_DOWN", "KEY_VOLDOWN", 25);
        k("MUTE", "KEY_MUTE", 164);
        k("CH_UP", "KEY_CHUP", 166);
        k("CH_DOWN", "KEY_CHDOWN", 167);
        k("PLAY", "KEY_PLAY", 126);
        k("PAUSE", "KEY_PAUSE", 127);
        k("STOP", "KEY_STOP", 86);
        k("REW", "KEY_REWIND", 89);
        k("FF", "KEY_FF", 90);
        k("INFO", "KEY_INFO", 165);
        k("GUIDE", "KEY_GUIDE", 172);
        for (int n = 0; n <= 9; n++) k("N" + n, "KEY_" + n, 7 + n);
    }

    private SharedPreferences prefs;
    private SamsungRemote tv;
    private AndroidTvRemote box;
    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView status;
    private KeyView tabTv, tabBox;
    private int tab = 0;   // 0 = Samsung, 1 = Bbox
    private volatile String appName = "";

    private static String friendly(String pkg) {
        if (pkg.contains("netflix")) return "Netflix";
        if (pkg.contains("amazon")) return "Prime Video";
        if (pkg.contains("youtube")) return "YouTube";
        if (pkg.contains("disney")) return "Disney+";
        if (pkg.contains("tvlauncher") || pkg.contains("leanbacklauncher")) return "Accueil Android TV";
        if (pkg.contains("bouygues") || pkg.contains("bytel")) return "TV Bbox";
        return pkg;
    }

    private String okText(boolean toTv) {
        if (toTv) return "Télé Samsung ✓";
        return appName.isEmpty() ? "Bbox ✓" : "Bbox ✓ · " + appName;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("telecommande", MODE_PRIVATE);
        tv = new SamsungRemote(prefs);
        box = new AndroidTvRemote(prefs);
        box.setAppListener(pkg -> {
            appName = friendly(pkg);
            if (tab == 1) setStatus(okText(false));
        });
        tab = prefs.getInt("tab", 0);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(12), dp(10), dp(12), dp(6));
        // Affichage bord à bord (Android 15) : on laisse la place sous la barre d'état et au-dessus de la barre de navigation.
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(dp(12), insets.getSystemWindowInsetTop() + dp(12), dp(12),
                    insets.getSystemWindowInsetBottom() + dp(6));
            return insets;
        });

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        tabTv = new KeyView(this, "tv", "Télé Samsung", KEY, KeyView.ALL);
        tabBox = new KeyView(this, null, "Bbox", KEY, KeyView.ALL);
        tabTv.setOnClickListener(v -> selectTab(0));
        tabBox.setOnClickListener(v -> selectTab(1));
        KeyView gear = new KeyView(this, "gear", null, 0xFF2A3350, KeyView.ALL);
        gear.setOnClickListener(v -> showSettings());
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, dp(46), 1f);
        l1.setMargins(0, 0, dp(6), 0);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, dp(46), 1f);
        l2.setMargins(0, 0, dp(6), 0);
        head.addView(tabTv, l1);
        head.addView(tabBox, l2);
        head.addView(gear, new LinearLayout.LayoutParams(dp(52), dp(46)));
        root.addView(head);

        status = new TextView(this);
        status.setTextColor(0xFF8FA3D0);
        status.setTextSize(13);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, dp(6), 0, dp(6));
        root.addView(status);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        buildRemote(body);
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        root.requestApplyInsets();

        refreshTabs();
        if (prefs.getString("tv_ip", "").isEmpty() && prefs.getString("box_ip", "").isEmpty()) {
            ui.postDelayed(this::showSettings, 300);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        exec.execute(() -> {
            tv.close();
            box.close();
        });
    }

    // ---------- Interface ----------

    private void selectTab(int index) {
        tab = index;
        prefs.edit().putInt("tab", tab).apply();
        refreshTabs();
        final String bip = prefs.getString("box_ip", "").trim();
        if (tab == 1 && !bip.isEmpty()) {
            exec.execute(() -> {
                try {
                    box.connect(bip);
                    setStatus(okText(false));
                } catch (Exception e) {
                    setStatus(msg(e));
                }
            });
        }
    }

    private void refreshTabs() {
        tabTv.setColor(tab == 0 ? ACCENT : KEY);
        tabBox.setColor(tab == 1 ? ACCENT : KEY);
        status.setText(tab == 0 ? "Télé Samsung" : "Bbox");
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private boolean repeatable(String k) {
        return k.equals("VOL_UP") || k.equals("VOL_DOWN") || k.equals("CH_UP") || k.equals("CH_DOWN")
                || k.equals("UP") || k.equals("DOWN") || k.equals("LEFT") || k.equals("RIGHT");
    }

    private final Map<String, Runnable> repeats = new HashMap<>();

    private void startPress(final String k) {
        press(k);
        if (!repeatable(k)) return;
        Runnable r = new Runnable() {
            @Override
            public void run() {
                press(k);
                ui.postDelayed(this, 140);
            }
        };
        repeats.put(k, r);
        ui.postDelayed(r, 450);
    }

    private void endPress(String k) {
        Runnable r = repeats.remove(k);
        if (r != null) ui.removeCallbacks(r);
    }

    /** Touche qui envoie la commande logique k (avec répétition si on garde le doigt dessus). */
    private KeyView key(String icon, String label, final String k, int color, int shape) {
        final KeyView v = new KeyView(this, icon, label, color, shape);
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.setPressed(true);
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    startPress(k);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.setPressed(false);
                    endPress(k);
                    return true;
                default:
                    return true;
            }
        });
        return v;
    }

    private KeyView appKey(String label, int color, final String samsungId, final String link) {
        KeyView v = new KeyView(this, null, label, color, KeyView.ALL);
        v.setOnClickListener(x -> {
            x.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            launchApp(samsungId, link);
        });
        return v;
    }

    private LinearLayout row(int heightDp, View... items) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER);
        for (View v : items) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(heightDp), 1f);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            r.addView(v, lp);
        }
        return r;
    }

    private LinearLayout rocker(String title, String up, String down, String upIcon, String downIcon) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        KeyView a = key(upIcon, null, up, KEY, KeyView.TOP);
        KeyView m = new KeyView(this, null, title, 0xFF161D30, KeyView.MID);
        m.setClickable(false);
        KeyView b = key(downIcon, null, down, KEY, KeyView.BOT);
        c.addView(a, new LinearLayout.LayoutParams(-1, dp(58)));
        c.addView(m, new LinearLayout.LayoutParams(-1, dp(34)));
        c.addView(b, new LinearLayout.LayoutParams(-1, dp(58)));
        return c;
    }

    private View title(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(0xFF6F7FA8);
        v.setTextSize(12);
        v.setGravity(Gravity.CENTER);
        v.setPadding(0, dp(14), 0, dp(2));
        return v;
    }

    private void buildRemote(LinearLayout c) {
        c.addView(row(58,
                key("power", null, "POWER", RED, KeyView.CIRCLE),
                key("source", "Source", "SOURCE", KEY, KeyView.ALL),
                key("tv", "TV", "TV", KEY, KeyView.ALL),
                key("home", "Accueil", "HOME", KEY, KeyView.ALL)));
        c.addView(row(50,
                appKey("NETFLIX", 0xFFB20710, "11101200001", "https://www.netflix.com/title"),
                appKey("Prime Video", 0xFF0B6FA4, "3201512006785", "https://app.primevideo.com")));

        c.addView(title("Navigation"));
        c.addView(row(58,
                key("back", "Retour", "BACK", KEY, KeyView.ALL),
                key("info", "Info", "INFO", KEY, KeyView.ALL),
                key("guide", "Guide", "GUIDE", KEY, KeyView.ALL),
                key("menu", "Menu", "MENU", KEY, KeyView.ALL)));

        DPadView pad = new DPadView(this);
        pad.setListener(new DPadView.Listener() {
            @Override public void down(String k) { startPress(k); }
            @Override public void up(String k) { endPress(k); }
        });
        LinearLayout padBox = new LinearLayout(this);
        padBox.setGravity(Gravity.CENTER);
        padBox.setPadding(0, dp(8), 0, dp(8));
        padBox.addView(pad, new LinearLayout.LayoutParams(-1, -2));
        c.addView(padBox);

        c.addView(title("Volume · Chaînes"));
        LinearLayout vc = new LinearLayout(this);
        vc.setOrientation(LinearLayout.HORIZONTAL);
        vc.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout vol = rocker("VOL", "VOL_UP", "VOL_DOWN", "plus", "minus");
        LinearLayout ch = rocker("CH", "CH_UP", "CH_DOWN", "up", "down");
        vc.addView(vol, new LinearLayout.LayoutParams(0, -2, 1f));
        FrameLayoutHolder mid = new FrameLayoutHolder(this, key("mute", null, "MUTE", KEY, KeyView.CIRCLE), dp(60));
        vc.addView(mid.view, new LinearLayout.LayoutParams(0, -2, 0.8f));
        vc.addView(ch, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(-1, -2);
        vlp.setMargins(dp(14), 0, dp(14), 0);
        c.addView(vc, vlp);

        c.addView(title("Lecture"));
        c.addView(row(54,
                key("rew", null, "REW", KEY, KeyView.ALL),
                key("play", null, "PLAY", KEY, KeyView.ALL),
                key("pause", null, "PAUSE", KEY, KeyView.ALL),
                key("stop", null, "STOP", KEY, KeyView.ALL),
                key("ff", null, "FF", KEY, KeyView.ALL)));

        c.addView(title("Chiffres"));
        c.addView(row(54, key(null, "1", "N1", KEY, KeyView.ALL), key(null, "2", "N2", KEY, KeyView.ALL), key(null, "3", "N3", KEY, KeyView.ALL)));
        c.addView(row(54, key(null, "4", "N4", KEY, KeyView.ALL), key(null, "5", "N5", KEY, KeyView.ALL), key(null, "6", "N6", KEY, KeyView.ALL)));
        c.addView(row(54, key(null, "7", "N7", KEY, KeyView.ALL), key(null, "8", "N8", KEY, KeyView.ALL), key(null, "9", "N9", KEY, KeyView.ALL)));
        c.addView(row(54, new View(this), key(null, "0", "N0", KEY, KeyView.ALL), new View(this)));
        c.addView(new View(this), new LinearLayout.LayoutParams(1, dp(20)));
    }

    /** Centre une vue de taille fixe dans sa colonne. */
    private static final class FrameLayoutHolder {
        final LinearLayout view;

        FrameLayoutHolder(Context c, View inner, int size) {
            view = new LinearLayout(c);
            view.setGravity(Gravity.CENTER);
            view.addView(inner, new LinearLayout.LayoutParams(size, size));
        }
    }

    private void setStatus(final String s) {
        ui.post(() -> status.setText(s));
    }

    // ---------- Envoi des commandes ----------

    private boolean isVolume(String k) {
        return k.equals("VOL_UP") || k.equals("VOL_DOWN") || k.equals("MUTE");
    }

    private void press(final String k) {
        final boolean toTv = tab == 0 || (prefs.getBoolean("vol_tv", true) && isVolume(k));
        final String ip = prefs.getString(toTv ? "tv_ip" : "box_ip", "").trim();
        if (ip.isEmpty()) {
            setStatus("Adresse IP manquante : ouvre ⚙");
            return;
        }
        exec.execute(() -> {
            try {
                if (toTv) {
                    tv.ensure(ip);
                    tv.key(SAM.get(k));
                } else {
                    box.connect(ip);
                    box.key(ATV.get(k));
                }
                setStatus(okText(toTv));
            } catch (Exception e) {
                if (toTv) tv.close();
                else box.close();
                setStatus(msg(e));
            }
        });
    }

    private void launchApp(final String samsungId, final String link) {
        final boolean toTv = tab == 0;
        final String ip = prefs.getString(toTv ? "tv_ip" : "box_ip", "").trim();
        if (ip.isEmpty()) {
            setStatus("Adresse IP manquante : ouvre ⚙");
            return;
        }
        exec.execute(() -> {
            try {
                if (toTv) {
                    tv.ensure(ip);
                    tv.launch(samsungId);
                } else {
                    box.connect(ip);
                    box.launch(link);
                }
                setStatus("Lancement…");
            } catch (Exception e) {
                if (toTv) tv.close();
                else box.close();
                setStatus(msg(e));
            }
        });
    }

    private String msg(Exception e) {
        String m = e.getMessage();
        return (m == null || m.isEmpty()) ? "Erreur de connexion" : m;
    }

    // ---------- Réglages ----------

    private EditText field(String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setInputType(InputType.TYPE_CLASS_PHONE);
        e.setSingleLine(true);
        return e;
    }

    private TextView label(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(13);
        v.setPadding(0, dp(10), 0, 0);
        return v;
    }

    private void showSettings() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(20), dp(8), dp(20), 0);

        final EditText tvIp = field("ex. 192.168.1.20", prefs.getString("tv_ip", ""));
        final EditText boxIp = field("ex. 192.168.1.30", prefs.getString("box_ip", ""));
        final CheckBox volTv = new CheckBox(this);
        volTv.setText("Volume toujours sur la télé (même depuis l'onglet Bbox)");
        volTv.setChecked(prefs.getBoolean("vol_tv", true));

        Button find = new Button(this);
        find.setText("Chercher la Bbox sur le wifi");
        find.setAllCaps(false);
        find.setOnClickListener(v -> findBox(boxIp));

        Button pair = new Button(this);
        pair.setText("Associer la Bbox (une seule fois)");
        pair.setAllCaps(false);
        pair.setOnClickListener(v -> {
            prefs.edit().putString("box_ip", boxIp.getText().toString().trim()).apply();
            startPairing(boxIp.getText().toString().trim());
        });

        l.addView(label("Adresse IP de la télé Samsung (Paramètres > Général > Réseau)"));
        l.addView(tvIp);
        l.addView(label("Adresse IP de la Bbox (décodeur TV)"));
        l.addView(boxIp);
        l.addView(find);
        l.addView(pair);
        l.addView(volTv);

        ScrollView sv = new ScrollView(this);
        sv.addView(l);
        new AlertDialog.Builder(this)
                .setTitle("Réglages")
                .setView(sv)
                .setPositiveButton("Enregistrer", (d, w) -> {
                    prefs.edit()
                            .putString("tv_ip", tvIp.getText().toString().trim())
                            .putString("box_ip", boxIp.getText().toString().trim())
                            .putBoolean("vol_tv", volTv.isChecked())
                            .apply();
                    exec.execute(() -> {
                        tv.close();
                        box.close();
                    });
                    setStatus("Réglages enregistrés");
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    private void findBox(final EditText target) {
        final NsdManager nsd = (NsdManager) getSystemService(Context.NSD_SERVICE);
        final boolean[] done = {false};
        final boolean[] resolving = {false};
        final NsdManager.DiscoveryListener[] dl = new NsdManager.DiscoveryListener[1];
        setStatus("Recherche de la Bbox…");
        dl[0] = new NsdManager.DiscoveryListener() {
            @Override public void onStartDiscoveryFailed(String t, int c) { setStatus("Recherche impossible : saisis l'IP à la main"); }
            @Override public void onStopDiscoveryFailed(String t, int c) {}
            @Override public void onDiscoveryStarted(String t) {}
            @Override public void onDiscoveryStopped(String t) {}
            @Override public void onServiceLost(NsdServiceInfo s) {}

            @Override
            public void onServiceFound(NsdServiceInfo s) {
                synchronized (done) {
                    if (done[0] || resolving[0]) return;
                    resolving[0] = true;
                }
                nsd.resolveService(s, new NsdManager.ResolveListener() {
                    @Override
                    public void onResolveFailed(NsdServiceInfo si, int err) {
                        synchronized (done) { resolving[0] = false; }
                    }

                    @Override
                    public void onServiceResolved(NsdServiceInfo si) {
                        if (si.getHost() instanceof Inet4Address) {
                            final String host = si.getHost().getHostAddress();
                            synchronized (done) { done[0] = true; }
                            ui.post(() -> {
                                target.setText(host);
                                setStatus("Bbox trouvée : " + host);
                            });
                            try { nsd.stopServiceDiscovery(dl[0]); } catch (Exception ignored) {}
                        } else {
                            synchronized (done) { resolving[0] = false; }
                        }
                    }
                });
            }
        };
        try {
            nsd.discoverServices("_androidtvremote2._tcp.", NsdManager.PROTOCOL_DNS_SD, dl[0]);
        } catch (Exception e) {
            setStatus("Recherche impossible : saisis l'IP à la main");
            return;
        }
        ui.postDelayed(() -> {
            synchronized (done) {
                if (done[0]) return;
                done[0] = true;
            }
            try { nsd.stopServiceDiscovery(dl[0]); } catch (Exception ignored) {}
            setStatus("Bbox introuvable : saisis l'IP à la main");
        }, 12000);
    }

    private void startPairing(final String ip) {
        if (ip.isEmpty()) {
            setStatus("Renseigne d'abord l'IP de la Bbox");
            return;
        }
        setStatus("Association… un code va s'afficher sur la télé");
        exec.execute(() -> {
            try {
                box.close();
                final AndroidTvRemote.Pairing p = box.beginPairing(ip);
                ui.post(() -> askCode(p));
            } catch (Exception e) {
                setStatus("Association impossible : " + msg(e));
            }
        });
    }

    private void askCode(final AndroidTvRemote.Pairing p) {
        final EditText code = new EditText(this);
        code.setHint("Code à 6 caractères");
        code.setSingleLine(true);
        code.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        FrameHolder h = new FrameHolder(this, code);
        new AlertDialog.Builder(this)
                .setTitle("Code affiché sur la télé")
                .setView(h.view)
                .setCancelable(false)
                .setPositiveButton("Valider", (d, w) -> exec.execute(() -> {
                    try {
                        box.finishPairing(p, code.getText().toString());
                        setStatus("Bbox associée ✓");
                    } catch (Exception e) {
                        setStatus("Association échouée : " + msg(e));
                    }
                }))
                .setNegativeButton("Annuler", (d, w) -> exec.execute(() -> AndroidTvRemote.closeQuietly(p.socket)))
                .show();
    }

    private static final class FrameHolder {
        final LinearLayout view;

        FrameHolder(Context c, View inner) {
            view = new LinearLayout(c);
            int pad = Math.round(20 * c.getResources().getDisplayMetrics().density);
            view.setPadding(pad, pad / 2, pad, 0);
            view.addView(inner, new ViewGroup.LayoutParams(-1, -2));
        }
    }
}
