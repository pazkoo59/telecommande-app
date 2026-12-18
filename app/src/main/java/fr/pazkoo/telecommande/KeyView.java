package fr.pazkoo.telecommande;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** Touche dessinée à la main : fond arrondi + pictogramme vectoriel + libellé optionnel. */
final class KeyView extends View {
    static final int ALL = 0, TOP = 1, MID = 2, BOT = 3, CIRCLE = 4;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint solid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private String icon;
    private String label;
    private int color;
    private final int shape;
    private final float density;

    KeyView(Context c, String icon, String label, int color, int shape) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        this.icon = icon;
        this.label = label;
        this.color = color;
        this.shape = shape;
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeCap(Paint.Cap.ROUND);
        ink.setStrokeJoin(Paint.Join.ROUND);
        ink.setColor(0xFFE8ECF4);
        solid.setStyle(Paint.Style.FILL);
        solid.setColor(0xFFE8ECF4);
        txt.setColor(0xFFE8ECF4);
        txt.setTypeface(Typeface.DEFAULT_BOLD);
        txt.setTextAlign(Paint.Align.CENTER);
        setClickable(true);
    }

    void setColor(int c) {
        color = c;
        invalidate();
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }

    private static int lighten(int c) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        r += (255 - r) * 30 / 100;
        g += (255 - g) * 30 / 100;
        b += (255 - b) * 30 / 100;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    @Override
    protected void onDraw(Canvas cv) {
        float w = getWidth(), h = getHeight();
        fill.setColor(isPressed() ? lighten(color) : color);
        float big = 14 * density, small = 3 * density;
        if (shape == CIRCLE) {
            cv.drawCircle(w / 2, h / 2, Math.min(w, h) / 2, fill);
        } else {
            float tl = big, tr = big, br = big, bl = big;
            if (shape == TOP) { bl = small; br = small; }
            else if (shape == MID) { tl = small; tr = small; bl = small; br = small; }
            else if (shape == BOT) { tl = small; tr = small; }
            path.reset();
            rect.set(0, 0, w, h);
            path.addRoundRect(rect, new float[]{tl, tl, tr, tr, br, br, bl, bl}, Path.Direction.CW);
            cv.drawPath(path, fill);
        }

        float m = Math.min(w, h);
        boolean both = icon != null && label != null;
        float cx = w / 2;
        float cy = both ? h * 0.40f : h / 2;
        float s = (both ? m * 0.26f : m * 0.30f);
        if (icon != null) {
            if (shape == CIRCLE) s = m * 0.24f;
            ink.setStrokeWidth(Math.max(2f * density, s * 0.16f));
            drawIcon(cv, icon, cx, cy, s);
        }
        if (label != null) {
            txt.setTextSize(both ? 11 * density : (label.length() <= 2 ? 22 * density : 15 * density));
            float y = both ? h * 0.85f : h / 2 - (txt.ascent() + txt.descent()) / 2;
            cv.drawText(label, cx, y, txt);
        }
    }

    private void line(Canvas c, float cx, float cy, float s, float x1, float y1, float x2, float y2) {
        c.drawLine(cx + x1 * s, cy + y1 * s, cx + x2 * s, cy + y2 * s, ink);
    }

    private void tri(Canvas c, float cx, float cy, float s, float x1, float y1, float x2, float y2, float x3, float y3) {
        path.reset();
        path.moveTo(cx + x1 * s, cy + y1 * s);
        path.lineTo(cx + x2 * s, cy + y2 * s);
        path.lineTo(cx + x3 * s, cy + y3 * s);
        path.close();
        c.drawPath(path, solid);
    }

    private void box(Canvas c, float cx, float cy, float s, float l, float t, float r, float b, boolean filled) {
        rect.set(cx + l * s, cy + t * s, cx + r * s, cy + b * s);
        c.drawRect(rect, filled ? solid : ink);
    }

    private void drawIcon(Canvas c, String n, float cx, float cy, float s) {
        switch (n) {
            case "power":
                rect.set(cx - 0.8f * s, cy - 0.8f * s, cx + 0.8f * s, cy + 0.8f * s);
                c.drawArc(rect, -60, 300, false, ink);
                line(c, cx, cy, s, 0, -1f, 0, -0.1f);
                break;
            case "up":
                path.reset();
                path.moveTo(cx - 0.7f * s, cy + 0.35f * s);
                path.lineTo(cx, cy - 0.35f * s);
                path.lineTo(cx + 0.7f * s, cy + 0.35f * s);
                c.drawPath(path, ink);
                break;
            case "down":
                path.reset();
                path.moveTo(cx - 0.7f * s, cy - 0.35f * s);
                path.lineTo(cx, cy + 0.35f * s);
                path.lineTo(cx + 0.7f * s, cy - 0.35f * s);
                c.drawPath(path, ink);
                break;
            case "back":
                path.reset();
                path.moveTo(cx - 0.25f * s, cy - 0.75f * s);
                path.lineTo(cx - 0.85f * s, cy - 0.15f * s);
                path.lineTo(cx - 0.25f * s, cy + 0.45f * s);
                path.moveTo(cx - 0.85f * s, cy - 0.15f * s);
                path.lineTo(cx + 0.3f * s, cy - 0.15f * s);
                path.quadTo(cx + 0.9f * s, cy - 0.15f * s, cx + 0.9f * s, cy + 0.45f * s);
                path.lineTo(cx + 0.9f * s, cy + 0.6f * s);
                c.drawPath(path, ink);
                break;
            case "home":
                path.reset();
                path.moveTo(cx - 0.9f * s, cy - 0.05f * s);
                path.lineTo(cx, cy - 0.85f * s);
                path.lineTo(cx + 0.9f * s, cy - 0.05f * s);
                path.moveTo(cx - 0.6f * s, cy - 0.25f * s);
                path.lineTo(cx - 0.6f * s, cy + 0.8f * s);
                path.lineTo(cx + 0.6f * s, cy + 0.8f * s);
                path.lineTo(cx + 0.6f * s, cy - 0.25f * s);
                c.drawPath(path, ink);
                break;
            case "menu":
                line(c, cx, cy, s, -0.8f, -0.55f, 0.8f, -0.55f);
                line(c, cx, cy, s, -0.8f, 0f, 0.8f, 0f);
                line(c, cx, cy, s, -0.8f, 0.55f, 0.8f, 0.55f);
                break;
            case "source":
                box(c, cx, cy, s, -0.95f, -0.65f, 0.95f, 0.7f, false);
                path.reset();
                path.moveTo(cx - 0.5f * s, cy + 0.03f * s);
                path.lineTo(cx + 0.4f * s, cy + 0.03f * s);
                path.moveTo(cx, cy - 0.35f * s);
                path.lineTo(cx + 0.4f * s, cy + 0.03f * s);
                path.lineTo(cx, cy + 0.4f * s);
                c.drawPath(path, ink);
                break;
            case "tv":
                box(c, cx, cy, s, -0.95f, -0.75f, 0.95f, 0.4f, false);
                line(c, cx, cy, s, -0.5f, 0.85f, 0.5f, 0.85f);
                line(c, cx, cy, s, 0f, 0.4f, 0f, 0.85f);
                break;
            case "info":
                c.drawCircle(cx, cy, 0.9f * s, ink);
                c.drawCircle(cx, cy - 0.4f * s, 0.1f * s, solid);
                line(c, cx, cy, s, 0f, -0.05f, 0f, 0.5f);
                break;
            case "guide":
                box(c, cx, cy, s, -0.85f, -0.85f, -0.1f, -0.1f, false);
                box(c, cx, cy, s, 0.1f, -0.85f, 0.85f, -0.1f, false);
                box(c, cx, cy, s, -0.85f, 0.1f, -0.1f, 0.85f, false);
                box(c, cx, cy, s, 0.1f, 0.1f, 0.85f, 0.85f, false);
                break;
            case "mute":
                path.reset();
                path.moveTo(cx - 0.95f * s, cy - 0.3f * s);
                path.lineTo(cx - 0.5f * s, cy - 0.3f * s);
                path.lineTo(cx, cy - 0.75f * s);
                path.lineTo(cx, cy + 0.75f * s);
                path.lineTo(cx - 0.5f * s, cy + 0.3f * s);
                path.lineTo(cx - 0.95f * s, cy + 0.3f * s);
                path.close();
                c.drawPath(path, solid);
                line(c, cx, cy, s, 0.35f, -0.35f, 0.95f, 0.35f);
                line(c, cx, cy, s, 0.95f, -0.35f, 0.35f, 0.35f);
                break;
            case "plus":
                line(c, cx, cy, s, -0.7f, 0f, 0.7f, 0f);
                line(c, cx, cy, s, 0f, -0.7f, 0f, 0.7f);
                break;
            case "minus":
                line(c, cx, cy, s, -0.7f, 0f, 0.7f, 0f);
                break;
            case "play":
                tri(c, cx, cy, s, -0.5f, -0.8f, 0.8f, 0f, -0.5f, 0.8f);
                break;
            case "pause":
                box(c, cx, cy, s, -0.6f, -0.7f, -0.15f, 0.7f, true);
                box(c, cx, cy, s, 0.15f, -0.7f, 0.6f, 0.7f, true);
                break;
            case "stop":
                box(c, cx, cy, s, -0.65f, -0.65f, 0.65f, 0.65f, true);
                break;
            case "rew":
                tri(c, cx, cy, s, -0.1f, -0.6f, -0.9f, 0f, -0.1f, 0.6f);
                tri(c, cx, cy, s, 0.8f, -0.6f, 0f, 0f, 0.8f, 0.6f);
                break;
            case "ff":
                tri(c, cx, cy, s, -0.8f, -0.6f, 0f, 0f, -0.8f, 0.6f);
                tri(c, cx, cy, s, 0.1f, -0.6f, 0.9f, 0f, 0.1f, 0.6f);
                break;
            case "gear":
                c.drawCircle(cx, cy, 0.4f * s, ink);
                for (int k = 0; k < 8; k++) {
                    double a = k * Math.PI / 4;
                    float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
                    line(c, cx, cy, s, 0.65f * ca, 0.65f * sa, 0.95f * ca, 0.95f * sa);
                }
                break;
            default:
                break;
        }
    }
}
