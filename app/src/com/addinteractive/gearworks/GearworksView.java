package com.addinteractive.gearworks;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** The whole app, v0.1: the inside of the phone with the glass gone.
 *  A steampunk watch movement fused with modern electronics, seen
 *  looking down through the screen — brass, copper and steel gears
 *  that genuinely MESH (shared module, phase-aligned teeth, ratios
 *  from tooth counts), a mainspring barrel, an escape wheel, an
 *  oscillating balance wheel with a breathing hairspring, a ticking
 *  seconds pinion, all screwed to a dark circuit plate with copper
 *  traces, travelling energy pulses and blinking micro-LEDs.
 *  Everything is procedural canvas work — no images — so it stays
 *  crisp at any resolution. There is NO UI yet, on purpose. */
public class GearworksView extends View {
    // palettes: {light, base, dark}
    private static final int[][] METALS = {
        {0xFFEFD08A, 0xFFC9A227, 0xFF6E5210},  // brass
        {0xFFF0B27A, 0xFFB87333, 0xFF5E3416},  // copper
        {0xFFD6DEEC, 0xFF8A93A6, 0xFF3E4656},  // steel
        {0xFFEFD08A, 0xFFC9A227, 0xFF6E5210},  // brass
        {0xFFF0B27A, 0xFFB87333, 0xFF5E3416},  // copper
        {0xFFD6DEEC, 0xFF8A93A6, 0xFF3E4656},  // steel
    };

    private static class Gear {
        float cx, cy, rPitch, phase;
        int teeth, parent, metal, style; // style 0 normal, 1 escape (pointed)
        Path outline;                    // gear teeth outline, local coords
        Shader bodyShader;
        float rRoot, rTip;
    }

