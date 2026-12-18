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
    private Button tabTv, tabBox;
    private int tab = 0;   // 0 = Samsung, 1 = Bbox

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("telecommande", MODE_PRIVATE);
        tv = new SamsungRemote(prefs);
        box = new AndroidTvRemote(prefs);
        tab = prefs.getInt("tab", 0);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(12), dp(10), dp(12), dp(6));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        tabTv = tabButton("Télé Samsung", 0);
        tabBox = tabButton("Bbox", 1);
        Button gear = key("⚙", null, 0xFF2A3350);
        gear.setOnClickListener(v -> showSettings());
        head.addView(tabTv, new LinearLayout.LayoutParams(0, dp(46), 1f));
        head.addView(tabBox, new LinearLayout.LayoutParams(0, dp(46), 1f));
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

    private void buildRemote(LinearLayout c) {
        c.addView(row(
                key("⏻", "POWER", RED),
                key("Source", "SOURCE", KEY),
                key("TV", "TV", KEY),
                key("Accueil", "HOME", KEY)));
        c.addView(row(
                appKey("Netflix", 0xFFE50914, "11101200001", "https://www.netflix.com/title"),
                appKey("Prime Video", 0xFF00A8E1, "3201512006785", "https://app.primevideo.com")));
        c.addView(space(8));
        c.addView(row(key("Retour", "BACK", KEY), key("▲", "UP", KEY), key("Menu", "MENU", KEY)));
        c.addView(row(key("◀", "LEFT", KEY), key("OK", "OK", ACCENT), key("▶", "RIGHT", KEY)));
        c.addView(row(key("Info", "INFO", KEY), key("▼", "DOWN", KEY), key("Guide", "GUIDE", KEY)));
        c.addView(space(8));

        LinearLayout vc = new LinearLayout(this);
        vc.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout vol = col(key("Vol +", "VOL_UP", KEY), key("🔇", "MUTE", KEY), key("Vol −", "VOL_DOWN", KEY));
        LinearLayout ch = col(key("Chaîne +", "CH_UP", KEY), key("OK", "OK", ACCENT), key("Chaîne −", "CH_DOWN", KEY));
        vc.addView(vol, new LinearLayout.LayoutParams(0, -2, 1f));
        vc.addView(ch, new LinearLayout.LayoutParams(0, -2, 1f));
        c.addView(vc);
        c.addView(space(8));

        c.addView(row(key("⏪", "REW", KEY), key("▶", "PLAY", KEY), key("⏸", "PAUSE", KEY),
                key("⏹", "STOP", KEY), key("⏩", "FF", KEY)));
        c.addView(space(8));
        c.addView(row(key("1", "N1", KEY), key("2", "N2", KEY), key("3", "N3", KEY)));
        c.addView(row(key("4", "N4", KEY), key("5", "N5", KEY), key("6", "N6", KEY)));
        c.addView(row(key("7", "N7", KEY), key("8", "N8", KEY), key("9", "N9", KEY)));
        c.addView(row(blank(), key("0", "N0", KEY), blank()));
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private View space(int h) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(h)));
        return v;
    }

    private View blank() {
        return new View(this);
    }

    private LinearLayout row(View... items) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        for (View v : items) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(54), 1f);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            r.addView(v, lp);
        }
        return r;
    }

    private LinearLayout col(View... items) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        for (View v : items) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(54));
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            r.addView(v, lp);
        }
        return r;
    }

    private RippleDrawable bg(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(14));
        return new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), g, null);
    }

    private Button base(String label, int color) {
        Button bt = new Button(this);
        bt.setText(label);
        bt.setAllCaps(false);
        bt.setTextColor(TXT);
        bt.setTextSize(label.length() > 2 ? 14 : 20);
        bt.setTypeface(Typeface.DEFAULT_BOLD);
        bt.setStateListAnimator(null);
        bt.setPadding(0, 0, 0, 0);
        bt.setBackground(bg(color));
        return bt;
    }

    private Button tabButton(String label, int index) {
        Button bt = base(label, KEY);
        bt.setTextSize(15);
        bt.setOnClickListener(v -> {
            tab = index;
            prefs.edit().putInt("tab", tab).apply();
            refreshTabs();
        });
        return bt;
    }

    private void refreshTabs() {
        tabTv.setBackground(bg(tab == 0 ? ACCENT : KEY));
        tabBox.setBackground(bg(tab == 1 ? ACCENT : KEY));
        status.setText(tab == 0 ? "Télé Samsung" : "Bbox");
    }

    private boolean repeatable(String k) {
        return k.equals("VOL_UP") || k.equals("VOL_DOWN") || k.equals("CH_UP") || k.equals("CH_DOWN")
                || k.equals("UP") || k.equals("DOWN") || k.equals("LEFT") || k.equals("RIGHT");
    }

    private Button key(String label, final String k, int color) {
        Button bt = base(label, color);
        if (k == null) return bt;
        if (repeatable(k)) {
            final Runnable[] rep = new Runnable[1];
            rep[0] = () -> {
                press(k);
                ui.postDelayed(rep[0], 150);
            };
            bt.setOnTouchListener((v, e) -> {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        v.setPressed(true);
                        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                        press(k);
                        ui.postDelayed(rep[0], 450);
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.setPressed(false);
                        ui.removeCallbacks(rep[0]);
                        return true;
                    default:
                        return true;
                }
            });
        } else {
            bt.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                press(k);
            });
        }
        return bt;
    }

    private Button appKey(String label, int color, final String samsungId, final String link) {
        Button bt = base(label, color);
        bt.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            launchApp(samsungId, link);
        });
        return bt;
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
                setStatus(toTv ? "Télé Samsung ✓" : "Bbox ✓");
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
