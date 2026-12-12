package com.example.stickrpg;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Random;

/**
 * 스틱 해적 RPG — 엔진 없이 SurfaceView + Canvas
 * 섬 3개 + 바다, 퀘스트, 레벨/스탯, 주먹·검·열매(불꽃/얼음/번개) 스킬
 */
public class GameView extends SurfaceView implements SurfaceHolder.Callback, Runnable {

    // ================= 기본 =================
    private Thread thread;
    private volatile boolean running;
    private final SurfaceHolder holder;
    private final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Random rng = new Random();
    private final Object lock = new Object();
    private final SharedPreferences sp;
    private volatile float sc = 1, W = 800, H = 400;
    private float gy = 280;
    private LinearGradient sky;

    private static final float WORLD = 3800, G = 0.5f;
    private static final float[][] SEAS = {{1300, 1520}, {2600, 2820}};
    private static final float[] TOWN_X = {230, 1620, 2900};
    private static final String[] ISLAND = {"시작의 섬", "정글 섬", "해군 기지"};

    private static final int INK = 0xFF1B1B1B, PAPER = 0xFFF3E6C8, WOOD = 0xFFC08A4E, BROWN = 0xFF5E3F22,
            HPG = 0xFF58C35A, EXPY = 0xFFF2C230, DMG = 0xFFE8432E;
    private static final int[] FRUIT_COL = {0, 0xFFFF6A1F, 0xFF7FD3FF, 0xFFFFE04A};
    private static final String[] FRUIT_NAME = {"없음", "불꽃 열매", "얼음 열매", "번개 열매"};

    private static final int TITLE = 0, PLAY = 1, DEAD = 2;
    private static final int M_NONE = 0, M_TALK = 1, M_STATS = 2;
    private int state = TITLE, menu = M_NONE, talkNpc = -1;

    // ================= 저장 =================
    private int lv, exp, beli, pts, sMel, sDef, sSwd, sFru, fruit, questIdx, questProg, questDone, lastIsland;
    private boolean hasSword;

    // ================= 입력 =================
    private static class Ev { final int type, id; final float x, y; Ev(int t, int i, float x, float y) { type = t; id = i; this.x = x; this.y = y; } }
    private final ArrayList<Ev> evs = new ArrayList<>();
    private static final int B_ATK = 0, B_JUMP = 1, B_DASH = 2, B_Z = 3, B_X = 4, B_C = 5, B_S1 = 6, B_S2 = 7, B_S3 = 8, B_TALK = 9, B_MENU = 10, NB = 11;
    private final float[][] bp = new float[NB][3];
    private final boolean[] held = new boolean[NB], edge = new boolean[NB];
    private final int[] ptr = new int[NB];
    private int joyId = -1;
    private float joyBX, joyBY, joyX, joyY;
    private final ArrayList<RectF> pBtn = new ArrayList<>();
    private final ArrayList<Integer> pAct = new ArrayList<>();

    // ================= 플레이어 =================
    private float px, py, pvx, pvy, php, pWalk;
    private int pface = 1, pT, pHurt, pInv, dashT, dashCd, slot, atkT, atkMax, comboStep, comboWin, atkDelay;
    private boolean pOnG = true, airJumped, atkHit;
    private int castT, castMax, castKind, castFire, rapidT, ssDashT, spinT, flameDashT, waterTick;
    private final int[][] cd = new int[3][3];
    private static final int[][] CD = {{180, 300, 0}, {240, 360, 420}, {150, 360, 560}};
    private float[] pose;
    private int deadT, nearNpc = -1;

    // pose 인덱스 (각도: 아래 = 0, 바라보는 쪽 = +)
    private static final int LT = 0, LK = 1, RT = 2, RK = 3, BUA = 4, BFA = 5, FUA = 6, FFA = 7, LEAN = 8, WA = 9;

    // ================= 적 =================
    private static final String[] EN = {"산적", "해적", "산적 두목", "해군 병사", "해군 대령"};
    private static final int[] ELV = {1, 6, 10, 13, 20}, EHP = {45, 120, 900, 230, 2600}, EATK = {5, 11, 22, 16, 34},
            EEXP = {22, 55, 450, 100, 1700}, EBELI = {25, 60, 600, 120, 2000}, EWIND = {26, 22, 34, 30, 22};
    private static final float[] ESPD = {1.3f, 1.7f, 1.2f, 1.4f, 2f}, ES = {1f, 1f, 1.5f, 1f, 1.4f};

    private static class Enemy {
        int type, face = -1, hp, max, wind, cool, stun, freeze, burn, burnT, flash, act, actT, atkCount, dt, wanderT;
        float x, y, vx, vy, homeX, walk, s, wdir;
        boolean dead, aggro;
    }
    private static class Spawn { int type, timer; float x; Enemy e; Spawn(int t, float x) { type = t; this.x = x; } }
    private final ArrayList<Spawn> spawns = new ArrayList<>();
    private final ArrayList<Enemy> enemies = new ArrayList<>();

    // ================= NPC / 퀘스트 =================
    private static final float[] NPC_X = {130, 290, 440, 1610, 2890};
    private static final int[] NPC_KIND = {2, 0, 1, 0, 0};   // 0 퀘스트, 1 검 상인, 2 열매 상인
    private static final String[] NPC_NAME = {"열매 상인", "퀘스트 선원", "검 상인", "퀘스트 선원", "해군 탈영병"};
    // {섬, 적 종류, 수, 경험치, 베리, 최소 레벨}
    private static final int[][] QUESTS = {{0, 0, 6, 140, 300, 1}, {1, 1, 6, 480, 900, 5}, {1, 2, 1, 1600, 2500, 9}, {2, 3, 6, 1300, 1800, 12}, {2, 4, 1, 6000, 8000, 18}};
    private static final int SWORD_COST = 1500, FRUIT_COST = 3000;

    // ================= 공격 판정 =================
    private static class Atk {
        float x, y, w, h, vx, vy, kbx, kby, ox, oy;
        int life, dmg, elem, stun, freeze, tick, tickT, kind, delay, age, face;
        boolean fromP, follow, pierce, proj;
        final HashSet<Object> hit = new HashSet<>();
    }
    private final ArrayList<Atk> atks = new ArrayList<>();

    // ================= 이펙트 =================
    private static final int F_SPARK = 0, F_RING = 1, F_SLASH = 2, F_FIRE = 3, F_SHARD = 4, F_BOLT = 5, F_PUFF = 6, F_SPEED = 7, F_STAR = 8;
    private static class Fx { int kind, c, face; float x, y, vx, vy, life, max, size, rot, x2, y2; float[] pts; }
    private static class Txt { float x, y, l; String s; int c; float z; }
    private final ArrayList<Fx> fx = new ArrayList<>();
    private final ArrayList<Txt> texts = new ArrayList<>();
    private String toast = ""; private int toastT; private float toastZ = 30;
    private float shake, camX, camY; private int hitStop, tick;
    private final float[][] clouds = new float[7][3];

    // ======================================================
    public GameView(Context ctx) {
        super(ctx);
        holder = getHolder();
        holder.addCallback(this);
        setFocusable(true);
        sp = ctx.getSharedPreferences("stickpirate", Context.MODE_PRIVATE);
        load();
        for (int i = 0; i < NB; i++) ptr[i] = -1;
        for (float x : new float[]{600, 720, 840, 960, 1080, 1190}) spawns.add(new Spawn(0, x));
        for (float x : new float[]{1700, 1820, 1940, 2060, 2180}) spawns.add(new Spawn(1, x));
        spawns.add(new Spawn(2, 2430));
        for (float x : new float[]{3020, 3140, 3260, 3380, 3500}) spawns.add(new Spawn(3, x));
        spawns.add(new Spawn(4, 3680));
        for (float[] c : clouds) { c[0] = rnd(0, 1600); c[1] = rnd(20, 120); c[2] = rnd(0.6f, 1.3f); }
        pt.setStrokeCap(Paint.Cap.ROUND);
        pt.setStrokeJoin(Paint.Join.ROUND);
        pt.setFakeBoldText(true);
        respawnPlayer();
        pose = poseP();
    }

    // ================= 유틸 =================
    private static float clamp(float v, float a, float b) { return v < a ? a : v > b ? b : v; }
    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    private static float ease(float t) { float u = 1 - t; return 1 - u * u * u; }
    private static float sin(float a) { return (float) Math.sin(a); }
    private static float cos(float a) { return (float) Math.cos(a); }
    private float rnd(float a, float b) { return a + rng.nextFloat() * (b - a); }
    private static float[] seg(float x, float y, float a, float l) { return new float[]{x + sin(a) * l, y + cos(a) * l}; }
    private void col(int c, int a) { pt.setColor(c); pt.setAlpha(a); }
    private void col(int c) { pt.setColor(c); }
    private void stroke(float w) { pt.setStyle(Paint.Style.STROKE); pt.setStrokeWidth(w); }
    private void fill() { pt.setStyle(Paint.Style.FILL); }
    private static boolean inSea(float x) { for (float[] s : SEAS) if (x > s[0] && x < s[1]) return true; return false; }
    private static float groundAt(float x) { return inSea(x) ? 20 : 0; }
    private static int islandOf(float x) { return x < 1410 ? 0 : x < 2710 ? 1 : 2; }

    // ================= 저장 =================
    private void load() {
        lv = sp.getInt("lv", 1); exp = sp.getInt("exp", 0); beli = sp.getInt("beli", 0); pts = sp.getInt("pts", 0);
        sMel = sp.getInt("mel", 0); sDef = sp.getInt("def", 0); sSwd = sp.getInt("swd", 0); sFru = sp.getInt("fru", 0);
        fruit = sp.getInt("fruit", 0); hasSword = sp.getBoolean("sword", false);
        questIdx = sp.getInt("q", -1); questProg = sp.getInt("qp", 0); questDone = sp.getInt("qd", 0); lastIsland = sp.getInt("isl", 0);
    }
    public void save() {
        sp.edit().putInt("lv", lv).putInt("exp", exp).putInt("beli", beli).putInt("pts", pts)
                .putInt("mel", sMel).putInt("def", sDef).putInt("swd", sSwd).putInt("fru", sFru)
                .putInt("fruit", fruit).putBoolean("sword", hasSword)
                .putInt("q", questIdx).putInt("qp", questProg).putInt("qd", questDone).putInt("isl", lastIsland).apply();
    }
    private void resetSave() {
        lv = 1; exp = 0; beli = 0; pts = 0; sMel = sDef = sSwd = sFru = 0; fruit = 0; hasSword = false;
        questIdx = -1; questProg = 0; questDone = 0; lastIsland = 0; slot = 0; save();
    }
    private int maxHp() { return 100 + sDef * 20 + lv * 6; }
    private int needExp() { return 40 + lv * lv * 8; }
    private int fistDmg() { return 6 + sMel * 2 + lv; }
    private int swordDmg() { return 10 + (int) (sSwd * 2.6f) + lv; }
    private int fruitDmg() { return 11 + sFru * 3 + lv; }

