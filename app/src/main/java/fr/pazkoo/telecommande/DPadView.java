package fr.pazkoo.telecommande;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

/** Croix directionnelle ronde : 4 directions + OK au centre. */
final class DPadView extends View {
    interface Listener {
        void down(String key);
        void up(String key);
    }

    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hi = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint center = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();
    private final float density;
    private Listener listener;
    private String active;

    DPadView(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        ring.setColor(0xFF1B2338);
        hi.setColor(0xFF3A4A78);
        center.setColor(0xFF4C7DFF);
        ink.setStyle(Paint.Style.STROKE);
        ink.setColor(0xFFE8ECF4);
        ink.setStrokeCap(Paint.Cap.ROUND);
        ink.setStrokeJoin(Paint.Join.ROUND);
        txt.setColor(0xFFFFFFFF);
        txt.setTypeface(Typeface.DEFAULT_BOLD);
        txt.setTextAlign(Paint.Align.CENTER);
    }

    void setListener(Listener l) {
        listener = l;
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        int size = Math.min(w, Math.round(200 * density));
        setMeasuredDimension(size, size);
    }

    private String zone(float x, float y) {
        float r = getWidth() / 2f;
        float dx = x - r, dy = y - r;
        double d = Math.sqrt(dx * dx + dy * dy);
        if (d > r) return null;
        if (d < r * 0.36) return "OK";
        double a = Math.toDegrees(Math.atan2(dy, dx));   // 0 = droite, 90 = bas
        if (a >= -45 && a < 45) return "RIGHT";
        if (a >= 45 && a < 135) return "DOWN";
        if (a >= -135 && a < -45) return "UP";
        return "LEFT";
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                String z = zone(e.getX(), e.getY());
                if (z == null) return false;
                active = z;
                invalidate();
                performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                if (listener != null) listener.down(z);
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                String z = active;
                active = null;
                invalidate();
                if (z != null && listener != null) listener.up(z);
                return true;
            }
            default:
                return true;
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float r = getWidth() / 2f;
        c.drawCircle(r, r, r, ring);
        if (active != null && !active.equals("OK")) {
            rect.set(0, 0, getWidth(), getHeight());
            float start = active.equals("RIGHT") ? -45 : active.equals("DOWN") ? 45 : active.equals("LEFT") ? 135 : -135;
            c.drawArc(rect, start, 90, true, hi);
        }
        // centre OK
        center.setColor(("OK".equals(active)) ? 0xFF7FA0FF : 0xFF4C7DFF);
        c.drawCircle(r, r, r * 0.36f, center);
        txt.setTextSize(r * 0.2f);
        c.drawText("OK", r, r - (txt.ascent() + txt.descent()) / 2, txt);
        // chevrons
        ink.setStrokeWidth(Math.max(2.5f * density, r * 0.035f));
        float d = r * 0.66f, k = r * 0.085f;
        chevron(c, r, r - d, 0, -1, k);
        chevron(c, r, r + d, 0, 1, k);
        chevron(c, r - d, r, -1, 0, k);
        chevron(c, r + d, r, 1, 0, k);
    }

    private void chevron(Canvas c, float x, float y, int dx, int dy, float k) {
        path.reset();
        if (dy != 0) {
            path.moveTo(x - 1.4f * k, y - dy * 0.7f * k);
            path.lineTo(x, y + dy * 0.7f * k);
            path.lineTo(x + 1.4f * k, y - dy * 0.7f * k);
        } else {
            path.moveTo(x - dx * 0.7f * k, y - 1.4f * k);
            path.lineTo(x + dx * 0.7f * k, y);
            path.lineTo(x - dx * 0.7f * k, y + 1.4f * k);
        }
        c.drawPath(path, ink);
    }
}