    private final List<Gear> gears = new ArrayList<>();
    private final List<Path> traces = new ArrayList<>();
    private final List<PathMeasure> pulses = new ArrayList<>();
    private float module, u;
    private int W, H;
    private boolean running = false;
    private Shader bgShader, vignette, glowWarm, glowCool;
    private Path springSpiral;
    private float balCx, balCy, balR, secCx, secCy;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] screwAng = new float[6];

    public GearworksView(Context ctx) {
        super(ctx);
        Random r = new Random(11);
        for (int i = 0; i < 6; i++) screwAng[i] = r.nextFloat() * 360f;
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        running = true;
        postInvalidateDelayed(16);
    }

    @Override protected void onDetachedFromWindow() {
        running = false;
        super.onDetachedFromWindow();
    }

    // ---------------- layout ----------------
    private Gear addGear(float cx, float cy, int teeth, int parent, double dirFromParentDeg, int metal, int style) {
        Gear g = new Gear();
        g.teeth = teeth; g.parent = parent; g.metal = metal; g.style = style;
        g.rPitch = teeth * module / 2f;
        if (parent >= 0) {
            Gear par = gears.get(parent);
            double a = Math.toRadians(dirFromParentDeg);
            float dist = par.rPitch + g.rPitch;
            g.cx = par.cx + (float) Math.cos(a) * dist;
            g.cy = par.cy + (float) Math.sin(a) * dist;
            // mesh phase: when the parent has a tooth center pointing at
            // this gear, this gear must present a GAP at the contact —
            // derived in the class doc's predecessor notes.
            double ratio = (double) par.teeth / teeth;
            g.phase = (float) (a * (1 + ratio) + Math.PI - Math.PI / teeth);
        } else {
            g.cx = cx; g.cy = cy;
            g.phase = 0;
        }
        g.rTip = g.rPitch + module * 0.80f;
        g.rRoot = g.rPitch - module * 0.95f;
        g.outline = gearOutline(teeth, g.rPitch, g.rTip, g.rRoot, style);
        int[] mc = METALS[metal];
        g.bodyShader = new RadialGradient(-g.rPitch * 0.35f, -g.rPitch * 0.35f, g.rPitch * 1.5f,
            new int[]{mc[0], mc[1], mc[2]}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        gears.add(g);
        return g;
    }

    private Path gearOutline(int teeth, float rP, float rTip, float rRoot, int style) {
        Path path = new Path();
        double pitch = Math.PI * 2 / teeth;
        for (int i = 0; i < teeth; i++) {
            double a0 = i * pitch;
            if (style == 1) { // escape wheel: leaning pointed teeth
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
        module = u * 0.0115f;
        gears.clear(); traces.clear(); pulses.clear();
        // the train: barrel -> center -> third -> escape; barrel -> lower -> pinion
        addGear(0.34f * w, 0.27f * h, 54, -1, 0, 0, 0);          // 0 barrel (driver)
        addGear(0, 0, 32, 0, -38, 2, 0);                          // 1 center wheel, steel
        addGear(0, 0, 24, 1, 95, 1, 0);                           // 2 third wheel, copper
        addGear(0, 0, 15, 2, 30, 0, 1);                           // 3 escape wheel, brass, pointed
        addGear(0, 0, 20, 0, 128, 1, 0);                          // 4 lower wheel, copper
        addGear(0, 0, 12, 4, 80, 2, 0);                           // 5 pinion, steel
        balCx = 0.70f * w; balCy = 0.80f * h; balR = 0.155f * u;
        secCx = 0.14f * w; secCy = 0.065f * h;
        // hairspring spiral (local to balance center)
        springSpiral = new Path();
        for (int i = 0; i <= 220; i++) {
            double t = i / 220.0, ang = t * Math.PI * 7.5, r = balR * 0.62 * t;
            float x = (float) Math.cos(ang) * (float) r, y = (float) Math.sin(ang) * (float) r;
            if (i == 0) springSpiral.moveTo(x, y); else springSpiral.lineTo(x, y);
        }
        // circuit traces: seeded Manhattan walks on the plate
        Random rnd = new Random(42);
        for (int i = 0; i < 26; i++) {
            Path t = new Path();
            float x = rnd.nextFloat() * w, y = rnd.nextFloat() * h;
            t.moveTo(x, y);
            int segs = 2 + rnd.nextInt(4);
            for (int sgm = 0; sgm < segs; sgm++) {
                float len = (30 + rnd.nextFloat() * 120) * (u / 900f);
                if (rnd.nextBoolean()) x += (rnd.nextBoolean() ? len : -len);
                else y += (rnd.nextBoolean() ? len : -len);
                t.lineTo(x, y);
            }
            traces.add(t);
            if (i % 8 == 0) pulses.add(new PathMeasure(t, false));
        }
        bgShader = new LinearGradient(0, 0, 0, h,
            new int[]{0xFF0D1017, 0xFF07090E, 0xFF04050A}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        vignette = new RadialGradient(w / 2f, h * 0.42f, Math.max(w, h) * 0.78f,
            new int[]{0x00000000, 0x55000000, 0xD8000000}, new float[]{0.52f, 0.8f, 1f}, Shader.TileMode.CLAMP);
        glowWarm = new RadialGradient(0.34f * w, 0.27f * h, u * 0.75f,
            new int[]{0x2ECC9A27, 0x00000000}, new float[]{0f, 1f}, Shader.TileMode.CLAMP);
        glowCool = new RadialGradient(0.72f * w, 0.78f * h, u * 0.6f,
            new int[]{0x1E35F0FF, 0x00000000}, new float[]{0f, 1f}, Shader.TileMode.CLAMP);
    }

    private float gearAngle(int idx, double t, float driverAngle) {
        Gear g = gears.get(idx);
        if (g.parent < 0) return driverAngle;
        float parentAngle = gearAngle(g.parent, t, driverAngle);
        Gear par = gears.get(g.parent);
        return -(float) par.teeth / g.teeth * parentAngle + g.phase;
    }

    // ---------------- drawing ----------------
    @Override protected void onDraw(Canvas c) {
        if (W == 0) return;
        double t = SystemClock.uptimeMillis() / 1000.0;
        float driver = (float) Math.toRadians(t * 6.0); // barrel: one rev / minute

        // plate
        p.setShader(bgShader); p.setStyle(Paint.Style.FILL);
        c.drawRect(0, 0, W, H, p);
        p.setShader(glowWarm); c.drawRect(0, 0, W, H, p);
        p.setShader(glowCool); c.drawRect(0, 0, W, H, p);
        p.setShader(null);
        drawTraces(c, t);
        drawEngraving(c);

        // gears (painter's order: barrel first, escape last = on top)
        for (int i = 0; i < gears.size(); i++) {
            drawGear(c, gears.get(i), (float) Math.toDegrees(gearAngle(i, t, driver)), t);
        }
        drawSeconds(c, t);
        drawBalance(c, t);
        drawScrews(c);
        drawLeds(c, t);
        drawSweep(c, t);
        p.setShader(vignette); p.setStyle(Paint.Style.FILL);
        c.drawRect(0, 0, W, H, p);
        p.setShader(null);

        if (running) postInvalidateDelayed(16);
    }

    private void drawTraces(Canvas c, double t) {
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(2f, u * 0.0035f));
        pStroke.setColor(0x593A2A18);
        for (Path tr : traces) c.drawPath(tr, pStroke);
        pStroke.setColor(0x2E35F0FF);
        for (int i = 0; i < traces.size(); i += 5) c.drawPath(traces.get(i), pStroke);
        // travelling energy pulses
        float[] pos = new float[2], tan = new float[2];
        for (int i = 0; i < pulses.size(); i++) {
            PathMeasure pm = pulses.get(i);
            float d = (float) ((t * u * 0.14 + i * 977) % pm.getLength());
            if (pm.getPosTan(d, pos, tan)) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0x3535F0FF); c.drawCircle(pos[0], pos[1], u * 0.016f, p);
                p.setColor(0xFF9BFAFF); c.drawCircle(pos[0], pos[1], u * 0.0055f, p);
            }
        }
        // pads at trace ends: small copper dots grid feel — cheap: reuse trace starts
        p.setStyle(Paint.Style.FILL); p.setColor(0x66B87333);
        Random rnd = new Random(7);
        for (int i = 0; i < 40; i++) {
            c.drawCircle(rnd.nextFloat() * W, rnd.nextFloat() * H, u * 0.004f, p);
        }
    }

    private void drawEngraving(Canvas c) {
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(android.graphics.Typeface.MONOSPACE);
        p.setTextSize(u * 0.020f);
        p.setColor(0x8AC9A227);
        c.drawText("NEXUS GEARWORKS", u * 0.045f, H - u * 0.055f, p);
        p.setTextSize(u * 0.016f);
        p.setColor(0x5EC9A227);
        c.drawText("CALIBRE 01 · TWENTY-ONE JEWELS", u * 0.045f, H - u * 0.028f, p);
        p.setTextAlign(Paint.Align.RIGHT);
        c.drawText("EST. 2026", W - u * 0.045f, H - u * 0.055f, p);
        p.setTextAlign(Paint.Align.LEFT);
    }

    private void drawGear(Canvas c, Gear g, float angleDeg, double t) {
        int[] mc = METALS[g.metal];
        c.save();
        c.translate(g.cx, g.cy);
        // drop shadow (unrotated)
        c.save();
        c.translate(u * 0.008f, u * 0.012f);
        p.setStyle(Paint.Style.FILL); p.setShader(null); p.setColor(0xA6000000);
        c.drawPath(g.outline, p);
        c.restore();
        c.rotate(angleDeg);
        // body
        p.setShader(g.bodyShader);
        c.drawPath(g.outline, p);
        p.setShader(null);
        // rim ring
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(module * 0.55f);
        pStroke.setColor(mc[2]);
        c.drawCircle(0, 0, g.rRoot - module * 0.5f, pStroke);
        pStroke.setStrokeWidth(module * 0.16f);
        pStroke.setColor(0x55FFFFFF);
        c.drawCircle(0, 0, g.rRoot - module * 0.95f, pStroke);
        // lightening holes / spokes
        int holes = g.teeth >= 30 ? 5 : g.teeth >= 18 ? 4 : 0;
        if (holes > 0) {
            float hr = g.rPitch * 0.20f, ring = g.rPitch * 0.60f;
            p.setStyle(Paint.Style.FILL); p.setColor(0xB3080A0E);
            for (int i = 0; i < holes; i++) {
                double a = i * Math.PI * 2 / holes;
                c.drawCircle((float) Math.cos(a) * ring, (float) Math.sin(a) * ring, hr, p);
            }
            pStroke.setStrokeWidth(module * 0.14f); pStroke.setColor(0x40FFFFFF);
            for (int i = 0; i < holes; i++) {
                double a = i * Math.PI * 2 / holes;
                c.drawCircle((float) Math.cos(a) * ring, (float) Math.sin(a) * ring, hr, pStroke);
            }
        } else if (g.teeth >= 12) {
            // cross spokes for small wheels
            pStroke.setStrokeWidth(module * 0.5f); pStroke.setColor(mc[2]);
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2;
                c.drawLine(0, 0, (float) Math.cos(a) * g.rRoot * 0.92f, (float) Math.sin(a) * g.rRoot * 0.92f, pStroke);
            }
        }
        // rotating sheen arc
        pStroke.setStrokeWidth(module * 0.5f);
        pStroke.setColor(0x2EFFFFFF);
        c.drawArc(-g.rPitch * 0.8f, -g.rPitch * 0.8f, g.rPitch * 0.8f, g.rPitch * 0.8f, 195, 55, false, pStroke);
        // hub + jewel
        p.setStyle(Paint.Style.FILL);
        p.setColor(mc[2]);
        c.drawCircle(0, 0, g.rPitch * 0.20f, p);
        p.setColor(mc[0]);
        c.drawCircle(0, 0, g.rPitch * 0.13f, p);
        p.setColor(0xFFE0344A); // ruby endstone
        c.drawCircle(0, 0, Math.max(u * 0.008f, g.rPitch * 0.055f), p);
        p.setColor(0xCCFFFFFF);
        c.drawCircle(-g.rPitch * 0.02f, -g.rPitch * 0.02f, Math.max(1.6f, g.rPitch * 0.018f), p);
        c.restore();
    }

    private void drawSeconds(Canvas c, double t) {
        // ticking seconds pinion in its own subdial ring, top-left
        float r = module * 6f;
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(module * 0.22f); pStroke.setColor(0x88C9A227);
        c.drawCircle(secCx, secCy, r * 1.45f, pStroke);
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            float r1 = r * 1.30f, r2 = r * (i % 3 == 0 ? 1.08f : 1.18f);
            c.drawLine(secCx + (float) Math.cos(a) * r1, secCy + (float) Math.sin(a) * r1,
                       secCx + (float) Math.cos(a) * r2, secCy + (float) Math.sin(a) * r2, pStroke);
        }
        double whole = Math.floor(t), frac = t - whole;
        double ease = frac < 0.16 ? 1 - Math.pow(1 - frac / 0.16, 3) : 1;
        float ang = (float) ((whole + ease) * 30.0); // one tooth per second
        c.save();
        c.translate(secCx, secCy);
        c.rotate(ang);
        p.setStyle(Paint.Style.FILL); p.setColor(0xFFC9A227);
        Path hand = new Path();
        hand.moveTo(-r * 0.10f, r * 0.30f); hand.lineTo(0, -r * 1.18f); hand.lineTo(r * 0.10f, r * 0.30f); hand.close();
        c.drawPath(hand, p);
        c.restore();
        p.setColor(0xFFD6DEEC);
        c.drawCircle(secCx, secCy, r * 0.16f, p);
    }

    private void drawBalance(Canvas c, double t) {
        double osc = Math.sin(t * Math.PI * 2 / 2.6);
        float ang = (float) (osc * 125.0);
        // hairspring: breathes (scale) and turns a little with the balance
        c.save();
        c.translate(balCx, balCy);
        c.save();
        c.rotate(ang * 0.25f);
        float breathe = 1f + (float) osc * 0.045f;
        c.scale(breathe, breathe);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1.6f, u * 0.0028f));
        pStroke.setColor(0xB86A7FD8); // blued steel
        c.drawPath(springSpiral, pStroke);
        c.restore();
        // balance rim + arms + timing screws
        c.rotate(ang);
        pStroke.setStrokeWidth(u * 0.020f);
        pStroke.setColor(0xFFC9A227);
        c.drawCircle(0, 0, balR, pStroke);
        pStroke.setStrokeWidth(u * 0.010f);
        pStroke.setColor(0xFF8A93A6);
        c.drawCircle(0, 0, balR * 0.94f, pStroke);
        p.setStyle(Paint.Style.FILL); p.setColor(0xFFC9A227);
        c.drawRect(-balR, -u * 0.012f, balR, u * 0.012f, p);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            float x = (float) Math.cos(a) * balR, y = (float) Math.sin(a) * balR;
            p.setColor(0xFFEFD08A);
            c.drawCircle(x, y, u * 0.013f, p);
            p.setColor(0xFF6E5210);
            c.drawCircle(x, y, u * 0.006f, p);
        }
        p.setColor(0xFFE0344A);
        c.drawCircle(0, 0, u * 0.016f, p);
        c.restore();
        // bridge over the balance: a cock arm from the top-right
        pStroke.setStrokeWidth(u * 0.030f);
        pStroke.setColor(0xAA8A93A6);
        c.drawLine(balCx + balR * 0.9f, balCy - balR * 1.25f, balCx, balCy, pStroke);
        p.setStyle(Paint.Style.FILL); p.setColor(0xFF3E4656);
        c.drawCircle(balCx + balR * 0.9f, balCy - balR * 1.25f, u * 0.030f, p);
    }

    private void drawScrews(Canvas c) {
        float[][] pos = {
            {u * 0.055f, u * 0.055f}, {W - u * 0.055f, u * 0.055f},
            {u * 0.055f, H - u * 0.11f}, {W - u * 0.055f, H - u * 0.11f},
            {W - u * 0.055f, H * 0.52f}, {u * 0.055f, H * 0.60f}
        };
        for (int i = 0; i < pos.length; i++) {
            float x = pos[i][0], y = pos[i][1], r = u * 0.020f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF5A6376); c.drawCircle(x, y, r, p);
            p.setColor(0xFFD6DEEC); c.drawCircle(x - r * 0.25f, y - r * 0.25f, r * 0.45f, p);
            c.save();
            c.translate(x, y); c.rotate(screwAng[i]);
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(2f, u * 0.004f)); pStroke.setColor(0xFF22262F);
            c.drawLine(-r * 0.8f, 0, r * 0.8f, 0, pStroke);
            c.restore();
        }
    }

    private void drawLeds(Canvas c, double t) {
        float[][] pos = {{0.86f, 0.36f}, {0.10f, 0.44f}, {0.90f, 0.90f}};
        int[] cols = {0xFF35F0FF, 0xFFFFB340, 0xFF51FF8A};
        for (int i = 0; i < 3; i++) {
            float x = pos[i][0] * W, y = pos[i][1] * H;
            float a = 0.45f + 0.55f * (float) (0.5 + 0.5 * Math.sin(t * (1.3 + i * 0.7) + i * 2.1));
            int col = cols[i];
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (a * 60), Color.red(col), Color.green(col), Color.blue(col)));
            c.drawCircle(x, y, u * 0.020f, p);
            p.setColor(Color.argb((int) (a * 255), Color.red(col), Color.green(col), Color.blue(col)));
            c.drawCircle(x, y, u * 0.006f, p);
        }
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
            new int[]{0x00FFFFFF, 0x14FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        p.setShader(sweep); p.setStyle(Paint.Style.FILL);
        c.drawRect(-u * 0.16f, -H * 0.3f, u * 0.16f, H * 1.3f, p);
        p.setShader(null);
        c.restore();
    }
}