    // ================= Surface / 루프 =================
    @Override public void surfaceCreated(SurfaceHolder h) { running = true; thread = new Thread(this); thread.start(); }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) {
        sc = hh / 400f; W = w / sc; H = 400; gy = H * 0.7f;
        sky = new LinearGradient(0, 0, 0, H, 0xFF6EC1EE, 0xFFE3F5FF, Shader.TileMode.CLAMP);
    }
    @Override public void surfaceDestroyed(SurfaceHolder h) {
        running = false;
        try { thread.join(); } catch (InterruptedException ignored) { }
        save();
    }

    @Override
    public void run() {
        long last = System.nanoTime();
        double acc = 0;
        while (running) {
            long now = System.nanoTime();
            acc += Math.min(100, (now - last) / 1e6);
            last = now;
            while (acc >= 16.667) { step(); acc -= 16.667; }
            Canvas c = Build.VERSION.SDK_INT >= 26 ? holder.lockHardwareCanvas() : holder.lockCanvas();
            if (c == null) continue;
            try { render(c); } finally { holder.unlockCanvasAndPost(c); }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float s = sc;
        synchronized (lock) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_POINTER_DOWN: { int i = e.getActionIndex(); evs.add(new Ev(0, e.getPointerId(i), e.getX(i) / s, e.getY(i) / s)); break; }
                case MotionEvent.ACTION_MOVE:
                    for (int i = 0; i < e.getPointerCount(); i++) evs.add(new Ev(1, e.getPointerId(i), e.getX(i) / s, e.getY(i) / s));
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_POINTER_UP: { int i = e.getActionIndex(); evs.add(new Ev(2, e.getPointerId(i), e.getX(i) / s, e.getY(i) / s)); break; }
                case MotionEvent.ACTION_CANCEL: evs.add(new Ev(3, -1, 0, 0)); break;
            }
        }
        return true;
    }

    private void layout() {
        set3(B_ATK, W - 72, H - 78, 40); set3(B_JUMP, W - 162, H - 44, 27); set3(B_DASH, W - 232, H - 38, 22);
        set3(B_Z, W - 172, H - 118, 25); set3(B_X, W - 128, H - 172, 25); set3(B_C, W - 60, H - 178, 25);
        for (int i = 0; i < 3; i++) set3(B_S1 + i, W / 2 + (i - 1) * 50, H - 28, 21);
        set3(B_TALK, W - 262, H - 120, 28); set3(B_MENU, W - 34, 30, 20);
    }
    private void set3(int b, float x, float y, float r) { bp[b][0] = x; bp[b][1] = y; bp[b][2] = r; }
    private boolean btnVisible(int b) { return b != B_TALK || nearNpc >= 0; }
    private int hitBtn(float x, float y) {
        for (int b = 0; b < NB; b++) {
            if (!btnVisible(b)) continue;
            float r = bp[b][2] + 8;
            if ((x - bp[b][0]) * (x - bp[b][0]) + (y - bp[b][1]) * (y - bp[b][1]) < r * r) return b;
        }
        return -1;
    }

    private void handleInput() {
        ArrayList<Ev> list;
        synchronized (lock) { list = new ArrayList<>(evs); evs.clear(); }
        for (Ev e : list) {
            if (e.type == 3) { clearHeld(); continue; }
            if (e.type == 0) {
                if (state != PLAY || menu != M_NONE) { panelTap(e.x, e.y); continue; }
                int b = hitBtn(e.x, e.y);
                if (b >= 0) { held[b] = true; edge[b] = true; ptr[b] = e.id; }
                else if (e.x < W * 0.45f && joyId < 0) { joyId = e.id; joyBX = joyX = e.x; joyBY = joyY = e.y; }
            } else if (e.type == 1) {
                if (e.id == joyId) { joyX = e.x; joyY = e.y; }
            } else {
                if (e.id == joyId) joyId = -1;
                for (int i = 0; i < NB; i++) if (ptr[i] == e.id) { held[i] = false; ptr[i] = -1; }
            }
        }
    }
    private float joyAxis() { return joyId < 0 ? 0 : clamp((joyX - joyBX) / 42f, -1, 1); }
    private void clearHeld() { joyId = -1; for (int i = 0; i < NB; i++) { held[i] = false; ptr[i] = -1; } }

    // ================= 메인 스텝 =================
    private void step() {
        tick++;
        layout();
        handleInput();
        if (shake > 0) { shake *= 0.86f; if (shake < 0.3f) shake = 0; }
        if (toastT > 0) toastT--;
        for (float[] c : clouds) { c[0] += 0.08f * c[2]; if (c[0] > 1700) c[0] = -200; }
        if (state == PLAY && menu == M_NONE) {
            if (hitStop > 0) hitStop--;
            else {
                upPlayer();
                upSpawns();
                for (int i = 0; i < enemies.size(); i++) upEnemy(enemies.get(i));
                upAtks();
            }
        } else if (state == DEAD) {
            if (--deadT <= 0) { respawnPlayer(); state = PLAY; }
        }
        upFx();
        pose = poseP();
        for (int i = 0; i < NB; i++) edge[i] = false;
    }

    private void respawnPlayer() {
        px = TOWN_X[lastIsland]; py = 0; pvx = pvy = 0; php = maxHp(); pInv = 90; pHurt = 0;
        atkT = castT = rapidT = ssDashT = spinT = flameDashT = dashT = 0;
        atks.clear();
    }

    // ================= 플레이어 =================
    private boolean busy() { return atkT > 0 || castT > 0 || rapidT > 0 || ssDashT > 0 || spinT > 0 || flameDashT > 0; }

    private void upPlayer() {
        pT++;
        if (pInv > 0) pInv--;
        if (dashCd > 0) dashCd--;
        if (comboWin > 0) comboWin--;
        if (atkDelay > 0) atkDelay--;
        for (int[] r : cd) for (int k = 0; k < 3; k++) if (r[k] > 0) r[k]--;

        float jx = joyAxis();
        boolean water = inSea(px) && py >= groundAt(px) - 1;
        if (slot == 1 && !hasSword) slot = 0;
        if (slot == 2 && fruit == 0) slot = 0;

        if (pHurt > 0) pHurt--;
        else if (dashT > 0) {
            dashT--; pvx = pface * 11; pvy = 0;
            if (dashT % 2 == 0) addFx(F_SPEED, px - pface * 20, py - rnd(15, 50), 0, 0, 10, 0, INK);
        } else if (ssDashT > 0) {
            ssDashT--; pvx = pface * 15; pvy = 0;
            addFx(F_SPEED, px - pface * 10, py - rnd(15, 50), 0, 0, 10, 0, 0xFF9DB8E8);
        } else if (flameDashT > 0) {
            flameDashT--; pvx = pface * 9; pvy = 0;
            for (int i = 0; i < 3; i++) addFx(F_FIRE, px + rnd(-10, 10), py - rnd(5, 55), -pface * rnd(0.5f, 2), rnd(-2, -0.5f), rnd(14, 24), rnd(6, 11), 0);
            if (flameDashT == 0) explode(px + pface * 30, py - 30, 1, fruitDmg() * 2.4f);
        } else {
            float tv = jx * 3.6f * (water ? 0.55f : 1f) * (busy() ? 0.25f : 1f);
            pvx += (tv - pvx) * 0.3f;
            if (Math.abs(jx) > 0.2f && !busy()) pface = jx > 0 ? 1 : -1;
        }

        if (edge[B_JUMP] && pHurt <= 0) {
            if (pOnG || water) { pvy = -10.5f; pOnG = false; puffs(px, py, 4); }
            else if (!airJumped) { airJumped = true; pvy = -9f; addFx(F_RING, px, py, 0, 0, 14, 10, 0xFFFFFFFF); }
        }
        if (edge[B_DASH] && dashCd <= 0 && pHurt <= 0 && !busy()) { dashT = 9; dashCd = 45; pInv = Math.max(pInv, 9); }

        boolean fly = dashT > 0 || ssDashT > 0 || flameDashT > 0;
        if (!fly) pvy += G;
        if (spinT > 0 && pvy > 1) pvy = 1;
        px = clamp(px + pvx, 15, WORLD - 15);
        py += pvy;
        float g = groundAt(px);
        if (py >= g) { py = g; pvy = 0; pOnG = true; airJumped = false; } else pOnG = false;
        if (py < -320) { py = -320; pvy = Math.max(pvy, 0); }
        if (pOnG && Math.abs(pvx) > 0.5f) pWalk += Math.abs(pvx) * 0.085f;

        // 바다: 열매 능력자는 헤엄 못 침
        if (water && pOnG && fruit != 0) {
            waterTick++;
            if (waterTick == 1) showToast("열매 능력자는 헤엄칠 수 없다!", 18);
            if (waterTick % 30 == 0) hurtPlayer(Math.max(1, maxHp() / 30), 0, true);
        } else waterTick = 0;
        if (water && pT % 8 == 0 && Math.abs(pvx) > 0.5f) addFx(F_PUFF, px, py - 4, -pvx * 0.2f, -0.5f, 18, 4, 0xFFFFFFFF);

        int isl = islandOf(px);
        if (!inSea(px) && isl != lastIsland) { lastIsland = isl; showToast(ISLAND[isl], 30); save(); }

        nearNpc = -1;
        for (int i = 0; i < NPC_X.length; i++) if (Math.abs(px - NPC_X[i]) < 46 && py > -30) nearNpc = i;

        if (edge[B_S1]) slot = 0;
        if (edge[B_S2]) { if (hasSword) slot = 1; else showToast("검이 없다 — 검 상인에게 가자", 16); }
        if (edge[B_S3]) { if (fruit != 0) slot = 2; else showToast("열매가 없다 — 열매 상인에게 가자", 16); }

        // 평타 (누르고 있으면 자동 콤보)
        if (held[B_ATK] && !busy() && pHurt <= 0 && dashT <= 0 && atkDelay <= 0) startM1();
        if (atkT > 0) updM1();

        if (!busy() && pHurt <= 0 && dashT <= 0) {
            if (edge[B_Z]) useSkill(0); else if (edge[B_X]) useSkill(1); else if (edge[B_C]) useSkill(2);
        }
        updSkills();

        if (edge[B_TALK] && nearNpc >= 0) { menu = M_TALK; talkNpc = nearNpc; clearHeld(); }
        if (edge[B_MENU]) { menu = M_STATS; clearHeld(); }
    }

    private void startM1() {
        int steps = slot == 1 ? 3 : 4;
        comboStep = comboWin > 0 ? (comboStep + 1) % steps : 0;
        atkMax = atkT = (slot == 1 ? 17 : 13) + (comboStep == steps - 1 ? 5 : 0);
        atkHit = false;
        pvx += pface * 1.6f;
    }
    private void updM1() {
        atkT--;
        float pr = 1 - atkT / (float) atkMax;
        int steps = slot == 1 ? 3 : 4;
        boolean last = comboStep == steps - 1;
        if (!atkHit && pr >= 0.35f) {
            atkHit = true;
            Atk a;
            if (slot == 1) {
                a = hitbox(pface * 42, -36, 74, 52, swordDmg(), 1);
                addSlash(px + pface * 30, py - 36, comboStep == 1 ? -0.9f : comboStep == 0 ? 0.9f : 0, 44, 0xFFFFFFFF);
            } else {
                a = hitbox(pface * 30, -36, 42, 38, slot == 2 ? (int) (fruitDmg() * 0.7f) : fistDmg(), 1);
                if (slot == 2) { a.elem = fruit; elemPuff(px + pface * 34, py - 36, fruit, 5); }
            }
            a.kbx = pface * (last ? 7 : 2.2f);
            a.kby = last ? -5 : 0;
            a.stun = last ? 26 : 16;
        }
        if (atkT == 0) { comboWin = last ? 0 : 20; if (last) atkDelay = 14; }
    }

    private Atk hitbox(float ox, float oy, float w, float h, int dmg, int life) {
        Atk a = new Atk();
        a.fromP = true; a.x = px + ox; a.y = py + oy; a.ox = ox * pface; a.oy = oy; a.w = w; a.h = h; a.dmg = dmg; a.life = life; a.face = pface; a.stun = 16;
        atks.add(a);
        return a;
    }
    private Atk proj(float x, float y, float vx, float vy, float w, float h, int dmg, int kind, int life, boolean fromP) {
        Atk a = new Atk();
        a.fromP = fromP; a.proj = true; a.x = x; a.y = y; a.vx = vx; a.vy = vy; a.w = w; a.h = h; a.dmg = dmg; a.kind = kind; a.life = life;
        a.face = vx >= 0 ? 1 : -1; a.stun = 14; a.kbx = a.face * 3;
        atks.add(a);
        return a;
    }

    private void useSkill(int k) {
        if (cd[slot][k] > 0) return;
        if (slot == 0) {
            if (k == 2) return;
            cd[0][k] = CD[0][k];
            if (k == 0) startCast(1, 20, 9);
            else rapidT = 40;
        } else if (slot == 1) {
            cd[1][k] = CD[1][k];
            if (k == 0) {
                ssDashT = 10;
                Atk a = hitbox(pface * 20, -34, 60, 50, (int) (swordDmg() * 1.8f), 10);
                a.follow = true; a.kbx = pface * 4; a.kby = -3; a.stun = 24;
                pInv = Math.max(pInv, 12);
            } else if (k == 1) {
                spinT = 32;
                Atk a = hitbox(0, -36, 130, 70, (int) (swordDmg() * 0.9f), 32);
                a.follow = true; a.tick = 8; a.kby = -2; a.stun = 18;
            } else startCast(2, 22, 10);
        } else {
            cd[2][k] = CD[2][k];
            int base = fruit == 1 ? 3 : fruit == 2 ? 5 : 8;
            if (fruit == 1 && k == 2) {
                flameDashT = 16;
                Atk a = hitbox(pface * 16, -32, 50, 56, (int) (fruitDmg() * 0.8f), 16);
                a.follow = true; a.elem = 1; a.tick = 5; a.kbx = pface * 3; a.stun = 16;
                pInv = Math.max(pInv, 16);
            } else startCast(base + k, k == 2 ? 26 : 20, k == 2 ? 12 : 9);
        }
    }
    private void startCast(int kind, int dur, int fireAt) { castKind = kind; castT = castMax = dur; castFire = fireAt; }

    private void updSkills() {
        if (castT > 0) { castT--; if (castT == castFire) doCast(castKind); }
        if (rapidT > 0) {
            rapidT--;
            if (rapidT % 5 == 0) {
                Atk a = hitbox(pface * 32, -38 + rnd(-8, 8), 46, 34, (int) (fistDmg() * 0.55f), 1);
                a.stun = 12; a.kbx = pface * 0.8f;
                addFx(F_STAR, px + pface * rnd(28, 40), py - rnd(28, 46), 0, 0, 6, rnd(7, 11), 0xFFFFFFFF);
                if (rapidT == 0) { a.kbx = pface * 7; a.kby = -4; a.stun = 26; }
            }
        }
        if (spinT > 0) {
            spinT--;
            if (spinT % 6 == 0) addSlash(px, py - 36, spinT * 0.6f, 50, 0xFFDDE8FF);
        }
    }

    private void doCast(int kind) {
        float hx = px + pface * 28, hy = py - 38;
        switch (kind) {
            case 1: { // 강펀치
                Atk a = hitbox(pface * 38, -36, 66, 54, (int) (fistDmg() * 2.6f), 1);
                a.kbx = pface * 10; a.kby = -4; a.stun = 34;
                addFx(F_RING, hx + pface * 14, hy, 0, 0, 16, 26, 0xFFFFFFFF);
                for (int i = 0; i < 8; i++) addFx(F_SPARK, hx + pface * 14, hy, pface * rnd(2, 7), rnd(-4, 4), 12, 0, INK);
                shake = 6; break;
            }
            case 2: { // 비검
                Atk a = proj(hx, hy, pface * 9, 0, 34, 76, (int) (swordDmg() * 2f), 9, 46, true);
                a.pierce = true; a.stun = 20; break;
            }
            case 3: { // 화염탄
                Atk a = proj(hx, hy, pface * 8, 0, 26, 26, (int) (fruitDmg() * 1.4f), 1, 60, true);
                a.elem = 1; break;
            }
            case 4: { // 불기둥
                Atk a = new Atk();
                a.fromP = true; a.x = px + pface * 95; a.y = py - 60; a.w = 56; a.h = 130; a.dmg = (int) (fruitDmg() * 0.7f);
                a.life = 44; a.tick = 10; a.elem = 1; a.kind = 6; a.kby = -4; a.stun = 18; a.face = pface;
                atks.add(a); shake = 4; break;
            }
            case 5: { // 얼음창
                Atk a = proj(hx, hy, pface * 9.5f, 0, 40, 16, (int) (fruitDmg() * 1.3f), 2, 56, true);
                a.elem = 2; a.freeze = 70; break;
            }
            case 6: { // 얼음 가시
                for (int i = 0; i < 6; i++) {
                    Atk a = new Atk();
                    a.fromP = true; a.x = px + pface * (40 + i * 34); a.y = py - 22; a.w = 34; a.h = 46;
                    a.dmg = (int) (fruitDmg() * 0.9f); a.life = 22; a.delay = i * 4; a.elem = 2; a.freeze = 50; a.kind = 7; a.kby = -5; a.stun = 18; a.face = pface;
                    atks.add(a);
                }
                break;
            }
            case 7: { // 빙결 폭발
                Atk a = hitbox(0, -36, 240, 120, (int) (fruitDmg() * 1.6f), 1);
                a.elem = 2; a.freeze = 100; a.kby = -3;
                for (int i = 0; i < 22; i++) { float an = rnd(0, 6.28f), v = rnd(3, 8); addFx(F_SHARD, px, py - 36, cos(an) * v, sin(an) * v * 0.6f, rnd(22, 34), rnd(6, 11), FRUIT_COL[2]); }
                addFx(F_RING, px, py - 36, 0, 0, 20, 70, 0xFFBFEFFF);
                shake = 8; break;
            }
            case 8: { // 번개 화살
                Atk a = proj(hx, hy, pface * 15, 0, 46, 14, (int) (fruitDmg() * 1.1f), 3, 34, true);
                a.elem = 3; a.pierce = true; break;
            }
            case 9: { // 낙뢰
                int n = 0;
                for (Enemy e : enemies) {
                    if (e.dead || Math.abs(e.x - px) > 330 || n >= 3) continue;
                    strike(e.x, e.y); n++;
                }
                if (n == 0) strike(px + pface * 130, groundAt(px + pface * 130));
                break;
            }
            case 10: { // 섬광 이동
                float ox = px, nx = clamp(px + pface * 230, 15, WORLD - 15);
                Atk a = new Atk();
                a.fromP = true; a.x = (ox + nx) / 2; a.y = py - 34; a.w = Math.abs(nx - ox) + 30; a.h = 60;
                a.dmg = (int) (fruitDmg() * 2.2f); a.life = 1; a.elem = 3; a.kbx = pface * 4; a.kby = -4; a.stun = 26; a.face = pface;
                atks.add(a);
                bolt(ox, py - 34, nx, py - 34, 3);
                px = nx; pInv = Math.max(pInv, 20); shake = 6;
                addFx(F_RING, nx, py - 34, 0, 0, 14, 30, FRUIT_COL[3]);
                break;
            }
        }
    }
    private void strike(float x, float y) {
        Atk a = new Atk();
        a.fromP = true; a.x = x; a.y = y - 60; a.w = 50; a.h = 130; a.dmg = (int) (fruitDmg() * 1.8f); a.life = 1; a.elem = 3; a.stun = 30; a.kby = -3; a.face = pface;
        atks.add(a);
        bolt(x + rnd(-30, 30), y - 330, x, y, 4);
        addFx(F_RING, x, y - 4, 0, 0, 16, 34, FRUIT_COL[3]);
        shake = 7;
    }
    private void explode(float x, float y, int elem, float dmg) {
        Atk a = new Atk();
        a.fromP = true; a.x = x; a.y = y; a.w = 110; a.h = 90; a.dmg = (int) dmg; a.life = 1; a.elem = elem; a.kby = -5; a.stun = 26; a.face = pface;
        atks.add(a);
        for (int i = 0; i < 20; i++) { float an = rnd(0, 6.28f), v = rnd(1, 5); addFx(F_FIRE, x, y, cos(an) * v, sin(an) * v - 1, rnd(18, 30), rnd(8, 15), 0); }
        addFx(F_RING, x, y, 0, 0, 16, 56, 0xFFFFC14D);
        shake = 9;
    }

    private void hurtPlayer(int d, int dir, boolean silent) {
        if (state != PLAY) return;
        if (!silent && pInv > 0) return;
        int dm = Math.max(1, Math.round(d * 100f / (100 + sDef * 5)));
        php -= dm;
        txt(px, py - 72, "-" + dm, DMG, 17);
        if (!silent) {
            pInv = 34; pHurt = 14; pvx = dir * 5; pvy = -3.5f;
            atkT = castT = rapidT = ssDashT = spinT = flameDashT = 0;
            shake = Math.max(shake, 7);
            for (int i = 0; i < 6; i++) addFx(F_SPARK, px, py - 36, -dir * rnd(1, 5), rnd(-4, 2), 12, 0, DMG);
        }
        if (php <= 0) { php = 0; state = DEAD; deadT = 140; showToast("쓰러졌다…", 30); }
    }

    // ================= 적 =================
    private void upSpawns() {
        for (Spawn s : spawns) {
            if (s.e != null) continue;
            if (--s.timer <= 0) {
                Enemy e = new Enemy();
                e.type = s.type; e.x = e.homeX = s.x; e.s = ES[s.type];
                e.hp = e.max = EHP[s.type]; e.cool = 40; e.walk = rnd(0, 6); e.wanderT = (int) rnd(30, 150);
                s.e = e; enemies.add(e);
            }
        }
        for (int i = enemies.size() - 1; i >= 0; i--) {
            Enemy e = enemies.get(i);
            if (e.dead && e.dt > 80) {
                enemies.remove(i);
                for (Spawn s : spawns) if (s.e == e) { s.e = null; s.timer = e.type == 2 || e.type == 4 ? 1800 : 420; }
            }
        }
    }

    private void upEnemy(Enemy e) {
        if (e.flash > 0) e.flash--;
        e.vy += G;
        e.x += e.vx; e.y += e.vy;
        if (e.y >= 0) { e.y = 0; if (e.vy > 0) e.vy = 0; if (e.dead || e.stun > 0 || e.freeze > 0) e.vx *= 0.84f; }
        e.x = clamp(e.x, e.homeX - 280, e.homeX + 280);
        if (e.dead) { e.dt++; return; }

        if (e.burn > 0 && --e.burnT <= 0) {
            e.burnT = 30; e.burn--;
            int d = Math.max(1, (int) (fruitDmg() * 0.18f));
            e.hp -= d; txt(e.x, e.y - 70 * e.s, "" + d, 0xFFFF8A2A, 13);
            for (int i = 0; i < 5; i++) addFx(F_FIRE, e.x + rnd(-8, 8), e.y - rnd(10, 55) * e.s, rnd(-0.5f, 0.5f), -1.5f, 18, 7, 0);
            if (e.hp <= 0) { killEnemy(e, 1); return; }
        }
        if (e.freeze > 0) { e.freeze--; return; }
        if (e.stun > 0) { e.stun--; return; }
        if (e.cool > 0) e.cool--;

        float dx = px - e.x, ad = Math.abs(dx);
        boolean see = state == PLAY && ad < 280 && Math.abs(py - e.y) < 150;
        if (see) e.aggro = true;
        if (ad > 440 || state != PLAY) e.aggro = false;

        if (e.act > 0) { bossAct(e); return; }
        if (e.wind > 0) { e.vx *= 0.7f; if (--e.wind == 0) enemyStrike(e); return; }

        if (e.aggro) {
            e.face = dx > 0 ? 1 : -1;
            float range = e.type == 3 ? 230 : 30 + 20 * e.s;
            if (ad < range && e.cool <= 0) {
                e.wind = EWIND[e.type];
                if (e.type == 2 || e.type == 4) addFx(F_STAR, e.x, e.y - 100 * e.s, 0, 0, 14, 12, DMG);
            } else if (ad > range * 0.75f) { e.vx += (e.face * ESPD[e.type] - e.vx) * 0.15f; e.walk += ESPD[e.type] * 0.09f; }
            else e.vx *= 0.7f;
        } else {
            if (--e.wanderT <= 0) { e.wanderT = (int) rnd(60, 200); e.wdir = rng.nextFloat() < 0.4f ? 0 : (rng.nextBoolean() ? 1 : -1); }
            if (Math.abs(e.x - e.homeX) > 150) e.wdir = e.x > e.homeX ? -1 : 1;
            e.vx += (e.wdir * 0.6f - e.vx) * 0.1f;
            if (e.wdir != 0) { e.face = (int) e.wdir; e.walk += 0.06f; }
        }
    }

    private Atk enemyHitbox(Enemy e, float w, float h, int dmg) {
        Atk a = new Atk();
        a.fromP = false; a.x = e.x + e.face * (18 + w / 2) * 0.9f; a.y = e.y - 36 * e.s; a.w = w; a.h = h; a.dmg = dmg; a.life = 1; a.face = e.face;
        atks.add(a);
        return a;
    }
    private void enemyStrike(Enemy e) {
        e.atkCount++;
        e.cool = e.type == 3 ? 70 : e.type >= 2 ? 50 : 60;
        switch (e.type) {
            case 0: enemyHitbox(e, 44, 40, EATK[0]); break;
            case 1: enemyHitbox(e, 56, 46, EATK[1]); addSlash(e.x + e.face * 26, e.y - 36, 0.8f, 34, 0xFFFFFFFF).face = e.face; break;
            case 3: { Atk a = proj(e.x + e.face * 26, e.y - 40, e.face * 7, 0, 12, 8, EATK[3], 4, 60, false); a.face = e.face; break; }
            case 2:
                if (e.atkCount % 3 == 0) {               // 지면 강타 → 충격파
                    for (int d = -1; d <= 1; d += 2) { Atk a = proj(e.x + d * 30, e.y - 14, d * 5, 0, 30, 28, EATK[2], 5, 60, false); a.face = d; }
                    shake = 10; puffs(e.x, e.y, 10);
                } else { enemyHitbox(e, 90, 70, EATK[2]); shake = 5; }
                break;
            case 4:
                int m = e.atkCount % 3;
                if (m == 0) { e.act = 24; e.actT = 0; }                       // 3연사
                else if (m == 1) { e.act = 14; e.actT = 1; e.vx = e.face * 10; } // 돌진베기
                else { Atk a = proj(e.x + e.face * 30, e.y - 50, e.face * 8, 0, 34, 80, EATK[4], 9, 50, false); a.pierce = true; a.face = e.face; }
                break;
        }
    }
    private void bossAct(Enemy e) {
        e.act--;
        if (e.actT == 0) {
            e.vx *= 0.8f;
            if (e.act % 8 == 0) { Atk a = proj(e.x + e.face * 30, e.y - 52, e.face * 8, 0, 12, 8, EATK[4] / 2, 4, 60, false); a.face = e.face; }
        } else {
            e.vx = e.face * 10;
            addFx(F_SPEED, e.x - e.face * 20, e.y - rnd(20, 70), 0, 0, 10, 0, INK);
            if (e.act == 4) { enemyHitbox(e, 80, 70, EATK[4]); addSlash(e.x + e.face * 40, e.y - 50, 0, 56, 0xFFFFFFFF).face = e.face; }
        }
    }

    private void hitEnemy(Enemy e, Atk a) {
        boolean boss = e.type == 2 || e.type == 4;
        float d = a.dmg * rnd(0.9f, 1.1f);
        boolean crit = rng.nextFloat() < 0.1f;
        if (crit) d *= 1.6f;
        int dm = Math.max(1, Math.round(d));
        e.hp -= dm; e.flash = 5; e.aggro = true; e.wind = 0;
        if (boss) e.act = 0;
        if (e.freeze <= 0) {
            e.stun = Math.max(e.stun, boss ? a.stun / 3 : a.stun);
            if (a.kbx != 0) e.vx = a.kbx * (boss ? 0.25f : 1);
            if (a.kby != 0) e.vy = a.kby * (boss ? 0.2f : 1);
        }
        if (a.elem == 1) { e.burn = 4; e.burnT = 30; }
        if (a.elem == 2 && a.freeze > 0) e.freeze = boss ? a.freeze / 3 : a.freeze;
        float hx = e.x - a.face * 6, hy = e.y - 40 * e.s;
        addFx(F_STAR, hx, hy, 0, 0, 7, crit ? 16 : 11, 0xFFFFFFFF);
        for (int i = 0; i < 5; i++) addFx(F_SPARK, hx, hy, a.face * rnd(1, 6), rnd(-4, 3), 12, 0, a.elem > 0 ? FRUIT_COL[a.elem] : INK);
        if (a.elem > 0) elemPuff(hx, hy, a.elem, 4);
        txt(e.x + rnd(-6, 6), e.y - 74 * e.s, (crit ? "!" : "") + dm, crit ? 0xFFFFD23A : 0xFFFFFFFF, crit ? 21 : 16);
        hitStop = crit ? 5 : 2;
        shake = Math.max(shake, crit ? 6 : 3);
        if (e.hp <= 0) killEnemy(e, a.face);
    }

    private void killEnemy(Enemy e, int dir) {
        e.dead = true; e.dt = 0; e.vx = dir * 5; e.vy = -6; e.freeze = 0; e.burn = 0;
        int gx = EEXP[e.type], gb = EBELI[e.type];
        exp += gx; beli += gb;
        txt(e.x, e.y - 96 * e.s, "+" + gx + " XP", 0xFF7FE3FF, 13);
        txt(e.x, e.y - 82 * e.s, "+" + gb + " B", EXPY, 13);
        if (e.type == 2 || e.type == 4) showToast(EN[e.type] + " 격파!", 26);
        if (questIdx >= 0 && QUESTS[questIdx][1] == e.type) {
            questProg++;
            if (questProg >= QUESTS[questIdx][2]) {
                int[] q = QUESTS[questIdx];
                exp += q[3]; beli += q[4];
                if (q[1] == 2 || q[1] == 4) questDone |= 1 << questIdx;
                showToast("퀘스트 완료!  +" + q[3] + " XP  +" + q[4] + " B", 18);
                questIdx = -1; questProg = 0;
            }
        }
        while (exp >= needExp()) {
            exp -= needExp(); lv++; pts += 3; php = maxHp();
            showToast("레벨 업!  Lv." + lv, 28);
            addFx(F_RING, px, py - 36, 0, 0, 24, 60, EXPY);
            for (int i = 0; i < 14; i++) addFx(F_STAR, px + rnd(-30, 30), py - rnd(0, 80), 0, -1, rnd(14, 24), rnd(6, 10), EXPY);
        }
        save();
    }

    // ================= 공격 처리 =================
    private boolean overlap(Atk a, float cx, float top, float w, float h) {
        return Math.abs(a.x - cx) < (a.w + w) / 2 && Math.abs(a.y - (top + h / 2)) < (a.h + h) / 2;
    }
    private void upAtks() {
        for (int i = atks.size() - 1; i >= 0; i--) {
            if (i >= atks.size()) continue;
            Atk a = atks.get(i);
            if (a.delay > 0) { a.delay--; if (a.delay == 0 && a.kind == 7) addFx(F_PUFF, a.x, a.y + 20, 0, -1, 14, 8, 0xFFDDF6FF); continue; }
            a.age++;
            if (a.follow) { a.x = px + a.ox * pface; a.y = py + a.oy; a.face = pface; }
            if (a.proj) {
                a.x += a.vx; a.y += a.vy;
                trailFx(a);
                if (inSea(a.x) && a.kind == 5) a.life = 0;
            }
            if (a.tick > 0 && ++a.tickT >= a.tick) { a.tickT = 0; a.hit.clear(); }
            if (a.kind == 6 && tick % 2 == 0)
                for (int k = 0; k < 3; k++) addFx(F_FIRE, a.x + rnd(-22, 22), a.y + 55, rnd(-0.6f, 0.6f), rnd(-5, -2.5f), rnd(18, 28), rnd(7, 13), 0);

            if (a.fromP) {
                for (int j = 0; j < enemies.size(); j++) {
                    Enemy e = enemies.get(j);
                    if (e.dead || a.hit.contains(e)) continue;
                    if (overlap(a, e.x, e.y - 62 * e.s, 24 * e.s, 62 * e.s)) {
                        a.hit.add(e); hitEnemy(e, a);
                        if (a.proj && !a.pierce) {
                            a.life = 0;
                            if (a.kind == 1) explode(a.x, a.y, 1, a.dmg * 0.6f);
                            break;
                        }
                    }
                }
            } else if (!a.hit.contains(this) && state == PLAY && overlap(a, px, py - 60, 22, 60)) {
                a.hit.add(this);
                if (pInv <= 0) { hurtPlayer(a.dmg, a.face, false); if (a.proj && !a.pierce) a.life = 0; }
            }
            if (--a.life <= 0 && i < atks.size() && atks.get(i) == a) atks.remove(i);
        }
    }
    private void trailFx(Atk a) {
        switch (a.kind) {
            case 1: for (int k = 0; k < 2; k++) addFx(F_FIRE, a.x + rnd(-6, 6), a.y + rnd(-6, 6), -a.vx * 0.1f, rnd(-1, 0), rnd(12, 20), rnd(6, 11), 0); break;
            case 2: if (tick % 2 == 0) addFx(F_SHARD, a.x - a.face * 14, a.y + rnd(-5, 5), -a.vx * 0.15f, rnd(-1, 1), 16, 5, FRUIT_COL[2]); break;
            case 3: if (tick % 2 == 0) bolt(a.x - a.face * 30, a.y, a.x, a.y, 1); break;
            case 5: if (tick % 3 == 0) puffs(a.x, a.y + 14, 1); break;
        }
    }

    // ================= 이펙트 =================
    private Fx addFx(int kind, float x, float y, float vx, float vy, float life, float size, int c) {
        Fx f = new Fx();
        f.kind = kind; f.x = x; f.y = y; f.vx = vx; f.vy = vy; f.life = f.max = life; f.size = size; f.c = c; f.rot = rnd(0, 6.28f); f.face = pface;
        fx.add(f);
        return f;
    }
    private Fx addSlash(float x, float y, float rot, float size, int c) { Fx f = addFx(F_SLASH, x, y, 0, 0, 9, size, c); f.rot = rot; return f; }
    private void puffs(float x, float y, int n) { for (int i = 0; i < n; i++) addFx(F_PUFF, x + rnd(-10, 10), y - 3, rnd(-1.5f, 1.5f), rnd(-1, -0.2f), rnd(16, 26), rnd(4, 8), 0xFFEFEFEF); }
    private void elemPuff(float x, float y, int el, int n) {
        for (int i = 0; i < n; i++) {
            if (el == 1) addFx(F_FIRE, x, y, rnd(-2, 2), rnd(-3, 0), rnd(12, 20), rnd(5, 9), 0);
            else if (el == 2) addFx(F_SHARD, x, y, rnd(-3, 3), rnd(-3, 1), 18, rnd(4, 7), FRUIT_COL[2]);
            else addFx(F_SPARK, x, y, rnd(-5, 5), rnd(-5, 5), 10, 0, FRUIT_COL[3]);
        }
    }
    private void bolt(float x1, float y1, float x2, float y2, int lifeMul) {
        Fx f = addFx(F_BOLT, x1, y1, 0, 0, 6 + lifeMul * 2, 0, FRUIT_COL[3]);
        f.x2 = x2; f.y2 = y2;
        int n = 9; f.pts = new float[(n + 1) * 2];
        float nx = -(y2 - y1), ny = x2 - x1, l = (float) Math.hypot(nx, ny) + 0.01f;
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n, j = (i == 0 || i == n) ? 0 : rnd(-12, 12);
            f.pts[i * 2] = lerp(x1, x2, u) + nx / l * j; f.pts[i * 2 + 1] = lerp(y1, y2, u) + ny / l * j;
        }
    }
    private void txt(float x, float y, String s, int c, float z) { Txt t = new Txt(); t.x = x; t.y = y; t.s = s; t.c = c; t.z = z; t.l = 48; texts.add(t); }
    private void showToast(String s, float z) { toast = s; toastT = 120; toastZ = z; }
    private void upFx() {
        for (int i = fx.size() - 1; i >= 0; i--) {
            Fx f = fx.get(i);
            f.x += f.vx; f.y += f.vy;
            if (f.kind == F_SPARK || f.kind == F_SHARD) f.vy += 0.25f;
            if (f.kind == F_FIRE) { f.vx *= 0.95f; f.vy -= 0.05f; }
            if (f.kind == F_PUFF) { f.vx *= 0.92f; f.vy *= 0.95f; }
            if (f.kind != F_SLASH) f.rot += 0.2f;
            if (--f.life <= 0) fx.remove(i);
        }
        for (int i = texts.size() - 1; i >= 0; i--) { Txt t = texts.get(i); t.y -= 0.7f; if (--t.l <= 0) texts.remove(i); }
    }

    // ================= 포즈 =================
    private float[] basePose() { return new float[]{0.12f, 0.15f, -0.12f, 0.15f, 0.3f, 0.65f, 0.22f, 0.55f, 0.04f, 2.5f}; }
    private void runPose(float[] p, float r, float amp) {
        p[LT] = sin(r) * 0.9f * amp; p[RT] = -p[LT];
        p[LK] = 0.25f + 1.15f * amp * Math.max(0, sin(r + 1.7f));
        p[RK] = 0.25f + 1.15f * amp * Math.max(0, sin(r + 1.7f + (float) Math.PI));
        p[BUA] = sin(r) * 0.8f * amp; p[BFA] = p[BUA] + 1.0f;
        p[FUA] = -sin(r) * 0.8f * amp; p[FFA] = p[FUA] + 1.0f;
        p[LEAN] = 0.16f * amp;
    }
    private float[] poseP() {
        float[] p = basePose();
        float br = sin(pT * 0.07f) * 0.06f;
        p[FUA] += br; p[BUA] -= br;
        if (!pOnG) {
            if (pvy < 0) { p[LT] = 0.9f; p[LK] = 1.5f; p[RT] = -0.1f; p[RK] = 0.7f; p[BUA] = -2.2f; p[BFA] = -2.6f; p[FUA] = 2.4f; p[FFA] = 2.9f; }
            else { p[LT] = 0.35f; p[LK] = 0.4f; p[RT] = -0.3f; p[RK] = 0.6f; p[BUA] = -1.5f; p[BFA] = -1.2f; p[FUA] = 1.6f; p[FFA] = 1.9f; }
        } else if (Math.abs(pvx) > 0.4f) runPose(p, pWalk, clamp(Math.abs(pvx) / 3.6f, 0.4f, 1));
        if (slot == 1) { p[FFA] = p[FUA] + 1.2f; p[WA] = p[FFA] + 1.1f; }

        if (atkT > 0) {
            float pr = ease(1 - atkT / (float) atkMax);
            if (slot == 1) {
                float a = comboStep == 0 ? lerp(3.9f, 0.9f, pr) : comboStep == 1 ? lerp(0.6f, 3.4f, pr) : 1.57f;
                p[FUA] = a; p[FFA] = a; p[WA] = a; p[LEAN] = comboStep == 2 ? 0.4f : 0.2f;
                p[BUA] = -0.7f; p[BFA] = -0.2f;
            } else {
                float k = pr < 0.35f ? pr / 0.35f : 1 - (pr - 0.35f) / 0.65f * 0.6f;
                switch (comboStep) {
                    case 0: p[FUA] = lerp(0.5f, 1.57f, k); p[FFA] = lerp(1.9f, 1.57f, k); p[LEAN] = 0.15f + 0.1f * k; break;
                    case 1: p[BUA] = lerp(0.2f, 1.57f, k); p[BFA] = lerp(1.6f, 1.57f, k); p[FUA] = 0.4f; p[FFA] = 1.8f; p[LEAN] = 0.3f * k; break;
                    case 2: p[FUA] = lerp(0.3f, 2.7f, k); p[FFA] = lerp(1.8f, 2.9f, k); p[LT] = 0.2f; p[LK] = 0.6f * (1 - k); p[LEAN] = 0.2f - 0.3f * k; break;
                    default: p[LT] = lerp(0.3f, 1.75f, k); p[LK] = lerp(1.2f, 0.05f, k); p[RT] = -0.25f; p[RK] = 0.2f; p[LEAN] = -0.3f * k; p[BUA] = -0.8f; p[FUA] = -0.4f; break;
                }
                p[RT] = Math.min(p[RT], -0.25f);
            }
        }
        if (rapidT > 0) {
            boolean alt = (rapidT / 5) % 2 == 0;
            if (alt) { p[FUA] = 1.57f; p[FFA] = 1.57f; p[BUA] = 0.4f; p[BFA] = 1.8f; }
            else { p[BUA] = 1.57f; p[BFA] = 1.57f; p[FUA] = 0.4f; p[FFA] = 1.8f; }
            p[LEAN] = 0.25f; p[LT] = 0.45f; p[RT] = -0.4f;
        }
        if (castT > 0) {
            float pr = 1 - castT / (float) castMax;
            boolean up = castKind == 9;
            float a = up ? 3.0f : 1.5f;
            if (pr < 0.4f) { p[FUA] = up ? 0.5f : -0.6f; p[FFA] = p[FUA] + 0.8f; p[LEAN] = -0.1f; }
            else { p[FUA] = a; p[FFA] = a; p[LEAN] = up ? -0.1f : 0.25f; }
            p[BUA] = -0.6f; p[BFA] = -0.1f; p[LT] = 0.45f; p[LK] = 0.3f; p[RT] = -0.4f; p[RK] = 0.2f;
            if (castKind == 2) p[WA] = p[FFA];
        }
        if (ssDashT > 0) { p[FUA] = p[FFA] = 1.4f; p[WA] = 1.6f; p[LEAN] = 0.6f; p[BUA] = -1.3f; p[BFA] = -1f; p[LT] = 1.1f; p[LK] = 1.4f; p[RT] = -0.8f; p[RK] = 0.5f; }
        if (spinT > 0) { float a = spinT * 0.6f; p[FUA] = p[FFA] = p[WA] = a; p[BUA] = p[BFA] = a + 3.14f; p[LT] = 0.5f; p[RT] = -0.5f; }
        if (flameDashT > 0 || dashT > 0) {
            p[LEAN] = 0.55f; p[LT] = 1.0f; p[LK] = 1.6f; p[RT] = -0.6f; p[RK] = 0.9f; p[BUA] = -1.6f; p[BFA] = -1.4f;
            p[FUA] = flameDashT > 0 ? 1.5f : -1.3f; p[FFA] = flameDashT > 0 ? 1.5f : -1.0f;
        }
        if (pHurt > 0) { p[LEAN] = -0.45f; p[FUA] = -1.2f; p[FFA] = -0.6f; p[BUA] = -1.6f; p[BFA] = -1.0f; p[LT] = 0.3f; p[RT] = -0.4f; }
        return p;
    }
    private float[] poseE(Enemy e) {
        float[] p = basePose();
        p[FUA] += sin(tick * 0.06f + e.homeX) * 0.05f;
        if (Math.abs(e.vx) > 0.3f && e.stun <= 0 && e.freeze <= 0) runPose(p, e.walk, clamp(Math.abs(e.vx) / 2f, 0.4f, 1));
        if (e.type == 1 || e.type == 4) { p[FFA] = p[FUA] + 1.2f; p[WA] = p[FFA] + 1.1f; }
        if (e.type == 2) { p[FFA] = p[FUA] + 1.0f; p[WA] = p[FFA] + 1.3f; }
        if (e.type == 3) { p[FUA] = 1.0f; p[FFA] = 1.5f; p[WA] = 1.57f; }
        if (e.wind > 0) {
            float q = ease(1 - e.wind / (float) EWIND[e.type]);
            if (e.type == 3) { p[FUA] = p[FFA] = p[WA] = 1.57f; p[BUA] = 1.4f; p[BFA] = 1.6f; }
            else { p[FUA] = lerp(0.3f, -2.6f, q); p[FFA] = p[FUA] - 0.5f; p[WA] = p[FFA] - 0.4f; p[LEAN] = -0.18f * q; }
        }
        if (e.cool > (e.type == 3 ? 60 : 44) && e.wind == 0) { p[FUA] = 1.5f; p[FFA] = 1.6f; p[WA] = 1.4f; p[LEAN] = 0.3f; p[LT] = 0.5f; p[RT] = -0.4f; }
        if (e.act > 0) { p[FUA] = p[FFA] = p[WA] = 1.5f; p[LEAN] = e.actT == 1 ? 0.55f : 0.1f; }
        if (e.stun > 0 && !e.dead) { p[LEAN] = -0.4f; p[FUA] = -1.0f; p[BUA] = -1.4f; p[FFA] = -0.6f; p[WA] = -0.3f; }
        return p;
    }

    // ================= 렌더: 캐릭터 =================
    // hat: 0 없음, 1 스카프(플레이어), 2 빨간 두건, 3 검은 두건, 4 해군 모자, 5 투구, 6 대령 모자+코트, 7 상인 모자, 8 밀짚 모자
    private void drawStick(Canvas c, float x, float y, float s, int f, int color, float[] p, int hat, int weapon,
                           boolean grounded, float rot, float alpha, int tint) {
        int a = (int) (clamp(alpha, 0, 1) * 255);
        float f1 = cos(p[LT]) * 14 + cos(p[LT] - p[LK]) * 14, f2 = cos(p[RT]) * 14 + cos(p[RT] - p[RK]) * 14;
        float hipY = grounded ? -Math.max(f1, f2) : -26;           // 발이 땅에 붙도록
        c.save();
        c.translate(x, y);
        if (grounded && rot == 0) { fill(); col(0xFF000000, (int) (a * 0.16f)); c.drawOval(new RectF(-14 * s, -3, 14 * s, 3), pt); }
        if (rot != 0) c.rotate((float) Math.toDegrees(-rot * f));
        c.scale(f * s, s);
        float lean = p[LEAN];
        float hx = 0, hy = hipY;
        float nx = hx + sin(lean) * 25, ny = hy - cos(lean) * 25;
        float hdx = nx + sin(lean) * 9.5f, hdy = ny - cos(lean) * 9.5f;
        float shx = lerp(hx, nx, 0.88f), shy = lerp(hy, ny, 0.88f);
        int body = tint != 0 ? tint : color;

        if (hat == 6) {                                   // 코트 자락
            fill(); col(0xFFF4F4F4, a);
            path.reset(); path.moveTo(shx - 2, shy); path.lineTo(hx - 13 - sin(tick * 0.1f) * 2, hy + 10); path.lineTo(hx + 4, hy + 6); path.close();
            c.drawPath(path, pt);
            stroke(1.6f); col(INK, a); c.drawPath(path, pt);
        }
        if (hat == 1) {                                   // 휘날리는 빨간 스카프
            stroke(2.6f); col(0xFFD8352A, a);
            float w = sin(tick * 0.3f) * 2.5f;
            path.reset(); path.moveTo(nx - 1, ny + 3); path.quadTo(nx - 9, ny + 2 + w, nx - 17, ny + 6 - w);
            c.drawPath(path, pt);
        }

        float[] be = seg(shx, shy, p[BUA], 11), bh = seg(be[0], be[1], p[BFA], 11);
        stroke(2.7f); col(body, a);
        path.reset(); path.moveTo(shx, shy); path.lineTo(be[0], be[1]); path.lineTo(bh[0], bh[1]);
        float[][] legs = {{p[LT], p[LK]}, {p[RT], p[RK]}};
        for (float[] l : legs) {
            float[] kn = seg(hx, hy, l[0], 14), ft = seg(kn[0], kn[1], l[0] - l[1], 14);
            path.moveTo(hx, hy); path.lineTo(kn[0], kn[1]); path.lineTo(ft[0], ft[1]);
            float fa = l[0] - l[1] + 1.57f;
            path.lineTo(ft[0] + sin(fa) * 3.5f, ft[1] + cos(fa) * 3.5f);   // 발끝
        }
        c.drawPath(path, pt);
        stroke(3.3f);
        c.drawLine(hx, hy, nx, ny, pt);
        fill(); c.drawCircle(bh[0], bh[1], 1.9f, pt);
        c.drawCircle(hdx, hdy, 8.2f, pt);
        drawHat(c, hat, hdx, hdy, a);
        float[] fe = seg(shx, shy, p[FUA], 11), fh = seg(fe[0], fe[1], p[FFA], 11);
        stroke(2.7f); col(body, a);
        path.reset(); path.moveTo(shx, shy); path.lineTo(fe[0], fe[1]); path.lineTo(fh[0], fh[1]);
        c.drawPath(path, pt);
        fill(); c.drawCircle(fh[0], fh[1], 1.9f, pt);
        drawWeapon(c, weapon, fh[0], fh[1], p[WA], a);
        c.restore();
    }

    private void drawHat(Canvas c, int hat, float x, float y, int a) {
        switch (hat) {
            case 2: case 3: {
                col(hat == 2 ? 0xFFC8322B : 0xFF2A2A2A, a); fill();
                c.drawRect(x - 8.5f, y - 5, x + 8.5f, y - 1.5f, pt);
                stroke(2.2f); c.drawLine(x - 8, y - 3, x - 14, y + 1 + sin(tick * 0.2f), pt); c.drawLine(x - 8, y - 3, x - 13, y + 4, pt);
                if (hat == 3) { fill(); col(0xFFFFFFFF, a); c.drawCircle(x + 2, y - 3.3f, 1.3f, pt); }
                break;
            }
            case 4: case 6: {
                fill(); col(0xFFF6F6F6, a);
                c.drawRect(x - 8, y - 12, x + 8, y - 4, pt);
                c.drawRect(x - 4, y - 5, x + 12, y - 2.5f, pt);
                stroke(1.4f); col(INK, a);
                c.drawRect(x - 8, y - 12, x + 8, y - 4, pt);
                fill(); col(0xFF2B5EA8, a); c.drawRect(x - 8, y - 6.5f, x + 8, y - 4.5f, pt);
                break;
            }
            case 5: {
                fill(); col(0xFF7A7A7A, a);
                path.reset(); path.moveTo(x - 9, y - 2); path.quadTo(x, y - 17, x + 9, y - 2); path.close(); c.drawPath(path, pt);
                stroke(2); col(0xFFEEE6D2, a);
                c.drawLine(x - 7, y - 8, x - 12, y - 15, pt); c.drawLine(x + 7, y - 8, x + 12, y - 15, pt);
                break;
            }
            case 7: {
                fill(); col(0xFF6B8E3A, a);
                c.drawRect(x - 6, y - 15, x + 6, y - 6, pt);
                c.drawRect(x - 11, y - 7, x + 11, y - 4.5f, pt);
                break;
            }
            case 8: {
                fill(); col(0xFFE7C66B, a);
                c.drawOval(new RectF(x - 14, y - 9, x + 14, y - 4), pt);
                c.drawOval(new RectF(x - 7, y - 15, x + 7, y - 5), pt);
                stroke(1.2f); col(INK, a); c.drawOval(new RectF(x - 14, y - 9, x + 14, y - 4), pt);
                break;
            }
        }
    }

    // weapon: 0 없음, 1 카타나, 2 단검, 3 총, 4 도끼, 5 대령 검
    private void drawWeapon(Canvas c, int w, float hx, float hy, float ang, int a) {
        if (w == 0) return;
        float dx = sin(ang), dy = cos(ang);
        if (w == 1 || w == 5) {
            float L = w == 5 ? 40 : 36;
            float tx = hx + dx * L, ty = hy + dy * L, mx = hx + dx * L * 0.5f - dy * 3, my = hy + dy * L * 0.5f + dx * 3;
            stroke(3.6f); col(INK, a);
            path.reset(); path.moveTo(hx, hy); path.quadTo(mx, my, tx, ty); c.drawPath(path, pt);
            stroke(2f); col(w == 5 ? 0xFFF2E7B0 : 0xFFE8EEF4, a); c.drawPath(path, pt);
            stroke(3); col(INK, a);
            c.drawLine(hx - dx * 6, hy - dy * 6, hx, hy, pt);
            c.drawLine(hx + dy * 4, hy - dx * 4, hx - dy * 4, hy + dx * 4, pt);
        } else if (w == 2) {
            stroke(2.4f); col(0xFFB0B8C0, a); c.drawLine(hx, hy, hx + dx * 14, hy + dy * 14, pt);
        } else if (w == 3) {
            stroke(4.2f); col(0xFF3B2A1A, a); c.drawLine(hx - dx * 4, hy - dy * 4, hx + dx * 20, hy + dy * 20, pt);
            stroke(2); col(INK, a); c.drawLine(hx + dx * 20, hy + dy * 20, hx + dx * 30, hy + dy * 30, pt);
        } else if (w == 4) {
            stroke(3.2f); col(0xFF6B4423, a); c.drawLine(hx - dx * 4, hy - dy * 4, hx + dx * 32, hy + dy * 32, pt);
            fill(); col(0xFF9AA3AA, a);
            float bx = hx + dx * 28, by = hy + dy * 28;
            path.reset(); path.moveTo(bx, by); path.lineTo(bx + dy * 12 + dx * 6, by - dx * 12 + dy * 6); path.lineTo(bx + dy * 12 - dx * 8, by - dx * 12 - dy * 8); path.close();
            c.drawPath(path, pt); stroke(1.5f); col(INK, a); c.drawPath(path, pt);
        }
    }

    private void drawEnemy(Canvas c, Enemy e) {
        float al = e.dead ? 1 - Math.max(0, (e.dt - 50) / 30f) : 1;
        int[] hat = {2, 3, 5, 4, 6}, wp = {2, 1, 4, 3, 5};
        int[] colr = {0xFF3A2E28, INK, 0xFF4A2E1A, 0xFF22324A, INK};
        int tint = e.freeze > 0 ? 0xFF5FA8D8 : e.flash > 0 ? 0xFFFF5A4A : 0;
        float rot = e.dead ? Math.min(1.5f, e.dt * 0.09f) : 0;
        drawStick(c, e.x, e.y, e.s, e.face, colr[e.type], poseE(e), hat[e.type], wp[e.type], e.y >= -1, rot, al, tint);
        if (e.freeze > 0) {
            fill(); col(0xFFBFEFFF, 110);
            c.drawRect(e.x - 16 * e.s, e.y - 76 * e.s, e.x + 16 * e.s, e.y, pt);
            stroke(1.5f); col(0xFFFFFFFF, 200); c.drawRect(e.x - 16 * e.s, e.y - 76 * e.s, e.x + 16 * e.s, e.y, pt);
        }
        if (!e.dead) {
            boolean boss = e.type == 2 || e.type == 4;
            float ty = e.y - 84 * e.s;
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(boss ? 12 : 10);
            outlineText(c, EN[e.type] + " Lv." + ELV[e.type], e.x, ty - 6, boss ? 0xFFFFD23A : (ELV[e.type] > lv + 4 ? 0xFFFF7A6A : 0xFFFFFFFF));
            if (e.hp < e.max || e.aggro) hpBar(c, e.x - 20 * e.s, ty - 2, 40 * e.s, 4, e.hp / (float) e.max, DMG);
            if (e.wind > 0 && e.wind < 14) { pt.setTextSize(18); outlineText(c, "!", e.x, ty - 18, 0xFFFF4A3A); }
        }
    }

    private void drawNpc(Canvas c, int i) {
        float x = NPC_X[i];
        float[] p = basePose();
        p[FUA] = 0.25f + sin(tick * 0.05f + i) * 0.15f;
        int hat = NPC_KIND[i] == 2 ? 7 : NPC_KIND[i] == 1 ? 3 : i == 4 ? 4 : 8;
        int face = px < x ? -1 : 1;
        drawStick(c, x, 0, 1, face, 0xFF4A3B30, p, hat, NPC_KIND[i] == 1 ? 1 : 0, true, 0, 1, 0);
        pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(10);
        outlineText(c, NPC_NAME[i], x, -84, 0xFFFFF2C8);
        if (NPC_KIND[i] == 0) {
            boolean avail = false;
            for (int q = 0; q < QUESTS.length; q++) if (QUESTS[q][0] == islandOf(x) && lv >= QUESTS[q][5] && (questDone & (1 << q)) == 0) avail = true;
            if (avail && questIdx < 0) { pt.setTextSize(20); outlineText(c, "!", x, -98 + sin(tick * 0.1f) * 3, EXPY); }
        }
    }

    // ================= 렌더: 배경 =================
    private void drawWorld(Canvas c) {
        fill(); pt.setShader(sky); col(0xFFFFFFFF); c.drawRect(0, 0, W, H, pt); pt.setShader(null);
        col(0xFFFFF6D0, 255); c.drawCircle(W * 0.82f, 62, 26, pt);
        col(0xFFFFFFFF, 90); c.drawCircle(W * 0.82f, 62, 36, pt);
        for (float[] cl : clouds) {
            float x = ((cl[0] - camX * 0.15f) % (W + 300) + W + 300) % (W + 300) - 150, y = cl[1], k = cl[2];
            col(0xFFFFFFFF, 230);
            c.drawOval(new RectF(x, y, x + 70 * k, y + 22 * k), pt);
            c.drawOval(new RectF(x + 18 * k, y - 12 * k, x + 54 * k, y + 14 * k), pt);
        }
        float hor = gy - 40 - camY * 0.3f;
        col(0xFF4FA7DA, 255); c.drawRect(0, hor, W, H, pt);
        stroke(1.5f); col(0xFFFFFFFF, 70);
        for (int i = 0; i < 6; i++) {
            float yy = hor + 6 + i * 9, off = ((tick * (0.3f + i * 0.1f) - camX * (0.2f + i * 0.05f)) % 60 + 60) % 60;
            for (float xx = -60 + off; xx < W; xx += 60) c.drawLine(xx, yy, xx + 18, yy, pt);
        }
        fill(); col(0xFF8DBFD6, 255);
        float off = camX * 0.25f;
        for (int i = 0; i < 4; i++) {
            float bx = i * 700 - off % 2800;
            if (bx < -400) bx += 2800;
            c.drawOval(new RectF(bx, hor - 18, bx + 260, hor + 10), pt);
        }

        c.save();
        c.translate(-camX, gy - camY);
        float[][] isl = {{-50, SEAS[0][0]}, {SEAS[0][1], SEAS[1][0]}, {SEAS[1][1], WORLD + 50}};
        for (int i = 0; i < 3; i++) drawIsland(c, isl[i][0], isl[i][1], i);
        for (float[] s : SEAS) {
            fill(); col(0xFF2F8BC9, 255); c.drawRect(s[0], 14, s[1], H + 200, pt);
            drawWaveLine(c, s[0], s[1], 14, 0xFFBFE6FF);
        }
        c.restore();
    }

    private void drawIsland(Canvas c, float x0, float x1, int idx) {
        int[] grass = {0xFF7CC86A, 0xFF4FA650, 0xFF8FB86B}, dirt = {0xFFC9965A, 0xFFA8794A, 0xFFB7A48A};
        if (x1 < camX - 50 || x0 > camX + W + 50) return;
        if (idx == 0) for (float hx : new float[]{40, 190, 350, 500}) drawHouse(c, hx, ((int) hx / 10) % 3);
        if (idx == 2) drawFort(c, 2960, 3600);
        float[] palms = idx == 0 ? new float[]{600, 880, 1150} : idx == 1 ? new float[]{1600, 1720, 1890, 2010, 2150, 2300, 2520} : new float[]{2870, 3720};
        for (float x : palms) drawPalm(c, x, idx == 1 ? 1.25f : 1f);
        fill(); col(dirt[idx], 255); c.drawRect(x0, 0, x1, H + 200, pt);
        col(grass[idx], 255); c.drawRect(x0, -2, x1, 7, pt);
        stroke(2.2f); col(INK, 255); c.drawLine(x0, -2, x1, -2, pt);
        float s0 = Math.max(x0, camX - 20), s1 = Math.min(x1, camX + W + 20);
        stroke(1.6f); col(0xFF2E6B2E, 140);
        for (float x = s0 - (s0 % 23); x < s1; x += 23) { c.drawLine(x, -2, x - 2, -7, pt); c.drawLine(x + 3, -2, x + 4, -6, pt); }
        fill(); col(0xFF000000, 25);
        for (float x = s0 - (s0 % 61); x < s1; x += 61) { float yy = 24 + (Math.abs(x) % 40); c.drawOval(new RectF(x, yy, x + 14, yy + 6), pt); }
        stroke(2.2f); col(INK, 255);
        if (x0 > 0) { c.drawLine(x0, -2, x0, H + 200, pt); drawDock(c, x0, -1); }
        if (x1 < WORLD) { c.drawLine(x1, -2, x1, H + 200, pt); drawDock(c, x1, 1); }
    }
    private void drawDock(Canvas c, float x, int dir) {
        fill(); col(0xFF8A5A2B, 255);
        float a = Math.min(x, x + dir * 46), b = Math.max(x, x + dir * 46);
        c.drawRect(a, -2, b, 4, pt);
        stroke(1.6f); col(INK, 255); c.drawRect(a, -2, b, 4, pt);
        stroke(3); col(0xFF6B4423, 255);
        c.drawLine(x + dir * 40, 4, x + dir * 40, 30, pt); c.drawLine(x + dir * 18, 4, x + dir * 18, 30, pt);
    }
    private void drawWaveLine(Canvas c, float x0, float x1, float y, int color) {
        stroke(2.2f); col(color, 230);
        path.reset();
        boolean first = true;
        for (float x = x0; x <= x1; x += 8) {
            float yy = y + sin(x * 0.07f + tick * 0.08f) * 2.2f;
            if (first) { path.moveTo(x, yy); first = false; } else path.lineTo(x, yy);
        }
        c.drawPath(path, pt);
    }
    private void drawPalm(Canvas c, float x, float k) {
        stroke(5 * k); col(0xFF8B5E34, 255);
        path.reset(); path.moveTo(x, 0); path.quadTo(x + 14 * k, -50 * k, x + 6 * k, -96 * k); c.drawPath(path, pt);
        stroke(1.6f); col(INK, 120); c.drawPath(path, pt);
        float tx = x + 6 * k, ty = -96 * k;
        stroke(4 * k); col(0xFF3E9B45, 255);
        for (int i = 0; i < 5; i++) {
            float an = -2.6f + i * 1.3f + sin(tick * 0.03f + x) * 0.05f;
            path.reset(); path.moveTo(tx, ty);
            path.quadTo(tx + cos(an) * 26 * k, ty + sin(an) * 14 * k - 10 * k, tx + cos(an) * 40 * k, ty + sin(an) * 20 * k + 8 * k);
            c.drawPath(path, pt);
        }
        fill(); col(0xFF6B4A2A, 255); c.drawCircle(tx - 3, ty + 5, 3.2f * k, pt); c.drawCircle(tx + 3, ty + 6, 3.2f * k, pt);
    }
    private void drawHouse(Canvas c, float x, int v) {
        int[] wall = {0xFFF2E3C4, 0xFFE8D3B0, 0xFFF5EBD6}, roof = {0xFFB8482F, 0xFF3E6FA8, 0xFF7A5230};
        fill(); col(wall[v], 255); c.drawRect(x, -58, x + 70, 0, pt);
        col(roof[v], 255);
        path.reset(); path.moveTo(x - 8, -56); path.lineTo(x + 35, -86); path.lineTo(x + 78, -56); path.close(); c.drawPath(path, pt);
        stroke(2); col(INK, 255); c.drawRect(x, -58, x + 70, 0, pt); c.drawPath(path, pt);
        fill(); col(0xFF7A5230, 255); c.drawRect(x + 27, -30, x + 43, 0, pt);
        col(0xFF9FD3F0, 255); c.drawRect(x + 8, -46, x + 20, -34, pt); c.drawRect(x + 50, -46, x + 62, -34, pt);
        stroke(1.5f); col(INK, 255); c.drawRect(x + 8, -46, x + 20, -34, pt); c.drawRect(x + 50, -46, x + 62, -34, pt);
    }
    private void drawFort(Canvas c, float x0, float x1) {
        fill(); col(0xFFC9CDD2, 255); c.drawRect(x0, -70, x1, 0, pt);
        for (float x = x0; x < x1; x += 30) c.drawRect(x, -84, x + 16, -70, pt);
        stroke(2); col(INK, 255); c.drawRect(x0, -70, x1, 0, pt);
        stroke(1); col(0xFF000000, 50);
        for (float y = -60; y < 0; y += 14) c.drawLine(x0, y, x1, y, pt);
        stroke(2.5f); col(INK, 255); c.drawLine(x0 + 300, -84, x0 + 300, -150, pt);
        fill(); col(0xFFFFFFFF, 255);
        float w = sin(tick * 0.1f) * 3;
        path.reset(); path.moveTo(x0 + 300, -150); path.lineTo(x0 + 344, -144 + w); path.lineTo(x0 + 300, -126); path.close(); c.drawPath(path, pt);
        col(0xFF2B5EA8, 255); c.drawCircle(x0 + 316, -139, 5, pt);
    }

    // ================= 렌더: 공격/이펙트 =================
    private void drawAtks(Canvas c) {
        for (Atk a : atks) {
            if (a.delay > 0) continue;
            switch (a.kind) {
                case 1: { fill(); col(0xFFFF7A22, 200); c.drawCircle(a.x, a.y, 14, pt); col(0xFFFFE07A, 255); c.drawCircle(a.x, a.y, 10, pt); col(0xFFFFF6C8, 255); c.drawCircle(a.x, a.y, 6, pt); break; }
                case 2: {
                    fill(); col(FRUIT_COL[2], 255);
                    path.reset(); path.moveTo(a.x + a.face * 22, a.y); path.lineTo(a.x - a.face * 18, a.y - 6); path.lineTo(a.x - a.face * 12, a.y); path.lineTo(a.x - a.face * 18, a.y + 6); path.close();
                    c.drawPath(path, pt); stroke(1.6f); col(0xFFFFFFFF, 255); c.drawPath(path, pt); break;
                }
                case 3: { stroke(5); col(FRUIT_COL[3], 200); c.drawLine(a.x - a.face * 24, a.y, a.x + a.face * 20, a.y, pt); stroke(2); col(0xFFFFFFFF, 255); c.drawLine(a.x - a.face * 20, a.y, a.x + a.face * 22, a.y, pt); break; }
                case 4: { fill(); col(0xFF2A2A2A, 255); c.drawCircle(a.x, a.y, 3.2f, pt); stroke(1.2f); col(0xFFFFE08A, 180); c.drawLine(a.x - a.face * 14, a.y, a.x, a.y, pt); break; }
                case 5: {
                    fill(); col(0xFFEADBC0, 220);
                    path.reset(); path.moveTo(a.x - 16, a.y + 14); path.quadTo(a.x + a.face * 4, a.y - 26, a.x + 16, a.y + 14); path.close();
                    c.drawPath(path, pt); stroke(1.8f); col(INK, 200); c.drawPath(path, pt); break;
                }
                case 6: {
                    float k = Math.min(1, a.age / 6f) * Math.min(1, a.life / 8f);
                    fill(); col(0xFFFF7A22, (int) (150 * k)); c.drawRect(a.x - 24 * k, a.y - 65, a.x + 24 * k, a.y + 65, pt);
                    col(0xFFFFE07A, (int) (200 * k)); c.drawRect(a.x - 11 * k, a.y - 65, a.x + 11 * k, a.y + 65, pt);
                    break;
                }
                case 7: {
                    float k = Math.min(1, a.age / 4f), top = a.y + 23 - 46 * k;
                    fill(); col(FRUIT_COL[2], 235);
                    path.reset(); path.moveTo(a.x - 14, a.y + 23); path.lineTo(a.x - 2, top); path.lineTo(a.x + 6, top + 14); path.lineTo(a.x + 14, a.y + 23); path.close();
                    c.drawPath(path, pt); stroke(1.8f); col(0xFFFFFFFF, 255); c.drawPath(path, pt); break;
                }
                case 9: crescent(c, a.x, a.y, a.face, 0, 38, a.fromP ? 0xFFE8F0FF : 0xFFFFE0E0, 230); break;
            }
        }
    }
    private void crescent(Canvas c, float x, float y, int face, float rot, float r, int color, int alpha) {
        path.reset();
        int n = 14;
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n, an = rot - 1.3f + u * 2.6f;
            float ox = x + face * cos(an) * r, oy = y + sin(an) * r;
            if (i == 0) path.moveTo(ox, oy); else path.lineTo(ox, oy);
        }
        for (int i = n; i >= 0; i--) {
            float u = i / (float) n, an = rot - 1.3f + u * 2.6f, rr = r * (1 - 0.32f * sin(u * 3.1416f));
            path.lineTo(x + face * (cos(an) * rr - r * 0.08f), y + sin(an) * rr);
        }
        path.close();
        fill(); col(color, alpha); c.drawPath(path, pt);
        stroke(1.6f); col(INK, (int) (alpha * 0.8f)); c.drawPath(path, pt);
    }
    private void drawFx(Canvas c) {
        for (Fx f : fx) {
            float k = f.life / f.max;
            switch (f.kind) {
                case F_SPARK: stroke(2); col(f.c, (int) (255 * k)); c.drawLine(f.x, f.y, f.x - f.vx * 2, f.y - f.vy * 2, pt); break;
                case F_RING: stroke(3 * k + 1); col(f.c, (int) (255 * k)); c.drawCircle(f.x, f.y, f.size * (1.2f - k), pt); break;
                case F_SLASH: crescent(c, f.x, f.y, f.face, f.rot, f.size * (1.1f - k * 0.2f), f.c, (int) (255 * k)); break;
                case F_FIRE: {
                    int cc = k > 0.66f ? 0xFFFFE27A : k > 0.33f ? 0xFFFF8A22 : 0xFFB8321C;
                    fill(); col(cc, (int) (230 * Math.min(1, k * 1.5f))); c.drawCircle(f.x, f.y, f.size * (0.4f + k * 0.6f), pt); break;
                }
                case F_SHARD: {
                    fill(); col(f.c, (int) (255 * k));
                    float s = f.size;
                    path.reset(); path.moveTo(f.x + cos(f.rot) * s, f.y + sin(f.rot) * s);
                    path.lineTo(f.x + cos(f.rot + 2.3f) * s * 0.5f, f.y + sin(f.rot + 2.3f) * s * 0.5f);
                    path.lineTo(f.x + cos(f.rot + 3.9f) * s * 0.5f, f.y + sin(f.rot + 3.9f) * s * 0.5f); path.close();
                    c.drawPath(path, pt); stroke(1); col(0xFFFFFFFF, (int) (255 * k)); c.drawPath(path, pt); break;
                }
                case F_BOLT: {
                    path.reset();
                    for (int i = 0; i < f.pts.length; i += 2) { if (i == 0) path.moveTo(f.pts[0], f.pts[1]); else path.lineTo(f.pts[i], f.pts[i + 1]); }
                    stroke(7); col(f.c, (int) (170 * k)); c.drawPath(path, pt);
                    stroke(2.4f); col(0xFFFFFFFF, (int) (255 * k)); c.drawPath(path, pt); break;
                }
                case F_PUFF: {
                    float r = f.size * (1.6f - k * 0.6f);
                    fill(); col(f.c, (int) (200 * k)); c.drawCircle(f.x, f.y, r, pt);
                    stroke(1); col(INK, (int) (60 * k)); c.drawCircle(f.x, f.y, r, pt); break;
                }
                case F_SPEED: stroke(1.6f); col(f.c, (int) (180 * k)); c.drawLine(f.x - 26, f.y, f.x + 26, f.y, pt); break;
                case F_STAR: {
                    float s = f.size * (0.6f + (1 - k) * 0.6f);
                    path.reset();
                    for (int i = 0; i < 8; i++) {
                        float an = f.rot + i * 0.785f, rr = i % 2 == 0 ? s : s * 0.35f;
                        if (i == 0) path.moveTo(f.x + cos(an) * rr, f.y + sin(an) * rr); else path.lineTo(f.x + cos(an) * rr, f.y + sin(an) * rr);
                    }
                    path.close();
                    fill(); col(f.c, (int) (255 * k)); c.drawPath(path, pt);
                    stroke(1.4f); col(INK, (int) (220 * k)); c.drawPath(path, pt); break;
                }
            }
        }
    }

    // ================= 렌더: HUD/UI =================
    private void outlineText(Canvas c, String s, float x, float y, int color) {
        stroke(3.2f); col(INK, 230); c.drawText(s, x, y, pt);
        fill(); col(color, 255); c.drawText(s, x, y, pt);
    }
    private void hpBar(Canvas c, float x, float y, float w, float h, float v, int color) {
        fill(); col(0xFF3A3A3A, 200); c.drawRect(x, y, x + w, y + h, pt);
        col(color, 255); c.drawRect(x, y, x + w * clamp(v, 0, 1), y + h, pt);
        stroke(1.2f); col(INK, 255); c.drawRect(x, y, x + w, y + h, pt);
    }
    private void slantBar(Canvas c, float x, float y, float w, float h, float v, int color) {
        path.reset(); path.moveTo(x + h, y); path.lineTo(x + w + h, y); path.lineTo(x + w, y + h); path.lineTo(x, y + h); path.close();
        fill(); col(0xFF2A2A2A, 210); c.drawPath(path, pt);
        float ww = w * clamp(v, 0, 1);
        if (ww > 1) {
            Path p2 = new Path(); p2.moveTo(x + h, y); p2.lineTo(x + ww + h, y); p2.lineTo(x + ww, y + h); p2.lineTo(x, y + h); p2.close();
            col(color, 255); c.drawPath(p2, pt);
            col(0xFFFFFFFF, 70); c.drawRect(x + h, y + 1, x + ww + h * 0.6f, y + h * 0.35f, pt);
        }
        stroke(2); col(INK, 255); c.drawPath(path, pt);
    }
    private void paper(Canvas c, RectF r) {
        fill(); col(0xFF000000, 60); c.drawRoundRect(new RectF(r.left + 3, r.top + 4, r.right + 3, r.bottom + 4), 8, 8, pt);
        col(PAPER, 255); c.drawRoundRect(r, 8, 8, pt);
        stroke(2.6f); col(BROWN, 255); c.drawRoundRect(r, 8, 8, pt);
        stroke(1); col(BROWN, 90); c.drawRoundRect(new RectF(r.left + 5, r.top + 5, r.right - 5, r.bottom - 5), 5, 5, pt);
    }

    private void drawHud(Canvas c) {
        fill(); col(0xFF2B2B2B, 255); c.drawCircle(30, 30, 20, pt);
        stroke(2.5f); col(EXPY, 255); c.drawCircle(30, 30, 20, pt);
        pt.setTextAlign(Paint.Align.CENTER);
        fill(); col(0xFFFFFFFF, 255); pt.setTextSize(9); c.drawText("Lv", 30, 24, pt);
        pt.setTextSize(15); c.drawText("" + lv, 30, 40, pt);
        slantBar(c, 54, 14, 170, 14, php / maxHp(), HPG);
        slantBar(c, 54, 32, 140, 7, exp / (float) needExp(), EXPY);
        pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(10);
        outlineText(c, "HP " + (int) Math.ceil(php) + " / " + maxHp(), 70, 25, 0xFFFFFFFF);
        fill(); col(EXPY, 255); c.drawCircle(64, 54, 7, pt);
        stroke(1.5f); col(INK, 255); c.drawCircle(64, 54, 7, pt);
        pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(9); fill(); col(INK, 255); c.drawText("B", 64, 57.5f, pt);
        pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(13); outlineText(c, String.format("%,d", beli), 76, 59, 0xFFFFF2C8);
        if (questIdx >= 0) {
            int[] q = QUESTS[questIdx];
            paper(c, new RectF(10, 70, 170, 104));
            pt.setTextAlign(Paint.Align.LEFT);
            pt.setTextSize(10); fill(); col(BROWN, 255); c.drawText("퀘스트", 18, 84, pt);
            pt.setTextSize(12); col(INK, 255); c.drawText(EN[q[1]] + " 처치  " + questProg + " / " + q[2], 18, 98, pt);
        }
        float[] m = bp[B_MENU];
        fill(); col(PAPER, 255); c.drawCircle(m[0], m[1], m[2], pt);
        stroke(2.4f); col(BROWN, 255); c.drawCircle(m[0], m[1], m[2], pt);
        pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(11); fill(); col(BROWN, 255); c.drawText("스탯", m[0], m[1] + 4, pt);
        if (pts > 0) { col(DMG, 255); c.drawCircle(m[0] + 14, m[1] - 14, 5, pt); }
        if (toastT > 0) {
            float k = Math.min(1, toastT / 20f) * Math.min(1, (120 - toastT) / 10f + 0.2f);
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(toastZ);
            stroke(5); col(INK, (int) (230 * k)); c.drawText(toast, W / 2, H * 0.28f, pt);
            fill(); col(0xFFFFF2C8, (int) (255 * k)); c.drawText(toast, W / 2, H * 0.28f, pt);
        }
        if (state == DEAD) return;
        if (joyId >= 0) {
            float kx = joyBX + clamp(joyX - joyBX, -42, 42);
            stroke(2.5f); col(0xFFFFFFFF, 150); c.drawCircle(joyBX, joyBY, 44, pt);
            fill(); col(0xFFFFFFFF, 170); c.drawCircle(kx, joyBY, 20, pt);
            stroke(2); col(INK, 120); c.drawCircle(kx, joyBY, 20, pt);
        } else {
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(11); fill(); col(0xFFFFFFFF, 130);
            c.drawText("← 여기를 끌어서 이동 →", 120, H - 30, pt);
        }
        drawBtn(c, B_ATK, slot == 1 ? "검" : slot == 2 ? "열매" : "주먹", "", 0);
        drawBtn(c, B_JUMP, "점프", "", 0);
        drawBtn(c, B_DASH, "대시", "", dashCd / 45f);
        String[][] names = {{"강펀치", "연타", ""}, {"일섬", "회전베기", "비검"}, fruitSkillNames()};
        for (int k = 0; k < 3; k++) {
            boolean lockd = slot == 0 && k == 2;
            drawBtn(c, B_Z + k, lockd ? "-" : "ZXC".substring(k, k + 1), lockd ? "" : names[slot][k], CD[slot][k] > 0 ? cd[slot][k] / (float) CD[slot][k] : 0);
        }
        String[] sl = {"주먹", "검", "열매"};
        for (int i = 0; i < 3; i++) {
            float[] b = bp[B_S1 + i];
            boolean own = i == 0 || (i == 1 && hasSword) || (i == 2 && fruit != 0);
            RectF r = new RectF(b[0] - 21, b[1] - 18, b[0] + 21, b[1] + 18);
            fill(); col(slot == i ? PAPER : 0xFF2A2A2A, slot == i ? 255 : 170); c.drawRoundRect(r, 6, 6, pt);
            stroke(slot == i ? 3 : 1.5f); col(slot == i ? BROWN : 0xFFFFFFFF, own ? 255 : 90); c.drawRoundRect(r, 6, 6, pt);
            boolean fr = i == 2 && fruit != 0;
            if (fr) { fill(); col(FRUIT_COL[fruit], 255); c.drawCircle(b[0], b[1] - 4, 6, pt); stroke(1.2f); col(INK, 255); c.drawCircle(b[0], b[1] - 4, 6, pt); }
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(fr ? 9 : 11);
            fill(); col(slot == i ? BROWN : 0xFFFFFFFF, own ? 255 : 90);
            c.drawText(sl[i], b[0], b[1] + (fr ? 12 : 4), pt);
            pt.setTextSize(8); c.drawText("" + (i + 1), r.left + 6, r.top + 9, pt);
        }
        if (nearNpc >= 0) drawBtn(c, B_TALK, "대화", "", 0);
    }
    private String[] fruitSkillNames() {
        if (fruit == 1) return new String[]{"화염탄", "불기둥", "화염돌진"};
        if (fruit == 2) return new String[]{"얼음창", "얼음가시", "빙결"};
        if (fruit == 3) return new String[]{"번개화살", "낙뢰", "섬광이동"};
        return new String[]{"", "", ""};
    }
    private void drawBtn(Canvas c, int b, String label, String sub, float cdv) {
        float x = bp[b][0], y = bp[b][1], r = bp[b][2];
        boolean down = held[b];
        int accent = (b >= B_Z && b <= B_C && slot == 2 && fruit != 0) ? FRUIT_COL[fruit] : b == B_ATK ? 0xFFFFE9C0 : 0xFFFFFFFF;
        fill(); col(down ? INK : accent, down ? 220 : 175); c.drawCircle(x, y, r, pt);
        stroke(2.6f); col(INK, 230); c.drawCircle(x, y, r, pt);
        if (cdv > 0) { fill(); col(0xFF000000, 120); c.drawArc(new RectF(x - r, y - r, x + r, y + r), -90, 360 * cdv, true, pt); }
        pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(label.length() > 1 ? (r > 30 ? 15 : 11) : 16);
        fill(); col(down ? 0xFFFFFFFF : INK, 255); c.drawText(label, x, y + (sub.isEmpty() ? 5 : 3), pt);
        if (!sub.isEmpty()) { pt.setTextSize(8.5f); outlineText(c, sub, x, y + r + 10, 0xFFFFFFFF); }
    }

    // ================= 패널 =================
    private void pButton(Canvas c, RectF r, String s, int act, boolean en) {
        fill(); col(0xFF000000, 50); c.drawRoundRect(new RectF(r.left + 2, r.top + 3, r.right + 2, r.bottom + 3), 6, 6, pt);
        col(WOOD, en ? 255 : 110); c.drawRoundRect(r, 6, 6, pt);
        stroke(2); col(BROWN, en ? 255 : 110); c.drawRoundRect(r, 6, 6, pt);
        pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(13); fill(); col(0xFF2A1B0E, en ? 255 : 110);
        c.drawText(s, r.centerX(), r.centerY() + 5, pt);
        if (en) { pBtn.add(r); pAct.add(act); }
    }
    private void panelTap(float x, float y) {
        for (int i = 0; i < pBtn.size(); i++) if (pBtn.get(i).contains(x, y)) { doAct(pAct.get(i)); return; }
    }
    private void doAct(int a) {
        if (a == 900) { menu = M_NONE; return; }
        if (a == 901) { state = PLAY; respawnPlayer(); showToast(ISLAND[lastIsland], 30); return; }
        if (a == 902) { resetSave(); state = PLAY; respawnPlayer(); showToast(ISLAND[0], 30); return; }
        if (a >= 100 && a < 200) { questIdx = a - 100; questProg = 0; menu = M_NONE; showToast("퀘스트 수락!", 20); save(); return; }
        if (a == 200) { questIdx = -1; questProg = 0; save(); return; }
        if (a == 300 && beli >= SWORD_COST && !hasSword) { beli -= SWORD_COST; hasSword = true; slot = 1; showToast("카타나 획득!", 22); save(); return; }
        if (a == 400 && beli >= FRUIT_COST) {
            beli -= FRUIT_COST;
            int nf; do { nf = 1 + rng.nextInt(3); } while (nf == fruit);
            fruit = nf; slot = 2; cd[2][0] = cd[2][1] = cd[2][2] = 0;
            showToast(FRUIT_NAME[fruit] + "을(를) 먹었다!", 22); menu = M_NONE; save(); return;
        }
        if (a >= 500 && a < 504 && pts > 0) {
            pts--;
            if (a == 500) sMel++; else if (a == 501) { sDef++; php += 20; } else if (a == 502) sSwd++; else sFru++;
            save();
        }
    }

    private void drawPanels(Canvas c) {
        pBtn.clear(); pAct.clear();
        if (state == TITLE) {
            fill(); col(0xFF000000, 90); c.drawRect(0, 0, W, H, pt);
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(44);
            stroke(7); col(INK, 255); c.drawText("스틱 해적 RPG", W / 2, H * 0.3f, pt);
            fill(); col(0xFFFFF2C8, 255); c.drawText("스틱 해적 RPG", W / 2, H * 0.3f, pt);
            pt.setTextSize(13); outlineText(c, "열매를 먹고, 섬을 건너, 해군 대령을 쓰러뜨려라", W / 2, H * 0.3f + 28, 0xFFFFFFFF);
            float bw = 220;
            pButton(c, new RectF(W / 2 - bw / 2, H * 0.48f, W / 2 + bw / 2, H * 0.48f + 40), lv > 1 || beli > 0 ? "이어하기  (Lv." + lv + ")" : "출항하기", 901, true);
            pButton(c, new RectF(W / 2 - bw / 2, H * 0.48f + 52, W / 2 + bw / 2, H * 0.48f + 92), "처음부터", 902, true);
            return;
        }
        if (menu == M_NONE) return;
        fill(); col(0xFF000000, 80); c.drawRect(0, 0, W, H, pt);
        float pw = Math.min(480, W - 40), ph = 300;
        RectF r = new RectF(W / 2 - pw / 2, H / 2 - ph / 2, W / 2 + pw / 2, H / 2 + ph / 2);
        paper(c, r);
        float lx = r.left + 22, y = r.top + 34;
        pt.setTextAlign(Paint.Align.LEFT);
        if (menu == M_STATS) {
            pt.setTextSize(18); fill(); col(BROWN, 255); c.drawText("스탯", lx, y, pt);
            pt.setTextSize(12); col(INK, 255); c.drawText("남은 포인트 " + pts + "   ·   " + FRUIT_NAME[fruit] + "   ·   검: " + (hasSword ? "카타나" : "없음"), lx, y + 22, pt);
            String[] nm = {"근력 (주먹)", "체력 (HP·방어)", "검술 (검)", "열매 (열매 스킬)"};
            int[] v = {sMel, sDef, sSwd, sFru};
            for (int i = 0; i < 4; i++) {
                float yy = y + 42 + i * 42;
                pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(14); fill(); col(INK, 255);
                c.drawText(nm[i] + "   " + v[i], lx, yy + 21, pt);
                pButton(c, new RectF(r.right - 90, yy, r.right - 24, yy + 32), "+1", 500 + i, pts > 0);
            }
            pButton(c, new RectF(W / 2 - 60, r.bottom - 46, W / 2 + 60, r.bottom - 14), "닫기", 900, true);
            return;
        }
        int kind = NPC_KIND[talkNpc];
        pt.setTextSize(18); fill(); col(BROWN, 255); c.drawText(NPC_NAME[talkNpc], lx, y, pt);
        pt.setTextSize(12); col(INK, 255);
        if (kind == 0) {
            int isl = islandOf(NPC_X[talkNpc]);
            c.drawText(questIdx >= 0 ? "이미 받은 일이 있잖아. 끝내고 와." : "일거리가 있지. 할 수 있겠어?", lx, y + 22, pt);
            float yy = y + 38;
            for (int q = 0; q < QUESTS.length; q++) {
                if (QUESTS[q][0] != isl) continue;
                int[] Q = QUESTS[q];
                boolean done = (questDone & (1 << q)) != 0;
                String s = EN[Q[1]] + " " + Q[2] + "명 처치 (Lv." + Q[5] + "+)  " + Q[3] + "XP · " + Q[4] + "B" + (done ? " [완료]" : "");
                pButton(c, new RectF(lx, yy, r.right - 22, yy + 34), s, 100 + q, questIdx < 0 && lv >= Q[5] && !done);
                yy += 42;
            }
            if (questIdx >= 0) pButton(c, new RectF(lx, yy, r.right - 22, yy + 34), "지금 퀘스트 포기하기", 200, true);
        } else if (kind == 1) {
            c.drawText(hasSword ? "좋은 검이지? 잘 써." : "카타나 한 자루, " + String.format("%,d", SWORD_COST) + " 베리다.", lx, y + 22, pt);
            c.drawText("검을 들면 일섬 · 회전베기 · 비검을 쓸 수 있다.", lx, y + 42, pt);
            pButton(c, new RectF(lx, y + 64, r.right - 22, y + 104), hasSword ? "이미 가지고 있다" : "카타나 구매  (" + String.format("%,d", SWORD_COST) + " B)", 300, !hasSword && beli >= SWORD_COST);
        } else {
            c.drawText("무슨 열매가 나올지는 나도 몰라. " + String.format("%,d", FRUIT_COST) + " 베리.", lx, y + 22, pt);
            c.drawText("지금 열매: " + FRUIT_NAME[fruit] + "   (먹으면 바다에서 헤엄 못 침)", lx, y + 42, pt);
            for (int i = 1; i <= 3; i++) {
                fill(); col(FRUIT_COL[i], 255); c.drawCircle(lx + 12 + (i - 1) * 120, y + 76, 10, pt);
                stroke(1.6f); col(INK, 255); c.drawCircle(lx + 12 + (i - 1) * 120, y + 76, 10, pt);
                fill(); col(INK, 255); pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(11); c.drawText(FRUIT_NAME[i], lx + 28 + (i - 1) * 120, y + 80, pt);
            }
            pButton(c, new RectF(lx, y + 100, r.right - 22, y + 140), "열매 뽑기  (" + String.format("%,d", FRUIT_COST) + " B)", 400, beli >= FRUIT_COST);
        }
        pButton(c, new RectF(W / 2 - 60, r.bottom - 46, W / 2 + 60, r.bottom - 14), "닫기", 900, true);
    }

    // ================= 메인 렌더 =================
    private void render(Canvas c) {
        c.drawColor(Color.WHITE);
        c.save();
        c.scale(sc, sc);
        camX = lerp(camX, clamp(px - W * 0.45f, 0, Math.max(0, WORLD - W)), 0.12f);
        camY = lerp(camY, Math.min(0, py + 70) * 0.8f, 0.1f);

        c.save();
        if (shake > 0) c.translate(rnd(-shake, shake), rnd(-shake, shake));
        drawWorld(c);
        c.translate(-camX, gy - camY);
        for (int i = 0; i < NPC_X.length; i++) if (Math.abs(NPC_X[i] - camX - W / 2) < W) drawNpc(c, i);
        for (Enemy e : enemies) if (Math.abs(e.x - camX - W / 2) < W) drawEnemy(c, e);
        float pa = state == DEAD ? 0.4f : (pInv > 0 && (pInv >> 2) % 2 == 1 ? 0.45f : 1);
        drawStick(c, px, py, 1, pface, INK, pose, 1, slot == 1 ? 1 : 0, pOnG, state == DEAD ? 1.5f : 0, pa, 0);
        drawAtks(c);
        drawFx(c);
        for (float[] s : SEAS) {                       // 물 앞면 (하반신 잠김)
            if (s[1] < camX || s[0] > camX + W) continue;
            fill(); col(0xFF2F8BC9, 150); c.drawRect(s[0], 16, s[1], 40, pt);
            drawWaveLine(c, s[0], s[1], 16, 0xFFE6F6FF);
        }
        for (Txt t : texts) {
            float pop = t.l > 42 ? 1 + (t.l - 42) / 12f : 1;
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(t.z * pop);
            int a = (int) (255 * Math.min(1, t.l / 16f));
            stroke(3.4f); col(INK, a); c.drawText(t.s, t.x, t.y, pt);
            fill(); col(t.c, a); c.drawText(t.s, t.x, t.y, pt);
        }
        c.restore();

        if (state != TITLE) drawHud(c);
        drawPanels(c);
        c.restore();
    }
}
