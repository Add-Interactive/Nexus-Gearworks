package com.addinteractive.gearworks;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/** v0.2 — DEPTH. The movement now sits IN a photograph: a photoreal
 *  phone interior (PCB, battery, copper pipes, shielding) with a big
 *  brass-rimmed recess, and the animated gear train mounted into it.
 *  Depth is faked the way painters and watchmakers fake it:
 *  - extruded gear flanks (you see the SIDE of every gear)
 *  - soft contact shadows pooled on the plate under each wheel
 *  - one fixed light (upper left): highlights and shading are drawn
 *    in screen space, so they stay put while the metal turns
 *  - brushed-metal rings, deep lightening holes with inner walls
 *  - a striped barrel bridge with real screws and a jeweled bearing
 *  - TILT PARALLAX: the layers shift against each other with the
 *    phone's tilt (accelerometer) — the photograph is the floor,
 *    the escape wheel rides highest, so the eye reads real depth
 *  The train still genuinely meshes (shared module, phase-aligned). */
public class GearworksView extends View implements SensorEventListener {
    private static final int[][] METALS = {
        {0xFFEFD08A, 0xFFC9A227, 0xFF6E5210},  // brass
        {0xFFF0B27A, 0xFFB87333, 0xFF5E3416},  // copper
        {0xFFD6DEEC, 0xFF8A93A6, 0xFF3E4656},  // steel
    };

    private static class Gear {
        float cx, cy, rPitch, phase, z, thick;
        int teeth, parent, metal, style;
        Path outline;
        Shader bodyShader, shadowShader, hubShader;
        float rRoot, rTip;
    }

    private final List<Gear> gears = new ArrayList<>();
    private float module, u;
    private int W, H;
    private boolean running = false;
    private Bitmap plate;
    private final RectF plateRect = new RectF();
    private Shader vignette;
    private Path springSpiral;
    private float balCx, balCy, balR, secCx, secCy;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private SensorManager sm;
    private float rawTx, rawTy, tiltX, tiltY;

