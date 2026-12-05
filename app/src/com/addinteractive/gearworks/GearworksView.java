package com.addinteractive.gearworks;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.MotionEvent;
import android.app.ActivityManager;
import android.content.IntentFilter;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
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
import android.os.Environment;
import android.os.StatFs;
import android.media.AudioManager;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.hardware.camera2.CameraManager;
import android.bluetooth.BluetoothAdapter;
import android.app.NotificationManager;
import android.location.LocationManager;
import android.view.View;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Random;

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
    // flip clock (v0.3): four split-flap digit panels, real time
    private float clkCx, clkTop, cardW, cardH, cardGap, colonW, pmW;
    private final int[] flipCur = {-1, -1, -1, -1};
    private final int[] flipPrev = new int[4];
    private final long[] flipStart = new long[4];
    // ---- home UI (v0.4): triple-tap opens a cinematic icon ring ----
    private boolean uiOpen = false, hubOpen = false;
    private boolean editMode = false, pickMode = false;
    private float editProg = 0f, hubProg = 0f;
    // hub telemetry (v0.8): real data only, refreshed ~1x/sec
    private int battPct = -1, ramPct = -1;
    private boolean battCharging = false;
    // v0.30: live switch states + bank auto-scroll + panel gear notches
    private boolean battSaver = false, nfcOn = false, dataSaverOn = false, autoBright = false;
    private float swScroll = 0f;
    private long swLastInteractMs = 0, swScrollMs = 0, swStateMs = 0;
    private boolean bankDrag = false;
    private boolean notchOn = false;
    // v0.31: the shield dome + emergency stop
    private boolean domeClosed = false, domeLoaded = false;
    private float domeProg = 0f;
    private int tickTaps = 0;
    private long lastTickTapMs = 0, estopPressMs = 0;
    private long domeAnimStartMs = 0, lockFxMs = 0;
    private float domeFrom = 0f, domeAnimK = 1f;
    private float estopX = 0, estopY = 0;
    // v0.48: the Magic 8-Ball — a blue button by the E-stop turns
    // the hub centre into the ball; ask, shake, five seconds,
    // and the D18 speaks
    private boolean eightOn = false, eightRolling = false;
    private float eightX = 0, eightY = 0;
    private long eightPressMs = 0, eightRevealMs = 0, lastShakeMs = 0;
    // v0.58: SHOWTIME — the black FX button above the blue one
    private boolean fxOn = false;
    private float fxProg = 0f, fxX = 0, fxY = 0;
    private long fxPressMs = 0;
    private double fxSpinT = 0;
    // v0.62: every time the sphere opens, the four gear balls
    // deal a fresh hand — layouts re-randomize from new seeds,
    // and each ball draws a random speed tier for the visit
    private int seedOuter = 7, seedInner = 21, seedBig = 33, seedCore = 47;
    private float mulOuter = 1f, mulInner = 1f, mulBig = 1f, mulCore = 1f;
    private double clkOuter = 0, clkInner = 0, clkBig = 0, clkCore = 0;
    private double driftBig = 0, driftInner = 0, driftCore = 0;
    private long lastFrameMs = 0;
    private boolean wasUiOpen = false;
    private static final float[] SPEED_TIERS = {0.4f, 0.7f, 1.0f, 1.7f};
    // v0.69: HUD depth — tier indices, parallax, focus terminal
    private int tierO = 2, tierI = 2, tierB = 2, tierC = 2;
    private int hudFocus = 0;
    private boolean cruiseOn = true, hudDim = false;
    private static final int[][] SW_RINGS = {{0, 1, 7, 9}, {2, 5, 6, 11}, {3, 4, 8, 10, 12}};
    private static final float[] SW_RING_R = {0.425f, 0.345f, 0.265f};
    private static final int[] SW_RING_ACC = {0x2DD4BF, 0xB18CFF, 0xFFC44D};
    private static final float[] SW_RING_VEL = {2.0f, -2.8f, 3.6f};
    private static final String[] SW_RING_NAME = {"CONNECT", "DEVICE", "SYSTEM"};
    private static final String[] SW_SHORT = {"WIFI", "BT", "TORCH", "AIR", "SIL", "LOC", "ROT", "HOT", "SAVE", "NFC", "DATA", "ABR", "SOUND"};
    private final double[] swRingAng = {0, 22, 10};
    private final float[] swRingVel = {2.0f, -2.8f, 3.6f};
    private int swDragRing = -1;
    private double swDragAng;
    private float swDragMoved;
    private long lastSwMs;
    private long hudFocusMs = 0, netScanMs = 0;
    private float hudParX = 0f, hudParY = 0f;
    private final java.util.ArrayList<float[]> focusCircs = new java.util.ArrayList<>();
    private final java.util.ArrayList<float[]> arcSliders = new java.util.ArrayList<>();
    private float bladeR0, bladeR1, cresR0, cresR1;
    private float hudFx, hudFy, hudFw, hudFh;
    private final java.util.ArrayList<float[]> focusBtns = new java.util.ArrayList<>();
    private final java.util.ArrayList<String> focusActs = new java.util.ArrayList<>();

    private void shiftTiers(int d) {
        tierO = Math.max(0, Math.min(3, tierO + d));
        tierI = Math.max(0, Math.min(3, tierI + d));
        tierB = Math.max(0, Math.min(3, tierB + d));
        tierC = Math.max(0, Math.min(3, tierC + d));
        mulOuter = SPEED_TIERS[tierO]; mulInner = SPEED_TIERS[tierI];
        mulBig = SPEED_TIERS[tierB]; mulCore = SPEED_TIERS[tierC];
    }  // slower, slow, medium, fast

    private void randomizeBalls() {
        java.util.Random rr = new java.util.Random(SystemClock.uptimeMillis() * 31L + 7919L);
        seedOuter = rr.nextInt(); seedInner = rr.nextInt();
        seedBig = rr.nextInt(); seedCore = rr.nextInt();
        ballN = 0; inN = 0; bigShell = null; coreShell = null;
        tierO = rr.nextInt(4); tierI = rr.nextInt(4);
        tierB = rr.nextInt(4); tierC = rr.nextInt(4);
        mulOuter = SPEED_TIERS[tierO];
        mulInner = SPEED_TIERS[tierI];
        mulBig = SPEED_TIERS[tierB];
        mulCore = SPEED_TIERS[tierC];
    }
    private final float[] fxTapX = new float[6], fxTapY = new float[6];
    private final long[] fxTapMs = new long[6];
    private int fxTapIdx = 0;
    private final float[] spX = new float[110], spY = new float[110], spVX = new float[110], spVY = new float[110];
    private final long[] spBorn = new long[110];
    private int spIdx = 0;
    private int eightAnswer = -1;
    private final java.util.Random eightRnd = new java.util.Random();
    private static final String[] EIGHT_ANSWERS = {
        "IT IS CERTAIN", "WITHOUT A DOUBT", "YES, DEFINITELY", "MOST LIKELY",
        "SIGNS POINT TO YES", "ALL SIGNS SAY YES", "THE GEARS SAY YES", "THE MACHINE SAYS YES",
        "ASK AGAIN LATER", "CANNOT PREDICT NOW", "REPLY HAZY, SHAKE AGAIN",
        "BETTER NOT TELL YOU NOW", "CONCENTRATE AND ASK AGAIN",
        "DO NOT COUNT ON IT", "MY REPLY IS NO", "OUTLOOK NOT SO GOOD",
        "VERY DOUBTFUL", "ABSOLUTELY NOT"
    };
    // v0.49: word patterns — long-press the 8-ball button and
    // pick whose voice the ball speaks in. Ten situations that
    // come up amongst friends; the breakup gets two editions.
    private static final String[] PACK_BREAKUP_GOOD = {
        "GIVE IT TIME", "DELETE THE NUMBER", "TALK TO YOUR FRIENDS", "NO TEXTING TONIGHT",
        "YOU WILL HEAL", "CRY IT OUT, THEN REST", "ONE DAY AT A TIME", "BLOCK AND BREATHE",
        "WRITE IT, DON'T SEND IT", "EAT A REAL MEAL", "GO FOR A WALK", "THE PAIN WILL PASS",
        "LEAN ON YOUR PEOPLE", "NO DRUNK TEXTS", "YOU DESERVED BETTER", "START ONE NEW THING",
        "BE KIND TO YOURSELF", "BETTER DAYS ARE COMING"
    };
    private static final String[] PACK_BREAKUP_BAD = {
        "TEXT YOUR EX AT 2AM", "DRIVE BY THEIR HOUSE", "GET A REVENGE HAIRCUT", "BUY A MOTORCYCLE",
        "MATCHING TATTOO, DO IT", "SEND THE 9-PART TEXT", "DATE THEIR BEST FRIEND", "STALK THE NEW PARTNER",
        "WIN THEM BACK, BADLY", "POST THE CRYPTIC STORY", "KEEP THE HOODIE HOSTAGE", "SHOW UP UNINVITED",
        "ASK THE GROUP CHAT", "DOUBLE TEXT. TRIPLE TEXT", "GET BANGS. TONIGHT", "REBOUND AT RECORD SPEED",
        "CHECK THEIR LOCATION", "ONE MORE TALK, SURE"
    };
    private static final String[] PACK_CRUSH = {
        "SEND THE TEXT", "WAIT ONE HOUR", "THEY LIKE YOU BACK", "PLAY IT COOL",
        "DOUBLE TEXT, IT'S FINE", "ASK THEM OUT ALREADY", "THE SIGNS ARE GOOD", "DON'T OVERTHINK IT",
        "BE HONEST, BE BRIEF", "THAT EMOJI? SEND IT", "COOL IT FOR TODAY", "CALL, DON'T TEXT",
        "THEY'RE JUST BUSY", "MAKE THE FIRST MOVE", "READ IT ONCE, REPLY", "SLOW DOWN, SPEEDSTER",
        "DESTINY SAYS TEXT", "ASK IN PERSON"
    };
    private static final String[] PACK_MONEY = {
        "LEND HALF, NOT ALL", "THAT'S A NO", "ONLY WHAT YOU CAN LOSE", "GET IT IN WRITING",
        "YOUR WALLET SAYS NO", "SPLIT IT, ALWAYS", "BUY IT. YOU'LL SMILE", "WAIT 24 HOURS",
        "THE STARS SAY SAVE", "TREAT YOURSELF, SMALL", "ASK: NEED OR WANT?", "NO LOANS BETWEEN FRIENDS",
        "THE GEARS SAY BUDGET", "SKIP IT THIS WEEK", "INVEST IN THE SNACKS", "CHECK YOUR BALANCE FIRST",
        "FUTURE YOU SAYS THANKS", "ONE, NOT THE WHOLE SET"
    };
    private static final String[] PACK_GOING_OUT = {
        "GO. NO REGRETS", "STAY IN, RECHARGE", "ONE HOUR, THEN DECIDE", "THE NIGHT SAYS YES",
        "YOUR COUCH MISSES YOU", "RALLY THE GROUP", "GO, BUT EASY DOES IT", "BEST NIGHT EVER LOADING",
        "DANCE FLOOR CALLING", "PJ'S WIN TONIGHT", "GO FOR THE STORY", "HALF IN: DINNER ONLY",
        "THE MOON SAYS GO", "LET TOMORROW-YOU DECIDE", "BRING THE GOOD SHOES", "STAY HOME, NO FOMO",
        "SAY YES TO THE PLAN", "ONE DRINK, THEN WATER"
    };
    private static final String[] PACK_JOB = {
        "UPDATE THE RESUME", "ASK FOR THE RAISE", "DON'T QUIT BY TEXT", "SLEEP ON IT FIRST",
        "THE BOSS ALREADY KNOWS", "TAKE THE DAY OFF", "NEW JOB ENERGY: YES", "STAY, BUT SET BOUNDARIES",
        "SEND THE EMAIL MONDAY", "YOUR WORK SPEAKS LOUD", "NOT WORTH THE STRESS", "PLAN THE EXIT QUIETLY",
        "ASK A MENTOR FIRST", "THE GEARS SAY GROW", "FRIDAY IS NOT QUIT DAY", "NEGOTIATE, DON'T BEG",
        "TRUST YOUR GUT HERE", "ONE MORE WEEK, THEN SEE"
    };
    private static final String[] PACK_DRAMA = {
        "STAY OUT OF IT", "HEAR BOTH SIDES", "NOT YOUR CIRCUS", "TELL THEM, GENTLY",
        "THE GROUP CHAT KNOWS", "KEEP THE SECRET", "LOYALTY: PICK PEACE", "DON'T TAKE SIDES",
        "CALL THEM, NOT TEXT", "LET IT COOL DOWN", "MEDIATE WITH SNACKS", "SOME TEA STAYS UNSPILT",
        "BE THE BIGGER FRIEND", "ASK WHAT THEY NEED", "TIME WILL SORT IT", "DON'T REPEAT THAT STORY",
        "HUGS BEFORE HOT TAKES", "THE SQUAD SURVIVES THIS"
    };
    private static final String[] PACK_FOOD = {
        "TACOS. ALWAYS TACOS", "GET THE FRIES TOO", "COOK WHAT YOU HAVE", "PIZZA IS THE ANSWER",
        "ONE MORE SLICE, YES", "THE FRIDGE SAYS NO", "RAMEN, FANCY IT UP", "DESSERT FIRST, REBEL",
        "DRIVE-THRU DESTINY", "SHARE, DON'T DOUBLE-DIP", "YOUR WALLET SAYS SOUP", "BREAKFAST FOR DINNER",
        "THE SNACK DRAWER CALLS", "ORDER THE SPECIAL", "EAT BEFORE YOU DECIDE", "LEFTOVERS, LEVEL THEM UP",
        "ICE CREAM: MEDICINAL", "ASK THE GROUP, VOTE FAST"
    };
    private static final String[] PACK_GAME = {
        "ONE MORE. FAMOUS LAST", "LOG OFF, CHAMPION", "THE LOBBY NEEDS YOU", "SLEEP IS THE REAL WIN",
        "RUN IT BACK", "YOUR TEAM SAYS STAY", "QUIT WHILE YOU'RE UP", "JUST THE DAILY, THEN",
        "THE BOSS FIGHT WAITS", "ONE MORE TURNS TO FIVE", "GG - GO TO BED", "THE GRIND IS REAL",
        "VICTORY NEEDS REST TOO", "QUEUE UP, BRAVE ONE", "TOMORROW'S RANKED: SAME", "HYDRATE, THEN DECIDE",
        "THE SQUAD SAYS ONE MORE", "CLOSE IT MID-WIN, ICONIC"
    };
    private static final String[] PACK_TATTOO = {
        "SLEEP ON IT A WEEK", "THE DESIGN? PERFECT", "SMALLER THAN YOU THINK", "ASK YOUR BARBER FIRST",
        "DO IT. OWN IT", "NOT THE FACE. EVER", "THE GEARS SAY INK IT", "WAIT FOR PAYDAY",
        "MATCHING? THINK TWICE", "YOUR MOM WILL KNOW", "TEMPORARY FIRST, TEST IT", "BOLD IS YOUR BRAND",
        "THE PLACEMENT IS WRONG", "BOOK THE GOOD ARTIST", "HAIR: YES. NECK TATTOO: NO", "YOU'LL ROCK IT",
        "BRING AN HONEST FRIEND", "FUTURE PHOTOS SAY WAIT"
    };
    private static final String[] PACK_SORRY = {
        "SAY IT TODAY", "SHORT AND SINCERE", "NO 'BUT' AFTER SORRY", "BRING THEIR FAVOURITE SNACK",
        "OWN IT, ALL OF IT", "A CALL BEATS A TEXT", "THEY ALREADY MISS YOU", "DON'T WAIT FOR THEM",
        "SORRY PLUS CHANGE = REAL", "HUG IT OUT AFTER", "WRITE IT BY HAND", "THE FIRST MOVE IS YOURS",
        "LISTEN MORE THAN TALK", "IT'S NOT TOO LATE", "SKIP THE EXCUSES", "COFFEE. YOUR TREAT",
        "THE SQUAD NEEDS YOU TWO", "BRAVE IS THE WAY"
    };
    private static final String[] EIGHT_PACK_NAMES = {
        "CLASSIC 8-BALL", "BREAKUP - GOOD ADVICE", "BREAKUP - BAD ADVICE", "CRUSH & TEXTING",
        "MONEY & LENDING", "GOING OUT TONIGHT", "THE JOB", "FRIEND DRAMA",
        "FOOD RUN", "ONE MORE GAME", "TATTOO OR HAIRCUT", "SAYING SORRY"
    };
    private static final String[][] EIGHT_PACKS = {
        null, PACK_BREAKUP_GOOD, PACK_BREAKUP_BAD, PACK_CRUSH, PACK_MONEY, PACK_GOING_OUT,
        PACK_JOB, PACK_DRAMA, PACK_FOOD, PACK_GAME, PACK_TATTOO, PACK_SORRY
    };
    private boolean eightMenu = false, eightLongFired = false, eightPackLoaded = false;
    private boolean eightMenuFromHold = false;
    private long eightDownMs = 0;
    private float eightDownX = 0, eightDownY = 0;
    private int eightPack = 0;

    private void ensureEightPack() {
        if (eightPackLoaded) return;
        eightPackLoaded = true;
        eightPack = prefs().getInt("eight_pack", 0);
        if (eightPack < 0 || eightPack >= EIGHT_PACK_NAMES.length) eightPack = 0;
    }

    private String[] eightPackAnswers() {
        ensureEightPack();
        String[] pk = EIGHT_PACKS[eightPack];
        return pk != null ? pk : EIGHT_ANSWERS;
    }

    private float eightMenuW() { return Math.min(W * 0.82f, u * 0.88f); }
    private float eightMenuRowH() { return u * 0.082f; }
    private float eightMenuH() { return u * 0.088f + EIGHT_PACK_NAMES.length * eightMenuRowH() + u * 0.036f; }
    private float eightMenuLeft() { return (W - eightMenuW()) / 2f; }
    private float eightMenuTop() { return H * 0.5f - eightMenuH() / 2f; }

    private void drawEightMenu(Canvas c) {
        if (!eightMenu) return;
        ensureEightPack();
        float mw = eightMenuW(), mh = eightMenuH(), ml = eightMenuLeft(), mt = eightMenuTop();
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x59030A18);
        c.drawRect(0, 0, W, H, p);
        RectF panel = new RectF(ml, mt, ml + mw, mt + mh);
        p.setColor(0xF50A1626);
        c.drawRoundRect(panel, u * 0.028f, u * 0.028f, p);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1.5f, u * 0.003f));
        pStroke.setColor(0xFF2A6FBF);
        c.drawRoundRect(panel, u * 0.028f, u * 0.028f, pStroke);
        p.setTypeface(android.graphics.Typeface.MONOSPACE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(u * 0.026f);
        p.setColor(0xFF9FD8FF);
        c.drawText("8-BALL WORD PATTERNS", W / 2f, mt + u * 0.058f, p);
        float rh = eightMenuRowH();
        for (int i = 0; i < EIGHT_PACK_NAMES.length; i++) {
            float rt = mt + u * 0.088f + i * rh;
            if (i == eightPack) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFF17457E);
                c.drawRoundRect(new RectF(ml + u * 0.014f, rt + u * 0.006f, ml + mw - u * 0.014f, rt + rh - u * 0.006f), u * 0.016f, u * 0.016f, p);
            }
            p.setTypeface(android.graphics.Typeface.DEFAULT);
            p.setTextAlign(Paint.Align.LEFT);
            p.setTextSize(u * 0.027f);
            p.setColor(i == eightPack ? 0xFFFFFFFF : 0xFFB9D9F2);
            c.drawText(EIGHT_PACK_NAMES[i], ml + u * 0.045f, rt + rh * 0.64f, p);
            p.setTypeface(android.graphics.Typeface.MONOSPACE);
            p.setTextAlign(Paint.Align.RIGHT);
            p.setTextSize(u * 0.020f);
            p.setColor(0xFF7FA8D9);
            c.drawText("D18", ml + mw - u * 0.045f, rt + rh * 0.62f, p);
        }
        p.setTypeface(android.graphics.Typeface.DEFAULT);
        p.setTextAlign(Paint.Align.LEFT);
    }
    // v0.40: dome sound — every effect synthesized in code as PCM,
    // no audio files. Mechanical travel, clamp locks, steam release.
    private short[] sfxTick, sfxThunk, sfxTravelClose, sfxTravelOpen, sfxLock, sfxUnlock, sfxSteam;
    private boolean sfxBuilt = false;
    private final java.util.Random sfxRnd = new java.util.Random(1234567);

    private float[] fbuf(float sec) { return new float[(int) (22050 * sec)]; }

    private short[] finishPcm(float[] f) {
        float peak = 0.001f;
        for (float v : f) peak = Math.max(peak, Math.abs(v));
        float g = 0.92f / Math.max(1f, peak);
        short[] out = new short[f.length];
        for (int i = 0; i < f.length; i++) out[i] = (short) (f[i] * g * 32767f);
        return out;
    }

    private void tone(float[] b, float atSec, float durSec, float f0, float f1, float amp, float decayK) {
        int s = (int) (atSec * 22050), n = (int) (durSec * 22050);
        double ph = 0;
        for (int i = 0; i < n && s + i < b.length; i++) {
            float fr = f0 + (f1 - f0) * i / Math.max(1, n);
            ph += 2 * Math.PI * fr / 22050;
            b[s + i] += (float) Math.sin(ph) * amp * (float) Math.exp(-decayK * i / Math.max(1, n));
        }
    }

    private void noise(float[] b, float atSec, float durSec, float amp, float lp0, float lp1, float decayK) {
        int s = (int) (atSec * 22050), n = (int) (durSec * 22050);
        float state = 0;
        for (int i = 0; i < n && s + i < b.length; i++) {
            float lp = lp0 + (lp1 - lp0) * i / Math.max(1, n);
            float w = sfxRnd.nextFloat() * 2f - 1f;
            state += lp * (w - state);
            b[s + i] += state * amp * 2.2f * (float) Math.exp(-decayK * i / Math.max(1, n));
        }
    }

    private void clickSfx(float[] b, float atSec, float freq, float amp) {
        noise(b, atSec, 0.018f, amp * 0.8f, 0.9f, 0.9f, 2.5f);
        tone(b, atSec, 0.07f, freq, freq * 0.82f, amp * 0.55f, 3.2f);
    }

    private void thump(float[] b, float atSec, float freq, float amp) {
        tone(b, atSec, 0.22f, freq, freq * 0.55f, amp, 2.6f);
        noise(b, atSec, 0.03f, amp * 0.35f, 0.35f, 0.35f, 2.0f);
    }

    /** v0.41: a dull metal clack — filtered noise over two
     *  inharmonic body tones. Real machinery is low and irregular;
     *  v0.40's bright sine pings read as toy-like (Jeff). */
    private void clack(float[] b, float atSec, float bodyFreq, float amp) {
        noise(b, atSec, 0.03f, amp * 0.7f, 0.5f, 0.5f, 2.2f);
        tone(b, atSec, 0.09f, bodyFreq, bodyFreq * 0.9f, amp * 0.4f, 3.4f);
        tone(b, atSec, 0.05f, bodyFreq * 2.13f, bodyFreq * 1.9f, amp * 0.18f, 4.0f);
    }

    private void ensureSfx() {
        if (sfxBuilt) return;
        sfxBuilt = true;
        // the ticker tick: a dull mechanical tap, no ping
        float[] f = fbuf(0.05f);
        noise(f, 0f, 0.016f, 0.30f, 0.4f, 0.4f, 2.4f);
        tone(f, 0f, 0.045f, 640f, 560f, 0.15f, 3.5f);
        sfxTick = finishPcm(f);
        // the E-stop thunk: deep and rubbery, no spring blip
        f = fbuf(0.35f);
        thump(f, 0f, 78f, 0.9f);
        noise(f, 0f, 0.06f, 0.22f, 0.3f, 0.3f, 2.0f);
        clack(f, 0.03f, 300f, 0.18f);
        sfxThunk = finishPcm(f);
        // closing travel (4s): low motor hum, gear-mesh wash,
        // irregular ratchet clacks, six plates seating near the end
        f = fbuf(3.98f);
        tone(f, 0f, 3.98f, 46f, 46f, 0.13f, 0.03f);
        tone(f, 0f, 3.98f, 92f, 92f, 0.05f, 0.03f);
        noise(f, 0.05f, 3.85f, 0.055f, 0.10f, 0.10f, 0.02f);
        for (int i = 0; i < 13; i++) {
            float ct = 0.25f + i * 0.215f + (sfxRnd.nextFloat() - 0.5f) * 0.09f;
            clack(f, ct, 470f + sfxRnd.nextFloat() * 130f, 0.10f + sfxRnd.nextFloat() * 0.06f);
        }
        float[] seats = {2.92f, 3.09f, 3.26f, 3.44f, 3.61f, 3.78f};
        for (float st : seats) { thump(f, st, 95f, 0.30f); clack(f, st + 0.05f, 380f, 0.10f); }
        for (int i = 0; i < 900 && i < f.length; i++) { f[f.length - 1 - i] *= i / 900f; f[i] *= Math.min(1f, i / 500f); }
        sfxTravelClose = finishPcm(f);
        // opening travel (4s): unseat clacks first, ratchet runs back,
        // plates park with soft thuds at the end
        f = fbuf(3.98f);
        tone(f, 0f, 3.98f, 54f, 54f, 0.12f, 0.03f);
        tone(f, 0f, 3.98f, 108f, 108f, 0.045f, 0.03f);
        noise(f, 0.05f, 3.85f, 0.05f, 0.11f, 0.11f, 0.02f);
        clack(f, 0.05f, 430f, 0.20f);
        clack(f, 0.22f, 460f, 0.18f);
        clack(f, 0.39f, 410f, 0.16f);
        for (int i = 0; i < 13; i++) {
            float ct = 0.55f + i * 0.215f + (sfxRnd.nextFloat() - 0.5f) * 0.09f;
            clack(f, ct, 480f + sfxRnd.nextFloat() * 130f, 0.09f + sfxRnd.nextFloat() * 0.06f);
        }
        thump(f, 3.30f, 100f, 0.16f);
        thump(f, 3.55f, 100f, 0.16f);
        thump(f, 3.80f, 100f, 0.18f);
        for (int i = 0; i < 900 && i < f.length; i++) { f[f.length - 1 - i] *= i / 900f; f[i] *= Math.min(1f, i / 500f); }
        sfxTravelOpen = finishPcm(f);
        // the lock: three dull clamp clacks, then the heavy bolt —
        // deep thump with a low metallic ring, nothing bright
        f = fbuf(0.7f);
        clack(f, 0f, 420f, 0.5f);
        clack(f, 0.13f, 390f, 0.5f);
        clack(f, 0.26f, 350f, 0.55f);
        thump(f, 0.16f, 58f, 1.0f);
        tone(f, 0.16f, 0.35f, 205f, 195f, 0.11f, 3.4f);
        tone(f, 0.16f, 0.28f, 331f, 315f, 0.06f, 3.6f);
        tone(f, 0.16f, 0.2f, 517f, 495f, 0.04f, 3.8f);
        sfxLock = finishPcm(f);
        // the release: two clacks pop, a spring settles
        f = fbuf(0.55f);
        clack(f, 0f, 500f, 0.5f);
        clack(f, 0.14f, 560f, 0.5f);
        thump(f, 0.24f, 140f, 0.32f);
        tone(f, 0.24f, 0.2f, 180f, 90f, 0.09f, 3.0f);
        sfxUnlock = finishPcm(f);
        // steam: Jeff's timing — on opening it holds back for the
        // first two seconds while the locks let go and the plates
        // break away, then vents for the last two seconds of the
        // travel. Shaped noise only, no whistle.
        f = fbuf(4.0f);
        noise(f, 2.0f, 1.95f, 0.62f, 0.32f, 0.05f, 1.15f);
        int s0 = (int) (2.0f * 22050);
        for (int i = 0; i < 4400 && s0 + i < f.length; i++) f[s0 + i] *= i / 4400f;
        sfxSteam = finishPcm(f);
    }

    private boolean soundOn = true, soundLoaded = false;

    private void playSfx(short[] pcm, float vol, float rate) {
        if (!soundLoaded) { soundLoaded = true; soundOn = prefs().getBoolean("sound_on", true); }
        if (pcm == null || !soundOn) return;
        try {
            final AudioTrack tr = new AudioTrack(AudioManager.STREAM_MUSIC, (int) (22050 * rate),
                AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                pcm.length * 2, AudioTrack.MODE_STATIC);
            tr.write(pcm, 0, pcm.length);
            tr.setVolume(vol);
            tr.setNotificationMarkerPosition(pcm.length);
            tr.setPlaybackPositionUpdateListener(new AudioTrack.OnPlaybackPositionUpdateListener() {
                @Override public void onMarkerReached(AudioTrack t) { try { t.release(); } catch (Exception ignored) {} }
                @Override public void onPeriodicNotification(AudioTrack t) {}
            });
            tr.play();
        } catch (Exception ignored) {}
    }

    private float ntLx, ntLy, ntLr, ntRx, ntRy, ntRr;
    private String upStr = "", wifiStr = "";
    // v0.21 Control Hub state: storage, switch states, sliders, layout hits
    private int storagePct = -1, wifiDbm = 999;
    // v0.27 terminal data: everything the pop-up windows display
    private int battVoltMv = -1;
    private float battTempC = -1f;
    private String battHealth = "", battTech = "", wifiSsid = "", wifiIp = "";
    private int wifiFreq = 0, wifiChan = 0, wifiLink = -1;
    private long battChargeMah = -1, battCurrentMa = 0;
    private long memTotB = 0, memFreeB = 0, diskTotB = 0, diskFreeB = 0;
    private float pssMb = -1f;
    private final int[] sigHist = new int[48];
    private int sigHistN = 0;
    private boolean wifiOn = false, btOn = false, torchOn = false, airOn = false,
        dndOn = false, locOn = false, rotLock = false;
    private float brightVal = -1f, volVal = -1f;
    private final ArrayList<String> swOrder = new ArrayList<>();
    private boolean swEdit = false, swLoaded = false;
    private final ArrayList<float[]> swHits = new ArrayList<>();
    private final ArrayList<String> swHitIds = new ArrayList<>();
    private final ArrayList<float[]> swAddHits = new ArrayList<>();
    private final ArrayList<String> swAddIds = new ArrayList<>();
    private float[] brightHit = null, volHit = null;
    // v0.26: the WIDGET panel — a real Android widget hosted by the Activity
    private float widX = 0, widY = 0, widW = 0, widH = 0;
    private boolean widgetPresent = false, widShown = false;
    public void setWidgetPresent(boolean present) { widgetPresent = present; }
    private float swBankX = 0, swBankY = 0, swBankW = 0, swBankH = 0;
    private int dragSlider = -1;
    private final ArrayList<float[]> drHitsL = new ArrayList<>();
    private final ArrayList<Integer> drIdxL = new ArrayList<>();
    private final ArrayList<float[]> drHitsR = new ArrayList<>();
    private final ArrayList<Integer> drIdxR = new ArrayList<>();
    private long teleMs = 0;
    private long downTimeMs = 0;
    private boolean longPressFired = false;
    private float uiProg = 0f;
    private static class Slot {
        String key; Bitmap bmp; Intent launch; boolean isApps; float x, y;
        boolean front; float hitR;
        boolean locked; boolean isAdd;
        long bornMs;
    }
    private static class Ghost {
        float x, y, r; long start;
    }
    private final java.util.List<Ghost> ghosts = new ArrayList<>();
    private final Slot addSlot = new Slot();
    private final List<Slot> slots = new ArrayList<>();
    private boolean slotsBuilt = false;
    private static class AppEntry {
        String label; Bitmap bmp; Intent launch; String pkg;
    }
    private final List<AppEntry> appEntries = new ArrayList<>();
    private boolean appsLoaded = false;
    private float gridScroll = 0f, gridTop, gridCellW, gridCellH;
    private float gridLeft = 0f, gridViewH = 0f;
    // Control Hub (v0.12): the all-apps pod opens a full control hub —
    // a Main window (~70% of the screen) with a terminal window under
    // it, plus slide-out drawers on edge tabs, left and right. The
    // shell is built now; the spaces get populated over time.
    private boolean drawerL = false, drawerR = false;
    private float drawerProgL = 0f, drawerProgR = 0f;
    private long hubOpenMs = 0;
    private float hubMainX, hubMainY, hubMainW, hubMainH, hubTermY, hubTermH;
    private static class DrawerApp { String label; Intent launch; Bitmap bmp; }
    private final java.util.List<DrawerApp> drawerApps = new ArrayList<>();
    private static final String[][] SYS_LINKS = {
        {"Set as Home App", "gearworks.HOME"},
        {"Settings Home", Settings.ACTION_SETTINGS},
        {"Wi-Fi", Settings.ACTION_WIFI_SETTINGS},
        {"Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS},
        {"Display", Settings.ACTION_DISPLAY_SETTINGS},
        {"Sound", Settings.ACTION_SOUND_SETTINGS},
        {"Apps", Settings.ACTION_APPLICATION_SETTINGS},
        {"Storage", Settings.ACTION_INTERNAL_STORAGE_SETTINGS},
        {"Security", Settings.ACTION_SECURITY_SETTINGS},
        {"Location", Settings.ACTION_LOCATION_SOURCE_SETTINGS},
        {"About Phone", Settings.ACTION_DEVICE_INFO_SETTINGS},
        {"Time Tile Colour", "gearworks.TILETIME"},
        {"Date Tile Colour", "gearworks.TILEDATE"},
        {"Clock Display", "gearworks.CLOCK"},
        {"Date Display", "gearworks.DATE"},
    };
    // v0.45: user tile colour themes — face stops x6, stack A/B,
    // edge, lit line, text lip, text face. Cycled from the SYS
    // drawer's GEARWORKS section, saved per tile set.
    private static final int[][] TILE_THEMES = {
        {0xFFFFE9C4, 0xFFF7B98A, 0xFFDD9259, 0xFF8A4B26, 0xFFCE7F47, 0xFFF2C49B, 0xFF5A3418, 0xFF6E3F1E, 0xFF2A1408, 0xCCF7B98A, 0xBFFFE3C2, 0xFF2A1408}, // copper
        {0xFFFFFFFF, 0xFFE8EDF2, 0xFFC3CCD6, 0xFF7E8A99, 0xFFB9C4D1, 0xFFF4F7FA, 0xFF4A5563, 0xFF5A6675, 0xFF141A21, 0xCCE8EDF2, 0xBFFFFFFF, 0xFF141A21}, // chrome
        {0xFFFFF3C4, 0xFFF5D67A, 0xFFE0B84F, 0xFF9A741F, 0xFFD9A83F, 0xFFF7E29A, 0xFF5E4A12, 0xFF6E5716, 0xFF2A2006, 0xCCF5D67A, 0xBFFFF3C4, 0xFF2A2006}, // brass
        {0xFF9FB6CC, 0xFF5F7A94, 0xFF38506B, 0xFF16283D, 0xFF2C435F, 0xFF54708C, 0xFF101B29, 0xFF182635, 0xFF05090F, 0xCC9FB6CC, 0xBF0B1626, 0xFFD9ECFF}, // midnight
        {0xFFD9FFE9, 0xFF8AE8B4, 0xFF4FC47E, 0xFF1E7A46, 0xFF3FAE6C, 0xFF9BEBBE, 0xFF0F4023, 0xFF14522D, 0xFF04170B, 0xCC8AE8B4, 0xBFD9FFE9, 0xFF04170B}, // emerald
    };
    private int tileTime = 0, tileDate = 0;
    private boolean tileLoaded = false;
    private boolean clockOn = true, dateOn = true, visLoaded = false;

    private void ensureVisPrefs() {
        if (visLoaded) return;
        visLoaded = true;
        clockOn = prefs().getBoolean("clock_on", true);
        dateOn = prefs().getBoolean("date_on", true);
    }

    private void ensureTilePrefs() {
        if (tileLoaded) return;
        tileLoaded = true;
        tileTime = prefs().getInt("tile_time", 0);
        tileDate = prefs().getInt("tile_date", 0);
    }
    private int tapCount = 0;
    private long lastTapMs = 0;
    private float downX, downY, lastTouchY;
    private boolean dragging = false;
    private float ringCx, ringCy, ringR;
    // ring engine (v0.9): every governed ring eases toward a target
    // speed; targets re-pick at random intervals and can go negative
    // — rings slow, surge, and reverse on their own.
    private static class Gov {
        double ang, spd, tgt;
        long next;
        float max;
        Gov(float max) { this.max = max; }
    }
    private final java.util.Random fxRand = new java.util.Random(7);
    private long lastFxMs = 0;
    private void tickGov(Gov g, long now, float dt) {
        if (now > g.next) {
            g.tgt = (fxRand.nextDouble() * 2 - 1) * g.max;
            if (Math.abs(g.tgt) < 1.2) g.tgt = 1.2 * Math.signum(g.tgt == 0 ? 1 : g.tgt);
            g.next = now + 2500 + fxRand.nextInt(4500);
        }
        g.spd += (g.tgt - g.spd) * Math.min(1f, dt * 0.9f);
        g.ang = (g.ang + g.spd * dt) % 360;
    }
    private final Gov govSeg1 = new Gov(16), govSeg2 = new Gov(16), govCrown = new Gov(10),
        govGear = new Gov(12), govChase = new Gov(40);
    private static class FxRing {
        int type; float rF, z, thick; int color; Gov gov; float seed;
        FxRing(int type, float rF, float z, int color, float max, float seed) {
            this.type = type; this.rF = rF; this.z = z; this.color = color;
            this.gov = new Gov(max); this.seed = seed;
        }
    }
    private final java.util.List<FxRing> fxRings = new ArrayList<>();
    private boolean fxBuilt = false;
    private void buildFxRings() {
        if (fxBuilt) return;
        fxBuilt = true;
        // v0.11: the outer stack is now a real gear train (see
        // drawGearTrain). Retired to make room: hairlines x2, pulse
        // wave, dashed pair, comet, morph polygon. The flowing dash
        // band lives on as ring B's skin. Survivors shifted clear.
        fxRings.add(new FxRing(1, 1.185f, 1.50f, 0xFFC99A4A, 10, 0.5f));  // beaded circles
        fxRings.add(new FxRing(3, 0.935f, 1.95f, 0xFF2DD4BF, 12, 0.8f));  // diamond squares
        fxRings.add(new FxRing(4, 0.900f, 2.00f, 0xFF22D3EE, 9, 0.9f));   // helix braid
        fxRings.add(new FxRing(5, 0.860f, 2.10f, 0xFFFF8C42, 15, 1.0f));  // morse dot-dash
        fxRings.add(new FxRing(8, 0.710f, 2.30f, 0xFF67E8F9, 11, 1.3f));  // satellite clusters
    }
    // 3D icon sphere: TRUE TRACKBALL (v0.10) — an accumulated 3x3
    // rotation matrix; a drag rotates the ball around the axis
    // perpendicular to the drag, so any icon can be pulled straight
    // to the front (the Ghost Lens rig). No clamps, no snap-back.
    private float[] rotM = null;
    private float spinAxX = 0, spinAxY = 1;
    private double spinVel = 0;
    private long lastSpinMs = 0;
    private boolean touchDown = false;
    private float lastTouchX;

    private static float[] axisAngle(float ax, float ay, float az, double ang) {
        double c = Math.cos(ang), s = Math.sin(ang), ic = 1 - c;
        return new float[]{
            (float) (c + ax * ax * ic), (float) (ax * ay * ic - az * s), (float) (ax * az * ic + ay * s),
            (float) (ay * ax * ic + az * s), (float) (c + ay * ay * ic), (float) (ay * az * ic - ax * s),
            (float) (az * ax * ic - ay * s), (float) (az * ay * ic + ax * s), (float) (c + az * az * ic)};
    }

    private static float[] matMul(float[] A, float[] B) {
        float[] R = new float[9];
        for (int r = 0; r < 3; r++)
            for (int c = 0; c < 3; c++)
                R[r * 3 + c] = A[r * 3] * B[c] + A[r * 3 + 1] * B[3 + c] + A[r * 3 + 2] * B[6 + c];
        return R;
    }

    private void applyRot(float ax, float ay, double ang) {
        if (rotM == null) rotM = matMul(axisAngle(0, 1, 0, 0.6), axisAngle(1, 0, 0, 0.35));
        rotM = matMul(axisAngle(ax, ay, 0, ang), rotM);
    }

    // hub gear cluster (v0.6): indices into gears[], scene pass skips them
    private int hubGearStart = -1;
    private float hubSat1Ox, hubSat1Oy, hubSat2Ox, hubSat2Oy;
    private float hubSat3Ox, hubSat3Oy, hubSat4Ox, hubSat4Oy;
    private final float[][] motes = new float[42][4];

    // day/night phase disc (v0.3): 24h disc, sun + moon, real time
    private float dnCx, dnCy, dnR;
    private final float[][] stars = new float[26][3];

    public GearworksView(Context ctx) {
        super(ctx);
        plate = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.plate);
        holeBmp = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.hole);
        sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        running = true;
        if (sm != null) {
            // Jeff (v0.13): tilt parallax REMOVED — no sensor registration;
            // rawTx/rawTy stay 0, so shiftX/shiftY are always 0 and neither
            // the movement nor the hub drifts when the phone moves.
        }
        postInvalidateDelayed(16);
    }

    @Override protected void onDetachedFromWindow() {
        running = false;
        if (sm != null) sm.unregisterListener(this);
        super.onDetachedFromWindow();
    }

    @Override public void onSensorChanged(SensorEvent e) {
        // v0.48: shake detection for the Magic 8-Ball — the
        // listener is registered only while the ball is live.
        // A good shake spikes the total acceleration well past
        // gravity; five seconds later the answer surfaces.
        if (!eightOn || e.sensor.getType() != Sensor.TYPE_ACCELEROMETER) return;
        float sx = e.values[0], sy = e.values[1], sz = e.values[2];
        double mag = Math.sqrt(sx * sx + sy * sy + sz * sz);
        long now = SystemClock.uptimeMillis();
        if (mag > 27.0 && now - lastShakeMs > 900) {
            lastShakeMs = now;
            eightAnswer = eightRnd.nextInt(eightPackAnswers().length);
            eightRolling = true;
            eightRevealMs = now + 5000;
        }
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
        // hub cluster (v0.6): lives in the Ring's core, drawn only there
        hubGearStart = gears.size();
        addGear(0, 0, 18, -1, 0, 0, 0, 2.45f);                    // 6 hub center, brass
        addGear(0, 0, 11, hubGearStart, 205, 2, 0, 2.50f);        // 7 hub satellite, steel
        addGear(0, 0, 13, hubGearStart, 28, 1, 0, 2.50f);         // 8 hub satellite, copper
        addGear(0, 0, 9, hubGearStart, 130, 1, 0, 2.50f);         // 9 hub satellite, copper (v0.16)
        addGear(0, 0, 14, hubGearStart, 318, 2, 0, 2.50f);        // 10 hub satellite, steel (v0.16)
        hubSat1Ox = gears.get(hubGearStart + 1).cx; hubSat1Oy = gears.get(hubGearStart + 1).cy;
        hubSat2Ox = gears.get(hubGearStart + 2).cx; hubSat2Oy = gears.get(hubGearStart + 2).cy;
        hubSat3Ox = gears.get(hubGearStart + 3).cx; hubSat3Oy = gears.get(hubGearStart + 3).cy;
        hubSat4Ox = gears.get(hubGearStart + 4).cx; hubSat4Oy = gears.get(hubGearStart + 4).cy;
        balCx = 0.66f * w; balCy = 0.83f * h; balR = 0.15f * u;
        secCx = 0.16f * w; secCy = 0.885f * h;
        // flip clock geometry: a wide plate above the gears, not at the very top
        cardW = 0.185f * w; cardH = cardW * 1.30f; cardGap = 0.016f * w;
        colonW = 0.045f * w; pmW = 0.075f * w;
        clkCx = 0.50f * w; clkTop = 0.062f * h + getResources().getDisplayMetrics().density * 50f; // Jeff v0.3.1: 50dp closer to the gears
        // day/night disc mounted on the battery, left-center
        dnCx = 0.405f * w; dnCy = 0.855f * h; dnR = 0.080f * u; // v0.15: between subdial + balance
        Random sr = new Random(23);
        for (int i = 0; i < stars.length; i++) {
            double a = sr.nextFloat() * Math.PI; // night half = lower half in local disc coords
            double rr = (0.15 + sr.nextFloat() * 0.68);
            stars[i][0] = (float) Math.cos(a) * (float) rr;
            stars[i][1] = (float) Math.sin(a) * (float) rr;
            stars[i][2] = 0.4f + sr.nextFloat() * 0.6f;
        }
        springSpiral = new Path();
        for (int i = 0; i <= 220; i++) {
            double t = i / 220.0, ang = t * Math.PI * 7.5, r = balR * 0.62 * t;
            float x = (float) Math.cos(ang) * (float) r, y = (float) Math.sin(ang) * (float) r;
            if (i == 0) springSpiral.moveTo(x, y); else springSpiral.lineTo(x, y);
        }
        Random mr = new Random(31);
        for (int i = 0; i < motes.length; i++) {
            motes[i][0] = mr.nextFloat() * 2f - 1f;      // x spread around hub
            motes[i][1] = 0.010f + mr.nextFloat() * 0.022f; // rise speed
            motes[i][2] = 0.4f + mr.nextFloat() * 0.9f;  // size/alpha factor
            motes[i][3] = mr.nextFloat();                // phase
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
        for (int i = 0; i < gears.size(); i++) {
            if (i >= hubGearStart) continue;
            Gear g = gears.get(i);
            drawContactShadow(c, g.cx, g.cy, g.rTip, g.shadowShader);
        }
        drawContactShadow(c, balCx, balCy, balR * 1.15f, null);
        drawContactShadow(c, secCx, secCy, module * 9.5f, null);

        for (int i = 0; i < gears.size(); i++) {
            if (i >= hubGearStart) continue;
            drawGear(c, gears.get(i), (float) Math.toDegrees(gearAngle(i, driver)));
        }
        drawBarrelBridge(c);
        ensureVisPrefs();
        if (clockOn) drawFlipClock(c);
        if (dateOn) drawDateTiles(c);
        drawSeconds(c, t);
        drawBalance(c, t);
        drawBatteryTube(c);
        // v0.31: dome state (persisted) + its easing runs in the scene
        if (!domeLoaded) {
            domeLoaded = true;
            domeClosed = prefs().getBoolean("dome_closed", false);
            domeProg = domeClosed ? 1f : 0f;
            domeFrom = domeProg;
        }
        // Jeff v0.32: like a silo door — slow breakaway, fast travel,
        // hard seat at the end. v0.41: Jeff asked for it slower still
        // — four seconds each way
        float dTarget = domeClosed ? 1f : 0f;
        if (domeProg != dTarget) {
            float k = clamp((SystemClock.uptimeMillis() - domeAnimStartMs) / 4000f, 0f, 1f);
            domeAnimK = k;
            float ek = k < 0.5f ? 4f * k * k * k : 1f - (float) Math.pow(-2f * k + 2f, 3) / 2f;
            domeProg = domeFrom + (dTarget - domeFrom) * ek;
            if (k >= 1f) {
                domeProg = dTarget;
                if (dTarget == 1f) {
                    lockFxMs = SystemClock.uptimeMillis();
                    ensureSfx();
                    playSfx(sfxLock, 0.9f, 1f);
                }
            }
        }
        // v0.58: SHOWTIME eases in and out; while it runs the
        // gear balls spin on boosted time
        {
            float fxTarget = fxOn ? 1f : 0f;
            if (Math.abs(fxTarget - fxProg) > 0.001f) {
                fxProg += (fxTarget - fxProg) * 0.07f;
                if (Math.abs(fxTarget - fxProg) <= 0.02f) fxProg = fxTarget;
            }
            fxSpinT = t * (1.0 + 0.9 * fxProg);
        }
        drawEstop(c);
        drawEightButton(c);
        drawFxButton(c);
        p.setShader(vignette); p.setStyle(Paint.Style.FILL);
        c.drawRect(0, 0, W, H, p);
        p.setShader(null);
        drawUi(c, t);
        drawEightMenu(c);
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
        // Jeff (v0.17): mostly TRANSPARENT — no face at all, just the
        // ring, the tick stamps and the hand over the bare plate.
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(module * 0.30f);
        pStroke.setColor(0xFF3A2E0C);
        c.drawCircle(x, y + module * 0.22f, r * 1.45f, pStroke);
        pStroke.setColor(0xFFE3B341);
        c.drawCircle(x, y, r * 1.45f, pStroke);
        pStroke.setStrokeWidth(module * 0.20f);
        pStroke.setColor(0xFFF0C75E);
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
        p.setColor(0xFFFFC44D);
        c.drawPath(hand, p);
        pStroke.setStrokeWidth(Math.max(1f, module * 0.10f));
        pStroke.setColor(0xFF7A4A16);
        c.drawPath(hand, pStroke);
        c.restore();
        p.setColor(0xFFD6DEEC);
        c.drawCircle(x, y, r * 0.16f, p);
        // v0.31: pips counting toward the 5-tap dome release
        if (tickTaps > 0 && SystemClock.uptimeMillis() - lastTickTapMs < 1100) {
            for (int i = 0; i < 5; i++) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(i < tickTaps ? 0xFFFFC44D : 0x55FFC44D);
                c.drawCircle(x - r * 0.8f + i * r * 0.4f, y + r * 1.90f, r * 0.09f, p);
            }
        }
    }

    /** Jeff v0.31: a machine emergency stop — yellow bezel, red
     *  mushroom, dark until pressed; once pressed it locks the dome
     *  and stays lit until the ticker's 5-tap release. Sits in the
     *  bottom row, lined up with the date, left of it. */
    // v0.58: the SHOWTIME button — black like the 8-ball button
    // is blue, same small size, sitting right above it. Off:
    // matte black. On: backlit black — the cap stays dark and
    // the light comes from behind it, a pale halo and a lit rim.
    private void drawFxButton(Canvas c) {
        float a = clamp((uiProg - 0.5f) * 2f, 0f, 1f) * (1f - clamp(hubProg * 3f, 0f, 1f));
        fxX = W * 0.413f; fxY = H * 0.8255f;   // v0.66: Jeff's X mark, measured off his screenshot
        if (a <= 0.01f) return;
        float ex = fxX, ey = fxY;
        long now = SystemClock.uptimeMillis();
        float press = now - fxPressMs < 180 ? 0.90f : 1f;
        float R = u * 0.0435f * press;   // v0.66: Jeff — 25% smaller
        p.setStyle(Paint.Style.FILL);
        if (fxOn) {
            // v0.63: Jeff — no effects on the button itself,
            // just a steady backlight while the show runs
            p.setColor(Color.argb((int) (44 * a), 0xE8, 0xE4, 0xFF));
            c.drawCircle(ex, ey, R * 1.45f, p);
        }
        p.setColor(Color.argb((int) (235 * a), 0x2A, 0x2A, 0x2E));
        c.drawCircle(ex, ey, R * 1.13f, p);
        p.setColor(Color.argb((int) (240 * a), 0x16, 0x16, 0x1C));
        c.drawCircle(ex, ey, R, p);
        p.setColor(Color.argb((int) (240 * a), 0x05, 0x05, 0x07));
        c.drawCircle(ex, ey, R * 0.86f, p);
        float mr = R * 0.74f;
        p.setColor(Color.argb((int) (245 * a), 0x02, 0x02, 0x03));
        c.drawCircle(ex, ey + mr * 0.12f, mr, p);
        p.setColor(Color.argb((int) (250 * a), fxOn ? 0x1A : 0x0A, fxOn ? 0x1A : 0x0A, fxOn ? 0x22 : 0x0E));
        c.drawCircle(ex, ey, mr * 0.92f, p);
        if (fxOn) {
            // the backlight: one steady lit rim, nothing else
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(1.5f, u * 0.0035f));
            pStroke.setColor(Color.argb((int) (230 * a), 0xE8, 0xE4, 0xFF));
            c.drawCircle(ex, ey, mr * 0.92f, pStroke);
        }
        p.setColor(Color.argb((int) ((fxOn ? 120 : 60) * a), 0xFF, 0xFF, 0xFF));
        c.drawOval(new RectF(ex - mr * 0.52f, ey - mr * 0.64f, ex - mr * 0.04f, ey - mr * 0.28f), p);
        p.setTypeface(android.graphics.Typeface.MONOSPACE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(u * 0.019f);
        p.setColor(Color.argb((int) (220 * a), fxOn ? 0xE8 : 0x8A, fxOn ? 0xE4 : 0x8A, 0xFF));
        c.drawText("FX", ex, ey - R * 1.32f, p);
        p.setTypeface(android.graphics.Typeface.DEFAULT);
        p.setTextAlign(Paint.Align.LEFT);
    }

    // v0.68: SHOWTIME becomes THE HUD — Jeff's references: a
    // tilted 3D holographic core around the gear balls, framed
    // data panels at the edges carrying the phone's REAL
    // telemetry, connector pulses and a perspective floor grid.
    // The pods stay faded; dragging still tumbles every ball.
    private String tierName(float mul) {
        return mul <= 0.45f ? "SLOWER" : mul <= 0.8f ? "SLOW" : mul <= 1.2f ? "MED" : "FAST";
    }

    private void hudText(Canvas c, String s, float x, float y, float size, float fp, int rgb) {
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(android.graphics.Typeface.MONOSPACE);
        p.setTextSize(size);
        p.setColor(Color.argb((int) (235 * fp), Color.red(rgb), Color.green(rgb), Color.blue(rgb)));
        c.drawText(s, x, y, p);
        p.setTypeface(android.graphics.Typeface.DEFAULT);
    }

    private void hudTextC(Canvas c, String s, float cx, float y, float size, float fp, int rgb) {
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(android.graphics.Typeface.MONOSPACE);
        p.setTextSize(size);
        p.setColor(Color.argb((int) (240 * fp), Color.red(rgb), Color.green(rgb), Color.blue(rgb)));
        c.drawText(s, cx - p.measureText(s) / 2f, y, p);
        p.setTypeface(android.graphics.Typeface.DEFAULT);
    }

    // v0.72: THE CONSOLE — a blade is an annular sector, the
    // only panel shape the FX UI has now. No rectangles.
    private void drawBlade(Canvas c, float cx, float cy, float r0, float r1, float angC, float halfW,
                           int accent, float fp, float sweepIn) {
        float a0 = angC - halfW + sweepIn, a1 = angC + halfW + sweepIn;
        Path pth = new Path();
        pth.arcTo(cx - r1, cy - r1, cx + r1, cy + r1, a0, a1 - a0, false);
        pth.arcTo(cx - r0, cy - r0, cx + r0, cy + r0, a1, -(a1 - a0), false);
        pth.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (165 * fp), 0x03, 0x0E, 0x20));
        c.drawPath(pth, p);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1.6f, u * 0.0034f));
        pStroke.setColor(Color.argb((int) (230 * fp), Color.red(accent), Color.green(accent), Color.blue(accent)));
        c.drawArc(cx - r1, cy - r1, cx + r1, cy + r1, a0, a1 - a0, false, pStroke);
        pStroke.setStrokeWidth(Math.max(1f, u * 0.0022f));
        pStroke.setColor(Color.argb((int) (140 * fp), Color.red(accent), Color.green(accent), Color.blue(accent)));
        c.drawArc(cx - r0, cy - r0, cx + r0, cy + r0, a0, a1 - a0, false, pStroke);
        for (int e = 0; e < 2; e++) {
            double a = Math.toRadians(e == 0 ? a0 : a1);
            c.drawLine(cx + (float) Math.cos(a) * r0, cy + (float) Math.sin(a) * r0,
                    cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1, pStroke);
        }
        pStroke.setStrokeWidth(Math.max(1f, u * 0.0018f));
        pStroke.setColor(Color.argb((int) (120 * fp), 0xBF, 0xF2, 0xFF));
        for (float a = a0 + 4; a < a1 - 2; a += 6) {
            double ar = Math.toRadians(a);
            c.drawLine(cx + (float) Math.cos(ar) * r1, cy + (float) Math.sin(ar) * r1,
                    cx + (float) Math.cos(ar) * (r1 + u * 0.008f), cy + (float) Math.sin(ar) * (r1 + u * 0.008f), pStroke);
        }
    }

    private float[] bladePt(float cx, float cy, float r, float angDeg) {
        double a = Math.toRadians(angDeg);
        return new float[]{cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r};
    }

    // a circular console button; registers its own hit circle
    private void orbBtn(Canvas c, float bx, float by, float br, String label, String act,
                        int accent, boolean on, float fp, String glyphId) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(on ? Color.argb((int) (205 * fp), 0x14, 0x4A, 0x2E)
                : Color.argb((int) (175 * fp), 0x05, 0x14, 0x28));
        c.drawCircle(bx, by, br, p);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1.4f, u * 0.0030f));
        pStroke.setColor(Color.argb((int) (235 * fp), Color.red(accent), Color.green(accent), Color.blue(accent)));
        c.drawCircle(bx, by, br, pStroke);
        pStroke.setStrokeWidth(Math.max(1f, u * 0.0016f));
        pStroke.setColor(Color.argb((int) (110 * fp), 0xBF, 0xF2, 0xFF));
        c.drawCircle(bx, by, br * 0.76f, pStroke);
        if (glyphId != null) {
            drawSwitchGlyph(c, glyphId, bx, by, br * 0.50f, on, fp);
        } else if (label != null) {
            hudTextC(c, label, bx, by + u * 0.009f, Math.min(u * 0.024f, br * 0.52f), fp, 0xFFFFFF);
        }
        focusCircs.add(new float[]{bx, by, br * 1.18f});
        focusActs.add(act);
    }

    private void hudAction(String act) {
        if (act.startsWith("sw:")) { swAction(act.substring(3)); return; }
        if (act.startsWith("app:")) {
            try {
                int ai = Integer.parseInt(act.substring(4));
                Intent in = appEntries.get(ai).launch;
                hudFocus = 0;
                if (in != null) launch(in);
            } catch (Exception ignored) { }
            return;
        }
        if ((act.equals("b-") || act.equals("b+")) && brightVal < 0) brightVal = 0.5f;
        if ((act.equals("v-") || act.equals("v+")) && volVal < 0) volVal = 0.5f;
        switch (act) {
            case "x": hudFocus = 0; break;
            case "torch": swAction("torch"); break;
            case "saver": swAction("pwr"); break;
            case "b-": applySlider(0, clamp(brightVal - 0.12f, 0.03f, 1f)); break;
            case "b+": applySlider(0, clamp(brightVal + 0.12f, 0.03f, 1f)); break;
            case "v-": applySlider(1, clamp(volVal - 0.12f, 0f, 1f)); break;
            case "v+": applySlider(1, clamp(volVal + 0.12f, 0f, 1f)); break;
            case "redeal": randomizeBalls(); break;
            case "sp-": shiftTiers(-1); break;
            case "sp+": shiftTiers(1); break;
            case "wifi": launch(new Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)); break;
            case "scan": netScanMs = SystemClock.uptimeMillis(); refreshTelemetry(); break;
            case "home": requestSetHome(); break;
            case "apps": hudFocus = 0; fxOn = false; hubOpen = true; break;
            case "cruise": cruiseOn = !cruiseOn; break;
            case "dim": hudDim = !hudDim; break;
            default: break;
        }
    }

    private void drawSpectacle(Canvas c, double t) {
        float kx = ringCx, ky = ringCy, R = ringR;
        float fp = fxProg * (hudDim ? 0.55f : 1f);
        float tx = dragging ? clamp((lastTouchX - W / 2f) / W, -1f, 1f) * u * 0.030f : 0f;
        float ty = dragging ? clamp((lastTouchY - H / 2f) / H, -1f, 1f) * u * 0.030f : 0f;
        hudParX += (tx - hudParX) * 0.08f;
        hudParY += (ty - hudParY) * 0.08f;
        float pox = hudParX, poy = hudParY;
        float open = clamp(fxProg * 1.6f, 0f, 1f);
        float dimB = hudFocus > 0 ? 0.38f : 1f;

        // perspective floor grid, far layer
        c.save();
        c.translate(pox * 0.35f, poy * 0.35f);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1f, u * 0.0016f));
        pStroke.setColor(Color.argb((int) (70 * fp), 0x3D, 0xC8, 0xFF));
        float vpx = kx, vpy = H * 0.848f;
        for (int i = 0; i <= 10; i++) {
            float bx = -W * 0.3f + i * (W * 0.16f);
            c.drawLine(vpx, vpy, bx, H, pStroke);
        }
        for (int i = 0; i < 6; i++) {
            float f = i / 5f;
            float yy = vpy + (H - vpy) * f * f;
            float spread = 0.3f + f * 1.1f;
            c.drawLine(kx - W * spread, yy, kx + W * spread, yy, pStroke);
        }
        c.restore();

        // depth dust, kept out of the centre
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 42; i++) {
            float dx = ((i * 0.61803f) % 1f) * W;
            float dy = ((i * 0.75488f) % 1f) * H;
            float dep = 0.3f + 0.7f * ((i * 7) % 3) / 2f;
            dx += pox * dep * 1.6f + (float) Math.sin(t * 0.11 + i * 2.1) * u * 0.004f;
            dy += poy * dep * 1.6f;
            if (Math.hypot(dx - kx, dy - ky) < R * 0.80f) continue;
            p.setColor(Color.argb((int) ((30 + 50 * dep) * fp), 0xBF, 0xF2, 0xFF));
            c.drawCircle(dx, dy, u * (0.0018f + 0.0016f * dep), p);
        }

        // the gyroscope core — rings only, nothing fills the centre
        c.save();
        c.translate(pox * 0.7f, poy * 0.7f);
        pStroke.setStyle(Paint.Style.STROKE);
        float[] ringRad = {1.24f, 1.13f, 1.02f};
        int[] ringSegs = {12, 18, 10};
        for (int ri = 0; ri < 3; ri++) {
            float r = R * ringRad[ri];
            float rot = (float) (t * (ri == 1 ? -13 : 9) * (ri == 2 ? 1.8f : 1f));
            int segs = ringSegs[ri];
            float sweep = 360f / segs * 0.55f;
            pStroke.setStrokeWidth(Math.max(1.2f, u * (0.0042f - ri * 0.0010f)));
            pStroke.setColor(Color.argb((int) ((185 - ri * 35) * fp), 0x7F, 0xE8, 0xFF));
            for (int si = 0; si < segs; si++) {
                c.drawArc(kx - r, ky - r * 0.44f, kx + r, ky + r * 0.44f, rot + si * (360f / segs), sweep, false, pStroke);
            }
        }
        for (int ri = 0; ri < 2; ri++) {
            float r = R * (ri == 0 ? 1.18f : 1.06f);
            float rot = (float) (t * (ri == 0 ? -7 : 11));
            int segs = ri == 0 ? 14 : 9;
            float sweep = 360f / segs * 0.5f;
            pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0032f));
            pStroke.setColor(Color.argb((int) (120 * fp), 0x7F, 0xE8, 0xFF));
            for (int si = 0; si < segs; si++) {
                c.drawArc(kx - r, ky - r * 0.62f, kx + r, ky + r * 0.62f, rot + si * (360f / segs), sweep, false, pStroke);
            }
        }
        pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0030f));
        pStroke.setColor(Color.argb((int) (110 * fp), 0xBF, 0xF2, 0xFF));
        for (int si = 0; si < 16; si++) {
            float a0 = (float) (t * -6) + si * 22.5f;
            c.drawArc(kx - R * 0.71f, ky - R * 1.45f, kx + R * 0.71f, ky + R * 1.45f, a0, 12, false, pStroke);
        }
        pStroke.setStrokeWidth(Math.max(1f, u * 0.0022f));
        pStroke.setColor(Color.argb((int) (150 * fp), 0x7F, 0xE8, 0xFF));
        for (int i = 0; i < 60; i++) {
            double a = Math.toRadians(i * 6 + t * 3);
            float r0 = R * 1.285f, r1 = R * (i % 5 == 0 ? 1.335f : 1.31f);
            c.drawLine(kx + (float) Math.cos(a) * r0, ky + (float) Math.sin(a) * r0 * 0.44f,
                    kx + (float) Math.cos(a) * r1, ky + (float) Math.sin(a) * r1 * 0.44f, pStroke);
        }
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 36; i++) {
            double a = i * (Math.PI * 2 / 36) + t * 0.05;
            p.setColor(Color.argb((int) (130 * fp), 0x7F, 0xE8, 0xFF));
            c.drawCircle(kx + (float) Math.cos(a) * R * 1.33f, ky + (float) Math.sin(a) * R * 1.33f * 0.44f, u * 0.0035f, p);
        }
        for (int i = 0; i < 3; i++) {
            double a = t * 0.35 + i * 2.094;
            float r = R * 1.13f;
            float ox = kx + (float) Math.cos(a) * r, oy = ky + (float) Math.sin(a) * r * 0.44f;
            p.setColor(Color.argb((int) (220 * fp), 0xBF, 0xF2, 0xFF));
            c.drawCircle(ox, oy, u * 0.006f, p);
            pStroke.setStrokeWidth(Math.max(1f, u * 0.0018f));
            pStroke.setColor(Color.argb((int) (160 * fp), 0x7F, 0xE8, 0xFF));
            c.drawCircle(ox, oy, u * 0.013f, pStroke);
        }
        c.restore();

        // ---- the four blades ----
        bladeR0 = u * 0.345f; bladeR1 = u * 0.470f;
        float band = bladeR1 - bladeR0, rm = (bladeR0 + bladeR1) / 2f;
        float swIn = (1f - open) * 26f;
        float[] angs = {225f, 315f, 135f, 45f};
        int[] accs = {0x7CE88A, 0xFFC44D, 0x2DD4BF, 0xB18CFF};
        String[] titles = {"SYS // POWER", "CORE // SYNC", "UPLINK", "LAUNCH // BAY"};
        for (int bi = 0; bi < 4; bi++) {
            float bfp = fp * dimB;
            float sweep = (bi % 2 == 0 ? -swIn : swIn) + (float) Math.sin(t * 0.5 + bi * 1.7) * 1.2f;
            drawBlade(c, kx + pox, ky + poy, bladeR0, bladeR1, angs[bi], 27f, accs[bi], bfp, sweep);
            float[] tp = bladePt(kx + pox, ky + poy, rm + band * 0.30f, angs[bi] + sweep);
            hudTextC(c, titles[bi], tp[0], tp[1], u * 0.021f, bfp, accs[bi]);
            if (bi == 0) {
                float[] bp = bladePt(kx + pox, ky + poy, rm - band * 0.14f, angs[bi] + sweep);
                hudTextC(c, battPct + "%", bp[0], bp[1] + u * 0.020f, u * 0.054f, bfp, 0xFFFFFF);
                hudTextC(c, battCharging ? "CHARGING" : "ON BATTERY", bp[0], bp[1] + u * 0.056f, u * 0.016f, bfp, 0xBFF2FF);
            } else if (bi == 1) {
                float[] bp = bladePt(kx + pox, ky + poy, rm - band * 0.08f, angs[bi] + sweep);
                hudTextC(c, "GEARS 164", bp[0], bp[1] + u * 0.006f, u * 0.021f, bfp, 0xFFFFFF);
                hudTextC(c, "OUT " + tierName(mulOuter) + " - IN " + tierName(mulInner), bp[0], bp[1] + u * 0.040f, u * 0.016f, bfp, 0xFFC44D);
                float[] gp = bladePt(kx + pox, ky + poy, bladeR0 + band * 0.28f, angs[bi] + sweep);
                drawDomeGear(c, gp[0], gp[1], u * 0.020f, clkOuter * 24.0, bfp, 0);
            } else if (bi == 2) {
                if (sigHistN > 1) {
                    int n = Math.min(14, sigHistN);
                    for (int i = 0; i < n; i++) {
                        int dbm = sigHist[(sigHistN - n + i) % sigHist.length];
                        float f = clamp((dbm + 95) / 55f, 0.06f, 1f);
                        float a = angs[bi] + sweep - 24 + i * (48f / Math.max(1, n - 1));
                        float[] p0 = bladePt(kx + pox, ky + poy, bladeR0 + u * 0.010f, a);
                        float[] p1 = bladePt(kx + pox, ky + poy, bladeR0 + u * 0.010f + band * 0.52f * f, a);
                        pStroke.setStyle(Paint.Style.STROKE);
                        pStroke.setStrokeWidth(Math.max(1.4f, u * 0.0042f));
                        pStroke.setColor(Color.argb((int) (210 * bfp), 0x2D, 0xD4, 0xBF));
                        c.drawLine(p0[0], p0[1], p1[0], p1[1], pStroke);
                    }
                }
                float[] bp = bladePt(kx + pox, ky + poy, rm + band * 0.02f, angs[bi] + sweep);
                hudTextC(c, wifiOn ? wifiDbm + " dBm" : "WI-FI OFF", bp[0], bp[1] + u * 0.052f, u * 0.020f, bfp, 0xFFFFFF);
            } else {
                for (int i = 0; i < 4; i++) {
                    if (appEntries.size() <= 6 + i) break;
                    AppEntry ae = appEntries.get(6 + i);
                    if (ae == null || ae.bmp == null) continue;
                    float[] ip = bladePt(kx + pox, ky + poy, rm - band * 0.02f, angs[bi] + sweep - 18 + i * 12);
                    float isz = u * 0.027f;
                    c.save();
                    Path clip = new Path();
                    clip.addCircle(ip[0], ip[1], isz, Path.Direction.CW);
                    c.clipPath(clip);
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(Color.argb((int) (245 * bfp), 0xFF, 0xFF, 0xFF));
                    c.drawBitmap(ae.bmp, null, new android.graphics.RectF(ip[0] - isz, ip[1] - isz, ip[0] + isz, ip[1] + isz), p);
                    c.restore();
                    pStroke.setStyle(Paint.Style.STROKE);
                    pStroke.setStrokeWidth(Math.max(1f, u * 0.0022f));
                    pStroke.setColor(Color.argb((int) (190 * bfp), 0xB1, 0x8C, 0xFF));
                    c.drawCircle(ip[0], ip[1], isz, pStroke);
                }
            }
        }

        // ---- the control crescent ----
        if (hudFocus == 0) {
            cresR0 = u * 0.415f; cresR1 = u * 0.475f;
            drawBlade(c, kx + pox, ky + poy, cresR0, cresR1, 90f, 56f, 0xD8F6FF, fp, 0f);
            refreshSwitchStates();
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < SW_IDS.length; i++) {
                float[] dp = bladePt(kx + pox, ky + poy, (cresR0 + cresR1) / 2f, 42f + i * 8f);
                boolean on = swState(SW_IDS[i]);
                p.setColor(on ? Color.argb((int) (245 * fp), 0x7C, 0xE8, 0x8A)
                        : Color.argb((int) (100 * fp), 0x9A, 0x8C, 0x74));
                c.drawCircle(dp[0], dp[1], u * 0.0085f, p);
            }
            hudTextC(c, "CONTROL", kx + pox, ky + poy + cresR1 + u * 0.034f, u * 0.017f, fp, 0xD8F6FF);
        } else {
            cresR0 = 0; cresR1 = 0;
        }

        // rising motes, outside the balls
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 26; i++) {
            float ph = (float) ((t * 0.03 + i * 0.137) % 1.0);
            double a = i * 2.399963 + ph * 0.6;
            float rad = R * (0.88f + 0.55f * ((i * 0.37f) % 1f));
            float mx = kx + (float) Math.cos(a) * rad;
            float my = ky + (float) Math.sin(a) * rad * 0.62f - ph * u * 0.05f;
            p.setColor(Color.argb((int) (90 * (1 - ph) * fp), 0x7F, 0xE8, 0xFF));
            c.drawCircle(mx, my, u * 0.0032f, p);
        }
        // drag sparks
        long nowMs = SystemClock.uptimeMillis();
        for (int i = 0; i < spX.length; i++) {
            if (spBorn[i] == 0) continue;
            float age = (nowMs - spBorn[i]) / 700f;
            if (age > 1f) continue;
            p.setColor(Color.argb((int) (200 * (1 - age) * fp), 0xBF, 0xF2, 0xFF));
            c.drawCircle(spX[i], spY[i], u * 0.0035f * (1 - age) + 1f, p);
        }
        // tap shockwaves
        pStroke.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < fxTapX.length; i++) {
            if (fxTapMs[i] == 0) continue;
            float age = (nowMs - fxTapMs[i]) / 650f;
            if (age > 1f) continue;
            pStroke.setStrokeWidth(Math.max(1f, u * 0.003f * (1 - age)));
            pStroke.setColor(Color.argb((int) (170 * (1 - age) * fp), 0x7F, 0xE8, 0xFF));
            c.drawCircle(fxTapX[i], fxTapY[i], u * (0.02f + 0.16f * age), pStroke);
        }

        if (hudFocus > 0) drawHudFocus(c, t);
    }

    private void drawHudFocus(Canvas c, double t) {
        focusCircs.clear();
        focusActs.clear();
        arcSliders.clear();
        float fp = fxProg * (hudDim ? 0.55f : 1f);
        float cx = ringCx + hudParX * 1.2f, cy = ringCy + hudParY * 1.2f;
        float rOut = u * (hudFocus == 5 ? 0.475f : 0.465f);
        float rIn = u * 0.300f, rMid = (rIn + rOut) / 2f, band = rOut - rIn;
        int accent = hudFocus == 1 ? 0x7CE88A : hudFocus == 2 ? 0xFFC44D
                : hudFocus == 3 ? 0x2DD4BF : hudFocus == 5 ? 0xD8F6FF : 0xB18CFF;
        String title = hudFocus == 1 ? "SYS // POWER" : hudFocus == 2 ? "CORE // GEAR CONTROL"
                : hudFocus == 3 ? "UPLINK // NETWORK" : hudFocus == 5 ? "CONTROL // FULL DECK" : "LAUNCH // BAY";
        Path ring = new Path();
        ring.setFillType(Path.FillType.EVEN_ODD);
        ring.addCircle(cx, cy, rOut, Path.Direction.CW);
        ring.addCircle(cx, cy, rIn, Path.Direction.CW);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (185 * fp), 0x02, 0x08, 0x18));
        c.drawPath(ring, p);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1.6f, u * 0.0034f));
        pStroke.setColor(Color.argb((int) (235 * fp), Color.red(accent), Color.green(accent), Color.blue(accent)));
        c.drawCircle(cx, cy, rOut, pStroke);
        c.drawCircle(cx, cy, rIn, pStroke);
        pStroke.setStrokeWidth(Math.max(1f, u * 0.0018f));
        pStroke.setColor(Color.argb((int) (120 * fp), 0xBF, 0xF2, 0xFF));
        for (int i = 0; i < 72; i++) {
            double a = Math.toRadians(i * 5 + t * 2);
            c.drawLine(cx + (float) Math.cos(a) * rOut, cy + (float) Math.sin(a) * rOut,
                    cx + (float) Math.cos(a) * (rOut + u * 0.009f), cy + (float) Math.sin(a) * (rOut + u * 0.009f), pStroke);
        }
        hudTextC(c, title, cx, cy - rMid + u * 0.010f, u * 0.023f, fp, accent);
        orbBtn(c, cx, cy - rOut, u * 0.034f, "X", "x", accent, false, fp, null);

        if (hudFocus == 1) {
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(band * 0.40f);
            pStroke.setColor(Color.argb((int) (70 * fp), 0x7C, 0xE8, 0x8A));
            c.drawArc(cx - rMid, cy - rMid, cx + rMid, cy + rMid, 135, 270, false, pStroke);
            pStroke.setColor(Color.argb((int) (235 * fp), 0x7C, 0xE8, 0x8A));
            c.drawArc(cx - rMid, cy - rMid, cx + rMid, cy + rMid, 135, 270f * battPct / 100f, false, pStroke);
            pStroke.setStrokeWidth(band * 0.26f);
            pStroke.setColor(Color.argb((int) (200 * fp), 0xB1, 0x8C, 0xFF));
            c.drawArc(cx - rMid, cy - rMid, cx + rMid, cy + rMid, 168, 24f * ramPct / 100f, false, pStroke);
            pStroke.setColor(Color.argb((int) (200 * fp), 0xFF, 0xC4, 0x4D));
            c.drawArc(cx - rMid, cy - rMid, cx + rMid, cy + rMid, -12, 24f * storagePct / 100f, false, pStroke);
            hudTextC(c, battPct + "%", cx, cy + rMid + u * 0.026f, u * 0.046f, fp, 0xFFFFFF);
            hudTextC(c, (battCharging ? "CHARGING" : "ON BATTERY") + " - RAM " + ramPct + "% - DISK " + storagePct + "%",
                    cx, cy + rMid + u * 0.062f, u * 0.016f, fp, 0xBFF2FF);
            String[] acts = {"torch", "saver", "b-", "b+"};
            String[] caps = {"TORCH", "SAVER", "BRIGHT -", "BRIGHT +"};
            String[] gly = {"torch", "pwr", null, null};
            String[] inc = {null, null, "B-", "B+"};
            for (int i = 0; i < 4; i++) {
                float[] bp = bladePt(cx, cy, rMid, 52 + i * 25.3f);
                // buttons ride just inside the gauge ring at the bottom
                float[] bp2 = bladePt(cx, cy, rIn + band * 0.30f, 52 + i * 25.3f);
                orbBtn(c, bp2[0], bp2[1], u * 0.047f, inc[i], acts[i], accent,
                        acts[i].equals("torch") ? swState("torch") : acts[i].equals("saver") ? swState("pwr") : false, fp, gly[i]);
                hudTextC(c, caps[i], bp2[0], bp2[1] + u * 0.047f + u * 0.020f, u * 0.014f, fp, accent);
            }
        } else if (hudFocus == 2) {
            String[] names = {"OUTER", "INNER", "BIG", "CORE"};
            int[] tiers = {tierO, tierI, tierB, tierC};
            double[] clks = {clkOuter, clkInner, clkBig, clkCore};
            for (int i = 0; i < 4; i++) {
                float[] gp = bladePt(cx, cy, rMid, 228 + i * 28f);
                drawDomeGear(c, gp[0], gp[1], u * 0.034f, clks[i] * 24.0 + i * 40, fp, i % 3);
                hudTextC(c, names[i], gp[0], gp[1] - u * 0.052f, u * 0.016f, fp, 0xFFFFFF);
                hudTextC(c, tierName(SPEED_TIERS[tiers[i]]), gp[0], gp[1] + u * 0.062f, u * 0.015f, fp, accent);
            }
            String[] acts = {"redeal", "sp-", "sp+", "cruise"};
            String[] inc = {"RD", "S-", "S+", "CR"};
            String[] caps = {"RE-DEAL", "SPEED -", "SPEED +", cruiseOn ? "CRUISE ON" : "CRUISE OFF"};
            for (int i = 0; i < 4; i++) {
                float[] bp = bladePt(cx, cy, rIn + band * 0.30f, 52 + i * 25.3f);
                orbBtn(c, bp[0], bp[1], u * 0.047f, inc[i], acts[i], accent, acts[i].equals("cruise") && cruiseOn, fp, null);
                hudTextC(c, caps[i], bp[0], bp[1] + u * 0.067f, u * 0.014f, fp, accent);
            }
        } else if (hudFocus == 3) {
            if (sigHistN > 1) {
                int n = Math.min(48, sigHistN);
                for (int i = 0; i < n; i++) {
                    int dbm = sigHist[(sigHistN - n + i) % sigHist.length];
                    float f = clamp((dbm + 95) / 55f, 0.05f, 1f);
                    double a = Math.toRadians(i * (360f / n) + t * 4);
                    float bx0 = cx + (float) Math.cos(a) * (rIn + u * 0.006f);
                    float by0 = cy + (float) Math.sin(a) * (rIn + u * 0.006f);
                    float bx1 = cx + (float) Math.cos(a) * (rIn + u * 0.006f + band * 0.78f * f);
                    float by1 = cy + (float) Math.sin(a) * (rIn + u * 0.006f + band * 0.78f * f);
                    pStroke.setStyle(Paint.Style.STROKE);
                    pStroke.setStrokeWidth(Math.max(1.6f, u * 0.0058f));
                    pStroke.setColor(Color.argb((int) ((i == n - 1 ? 250 : 170) * fp), 0x2D, 0xD4, 0xBF));
                    c.drawLine(bx0, by0, bx1, by1, pStroke);
                }
            }
            if (netScanMs > 0 && SystemClock.uptimeMillis() - netScanMs < 1200) {
                hudTextC(c, "SCANNING", cx, cy - rMid + u * 0.048f, u * 0.018f, fp, 0x2DD4BF);
            }
            hudTextC(c, wifiOn ? (wifiSsid != null ? wifiSsid : "") : "WI-FI OFF", cx, cy + rMid + u * 0.024f, u * 0.020f, fp, 0xFFFFFF);
            hudTextC(c, wifiOn ? wifiDbm + " dBm - CH " + wifiChan + " - " + wifiLink + " Mbps" : "",
                    cx, cy + rMid + u * 0.056f, u * 0.016f, fp, 0xBFF2FF);
            String[] acts = {"wifi", "scan"};
            String[] inc = {"SET", "SCAN"};
            String[] caps = {"WI-FI SETTINGS", "RESCAN"};
            for (int i = 0; i < 2; i++) {
                float[] bp = bladePt(cx, cy, rIn + band * 0.30f, 70 + i * 40f);
                orbBtn(c, bp[0], bp[1], u * 0.047f, inc[i], acts[i], accent, false, fp, null);
                hudTextC(c, caps[i], bp[0], bp[1] + u * 0.067f, u * 0.014f, fp, accent);
            }
        } else if (hudFocus == 4) {
            float openA = clamp((SystemClock.uptimeMillis() - hudFocusMs) / 250f, 0f, 1f);
            for (int i = 0; i < 8; i++) {
                int ai = 6 + i;
                if (appEntries.size() <= ai) break;
                AppEntry ae = appEntries.get(ai);
                if (ae == null || ae.bmp == null) continue;
                float[] np = bladePt(cx, cy, rMid, 22.5f + i * 45f);
                float isz = u * 0.036f * (0.4f + 0.6f * openA);
                c.save();
                Path clip = new Path();
                clip.addCircle(np[0], np[1], isz, Path.Direction.CW);
                c.clipPath(clip);
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (245 * fp), 0xFF, 0xFF, 0xFF));
                c.drawBitmap(ae.bmp, null, new android.graphics.RectF(np[0] - isz, np[1] - isz, np[0] + isz, np[1] + isz), p);
                c.restore();
                pStroke.setStyle(Paint.Style.STROKE);
                pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0026f));
                pStroke.setColor(Color.argb((int) ((150 + 70 * Math.sin(t * 2.4 + i)) * fp), 0xB1, 0x8C, 0xFF));
                c.drawCircle(np[0], np[1], isz * 1.22f, pStroke);
                String lab = ae.label != null ? ae.label : "";
                if (lab.length() > 10) lab = lab.substring(0, 10);
                hudTextC(c, lab, np[0], np[1] + isz * 1.22f + u * 0.024f, u * 0.014f, fp, 0xFFFFFF);
                focusCircs.add(new float[]{np[0], np[1], isz * 1.45f});
                focusActs.add("app:" + ai);
            }
        } else if (hudFocus == 5) {
            refreshSwitchStates();
            long nowSw = SystemClock.uptimeMillis();
            float dt = lastSwMs == 0 ? 0 : Math.min(0.05f, (nowSw - lastSwMs) / 1000f);
            lastSwMs = nowSw;
            for (int ri = 0; ri < 3; ri++) {
                if (swDragRing != ri) {
                    swRingAng[ri] += swRingVel[ri] * dt;
                    swRingVel[ri] += (SW_RING_VEL[ri] - swRingVel[ri]) * Math.min(1f, dt * 1.2f);
                    swRingVel[ri] = clamp(swRingVel[ri], -240f, 240f);
                }
                float rr = SW_RING_R[ri] * u;
                pStroke.setStyle(Paint.Style.STROKE);
                pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0026f));
                pStroke.setColor(Color.argb((int) (120 * fp), Color.red(SW_RING_ACC[ri]), Color.green(SW_RING_ACC[ri]), Color.blue(SW_RING_ACC[ri])));
                c.drawCircle(cx, cy, rr, pStroke);
                pStroke.setStrokeWidth(Math.max(1f, u * 0.0016f));
                pStroke.setColor(Color.argb((int) (80 * fp), 0xBF, 0xF2, 0xFF));
                for (int ti = 0; ti < 24; ti++) {
                    float[] t0 = bladePt(cx, cy, rr - u * 0.006f, ti * 15f);
                    float[] t1 = bladePt(cx, cy, rr + u * 0.006f, ti * 15f);
                    c.drawLine(t0[0], t0[1], t1[0], t1[1], pStroke);
                }
                int[] slots = SW_RINGS[ri];
                for (int j = 0; j < slots.length; j++) {
                    int si = slots[j];
                    float[] bp = bladePt(cx, cy, rr, (float) swRingAng[ri] + j * (360f / slots.length));
                    boolean on = swState(SW_IDS[si]);
                    float br = u * 0.038f;
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(on ? Color.argb((int) (205 * fp), 0x14, 0x4A, 0x2E) : Color.argb((int) (175 * fp), 0x05, 0x14, 0x28));
                    c.drawCircle(bp[0], bp[1], br, p);
                    pStroke.setStrokeWidth(Math.max(1.4f, u * 0.0030f));
                    pStroke.setColor(Color.argb((int) (235 * fp), Color.red(SW_RING_ACC[ri]), Color.green(SW_RING_ACC[ri]), Color.blue(SW_RING_ACC[ri])));
                    c.drawCircle(bp[0], bp[1], br, pStroke);
                    drawSwitchGlyph(c, SW_IDS[si], bp[0], bp[1] - u * 0.008f, br * 0.40f, on, fp);
                    hudTextC(c, SW_SHORT[si], bp[0], bp[1] + u * 0.020f, u * 0.0125f, fp, on ? 0xFFFFFF : 0xBFF2FF);
                    focusCircs.add(new float[]{bp[0], bp[1], br * 1.18f});
                    focusActs.add("sw:" + SW_IDS[si]);
                }
                float[] np2 = bladePt(cx, cy, rr, 180);
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (225 * fp), 0x02, 0x08, 0x18));
                c.drawCircle(np2[0], np2[1], u * 0.037f, p);
                pStroke.setStrokeWidth(Math.max(1f, u * 0.0022f));
                pStroke.setColor(Color.argb((int) (200 * fp), Color.red(SW_RING_ACC[ri]), Color.green(SW_RING_ACC[ri]), Color.blue(SW_RING_ACC[ri])));
                c.drawCircle(np2[0], np2[1], u * 0.037f, pStroke);
                hudTextC(c, SW_RING_NAME[ri], np2[0], np2[1] + u * 0.005f, u * 0.0135f, fp, SW_RING_ACC[ri]);
            }
            float sr = u * 0.478f;
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(2f, u * 0.0075f));
            pStroke.setColor(Color.argb((int) (80 * fp), 0xFF, 0xC4, 0x4D));
            c.drawArc(cx - sr, cy - sr, cx + sr, cy + sr, 155, 50, false, pStroke);
            pStroke.setColor(Color.argb((int) (240 * fp), 0xFF, 0xC4, 0x4D));
            c.drawArc(cx - sr, cy - sr, cx + sr, cy + sr, 155, 50f * (brightVal >= 0 ? brightVal : 0.5f), false, pStroke);
            float[] kp = bladePt(cx, cy, sr, 155 + 50 * (brightVal >= 0 ? brightVal : 0.5f));
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (245 * fp), 0xFF, 0xE8, 0xB0));
            c.drawCircle(kp[0], kp[1], u * 0.011f, p);
            arcSliders.add(new float[]{sr, 155f, 205f, 0f});
            float[] bl2 = bladePt(cx, cy, sr - u * 0.038f, 180);
            hudTextC(c, "BRIGHT", bl2[0], bl2[1] + u * 0.005f, u * 0.015f, fp, 0xFFC44D);
            pStroke.setColor(Color.argb((int) (80 * fp), 0x7F, 0xE8, 0xFF));
            c.drawArc(cx - sr, cy - sr, cx + sr, cy + sr, 335, 50, false, pStroke);
            pStroke.setColor(Color.argb((int) (240 * fp), 0x7F, 0xE8, 0xFF));
            c.drawArc(cx - sr, cy - sr, cx + sr, cy + sr, 335, 50f * (volVal >= 0 ? volVal : 0.5f), false, pStroke);
            float[] kp2 = bladePt(cx, cy, sr, 335 + 50 * (volVal >= 0 ? volVal : 0.5f));
            p.setColor(Color.argb((int) (245 * fp), 0xBF, 0xF2, 0xFF));
            c.drawCircle(kp2[0], kp2[1], u * 0.011f, p);
            arcSliders.add(new float[]{sr, 335f, 385f, 1f});
            float[] vl2 = bladePt(cx, cy, sr - u * 0.038f, 0);
            hudTextC(c, "VOLUME", vl2[0], vl2[1] + u * 0.005f, u * 0.015f, fp, 0x7FE8FF);
            String[] acts = {"home", "apps", "dim"};
            String[] inc = {"HOME", "APPS", hudDim ? "LIT" : "DIM"};
            String[] caps = {"SET AS HOME", "ALL APPS HUB", hudDim ? "DIM: ON" : "DIM: OFF"};
            for (int i = 0; i < 3; i++) {
                float bx = cx + (i - 1) * u * 0.17f;
                float by = cy + u * 0.540f;
                orbBtn(c, bx, by, u * 0.042f, inc[i], acts[i], accent, acts[i].equals("dim") && hudDim, fp, null);
                hudTextC(c, caps[i], bx, by + u * 0.042f + u * 0.022f, u * 0.0135f, fp, accent);
            }
        }
    }

    private void drawEstop(Canvas c) {
        float a = clamp((uiProg - 0.5f) * 2f, 0f, 1f) * (1f - clamp(hubProg * 3f, 0f, 1f));
        estopX = W * 0.40f; estopY = H * 0.945f;
        if (a <= 0.01f) return;
        float ex = estopX, ey = estopY;
        boolean lit = domeClosed;
        long now = SystemClock.uptimeMillis();
        float press = now - estopPressMs < 180 ? 0.90f : 1f;
        float R = u * 0.078f * press;
        if (lit) {
            float pulse = 0.75f + 0.25f * (float) Math.sin(now * 0.006);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (55 * a * pulse), 0xFF, 0x30, 0x20));
            c.drawCircle(ex, ey, R * 1.60f, p);
            p.setColor(Color.argb((int) (85 * a * pulse), 0xFF, 0x30, 0x20));
            c.drawCircle(ex, ey, R * 1.28f, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (235 * a), 0x2A, 0x2A, 0x2E));
        c.drawCircle(ex, ey, R * 1.13f, p);
        p.setColor(Color.argb((int) (240 * a), 0xF2, 0xC2, 0x30));
        c.drawCircle(ex, ey, R, p);
        p.setColor(Color.argb((int) (240 * a), 0x16, 0x16, 0x18));
        c.drawCircle(ex, ey, R * 0.86f, p);
        float mr = R * 0.74f;
        p.setColor(Color.argb((int) (245 * a), lit ? 0x9E : 0x5E, lit ? 0x16 : 0x10, lit ? 0x0E : 0x0C));
        c.drawCircle(ex, ey + mr * 0.12f, mr, p);
        p.setColor(Color.argb((int) (250 * a), lit ? 0xFF : 0xA8, lit ? 0x3B : 0x22, lit ? 0x2A : 0x18));
        c.drawCircle(ex, ey, mr * 0.92f, p);
        p.setColor(Color.argb((int) (115 * a), 0xFF, 0xFF, 0xFF));
        c.drawOval(new RectF(ex - mr * 0.52f, ey - mr * 0.64f, ex - mr * 0.04f, ey - mr * 0.28f), p);
        if (lit) {
            p.setColor(Color.argb((int) (190 * a), 0xFF, 0x8A, 0x76));
            c.drawCircle(ex, ey, mr * 0.30f, p);
        }
        p.setTypeface(android.graphics.Typeface.MONOSPACE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(u * 0.019f);
        p.setColor(Color.argb((int) (220 * a), 0xF0, 0xC0, 0x8A));
        c.drawText(lit ? "LOCKED" : "E-STOP", ex, ey - R * 1.32f, p);
        p.setTypeface(android.graphics.Typeface.DEFAULT);
        p.setTextAlign(Paint.Align.LEFT);
    }

    private void drawEightButton(Canvas c) {
        // v0.49: hold the button and the word-pattern menu opens
        if (eightDownMs > 0 && !eightLongFired
                && SystemClock.uptimeMillis() - eightDownMs > 550) {
            eightLongFired = true;
            eightMenu = true;
            eightMenuFromHold = true;
            ensureSfx();
            playSfx(sfxTick, 0.5f, 1.1f);
        }
        float a = clamp((uiProg - 0.5f) * 2f, 0f, 1f) * (1f - clamp(hubProg * 3f, 0f, 1f));
        eightX = W * 0.335f; eightY = H * 0.878f;
        if (a <= 0.01f) return;
        float ex = eightX, ey = eightY;
        long now = SystemClock.uptimeMillis();
        float press = now - eightPressMs < 180 ? 0.90f : 1f;
        // v0.50: a blue push button in the E-stop's style, just
        // smaller — black bezel, steel-blue collar, domed cap,
        // dark blue at rest, bright backlit blue when live
        float R = u * 0.058f * press;
        p.setStyle(Paint.Style.FILL);
        if (eightOn) {
            float pulse = 0.75f + 0.25f * (float) Math.sin(now * 0.006);
            p.setColor(Color.argb((int) (55 * a * pulse), 0x38, 0xB6, 0xFF));
            c.drawCircle(ex, ey, R * 1.60f, p);
            p.setColor(Color.argb((int) (85 * a * pulse), 0x38, 0xB6, 0xFF));
            c.drawCircle(ex, ey, R * 1.28f, p);
        }
        p.setColor(Color.argb((int) (235 * a), 0x2A, 0x2A, 0x2E));
        c.drawCircle(ex, ey, R * 1.13f, p);
        p.setColor(Color.argb((int) (240 * a), 0x1D, 0x3A, 0x66));
        c.drawCircle(ex, ey, R, p);
        p.setColor(Color.argb((int) (240 * a), 0x10, 0x10, 0x12));
        c.drawCircle(ex, ey, R * 0.86f, p);
        float mr = R * 0.74f;
        p.setColor(Color.argb((int) (245 * a), eightOn ? 0x0B : 0x08, eightOn ? 0x4E : 0x1E, eightOn ? 0xA5 : 0x40));
        c.drawCircle(ex, ey + mr * 0.12f, mr, p);
        p.setColor(Color.argb((int) (250 * a), eightOn ? 0x38 : 0x1D, eightOn ? 0xB6 : 0x4E, eightOn ? 0xFF : 0x89));
        c.drawCircle(ex, ey, mr * 0.92f, p);
        p.setColor(Color.argb((int) ((eightOn ? 130 : 70) * a), 0xFF, 0xFF, 0xFF));
        c.drawOval(new RectF(ex - mr * 0.52f, ey - mr * 0.64f, ex - mr * 0.04f, ey - mr * 0.28f), p);
        if (eightOn) {
            p.setColor(Color.argb((int) (190 * a), 0xC8, 0xEC, 0xFF));
            c.drawCircle(ex, ey, mr * 0.30f, p);
        }
        p.setTypeface(android.graphics.Typeface.MONOSPACE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(u * 0.019f);
        p.setColor(Color.argb((int) (220 * a), 0x9F, 0xD8, 0xFF));
        c.drawText("8-BALL", ex, ey - R * 1.32f, p);
        p.setTypeface(android.graphics.Typeface.DEFAULT);
        p.setTextAlign(Paint.Align.LEFT);
    }

    private void toggleEight() {
        eightOn = !eightOn;
        eightPressMs = SystemClock.uptimeMillis();
        if (eightOn) {
            eightAnswer = -1;
            eightRolling = false;
            try {
                if (sm != null) {
                    Sensor acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
                    if (acc != null) sm.registerListener(this, acc, SensorManager.SENSOR_DELAY_GAME);
                }
            } catch (Exception ignored) { }
        } else {
            try { if (sm != null) sm.unregisterListener(this); } catch (Exception ignored) { }
        }
    }

    private void drawEightBall(Canvas c, float kx, float ky, float ea) {
        long now = SystemClock.uptimeMillis();
        float R = ringR * 0.60f;
        Shader ball = new RadialGradient(kx - R * 0.28f, ky - R * 0.32f, R * 1.25f,
            new int[]{0xFF46586F, 0xFF131E33, 0xFF04070D},
            new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
        p.setStyle(Paint.Style.FILL);
        p.setShader(ball);
        p.setAlpha((int) (255 * ea));
        c.drawCircle(kx, ky, R, p);
        p.setShader(null);
        p.setAlpha(255);
        p.setColor(Color.argb((int) (70 * ea), 0xFF, 0xFF, 0xFF));
        c.drawOval(new RectF(kx - R * 0.52f, ky - R * 0.78f, kx - R * 0.08f, ky - R * 0.38f), p);
        float wr = R * 0.46f;
        if (eightRolling && now < eightRevealMs) {
            p.setColor(Color.argb((int) (255 * ea), 0x06, 0x14, 0x30));
            c.drawCircle(kx, ky, wr, p);
            long el = now - (eightRevealMs - 5000);
            for (int i = 0; i < 7; i++) {
                float fr = ((el * (0.00016f + i * 0.00003f)) + i * 0.37f) % 1f;
                double a2 = i * 2.399963 + el * 0.0011;
                float bx = kx + (float) Math.cos(a2) * wr * 0.55f * (1f - fr * 0.5f);
                float by = ky + wr * 0.75f - fr * wr * 1.5f;
                p.setColor(Color.argb((int) ((1f - fr) * 120 * ea), 0x9F, 0xD8, 0xFF));
                c.drawCircle(bx, by, wr * (0.05f + fr * 0.05f), p);
            }
            p.setTypeface(android.graphics.Typeface.MONOSPACE);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(R * 0.085f);
            p.setColor(Color.argb((int) (200 * ea), 0x9F, 0xD8, 0xFF));
            c.drawText("THE BALL IS THINKING", kx, ky + R * 0.03f, p);
        } else if (eightAnswer >= 0) {
            float fade = clamp((now - eightRevealMs) / 700f, 0f, 1f);
            Shader win = new RadialGradient(kx, ky, wr,
                new int[]{0xFF17457E, 0xFF0A2350, 0xFF030C22},
                new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP);
            p.setShader(win);
            p.setAlpha((int) (255 * ea));
            c.drawCircle(kx, ky, wr, p);
            p.setShader(null);
            p.setAlpha(255);
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(1.5f, u * 0.003f));
            pStroke.setColor(Color.argb((int) (160 * ea * fade), 0x9F, 0xD8, 0xFF));
            c.drawCircle(kx, ky, wr, pStroke);
            String ans = eightPackAnswers()[eightAnswer];
            p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(R * 0.105f);
            java.util.ArrayList<String> lines = new java.util.ArrayList<>();
            String cur = "";
            for (String w : ans.split(" ")) {
                String tryCur = cur.isEmpty() ? w : cur + " " + w;
                if (p.measureText(tryCur) > wr * 1.45f && !cur.isEmpty()) { lines.add(cur); cur = w; }
                else cur = tryCur;
            }
            if (!cur.isEmpty()) lines.add(cur);
            float lh = R * 0.125f;
            float y0 = ky - (lines.size() - 1) * lh / 2f + R * 0.035f;
            p.setColor(Color.argb((int) (235 * ea * fade), 0xDC, 0xF2, 0xFF));
            for (int li = 0; li < lines.size(); li++) c.drawText(lines.get(li), kx, y0 + li * lh, p);
            p.setTypeface(android.graphics.Typeface.MONOSPACE);
            p.setTextSize(R * 0.062f);
            p.setColor(Color.argb((int) (190 * ea * fade), 0x9F, 0xD8, 0xFF));
            c.drawText("D18 - " + (eightAnswer + 1), kx, ky + wr * 0.72f, p);
        } else {
            p.setColor(Color.argb((int) (255 * ea), 0xF2, 0xF5, 0xF9));
            c.drawCircle(kx, ky, wr, p);
            p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(wr * 1.05f);
            Paint.FontMetrics fm = p.getFontMetrics();
            p.setColor(Color.argb((int) (255 * ea), 0x0A, 0x0F, 0x16));
            c.drawText("8", kx, ky - (fm.ascent + fm.descent) / 2f, p);
            p.setTypeface(android.graphics.Typeface.MONOSPACE);
            p.setTextSize(R * 0.068f);
            p.setColor(Color.argb((int) (210 * ea), 0x9F, 0xD8, 0xFF));
            c.drawText("ASK - THEN SHAKE", kx, ky + R * 0.70f, p);
            p.setTextSize(R * 0.052f);
            p.setColor(Color.argb((int) (170 * ea), 0x7F, 0xA8, 0xD9));
            ensureEightPack();
            c.drawText(EIGHT_PACK_NAMES[eightPack], kx, ky + R * 0.85f, p);
        }
        p.setTypeface(android.graphics.Typeface.DEFAULT);
        p.setTextAlign(Paint.Align.LEFT);
    }

    /** Jeff v0.35: a gear for the dome wells — trapezoidal teeth,
     *  lightening holes, hub bolts and a jewel, in brass, steel or
     *  copper. Everything rotates as one piece. */
    private void drawDomeGear(Canvas c, float cx, float cy, float r, double angDeg, float alpha, int mat) {
        drawDomeGearV(c, cx, cy, r, angDeg, alpha, mat, 0);
    }

    // v0.55: variant solid gears — tooth pitch, hole pattern and
    // hub treatment all roll off one variant number, so no two
    // ball gears need to match. Variant 0 is the classic gear
    // the dome and the well have always used.
    private void drawDomeGearV(Canvas c, float cx, float cy, float r, double angDeg, float alpha, int mat, int variant) {
        int body = mat == 0 ? 0xC79A55 : mat == 1 ? 0x9FB4C8 : 0xC47E4A;
        int edge = mat == 0 ? 0x6E5A30 : mat == 1 ? 0x46545F : 0x7A4520;
        int lite = mat == 0 ? 0xF0C08A : mat == 1 ? 0xD9E6F2 : 0xF0A868;
        int teeth = Math.max(8, (int) (r / (u * 0.016f)));
        if (variant % 3 == 1) teeth = Math.max(10, teeth * 3 / 2);
        else if (variant % 3 == 2) teeth = Math.max(6, teeth * 3 / 4);
        c.save();
        c.translate(cx, cy);
        c.rotate((float) angDeg);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (240 * alpha), Color.red(edge), Color.green(edge), Color.blue(edge)));
        float tw = (float) (Math.PI * r / teeth);
        for (int k = 0; k < teeth; k++) {
            c.save();
            c.rotate(k * 360f / teeth);
            Path tooth = new Path();
            tooth.moveTo(-tw * 0.30f, -r * 0.97f);
            tooth.lineTo(-tw * 0.17f, -r * 1.16f);
            tooth.lineTo(tw * 0.17f, -r * 1.16f);
            tooth.lineTo(tw * 0.30f, -r * 0.97f);
            tooth.close();
            c.drawPath(tooth, p);
            c.restore();
        }
        p.setColor(Color.argb((int) (245 * alpha), Color.red(body), Color.green(body), Color.blue(body)));
        c.drawCircle(0, 0, r, p);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1f, u * 0.0022f));
        pStroke.setColor(Color.argb((int) (220 * alpha), Color.red(edge), Color.green(edge), Color.blue(edge)));
        c.drawCircle(0, 0, r * 0.97f, pStroke);
        c.drawCircle(0, 0, r * 0.66f, pStroke);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (235 * alpha), 0x0C, 0x0E, 0x10));
        int hmode = (variant / 3) % 3;
        if (hmode == 1) {
            for (int k = 0; k < 3; k++) {
                double a = Math.toRadians(k * 120.0 + 18);
                c.drawCircle((float) Math.cos(a) * r * 0.46f, (float) Math.sin(a) * r * 0.46f, r * 0.21f, p);
            }
        } else if (hmode == 2) {
            for (int k = 0; k < 6; k++) {
                double a = Math.toRadians(k * 60.0 + 18);
                c.drawCircle((float) Math.cos(a) * r * 0.48f, (float) Math.sin(a) * r * 0.48f, r * 0.105f, p);
            }
        } else {
            int holes = r > u * 0.05f ? 5 : 4;
            for (int k = 0; k < holes; k++) {
                double a = Math.toRadians(k * 360.0 / holes + 18);
                c.drawCircle((float) Math.cos(a) * r * 0.47f, (float) Math.sin(a) * r * 0.47f, r * 0.155f, p);
            }
        }
        int hubmode = variant % 3;
        if (hubmode == 1) {
            // dark hub, pale heart, no jewel
            p.setColor(Color.argb((int) (245 * alpha), Color.red(edge), Color.green(edge), Color.blue(edge)));
            c.drawCircle(0, 0, r * 0.30f, p);
            p.setColor(Color.argb((int) (245 * alpha), Color.red(lite), Color.green(lite), Color.blue(lite)));
            c.drawCircle(0, 0, r * 0.12f, p);
        } else if (hubmode == 2) {
            // an open bore with a lit rim
            p.setColor(Color.argb((int) (235 * alpha), 0x0C, 0x0E, 0x10));
            c.drawCircle(0, 0, r * 0.34f, p);
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(1f, u * 0.0022f));
            pStroke.setColor(Color.argb((int) (230 * alpha), Color.red(lite), Color.green(lite), Color.blue(lite)));
            c.drawCircle(0, 0, r * 0.34f, pStroke);
        } else {
            p.setColor(Color.argb((int) (245 * alpha), Color.red(lite), Color.green(lite), Color.blue(lite)));
            c.drawCircle(0, 0, r * 0.30f, p);
            p.setColor(Color.argb((int) (240 * alpha), Color.red(edge), Color.green(edge), Color.blue(edge)));
            for (int k = 0; k < 3; k++) {
                double a = Math.toRadians(k * 120 + 30);
                c.drawCircle((float) Math.cos(a) * r * 0.20f, (float) Math.sin(a) * r * 0.20f, Math.max(1.2f, r * 0.045f), p);
            }
            p.setColor(Color.argb((int) (250 * alpha), 0xB0, 0x1E, 0x28));
            c.drawCircle(0, 0, r * 0.11f, p);
        }
        c.restore();
    }

    // v0.36: per-plate dome layouts — seeded, so no two plates alike
    private boolean domeLayoutDone = false;
    private long domeSeed = 0;
    private final float[][] dBayD = new float[6][2];
    private final float[][] dBayP = new float[6][2];
    private final float[][] dBayR = new float[6][2];
    private final float[][] dBaySpd = new float[6][2];
    private final int[][] dBayMat = new int[6][2];
    private final int[][] dBayStyle = new int[6][2];
    private final float[][] dSfD = new float[6][2];
    private final float[][] dSfP = new float[6][2];
    private final float[][] dSfR = new float[6][2];
    private final float[][] dSfSpd = new float[6][2];
    private final int[] dPlateMat = new int[6];
    private final String[] dPlateSpec = {"DRIVE T-48", "OIL BATH", "GOVERNOR",
        "ESCAPE", "PINCH POINT", "MAINSPRING"};

    private float drnd() {
        domeSeed = domeSeed * 6364136223846793005L + 1442695040888963407L;
        return ((domeSeed >>> 40) & 0xFFFFFF) / 16777215f;
    }

    private void initDomeLayout() {
        if (domeLayoutDone) return;
        domeLayoutDone = true;
        for (int i = 0; i < 6; i++) {
            domeSeed = 987643210L + i * 7919L;
            dPlateMat[i] = i % 3;
            dBayD[i][0] = 0.63f; dBayP[i][0] = (drnd() - 0.5f) * 0.06f;
            dBayR[i][0] = 0.112f + drnd() * 0.016f;
            dBaySpd[i][0] = 22f + drnd() * 22f;
            dBayMat[i][0] = (i + 1) % 3;
            dBayStyle[i][0] = i % 2;
            dBayD[i][1] = 0.33f; dBayP[i][1] = (drnd() - 0.5f) * 0.06f;
            dBayR[i][1] = 0.068f + drnd() * 0.014f;
            dBaySpd[i][1] = 30f + drnd() * 26f;
            dBayMat[i][1] = (i + 2) % 3;
            dBayStyle[i][1] = (i + 1) % 2;
            if (i == 3) dBayR[i][0] = 0f;   // plate 3's big slot is the LCD
            if (i != 3) dBayR[i][1] = 0f;   // v0.37: Jeff — fewer small gears near the middle
            dSfD[i][0] = 0.815f; dSfP[i][0] = (i % 2 == 0 ? 1 : -1) * (0.12f + drnd() * 0.03f);
            dSfR[i][0] = 0.055f + drnd() * 0.028f;
            dSfSpd[i][0] = 26f + drnd() * 30f;
            dSfD[i][1] = 0.21f; dSfP[i][1] = (i % 2 == 0 ? -1 : 1) * (0.07f + drnd() * 0.03f);
            dSfR[i][1] = 0f;   // v0.37: was the small gear near the middle — cut
            dSfSpd[i][1] = 34f + drnd() * 30f;
        }
    }

    /** v0.36: a hollow ring gear — the bore stays OPEN, so the layer
     *  beneath shows through. Style 0: a toothed band with lightening
     *  holes punched in it. Style 1: a slim ring on four spokes. */
    private void drawHollowGear(Canvas c, float cx, float cy, float r, double angDeg, float alpha, int mat, int style) {
        int body = mat == 0 ? 0xC79A55 : mat == 1 ? 0x9FB4C8 : 0xC47E4A;
        int edge = mat == 0 ? 0x6E5A30 : mat == 1 ? 0x46545F : 0x7A4520;
        int lite = mat == 0 ? 0xF0C08A : mat == 1 ? 0xD9E6F2 : 0xF0A868;
        int teeth = Math.max(9, (int) (r / (u * 0.0085f)));
        if (style == 2) teeth = teeth * 3 / 2 + 2;
        c.save();
        c.translate(cx, cy);
        c.rotate((float) angDeg);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (240 * alpha), Color.red(edge), Color.green(edge), Color.blue(edge)));
        float tw = (float) (Math.PI * r * 0.88f / teeth);
        for (int k = 0; k < teeth; k++) {
            c.save();
            c.rotate(k * 360f / teeth);
            Path tooth = new Path();
            tooth.moveTo(-tw * 0.30f, -r * 0.82f);
            tooth.lineTo(-tw * 0.17f, -r * 1.0f);
            tooth.lineTo(tw * 0.17f, -r * 1.0f);
            tooth.lineTo(tw * 0.30f, -r * 0.82f);
            tooth.close();
            c.drawPath(tooth, p);
            c.restore();
        }
        if (style == 2) {
            // v0.55: the fine ring — a thinner band, more teeth,
            // six pinholes, nothing in the middle at all
            Path band2 = new Path();
            band2.addCircle(0, 0, r * 0.88f, Path.Direction.CW);
            band2.addCircle(0, 0, r * 0.70f, Path.Direction.CCW);
            band2.setFillType(Path.FillType.EVEN_ODD);
            p.setColor(Color.argb((int) (245 * alpha), Color.red(body), Color.green(body), Color.blue(body)));
            c.drawPath(band2, p);
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(1f, u * 0.0022f));
            pStroke.setColor(Color.argb((int) (220 * alpha), Color.red(edge), Color.green(edge), Color.blue(edge)));
            c.drawCircle(0, 0, r * 0.88f, pStroke);
            c.drawCircle(0, 0, r * 0.70f, pStroke);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (235 * alpha), 0x0A, 0x0C, 0x0E));
            for (int k = 0; k < 6; k++) {
                double a = Math.toRadians(k * 60.0 + 15);
                c.drawCircle((float) Math.cos(a) * r * 0.79f, (float) Math.sin(a) * r * 0.79f, r * 0.058f, p);
            }
            c.restore();
            return;
        }
        if (style == 3) {
            // v0.55: the twin ring — two slim bands on five
            // spokes, a small hub floating in the middle
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (245 * alpha), Color.red(body), Color.green(body), Color.blue(body)));
            Path bandO = new Path();
            bandO.addCircle(0, 0, r * 0.86f, Path.Direction.CW);
            bandO.addCircle(0, 0, r * 0.74f, Path.Direction.CCW);
            bandO.setFillType(Path.FillType.EVEN_ODD);
            c.drawPath(bandO, p);
            Path bandI = new Path();
            bandI.addCircle(0, 0, r * 0.52f, Path.Direction.CW);
            bandI.addCircle(0, 0, r * 0.40f, Path.Direction.CCW);
            bandI.setFillType(Path.FillType.EVEN_ODD);
            c.drawPath(bandI, p);
            for (int k = 0; k < 5; k++) {
                c.save();
                c.rotate(k * 72f + 8f);
                c.drawRect(-r * 0.045f, -r * 0.74f, r * 0.045f, -r * 0.52f, p);
                c.restore();
            }
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(1f, u * 0.0022f));
            pStroke.setColor(Color.argb((int) (220 * alpha), Color.red(edge), Color.green(edge), Color.blue(edge)));
            c.drawCircle(0, 0, r * 0.86f, pStroke);
            c.drawCircle(0, 0, r * 0.74f, pStroke);
            c.drawCircle(0, 0, r * 0.52f, pStroke);
            c.drawCircle(0, 0, r * 0.40f, pStroke);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (245 * alpha), Color.red(lite), Color.green(lite), Color.blue(lite)));
            c.drawCircle(0, 0, r * 0.15f, p);
            p.setColor(Color.argb((int) (250 * alpha), 0xB0, 0x1E, 0x28));
            c.drawCircle(0, 0, r * 0.065f, p);
            c.restore();
            return;
        }
        Path band = new Path();
        band.addCircle(0, 0, r * 0.86f, Path.Direction.CW);
        band.addCircle(0, 0, r * 0.60f, Path.Direction.CCW);
        band.setFillType(Path.FillType.EVEN_ODD);
        p.setColor(Color.argb((int) (245 * alpha), Color.red(body), Color.green(body), Color.blue(body)));
        c.drawPath(band, p);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1f, u * 0.0022f));
        pStroke.setColor(Color.argb((int) (220 * alpha), Color.red(edge), Color.green(edge), Color.blue(edge)));
        c.drawCircle(0, 0, r * 0.86f, pStroke);
        c.drawCircle(0, 0, r * 0.60f, pStroke);
        if (style == 0) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (235 * alpha), 0x0A, 0x0C, 0x0E));
            int holes = r > u * 0.045f ? 5 : 4;
            for (int k = 0; k < holes; k++) {
                double a = Math.toRadians(k * 360.0 / holes + 24);
                c.drawCircle((float) Math.cos(a) * r * 0.73f, (float) Math.sin(a) * r * 0.73f, r * 0.085f, p);
            }
        } else {
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (245 * alpha), Color.red(body), Color.green(body), Color.blue(body)));
            for (int k = 0; k < 4; k++) {
                c.save();
                c.rotate(k * 90f + 12f);
                c.drawRect(-r * 0.055f, -r * 0.84f, r * 0.055f, -r * 0.10f, p);
                c.restore();
            }
            p.setColor(Color.argb((int) (245 * alpha), Color.red(lite), Color.green(lite), Color.blue(lite)));
            c.drawCircle(0, 0, r * 0.17f, p);
            p.setColor(Color.argb((int) (250 * alpha), 0xB0, 0x1E, 0x28));
            c.drawCircle(0, 0, r * 0.075f, p);
        }
        c.restore();
    }

    /** Jeff v0.32: the shield dome, rebuilt as a missile silo.
     *  Six sector plates with ARC rims (no pizza chords) ride radial
     *  rails on hydraulic pistons out of a machined bezel; alternating
     *  plates carry spinning gear clusters; engraved seams, a unifying
     *  dome shade and a rotating breech cap make the closed surface
     *  read as ONE round dome. Two seconds either way. */
    private void drawDome(Canvas c, float e, double t) {
        if (domeProg < 0.005f) return;
        float cx = ringCx, cy = ringCy, R = ringR * 1.42f;
        initDomeLayout();
        float ba = clamp(domeProg * 2.5f, 0f, 1f) * e;   // assembly fade
        long now = SystemClock.uptimeMillis();
        int seated = 0;
        for (int i2 = 0; i2 < 6; i2++) if (clamp(domeProg * 1.35f - i2 * 0.058f, 0f, 1f) > 0.98f) seated++;
        // ---------- the silo mouth ----------
        Shader mouth = new RadialGradient(cx, cy, R,
            new int[]{0xFF0A0C0F, 0xFF11151B, 0xFF05070A},
            new float[]{0f, 0.72f, 1f}, Shader.TileMode.CLAMP);
        p.setStyle(Paint.Style.FILL);
        p.setShader(mouth);
        p.setAlpha((int) (255 * ba));
        c.drawCircle(cx, cy, R * 0.995f, p);
        p.setShader(null);
        p.setAlpha(255);
        // rails: two grooves per plate, running rim to centre
        for (int i = 0; i < 6; i++) {
            double bis = Math.toRadians(-90 + i * 60 + 30);
            double bx = Math.cos(bis), by = Math.sin(bis), qx = -by, qy = bx;
            for (int sd = -1; sd <= 1; sd += 2) {
                float ox2 = (float) (bx * R * 0.10 + qx * R * 0.055 * sd);
                float oy2 = (float) (by * R * 0.10 + qy * R * 0.055 * sd);
                float ex2 = (float) (bx * R * 0.97 + qx * R * 0.055 * sd);
                float ey2 = (float) (by * R * 0.97 + qy * R * 0.055 * sd);
                pStroke.setStyle(Paint.Style.STROKE);
                pStroke.setStrokeWidth(u * 0.0075f);
                pStroke.setColor(Color.argb((int) (190 * ba), 0x00, 0x00, 0x00));
                c.drawLine(cx + ox2, cy + oy2, cx + ex2, cy + ey2, pStroke);
                pStroke.setStrokeWidth(u * 0.0022f);
                pStroke.setColor(Color.argb((int) (170 * ba), 0x8A, 0x93, 0x9C));
                c.drawLine(cx + ox2, cy + oy2 - u * 0.003f, cx + ex2, cy + ey2 - u * 0.003f, pStroke);
                // wear polish: a bright line the plates have rubbed in
                pStroke.setStrokeWidth(u * 0.0016f);
                pStroke.setColor(Color.argb((int) (90 * ba), 0xD9, 0xDF, 0xE6));
                c.drawLine(cx + ox2, cy + oy2 + u * 0.0028f, cx + ex2, cy + ey2 + u * 0.0028f, pStroke);
            }
            // rail end stops
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (220 * ba), 0x6E, 0x5A, 0x30));
            c.drawCircle(cx + (float) bx * R * 0.955f, cy + (float) by * R * 0.955f, u * 0.009f, p);
        }
        // the heart gear in the socket, always turning
        drawBrassGear(c, cx, cy, R * 0.085f, t * 22, ba);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(u * 0.004f);
        pStroke.setColor(Color.argb((int) (180 * ba), 0xC7, 0x9A, 0x55));
        c.drawCircle(cx, cy, R * 0.125f, pStroke);
        // the drive ring gear: every plate keys into it — it turns
        // ~24 degrees across the travel and the plates follow it
        c.save();
        c.translate(cx, cy);
        c.rotate(domeProg * 24f - 12f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (205 * ba), 0x4A, 0x3A, 0x1E));
        for (int tk = 0; tk < 40; tk++) {
            c.save();
            c.rotate(tk * 9f);
            c.drawRect(-u * 0.0062f, -R * 0.938f, u * 0.0062f, -R * 0.880f, p);
            c.restore();
        }
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(u * 0.010f);
        pStroke.setColor(Color.argb((int) (215 * ba), 0x8A, 0x5A, 0x24));
        c.drawCircle(0, 0, R * 0.907f, pStroke);
        pStroke.setStrokeWidth(u * 0.0026f);
        pStroke.setColor(Color.argb((int) (190 * ba), 0xF0, 0xC0, 0x8A));
        c.drawCircle(0, 0, R * 0.884f, pStroke);
        c.restore();
        // ---------- the six plates ----------
        for (int i = 0; i < 6; i++) {
            float pi = clamp(domeProg * 1.35f - i * 0.058f, 0f, 1f);
            float pe = 1f - (float) Math.pow(1f - pi, 3);
            float alpha = clamp(domeProg * 2.5f, 0f, 1f) * e;
            double a0 = Math.toRadians(-90 + i * 60 - 1.8), a1 = Math.toRadians(-90 + (i + 1) * 60 + 1.8);
            double bis = Math.toRadians(-90 + i * 60 + 30);
            // v0.45: camera-iris motion (Jeff) — no more sliding
            // in from outside, no fade. Each plate pivots on a
            // pin at its rim corner and swings in place like a
            // shutter blade: rot 0 seated home, ~72 degrees
            // swung aside and tucked along the rim at full
            // open. The plate centre rides the pivot arc, so
            // every bay, trace and bolt swings with its plate.
            double rot = (1f - pe) * 1.25;
            double pvx = cx + Math.cos(bis + Math.PI / 6) * R * 0.995;
            double pvy = cy + Math.sin(bis + Math.PI / 6) * R * 0.995;
            double cr = Math.cos(rot), sn = Math.sin(rot);
            double dx0 = cx - pvx, dy0 = cy - pvy;
            float ox = (float) (pvx + dx0 * cr - dy0 * sn);
            float oy = (float) (pvy + dx0 * sn + dy0 * cr);
            double bx = Math.cos(bis + rot), by = Math.sin(bis + rot);
            double qx = -by, qy = bx;
            // hydraulic piston: barrel anchored at the rim, rod riding
            // to a lug on the plate — it extends as the plate seats
            float anx = cx + (float) Math.cos(bis) * R * 1.03f, any = cy + (float) Math.sin(bis) * R * 1.03f;
            float lugx = ox + (float) bx * R * 0.455f, lugy = oy + (float) by * R * 0.455f;
            float mxx = anx + (lugx - anx) * 0.45f, myy = any + (lugy - any) * 0.45f;
            // the hose: centre hub out to the piston, bowing mid-travel
            float h0x = cx + (float) Math.cos(bis) * R * 0.13f, h0y = cy + (float) Math.sin(bis) * R * 0.13f;
            float bow = R * (0.03f + (float) Math.sin(pe * Math.PI) * 0.055f);
            Path hose = new Path();
            hose.moveTo(h0x, h0y);
            hose.quadTo((h0x + mxx) / 2f + (float) qx * bow, (h0y + myy) / 2f + (float) qy * bow, mxx, myy);
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(u * 0.0115f);
            pStroke.setColor(Color.argb((int) (215 * alpha), 0x14, 0x13, 0x12));
            c.drawPath(hose, pStroke);
            pStroke.setStrokeWidth(u * 0.0032f);
            pStroke.setColor(Color.argb((int) (120 * alpha), 0x8A, 0x93, 0x9C));
            c.drawPath(hose, pStroke);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (225 * alpha), 0x8A, 0x5A, 0x24));
            c.drawCircle(h0x, h0y, u * 0.0095f, p);
            c.drawCircle(mxx, myy, u * 0.0095f, p);
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeCap(Paint.Cap.ROUND);
            pStroke.setStrokeWidth(u * 0.021f);
            pStroke.setColor(Color.argb((int) (225 * alpha), 0x3A, 0x3F, 0x46));
            c.drawLine(anx, any, mxx, myy, pStroke);
            pStroke.setStrokeWidth(u * 0.0095f);
            pStroke.setColor(Color.argb((int) (240 * alpha), 0xD9, 0xDF, 0xE6));
            c.drawLine(mxx, myy, lugx, lugy, pStroke);
            pStroke.setStrokeCap(Paint.Cap.BUTT);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (230 * alpha), 0x8A, 0x5A, 0x24));
            c.drawCircle(anx, any, u * 0.016f, p);
            p.setColor(Color.argb((int) (230 * alpha), 0x2A, 0x16, 0x06));
            c.drawCircle(anx, any, u * 0.006f, p);
            // the plate: a true sector, arc rim, overlapping its seams
            float sxp = ox + (float) Math.cos(a0 + rot) * R, syp = oy + (float) Math.sin(a0 + rot) * R;
            Path tri = new Path();
            tri.moveTo(ox, oy);
            tri.lineTo(sxp, syp);
            tri.arcTo(new RectF(ox - R, oy - R, ox + R, oy + R),
                (float) Math.toDegrees(a0 + rot), (float) Math.toDegrees(a1 - a0));
            tri.close();
            // v0.36: real holes punched through the plate, one per
            // gear bay — different sizes and spots on every plate
            for (int b = 0; b < 2; b++) {
                if (dBayR[i][b] <= 0f) continue;
                tri.addCircle(ox + (float) bx * R * dBayD[i][b] + (float) qx * R * dBayP[i][b],
                              oy + (float) by * R * dBayD[i][b] + (float) qy * R * dBayP[i][b],
                              R * dBayR[i][b] * 1.30f, Path.Direction.CCW);
                tri.setFillType(Path.FillType.EVEN_ODD);
            }
            // cast shadow on the mouth + the plate's extruded side wall
            c.save();
            c.translate(u * 0.012f, u * 0.016f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (95 * alpha), 0, 0, 0));
            c.drawPath(tri, p);
            c.restore();
            c.save();
            c.translate(u * 0.0045f, u * 0.0055f);
            p.setColor(Color.argb((int) (235 * alpha), 0x2C, 0x30, 0x34));
            c.drawPath(tri, p);
            c.restore();
            // v0.36: each plate's own gear bays — hollow gears stacked
            // at three depths inside real cut-outs, all turning
            for (int b = 0; b < 2; b++) {
                float br = dBayR[i][b];
                if (br <= 0f) continue;
                float bcx = ox + (float) bx * R * dBayD[i][b] + (float) qx * R * dBayP[i][b];
                float bcy = oy + (float) by * R * dBayD[i][b] + (float) qy * R * dBayP[i][b];
                float holeR = R * br * 1.30f;
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (245 * alpha), 0x07, 0x09, 0x0B));
                c.drawCircle(bcx, bcy, holeR * 1.10f, p);
                pStroke.setStyle(Paint.Style.STROKE);
                pStroke.setStrokeWidth(Math.max(1f, u * 0.0016f));
                pStroke.setColor(Color.argb((int) (90 * alpha), 0xC4, 0x7E, 0x4A));
                c.drawCircle(bcx, bcy, holeR * 0.88f, pStroke);
                c.drawCircle(bcx, bcy, holeR * 0.55f, pStroke);
                pStroke.setStrokeWidth(u * 0.006f);
                pStroke.setColor(Color.argb((int) (200 * alpha), 0x00, 0x00, 0x00));
                c.drawArc(new RectF(bcx - holeR * 1.10f, bcy - holeR * 1.10f, bcx + holeR * 1.10f, bcy + holeR * 1.10f), 195, 130, false, pStroke);
                pStroke.setColor(Color.argb((int) (110 * alpha), 0xD9, 0xDF, 0xE6));
                c.drawArc(new RectF(bcx - holeR * 1.10f, bcy - holeR * 1.10f, bcx + holeR * 1.10f, bcy + holeR * 1.10f), 25, 120, false, pStroke);
                double spd = dBaySpd[i][b] * ((i + b) % 2 == 0 ? 1 : -1);
                double baseA = t * spd + i * 61 + b * 137;
                // deepest layer: a big slow ring, half lost in shadow
                drawHollowGear(c, bcx, bcy, holeR * 0.97f, baseA * 0.35, alpha * 0.55f, 1, dBayStyle[i][b]);
                // the main hollow gear riding above it
                drawHollowGear(c, bcx + u * 0.004f, bcy + u * 0.005f, holeR * 0.80f, baseA, alpha, dBayMat[i][b], dBayStyle[i][b]);
                // a satellite pinion inside the bore, meshing fast
                double sa = Math.toRadians(i * 67 + b * 131 + 20);
                float satx = bcx + (float) Math.cos(sa) * holeR * 0.32f, saty = bcy + (float) Math.sin(sa) * holeR * 0.32f;
                drawHollowGear(c, satx, saty, holeR * 0.28f, -baseA * 2.4 + 30, alpha, (dBayMat[i][b] + 1) % 3, 1);
            }
            Shader chrome = new LinearGradient(ox, oy,
                ox + (float) bx * R, oy + (float) by * R,
                new int[]{0xFF6A7076, 0xFFD9DFE6, 0xFF8B939C, 0xFFEBEFF4, 0xFF4A5057},
                new float[]{0f, 0.35f, 0.55f, 0.8f, 1f}, Shader.TileMode.CLAMP);
            p.setStyle(Paint.Style.FILL);
            p.setShader(chrome);
            p.setAlpha((int) (255 * alpha));
            c.drawPath(tri, p);
            p.setShader(null);
            p.setAlpha(255);
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(1.4f, u * 0.0026f));
            pStroke.setColor(Color.argb((int) (200 * alpha), 0x2A, 0x2E, 0x33));
            c.drawPath(tri, pStroke);
            // brushed grain, clipped to the plate
            c.save();
            c.clipPath(tri);
            for (int gl = 0; gl < 7; gl++) {
                float gy3 = oy - R * 0.9f + gl * R * 0.30f;
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) ((gl % 2 == 0 ? 12 : 9) * alpha),
                    gl % 2 == 0 ? 255 : 0, gl % 2 == 0 ? 255 : 0, gl % 2 == 0 ? 255 : 0));
                c.drawRect(ox - R, gy3, ox + R, gy3 + Math.max(1f, u * 0.0016f), p);
            }
            c.restore();
            // v0.36: engraved rings at the same radii on every plate,
            // so the closed dome still reads as one machined surface
            pStroke.setStyle(Paint.Style.STROKE);
            for (int rg = 0; rg < 2; rg++) {
                float rr = rg == 0 ? R * 0.44f : R * 0.86f;
                pStroke.setStrokeWidth(u * 0.0038f);
                pStroke.setColor(Color.argb((int) (120 * alpha), 0x1E, 0x21, 0x24));
                c.drawArc(new RectF(ox - rr, oy - rr, ox + rr, oy + rr),
                    (float) Math.toDegrees(a0 + rot) + 1f, (float) Math.toDegrees(a1 - a0) - 2f, false, pStroke);
                pStroke.setStrokeWidth(Math.max(1f, u * 0.0016f));
                pStroke.setColor(Color.argb((int) (85 * alpha), 0xFF, 0xFF, 0xFF));
                c.drawArc(new RectF(ox - rr - u * 0.002f, oy - rr - u * 0.002f, ox + rr + u * 0.002f, oy + rr + u * 0.002f),
                    (float) Math.toDegrees(a0 + rot) + 1f, (float) Math.toDegrees(a1 - a0) - 2f, false, pStroke);
            }
            // v0.36: hollow gears riding ON the face — each plate's own
            // sizes, spots, materials and speeds
            for (int s = 0; s < 2; s++) {
                if (dSfR[i][s] <= 0f) continue;
                float sr = R * dSfR[i][s];
                float scx = ox + (float) bx * R * dSfD[i][s] + (float) qx * R * dSfP[i][s];
                float scy = oy + (float) by * R * dSfD[i][s] + (float) qy * R * dSfP[i][s];
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (70 * alpha), 0, 0, 0));
                c.drawCircle(scx + u * 0.004f, scy + u * 0.005f, sr * 1.16f, p);
                pStroke.setStyle(Paint.Style.STROKE);
                pStroke.setStrokeWidth(u * 0.0045f);
                pStroke.setColor(Color.argb((int) (130 * alpha), 0x2A, 0x2D, 0x31));
                c.drawCircle(scx, scy, sr * 1.16f, pStroke);
                drawHollowGear(c, scx, scy, sr, t * dSfSpd[i][s] * (s == 0 ? 1 : -1) + i * 53 + s * 71, alpha, (dPlateMat[i] + s) % 3, s);
            }
            // hex bolts near the rim corners
            for (int sd = -1; sd <= 1; sd += 2) {
                double ba2 = sd < 0 ? a0 + rot + 0.10 : a1 + rot - 0.10;
                float hx = ox + (float) Math.cos(ba2) * R * 0.86f, hy = oy + (float) Math.sin(ba2) * R * 0.86f;
                Path hex = new Path();
                for (int hxi = 0; hxi < 6; hxi++) {
                    double ha = Math.toRadians(hxi * 60 + 15);
                    float px3 = hx + (float) Math.cos(ha) * u * 0.0115f, py3 = hy + (float) Math.sin(ha) * u * 0.0115f;
                    if (hxi == 0) hex.moveTo(px3, py3); else hex.lineTo(px3, py3);
                }
                hex.close();
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (235 * alpha), 0x59, 0x5F, 0x66));
                c.drawPath(hex, p);
                p.setColor(Color.argb((int) (235 * alpha), 0x22, 0x24, 0x27));
                c.drawCircle(hx, hy, u * 0.0042f, p);
            }
            // a stamped slide-direction chevron near the rim
            float chx = ox + (float) bx * R * 0.845f, chy = oy + (float) by * R * 0.845f;
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0028f));
            pStroke.setColor(Color.argb((int) (150 * alpha), 0x2A, 0x2D, 0x31));
            c.drawLine(chx + (float) bx * R * 0.035f + (float) qx * R * 0.030f, chy + (float) by * R * 0.035f + (float) qy * R * 0.030f, chx, chy, pStroke);
            c.drawLine(chx + (float) bx * R * 0.035f - (float) qx * R * 0.030f, chy + (float) by * R * 0.035f - (float) qy * R * 0.030f, chx, chy, pStroke);
            // v0.36: every plate carries its own engraved number and
            // spec line — no two plates alike
            {
                float sgn = dSfP[i][0] > 0 ? -1f : 1f;
                c.save();
                c.translate(ox + (float) bx * R * 0.85f + (float) qx * R * 0.17f * sgn,
                            oy + (float) by * R * 0.85f + (float) qy * R * 0.17f * sgn);
                c.rotate((float) Math.toDegrees(bis + rot));
                p.setStyle(Paint.Style.FILL);
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize(u * 0.052f);
                p.setColor(Color.argb((int) (95 * alpha), 0x23, 0x26, 0x29));
                c.drawText("0" + (i + 1), 0, u * 0.018f, p);
                p.setTextSize(u * 0.0135f);
                p.setColor(Color.argb((int) (150 * alpha), 0x2A, 0x2D, 0x31));
                c.drawText(dPlateSpec[i], 0, u * 0.052f, p);
                p.setTypeface(android.graphics.Typeface.DEFAULT);
                p.setTextAlign(Paint.Align.LEFT);
                c.restore();
            }
            // the light pipe along the rim arc lights as the plate seats
            float lightP = clamp((domeProg - 0.90f - i * 0.012f) / 0.05f, 0f, 1f);
            int lpr = (int) (0x3A + (0x8F - 0x3A) * lightP), lpg = (int) (0x41 + (0xF9 - 0x41) * lightP), lpb = (int) (0x48 + (0xEC - 0x48) * lightP);
            pStroke.setStyle(Paint.Style.STROKE);
            if (lightP > 0.02f) {
                pStroke.setStrokeWidth(u * 0.010f);
                pStroke.setColor(Color.argb((int) (50 * lightP * alpha), lpr, lpg, lpb));
                c.drawArc(new RectF(ox - R * 0.962f, oy - R * 0.962f, ox + R * 0.962f, oy + R * 0.962f),
                    (float) Math.toDegrees(a0 + rot) + 1.5f, (float) Math.toDegrees(a1 - a0) - 3f, false, pStroke);
            }
            pStroke.setStrokeWidth(u * 0.0042f);
            pStroke.setColor(Color.argb((int) (225 * alpha), lpr, lpg, lpb));
            c.drawArc(new RectF(ox - R * 0.962f, oy - R * 0.962f, ox + R * 0.962f, oy + R * 0.962f),
                (float) Math.toDegrees(a0 + rot) + 1.5f, (float) Math.toDegrees(a1 - a0) - 3f, false, pStroke);
            // v0.36: copper pathways in the outer band — each plate
            // runs its own pattern: twin bus, zigzag, or dashed run
            {
                float ty = dSfP[i][0] > 0 ? -1f : 1f;
                c.save();
                c.translate(ox, oy);
                c.rotate((float) Math.toDegrees(bis + rot));
                pStroke.setStyle(Paint.Style.STROKE);
                pStroke.setStrokeWidth(u * 0.0052f);
                pStroke.setColor(Color.argb((int) (225 * alpha), 0xC4, 0x7E, 0x4A));
                int style = i % 3;
                float xa = R * 0.815f, xb = R * 0.90f;
                float padY;
                if (style == 0) {
                    c.drawLine(xa, ty * R * 0.030f, xb, ty * R * 0.030f, pStroke);
                    c.drawLine(xa, ty * R * 0.075f, xb, ty * R * 0.075f, pStroke);
                    padY = ty * R * 0.075f;
                } else if (style == 1) {
                    Path zz = new Path();
                    zz.moveTo(xa, ty * R * 0.022f);
                    for (int zk = 1; zk <= 4; zk++) zz.lineTo(xa + (xb - xa) * zk / 4f, ty * R * (zk % 2 == 0 ? 0.022f : 0.078f));
                    c.drawPath(zz, pStroke);
                    c.drawLine(xa, ty * R * 0.105f, xb, ty * R * 0.105f, pStroke);
                    padY = ty * R * 0.105f;
                } else {
                    for (float dx = xa; dx < xb - R * 0.02f; dx += R * 0.045f) c.drawLine(dx, ty * R * 0.045f, dx + R * 0.024f, ty * R * 0.045f, pStroke);
                    c.drawLine(xa + R * 0.01f, ty * R * 0.095f, xb - R * 0.01f, ty * R * 0.095f, pStroke);
                    padY = ty * R * 0.095f;
                }
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (230 * alpha), 0xC4, 0x7E, 0x4A));
                c.drawCircle(xa, ty * R * 0.045f, u * 0.0085f, p);
                c.drawCircle(xb, padY, u * 0.0105f, p);
                p.setColor(Color.argb((int) (230 * alpha), 0x2A, 0x16, 0x08));
                c.drawCircle(xb, padY, u * 0.0042f, p);
                c.restore();
            }
            // the plate's chip, seated toward the hub — side alternates
            c.save();
            c.translate(ox + (float) bx * R * 0.30f + (float) qx * R * (i % 2 == 0 ? 0.13f : -0.13f),
                        oy + (float) by * R * 0.30f + (float) qy * R * (i % 2 == 0 ? 0.13f : -0.13f));
            c.rotate((float) Math.toDegrees(bis + rot));
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (235 * alpha), 0x12, 0x15, 0x19));
            c.drawRect(-R * 0.038f, -R * 0.020f, R * 0.038f, R * 0.020f, p);
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(1f, u * 0.0014f));
            pStroke.setColor(Color.argb((int) (200 * alpha), 0xC4, 0x7E, 0x4A));
            for (int pn = -1; pn <= 1; pn++) {
                c.drawLine(-R * 0.038f, pn * R * 0.012f, -R * 0.050f, pn * R * 0.012f, pStroke);
                c.drawLine(R * 0.038f, pn * R * 0.012f, R * 0.050f, pn * R * 0.012f, pStroke);
            }
            c.restore();
            // v0.36: each cut-out's edge — shadowed inner wall up top,
            // a bright bevel catching the light along the bottom
            for (int b = 0; b < 2; b++) {
                float br = dBayR[i][b];
                if (br <= 0f) continue;
                float hx2 = ox + (float) bx * R * dBayD[i][b] + (float) qx * R * dBayP[i][b];
                float hy2 = oy + (float) by * R * dBayD[i][b] + (float) qy * R * dBayP[i][b];
                float hr = R * br * 1.30f;
                RectF hole = new RectF(hx2 - hr, hy2 - hr, hx2 + hr, hy2 + hr);
                pStroke.setStyle(Paint.Style.STROKE);
                pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0022f));
                pStroke.setColor(Color.argb((int) (170 * alpha), 0x2A, 0x2D, 0x31));
                c.drawArc(hole, 0, 360, false, pStroke);
                pStroke.setStrokeWidth(u * 0.0075f);
                pStroke.setColor(Color.argb((int) (190 * alpha), 0x05, 0x06, 0x07));
                c.drawArc(hole, 195, 130, false, pStroke);
                pStroke.setStrokeWidth(Math.max(1.4f, u * 0.0028f));
                pStroke.setColor(Color.argb((int) (235 * alpha), 0xFF, 0xFF, 0xFF));
                c.drawArc(hole, 20, 125, false, pStroke);
            }
            if (i == 3) {
                // a live status window set into this plate
                c.save();
                c.translate(ox + (float) bx * R * 0.55f, oy + (float) by * R * 0.55f);
                c.rotate((float) Math.toDegrees(bis + rot));
                float lw = R * 0.36f, lh = R * 0.185f;
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (240 * alpha), 0x0A, 0x14, 0x10));
                c.drawRoundRect(-lw / 2, -lh / 2, lw / 2, lh / 2, u * 0.008f, u * 0.008f, p);
                pStroke.setStyle(Paint.Style.STROKE);
                pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0022f));
                pStroke.setColor(Color.argb((int) (220 * alpha), 0x9F, 0xB4, 0xC8));
                c.drawRoundRect(-lw / 2, -lh / 2, lw / 2, lh / 2, u * 0.008f, u * 0.008f, pStroke);
                p.setStyle(Paint.Style.FILL);
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
                p.setTextAlign(Paint.Align.LEFT);
                p.setTextSize(u * 0.020f);
                p.setColor(Color.argb((int) (235 * alpha), 0x7C, 0xF3, 0xD0));
                c.drawText("DOME " + (int) (domeProg * 100) + "%", -lw / 2 + u * 0.012f, -lh * 0.14f, p);
                c.drawText("LOCK " + seated + "/6", -lw / 2 + u * 0.012f, lh * 0.24f, p);
                c.drawText("BAT " + (battPct >= 0 ? battPct + "%" : "--"), -lw / 2 + u * 0.012f, lh * 0.62f, p);
                p.setTypeface(android.graphics.Typeface.DEFAULT);
                c.restore();
            }
            // status LED near the rim
            float lx = ox + (float) bx * R * 0.90f, ly = oy + (float) by * R * 0.90f;
            boolean locked = domeProg > 0.995f;
            if (locked) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (70 * alpha), 0xFF, 0x53, 0x40));
                c.drawCircle(lx, ly, u * 0.020f, p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(locked ? Color.argb((int) (250 * alpha), 0xFF, 0x53, 0x40)
                              : Color.argb((int) (200 * alpha), 0x3A, 0x2A, 0x20));
            c.drawCircle(lx, ly, u * 0.0085f, p);
        }
        // ---------- unification: seams + dome curvature ----------
        if (domeProg > 0.55f) {
            float ua = clamp((domeProg - 0.55f) / 0.45f, 0f, 1f) * e;
            c.save();
            Path disc = new Path();
            disc.addCircle(cx, cy, R * 0.995f, Path.Direction.CW);
            c.clipPath(disc);
            // engraved panel seams (groove + light lip)
            for (int i = 0; i < 6; i++) {
                double a = Math.toRadians(-90 + i * 60);
                float ex3 = cx + (float) Math.cos(a) * R, ey3 = cy + (float) Math.sin(a) * R;
                pStroke.setStyle(Paint.Style.STROKE);
                pStroke.setStrokeWidth(Math.max(1.4f, u * 0.0024f));
                pStroke.setColor(Color.argb((int) (165 * ua), 0x1C, 0x1F, 0x24));
                c.drawLine(cx, cy, ex3, ey3, pStroke);
                pStroke.setStrokeWidth(Math.max(1f, u * 0.0012f));
                pStroke.setColor(Color.argb((int) (110 * ua), 0xFF, 0xFF, 0xFF));
                c.drawLine(cx + u * 0.0028f, cy, ex3 + u * 0.0028f, ey3, pStroke);
            }
            // curvature: lit from the top-left, shaded at the rim
            Shader domeShade = new RadialGradient(cx - R * 0.22f, cy - R * 0.30f, R * 1.25f,
                new int[]{0x2EFFFFFF, 0x00FFFFFF, 0x00000000, 0x59000000},
                new float[]{0f, 0.42f, 0.78f, 1f}, Shader.TileMode.CLAMP);
            p.setStyle(Paint.Style.FILL);
            p.setShader(domeShade);
            p.setAlpha((int) (255 * ua));
            c.drawCircle(cx, cy, R, p);
            p.setShader(null);
            // the room's light, fixed to the SCREEN: the plates travel
            // through this band, they don't carry it — real metal does that
            Shader band = new LinearGradient(cx - R, cy - R * 0.6f, cx + R * 0.4f, cy + R,
                new int[]{0x00FFFFFF, 0x00FFFFFF, 0x30FFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.55f, 0.72f, 0.92f}, Shader.TileMode.CLAMP);
            p.setShader(band);
            c.drawCircle(cx, cy, R, p);
            p.setShader(null);
            p.setAlpha(255);
            c.restore();
        }
        // ---------- the breech cap: rises and twists to lock ----------
        float capP = clamp((domeProg - 0.80f) / 0.20f, 0f, 1f);
        if (capP > 0f) {
            float ce = 1f - (float) Math.pow(1f - capP, 3);
            float cr2 = R * 0.15f * ce;
            c.save();
            c.translate(cx, cy);
            c.rotate(capP * 30f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (240 * e), 0x33, 0x38, 0x3E));
            c.drawCircle(0, 0, cr2, p);
            p.setColor(Color.argb((int) (240 * e), 0x9A, 0xA3, 0xAD));
            c.drawCircle(0, 0, cr2 * 0.82f, p);
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(1.4f, u * 0.0026f));
            pStroke.setColor(Color.argb((int) (230 * e), 0xC7, 0x9A, 0x55));
            for (int b = 0; b < 6; b++) {
                double a = Math.toRadians(b * 60);
                c.drawLine((float) Math.cos(a) * cr2 * 0.52f, (float) Math.sin(a) * cr2 * 0.52f,
                           (float) Math.cos(a) * cr2 * 0.74f, (float) Math.sin(a) * cr2 * 0.74f, pStroke);
            }
            c.drawCircle(0, 0, cr2 * 0.44f, pStroke);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (245 * e), 0xB0, 0x1E, 0x28));
            c.drawCircle(0, 0, cr2 * 0.26f, p);
            p.setColor(Color.argb((int) (160 * e), 0xFF, 0xFF, 0xFF));
            c.drawCircle(-cr2 * 0.08f, -cr2 * 0.10f, cr2 * 0.07f, p);
            c.restore();
        }
        // ---------- the machined bezel (over the plate roots) ----------
        Path ann = new Path();
        ann.addCircle(cx, cy, R * 1.075f, Path.Direction.CW);
        ann.addCircle(cx, cy, R * 0.965f, Path.Direction.CCW);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (165 * ba), 0x22, 0x25, 0x2A));
        c.drawPath(ann, p);
        // drive gears turning in the bezel as the doors travel
        for (int k = 0; k < 6; k++) {
            double a = Math.toRadians(-60 + k * 60);
            drawBrassGear(c, cx + (float) Math.cos(a) * R * 1.02f, cy + (float) Math.sin(a) * R * 1.02f,
                R * 0.052f, domeProg * 330 * (k % 2 == 0 ? 1 : -1) + t * 4, ba);
        }
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(u * 0.0075f);
        pStroke.setColor(Color.argb((int) (235 * ba), 0xC7, 0x9A, 0x55));
        c.drawCircle(cx, cy, R * 1.075f, pStroke);
        pStroke.setColor(Color.argb((int) (200 * ba), 0x6E, 0x5A, 0x30));
        c.drawCircle(cx, cy, R * 0.965f, pStroke);
        // bolts + status lights around the rim
        boolean anim = domeProg > 0.005f && domeProg < 0.995f;
        for (int k = 0; k < 12; k++) {
            double a = Math.toRadians(k * 30 + 15);
            float bxk = cx + (float) Math.cos(a) * R * 1.02f, byk = cy + (float) Math.sin(a) * R * 1.02f;
            if (k % 2 == 0) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (235 * ba), 0x8A, 0x93, 0x9C));
                c.drawCircle(bxk, byk, u * 0.0105f, p);
                p.setColor(Color.argb((int) (235 * ba), 0x2E, 0x32, 0x36));
                c.drawCircle(bxk, byk, u * 0.0045f, p);
            }
        }
        for (int k = 0; k < 6; k++) {
            double a = Math.toRadians(-60 + k * 60);
            float lx2 = cx + (float) Math.cos(a) * R * 1.115f, ly2 = cy + (float) Math.sin(a) * R * 1.115f;
            int lc = anim ? 0xFFB03A
                    : domeProg >= 0.995f ? 0xFF4030 : 0x37E08A;
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (235 * ba), Color.red(lc), Color.green(lc), Color.blue(lc)));
            c.drawCircle(lx2, ly2, u * 0.0088f, p);
        }
        // locking clamps on the sector boundaries: parked swung
        // aside, they swing over the plate edges in the last stretch
        // of closing — and release before the plates move on opening
        float clampP = clamp((domeProg - 0.93f) / 0.07f, 0f, 1f);
        float ce2 = 1f - (float) Math.pow(1f - clampP, 3);
        for (int k = 0; k < 6; k++) {
            double aB = Math.toRadians(-90 + k * 60);
            float bxk2 = cx + (float) Math.cos(aB) * R * 1.02f, byk2 = cy + (float) Math.sin(aB) * R * 1.02f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (240 * ba), 0x2A, 0x2D, 0x31));
            c.drawCircle(bxk2, byk2, u * 0.021f, p);
            double armAng = aB + Math.PI + (1f - ce2) * Math.toRadians(58);
            float ax2 = bxk2 + (float) Math.cos(armAng) * R * 0.145f, ay2 = byk2 + (float) Math.sin(armAng) * R * 0.145f;
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeCap(Paint.Cap.ROUND);
            pStroke.setStrokeWidth(u * 0.016f);
            pStroke.setColor(Color.argb((int) (240 * ba), 0xC7, 0x9A, 0x55));
            c.drawLine(bxk2, byk2, ax2, ay2, pStroke);
            double hookAng = armAng - Math.toRadians(65) * ce2;
            pStroke.setStrokeWidth(u * 0.012f);
            c.drawLine(ax2, ay2, ax2 + (float) Math.cos(hookAng) * R * 0.05f, ay2 + (float) Math.sin(hookAng) * R * 0.05f, pStroke);
            pStroke.setStrokeCap(Paint.Cap.BUTT);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (245 * ba), 0xF0, 0xC0, 0x8A));
            c.drawCircle(bxk2, byk2, u * 0.008f, p);
            p.setColor(Color.argb((int) (245 * ba), 0x8E, 0x1F, 0x2F));
            c.drawCircle(bxk2, byk2, u * 0.0035f, p);
        }
        // dust shaken loose by the slam
        if (lockFxMs > 0 && now - lockFxMs < 750) {
            float dp = (now - lockFxMs) / 750f;
            for (int d = 0; d < 26; d++) {
                float h1 = (d * 137.5f) % 360f, h2 = ((d * 89.3f) % 100f) / 100f;
                double a = Math.toRadians(h1);
                float rr = R * (0.99f + dp * (0.05f + h2 * 0.10f));
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (120 * (1f - dp) * e), 0xC8, 0xB4, 0x90));
                c.drawCircle(cx + (float) Math.cos(a) * rr, cy + (float) Math.sin(a) * rr - dp * dp * R * 0.05f,
                    u * (0.0022f + h2 * 0.0035f), p);
            }
        }
        // the slam: a shockwave off the rim the moment it seats
        if (lockFxMs > 0 && now - lockFxMs < 480) {
            float lp = (now - lockFxMs) / 480f;
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(u * 0.006f * (1f - lp) + 1f);
            pStroke.setColor(Color.argb((int) (170 * (1f - lp) * e), 0xF0, 0xC0, 0x8A));
            c.drawCircle(cx, cy, R * (1.06f + lp * 0.30f), pStroke);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (36 * (1f - lp) * e), 0xFF, 0xFF, 0xFF));
            c.drawCircle(cx, cy, R, p);
        }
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

    // ---------------- flip clock (v0.3) ----------------
    /** Jeff (v0.19): the circled space right of the flywheel becomes
     *  a vertical TRANSISTOR battery gauge — glass body, metal collar,
     *  three pins below — filled with animated steampunk fluid: the
     *  level is the phone's real battery %, the surface sloshes,
     *  bubbles rise through it, and steam wisps off the vent (faster
     *  while charging). Engraved tick marks and a brass % plate. */
    private void drawBatteryTube(Canvas c) {
        if (battPct < 0) return;
        long now = SystemClock.uptimeMillis();
        float cx = W * 0.905f;
        float top = H * 0.700f, bot = H * 0.852f;
        float w = u * 0.092f, hw = w / 2f;
        float glassTop = top + w * 0.42f;
        // Jeff (v0.19.2): copper connections into the background —
        // board traces out of the top cap and the collar, each ending
        // in a solder pad with a via, like the part is wired in.
        float[][] traces = {
            {cx + hw * 1.05f, glassTop + w * 0.05f, W * 0.972f, glassTop + w * 0.05f, W * 0.972f, H * 0.800f},
            {cx - hw * 1.12f, bot + w * 0.26f, W * 0.818f, bot + w * 0.26f, W * 0.818f, H * 0.872f},
            {cx, bot + w * 0.52f + w * 0.34f, cx, H * 0.912f, W * 0.845f, H * 0.912f},
        };
        for (float[] tr : traces) {
            Path tp = new Path();
            tp.moveTo(tr[0], tr[1]); tp.lineTo(tr[2], tr[3]); tp.lineTo(tr[4], tr[5]);
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(u * 0.0095f); pStroke.setColor(0xFF2A1608);
            c.drawPath(tp, pStroke);
            pStroke.setStrokeWidth(u * 0.0058f); pStroke.setColor(0xFFC47E4A);
            c.drawPath(tp, pStroke);
            pStroke.setStrokeWidth(u * 0.0018f); pStroke.setColor(0xFFF0C08A);
            c.drawPath(tp, pStroke);
            p.setStyle(Paint.Style.FILL); p.setColor(0xFFC47E4A);
            c.drawCircle(tr[4], tr[5], u * 0.0095f, p);
            p.setColor(0xFF2A1608);
            c.drawCircle(tr[4], tr[5], u * 0.0042f, p);
        }
        for (int i = 0; i < 3; i++) {
            float ph = ((now * (battCharging ? 0.00022f : 0.00011f)) + i * 0.37f) % 1f;
            float sx = cx + (float) Math.sin(ph * 9f + i * 2.1f) * w * 0.16f;
            float sy = top - w * 0.17f - ph * u * 0.070f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (52 * (1f - ph)), 0xE8, 0xEC, 0xF0));
            c.drawCircle(sx, sy, w * (0.10f + ph * 0.20f), p);
        }
        p.setStyle(Paint.Style.FILL); p.setColor(0xFF8A6D3B);
        c.drawRoundRect(cx - w * 0.10f, top - w * 0.10f, cx + w * 0.10f, top + w * 0.10f, w * 0.05f, w * 0.05f, p);
        Path glass = new Path();
        glass.moveTo(cx - hw, bot);
        glass.lineTo(cx - hw, glassTop);
        glass.quadTo(cx - hw, top, cx, top);
        glass.quadTo(cx + hw, top, cx + hw, glassTop);
        glass.lineTo(cx + hw, bot);
        glass.close();
        // cast shadow on the plate (two soft steps)
        c.save();
        c.translate(w * 0.13f, w * 0.17f);
        p.setColor(0x30000000);
        c.drawPath(glass, p);
        c.translate(w * 0.10f, w * 0.12f);
        p.setColor(0x22000000);
        c.drawPath(glass, p);
        c.restore();
        // cylindrical glass: dark edges, a bright column left of centre,
        // a dimmer rim light at the right edge
        Shader gsh = new LinearGradient(cx - hw, 0, cx + hw, 0,
            new int[]{0x66101A24, 0x3A3E4E5E, 0x7AEAF6FF, 0x2E36444F, 0x59505E6B, 0x66101A24},
            new float[]{0f, 0.16f, 0.36f, 0.62f, 0.88f, 1f}, Shader.TileMode.CLAMP);
        p.setShader(gsh);
        c.drawPath(glass, p);
        p.setShader(null);
        float innerBot = bot - w * 0.06f, innerTop = top + w * 0.16f;
        float fh = (innerBot - innerTop) * (battPct / 100f);
        float fTop = innerBot - fh;
        c.save();
        c.clipPath(glass);
        // Jeff v0.30: neon blue normally, bright green at full charge,
        // red under 10%, orange in power saver — all highlighter-bright
        int fCol, fDeep;
        if (battSaver)       { fCol = 0xFFFFA62B; fDeep = 0xFFB85C00; }
        else if (battPct <= 10)  { fCol = 0xFFFF4545; fDeep = 0xFFA31212; }
        else if (battPct >= 100) { fCol = 0xFF4DFF88; fDeep = 0xFF0E9A44; }
        else                     { fCol = 0xFF33C4FF; fDeep = 0xFF0B5FA5; }
        Shader fsh = new LinearGradient(0, fTop, 0, innerBot,
            new int[]{fCol, fDeep}, new float[]{0f, 1f}, Shader.TileMode.CLAMP);
        p.setShader(fsh);
        Path fluid = new Path();
        fluid.moveTo(cx - hw, innerBot);
        fluid.lineTo(cx - hw, fTop);
        for (float x = -hw; x <= hw; x += w * 0.1f)
            fluid.lineTo(cx + x, fTop + (float) Math.sin(x * 0.11f + now * 0.004f) * w * 0.045f);
        fluid.lineTo(cx + hw, innerBot);
        fluid.close();
        c.drawPath(fluid, p);
        p.setShader(null);
        // lit up: a halo stroke in the fluid colour + a hot core column
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(u * 0.011f);
        pStroke.setColor(Color.argb(70, Color.red(fCol), Color.green(fCol), Color.blue(fCol)));
        c.drawPath(fluid, pStroke);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(120, Math.min(255, Color.red(fCol) + 140),
            Math.min(255, Color.green(fCol) + 140), Math.min(255, Color.blue(fCol) + 140)));
        if (fh > w * 0.05f)
            c.drawRoundRect(cx - hw * 0.22f, fTop + w * 0.03f, cx + hw * 0.02f, innerBot - w * 0.03f, w * 0.06f, w * 0.06f, p);
        float bubSpd = battCharging ? 0.055f : 0.028f;
        for (int i = 0; i < 8; i++) {
            float seed = i * 41.7f;
            float by = innerBot - ((seed * 7f + now * bubSpd * (0.6f + (i % 3) * 0.3f)) % Math.max(1f, fh));
            float bx = cx + (float) Math.sin(seed + now * 0.0011f + i) * hw * 0.55f;
            p.setColor(Color.argb(120, 0xFF, 0xFF, 0xFF));
            c.drawCircle(bx, by, w * (0.028f + (i % 3) * 0.014f), p);
        }
        // cylindrical shading over the fluid: shadowed edges, lit column
        Shader cyl = new LinearGradient(cx - hw, 0, cx + hw, 0,
            new int[]{0x59000000, 0x00000000, 0x22FFFFFF, 0x00000000, 0x66000000},
            new float[]{0f, 0.24f, 0.40f, 0.62f, 1f}, Shader.TileMode.CLAMP);
        p.setShader(cyl);
        c.drawRect(cx - hw, top, cx + hw, bot, p);
        p.setShader(null);
        // inner shadow pooled under the dome
        Shader ish = new LinearGradient(0, top, 0, top + w * 0.55f,
            new int[]{0x70000000, 0x00000000}, new float[]{0f, 1f}, Shader.TileMode.CLAMP);
        p.setShader(ish);
        c.drawRect(cx - hw, top, cx + hw, top + w * 0.55f, p);
        p.setShader(null);
        // specular streaks: main column + a thin rim light on the right
        p.setColor(0x4DFFFFFF);
        c.drawRoundRect(cx - hw * 0.60f, top + w * 0.20f, cx - hw * 0.34f, bot - w * 0.16f, w * 0.07f, w * 0.07f, p);
        p.setColor(0x38FFFFFF);
        c.drawRoundRect(cx + hw * 0.52f, top + w * 0.30f, cx + hw * 0.64f, bot - w * 0.30f, w * 0.05f, w * 0.05f, p);
        c.restore();
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1.6f, u * 0.0022f));
        pStroke.setColor(0xC8CFE0EA);
        c.drawPath(glass, pStroke);
        // Jeff (v0.19.2): COPPER CAPS on both ends, shaped to the glass —
        // a dome cap wrapping the top curve and a matching foot cap.
        Shader capSh = new LinearGradient(0, top - w * 0.08f, 0, glassTop + w * 0.14f,
            new int[]{0xFFF7CD9E, 0xFFCE7F47, 0xFF8A4B26}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        Path capT = new Path();
        capT.moveTo(cx - hw * 1.10f, glassTop + w * 0.14f);
        capT.lineTo(cx - hw * 1.10f, glassTop);
        capT.quadTo(cx - hw * 1.10f, top - w * 0.08f, cx, top - w * 0.08f);
        capT.quadTo(cx + hw * 1.10f, top - w * 0.08f, cx + hw * 1.10f, glassTop);
        capT.lineTo(cx + hw * 1.10f, glassTop + w * 0.14f);
        capT.close();
        p.setStyle(Paint.Style.FILL); p.setShader(capSh);
        c.drawPath(capT, p);
        p.setShader(null);
        pStroke.setColor(0xFF2A1408);
        pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0018f));
        c.drawPath(capT, pStroke);
        pStroke.setColor(0xFFFFE3C2);
        c.drawLine(cx - hw * 1.02f, glassTop + w * 0.10f, cx + hw * 1.02f, glassTop + w * 0.10f, pStroke);
        // vent chimney on the cap (the steam's way out)
        p.setStyle(Paint.Style.FILL); p.setColor(0xFF8A4B26);
        c.drawRoundRect(cx - w * 0.09f, top - w * 0.20f, cx + w * 0.09f, top - w * 0.04f, w * 0.04f, w * 0.04f, p);
        pStroke.setColor(0xFF2A1408);
        c.drawRoundRect(cx - w * 0.09f, top - w * 0.20f, cx + w * 0.09f, top - w * 0.04f, w * 0.04f, w * 0.04f, pStroke);
        // foot cap
        Shader capB = new LinearGradient(0, bot - w * 0.12f, 0, bot + w * 0.03f,
            new int[]{0xFF8A4B26, 0xFFCE7F47, 0xFFF2C49B}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        p.setStyle(Paint.Style.FILL); p.setShader(capB);
        c.drawRoundRect(cx - hw * 1.10f, bot - w * 0.12f, cx + hw * 1.10f, bot + w * 0.03f, w * 0.06f, w * 0.06f, p);
        p.setShader(null);
        pStroke.setColor(0xFF2A1408);
        c.drawRoundRect(cx - hw * 1.10f, bot - w * 0.12f, cx + hw * 1.10f, bot + w * 0.03f, w * 0.06f, w * 0.06f, pStroke);
        pStroke.setColor(0xFFFFE3C2);
        c.drawLine(cx - hw * 1.02f, bot - w * 0.09f, cx + hw * 1.02f, bot - w * 0.09f, pStroke);
        p.setTextAlign(Paint.Align.LEFT);
        p.setTypeface(android.graphics.Typeface.MONOSPACE);
        p.setTextSize(w * 0.20f);
        for (int q = 0; q <= 4; q++) {
            float ty = innerBot - (innerBot - innerTop) * (q / 4f);
            pStroke.setColor(0x99E8D9A0);
            pStroke.setStrokeWidth(Math.max(1f, u * 0.0014f));
            c.drawLine(cx + hw + w * 0.05f, ty, cx + hw + w * (q % 2 == 0 ? 0.24f : 0.15f), ty, pStroke);
            if (q % 2 == 0) {
                p.setStyle(Paint.Style.FILL); p.setColor(0xFFE8D9A0);
                c.drawText(String.valueOf(q * 25), cx + hw + w * 0.30f, ty + w * 0.07f, p);
            }
        }
        float colH = w * 0.52f;
        p.setStyle(Paint.Style.FILL); p.setColor(0xFF8A6D3B);
        c.drawRoundRect(cx - hw * 1.12f, bot, cx + hw * 1.12f, bot + colH, w * 0.08f, w * 0.08f, p);
        p.setColor(0xFFC79A55);
        c.drawRoundRect(cx - hw * 1.12f, bot, cx + hw * 1.12f, bot + colH * 0.30f, w * 0.08f, w * 0.08f, p);
        pStroke.setColor(0xFF2A1A08);
        pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0018f));
        c.drawRoundRect(cx - hw * 1.12f, bot, cx + hw * 1.12f, bot + colH, w * 0.08f, w * 0.08f, pStroke);
        p.setStyle(Paint.Style.FILL); p.setColor(0xFF241503);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        p.setTextSize(colH * 0.52f);
        Paint.FontMetrics fm2 = p.getFontMetrics();
        c.drawText(battPct + "%", cx, bot + colH / 2f - (fm2.ascent + fm2.descent) / 2f, p);
        pStroke.setColor(0xFFD9B878);
        pStroke.setStrokeWidth(Math.max(2f, u * 0.0032f));
        float pinTop = bot + colH, pinBot = pinTop + w * 0.34f;
        for (int i = -1; i <= 1; i++) {
            float px = cx + i * hw * 0.62f;
            c.drawLine(px, pinTop, px + i * hw * 0.18f, pinBot, pStroke);
            p.setStyle(Paint.Style.FILL); p.setColor(0xFFD9B878);
            c.drawCircle(px + i * hw * 0.18f, pinBot, u * 0.004f, p);
        }
        if (battCharging) {
            p.setStyle(Paint.Style.FILL); p.setColor(0xFFFFD76A);
            p.setTextSize(w * 0.30f);
            c.drawText("\u26A1", cx, top - w * 0.30f, p);
        }
        p.setTextAlign(Paint.Align.LEFT);
    }

    private void drawFlipClock(Canvas c) {
        Calendar cal = Calendar.getInstance();
        int hour24 = cal.get(Calendar.HOUR_OF_DAY);
        int min = cal.get(Calendar.MINUTE);
        int h12 = hour24 % 12;
        if (h12 == 0) h12 = 12;
        int[] digs = {h12 / 10, h12 % 10, min / 10, min % 10};
        long nowMs = SystemClock.uptimeMillis();
        for (int i = 0; i < 4; i++) {
            if (flipCur[i] != digs[i]) {
                if (flipCur[i] < 0) {
                    flipCur[i] = digs[i]; flipPrev[i] = digs[i];
                } else {
                    flipPrev[i] = flipCur[i]; flipCur[i] = digs[i]; flipStart[i] = nowMs;
                }
            }
        }
        float totalW = 4 * cardW + 3 * cardGap + colonW + cardGap + pmW;
        float x0 = clkCx - totalW / 2f + shiftX(0.80f);
        float y0 = clkTop + shiftY(0.80f);
        float cy = y0 + cardH / 2f;
        // digit slots
        float[] slotCx = new float[4];
        slotCx[0] = x0 + cardW / 2f;
        slotCx[1] = slotCx[0] + cardW / 2f + cardGap + cardW / 2f;
        float colonCx = slotCx[1] + cardW / 2f + cardGap + colonW / 2f;
        slotCx[2] = colonCx + colonW / 2f + cardGap + cardW / 2f;
        slotCx[3] = slotCx[2] + cardW + cardGap;
        for (int i = 0; i < 4; i++) drawFlipDigit(c, i, slotCx[i], cy, nowMs);
        // colon: two brass dots, breathing once per second
        p.setStyle(Paint.Style.FILL);
        int alpha = (int) (140 + 115 * (0.5f + 0.5f * Math.sin(SystemClock.uptimeMillis() / 500.0)));
        p.setColor(Color.argb(alpha, 0xFF, 0xD9, 0xA0));
        c.drawCircle(colonCx, cy - cardH * 0.20f, cardW * 0.055f, p);
        c.drawCircle(colonCx, cy + cardH * 0.20f, cardW * 0.055f, p);
        // AM / PM mini panel
        float pmCx = slotCx[3] + cardW / 2f + cardGap + pmW / 2f;
        float pmH = cardH * 0.52f;
        Shader pmFace = new LinearGradient(0, cy - pmH / 2f, 0, cy + pmH / 2f,
            new int[]{0xFFFFE9C4, 0xFFF0B27F, 0xFF9C5A30, 0xFFD99A63, 0xFFF7CD9E},
            new float[]{0f, 0.38f, 0.52f, 0.66f, 1f}, Shader.TileMode.CLAMP);
        p.setShader(pmFace);
        c.drawRoundRect(pmCx - pmW / 2f, cy - pmH / 2f, pmCx + pmW / 2f, cy + pmH / 2f, u * 0.010f, u * 0.010f, p);
        p.setShader(null);
        pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0016f));
        pStroke.setColor(0x8C2A1408);
        c.drawRoundRect(pmCx - pmW / 2f, cy - pmH / 2f, pmCx + pmW / 2f, cy + pmH / 2f, u * 0.010f, u * 0.010f, pStroke);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(pmH * 0.42f);
        p.setColor(0xFFEFD08A);
        Paint.FontMetrics fm = p.getFontMetrics();
        c.drawText(hour24 < 12 ? "AM" : "PM", pmCx, cy - (fm.ascent + fm.descent) / 2f, p);
        p.setTextAlign(Paint.Align.LEFT);
    }

    /** Jeff (v0.18): the date tiles move to the open space at the
     *  bottom of the screen — weekday | month | day, centred. */
    private void drawDateTiles(Canvas c) {
        Calendar cal = Calendar.getInstance();
        String[] dowNames = {"SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"};
        String dow = dowNames[cal.get(Calendar.DAY_OF_WEEK) - 1];
        String mon = String.format("%02d", cal.get(Calendar.MONTH) + 1);
        String day = String.format("%02d", cal.get(Calendar.DAY_OF_MONTH));
        float mH = cardH * 0.42f, mGap = cardGap * 0.6f;
        float wDow = cardW * 1.02f, wNum = cardW * 0.56f;
        float rowW = wDow + wNum + wNum + 2 * mGap;
        float mCy = H * 0.945f;
        // Jeff (v0.18.1): right-aligned — the stack's right edge sits
        // ~20px off the screen edge (36px inset incl. the stack step)
        float mx = W - rowW - u * 0.033f;
        drawMiniTile(c, mx + wDow / 2f, mCy, wDow, mH, dow); mx += wDow + mGap;
        drawMiniTile(c, mx + wNum / 2f, mCy, wNum, mH, mon); mx += wNum + mGap;
        drawMiniTile(c, mx + wNum / 2f, mCy, wNum, mH, day);
    }

    /** A small static copper tile (date readouts) — same face as
     *  the flip tiles, with the center seam, no animation. */
    private void drawMiniTile(Canvas c, float cx, float cy, float w, float h, String text) {
        p.setStyle(Paint.Style.FILL); p.setColor(0xA6000000);
        c.drawRoundRect(cx - w / 2f, cy - h / 2f + h * 0.10f, cx + w / 2f, cy + h / 2f + h * 0.10f, w * 0.10f, w * 0.10f, p);
        // Jeff (v0.18): the same 5-high stack as the time tiles
        ensureTilePrefs();
        int[] TD = TILE_THEMES[tileDate];
        for (int k = 4; k >= 1; k--) {
            float ox = k * w * 0.020f, oy = k * h * 0.055f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(k % 2 == 0 ? TD[6] : TD[7]);
            c.drawRoundRect(cx - w / 2f + ox, cy - h / 2f + oy, cx + w / 2f + ox, cy + h / 2f + oy, w * 0.10f, w * 0.10f, p);
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(1f, h * 0.022f));
            pStroke.setColor(TD[8]);
            c.drawRoundRect(cx - w / 2f + ox, cy - h / 2f + oy, cx + w / 2f + ox, cy + h / 2f + oy, w * 0.10f, w * 0.10f, pStroke);
            pStroke.setColor(TD[9]);
            c.drawLine(cx - w / 2f + ox + w * 0.10f, cy + h / 2f + oy - h * 0.02f,
                       cx + w / 2f + ox - w * 0.10f, cy + h / 2f + oy - h * 0.02f, pStroke);
        }
        Shader face = new LinearGradient(0, cy - h / 2f, 0, cy + h / 2f,
            new int[]{TD[0], TD[1], TD[2], TD[3], TD[4], TD[5]},
            new float[]{0f, 0.30f, 0.46f, 0.54f, 0.68f, 1f}, Shader.TileMode.CLAMP);
        p.setShader(face);
        c.drawRoundRect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f, w * 0.10f, w * 0.10f, p);
        p.setShader(null);
        // the shine: a bright diagonal sweep across the top half
        c.save();
        Path mclip = new Path();
        mclip.addRoundRect(new android.graphics.RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f), w * 0.10f, w * 0.10f, Path.Direction.CW);
        c.clipPath(mclip);
        Shader shine = new LinearGradient(cx - w / 2f, cy - h / 2f, cx + w * 0.2f, cy + h * 0.3f,
            new int[]{0xBFFFFFFF, 0x00FFFFFF}, new float[]{0f, 1f}, Shader.TileMode.CLAMP);
        p.setShader(shine);
        c.drawRect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f, p);
        p.setShader(null);
        c.restore();
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1f, h * 0.03f));
        pStroke.setColor((TD[8] & 0x00FFFFFF) | 0xE6000000);
        c.drawLine(cx - w / 2f, cy, cx + w / 2f, cy, pStroke);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(h * 0.52f);
        Paint.FontMetrics fm2 = p.getFontMetrics();
        p.setColor(TD[10]);
        c.drawText(text, cx, cy - (fm2.ascent + fm2.descent) / 2f + h * 0.035f, p);
        p.setColor(TD[11]);
        c.drawText(text, cx, cy - (fm2.ascent + fm2.descent) / 2f, p);
        p.setTextAlign(Paint.Align.LEFT);
    }

    private void drawFlipDigit(Canvas c, int slot, float cx, float cy, long nowMs) {
        float elapsed = (nowMs - flipStart[slot]) / 360f;
        boolean anim = flipCur[slot] != flipPrev[slot] && elapsed < 1f;
        float q = anim ? elapsed : 1f;
        // card shadow
        p.setStyle(Paint.Style.FILL); p.setColor(0xA6000000);
        c.drawRoundRect(cx - cardW / 2f, cy - cardH / 2f + cardH * 0.045f, cx + cardW / 2f, cy + cardH / 2f + cardH * 0.045f, cardW * 0.08f, cardW * 0.08f, p);
        // Jeff (v0.17): the STACK — four more tiles under the face tile
        // (5 high), each stepped down-right with its own lit edge, so
        // the digit reads as a physical deck of copper cards.
        ensureTilePrefs();
        int[] TT = TILE_THEMES[tileTime];
        for (int k = 4; k >= 1; k--) {
            float ox = k * cardW * 0.014f, oy = k * cardH * 0.020f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(k % 2 == 0 ? TT[6] : TT[7]);
            c.drawRoundRect(cx - cardW / 2f + ox, cy - cardH / 2f + oy, cx + cardW / 2f + ox, cy + cardH / 2f + oy, cardW * 0.08f, cardW * 0.08f, p);
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(1f, cardH * 0.008f));
            pStroke.setColor(TT[8]);
            c.drawRoundRect(cx - cardW / 2f + ox, cy - cardH / 2f + oy, cx + cardW / 2f + ox, cy + cardH / 2f + oy, cardW * 0.08f, cardW * 0.08f, pStroke);
            pStroke.setColor(TT[9]);
            c.drawLine(cx - cardW / 2f + ox + cardW * 0.08f, cy + cardH / 2f + oy - cardH * 0.006f,
                       cx + cardW / 2f + ox - cardW * 0.08f, cy + cardH / 2f + oy - cardH * 0.006f, pStroke);
        }
        // base halves: NEW top revealed, OLD bottom still in place
        drawHalf(c, cx, cy, flipCur[slot], true, 1f, 0f);
        drawHalf(c, cx, cy, anim ? flipPrev[slot] : flipCur[slot], false, 1f, 0f);
        // the moving flap
        if (anim && q < 0.5f) {
            drawHalf(c, cx, cy, flipPrev[slot], true, 1f - 2f * q, q * 0.9f);
        } else if (anim) {
            drawHalf(c, cx, cy, flipCur[slot], false, 2f * q - 1f, (1f - q) * 0.8f);
        }
        // center seam + hinge pins
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1.5f, cardH * 0.012f));
        pStroke.setColor(0xE6000000);
        c.drawLine(cx - cardW / 2f, cy, cx + cardW / 2f, cy, pStroke);
        p.setStyle(Paint.Style.FILL); p.setColor(0xFF3A2412);
        c.drawCircle(cx - cardW / 2f + cardW * 0.045f, cy, cardW * 0.032f, p);
        c.drawCircle(cx + cardW / 2f - cardW * 0.045f, cy, cardW * 0.032f, p);
        p.setColor(0xCCFFE9C9);
        c.drawCircle(cx - cardW / 2f + cardW * 0.038f, cy - cardW * 0.010f, cardW * 0.011f, p);
        c.drawCircle(cx + cardW / 2f - cardW * 0.052f, cy - cardW * 0.010f, cardW * 0.011f, p);
    }

    /** One half of a split-flap card. sy folds the half toward the
     *  center seam (hinge); shade darkens a folding flap. */
    private void drawHalf(Canvas c, float cx, float cy, int digit, boolean top, float sy, float shade) {
        if (sy <= 0.001f) return;
        float l = cx - cardW / 2f, r = cx + cardW / 2f;
        float t = cy - cardH / 2f, b = cy + cardH / 2f;
        c.save();
        if (top) c.clipRect(l, t, r, cy); else c.clipRect(l, cy, r, b);
        c.translate(cx, cy);
        c.scale(1f, sy);
        c.translate(-cx, -cy);
        // Jeff (v0.14): COPPER tiles — warm metal with a bright
        // shine band rolling through the middle stops.
        ensureTilePrefs();
        int[] TT = TILE_THEMES[tileTime];
        Shader face = new LinearGradient(0, t, 0, b,
            new int[]{TT[0], TT[1], TT[2], TT[3], TT[4], TT[5]},
            new float[]{0f, 0.30f, 0.46f, 0.54f, 0.68f, 1f}, Shader.TileMode.CLAMP);
        p.setShader(face); p.setStyle(Paint.Style.FILL);
        c.drawRoundRect(l, t, r, b, cardW * 0.08f, cardW * 0.08f, p);
        p.setShader(null);
        p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(cardH * 0.74f);
        Paint.FontMetrics fm = p.getFontMetrics();
        p.setColor(TT[10]); // engraved: light lip below, dark face above
        c.drawText(String.valueOf(digit), cx, cy - (fm.ascent + fm.descent) / 2f + cardH * 0.014f, p);
        p.setColor(TT[11]);
        c.drawText(String.valueOf(digit), cx, cy - (fm.ascent + fm.descent) / 2f, p);
        if (shade > 0.01f) {
            p.setColor(Color.argb((int) (shade * 200), 0, 0, 0));
            c.drawRect(l, t, r, b, p);
        }
        c.restore();
        p.setTextAlign(Paint.Align.LEFT);
    }


    private static int darken(int col, float f) {
        return Color.rgb((int) (Color.red(col) * f), (int) (Color.green(col) * f), (int) (Color.blue(col) * f));
    }

    // ================= HOME UI (v0.4) =================
    // Triple-tap wakes it: a cinematic neon ring in the spirit of
    // Jeff's reference art — counter-rotating segment rings, a
    // glowing core with the time, and ICON-ONLY pods riding the
    // ring for the phone's real essentials (resolved from what's
    // actually installed; a slot that resolves to nothing is not
    // shown). The grid pod opens every launchable app on the phone.
    // Hub membership (v0.7): an ordered, persistent key list.
    // Semantic keys resolve live; "pkg:<package>" keys are apps Jeff
    // added himself. Anything that stops resolving drops out quietly.
    private static final String[] DEFAULT_KEYS_V2 = {
        "pkg:com.google.android.youtube", "calendar", "clock", "calculator", "contacts",
        "pkg:com.whatsapp", "pkg:com.facebook.katana", "pkg:com.instagram.android",
        "pkg:com.spotify.music", "files"};
    private static final String[] DEFAULT_ORDER = {
        "apps", "phone", "messages", "camera", "browser", "pkg:com.google.android.youtube",
        "gallery", "email", "maps", "music", "pkg:com.spotify.music", "pkg:com.whatsapp",
        "pkg:com.instagram.android", "pkg:com.facebook.katana", "calendar", "clock",
        "calculator", "contacts", "files", "settings", "store"};

    private android.content.SharedPreferences prefs() {
        return getContext().getSharedPreferences("gearworks", Context.MODE_PRIVATE);
    }

    private void persistKeys(java.util.List<String> keys) {
        StringBuilder sb = new StringBuilder();
        for (String k : keys) {
            if (sb.length() > 0) sb.append(',');
            sb.append(k);
        }
        prefs().edit().putString("hud_slots", sb.toString()).apply();
    }

    private void persistSlots() {
        java.util.List<String> keys = new ArrayList<>();
        for (Slot s : slots) keys.add(s.key);
        persistKeys(keys);
    }

    private void buildSlots() {
        if (slotsBuilt) return;
        slotsBuilt = true;
        android.content.SharedPreferences sp = prefs();
        java.util.List<String> keys = new ArrayList<>();
        String saved = sp.getString("hud_slots", null);
        if (saved != null && !saved.isEmpty()) {
            keys.addAll(java.util.Arrays.asList(saved.split(",")));
            if (sp.getInt("hud_defaults_v", 1) < 2) {
                for (String k : DEFAULT_KEYS_V2) if (!keys.contains(k)) keys.add(k);
                sp.edit().putInt("hud_defaults_v", 2).apply();
                persistKeys(keys);
            }
        } else {
            keys.addAll(java.util.Arrays.asList(DEFAULT_ORDER));
            sp.edit().putInt("hud_defaults_v", 2).apply();
            persistKeys(keys);
        }
        slots.clear();
        for (String k : keys) addKeySlot(k);
        boolean hasApps = false;
        for (Slot s : slots) if (s.isApps) hasApps = true;
        if (!hasApps) {
            Slot a = new Slot();
            a.key = "apps"; a.isApps = true; a.locked = true;
            slots.add(0, a);
        }
        addSlot.key = "+";
        addSlot.isAdd = true;
    }

    private void addKeySlot(String key) {
        PackageManager pm = getContext().getPackageManager();
        if (key.equals("apps")) {
            Slot a = new Slot();
            a.key = key; a.isApps = true; a.locked = true;
            slots.add(a);
            return;
        }
        if (key.startsWith("pkg:")) {
            String pkg = key.substring(4);
            try {
                Intent li = pm.getLaunchIntentForPackage(pkg);
                if (li == null) return;
                Slot sl = new Slot();
                sl.key = key;
                sl.bmp = drawableToBitmap(pm.getApplicationIcon(pkg));
                sl.launch = li;
                slots.add(sl);
            } catch (Exception ignored) { }
            return;
        }
        switch (key) {
            case "phone": addIntentSlot(pm, key, new Intent(Intent.ACTION_DIAL)); break;
            case "messages": addCatSlot(pm, key, Intent.CATEGORY_APP_MESSAGING); break;
            case "camera": addIntentSlot(pm, key, new Intent(MediaStore.ACTION_IMAGE_CAPTURE)); break;
            case "browser": addCatSlot(pm, key, Intent.CATEGORY_APP_BROWSER); break;
            case "gallery": addCatSlot(pm, key, Intent.CATEGORY_APP_GALLERY); break;
            case "email": addCatSlot(pm, key, Intent.CATEGORY_APP_EMAIL); break;
            case "maps": addCatSlot(pm, key, Intent.CATEGORY_APP_MAPS); break;
            case "music": addCatSlot(pm, key, Intent.CATEGORY_APP_MUSIC); break;
            case "calendar": addCatSlot(pm, key, Intent.CATEGORY_APP_CALENDAR); break;
            case "calculator": addCatSlot(pm, key, Intent.CATEGORY_APP_CALCULATOR); break;
            case "contacts": addCatSlot(pm, key, Intent.CATEGORY_APP_CONTACTS); break;
            case "clock": addIntentSlot(pm, key, new Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)); break;
            case "settings":
                try {
                    Intent s = new Intent(Settings.ACTION_SETTINGS);
                    ResolveInfo ri = pm.resolveActivity(s, 0);
                    if (ri != null) {
                        Slot sl = new Slot();
                        sl.key = key; sl.bmp = iconBitmap(pm, ri); sl.launch = s;
                        slots.add(sl);
                    }
                } catch (Exception ignored) { }
                break;
            case "store":
                try {
                    Intent st = pm.getLaunchIntentForPackage("com.android.vending");
                    if (st != null) {
                        Slot sl = new Slot();
                        sl.key = key;
                        sl.bmp = drawableToBitmap(pm.getApplicationIcon("com.android.vending"));
                        sl.launch = st;
                        slots.add(sl);
                    }
                } catch (Exception ignored) { }
                break;
            case "files":
                for (String cand : new String[]{"com.google.android.documentsui", "com.android.documentsui"}) {
                    try {
                        Intent li = pm.getLaunchIntentForPackage(cand);
                        if (li != null) {
                            Slot sl = new Slot();
                            sl.key = key;
                            sl.bmp = drawableToBitmap(pm.getApplicationIcon(cand));
                            sl.launch = li;
                            slots.add(sl);
                            break;
                        }
                    } catch (Exception ignored) { }
                }
                break;
            default: break;
        }
    }

    private Bitmap iconBitmap(PackageManager pm, ResolveInfo ri) {
        try { return drawableToBitmap(ri.loadIcon(pm)); } catch (Exception e) { return null; }
    }

    private Bitmap drawableToBitmap(Drawable d) {
        if (d == null) return null;
        int sz = Math.max(48, (int) (u * 0.12f));
        Bitmap b = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        d.setBounds(0, 0, sz, sz);
        d.draw(cv);
        return b;
    }

    private void addIntentSlot(PackageManager pm, String key, Intent q) {
        try {
            ResolveInfo ri = pm.resolveActivity(q, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri == null) return;
            Slot sl = new Slot();
            sl.key = key;
            sl.bmp = iconBitmap(pm, ri);
            Intent li = pm.getLaunchIntentForPackage(ri.activityInfo.packageName);
            sl.launch = li != null ? li : q;
            slots.add(sl);
        } catch (Exception ignored) { }
    }

    private void addCatSlot(PackageManager pm, String key, String cat) {
        Intent q = new Intent(Intent.ACTION_MAIN);
        q.addCategory(cat);
        addIntentSlot(pm, key, q);
    }

    // v0.60: a drawn icon for each data-display tile — coloured
    // ring on dark glass, a simple glyph per display
    private Bitmap makeTileIcon(int rgb, int glyph) {
        int S = 168;
        Bitmap b = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setStyle(Paint.Style.FILL);
        tp.setColor(0xFF101820);
        cv.drawRoundRect(6, 6, S - 6, S - 6, 30, 30, tp);
        tp.setStyle(Paint.Style.STROKE);
        tp.setStrokeWidth(7);
        tp.setColor(rgb);
        cv.drawRoundRect(6, 6, S - 6, S - 6, 30, 30, tp);
        tp.setColor(rgb);
        float cx = S / 2f, cy = S / 2f;
        switch (glyph) {
            case 0: // battery
                tp.setStyle(Paint.Style.STROKE); tp.setStrokeWidth(8);
                cv.drawRect(cx - 44, cy - 26, cx + 34, cy + 26, tp);
                tp.setStyle(Paint.Style.FILL);
                cv.drawRect(cx + 36, cy - 12, cx + 48, cy + 12, tp);
                cv.drawRect(cx - 36, cy - 18, cx + 8, cy + 18, tp);
                break;
            case 1: // wifi arcs
                tp.setStyle(Paint.Style.STROKE); tp.setStrokeWidth(9);
                tp.setStrokeCap(Paint.Cap.ROUND);
                for (int a = 0; a < 3; a++) {
                    float r = 22 + a * 20;
                    cv.drawArc(cx - r, cy - r + 18, cx + r, cy + r + 18, -125, 70, false, tp);
                }
                tp.setStyle(Paint.Style.FILL);
                cv.drawCircle(cx, cy + 34, 8, tp);
                break;
            case 2: // memory chip
                tp.setStyle(Paint.Style.STROKE); tp.setStrokeWidth(8);
                cv.drawRect(cx - 34, cy - 34, cx + 34, cy + 34, tp);
                cv.drawRect(cx - 15, cy - 15, cx + 15, cy + 15, tp);
                tp.setStrokeWidth(6);
                for (int pI = -1; pI <= 1; pI++) {
                    cv.drawLine(cx + pI * 22, cy - 34, cx + pI * 22, cy - 50, tp);
                    cv.drawLine(cx + pI * 22, cy + 34, cx + pI * 22, cy + 50, tp);
                    cv.drawLine(cx - 34, cy + pI * 22, cx - 50, cy + pI * 22, tp);
                    cv.drawLine(cx + 34, cy + pI * 22, cx + 50, cy + pI * 22, tp);
                }
                break;
            case 3: // disk platter
                tp.setStyle(Paint.Style.STROKE); tp.setStrokeWidth(8);
                cv.drawCircle(cx, cy, 44, tp);
                cv.drawCircle(cx, cy, 26, tp);
                tp.setStyle(Paint.Style.FILL);
                cv.drawCircle(cx, cy, 9, tp);
                break;
            case 4: // sensors crosshair
                tp.setStyle(Paint.Style.STROKE); tp.setStrokeWidth(7);
                cv.drawCircle(cx, cy, 42, tp);
                cv.drawLine(cx - 56, cy, cx - 30, cy, tp);
                cv.drawLine(cx + 30, cy, cx + 56, cy, tp);
                cv.drawLine(cx, cy - 56, cx, cy - 30, tp);
                cv.drawLine(cx, cy + 30, cx, cy + 56, tp);
                tp.setStyle(Paint.Style.FILL);
                cv.drawCircle(cx + 12, cy - 9, 10, tp);
                break;
            default: // sysinfo
                tp.setStyle(Paint.Style.FILL);
                tp.setTextAlign(Paint.Align.CENTER);
                tp.setTypeface(android.graphics.Typeface.MONOSPACE);
                tp.setTextSize(84);
                cv.drawText("i", cx, cy + 30, tp);
                break;
        }
        return b;
    }

    private void loadApps() {
        if (appsLoaded) return;
        appsLoaded = true;
        // v0.60: the data displays sit at the TOP of the grid as
        // one-tap tiles — no typing required to find them
        String[][] tiles = {{"BATTERY", "battery"}, {"WIFI", "wifi"}, {"MEMORY", "memory"},
            {"DISK", "disk"}, {"SENSORS", "sensors"}, {"SYSINFO", "sysinfo"}};
        int[] tileCol = {0x7CE88A, 0x2DD4BF, 0xB18CFF, 0xFFC44D, 0xFF9EC6, 0x8AD0FF};
        for (int i = 0; i < tiles.length; i++) {
            AppEntry te = new AppEntry();
            te.label = tiles[i][0];
            te.pkg = "gearworks.win:" + tiles[i][1];
            te.launch = null;
            te.bmp = makeTileIcon(tileCol[i], i);
            appEntries.add(te);
        }
        PackageManager pm = getContext().getPackageManager();
        Intent q = new Intent(Intent.ACTION_MAIN);
        q.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(q, 0);
        java.util.Collections.sort(list, new java.util.Comparator<ResolveInfo>() {
            @Override public int compare(ResolveInfo a, ResolveInfo b) {
                return String.valueOf(a.loadLabel(pm)).compareToIgnoreCase(String.valueOf(b.loadLabel(pm)));
            }
        });
        String self = getContext().getPackageName();
        for (ResolveInfo ri : list) {
            if (ri.activityInfo.packageName.equals(self)) continue;
            Intent li = pm.getLaunchIntentForPackage(ri.activityInfo.packageName);
            if (li == null) continue;
            AppEntry e = new AppEntry();
            e.label = String.valueOf(ri.loadLabel(pm));
            e.bmp = iconBitmap(pm, ri);
            e.launch = li;
            e.pkg = ri.activityInfo.packageName;
            if (e.bmp != null) appEntries.add(e);
        }
    }

    private void drawUi(Canvas c, double t) {
        // v0.62: a fresh deal on every open, then advance the
        // four ball clocks at their dealt speeds (accumulated,
        // so a speed change never makes a ball jump)
        if (uiOpen && !wasUiOpen) randomizeBalls();
        wasUiOpen = uiOpen;
        long nowMs = SystemClock.uptimeMillis();
        if (lastFrameMs == 0) lastFrameMs = nowMs;
        double dt = Math.min(0.05, (nowMs - lastFrameMs) / 1000.0);
        lastFrameMs = nowMs;
        double fxBoost = 1.0 + 0.9 * fxProg;
        clkOuter += dt * mulOuter * fxBoost;
        clkInner += dt * mulInner * fxBoost;
        clkBig += dt * mulBig * fxBoost;
        clkCore += dt * mulCore * fxBoost;
        driftBig += dt * 0.045 * mulBig;
        driftInner += dt * -0.06 * mulInner;
        driftCore += dt * -0.13 * mulCore;
        float target = uiOpen ? 1f : 0f;
        uiProg += (target - uiProg) * 0.16f;
        if (Math.abs(target - uiProg) < 0.002f) uiProg = target;
        if (uiProg <= 0.002f) {
            if (!uiOpen) { hubOpen = false; drawerL = false; drawerR = false; }
            return;
        }
        buildSlots();
        float e = 1f - (float) Math.pow(1f - uiProg, 3); // easeOutCubic
        hubProg += ((hubOpen ? 1f : 0f) - hubProg) * 0.20f;
        termProg += ((termExpanded ? 1f : 0f) - termProg) * 0.16f;
        if (Math.abs((termExpanded ? 1f : 0f) - termProg) < 0.01f) termProg = termExpanded ? 1f : 0f;
        gearFxOff += fxGearBoost * 3.2f;
        fxGearBoost *= 0.965f;
        if (Math.abs((hubOpen ? 1f : 0f) - hubProg) < 0.01f) hubProg = hubOpen ? 1f : 0f;
        drawerProgL += ((drawerL ? 1f : 0f) - drawerProgL) * 0.22f;
        if (Math.abs((drawerL ? 1f : 0f) - drawerProgL) < 0.01f) drawerProgL = drawerL ? 1f : 0f;
        drawerProgR += ((drawerR ? 1f : 0f) - drawerProgR) * 0.22f;
        if (Math.abs((drawerR ? 1f : 0f) - drawerProgR) < 0.01f) drawerProgR = drawerR ? 1f : 0f;
        p.setStyle(Paint.Style.FILL);
        // Jeff (v0.12.2): the hub must not dim the movement out —
        // a whisper of shade (was 165) just to seat the rings.
        p.setColor(Color.argb((int) (26 * e), 2, 6, 12));
        c.drawRect(0, 0, W, H, p);
        if (hubProg > 0.02f) {
            if (hubProg < 0.98f) drawRing(c, e * (1f - hubProg), t);
            drawControlHub(c, e * hubProg, t);
        } else {
            if (widShown && getContext() instanceof MainActivity) {
                ((MainActivity) getContext()).layoutWidgetPanel(0, 0, 0, 0, false);
                widShown = false;
            }
            drawRing(c, e, t);
        }
    }

    /** A steampunk mechanical arm: edge mount, piston, twin brass
     *  bars and an elbow joint, ending in a gripper claw. side -1
     *  reaches in from the left edge, +1 from the right. armOut
     *  0..1 retracts it back into the edge once delivery is done. */
    private void drawMechArm(Canvas c, int side, float y, float attachX, float ea, float armOut) {
        float edgeX = side < 0 ? 0 : W;
        float ax = attachX + side * armOut * W * 0.55f;
        float alpha = ea * (1f - armOut);
        if (alpha <= 0.01f) return;
        if (side < 0 && ax < u * 0.03f) return;
        if (side > 0 && ax > W - u * 0.03f) return;
        int a = (int) (235 * alpha);
        float barDy = u * 0.017f, barH = u * 0.011f;
        // mount plate on the edge
        float mx0 = side < 0 ? 0 : W - u * 0.030f;
        p.setStyle(Paint.Style.FILL); p.setColor(Color.argb(a, 0x4A, 0x32, 0x14));
        c.drawRoundRect(mx0, y - u * 0.052f, mx0 + u * 0.030f, y + u * 0.052f, u * 0.006f, u * 0.006f, p);
        p.setColor(Color.argb(a, 0xF0, 0xC0, 0x8A));
        for (int bIdx = -1; bIdx <= 1; bIdx += 2)
            c.drawCircle(mx0 + u * 0.015f, y + bIdx * u * 0.038f, u * 0.0045f, p);
        // piston cylinder + rod near the edge
        float px0 = side < 0 ? u * 0.030f : W - u * 0.115f;
        p.setColor(Color.argb(a, 0x6E, 0x45, 0x1E));
        c.drawRoundRect(px0, y - u * 0.020f, px0 + u * 0.085f, y + u * 0.020f, u * 0.008f, u * 0.008f, p);
        p.setColor(Color.argb(a, 0xD9, 0xB8, 0x78));
        c.drawRect(px0, y - u * 0.020f, px0 + u * 0.085f, y - u * 0.008f, p);
        // twin brass bars from the mount to the claw
        float bx0 = side < 0 ? u * 0.020f : W - u * 0.020f;
        for (int s = -1; s <= 1; s += 2) {
            float by = y + s * barDy;
            p.setColor(Color.argb(a, 0x8A, 0x5A, 0x24));
            c.drawRect(Math.min(bx0, ax), by - barH / 2f, Math.max(bx0, ax), by + barH / 2f, p);
            p.setColor(Color.argb(a, 0xF7, 0xCD, 0x9E));
            c.drawRect(Math.min(bx0, ax), by - barH / 2f, Math.max(bx0, ax), by - barH * 0.14f, p);
        }
        // elbow joint midway
        float jx = (bx0 + ax) / 2f;
        p.setColor(Color.argb(a, 0x5E, 0x3A, 0x16));
        c.drawCircle(jx, y, u * 0.027f, p);
        p.setColor(Color.argb(a, 0xC7, 0x9A, 0x55));
        c.drawCircle(jx, y, u * 0.019f, p);
        p.setColor(Color.argb(a, 0x8E, 0x1F, 0x2F));
        c.drawCircle(jx, y, u * 0.0075f, p);
        // rivets marching along the bars
        p.setColor(Color.argb(a, 0x2A, 0x16, 0x06));
        float span = Math.abs(ax - bx0);
        int nRiv = Math.max(2, (int) (span / (u * 0.055f)));
        for (int i2 = 1; i2 < nRiv; i2++) {
            float rxv = bx0 + (ax - bx0) * (i2 / (float) nRiv);
            c.drawCircle(rxv, y - barDy, u * 0.0032f, p);
            c.drawCircle(rxv, y + barDy, u * 0.0032f, p);
        }
        // gripper claw at the attach point
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(u * 0.0075f);
        pStroke.setColor(Color.argb(a, 0xC7, 0x9A, 0x55));
        for (int s = -1; s <= 1; s += 2) {
            Path claw = new Path();
            claw.moveTo(ax - side * u * 0.030f, y + s * u * 0.034f);
            claw.lineTo(ax, y + s * u * 0.034f);
            claw.lineTo(ax, y + s * u * 0.014f);
            c.drawPath(claw, pStroke);
        }
    }

    private void drawRing(Canvas c, float e, double t) {
        // v0.50: icon edit arms only from the CENTRE band — the
        // top and bottom strips stay clear for buttons (holding
        // the 8-ball button used to open edit mode too)
        if (touchDown && !dragging && !hubOpen && !longPressFired && downTimeMs > 0
                && eightDownMs == 0
                && downY > H * 0.20f && downY < H * 0.78f
                && domeProg < 0.5f && fxProg < 0.5f && SystemClock.uptimeMillis() - downTimeMs > 550) {
            longPressFired = true;
            editMode = true;
        }
        buildFxRings();
        long fxNow = SystemClock.uptimeMillis();
        float fxDt = lastFxMs == 0 ? 0.016f : Math.min(0.05f, (fxNow - lastFxMs) / 1000f);
        lastFxMs = fxNow;
        tickGov(govSeg1, fxNow, fxDt);
        tickGov(govSeg2, fxNow, fxDt);
        tickGov(govCrown, fxNow, fxDt);
        tickGov(govGear, fxNow, fxDt);
        tickGov(govChase, fxNow, fxDt);
        for (FxRing fr : fxRings) tickGov(fr.gov, fxNow, fxDt);
        editProg += ((editMode ? 1f : 0f) - editProg) * 0.18f;
        if (Math.abs((editMode ? 1f : 0f) - editProg) < 0.01f) editProg = editMode ? 1f : 0f;
        // Jeff (v0.20): DEPLOYMENT — the hub no longer just appears.
        // Mechanical arms carry it in from both sides of the phone:
        // the sun and gears ride in from the LEFT, the rest of the HUD
        // from the RIGHT, then the arms retract into the edges.
        float eUi = 1f - (float) Math.pow(1f - uiProg, 3);
        float slide = 1f - eUi;
        float dxL = -slide * W * 0.92f, dxR = slide * W * 0.92f;
        float armOut = eUi < 0.88f ? 0f : (eUi - 0.88f) / 0.12f;
        float baseCx = W / 2f;
        // v0.11 dropped the hub to the old puck spot; Jeff: too far —
        // v0.11.1 puts it back to basically screen centre, just ~50px
        // below the original spot. ringR stays 0.365u: the gear
        // train's outer teeth (1.36 x ringR) must fit the width.
        float baseCy = H * 0.525f; // Jeff (v0.14.1): hub centre LOCKED to the plate recess centre — the same 0.525h the barrel gear sits on
        ringR = u * 0.365f * (0.78f + 0.22f * e);
        float ea = e; // Jeff v0.34: the 2.7s hologram dip is gone — no flicker
        // depth layers, far to near — each parallaxes against the others
        float gx = baseCx + shiftX(1.25f) + dxR, gy = baseCy + shiftY(1.25f);   // globe
        float rx = baseCx + shiftX(1.70f) + dxR, ry = baseCy + shiftY(1.70f);   // segment rings
        float kx = baseCx + shiftX(2.45f), ky = baseCy + shiftY(2.45f);   // core
        float pcx = baseCx + shiftX(2.95f) + dxR, pcy = baseCy + shiftY(2.95f); // pods
        ringCx = kx; ringCy = ky; // core center, for the tap-to-close test
        float kxR = kx + dxR, kxL = kx + dxL;
        // the arms draw first, behind everything they carry
        if (slide > 0.001f || armOut > 0f) {
            drawMechArm(c, -1, ky, kxL - ringR * 0.68f, ea, armOut);
            drawMechArm(c, 1, ky, kxR + ringR * 1.30f, ea, armOut);
        }

        drawHoloGlobe(c, gx, gy, ringR * 0.66f, ea, t);

        // ---- the ring stack (v0.8): every ring on its own depth plane ----
        float tx = baseCx + shiftX(1.45f) + dxR, ty = baseCy + shiftY(1.45f); // tick crown
        float wx = baseCx + shiftX(1.58f) + dxR, wy = baseCy + shiftY(1.58f); // gear ring
        drawTickCrown(c, tx, ty, ringR * 1.24f, ea, govCrown.ang);
        drawGearTrain(c, wx, wy, ea, t);
        // segmented rings, leaning slightly on their plane
        int[] segCols = {0xFF22D3EE, 0xFFFF8C42, 0xFFB388FF, 0xFF2DD4BF};
        double gp = t % 4.3;
        float glitchX = gp < 0.09 ? (float) Math.sin(t * 240) * u * 0.0045f : 0f;
        c.save();
        c.translate(rx + glitchX, ry);
        c.scale(1f, 0.965f);
        c.translate(-rx, -ry);
        for (int ring = 0; ring < 2; ring++) {
            float rr = ringR * (ring == 0 ? 1.10f : 0.955f);
            double rot = (ring == 0 ? govSeg1.ang : govSeg2.ang) + (1f - e) * 50.0;
            float sw = u * (ring == 0 ? 0.011f : 0.008f);
            RectF oval = new RectF(rx - rr, ry - rr, rx + rr, ry + rr);
            RectF ovalSh = new RectF(oval);
            ovalSh.offset(0, u * 0.0028f);
            pStroke.setStyle(Paint.Style.STROKE);
            for (int k = 0; k < 18; k++) {
                int col = segCols[(k + ring * 2) % segCols.length];
                // bevel/shadow pass: wider, darker, dropped
                pStroke.setStrokeWidth(sw * 1.7f);
                pStroke.setColor(Color.argb((int) (85 * ea), 0, 0, 0));
                c.drawArc(ovalSh, (float) rot + k * 20f, 11f, false, pStroke);
                pStroke.setStrokeWidth(sw);
                pStroke.setColor(Color.argb((int) (195 * ea), Color.red(col), Color.green(col), Color.blue(col)));
                c.drawArc(oval, (float) rot + k * 20f, 11f, false, pStroke);
            }
        }
        c.restore();
        drawFxRings(c, baseCx + dxR, baseCy, ea, t);
        // traveling nodes with arc trails, riding the outer segment ring
        pStroke.setStyle(Paint.Style.STROKE);
        for (int k = 0; k < 3; k++) {
            double na = t * 30 + k * 120;
            RectF oval = new RectF(rx - ringR * 1.10f, ry - ringR * 1.10f, rx + ringR * 1.10f, ry + ringR * 1.10f);
            pStroke.setStrokeWidth(u * 0.011f);
            pStroke.setColor(Color.argb((int) (110 * ea), 0x9B, 0xFA, 0xFF));
            c.drawArc(oval, (float) na - 26f, 22f, false, pStroke);
            float nx = rx + (float) Math.cos(Math.toRadians(na)) * ringR * 1.10f;
            float ny = ry + (float) Math.sin(Math.toRadians(na)) * ringR * 1.10f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (60 * ea), 0x22, 0xD3, 0xEE));
            c.drawCircle(nx, ny, u * 0.016f, p);
            p.setColor(Color.argb((int) (240 * ea), 0xE6, 0xFB, 0xFF));
            c.drawCircle(nx, ny, u * 0.0075f, p);
        }
        // chase lights: a pulse of light running a fine dotted ring
        float hx = baseCx + shiftX(1.90f) + dxR, hy = baseCy + shiftY(1.90f);
        p.setStyle(Paint.Style.FILL);
        for (int k = 0; k < 36; k++) {
            double ca = Math.toRadians(k * 10 + govChase.ang);
            float pulse = (float) Math.pow(0.5 + 0.5 * Math.sin(t * 2.4 - k * 0.62), 3);
            p.setColor(Color.argb((int) ((36 + 190 * pulse) * ea), 0x67, 0xE8, 0xF9));
            c.drawCircle(hx + (float) Math.cos(ca) * ringR * 0.875f, hy + (float) Math.sin(ca) * ringR * 0.875f,
                u * (0.0032f + 0.0028f * pulse), p);
        }
        drawElectrons(c, rx, ry, ea, t);

        // glowing core ring with a chromatic fringe (hologram aberration)
        float gr = ringR * 0.645f;
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(u * 0.011f);
        pStroke.setColor(Color.argb((int) (55 * ea), 0xFF, 0x3C, 0x50));
        c.drawCircle(kxR - u * 0.0035f, ky, gr, pStroke);
        pStroke.setColor(Color.argb((int) (55 * ea), 0x3C, 0x78, 0xFF));
        c.drawCircle(kxR + u * 0.0035f, ky, gr, pStroke);
        for (int pass = 0; pass < 3; pass++) {
            pStroke.setStrokeWidth(u * (0.024f - pass * 0.0075f));
            pStroke.setColor(Color.argb((int) ((pass == 0 ? 34 : pass == 1 ? 80 : 215) * ea), 0x22, 0xD3, 0xEE));
            c.drawCircle(kxR, ky, gr, pStroke);
        }
        // opening shockwave as the core ignites
        if (uiOpen && uiProg > 0.5f && uiProg < 1f) {
            float sp = (uiProg - 0.5f) / 0.5f;
            pStroke.setStrokeWidth(u * 0.004f);
            pStroke.setColor(Color.argb((int) ((1f - sp) * 110 * ea), 0x22, 0xD3, 0xEE));
            c.drawCircle(kxR, ky, ringR * (0.62f + 1.05f * sp), pStroke);
        }
        refreshTelemetry();
        drawTelemetry(c, kxR, ky, ea);

        // ---- 3D icon sphere: fibonacci ball on a trackball rig ----
        if (rotM == null) applyRot(0, 0, 0);
        if (!touchDown) {
            if (spinVel > 0.0011) {
                applyRot(spinAxX, spinAxY, spinVel);
                spinVel *= 0.95;
            } else if (cruiseOn && SystemClock.uptimeMillis() - lastSpinMs > 2500) {
                applyRot(0, 1, 0.0011); // idle cruise, only when left alone
            }
        }
        int n = slots.size() + (editProg > 0.03f ? 1 : 0);
        float podR = u * 0.058f * (n <= 12 ? 1f : Math.max(0.66f, 12.5f / n));
        float[] sx = new float[n], sy = new float[n], sz = new float[n];
        for (int i = 0; i < n; i++) {
            double yy = n > 1 ? 1.0 - (i / (double) (n - 1)) * 2.0 : 0;
            double rr = Math.sqrt(Math.max(0, 1 - yy * yy));
            double th = i * 2.399963;
            double bx = Math.cos(th) * rr, by = yy, bz = Math.sin(th) * rr;
            double x2 = rotM[0] * bx + rotM[1] * by + rotM[2] * bz;
            double y2 = rotM[3] * bx + rotM[4] * by + rotM[5] * bz;
            double z2 = rotM[6] * bx + rotM[7] * by + rotM[8] * bz;
            double s = 1.0 / (1.0 - 0.42 * z2); // perspective: front swells, back shrinks
            sx[i] = pcx + (float) (x2 * ringR * 1.02 * s);
            sy[i] = pcy + (float) (y2 * ringR * 1.02 * s);
            sz[i] = (float) z2;
        }
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        java.util.Arrays.sort(order, (a, b) -> Float.compare(sz[a], sz[b]));
        // back-half pods first (behind the gear core)
        for (int oi = 0; oi < n; oi++) {
            int i = order[oi];
            if (sz[i] >= 0) continue;
            drawPod(c, i, sx[i], sy[i], sz[i], podR, e, t);
        }
        // glass core disc, then the gear cluster turning inside it
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (120 * ea), 4, 9, 16));
        c.drawCircle(kxR, ky, ringR * 0.60f, p);
        drawGearWell(c, kxL, ky, ea, t);
        drawShell(c, 0, kxL, ky, ea, t, false);
        drawGearBall(c, kxL, ky, ea, t, false);
        drawInnerBall(c, kxL, ky, ea, t, false);
        drawShell(c, 1, kxL, ky, ea, t, false);
        // real-data gauge arcs over the glass (battery cyan, RAM violet)
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeCap(Paint.Cap.ROUND);
        if (battPct >= 0) {
            pStroke.setStrokeWidth(u * 0.0075f);
            pStroke.setColor(Color.argb((int) (60 * ea), 0x22, 0xD3, 0xEE));
            c.drawCircle(kxR, ky, ringR * 0.565f, pStroke);
            pStroke.setColor(Color.argb((int) (225 * ea), 0x22, 0xD3, 0xEE));
            c.drawArc(kxR - ringR * 0.565f, ky - ringR * 0.565f, kxR + ringR * 0.565f, ky + ringR * 0.565f,
                -90f, battPct * 3.6f, false, pStroke);
        }
        if (ramPct >= 0) {
            pStroke.setStrokeWidth(u * 0.0055f);
            pStroke.setColor(Color.argb((int) (55 * ea), 0xB3, 0x88, 0xFF));
            c.drawCircle(kxR, ky, ringR * 0.530f, pStroke);
            pStroke.setColor(Color.argb((int) (215 * ea), 0xB3, 0x88, 0xFF));
            c.drawArc(kxR - ringR * 0.530f, ky - ringR * 0.530f, kxR + ringR * 0.530f, ky + ringR * 0.530f,
                -90f, ramPct * 3.6f, false, pStroke);
        }
        drawCalendarRing(c, kxL, ky);
        // v0.63: Jeff — the centre hand pointing at the day
        // of the month is gone; the calendar ring stays
        pStroke.setStrokeCap(Paint.Cap.BUTT);
        pStroke.setStrokeWidth(Math.max(1.5f, u * 0.0022f));
        pStroke.setColor(Color.argb((int) (130 * ea), 0x9F, 0xD8, 0xFF));
        c.drawCircle(kxR, ky, ringR * 0.60f, pStroke);
        // v0.46: front half of the gear ball
        drawShell(c, 1, kxL, ky, ea, t, true);
        drawInnerBall(c, kxL, ky, ea, t, true);
        drawGearBall(c, kxL, ky, ea, t, true);
        drawShell(c, 0, kxL, ky, ea, t, true);
        // v0.48: the Magic 8-Ball takes the centre when it's live
        if (eightOn) drawEightBall(c, kxL, ky, ea);
        // front-half pods (tappable)
        for (int oi = 0; oi < n; oi++) {
            int i = order[oi];
            if (sz[i] < 0) continue;
            drawPod(c, i, sx[i], sy[i], sz[i], podR, e, t);
        }
        drawGhosts(c);
        if (fxProg > 0.01f) drawSpectacle(c, t);
        drawDome(c, ea, t);
        drawMotes(c, ea, t, baseCx, baseCy);
    }

    // ---------- the FX ring stack (v0.9): ten more ring effects ----------
    private void drawFxRings(Canvas c, float baseCx, float baseCy, float ea, double t) {
        for (FxRing fr : fxRings) {
            float cx = baseCx + shiftX(fr.z), cy = baseCy + shiftY(fr.z);
            float R = ringR * fr.rF;
            double ang = fr.gov.ang;
            int col = fr.color;
            int cr = Color.red(col), cg = Color.green(col), cb = Color.blue(col);
            switch (fr.type) {
                case 0: { // hairline shimmer
                    pStroke.setStyle(Paint.Style.STROKE);
                    pStroke.setStrokeWidth(Math.max(1f, u * 0.0016f));
                    pStroke.setColor(Color.argb((int) (80 * ea), cr, cg, cb));
                    c.drawCircle(cx, cy, R, pStroke);
                    break;
                }
                case 9: { // pulse wave: radius ripples as it turns
                    pStroke.setStyle(Paint.Style.STROKE);
                    pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0022f));
                    pStroke.setColor(Color.argb((int) (95 * ea), cr, cg, cb));
                    Path wp = new Path();
                    for (int k = 0; k <= 72; k++) {
                        double a = Math.toRadians(k * 5);
                        float rr = R * (1f + 0.011f * (float) Math.sin(3 * a - Math.toRadians(ang) * 3 + fr.seed * 9));
                        float px = cx + (float) Math.cos(a) * rr, py = cy + (float) Math.sin(a) * rr;
                        if (k == 0) wp.moveTo(px, py); else wp.lineTo(px, py);
                    }
                    c.drawPath(wp, pStroke);
                    break;
                }
                case 10: { // fine dashed ring
                    pStroke.setStyle(Paint.Style.STROKE);
                    pStroke.setStrokeWidth(Math.max(1.4f, u * 0.0026f));
                    pStroke.setColor(Color.argb((int) (130 * ea), cr, cg, cb));
                    RectF ov = new RectF(cx - R, cy - R, cx + R, cy + R);
                    for (int k = 0; k < 30; k++)
                        c.drawArc(ov, (float) ang + k * 12f, 6.5f, false, pStroke);
                    break;
                }
                case 1: { // beaded ring: small circles, alternating sizes
                    p.setStyle(Paint.Style.FILL);
                    for (int k = 0; k < 28; k++) {
                        double a = Math.toRadians(ang + k * (360.0 / 28));
                        boolean big = k % 2 == 0;
                        p.setColor(Color.argb((int) ((big ? 175 : 120) * ea), cr, cg, cb));
                        c.drawCircle(cx + (float) Math.cos(a) * R, cy + (float) Math.sin(a) * R,
                            u * (big ? 0.0052f : 0.0034f), p);
                    }
                    break;
                }
                case 2: { // flowing dash band: thick, beveled, lit from above
                    float thick = u * 0.030f;
                    pStroke.setStyle(Paint.Style.STROKE);
                    // drop shadow
                    pStroke.setStrokeWidth(thick);
                    pStroke.setColor(Color.argb((int) (80 * ea), 0, 0, 0));
                    c.drawCircle(cx, cy + u * 0.005f, R, pStroke);
                    // beveled body (vertical light gradient)
                    Shader bev = new LinearGradient(0, cy - R - thick, 0, cy + R + thick,
                        new int[]{Color.argb((int) (215 * ea), 0xBF, 0xF3, 0xFF),
                                  Color.argb((int) (150 * ea), 0x1B, 0x6E, 0x8C),
                                  Color.argb((int) (190 * ea), 0x0A, 0x2A, 0x3A)},
                        new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
                    pStroke.setShader(bev);
                    c.drawCircle(cx, cy, R, pStroke);
                    pStroke.setShader(null);
                    // pattern flowing through the band
                    RectF ov = new RectF(cx - R, cy - R, cx + R, cy + R);
                    pStroke.setStrokeWidth(thick * 0.44f);
                    pStroke.setColor(Color.argb((int) (150 * ea), 0xD9, 0xFA, 0xFF));
                    for (int k = 0; k < 12; k++)
                        c.drawArc(ov, (float) (ang * 1.7) + k * 30f, 15f, false, pStroke);
                    // bevel edge lines: bright top rim, dark bottom rim
                    pStroke.setStrokeWidth(Math.max(1.1f, u * 0.0018f));
                    pStroke.setColor(Color.argb((int) (150 * ea), 0xFF, 0xFF, 0xFF));
                    c.drawCircle(cx, cy, R - thick * 0.52f, pStroke);
                    pStroke.setColor(Color.argb((int) (130 * ea), 0, 0, 0));
                    c.drawCircle(cx, cy, R + thick * 0.52f, pStroke);
                    break;
                }
                case 3: { // diamond squares, each spinning on its own axis
                    pStroke.setStyle(Paint.Style.STROKE);
                    pStroke.setStrokeWidth(Math.max(1.3f, u * 0.0022f));
                    pStroke.setColor(Color.argb((int) (165 * ea), cr, cg, cb));
                    float sq = u * 0.0105f;
                    for (int k = 0; k < 16; k++) {
                        double a = Math.toRadians(ang + k * 22.5);
                        float px = cx + (float) Math.cos(a) * R, py = cy + (float) Math.sin(a) * R;
                        c.save();
                        c.translate(px, py);
                        c.rotate((float) (t * 46 + k * 24));
                        c.drawRect(-sq / 2f, -sq / 2f, sq / 2f, sq / 2f, pStroke);
                        c.restore();
                    }
                    break;
                }
                case 4: { // helix braid: two sine rings woven through each other
                    pStroke.setStyle(Paint.Style.STROKE);
                    pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0022f));
                    for (int s = 0; s < 2; s++) {
                        pStroke.setColor(s == 0
                            ? Color.argb((int) (120 * ea), 0x22, 0xD3, 0xEE)
                            : Color.argb((int) (120 * ea), 0xB3, 0x88, 0xFF));
                        Path hp = new Path();
                        for (int k = 0; k <= 72; k++) {
                            double a = Math.toRadians(k * 5);
                            float rr = R + u * 0.010f * (float) Math.sin(3 * a + Math.toRadians(ang) * 2 + s * Math.PI + fr.seed * 7);
                            float px = cx + (float) Math.cos(a) * rr, py = cy + (float) Math.sin(a) * rr;
                            if (k == 0) hp.moveTo(px, py); else hp.lineTo(px, py);
                        }
                        c.drawPath(hp, pStroke);
                    }
                    break;
                }
                case 5: { // morse ring: dots and dashes flowing
                    pStroke.setStyle(Paint.Style.STROKE);
                    pStroke.setStrokeWidth(Math.max(1.6f, u * 0.0032f));
                    pStroke.setColor(Color.argb((int) (160 * ea), cr, cg, cb));
                    RectF ov = new RectF(cx - R, cy - R, cx + R, cy + R);
                    int[] pat = {1, 0, 2, 0, 1, 1, 0, 2, 1, 0, 1, 2, 0, 1, 0, 2, 2, 0, 1, 0};
                    float cursor = (float) ang;
                    for (int u2 : pat) {
                        if (u2 == 1) { c.drawArc(ov, cursor, 4f, false, pStroke); cursor += 9f; }
                        else if (u2 == 2) { c.drawArc(ov, cursor, 13f, false, pStroke); cursor += 18f; }
                        else cursor += 7f;
                    }
                    break;
                }
                case 6: { // comet: bright head, long fading tail
                    pStroke.setStyle(Paint.Style.STROKE);
                    RectF ov = new RectF(cx - R, cy - R, cx + R, cy + R);
                    for (int s = 0; s < 14; s++) {
                        pStroke.setStrokeWidth(u * 0.0045f * (1f - s / 16f));
                        pStroke.setColor(Color.argb((int) ((1f - s / 14f) * 170 * ea), cr, cg, cb));
                        c.drawArc(ov, (float) ang - s * 6f, 5.4f, false, pStroke);
                    }
                    float hx2 = cx + (float) Math.cos(Math.toRadians(ang)) * R;
                    float hy2 = cy + (float) Math.sin(Math.toRadians(ang)) * R;
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(Color.argb((int) (70 * ea), cr, cg, cb));
                    c.drawCircle(hx2, hy2, u * 0.015f, p);
                    p.setColor(Color.argb((int) (245 * ea), 0xFF, 0xFF, 0xFF));
                    c.drawCircle(hx2, hy2, u * 0.0068f, p);
                    break;
                }
                case 7: { // morph polygon: hexagon breathing toward a star
                    float m = 0.5f + 0.5f * (float) Math.sin(t * 0.45 + fr.seed * 5);
                    pStroke.setStyle(Paint.Style.STROKE);
                    pStroke.setStrokeWidth(Math.max(1.3f, u * 0.0024f));
                    pStroke.setColor(Color.argb((int) (135 * ea), cr, cg, cb));
                    Path pp = new Path();
                    for (int k = 0; k < 6; k++) {
                        double a = Math.toRadians(ang + k * 60);
                        float px = cx + (float) Math.cos(a) * R, py = cy + (float) Math.sin(a) * R;
                        if (k == 0) pp.moveTo(px, py); else pp.lineTo(px, py);
                        double am = a + Math.toRadians(30);
                        float rm = R * (1f - 0.20f * m);
                        float mx2 = cx + (float) Math.cos(am) * rm, my2 = cy + (float) Math.sin(am) * rm;
                        pp.lineTo(mx2, my2);
                    }
                    pp.close();
                    c.drawPath(pp, pStroke);
                    break;
                }
                case 8: { // satellite clusters: circle + square + dot, orbiting in threes
                    p.setStyle(Paint.Style.FILL);
                    pStroke.setStyle(Paint.Style.STROKE);
                    pStroke.setStrokeWidth(Math.max(1.1f, u * 0.0018f));
                    for (int k = 0; k < 3; k++) {
                        double a = Math.toRadians(ang + k * 120);
                        float px = cx + (float) Math.cos(a) * R, py = cy + (float) Math.sin(a) * R;
                        p.setColor(Color.argb((int) (200 * ea), cr, cg, cb));
                        c.drawCircle(px, py, u * 0.0075f, p);
                        float ox = (float) Math.cos(a + 0.5) * u * 0.020f, oy = (float) Math.sin(a + 0.5) * u * 0.020f;
                        pStroke.setColor(Color.argb((int) (170 * ea), cr, cg, cb));
                        c.drawRect(px + ox - u * 0.005f, py + oy - u * 0.005f, px + ox + u * 0.005f, py + oy + u * 0.005f, pStroke);
                        float ox2 = (float) Math.cos(a - 0.6) * u * 0.017f, oy2 = (float) Math.sin(a - 0.6) * u * 0.017f;
                        p.setColor(Color.argb((int) (170 * ea), 0xFF, 0xFF, 0xFF));
                        c.drawCircle(px + ox2, py + oy2, u * 0.0032f, p);
                    }
                    break;
                }
                default: break;
            }
        }
    }

    /** A fine tick crown turning slowly on its own plane. */
    private void drawTickCrown(Canvas c, float cx, float cy, float r, float ea, double rot) {
        pStroke.setStyle(Paint.Style.STROKE);
        for (int k = 0; k < 60; k++) {
            double a = Math.toRadians(rot + k * 6);
            boolean major = k % 5 == 0;
            float len = u * (major ? 0.023f : 0.011f);
            pStroke.setStrokeWidth(major ? Math.max(1.8f, u * 0.0026f) : Math.max(1.1f, u * 0.0016f));
            pStroke.setColor(Color.argb((int) ((major ? 165 : 95) * ea), 0x8E, 0xE3, 0xFF));
            c.drawLine(cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r,
                cx + (float) Math.cos(a) * (r + len), cy + (float) Math.sin(a) * (r + len), pStroke);
        }
    }

    /** A brass gear-tooth ring — the hub wearing the movement's own teeth. */
    // ---------- the gear train (v0.11): three hollow ring gears ----------
    // One driver (the governed gear angle); every other angle is a
    // true meshing ratio off it. Stage 1 module m1 (A / pinions A / B
    // outer), stage 2 module m2 (B inner / pinions B / C). Radii are
    // pitch radii in ringR units.
    private static final float GT_M1 = 0.0218f, GT_M2 = 0.0145f;

    private void drawGearTrain(Canvas c, float cx, float cy, float ea, double t) {
        double th = govGear.ang + gearFxOff;           // ring A driver (+ terminal spin FX)
        double thB = -109.0 / 94.0 * th + 1.9;         // B off pinions A
        double thC = 109.0 * 124.0 / (94.0 * 110.0) * th + 1.6; // C off pinions B
        // ring C (copper, innermost)
        drawRingGear(c, cx, cy, 0.800f, 110, 0.705f, 97, GT_M2, thC, 0xC4, 0x7B, 0x4A, ea, false, t);
        // pinions B x3 between B and C
        float rcB = 0.825f * ringR, rpB = 0.075f * ringR;
        for (int k = 0; k < 3; k++) {
            double phi = Math.toRadians(90 + k * 120);
            double spin = 124.0 / 7.0 * thB + (1 - 124.0 / 7.0) * Math.toDegrees(phi) + 25.7;
            drawPinion(c, cx + (float) Math.cos(phi) * rcB, cy + (float) Math.sin(phi) * rcB,
                rpB, 7, GT_M2 * ringR, spin, 0x8A, 0x5A, 0x30, ea);
        }
        // ring B (steel) — wears the old flowing dash band as its skin
        drawRingGear(c, cx, cy, 1.025f, 94, 0.900f, 124, GT_M1, thB, 0x9F, 0xB4, 0xC8, ea, true, t);
        // pinions A x4 between A and B
        float rcA = 1.108f * ringR, rpA = 0.085f * ringR;
        for (int k = 0; k < 4; k++) {
            double phi = Math.toRadians(30 + k * 90);
            double spin = 109.0 / 8.0 * th + (1 - 109.0 / 8.0) * Math.toDegrees(phi) + 22.5;
            drawPinion(c, cx + (float) Math.cos(phi) * rcA, cy + (float) Math.sin(phi) * rcA,
                rpA, 8, GT_M1 * ringR, spin, 0xC9, 0x9A, 0x4A, ea);
        }
        // ring A (brass, outermost)
        drawRingGear(c, cx, cy, 1.308f, 120, 1.190f, 109, GT_M1, th, 0xC9, 0x9A, 0x4A, ea, false, t);
    }

    /** A hollow ring gear: outer teeth, a bolted annulus band (hollow
     *  centre), and a smaller set of inner teeth for the pinions. */
    private void drawRingGear(Canvas c, float cx, float cy, float pOut, int tOut,
                              float pIn, int tIn, float mU, double angDeg,
                              int cr, int cg, int cb, float ea, boolean flow, double t) {
        float mPx = mU * ringR;
        float rOut = pOut * ringR, rIn = pIn * ringR;
        float rRoot = rOut - mPx * 0.9f;
        float rRim = rIn - mPx * 1.15f;
        float rMid = (rRoot + rRim) / 2f;
        // drop shadow of the whole annulus
        Path band = new Path();
        band.setFillType(Path.FillType.EVEN_ODD);
        band.addCircle(cx, cy + u * 0.005f, rRoot, Path.Direction.CW);
        band.addCircle(cx, cy + u * 0.005f, rRim, Path.Direction.CW);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (70 * ea), 0, 0, 0));
        c.drawPath(band, p);
        // band body
        band = new Path();
        band.setFillType(Path.FillType.EVEN_ODD);
        band.addCircle(cx, cy, rRoot, Path.Direction.CW);
        band.addCircle(cx, cy, rRim, Path.Direction.CW);
        p.setColor(Color.argb((int) (185 * ea), cr, cg, cb));
        c.drawPath(band, p);
        // the dash band's second life: light streaming through ring B
        if (flow) {
            c.save();
            c.clipPath(band);
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth((rRoot - rRim) * 0.82f);
            double rot = angDeg + t * 25.0;
            for (int k = 0; k < 14; k++) {
                pStroke.setColor(Color.argb((int) (115 * ea), 0xA5, 0xF3, 0xFC));
                c.drawArc(cx - rMid, cy - rMid, cx + rMid, cy + rMid,
                    (float) (rot + k * (360.0 / 14)), 9f, false, pStroke);
            }
            c.restore();
        }
        // bevel rims: bright outer, dark inner, one engraved line
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0022f));
        pStroke.setColor(Color.argb((int) (200 * ea), 0xFF, 0xF2, 0xCC));
        c.drawCircle(cx, cy, rRoot - u * 0.0012f, pStroke);
        pStroke.setColor(Color.argb((int) (120 * ea), 0x10, 0x0C, 0x06));
        c.drawCircle(cx, cy, rRim + u * 0.0012f, pStroke);
        pStroke.setStrokeWidth(Math.max(1f, u * 0.0012f));
        pStroke.setColor(Color.argb((int) (60 * ea), 0x10, 0x0C, 0x06));
        c.drawCircle(cx, cy, rMid, pStroke);
        // bolts around the band
        p.setStyle(Paint.Style.FILL);
        for (int k = 0; k < 6; k++) {
            double a = Math.toRadians(angDeg * 1.0 + k * 60 + 30);
            float bx = cx + (float) Math.cos(a) * rMid, by = cy + (float) Math.sin(a) * rMid;
            p.setColor(Color.argb((int) (150 * ea), 0x2A, 0x22, 0x16));
            c.drawCircle(bx, by, u * 0.0060f, p);
            p.setColor(Color.argb((int) (190 * ea), 0xFF, 0xF2, 0xCC));
            c.drawCircle(bx - u * 0.0018f, by - u * 0.0018f, u * 0.0022f, p);
        }
        // outer teeth
        drawTeeth(c, cx, cy, rOut, tOut, mPx, angDeg, cr, cg, cb, ea, true);
        // inner teeth (smaller, pointing in)
        drawTeeth(c, cx, cy, rIn, tIn, mPx * 0.8f, angDeg + 180.0 / tIn, cr, cg, cb, ea, false);
    }

    private void drawTeeth(Canvas c, float cx, float cy, float rPitch, int teeth, float mPx,
                           double angDeg, int cr, int cg, int cb, float ea, boolean outer) {
        float tw = (float) (2 * Math.PI * rPitch / teeth) * 0.42f;
        float th = mPx * (outer ? 1.9f : 1.5f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (200 * ea), cr, cg, cb));
        for (int k = 0; k < teeth; k++) {
            double a = Math.toRadians(angDeg + k * (360.0 / teeth));
            c.save();
            c.translate(cx + (float) Math.cos(a) * rPitch, cy + (float) Math.sin(a) * rPitch);
            c.rotate((float) Math.toDegrees(a) + 90f);
            c.drawRect(-tw / 2f, -th / 2f, tw / 2f, th / 2f, p);
            c.restore();
        }
        // tooth shading: a darker echo half a tooth behind
        p.setColor(Color.argb((int) (60 * ea), 0, 0, 0));
        for (int k = 0; k < teeth; k++) {
            double a = Math.toRadians(angDeg + k * (360.0 / teeth) + 180.0 / teeth * 0.4);
            c.save();
            c.translate(cx + (float) Math.cos(a) * rPitch, cy + (float) Math.sin(a) * rPitch);
            c.rotate((float) Math.toDegrees(a) + 90f);
            c.drawRect(-tw / 2f, -th / 2f, tw / 2f, th / 2f, p);
            c.restore();
        }
    }

    /** A small solid pinion meshing between two ring gears. */
    private void drawPinion(Canvas c, float x, float y, float rPitch, int teeth, float mPx,
                            double angDeg, int cr, int cg, int cb, float ea) {
        drawTeeth(c, x, y, rPitch, teeth, mPx, angDeg, cr, cg, cb, ea, true);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (90 * ea), 0, 0, 0));
        c.drawCircle(x, y + u * 0.0035f, rPitch - mPx * 0.7f, p);
        p.setColor(Color.argb((int) (205 * ea), cr, cg, cb));
        c.drawCircle(x, y, rPitch - mPx * 0.7f, p);
        // lightening holes + axle
        p.setColor(Color.argb((int) (140 * ea), 0x14, 0x10, 0x08));
        for (int k = 0; k < 3; k++) {
            double a = Math.toRadians(angDeg + k * 120);
            c.drawCircle(x + (float) Math.cos(a) * rPitch * 0.52f,
                y + (float) Math.sin(a) * rPitch * 0.52f, mPx * 0.34f, p);
        }
        p.setColor(Color.argb((int) (220 * ea), 0x3A, 0x30, 0x1E));
        c.drawCircle(x, y, mPx * 0.52f, p);
        p.setColor(Color.argb((int) (230 * ea), 0xFF, 0xF2, 0xCC));
        c.drawCircle(x, y, mPx * 0.22f, p);
    }

    private void refreshTelemetry() {
        long now = SystemClock.uptimeMillis();
        if (now - teleMs < 1000) return;
        teleMs = now;
        try {
            Intent bi = getContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bi != null) {
                int lv = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                if (lv >= 0 && sc > 0) battPct = Math.round(lv * 100f / sc);
                int bst = bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                battCharging = bst == BatteryManager.BATTERY_STATUS_CHARGING || bst == BatteryManager.BATTERY_STATUS_FULL;
                battVoltMv = bi.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
                int bt10 = bi.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
                battTempC = bt10 > 0 ? bt10 / 10f : -1f;
                battTech = bi.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
                if (battTech == null) battTech = "";
                int hh = bi.getIntExtra(BatteryManager.EXTRA_HEALTH, -1);
                battHealth = hh == BatteryManager.BATTERY_HEALTH_GOOD ? "GOOD"
                    : hh == BatteryManager.BATTERY_HEALTH_OVERHEAT ? "OVERHEAT"
                    : hh == BatteryManager.BATTERY_HEALTH_DEAD ? "DEAD"
                    : hh == BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE ? "OVER-VOLTAGE"
                    : hh == BatteryManager.BATTERY_HEALTH_COLD ? "COLD" : "—";
            }
        } catch (Exception ignored) { }
        try {
            ActivityManager am = (ActivityManager) getContext().getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            if (mi.totalMem > 0) ramPct = (int) Math.round(100.0 * (mi.totalMem - mi.availMem) / mi.totalMem);
            memTotB = mi.totalMem; memFreeB = mi.availMem;
            pssMb = android.os.Debug.getPss() / 1024f;
        } catch (Exception ignored) { }
        try {
            BatteryManager bm = (BatteryManager) getContext().getSystemService(Context.BATTERY_SERVICE);
            if (bm != null) {
                long cc = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
                battChargeMah = cc > 0 ? cc / 1000 : -1;
                battCurrentMa = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) / 1000;
            }
        } catch (Exception ignored) { }
        long upMin = SystemClock.elapsedRealtime() / 60000;
        upStr = "UP " + (upMin / 60) + "H " + String.format("%02d", upMin % 60) + "M";
        try {
            WifiManager wm = (WifiManager) getContext().getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            WifiInfo wi = wm != null ? wm.getConnectionInfo() : null;
            int rssi = wi != null ? wi.getRssi() : -127;
            wifiStr = (rssi > -127 && rssi < 0) ? "WIFI " + rssi + "dBm" : "";
            wifiDbm = rssi;
            if (wi != null) {
                wifiSsid = wi.getSSID() != null ? wi.getSSID().replace("\"", "") : "";
                wifiFreq = wi.getFrequency();
                wifiChan = wifiFreq >= 2412 && wifiFreq <= 2484 ? (wifiFreq - 2407) / 5
                    : wifiFreq >= 5170 && wifiFreq <= 5825 ? (wifiFreq - 5000) / 5 : 0;
                wifiLink = wi.getLinkSpeed();
                int ip = wi.getIpAddress();
                wifiIp = ip != 0 ? (ip & 0xFF) + "." + ((ip >> 8) & 0xFF) + "." + ((ip >> 16) & 0xFF) + "." + ((ip >> 24) & 0xFF) : "";
                if (rssi > -127 && rssi < 0) {
                    if (sigHistN < sigHist.length) sigHist[sigHistN++] = rssi;
                    else { System.arraycopy(sigHist, 1, sigHist, 0, sigHist.length - 1); sigHist[sigHist.length - 1] = rssi; }
                }
            }
        } catch (Exception ignored) { wifiStr = ""; }
        try {
            WifiManager wm2 = (WifiManager) getContext().getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            wifiOn = wm2 != null && wm2.isWifiEnabled();
        } catch (Exception ignored) { }
        try {
            StatFs sf = new StatFs(Environment.getDataDirectory().getPath());
            long tot = sf.getTotalBytes(), free = sf.getAvailableBytes();
            if (tot > 0) storagePct = (int) Math.round(100.0 * (tot - free) / tot);
            diskTotB = tot; diskFreeB = free;
        } catch (Exception ignored) { }
        try {
            BluetoothAdapter ba = BluetoothAdapter.getDefaultAdapter();
            btOn = ba != null && ba.isEnabled();
        } catch (Exception ignored) { }
        try {
            airOn = Settings.Global.getInt(getContext().getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) != 0;
            rotLock = Settings.System.getInt(getContext().getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 1) == 0;
            NotificationManager nm = (NotificationManager) getContext().getSystemService(Context.NOTIFICATION_SERVICE);
            dndOn = nm != null && nm.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL;
            LocationManager lm = (LocationManager) getContext().getSystemService(Context.LOCATION_SERVICE);
            locOn = lm != null && lm.isLocationEnabled();
            AudioManager am2 = (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
            if (am2 != null) {
                int mx = am2.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                if (mx > 0) volVal = am2.getStreamVolume(AudioManager.STREAM_MUSIC) / (float) mx;
            }
            if (brightVal < 0) {
                int sb = Settings.System.getInt(getContext().getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
                brightVal = sb / 255f;
            }
        } catch (Exception ignored) { }
    }

    /** Tiny mono readouts at the hub's corners, dot + leader line each. */
    private void drawTelemetry(Canvas c, float kx, float ky, float ea) {
        p.setTypeface(android.graphics.Typeface.MONOSPACE);
        p.setTextSize(u * 0.0245f);
        String[] txt = new String[4];
        txt[0] = battPct >= 0 ? "BAT " + battPct + "%" : "";
        txt[1] = ramPct >= 0 ? "RAM " + ramPct + "%" : "";
        txt[2] = upStr;
        txt[3] = wifiStr;
        float[][] pos = {{-1.30f, -0.80f}, {1.30f, -0.80f}, {-1.30f, 0.88f}, {1.30f, 0.88f}};
        for (int i = 0; i < 4; i++) {
            if (txt[i] == null || txt[i].isEmpty()) continue;
            float x = kx + pos[i][0] * ringR, y = ky + pos[i][1] * ringR;
            boolean left = pos[i][0] < 0;
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (200 * ea), 0x67, 0xE8, 0xF9));
            c.drawCircle(x, y, u * 0.0045f, p);
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(1f, u * 0.0014f));
            pStroke.setColor(Color.argb((int) (120 * ea), 0x67, 0xE8, 0xF9));
            c.drawLine(x, y, x + (left ? -u * 0.035f : u * 0.035f), y, pStroke);
            p.setTextAlign(left ? Paint.Align.RIGHT : Paint.Align.LEFT);
            p.setColor(Color.argb((int) (185 * ea), 0xBF, 0xE9, 0xFF));
            c.drawText(txt[i], x + (left ? -u * 0.045f : u * 0.045f), y + u * 0.009f, p);
        }
        p.setTextAlign(Paint.Align.LEFT);
        p.setTypeface(android.graphics.Typeface.DEFAULT);
    }

    /** A wireframe holo-globe turning behind the core. */
    private void drawHoloGlobe(Canvas c, float gx, float gy, float R, float ea, double t) {
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1.1f, u * 0.0016f));
        for (int i = -2; i <= 2; i++) {
            float latY = gy + i * R * 0.36f;
            float wHalf = R * (1f - Math.abs(i) * 0.16f);
            pStroke.setColor(Color.argb((int) (42 * ea), 0x22, 0xD3, 0xEE));
            c.drawOval(gx - wHalf, latY - R * 0.15f, gx + wHalf, latY + R * 0.15f, pStroke);
        }
        for (int k = 0; k < 6; k++) {
            double phase = Math.toRadians((t * 12 + k * 30) % 180);
            float wHalf = (float) Math.abs(Math.cos(phase)) * R;
            pStroke.setColor(Color.argb((int) (52 * ea), 0x22, 0xD3, 0xEE));
            c.drawOval(gx - Math.max(wHalf, 0.8f), gy - R, gx + Math.max(wHalf, 0.8f), gy + R, pStroke);
        }
        pStroke.setColor(Color.argb((int) (75 * ea), 0x22, 0xD3, 0xEE));
        c.drawCircle(gx, gy, R, pStroke);
        // radar sweep: a soft wedge turning inside the globe
        float sa = (float) ((t * 42) % 360);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (15 * ea), 0x22, 0xD3, 0xEE));
        c.drawArc(gx - R, gy - R, gx + R, gy + R, sa - 55f, 55f, true, p);
        pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0022f));
        pStroke.setColor(Color.argb((int) (120 * ea), 0x22, 0xD3, 0xEE));
        c.drawLine(gx, gy, gx + (float) Math.cos(Math.toRadians(sa)) * R, gy + (float) Math.sin(Math.toRadians(sa)) * R, pStroke);
    }

    /** Three electron dots on an inclined orbit around the rings. */
    private void drawElectrons(Canvas c, float cx, float cy, float ea, double t) {
        double incl = Math.toRadians(-18);
        float cosI = (float) Math.cos(incl), sinI = (float) Math.sin(incl);
        p.setStyle(Paint.Style.FILL);
        for (int k = 0; k < 3; k++) {
            for (int trail = 3; trail >= 0; trail--) {
                double a = Math.toRadians(t * 46 + k * 120 - trail * 7);
                float lx = (float) Math.cos(a) * ringR * 1.24f;
                float ly = (float) Math.sin(a) * ringR * 0.46f;
                float x = cx + lx * cosI - ly * sinI;
                float y = cy + lx * sinI + ly * cosI;
                float fade = (trail == 0) ? 1f : (3 - trail) / 3f * 0.4f;
                p.setColor(Color.argb((int) (200 * ea * fade), 0x9B, 0xFA, 0xFF));
                c.drawCircle(x, y, u * (trail == 0 ? 0.0090f : 0.0055f), p);
            }
        }
    }

    /** Dust motes drifting up through the projection, nearest layer. */
    private void drawMotes(Canvas c, float ea, double t, float baseCx, float baseCy) {
        p.setStyle(Paint.Style.FILL);
        float mx = baseCx + shiftX(3.4f), my = baseCy + shiftY(3.4f);
        for (float[] m : motes) {
            float cyc = (float) ((t * m[1] + m[3]) % 1.0);
            float y = my + ringR * 1.25f - cyc * ringR * 2.5f;
            float x = mx + m[0] * ringR * 1.05f + (float) Math.sin(t * 0.7 + m[3] * 9.0) * u * 0.010f;
            float endFade = cyc < 0.12f ? cyc / 0.12f : cyc > 0.88f ? (1f - cyc) / 0.12f : 1f;
            p.setColor(Color.argb((int) (120 * ea * m[2] * endFade), 0xBF, 0xE9, 0xFF));
            c.drawCircle(x, y, Math.max(1.1f, u * 0.0038f * m[2]), p);
        }
    }

    private void drawPod(Canvas c, int i, float x, float y, float z, float podR, float e, double t) {
        Slot s = i < slots.size() ? slots.get(i) : addSlot;
        // intro stagger, scaled by pod count so the cascade COMPLETES
        // for every pod: at e=1, ip=1 for all slots. (The old fixed
        // 1.6 cap, tuned for 12 pods, left slots past ~#12 stuck at
        // partial alpha/size forever once the hub grew to 21+.)
        int nPods = slots.size() + 1;
        float ip = clamp(e * (1f + nPods * 0.055f) - i * 0.055f, 0f, 1f);
        // v0.58: SHOWTIME fades the icons out — but v0.61: the
        // nine-dot pod is the door to the Control Hub, so it
        // only dims halfway and stays tappable; Jeff got locked
        // out of the hub with FX on and no icons in sight
        if (s.isApps) ip *= (1f - fxProg * 0.55f);
        else ip *= (1f - fxProg);
        if (ip <= 0.01f) { s.x = -9999; s.front = false; return; }
        float bp = 1f;
        if (s.bornMs > 0) {
            bp = clamp((SystemClock.uptimeMillis() - s.bornMs) / 320f, 0f, 1f);
            bp = 1f - (1f - bp) * (1f - bp);
        }
        if (s.isAdd) bp *= editProg;
        if (bp <= 0.01f) { s.x = -9999; s.front = false; return; }
        if (editProg > 0.02f && !s.isAdd) {
            x += (float) Math.sin(t * 9 + i * 2.3) * u * 0.0030f * editProg;
            y += (float) Math.cos(t * 11 + i * 1.9) * u * 0.0030f * editProg;
        }
        float d = (z + 1f) / 2f;                       // 0 back, 1 front
        float smooth = d * d * (3f - 2f * d);
        float af = (0.10f + 0.90f * (float) Math.pow(smooth, 1.4)) * ip * bp;
        float pr = podR * (0.40f + 0.95f * smooth) * (float) (1.0 / (1.0 - 0.42 * z)) * (0.5f + 0.5f * ip) * (0.35f + 0.65f * bp);
        s.x = x; s.y = y; s.front = z > -0.05f; s.hitR = pr;
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (200 * af), 10, 17, 28));
        c.drawCircle(x, y, pr, p);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1.5f, u * 0.0024f));
        pStroke.setColor(Color.argb((int) (175 * af), 0x9F, 0xD8, 0xFF));
        c.drawCircle(x, y, pr, pStroke);
        pStroke.setColor(Color.argb((int) (90 * af), 0xFF, 0xFF, 0xFF));
        c.drawArc(x - pr * 0.62f, y - pr * 0.62f, x + pr * 0.62f, y + pr * 0.62f, 195, 80, false, pStroke);
        if (s.isAdd) {
            pStroke.setStrokeWidth(Math.max(2f, u * 0.004f));
            pStroke.setColor(Color.argb((int) (240 * af), 0xE8, 0xED, 0xF5));
            float b = pr * 0.42f;
            c.drawLine(x - b, y, x + b, y, pStroke);
            c.drawLine(x, y - b, x, y + b, pStroke);
        } else if (s.isApps) {
            p.setColor(Color.argb((int) (235 * af), 0xE8, 0xED, 0xF5));
            float dd = pr * 0.30f, off = pr * 0.34f;
            for (int gxi = -1; gxi <= 1; gxi++)
                for (int gyi = -1; gyi <= 1; gyi++)
                    c.drawCircle(x + gxi * off, y + gyi * off, dd * 0.42f, p);
        } else if (s.bmp != null) {
            Paint ip2 = new Paint(Paint.ANTI_ALIAS_FLAG);
            ip2.setAlpha((int) (255 * af));
            float inset = pr * 0.30f;
            RectF dst = new RectF(x - pr + inset, y - pr + inset, x + pr - inset, y + pr - inset);
            c.drawBitmap(s.bmp, null, dst, ip2);
        }
        // edit-mode remove badge (the apps gateway is locked)
        if (editProg > 0.03f && !s.locked && !s.isAdd) {
            float bx = x + pr * 0.74f, by = y - pr * 0.74f, br = pr * 0.34f * editProg;
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (235 * af), 0xB2, 0x22, 0x2C));
            c.drawCircle(bx, by, br, p);
            pStroke.setStrokeWidth(Math.max(1.6f, u * 0.0026f));
            pStroke.setColor(Color.argb((int) (250 * af), 0xFF, 0xFF, 0xFF));
            float xx = br * 0.45f;
            c.drawLine(bx - xx, by - xx, bx + xx, by + xx, pStroke);
            c.drawLine(bx - xx, by + xx, bx + xx, by - xx, pStroke);
        }
    }

    /** A removed pod's exit: shrink, fade, and a thin ring flash. */
    private void drawGhosts(Canvas c) {
        long now = SystemClock.uptimeMillis();
        for (int i = ghosts.size() - 1; i >= 0; i--) {
            Ghost g = ghosts.get(i);
            float age = (now - g.start) / 280f;
            if (age >= 1f) { ghosts.remove(i); continue; }
            float r = g.r * (1f - age * 0.85f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) ((1f - age) * 190), 10, 17, 28));
            c.drawCircle(g.x, g.y, r, p);
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(1.4f, u * 0.0024f));
            pStroke.setColor(Color.argb((int) ((1f - age) * 200), 0xFF, 0x6B, 0x74));
            c.drawCircle(g.x, g.y, g.r * (0.6f + age * 1.1f), pStroke);
        }
    }

    /** The steampunk calendar ring: dark brass annulus, twelve
     *  engraved month segments (JAN at top, running clockwise),
     *  day ticks along the inner edge, rivets on the dividers. */
    private void drawCalendarRing(Canvas c, float kx, float ky) {
        float calR = ringR * 0.665f, band = ringR * 0.054f;
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(band);
        pStroke.setColor(0xFF2E1F0E);
        c.drawCircle(kx, ky, calR, pStroke);
        pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0022f));
        pStroke.setColor(0xFFC9A227);
        c.drawCircle(kx, ky, calR - band / 2f, pStroke);
        c.drawCircle(kx, ky, calR + band / 2f, pStroke);
        String[] months = {"JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"};
        // day ticks: one every 3 degrees along the inner edge
        pStroke.setStrokeWidth(Math.max(1f, u * 0.0016f));
        pStroke.setColor(0xA8E3B341);
        for (int d = 0; d < 120; d++) {
            double a = Math.toRadians(d * 3.0 - 90.0);
            float r1 = calR - band * 0.50f, r2 = calR - band * (d % 10 == 0 ? 0.08f : 0.28f);
            c.drawLine(kx + (float) Math.cos(a) * r1, ky + (float) Math.sin(a) * r1,
                       kx + (float) Math.cos(a) * r2, ky + (float) Math.sin(a) * r2, pStroke);
        }
        p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(band * 0.50f);
        Paint.FontMetrics fm = p.getFontMetrics();
        for (int i = 0; i < 12; i++) {
            double mid = Math.toRadians(i * 30.0 - 90.0 + 15.0);
            double edge = Math.toRadians(i * 30.0 - 90.0);
            // divider + rivet
            pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0024f));
            pStroke.setColor(0xFFC9A227);
            c.drawLine(kx + (float) Math.cos(edge) * (calR - band / 2f), ky + (float) Math.sin(edge) * (calR - band / 2f),
                       kx + (float) Math.cos(edge) * (calR + band / 2f), ky + (float) Math.sin(edge) * (calR + band / 2f), pStroke);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFE3B341);
            c.drawCircle(kx + (float) Math.cos(edge) * calR, ky + (float) Math.sin(edge) * calR, u * 0.0038f, p);
            p.setColor(0xFF7A4A16);
            c.drawCircle(kx + (float) Math.cos(edge) * calR + u * 0.0016f, ky + (float) Math.sin(edge) * calR + u * 0.0016f, u * 0.0016f, p);
            // engraved month label, tangential
            c.save();
            c.translate(kx + (float) Math.cos(mid) * calR, ky + (float) Math.sin(mid) * calR);
            c.rotate((float) Math.toDegrees(mid) + 90f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF8A5F1E);
            c.drawText(months[i], 0, -(fm.ascent + fm.descent) / 2f + band * 0.045f, p);
            p.setColor(0xFFF0C75E);
            c.drawText(months[i], 0, -(fm.ascent + fm.descent) / 2f, p);
            c.restore();
        }
        p.setTextAlign(Paint.Align.LEFT);
    }

    // v0.46: THE GEAR BALL (Jeff) — the orrery is gone: no sun,
    // no Earth, no moon. The hub centre is a deep well of SOLID
    // gears in layers, and inside it a ball of eighteen solid
    // gears of different sizes riding the same trackball rig as
    // the icons, spinning around each other as it tumbles.
    private Bitmap holeBmp;
    private final RectF holeDst = new RectF();

    private void drawGearWell(Canvas c, float kx, float ky, float ea, double t) {
        // v0.47: the pit is a REAL place now — a photoreal gear
        // shaft (Jeff's pick of the generated pair) clipped into
        // the glass, with a dark vignette to sink its edge. The
        // animated layers still turn in front of it.
        if (holeBmp != null) {
            c.save();
            Path clip = new Path();
            clip.addCircle(kx, ky, ringR * 0.585f, Path.Direction.CW);
            c.clipPath(clip);
            holeDst.set(kx - ringR * 0.60f, ky - ringR * 0.60f, kx + ringR * 0.60f, ky + ringR * 0.60f);
            p.setStyle(Paint.Style.FILL);
            p.setShader(null);
            p.setAlpha((int) (255 * ea));
            c.drawBitmap(holeBmp, null, holeDst, p);
            p.setAlpha(255);
            c.restore();
            Shader vig = new RadialGradient(kx, ky, ringR * 0.60f,
                new int[]{0x00020507, 0x00020507, 0xD9020507},
                new float[]{0f, 0.66f, 1f}, Shader.TileMode.CLAMP);
            p.setStyle(Paint.Style.FILL);
            p.setShader(vig);
            c.drawCircle(kx, ky, ringR * 0.60f, p);
            p.setShader(null);
        } else {
            Shader pit = new RadialGradient(kx, ky, ringR * 0.585f,
                new int[]{0xFF01040A, 0xFF061019, 0xFF0A1826},
                new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP);
            p.setStyle(Paint.Style.FILL);
            p.setShader(pit);
            p.setAlpha((int) (235 * ea));
            c.drawCircle(kx, ky, ringR * 0.585f, p);
            p.setShader(null);
            p.setAlpha(255);
        }
        // three flat layers, sinking: smaller, dimmer, slower
        float[] lr = {0.455f, 0.335f, 0.225f};
        float[] gr = {0.088f, 0.070f, 0.054f};
        float[] la = {0.50f, 0.34f, 0.22f};
        int[] cnt = {6, 5, 4};
        for (int L = 0; L < 3; L++) {
            double base = t * (L % 2 == 0 ? 3.2 : -2.4) * (1.0 - L * 0.22) + L * 0.85;
            for (int k = 0; k < cnt[L]; k++) {
                double a = base * Math.PI / 180.0 + k * (Math.PI * 2 / cnt[L]);
                float gx = kx + (float) Math.cos(a) * ringR * lr[L];
                float gy = ky + (float) Math.sin(a) * ringR * lr[L];
                double spin = -base * (lr[L] / gr[L]) + k * 51.0 + t * (6.0 - L * 1.6) * (L % 2 == 0 ? 1 : -1);
                drawDomeGear(c, gx, gy, ringR * gr[L], spin, la[L] * ea, (k + L) % 3);
            }
        }
        // the bottom of the well: one big slow gear, barely lit
        drawDomeGear(c, kx, ky, ringR * 0.115f, t * 2.2, 0.16f * ea, 0);
    }

    // v0.52: the gear ball's layout — chains of rim-touching
    // gears walked across the sphere, sizes spread wide, each
    // gear counter-rotating against its chain neighbours like
    // a meshed train, sparse enough to see through the ball
    private float[] ballDir, ballRadF, ballPhase, ballSpin;
    private int[] ballStyle;
    private int ballN = 0;

    private static float[] rotVecF(float[] v, float[] ax, float ang) {
        double cA = Math.cos(ang), sA = Math.sin(ang);
        double dot = ax[0] * v[0] + ax[1] * v[1] + ax[2] * v[2];
        return new float[]{
            (float) (v[0] * cA + (ax[1] * v[2] - ax[2] * v[1]) * sA + ax[0] * dot * (1 - cA)),
            (float) (v[1] * cA + (ax[2] * v[0] - ax[0] * v[2]) * sA + ax[1] * dot * (1 - cA)),
            (float) (v[2] * cA + (ax[0] * v[1] - ax[1] * v[0]) * sA + ax[2] * dot * (1 - cA))};
    }

    private static float[] normF(float x, float y, float z) {
        double l = Math.sqrt(x * x + y * y + z * z);
        if (l < 1e-6) return new float[]{1, 0, 0};
        return new float[]{(float) (x / l), (float) (y / l), (float) (z / l)};
    }

    private void initBallGears() {
        java.util.Random rnd = new java.util.Random(seedOuter);
        final int N = 64;
        final float orbit = 0.335f;
        ballDir = new float[N * 3];
        ballRadF = new float[N];
        ballPhase = new float[N];
        ballSpin = new float[N];
        ballStyle = new int[N];
        int placed = 0, chain = 0;
        while (placed < N) {
            double sy = 1.0 - ((chain * 5 + 2) % 12) / 11.0 * 2.0;
            double sr = Math.sqrt(Math.max(0, 1 - sy * sy));
            double st = (chain * 5 + 2) * 2.399963;
            float[] d = new float[]{(float) (Math.cos(st) * sr), (float) sy, (float) (Math.sin(st) * sr)};
            float[] prev = null;
            float rPrev = 0;
            int len = 7 + rnd.nextInt(4);
            int chainSign = (chain % 2 == 0) ? 1 : -1;
            for (int k = 0; k < len && placed < N; k++) {
                float r;
                if (placed == 0) r = 0.104f;
                else if (placed == 1) r = 0.094f;
                else if (placed == 2) r = 0.086f;
                else r = 0.030f + 0.072f * (float) Math.pow(rnd.nextFloat(), 1.35);
                if (prev != null) {
                    float step = (rPrev + r) * 0.90f / orbit;
                    float[] rv = normF(rnd.nextFloat() * 2 - 1, rnd.nextFloat() * 2 - 1, rnd.nextFloat() * 2 - 1);
                    float[] axis = normF(prev[1] * rv[2] - prev[2] * rv[1],
                                         prev[2] * rv[0] - prev[0] * rv[2],
                                         prev[0] * rv[1] - prev[1] * rv[0]);
                    d = rotVecF(prev, axis, step);
                }
                ballDir[placed * 3] = d[0]; ballDir[placed * 3 + 1] = d[1]; ballDir[placed * 3 + 2] = d[2];
                ballRadF[placed] = r;
                ballPhase[placed] = rnd.nextFloat() * 360f;
                ballSpin[placed] = chainSign * ((k % 2 == 0) ? 1f : -1f) * 14f * (0.07f / r);
                // v0.53: mid-size gears in the mix are thin
                // hollow gears — solid pinions and heroes stay
                ballStyle[placed] = (r >= 0.075f || placed % 4 == 1) ? -1 : (placed * 7 + placed / 3) % 4;
                prev = d; rPrev = r;
                placed++;
            }
            chain++;
        }
        // gentle relaxation: no two gears closer than 80% of
        // rim-touching, so chains kiss but never swallow each other
        for (int pass = 0; pass < 3; pass++) {
            for (int i = 0; i < N; i++) {
                for (int j = i + 1; j < N; j++) {
                    float ax = ballDir[i * 3], ay = ballDir[i * 3 + 1], az = ballDir[i * 3 + 2];
                    float bx = ballDir[j * 3], by = ballDir[j * 3 + 1], bz = ballDir[j * 3 + 2];
                    float dx = ax - bx, dy = ay - by, dz = az - bz;
                    float chord = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                    float minChord = (ballRadF[i] + ballRadF[j]) * 0.84f / orbit;
                    if (chord < minChord && chord > 1e-4f) {
                        float push = (minChord - chord) * 0.5f / chord;
                        float[] na = normF(ax + dx * push, ay + dy * push, az + dz * push);
                        float[] nb = normF(bx - dx * push, by - dy * push, bz - dz * push);
                        ballDir[i * 3] = na[0]; ballDir[i * 3 + 1] = na[1]; ballDir[i * 3 + 2] = na[2];
                        ballDir[j * 3] = nb[0]; ballDir[j * 3 + 1] = nb[1]; ballDir[j * 3 + 2] = nb[2];
                    }
                }
            }
        }
        ballN = placed;
    }

    private void drawGearBall(Canvas c, float kx, float ky, float ea, double t, boolean front) {
        if (rotM == null) return;
        if (ballDir == null) initBallGears();
        final int NB = ballN;
        float[] px = new float[NB], py = new float[NB], pz = new float[NB];
        for (int i = 0; i < NB; i++) {
            double bx = ballDir[i * 3], by = ballDir[i * 3 + 1], bz = ballDir[i * 3 + 2];
            double x2 = rotM[0] * bx + rotM[1] * by + rotM[2] * bz;
            double y2 = rotM[3] * bx + rotM[4] * by + rotM[5] * bz;
            double z2 = rotM[6] * bx + rotM[7] * by + rotM[8] * bz;
            double s = 1.0 / (1.0 - 0.42 * z2);
            px[i] = (float) (x2 * s); py[i] = (float) (y2 * s); pz[i] = (float) z2;
        }
        Integer[] order = new Integer[NB];
        for (int i = 0; i < NB; i++) order[i] = i;
        java.util.Arrays.sort(order, (a, b) -> Float.compare(pz[a], pz[b]));
        for (int oi = 0; oi < NB; oi++) {
            int i = order[oi];
            if ((pz[i] >= 0) != front) continue;
            double s = 1.0 / (1.0 - 0.42 * pz[i]);
            float gx = kx + px[i] * ringR * 0.335f;
            float gy = ky + py[i] * ringR * 0.335f;
            float size = ballRadF[i];
            float alpha = (float) (0.16 + 0.84 * (pz[i] + 1) / 2.0) * ea;
            float squash = (float) Math.max(0.30, Math.abs(pz[i]));
            float phi = (float) Math.toDegrees(Math.atan2(py[i], px[i])) + 90f;
            c.save();
            c.translate(gx, gy);
            c.rotate(phi);
            c.scale((float) s, (float) (s * squash));
            double bang = clkOuter * ballSpin[i] + ballPhase[i];
            if (ballStyle[i] < 0) {
                drawDomeGearV(c, 0, 0, ringR * size, bang, alpha, i % 3, (i * 7 + 3) % 9);
            } else {
                // v0.53: thin hollow gears in the mix — the open
                // bore keeps the ball see-through at this density
                drawHollowGear(c, 0, 0, ringR * size, bang, alpha, i % 3, ballStyle[i]);
            }
            c.restore();
        }
        // v0.67: Jeff — the static core gear at the heart of
        // the ball (the one the date hand used to pivot on)
        // is removed; the core shell orbits the empty centre
    }

    // v0.54: the second ball — a smaller gear ball inside the
    // first, tumbling the opposite way: its frame is the
    // transpose (the inverse) of the sphere's own rotation,
    // plus a slow counter-drift of its own
    private float[] inDir, inRadF, inPhase, inSpin;
    private int[] inStyle;
    private int inN = 0;

    private void initInnerBallGears() {
        java.util.Random rnd = new java.util.Random(seedInner);
        final int N = 32;
        final float orbit = 0.20f;
        inDir = new float[N * 3];
        inRadF = new float[N];
        inPhase = new float[N];
        inSpin = new float[N];
        inStyle = new int[N];
        int placed = 0, chain = 0;
        while (placed < N) {
            double sy = 1.0 - ((chain * 7 + 3) % 12) / 11.0 * 2.0;
            double sr = Math.sqrt(Math.max(0, 1 - sy * sy));
            double st = (chain * 7 + 3) * 2.399963;
            float[] d = new float[]{(float) (Math.cos(st) * sr), (float) sy, (float) (Math.sin(st) * sr)};
            float[] prev = null;
            float rPrev = 0;
            int len = 6 + rnd.nextInt(3);
            int chainSign = (chain % 2 == 0) ? -1 : 1;
            for (int k = 0; k < len && placed < N; k++) {
                float r;
                if (placed == 0) r = 0.058f;
                else if (placed == 1) r = 0.052f;
                else if (placed == 2) r = 0.047f;
                else r = 0.018f + 0.040f * (float) Math.pow(rnd.nextFloat(), 1.3);
                if (prev != null) {
                    float step = (rPrev + r) * 0.90f / orbit;
                    float[] rv = normF(rnd.nextFloat() * 2 - 1, rnd.nextFloat() * 2 - 1, rnd.nextFloat() * 2 - 1);
                    float[] axis = normF(prev[1] * rv[2] - prev[2] * rv[1],
                                         prev[2] * rv[0] - prev[0] * rv[2],
                                         prev[0] * rv[1] - prev[1] * rv[0]);
                    d = rotVecF(prev, axis, step);
                }
                inDir[placed * 3] = d[0]; inDir[placed * 3 + 1] = d[1]; inDir[placed * 3 + 2] = d[2];
                inRadF[placed] = r;
                inPhase[placed] = rnd.nextFloat() * 360f;
                inSpin[placed] = chainSign * ((k % 2 == 0) ? 1f : -1f) * 11f * (0.07f / r);
                inStyle[placed] = (r >= 0.044f || placed % 4 == 1) ? -1 : (placed * 7 + placed / 3) % 4;
                prev = d; rPrev = r;
                placed++;
            }
            chain++;
        }
        for (int pass = 0; pass < 3; pass++) {
            for (int i = 0; i < N; i++) {
                for (int j = i + 1; j < N; j++) {
                    float ax = inDir[i * 3], ay = inDir[i * 3 + 1], az = inDir[i * 3 + 2];
                    float bx = inDir[j * 3], by = inDir[j * 3 + 1], bz = inDir[j * 3 + 2];
                    float dx = ax - bx, dy = ay - by, dz = az - bz;
                    float chord = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                    float minChord = (inRadF[i] + inRadF[j]) * 0.84f / orbit;
                    if (chord < minChord && chord > 1e-4f) {
                        float push = (minChord - chord) * 0.5f / chord;
                        float[] na = normF(ax + dx * push, ay + dy * push, az + dz * push);
                        float[] nb = normF(bx - dx * push, by - dy * push, bz - dz * push);
                        inDir[i * 3] = na[0]; inDir[i * 3 + 1] = na[1]; inDir[i * 3 + 2] = na[2];
                        inDir[j * 3] = nb[0]; inDir[j * 3 + 1] = nb[1]; inDir[j * 3 + 2] = nb[2];
                    }
                }
            }
        }
        inN = placed;
    }

    private void drawInnerBall(Canvas c, float kx, float ky, float ea, double t, boolean front) {
        if (rotM == null) return;
        if (inDir == null) initInnerBallGears();
        // the opposite tumble: transpose of the sphere's matrix
        // (its inverse), with a slow counter-drift on top
        float[] tr = new float[]{
            rotM[0], rotM[3], rotM[6],
            rotM[1], rotM[4], rotM[7],
            rotM[2], rotM[5], rotM[8]};
        float[] m = matMul(axisAngle(0.28f, 0.9f, 0.34f, driftInner), tr);
        final int NB = inN;
        float[] px = new float[NB], py = new float[NB], pz = new float[NB];
        for (int i = 0; i < NB; i++) {
            double bx = inDir[i * 3], by = inDir[i * 3 + 1], bz = inDir[i * 3 + 2];
            double x2 = m[0] * bx + m[1] * by + m[2] * bz;
            double y2 = m[3] * bx + m[4] * by + m[5] * bz;
            double z2 = m[6] * bx + m[7] * by + m[8] * bz;
            double s = 1.0 / (1.0 - 0.42 * z2);
            px[i] = (float) (x2 * s); py[i] = (float) (y2 * s); pz[i] = (float) z2;
        }
        Integer[] order = new Integer[NB];
        for (int i = 0; i < NB; i++) order[i] = i;
        java.util.Arrays.sort(order, (a, b) -> Float.compare(pz[a], pz[b]));
        for (int oi = 0; oi < NB; oi++) {
            int i = order[oi];
            if ((pz[i] >= 0) != front) continue;
            double s = 1.0 / (1.0 - 0.42 * pz[i]);
            float gx = kx + px[i] * ringR * 0.20f;
            float gy = ky + py[i] * ringR * 0.20f;
            float size = inRadF[i];
            float alpha = (float) (0.16 + 0.84 * (pz[i] + 1) / 2.0) * ea * 0.92f;
            float squash = (float) Math.max(0.30, Math.abs(pz[i]));
            float phi = (float) Math.toDegrees(Math.atan2(py[i], px[i])) + 90f;
            double bang = clkInner * inSpin[i] + inPhase[i];
            c.save();
            c.translate(gx, gy);
            c.rotate(phi);
            c.scale((float) s, (float) (s * squash));
            if (inStyle[i] < 0) {
                drawDomeGearV(c, 0, 0, ringR * size, bang, alpha, i % 3, (i * 7 + 3) % 9);
            } else {
                drawHollowGear(c, 0, 0, ringR * size, bang, alpha, i % 3, inStyle[i]);
            }
            c.restore();
        }
    }

    // v0.56: two more shells around the pair Jeff already has —
    // a big ball outside everything and a small core ball at
    // the heart. Four balls deep, four different motions: the
    // big ball follows the drag but drifts steadily about a
    // tilted axis; the outer ball rides the sphere exactly; the
    // inner ball tumbles on the inverse; the core ball follows
    // the drag while screwing backwards in its own frame.
    private static class GearShell {
        float[] dir, radF, phase, spin;
        int[] style;
        int n;
        float orbit;
    }
    private GearShell bigShell, coreShell;

    private GearShell makeShell(int seed, int count, float orbit, float rMin, float rMax,
                                  float h0, float h1, float h2, float spinK, float heroSolid,
                                  int lenBase, int lenVar) {
        GearShell sh = new GearShell();
        java.util.Random rnd = new java.util.Random(seed);
        sh.orbit = orbit;
        sh.dir = new float[count * 3];
        sh.radF = new float[count];
        sh.phase = new float[count];
        sh.spin = new float[count];
        sh.style = new int[count];
        int placed = 0, chain = 0;
        while (placed < count) {
            double sy = 1.0 - ((chain * 5 + 2) % 12) / 11.0 * 2.0;
            double sr = Math.sqrt(Math.max(0, 1 - sy * sy));
            double st = (chain * 5 + 2) * 2.399963;
            float[] d = new float[]{(float) (Math.cos(st) * sr), (float) sy, (float) (Math.sin(st) * sr)};
            float[] prev = null;
            float rPrev = 0;
            int len = lenBase + rnd.nextInt(lenVar);
            int chainSign = (chain % 2 == 0) ? 1 : -1;
            for (int k = 0; k < len && placed < count; k++) {
                float r;
                if (placed == 0) r = h0;
                else if (placed == 1) r = h1;
                else if (placed == 2) r = h2;
                else r = rMin + (rMax - rMin) * (float) Math.pow(rnd.nextFloat(), 1.35);
                if (prev != null) {
                    float step = (rPrev + r) * 0.90f / orbit;
                    float[] rv = normF(rnd.nextFloat() * 2 - 1, rnd.nextFloat() * 2 - 1, rnd.nextFloat() * 2 - 1);
                    float[] axis = normF(prev[1] * rv[2] - prev[2] * rv[1],
                                         prev[2] * rv[0] - prev[0] * rv[2],
                                         prev[0] * rv[1] - prev[1] * rv[0]);
                    d = rotVecF(prev, axis, step);
                }
                sh.dir[placed * 3] = d[0]; sh.dir[placed * 3 + 1] = d[1]; sh.dir[placed * 3 + 2] = d[2];
                sh.radF[placed] = r;
                sh.phase[placed] = rnd.nextFloat() * 360f;
                sh.spin[placed] = chainSign * ((k % 2 == 0) ? 1f : -1f) * spinK * (0.07f / r);
                sh.style[placed] = (r >= heroSolid || placed % 4 == 1) ? -1 : (placed * 7 + placed / 3) % 4;
                prev = d; rPrev = r;
                placed++;
            }
            chain++;
        }
        for (int pass = 0; pass < 3; pass++) {
            for (int i = 0; i < count; i++) {
                for (int j = i + 1; j < count; j++) {
                    float ax = sh.dir[i * 3], ay = sh.dir[i * 3 + 1], az = sh.dir[i * 3 + 2];
                    float bx = sh.dir[j * 3], by = sh.dir[j * 3 + 1], bz = sh.dir[j * 3 + 2];
                    float dx = ax - bx, dy = ay - by, dz = az - bz;
                    float chord = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                    float minChord = (sh.radF[i] + sh.radF[j]) * 0.84f / orbit;
                    if (chord < minChord && chord > 1e-4f) {
                        float push = (minChord - chord) * 0.5f / chord;
                        float[] na = normF(ax + dx * push, ay + dy * push, az + dz * push);
                        float[] nb = normF(bx - dx * push, by - dy * push, bz - dz * push);
                        sh.dir[i * 3] = na[0]; sh.dir[i * 3 + 1] = na[1]; sh.dir[i * 3 + 2] = na[2];
                        sh.dir[j * 3] = nb[0]; sh.dir[j * 3 + 1] = nb[1]; sh.dir[j * 3 + 2] = nb[2];
                    }
                }
            }
        }
        sh.n = placed;
        return sh;
    }

    private void drawShell(Canvas c, int frameKind, float kx, float ky, float ea, double t, boolean front) {
        if (rotM == null) return;
        GearShell sh;
        float[] m;
        if (frameKind == 0) {
            if (bigShell == null) bigShell = makeShell(seedBig, 48, 0.3975f, 0.040f, 0.115f,
                    0.128f, 0.118f, 0.108f, 9f, 0.100f, 7, 4);
            sh = bigShell;
            m = matMul(axisAngle(0.9f, 0.35f, 0.55f, driftBig), rotM);
        } else {
            if (coreShell == null) coreShell = makeShell(seedCore, 20, 0.115f, 0.014f, 0.040f,
                    0.042f, 0.038f, 0.034f, 16f, 0.032f, 4, 2);
            sh = coreShell;
            m = matMul(rotM, axisAngle(-0.4f, 0.75f, -0.5f, driftCore));
        }
        final int NB = sh.n;
        float[] px = new float[NB], py = new float[NB], pz = new float[NB];
        for (int i = 0; i < NB; i++) {
            double bx = sh.dir[i * 3], by = sh.dir[i * 3 + 1], bz = sh.dir[i * 3 + 2];
            double x2 = m[0] * bx + m[1] * by + m[2] * bz;
            double y2 = m[3] * bx + m[4] * by + m[5] * bz;
            double z2 = m[6] * bx + m[7] * by + m[8] * bz;
            double s = 1.0 / (1.0 - 0.42 * z2);
            px[i] = (float) (x2 * s); py[i] = (float) (y2 * s); pz[i] = (float) z2;
        }
        Integer[] order = new Integer[NB];
        for (int i = 0; i < NB; i++) order[i] = i;
        java.util.Arrays.sort(order, (a, b) -> Float.compare(pz[a], pz[b]));
        for (int oi = 0; oi < NB; oi++) {
            int i = order[oi];
            if ((pz[i] >= 0) != front) continue;
            double s = 1.0 / (1.0 - 0.42 * pz[i]);
            float gx = kx + px[i] * ringR * sh.orbit;
            float gy = ky + py[i] * ringR * sh.orbit;
            float size = sh.radF[i];
            float alpha = (float) (0.16 + 0.84 * (pz[i] + 1) / 2.0) * ea * 0.95f;
            float squash = (float) Math.max(0.30, Math.abs(pz[i]));
            float phi = (float) Math.toDegrees(Math.atan2(py[i], px[i])) + 90f;
            double bang = (frameKind == 0 ? clkBig : clkCore) * sh.spin[i] + sh.phase[i];
            c.save();
            c.translate(gx, gy);
            c.rotate(phi);
            c.scale((float) s, (float) (s * squash));
            if (sh.style[i] < 0) {
                drawDomeGearV(c, 0, 0, ringR * size, bang, alpha, i % 3, (i * 7 + 3) % 9);
            } else {
                drawHollowGear(c, 0, 0, ringR * size, bang, alpha, i % 3, sh.style[i]);
            }
            c.restore();
        }
    }

    // ---------- Control Hub (v0.12) ----------
    /** Ask Android to make Gearworks the home app (RoleManager dialog,
     *  falling back to the default-apps settings page). */
    void requestSetHome() {
        android.content.Context ctx = getContext();
        if (ctx instanceof MainActivity) { ((MainActivity) ctx).requestHomeRole(); return; }
        try { ctx.startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)); }
        catch (Exception ignored) { }
    }

    private void buildDrawerApps() {
        drawerApps.clear();
        try {
            PackageManager pm = getContext().getPackageManager();
            for (Slot s : slots) {
                if (s.isApps || s.isAdd || s.launch == null) continue;
                ResolveInfo ri = pm.resolveActivity(s.launch, 0);
                if (ri == null) continue;
                DrawerApp da = new DrawerApp();
                da.label = String.valueOf(ri.loadLabel(pm));
                da.launch = s.launch;
                da.bmp = s.bmp;
                drawerApps.add(da);
                if (drawerApps.size() >= 12) break;
            }
        } catch (Exception ignored) { }
    }

    /** One holographic panel: hard dark body, glowing edges, anime
     *  corner brackets, a title strip with cycling status ticks. */
    /** Jeff v0.30: a panel body SHAPED around the big side gears — a
     *  circular bite is cut from each edge a gear overlaps, so the
     *  panels look built with the gears, not in front of them. */
    private Path panelPath(float x, float y, float w, float h, float inset) {
        Path bp = new Path();
        bp.addRect(x + inset, y + inset, x + w - inset, y + h - inset, Path.Direction.CW);
        if (notchOn) {
            float[][] gs = {{ntLx, ntLy, ntLr}, {ntRx, ntRy, ntRr}};
            for (float[] g : gs) {
                if (g[0] > x - g[2] && g[0] < x + w + g[2] && g[1] > y - g[2] && g[1] < y + h + g[2]) {
                    Path circ = new Path();
                    circ.addCircle(g[0], g[1], g[2], Path.Direction.CW);
                    try { bp.op(circ, Path.Op.DIFFERENCE); } catch (Exception ignored) { }
                }
            }
        }
        return bp;
    }

    private void drawPanel(Canvas c, float x, float y, float w, float h, String title,
                           int ar, int ag, int ab, float e, double t, boolean terminal) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (110 * e), 0, 0, 0));
        c.drawRect(x + u * 0.009f, y + u * 0.011f, x + w + u * 0.009f, y + h + u * 0.011f, p);
        p.setColor(Color.argb((int) (236 * e), 26, 17, 10));
        Path body = notchOn ? panelPath(x, y, w, h, 0f) : null;
        if (body != null) { c.save(); c.clipPath(body); }
        c.drawRect(x, y, x + w, y + h, p);
        // walnut grain: faint horizontal streaks
        p.setColor(Color.argb((int) (26 * e), 0, 0, 0));
        for (int gLine = 1; gLine < 6; gLine++) {
            float gy2 = y + h * gLine / 6f + (float) Math.sin(x * 0.01f + gLine * 2.7f) * u * 0.004f;
            c.drawRect(x + 3, gy2, x + w - 3, gy2 + Math.max(1f, u * 0.0016f), p);
        }
        if (body != null) c.restore();
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1.6f, u * 0.0028f));
        pStroke.setColor(Color.argb((int) (235 * e), ar, ag, ab));
        if (body != null) c.drawPath(body, pStroke); else c.drawRect(x, y, x + w, y + h, pStroke);
        pStroke.setStrokeWidth(Math.max(1f, u * 0.0012f));
        pStroke.setColor(Color.argb((int) (55 * e), ar, ag, ab));
        if (body != null) c.drawPath(panelPath(x, y, w, h, u * 0.007f), pStroke);
        else c.drawRect(x + u * 0.007f, y + u * 0.007f, x + w - u * 0.007f, y + h - u * 0.007f, pStroke);
        // corner brackets
        float bl = u * 0.034f;
        pStroke.setStrokeWidth(Math.max(2.2f, u * 0.0042f));
        pStroke.setColor(Color.argb((int) (245 * e), 0xF0, 0xC0, 0x8A));
        float[][] cn = {{x, y, 1, 1}, {x + w, y, -1, 1}, {x, y + h, 1, -1}, {x + w, y + h, -1, -1}};
        for (float[] k : cn) {
            if (notchOn && (Math.hypot(k[0] - ntLx, k[1] - ntLy) < ntLr || Math.hypot(k[0] - ntRx, k[1] - ntRy) < ntRr)) continue;
            c.drawLine(k[0], k[1], k[0] + bl * k[2], k[1], pStroke);
            c.drawLine(k[0], k[1], k[0], k[1] + bl * k[3], pStroke);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (240 * e), 0xC7, 0x9A, 0x55));
            c.drawCircle(k[0] + bl * 0.55f * k[2], k[1] + bl * 0.55f * k[3], u * 0.0055f, p);
            p.setColor(Color.argb((int) (240 * e), 0x2A, 0x16, 0x06));
            c.drawCircle(k[0] + bl * 0.55f * k[2], k[1] + bl * 0.55f * k[3], u * 0.0022f, p);
        }
        // title strip
        float th = u * 0.052f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (52 * e), ar, ag, ab));
        if (body != null) { c.save(); c.clipPath(body); }
        c.drawRect(x + 2, y + 2, x + w - 2, y + th, p);
        if (body != null) c.restore();
        p.setTypeface(android.graphics.Typeface.MONOSPACE);
        p.setTextAlign(Paint.Align.LEFT);
        p.setTextSize(u * 0.026f);
        p.setColor(Color.argb((int) (238 * e), 0xD9, 0xF6, 0xFF));
        c.drawText(title, x + u * 0.018f, y + th * 0.70f, p);
        // status ticks cycling at the title's right end
        int lit = (int) (t * 7) % 8;
        for (int i = 0; i < 8; i++) {
            float txp = x + w - u * 0.030f - (7 - i) * u * 0.021f;
            p.setColor(Color.argb((int) ((i == lit ? 240 : 65) * e), ar, ag, ab));
            c.drawRect(txp, y + th * 0.30f, txp + u * 0.012f, y + th * 0.70f, p);
        }
        if (terminal) {
            // a scan dot travelling the left edge + a blinking eye
            float sy = y + (float) ((t * 0.13) % 1.0) * h;
            p.setColor(Color.argb((int) (230 * e), 0xA7, 0xF3, 0xD0));
            c.drawCircle(x + u * 0.0035f, sy, u * 0.0045f, p);
            float blink = (t % 1.0) < 0.62 ? 1f : 0.25f;
            p.setColor(Color.argb((int) (235 * blink * e), 0xFF, 0x6B, 0x74));
            c.drawCircle(x + w - u * 0.205f, y + th * 0.5f, u * 0.0055f, p);
        }
        p.setTypeface(android.graphics.Typeface.DEFAULT);
    }

    // ================= v0.21: the Control Hub, rebuilt =================
    private static final String[] SW_IDS = {"wifi", "bt", "torch", "air", "dnd", "loc", "rot", "hot", "pwr", "nfc", "data", "abr", "snd"};
    private static final String[] SW_LABELS = {"WI-FI", "BLUETOOTH", "TORCH", "AIRPLANE", "SILENCE", "LOCATION", "ROTATION", "HOTSPOT", "POWER SAVER", "NFC", "DATA SAVER", "AUTO-BRIGHT", "SOUND"};
    private final float[] dialAnim = {0f, 0f, 0f, 0f};

    private void loadSwOrder() {
        if (swLoaded) return;
        swLoaded = true;
        swOrder.clear();
        String saved = prefs().getString("hub_sw", "");
        if (saved != null && !saved.isEmpty()) {
            for (String s : saved.split(",")) if (!s.isEmpty()) swOrder.add(s);
        }
        if (swOrder.isEmpty()) for (String s : SW_IDS) swOrder.add(s);
        for (String s2 : SW_IDS) if (!swOrder.contains(s2)) swOrder.add(s2);
    }
    private void persistSw() {
        StringBuilder sb = new StringBuilder();
        for (String s : swOrder) { if (sb.length() > 0) sb.append(','); sb.append(s); }
        prefs().edit().putString("hub_sw", sb.toString()).apply();
    }
    private void refreshSwitchStates() {
        long now = SystemClock.uptimeMillis();
        if (now - swStateMs < 1000) return;
        swStateMs = now;
        try { android.os.PowerManager pm = (android.os.PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
              battSaver = pm != null && pm.isPowerSaveMode(); } catch (Exception ignored) { }
        try { android.nfc.NfcAdapter na = android.nfc.NfcAdapter.getDefaultAdapter(getContext());
              nfcOn = na != null && na.isEnabled(); } catch (Exception ignored) { }
        try { android.net.ConnectivityManager cm2 = (android.net.ConnectivityManager) getContext().getSystemService(Context.CONNECTIVITY_SERVICE);
              dataSaverOn = cm2 != null && cm2.getRestrictBackgroundStatus()
                  == android.net.ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED; } catch (Exception ignored) { }
        try { autoBright = Settings.System.getInt(getContext().getContentResolver(),
                  Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
                  == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC; } catch (Exception ignored) { }
    }
    private boolean swState(String id) {
        switch (id) {
            case "wifi": return wifiOn;
            case "bt": return btOn;
            case "torch": return torchOn;
            case "air": return airOn;
            case "dnd": return dndOn;
            case "loc": return locOn;
            case "rot": return rotLock;
            case "pwr": return battSaver;
            case "nfc": return nfcOn;
            case "data": return dataSaverOn;
            case "abr": return autoBright;
            case "snd": return soundOn;
            default: return false;
        }
    }
    private void swAction(String id) {
        switch (id) {
            case "snd":
                if (!soundLoaded) { soundLoaded = true; soundOn = prefs().getBoolean("sound_on", true); }
                soundOn = !soundOn;
                prefs().edit().putBoolean("sound_on", soundOn).apply();
                break;
            case "wifi":
                try { launch(new Intent("android.settings.panel.action.INTERNET_CONNECTIVITY")); }
                catch (Exception ex) { launch(new Intent(Settings.ACTION_WIFI_SETTINGS)); }
                break;
            case "bt":
                if (!btOn) launch(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
                else launch(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
                break;
            case "torch":
                try {
                    CameraManager cm = (CameraManager) getContext().getSystemService(Context.CAMERA_SERVICE);
                    if (cm != null) for (String cid : cm.getCameraIdList()) {
                        Boolean fl = cm.getCameraCharacteristics(cid)
                            .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);
                        if (fl != null && fl) { cm.setTorchMode(cid, !torchOn); torchOn = !torchOn; break; }
                    }
                } catch (Exception ignored) { }
                break;
            case "air": launch(new Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)); break;
            case "dnd":
                try {
                    android.app.NotificationManager nm = (android.app.NotificationManager)
                        getContext().getSystemService(Context.NOTIFICATION_SERVICE);
                    if (nm != null && nm.isNotificationPolicyAccessGranted()) {
                        nm.setInterruptionFilter(dndOn
                            ? android.app.NotificationManager.INTERRUPTION_FILTER_ALL
                            : android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY);
                        dndOn = !dndOn;
                    } else {
                        launch(new Intent("android.settings.NOTIFICATION_POLICY_ACCESS_SETTINGS"));
                    }
                } catch (Exception ex) { launch(new Intent("android.settings.ZEN_MODE_SETTINGS")); }
                break;
            case "loc": launch(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)); break;
            case "rot":
                try {
                    if (Settings.System.canWrite(getContext())) {
                        Settings.System.putInt(getContext().getContentResolver(),
                            Settings.System.ACCELEROMETER_ROTATION, rotLock ? 1 : 0);
                        rotLock = !rotLock;
                    } else launch(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        android.net.Uri.parse("package:" + getContext().getPackageName())));
                } catch (Exception ex) { launch(new Intent(Settings.ACTION_DISPLAY_SETTINGS)); }
                break;
            case "pwr":
                try {
                    Settings.Global.putInt(getContext().getContentResolver(), "low_power", battSaver ? 0 : 1);
                    battSaver = !battSaver;
                } catch (Exception ex) { launch(new Intent("android.settings.BATTERY_SAVER_SETTINGS")); }
                break;
            case "nfc": launch(new Intent(Settings.ACTION_NFC_SETTINGS)); break;
            case "data": launch(new Intent("android.settings.DATA_SAVER_SETTINGS")); break;
            case "abr":
                try {
                    if (Settings.System.canWrite(getContext())) {
                        Settings.System.putInt(getContext().getContentResolver(),
                            Settings.System.SCREEN_BRIGHTNESS_MODE,
                            autoBright ? Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                                       : Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC);
                        autoBright = !autoBright;
                    } else launch(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        android.net.Uri.parse("package:" + getContext().getPackageName())));
                } catch (Exception ex) { launch(new Intent(Settings.ACTION_DISPLAY_SETTINGS)); }
                break;
            case "hot": launch(new Intent("android.settings.TETHER_SETTINGS")); break;
        }
    }
    /** Long-press destination: each switch's own Settings page. */
    private void swSettings(String id) {
        switch (id) {
            case "wifi": launch(new Intent(Settings.ACTION_WIFI_SETTINGS)); break;
            case "bt": launch(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); break;
            case "torch":
                launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + getContext().getPackageName())));
                break;
            case "air": launch(new Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)); break;
            case "dnd": launch(new Intent("android.settings.ZEN_MODE_SETTINGS")); break;
            case "loc": launch(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)); break;
            case "rot": launch(new Intent(Settings.ACTION_DISPLAY_SETTINGS)); break;
            case "pwr": launch(new Intent("android.settings.BATTERY_SAVER_SETTINGS")); break;
            case "nfc": launch(new Intent(Settings.ACTION_NFC_SETTINGS)); break;
            case "data": launch(new Intent("android.settings.DATA_SAVER_SETTINGS")); break;
            case "abr": launch(new Intent(Settings.ACTION_DISPLAY_SETTINGS)); break;
            case "hot": launch(new Intent("android.settings.TETHER_SETTINGS")); break;
            case "snd": launch(new Intent(Settings.ACTION_SOUND_SETTINGS)); break;
        }
    }
    private void applySlider(int which, float v) {
        v = clamp(v, 0f, 1f);
        if (which == 0) {
            brightVal = v;
            try {
                android.view.Window win = ((android.app.Activity) getContext()).getWindow();
                android.view.WindowManager.LayoutParams lp = win.getAttributes();
                lp.screenBrightness = Math.max(0.02f, v);
                win.setAttributes(lp);
            } catch (Exception ignored) { }
        } else {
            volVal = v;
            try {
                AudioManager am = (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
                if (am != null) {
                    int mx = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(v * mx), 0);
                }
            } catch (Exception ignored) { }
        }
    }

    /** A brass gear for the hub's entrance machinery. */
    private void drawBrassGear(Canvas c, float cx, float cy, float r, double angDeg, float e) {
        c.save();
        c.translate(cx, cy);
        c.rotate((float) angDeg);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (235 * e), 0x8A, 0x5A, 0x24));
        int teeth = 9;
        for (int i = 0; i < teeth; i++) {
            c.save();
            c.rotate(i * (360f / teeth));
            c.drawRect(-r * 0.13f, -r * 1.18f, r * 0.13f, -r * 0.82f, p);
            c.restore();
        }
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(r * 0.30f);
        pStroke.setColor(Color.argb((int) (240 * e), 0xC7, 0x9A, 0x55));
        c.drawCircle(0, 0, r * 0.80f, pStroke);
        pStroke.setStrokeWidth(r * 0.07f);
        pStroke.setColor(Color.argb((int) (220 * e), 0x5E, 0x3A, 0x16));
        for (int i = 0; i < 5; i++) {
            double a = Math.toRadians(i * 72);
            c.drawLine(0, 0, (float) Math.cos(a) * r * 0.78f, (float) Math.sin(a) * r * 0.78f, pStroke);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (245 * e), 0xF0, 0xC0, 0x8A));
        c.drawCircle(0, 0, r * 0.24f, p);
        p.setColor(Color.argb((int) (245 * e), 0x8E, 0x1F, 0x2F));
        c.drawCircle(0, 0, r * 0.10f, p);
        c.restore();
    }

    /** A vertical deployment arm dropping from the top edge to a panel corner. */
    private void drawTopArm(Canvas c, float x, float panelTopY, float e, float armOut) {
        float clawY = panelTopY - armOut * (panelTopY + u * 0.14f);
        float alpha = e * (1f - armOut * 0.75f);
        if (alpha <= 0.01f || clawY < -u * 0.05f) return;
        int a = (int) (235 * alpha);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(a, 0x4A, 0x32, 0x14));
        c.drawRoundRect(x - u * 0.030f, -u * 0.004f, x + u * 0.030f, u * 0.030f, u * 0.006f, u * 0.006f, p);
        p.setColor(Color.argb(a, 0x6E, 0x45, 0x1E));
        c.drawRoundRect(x - u * 0.015f, u * 0.028f, x + u * 0.015f, u * 0.105f, u * 0.007f, u * 0.007f, p);
        p.setColor(Color.argb(a, 0xD9, 0xB8, 0x78));
        c.drawRect(x - u * 0.015f, u * 0.028f, x + u * 0.015f, u * 0.042f, p);
        for (int s = -1; s <= 1; s += 2) {
            float bx = x + s * u * 0.017f;
            p.setColor(Color.argb(a, 0x8A, 0x5A, 0x24));
            c.drawRect(bx - u * 0.0055f, u * 0.02f, bx + u * 0.0055f, clawY, p);
            p.setColor(Color.argb(a, 0xF7, 0xCD, 0x9E));
            c.drawRect(bx - u * 0.0055f, u * 0.02f, bx - u * 0.0018f, clawY, p);
        }
        float jy = (u * 0.10f + clawY) / 2f;
        p.setColor(Color.argb(a, 0x5E, 0x3A, 0x16));
        c.drawCircle(x, jy, u * 0.024f, p);
        p.setColor(Color.argb(a, 0xC7, 0x9A, 0x55));
        c.drawCircle(x, jy, u * 0.0165f, p);
        p.setColor(Color.argb(a, 0x8E, 0x1F, 0x2F));
        c.drawCircle(x, jy, u * 0.0065f, p);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(u * 0.0070f);
        pStroke.setColor(Color.argb(a, 0xC7, 0x9A, 0x55));
        for (int s = -1; s <= 1; s += 2) {
            Path claw = new Path();
            claw.moveTo(x + s * u * 0.036f, clawY - u * 0.030f);
            claw.lineTo(x + s * u * 0.036f, clawY);
            claw.lineTo(x + s * u * 0.016f, clawY);
            c.drawPath(claw, pStroke);
        }
    }

    /** One at-a-glance dial: brass rim, ticks, an animated needle. */
    private void drawDial(Canvas c, int slot, float cx, float cy, float r, float pct,
                          String label, String value, float e) {
        dialAnim[slot] += (clamp(pct, 0f, 100f) - dialAnim[slot]) * 0.10f;
        float v = dialAnim[slot];
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (90 * e), 0, 0, 0));
        c.drawCircle(cx + u * 0.004f, cy + u * 0.006f, r, p);
        p.setColor(Color.argb((int) (240 * e), 0x1C, 0x11, 0x08));
        c.drawCircle(cx, cy, r, p);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(r * 0.13f);
        pStroke.setColor(Color.argb((int) (245 * e), 0xC7, 0x9A, 0x55));
        c.drawCircle(cx, cy, r * 0.93f, pStroke);
        pStroke.setStrokeWidth(Math.max(1f, u * 0.0016f));
        for (int i = 0; i <= 10; i++) {
            double a = Math.toRadians(135 + i * 27);
            float r0 = r * 0.66f, r1 = r * (i % 5 == 0 ? 0.80f : 0.74f);
            pStroke.setColor(Color.argb((int) (200 * e), 0xE8, 0xD9, 0xA0));
            c.drawLine(cx + (float) Math.cos(a) * r0, cy + (float) Math.sin(a) * r0,
                       cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1, pStroke);
        }
        double na = Math.toRadians(135 + 270 * (v / 100.0));
        pStroke.setStrokeWidth(r * 0.075f);
        pStroke.setStrokeCap(Paint.Cap.ROUND);
        pStroke.setColor(Color.argb((int) (245 * e), 0xFF, 0xC4, 0x4D));
        c.drawLine(cx - (float) Math.cos(na) * r * 0.18f, cy - (float) Math.sin(na) * r * 0.18f,
                   cx + (float) Math.cos(na) * r * 0.62f, cy + (float) Math.sin(na) * r * 0.62f, pStroke);
        pStroke.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (245 * e), 0xF0, 0xC0, 0x8A));
        c.drawCircle(cx, cy, r * 0.13f, p);
        p.setColor(Color.argb((int) (245 * e), 0x8E, 0x1F, 0x2F));
        c.drawCircle(cx, cy, r * 0.055f, p);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(android.graphics.Typeface.MONOSPACE);
        p.setTextSize(r * 0.30f);
        p.setColor(Color.argb((int) (245 * e), 0xFF, 0xE3, 0xC2));
        c.drawText(value, cx, cy + r * 1.28f, p);
        p.setTextSize(r * 0.235f);
        p.setColor(Color.argb((int) (200 * e), 0xC7, 0x9A, 0x55));
        c.drawText(label, cx, cy + r * 1.56f, p);
        p.setTextAlign(Paint.Align.LEFT);
        p.setTypeface(android.graphics.Typeface.DEFAULT);
    }

    private void drawSwitchGlyph(Canvas c, String id, float cx, float cy, float s, boolean on, float e) {
        int cr = on ? 0xFF : 0x9A, cg = on ? 0xC4 : 0x8C, cb = on ? 0x4D : 0x74;
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1.6f, u * 0.0038f));
        pStroke.setStrokeCap(Paint.Cap.ROUND);
        pStroke.setColor(Color.argb((int) (245 * e), cr, cg, cb));
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (245 * e), cr, cg, cb));
        switch (id) {
            case "wifi":
                for (int i = 0; i < 3; i++) {
                    float rr = s * (0.34f + i * 0.27f);
                    RectF ov = new RectF(cx - rr, cy + s * 0.42f - rr, cx + rr, cy + s * 0.42f + rr);
                    c.drawArc(ov, -155f, 130f, false, pStroke);
                }
                c.drawCircle(cx, cy + s * 0.42f, s * 0.10f, p);
                break;
            case "bt": {
                Path bp2 = new Path();
                bp2.moveTo(cx, cy - s * 0.8f);
                bp2.lineTo(cx + s * 0.52f, cy - s * 0.36f);
                bp2.lineTo(cx - s * 0.05f, cy + s * 0.05f);
                bp2.lineTo(cx + s * 0.52f, cy + s * 0.46f);
                bp2.lineTo(cx, cy + s * 0.8f);
                bp2.lineTo(cx, cy - s * 0.8f);
                bp2.moveTo(cx - s * 0.05f, cy + s * 0.05f);
                bp2.lineTo(cx - s * 0.45f, cy - s * 0.42f);
                bp2.moveTo(cx - s * 0.05f, cy + s * 0.05f);
                bp2.lineTo(cx - s * 0.45f, cy + s * 0.52f);
                c.drawPath(bp2, pStroke);
                break;
            }
            case "torch": {
                Path bolt = new Path();
                bolt.moveTo(cx + s * 0.14f, cy - s * 0.85f);
                bolt.lineTo(cx - s * 0.40f, cy + s * 0.16f);
                bolt.lineTo(cx - s * 0.03f, cy + s * 0.16f);
                bolt.lineTo(cx - s * 0.14f, cy + s * 0.85f);
                bolt.lineTo(cx + s * 0.40f, cy - s * 0.16f);
                bolt.lineTo(cx + s * 0.03f, cy - s * 0.16f);
                bolt.close();
                c.drawPath(bolt, p);
                break;
            }
            case "air": {
                Path plane = new Path();
                plane.moveTo(cx - s * 0.72f, cy + s * 0.12f);
                plane.lineTo(cx + s * 0.78f, cy - s * 0.58f);
                plane.lineTo(cx + s * 0.28f, cy + s * 0.72f);
                plane.lineTo(cx + s * 0.06f, cy + s * 0.18f);
                plane.close();
                c.drawPath(plane, pStroke);
                break;
            }
            case "dnd": {
                Path moon = new Path();
                moon.addCircle(cx, cy, s * 0.62f, Path.Direction.CW);
                moon.addCircle(cx + s * 0.32f, cy - s * 0.24f, s * 0.50f, Path.Direction.CW);
                moon.setFillType(Path.FillType.EVEN_ODD);
                p.setStyle(Paint.Style.FILL);
                c.drawPath(moon, p);
                break;
            }
            case "loc":
                c.drawCircle(cx, cy - s * 0.16f, s * 0.42f, pStroke);
                c.drawCircle(cx, cy - s * 0.16f, s * 0.13f, p);
                Path pin = new Path();
                pin.moveTo(cx - s * 0.30f, cy + s * 0.16f);
                pin.lineTo(cx + s * 0.30f, cy + s * 0.16f);
                pin.lineTo(cx, cy + s * 0.80f);
                pin.close();
                c.drawPath(pin, pStroke);
                break;
            case "rot": {
                RectF ov = new RectF(cx - s * 0.56f, cy - s * 0.56f, cx + s * 0.56f, cy + s * 0.56f);
                c.drawArc(ov, -40f, 285f, false, pStroke);
                Path ah = new Path();
                float axp = cx + s * 0.56f * (float) Math.cos(Math.toRadians(-40));
                float ayp = cy + s * 0.56f * (float) Math.sin(Math.toRadians(-40));
                ah.moveTo(axp + s * 0.20f, ayp - s * 0.05f);
                ah.lineTo(axp - s * 0.16f, ayp - s * 0.10f);
                ah.lineTo(axp - s * 0.02f, ayp + s * 0.24f);
                ah.close();
                c.drawPath(ah, p);
                break;
            }
            case "pwr": {
                c.drawRoundRect(cx - s * 0.62f, cy - s * 0.34f, cx + s * 0.44f, cy + s * 0.34f, s * 0.08f, s * 0.08f, pStroke);
                c.drawLine(cx + s * 0.58f, cy - s * 0.14f, cx + s * 0.58f, cy + s * 0.14f, pStroke);
                c.drawRect(cx - s * 0.50f, cy - s * 0.22f, cx + s * 0.02f, cy + s * 0.22f, p);
                Path leaf = new Path();
                leaf.moveTo(cx - s * 0.10f, cy - s * 0.60f);
                leaf.quadTo(cx + s * 0.44f, cy - s * 0.68f, cx + s * 0.40f, cy - s * 0.18f);
                leaf.quadTo(cx + s * 0.00f, cy - s * 0.14f, cx - s * 0.10f, cy - s * 0.60f);
                c.drawPath(leaf, pStroke);
                break;
            }
            case "nfc":
                for (int i = 0; i < 3; i++) {
                    float rr = s * (0.30f + i * 0.24f);
                    RectF ov = new RectF(cx - s * 0.52f - rr, cy - rr, cx - s * 0.52f + rr, cy + rr);
                    c.drawArc(ov, -52f, 104f, false, pStroke);
                }
                c.drawCircle(cx - s * 0.52f, cy, s * 0.10f, p);
                break;
            case "data": {
                c.drawLine(cx, cy - s * 0.62f, cx, cy + s * 0.14f, pStroke);
                Path ah2 = new Path();
                ah2.moveTo(cx - s * 0.30f, cy - s * 0.10f);
                ah2.lineTo(cx + s * 0.30f, cy - s * 0.10f);
                ah2.lineTo(cx, cy + s * 0.26f);
                ah2.close();
                c.drawPath(ah2, p);
                c.drawLine(cx - s * 0.55f, cy + s * 0.30f, cx - s * 0.55f, cy + s * 0.54f, pStroke);
                c.drawLine(cx + s * 0.55f, cy + s * 0.30f, cx + s * 0.55f, cy + s * 0.54f, pStroke);
                c.drawLine(cx - s * 0.55f, cy + s * 0.54f, cx + s * 0.55f, cy + s * 0.54f, pStroke);
                break;
            }
            case "abr":
                c.drawCircle(cx, cy, s * 0.30f, pStroke);
                for (int i = 0; i < 8; i++) {
                    double a = Math.toRadians(i * 45);
                    c.drawLine(cx + (float) Math.cos(a) * s * 0.45f, cy + (float) Math.sin(a) * s * 0.45f,
                               cx + (float) Math.cos(a) * s * 0.64f, cy + (float) Math.sin(a) * s * 0.64f, pStroke);
                }
                c.drawCircle(cx, cy, s * 0.12f, p);
                break;
            case "snd": {
                Path sp = new Path();
                sp.moveTo(cx - s * 0.55f, cy - s * 0.18f);
                sp.lineTo(cx - s * 0.22f, cy - s * 0.18f);
                sp.lineTo(cx + s * 0.18f, cy - s * 0.52f);
                sp.lineTo(cx + s * 0.18f, cy + s * 0.52f);
                sp.lineTo(cx - s * 0.22f, cy + s * 0.18f);
                sp.lineTo(cx - s * 0.55f, cy + s * 0.18f);
                sp.close();
                c.drawPath(sp, p);
                if (on) {
                    for (int i = 0; i < 2; i++) {
                        float rr = s * (0.42f + i * 0.24f);
                        RectF ov = new RectF(cx + s * 0.28f - rr, cy - rr, cx + s * 0.28f + rr, cy + rr);
                        c.drawArc(ov, -55f, 110f, false, pStroke);
                    }
                } else {
                    c.drawLine(cx + s * 0.30f, cy - s * 0.30f, cx + s * 0.72f, cy + s * 0.30f, pStroke);
                    c.drawLine(cx + s * 0.72f, cy - s * 0.30f, cx + s * 0.30f, cy + s * 0.30f, pStroke);
                }
                break;
            }
            default: // hot: broadcast
                c.drawCircle(cx, cy, s * 0.11f, p);
                for (int sd = -1; sd <= 1; sd += 2) {
                    for (int i = 0; i < 2; i++) {
                        float rr = s * (0.36f + i * 0.26f);
                        RectF ov = new RectF(cx - rr, cy - rr, cx + rr, cy + rr);
                        c.drawArc(ov, sd < 0 ? 125f : -55f, 110f, false, pStroke);
                    }
                }
                break;
        }
        pStroke.setStrokeCap(Paint.Cap.BUTT);
    }

    private void sectionTitle(Canvas c, float x, float y, String txt, float e) {
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(android.graphics.Typeface.MONOSPACE);
        p.setTextAlign(Paint.Align.LEFT);
        p.setTextSize(u * 0.023f);
        p.setColor(Color.argb((int) (215 * e), 0xC7, 0x9A, 0x55));
        c.drawText(txt, x, y, p);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1f, u * 0.0012f));
        pStroke.setColor(Color.argb((int) (90 * e), 0xC7, 0x9A, 0x55));
        float tw = p.measureText(txt);
        c.drawLine(x + tw + u * 0.012f, y - u * 0.008f, x + u * 0.90f, y - u * 0.008f, pStroke);
        p.setTypeface(android.graphics.Typeface.DEFAULT);
    }

    /** Small gears turning in a panel's four corners. */
    private void drawPanelGears(Canvas c, float x, float y, float w, float h, float e, double t) {
        float r = u * 0.0155f, in = u * 0.026f;
        drawBrassGear(c, x + in, y + in, r, t * 34, e);
        drawBrassGear(c, x + w - in, y + in, r, -t * 34, e);
        drawBrassGear(c, x + in, y + h - in, r, -t * 34, e);
        drawBrassGear(c, x + w - in, y + h - in, r, t * 34, e);
    }

    /** A meshing gear pair + end pinions riding in a gap between panels. */
    private void drawGapGears(Canvas c, float x, float w, float gapCy, float e, double t) {
        float cxm = x + w / 2f;
        drawBrassGear(c, cxm - u * 0.020f, gapCy, u * 0.0215f, t * 30, e);
        drawBrassGear(c, cxm + u * 0.016f, gapCy, u * 0.0155f, -t * 42, e);
        drawBrassGear(c, x + u * 0.030f, gapCy, u * 0.0105f, -t * 48, e);
        drawBrassGear(c, x + w - u * 0.030f, gapCy, u * 0.0105f, t * 48, e);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1f, u * 0.0014f));
        pStroke.setColor(Color.argb((int) (110 * e), 0xC7, 0x9A, 0x55));
        c.drawLine(x + u * 0.048f, gapCy, cxm - u * 0.048f, gapCy, pStroke);
        c.drawLine(cxm + u * 0.040f, gapCy, x + w - u * 0.048f, gapCy, pStroke);
    }


    // ==================== v0.27: THE TERMINAL ====================
    // A real command line in the hub: it expands to fill the stack,
    // runs commands, and spawns draggable steampunk data windows
    // (battery / wifi / memory / disk / sensors) with movie FX.
    private static class TermLine { String text; int rgb; TermLine(String s, int c) { text = s; rgb = c; } }
    private final ArrayList<TermLine> termLines = new ArrayList<>();
    private String termInput = "";
    private boolean termExpanded = false, termBooted = false;
    private float termProg = 0f;
    private float termX = 0, termY = 0, termW = 0, termH = 0;
    private boolean termEditShown = false;
    private float kbH = 0f; // live keyboard height from the Activity
    public void setKeyboardH(float px) { kbH = px; }
    private static final int TC_DEF = 0xA7F3D0, TC_CMD = 0xFFC44D, TC_ERR = 0xFF8A7A, TC_HDR = 0xF0C08A, TC_DIM = 0x9DB8AC;

    private static class TermWin {
        String kind, title;
        float x, y, w, h;
        long bornMs;
        // fake-hack session state
        final ArrayList<String> log = new ArrayList<>();
        long nextMs = 0;
        int stage = 0, seed = 7;
        TermWin(String k, String ti, float x, float y, float w, float h) {
            kind = k; title = ti; this.x = x; this.y = y; this.w = w; this.h = h;
            bornMs = SystemClock.uptimeMillis();
            seed = (int) (bornMs % 9973) + 7;
        }
    }
    private final ArrayList<TermWin> termWins = new ArrayList<>();
    private TermWin winDrag = null;
    private TermWin winResize = null;
    private float winDragDx = 0, winDragDy = 0;
    // FX state
    private long fxMatrixUntil = 0, fxDiscoUntil = 0;
    private final ArrayList<Long> fxPulses = new ArrayList<>();
    private final ArrayList<float[]> fxBursts = new ArrayList<>(); // x, y, bornMs
    private float fxGearBoost = 0f;
    private float gearFxOff = 0f;
    // sensors (live while a SENSORS window is open)
    private android.hardware.SensorManager senMgr = null;
    private boolean senOn = false;
    private float senAx = 0, senAy = 0, senAz = 0, senLux = -1, senMag = 0, senProx = -1;
    private final android.hardware.SensorEventListener senListener = new android.hardware.SensorEventListener() {
        public void onSensorChanged(android.hardware.SensorEvent ev) {
            switch (ev.sensor.getType()) {
                case android.hardware.Sensor.TYPE_ACCELEROMETER:
                    senAx = ev.values[0]; senAy = ev.values[1]; senAz = ev.values[2]; break;
                case android.hardware.Sensor.TYPE_LIGHT: senLux = ev.values[0]; break;
                case android.hardware.Sensor.TYPE_MAGNETIC_FIELD:
                    senMag = (float) Math.sqrt(ev.values[0] * ev.values[0] + ev.values[1] * ev.values[1] + ev.values[2] * ev.values[2]); break;
                case android.hardware.Sensor.TYPE_PROXIMITY: senProx = ev.values[0]; break;
            }
        }
        public void onAccuracyChanged(android.hardware.Sensor s, int a) { }
    };

    private void ensureSensors() {
        if (senOn) return;
        try {
            senMgr = (android.hardware.SensorManager) getContext().getSystemService(Context.SENSOR_SERVICE);
            if (senMgr == null) return;
            int[] types = {android.hardware.Sensor.TYPE_ACCELEROMETER, android.hardware.Sensor.TYPE_LIGHT,
                android.hardware.Sensor.TYPE_MAGNETIC_FIELD, android.hardware.Sensor.TYPE_PROXIMITY};
            for (int ty : types) {
                android.hardware.Sensor s = senMgr.getDefaultSensor(ty);
                if (s != null) senMgr.registerListener(senListener, s, android.hardware.SensorManager.SENSOR_DELAY_UI);
            }
            senOn = true;
        } catch (Exception ignored) { }
    }
    private void releaseSensorsIfUnused() {
        if (!senOn) return;
        for (TermWin w : termWins) if ("sensors".equals(w.kind)) return;
        try { senMgr.unregisterListener(senListener); } catch (Exception ignored) { }
        senOn = false;
    }

    // the README types itself in when the terminal opens
    private static final String[][] README_LINES = {
        {"  ███╗   ██╗███████╗██╗  ██╗██╗   ██╗███████╗", "H"},
        {"  ████╗  ██║██╔════╝╚██╗██╔╝██║   ██║██╔════╝", "H"},
        {"  ██╔██╗ ██║█████╗   ╚███╔╝ ██║   ██║███████╗", "H"},
        {"  ██║╚██╗██║██╔══╝   ██╔██╗ ██║   ██║╚════██║", "H"},
        {"  ██║ ╚████║███████╗██╔╝ ██╗╚██████╔╝███████║", "H"},
        {"  ╚═╝  ╚═══╝╚══════╝╚═╝  ╚═╝ ╚═════╝ ╚══════╝", "H"},
        {"         ⚙   N E X U S   T E R M I N A L   ⚙", "C"},
        {"", "D"},
        {"welcome, operator. this console runs your phone like a", "D"},
        {"movie control room — every gauge is real, every window", "D"},
        {"drags by its title bar, and the effects are pure cinema.", "D"},
        {"", "D"},
        {"▸ battery · wifi · memory · disk · sensors — live data", "D"},
        {"▸ hack — jack in. you know you want to.", "D"},
        {"▸ matrix · glitch · radar · fireworks · disco · orbit · donut", "D"},
        {"▸ torch · bright N · vol N — work the phone from here", "D"},
        {"", "D"},
        {"type HELP for the full command index. have fun.", "C"},
    };
    private boolean readmeTyping = false, readmeDone = false;
    private int readmeIdx = 0, readmeChar = 0;
    private void startReadme() {
        readmeTyping = true; readmeIdx = 0; readmeChar = 0;
    }
    private void flushReadme() {
        if (!readmeTyping) return;
        while (readmeIdx < README_LINES.length) {
            String s = README_LINES[readmeIdx][0];
            tprint(s, "H".equals(README_LINES[readmeIdx][1]) ? TC_HDR : "C".equals(README_LINES[readmeIdx][1]) ? TC_CMD : TC_DEF);
            readmeIdx++;
        }
        readmeTyping = false; readmeDone = true;
    }
    private void tickReadme() {
        if (!readmeTyping) return;
        int steps = 9; // ~9 chars per frame: a fast, eager typewriter
        while (steps-- > 0 && readmeTyping) {
            if (readmeIdx >= README_LINES.length) { readmeTyping = false; readmeDone = true; break; }
            String s = README_LINES[readmeIdx][0];
            readmeChar++;
            if (readmeChar >= s.length()) {
                tprint(s, "H".equals(README_LINES[readmeIdx][1]) ? TC_HDR : "C".equals(README_LINES[readmeIdx][1]) ? TC_CMD : TC_DEF);
                readmeIdx++; readmeChar = 0;
            }
        }
    }
    public void termSetInput(String s) { termInput = s != null ? s : ""; }
    public void termSubmit() {
        flushReadme();
        String cmd = termInput.trim();
        termInput = "";
        if (cmd.isEmpty()) return;
        tprint("> " + cmd, TC_CMD);
        termExec(cmd);
    }
    private void tprint(String s, int rgb) {
        termLines.add(new TermLine(s, rgb));
        while (termLines.size() > 120) termLines.remove(0);
    }
    private void termBoot() {
        termBooted = true;
        startReadme();
    }
    // v0.59: window geometry is remembered per kind — where you
    // leave a window, and how big you make it, is where and how
    // it reopens. Saved as fractions of the screen.
    private void saveWinGeom(TermWin w) {
        try {
            prefs().edit().putString("win_" + w.kind,
                (w.x / W) + "," + (w.y / H) + "," + (w.w / W) + "," + (w.h / H)).apply();
        } catch (Exception ignored) { }
    }
    private float[] loadWinGeom(String kind) {
        try {
            String s = prefs().getString("win_" + kind, null);
            if (s == null) return null;
            String[] parts = s.split(",");
            if (parts.length != 4) return null;
            return new float[]{Float.parseFloat(parts[0]) * W, Float.parseFloat(parts[1]) * H,
                Float.parseFloat(parts[2]) * W, Float.parseFloat(parts[3]) * H};
        } catch (Exception ex) { return null; }
    }
    // the first cascade spot that does not sit on a sibling
    private float[] freeSpot(float wdt, float h) {
        for (int k = 0; k < 8; k++) {
            float cx = hubMainX + (hubMainW - wdt) / 2f + k * u * 0.022f;
            float cy = H * 0.045f + u * 0.05f + k * u * 0.030f;
            boolean clash = false;
            for (TermWin o : termWins) {
                if (cx < o.x + o.w - u * 0.01f && cx + wdt > o.x + u * 0.01f
                        && cy < o.y + o.h - u * 0.01f && cy + h > o.y + u * 0.01f) { clash = true; break; }
            }
            if (!clash) return new float[]{cx, cy};
        }
        return new float[]{hubMainX + (hubMainW - wdt) / 2f + termWins.size() * u * 0.022f,
            H * 0.045f + u * 0.05f + termWins.size() * u * 0.030f};
    }

    private void spawnWin(String kind) {
        String title; float h;
        switch (kind) {
            case "battery": title = "BATTERY // POWER CELL"; h = u * 0.700f; break;
            case "wifi": title = "WI-FI // UPLINK"; h = u * 0.660f; break;
            case "memory": title = "MEMORY // RAM BANKS"; h = u * 0.680f; break;
            case "disk": title = "STORAGE // DISK VAULT"; h = u * 0.600f; break;
            case "sensors": title = "SENSORS // LIVE FEED"; h = u * 0.600f; break;
            case "sysinfo": title = "SYSTEM // MANIFEST"; h = u * 0.560f; break;
            case "help": title = "HELP // COMMAND INDEX"; h = u * 0.940f; break;
            case "fxmatrix": title = "FX // MATRIX RAIN"; h = u * 0.620f; break;
            case "fxfire": title = "FX // FIREWORKS"; h = u * 0.580f; break;
            case "fxpulse": title = "FX // SHOCKWAVE"; h = u * 0.540f; break;
            case "fxdisco": title = "FX // DISCO PROTOCOL"; h = u * 0.540f; break;
            case "fxspin": title = "FX // SPIN DRIVE"; h = u * 0.540f; break;
            case "fxglitch": title = "FX // GLITCH STORM"; h = u * 0.560f; break;
            case "fxradar": title = "FX // RADAR SWEEP"; h = u * 0.600f; break;
            case "fxwave": title = "FX // SPECTRUM"; h = u * 0.520f; break;
            case "fxorbit": title = "FX // ORBITAL"; h = u * 0.580f; break;
            case "fxdonut": title = "FX // ASCII DONUT"; h = u * 0.600f; break;
            case "fxscope": title = "FX // OSCILLOSCOPE"; h = u * 0.520f; break;
            case "fxeq": title = "FX // EQUALIZER"; h = u * 0.520f; break;
            case "fxwarp": title = "FX // WARP TUNNEL"; h = u * 0.580f; break;
            default: return;
        }
        for (TermWin w : termWins) if (w.kind.equals(kind)) { termWins.remove(w); termWins.add(w); return; }
        float wdt = Math.min(hubMainW * 0.94f, u * 0.86f);
        float[] saved = loadWinGeom(kind);
        if (saved != null) {
            termWins.add(new TermWin(kind, title, saved[0], saved[1], saved[2], saved[3]));
        } else {
            float[] spot = freeSpot(wdt, h);
            termWins.add(new TermWin(kind, title, spot[0], spot[1], wdt, h));
        }
        while (termWins.size() > 5) termWins.remove(0);
        if ("sensors".equals(kind)) ensureSensors();
        fxPulses.add(SystemClock.uptimeMillis());
    }
    private void spawnHack(String target) {
        String ti = "HACK // " + target.toUpperCase(java.util.Locale.US);
        float wdt = Math.min(hubMainW * 0.96f, u * 0.88f);
        float[] savedH = loadWinGeom("hack");
        TermWin w;
        if (savedH != null) {
            w = new TermWin("hack", ti, savedH[0], savedH[1], savedH[2], savedH[3]);
        } else {
            float[] spot = freeSpot(wdt, u * 0.66f);
            w = new TermWin("hack", ti, spot[0], spot[1], wdt, u * 0.66f);
        }
        w.nextMs = SystemClock.uptimeMillis() + 300;
        termWins.add(w);
        while (termWins.size() > 5) termWins.remove(0);
        fxPulses.add(SystemClock.uptimeMillis());
    }
    private int hrnd(TermWin w, int mod) {
        w.seed = (w.seed * 1103515245 + 12345) & 0x7FFFFFFF;
        return (int) (w.seed % mod);
    }
    private String hHex(TermWin w, int n) {
        String hexd = "0123456789ABCDEF";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(hexd.charAt(hrnd(w, 16)));
        return sb.toString();
    }
    private String hackLine(TermWin w) {
        int s = w.stage;
        String tgt = w.title.substring(7).toLowerCase(java.util.Locale.US);
        switch (s) {
            case 0: return "gearworks exploit framework v3.7 — operator gizmo";
            case 1: return "target acquired :: " + tgt + " @ 185." + hrnd(w, 200) + "." + hrnd(w, 250) + "." + hrnd(w, 250);
            case 2: return "resolving nodes… " + (3 + hrnd(w, 9)) + " relays, 2 dark, 1 honeypot (avoided)";
            case 3: return "spoofing MAC :: " + hHex(w, 2) + ":" + hHex(w, 2) + ":" + hHex(w, 2) + ":" + hHex(w, 2);
            case 4: return "TLS tunnel established — 4096-bit, zero logs";
            case 5: return "scanning ports… 22 open · 443 open · 8080 filtered";
            case 6: return "injecting payload :: 0x" + hHex(w, 6) + " … OK";
            case 7: return "firewall rule #4471 — analysing…";
            case 8: return "firewall rule #4471 — BYPASSED ▸";
            case 9: return "brute-forcing hash blocks…";
            case 10: return "hash block " + hHex(w, 8) + " — CRACKED";
            case 11: return "hash block " + hHex(w, 8) + " — CRACKED";
            case 12: return "credential cache dumped :: " + (40 + hrnd(w, 400)) + " entries";
            case 13: return "escalating privileges… user → admin → ROOT ▸";
            case 14: return "root shell open — welcome, operator";
            case 15: return "mapping data vaults… " + (2 + hrnd(w, 5)) + " vaults found";
            case 16: return "downloading shard A-" + hrnd(w, 90) + " :: " + (4 + hrnd(w, 30)) + "." + hrnd(w, 9) + " MB";
            case 17: return "downloading shard B-" + hrnd(w, 90) + " :: " + (4 + hrnd(w, 30)) + "." + hrnd(w, 9) + " MB";
            case 18: return "decrypting shards… AES key 0x" + hHex(w, 10);
            case 19: return "counter-intrusion detected — deploying decoy ▸";
            case 20: return "decoy active. trace rerouted to a toaster in Ohio";
            case 21: return "wiping access logs…";
            case 22: return "logs wiped. cameras looped. guards none the wiser";
            case 23: return "planting calling card :: ⚙ GIZMO WAS HERE";
            case 24: return "exfil route sealed — ghost protocol engaged";
            case 25: return "final handshake with " + tgt + "…";
            case 26: return "▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓ 100%";
            case 27: return "ACCESS GRANTED — welcome, operator ▸▸▸";
            default:
                if (s % 3 == 0) return "uplink heartbeat :: " + hHex(w, 4) + " OK";
                if (s % 3 == 1) return "session held — close the window to jack out";
                return "ghost protocol :: nominal";
        }
    }
    private void termExec(String raw) {
        String[] parts = raw.trim().split("\\s+");
        String cmd = parts[0].toLowerCase(java.util.Locale.US);
        if ("open".equals(cmd) && parts.length > 1) cmd = parts[1].toLowerCase(java.util.Locale.US);
        long now = SystemClock.uptimeMillis();
        switch (cmd) {
            case "help": spawnWin("help"); tprint("command index opened — every window drags by its title bar.", TC_DEF); break;
            case "battery": case "batt": spawnWin("battery");
                tprint("battery " + battPct + "%" + (battCharging ? " · CHARGING" : "") + (battVoltMv > 0 ? " · " + battVoltMv + "mV" : ""), TC_DEF); break;
            case "wifi": spawnWin("wifi");
                tprint("wifi " + (wifiOn ? (wifiSsid.isEmpty() ? "ON" : wifiSsid) + " · " + wifiDbm + "dBm" : "OFF"), TC_DEF); break;
            case "memory": case "mem": spawnWin("memory");
                tprint("ram " + ramPct + "% used · app PSS " + (pssMb > 0 ? String.format("%.0f", pssMb) + "MB" : "—"), TC_DEF); break;
            case "disk": case "storage": spawnWin("disk");
                tprint("disk " + storagePct + "% used · " + gb(diskFreeB) + " free", TC_DEF); break;
            case "sensors": spawnWin("sensors"); tprint("live sensor feed open — tilt the phone.", TC_DEF); break;
            case "sysinfo": case "sys": spawnWin("sysinfo"); tprint("system manifest opened.", TC_DEF); break;
            case "scan": {
                fxPulses.add(now);
                tprint("— SCAN COMPLETE —", TC_HDR);
                tprint("power " + battPct + "% · ram " + ramPct + "% · disk " + storagePct + "%", TC_DEF);
                tprint("wifi " + (wifiOn ? wifiDbm + "dBm" : "OFF") + " · uptime " + upStr, TC_DEF);
                break; }
            case "clear": termLines.clear(); break;
            case "echo": tprint(raw.length() > 5 ? raw.substring(5) : "", TC_DEF); break;
            case "time": case "date": {
                java.util.Calendar cc = java.util.Calendar.getInstance();
                tprint(String.format("%04d-%02d-%02d  %02d:%02d:%02d", cc.get(java.util.Calendar.YEAR),
                    cc.get(java.util.Calendar.MONTH) + 1, cc.get(java.util.Calendar.DAY_OF_MONTH),
                    cc.get(java.util.Calendar.HOUR_OF_DAY), cc.get(java.util.Calendar.MINUTE),
                    cc.get(java.util.Calendar.SECOND)), TC_DEF);
                break; }
            case "uptime": tprint("uptime " + upStr + " · hub session live", TC_DEF); break;
            case "about": case "version": tprint("GEARWORKS v0.27 · Add Interactive Studio · NEXUS", TC_HDR); break;
            case "whoami": tprint("GIZMO — holographic crew, Add Interactive Studio.", TC_DEF); break;
            case "nexus": tprint("N E X U S — Networked Edge eXperience Uplifting Students", TC_HDR); break;
            case "torch": swAction("torch"); tprint("torch " + (torchOn ? "ON" : "OFF"), TC_DEF); break;
            case "bright": case "vol": {
                try {
                    float v = clamp(Float.parseFloat(parts[1]) / 100f, 0f, 1f);
                    applySlider("bright".equals(cmd) ? 0 : 1, v);
                    tprint(cmd + " set to " + parts[1] + "%", TC_DEF);
                } catch (Exception ex) { tprint("usage: " + cmd + " 0-100", TC_ERR); }
                break; }
            case "home": requestSetHome(); tprint("home role requested — watch for the system dialog.", TC_DEF); break;
            case "widget":
                if (getContext() instanceof MainActivity) ((MainActivity) getContext()).pickWidget();
                tprint("widget picker opened.", TC_DEF); break;
            case "matrix": spawnWin("fxmatrix"); tprint("wake up, neo… the gearworks has you.", TC_DEF); break;
            case "fireworks": spawnWin("fxfire"); tprint("fireworks away — in their own window now.", TC_DEF); break;
            case "pulse": spawnWin("fxpulse"); tprint("shockwave chamber open.", TC_DEF); break;
            case "disco": spawnWin("fxdisco"); tprint("disco protocol engaged.", TC_DEF); break;
            case "spin": spawnWin("fxspin"); spinVel += 0.055f; fxGearBoost = 1f; tprint("spin drive engaged — sphere + gears kicked too.", TC_DEF); break;
            case "glitch": spawnWin("fxglitch"); tprint("glitch storm incoming.", TC_DEF); break;
            case "radar": spawnWin("fxradar"); tprint("radar sweeping.", TC_DEF); break;
            case "wave": case "spectrum": spawnWin("fxwave"); tprint("spectrum live.", TC_DEF); break;
            case "orbit": spawnWin("fxorbit"); tprint("orbital mechanics, steampunk style.", TC_DEF); break;
            case "donut": spawnWin("fxdonut"); tprint("the legendary donut, in ASCII. respect.", TC_DEF); break;
            case "scope": spawnWin("fxscope"); tprint("oscilloscope live.", TC_DEF); break;
            case "eq": spawnWin("fxeq"); tprint("equalizer bouncing.", TC_DEF); break;
            case "warp": spawnWin("fxwarp"); tprint("warp tunnel open — mind the steampunk.", TC_DEF); break;
            case "hack": {
                String[] tgts = {"MAINFRAME", "SATELLITE", "THE GRID", "NEURAL NET", "ORBITAL RELAY", "FIREWALL"};
                String tgt = parts.length > 1 ? raw.substring(raw.indexOf(' ') + 1) : tgts[(int) (now % tgts.length)];
                spawnHack(tgt);
                tprint("jacking in… good luck, operator.", TC_DEF);
                break; }
            case "readme": startReadme(); tprint("re-typing the readme…", TC_DIM); break;
            case "exit": case "close": case "quit": termExpanded = false; tprint("terminal collapsed.", TC_DIM); break;
            default: tprint("unknown command '" + parts[0] + "' — type HELP", TC_ERR); break;
        }
    }
    private String gb(long bytes) {
        return bytes <= 0 ? "—" : String.format("%.1f GB", bytes / 1073741824.0);
    }


    // ---------- terminal + windows rendering ----------
    private void drawTBar(Canvas c, float x, float y, float w, float h, float frac, int rgb, float e) {
        frac = clamp(frac, 0f, 1f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (170 * e), 0x14, 0x0E, 0x06));
        c.drawRoundRect(x, y, x + w, y + h, h * 0.3f, h * 0.3f, p);
        if (frac > 0.01f) {
            p.setColor(Color.argb((int) (235 * e), Color.red(rgb), Color.green(rgb), Color.blue(rgb)));
            c.drawRoundRect(x, y, x + w * frac, y + h, h * 0.3f, h * 0.3f, p);
            p.setColor(Color.argb((int) (120 * e), 0xFF, 0xFF, 0xFF));
            c.drawRect(x + w * 0.04f, y + h * 0.16f, x + Math.max(w * 0.05f, w * frac - w * 0.04f), y + h * 0.34f, p);
        }
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1f, u * 0.0016f));
        pStroke.setColor(Color.argb((int) (200 * e), 0xC7, 0x9A, 0x55));
        c.drawRoundRect(x, y, x + w, y + h, h * 0.3f, h * 0.3f, pStroke);
        for (int i = 1; i < 10; i++) {
            float txp = x + w * i / 10f;
            c.drawLine(txp, y + h * 0.62f, txp, y + h * 0.9f, pStroke);
        }
    }
    private void drawScanlines(Canvas c, float x, float y, float w, float h, float e) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (16 * e), 0, 0, 0));
        for (float yy = y; yy < y + h; yy += u * 0.009f) c.drawRect(x, yy, x + w, yy + u * 0.0035f, p);
    }
    private float tRow(Canvas c, float x, float y, float w, String lab, String val, float e) {
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(android.graphics.Typeface.MONOSPACE);
        p.setTextSize(u * 0.0235f);
        p.setTextAlign(Paint.Align.LEFT);
        p.setColor(Color.argb((int) (165 * e), 0x9D, 0xB8, 0xAC));
        c.drawText(lab, x, y, p);
        p.setTextAlign(Paint.Align.RIGHT);
        p.setColor(Color.argb((int) (240 * e), 0xF5, 0xEC, 0xDC));
        c.drawText(val, x + w, y, p);
        p.setTextAlign(Paint.Align.LEFT);
        return y + u * 0.041f;
    }

    private void drawTerminal(Canvas c, float e, double t, float sx, float sy, float sw, float sh,
                              float stackTop, float stackH) {
        float ep = 1f - (float) Math.pow(1f - termProg, 3);
        // Jeff v0.28: when the keyboard is up, the terminal floats
        // above it — its bottom edge rides the top of the keyboard
        float fullH = kbH > 0 ? Math.max(u * 0.30f, (H - kbH - u * 0.008f) - stackTop) : stackH;
        float fx = sx, fy = sy + (stackTop - sy) * ep, fw = sw, fh = sh + (fullH - sh) * ep;
        termX = fx; termY = fy; termW = fw; termH = fh;
        drawPanel(c, fx, fy, fw, fh, termExpanded ? "TERMINAL // COMMAND LINE" : "TERMINAL // LIVE",
            0x2D, 0xD4, 0xBF, e, t, true);
        drawPanelGears(c, fx, fy, fw, fh, e, t);
        float innerX = fx + u * 0.020f, innerW = fw - u * 0.040f;
        if (termProg < 0.5f) {
            // collapsed strip: last output + the invitation
            p.setTypeface(android.graphics.Typeface.MONOSPACE);
            p.setTextSize(u * 0.0245f);
            p.setTextAlign(Paint.Align.LEFT);
            String last = termLines.isEmpty() ? "> systems nominal · all data live" :
                termLines.get(termLines.size() - 1).text;
            if (last.length() > 62) last = last.substring(0, 61) + "…";
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (225 * e), 0xA7, 0xF3, 0xD0));
            c.drawText(last, innerX, fy + u * 0.052f + u * 0.036f, p);
            p.setColor(Color.argb((int) ((150 + 90 * Math.sin(t * 3.0)) * e), 0xFF, 0xC4, 0x4D));
            c.drawText("> TAP TO OPEN THE TERMINAL", innerX, fy + u * 0.052f + u * 0.036f + u * 0.042f, p);
            p.setTypeface(android.graphics.Typeface.DEFAULT);
        } else {
            // expanded: scrolling output + the input line
            float inputH = u * 0.064f;
            float linesTop = fy + u * 0.058f, linesBot = fy + fh - inputH - u * 0.012f;
            float lineH = u * 0.0375f;
            int maxLines = Math.max(1, (int) ((linesBot - linesTop) / lineH));
            p.setTypeface(android.graphics.Typeface.MONOSPACE);
            p.setTextSize(u * 0.0245f);
            p.setTextAlign(Paint.Align.LEFT);
            c.save();
            c.clipRect(innerX, linesTop, innerX + innerW, linesBot);
            tickReadme();
            int from = Math.max(0, termLines.size() - maxLines);
            for (int i = from; i < termLines.size(); i++) {
                TermLine L = termLines.get(i);
                float ly = linesBot - (termLines.size() - 1 - i) * lineH;
                String s = L.text;
                while (s.length() > 4 && p.measureText(s) > innerW) s = s.substring(0, s.length() - 2);
                if (s.length() != L.text.length()) s = s + "…";
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (235 * e), Color.red(L.rgb), Color.green(L.rgb), Color.blue(L.rgb)));
                c.drawText(s, innerX, ly, p);
            }
            c.restore();
            if (readmeTyping && readmeIdx < README_LINES.length) {
                String partial = README_LINES[readmeIdx][0].substring(0, Math.min(readmeChar, README_LINES[readmeIdx][0].length()));
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
                p.setTextSize(u * 0.0245f);
                p.setStyle(Paint.Style.FILL);
                int pc = "H".equals(README_LINES[readmeIdx][1]) ? TC_HDR : "C".equals(README_LINES[readmeIdx][1]) ? TC_CMD : TC_DEF;
                p.setColor(Color.argb((int) (235 * e), Color.red(pc), Color.green(pc), Color.blue(pc)));
                c.drawText(partial, innerX, linesBot, p);
            }
            // input strip
            float iy = fy + fh - inputH;
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0018f));
            pStroke.setColor(Color.argb((int) (190 * e), 0x2D, 0xD4, 0xBF));
            c.drawLine(innerX, iy, innerX + innerW, iy, pStroke);
            p.setTypeface(android.graphics.Typeface.MONOSPACE);
            p.setTextSize(u * 0.027f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (245 * e), 0xFF, 0xC4, 0x4D));
            String shown = termInput;
            while (shown.length() > 4 && p.measureText("> " + shown) > innerW - u * 0.05f)
                shown = shown.substring(1);
            c.drawText("> " + shown, innerX, iy + u * 0.044f, p);
            if ((t % 1.0) < 0.55) {
                float cxp = innerX + p.measureText("> " + shown) + u * 0.004f;
                p.setColor(Color.argb((int) (230 * e), 0x2D, 0xD4, 0xBF));
                c.drawRect(cxp, iy + u * 0.014f, cxp + u * 0.016f, iy + u * 0.048f, p);
            }
            p.setTypeface(android.graphics.Typeface.DEFAULT);
            // collapse ×
            p.setStyle(Paint.Style.FILL);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(u * 0.034f);
            p.setColor(Color.argb((int) (230 * e), 0xFF, 0xC4, 0x4D));
            c.drawText("×", fx + fw - u * 0.035f, fy + u * 0.040f, p);
            p.setTextAlign(Paint.Align.LEFT);
        }
        // keyboard overlay sync
        if (getContext() instanceof MainActivity) {
            boolean show = termExpanded && hubProg > 0.5f && termProg > 0.6f;
            if (show != termEditShown || show) {
                ((MainActivity) getContext()).layoutTermEdit(
                    fx + u * 0.016f, fy + fh - u * 0.064f, fw - u * 0.032f, u * 0.058f, show);
                termEditShown = show;
            }
        }
    }

    private void drawTermWins(Canvas c, float e, double t) {
        long now = SystemClock.uptimeMillis();
        for (TermWin w : termWins) {
            float age = Math.min(1f, (now - w.bornMs) / 300f);
            float op = age * (2f - age); // easeOut
            float sc = 0.92f + 0.08f * op;
            c.save();
            c.translate(w.x + w.w / 2f, w.y + w.h / 2f);
            c.scale(sc, sc);
            c.translate(-w.w / 2f, -w.h / 2f);
            drawPanel(c, 0, 0, w.w, w.h, w.title, 0xC7, 0x9A, 0x55, e * op, t, false);
            drawPanelGears(c, 0, 0, w.w, w.h, e * op, t);
            p.setStyle(Paint.Style.FILL);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(u * 0.032f);
            p.setColor(Color.argb((int) (235 * op * e), 0xFF, 0xC4, 0x4D));
            c.drawText("×", w.w - u * 0.032f, u * 0.038f, p);
            p.setTextAlign(Paint.Align.LEFT);
            // v0.59: the resize grip, bottom-right corner
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(1.4f, u * 0.0026f));
            pStroke.setColor(Color.argb((int) (220 * op * e), 0xFF, 0xC4, 0x4D));
            c.drawLine(w.w - u * 0.030f, w.h - u * 0.008f, w.w - u * 0.008f, w.h - u * 0.030f, pStroke);
            c.drawLine(w.w - u * 0.019f, w.h - u * 0.008f, w.w - u * 0.008f, w.h - u * 0.019f, pStroke);
            c.save();
            c.clipRect(u * 0.018f, u * 0.056f, w.w - u * 0.018f, w.h - u * 0.014f);
            drawWinContent(c, w, e * op, t);
            c.restore();
            c.restore();
        }
    }

    // v0.60: a cinematic gauge — dim track, coloured sweep,
    // tick marks all round and a travelling highlight
    private void drawGaugeRing(Canvas c, float cx, float cy, float r, float frac, int rgb, float e, double t) {
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeCap(Paint.Cap.ROUND);
        pStroke.setStrokeWidth(u * 0.011f);
        pStroke.setColor(Color.argb((int) (60 * e), Color.red(rgb), Color.green(rgb), Color.blue(rgb)));
        c.drawArc(cx - r, cy - r, cx + r, cy + r, 135, 270, false, pStroke);
        pStroke.setColor(Color.argb((int) (235 * e), Color.red(rgb), Color.green(rgb), Color.blue(rgb)));
        c.drawArc(cx - r, cy - r, cx + r, cy + r, 135, 270 * clamp(frac, 0f, 1f), false, pStroke);
        pStroke.setStrokeCap(Paint.Cap.BUTT);
        pStroke.setStrokeWidth(Math.max(1f, u * 0.0018f));
        pStroke.setColor(Color.argb((int) (150 * e), 0xFF, 0xE3, 0xC2));
        for (int i = 0; i <= 10; i++) {
            double a = Math.toRadians(135 + i * 27);
            c.drawLine(cx + (float) Math.cos(a) * (r + u * 0.010f), cy + (float) Math.sin(a) * (r + u * 0.010f),
                cx + (float) Math.cos(a) * (r + u * 0.020f), cy + (float) Math.sin(a) * (r + u * 0.020f), pStroke);
        }
        double ha = Math.toRadians(135 + 270 * ((t * 0.13) % 1.0));
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (240 * e), 0xFF, 0xFF, 0xFF));
        c.drawCircle(cx + (float) Math.cos(ha) * r, cy + (float) Math.sin(ha) * r, u * 0.005f, p);
    }

    // v0.59: a living bar — the fill carries diagonal stripes
    // that flow with time, a bright leading edge, a soft frame
    private void drawFlowBar(Canvas c, float x, float y, float w, float h, float frac, int rgb, float e, double t) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (60 * e), Color.red(rgb), Color.green(rgb), Color.blue(rgb)));
        c.drawRect(x, y, x + w, y + h, p);
        float fw = w * clamp(frac, 0f, 1f);
        if (fw > 1) {
            c.save();
            c.clipRect(x, y, x + fw, y + h);
            p.setColor(Color.argb((int) (200 * e), Color.red(rgb), Color.green(rgb), Color.blue(rgb)));
            c.drawRect(x, y, x + fw, y + h, p);
            p.setColor(Color.argb((int) (70 * e), 0xFF, 0xFF, 0xFF));
            float sp = h * 1.6f;
            float off = (float) ((t * u * 0.05) % sp);
            for (float sx = x - h + off; sx < x + fw; sx += sp) {
                android.graphics.Path st = new android.graphics.Path();
                st.moveTo(sx, y + h);
                st.lineTo(sx + h * 0.5f, y);
                st.lineTo(sx + h * 0.5f + sp * 0.34f, y);
                st.lineTo(sx + sp * 0.34f, y + h);
                st.close();
                c.drawPath(st, p);
            }
            c.restore();
            p.setColor(Color.argb((int) (235 * e), 0xFF, 0xFF, 0xFF));
            c.drawRect(x + fw - Math.max(1.5f, u * 0.002f), y, x + fw, y + h, p);
        }
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1f, u * 0.0016f));
        pStroke.setColor(Color.argb((int) (190 * e), Color.red(rgb), Color.green(rgb), Color.blue(rgb)));
        c.drawRect(x, y, x + w, y + h, pStroke);
    }

    private void drawWinContent(Canvas c, TermWin w, float e, double t) {
        float x = u * 0.026f, iw = w.w - u * 0.052f;
        float y = u * 0.056f;
        p.setStyle(Paint.Style.FILL);
        switch (w.kind) {
            case "battery": {
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
                p.setTextAlign(Paint.Align.LEFT);
                p.setTextSize(u * 0.105f);
                p.setColor(Color.argb((int) (245 * e), 0xFF, 0xE3, 0xC2));
                c.drawText(battPct + "%", x, y + u * 0.105f, p);
                float bw = p.measureText(battPct + "%");
                p.setTextSize(u * 0.024f);
                p.setColor(Color.argb((int) (220 * e), battCharging ? 0x7C : 0x9D, battCharging ? 0xE8 : 0xB8, battCharging ? 0x8A : 0xAC));
                c.drawText(battCharging ? "⚡ CHARGING" : "ON BATTERY", x + bw + u * 0.02f, y + u * 0.105f, p);
                y += u * 0.135f;
                int bcol = battPct > 45 ? 0x7CE88A : battPct > 20 ? 0xFFC44D : 0xFF8A7A;
                drawGaugeRing(c, x + iw / 2f, y + u * 0.072f, u * 0.068f, battPct / 100f, bcol, e, t);
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize(u * 0.036f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (245 * e), 0xFF, 0xE3, 0xC2));
                c.drawText(battPct + "%", x + iw / 2f, y + u * 0.085f, p);
                p.setTextAlign(Paint.Align.LEFT);
                y += u * 0.160f;
                drawFlowBar(c, x, y, iw, u * 0.034f, battPct / 100f, bcol, e, t);
                y += u * 0.066f;
                y = tRow(c, x, y, iw, "VOLTAGE", battVoltMv > 0 ? battVoltMv + " mV" : "—", e);
                y = tRow(c, x, y, iw, "TEMPERATURE", battTempC > 0 ? String.format("%.1f °C", battTempC) : "—", e);
                y = tRow(c, x, y, iw, "HEALTH", battHealth, e);
                y = tRow(c, x, y, iw, "TECHNOLOGY", battTech.isEmpty() ? "—" : battTech, e);
                y = tRow(c, x, y, iw, "CHARGE LEFT", battChargeMah > 0 ? battChargeMah + " mAh" : "—", e);
                y = tRow(c, x, y, iw, "CURRENT", battCurrentMa != 0 ? battCurrentMa + " mA" : "—", e);
                break; }
            case "wifi": {
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
                p.setTextAlign(Paint.Align.LEFT);
                p.setTextSize(u * 0.040f);
                p.setColor(Color.argb((int) (245 * e), 0xFF, 0xE3, 0xC2));
                String ss = !wifiOn ? "WI-FI OFF" : wifiSsid.isEmpty() || "<unknown ssid>".equals(wifiSsid) ? "CONNECTED" : wifiSsid;
                c.drawText(ss, x, y + u * 0.042f, p);
                // signal bars, lit by the real reading
                int lit = !wifiOn ? 0 : wifiDbm > -55 ? 5 : wifiDbm > -65 ? 4 : wifiDbm > -72 ? 3 : wifiDbm > -80 ? 2 : wifiDbm > -90 ? 1 : 0;
                for (int bI = 0; bI < 5; bI++) {
                    float bx = x + iw - (5 - bI) * u * 0.020f;
                    float bh = u * (0.012f + bI * 0.008f);
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(bI < lit ? Color.argb((int) (240 * e), 0x2D, 0xD4, 0xBF)
                        : Color.argb((int) (80 * e), 0x2D, 0xD4, 0xBF));
                    c.drawRect(bx, y + u * 0.042f - bh, bx + u * 0.013f, y + u * 0.042f, p);
                }
                y += u * 0.062f;
                // signal history graph
                float gh = u * 0.165f;
                pStroke.setStyle(Paint.Style.STROKE);
                pStroke.setStrokeWidth(Math.max(1f, u * 0.0016f));
                pStroke.setColor(Color.argb((int) (170 * e), 0xC7, 0x9A, 0x55));
                c.drawRect(x, y, x + iw, y + gh, pStroke);
                if (sigHistN > 1) {
                    android.graphics.Path gp = new android.graphics.Path();
                    for (int i = 0; i < sigHistN; i++) {
                        float gx = x + iw * i / 47f;
                        float gy = y + gh - clamp((sigHist[i] + 95f) / 55f, 0f, 1f) * (gh - u * 0.012f) - u * 0.006f;
                        if (i == 0) gp.moveTo(gx, gy); else gp.lineTo(gx, gy);
                    }
                    pStroke.setStrokeWidth(Math.max(1.6f, u * 0.0026f));
                    pStroke.setColor(Color.argb((int) (240 * e), 0x2D, 0xD4, 0xBF));
                    c.drawPath(gp, pStroke);
                }
                float scanX = x + iw * (float) ((t * 0.11) % 1.0);
                pStroke.setStrokeWidth(Math.max(1f, u * 0.002f));
                pStroke.setColor(Color.argb((int) (120 * e), 0x2D, 0xD4, 0xBF));
                c.drawLine(scanX, y, scanX, y + gh, pStroke);
                y += gh + u * 0.034f;
                y = tRow(c, x, y, iw, "SIGNAL", wifiDbm <= -127 || wifiDbm >= 0 ? "—" : wifiDbm + " dBm", e);
                y = tRow(c, x, y, iw, "LINK SPEED", wifiLink > 0 ? wifiLink + " Mbps" : "—", e);
                y = tRow(c, x, y, iw, "FREQUENCY", wifiFreq > 0 ? wifiFreq + " MHz" : "—", e);
                y = tRow(c, x, y, iw, "CHANNEL", wifiChan > 0 ? String.valueOf(wifiChan) : "—", e);
                y = tRow(c, x, y, iw, "IP ADDRESS", wifiIp.isEmpty() ? "—" : wifiIp, e);
                break; }
            case "memory": {
                drawGaugeRing(c, x + iw / 2f, y + u * 0.078f, u * 0.068f, ramPct / 100f, 0xB18CFF, e, t);
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize(u * 0.034f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (245 * e), 0xFF, 0xE3, 0xC2));
                c.drawText(ramPct + "%", x + iw / 2f, y + u * 0.090f, p);
                p.setTextAlign(Paint.Align.LEFT);
                float yy = y + u * 0.170f;
                drawFlowBar(c, x, yy, iw, u * 0.038f, ramPct / 100f, 0xB18CFF, e, t);
                yy += u * 0.070f;
                yy = tRow(c, x, yy, iw, "RAM USED", ramPct + "%", e);
                yy = tRow(c, x, yy, iw, "TOTAL", gb(memTotB), e);
                yy = tRow(c, x, yy, iw, "FREE", gb(memFreeB), e);
                yy = tRow(c, x, yy, iw, "GEARWORKS PSS", pssMb > 0 ? String.format("%.0f MB", pssMb) : "—", e);
                break; }
            case "disk": {
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
                p.setTextAlign(Paint.Align.LEFT);
                p.setTextSize(u * 0.088f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (245 * e), 0xFF, 0xE3, 0xC2));
                c.drawText(storagePct + "% FULL", x, y + u * 0.088f, p);
                // segmented vault bar
                int segs = 24, filled = (int) Math.round(segs * storagePct / 100.0);
                float swd = (iw - (segs - 1) * u * 0.004f) / segs;
                for (int i = 0; i < segs; i++) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(i < filled ? Color.argb((int) (235 * e), 0xFF, 0xC4, 0x4D)
                        : Color.argb((int) (120 * e), 0x3A, 0x28, 0x12));
                    c.drawRect(x + i * (swd + u * 0.004f), y + u * 0.108f, x + i * (swd + u * 0.004f) + swd, y + u * 0.150f, p);
                }
                int sweepSeg = (int) ((t * 6) % (segs + 6)) - 3;
                if (sweepSeg >= 0 && sweepSeg < segs) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(Color.argb((int) (200 * e), 0xFF, 0xFF, 0xFF));
                    c.drawRect(x + sweepSeg * (swd + u * 0.004f), y + u * 0.108f,
                        x + sweepSeg * (swd + u * 0.004f) + swd, y + u * 0.150f, p);
                }
                float yy = y + u * 0.185f;
                yy = tRow(c, x, yy, iw, "DISK USED", storagePct + "%", e);
                yy = tRow(c, x, yy, iw, "TOTAL", gb(diskTotB), e);
                yy = tRow(c, x, yy, iw, "USED", gb(diskTotB - diskFreeB), e);
                yy = tRow(c, x, yy, iw, "FREE", gb(diskFreeB), e);
                break; }
            case "sensors": {
                float cxp = x + u * 0.075f, cyp = y + u * 0.085f, cr = u * 0.068f;
                pStroke.setStyle(Paint.Style.STROKE);
                pStroke.setStrokeWidth(Math.max(1.4f, u * 0.0022f));
                pStroke.setColor(Color.argb((int) (220 * e), 0xC7, 0x9A, 0x55));
                c.drawCircle(cxp, cyp, cr, pStroke);
                c.drawCircle(cxp, cyp, cr * 0.55f, pStroke);
                pStroke.setColor(Color.argb((int) (120 * e), 0x2D, 0xD4, 0xBF));
                c.drawCircle(cxp, cyp, cr * (1.10f + 0.05f * (float) Math.sin(t * 3)), pStroke);
                pStroke.setColor(Color.argb((int) (220 * e), 0xC7, 0x9A, 0x55));
                float dx = clamp(-senAx / 9.8f, -1f, 1f) * cr * 0.8f;
                float dy2 = clamp(senAy / 9.8f, -1f, 1f) * cr * 0.8f;
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (245 * e), 0x2D, 0xD4, 0xBF));
                c.drawCircle(cxp + dx, cyp + dy2, u * 0.013f, p);
                float rx = x + u * 0.175f, rw = iw - u * 0.175f;
                float yy = y + u * 0.036f;
                yy = tRow(c, rx, yy, rw, "ACCEL X", String.format("%.1f", senAx), e);
                yy = tRow(c, rx, yy, rw, "ACCEL Y", String.format("%.1f", senAy), e);
                yy = tRow(c, rx, yy, rw, "ACCEL Z", String.format("%.1f", senAz), e);
                float yy2 = y + u * 0.190f;
                yy2 = tRow(c, x, yy2, iw, "LIGHT", senLux >= 0 ? String.format("%.0f lux", senLux) : "—", e);
                if (senLux >= 0) drawTBar(c, x, yy2 - u * 0.012f, iw, u * 0.020f, clamp(senLux / 800f, 0f, 1f), 0xFFE9A8, e);
                yy2 += u * 0.036f;
                yy2 = tRow(c, x, yy2, iw, "MAG FIELD", senMag > 0 ? String.format("%.0f µT", senMag) : "—", e);
                yy2 = tRow(c, x, yy2, iw, "PROXIMITY", senProx >= 0 ? String.format("%.0f cm", senProx) : "—", e);
                break; }
            case "sysinfo": {
                String ver = "0.27";
                try { ver = getContext().getPackageManager()
                    .getPackageInfo(getContext().getPackageName(), 0).versionName; } catch (Exception ignored) { }
                float yy = y + u * 0.034f;
                yy = tRow(c, x, yy, iw, "DEVICE", Build.MODEL != null ? Build.MODEL : "—", e);
                yy = tRow(c, x, yy, iw, "ANDROID", Build.VERSION.RELEASE + " · API " + Build.VERSION.SDK_INT, e);
                yy = tRow(c, x, yy, iw, "GEARWORKS", "v" + ver, e);
                yy = tRow(c, x, yy, iw, "CPU CORES", String.valueOf(Runtime.getRuntime().availableProcessors()), e);
                yy = tRow(c, x, yy, iw, "SCREEN", (int) W + " × " + (int) H, e);
                yy = tRow(c, x, yy, iw, "UPTIME", upStr, e);
                if ((SystemClock.uptimeMillis() / 530) % 2 == 0) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(Color.argb((int) (235 * e), 0x7C, 0xE8, 0x8A));
                    c.drawRect(x, yy + u * 0.006f, x + u * 0.016f, yy + u * 0.026f, p);
                }
                break; }
            case "fxdonut": {
                float fx0 = u * 0.010f, fy0 = u * 0.058f, fw2 = w.w - u * 0.020f, fh2 = w.h - u * 0.070f;
                int cols = 36, rows = 16;
                float cw = fw2 / cols, chh = fh2 / rows;
                double A = t * 0.9, B = t * 0.55;
                double cosA = Math.cos(A), sinA = Math.sin(A), cosB = Math.cos(B), sinB = Math.sin(B);
                float[] zb = new float[cols * rows];
                char[] buf = new char[cols * rows];
                java.util.Arrays.fill(buf, ' ');
                String lum = ".,-~:;=!*#$@";
                for (double th = 0; th < 6.283; th += 0.09) {
                    double cosT = Math.cos(th), sinT = Math.sin(th);
                    for (double ph = 0; ph < 6.283; ph += 0.045) {
                        double cosP = Math.cos(ph), sinP = Math.sin(ph);
                        double circX = 2 + cosT, circY = sinT;
                        double px3 = circX * (cosB * cosP + sinA * sinB * sinP) - circY * cosA * sinB;
                        double py3 = circX * (sinB * cosP - sinA * cosB * sinP) + circY * cosA * cosB;
                        double pz3 = 5 + cosA * circX * sinP + circY * sinA;
                        double ooz = 1 / pz3;
                        int xp = (int) ((fw2 / 2f + (float) (ooz * px3) * fw2 * 0.30f) / cw);
                        int yp = (int) ((fh2 / 2f + (float) (ooz * py3) * fh2 * 0.21f) / chh);
                        double L = cosP * cosT * sinB - cosA * cosT * sinP - sinA * sinT
                                + cosB * (cosA * sinT - cosT * sinA * sinP);
                        if (L > 0 && xp >= 0 && xp < cols && yp >= 0 && yp < rows) {
                            int idx = xp + cols * yp;
                            if (ooz > zb[idx]) {
                                zb[idx] = (float) ooz;
                                buf[idx] = lum.charAt(Math.min(11, (int) (L * 8)));
                            }
                        }
                    }
                }
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
                p.setTextSize(chh * 0.92f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (235 * e), 0xFF, 0xC4, 0x4D));
                for (int ry = 0; ry < rows; ry++) {
                    c.drawText(new String(buf, ry * cols, cols), fx0, fy0 + (ry + 1) * chh - chh * 0.18f, p);
                }
                drawScanlines(c, fx0, fy0, fw2, fh2, e);
                break; }
            case "fxscope": {
                float fx0 = u * 0.010f, fy0 = u * 0.058f, fw2 = w.w - u * 0.020f, fh2 = w.h - u * 0.070f;
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (70 * e), 0x2D, 0xD4, 0xBF));
                for (float gx = fx0 + fw2 / 8; gx < fx0 + fw2; gx += fw2 / 8)
                    for (float gy = fy0 + fh2 / 6; gy < fy0 + fh2; gy += fh2 / 6)
                        c.drawCircle(gx, gy, Math.max(1f, u * 0.0016f), p);
                int[] wcol = {0x2DD4BF, 0xFFC44D, 0xB18CFF};
                for (int wv = 0; wv < 3; wv++) {
                    android.graphics.Path wp = new android.graphics.Path();
                    for (int i = 0; i <= 60; i++) {
                        float pxp = fx0 + fw2 * i / 60f;
                        double ph2 = i / 60.0 * (5 + wv * 2) + t * (1.4 + wv * 0.7);
                        float pyp = fy0 + fh2 / 2f + (float) Math.sin(ph2) * fh2 * (0.16f + 0.07f * wv)
                                * (0.7f + 0.3f * (float) Math.sin(t * 0.6 + wv * 2.0));
                        if (i == 0) wp.moveTo(pxp, pyp); else wp.lineTo(pxp, pyp);
                    }
                    pStroke.setStyle(Paint.Style.STROKE);
                    pStroke.setStrokeWidth(Math.max(1.6f, u * 0.0028f));
                    int cc = wcol[wv];
                    pStroke.setColor(Color.argb((int) (235 * e), Color.red(cc), Color.green(cc), Color.blue(cc)));
                    c.drawPath(wp, pStroke);
                }
                drawScanlines(c, fx0, fy0, fw2, fh2, e);
                break; }
            case "fxeq": {
                float fx0 = u * 0.010f, fy0 = u * 0.058f, fw2 = w.w - u * 0.020f, fh2 = w.h - u * 0.070f;
                int bars = 18;
                float bw2 = fw2 / bars;
                int[] ecol = {0x2DD4BF, 0x7CE88A, 0xFFC44D, 0xFF8A7A};
                for (int i = 0; i < bars; i++) {
                    float hv = 0.5f + 0.5f * (float) Math.sin(t * (1.6 + (i % 5) * 0.37) + i * 1.13);
                    hv = 0.12f + 0.83f * hv * hv;
                    float bx = fx0 + i * bw2 + bw2 * 0.16f;
                    float bwd = bw2 * 0.68f;
                    float by = fy0 + fh2 - hv * fh2;
                    int cc = ecol[Math.min(3, (int) (hv * 4))];
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(Color.argb((int) (225 * e), Color.red(cc), Color.green(cc), Color.blue(cc)));
                    c.drawRect(bx, by, bx + bwd, fy0 + fh2, p);
                    p.setColor(Color.argb((int) (245 * e), 0xFF, 0xFF, 0xFF));
                    c.drawRect(bx, by, bx + bwd, by + Math.max(2f, u * 0.004f), p);
                }
                drawScanlines(c, fx0, fy0, fw2, fh2, e);
                break; }
            case "fxwarp": {
                float fx0 = u * 0.010f, fy0 = u * 0.058f, fw2 = w.w - u * 0.020f, fh2 = w.h - u * 0.070f;
                float cxm = fx0 + fw2 / 2f, cym = fy0 + fh2 / 2f;
                pStroke.setStyle(Paint.Style.STROKE);
                for (int i = 11; i >= 0; i--) {
                    float f = i / 11f;
                    float rr = f * fw2 * 0.52f;
                    float rot = (float) (t * (14 + i * 3)) * (i % 2 == 0 ? 1 : -1);
                    int cc = i % 3 == 0 ? 0xFFC44D : i % 3 == 1 ? 0x2DD4BF : 0xB18CFF;
                    pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0022f * (1.2f - f * 0.5f)));
                    pStroke.setColor(Color.argb((int) ((60 + 170 * (1f - f)) * e), Color.red(cc), Color.green(cc), Color.blue(cc)));
                    c.save();
                    c.translate(cxm, cym);
                    c.rotate(rot);
                    c.drawRect(-rr, -rr * fh2 / fw2, rr, rr * fh2 / fw2, pStroke);
                    c.restore();
                }
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (240 * e), 0xFF, 0xF2, 0xCC));
                c.drawCircle(cxm, cym, u * 0.006f + u * 0.002f * (float) Math.sin(t * 3), p);
                drawScanlines(c, fx0, fy0, fw2, fh2, e);
                break; }
            case "fxmatrix": {
                float fx0 = u * 0.010f, fy0 = u * 0.058f, fw2 = w.w - u * 0.020f, fh2 = w.h - u * 0.070f;
                long now = SystemClock.uptimeMillis();
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
                p.setTextSize(u * 0.025f);
                p.setStyle(Paint.Style.FILL);
                String glyphs = "01<>/+*=#ﾊﾐﾋｰｳｼﾅﾓ";
                float colW = u * 0.034f;
                int cols = (int) (fw2 / colW);
                for (int ci = 0; ci < cols; ci++) {
                    float speed = 0.35f + ((ci * 37) % 60) / 100f;
                    float head = ((now * 0.00013f * speed + ci * 0.371f) % 1.5f - 0.25f) * fh2 + fy0;
                    for (int k = 0; k < 8; k++) {
                        float gy = head - k * u * 0.033f;
                        if (gy < fy0 || gy > fy0 + fh2) continue;
                        float a = (1f - k / 8f) * 0.9f;
                        p.setColor(Color.argb((int) (225 * a * e), k == 0 ? 0xC8 : 0x2D, k == 0 ? 0xFF : 0xD4, k == 0 ? 0xDC : 0xBF));
                        int gi = Math.abs((ci * 7 + k * 3 + (int) (now / 120)) % glyphs.length());
                        c.drawText(String.valueOf(glyphs.charAt(gi)), fx0 + ci * colW, gy, p);
                    }
                }
                drawScanlines(c, fx0, fy0, fw2, fh2, e);
                break; }
            case "fxfire": {
                float fx0 = u * 0.010f, fy0 = u * 0.058f, fw2 = w.w - u * 0.020f, fh2 = w.h - u * 0.070f;
                long now = SystemClock.uptimeMillis();
                int[] hues = {0xFFC44D, 0x2DD4BF, 0xB18CFF, 0xFF8A7A, 0x7CE88A};
                long slot = now / 950;
                for (long b = slot - 1; b <= slot; b++) {
                    if (b < 0) continue;
                    float age = (now - b * 950) / 1000f;
                    if (age < 0 || age > 1.15f) continue;
                    float h1 = ((b * 2654435761L) & 0xFFFFFF) / 16777216f;
                    float h2 = (((b + 31) * 2246822519L) & 0xFFFFFF) / 16777216f;
                    float ox = fx0 + fw2 * (0.18f + 0.6f * h1), oy = fy0 + fh2 * (0.16f + 0.3f * h2);
                    int col = hues[(int) (b % hues.length)];
                    for (int i = 0; i < 32; i++) {
                        double ang = i * 2.39996;
                        float v = fh2 * (0.30f + 0.38f * ((i * 29) % 10) / 10f);
                        float px = ox + (float) Math.cos(ang) * v * age;
                        float py = oy + (float) Math.sin(ang) * v * age + 0.5f * fh2 * 0.55f * age * age;
                        float a = clamp(1f - age / 1.15f, 0f, 1f);
                        pStroke.setStyle(Paint.Style.STROKE);
                        pStroke.setStrokeWidth(Math.max(1.6f, u * 0.0032f));
                        pStroke.setColor(Color.argb((int) (240 * a * e), Color.red(col), Color.green(col), Color.blue(col)));
                        c.drawLine(px - (float) Math.cos(ang) * u * 0.022f, py - (float) Math.sin(ang) * u * 0.022f, px, py, pStroke);
                    }
                }
                drawScanlines(c, fx0, fy0, fw2, fh2, e);
                break; }
            case "fxpulse": {
                float fx0 = u * 0.010f, fy0 = u * 0.058f, fw2 = w.w - u * 0.020f, fh2 = w.h - u * 0.070f;
                long now = SystemClock.uptimeMillis();
                float cxm = fx0 + fw2 / 2f, cym = fy0 + fh2 / 2f;
                drawBrassGear(c, cxm, cym, u * 0.030f, t * 60, e);
                for (int k = 0; k < 3; k++) {
                    float age = ((now + k * 470) % 1410) / 1410f;
                    pStroke.setStyle(Paint.Style.STROKE);
                    pStroke.setStrokeWidth(Math.max(2f, u * 0.005f * (1f - age)));
                    pStroke.setColor(Color.argb((int) (190 * (1f - age) * e), 0xFF, 0xC4, 0x4D));
                    c.drawCircle(cxm, cym, fw2 * 0.47f * age + u * 0.01f, pStroke);
                    pStroke.setColor(Color.argb((int) (130 * (1f - age) * e), 0x2D, 0xD4, 0xBF));
                    c.drawCircle(cxm, cym, fw2 * 0.34f * age + u * 0.01f, pStroke);
                }
                drawScanlines(c, fx0, fy0, fw2, fh2, e);
                break; }
            case "fxdisco": {
                float fx0 = u * 0.010f, fy0 = u * 0.058f, fw2 = w.w - u * 0.020f, fh2 = w.h - u * 0.070f;
                long now = SystemClock.uptimeMillis();
                float cxm = fx0 + fw2 / 2f, cym = fy0 + fh2 / 2f;
                for (int i = 0; i < 6; i++) {
                    int col = Color.HSVToColor(190, new float[]{(now / 4f + i * 60) % 360f, 0.8f, 1f});
                    double ang = Math.toRadians(t * 130 + i * 60);
                    pStroke.setStyle(Paint.Style.STROKE);
                    pStroke.setStrokeWidth(Math.max(2f, u * 0.004f));
                    pStroke.setColor(Color.argb((int) (170 * e), Color.red(col), Color.green(col), Color.blue(col)));
                    c.drawLine(cxm, cym, cxm + (float) Math.cos(ang) * fw2 * 0.46f, cym + (float) Math.sin(ang) * fh2 * 0.46f, pStroke);
                }
                int bc = Color.HSVToColor(220, new float[]{(now / 3f) % 360f, 0.85f, 1f});
                pStroke.setStrokeWidth(Math.max(2.4f, u * 0.005f));
                pStroke.setColor(Color.argb((int) (230 * e), Color.red(bc), Color.green(bc), Color.blue(bc)));
                c.drawRect(fx0 + u * 0.006f, fy0 + u * 0.006f, fx0 + fw2 - u * 0.006f, fy0 + fh2 - u * 0.006f, pStroke);
                drawBrassGear(c, cxm, cym, u * 0.034f, -t * 90, e);
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize(u * 0.026f);
                p.setStyle(Paint.Style.FILL);
                if ((now / 450) % 2 == 0) {
                    p.setColor(Color.argb((int) (240 * e), Color.red(bc), Color.green(bc), Color.blue(bc)));
                    c.drawText("▸ DISCO PROTOCOL ◂", cxm, fy0 + fh2 - u * 0.014f, p);
                }
                p.setTextAlign(Paint.Align.LEFT);
                drawScanlines(c, fx0, fy0, fw2, fh2, e);
                break; }
            case "fxspin": {
                float fx0 = u * 0.010f, fy0 = u * 0.058f, fw2 = w.w - u * 0.020f, fh2 = w.h - u * 0.070f;
                float cym = fy0 + fh2 * 0.44f;
                drawBrassGear(c, fx0 + fw2 * 0.38f, cym, u * 0.085f, t * 170, e);
                drawBrassGear(c, fx0 + fw2 * 0.38f + u * 0.128f, cym, u * 0.058f, -t * 250 + 12, e);
                drawBrassGear(c, fx0 + fw2 * 0.38f + u * 0.030f, cym - u * 0.125f, u * 0.040f, -t * 320, e);
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize(u * 0.027f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (235 * e), 0xFF, 0xC4, 0x4D));
                c.drawText("SPIN DRIVE ENGAGED", fx0 + fw2 / 2f, fy0 + fh2 - u * 0.030f, p);
                p.setTextSize(u * 0.020f);
                p.setColor(Color.argb((int) (170 * e), 0x9D, 0xB8, 0xAC));
                c.drawText("the sphere and the gear train feel it too", fx0 + fw2 / 2f, fy0 + fh2 - u * 0.006f, p);
                p.setTextAlign(Paint.Align.LEFT);
                drawScanlines(c, fx0, fy0, fw2, fh2, e);
                break; }
            case "fxglitch": {
                float fx0 = u * 0.010f, fy0 = u * 0.058f, fw2 = w.w - u * 0.020f, fh2 = w.h - u * 0.070f;
                long fr = SystemClock.uptimeMillis() / 90;
                for (int i = 0; i < 15; i++) {
                    float yy = fy0 + fh2 * i / 15f;
                    long sd = (fr * 31 + i * 137) * 2654435761L;
                    float off = (((sd >> 8) & 0xFF) / 255f - 0.5f) * u * 0.07f;
                    float len = fw2 * (0.2f + ((sd >> 16) & 0xFF) / 255f * 0.75f);
                    int col = i % 3 == 0 ? 0xFF8A7A : i % 3 == 1 ? 0x2DD4BF : 0xFFC44D;
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(Color.argb((int) ((50 + ((sd >> 3) & 0x5A)) * e), Color.red(col), Color.green(col), Color.blue(col)));
                    c.drawRect(fx0 + off + fw2 * 0.04f, yy, fx0 + off + len, yy + fh2 / 22f, p);
                }
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
                p.setTextAlign(Paint.Align.CENTER);
                if ((SystemClock.uptimeMillis() / 1400) % 3 != 2) {
                    p.setTextSize(u * 0.044f);
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(Color.argb((int) (200 * e), 0xFF, 0x8A, 0x7A));
                    c.drawText("S I G N A L   L O S T", fx0 + fw2 / 2f + u * 0.004f, fy0 + fh2 * 0.54f, p);
                    p.setColor(Color.argb((int) (200 * e), 0x2D, 0xD4, 0xBF));
                    c.drawText("S I G N A L   L O S T", fx0 + fw2 / 2f - u * 0.004f, fy0 + fh2 * 0.54f, p);
                }
                p.setTextAlign(Paint.Align.LEFT);
                drawScanlines(c, fx0, fy0, fw2, fh2, e);
                break; }
            case "fxradar": {
                float fx0 = u * 0.010f, fy0 = u * 0.058f, fw2 = w.w - u * 0.020f, fh2 = w.h - u * 0.070f;
                float cxm = fx0 + fw2 / 2f, cym = fy0 + fh2 / 2f, R = Math.min(fw2, fh2) * 0.44f;
                pStroke.setStyle(Paint.Style.STROKE);
                pStroke.setStrokeWidth(Math.max(1.2f, u * 0.002f));
                pStroke.setColor(Color.argb((int) (150 * e), 0x2D, 0xD4, 0xBF));
                for (int ri = 1; ri <= 3; ri++) c.drawCircle(cxm, cym, R * ri / 3f, pStroke);
                c.drawLine(cxm - R, cym, cxm + R, cym, pStroke);
                c.drawLine(cxm, cym - R, cxm, cym + R, pStroke);
                double sweep = Math.toRadians((t * 85) % 360);
                for (int k = 0; k < 12; k++) {
                    double a2 = sweep - k * 0.07;
                    pStroke.setStrokeWidth(Math.max(1.6f, u * 0.003f));
                    pStroke.setColor(Color.argb((int) ((200 - k * 16) * e), 0x2D, 0xD4, 0xBF));
                    c.drawLine(cxm, cym, cxm + (float) Math.cos(a2) * R, cym + (float) Math.sin(a2) * R, pStroke);
                }
                for (int bi = 0; bi < 5; bi++) {
                    double ba = bi * 2.39996 + 0.7;
                    float br = R * (0.3f + 0.16f * bi % 0.62f);
                    float bx = cxm + (float) Math.cos(ba) * br, by = cym + (float) Math.sin(ba) * br;
                    double diff = Math.abs(((sweep - ba) % (2 * Math.PI) + 2 * Math.PI) % (2 * Math.PI));
                    float a = clamp(1.15f - (float) diff / 2.2f, 0.12f, 1f);
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(Color.argb((int) (240 * a * e), 0xFF, 0xC4, 0x4D));
                    c.drawCircle(bx, by, u * 0.009f, p);
                    pStroke.setColor(Color.argb((int) (160 * a * e), 0xFF, 0xC4, 0x4D));
                    c.drawCircle(bx, by, u * 0.018f, pStroke);
                }
                drawScanlines(c, fx0, fy0, fw2, fh2, e);
                break; }
            case "fxwave": {
                float fx0 = u * 0.010f, fy0 = u * 0.058f, fw2 = w.w - u * 0.020f, fh2 = w.h - u * 0.070f;
                float base = fy0 + fh2 * 0.82f, bw = fw2 / 26f;
                for (int i = 0; i < 26; i++) {
                    float v = Math.abs((float) (Math.sin(t * 2.2 + i * 0.55) * 0.6 + Math.sin(t * 3.7 + i * 1.3) * 0.4));
                    float bh = fh2 * (0.06f + 0.62f * v);
                    int col = i < 9 ? 0x2DD4BF : i < 18 ? 0x7CE88A : 0xFFC44D;
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(Color.argb((int) (225 * e), Color.red(col), Color.green(col), Color.blue(col)));
                    c.drawRoundRect(fx0 + i * bw + bw * 0.14f, base - bh, fx0 + (i + 1) * bw - bw * 0.14f, base, u * 0.006f, u * 0.006f, p);
                }
                pStroke.setStyle(Paint.Style.STROKE);
                pStroke.setStrokeWidth(Math.max(1.2f, u * 0.002f));
                pStroke.setColor(Color.argb((int) (190 * e), 0xC7, 0x9A, 0x55));
                c.drawLine(fx0, base, fx0 + fw2, base, pStroke);
                drawScanlines(c, fx0, fy0, fw2, fh2, e);
                break; }
            case "fxorbit": {
                float fx0 = u * 0.010f, fy0 = u * 0.058f, fw2 = w.w - u * 0.020f, fh2 = w.h - u * 0.070f;
                float cxm = fx0 + fw2 / 2f, cym = fy0 + fh2 / 2f;
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (60 * e), 0xFF, 0xC4, 0x4D));
                c.drawCircle(cxm, cym, u * 0.052f, p);
                drawBrassGear(c, cxm, cym, u * 0.034f, t * 24, e);
                float[] ors = {0.17f, 0.27f, 0.385f};
                float[] spd = {52f, 30f, 17f};
                int[] pcol = {0x2DD4BF, 0x7CE88A, 0xB18CFF};
                for (int pi = 0; pi < 3; pi++) {
                    float rx = fw2 * ors[pi], ry = rx * 0.60f;
                    pStroke.setStyle(Paint.Style.STROKE);
                    pStroke.setStrokeWidth(Math.max(1f, u * 0.0016f));
                    pStroke.setColor(Color.argb((int) (120 * e), 0xC7, 0x9A, 0x55));
                    c.drawOval(new RectF(cxm - rx, cym - ry, cxm + rx, cym + ry), pStroke);
                    double a = Math.toRadians(t * spd[pi] + pi * 137);
                    float px = cxm + (float) Math.cos(a) * rx, py = cym + (float) Math.sin(a) * ry;
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(Color.argb((int) (240 * e), Color.red(pcol[pi]), Color.green(pcol[pi]), Color.blue(pcol[pi])));
                    c.drawCircle(px, py, u * (0.012f + pi * 0.002f), p);
                    if (pi == 1) {
                        double ma = Math.toRadians(t * 160);
                        c.drawCircle(px + (float) Math.cos(ma) * u * 0.026f, py + (float) Math.sin(ma) * u * 0.016f, u * 0.006f, p);
                    }
                }
                drawScanlines(c, fx0, fy0, fw2, fh2, e);
                break; }
            case "hack": {
                float fx0 = u * 0.012f, fy0 = u * 0.058f, fw2 = w.w - u * 0.024f, fh2 = w.h - u * 0.070f;
                long now = SystemClock.uptimeMillis();
                while (now >= w.nextMs && w.stage < 500) {
                    w.log.add(hackLine(w));
                    w.stage++;
                    if (w.log.size() > 60) w.log.remove(0);
                    w.nextMs = now + (w.stage <= 27 ? 150 + hrnd(w, 280) : 900 + hrnd(w, 1500));
                }
                // status LEDs + progress
                for (int li = 0; li < 3; li++) {
                    p.setStyle(Paint.Style.FILL);
                    boolean on = ((now / 420) + li) % 3 != 0;
                    int lc = li == 0 ? 0xFF8A7A : li == 1 ? 0xFFC44D : 0x7CE88A;
                    p.setColor(Color.argb((int) ((on ? 245 : 70) * e), Color.red(lc), Color.green(lc), Color.blue(lc)));
                    c.drawCircle(fx0 + u * 0.014f + li * u * 0.034f, fy0 + u * 0.016f, u * 0.0085f, p);
                }
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
                p.setTextAlign(Paint.Align.RIGHT);
                p.setTextSize(u * 0.021f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (200 * e), 0xFF, 0x8A, 0x7A));
                c.drawText(w.stage > 27 ? "● UNTRACEABLE" : "● TRACE RISK " + (18 + (w.stage * 53) % 60) + "%", fx0 + fw2, fy0 + u * 0.023f, p);
                p.setTextAlign(Paint.Align.LEFT);
                float prog = Math.min(1f, w.stage / 27f);
                drawTBar(c, fx0, fy0 + u * 0.034f, fw2, u * 0.024f, prog, 0xFF8A7A, e);
                float logTop = fy0 + u * 0.078f;
                if (w.stage > 27) {
                    p.setTextAlign(Paint.Align.CENTER);
                    p.setTextSize(u * 0.036f);
                    p.setColor(Color.argb((int) (90 * e), 0x7C, 0xE8, 0x8A));
                    c.drawText("ACCESS GRANTED", fx0 + fw2 / 2f, logTop + u * 0.030f, p);
                    p.setColor(Color.argb((int) (245 * e), 0x7C, 0xE8, 0x8A));
                    c.drawText("ACCESS GRANTED", fx0 + fw2 / 2f, logTop + u * 0.028f, p);
                    p.setTextAlign(Paint.Align.LEFT);
                    logTop += u * 0.048f;
                }
                float lineH = u * 0.0335f;
                int maxL = Math.max(1, (int) ((fy0 + fh2 - logTop) / lineH));
                int from = Math.max(0, w.log.size() - maxL);
                p.setTextSize(u * 0.0215f);
                for (int i = from; i < w.log.size(); i++) {
                    String s = w.log.get(i);
                    float ly = logTop + (i - from) * lineH + u * 0.024f;
                    int rgb = s.contains("GRANTED") ? 0x7CE88A
                        : (s.contains("BYPASSED") || s.contains("CRACKED") || s.contains("ROOT") || s.contains("▸")) ? 0xFFC44D
                        : 0xA7F3D0;
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(Color.argb((int) (225 * e), Color.red(rgb), Color.green(rgb), Color.blue(rgb)));
                    String ds = s;
                    while (ds.length() > 4 && p.measureText(ds) > fw2) ds = ds.substring(0, ds.length() - 2);
                    c.drawText(ds, fx0, ly, p);
                }
                drawScanlines(c, fx0, fy0, fw2, fh2, e);
                break; }
            case "help": {
                String[][] cmds = {
                    {"DISPLAYS", ""},
                    {"battery · wifi", "power + uplink windows"},
                    {"memory · disk", "ram + storage windows"},
                    {"sensors · sysinfo", "live feeds + manifest"},
                    {"scan", "full readout + shockwave"},
                    {"WORK THE PHONE", ""},
                    {"torch", "real flashlight toggle"},
                    {"bright N · vol N", "set brightness / volume"},
                    {"home · widget", "home role · widget picker"},
                    {"EFFECTS", ""},
                    {"hack <target>", "fake-hack cinema window"},
                    {"matrix · fireworks", "rain · sky bursts"},
                    {"pulse · disco · spin", "shockwave · lights · drive"},
                    {"glitch · radar", "storm · sweep"},
                    {"wave · orbit", "spectrum · planets"},
                    {"donut · scope", "ascii donut · oscilloscope"},
                    {"eq · warp", "equalizer · warp tunnel"},
                    {"WINDOWS", ""},
                    {"drag title", "move — edges snap together"},
                    {"drag corner", "resize — placement remembered"},
                    {"TERMINAL", ""},
                    {"time · uptime · echo", "clock · session · say it"},
                    {"about · nexus · whoami", "the credits"},
                    {"clear · exit", "wipe · collapse"},
                };
                float yy = y + u * 0.032f;
                for (String[] row : cmds) {
                    if (row[1].isEmpty()) {
                        p.setTypeface(android.graphics.Typeface.MONOSPACE);
                        p.setTextSize(u * 0.021f);
                        p.setStyle(Paint.Style.FILL);
                        p.setColor(Color.argb((int) (220 * e), 0xF0, 0xC0, 0x8A));
                        c.drawText("— " + row[0] + " —", x, yy + u * 0.020f, p);
                        yy += u * 0.040f;
                    } else {
                        p.setTypeface(android.graphics.Typeface.MONOSPACE);
                        p.setTextSize(u * 0.0225f);
                        p.setStyle(Paint.Style.FILL);
                        p.setColor(Color.argb((int) (240 * e), 0xFF, 0xC4, 0x4D));
                        c.drawText(row[0], x, yy + u * 0.020f, p);
                        p.setColor(Color.argb((int) (190 * e), 0x9D, 0xB8, 0xAC));
                        c.drawText(row[1], x + u * 0.235f, yy + u * 0.020f, p);
                        yy += u * 0.0385f;
                    }
                }
                break; }
        }
        p.setTypeface(android.graphics.Typeface.DEFAULT);
    }

    private void drawTermFx(Canvas c, float e, double t) {
        // spawn/scan feedback shockwaves only — the effect COMMANDS
        // now run inside their own windows (v0.29)
        long now = SystemClock.uptimeMillis();
        float cxm = hubMainX + hubMainW / 2f, cym = hubMainY + hubMainH / 2f;
        for (int i = fxPulses.size() - 1; i >= 0; i--) {
            float age = (now - fxPulses.get(i)) / 1300f;
            if (age > 1f) { fxPulses.remove(i); continue; }
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(2f, u * 0.004f * (1f - age)));
            pStroke.setColor(Color.argb((int) (170 * (1f - age) * e), 0xFF, 0xC4, 0x4D));
            c.drawCircle(cxm, cym, u * 0.58f * (1f - (1f - age) * (1f - age)), pStroke);
            pStroke.setColor(Color.argb((int) (120 * (1f - age) * e), 0x2D, 0xD4, 0xBF));
            c.drawCircle(cxm, cym, u * 0.40f * (1f - (1f - age) * (1f - age)), pStroke);
        }
    }

    private void drawControlHub(Canvas c, float e, double t) {
        loadApps();
        refreshTelemetry();
        refreshSwitchStates();
        loadSwOrder();
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (40 * e), 2, 4, 8));
        c.drawRect(0, 0, W, H, p);
        float hp = 1f - (float) Math.pow(1f - hubProg, 3);
        float drop = (1f - hp) * H * 0.62f;
        float armOut = hp < 0.88f ? 0f : (hp - 0.88f) / 0.12f;
        float mx = u * 0.055f, top = H * 0.045f, areaH = H * 0.905f;
        float gap = u * 0.036f;
        float termH = u * 0.148f;
        // ---- panel stack layout (Jeff v0.22: separate panels, gears between) ----
        int swRows = Math.max(1, (swOrder.size() + 3) / 4);
        int visRows = Math.min(2, swRows);
        boolean chipsRow = swEdit && swOrder.size() < SW_IDS.length;
        float cellH = u * 0.178f;
        float pDialH = pickMode ? 0 : u * 0.298f;
        float pSwH = pickMode ? 0 : u * 0.080f + visRows * cellH + (chipsRow ? u * 0.060f : 0);
        float pSlH = pickMode ? 0 : u * 0.252f;
        float pWidH = pickMode ? 0 : u * 0.330f;
        float pAppsH = areaH - termH - gap - (pickMode ? 0 : pDialH + pSwH + pSlH + pWidH + 4 * gap);
        float pDialY = top - drop;
        float pSwY = pDialY + pDialH + (pickMode ? 0 : gap);
        float pSlY = pSwY + pSwH + (pickMode ? 0 : gap);
        float pWidY = pickMode ? pDialY : pSlY + pSlH + gap;
        float pAppsY = pickMode ? pDialY : pWidY + pWidH + gap;
        float pAppsBot = pAppsY + pAppsH;
        float termY = pAppsBot + gap;
        hubMainX = mx; hubMainY = pDialY; hubMainW = W - 2 * mx; hubMainH = pAppsBot - pDialY;
        hubTermY = termY; hubTermH = termH;
        // entrance machinery: gears turning on the top edge + arms
        drawBrassGear(c, -u * 0.014f, -u * 0.014f, u * 0.105f, hp * 300 + t * 14, e);
        drawBrassGear(c, W + u * 0.014f, -u * 0.014f, u * 0.086f, -(hp * 260 + t * 11), e);
        drawBrassGear(c, W * 0.30f, -u * 0.030f, u * 0.052f, -(hp * 380 + t * 20), e);
        if (drop > 2f || armOut > 0f) {
            drawTopArm(c, hubMainX + u * 0.055f, hubMainY, e, armOut);
            drawTopArm(c, hubMainX + hubMainW - u * 0.055f, hubMainY, e, armOut);
        }
        // Jeff v0.30: the big side gears — the right one large (his red
        // loop), the left one smaller (his blue loop), centred on the
        // stack. Drawn BEHIND the panels and the drawers; the panel
        // bodies are cut around them, so half a gear shows at each side
        float stackH = (termY + termH) - pDialY;
        ntLx = hubMainX - u * 0.030f; ntRx = hubMainX + hubMainW + u * 0.030f;
        ntLy = ntRy = pDialY + stackH * 0.44f;
        ntLr = u * 0.148f; ntRr = u * 0.254f;
        notchOn = true;
        drawBrassGear(c, ntLx, ntLy, u * 0.115f, t * 9 + hp * 240, e);
        drawBrassGear(c, ntRx, ntRy, u * 0.205f, -(t * 7 + hp * 200), e);
        float innerX = hubMainX + u * 0.024f, innerW = hubMainW - u * 0.048f;
        boolean panelsVis = termProg < 0.55f;
        swHits.clear(); swHitIds.clear(); swAddHits.clear(); swAddIds.clear();
        brightHit = null; volHit = null;
        if (!pickMode && panelsVis) {
            // ============ PANEL 1: the dials ============
            drawPanel(c, hubMainX, pDialY, hubMainW, pDialH, "SHIP'S SYSTEMS", 0xC7, 0x9A, 0x55, e, t, false);
            drawPanelGears(c, hubMainX, pDialY, hubMainW, pDialH, e, t);
            float dialR = u * 0.080f, colW = innerW / 4f;
            float dialCy = pDialY + u * 0.076f + dialR;
            float wifiPct = !wifiOn ? 0f : wifiDbm <= -127 || wifiDbm >= 0 ? 55f
                : clamp((wifiDbm + 95f) / 50f * 100f, 4f, 100f);
            drawDial(c, 0, innerX + colW * 0.5f, dialCy, dialR, battPct >= 0 ? battPct : 0,
                "BATTERY", battPct >= 0 ? battPct + "%" : "--", e);
            drawDial(c, 1, innerX + colW * 1.5f, dialCy, dialR, ramPct >= 0 ? ramPct : 0,
                "MEMORY", ramPct >= 0 ? ramPct + "%" : "--", e);
            drawDial(c, 2, innerX + colW * 2.5f, dialCy, dialR, storagePct >= 0 ? storagePct : 0,
                "STORAGE", storagePct >= 0 ? storagePct + "%" : "--", e);
            drawDial(c, 3, innerX + colW * 3.5f, dialCy, dialR, wifiPct,
                "WI-FI", !wifiOn ? "OFF" : wifiDbm <= -127 || wifiDbm >= 0 ? "ON" : wifiDbm + "dBm", e);
            drawGapGears(c, hubMainX, hubMainW, pDialY + pDialH + gap / 2f, e, t);
            // ============ PANEL 2: the switch bank ============
            drawPanel(c, hubMainX, pSwY, hubMainW, pSwH,
                swEdit ? "SWITCHES // CUSTOMISING" : "SWITCHES", 0xC7, 0x9A, 0x55, e, t, false);
            drawPanelGears(c, hubMainX, pSwY, hubMainW, pSwH, e, t);
            float cellW = innerW / 4f;
            float gridY = pSwY + u * 0.066f;
            long nowMs = SystemClock.uptimeMillis();
            // Jeff v0.30: with more switches than fit, the bank slowly
            // scrolls through them all when idle; a touch pauses the
            // drift for a few seconds and a drag scrolls by hand
            float contentH = swRows * cellH, visH = visRows * cellH;
            if (!swEdit && swRows > visRows) {
                float dt = Math.min(60f, nowMs - swScrollMs);
                swScrollMs = nowMs;
                if (nowMs - swLastInteractMs > 3000) {
                    swScroll += dt * u * 0.000022f;
                    if (swScroll >= contentH) swScroll -= contentH;
                }
            } else swScrollMs = nowMs;
            c.save();
            c.clipRect(innerX - u * 0.004f, gridY - u * 0.004f, innerX + innerW + u * 0.004f, gridY + visH + u * 0.004f);
            for (int i = 0; i < swOrder.size(); i++) {
                String id = swOrder.get(i);
                int col = i % 4, row = i / 4;
                float cxp = innerX + col * cellW;
                boolean on = swState(id);
                float wob = swEdit ? (float) Math.sin(nowMs * 0.02 + i * 1.7) * 1.6f : 0f;
                for (int copy = 0; copy < 2; copy++) {
                    float cyp = gridY + row * cellH - swScroll + copy * contentH;
                    if (cyp + cellH < gridY - u * 0.004f || cyp > gridY + visH + u * 0.004f) continue;
                c.save();
                c.translate(cxp + cellW / 2f, cyp + cellH / 2f);
                c.rotate(wob);
                c.translate(-cellW / 2f, -cellH / 2f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) ((on ? 205 : 165) * e), on ? 0x3A : 0x24, on ? 0x26 : 0x18, on ? 0x0C : 0x0E));
                c.drawRoundRect(u * 0.008f, u * 0.008f, cellW - u * 0.008f, cellH - u * 0.008f, u * 0.012f, u * 0.012f, p);
                pStroke.setStyle(Paint.Style.STROKE);
                pStroke.setStrokeWidth(Math.max(1.4f, u * 0.0022f));
                pStroke.setColor(Color.argb((int) ((on ? 250 : 170) * e), 0xC7, 0x9A, 0x55));
                c.drawRoundRect(u * 0.008f, u * 0.008f, cellW - u * 0.008f, cellH - u * 0.008f, u * 0.012f, u * 0.012f, pStroke);
                if (on) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(Color.argb((int) (200 * e), 0xFF, 0xC4, 0x4D));
                    c.drawCircle(cellW / 2f, u * 0.026f, u * 0.0060f, p);
                }
                drawSwitchGlyph(c, id, cellW / 2f, cellH * 0.44f, u * 0.036f, on, e);
                p.setStyle(Paint.Style.FILL);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
                p.setTextSize(u * 0.0205f);
                p.setColor(Color.argb((int) (225 * e), 0xF0, 0xE2, 0xC8));
                String lab = "?";
                for (int li = 0; li < SW_IDS.length; li++) if (SW_IDS[li].equals(id)) lab = SW_LABELS[li];
                c.drawText(lab, cellW / 2f, cellH - u * 0.020f, p);
                if (swEdit) {
                    p.setColor(Color.argb((int) (240 * e), 0xC0, 0x39, 0x2B));
                    c.drawCircle(cellW - u * 0.024f, u * 0.024f, u * 0.0165f, p);
                    pStroke.setStrokeWidth(Math.max(1.6f, u * 0.0032f));
                    pStroke.setColor(Color.argb((int) (245 * e), 0xFF, 0xFF, 0xFF));
                    float xr = u * 0.0075f;
                    c.drawLine(cellW - u * 0.024f - xr, u * 0.024f - xr, cellW - u * 0.024f + xr, u * 0.024f + xr, pStroke);
                    c.drawLine(cellW - u * 0.024f - xr, u * 0.024f + xr, cellW - u * 0.024f + xr, u * 0.024f - xr, pStroke);
                }
                c.restore();
                if (hubProg > 0.5f && cyp >= gridY - 1f && cyp + cellH <= gridY + visH + 1f) {
                    swHits.add(new float[]{cxp, cyp, cxp + cellW, cyp + cellH});
                    swHitIds.add(id);
                }
                }
            }
            c.restore();
            float bankBot = gridY + visRows * cellH;
            if (chipsRow) {
                float chipY = bankBot + u * 0.008f, chipX = innerX;
                p.setTextAlign(Paint.Align.LEFT);
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
                p.setTextSize(u * 0.021f);
                for (String id : SW_IDS) {
                    if (swOrder.contains(id)) continue;
                    String lab = "?";
                    for (int li = 0; li < SW_IDS.length; li++) if (SW_IDS[li].equals(id)) lab = SW_LABELS[li];
                    String txt = "+ " + lab;
                    float cw2 = p.measureText(txt) + u * 0.024f;
                    if (chipX + cw2 > innerX + innerW) { chipX = innerX; chipY += u * 0.052f; }
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(Color.argb((int) (150 * e), 0x2E, 0x20, 0x10));
                    c.drawRoundRect(chipX, chipY, chipX + cw2, chipY + u * 0.044f, u * 0.010f, u * 0.010f, p);
                    p.setColor(Color.argb((int) (235 * e), 0xFF, 0xE3, 0xC2));
                    c.drawText(txt, chipX + u * 0.012f, chipY + u * 0.031f, p);
                    swAddHits.add(new float[]{chipX, chipY, chipX + cw2, chipY + u * 0.044f});
                    swAddIds.add(id);
                    chipX += cw2 + u * 0.012f;
                }
            }
            swBankX = hubMainX; swBankY = pSwY; swBankW = hubMainW; swBankH = pSwH;
            drawGapGears(c, hubMainX, hubMainW, pSwY + pSwH + gap / 2f, e, t);
            // ============ PANEL 3: sliders ============
            drawPanel(c, hubMainX, pSlY, hubMainW, pSlH, "BRIGHTNESS // VOLUME", 0xC7, 0x9A, 0x55, e, t, false);
            drawPanelGears(c, hubMainX, pSlY, hubMainW, pSlH, e, t);
            String[] slLab = {"BRIGHT", "VOLUME"};
            for (int sIdx = 0; sIdx < 2; sIdx++) {
                float ry = pSlY + u * 0.072f + sIdx * u * 0.082f;
                p.setStyle(Paint.Style.FILL);
                p.setTextAlign(Paint.Align.LEFT);
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
                p.setTextSize(u * 0.021f);
                p.setColor(Color.argb((int) (220 * e), 0xF0, 0xE2, 0xC8));
                c.drawText(slLab[sIdx], innerX, ry + u * 0.026f, p);
                float tx0 = innerX + u * 0.180f, tx1 = innerX + innerW - u * 0.056f;
                float tcy = ry + u * 0.018f;
                pStroke.setStyle(Paint.Style.STROKE);
                pStroke.setStrokeWidth(Math.max(2f, u * 0.0035f));
                pStroke.setColor(Color.argb((int) (160 * e), 0x8A, 0x5A, 0x24));
                c.drawLine(tx0, tcy, tx1, tcy, pStroke);
                for (int tk = 0; tk <= 10; tk++) {
                    float txp = tx0 + (tx1 - tx0) * tk / 10f;
                    c.drawLine(txp, tcy - u * 0.006f, txp, tcy + u * 0.006f, pStroke);
                }
                float val = sIdx == 0 ? Math.max(0f, brightVal) : Math.max(0f, volVal);
                pStroke.setStrokeWidth(Math.max(2.4f, u * 0.0045f));
                pStroke.setColor(Color.argb((int) (245 * e), 0xFF, 0xC4, 0x4D));
                c.drawLine(tx0, tcy, tx0 + (tx1 - tx0) * val, tcy, pStroke);
                drawBrassGear(c, tx0 + (tx1 - tx0) * val, tcy, u * 0.021f, val * 300 + (sIdx == 0 ? 0 : 40), e);
                // a gear on each end of the track, turning WITH the value —
                // meshing against the knob gear; grabbing either end gear
                // drags the slider just like the track does
                drawBrassGear(c, tx0 - u * 0.031f, tcy, u * 0.0195f, -val * 340 + t * 5, e);
                drawBrassGear(c, tx1 + u * 0.031f, tcy, u * 0.0195f, val * 340 - t * 5, e);
                float[] hit = {tx0 - u * 0.058f, ry - u * 0.008f, tx1 + u * 0.058f, ry + u * 0.062f};
                if (sIdx == 0) brightHit = hit; else volHit = hit;
            }
            p.setTypeface(android.graphics.Typeface.DEFAULT);
            drawGapGears(c, hubMainX, hubMainW, pSlY + pSlH + gap / 2f, e, t);
        }
        // ============ PANEL 4: the widget ============
        if (!pickMode && panelsVis) {
            drawPanel(c, hubMainX, pWidY, hubMainW, pWidH,
                widgetPresent ? "WIDGET // HOLD TITLE TO REMOVE" : "WIDGET", 0xC7, 0x9A, 0x55, e, t, false);
            drawPanelGears(c, hubMainX, pWidY, hubMainW, pWidH, e, t);
            widX = hubMainX; widY = pWidY; widW = hubMainW; widH = pWidH;
            if (!widgetPresent) {
                p.setStyle(Paint.Style.FILL);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTypeface(android.graphics.Typeface.MONOSPACE);
                p.setTextSize(u * 0.026f);
                p.setColor(Color.argb((int) (200 * e), 0xF0, 0xC0, 0x8A));
                c.drawText("+ ADD A WIDGET", hubMainX + hubMainW / 2f, pWidY + pWidH * 0.52f, p);
                p.setTextSize(u * 0.020f);
                p.setColor(Color.argb((int) (150 * e), 0xF0, 0xE2, 0xC8));
                c.drawText("clock, weather, music — any widget, live in the hub", hubMainX + hubMainW / 2f, pWidY + pWidH * 0.52f + u * 0.036f, p);
                p.setTypeface(android.graphics.Typeface.DEFAULT);
                p.setTextAlign(Paint.Align.LEFT);
            }
            drawGapGears(c, hubMainX, hubMainW, pWidY + pWidH + gap / 2f, e, t);
        }
        // sync the real widget view to its panel (hidden while pickMode)
        if (getContext() instanceof MainActivity) {
            boolean show = !pickMode && hubProg > 0.5f && termProg < 0.05f;
            if (show != widShown || show) {
                ((MainActivity) getContext()).layoutWidgetPanel(
                    innerX, pWidY + u * 0.056f, innerW, pWidH - u * 0.070f, show && widgetPresent);
                widShown = show;
            }
        }
        // ============ PANEL 5: all apps ============
        if (panelsVis) {
        drawPanel(c, hubMainX, pAppsY, hubMainW, pAppsH,
            pickMode ? "PICK // ADD TO SPHERE" : "ALL APPS", 0xC7, 0x9A, 0x55, e, t, false);
        drawPanelGears(c, hubMainX, pAppsY, hubMainW, pAppsH, e, t);
        float gridTopY = pAppsY + u * 0.066f;
        float gridBot = pAppsY + pAppsH - u * 0.016f;
        gridLeft = innerX; gridTop = gridTopY; gridViewH = gridBot - gridTopY;
        gridCellW = innerW / 4f;
        float iconSz = u * 0.112f;
        gridCellH = iconSz + u * 0.068f;
        c.save();
        c.clipRect(innerX, gridTopY, innerX + innerW, gridBot);
        Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);
        bp.setAlpha((int) (255 * e));
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(u * 0.024f);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1f, u * 0.0012f));
        for (int i = 0; i < appEntries.size(); i++) {
            AppEntry en = appEntries.get(i);
            int col = i % 4, row = i / 4;
            float cxp = innerX + (col + 0.5f) * gridCellW;
            float cyp = gridTopY + row * gridCellH - gridScroll;
            if (cyp + gridCellH < gridTopY || cyp > gridBot) continue;
            pStroke.setColor(Color.argb((int) (40 * e), 0xC7, 0x9A, 0x55));
            c.drawRect(cxp - gridCellW * 0.44f, cyp + u * 0.004f, cxp + gridCellW * 0.44f, cyp + gridCellH - u * 0.004f, pStroke);
            RectF dst = new RectF(cxp - iconSz / 2f, cyp + u * 0.008f, cxp + iconSz / 2f, cyp + u * 0.008f + iconSz);
            c.drawBitmap(en.bmp, null, dst, bp);
            String lab = en.label.length() > 12 ? en.label.substring(0, 11) + "…" : en.label;
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (225 * e), 0xF0, 0xE8, 0xDC));
            c.drawText(lab, cxp, cyp + u * 0.008f + iconSz + u * 0.040f, p);
        }
        c.restore();
        p.setTextAlign(Paint.Align.LEFT);
        p.setTypeface(android.graphics.Typeface.DEFAULT);
        drawGapGears(c, hubMainX, hubMainW, pAppsBot + gap / 2f, e, t);
        } // panelsVis (apps)
        // ============ PANEL 5: terminal strip ============
        drawTerminal(c, e, t, hubMainX, termY, hubMainW, termH, top, areaH);
        // v0.30: the small blend gears are gone — the big side gears
        // (drawn behind the stack, above) replaced them. Notches end
        // here: the drawers slide OVER the gears, windows stay square
        notchOn = false;
        drawHubDrawers(c, e, t);
        // v0.27: terminal windows + FX ride on top of everything
        if (termProg > 0.02f || !termWins.isEmpty()) drawTermWins(c, e, t);
        drawTermFx(c, e, t);
        releaseSensorsIfUnused();
    }

    private float drawDrawerSection(Canvas c, float x, float y, float w, float h,
                                    String title, float e, double t, float ra) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (185 * e * ra), 0x2E, 0x1E, 0x0E));
        c.drawRoundRect(x, y, x + w, y + h, u * 0.012f, u * 0.012f, p);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0018f));
        pStroke.setColor(Color.argb((int) (200 * e * ra), 0xC7, 0x9A, 0x55));
        c.drawRoundRect(x, y, x + w, y + h, u * 0.012f, u * 0.012f, pStroke);
        drawBrassGear(c, x + u * 0.026f, y + u * 0.026f, u * 0.0135f, t * 40, e * ra);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(android.graphics.Typeface.MONOSPACE);
        p.setTextAlign(Paint.Align.LEFT);
        p.setTextSize(u * 0.0235f);
        p.setColor(Color.argb((int) (235 * e * ra), 0xF0, 0xC0, 0x8A));
        c.drawText(title, x + u * 0.048f, y + u * 0.035f, p);
        p.setTypeface(android.graphics.Typeface.DEFAULT);
        return y + u * 0.048f;
    }

    /** One plated row inside a drawer section. */
    private void drawDrawerRow(Canvas c, float x, float y, float w, float rowH,
                               String label, Bitmap icon, boolean mirror, float e, float ra) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (170 * e * ra), 0x1E, 0x12, 0x08));
        c.drawRoundRect(x, y, x + w, y + rowH * 0.80f, u * 0.009f, u * 0.009f, p);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1f, u * 0.0012f));
        pStroke.setColor(Color.argb((int) (120 * e * ra), 0xC7, 0x9A, 0x55));
        c.drawRoundRect(x, y, x + w, y + rowH * 0.80f, u * 0.009f, u * 0.009f, pStroke);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb((int) (230 * e * ra), 0xC7, 0x9A, 0x55));
        c.drawCircle(x + (mirror ? w - u * 0.020f : u * 0.020f), y + rowH * 0.40f, u * 0.0042f, p);
        float textX = x + u * 0.038f;
        if (icon != null) {
            RectF dst = new RectF(textX, y + rowH * 0.10f, textX + rowH * 0.60f, y + rowH * 0.70f);
            Paint ip = new Paint(Paint.ANTI_ALIAS_FLAG);
            ip.setAlpha((int) (255 * e * ra));
            c.drawBitmap(icon, null, dst, ip);
            textX += rowH * 0.74f;
        }
        p.setTextSize(u * 0.028f);
        p.setColor(Color.argb((int) (235 * e * ra), 0xF0, 0xE8, 0xDC));
        p.setTextAlign(Paint.Align.LEFT);
        c.drawText(label, textX, y + rowH * 0.53f, p);
        p.setTextSize(u * 0.032f);
        p.setColor(Color.argb((int) (190 * e * ra), 0xF0, 0xC0, 0x8A));
        p.setTextAlign(Paint.Align.RIGHT);
        c.drawText(">", x + w - u * 0.016f, y + rowH * 0.55f, p);
        p.setTextAlign(Paint.Align.LEFT);
    }

    private void drawHubDrawers(Canvas c, float e, double t) {
        float dw = W * 0.64f, dTop = H * 0.045f, dH = H * 0.91f;
        float maxP = Math.max(drawerProgL, drawerProgR);
        if (maxP > 0.02f) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (70 * maxP * e), 0, 0, 0));
            c.drawRect(0, 0, W, H, p);
        }
        drHitsL.clear(); drIdxL.clear(); drHitsR.clear(); drIdxR.clear();
        float rowH = u * 0.096f, titleH = u * 0.052f;
        // ---------- left drawer: system links in three ornate sections ----------
        if (drawerProgL > 0.02f) {
            float dx = -dw * (1f - drawerProgL);
            drawPanel(c, dx, dTop, dw, dH, "SYSTEM // LINKS", 0xC7, 0x9A, 0x55, e, t, false);
            // corner gears + gears riding the leading edge
            drawBrassGear(c, dx + u * 0.030f, dTop + dH - u * 0.030f, u * 0.021f, -t * 30, e * drawerProgL);
            drawBrassGear(c, dx + dw - u * 0.030f, dTop + dH - u * 0.030f, u * 0.021f, t * 30, e * drawerProgL);
            for (int gi = 0; gi < 3; gi++)
                drawBrassGear(c, dx + dw - u * 0.006f, dTop + dH * (0.28f + gi * 0.22f), u * 0.017f,
                    drawerProgL * 540 + gi * 40, e * drawerProgL);
            String[][] groups = {{"GEARWORKS", "0", "11", "12", "13", "14"}, {"CONNECT", "2", "3"}, {"DEVICE", "4", "5", "6", "7"}, {"SYSTEM", "1", "8", "9", "10"}};
            float secX = dx + u * 0.020f, secW = dw - u * 0.040f;
            float sy = dTop + titleH + u * 0.016f;
            int itemIdx = 0;
            for (String[] g : groups) {
                int n = g.length - 1;
                float secH = u * 0.048f + n * rowH + u * 0.010f;
                float ra0 = clamp(drawerProgL * 1.7f - itemIdx * 0.07f, 0f, 1f);
                float ry = drawDrawerSection(c, secX, sy, secW, secH, g[0], e, t, ra0);
                for (int k = 1; k < g.length; k++) {
                    int li = Integer.parseInt(g[k]);
                    float ra = clamp(drawerProgL * 1.7f - itemIdx * 0.07f, 0f, 1f);
                    itemIdx++;
                    if (ra <= 0.01f) continue;
                    float rx = secX + u * 0.014f, rw = secW - u * 0.028f;
                    drawDrawerRow(c, rx, ry, rw, rowH, SYS_LINKS[li][0], null, false, e, ra);
                    if (drawerProgL > 0.5f) {
                        drHitsL.add(new float[]{rx, ry, rx + rw, ry + rowH * 0.80f});
                        drIdxL.add(li);
                    }
                    ry += rowH;
                }
                sy += secH + u * 0.016f;
            }
        }
        // ---------- right drawer: quick launch, two ornate sections ----------
        if (drawerProgR > 0.02f) {
            float dx = W - dw * drawerProgR;
            drawPanel(c, dx, dTop, dw, dH, "QUICK // LAUNCH", 0xC7, 0x9A, 0x55, e, t, false);
            drawBrassGear(c, dx + u * 0.030f, dTop + dH - u * 0.030f, u * 0.021f, t * 30, e * drawerProgR);
            drawBrassGear(c, dx + dw - u * 0.030f, dTop + dH - u * 0.030f, u * 0.021f, -t * 30, e * drawerProgR);
            for (int gi = 0; gi < 3; gi++)
                drawBrassGear(c, dx + u * 0.006f, dTop + dH * (0.28f + gi * 0.22f), u * 0.017f,
                    -(drawerProgR * 540 + gi * 40), e * drawerProgR);
            float secX = dx + u * 0.020f, secW = dw - u * 0.040f;
            float sy = dTop + titleH + u * 0.016f;
            int half = (drawerApps.size() + 1) / 2;
            int itemIdx = 0;
            for (int sec = 0; sec < 2; sec++) {
                int from = sec == 0 ? 0 : half, to = sec == 0 ? half : drawerApps.size();
                if (from >= to) break;
                float secH = u * 0.048f + (to - from) * rowH + u * 0.010f;
                float ra0 = clamp(drawerProgR * 1.7f - itemIdx * 0.07f, 0f, 1f);
                float ry = drawDrawerSection(c, secX, sy, secW, secH, sec == 0 ? "FIRST CREW" : "MORE CREW", e, t, ra0);
                for (int i = from; i < to; i++) {
                    float ra = clamp(drawerProgR * 1.7f - itemIdx * 0.07f, 0f, 1f);
                    itemIdx++;
                    if (ra <= 0.01f) continue;
                    String lab = drawerApps.get(i).label;
                    if (lab.length() > 16) lab = lab.substring(0, 15) + "…";
                    float rx = secX + u * 0.014f, rw = secW - u * 0.028f;
                    drawDrawerRow(c, rx, ry, rw, rowH, lab, drawerApps.get(i).bmp, true, e, ra);
                    if (drawerProgR > 0.5f) {
                        drHitsR.add(new float[]{rx, ry, rx + rw, ry + rowH * 0.80f});
                        drIdxR.add(i);
                    }
                    ry += rowH;
                }
                sy += secH + u * 0.016f;
            }
        }
        // ---------- gear tabs: spinning brass gears on the edges ----------
        if (!pickMode) {
            float tabCY = hubMainY + hubMainH * 0.5f;
            float gearR = u * 0.054f;
            // left gear tab (SYS)
            float lx = drawerProgL * dw + u * 0.026f;
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(2f, u * 0.0045f));
            pStroke.setColor(Color.argb((int) (215 * e), 0xC7, 0x9A, 0x55));
            c.drawLine(0, tabCY, lx, tabCY, pStroke);
            drawBrassGear(c, lx, tabCY, gearR, t * 26 + drawerProgL * 260, e);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (225 * e), 0x2E, 0x1E, 0x0E));
            c.drawRoundRect(lx - u * 0.034f, tabCY + gearR + u * 0.008f, lx + u * 0.034f, tabCY + gearR + u * 0.040f, u * 0.007f, u * 0.007f, p);
            pStroke.setStrokeWidth(Math.max(1.2f, u * 0.0018f));
            pStroke.setColor(Color.argb((int) (230 * e), 0xC7, 0x9A, 0x55));
            c.drawRoundRect(lx - u * 0.034f, tabCY + gearR + u * 0.008f, lx + u * 0.034f, tabCY + gearR + u * 0.040f, u * 0.007f, u * 0.007f, pStroke);
            p.setTypeface(android.graphics.Typeface.MONOSPACE);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(u * 0.021f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (240 * e), 0xF0, 0xC0, 0x8A));
            c.drawText("SYS", lx, tabCY + gearR + u * 0.031f, p);
            // right gear tab (APPS)
            float rx2 = W - drawerProgR * dw - u * 0.026f;
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(Math.max(2f, u * 0.0045f));
            pStroke.setColor(Color.argb((int) (215 * e), 0xC7, 0x9A, 0x55));
            c.drawLine(rx2, tabCY, W, tabCY, pStroke);
            drawBrassGear(c, rx2, tabCY, gearR, -(t * 26 + drawerProgR * 260), e);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (225 * e), 0x2E, 0x1E, 0x0E));
            c.drawRoundRect(rx2 - u * 0.038f, tabCY + gearR + u * 0.008f, rx2 + u * 0.038f, tabCY + gearR + u * 0.040f, u * 0.007f, u * 0.007f, p);
            pStroke.setColor(Color.argb((int) (230 * e), 0xC7, 0x9A, 0x55));
            c.drawRoundRect(rx2 - u * 0.038f, tabCY + gearR + u * 0.008f, rx2 + u * 0.038f, tabCY + gearR + u * 0.040f, u * 0.007f, u * 0.007f, pStroke);
            p.setTextSize(u * 0.021f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (240 * e), 0xF0, 0xC0, 0x8A));
            c.drawText("APPS", rx2, tabCY + gearR + u * 0.031f, p);
            p.setTypeface(android.graphics.Typeface.DEFAULT);
            p.setTextAlign(Paint.Align.LEFT);
        }
    }

    private float maxGridScroll() {
        int rows = (appEntries.size() + 3) / 4;
        float vh = gridViewH > 0 ? gridViewH : H * 0.5f;
        return Math.max(0f, rows * gridCellH - vh);
    }

    public boolean closeUiIfOpen() {
        if (eightMenu) { eightMenu = false; return true; }
        if (termExpanded) { termExpanded = false; return true; }
        if (!termWins.isEmpty()) { termWins.remove(termWins.size() - 1); releaseSensorsIfUnused(); return true; }
        if (drawerL || drawerR) { drawerL = false; drawerR = false; return true; }
        if (editMode) { editMode = false; return true; }
        if (hudFocus > 0) { hudFocus = 0; return true; }
        if (fxOn) { fxOn = false; return true; }
        if (hubOpen) { hubOpen = false; pickMode = false; return true; }
        if (uiOpen) { uiOpen = false; return true; }
        return false;
    }

    private void launch(Intent in) {
        try {
            Intent li = (Intent) in.clone();
            li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(li);
            uiOpen = false;
            hubOpen = false;
            drawerL = false;
            drawerR = false;
            editMode = false;
            pickMode = false;
        } catch (Exception ignored) { }
    }

    @Override public boolean onTouchEvent(MotionEvent ev) {
        float x = ev.getX(), y = ev.getY();
        switch (ev.getAction()) {
            case MotionEvent.ACTION_DOWN:
                downX = x; downY = y; lastTouchX = x; lastTouchY = y; dragging = false;
                touchDown = true;
                downTimeMs = SystemClock.uptimeMillis();
                longPressFired = false;
                // v0.49: an open 8-ball menu swallows the touch;
                // the button tracks its own press for long-press
                if (eightMenu) return true;
                // v0.75: a press on a switch-ring band grabs
                // that ring for a spin
                swDragRing = -1; swDragMoved = 0;
                if (fxProg > 0.5f && hudFocus == 5) {
                    float rrad = (float) Math.hypot(x - ringCx, y - ringCy);
                    for (int ri = 0; ri < 3; ri++) {
                        if (Math.abs(rrad - SW_RING_R[ri] * u) < u * 0.050f) {
                            swDragRing = ri;
                            swDragAng = Math.toDegrees(Math.atan2(y - ringCy, x - ringCx));
                            break;
                        }
                    }
                }
                eightDownMs = 0; eightLongFired = false;
                if (uiProg > 0.5f && hubProg < 0.3f && eightX > 0
                        && Math.hypot(x - eightX, y - eightY) < u * 0.085f) {
                    eightDownMs = downTimeMs;
                    eightDownX = x; eightDownY = y;
                }
                // v0.27: terminal windows sit on top — drag by title,
                // × closes, body brings to front and swallows the touch
                winDrag = null; winResize = null;
                boolean winHit = false;
                if (hubOpen && !termWins.isEmpty() && drawerProgL < 0.3f && drawerProgR < 0.3f) {
                    for (int wi = termWins.size() - 1; wi >= 0; wi--) {
                        TermWin w = termWins.get(wi);
                        if (x >= w.x && x <= w.x + w.w && y >= w.y && y <= w.y + w.h) {
                            winHit = true;
                            termWins.remove(wi); termWins.add(w);
                            if (x > w.x + w.w - u * 0.058f && y > w.y + w.h - u * 0.058f) {
                                // v0.59: the corner zone owns resize
                                winResize = w;
                            } else if (x > w.x + w.w - u * 0.058f && y < w.y + u * 0.054f) {
                                termWins.remove(w);
                                releaseSensorsIfUnused();
                            } else if (y < w.y + u * 0.054f) {
                                winDrag = w; winDragDx = x - w.x; winDragDy = y - w.y;
                            }
                            break;
                        }
                    }
                }
                // v0.21: grabbing a hub slider starts a drag immediately
                dragSlider = -1;
                if (winHit) { /* windows swallow: no slider grab underneath */ }
                if (!winHit && hubOpen && hubProg > 0.5f && drawerProgL < 0.3f && drawerProgR < 0.3f) {
                    if (brightHit != null && x >= brightHit[0] && x <= brightHit[2] && y >= brightHit[1] && y <= brightHit[3]) {
                        dragSlider = 0;
                        applySlider(0, (x - (brightHit[0] + u * 0.02f)) / (brightHit[2] - brightHit[0] - u * 0.04f));
                    } else if (volHit != null && x >= volHit[0] && x <= volHit[2] && y >= volHit[1] && y <= volHit[3]) {
                        dragSlider = 1;
                        applySlider(1, (x - (volHit[0] + u * 0.02f)) / (volHit[2] - volHit[0] - u * 0.04f));
                    }
                }
                bankDrag = hubOpen && !pickMode && swBankW > 0 && x >= swBankX && x <= swBankX + swBankW
                        && y >= swBankY && y <= swBankY + swBankH;
                if (bankDrag) swLastInteractMs = SystemClock.uptimeMillis();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (eightMenu) return true;
                if (swDragRing >= 0) {
                    double ang = Math.toDegrees(Math.atan2(y - ringCy, x - ringCx));
                    double d = ang - swDragAng;
                    while (d > 180) d -= 360;
                    while (d < -180) d += 360;
                    swRingAng[swDragRing] += d;
                    swDragMoved += (float) Math.abs(d);
                    swRingVel[swDragRing] = swRingVel[swDragRing] * 0.6f + (float) d * 24f;
                    swDragAng = ang;
                    return true;
                }
                if (eightDownMs > 0 && Math.hypot(x - eightDownX, y - eightDownY) > u * 0.06f) eightDownMs = 0;
                if (winDrag != null) {
                    float nx = clamp(x - winDragDx, -winDrag.w * 0.4f, W - winDrag.w * 0.6f);
                    float ny = clamp(y - winDragDy, 0, H - u * 0.06f);
                    // v0.59: edges find each other — snap to the
                    // screen edges and to sibling windows, so the
                    // terminals tile instead of piling up
                    float th = u * 0.022f;
                    java.util.ArrayList<Float> xs = new java.util.ArrayList<>();
                    xs.add(0f); xs.add(W - winDrag.w);
                    xs.add(hubMainX); xs.add(hubMainX + hubMainW - winDrag.w);
                    java.util.ArrayList<Float> ys = new java.util.ArrayList<>();
                    ys.add(0f); ys.add(H - winDrag.h);
                    for (TermWin o : termWins) {
                        if (o == winDrag) continue;
                        xs.add(o.x); xs.add(o.x + o.w - winDrag.w);
                        xs.add(o.x - winDrag.w); xs.add(o.x + o.w);
                        ys.add(o.y); ys.add(o.y + o.h - winDrag.h);
                        ys.add(o.y - winDrag.h); ys.add(o.y + o.h);
                    }
                    for (float cxd : xs) if (Math.abs(nx - cxd) < th) { nx = cxd; break; }
                    for (float cyd : ys) if (Math.abs(ny - cyd) < th) { ny = cyd; break; }
                    winDrag.x = nx; winDrag.y = ny;
                    lastTouchX = x; lastTouchY = y;
                } else if (winResize != null) {
                    winResize.w = clamp(x - winResize.x, u * 0.42f, W * 0.97f);
                    winResize.h = clamp(y - winResize.y, u * 0.30f, H * 0.82f);
                    lastTouchX = x; lastTouchY = y;
                } else if (dragSlider >= 0) {
                    float[] hit = dragSlider == 0 ? brightHit : volHit;
                    if (hit != null) applySlider(dragSlider, (x - (hit[0] + u * 0.02f)) / (hit[2] - hit[0] - u * 0.04f));
                    lastTouchX = x; lastTouchY = y;
                } else if (hubOpen && uiProg > 0.5f && drawerProgL < 0.3f && drawerProgR < 0.3f) {
                    float dy = y - lastTouchY;
                    if (Math.abs(y - downY) > u * 0.02f) dragging = true;
                    if (bankDrag) {
                        swLastInteractMs = SystemClock.uptimeMillis();
                        if (dragging) {
                            float contentH = Math.max(1, (swOrder.size() + 3) / 4) * (u * 0.178f);
                            swScroll -= dy;
                            while (swScroll < 0) swScroll += contentH;
                            while (swScroll >= contentH) swScroll -= contentH;
                        }
                    } else if (dragging) gridScroll = clamp(gridScroll - dy, 0f, maxGridScroll());
                    lastTouchY = y;
                } else if (uiOpen && uiProg > 0.5f) {
                    float dx = x - lastTouchX, dy2 = y - lastTouchY;
                    if (Math.hypot(x - downX, y - downY) > u * 0.025f) dragging = true;
                    if (dragging) {
                        float len = (float) Math.hypot(dx, dy2);
                        if (len > 0.5f && domeProg < 0.5f) {
                            // axis perpendicular to the drag: the ball
                            // rolls the way your finger pulls it
                            float ax = -dy2 / len, ay = dx / len;
                            applyRot(ax, ay, len * 0.0075);
                            spinAxX = ax; spinAxY = ay;
                            spinVel = len * 0.0075;
                            lastSpinMs = SystemClock.uptimeMillis();
                        }
                    }
                    lastTouchX = x; lastTouchY = y;
                }
                return true;
            case MotionEvent.ACTION_UP:
                touchDown = false;
                if (swDragRing >= 0) {
                    boolean wasSpin = swDragMoved > 3f;
                    swDragRing = -1;
                    if (wasSpin) { dragging = false; return true; }
                }
                if (winResize != null) { saveWinGeom(winResize); winResize = null; dragging = false; return true; }
                if (winDrag != null) { saveWinGeom(winDrag); winDrag = null; dragging = false; return true; }
                if (dragSlider >= 0) { dragSlider = -1; dragging = false; return true; }
                if (longPressFired) { longPressFired = false; dragging = false; return true; }
                float dist = (float) Math.hypot(x - downX, y - downY);
                long now = SystemClock.uptimeMillis();
                if (dist < u * 0.03f && !dragging) {
                    // v0.58: in SHOWTIME every tap ripples
                    if (fxProg > 0.5f) {
                        fxTapX[fxTapIdx] = x; fxTapY[fxTapIdx] = y; fxTapMs[fxTapIdx] = now;
                        fxTapIdx = (fxTapIdx + 1) % fxTapMs.length;
                    }
                    // v0.69: HUD taps — panels open focus terminals,
                    // focus buttons work, outside tap closes
                    if (fxProg > 0.5f) {
                        if (hudFocus > 0) {
                            if (now - hudFocusMs < 100) return true;
                            for (int bi = 0; bi < focusActs.size(); bi++) {
                                float[] cc = focusCircs.get(bi);
                                if (Math.hypot(x - cc[0], y - cc[1]) <= cc[2]) {
                                    hudAction(focusActs.get(bi));
                                    return true;
                                }
                            }
                            for (float[] as : arcSliders) {
                                double ang = Math.toDegrees(Math.atan2(y - ringCy, x - ringCx));
                                if (ang < 0) ang += 360;
                                double aang = ang;
                                if (aang < as[1] - 180) aang += 360;
                                float rad = (float) Math.hypot(x - ringCx, y - ringCy);
                                if (Math.abs(rad - as[0]) < u * 0.06f && aang >= as[1] - 8 && aang <= as[2] + 8) {
                                    applySlider((int) as[3], clamp((float) ((aang - as[1]) / (as[2] - as[1])), 0f, 1f));
                                    return true;
                                }
                            }
                            float rad = (float) Math.hypot(x - ringCx, y - ringCy);
                            if (rad > u * 0.52f || rad < ringR * 0.70f) hudFocus = 0;
                            return true;
                        }
                        float dx = x - ringCx, dy = y - ringCy;
                        float rad = (float) Math.hypot(dx, dy);
                        double ang = Math.toDegrees(Math.atan2(dy, dx));
                        if (ang < 0) ang += 360;
                        if (bladeR1 > 0 && rad >= bladeR0 && rad <= bladeR1) {
                            double[] centres = {225, 315, 135, 45};
                            for (int bi = 0; bi < 4; bi++) {
                                double d = Math.abs(ang - centres[bi]);
                                if (d > 180) d = 360 - d;
                                if (d <= 30) {
                                    hudFocus = bi + 1;
                                    hudFocusMs = now;
                                    if (sfxTick != null) playSfx(sfxTick, 0.5f, 1.1f);
                                    return true;
                                }
                            }
                        }
                        if (cresR1 > 0 && rad >= cresR0 && rad <= cresR1 && ang >= 34 && ang <= 146) {
                            hudFocus = 5;
                            hudFocusMs = now;
                            if (sfxTick != null) playSfx(sfxTick, 0.5f, 1.1f);
                            return true;
                        }
                    }
                    // v0.31: the seconds ticker counts taps — five in a
                    // row release the dome; these taps never reach the
                    // triple-tap hub toggle
                    if (hubProg < 0.3f && Math.hypot(x - secCx, y - secCy) < u * 0.115f) {
                        if (now - lastTickTapMs < 1100) tickTaps++; else tickTaps = 1;
                        lastTickTapMs = now;
                        ensureSfx();
                        if (tickTaps >= 5) {
                            tickTaps = 0;
                            if (domeClosed) {
                                domeClosed = false;
                                domeFrom = domeProg;
                                domeAnimStartMs = now;
                                prefs().edit().putBoolean("dome_closed", false).apply();
                                // v0.40: locks pop, steam vents, plates run back
                                playSfx(sfxUnlock, 0.85f, 1f);
                                playSfx(sfxSteam, 0.7f, 1f);
                                playSfx(sfxTravelOpen, 0.55f, 1f);
                            } else {
                                playSfx(sfxTick, 0.5f, 1.3f);
                            }
                        } else {
                            // each counted tap ticks a little higher
                            playSfx(sfxTick, 0.45f, 1f + tickTaps * 0.04f);
                        }
                        return true;
                    }
                    // v0.49: the word-pattern menu eats the tap —
                    // a row picks the pack (and wakes the ball),
                    // anywhere else just closes it
                    if (eightMenu) {
                        // v0.51: the release that OPENED the menu
                        // is not a choice — it just lets go. The
                        // next, fresh tap is the one that picks.
                        if (eightMenuFromHold) {
                            eightMenuFromHold = false;
                            eightDownMs = 0; eightLongFired = false;
                            return true;
                        }
                        float ml2 = eightMenuLeft(), mt2 = eightMenuTop();
                        float rh2 = eightMenuRowH();
                        boolean picked = false;
                        if (x >= ml2 && x <= ml2 + eightMenuW() && y >= mt2 && y <= mt2 + eightMenuH()) {
                            int ri = (int) ((y - mt2 - u * 0.088f) / rh2);
                            if (ri >= 0 && ri < EIGHT_PACK_NAMES.length) {
                                ensureEightPack();
                                eightPack = ri;
                                prefs().edit().putInt("eight_pack", ri).apply();
                                eightAnswer = -1;
                                eightRolling = false;
                                picked = true;
                            }
                        }
                        eightDownMs = 0; eightLongFired = false;
                        eightMenu = false;
                        if (picked && !eightOn) toggleEight();
                        return true;
                    }
                    // v0.58: the FX button — SHOWTIME on or off
                    if (uiProg > 0.5f && hubProg < 0.3f && fxX > 0
                            && Math.hypot(x - fxX, y - fxY) < u * 0.085f) {
                        fxOn = !fxOn;
                        if (!fxOn) hudFocus = 0;
                        fxPressMs = now;
                        ensureSfx();
                        playSfx(sfxTick, 0.5f, fxOn ? 1.2f : 0.9f);
                        return true;
                    }
                    // v0.48: the 8-ball button — above and a little
                    // left of the E-stop, level with the ticker
                    if (uiProg > 0.5f && hubProg < 0.3f && eightX > 0
                            && Math.hypot(x - eightX, y - eightY) < u * 0.085f) {
                        if (eightLongFired) {
                            eightDownMs = 0; eightLongFired = false;
                            return true;
                        }
                        eightDownMs = 0;
                        toggleEight();
                        return true;
                    }
                    // v0.31: the emergency stop — one press locks the dome
                    if (uiProg > 0.5f && hubProg < 0.3f && estopX > 0
                            && Math.hypot(x - estopX, y - estopY) < u * 0.105f) {
                        if (!domeClosed) {
                            domeClosed = true;
                            domeFrom = domeProg;
                            domeAnimStartMs = now;
                            estopPressMs = now;
                            prefs().edit().putBoolean("dome_closed", true).apply();
                            // v0.40: the button thunks, the machine starts moving
                            ensureSfx();
                            playSfx(sfxThunk, 0.9f, 1f);
                            playSfx(sfxTravelClose, 0.55f, 1f);
                        }
                        return true;
                    }
                    if (uiOpen && uiProg > 0.5f) {
                        if (hubOpen) {
                            float dw = W * 0.64f;
                            float rowH = u * 0.104f;
                            float rTop = H * 0.045f + u * 0.052f + u * 0.020f;
                            // a drawer is out: plated rows act, anything else closes it
                            if (drawerProgL > 0.5f) {
                                for (int hi = 0; hi < drHitsL.size(); hi++) {
                                    float[] r = drHitsL.get(hi);
                                    if (x >= r[0] && x <= r[2] && y >= r[1] && y <= r[3]) {
                                        drawerL = false;
                                        if ("gearworks.HOME".equals(SYS_LINKS[drIdxL.get(hi)][1])) {
                                            requestSetHome();
                                        } else if ("gearworks.TILETIME".equals(SYS_LINKS[drIdxL.get(hi)][1])) {
                                            ensureTilePrefs();
                                            tileTime = (tileTime + 1) % TILE_THEMES.length;
                                            prefs().edit().putInt("tile_time", tileTime).apply();
                                        } else if ("gearworks.TILEDATE".equals(SYS_LINKS[drIdxL.get(hi)][1])) {
                                            ensureTilePrefs();
                                            tileDate = (tileDate + 1) % TILE_THEMES.length;
                                            prefs().edit().putInt("tile_date", tileDate).apply();
                                        } else if ("gearworks.CLOCK".equals(SYS_LINKS[drIdxL.get(hi)][1])) {
                                            ensureVisPrefs();
                                            clockOn = !clockOn;
                                            prefs().edit().putBoolean("clock_on", clockOn).apply();
                                        } else if ("gearworks.DATE".equals(SYS_LINKS[drIdxL.get(hi)][1])) {
                                            ensureVisPrefs();
                                            dateOn = !dateOn;
                                            prefs().edit().putBoolean("date_on", dateOn).apply();
                                        } else {
                                            launch(new Intent(SYS_LINKS[drIdxL.get(hi)][1]));
                                        }
                                        return true;
                                    }
                                }
                                drawerL = false;
                                return true;
                            }
                            if (drawerProgR > 0.5f) {
                                for (int hi = 0; hi < drHitsR.size(); hi++) {
                                    float[] r = drHitsR.get(hi);
                                    if (x >= r[0] && x <= r[2] && y >= r[1] && y <= r[3]) {
                                        Intent li = drawerApps.get(drIdxR.get(hi)).launch;
                                        drawerR = false;
                                        launch(li);
                                        return true;
                                    }
                                }
                                drawerR = false;
                                return true;
                            }
                            // v0.27: a tap on a terminal window is the window's
                            for (TermWin w : termWins) {
                                if (x >= w.x && x <= w.x + w.w && y >= w.y && y <= w.y + w.h) return true;
                            }
                            // v0.27: expanded terminal — × collapses, rest is swallowed
                            if (termExpanded) {
                                if (Math.hypot(x - (termX + termW - u * 0.035f), y - (termY + u * 0.026f)) < u * 0.055f)
                                    termExpanded = false;
                                return true;
                            }
                            // v0.27: tap the collapsed terminal to expand it
                            if (!pickMode && termW > 0 && x >= termX && x <= termX + termW
                                    && y >= termY && y <= termY + termH) {
                                termExpanded = true;
                                if (!termBooted) termBoot();
                                return true;
                            }
                            // gear tabs open the drawers
                            float tabCY = hubMainY + hubMainH * 0.5f;
                            if (!pickMode && Math.hypot(x - (drawerProgL * dw + u * 0.026f), y - tabCY) < u * 0.085f) { drawerL = true; return true; }
                            if (!pickMode && Math.hypot(x - (W - drawerProgR * dw - u * 0.026f), y - tabCY) < u * 0.085f) { drawerR = true; return true; }
                            // v0.21: add-back chips while customising
                            if (swEdit) {
                                for (int ai = 0; ai < swAddHits.size(); ai++) {
                                    float[] r = swAddHits.get(ai);
                                    if (x >= r[0] && x <= r[2] && y >= r[1] && y <= r[3]) {
                                        swOrder.add(swAddIds.get(ai));
                                        persistSw();
                                        return true;
                                    }
                                }
                            }
                            // the switches: tap works them, long-press opens
                            // that switch's own Settings page (Jeff v0.25)
                            if (!pickMode) {
                                for (int si = 0; si < swHits.size(); si++) {
                                    float[] r = swHits.get(si);
                                    if (x >= r[0] && x <= r[2] && y >= r[1] && y <= r[3]) {
                                        if (now - downTimeMs > 550) {
                                            swSettings(swHitIds.get(si));
                                        } else if (swEdit) {
                                            swOrder.remove(swHitIds.get(si));
                                            persistSw();
                                        } else {
                                            swAction(swHitIds.get(si));
                                        }
                                        return true;
                                    }
                                }
                            }
                            // long-press on the bank's empty plate toggles customise mode
                            if (!pickMode && now - downTimeMs > 550 && x >= swBankX && x <= swBankX + swBankW
                                    && y >= swBankY && y <= swBankY + swBankH) {
                                swEdit = !swEdit;
                                return true;
                            }
                            // v0.26: the widget panel — tap to add a widget;
                            // long-press its title strip to remove it
                            if (!pickMode && widW > 0 && x >= widX && x <= widX + widW
                                    && y >= widY && y <= widY + widH
                                    && getContext() instanceof MainActivity) {
                                if (now - downTimeMs > 550 && widgetPresent && y <= widY + u * 0.052f) {
                                    ((MainActivity) getContext()).removeWidget();
                                } else if (!widgetPresent) {
                                    ((MainActivity) getContext()).pickWidget();
                                }
                                return true;
                            }
                            // close X in the Main title strip
                            if (Math.hypot(x - (hubMainX + hubMainW - u * 0.035f), y - (hubMainY + u * 0.026f)) < u * 0.055f) { hubOpen = false; pickMode = false; swEdit = false; return true; }
                            // grid cells
                            int col = (int) ((x - gridLeft) / gridCellW);
                            int row = (int) ((y - gridTop + gridScroll) / gridCellH);
                            int idx = row * 4 + col;
                            if (x > gridLeft && y > gridTop && col >= 0 && col < 4 && idx >= 0 && idx < appEntries.size()) {
                                AppEntry en = appEntries.get(idx);
                                if (en.pkg != null && en.pkg.startsWith("gearworks.win:")) {
                                    spawnWin(en.pkg.substring("gearworks.win:".length()));
                                    return true;
                                }
                                if (pickMode) {
                                    String key = "pkg:" + en.pkg;
                                    boolean dup = false;
                                    for (Slot s : slots) if (key.equals(s.key)) dup = true;
                                    if (!dup && slots.size() < 28) {
                                        addKeySlot(key);
                                        Slot added = slots.get(slots.size() - 1);
                                        if (key.equals(added.key)) added.bornMs = SystemClock.uptimeMillis();
                                        persistSlots();
                                    }
                                    pickMode = false;
                                    hubOpen = false;
                                } else {
                                    launch(en.launch);
                                }
                                return true;
                            }
                            return true; // the hub swallows other taps
                        } else if (editMode) {
                            if (addSlot.front && Math.hypot(x - addSlot.x, y - addSlot.y) < Math.max(addSlot.hitR, u * 0.045f)) {
                                if (slots.size() < 28) {
                                    pickMode = true;
                                    hubOpen = true;
                                    hubOpenMs = SystemClock.uptimeMillis();
                                    gridScroll = 0f;
                                    loadApps();
                                }
                                return true;
                            }
                            for (int i = slots.size() - 1; i >= 0; i--) {
                                Slot s = slots.get(i);
                                if (s.front && Math.hypot(x - s.x, y - s.y) < Math.max(s.hitR, u * 0.05f)) {
                                    if (!s.locked) {
                                        Ghost g = new Ghost();
                                        g.x = s.x; g.y = s.y;
                                        g.r = Math.max(s.hitR, u * 0.04f);
                                        g.start = SystemClock.uptimeMillis();
                                        ghosts.add(g);
                                        slots.remove(i);
                                        persistSlots();
                                    }
                                    return true;
                                }
                            }
                            editMode = false;
                            return true;
                        } else {
                            for (Slot s : slots) {
                                if (s.front && Math.hypot(x - s.x, y - s.y) < Math.max(s.hitR, u * 0.045f)) {
                                    if (s.isApps && domeProg < 0.5f) { hubOpen = true; hubOpenMs = SystemClock.uptimeMillis(); gridScroll = 0f; loadApps(); buildDrawerApps(); }
                                    else if (s.launch != null && domeProg < 0.5f) launch(s.launch);
                                    return true;
                                }
                            }
                            if (Math.hypot(x - ringCx, y - ringCy) < ringR * 0.60f) {
                                uiOpen = false;
                                return true;
                            }
                        }
                    }
                    if (now - lastTapMs < 450) tapCount++;
                    else tapCount = 1;
                    lastTapMs = now;
                    if (tapCount >= 3) {
                        tapCount = 0;
                        uiOpen = !uiOpen;
                        if (!uiOpen) { hubOpen = false; drawerL = false; drawerR = false; editMode = false; pickMode = false; }
                        if (uiOpen) buildSlots();
                    }
                }
                dragging = false;
                return true;
        }
        return true;
    }
}
