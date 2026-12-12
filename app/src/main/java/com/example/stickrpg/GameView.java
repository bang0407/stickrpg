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
 * 스틱 해적 RPG (킹피스풍) — 엔진 없이 SurfaceView + Canvas
 * 섬 7개 + 넓은 바다(배 항해, 바다괴물), 반복 퀘스트, 레벨/스탯,
 * 격투 스타일 4 · 검 3 · 열매 10 · 무장색/견문색 패기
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

    private static final float G = 0.5f, DECK = 4;
    private static final int INK = 0xFF1B1B1B, PAPER = 0xFFF3E6C8, WOOD = 0xFFC08A4E, BROWN = 0xFF5E3F22,
            HPG = 0xFF58C35A, ENB = 0xFF4AA3FF, EXPY = 0xFFF2C230, DMG = 0xFFE8432E;
    private static final int MAX_LV = 250;

    // ================= 섬 =================
    private static final String[] ISL = {"시작의 마을", "정글 섬", "사막 섬", "설원 섬", "해군 기지", "하늘 섬", "대해적 요새"};
    private static final int[] ISL_LV = {1, 12, 28, 48, 72, 105, 160};
    private static final float ISL_W = 900, ISL_STEP = 1600, WORLD = ISL_STEP * 6 + ISL_W;
    private static final int[][] SKY = {{0xFF6EC1EE, 0xFFE3F5FF}, {0xFF5DB8D8, 0xFFD9F2E6}, {0xFFE9AE5A, 0xFFFCE8C0}, {0xFFA9C6DA, 0xFFF0F6FA},
            {0xFF5F9FD6, 0xFFDCEBF7}, {0xFF8FD0FF, 0xFFFFFFFF}, {0xFF4A2632, 0xFFD88A5A}};
    private static final int[] GRASS = {0xFF7CC86A, 0xFF4FA650, 0xFFE6CB86, 0xFFF4F8FB, 0xFF8FB86B, 0xFFFFFFFF, 0xFF5A4A4A};
    private static final int[] DIRT = {0xFFC9965A, 0xFFA8794A, 0xFFD8B26E, 0xFFAFB8C2, 0xFFB7A48A, 0xFFD6E8F7, 0xFF3A2E2E};
    private static float islX0(int i) { return i * ISL_STEP; }
    private static float islX1(int i) { return i * ISL_STEP + ISL_W; }
    private static int islAt(float x) { for (int i = 0; i < 7; i++) if (x >= islX0(i) && x <= islX1(i)) return i; return -1; }
    private static boolean inSea(float x) { return islAt(x) < 0; }
    private static int seaAt(float x) { return inSea(x) ? (int) (x / ISL_STEP) : -1; }   // 바다 i = 섬 i 와 i+1 사이
    private static int nearIsl(float x) { return clampI(Math.round((x - ISL_W / 2) / ISL_STEP), 0, 6); }
    private static int clampI(int v, int a, int b) { return v < a ? a : v > b ? b : v; }

    // ================= 원소 / 열매 =================
    // 0 없음, 1 불꽃, 2 얼음, 3 번개, 4 모래, 5 어둠, 6 빛, 7 마그마, 8 폭탄, 9 중력, 10 연기, 11 물(격투)
    private static final int[] ECOL = {0xFFFFFFFF, 0xFFFF6A1F, 0xFF7FD3FF, 0xFFFFE04A, 0xFFD9B36A, 0xFF6A2A8A, 0xFFFFF4A0,
            0xFFD8321C, 0xFF555555, 0xFF8A4FD8, 0xFFA8A8A8, 0xFF3FA0FF};
    private static final String[] FRUIT = {"없음", "불꽃 열매", "얼음 열매", "번개 열매", "모래 열매", "어둠 열매", "빛 열매", "마그마 열매", "폭탄 열매", "중력 열매", "연기 열매"};
    private static final int[] RARITY = {0, 1, 1, 1, 0, 2, 2, 2, 0, 2, 0};
    private static final String[] RAR_NAME = {"일반", "희귀", "전설"};
    private static final int[] RAR_COL = {0xFFDDDDDD, 0xFF6FC3FF, 0xFFFFC23A};
    // 스킬 템플릿
    private static final int P_PROJ = 0, P_MULTI = 1, P_PILLAR = 2, P_LINE = 3, P_BURST = 4, P_DASH = 5, P_SKY = 6, P_BEAM = 7, P_PULL = 8, P_TP = 9,
            P_PUNCH = 10, P_RAPID = 11, P_SWDASH = 12, P_SPIN = 13, P_WAVE = 14;
    // {템플릿, 배율x10, 쿨타임}
    private static final int[][][] FS = {
            {{0, 0, 0}, {0, 0, 0}, {0, 0, 0}},
            {{P_PROJ, 14, 150}, {P_PILLAR, 7, 360}, {P_DASH, 8, 520}},
            {{P_PROJ, 13, 170}, {P_LINE, 9, 360}, {P_BURST, 16, 600}},
            {{P_PROJ, 11, 120}, {P_SKY, 18, 420}, {P_TP, 22, 420}},
            {{P_MULTI, 8, 160}, {P_LINE, 8, 330}, {P_BURST, 13, 520}},
            {{P_PULL, 6, 420}, {P_PROJ, 15, 180}, {P_BURST, 18, 600}},
            {{P_BEAM, 16, 200}, {P_MULTI, 10, 240}, {P_TP, 20, 380}},
            {{P_PROJ, 18, 200}, {P_PILLAR, 10, 400}, {P_SKY, 22, 560}},
            {{P_MULTI, 11, 180}, {P_BURST, 17, 420}, {P_DASH, 10, 520}},
            {{P_SKY, 20, 450}, {P_PULL, 7, 420}, {P_BURST, 17, 560}},
            {{P_PROJ, 10, 140}, {P_BURST, 12, 400}, {P_DASH, 9, 460}}};
    private static final String[][] FS_NAME = {{"", "", ""}, {"화염탄", "불기둥", "화염돌진"}, {"얼음창", "얼음가시", "빙결"}, {"번개화살", "낙뢰", "섬광이동"},
            {"모래탄", "모래가시", "모래폭풍"}, {"블랙홀", "어둠탄", "어둠폭발"}, {"광선", "빛의 화살", "빛의 이동"}, {"용암탄", "용암기둥", "운석"},
            {"폭탄 투척", "대폭발", "자폭 돌진"}, {"중력 낙하", "중력장", "중력 파동"}, {"연막탄", "연기 폭발", "연기 돌진"}};
    // 격투 스타일
    private static final String[] STYLE = {"기본 격투", "화염각", "수격권", "전격권"};
    private static final int[] STYLE_LV = {1, 30, 70, 110}, STYLE_COST = {0, 25000, 80000, 200000}, STYLE_ELEM = {0, 1, 11, 3};
    private static final int[][][] ST = {
            {{P_PUNCH, 26, 180}, {P_RAPID, 6, 300}, {P_DASH, 15, 300}},
            {{P_PROJ, 13, 160}, {P_BURST, 13, 360}, {P_DASH, 14, 420}},
            {{P_PROJ, 13, 160}, {P_LINE, 10, 360}, {P_PILLAR, 9, 420}},
            {{P_PROJ, 11, 120}, {P_BURST, 14, 380}, {P_TP, 18, 400}}};
    private static final String[][] ST_NAME = {{"강펀치", "연타", "어깨태클"}, {"화염 발차기", "회전 발차기", "불꽃 돌진"}, {"물방울탄", "해일", "물기둥"}, {"전격 잽", "방전", "전광석화"}};
    // 검
    private static final String[] SWORD = {"카타나", "참마도", "흑도"};
    private static final int[] SWORD_LV = {1, 35, 120}, SWORD_COST = {1500, 40000, 300000};
    private static final float[] SWORD_MUL = {1f, 1.35f, 1.8f};
    private static final int[] SWORD_COL = {0xFFE8EEF4, 0xFFCFCFCF, 0xFF6A2A8A}, SLASH_COL = {0xFFFFFFFF, 0xFFEDEDED, 0xFFC9A0E8};
    private static final int[][] SW_SK = {{P_SWDASH, 18, 240}, {P_SPIN, 9, 360}, {P_WAVE, 20, 420}};
    private static final String[] SW_NAME = {"일섬", "회전베기", "비검"};

    private static final int TITLE = 0, PLAY = 1, DEAD = 2;
    private static final int M_NONE = 0, M_TALK = 1, M_STATS = 2, M_FRUIT = 3;
    private int state = TITLE, menu = M_NONE, talkNpc = -1, pickFruit;

    // ================= 저장 =================
    private int lv, exp, beli, pts, sMel, sDef, sSwd, sFru, fruit, swordOwn, sword, styleOwn, style, questIdx = -1, questProg, lastIsland;
    private boolean hasHaki, hasObs;

    // ================= 입력 =================
    private static class Ev { final int type, id; final float x, y; Ev(int t, int i, float x, float y) { type = t; id = i; this.x = x; this.y = y; } }
    private final ArrayList<Ev> evs = new ArrayList<>();
    private static final int B_ATK = 0, B_JUMP = 1, B_DASH = 2, B_Z = 3, B_X = 4, B_C = 5, B_S1 = 6, B_S2 = 7, B_S3 = 8,
            B_TALK = 9, B_MENU = 10, B_BOAT = 11, B_HAKI = 12, NB = 13;
    private final float[][] bp = new float[NB][3];
    private final boolean[] held = new boolean[NB], edge = new boolean[NB];
    private final int[] ptr = new int[NB];
    private int joyId = -1;
    private float joyBX, joyBY, joyX, joyY;
    private final ArrayList<RectF> pBtn = new ArrayList<>();
    private final ArrayList<Integer> pAct = new ArrayList<>();

    // ================= 플레이어 =================
    private float px, py, pvx, pvy, php, en, pWalk;
    private int pface = 1, pT, pHurt, pInv, dashT, dashCd, slot, atkT, atkMax, comboStep, comboWin, atkDelay;
    private boolean pOnG = true, airJumped, atkHit, hakiOn, onBoat;
    private int castT, castMax, castTpl, castElem, castFire, rapidT, spinT, skDashT, skDashElem, waterTick;
    private float castDmg, skDashSpd, skDashDmg;
    private float boatX = -1, boatVx;
    private final int[][] cd = new int[3][3];
    private float[] pose;
    private int deadT, nearNpc = -1, seaTimer = 600;

    private static final int LT = 0, LK = 1, RT = 2, RK = 3, BUA = 4, BFA = 5, FUA = 6, FFA = 7, LEAN = 8, WA = 9;

    // ================= 적 =================
    // 0~6 섬 졸개, 7~13 섬 보스, 14 바다괴물
    private static final String[] EN = {"산적", "정글 해적", "사막 도적", "설원 전사", "해군 병사", "하늘 전사", "해적 간부",
            "산적 두목", "정글 대장", "모래왕", "설원 장군", "해군 대령", "천둥 사제", "대해적", "바다괴물"};
    private static final int[] ELV = {1, 12, 28, 48, 72, 105, 160, 8, 22, 40, 65, 95, 145, 200, 0};
    private static final int[] EBEH = {0, 0, 0, 0, 1, 5, 0, 2, 2, 3, 2, 3, 3, 3, 4};   // 0 근접, 1 총, 2 강타보스, 3 복합보스, 4 바다괴물, 5 마법
    private static final int[] EHAT = {2, 3, 9, 10, 4, 11, 3, 5, 12, 9, 10, 6, 11, 13, 0};
    private static final int[] EWEP = {2, 1, 1, 4, 3, 0, 1, 4, 4, 1, 4, 5, 0, 5, 0};
    private static final int[] ECOLR = {0xFF3A2E28, INK, 0xFF5A3A1A, 0xFF2A3A4A, 0xFF22324A, 0xFF3A4A6A, 0xFF1A1A1A,
            0xFF4A2E1A, 0xFF2E4A1E, 0xFF6A4A1A, 0xFF2A3A4A, INK, 0xFF3A3A6A, 0xFF2A0A0A, 0xFF1E4A4A};
    private static final float[] ESPD = {1.3f, 1.7f, 1.8f, 1.5f, 1.4f, 1.6f, 2.1f, 1.2f, 1.4f, 1.7f, 1.3f, 2f, 1.5f, 2.2f, 1.5f};
    private static final float[] ES = {1, 1, 1, 1.1f, 1, 1, 1.05f, 1.5f, 1.55f, 1.45f, 1.6f, 1.4f, 1.45f, 1.6f, 1.9f};
    private static boolean isBoss(int t) { return t >= 7 && t <= 13; }

    private static class Enemy {
        int type, lv, face = -1, hp, max, atk, wind, windMax, cool, stun, freeze, burn, burnT, burnDmg, slow, flash, act, actT, atkCount, dt, wanderT, life;
        float x, y, vx, vy, homeX, minX, maxX, walk, s, wdir, rise;
        boolean dead, aggro, gone;
    }
    private static class Spawn { int type, timer; float x, minX, maxX; Enemy e; }
    private final ArrayList<Spawn> spawns = new ArrayList<>();
    private final ArrayList<Enemy> enemies = new ArrayList<>();

    // ================= NPC =================
    // {섬, 위치, 종류, 값} 종류: 0 퀘스트, 1 검 상인, 2 열매 상인, 3 무장색 스승, 4 격투 스승, 5 견문색 스승
    private static final int[][] NPCS = {
            {0, 60, 2, 0}, {0, 200, 0, 0}, {0, 340, 1, 0},
            {1, 90, 0, 0}, {1, 240, 3, 0},
            {2, 90, 0, 0}, {2, 230, 4, 1}, {2, 370, 1, 1},
            {3, 90, 0, 0}, {3, 240, 5, 0},
            {4, 90, 0, 0}, {4, 230, 4, 2}, {4, 370, 2, 1},
            {5, 90, 0, 0}, {5, 230, 4, 3}, {5, 370, 1, 2},
            {6, 90, 0, 0}};
    private static float npcX(int i) { return islX0(NPCS[i][0]) + NPCS[i][1]; }
    private String npcName(int i) {
        switch (NPCS[i][2]) {
            case 0: return "퀘스트 선원";
            case 1: return "검 상인";
            case 2: return NPCS[i][3] == 0 ? "열매 상인" : "고급 열매 상인";
            case 3: return "무장색 스승";
            case 4: return STYLE[NPCS[i][3]] + " 스승";
            default: return "견문색 스승";
        }
    }
    private static final int HAKI_LV = 25, HAKI_COST = 15000, OBS_LV = 55, OBS_COST = 50000;
    private static final int[] GACHA_COST = {5000, 60000};

    // ================= 공격 =================
    private static class Atk {
        float x, y, w, h, vx, vy, kbx, kby, ox, oy, dmg;
        int life, elem, stun, freeze, tick, tickT, kind, delay, age, face;
        boolean fromP, follow, pierce, proj;
        final HashSet<Object> hit = new HashSet<>();
    }
    private final ArrayList<Atk> atks = new ArrayList<>();

    // ================= 월드 열매 =================
    private static class WFruit { float x; int type, t; }
    private final ArrayList<WFruit> wfruits = new ArrayList<>();
    private int fruitSpawnT = 3600;

    // ================= 이펙트 =================
    private static final int F_SPARK = 0, F_RING = 1, F_SLASH = 2, F_FIRE = 3, F_SHARD = 4, F_BOLT = 5, F_PUFF = 6, F_SPEED = 7, F_STAR = 8, F_BEAM = 9, F_SNOW = 10;
    private static class Fx { int kind, c, face; float x, y, vx, vy, life, max, size, rot, x2, y2; float[] pts; }
    private static class Txt { float x, y, l; String s; int c; float z; }
    private final ArrayList<Fx> fx = new ArrayList<>();
    private final ArrayList<Txt> texts = new ArrayList<>();
    private String toast = ""; private int toastT; private float toastZ = 30;
    private float shake, camX, camY; private int hitStop, tick;
    private final float[][] clouds = new float[8][3];

    // ======================================================
    public GameView(Context ctx) {
        super(ctx);
        holder = getHolder();
        holder.addCallback(this);
        setFocusable(true);
        sp = ctx.getSharedPreferences("stickpiece", Context.MODE_PRIVATE);
        load();
        for (int i = 0; i < NB; i++) ptr[i] = -1;
        for (int i = 0; i < 7; i++) {
            float x0 = islX0(i);
            for (int k = 0; k < 5; k++) addSpawn(i, x0 + 470 + k * 75, x0 + 400, islX1(i) - 120);
            addSpawn(7 + i, x0 + 830, x0 + 420, islX1(i) - 10);
        }
        for (float[] c : clouds) { c[0] = rnd(0, 1800); c[1] = rnd(20, 120); c[2] = rnd(0.6f, 1.3f); }
        pt.setStrokeCap(Paint.Cap.ROUND);
        pt.setStrokeJoin(Paint.Join.ROUND);
        pt.setFakeBoldText(true);
        respawnPlayer();
        pose = poseP();
    }
    private void addSpawn(int type, float x, float mn, float mx) { Spawn s = new Spawn(); s.type = type; s.x = x; s.minX = mn; s.maxX = mx; spawns.add(s); }

    // ================= 유틸 =================
    private static float clamp(float v, float a, float b) { return v < a ? a : v > b ? b : v; }
    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    private static float ease(float t) { float u = 1 - t; return 1 - u * u * u; }
    private static float sin(float a) { return (float) Math.sin(a); }
    private static float cos(float a) { return (float) Math.cos(a); }
    private float rnd(float a, float b) { return a + rng.nextFloat() * (b - a); }
    private static float[] seg(float x, float y, float a, float l) { return new float[]{x + sin(a) * l, y + cos(a) * l}; }
    private void col(int c, int a) { pt.setColor(c); pt.setAlpha(a); }
    private void stroke(float w) { pt.setStyle(Paint.Style.STROKE); pt.setStrokeWidth(w); }
    private void fill() { pt.setStyle(Paint.Style.FILL); }
    private static int lerpColor(int a, int b, float t) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return 0xFF000000 | ((int) (ar + (br - ar) * t) << 16) | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }
    private static String fmt(int v) { return String.format("%,d", v); }

    // ================= 저장 =================
    private void load() {
        lv = sp.getInt("lv", 1); exp = sp.getInt("exp", 0); beli = sp.getInt("beli", 0); pts = sp.getInt("pts", 0);
        sMel = sp.getInt("mel", 0); sDef = sp.getInt("def", 0); sSwd = sp.getInt("swd", 0); sFru = sp.getInt("fru", 0);
        fruit = sp.getInt("fruit", 0); swordOwn = sp.getInt("swo", 0); sword = sp.getInt("sw", 0);
        styleOwn = sp.getInt("sto", 1); style = sp.getInt("st", 0);
        hasHaki = sp.getBoolean("haki", false); hasObs = sp.getBoolean("obs", false);
        questIdx = sp.getInt("q", -1); questProg = sp.getInt("qp", 0); lastIsland = sp.getInt("isl", 0);
    }
    public void save() {
        sp.edit().putInt("lv", lv).putInt("exp", exp).putInt("beli", beli).putInt("pts", pts)
                .putInt("mel", sMel).putInt("def", sDef).putInt("swd", sSwd).putInt("fru", sFru)
                .putInt("fruit", fruit).putInt("swo", swordOwn).putInt("sw", sword).putInt("sto", styleOwn).putInt("st", style)
                .putBoolean("haki", hasHaki).putBoolean("obs", hasObs)
                .putInt("q", questIdx).putInt("qp", questProg).putInt("isl", lastIsland).apply();
    }
    private void resetSave() {
        lv = 1; exp = 0; beli = 0; pts = 0; sMel = sDef = sSwd = sFru = 0; fruit = 0; swordOwn = 0; sword = 0; styleOwn = 1; style = 0;
        hasHaki = hasObs = false; hakiOn = false; questIdx = -1; questProg = 0; lastIsland = 0; slot = 0; save();
    }
    private int maxHp() { return 100 + sDef * 12 + lv * 5; }
    private float maxEn() { return 100 + lv * 0.8f; }
    private int needExp() { return 60 + lv * lv * 2 + lv * 20; }
    private float hakiMul() { return hakiOn ? 1.3f : 1f; }
    private float fistDmg() { return (5 + sMel * 1.4f + lv * 0.5f) * hakiMul(); }
    private float swordDmg() { return (8 + sSwd * 1.5f + lv * 0.5f) * SWORD_MUL[sword] * hakiMul(); }
    private float fruitDmg() { return (8 + sFru * 1.6f + lv * 0.6f) * (1 + RARITY[fruit] * 0.12f); }
    private boolean ownSword() { return swordOwn != 0; }

    // ================= Surface / 루프 =================
    @Override public void surfaceCreated(SurfaceHolder h) { running = true; thread = new Thread(this); thread.start(); }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) { sc = hh / 400f; W = w / sc; H = 400; gy = H * 0.7f; }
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
        set3(B_ATK, W - 72, H - 78, 40); set3(B_JUMP, W - 162, H - 44, 27); set3(B_DASH, W - 230, H - 38, 22);
        set3(B_Z, W - 172, H - 118, 25); set3(B_X, W - 128, H - 172, 25); set3(B_C, W - 60, H - 178, 25);
        for (int i = 0; i < 3; i++) set3(B_S1 + i, W / 2 + (i - 1) * 50, H - 28, 21);
        set3(B_TALK, W - 262, H - 104, 26); set3(B_BOAT, W - 262, H - 104, 26);
        set3(B_HAKI, W - 228, H - 166, 21); set3(B_MENU, W - 34, 30, 20);
    }
    private void set3(int b, float x, float y, float r) { bp[b][0] = x; bp[b][1] = y; bp[b][2] = r; }
    private boolean canBoat() {
        if (onBoat || state != PLAY) return false;
        if (inSea(px)) return true;
        int i = islAt(px);
        return pOnG && i >= 0 && (px - islX0(i) < 70 && i > 0 || islX1(i) - px < 70 && i < 6);
    }
    private boolean btnVisible(int b) {
        if (b == B_TALK) return nearNpc >= 0;
        if (b == B_BOAT) return nearNpc < 0 && canBoat();
        if (b == B_HAKI) return hasHaki;
        return true;
    }
    private int hitBtn(float x, float y) {
        for (int b = 0; b < NB; b++) {
            if (!btnVisible(b)) continue;
            float r = bp[b][2] + 7;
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
        for (float[] c : clouds) { c[0] += 0.08f * c[2]; if (c[0] > 1900) c[0] = -200; }
        if (state == PLAY && menu == M_NONE) {
            if (hitStop > 0) hitStop--;
            else {
                upPlayer();
                upSpawns();
                upSea();
                upWorldFruit();
                for (int i = 0; i < enemies.size(); i++) upEnemy(enemies.get(i));
                upAtks();
            }
        } else if (state == DEAD) {
            if (--deadT <= 0) { respawnPlayer(); state = PLAY; }
        }
        if (islAt(px) == 3 && tick % 3 == 0) addFx(F_SNOW, camX + rnd(-20, W + 40), camY - gy - 10, rnd(-0.6f, -0.1f), rnd(0.8f, 1.6f), 400, rnd(1.5f, 3), 0xFFFFFFFF);
        upFx();
        pose = poseP();
        for (int i = 0; i < NB; i++) edge[i] = false;
    }

    private void respawnPlayer() {
        px = islX0(lastIsland) + 150; py = 0; pvx = pvy = 0; php = maxHp(); en = maxEn(); pInv = 90; pHurt = 0;
        atkT = castT = rapidT = spinT = skDashT = dashT = 0; onBoat = false; hakiOn = false;
        atks.clear();
    }

    // ================= 플레이어 =================
    private boolean busy() { return atkT > 0 || castT > 0 || rapidT > 0 || spinT > 0 || skDashT > 0; }

    private void upPlayer() {
        pT++;
        if (pInv > 0) pInv--;
        if (dashCd > 0) dashCd--;
        if (comboWin > 0) comboWin--;
        if (atkDelay > 0) atkDelay--;
        for (int[] r : cd) for (int k = 0; k < 3; k++) if (r[k] > 0) r[k]--;
        if (hakiOn) { en -= 0.12f; if (en <= 0) { en = 0; hakiOn = false; showToast("기력이 바닥났다", 16); } }
        else en = Math.min(maxEn(), en + 0.22f);
        if (slot == 1 && !ownSword()) slot = 0;
        if (slot == 2 && fruit == 0) slot = 0;

        float jx = joyAxis();
        float prevPy = py;
        boolean water = !onBoat && inSea(px) && py >= 19;

        // ----- 이동 -----
        if (pHurt > 0) pHurt--;
        else if (dashT > 0) {
            dashT--; pvx = pface * 11; pvy = 0;
            if (dashT % 2 == 0) addFx(F_SPEED, px - pface * 20, py - rnd(15, 50), 0, 0, 10, 0, INK);
        } else if (skDashT > 0) {
            skDashT--; pvx = pface * skDashSpd; pvy = 0;
            if (skDashElem == 0) addFx(F_SPEED, px - pface * 10, py - rnd(15, 50), 0, 0, 10, 0, 0xFF9DB8E8);
            else elemPuff(px - pface * 8, py - rnd(10, 50), skDashElem, 2);
            if (skDashT == 0 && (skDashElem == 1 || skDashElem == 8 || skDashElem == 7)) explode(px + pface * 30, py - 30, skDashElem, skDashDmg * 2.2f);
        } else if (onBoat) {
            float tv = jx * 7.5f * (busy() ? 0.5f : 1);
            pvx += (tv - pvx) * 0.04f;
            if (Math.abs(jx) > 0.2f && !busy()) pface = jx > 0 ? 1 : -1;
        } else {
            float tv = jx * 3.6f * (water ? 0.55f : 1f) * (busy() ? 0.25f : 1f);
            pvx += (tv - pvx) * 0.3f;
            if (Math.abs(jx) > 0.2f && !busy()) pface = jx > 0 ? 1 : -1;
        }

        if (edge[B_JUMP] && pHurt <= 0) {
            if (onBoat) { onBoat = false; pvy = -10.5f; puffs(px, py, 3); }
            else if (pOnG || water) { pvy = -10.5f; pOnG = false; puffs(px, py, 4); }
            else if (!airJumped) { airJumped = true; pvy = -9f; addFx(F_RING, px, py, 0, 0, 14, 10, 0xFFFFFFFF); }
        }
        if (edge[B_DASH] && dashCd <= 0 && pHurt <= 0 && !busy() && !onBoat) { dashT = 9; dashCd = 45; pInv = Math.max(pInv, 9); }
        if (edge[B_BOAT] && canBoat()) summonBoat();
        if (edge[B_HAKI] && hasHaki) { hakiOn = !hakiOn; if (hakiOn) { addFx(F_RING, px, py - 36, 0, 0, 16, 40, 0xFF7A3AA8); showToast("무장색 패기!", 18); } }

        // ----- 위치 적분 -----
        if (onBoat) {
            px = clamp(px + pvx, 15, WORLD - 15);
            py = DECK + sin(tick * 0.08f) * 1.2f; pvy = 0; pOnG = true; airJumped = false;
            if (!inSea(px)) {                       // 육지에 닿으면 내림
                onBoat = false; py = 0;
                int s = seaAt(px - pface * 40);
                boatX = s >= 0 ? clamp(px - pface * 40, islX1(s) + 30, islX0(s + 1) - 30) : -1;
                pvx *= 0.3f;
            } else boatX = px;
        } else {
            boolean fly = dashT > 0 || skDashT > 0;
            if (!fly) pvy += G;
            if (spinT > 0 && pvy > 1) pvy = 1;
            px = clamp(px + pvx, 15, WORLD - 15);
            py += pvy;
            float g = inSea(px) ? 20 : 0;
            if (boatX >= 0 && inSea(px) && Math.abs(px - boatX) < 30 && pvy >= 0 && prevPy <= DECK + 2 && py >= DECK - 2) {
                onBoat = true; py = DECK; pvy = 0; pOnG = true; airJumped = false;
            } else if (py >= g) { py = g; pvy = 0; pOnG = true; airJumped = false; } else pOnG = false;
            if (py < -330) { py = -330; pvy = Math.max(pvy, 0); }
        }
        if (pOnG && Math.abs(pvx) > 0.5f && !onBoat) pWalk += Math.abs(pvx) * 0.085f;
        if (!onBoat && boatX >= 0) boatVx *= 0.9f;

        // 바다: 열매 능력자는 헤엄 못 침
        water = !onBoat && inSea(px) && py >= 19;
        if (water && fruit != 0) {
            waterTick++;
            if (waterTick == 1) showToast("열매 능력자는 헤엄칠 수 없다! 배를 불러!", 16);
            if (waterTick % 30 == 0) hurtPlayer(Math.max(1, maxHp() / 25), 0, true);
        } else waterTick = 0;
        if ((water || onBoat) && pT % 6 == 0 && Math.abs(pvx) > 0.8f) addFx(F_PUFF, px - pface * (onBoat ? 34 : 4), 16, -pvx * 0.2f, -0.5f, 18, onBoat ? 6 : 4, 0xFFFFFFFF);

        int isl = islAt(px);
        if (isl >= 0 && isl != lastIsland) {
            lastIsland = isl; save();
            showToast(ISL[isl] + "  (Lv." + ISL_LV[isl] + "+)", 28);
        }

        nearNpc = -1;
        for (int i = 0; i < NPCS.length; i++) if (Math.abs(px - npcX(i)) < 44 && py > -30) nearNpc = i;

        if (edge[B_S1]) slot = 0;
        if (edge[B_S2]) { if (ownSword()) slot = 1; else showToast("검이 없다 — 검 상인을 찾아가자", 16); }
        if (edge[B_S3]) { if (fruit != 0) slot = 2; else showToast("열매가 없다 — 열매 상인이나 섬에 떨어진 열매를 찾자", 15); }

        if (held[B_ATK] && !busy() && pHurt <= 0 && dashT <= 0 && atkDelay <= 0) startM1();
        if (atkT > 0) updM1();
        if (!busy() && pHurt <= 0 && dashT <= 0) {
            if (edge[B_Z]) useSkill(0); else if (edge[B_X]) useSkill(1); else if (edge[B_C]) useSkill(2);
        }
        updSkills();

        if (edge[B_TALK] && nearNpc >= 0) { menu = M_TALK; talkNpc = nearNpc; clearHeld(); }
        if (edge[B_MENU]) { menu = M_STATS; clearHeld(); }
    }

    private void summonBoat() {
        if (inSea(px)) boatX = px;
        else {
            int i = islAt(px);
            boatX = px - islX0(i) < 70 ? islX0(i) - 50 : islX1(i) + 50;
        }
        px = boatX; py = DECK; pvx = 0; pvy = 0; onBoat = true;
        puffs(boatX, 16, 8);
        showToast("배 출항!", 20);
    }

    // ----- 평타 -----
    private int m1Steps() { return slot == 1 ? 3 : 4; }
    private void startM1() {
        comboStep = comboWin > 0 ? (comboStep + 1) % m1Steps() : 0;
        atkMax = atkT = (slot == 1 ? 17 : 13) + (comboStep == m1Steps() - 1 ? 5 : 0);
        atkHit = false;
        if (!onBoat) pvx += pface * 1.6f;
    }
    private void updM1() {
        atkT--;
        float pr = 1 - atkT / (float) atkMax;
        boolean last = comboStep == m1Steps() - 1;
        if (!atkHit && pr >= 0.35f) {
            atkHit = true;
            Atk a;
            if (slot == 1) {
                a = hitbox(42, -36, 74, 52, swordDmg(), 1);
                addSlash(px + pface * 30, py - 36, comboStep == 1 ? -0.9f : comboStep == 0 ? 0.9f : 0, 44, hakiOn ? 0xFF8A5AB8 : SLASH_COL[sword]);
            } else if (slot == 2) {
                a = hitbox(30, -36, 44, 38, fruitDmg() * 0.7f, 1);
                a.elem = fruit; elemPuff(px + pface * 34, py - 36, fruit, 5);
            } else {
                a = hitbox(30, -36, style == 1 ? 50 : 42, 38, fistDmg(), 1);
                int el = STYLE_ELEM[style];
                if (el > 0) { a.elem = el; elemPuff(px + pface * 34, py - 36, el, 4); }
                if (hakiOn) addFx(F_STAR, px + pface * 34, py - 36, 0, 0, 6, 9, 0xFF7A3AA8);
            }
            a.kbx = pface * (last ? 7 : 2.2f);
            a.kby = last ? -5 : 0;
            a.stun = last ? 26 : 16;
        }
        if (atkT == 0) { comboWin = last ? 0 : 20; if (last) atkDelay = 14; }
    }

    private Atk hitbox(float ox, float oy, float w, float h, float dmg, int life) {
        Atk a = new Atk();
        a.fromP = true; a.x = px + ox * pface; a.y = py + oy; a.ox = ox; a.oy = oy; a.w = w; a.h = h; a.dmg = dmg; a.life = life; a.face = pface; a.stun = 16;
        atks.add(a);
        return a;
    }
    private Atk proj(float x, float y, float vx, float vy, float w, float h, float dmg, int kind, int life, boolean fromP) {
        Atk a = new Atk();
        a.fromP = fromP; a.proj = true; a.x = x; a.y = y; a.vx = vx; a.vy = vy; a.w = w; a.h = h; a.dmg = dmg; a.kind = kind; a.life = life;
        a.face = vx >= 0 ? 1 : -1; a.stun = 14; a.kbx = a.face * 3;
        atks.add(a);
        return a;
    }

    // ----- 스킬 -----
    private int[] skillDef(int k) { return slot == 0 ? ST[style][k] : slot == 1 ? SW_SK[k] : FS[fruit][k]; }
    private String skillName(int k) { return slot == 0 ? ST_NAME[style][k] : slot == 1 ? SW_NAME[k] : FS_NAME[fruit][k]; }
    private void useSkill(int k) {
        if (cd[slot][k] > 0) return;
        int cost = 10 + k * 10;
        if (en < cost) { showToast("기력이 부족하다", 16); return; }
        int[] d = skillDef(k);
        int elem = slot == 0 ? STYLE_ELEM[style] : slot == 1 ? 0 : fruit;
        float base = slot == 0 ? fistDmg() : slot == 1 ? swordDmg() : fruitDmg();
        float dmg = base * d[1] / 10f;
        en -= cost; cd[slot][k] = d[2];
        switch (d[0]) {
            case P_RAPID: rapidT = 40; break;
            case P_SPIN: {
                spinT = 32;
                Atk a = hitbox(0, -36, 130, 70, dmg, 32);
                a.follow = true; a.tick = 8; a.kby = -2; a.stun = 18;
                break;
            }
            case P_SWDASH: startDash(dmg, 0, 15, 10, 60); break;
            case P_DASH: startDash(dmg, elem, 10, 15, 52); break;
            case P_TP: startCast(d[0], elem, dmg, 10, 5); break;
            default: startCast(d[0], elem, dmg, k == 2 ? 26 : 20, k == 2 ? 12 : 9);
        }
    }
    private void startDash(float dmg, int elem, float spd, int dur, float w) {
        skDashT = dur; skDashSpd = spd; skDashElem = elem; skDashDmg = dmg;
        Atk a = hitbox(18, -34, w, 52, dmg, dur);
        a.follow = true; a.elem = elem; a.tick = elem == 0 ? 0 : 5; a.kbx = pface * 4; a.kby = -3; a.stun = 22;
        applyElem(a);
        pInv = Math.max(pInv, dur + 2);
    }
    private void startCast(int tpl, int elem, float dmg, int dur, int fireAt) { castTpl = tpl; castElem = elem; castDmg = dmg; castT = castMax = dur; castFire = fireAt; }
    private void applyElem(Atk a) {
        if (a.elem == 2) a.freeze = 70;
        if (a.elem == 3 || a.elem == 10) a.stun = Math.max(a.stun, 34);
        if (a.elem == 11) { a.kbx = a.face * 8; a.kby = -3; }
        if (a.elem == 4) a.stun = Math.max(a.stun, 20);
    }

    private void updSkills() {
        if (castT > 0) { castT--; if (castT == castFire) doCast(castTpl, castElem, castDmg); }
        if (rapidT > 0) {
            rapidT--;
            if (rapidT % 5 == 0) {
                Atk a = hitbox(32, -38 + rnd(-8, 8), 46, 34, fistDmg() * 0.55f, 1);
                a.stun = 12; a.kbx = pface * 0.8f;
                addFx(F_STAR, px + pface * rnd(28, 40), py - rnd(28, 46), 0, 0, 6, rnd(7, 11), hakiOn ? 0xFF7A3AA8 : 0xFFFFFFFF);
                if (rapidT == 0) { a.kbx = pface * 7; a.kby = -4; a.stun = 26; }
            }
        }
        if (spinT > 0) { spinT--; if (spinT % 6 == 0) addSlash(px, py - 36, spinT * 0.6f, 50, hakiOn ? 0xFF8A5AB8 : SLASH_COL[sword]); }
    }

    private void doCast(int tpl, int el, float dmg) {
        float hx = px + pface * 28, hy = py - 38;
        switch (tpl) {
            case P_PUNCH: {
                Atk a = hitbox(38, -36, 66, 54, dmg, 1);
                a.kbx = pface * 10; a.kby = -4; a.stun = 34;
                addFx(F_RING, hx + pface * 14, hy, 0, 0, 16, 26, hakiOn ? 0xFF7A3AA8 : 0xFFFFFFFF);
                for (int i = 0; i < 8; i++) addFx(F_SPARK, hx + pface * 14, hy, pface * rnd(2, 7), rnd(-4, 4), 12, 0, INK);
                shake = 6; break;
            }
            case P_WAVE: {
                Atk a = proj(hx, hy, pface * 9, 0, 34, 76, dmg, 9, 46, true);
                a.pierce = true; a.stun = 20; a.elem = 0; break;
            }
            case P_PROJ: {
                int kind = el == 2 ? 2 : el == 3 ? 3 : 20;
                float spd = el == 3 ? 15 : el == 6 ? 14 : el == 11 ? 9 : 8.5f, sz = el == 7 ? 34 : 24;
                Atk a = proj(hx, hy, pface * spd, 0, sz, kind == 2 ? 16 : sz, dmg, kind, 60, true);
                a.elem = el; applyElem(a);
                if (el == 3 || el == 6) a.pierce = true;
                break;
            }
            case P_MULTI: {
                for (int i = -1; i <= 1; i++) {
                    Atk a = proj(hx, hy, pface * (el == 6 ? 13 : 8), i * 1.3f, 18, 18, dmg, 20, 56, true);
                    a.elem = el; applyElem(a);
                    if (el == 8) a.vy = -3 + i * 1.5f;
                }
                break;
            }
            case P_PILLAR: {
                Atk a = new Atk();
                a.fromP = true; a.x = px + pface * 95; a.y = py - 60; a.w = 56; a.h = 130; a.dmg = dmg;
                a.life = 44; a.tick = 10; a.elem = el; a.kind = 6; a.kby = -4; a.stun = 18; a.face = pface;
                applyElem(a); atks.add(a); shake = 4; break;
            }
            case P_LINE: {
                for (int i = 0; i < 6; i++) {
                    Atk a = new Atk();
                    a.fromP = true; a.x = px + pface * (40 + i * 34); a.y = py - 22; a.w = 34; a.h = 46;
                    a.dmg = dmg; a.life = 22; a.delay = i * 4; a.elem = el; a.kind = 7; a.kby = -5; a.stun = 18; a.face = pface;
                    applyElem(a); if (el == 2) a.freeze = 50;
                    atks.add(a);
                }
                break;
            }
            case P_BURST: {
                Atk a = hitbox(0, -36, 240, 130, dmg, 1);
                a.elem = el; a.kby = -4; a.stun = 24; applyElem(a); if (el == 2) a.freeze = 100;
                a.kbx = 0;
                for (int i = 0; i < 24; i++) { float an = rnd(0, 6.28f), v = rnd(3, 8); burstParticle(px, py - 36, cos(an) * v, sin(an) * v * 0.6f, el); }
                addFx(F_RING, px, py - 36, 0, 0, 20, 80, el == 0 ? 0xFFFFFFFF : ECOL[el]);
                addFx(F_RING, px, py - 36, 0, 0, 26, 110, 0xFFFFFFFF);
                shake = 9; break;
            }
            case P_SKY: {
                int n = 0;
                for (Enemy e : enemies) {
                    if (e.dead || Math.abs(e.x - px) > 340 || n >= 3) continue;
                    skyHit(e.x, e.y, el, dmg); n++;
                }
                if (n == 0) skyHit(px + pface * 130, inSea(px + pface * 130) ? 20 : 0, el, dmg);
                break;
            }
            case P_BEAM: {
                Atk a = new Atk();
                a.fromP = true; a.x = px + pface * 200; a.y = py - 38; a.w = 380; a.h = 34; a.dmg = dmg; a.life = 14; a.elem = el; a.kind = 21; a.face = pface; a.stun = 20; a.kbx = pface * 3;
                atks.add(a);
                addFx(F_RING, hx, hy, 0, 0, 12, 24, ECOL[el]);
                shake = 5; break;
            }
            case P_PULL: {
                Atk a = new Atk();
                a.fromP = true; a.x = px + pface * 140; a.y = py - 40; a.w = 170; a.h = 130; a.dmg = dmg; a.life = 54; a.tick = 12; a.elem = el; a.kind = 22; a.face = pface; a.stun = 14;
                atks.add(a); break;
            }
            case P_TP: {
                float ox = px, nx = clamp(px + pface * 230, 15, WORLD - 15);
                Atk a = new Atk();
                a.fromP = true; a.x = (ox + nx) / 2; a.y = py - 34; a.w = Math.abs(nx - ox) + 30; a.h = 60;
                a.dmg = dmg; a.life = 1; a.elem = el; a.kbx = pface * 4; a.kby = -4; a.stun = 26; a.face = pface;
                atks.add(a);
                if (el == 3) bolt(ox, py - 34, nx, py - 34, 3);
                else { Fx f = addFx(F_BEAM, ox, py - 34, 0, 0, 12, 14, ECOL[el]); f.x2 = nx; f.y2 = py - 34; }
                for (int i = 0; i < 8; i++) elemPuff(lerp(ox, nx, i / 7f), py - 34, el, 1);
                px = nx; if (onBoat && !inSea(px)) onBoat = false; if (onBoat) boatX = px;
                pInv = Math.max(pInv, 20); shake = 6;
                addFx(F_RING, nx, py - 34, 0, 0, 14, 30, ECOL[el]);
                break;
            }
        }
    }
    private void skyHit(float x, float y, int el, float dmg) {
        if (el == 3 || el == 6) {
            Atk a = new Atk();
            a.fromP = true; a.x = x; a.y = y - 60; a.w = 50; a.h = 130; a.dmg = dmg; a.life = 1; a.elem = el; a.stun = 30; a.kby = -3; a.face = pface;
            atks.add(a);
            if (el == 3) bolt(x + rnd(-30, 30), y - 330, x, y, 4);
            else { Fx f = addFx(F_BEAM, x, y - 330, 0, 0, 12, 22, ECOL[6]); f.x2 = x; f.y2 = y; }
            addFx(F_RING, x, y - 4, 0, 0, 16, 34, ECOL[el]);
            shake = 7;
        } else {                                       // 운석 / 중력 덩어리
            Atk a = proj(x - 70, y - 330, 2.2f, 10.5f, 38, 38, dmg, 23, 60, true);
            a.elem = el; a.oy = y; a.pierce = true; a.face = pface;
        }
    }
    private void explode(float x, float y, int el, float dmg) {
        Atk a = new Atk();
        a.fromP = true; a.x = x; a.y = y; a.w = 120; a.h = 96; a.dmg = dmg; a.life = 1; a.elem = el == 8 ? 0 : el; a.kby = -5; a.stun = 26; a.face = pface;
        atks.add(a);
        for (int i = 0; i < 22; i++) { float an = rnd(0, 6.28f), v = rnd(1, 5); addFx(F_FIRE, x, y, cos(an) * v, sin(an) * v - 1, rnd(18, 30), rnd(8, 15), el == 7 ? 1 : el == 9 ? 2 : 0); }
        addFx(F_RING, x, y, 0, 0, 16, 60, el == 9 ? ECOL[9] : 0xFFFFC14D);
        puffs(x, y + 20, 5);
        shake = 9;
    }

    private void hurtPlayer(float d, int dir, boolean silent) {
        if (state != PLAY) return;
        if (!silent && pInv > 0) return;
        if (!silent && hasObs && rng.nextFloat() < 0.2f) {
            txt(px, py - 72, "회피", 0xFF9FE6FF, 15); pInv = 16;
            addFx(F_RING, px, py - 36, 0, 0, 10, 24, 0xFF9FE6FF);
            return;
        }
        int dm = Math.max(1, Math.round(d * 100f / (100 + sDef * 2.2f)));
        php -= dm;
        txt(px, py - 72, "-" + dm, DMG, 17);
        if (!silent) {
            pInv = 34; pHurt = 14; pvx = dir * (onBoat ? 1.5f : 5); if (!onBoat) pvy = -3.5f;
            atkT = castT = rapidT = spinT = skDashT = 0;
            shake = Math.max(shake, 7);
            for (int i = 0; i < 6; i++) addFx(F_SPARK, px, py - 36, -dir * rnd(1, 5), rnd(-4, 2), 12, 0, DMG);
        }
        if (php <= 0) { php = 0; state = DEAD; deadT = 140; showToast("쓰러졌다…", 30); }
    }

    // ================= 적 =================
    private Enemy mkEnemy(int type, float x, int level) {
        Enemy e = new Enemy();
        e.type = type; e.lv = level > 0 ? level : ELV[type]; e.x = e.homeX = x; e.s = ES[type];
        boolean boss = isBoss(type);
        e.hp = e.max = (int) ((30 + e.lv * 22) * (boss ? 9 : type == 14 ? 6 : 1));
        e.atk = (int) ((3 + e.lv * 1.2f) * (boss ? 1.6f : type == 14 ? 1.5f : 1));
        e.windMax = boss ? 30 : type == 14 ? 40 : type == 4 ? 30 : 24;
        e.cool = 40; e.walk = rnd(0, 6); e.wanderT = (int) rnd(30, 150);
        enemies.add(e);
        return e;
    }
    private int expOf(Enemy e) { return (int) ((15 + e.lv * 9) * (isBoss(e.type) ? 10 : e.type == 14 ? 6 : 1)); }
    private int beliOf(Enemy e) { return (int) ((15 + e.lv * 8) * (isBoss(e.type) ? 10 : e.type == 14 ? 6 : 1)); }

    private void upSpawns() {
        for (Spawn s : spawns) {
            if (s.e != null) continue;
            if (--s.timer <= 0) {
                Enemy e = mkEnemy(s.type, s.x, 0);
                e.minX = s.minX; e.maxX = s.maxX; s.e = e;
            }
        }
        for (int i = enemies.size() - 1; i >= 0; i--) {
            Enemy e = enemies.get(i);
            if ((e.dead && e.dt > 80) || e.gone) {
                enemies.remove(i);
                for (Spawn s : spawns) if (s.e == e) { s.e = null; s.timer = isBoss(e.type) ? 2400 : 420; }
            }
        }
    }

    // 바다괴물: 배로 먼바다를 지나면 출몰
    private void upSea() {
        int s = seaAt(px);
        boolean deep = onBoat && s >= 0 && px - islX1(s) > 180 && islX0(s + 1) - px > 180;
        boolean exists = false;
        for (Enemy e : enemies) if (e.type == 14 && !e.dead) exists = true;
        if (deep && !exists && --seaTimer <= 0) {
            seaTimer = (int) rnd(700, 1300);
            float x = clamp(px + pface * 320, islX1(s) + 120, islX0(s + 1) - 120);
            Enemy e = mkEnemy(14, x, Math.max(ISL_LV[s + 1] - 2, 5));
            e.y = 20; e.minX = islX1(s) + 60; e.maxX = islX0(s + 1) - 60; e.homeX = x; e.aggro = true; e.life = 1500;
            showToast("바다괴물 출현!", 24); shake = 10;
            for (int i = 0; i < 16; i++) addFx(F_PUFF, x + rnd(-40, 40), 16, rnd(-2, 2), rnd(-5, -1), rnd(20, 34), rnd(5, 9), 0xFFFFFFFF);
        }
    }

    private void upWorldFruit() {
        if (--fruitSpawnT <= 0) {
            fruitSpawnT = 7200;
            if (wfruits.size() < 2) {
                WFruit f = new WFruit();
                int i = rng.nextInt(7);
                f.x = islX0(i) + rnd(120, ISL_W - 120); f.type = rollFruit(0);
                wfruits.add(f);
                showToast(ISL[i] + "에 열매가 떨어졌다!", 18);
            }
        }
        for (int i = wfruits.size() - 1; i >= 0; i--) {
            WFruit f = wfruits.get(i);
            f.t++;
            if (Math.abs(px - f.x) < 22 && py > -30) { pickFruit = f.type; wfruits.remove(i); menu = M_FRUIT; clearHeld(); }
        }
    }
    private int rollFruit(int tier) {
        float r = rng.nextFloat();
        float leg = tier == 0 ? 0.1f : 0.3f, rare = tier == 0 ? 0.35f : 0.45f;
        int want = r < leg ? 2 : r < leg + rare ? 1 : 0;
        ArrayList<Integer> c = new ArrayList<>();
        for (int i = 1; i <= 10; i++) if (RARITY[i] == want) c.add(i);
        return c.get(rng.nextInt(c.size()));
    }

    private void upEnemy(Enemy e) {
        if (e.flash > 0) e.flash--;
        if (e.slow > 0) e.slow--;
        boolean sea = e.type == 14;
        if (!sea) e.vy += G;
        e.x += e.vx; e.y += e.vy;
        float gnd = sea ? 20 : 0;
        if (e.y >= gnd) { e.y = gnd; if (e.vy > 0) e.vy = 0; if (e.dead || e.stun > 0 || e.freeze > 0) e.vx *= 0.84f; }
        if (sea && e.y < gnd) { e.vy += 0.4f; }
        e.x = clamp(e.x, e.minX, e.maxX);
        if (sea) {
            if (!e.dead && e.rise < 1) e.rise = Math.min(1, e.rise + 0.02f);
            if (e.life > 0 && --e.life <= 0) e.aggro = false;
            if (e.life <= 0 || e.dead) { e.rise -= 0.015f; if (e.rise <= 0) e.gone = true; }
            if (seaAt(px) < 0 && !e.dead) { e.life = Math.min(e.life, 60); }
        }
        if (e.dead) { e.dt++; return; }

        if (e.burn > 0 && --e.burnT <= 0) {
            e.burnT = 30; e.burn--;
            e.hp -= e.burnDmg; txt(e.x, e.y - 70 * e.s, "" + e.burnDmg, 0xFFFF8A2A, 13);
            for (int i = 0; i < 5; i++) addFx(F_FIRE, e.x + rnd(-8, 8), e.y - rnd(10, 55) * e.s, rnd(-0.5f, 0.5f), -1.5f, 18, 7, 0);
            if (e.hp <= 0) { killEnemy(e, 1); return; }
        }
        if (e.freeze > 0) { e.freeze--; return; }
        if (e.stun > 0) { e.stun--; return; }
        if (e.cool > 0) e.cool--;
        if (sea && e.life <= 0) return;

        float dx = px - e.x, ad = Math.abs(dx);
        boolean see = state == PLAY && ad < 300 && Math.abs(py - e.y) < 160;
        if (see) e.aggro = true;
        if ((ad > 460 && !sea) || state != PLAY) e.aggro = false;
        float spd = ESPD[e.type] * (e.slow > 0 ? 0.4f : 1);
        int beh = EBEH[e.type];

        if (e.act > 0) { bossAct(e); return; }
        if (e.wind > 0) { e.vx *= 0.7f; if (--e.wind == 0) enemyStrike(e); return; }

        if (e.aggro) {
            e.face = dx > 0 ? 1 : -1;
            float range = beh == 1 || beh == 5 ? 240 : beh == 4 ? 120 : 30 + 20 * e.s;
            if (ad < range && e.cool <= 0) {
                e.wind = e.windMax;
                if (isBoss(e.type) || sea) addFx(F_STAR, e.x, e.y - 100 * e.s, 0, 0, 14, 12, DMG);
            } else if (ad > range * 0.75f) { e.vx += (e.face * spd - e.vx) * 0.15f; e.walk += spd * 0.09f; }
            else e.vx *= 0.7f;
        } else {
            if (--e.wanderT <= 0) { e.wanderT = (int) rnd(60, 200); e.wdir = rng.nextFloat() < 0.4f ? 0 : (rng.nextBoolean() ? 1 : -1); }
            if (Math.abs(e.x - e.homeX) > 140) e.wdir = e.x > e.homeX ? -1 : 1;
            e.vx += (e.wdir * 0.6f - e.vx) * 0.1f;
            if (e.wdir != 0) { e.face = (int) e.wdir; e.walk += 0.06f; }
        }
    }

    private Atk enemyHitbox(Enemy e, float w, float h, float dmg) {
        Atk a = new Atk();
        a.fromP = false; a.x = e.x + e.face * (18 + w / 2) * 0.9f; a.y = e.y - 36 * e.s; a.w = w; a.h = h; a.dmg = dmg; a.life = 1; a.face = e.face;
        atks.add(a);
        return a;
    }
    private void enemyStrike(Enemy e) {
        e.atkCount++;
        int beh = EBEH[e.type];
        e.cool = beh == 1 || beh == 5 ? 70 : isBoss(e.type) ? 48 : 60;
        switch (beh) {
            case 0:
                enemyHitbox(e, 54, 44, e.atk);
                if (EWEP[e.type] == 1 || EWEP[e.type] == 5) { Fx f = addSlash(e.x + e.face * 26, e.y - 36, 0.8f, 34, 0xFFFFFFFF); f.face = e.face; }
                break;
            case 1: { Atk a = proj(e.x + e.face * 26, e.y - 40, e.face * 7, 0, 12, 8, e.atk, 4, 60, false); a.face = e.face; break; }
            case 5: { Atk a = proj(e.x + e.face * 22, e.y - 46, e.face * 5.5f, 0, 18, 18, e.atk, 10, 80, false); a.face = e.face; break; }
            case 2:
                if (e.atkCount % 3 == 0) {
                    for (int d = -1; d <= 1; d += 2) { Atk a = proj(e.x + d * 30, e.y - 14, d * 5, 0, 30, 28, e.atk, 5, 60, false); a.face = d; }
                    shake = 10; puffs(e.x, e.y, 10);
                } else { enemyHitbox(e, 90, 70, e.atk); shake = 5; }
                break;
            case 3: {
                int m = e.atkCount % 3;
                if (m == 0) { e.act = 24; e.actT = 0; }
                else if (m == 1) { e.act = 14; e.actT = 1; e.vx = e.face * 10; }
                else {
                    if (e.type == 12) { for (int i = -1; i <= 1; i++) { Atk a = proj(e.x + e.face * 22, e.y - 60, e.face * 6, i * 1.2f, 20, 20, e.atk * 0.8f, 10, 80, false); a.face = e.face; } }
                    else { Atk a = proj(e.x + e.face * 30, e.y - 50, e.face * 8, 0, 34, 80, e.atk, 9, 50, false); a.pierce = true; a.face = e.face; }
                }
                break;
            }
            case 4: {
                Atk a = enemyHitbox(e, 150, 100, e.atk);
                a.y = e.y - 60;
                for (int i = 0; i < 14; i++) addFx(F_PUFF, e.x + e.face * rnd(30, 120), 14, rnd(-2, 2), rnd(-6, -2), rnd(20, 30), rnd(5, 9), 0xFFFFFFFF);
                shake = 8;
                break;
            }
        }
    }
    private void bossAct(Enemy e) {
        e.act--;
        if (e.actT == 0) {
            e.vx *= 0.8f;
            if (e.act % 8 == 0) {
                int k = e.type == 12 || e.type == 13 ? 10 : 4;
                Atk a = proj(e.x + e.face * 30, e.y - 52, e.face * 8, 0, k == 10 ? 18 : 12, k == 10 ? 18 : 8, e.atk / 2f, k, 60, false); a.face = e.face;
            }
        } else {
            e.vx = e.face * 10;
            addFx(F_SPEED, e.x - e.face * 20, e.y - rnd(20, 70), 0, 0, 10, 0, INK);
            if (e.act == 4) { enemyHitbox(e, 80, 70, e.atk); Fx f = addSlash(e.x + e.face * 40, e.y - 50, 0, 56, 0xFFFFFFFF); f.face = e.face; }
        }
    }

    private void hitEnemy(Enemy e, Atk a) {
        boolean boss = isBoss(e.type) || e.type == 14;
        float d = a.dmg * rnd(0.9f, 1.1f);
        boolean crit = rng.nextFloat() < 0.1f;
        if (crit) d *= 1.6f;
        int dm = Math.max(1, Math.round(d));
        e.hp -= dm; e.flash = 5; e.aggro = true; e.wind = 0;
        if (boss) e.act = 0;
        if (e.freeze <= 0) {
            e.stun = Math.max(e.stun, boss ? a.stun / 3 : a.stun);
            if (a.kbx != 0) e.vx = a.kbx * (boss ? 0.25f : 1);
            if (a.kby != 0 && e.type != 14) e.vy = a.kby * (boss ? 0.2f : 1);
        }
        if (a.elem == 1 || a.elem == 7) { e.burn = a.elem == 7 ? 6 : 4; e.burnT = 30; e.burnDmg = Math.max(1, Math.round(a.dmg * (a.elem == 7 ? 0.25f : 0.15f))); }
        if (a.freeze > 0) e.freeze = boss ? a.freeze / 3 : a.freeze;
        if (a.elem == 4) e.slow = 150;
        float hx = e.x - a.face * 6, hy = e.y - 40 * e.s;
        addFx(F_STAR, hx, hy, 0, 0, 7, crit ? 16 : 11, 0xFFFFFFFF);
        for (int i = 0; i < 5; i++) addFx(F_SPARK, hx, hy, a.face * rnd(1, 6), rnd(-4, 3), 12, 0, a.elem > 0 ? ECOL[a.elem] : INK);
        if (a.elem > 0) elemPuff(hx, hy, a.elem, 4);
        txt(e.x + rnd(-6, 6), e.y - 74 * e.s, (crit ? "!" : "") + dm, crit ? 0xFFFFD23A : 0xFFFFFFFF, crit ? 21 : 16);
        hitStop = crit ? 5 : 2;
        shake = Math.max(shake, crit ? 6 : 3);
        if (e.hp <= 0) killEnemy(e, a.face);
    }

    private void killEnemy(Enemy e, int dir) {
        e.dead = true; e.dt = 0; e.vx = dir * 5; e.vy = e.type == 14 ? 0 : -6; e.freeze = 0; e.burn = 0;
        int gx = expOf(e), gb = beliOf(e);
        exp += gx; beli += gb;
        txt(e.x, e.y - 96 * e.s, "+" + fmt(gx) + " XP", 0xFF7FE3FF, 13);
        txt(e.x, e.y - 82 * e.s, "+" + fmt(gb) + " B", EXPY, 13);
        if (isBoss(e.type) || e.type == 14) showToast(EN[e.type] + " 격파!", 26);
        if (questIdx >= 0) {
            int isl = questIdx / 2;
            boolean bossQ = questIdx % 2 == 1;
            if (e.type == (bossQ ? 7 + isl : isl)) {
                questProg++;
                int need = bossQ ? 1 : 7;
                if (questProg >= need) {
                    int L = ISL_LV[isl] + (bossQ ? 8 : 0);
                    int rx = (int) ((15 + L * 9) * (bossQ ? 14 : 10)), rb = (int) ((15 + L * 8) * (bossQ ? 12 : 8));
                    exp += rx; beli += rb;
                    showToast("퀘스트 완료!  +" + fmt(rx) + " XP  +" + fmt(rb) + " B", 17);
                    questIdx = -1; questProg = 0;
                }
            }
        }
        while (exp >= needExp() && lv < MAX_LV) {
            exp -= needExp(); lv++; pts += 3; php = maxHp(); en = maxEn();
            showToast("레벨 업!  Lv." + lv, 28);
            addFx(F_RING, px, py - 36, 0, 0, 24, 60, EXPY);
            for (int i = 0; i < 14; i++) addFx(F_STAR, px + rnd(-30, 30), py - rnd(0, 80), 0, -1, rnd(14, 24), rnd(6, 10), EXPY);
        }
        if (lv >= MAX_LV) exp = 0;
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
            if (a.delay > 0) { a.delay--; if (a.delay == 0 && a.kind == 7) elemPuff(a.x, a.y + 18, a.elem, 3); continue; }
            a.age++;
            if (a.follow) { a.x = px + a.ox * pface; a.y = py + a.oy; a.face = pface; }
            if (a.proj) {
                a.x += a.vx; a.y += a.vy;
                if (a.elem == 8 && a.kind == 20) a.vy += 0.15f;
                trailFx(a);
                if (a.kind == 5 && inSea(a.x)) a.life = 0;
                if (a.kind == 23 && a.y >= a.oy - 14) { explode(a.x, a.oy - 20, a.elem, a.dmg); a.life = 0; }
            }
            if (a.tick > 0 && ++a.tickT >= a.tick) { a.tickT = 0; a.hit.clear(); }
            if (a.kind == 6 && tick % 2 == 0) for (int k = 0; k < 3; k++) pillarParticle(a);
            if (a.kind == 22) {
                for (Enemy e : enemies) {
                    if (e.dead || Math.abs(e.x - a.x) > 190 || e.type == 14) continue;
                    e.vx += Math.signum(a.x - e.x) * (isBoss(e.type) ? 0.3f : 0.9f);
                    e.vx = clamp(e.vx, -6, 6);
                }
                if (tick % 2 == 0) { float an = rnd(0, 6.28f); addFx(F_PUFF, a.x + cos(an) * 70, a.y + sin(an) * 50, -cos(an) * 3, -sin(an) * 2, 18, 5, ECOL[a.elem]); }
                if (a.life == 1) { Atk b = new Atk(); b.fromP = true; b.x = a.x; b.y = a.y; b.w = 180; b.h = 130; b.dmg = a.dmg * 4; b.life = 1; b.elem = a.elem; b.kby = -5; b.stun = 26; b.face = a.face; atks.add(b);
                    addFx(F_RING, a.x, a.y, 0, 0, 20, 90, ECOL[a.elem]); shake = 9; }
            }

            if (a.fromP) {
                for (int j = 0; j < enemies.size(); j++) {
                    Enemy e = enemies.get(j);
                    if (e.dead || a.hit.contains(e) || (e.type == 14 && e.rise < 0.5f)) continue;
                    float top = e.y - 62 * e.s;
                    if (overlap(a, e.x, top, 24 * e.s, 62 * e.s)) {
                        a.hit.add(e); hitEnemy(e, a);
                        if (a.proj && !a.pierce) {
                            a.life = 0;
                            if (a.elem == 1 || a.elem == 7 || a.elem == 8) explode(a.x, a.y, a.elem, a.dmg * 0.6f);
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
            case 2: if (tick % 2 == 0) addFx(F_SHARD, a.x - a.face * 14, a.y + rnd(-5, 5), -a.vx * 0.15f, rnd(-1, 1), 16, 5, ECOL[2]); break;
            case 3: if (tick % 2 == 0) bolt(a.x - a.face * 30, a.y, a.x, a.y, 1); break;
            case 5: if (tick % 3 == 0) puffs(a.x, a.y + 14, 1); break;
            case 10: if (tick % 2 == 0) addFx(F_SPARK, a.x, a.y, rnd(-1, 1), rnd(-1, 1), 10, 0, 0xFFFFF4A0); break;
            case 20: case 23: elemPuff(a.x + rnd(-4, 4), a.y + rnd(-4, 4), a.elem, 1); break;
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
        for (int i = 0; i < n; i++) burstParticle(x, y, rnd(-2.5f, 2.5f), rnd(-3, 0.5f), el);
    }
    private void burstParticle(float x, float y, float vx, float vy, int el) {
        switch (el) {
            case 1: addFx(F_FIRE, x, y, vx, vy, rnd(14, 22), rnd(5, 10), 0); break;
            case 7: addFx(F_FIRE, x, y, vx, vy, rnd(16, 26), rnd(6, 12), 1); break;
            case 8: addFx(F_FIRE, x, y, vx, vy, rnd(12, 18), rnd(5, 9), 0); if (rng.nextFloat() < 0.3f) addFx(F_PUFF, x, y, vx * 0.5f, vy * 0.5f, 22, 6, 0xFF6A6A6A); break;
            case 2: addFx(F_SHARD, x, y, vx, vy, 20, rnd(4, 8), ECOL[2]); break;
            case 3: case 6: addFx(F_SPARK, x, y, vx * 2, vy * 2, 10, 0, ECOL[el]); break;
            case 0: addFx(F_SPARK, x, y, vx * 2, vy * 2, 10, 0, 0xFFFFFFFF); break;
            default: addFx(F_PUFF, x, y, vx, vy, rnd(18, 28), rnd(4, 8), ECOL[el]); break;
        }
    }
    private void pillarParticle(Atk a) {
        int el = a.elem;
        float x = a.x + rnd(-22, 22), y = a.y + 55;
        if (el == 1 || el == 7 || el == 0) addFx(F_FIRE, x, y, rnd(-0.6f, 0.6f), rnd(-5, -2.5f), rnd(18, 28), rnd(7, 13), el == 7 ? 1 : 0);
        else if (el == 2) addFx(F_SHARD, x, y, rnd(-0.5f, 0.5f), rnd(-5, -2), 22, rnd(5, 8), ECOL[2]);
        else addFx(F_PUFF, x, y, rnd(-0.6f, 0.6f), rnd(-5, -2.5f), rnd(18, 26), rnd(6, 10), ECOL[el]);
    }
    private void bolt(float x1, float y1, float x2, float y2, int lifeMul) {
        Fx f = addFx(F_BOLT, x1, y1, 0, 0, 6 + lifeMul * 2, 0, ECOL[3]);
        f.x2 = x2; f.y2 = y2;
        int n = 9; f.pts = new float[(n + 1) * 2];
        float nx = -(y2 - y1), ny = x2 - x1, l = (float) Math.hypot(nx, ny) + 0.01f;
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n, j = (i == 0 || i == n) ? 0 : rnd(-12, 12);
            f.pts[i * 2] = lerp(x1, x2, u) + nx / l * j; f.pts[i * 2 + 1] = lerp(y1, y2, u) + ny / l * j;
        }
    }
    private void txt(float x, float y, String s, int c, float z) { Txt t = new Txt(); t.x = x; t.y = y; t.s = s; t.c = c; t.z = z; t.l = 48; texts.add(t); }
    private void showToast(String s, float z) { toast = s; toastT = 130; toastZ = z; }
    private void upFx() {
        for (int i = fx.size() - 1; i >= 0; i--) {
            Fx f = fx.get(i);
            f.x += f.vx; f.y += f.vy;
            if (f.kind == F_SPARK || f.kind == F_SHARD) f.vy += 0.25f;
            if (f.kind == F_FIRE) { f.vx *= 0.95f; f.vy -= 0.05f; }
            if (f.kind == F_PUFF) { f.vx *= 0.92f; f.vy *= 0.95f; }
            if (f.kind == F_SNOW) { f.x += sin(f.life * 0.05f) * 0.3f; if (f.y > 30) f.life = 0; }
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
        } else if (onBoat) { p[LT] = 0.35f; p[RT] = -0.35f; p[LK] = 0.2f; p[RK] = 0.2f; p[LEAN] = 0.05f + sin(tick * 0.08f) * 0.04f; }
        else if (Math.abs(pvx) > 0.4f) runPose(p, pWalk, clamp(Math.abs(pvx) / 3.6f, 0.4f, 1));
        if (slot == 1) { p[FFA] = p[FUA] + 1.2f; p[WA] = p[FFA] + 1.1f; }

        if (atkT > 0) {
            float pr = ease(1 - atkT / (float) atkMax);
            if (slot == 1) {
                float a = comboStep == 0 ? lerp(3.9f, 0.9f, pr) : comboStep == 1 ? lerp(0.6f, 3.4f, pr) : 1.57f;
                p[FUA] = a; p[FFA] = a; p[WA] = a; p[LEAN] = comboStep == 2 ? 0.4f : 0.2f;
                p[BUA] = -0.7f; p[BFA] = -0.2f;
            } else {
                float k = pr < 0.35f ? pr / 0.35f : 1 - (pr - 0.35f) / 0.65f * 0.6f;
                int st = slot == 0 && style == 1 ? (comboStep % 2 == 0 ? 3 : 4) : comboStep;
                switch (st) {
                    case 0: p[FUA] = lerp(0.5f, 1.57f, k); p[FFA] = lerp(1.9f, 1.57f, k); p[LEAN] = 0.15f + 0.1f * k; break;
                    case 1: p[BUA] = lerp(0.2f, 1.57f, k); p[BFA] = lerp(1.6f, 1.57f, k); p[FUA] = 0.4f; p[FFA] = 1.8f; p[LEAN] = 0.3f * k; break;
                    case 2: p[FUA] = lerp(0.3f, 2.7f, k); p[FFA] = lerp(1.8f, 2.9f, k); p[LT] = 0.2f; p[LK] = 0.6f * (1 - k); p[LEAN] = 0.2f - 0.3f * k; break;
                    case 3: p[LT] = lerp(0.3f, 1.75f, k); p[LK] = lerp(1.2f, 0.05f, k); p[RT] = -0.25f; p[RK] = 0.2f; p[LEAN] = -0.3f * k; p[BUA] = -0.8f; p[FUA] = -0.4f; break;
                    default: p[LT] = lerp(0.6f, 2.4f, k); p[LK] = lerp(1.6f, 0.1f, k); p[RT] = -0.3f; p[RK] = 0.3f; p[LEAN] = -0.45f * k; p[BUA] = -1.2f; p[FUA] = -0.9f; break;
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
            boolean up = castTpl == P_SKY;
            boolean kick = slot == 0 && style == 1;
            float a = up ? 3.0f : 1.5f;
            if (kick) { p[LT] = pr < 0.4f ? 0.4f : 1.9f; p[LK] = pr < 0.4f ? 1.4f : 0.05f; p[RT] = -0.3f; p[LEAN] = -0.35f; p[FUA] = -0.6f; p[BUA] = -0.9f; }
            else {
                if (pr < 0.4f) { p[FUA] = up ? 0.5f : -0.6f; p[FFA] = p[FUA] + 0.8f; p[LEAN] = -0.1f; }
                else { p[FUA] = a; p[FFA] = a; p[LEAN] = up ? -0.1f : 0.25f; }
                if (castTpl == P_BURST && pr >= 0.4f) { p[FUA] = 2.2f; p[FFA] = 2.4f; p[BUA] = -2.2f; p[BFA] = -2.4f; p[LEAN] = -0.05f; }
                else { p[BUA] = -0.6f; p[BFA] = -0.1f; }
                p[LT] = 0.45f; p[LK] = 0.3f; p[RT] = -0.4f; p[RK] = 0.2f;
            }
            if (slot == 1) p[WA] = p[FFA];
        }
        if (skDashT > 0) {
            p[LEAN] = 0.6f; p[LT] = 1.1f; p[LK] = 1.4f; p[RT] = -0.8f; p[RK] = 0.5f; p[BUA] = -1.3f; p[BFA] = -1f;
            p[FUA] = p[FFA] = 1.4f; p[WA] = 1.6f;
            if (slot == 0 && style == 1) { p[LT] = 1.7f; p[LK] = 0.1f; p[LEAN] = -0.2f; }
        }
        if (spinT > 0) { float a = spinT * 0.6f; p[FUA] = p[FFA] = p[WA] = a; p[BUA] = p[BFA] = a + 3.14f; p[LT] = 0.5f; p[RT] = -0.5f; }
        if (dashT > 0) { p[LEAN] = 0.55f; p[LT] = 1.0f; p[LK] = 1.6f; p[RT] = -0.6f; p[RK] = 0.9f; p[BUA] = -1.6f; p[BFA] = -1.4f; p[FUA] = -1.3f; p[FFA] = -1.0f; }
        if (pHurt > 0) { p[LEAN] = -0.45f; p[FUA] = -1.2f; p[FFA] = -0.6f; p[BUA] = -1.6f; p[BFA] = -1.0f; p[LT] = 0.3f; p[RT] = -0.4f; }
        return p;
    }
    private float[] poseE(Enemy e) {
        float[] p = basePose();
        p[FUA] += sin(tick * 0.06f + e.homeX) * 0.05f;
        if (Math.abs(e.vx) > 0.3f && e.stun <= 0 && e.freeze <= 0) runPose(p, e.walk, clamp(Math.abs(e.vx) / 2f, 0.4f, 1));
        int w = EWEP[e.type];
        if (w == 1 || w == 5) { p[FFA] = p[FUA] + 1.2f; p[WA] = p[FFA] + 1.1f; }
        if (w == 4) { p[FFA] = p[FUA] + 1.0f; p[WA] = p[FFA] + 1.3f; }
        if (w == 3) { p[FUA] = 1.0f; p[FFA] = 1.5f; p[WA] = 1.57f; }
        if (e.wind > 0) {
            float q = ease(1 - e.wind / (float) e.windMax);
            int beh = EBEH[e.type];
            if (beh == 1) { p[FUA] = p[FFA] = p[WA] = 1.57f; p[BUA] = 1.4f; p[BFA] = 1.6f; }
            else if (beh == 5) { p[FUA] = p[FFA] = lerp(1.2f, 2.6f, q); p[BUA] = p[BFA] = lerp(-1.2f, -2.6f, q); }
            else { p[FUA] = lerp(0.3f, -2.6f, q); p[FFA] = p[FUA] - 0.5f; p[WA] = p[FFA] - 0.4f; p[LEAN] = -0.18f * q; }
        }
        if (e.cool > e.windMax + 20 && e.wind == 0) { p[FUA] = 1.5f; p[FFA] = 1.6f; p[WA] = 1.4f; p[LEAN] = 0.3f; p[LT] = 0.5f; p[RT] = -0.4f; }
        if (e.act > 0) { p[FUA] = p[FFA] = p[WA] = 1.5f; p[LEAN] = e.actT == 1 ? 0.55f : 0.1f; }
        if (e.stun > 0 && !e.dead) { p[LEAN] = -0.4f; p[FUA] = -1.0f; p[BUA] = -1.4f; p[FFA] = -0.6f; p[WA] = -0.3f; }
        return p;
    }

    // ================= 렌더: 캐릭터 =================
    // hat: 0 없음, 1 스카프(플레이어), 2 빨간 두건, 3 검은 두건, 4 해군 모자, 5 투구, 6 대령 모자+코트, 7 상인 모자,
    //      8 밀짚 모자, 9 터번, 10 털모자, 11 후광, 12 잎사귀 관, 13 해적 삼각모
    private void drawStick(Canvas c, float x, float y, float s, int f, int color, float[] p, int hat, int weapon,
                           boolean grounded, float rot, float alpha, int tint, boolean haki) {
        int a = (int) (clamp(alpha, 0, 1) * 255);
        float f1 = cos(p[LT]) * 14 + cos(p[LT] - p[LK]) * 14, f2 = cos(p[RT]) * 14 + cos(p[RT] - p[RK]) * 14;
        float hipY = grounded ? -Math.max(f1, f2) : -26;
        c.save();
        c.translate(x, y);
        if (grounded && rot == 0 && y < 10) { fill(); col(0xFF000000, (int) (a * 0.16f)); c.drawOval(new RectF(-14 * s, -3, 14 * s, 3), pt); }
        if (rot != 0) c.rotate((float) Math.toDegrees(-rot * f));
        c.scale(f * s, s);
        float lean = p[LEAN];
        float hx = 0, hy = hipY;
        float nx = hx + sin(lean) * 25, ny = hy - cos(lean) * 25;
        float hdx = nx + sin(lean) * 9.5f, hdy = ny - cos(lean) * 9.5f;
        float shx = lerp(hx, nx, 0.88f), shy = lerp(hy, ny, 0.88f);
        int body = tint != 0 ? tint : color;
        int armC = haki ? 0xFF2A0F3A : body;

        if (hat == 6 || hat == 13) {
            fill(); col(hat == 13 ? 0xFF2A1A1A : 0xFFF4F4F4, a);
            path.reset(); path.moveTo(shx - 2, shy); path.lineTo(hx - 13 - sin(tick * 0.1f) * 2, hy + 10); path.lineTo(hx + 4, hy + 6); path.close();
            c.drawPath(path, pt);
            stroke(1.6f); col(INK, a); c.drawPath(path, pt);
        }
        if (hat == 1) {
            stroke(2.6f); col(0xFFD8352A, a);
            float w = sin(tick * 0.3f) * 2.5f;
            path.reset(); path.moveTo(nx - 1, ny + 3); path.quadTo(nx - 9, ny + 2 + w, nx - 17, ny + 6 - w);
            c.drawPath(path, pt);
        }

        float[] be = seg(shx, shy, p[BUA], 11), bh = seg(be[0], be[1], p[BFA], 11);
        stroke(2.7f); col(body, a);
        path.reset();
        float[][] legs = {{p[LT], p[LK]}, {p[RT], p[RK]}};
        for (float[] l : legs) {
            float[] kn = seg(hx, hy, l[0], 14), ft = seg(kn[0], kn[1], l[0] - l[1], 14);
            path.moveTo(hx, hy); path.lineTo(kn[0], kn[1]); path.lineTo(ft[0], ft[1]);
            float fa = l[0] - l[1] + 1.57f;
            path.lineTo(ft[0] + sin(fa) * 3.5f, ft[1] + cos(fa) * 3.5f);
        }
        c.drawPath(path, pt);
        stroke(haki ? 3.4f : 2.7f); col(armC, a);
        path.reset(); path.moveTo(shx, shy); path.lineTo(be[0], be[1]); path.lineTo(bh[0], bh[1]);
        c.drawPath(path, pt);
        stroke(3.3f); col(body, a);
        c.drawLine(hx, hy, nx, ny, pt);
        fill(); col(armC, a); c.drawCircle(bh[0], bh[1], haki ? 2.6f : 1.9f, pt);
        col(body, a); c.drawCircle(hdx, hdy, 8.2f, pt);
        drawHat(c, hat, hdx, hdy, a);
        float[] fe = seg(shx, shy, p[FUA], 11), fh = seg(fe[0], fe[1], p[FFA], 11);
        stroke(haki ? 3.4f : 2.7f); col(armC, a);
        path.reset(); path.moveTo(shx, shy); path.lineTo(fe[0], fe[1]); path.lineTo(fh[0], fh[1]);
        c.drawPath(path, pt);
        if (haki) { stroke(1.1f); col(0xFFB78AE0, (int) (a * 0.8f)); c.drawLine(fe[0], fe[1], fh[0], fh[1], pt); }
        fill(); col(armC, a); c.drawCircle(fh[0], fh[1], haki ? 2.6f : 1.9f, pt);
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
                stroke(1.4f); col(INK, a); c.drawRect(x - 8, y - 12, x + 8, y - 4, pt);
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
            case 7: { fill(); col(0xFF6B8E3A, a); c.drawRect(x - 6, y - 15, x + 6, y - 6, pt); c.drawRect(x - 11, y - 7, x + 11, y - 4.5f, pt); break; }
            case 8: {
                fill(); col(0xFFE7C66B, a);
                c.drawOval(new RectF(x - 14, y - 9, x + 14, y - 4), pt);
                c.drawOval(new RectF(x - 7, y - 15, x + 7, y - 5), pt);
                stroke(1.2f); col(INK, a); c.drawOval(new RectF(x - 14, y - 9, x + 14, y - 4), pt);
                break;
            }
            case 9: {
                fill(); col(0xFFF2EBDD, a);
                c.drawOval(new RectF(x - 10, y - 14, x + 10, y - 2), pt);
                stroke(1.3f); col(0xFFB89A6A, a); c.drawLine(x - 9, y - 8, x + 9, y - 10, pt);
                fill(); col(0xFFD8322B, a); c.drawCircle(x + 2, y - 10, 2, pt);
                break;
            }
            case 10: { fill(); col(0xFFF0F0F0, a); c.drawOval(new RectF(x - 10, y - 15, x + 10, y - 3), pt); col(0xFF8A6A4A, a); c.drawRect(x - 10, y - 6, x + 10, y - 2.5f, pt); break; }
            case 11: { stroke(2); col(0xFFFFE27A, a); c.drawOval(new RectF(x - 9, y - 19, x + 9, y - 14), pt); break; }
            case 12: {
                fill(); col(0xFF3E9B45, a);
                for (int i = -2; i <= 2; i++) { path.reset(); path.moveTo(x + i * 4 - 2, y - 6); path.lineTo(x + i * 4, y - 14 - Math.abs(i) * -1); path.lineTo(x + i * 4 + 2, y - 6); path.close(); c.drawPath(path, pt); }
                break;
            }
            case 13: {
                fill(); col(0xFF1A1A1A, a);
                path.reset(); path.moveTo(x - 15, y - 6); path.quadTo(x, y - 24, x + 15, y - 6); path.quadTo(x, y - 10, x - 15, y - 6); path.close(); c.drawPath(path, pt);
                fill(); col(0xFFFFFFFF, a); c.drawCircle(x, y - 12, 2.4f, pt);
                stroke(1.2f); c.drawLine(x - 3, y - 8.5f, x + 3, y - 7, pt); c.drawLine(x + 3, y - 8.5f, x - 3, y - 7, pt);
                break;
            }
        }
    }

    // weapon: 0 없음, 1 카타나, 2 단검, 3 총, 4 도끼, 5 대검/대령검 ; 플레이어 검은 sword 색 사용
    private void drawWeapon(Canvas c, int w, float hx, float hy, float ang, int a) {
        if (w == 0) return;
        float dx = sin(ang), dy = cos(ang);
        if (w == 1 || w == 5 || w >= 10) {
            int bladeC = w >= 10 ? SWORD_COL[w - 10] : w == 5 ? 0xFFF2E7B0 : 0xFFE8EEF4;
            float L = w == 11 ? 44 : w == 5 || w == 12 ? 40 : 36, thick = w == 11 ? 5.2f : 3.6f;
            float tx = hx + dx * L, ty = hy + dy * L, mx = hx + dx * L * 0.5f - dy * 3, my = hy + dy * L * 0.5f + dx * 3;
            stroke(thick); col(INK, a);
            path.reset(); path.moveTo(hx, hy); path.quadTo(mx, my, tx, ty); c.drawPath(path, pt);
            stroke(thick - 1.6f); col(bladeC, a); c.drawPath(path, pt);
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

    private void drawBoat(Canvas c, float x) {
        float bob = sin(tick * 0.08f) * 1.2f, tilt = clamp(pvx * 0.6f, -3, 3) * (onBoat ? 1 : 0);
        c.save(); c.translate(x, 14 + bob);
        fill(); col(0xFF8A5A2B, 255);
        path.reset(); path.moveTo(-40, -10); path.lineTo(40, -10); path.lineTo(30, 6); path.lineTo(-32, 6); path.close(); c.drawPath(path, pt);
        stroke(2.2f); col(INK, 255); c.drawPath(path, pt);
        stroke(1.2f); col(0xFF5E3A1A, 255); c.drawLine(-36, -3, 35, -3, pt);
        stroke(3); col(0xFF5E3A1A, 255); c.drawLine(0, -10, 0, -78, pt);
        float bill = 8 + Math.abs(pvx) * 1.5f + sin(tick * 0.1f) * 1.5f;
        fill(); col(0xFFF6F1E4, 255);
        path.reset(); path.moveTo(2, -74); path.quadTo(2 + bill * pface + tilt, -50, 2, -24); path.close(); c.drawPath(path, pt);
        stroke(1.8f); col(INK, 255); c.drawPath(path, pt);
        fill(); col(0xFFD8352A, 255); c.drawRect(-1, -60, 3, -54, pt);
        fill(); col(INK, 255); path.reset(); path.moveTo(0, -78); path.lineTo(16 * pface, -74); path.lineTo(0, -70); path.close(); c.drawPath(path, pt);
        c.restore();
    }

    private void drawSerpent(Canvas c, Enemy e) {
        float r = clamp(e.rise, 0, 1), al = e.dead ? Math.max(0, r) : 1;
        int a = (int) (al * 255);
        int bodyC = e.flash > 0 ? 0xFFFF6A5A : e.freeze > 0 ? 0xFF8FD3F0 : 0xFF2E6A6A;
        float wind = e.wind > 0 ? ease(1 - e.wind / (float) e.windMax) : 0;
        float lunge = e.cool > e.windMax + 30 ? 1 : 0;
        int n = 9;
        float[] xs = new float[n], ys = new float[n];
        for (int i = 0; i < n; i++) {
            float u = i / (float) (n - 1);
            xs[i] = e.x - e.face * (60 - u * 70) * e.s * 0.6f - e.face * wind * 14 * u + e.face * lunge * 30 * u;
            ys[i] = 20 - sin(u * 2.6f) * 70 * r * e.s * 0.6f - u * 30 * r - sin(tick * 0.08f + u * 3) * 4;
        }
        stroke(18 * e.s * 0.6f); col(INK, a);
        path.reset(); path.moveTo(xs[0], ys[0]); for (int i = 1; i < n; i++) path.lineTo(xs[i], ys[i]); c.drawPath(path, pt);
        stroke(14 * e.s * 0.6f); col(bodyC, a); c.drawPath(path, pt);
        stroke(4); col(0xFF9FD8C8, (int) (a * 0.7f)); c.drawPath(path, pt);
        float hx = xs[n - 1], hy = ys[n - 1];
        fill(); col(bodyC, a); c.drawOval(new RectF(hx - 16, hy - 12, hx + 16, hy + 10), pt);
        stroke(2); col(INK, a); c.drawOval(new RectF(hx - 16, hy - 12, hx + 16, hy + 10), pt);
        float jaw = e.wind > 0 ? 6 + wind * 8 : 3;
        fill(); col(0xFF8A1A1A, a); c.drawRect(hx + e.face * 4 - 8, hy + 2, hx + e.face * 4 + 8, hy + 2 + jaw, pt);
        col(0xFFFFFFFF, a); c.drawCircle(hx + e.face * 6, hy - 5, 3, pt);
        col(DMG, a); c.drawCircle(hx + e.face * 7, hy - 5, 1.6f, pt);
        stroke(2); col(INK, a); c.drawLine(hx - e.face * 6, hy - 10, hx - e.face * 14, hy - 20, pt);
        fill(); col(0xFF2F8BC9, 160); c.drawRect(e.x - 70, 16, e.x + 70, 32, pt);
    }

    private void drawEnemy(Canvas c, Enemy e) {
        boolean sea = e.type == 14;
        if (sea) drawSerpent(c, e);
        else {
            float al = e.dead ? 1 - Math.max(0, (e.dt - 50) / 30f) : 1;
            int tint = e.freeze > 0 ? 0xFF5FA8D8 : e.flash > 0 ? 0xFFFF5A4A : e.slow > 0 ? 0xFF8A7A4A : 0;
            float rot = e.dead ? Math.min(1.5f, e.dt * 0.09f) : 0;
            drawStick(c, e.x, e.y, e.s, e.face, ECOLR[e.type], poseE(e), EHAT[e.type], EWEP[e.type], e.y >= -1, rot, al, tint, e.type == 13);
            if (e.freeze > 0) {
                fill(); col(0xFFBFEFFF, 110); c.drawRect(e.x - 16 * e.s, e.y - 76 * e.s, e.x + 16 * e.s, e.y, pt);
                stroke(1.5f); col(0xFFFFFFFF, 200); c.drawRect(e.x - 16 * e.s, e.y - 76 * e.s, e.x + 16 * e.s, e.y, pt);
            }
            if (EBEH[e.type] == 5 && e.wind > 0) { fill(); col(0xFFFFF4A0, 180); c.drawCircle(e.x + e.face * 20, e.y - 70 * e.s, 6 + (1 - e.wind / (float) e.windMax) * 6, pt); }
        }
        if (!e.dead && (!sea || e.rise > 0.5f)) {
            boolean boss = isBoss(e.type) || sea;
            float ty = sea ? 20 - 110 : e.y - 84 * e.s;
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(boss ? 12 : 10);
            outlineText(c, EN[e.type] + " Lv." + e.lv, e.x, ty - 6, boss ? 0xFFFFD23A : (e.lv > lv + 8 ? 0xFFFF7A6A : 0xFFFFFFFF));
            if (e.hp < e.max || e.aggro) hpBar(c, e.x - 22 * e.s, ty - 2, 44 * e.s, 4, e.hp / (float) e.max, DMG);
            if (e.wind > 0 && e.wind < 14) { pt.setTextSize(18); outlineText(c, "!", e.x, ty - 18, 0xFFFF4A3A); }
        }
    }

    private void drawNpc(Canvas c, int i) {
        float x = npcX(i);
        float[] p = basePose();
        p[FUA] = 0.25f + sin(tick * 0.05f + i) * 0.15f;
        int kind = NPCS[i][2];
        int hat = kind == 2 ? 7 : kind == 1 ? 3 : kind == 3 ? 5 : kind == 4 ? 10 : kind == 5 ? 11 : NPCS[i][0] == 4 ? 4 : 8;
        int face = px < x ? -1 : 1;
        boolean haki = kind == 3;
        if (kind == 3) { p[FUA] = 1.2f; p[FFA] = 2.6f; }
        drawStick(c, x, 0, 1, face, 0xFF4A3B30, p, hat, kind == 1 ? 1 : 0, true, 0, 1, 0, haki);
        pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(10);
        outlineText(c, npcName(i), x, -84, 0xFFFFF2C8);
        if (kind == 0 && questIdx < 0 && lv >= ISL_LV[NPCS[i][0]]) { pt.setTextSize(20); outlineText(c, "!", x, -98 + sin(tick * 0.1f) * 3, EXPY); }
    }

    // ================= 렌더: 배경 =================
    private float islBlend() {           // 현재 위치의 섬 테마 (실수: 섬 사이 바다에선 보간)
        int i = islAt(camX + W / 2);
        if (i >= 0) return i;
        int s = seaAt(camX + W / 2);
        if (s < 0) return 0;
        return s + clamp((camX + W / 2 - islX1(s)) / (islX0(s + 1) - islX1(s)), 0, 1);
    }
    private void drawWorld(Canvas c) {
        float b = islBlend();
        int i0 = (int) Math.floor(b), i1 = Math.min(6, i0 + 1);
        float t = b - i0;
        int top = lerpColor(SKY[i0][0], SKY[i1][0], t), bot = lerpColor(SKY[i0][1], SKY[i1][1], t);
        fill(); pt.setShader(new LinearGradient(0, 0, 0, H, top, bot, Shader.TileMode.CLAMP)); col(0xFFFFFFFF, 255);
        c.drawRect(0, 0, W, H, pt); pt.setShader(null);
        boolean dark = b > 5.5f;
        col(dark ? 0xFFFFB88A : 0xFFFFF6D0, 255); c.drawCircle(W * 0.82f, 62, b > 1.5f && b < 2.5f ? 34 : 26, pt);
        col(0xFFFFFFFF, 80); c.drawCircle(W * 0.82f, 62, 38, pt);
        for (float[] cl : clouds) {
            float x = ((cl[0] - camX * 0.15f) % (W + 300) + W + 300) % (W + 300) - 150, y = cl[1], k = cl[2];
            col(dark ? 0xFF8A5A5A : 0xFFFFFFFF, 220);
            c.drawOval(new RectF(x, y, x + 70 * k, y + 22 * k), pt);
            c.drawOval(new RectF(x + 18 * k, y - 12 * k, x + 54 * k, y + 14 * k), pt);
        }
        float hor = gy - 40 - camY * 0.3f;
        col(dark ? 0xFF3A5A7A : 0xFF4FA7DA, 255); c.drawRect(0, hor, W, H, pt);
        stroke(1.5f); col(0xFFFFFFFF, 70);
        for (int i = 0; i < 6; i++) {
            float yy = hor + 6 + i * 9, off = ((tick * (0.3f + i * 0.1f) - camX * (0.2f + i * 0.05f)) % 60 + 60) % 60;
            for (float xx = -60 + off; xx < W; xx += 60) c.drawLine(xx, yy, xx + 18, yy, pt);
        }
        fill(); col(dark ? 0xFF5A4A5A : 0xFF8DBFD6, 255);
        float off = camX * 0.25f;
        for (int i = 0; i < 4; i++) {
            float bx = i * 700 - off % 2800;
            if (bx < -400) bx += 2800;
            c.drawOval(new RectF(bx, hor - 18, bx + 260, hor + 10), pt);
        }

        c.save();
        c.translate(-camX, gy - camY);
        for (int i = 0; i < 7; i++) drawIsland(c, i);
        for (int s = 0; s < 6; s++) {
            float a = islX1(s), bb = islX0(s + 1);
            if (bb < camX - 20 || a > camX + W + 20) continue;
            fill(); col(0xFF2F8BC9, 255); c.drawRect(a, 14, bb, H + 300, pt);
            col(0xFF266FA3, 255); c.drawRect(a, 60, bb, H + 300, pt);
            drawWaveLine(c, Math.max(a, camX - 20), Math.min(bb, camX + W + 20), 14, 0xFFBFE6FF);
        }
        c.restore();
    }

    private void drawIsland(Canvas c, int idx) {
        float x0 = islX0(idx), x1 = islX1(idx);
        if (x1 < camX - 60 || x0 > camX + W + 60) return;
        switch (idx) {
            case 0: for (float hx : new float[]{30, 170, 310}) drawHouse(c, x0 + hx, ((int) hx / 10) % 3); for (float k : new float[]{480, 700, 860}) drawPalm(c, x0 + k, 1); break;
            case 1: for (float k : new float[]{20, 150, 300, 430, 560, 690, 820}) drawPalm(c, x0 + k, 1.3f); drawBushes(c, x0, x1, 0xFF2E7A35); break;
            case 2: drawPyramid(c, x0 + 520); for (float k : new float[]{60, 330, 450, 780}) drawCactus(c, x0 + k); break;
            case 3: for (float k : new float[]{30, 170, 360, 520, 700, 860}) drawPine(c, x0 + k); break;
            case 4: drawFort(c, x0 + 420, x0 + 880); for (float k : new float[]{40, 300}) drawPalm(c, x0 + k, 1); break;
            case 5: drawTemple(c, x0 + 500); break;
            case 6: drawDarkFort(c, x0 + 380, x0 + 880); break;
        }
        boolean sky = idx == 5;
        fill(); col(DIRT[idx], 255); c.drawRect(x0, 0, x1, H + 300, pt);
        col(GRASS[idx], 255); c.drawRect(x0, -2, x1, 7, pt);
        if (sky) { col(0xFFFFFFFF, 255); for (float x = x0; x < x1; x += 26) c.drawCircle(x + 13, 4, 15, pt); }
        stroke(2.2f); col(INK, 255); c.drawLine(x0, -2, x1, -2, pt);
        float s0 = Math.max(x0, camX - 20), s1 = Math.min(x1, camX + W + 20);
        if (idx <= 1 || idx == 4) {
            stroke(1.6f); col(0xFF2E6B2E, 140);
            for (float x = s0 - (s0 % 23); x < s1; x += 23) { c.drawLine(x, -2, x - 2, -7, pt); c.drawLine(x + 3, -2, x + 4, -6, pt); }
        }
        fill(); col(0xFF000000, 25);
        for (float x = s0 - (s0 % 61); x < s1; x += 61) { float yy = 24 + (Math.abs(x) % 40); c.drawOval(new RectF(x, yy, x + 14, yy + 6), pt); }
        stroke(2.2f); col(INK, 255);
        if (idx > 0) { c.drawLine(x0, -2, x0, H + 300, pt); drawDock(c, x0, -1); }
        if (idx < 6) { c.drawLine(x1, -2, x1, H + 300, pt); drawDock(c, x1, 1); }
        // 섬 이름 표지판
        float sx = x0 + 20;
        stroke(3); col(0xFF6B4423, 255); c.drawLine(sx, 0, sx, -34, pt);
        fill(); col(0xFFD9B98A, 255); c.drawRect(sx - 4, -46, sx + 70, -30, pt);
        stroke(1.6f); col(INK, 255); c.drawRect(sx - 4, -46, sx + 70, -30, pt);
        pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(9); fill(); col(INK, 255); c.drawText(ISL[idx], sx, -35, pt);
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
        float st = x0 - (x0 % 8);
        for (float x = st; x <= x1; x += 8) {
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
    private void drawBushes(Canvas c, float x0, float x1, int color) {
        fill(); col(color, 255);
        for (float x = Math.max(x0, camX - 40); x < Math.min(x1, camX + W + 40); x += 90) {
            float bx = x - (x % 90) + 30;
            c.drawCircle(bx, -6, 12, pt); c.drawCircle(bx + 14, -8, 14, pt); c.drawCircle(bx + 28, -5, 10, pt);
        }
    }
    private void drawCactus(Canvas c, float x) {
        stroke(9); col(0xFF4F8A3A, 255);
        c.drawLine(x, 0, x, -52, pt); c.drawLine(x, -26, x - 14, -26, pt); c.drawLine(x - 14, -26, x - 14, -40, pt); c.drawLine(x, -34, x + 12, -34, pt); c.drawLine(x + 12, -34, x + 12, -46, pt);
        stroke(1.4f); col(INK, 160); c.drawLine(x - 4, 0, x - 4, -52, pt); c.drawLine(x + 4, 0, x + 4, -52, pt);
    }
    private void drawPyramid(Canvas c, float x) {
        fill(); col(0xFFE0B870, 255);
        path.reset(); path.moveTo(x - 140, 0); path.lineTo(x, -130); path.lineTo(x + 140, 0); path.close(); c.drawPath(path, pt);
        col(0xFFC89A50, 255); path.reset(); path.moveTo(x, -130); path.lineTo(x + 140, 0); path.lineTo(x + 30, 0); path.close(); c.drawPath(path, pt);
        stroke(2); col(INK, 255); path.reset(); path.moveTo(x - 140, 0); path.lineTo(x, -130); path.lineTo(x + 140, 0); c.drawPath(path, pt);
        stroke(1); col(0xFF000000, 50); for (float y = -110; y < 0; y += 20) { float hw = 140 * (1 + y / 130f); c.drawLine(x - hw, y, x + hw, y, pt); }
    }
    private void drawPine(Canvas c, float x) {
        stroke(5); col(0xFF6B4423, 255); c.drawLine(x, 0, x, -24, pt);
        for (int i = 0; i < 3; i++) {
            float y = -20 - i * 22, w = 30 - i * 7;
            fill(); col(0xFF2E5A3E, 255);
            path.reset(); path.moveTo(x - w, y); path.lineTo(x, y - 34); path.lineTo(x + w, y); path.close(); c.drawPath(path, pt);
            col(0xFFFFFFFF, 255); path.reset(); path.moveTo(x - w * 0.5f, y - 17); path.lineTo(x, y - 34); path.lineTo(x + w * 0.5f, y - 17); path.close(); c.drawPath(path, pt);
            stroke(1.4f); col(INK, 200); path.reset(); path.moveTo(x - w, y); path.lineTo(x, y - 34); path.lineTo(x + w, y); path.close(); c.drawPath(path, pt);
        }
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
        flag(c, x0 + 200, -84, 0xFFFFFFFF, 0xFF2B5EA8, false);
    }
    private void drawDarkFort(Canvas c, float x0, float x1) {
        fill(); col(0xFF2A2226, 255); c.drawRect(x0, -90, x1, 0, pt);
        for (float x = x0; x < x1; x += 30) c.drawRect(x, -106, x + 16, -90, pt);
        col(0xFF3A2E34, 255); c.drawRect(x0 + 180, -150, x0 + 260, -90, pt);
        stroke(2); col(0xFF000000, 255); c.drawRect(x0, -90, x1, 0, pt);
        fill(); col(0xFFFF8A3A, 200); for (float x = x0 + 40; x < x1 - 20; x += 90) c.drawRect(x, -60, x + 10, -46, pt);
        flag(c, x0 + 220, -150, 0xFF111111, 0xFFFFFFFF, true);
    }
    private void flag(Canvas c, float x, float y, int cloth, int mark, boolean skull) {
        stroke(2.5f); col(INK, 255); c.drawLine(x, y, x, y - 66, pt);
        fill(); col(cloth, 255);
        float w = sin(tick * 0.1f) * 3;
        path.reset(); path.moveTo(x, y - 66); path.lineTo(x + 46, y - 60 + w); path.lineTo(x + 44, y - 36 - w); path.lineTo(x, y - 40); path.close(); c.drawPath(path, pt);
        stroke(1.4f); col(INK, 255); c.drawPath(path, pt);
        fill(); col(mark, 255);
        if (skull) {
            c.drawCircle(x + 22, y - 54, 6, pt);
            stroke(2.2f); c.drawLine(x + 13, y - 46, x + 31, y - 40, pt); c.drawLine(x + 31, y - 46, x + 13, y - 40, pt);
            fill(); col(cloth, 255); c.drawCircle(x + 20, y - 55, 1.5f, pt); c.drawCircle(x + 24, y - 55, 1.5f, pt);
        } else c.drawCircle(x + 22, y - 52, 6, pt);
    }
    private void drawTemple(Canvas c, float x) {
        fill(); col(0xFFF8F8F2, 255); c.drawRect(x - 120, -12, x + 120, 0, pt);
        for (int i = 0; i < 5; i++) { float cx = x - 100 + i * 50; c.drawRect(cx - 7, -92, cx + 7, -12, pt); }
        path.reset(); path.moveTo(x - 130, -92); path.lineTo(x, -124); path.lineTo(x + 130, -92); path.close(); c.drawPath(path, pt);
        stroke(1.8f); col(INK, 255);
        c.drawRect(x - 120, -12, x + 120, 0, pt); c.drawPath(path, pt);
        for (int i = 0; i < 5; i++) { float cx = x - 100 + i * 50; c.drawRect(cx - 7, -92, cx + 7, -12, pt); }
        fill(); col(0xFFFFE27A, 255); c.drawCircle(x, -104, 6, pt);
    }

    // ================= 렌더: 공격/이펙트 =================
    private void drawAtks(Canvas c) {
        for (Atk a : atks) {
            if (a.delay > 0) continue;
            int ec = ECOL[a.elem];
            switch (a.kind) {
                case 2: {
                    fill(); col(ECOL[2], 255);
                    path.reset(); path.moveTo(a.x + a.face * 22, a.y); path.lineTo(a.x - a.face * 18, a.y - 6); path.lineTo(a.x - a.face * 12, a.y); path.lineTo(a.x - a.face * 18, a.y + 6); path.close();
                    c.drawPath(path, pt); stroke(1.6f); col(0xFFFFFFFF, 255); c.drawPath(path, pt); break;
                }
                case 3: { stroke(5); col(ECOL[3], 200); c.drawLine(a.x - a.face * 24, a.y, a.x + a.face * 20, a.y, pt); stroke(2); col(0xFFFFFFFF, 255); c.drawLine(a.x - a.face * 20, a.y, a.x + a.face * 22, a.y, pt); break; }
                case 4: { fill(); col(0xFF2A2A2A, 255); c.drawCircle(a.x, a.y, 3.2f, pt); stroke(1.2f); col(0xFFFFE08A, 180); c.drawLine(a.x - a.face * 14, a.y, a.x, a.y, pt); break; }
                case 5: {
                    fill(); col(0xFFEADBC0, 220);
                    path.reset(); path.moveTo(a.x - 16, a.y + 14); path.quadTo(a.x + a.face * 4, a.y - 26, a.x + 16, a.y + 14); path.close();
                    c.drawPath(path, pt); stroke(1.8f); col(INK, 200); c.drawPath(path, pt); break;
                }
                case 6: {
                    float k = Math.min(1, a.age / 6f) * Math.min(1, a.life / 8f);
                    int oc = a.elem == 0 || a.elem == 1 ? 0xFFFF7A22 : ec;
                    fill(); col(oc, (int) (150 * k)); c.drawRect(a.x - 24 * k, a.y - 65, a.x + 24 * k, a.y + 65, pt);
                    col(lerpColor(oc, 0xFFFFFFFF, 0.55f), (int) (200 * k)); c.drawRect(a.x - 11 * k, a.y - 65, a.x + 11 * k, a.y + 65, pt);
                    break;
                }
                case 7: {
                    float k = Math.min(1, a.age / 4f), top = a.y + 23 - 46 * k;
                    fill(); col(a.elem == 0 ? 0xFFDDDDDD : ec, 235);
                    path.reset(); path.moveTo(a.x - 14, a.y + 23); path.lineTo(a.x - 2, top); path.lineTo(a.x + 6, top + 14); path.lineTo(a.x + 14, a.y + 23); path.close();
                    c.drawPath(path, pt); stroke(1.8f); col(0xFFFFFFFF, 255); c.drawPath(path, pt); break;
                }
                case 9: crescent(c, a.x, a.y, a.face, 0, 38, a.fromP ? (hakiOn ? 0xFF9A6AC8 : SLASH_COL[sword]) : 0xFFFFE0E0, 230); break;
                case 10: { fill(); col(0xFFFFF4A0, 200); c.drawCircle(a.x, a.y, a.w * 0.6f, pt); col(0xFFFFFFFF, 255); c.drawCircle(a.x, a.y, a.w * 0.3f, pt); stroke(1.4f); col(INK, 200); c.drawCircle(a.x, a.y, a.w * 0.6f, pt); break; }
                case 20: case 23: {
                    float r = a.w / 2;
                    if (a.elem == 8) { fill(); col(0xFF2A2A2A, 255); c.drawCircle(a.x, a.y, r * 0.8f, pt); stroke(2); col(0xFFFF8A3A, 255); c.drawLine(a.x, a.y - r * 0.8f, a.x + 4, a.y - r * 1.3f, pt); break; }
                    fill(); col(ec, a.elem == 5 ? 255 : 220); c.drawCircle(a.x, a.y, r, pt);
                    col(a.elem == 5 ? 0xFF14051E : lerpColor(ec, 0xFFFFFFFF, 0.6f), 255); c.drawCircle(a.x, a.y, r * 0.55f, pt);
                    stroke(1.6f); col(a.elem == 5 ? 0xFFB070E0 : INK, 200); c.drawCircle(a.x, a.y, r, pt);
                    break;
                }
                case 21: {
                    float k = a.life / 14f;
                    fill(); col(ec, (int) (200 * k)); c.drawRect(a.x - a.w / 2, a.y - 16 * k, a.x + a.w / 2, a.y + 16 * k, pt);
                    col(0xFFFFFFFF, (int) (255 * k)); c.drawRect(a.x - a.w / 2, a.y - 5 * k, a.x + a.w / 2, a.y + 5 * k, pt);
                    break;
                }
                case 22: {
                    float k = Math.min(1, a.age / 8f);
                    fill(); col(0xFF14051E, (int) (200 * k)); c.drawCircle(a.x, a.y, 26 * k, pt);
                    stroke(3); col(ec, (int) (230 * k));
                    for (int i = 0; i < 3; i++) c.drawArc(new RectF(a.x - 40 - i * 14, a.y - 30 - i * 10, a.x + 40 + i * 14, a.y + 30 + i * 10), tick * 9 + i * 120, 90, false, pt);
                    stroke(1.5f); col(0xFFE0B0FF, (int) (200 * k)); c.drawCircle(a.x, a.y, 26 * k, pt);
                    break;
                }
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
                    int cc = f.c == 1 ? (k > 0.66f ? 0xFFFF9A3A : k > 0.33f ? 0xFFD8321C : 0xFF3A1A1A)
                            : f.c == 2 ? (k > 0.5f ? 0xFFC08AF0 : 0xFF5A2A8A)
                            : (k > 0.66f ? 0xFFFFE27A : k > 0.33f ? 0xFFFF8A22 : 0xFFB8321C);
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
                case F_BEAM: {
                    stroke(f.size * k); col(f.c, (int) (200 * k)); c.drawLine(f.x, f.y, f.x2, f.y2, pt);
                    stroke(f.size * 0.35f * k); col(0xFFFFFFFF, (int) (255 * k)); c.drawLine(f.x, f.y, f.x2, f.y2, pt); break;
                }
                case F_PUFF: {
                    float r = f.size * (1.6f - k * 0.6f);
                    fill(); col(f.c, (int) (200 * k)); c.drawCircle(f.x, f.y, r, pt);
                    stroke(1); col(INK, (int) (60 * k)); c.drawCircle(f.x, f.y, r, pt); break;
                }
                case F_SPEED: stroke(1.6f); col(f.c, (int) (180 * k)); c.drawLine(f.x - 26, f.y, f.x + 26, f.y, pt); break;
                case F_SNOW: fill(); col(0xFFFFFFFF, 220); c.drawCircle(f.x, f.y, f.size, pt); break;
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
    private void drawWorldFruit(Canvas c, WFruit f) {
        float y = -14 + sin(f.t * 0.08f) * 3;
        int cc = ECOL[f.type];
        stroke(1.5f); col(RAR_COL[RARITY[f.type]], 150);
        for (int i = 0; i < 6; i++) { float an = f.t * 0.03f + i * 1.05f; c.drawLine(f.x + cos(an) * 12, y + sin(an) * 12, f.x + cos(an) * 20, y + sin(an) * 20, pt); }
        fill(); col(cc, 255); c.drawCircle(f.x, y, 8, pt);
        stroke(1.2f); col(INK, 200);
        c.drawArc(new RectF(f.x - 5, y - 5, f.x + 5, y + 5), 0, 270, false, pt);
        stroke(1.6f); col(INK, 255); c.drawCircle(f.x, y, 8, pt);
        stroke(2); col(0xFF3E7A2E, 255); c.drawLine(f.x, y - 8, f.x + 3, y - 13, pt);
        fill(); col(0xFF4FA650, 255); c.drawOval(new RectF(f.x + 2, y - 15, f.x + 10, y - 10), pt);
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

    private void drawMinimap(Canvas c) {
        float mw = Math.min(300, W - 480), mx = W / 2 - mw / 2, my = 10;
        if (mw < 120) return;
        fill(); col(0xFF1E4F7A, 200); c.drawRoundRect(new RectF(mx - 4, my - 3, mx + mw + 4, my + 15), 6, 6, pt);
        for (int i = 0; i < 7; i++) {
            float a = mx + islX0(i) / WORLD * mw, b = mx + islX1(i) / WORLD * mw;
            col(i == lastIsland ? 0xFFFFE9A0 : GRASS[i] == 0xFFFFFFFF ? 0xFFEFEFEF : GRASS[i], 255); c.drawRect(a, my + 3, b, my + 9, pt);
        }
        for (WFruit f : wfruits) { col(RAR_COL[RARITY[f.type]], 255); c.drawCircle(mx + f.x / WORLD * mw, my + 6, 2.5f, pt); }
        if (boatX >= 0) { col(0xFF8A5A2B, 255); c.drawRect(mx + boatX / WORLD * mw - 2, my + 9, mx + boatX / WORLD * mw + 2, my + 13, pt); }
        col(DMG, 255); c.drawCircle(mx + px / WORLD * mw, my + 6, 3.6f, pt);
        stroke(1.2f); col(0xFFFFFFFF, 255); c.drawCircle(mx + px / WORLD * mw, my + 6, 3.6f, pt);
        int il = islAt(px);
        pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(9);
        outlineText(c, il >= 0 ? ISL[il] : "먼바다", W / 2, my + 27, 0xFFFFFFFF);
    }

    private void drawHud(Canvas c) {
        fill(); col(0xFF2B2B2B, 255); c.drawCircle(30, 32, 21, pt);
        stroke(2.5f); col(EXPY, 255); c.drawCircle(30, 32, 21, pt);
        pt.setTextAlign(Paint.Align.CENTER);
        fill(); col(0xFFFFFFFF, 255); pt.setTextSize(9); c.drawText("Lv", 30, 25, pt);
        pt.setTextSize(lv >= 100 ? 13 : 15); c.drawText("" + lv, 30, 42, pt);
        slantBar(c, 56, 12, 170, 13, php / maxHp(), HPG);
        slantBar(c, 56, 28, 150, 8, en / maxEn(), hakiOn ? 0xFF8A4FD8 : ENB);
        slantBar(c, 56, 39, 130, 5, lv >= MAX_LV ? 1 : exp / (float) needExp(), EXPY);
        pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(10);
        outlineText(c, "HP " + (int) Math.ceil(php) + " / " + maxHp(), 72, 22, 0xFFFFFFFF);
        fill(); col(EXPY, 255); c.drawCircle(66, 58, 7, pt);
        stroke(1.5f); col(INK, 255); c.drawCircle(66, 58, 7, pt);
        pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(9); fill(); col(INK, 255); c.drawText("B", 66, 61.5f, pt);
        pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(13); outlineText(c, fmt(beli), 78, 63, 0xFFFFF2C8);
        if (questIdx >= 0) {
            int isl = questIdx / 2; boolean bq = questIdx % 2 == 1;
            paper(c, new RectF(10, 72, 186, 106));
            pt.setTextAlign(Paint.Align.LEFT);
            pt.setTextSize(10); fill(); col(BROWN, 255); c.drawText("퀘스트 · " + ISL[isl], 18, 86, pt);
            pt.setTextSize(12); col(INK, 255); c.drawText(EN[bq ? 7 + isl : isl] + " 처치  " + questProg + " / " + (bq ? 1 : 7), 18, 100, pt);
        }
        drawMinimap(c);
        float[] m = bp[B_MENU];
        fill(); col(PAPER, 255); c.drawCircle(m[0], m[1], m[2], pt);
        stroke(2.4f); col(BROWN, 255); c.drawCircle(m[0], m[1], m[2], pt);
        pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(11); fill(); col(BROWN, 255); c.drawText("메뉴", m[0], m[1] + 4, pt);
        if (pts > 0) { col(DMG, 255); c.drawCircle(m[0] + 14, m[1] - 14, 5, pt); }
        if (toastT > 0) {
            float k = Math.min(1, toastT / 20f) * Math.min(1, (130 - toastT) / 10f + 0.2f);
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(toastZ);
            stroke(5); col(INK, (int) (230 * k)); c.drawText(toast, W / 2, H * 0.3f, pt);
            fill(); col(0xFFFFF2C8, (int) (255 * k)); c.drawText(toast, W / 2, H * 0.3f, pt);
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
        drawBtn(c, B_JUMP, onBoat ? "하선" : "점프", "", 0);
        if (!onBoat) drawBtn(c, B_DASH, "대시", "", dashCd / 45f);
        for (int k = 0; k < 3; k++) {
            int[] d = skillDef(k);
            drawBtn(c, B_Z + k, "ZXC".substring(k, k + 1), skillName(k), d[2] > 0 ? cd[slot][k] / (float) d[2] : 0);
        }
        if (hasHaki) drawBtn(c, B_HAKI, "패기", "", 0);
        String[] sl = {STYLE[style].length() > 3 ? STYLE[style].substring(0, 3) : STYLE[style], ownSword() ? SWORD[sword] : "검", "열매"};
        for (int i = 0; i < 3; i++) {
            float[] b = bp[B_S1 + i];
            boolean own = i == 0 || (i == 1 && ownSword()) || (i == 2 && fruit != 0);
            RectF r = new RectF(b[0] - 22, b[1] - 18, b[0] + 22, b[1] + 18);
            fill(); col(slot == i ? PAPER : 0xFF2A2A2A, slot == i ? 255 : 170); c.drawRoundRect(r, 6, 6, pt);
            stroke(slot == i ? 3 : 1.5f); col(slot == i ? BROWN : 0xFFFFFFFF, own ? 255 : 90); c.drawRoundRect(r, 6, 6, pt);
            boolean fr = i == 2 && fruit != 0;
            if (fr) { fill(); col(ECOL[fruit], 255); c.drawCircle(b[0], b[1] - 4, 6, pt); stroke(1.2f); col(INK, 255); c.drawCircle(b[0], b[1] - 4, 6, pt); }
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(fr ? 9 : 10);
            fill(); col(slot == i ? BROWN : 0xFFFFFFFF, own ? 255 : 90);
            c.drawText(fr ? FRUIT[fruit].substring(0, 2) : sl[i], b[0], b[1] + (fr ? 12 : 4), pt);
            pt.setTextSize(8); c.drawText("" + (i + 1), r.left + 6, r.top + 9, pt);
        }
        if (nearNpc >= 0) drawBtn(c, B_TALK, "대화", "", 0);
        else if (canBoat()) drawBtn(c, B_BOAT, "배", "", 0);
    }
    private void drawBtn(Canvas c, int b, String label, String sub, float cdv) {
        float x = bp[b][0], y = bp[b][1], r = bp[b][2];
        boolean down = held[b];
        int accent = (b >= B_Z && b <= B_C && slot == 2 && fruit != 0) ? ECOL[fruit]
                : (b >= B_Z && b <= B_C && slot == 0 && style > 0) ? ECOL[STYLE_ELEM[style]]
                : b == B_HAKI ? (hakiOn ? 0xFF8A4FD8 : 0xFFD8C8E8) : b == B_ATK ? 0xFFFFE9C0 : b == B_BOAT ? 0xFFE8C9A0 : 0xFFFFFFFF;
        fill(); col(down ? INK : accent, down ? 220 : 180); c.drawCircle(x, y, r, pt);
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
        pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(12.5f); fill(); col(0xFF2A1B0E, en ? 255 : 110);
        c.drawText(s, r.centerX(), r.centerY() + 5, pt);
        if (en) { pBtn.add(r); pAct.add(act); }
    }
    private void panelTap(float x, float y) {
        for (int i = 0; i < pBtn.size(); i++) if (pBtn.get(i).contains(x, y)) { doAct(pAct.get(i)); return; }
    }
    private void doAct(int a) {
        if (a == 900) { menu = M_NONE; return; }
        if (a == 901) { state = PLAY; respawnPlayer(); showToast(ISL[lastIsland], 30); return; }
        if (a == 902) { resetSave(); state = PLAY; respawnPlayer(); showToast(ISL[0], 30); return; }
        if (a >= 100 && a < 200) { questIdx = a - 100; questProg = 0; menu = M_NONE; showToast("퀘스트 수락!", 20); save(); return; }
        if (a == 200) { questIdx = -1; questProg = 0; save(); return; }
        if (a >= 300 && a < 303) {                       // 검 구매/장착
            int s = a - 300;
            if ((swordOwn & (1 << s)) == 0) {
                if (beli < SWORD_COST[s] || lv < SWORD_LV[s]) return;
                beli -= SWORD_COST[s]; swordOwn |= 1 << s; showToast(SWORD[s] + " 획득!", 22);
            }
            sword = s; slot = 1; save(); return;
        }
        if (a >= 400 && a < 402) {                       // 열매 뽑기
            int tier = a - 400;
            if (beli < GACHA_COST[tier]) return;
            beli -= GACHA_COST[tier];
            pickFruit = rollFruit(tier); menu = M_FRUIT; save(); return;
        }
        if (a == 410) {                                  // 열매 먹기
            fruit = pickFruit; slot = 2; cd[2][0] = cd[2][1] = cd[2][2] = 0;
            showToast(FRUIT[fruit] + "을(를) 먹었다! [" + RAR_NAME[RARITY[fruit]] + "]", 20); menu = M_NONE; save(); return;
        }
        if (a == 411) { menu = M_NONE; return; }
        if (a == 420) { if (beli >= HAKI_COST && lv >= HAKI_LV) { beli -= HAKI_COST; hasHaki = true; showToast("무장색 패기 습득!", 22); save(); } return; }
        if (a == 421) { if (beli >= OBS_COST && lv >= OBS_LV) { beli -= OBS_COST; hasObs = true; showToast("견문색 패기 습득! (20% 회피)", 20); save(); } return; }
        if (a >= 430 && a < 434) {                       // 격투 스타일
            int s = a - 430;
            if ((styleOwn & (1 << s)) == 0) {
                if (beli < STYLE_COST[s] || lv < STYLE_LV[s]) return;
                beli -= STYLE_COST[s]; styleOwn |= 1 << s; showToast(STYLE[s] + " 습득!", 22);
            }
            style = s; slot = 0; cd[0][0] = cd[0][1] = cd[0][2] = 0; save(); return;
        }
        if (a >= 500 && a < 504 && pts > 0) {
            int n = Math.min(pts, 1);
            pts -= n;
            if (a == 500) sMel += n; else if (a == 501) { sDef += n; php += 12 * n; } else if (a == 502) sSwd += n; else sFru += n;
            save(); return;
        }
        if (a >= 510 && a < 514 && pts > 0) {           // +10
            int n = Math.min(pts, 10);
            pts -= n;
            if (a == 510) sMel += n; else if (a == 511) { sDef += n; php += 12 * n; } else if (a == 512) sSwd += n; else sFru += n;
            save(); return;
        }
        if (a == 520) { for (int i = 1; i <= 3; i++) { int s = (style + i) % 4; if ((styleOwn & (1 << s)) != 0) { style = s; break; } } cd[0][0] = cd[0][1] = cd[0][2] = 0; save(); return; }
        if (a == 521) { for (int i = 1; i <= 3; i++) { int s = (sword + i) % 3; if ((swordOwn & (1 << s)) != 0) { sword = s; break; } } save(); }
    }

    private void drawPanels(Canvas c) {
        pBtn.clear(); pAct.clear();
        if (state == TITLE) {
            fill(); col(0xFF000000, 90); c.drawRect(0, 0, W, H, pt);
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(46);
            stroke(7); col(INK, 255); c.drawText("스틱 피스", W / 2, H * 0.28f, pt);
            fill(); col(0xFFFFF2C8, 255); c.drawText("스틱 피스", W / 2, H * 0.28f, pt);
            pt.setTextSize(13); outlineText(c, "열매를 먹고, 배를 몰고, 일곱 개의 섬을 정복하라", W / 2, H * 0.28f + 28, 0xFFFFFFFF);
            float bw = 230;
            pButton(c, new RectF(W / 2 - bw / 2, H * 0.47f, W / 2 + bw / 2, H * 0.47f + 40), lv > 1 || beli > 0 ? "이어하기  (Lv." + lv + " · " + ISL[lastIsland] + ")" : "출항하기", 901, true);
            pButton(c, new RectF(W / 2 - bw / 2, H * 0.47f + 52, W / 2 + bw / 2, H * 0.47f + 92), "처음부터", 902, true);
            return;
        }
        if (menu == M_NONE) return;
        fill(); col(0xFF000000, 80); c.drawRect(0, 0, W, H, pt);
        float pw = Math.min(520, W - 40), ph = 320;
        RectF r = new RectF(W / 2 - pw / 2, H / 2 - ph / 2, W / 2 + pw / 2, H / 2 + ph / 2);
        paper(c, r);
        float lx = r.left + 22, y = r.top + 32, rx = r.right - 22;
        pt.setTextAlign(Paint.Align.LEFT);
        RectF closeR = new RectF(W / 2 - 60, r.bottom - 44, W / 2 + 60, r.bottom - 12);

        if (menu == M_FRUIT) {
            pt.setTextSize(18); fill(); col(BROWN, 255); c.drawText("열매를 손에 넣었다!", lx, y, pt);
            fill(); col(ECOL[pickFruit], 255); c.drawCircle(W / 2, r.top + 110, 28, pt);
            stroke(2.5f); col(INK, 255); c.drawCircle(W / 2, r.top + 110, 28, pt);
            stroke(1.6f); c.drawArc(new RectF(W / 2 - 16, r.top + 94, W / 2 + 16, r.top + 126), 0, 280, false, pt);
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(20); fill(); col(INK, 255); c.drawText(FRUIT[pickFruit], W / 2, r.top + 166, pt);
            pt.setTextSize(13); col(RAR_COL[RARITY[pickFruit]] == 0xFFDDDDDD ? 0xFF777777 : RAR_COL[RARITY[pickFruit]], 255);
            c.drawText("[" + RAR_NAME[RARITY[pickFruit]] + "]   " + FS_NAME[pickFruit][0] + " · " + FS_NAME[pickFruit][1] + " · " + FS_NAME[pickFruit][2], W / 2, r.top + 186, pt);
            col(INK, 255); pt.setTextSize(11);
            c.drawText(fruit != 0 ? "먹으면 지금 열매(" + FRUIT[fruit] + ")는 사라진다." : "열매 능력자는 바다에서 헤엄칠 수 없다.", W / 2, r.top + 206, pt);
            pButton(c, new RectF(lx, r.bottom - 92, W / 2 - 8, r.bottom - 56), "먹는다", 410, true);
            pButton(c, new RectF(W / 2 + 8, r.bottom - 92, rx, r.bottom - 56), "버린다", 411, true);
            return;
        }
        if (menu == M_STATS) {
            pt.setTextSize(18); fill(); col(BROWN, 255); c.drawText("메뉴", lx, y, pt);
            pt.setTextSize(11.5f); col(INK, 255);
            c.drawText("Lv." + lv + "   포인트 " + pts + "   ·   " + FRUIT[fruit] + (fruit > 0 ? " [" + RAR_NAME[RARITY[fruit]] + "]" : "") + "   ·   패기: "
                    + (hasHaki ? "무장색 " : "") + (hasObs ? "견문색" : "") + (!hasHaki && !hasObs ? "없음" : ""), lx, y + 20, pt);
            String[] nm = {"근력 (격투)", "체력 (HP·방어)", "검술 (검)", "열매 (열매 스킬)"};
            int[] v = {sMel, sDef, sSwd, sFru};
            for (int i = 0; i < 4; i++) {
                float yy = y + 34 + i * 38;
                pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(13.5f); fill(); col(INK, 255);
                c.drawText(nm[i] + "   " + v[i], lx, yy + 20, pt);
                pButton(c, new RectF(rx - 132, yy, rx - 72, yy + 30), "+1", 500 + i, pts > 0);
                pButton(c, new RectF(rx - 64, yy, rx, yy + 30), "+10", 510 + i, pts > 0);
            }
            float yy = y + 34 + 4 * 38 + 4;
            pButton(c, new RectF(lx, yy, W / 2 - 6, yy + 32), "격투: " + STYLE[style] + "  ▶", 520, Integer.bitCount(styleOwn) > 1);
            pButton(c, new RectF(W / 2 + 6, yy, rx, yy + 32), "검: " + (ownSword() ? SWORD[sword] : "없음") + "  ▶", 521, Integer.bitCount(swordOwn) > 1);
            pButton(c, closeR, "닫기", 900, true);
            return;
        }
        int kind = NPCS[talkNpc][2], par = NPCS[talkNpc][3], isl = NPCS[talkNpc][0];
        pt.setTextSize(18); fill(); col(BROWN, 255); c.drawText(npcName(talkNpc), lx, y, pt);
        pt.setTextSize(12); col(INK, 255);
        switch (kind) {
            case 0: {
                c.drawText(questIdx >= 0 ? "이미 받은 일이 있잖아. 끝내고 와." : ISL[isl] + "의 일거리다. 몇 번이고 받아도 돼.", lx, y + 22, pt);
                int L = ISL_LV[isl];
                int rx0 = (int) ((15 + L * 9) * 10), rx1 = (int) ((15 + (L + 8) * 9) * 14);
                pButton(c, new RectF(lx, y + 40, rx, y + 76), EN[isl] + " 7명 처치  (Lv." + L + "+)   보상 " + fmt(rx0) + " XP", 100 + isl * 2, questIdx < 0 && lv >= L);
                pButton(c, new RectF(lx, y + 86, rx, y + 122), EN[7 + isl] + " 처치  (Lv." + (L + 5) + "+)   보상 " + fmt(rx1) + " XP", 101 + isl * 2, questIdx < 0 && lv >= L + 5);
                if (questIdx >= 0) pButton(c, new RectF(lx, y + 132, rx, y + 166), "지금 퀘스트 포기하기", 200, true);
                break;
            }
            case 1: {
                boolean own = (swordOwn & (1 << par)) != 0;
                c.drawText(SWORD[par] + " — 공격 배율 x" + SWORD_MUL[par] + "   (Lv." + SWORD_LV[par] + "+)", lx, y + 22, pt);
                c.drawText("검을 들면 일섬 · 회전베기 · 비검을 쓸 수 있다.", lx, y + 42, pt);
                pButton(c, new RectF(lx, y + 62, rx, y + 100), own ? (sword == par ? "장착 중" : "장착하기") : SWORD[par] + " 구매  (" + fmt(SWORD_COST[par]) + " B)", 300 + par,
                        own ? sword != par : beli >= SWORD_COST[par] && lv >= SWORD_LV[par]);
                break;
            }
            case 2: {
                c.drawText("무슨 열매가 나올지는 나도 몰라. 한 번에 " + fmt(GACHA_COST[par]) + " 베리.", lx, y + 22, pt);
                c.drawText(par == 0 ? "확률  일반 55% · 희귀 35% · 전설 10%" : "확률  일반 25% · 희귀 45% · 전설 30%", lx, y + 42, pt);
                for (int i = 1; i <= 10; i++) {
                    float cx = lx + 12 + ((i - 1) % 5) * ((rx - lx) / 5), cy = y + 70 + ((i - 1) / 5) * 30;
                    fill(); col(ECOL[i], 255); c.drawCircle(cx, cy, 8, pt);
                    stroke(1.4f); col(INK, 255); c.drawCircle(cx, cy, 8, pt);
                    fill(); col(RARITY[i] == 2 ? 0xFFB07A10 : RARITY[i] == 1 ? 0xFF2A6AA8 : INK, 255);
                    pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(10); c.drawText(FRUIT[i].replace(" 열매", ""), cx + 12, cy + 4, pt);
                }
                pButton(c, new RectF(lx, y + 136, rx, y + 172), "열매 뽑기  (" + fmt(GACHA_COST[par]) + " B)", 400 + par, beli >= GACHA_COST[par]);
                break;
            }
            case 3: {
                c.drawText("팔에 의지를 두르는 힘이다. 주먹과 검이 30% 강해진다.", lx, y + 22, pt);
                c.drawText("켜 둔 동안 기력이 계속 줄어든다.   (Lv." + HAKI_LV + "+)", lx, y + 42, pt);
                pButton(c, new RectF(lx, y + 62, rx, y + 100), hasHaki ? "이미 익혔다" : "무장색 패기 배우기  (" + fmt(HAKI_COST) + " B)", 420, !hasHaki && beli >= HAKI_COST && lv >= HAKI_LV);
                break;
            }
            case 4: {
                boolean own = (styleOwn & (1 << par)) != 0;
                c.drawText(STYLE[par] + " — " + ST_NAME[par][0] + " · " + ST_NAME[par][1] + " · " + ST_NAME[par][2], lx, y + 22, pt);
                c.drawText("근력 스탯으로 강해지는 격투 스타일.   (Lv." + STYLE_LV[par] + "+)", lx, y + 42, pt);
                pButton(c, new RectF(lx, y + 62, rx, y + 100), own ? (style == par ? "사용 중" : "이 스타일로 바꾸기") : STYLE[par] + " 배우기  (" + fmt(STYLE_COST[par]) + " B)", 430 + par,
                        own ? style != par : beli >= STYLE_COST[par] && lv >= STYLE_LV[par]);
                break;
            }
            case 5: {
                c.drawText("상대의 기척을 읽는 힘. 공격을 20% 확률로 피한다.", lx, y + 22, pt);
                c.drawText("(Lv." + OBS_LV + "+)", lx, y + 42, pt);
                pButton(c, new RectF(lx, y + 62, rx, y + 100), hasObs ? "이미 익혔다" : "견문색 패기 배우기  (" + fmt(OBS_COST) + " B)", 421, !hasObs && beli >= OBS_COST && lv >= OBS_LV);
                break;
            }
        }
        pButton(c, closeR, "닫기", 900, true);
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
        for (WFruit f : wfruits) if (Math.abs(f.x - camX - W / 2) < W) drawWorldFruit(c, f);
        for (int i = 0; i < NPCS.length; i++) if (Math.abs(npcX(i) - camX - W / 2) < W) drawNpc(c, i);
        if (boatX >= 0 && Math.abs(boatX - camX - W / 2) < W) drawBoat(c, boatX);
        for (Enemy e : enemies) if (Math.abs(e.x - camX - W / 2) < W) drawEnemy(c, e);
        float pa = state == DEAD ? 0.4f : (pInv > 0 && (pInv >> 2) % 2 == 1 ? 0.45f : 1);
        int wep = slot == 1 ? 10 + sword : 0;
        drawStick(c, px, py, 1, pface, INK, pose, 1, wep, pOnG, state == DEAD ? 1.5f : 0, pa, 0, hakiOn);
        if (hakiOn && tick % 4 == 0) addFx(F_SPARK, px + rnd(-10, 10), py - rnd(20, 50), rnd(-1, 1), rnd(-2, -0.5f), 10, 0, 0xFF9A6AC8);
        drawAtks(c);
        drawFx(c);
        for (int s = 0; s < 6; s++) {                  // 물 앞면
            float a = islX1(s), b = islX0(s + 1);
            if (b < camX || a > camX + W) continue;
            fill(); col(0xFF2F8BC9, 150); c.drawRect(Math.max(a, camX - 10), 16, Math.min(b, camX + W + 10), 40, pt);
            drawWaveLine(c, Math.max(a, camX - 10), Math.min(b, camX + W + 10), 16, 0xFFE6F6FF);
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