    public GearworksView(Context ctx) {
        super(ctx);
        plate = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.plate);
        sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        running = true;
        if (sm != null) {
            Sensor acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (acc != null) sm.registerListener(this, acc, SensorManager.SENSOR_DELAY_GAME);
        }
        postInvalidateDelayed(16);
    }

    @Override protected void onDetachedFromWindow() {
        running = false;
        if (sm != null) sm.unregisterListener(this);
        super.onDetachedFromWindow();
    }

    @Override public void onSensorChanged(SensorEvent e) {
        rawTx = clamp(-e.values[0] / 9.81f, -0.7f, 0.7f);
        rawTy = clamp(e.values[1] / 9.81f, -0.7f, 0.7f);
    }

    @Override public void onAccuracyChanged(Sensor s, int a) { }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : v > hi ? hi : v;
    }

    private float shiftX(float z) { return tiltX * u * 0.030f * z; }
    private float shiftY(float z) { return tiltY * u * 0.030f * z; }

    // ---------------- layout ----------------
    private Gear addGear(float cx, float cy, int teeth, int parent, double dirDeg, int metal, int style, float z) {
        Gear g = new Gear();
        g.teeth = teeth; g.parent = parent; g.metal = metal; g.style = style; g.z = z;
        g.rPitch = teeth * module / 2f;
        if (parent >= 0) {
            Gear par = gears.get(parent);
            double a = Math.toRadians(dirDeg);
            float dist = par.rPitch + g.rPitch;
            g.cx = par.cx + (float) Math.cos(a) * dist;
            g.cy = par.cy + (float) Math.sin(a) * dist;
            double ratio = (double) par.teeth / teeth;
            g.phase = (float) (a * (1 + ratio) + Math.PI - Math.PI / teeth);
        } else {
            g.cx = cx; g.cy = cy;
        }
        g.rTip = g.rPitch + module * 0.80f;
        g.rRoot = g.rPitch - module * 0.95f;
        g.thick = clamp(g.rPitch * 0.11f, 3f, 15f);
        g.outline = gearOutline(teeth, g.rTip, g.rRoot, style);
        int[] mc = METALS[metal];
        g.bodyShader = new RadialGradient(-g.rPitch * 0.35f, -g.rPitch * 0.35f, g.rPitch * 1.5f,
            new int[]{mc[0], mc[1], mc[2]}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        g.hubShader = new RadialGradient(-g.rPitch * 0.05f, -g.rPitch * 0.05f, g.rPitch * 0.24f,
            new int[]{0xFFF4F7FC, 0xFF8A93A6, 0xFF2E3440}, new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP);
        g.shadowShader = new RadialGradient(0, 0, g.rTip * 1.38f,
            new int[]{0xC4000000, 0x70000000, 0x00000000}, new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP);
        gears.add(g);
        return g;
    }

    private Path gearOutline(int teeth, float rTip, float rRoot, int style) {
        Path path = new Path();
        double pitch = Math.PI * 2 / teeth;
        for (int i = 0; i < teeth; i++) {
            double a0 = i * pitch;
            if (style == 1) {
                pt(path, i == 0, a0, rRoot);
                pt(path, false, a0 + pitch * 0.52, rTip);
                pt(path, false, a0 + pitch * 0.98, rRoot);
            } else {
                pt(path, i == 0, a0, rRoot);
                pt(path, false, a0 + pitch * 0.30, rRoot);
                pt(path, false, a0 + pitch * 0.42, rTip);
                pt(path, false, a0 + pitch * 0.58, rTip);
                pt(path, false, a0 + pitch * 0.70, rRoot);
            }
        }
        path.close();
        return path;
    }

    private void pt(Path path, boolean first, double ang, float r) {
        float x = (float) Math.cos(ang) * r, y = (float) Math.sin(ang) * r;
        if (first) path.moveTo(x, y); else path.lineTo(x, y);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        W = w; H = h; u = Math.min(w, h);
        module = u * 0.0111f;
        gears.clear();
        // barrel seated in the photograph's brass recess (center ~0.50w, 0.525h)
        addGear(0.50f * w, 0.525f * h, 54, -1, 0, 0, 0, 0.55f);   // 0 barrel
        addGear(0, 0, 32, 0, -50, 2, 0, 0.70f);                   // 1 center, steel
        addGear(0, 0, 24, 1, 100, 1, 0, 0.80f);                   // 2 third, copper
        addGear(0, 0, 15, 2, 150, 0, 1, 0.95f);                   // 3 escape, brass
        addGear(0, 0, 20, 0, 140, 1, 0, 0.65f);                   // 4 lower, copper
        addGear(0, 0, 12, 4, 75, 2, 0, 0.75f);                    // 5 pinion, steel
        balCx = 0.66f * w; balCy = 0.83f * h; balR = 0.15f * u;
        secCx = 0.40f * w; secCy = 0.085f * h;
        springSpiral = new Path();
        for (int i = 0; i <= 220; i++) {
            double t = i / 220.0, ang = t * Math.PI * 7.5, r = balR * 0.62 * t;
            float x = (float) Math.cos(ang) * (float) r, y = (float) Math.sin(ang) * (float) r;
            if (i == 0) springSpiral.moveTo(x, y); else springSpiral.lineTo(x, y);
        }
        float mx = u * 0.055f, my = u * 0.055f;
        plateRect.set(-mx, -my, w + mx, h + my);
        vignette = new RadialGradient(w / 2f, h * 0.42f, Math.max(w, h) * 0.80f,
            new int[]{0x00000000, 0x38000000, 0xB0000000}, new float[]{0.55f, 0.82f, 1f}, Shader.TileMode.CLAMP);
    }

    private float gearAngle(int idx, float driverAngle) {
        Gear g = gears.get(idx);
        if (g.parent < 0) return driverAngle;
        Gear par = gears.get(g.parent);
        return -(float) par.teeth / g.teeth * gearAngle(g.parent, driverAngle) + g.phase;
    }

    // ---------------- drawing ----------------
    @Override protected void onDraw(Canvas c) {
        if (W == 0) return;
        double t = SystemClock.uptimeMillis() / 1000.0;
        tiltX += (rawTx - tiltX) * 0.05f;
        tiltY += (rawTy - tiltY) * 0.05f;
        float driver = (float) Math.toRadians(t * 6.0);

        // the photograph (the floor of the world — shifts least)
        if (plate != null) {
            c.save();
            c.translate(shiftX(0.30f), shiftY(0.30f));
            c.drawBitmap(plate, null, plateRect, null);
            c.restore();
        } else {
            p.setStyle(Paint.Style.FILL); p.setColor(0xFF07090E);
            c.drawRect(0, 0, W, H, p);
        }
        // contact shadows pooled on the plate
        for (Gear g : gears) drawContactShadow(c, g.cx, g.cy, g.rTip, g.shadowShader);
        drawContactShadow(c, balCx, balCy, balR * 1.15f, null);
        drawContactShadow(c, secCx, secCy, module * 9.5f, null);

        for (int i = 0; i < gears.size(); i++) {
            drawGear(c, gears.get(i), (float) Math.toDegrees(gearAngle(i, driver)));
        }
        drawBarrelBridge(c);
        drawSeconds(c, t);
        drawBalance(c, t);
        drawSweep(c, t);
        p.setShader(vignette); p.setStyle(Paint.Style.FILL);
        c.drawRect(0, 0, W, H, p);
        p.setShader(null);

        if (running) postInvalidateDelayed(16);
    }

    private void drawContactShadow(Canvas c, float bx, float by, float r, Shader shader) {
        float x = bx + shiftX(0.30f) + r * 0.10f;
        float y = by + shiftY(0.30f) + r * 0.16f;
        c.save();
        c.translate(x, y);
        c.scale(1f, 0.94f);
        if (shader != null) {
            p.setShader(shader);
        } else {
            p.setShader(new RadialGradient(0, 0, r * 1.35f,
                new int[]{0xB4000000, 0x60000000, 0x00000000}, new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        }
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(0, 0, r * 1.35f, p);
        p.setShader(null);
        c.restore();
    }

    private void drawGear(Canvas c, Gear g, float angleDeg) {
        int[] mc = METALS[g.metal];
        float dx = g.cx + shiftX(g.z), dy = g.cy + shiftY(g.z);
        c.save();
        c.translate(dx, dy);
        c.rotate(angleDeg);
        // extruded flank: the SIDE of the gear, stepped down-right
        int steps = 4;
        float sx = g.thick * 0.55f / steps, sy = g.thick / steps;
        p.setStyle(Paint.Style.FILL); p.setShader(null);
        p.setColor(darken(mc[2], 0.55f));
        c.save();
        for (int s = 0; s < steps; s++) {
            c.translate(sx, sy);
            c.drawPath(g.outline, p);
        }
        c.restore();
        // top face
        p.setShader(g.bodyShader);
        c.drawPath(g.outline, p);
        p.setShader(null);
        // brushed-metal rings
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setColor(0x24FFFFFF);
        for (float fr : new float[]{0.45f, 0.63f, 0.80f}) {
            pStroke.setStrokeWidth(module * 0.30f);
            c.drawCircle(0, 0, g.rRoot * fr, pStroke);
        }
        pStroke.setColor(0x18000000);
        for (float fr : new float[]{0.54f, 0.72f}) {
            pStroke.setStrokeWidth(module * 0.22f);
            c.drawCircle(0, 0, g.rRoot * fr, pStroke);
        }
        // rim
        pStroke.setStrokeWidth(module * 0.55f);
        pStroke.setColor(mc[2]);
        c.drawCircle(0, 0, g.rRoot - module * 0.5f, pStroke);
        pStroke.setStrokeWidth(module * 0.15f);
        pStroke.setColor(0x50FFFFFF);
        c.drawCircle(0, 0, g.rRoot - module * 0.95f, pStroke);
        // lightening holes with inner walls, or spokes
        int holes = g.teeth >= 30 ? 5 : g.teeth >= 18 ? 4 : 0;
        if (holes > 0) {
            float hr = g.rPitch * 0.20f, ring = g.rPitch * 0.60f;
            for (int i = 0; i < holes; i++) {
                double a = i * Math.PI * 2 / holes;
                float hx = (float) Math.cos(a) * ring, hy = (float) Math.sin(a) * ring;
                p.setStyle(Paint.Style.FILL); p.setColor(0xE60A0C10);
                c.drawCircle(hx, hy, hr, p);
                pStroke.setStrokeWidth(module * 0.16f);
                pStroke.setColor(0x59000000);
                c.drawArc(hx - hr, hy - hr, hx + hr, hy + hr, 15, 150, false, pStroke);
                pStroke.setColor(0x4DFFFFFF);
                c.drawArc(hx - hr, hy - hr, hx + hr, hy + hr, 195, 150, false, pStroke);
            }
        } else if (g.teeth >= 12) {
            pStroke.setStrokeWidth(module * 0.55f); pStroke.setColor(darken(mc[2], 0.8f));
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2;
                c.drawLine(0, 0, (float) Math.cos(a) * g.rRoot * 0.92f, (float) Math.sin(a) * g.rRoot * 0.92f, pStroke);
            }
        }
        // rotating sheen arc
        pStroke.setStrokeWidth(module * 0.5f);
        pStroke.setColor(0x2EFFFFFF);
        c.drawArc(-g.rPitch * 0.8f, -g.rPitch * 0.8f, g.rPitch * 0.8f, g.rPitch * 0.8f, 195, 55, false, pStroke);
        c.restore();
        // fixed-light overlay (screen space: stays put while metal turns)
        c.save();
        c.translate(dx, dy);
        Path clip = new Path();
        clip.addCircle(0, 0, g.rRoot * 1.01f, Path.Direction.CW);
        c.clipPath(clip);
        Shader hi = new RadialGradient(-g.rPitch * 0.55f, -g.rPitch * 0.55f, g.rPitch * 0.95f,
            new int[]{0x59FFFFFF, 0x00FFFFFF}, new float[]{0f, 1f}, Shader.TileMode.CLAMP);
        p.setShader(hi); p.setStyle(Paint.Style.FILL);
        c.drawCircle(0, 0, g.rRoot, p);
        Shader sh = new RadialGradient(g.rPitch * 0.6f, g.rPitch * 0.65f, g.rPitch * 1.05f,
            new int[]{0x6B000000, 0x00000000}, new float[]{0f, 1f}, Shader.TileMode.CLAMP);
        p.setShader(sh);
        c.drawCircle(0, 0, g.rRoot, p);
        p.setShader(null);
        c.restore();
        // hub + jewel (fixed light: specular stays upper-left)
        c.save();
        c.translate(dx, dy);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF14161C);
        c.drawCircle(0, 0, g.rPitch * 0.215f, p);
        p.setShader(g.hubShader);
        c.drawCircle(0, 0, g.rPitch * 0.16f, p);
        p.setShader(null);
        float jr = Math.max(u * 0.009f, g.rPitch * 0.062f);
        p.setColor(0xFF5E0A18);
        c.drawCircle(0, 0, jr * 1.35f, p);
        p.setColor(0xFFE0344A);
        c.drawCircle(0, 0, jr, p);
        p.setColor(0xD9FFFFFF);
        c.drawCircle(-jr * 0.35f, -jr * 0.35f, jr * 0.30f, p);
        c.restore();
    }

    private void drawBarrelBridge(Canvas c) {
        Gear b = gears.get(0);
        float hx = b.cx + shiftX(b.z), hy = b.cy + shiftY(b.z);
        float fx = hx - b.rPitch * 0.95f, fy = hy - b.rPitch * 0.90f;
        // shadow of the bridge on the barrel
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeCap(Paint.Cap.ROUND);
        pStroke.setStrokeWidth(b.rPitch * 0.40f);
        pStroke.setColor(0x59000000);
        c.drawLine(fx + b.rPitch * 0.06f, fy + b.rPitch * 0.09f, hx + b.rPitch * 0.06f, hy + b.rPitch * 0.09f, pStroke);
        // bridge body with Geneva stripes, clipped to the bar
        c.save();
        Path bar = new Path();
        bar.addCircle(hx, hy, b.rPitch * 0.52f, Path.Direction.CW);
        float ang = (float) Math.atan2(hy - fy, hx - fx);
        float bw = b.rPitch * 0.20f;
        float px = (float) Math.cos(ang + Math.PI / 2) * bw, py = (float) Math.sin(ang + Math.PI / 2) * bw;
        bar.moveTo(fx - px, fy - py); bar.lineTo(hx - px, hy - py);
        bar.lineTo(hx + px, hy + py); bar.lineTo(fx + px, fy + py); bar.close();
        bar.addCircle(fx, fy, bw * 1.15f, Path.Direction.CW);
        c.clipPath(bar);
        Shader grad = new LinearGradient(fx, fy, hx, hy,
            new int[]{0xFF8A93A6, 0xFFC7CEDD, 0xFF5A6376}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        p.setShader(grad); p.setStyle(Paint.Style.FILL);
        c.drawRect(Math.min(fx, hx) - bw * 2, Math.min(fy, hy) - bw * 2, Math.max(fx, hx) + bw * 2, Math.max(fy, hy) + bw * 2, p);
        p.setShader(null);
        pStroke.setStrokeWidth(b.rPitch * 0.085f);
        pStroke.setColor(0x30FFFFFF);
        for (int i = -3; i <= 5; i++) {
            float ox = (float) Math.cos(ang) * i * b.rPitch * 0.17f;
            float oy = (float) Math.sin(ang) * i * b.rPitch * 0.17f;
            c.drawLine(fx + ox - px * 1.6f, fy + oy - py * 1.6f, fx + ox + px * 1.6f, fy + oy + py * 1.6f, pStroke);
        }
        c.restore();
        pStroke.setStrokeWidth(Math.max(1.5f, module * 0.14f));
        pStroke.setColor(0x66000000);
        c.drawCircle(hx, hy, b.rPitch * 0.52f, pStroke);
        // foot screw + jeweled hub bearing
        drawScrewAt(c, fx, fy, b.rPitch * 0.17f, 35f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFC9A227);
        c.drawCircle(hx, hy, b.rPitch * 0.15f, p);
        p.setColor(0xFF5E0A18);
        c.drawCircle(hx, hy, b.rPitch * 0.105f, p);
        p.setColor(0xFFE0344A);
        c.drawCircle(hx, hy, b.rPitch * 0.082f, p);
        p.setColor(0xD9FFFFFF);
        c.drawCircle(hx - b.rPitch * 0.03f, hy - b.rPitch * 0.03f, b.rPitch * 0.024f, p);
        pStroke.setStrokeCap(Paint.Cap.BUTT);
    }

    private void drawScrewAt(Canvas c, float x, float y, float r, float slotDeg) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x66000000);
        c.drawCircle(x + r * 0.18f, y + r * 0.26f, r, p);
        Shader sg = new RadialGradient(x - r * 0.3f, y - r * 0.3f, r * 1.5f,
            new int[]{0xFFF4F7FC, 0xFF8A93A6, 0xFF3E4656}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        p.setShader(sg);
        c.drawCircle(x, y, r, p);
        p.setShader(null);
        c.save();
        c.translate(x, y); c.rotate(slotDeg);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(2f, r * 0.22f));
        pStroke.setColor(0xFF1B1F27);
        c.drawLine(-r * 0.78f, 0, r * 0.78f, 0, pStroke);
        c.restore();
    }

    private void drawSeconds(Canvas c, double t) {
        float x = secCx + shiftX(0.85f), y = secCy + shiftY(0.85f);
        float r = module * 6f;
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(module * 0.30f);
        pStroke.setColor(0xFF3A2E0C);
        c.drawCircle(x, y + module * 0.22f, r * 1.45f, pStroke);
        pStroke.setColor(0xFFC9A227);
        c.drawCircle(x, y, r * 1.45f, pStroke);
        pStroke.setStrokeWidth(module * 0.20f);
        pStroke.setColor(0xDDC9A227);
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            float r1 = r * 1.28f, r2 = r * (i % 3 == 0 ? 1.06f : 1.17f);
            c.drawLine(x + (float) Math.cos(a) * r1, y + (float) Math.sin(a) * r1,
                       x + (float) Math.cos(a) * r2, y + (float) Math.sin(a) * r2, pStroke);
        }
        double whole = Math.floor(t), frac = t - whole;
        double ease = frac < 0.16 ? 1 - Math.pow(1 - frac / 0.16, 3) : 1;
        float ang = (float) ((whole + ease) * 30.0);
        c.save();
        c.translate(x, y);
        c.rotate(ang);
        Path hand = new Path();
        hand.moveTo(-r * 0.10f, r * 0.30f); hand.lineTo(0, -r * 1.18f); hand.lineTo(r * 0.10f, r * 0.30f); hand.close();
        p.setStyle(Paint.Style.FILL); p.setColor(0xA6000000);
        c.save(); c.translate(module * 0.35f, module * 0.5f); c.drawPath(hand, p); c.restore();
        p.setColor(0xFFEFD08A);
        c.drawPath(hand, p);
        c.restore();
        p.setColor(0xFFD6DEEC);
        c.drawCircle(x, y, r * 0.16f, p);
    }

    private void drawBalance(Canvas c, double t) {
        double osc = Math.sin(t * Math.PI * 2 / 2.6);
        float ang = (float) (osc * 125.0);
        float x = balCx + shiftX(0.90f), y = balCy + shiftY(0.90f);
        c.save();
        c.translate(x, y);
        c.save();
        c.rotate(ang * 0.25f);
        float breathe = 1f + (float) osc * 0.045f;
        c.scale(breathe, breathe);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1.6f, u * 0.0028f));
        pStroke.setColor(0xB86A7FD8);
        c.drawPath(springSpiral, pStroke);
        c.restore();
        c.rotate(ang);
        // rim with a dark under-copy for thickness
        pStroke.setStrokeWidth(u * 0.020f);
        pStroke.setColor(0xFF4A3A08);
        c.drawCircle(u * 0.006f, u * 0.009f, balR, pStroke);
        pStroke.setColor(0xFFC9A227);
        c.drawCircle(0, 0, balR, pStroke);
        pStroke.setStrokeWidth(u * 0.010f);
        pStroke.setColor(0xFF8A93A6);
        c.drawCircle(0, 0, balR * 0.94f, pStroke);
        p.setStyle(Paint.Style.FILL); p.setColor(0xFF6E5210);
        c.drawRect(-balR, -u * 0.012f + u * 0.006f, balR, u * 0.012f + u * 0.006f, p);
        p.setColor(0xFFC9A227);
        c.drawRect(-balR, -u * 0.012f, balR, u * 0.012f, p);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            float sx = (float) Math.cos(a) * balR, sy = (float) Math.sin(a) * balR;
            p.setColor(0xFFEFD08A);
            c.drawCircle(sx, sy, u * 0.013f, p);
            p.setColor(0xFF6E5210);
            c.drawCircle(sx, sy, u * 0.006f, p);
        }
        c.restore();
        // bridge arm (shadow copy, then steel) + foot screw + jewel
        float ax = x + balR * 0.9f, ay = y - balR * 1.25f;
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeCap(Paint.Cap.ROUND);
        pStroke.setStrokeWidth(u * 0.034f);
        pStroke.setColor(0x59000000);
        c.drawLine(ax + u * 0.008f, ay + u * 0.012f, x + u * 0.008f, y + u * 0.012f, pStroke);
        pStroke.setStrokeWidth(u * 0.030f);
        pStroke.setColor(0xFF9AA3B5);
        c.drawLine(ax, ay, x, y, pStroke);
        pStroke.setStrokeCap(Paint.Cap.BUTT);
        drawScrewAt(c, ax, ay, u * 0.028f, 115f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF5E0A18);
        c.drawCircle(x, y, u * 0.020f, p);
        p.setColor(0xFFE0344A);
        c.drawCircle(x, y, u * 0.015f, p);
        p.setColor(0xD9FFFFFF);
        c.drawCircle(x - u * 0.005f, y - u * 0.005f, u * 0.004f, p);
    }

    private void drawSweep(Canvas c, double t) {
        double cyc = t % 11.0;
        if (cyc > 1.6) return;
        float prog = (float) (cyc / 1.6);
        float x = -u * 0.4f + prog * (W + u * 0.8f);
        c.save();
        c.translate(x, 0);
        c.rotate(18);
        Shader sweep = new LinearGradient(-u * 0.16f, 0, u * 0.16f, 0,
            new int[]{0x00FFFFFF, 0x10FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        p.setShader(sweep); p.setStyle(Paint.Style.FILL);
        c.drawRect(-u * 0.16f, -H * 0.3f, u * 0.16f, H * 1.3f, p);
        p.setShader(null);
        c.restore();
    }

    private static int darken(int col, float f) {
        return Color.rgb((int) (Color.red(col) * f), (int) (Color.green(col) * f), (int) (Color.blue(col) * f));
    }
}
