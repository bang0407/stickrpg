package com.example.stickrpg;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Random;

/**
 * 스틱 피스 — 킹레거시(구 킹피스) First Sea 구조를 2D 스틱맨으로.
 * 엔진 없이 SurfaceView + Canvas.
 */
public class GameView extends SurfaceView implements SurfaceHolder.Callback, Runnable {

    // ================= 기본 =================
    private Thread thread;
    private volatile boolean running;
    private final SurfaceHolder holder;
    private final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ap = new Paint(Paint.ANTI_ALIAS_FLAG);           // 가산(빛) 블렌딩
    private final Paint gp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint bp2 = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final HashMap<Integer, Bitmap> glowCache = new HashMap<>();
    private Bitmap vignette;
    private final RectF rf = new RectF(0, 0, 0, 0);
    private final Path path = new Path();
    private final Random rng = new Random();
    private final Object lock = new Object();
    private final SharedPreferences sp;
    private volatile float sc = 1, W = 800, H = 400;
    private float gy = 280;

    private static final float G = 0.5f, DECK = 4;
    private static final int INK = 0xFF1B1B1B, PAPER = 0xFFF3E6C8, WOOD = 0xFFC08A4E, BROWN = 0xFF5E3F22,
            HPG = 0xFF58C35A, ENB = 0xFF4AA3FF, EXPY = 0xFFF2C230, DMG = 0xFFE8432E;
    private static final int MAX_LV = 2250;

    // ================= 섬 (킹레거시 First Sea) =================
    private static final int NI = 13;
    private static final String[] ISL = {"시작의 섬", "해적섬", "해군섬", "상어섬", "요리선", "설원섬", "모래왕국", "하늘섬", "거품섬", "사법섬", "좀비섬", "전쟁섬", "어인섬"};
    private static final int[] ISL_LV = {1, 50, 100, 180, 250, 400, 525, 800, 1000, 1250, 1500, 1700, 2000};
    private static final int[] ISL_LV2 = {50, 100, 180, 250, 400, 500, 800, 1000, 1250, 1500, 1700, 2000, 2250};
    private static final float ISL_W = 900, ISL_STEP = 1600, WORLD = ISL_STEP * (NI - 1) + ISL_W;
    private static final int[][] SKY = {{0xFF6EC1EE, 0xFFE3F5FF}, {0xFF68B6E6, 0xFFF1E9D6}, {0xFF5F9FD6, 0xFFDCEBF7}, {0xFF4AA0C8, 0xFFCDEBF0},
            {0xFFF0A868, 0xFFFFE6C8}, {0xFFA9C6DA, 0xFFF0F6FA}, {0xFFE9AE5A, 0xFFFCE8C0}, {0xFF8FD0FF, 0xFFFFFFFF},
            {0xFF8AC8E8, 0xFFE6F6FF}, {0xFF7A8AA8, 0xFFDCE0EA}, {0xFF2E2A3E, 0xFF6A6A7A}, {0xFF6A4A4A, 0xFFD8A87A}, {0xFF1E6A9A, 0xFF8AD0E0}};
    private static final int[] GRASS = {0xFF7CC86A, 0xFF8FB86B, 0xFF7CB86A, 0xFFE6D69A, 0xFF9A6A3A, 0xFFF4F8FB, 0xFFE6CB86, 0xFFFFFFFF,
            0xFF6AB88A, 0xFF9AA0AA, 0xFF4A5A3A, 0xFF8A7A5A, 0xFFE6C8D8};
    private static final int[] DIRT = {0xFFC9965A, 0xFFB8925A, 0xFFB7A48A, 0xFFD8C08A, 0xFF7A5230, 0xFFAFB8C2, 0xFFD8B26E, 0xFFD6E8F7,
            0xFF7A9A8A, 0xFF6A6E78, 0xFF3A3A30, 0xFF6A5A4A, 0xFFB89AB0};
    private static float islX0(int i) { return i * ISL_STEP; }
    private static float islX1(int i) { return i * ISL_STEP + ISL_W; }
    private static int islAt(float x) { int i = (int) (x / ISL_STEP); return i >= 0 && i < NI && x <= islX1(i) ? i : -1; }
    private static boolean inSea(float x) { return islAt(x) < 0; }
    private static int seaAt(float x) { return inSea(x) ? (int) (x / ISL_STEP) : -1; }

    // ================= 원소 =================
    // 0 없음 1 불꽃 2 얼음 3 번개 4 모래 5 어둠 6 빛 7 마그마 8 폭탄 9 중력 10 연기 11 물 12 회전 13 가스 14 눈 15 지진 16 레이저
    private static final int[] ECOL = {0xFFFFFFFF, 0xFFFF6A1F, 0xFF7FD3FF, 0xFFFFE04A, 0xFFD9B36A, 0xFF6A2A8A, 0xFFFFF4A0,
            0xFFD8321C, 0xFF555555, 0xFF8A4FD8, 0xFFA8A8A8, 0xFF3FA0FF, 0xFFDDE0F0, 0xFFB08AE0, 0xFFF4FAFF, 0xFFEFEFD8, 0xFFFF4A4A};

    // ================= 열매 (킹 레거시 1st Sea 기준) =================
    private static final String[] FRUIT = {"없음", "스핀 열매", "폭탄 열매", "연기 열매", "모래 열매", "얼음 열매", "어둠 열매", "마그마 열매",
            "럼블 열매", "불꽃 열매", "빛 열매", "가스 열매", "눈 열매", "지진 열매", "중력 열매"};
    private static final int NF = 14;
    private static final int[] F_ELEM = {0, 12, 8, 10, 4, 2, 5, 7, 3, 1, 6, 13, 14, 15, 9};
    // 0 커먼 1 언커먼 2 레어 3 에픽 4 레전더리
    private static final int[] F_RAR = {0, 0, 0, 1, 2, 3, 2, 3, 3, 3, 3, 3, 3, 3, 2};
    private static final int[] F_PRICE = {0, 1700000, 2100000, 4000000, 5100000, 8100000, 7000000, 10500000, 12250000, 11500000, 12500000, 9250000, 11250000, 10500000, 6750000};
    private static final String[] RAR_NAME = {"커먼", "언커먼", "레어", "에픽", "레전더리"};
    private static final int[] RAR_COL = {0xFFDDDDDD, 0xFF8FE08A, 0xFF6FC3FF, 0xFFC08AFF, 0xFFFFC23A};
    private static final float[] RAR_MUL = {1f, 1.08f, 1.16f, 1.26f, 1.38f};
    private static final int P_PROJ = 0, P_MULTI = 1, P_PILLAR = 2, P_LINE = 3, P_BURST = 4, P_DASH = 5, P_SKY = 6, P_BEAM = 7, P_PULL = 8, P_TP = 9,
            P_PUNCH = 10, P_RAPID = 11, P_SWDASH = 12, P_SPIN = 13, P_WAVE = 14, P_FLY = 15, P_BUFF = 16, P_HEAL = 17, P_SPREAD = 18, P_NONE = -1;
    private static final int NS = 5;
    private static final int[] X_ = {P_NONE, 0, 0, 0};
    // {템플릿, 위력x10, 쿨타임(프레임), 요구 스탯}
    private static final int[][][] FS = {
            {X_, X_, X_, X_, X_},
            {{P_PROJ, 14, 180, 0}, X_, X_, X_, X_},
            {{P_PROJ, 12, 300, 0}, {P_PUNCH, 18, 420, 25}, {P_MULTI, 11, 600, 50}, {P_BURST, 22, 900, 100}, {P_DASH, 12, 300, 150}},
            {{P_BURST, 10, 210, 0}, {P_PROJ, 13, 210, 100}, {P_LINE, 11, 420, 200}, {P_MULTI, 15, 600, 300}, X_},
            {{P_MULTI, 10, 300, 0}, {P_LINE, 11, 420, 50}, {P_PULL, 7, 480, 250}, {P_BURST, 22, 840, 500}, {P_FLY, 0, 330, 100}},
            {{P_PROJ, 14, 360, 0}, {P_MULTI, 12, 480, 50}, {P_LINE, 13, 900, 100}, {P_BURST, 20, 900, 150}, {P_DASH, 12, 600, 125}},
            {{P_MULTI, 11, 300, 0}, {P_PULL, 7, 420, 25}, {P_PILLAR, 9, 540, 75}, {P_PROJ, 24, 780, 150}, {P_SKY, 30, 960, 2500}},
            {{P_PROJ, 16, 360, 0}, {P_MULTI, 13, 420, 25}, {P_LINE, 13, 540, 50}, {P_SKY, 24, 900, 75}, {P_FLY, 0, 600, 100}},
            {{P_PROJ, 13, 300, 0}, {P_BEAM, 17, 480, 100}, {P_SKY, 20, 600, 300}, {P_BURST, 26, 960, 750}, {P_TP, 16, 420, 500}},
            {{P_PROJ, 15, 360, 0}, {P_PILLAR, 9, 480, 50}, {P_MULTI, 13, 360, 150}, {P_SKY, 26, 720, 300}, {P_FLY, 0, 360, 100}},
            {{P_PROJ, 13, 330, 0}, {P_BEAM, 17, 390, 25}, {P_TP, 18, 450, 50}, {P_SKY, 22, 630, 100}, {P_FLY, 0, 270, 150}},
            {{P_WAVE, 15, 360, 0}, {P_BEAM, 16, 480, 150}, {P_BURST, 22, 360, 500}, {P_PULL, 9, 1440, 700}, {P_FLY, 0, 900, 100}},
            {{P_BEAM, 14, 300, 0}, {P_PROJ, 18, 900, 250}, {P_BURST, 20, 600, 500}, {P_SKY, 26, 900, 1500}, {P_TP, 14, 600, 300}},
            {{P_PROJ, 15, 240, 0}, {P_LINE, 15, 480, 200}, {P_BEAM, 20, 420, 300}, {P_BURST, 26, 1500, 400}, {P_SKY, 34, 2400, 1500}},
            {{P_LINE, 12, 300, 0}, {P_SKY, 20, 600, 50}, {P_FLY, 0, 450, 100}, {P_SKY, 24, 1080, 150}, {P_PROJ, 28, 1200, 250}}};
    private static final String[][] FS_NAME = {{"", "", "", "", ""},
            {"스핀", "", "", "", ""}, {"샷", "펀치", "트리플", "익스플로전", "봄 대시"}, {"화이트 아웃", "화이트 스네이크", "화이트 플로어", "화이트 히드라", ""},
            {"샌드 불릿", "샌드 스파이크", "퀵샌드", "샌드 스톰", "샌드 플라이"}, {"아이스 피전", "아이스 배라지", "아이스 스파이크", "아이스 플로어", "아이스 서프"},
            {"스톤 배라지", "블랙홀", "다크 토네이도", "다크 볼", "다크 포레이"}, {"마그마 피스트", "마그마 하운드", "마그마 플로어", "마그마 메테오", "마그마 플라이"},
            {"일렉트릭 샷", "썬더 빔", "스카이 썬더", "블랙 볼", "일렉트로포트"}, {"플레임 피스트", "인페르노 필라", "파이어플라이", "파이어 엠퍼러", "플레임 플라이"},
            {"라이트 불릿", "라이트 매그넘", "라이트 미러", "라이트 배라지", "라이트 플라이"}, {"파이어리 컷", "가스틸", "디토네이트", "가스 존", "플라이"},
            {"스노우 브레스", "임프리즌 볼", "스노우스톰", "프리고키네시스", "트랜스퍼"}, {"크랙 볼", "스맥 플로어", "디스트로이어", "더블 웨이브", "퀴버 더 월드"},
            {"플로어", "메테오", "락 플라이", "메테오 레인", "그래비티 락"}};
    private static String fKeys(int f) { return f == 6 || f == 13 || f == 14 ? "ZXCVB" : "ZXCVE"; }

    // ================= 격투 스타일 (요구: 근접 스탯) =================
    private static final String[] STYLE = {"컴뱃", "흑각", "사이보그", "용조권", "수격권"};
    private static final int[] STYLE_LV = {1, 300, 200, 1700, 2000}, STYLE_COST = {0, 150000, 300000, 1250000, 1500000}, STYLE_ELEM = {0, 1, 16, 0, 11};
    private static final int[][][] ST = {
            {{P_PUNCH, 26, 240, 0}, {P_RAPID, 6, 360, 25}, X_, X_, X_},
            {{P_BURST, 18, 300, 0}, {P_WAVE, 15, 360, 50}, {P_TP, 18, 420, 100}, {P_RAPID, 7, 600, 150}, {P_BUFF, 0, 900, 200}},
            {{P_BEAM, 15, 300, 0}, {P_MULTI, 11, 420, 50}, {P_BURST, 17, 540, 100}, {P_SKY, 22, 720, 150}, {P_HEAL, 0, 1200, 200}},
            {{P_WAVE, 17, 300, 0}, {P_BURST, 18, 480, 100}, {P_DASH, 16, 480, 200}, {P_SKY, 24, 720, 300}, X_},
            {{P_BURST, 15, 300, 0}, {P_SPREAD, 12, 600, 150}, {P_PILLAR, 10, 480, 300}, {P_DASH, 17, 600, 400}, X_}};
    private static final String[][] ST_NAME = {{"강펀치", "연타", "", "", ""}, {"콩카세", "샷", "코멧", "래피들리 킥", "아쥬르 플레임"},
            {"레이저 빔", "미사일", "방전", "궤도 포격", "자가 수리"}, {"드래곤 클로", "드래곤 로어", "드래곤 러시", "승룡", ""},
            {"아퀴어스 펄스", "아퀴어스 스프레드", "물기둥", "상어 돌진", ""}};

    // ================= 검 (스킬 2개, 요구: 검 스탯) =================
    private static final String[] SWORD = {"카타나", "타시의 검", "야만 도끼", "상어검", "폴", "파이프", "미니 메이스", "삼도류"};
    private static final float[] SWORD_MUL = {1f, 1.12f, 1.2f, 1.28f, 1.35f, 1.45f, 1.6f, 1.75f};
    private static final int[] SWORD_SHAPE = {0, 0, 1, 0, 2, 3, 4, 5};      // 0 도 1 도끼 2 창 3 파이프 4 철퇴 5 삼도
    private static final int[] SWORD_ELEM = {0, 0, 0, 11, 3, 0, 0, 0};
    private static final int[] SWORD_COL = {0xFFE8EEF4, 0xFFD8E0FF, 0xFFB8B8B8, 0xFF9FD8E8, 0xFFFFD86A, 0xFF8A8A8A, 0xFF7A7A7A, 0xFFEFEFEF};
    private static final int[] SLASH_COL = {0xFFBFE4FF, 0xFFB8C8FF, 0xFFFFD8A8, 0xFF7FD8FF, 0xFFFFE86A, 0xFFE0E0E0, 0xFFFFB86A, 0xFF8AFFB8};
    private static final int[][][] SW_SK = {
            {{P_SWDASH, 18, 300, 0}, {P_SPIN, 9, 420, 50}, X_, X_, X_},
            {{P_WAVE, 18, 300, 0}, {P_SWDASH, 20, 420, 50}, X_, X_, X_},
            {{P_LINE, 16, 360, 0}, {P_SPIN, 11, 480, 100}, X_, X_, X_},
            {{P_SWDASH, 20, 300, 0}, {P_WAVE, 20, 420, 150}, X_, X_, X_},
            {{P_BEAM, 18, 360, 0}, {P_SKY, 22, 480, 200}, X_, X_, X_},
            {{P_PUNCH, 24, 300, 0}, {P_RAPID, 8, 480, 300}, X_, X_, X_},
            {{P_BURST, 22, 360, 0}, {P_LINE, 18, 540, 400}, X_, X_, X_},
            {{P_WAVE, 22, 300, 0}, {P_SPIN, 14, 540, 500}, X_, X_, X_}};
    private static final String[][] SW_NAME = {{"일섬", "회전베기"}, {"섬광베기", "연참"}, {"대지 가르기", "회전 도끼"}, {"상어 이빨", "상어 해일"},
            {"번개 찌르기", "낙뢰"}, {"강타", "연속 강타"}, {"지면 강타", "충격파"}, {"트리플 슬래시", "3도류 템페스트"}};

    // ================= 배 =================
    private static final String[] BOAT = {"작은 배", "범선", "갤리온"};
    private static final int[] BOAT_COST = {0, 250000, 2000000};
    private static final float[] BOAT_SPD = {5, 7.5f, 10};

    private static final int TITLE = 0, PLAY = 1, DEAD = 2;
    private static final int M_NONE = 0, M_TALK = 1, M_STATS = 2, M_FRUIT = 3;
    private int state = TITLE, menu = M_NONE, talkNpc = -1, pickFruit, statsTab, adminPage;
    // 관리자 디버그
    private boolean dGod, dNoCd, dOneShot, dHitbox, dFps;
    private int fpsCnt, fpsShow; private long fpsT;

    // ================= 저장 =================
    private int lv, exp, beli, pts, sMel, sDef, sSwd, sFru, fruit, swordOwn, sword, styleOwn, style, boatOwn, boat, spawnIsl, lastIsland;
    private int qTarget = -1, qNeed, qProg, qExp, qBeli;
    private boolean hasBuso, hasObs, hasSoru;
    private final int[] mFruit = new int[NF + 1], mSword = new int[8], mStyle = new int[5];

    // ================= 입력 =================
    private static class Ev { final int type, id; final float x, y; Ev(int t, int i, float x, float y) { type = t; id = i; this.x = x; this.y = y; } }
    private final ArrayList<Ev> evs = new ArrayList<>();
    private static final int B_ATK = 0, B_JUMP = 1, B_DASH = 2, B_Z = 3, B_X = 4, B_C = 5, B_V = 6, B_S1 = 7, B_S2 = 8, B_S3 = 9,
            B_TALK = 10, B_MENU = 11, B_BUSO = 12, B_OBS = 13, B_E = 14, NB = 15;
    private final float[][] bp = new float[NB][3];
    private final boolean[] held = new boolean[NB], edge = new boolean[NB];
    private final int[] ptr = new int[NB];
    private int joyId = -1;
    private float joyBX, joyBY, joyX, joyY;
    private final ArrayList<RectF> pBtn = new ArrayList<>();
    private final ArrayList<Integer> pAct = new ArrayList<>();

    // ================= 플레이어 =================
    private float px, py, pvx, pvy, php, en, pWalk;
    private int airJumps, pface = 1, pT, pHurt, pInv, dashT, dashCd, slot, atkT, atkMax, comboStep, comboWin, atkDelay;
    private boolean pOnG = true, atkHit, busoOn, obsOn, onBoat;
    private int castT, castMax, castTpl, castElem, castFire, rapidT, spinT, skDashT, skDashElem, waterTick, obsLeft = 8, obsRegen;
    private float castDmg, skDashSpd, skDashDmg, rapidDmg, zoom = 1;
    private int rapidElem, flyT, flyElem, buffT, auraT, auraC, impactT, impactC, flashT;
    private float boatX = -1;
    private final int[][] cd = new int[3][NS];
    private float[] pose;
    private int deadT, nearNpc = -1, seaTimer = 900, lastSlotHit;

    private static final int LT = 0, LK = 1, RT = 2, RK = 3, BUA = 4, BFA = 5, FUA = 6, FFA = 7, LEAN = 8, WA = 9;

    // ================= 적 =================
    // 0~12 섬 몹, 13~39 보스, 40 해왕류
    private static final String[] EN = {"해군 신병", "광대 검사", "해군 장교", "어인 격투가", "견습 요리사", "설원 병사", "사막 도적", "하늘 병사", "정예 병사", "사법 경비", "좀비", "신세계 해적", "어인 병사",
            "연기 대령", "타시", "광대 선장", "대령", "야만인", "가라테 어인", "상어인간", "흑각 요리사", "도리", "눈의 왕", "꼬마 순록",
            "양초인간", "폭탄인간", "모래왕", "공인간", "천둥신", "대장", "파스타", "늑대", "기린", "사자", "그림자 주인", "진 가라테 어인", "지진 여인",
            "격투 어인", "검 어인", "노련한 어인", "해왕류"};
    private static final int NE = 41, SEA_T = 40;
    private static final int[] ELV = {5, 60, 110, 190, 270, 420, 550, 820, 1020, 1270, 1520, 1720, 2020,
            25, 40, 90, 140, 170, 210, 240, 300, 350, 450, 480, 600, 700, 780, 880, 980, 1100, 1200, 1300, 1400, 1480, 1650, 1850, 1980, 2100, 2180, 2240, 0};
    private static final int[] EISL = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 0, 0, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 6, 7, 7, 8, 8, 9, 9, 9, 10, 11, 11, 12, 12, 12, -1};
    // 행동: 0 근접, 1 총, 2 강타보스, 3 복합보스, 4 해왕류, 5 마법
    private static final int[] EBEH = {0, 0, 0, 0, 0, 1, 0, 5, 1, 0, 0, 0, 0,
            3, 3, 3, 3, 2, 2, 3, 3, 2, 3, 2, 3, 3, 3, 2, 3, 3, 2, 3, 2, 3, 3, 2, 2, 2, 3, 3, 4};
    // 모자: 0 없음 1 스카프 2 빨간두건 3 검은두건 4 해군모 5 투구 6 대령모+코트 7 상인모 8 밀짚모 9 터번 10 털모자 11 후광 12 잎관 13 삼각모
    //       14 광대 15 지느러미 16 요리사모 17 정장모 18 왕관 19 뿔 20 늑대귀
    private static final int[] EHAT = {4, 14, 4, 15, 16, 10, 9, 11, 4, 17, 0, 13, 15,
            6, 0, 14, 6, 5, 15, 15, 16, 5, 18, 19, 0, 0, 9, 11, 11, 4, 16, 20, 17, 20, 13, 15, 18, 15, 15, 15, 0};
    // 무기: 0 없음 1 도 2 단검 3 총 4 도끼 5 대검 6 창
    private static final int[] EWEP = {0, 1, 1, 0, 2, 3, 1, 0, 3, 1, 0, 1, 6,
            0, 1, 2, 5, 4, 0, 1, 0, 6, 5, 0, 0, 0, 0, 0, 0, 5, 6, 0, 0, 1, 1, 0, 0, 0, 1, 6, 0};
    private static final int[] ECOLR = {0xFF22324A, 0xFF5A2A2A, 0xFF22324A, 0xFF2A4A7A, 0xFF4A3B30, 0xFF2A3A4A, 0xFF5A3A1A, 0xFF3A4A6A, 0xFF1E2A3A, 0xFF1A1A1A, 0xFF3A5A2A, 0xFF1A1A1A, 0xFF1E4A6A,
            0xFF2A2A2A, INK, 0xFF6A1A1A, INK, 0xFF4A2E1A, 0xFF1E3A6A, 0xFF1E4A6A, 0xFF2A1A1A, 0xFF4A3A1A, 0xFF2A3A5A, 0xFF6A4A2A,
            0xFF4A4A2A, 0xFF3A2A2A, 0xFF6A4A1A, 0xFF3A3A6A, 0xFF3A3A6A, 0xFF1E2A3A, 0xFF4A2A2A, 0xFF3A3A3A, 0xFF5A4A2A, 0xFF5A3A1A, 0xFF1A0A1A, 0xFF1E3A6A, 0xFF4A2A3A,
            0xFF1E3A6A, 0xFF1E4A6A, 0xFF143A5A, 0xFF1E4A4A};
    private static final int[] SWORD_DROP = new int[NE];
    static {
        for (int i = 0; i < NE; i++) SWORD_DROP[i] = -1;
        SWORD_DROP[14] = 1; SWORD_DROP[17] = 2; SWORD_DROP[19] = 3; SWORD_DROP[21] = 4; SWORD_DROP[33] = 7;
    }
    private static boolean isBoss(int t) { return t >= 13 && t < SEA_T; }

    private static class Enemy {
        int type, lv, face = -1, hp, max, atk, wind, windMax, cool, stun, freeze, burn, burnT, burnDmg, burnEl, slow, flash, act, actT, atkCount, dt, wanderT, life;
        float x, y, vx, vy, homeX, minX, maxX, walk, s, wdir, rise;
        boolean dead, aggro, gone;
    }
    private static class Spawn { int type, timer; float x, minX, maxX; Enemy e; }
    private final ArrayList<Spawn> spawns = new ArrayList<>();
    private final ArrayList<Enemy> enemies = new ArrayList<>();

    // ================= NPC =================
    // 종류: 0 퀘스트 1 검상인 2 암시장 3 열매뽑기 4 무장색 5 견문색 6 격투스승 7 소루 8 스폰포인트 9 선원
    private static final int K_QUEST = 0, K_SWORD = 1, K_MARKET = 2, K_GACHA = 3, K_BUSO = 4, K_OBS = 5, K_STYLE = 6, K_SORU = 7, K_SPAWN = 8, K_SAILOR = 9;
    private final ArrayList<int[]> npcs = new ArrayList<>();   // {섬, 위치, 종류, 값}
    private float npcX(int i) { return islX0(npcs.get(i)[0]) + npcs.get(i)[1]; }
    private String npcName(int i) {
        int[] n = npcs.get(i);
        switch (n[2]) {
            case K_QUEST: return "퀘스트";
            case K_SWORD: return SWORD[n[3]] + " 상인";
            case K_MARKET: return "암시장";
            case K_GACHA: return "열매 뽑기";
            case K_BUSO: return "무장색 스승";
            case K_OBS: return "견문색 스승";
            case K_STYLE: return STYLE[n[3]] + " 스승";
            case K_SORU: return "소루 상인";
            case K_SPAWN: return "스폰 포인트";
            default: return "선원";
        }
    }
    private static final int[] SWORD_COST = {5000, 0, 0, 0, 0, 800000, 2000000, 0};
    private static final int[] SWORD_LV = {1, 0, 0, 0, 0, 1000, 1700, 0};
    private static final int SORU_COST = 50000, SORU_LV = 100, OBS_COST = 1500000, OBS_LV = 800, BUSO_COST = 500000, BUSO_LV = 1000;
    private final int[] market = new int[2];
    private int marketT = 0;
    private int gachaCost() { return 50000 + lv * 1500; }

    // ================= 공격 =================
    private static class Atk {
        float x, y, w, h, vx, vy, kbx, kby, ox, oy, dmg;
        int life, elem, stun, freeze, tick, tickT, kind, delay, age, face, col, src;
        boolean fromP, follow, pierce, proj;
        final HashSet<Object> hit = new HashSet<>();
    }
    private final ArrayList<Atk> atks = new ArrayList<>();

    // ================= 월드 열매 =================
    private static class WFruit { float x; int type, t; }
    private final ArrayList<WFruit> wfruits = new ArrayList<>();
    private int fruitSpawnT = 60 * 60 * 3;
    private static final int FRUIT_EVERY = 60 * 60 * 15, FRUIT_LIFE = 60 * 60 * 5;

    // ================= 이펙트 =================
    private static final int F_SPARK = 0, F_RING = 1, F_SLASH = 2, F_FIRE = 3, F_SHARD = 4, F_BOLT = 5, F_PUFF = 6, F_SPEED = 7, F_STAR = 8, F_BEAM = 9, F_SNOW = 10, F_GHOST = 11, F_FLARE = 12;
    private static class Fx { int kind, c, face; float x, y, vx, vy, life, max, size, rot, x2, y2; float[] pts, pose; }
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
        sp = ctx.getSharedPreferences("stickpiece_kl", Context.MODE_PRIVATE);
        load();
        for (int i = 0; i < NB; i++) ptr[i] = -1;
        buildWorld();
        rollMarket();
        for (float[] c : clouds) { c[0] = rnd(0, 1800); c[1] = rnd(20, 120); c[2] = rnd(0.6f, 1.3f); }
        pt.setStrokeCap(Paint.Cap.ROUND);
        pt.setStrokeJoin(Paint.Join.ROUND);
        pt.setFakeBoldText(true);
        PorterDuffXfermode add = new PorterDuffXfermode(PorterDuff.Mode.ADD);
        ap.setXfermode(add); gp.setXfermode(add);
        ap.setStrokeCap(Paint.Cap.ROUND); ap.setStrokeJoin(Paint.Join.ROUND);
        makeVignette();
        respawnPlayer();
        pose = poseP();
    }

    private void buildWorld() {
        for (int i = 0; i < NI; i++) {
            float x0 = islX0(i);
            for (int k = 0; k < 5; k++) addSpawn(i, x0 + 390 + k * 46, x0 + 330, x0 + 620);
            int bi = 0;
            for (int t = 13; t < SEA_T; t++) if (EISL[t] == i) { addSpawn(t, x0 + 660 + bi * 70, x0 + 620, islX1(i) - 80); bi++; }
            addNpc(i, 70, K_QUEST, 0);
            addNpc(i, 140, K_SPAWN, 0);
            addNpc(i, (int) ISL_W - 50, K_SAILOR, 0);
        }
        addNpc(0, 210, K_MARKET, 0); addNpc(0, 270, K_GACHA, 0); addNpc(0, 330, K_SWORD, 0);
        addNpc(2, 210, K_SORU, 0);
        addNpc(3, 210, K_STYLE, 2);
        addNpc(4, 210, K_STYLE, 1);
        addNpc(7, 210, K_OBS, 0);
        addNpc(8, 210, K_BUSO, 0); addNpc(8, 270, K_SWORD, 5); addNpc(8, 330, K_MARKET, 0);
        addNpc(11, 210, K_STYLE, 3); addNpc(11, 270, K_SWORD, 6);
        addNpc(12, 210, K_STYLE, 4);
    }
    private void addSpawn(int type, float x, float mn, float mx) { Spawn s = new Spawn(); s.type = type; s.x = x; s.minX = mn; s.maxX = mx; spawns.add(s); }
    private void addNpc(int isl, int off, int kind, int par) { npcs.add(new int[]{isl, off, kind, par}); }
    private void rollMarket() {
        market[0] = 1 + rng.nextInt(NF);
        do { market[1] = 1 + rng.nextInt(NF); } while (market[1] == market[0]);
        marketT = 60 * 60 * 15;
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
    private void stroke(float w) { pt.setStyle(Paint.Style.STROKE); pt.setStrokeWidth(w); }
    private void fill() { pt.setStyle(Paint.Style.FILL); }
    private static int lerpColor(int a, int b, float t) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return 0xFF000000 | ((int) (ar + (br - ar) * t) << 16) | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }
    private static String fmt(long v) { return String.format("%,d", v); }
    private static String mmss(int frames) { int s = frames / 60; return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60); }

    // ================= 저장 =================
    private static String join(int[] a) { StringBuilder b = new StringBuilder(); for (int i = 0; i < a.length; i++) { if (i > 0) b.append(','); b.append(a[i]); } return b.toString(); }
    private static void split(String s, int[] a) {
        if (s == null || s.isEmpty()) return;
        String[] p = s.split(",");
        for (int i = 0; i < Math.min(p.length, a.length); i++) try { a[i] = Integer.parseInt(p[i]); } catch (NumberFormatException ignored) { }
    }
    private void load() {
        lv = sp.getInt("lv", 1); exp = sp.getInt("exp", 0); beli = sp.getInt("beli", 0); pts = sp.getInt("pts", 0);
        sMel = sp.getInt("mel", 0); sDef = sp.getInt("def", 0); sSwd = sp.getInt("swd", 0); sFru = sp.getInt("fru", 0);
        fruit = sp.getInt("fruit", 0); swordOwn = sp.getInt("swo", 0); sword = sp.getInt("sw", 0);
        styleOwn = sp.getInt("sto", 1); style = sp.getInt("st", 0); boatOwn = sp.getInt("bto", 1); boat = sp.getInt("bt", 0);
        hasBuso = sp.getBoolean("buso", false); hasObs = sp.getBoolean("obs", false); hasSoru = sp.getBoolean("soru", false);
        spawnIsl = sp.getInt("spi", 0); lastIsland = sp.getInt("isl", 0);
        qTarget = sp.getInt("qt", -1); qNeed = sp.getInt("qn", 0); qProg = sp.getInt("qp", 0); qExp = sp.getInt("qx", 0); qBeli = sp.getInt("qb", 0);
        split(sp.getString("mf", ""), mFruit); split(sp.getString("ms", ""), mSword); split(sp.getString("mst", ""), mStyle);
    }
    public void save() {
        sp.edit().putInt("lv", lv).putInt("exp", exp).putInt("beli", beli).putInt("pts", pts)
                .putInt("mel", sMel).putInt("def", sDef).putInt("swd", sSwd).putInt("fru", sFru)
                .putInt("fruit", fruit).putInt("swo", swordOwn).putInt("sw", sword).putInt("sto", styleOwn).putInt("st", style)
                .putInt("bto", boatOwn).putInt("bt", boat)
                .putBoolean("buso", hasBuso).putBoolean("obs", hasObs).putBoolean("soru", hasSoru)
                .putInt("spi", spawnIsl).putInt("isl", lastIsland)
                .putInt("qt", qTarget).putInt("qn", qNeed).putInt("qp", qProg).putInt("qx", qExp).putInt("qb", qBeli)
                .putString("mf", join(mFruit)).putString("ms", join(mSword)).putString("mst", join(mStyle)).apply();
    }
    private void resetSave() {
        lv = 1; exp = 0; beli = 0; pts = 0; sMel = sDef = sSwd = sFru = 0; fruit = 0; swordOwn = 0; sword = 0; styleOwn = 1; style = 0;
        boatOwn = 1; boat = 0; hasBuso = hasObs = hasSoru = false; busoOn = obsOn = false;
        spawnIsl = 0; lastIsland = 0; qTarget = -1; qProg = 0; slot = 0;
        java.util.Arrays.fill(mFruit, 0); java.util.Arrays.fill(mSword, 0); java.util.Arrays.fill(mStyle, 0);
        save();
    }
    private int maxHp() { return 100 + sDef * 15 + lv * 4; }
    private float maxEn() { return 100 + lv * 0.5f; }
    private static int needExp(int l) { return 40 + l * 8; }
    private float busoMul() { return busoOn ? 1.3f : 1f; }
    private float mastMul(int m) { return 1 + Math.min(m, 600) / 1500f; }
    private float fistDmg() { return (8 + sMel * 2f + lv * 0.6f) * busoMul() * mastMul(mStyle[style]); }
    private float swordDmg() { return (9 + sSwd * 2f + lv * 0.6f) * SWORD_MUL[sword] * busoMul() * mastMul(mSword[sword]); }
    private float fruitDmg() { return (9 + sFru * 2.1f + lv * 0.6f) * RAR_MUL[F_RAR[fruit]] * mastMul(mFruit[fruit]); }
    private boolean ownSword() { return swordOwn != 0; }
    private int curMastery() { return slot == 0 ? mStyle[style] : slot == 1 ? mSword[sword] : mFruit[fruit]; }


    // ================= 빛 효과 =================
    private Bitmap glowSprite(int color) {
        int key = color | 0xFF000000;
        Bitmap b = glowCache.get(key);
        if (b != null) return b;
        int n = 64; int[] px2 = new int[n * n];
        int r = (key >> 16) & 255, g = (key >> 8) & 255, bl = key & 255;
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            float dx = (x + 0.5f - n / 2f) / (n / 2f), dy = (y + 0.5f - n / 2f) / (n / 2f);
            float d = (float) Math.sqrt(dx * dx + dy * dy), a = d >= 1 ? 0 : (1 - d) * (1 - d);
            float core = d < 0.25f ? (0.25f - d) * 4 * 0.7f : 0;          // 중심은 하얗게
            int rr = Math.min(255, (int) (r + (255 - r) * core)), gg = Math.min(255, (int) (g + (255 - g) * core)), bb = Math.min(255, (int) (bl + (255 - bl) * core));
            px2[y * n + x] = ((int) (a * 255) << 24) | (rr << 16) | (gg << 8) | bb;
        }
        b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        b.setPixels(px2, 0, n, 0, 0, n, n);
        glowCache.put(key, b);
        return b;
    }
    private void glow(Canvas c, float x, float y, float r, int color, int alpha) {
        if (r < 1 || alpha <= 0) return;
        gp.setAlpha(Math.min(255, alpha));
        rf.left = x - r; rf.top = y - r; rf.right = x + r; rf.bottom = y + r;
        c.drawBitmap(glowSprite(color), null, rf, gp);
    }
    private void glowE(Canvas c, float x, float y, float rx, float ry, int color, int alpha) {
        if (rx < 1 || alpha <= 0) return;
        gp.setAlpha(Math.min(255, alpha));
        rf.left = x - rx; rf.top = y - ry; rf.right = x + rx; rf.bottom = y + ry;
        c.drawBitmap(glowSprite(color), null, rf, gp);
    }
    private void acol(int c, int a) { ap.setColor(c); ap.setAlpha(Math.max(0, Math.min(255, a))); }
    private void astroke(float w) { ap.setStyle(Paint.Style.STROKE); ap.setStrokeWidth(w); }
    private void afill() { ap.setStyle(Paint.Style.FILL); }
    private void makeVignette() {
        int w = 64, h = 36; int[] v = new int[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            float dx = (x + 0.5f - w / 2f) / (w / 2f), dy = (y + 0.5f - h / 2f) / (h / 2f);
            float d = (float) Math.sqrt(dx * dx * 0.8f + dy * dy * 1.1f);
            float a = clamp((d - 0.62f) / 0.6f, 0, 1); a = a * a * 0.55f;
            v[y * w + x] = ((int) (a * 255) << 24) | 0x0A0612;
        }
        vignette = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        vignette.setPixels(v, 0, w, 0, 0, w, h);
    }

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
            fpsCnt++; if (now - fpsT > 1_000_000_000L) { fpsShow = fpsCnt; fpsCnt = 0; fpsT = now; }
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
        set3(B_ATK, W - 70, H - 76, 40); set3(B_JUMP, W - 172, H - 34, 25); set3(B_DASH, W - 234, H - 32, 21);
        set3(B_Z, W - 164, H - 100, 25); set3(B_X, W - 152, H - 160, 25); set3(B_C, W - 102, H - 198, 25); set3(B_V, W - 40, H - 152, 25); set3(B_E, W - 214, H - 150, 25);
        for (int i = 0; i < 3; i++) set3(B_S1 + i, W / 2 + (i - 1) * 50, H - 28, 21);
        set3(B_TALK, W - 270, H - 96, 25);
        set3(B_BUSO, W - 274, H - 182, 19); set3(B_OBS, W - 274, H - 226, 19); set3(B_MENU, W - 34, 30, 20);
    }
    private void set3(int b, float x, float y, float r) { bp[b][0] = x; bp[b][1] = y; bp[b][2] = r; }
    private boolean btnVisible(int b) {
        if (b == B_TALK) return nearNpc >= 0;
        if (b == B_BUSO) return hasBuso;
        if (b == B_OBS) return hasObs;
        if (b == B_DASH) return !onBoat;
        if (b >= B_Z && b <= B_V) return hasSkill(b - B_Z);
        if (b == B_E) return hasSkill(4);
        return true;
    }
    private int hitBtn(float x, float y) {
        for (int b = 0; b < NB; b++) {
            if (!btnVisible(b)) continue;
            float r = bp[b][2] + 6;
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
        zoom = lerp(zoom, 1, 0.12f); if (impactT > 0) impactT--; if (flashT > 0) flashT--;
        if (toastT > 0) toastT--;
        for (float[] c : clouds) { c[0] += 0.08f * c[2]; if (c[0] > 1900) c[0] = -200; }
        if (--marketT <= 0) { rollMarket(); if (state == PLAY) showToast("암시장 재고가 바뀌었다!", 16); }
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
            if (--deadT <= 0) { respawnPlayer(); state = PLAY; showToast(ISL[spawnIsl] + " 스폰 포인트에서 부활", 18); }
        }
        int il = islAt(camX + W / 2);
        if ((il == 5) && tick % 3 == 0) addFx(F_SNOW, camX + rnd(-20, W + 40), camY - gy - 10, rnd(-0.6f, -0.1f), rnd(0.8f, 1.6f), 400, rnd(1.5f, 3), 0xFFFFFFFF);
        if ((il == 8) && tick % 20 == 0) addFx(F_RING, camX + rnd(0, W), 10, rnd(-0.3f, 0.3f), -rnd(0.6f, 1.2f), 260, rnd(6, 14), 0xFFE0F6FF);
        upFx();
        pose = poseP();
        for (int i = 0; i < NB; i++) edge[i] = false;
    }

    private void respawnPlayer() {
        px = islX0(spawnIsl) + 150; py = 0; pvx = pvy = 0; php = maxHp(); en = maxEn(); pInv = 90; pHurt = 0;
        atkT = castT = rapidT = spinT = skDashT = dashT = flyT = buffT = 0; onBoat = false; busoOn = false;
        atks.clear();
    }

    // ================= 플레이어 =================
    /** 공중 점프 횟수: 레벨 비례 (Lv1 1회 → Lv2250 10회) */
    private int maxAirJumps() { return 1 + lv / 250; }
    private boolean busy() { return atkT > 0 || castT > 0 || rapidT > 0 || spinT > 0 || skDashT > 0; }

    private void upPlayer() {
        pT++;
        if (pInv > 0) pInv--;
        if (dashCd > 0) dashCd--;
        if (comboWin > 0) comboWin--;
        if (atkDelay > 0) atkDelay--;
        for (int[] r : cd) for (int k = 0; k < NS; k++) if (r[k] > 0) r[k]--;
        if (buffT > 0) buffT--; if (auraT > 0) auraT--;
        if (busoOn) { en -= 0.08f; if (en <= 0) { en = 0; busoOn = false; showToast("기력이 바닥났다", 16); } }
        else en = Math.min(maxEn(), en + 0.25f);
        if (hasObs && obsLeft < 8 && ++obsRegen > 600) { obsLeft = 8; obsRegen = 0; }
        if (slot == 1 && !ownSword()) slot = 0;
        if (slot == 2 && fruit == 0) slot = 0;

        float jx = joyAxis();
        float prevPy = py;
        boolean water = !onBoat && inSea(px) && py >= 19;

        if (pHurt > 0) pHurt--;
        else if (dashT > 0) {
            dashT--; pvx = pface * (hasSoru ? 16 : 11); pvy = 0;
            if (hasSoru) { if (dashT % 2 == 0) ghost(); }
            else if (dashT % 2 == 0) addFx(F_SPEED, px - pface * 20, py - rnd(15, 50), 0, 0, 10, 0, INK);
        } else if (skDashT > 0) {
            skDashT--; pvx = pface * skDashSpd; pvy = 0;
            if (skDashElem == 0) addFx(F_SPEED, px - pface * 10, py - rnd(15, 50), 0, 0, 10, 0, 0xFF9DB8E8);
            else elemPuff(px - pface * 8, py - rnd(10, 50), skDashElem, 2);
            if (skDashT == 0 && (skDashElem == 1 || skDashElem == 8 || skDashElem == 7 || skDashElem == 13)) explode(px + pface * 30, py - 30, skDashElem, skDashDmg * 2.2f);
        } else if (onBoat) {
            float tv = jx * BOAT_SPD[boat] * (busy() ? 0.5f : 1);
            pvx += (tv - pvx) * 0.04f;
            if (Math.abs(jx) > 0.2f && !busy()) pface = jx > 0 ? 1 : -1;
        } else {
            float tv = flyT > 0 ? jx * 6.5f : jx * 3.6f * (water ? (fruit == 0 ? 0.7f : 0.4f) : 1f) * (busy() ? 0.25f : 1f);
            pvx += (tv - pvx) * 0.3f;
            if (Math.abs(jx) > 0.2f && !busy()) pface = jx > 0 ? 1 : -1;
        }

        if (edge[B_JUMP] && pHurt <= 0) {
            if (onBoat) { onBoat = false; pvy = -10.5f; puffs(px, py, 3); }
            else if (flyT > 0) { flyT = 0; }
            else if (pOnG || (water && fruit == 0)) { pvy = -10.5f; pOnG = false; puffs(px, py, 4); }
            else if (airJumps < maxAirJumps()) { airJumps++; pvy = -9f; addFx(F_RING, px, py, 0, 0, 14, 10, 0xFFFFFFFF); puffs(px, py, 2); }
        }
        if (edge[B_DASH] && dashT <= 0 && pHurt <= 0 && !busy() && !onBoat) { dashT = hasSoru ? 10 : 9; pInv = Math.max(pInv, dashT); }
        if (edge[B_BUSO] && hasBuso) { busoOn = !busoOn; if (busoOn) { addFx(F_RING, px, py - 36, 0, 0, 16, 40, 0xFF7A3AA8); showToast("무장색 패기!", 18); } }
        if (edge[B_OBS] && hasObs) { obsOn = !obsOn; showToast(obsOn ? "견문색 패기 ON (회피 " + obsLeft + ")" : "견문색 패기 OFF", 16); }

        if (onBoat) {
            px = clamp(px + pvx, 15, WORLD - 15);
            py = DECK + sin(tick * 0.08f) * 1.2f; pvy = 0; pOnG = true; airJumps = 0;
            if (!inSea(px)) {
                onBoat = false; py = 0;
                int s = seaAt(px - pface * 40);
                boatX = s >= 0 ? clamp(px - pface * 40, islX1(s) + 30, islX0(s + 1) - 30) : -1;
                pvx *= 0.3f;
            } else boatX = px;
        } else {
            boolean fly = dashT > 0 || skDashT > 0;
            if (flyT > 0) {
                flyT--; fly = true;
                pvy += ((-78 + sin(tick * 0.07f) * 5) - py) * 0.05f; pvy *= 0.85f;
                if (tick % 2 == 0) elemPuff(px - pface * 6, py - 8, flyElem, 1);
                if (flyT == 0) showToast("비행 종료", 14);
            }
            if (!fly) pvy += water && fruit == 0 ? G * 0.3f : G;
            if (spinT > 0 && pvy > 1) pvy = 1;
            px = clamp(px + pvx, 15, WORLD - 15);
            py += pvy;
            float g = inSea(px) ? 20 : 0;
            if (boatX >= 0 && inSea(px) && Math.abs(px - boatX) < 34 && pvy >= 0 && prevPy <= DECK + 2 && py >= DECK - 2) {
                onBoat = true; py = DECK; pvy = 0; pOnG = true; airJumps = 0;
            } else if (py >= g) { py = g; pvy = 0; pOnG = true; airJumps = 0; } else pOnG = false;
            if (py < -330) { py = -330; pvy = Math.max(pvy, 0); }
        }
        if (pOnG && Math.abs(pvx) > 0.5f && !onBoat) pWalk += Math.abs(pvx) * 0.085f;

        water = !onBoat && inSea(px) && py >= 19;
        if (water && fruit != 0) {
            waterTick++;
            if (waterTick == 1) showToast("열매 능력자는 헤엄칠 수 없다! 선원에게 배를 받아!", 15);
            if (waterTick % 30 == 0) hurtPlayer(Math.max(1, maxHp() / 20), 0, true);
        } else waterTick = 0;
        if ((water || onBoat) && pT % 6 == 0 && Math.abs(pvx) > 0.8f) addFx(F_PUFF, px - pface * (onBoat ? 34 : 4), 16, -pvx * 0.2f, -0.5f, 18, onBoat ? 6 : 4, 0xFFFFFFFF);

        int isl = islAt(px);
        if (isl >= 0 && isl != lastIsland) {
            lastIsland = isl; save();
            showToast(ISL[isl] + "   Lv." + ISL_LV[isl] + " ~ " + ISL_LV2[isl], 26);
        }

        nearNpc = -1;
        float best = 40;
        for (int i = 0; i < npcs.size(); i++) { float d = Math.abs(px - npcX(i)); if (d < best && py > -30) { best = d; nearNpc = i; } }

        if (edge[B_S1]) slot = 0;
        if (edge[B_S2]) { if (ownSword()) slot = 1; else showToast("검이 없다 — 시작의 섬 카타나 상인에게!", 16); }
        if (edge[B_S3]) { if (fruit != 0) slot = 2; else showToast("열매가 없다 — 암시장·뽑기·땅에 떨어진 열매를 찾자", 15); }

        if (held[B_ATK] && !busy() && pHurt <= 0 && dashT <= 0 && atkDelay <= 0) startM1();
        if (atkT > 0) updM1();
        if (!busy() && pHurt <= 0 && dashT <= 0) {
            for (int k = 0; k < NS; k++) if (edge[k == 4 ? B_E : B_Z + k]) { useSkill(k); break; }
        }
        updSkills();

        if (edge[B_TALK] && nearNpc >= 0) { menu = M_TALK; talkNpc = nearNpc; clearHeld(); }
        if (edge[B_MENU]) { menu = M_STATS; statsTab = 0; clearHeld(); }
    }
    private void ghost() {
        Fx f = addFx(F_GHOST, px, py, 0, 0, 14, 0, INK);
        f.pose = poseP(); f.face = pface;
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
                float reach = SWORD_SHAPE[sword] == 2 ? 58 : 42;
                a = hitbox(reach, -36, 74 + (reach - 42), 52, swordDmg(), 1);
                Fx f = addSlash(px + pface * 30, py - 36, comboStep == 1 ? -0.9f : comboStep == 0 ? 0.9f : 0, 44, busoOn ? 0xFF8A5AB8 : SLASH_COL[sword]); f.face = pface;
            } else if (slot == 2) {
                a = hitbox(30, -36, 44, 38, fruitDmg() * 0.7f, 1);
                a.elem = F_ELEM[fruit]; elemPuff(px + pface * 34, py - 36, a.elem, 5);
            } else {
                a = hitbox(30, -36, style == 1 ? 50 : 42, 38, fistDmg(), 1);
                int el = STYLE_ELEM[style];
                if (el > 0) { a.elem = el; elemPuff(px + pface * 34, py - 36, el, 4); }
                if (style == 3) { Fx f = addSlash(px + pface * 30, py - 36, comboStep % 2 == 0 ? 0.7f : -0.7f, 30, 0xFFB8F0B8); f.face = pface; }
                if (busoOn) addFx(F_STAR, px + pface * 34, py - 36, 0, 0, 6, 9, 0xFF7A3AA8);
                if (buffT > 0) { a.elem = 1; a.dmg *= 1.25f; for (int i = 0; i < 5; i++) addFx(F_FIRE, px + pface * rnd(20, 44), py - rnd(10, 46), pface * rnd(0.5f, 2), rnd(-2, 0), 18, rnd(4, 7), 5); }
            }
            a.kbx = pface * (last ? 7 : 2.2f);
            a.kby = last ? -5 : 0;
            a.stun = last ? 26 : 16;
        }
        if (atkT == 0) { comboWin = last ? 0 : 20; if (last) atkDelay = 14; }
    }

    private Atk hitbox(float ox, float oy, float w, float h, float dmg, int life) {
        Atk a = new Atk();
        a.fromP = true; a.x = px + ox * pface; a.y = py + oy; a.ox = ox; a.oy = oy; a.w = w; a.h = h; a.dmg = dmg; a.life = life; a.face = pface; a.stun = 16; a.src = slot;
        atks.add(a);
        return a;
    }
    private Atk proj(float x, float y, float vx, float vy, float w, float h, float dmg, int kind, int life, boolean fromP) {
        Atk a = new Atk();
        a.fromP = fromP; a.proj = true; a.x = x; a.y = y; a.vx = vx; a.vy = vy; a.w = w; a.h = h; a.dmg = dmg; a.kind = kind; a.life = life;
        a.face = vx >= 0 ? 1 : -1; a.stun = 14; a.kbx = a.face * 3; a.src = slot;
        atks.add(a);
        return a;
    }

    // ----- 스킬 -----
    private int[] skillDef(int k) { return slot == 0 ? ST[style][k] : slot == 1 ? SW_SK[sword][k] : FS[fruit][k]; }
    private String skillName(int k) { return slot == 0 ? ST_NAME[style][k] : slot == 1 ? (k < 2 ? SW_NAME[sword][k] : "") : FS_NAME[fruit][k]; }
    private String skillKey(int k) { return slot == 2 ? fKeys(fruit).substring(k, k + 1) : "ZXCVE".substring(k, k + 1); }
    private int slotStat() { return slot == 0 ? sMel : slot == 1 ? sSwd : sFru; }
    private String statName() { return slot == 0 ? "근접" : slot == 1 ? "검" : "열매"; }
    private boolean hasSkill(int k) { return skillDef(k)[0] != P_NONE; }
    private void useSkill(int k) {
        int[] d = skillDef(k);
        if (d[0] == P_NONE || cd[slot][k] > 0) return;
        if (slotStat() < d[3]) { showToast(skillName(k) + " — " + statName() + " 스탯 " + d[3] + " 필요 (지금 " + slotStat() + ")", 15); return; }
        int cost = k == 0 ? 10 : k == 1 ? 15 : k == 2 ? 25 : k == 3 ? 35 : 20;
        if (en < cost) { showToast("기력이 부족하다", 16); return; }
        int elem = slot == 0 ? STYLE_ELEM[style] : slot == 1 ? SWORD_ELEM[sword] : F_ELEM[fruit];
        float base = slot == 0 ? fistDmg() : slot == 1 ? swordDmg() : fruitDmg();
        float dmg = base * d[1] / 10f * (buffT > 0 ? 1.25f : 1f);
        en -= cost; cd[slot][k] = d[2];
        if (dNoCd) { cd[slot][k] = 0; en += cost; }
        skillFlash(k, elem);
        switch (d[0]) {
            case P_RAPID: rapidT = 40; rapidDmg = dmg / 6f; rapidElem = elem; break;
            case P_SPIN: {
                spinT = 32;
                Atk a = hitbox(0, -36, 130, 70, dmg, 32);
                a.follow = true; a.tick = 8; a.kby = -2; a.stun = 18; a.elem = elem;
                break;
            }
            case P_SWDASH: startDash(dmg, elem, 15, 10, 60); break;
            case P_DASH: startDash(dmg, elem, 10, 15, 52); break;
            case P_TP: startCast(d[0], elem, dmg, 10, 5); break;
            case P_FLY: {
                flyT = 300; flyElem = elem; pvy = -6; pOnG = false;
                addFx(F_RING, px, py - 30, 0, 0, 18, 50, ECOL[elem]); elemPuff(px, py - 10, elem, 14);
                showToast(skillName(k) + "!", 18); break;
            }
            case P_BUFF: {
                buffT = 600; addFx(F_RING, px, py - 30, 0, 0, 20, 70, 0xFF5AB8FF); elemPuff(px, py - 10, 1, 18);
                showToast("아쥬르 플레임 — 공격력 상승!", 18); break;
            }
            case P_HEAL: {
                php = Math.min(maxHp(), php + maxHp() * 0.35f);
                addFx(F_RING, px, py - 30, 0, 0, 22, 60, 0xFF6AFF8A);
                for (int i = 0; i < 16; i++) addFx(F_SPARK, px + rnd(-16, 16), py - rnd(0, 60), 0, rnd(-3, -1), 22, 0, 0xFF6AFF8A);
                txt(px, py - 80, "+" + (int) (maxHp() * 0.35f), 0xFF6AFF8A, 16); break;
            }
            default: startCast(d[0], elem, dmg, k >= 2 ? 26 : 20, k >= 2 ? 12 : 9);
        }
    }
    private void skillFlash(int k, int elem) {
        int c = ECOL[elem];
        auraT = 18; auraC = elem == 0 ? (slot == 1 ? SLASH_COL[sword] : 0xFFFFFFFF) : c;
        if (k >= 3) { zoom = Math.max(zoom, 1.08f); impactT = 9; impactC = auraC; flashT = 2; shake = Math.max(shake, 5); }
        else zoom = Math.max(zoom, 1.03f);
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
        if (a.elem == 3 || a.elem == 10 || a.elem == 16) a.stun = Math.max(a.stun, 34);
        if (a.elem == 11 || a.elem == 15) { a.kbx = a.face * 9; a.kby = -4; }
        if (a.elem == 4 || a.elem == 14) a.stun = Math.max(a.stun, 20);
    }

    private void updSkills() {
        if (castT > 0) { castT--; if (castT == castFire) doCast(castTpl, castElem, castDmg); }
        if (rapidT > 0) {
            rapidT--;
            if (rapidT % 5 == 0) {
                Atk a = hitbox(32, -38 + rnd(-8, 8), 46, 34, rapidDmg, 1); a.elem = rapidElem;
                a.stun = 12; a.kbx = pface * 0.8f;
                addFx(F_STAR, px + pface * rnd(28, 40), py - rnd(28, 46), 0, 0, 6, rnd(7, 11), busoOn ? 0xFF7A3AA8 : 0xFFFFFFFF);
                if (rapidT == 0) { a.kbx = pface * 7; a.kby = -4; a.stun = 26; }
            }
        }
        if (spinT > 0) { spinT--; if (spinT % 6 == 0) { Fx f = addSlash(px, py - 36, spinT * 0.6f, 50, busoOn ? 0xFF8A5AB8 : SLASH_COL[sword]); f.face = pface; } }
    }

    private void doCast(int tpl, int el, float dmg) {
        float hx = px + pface * 28, hy = py - 38;
        switch (tpl) {
            case P_PUNCH: {
                Atk a = hitbox(38, -36, 66, 54, dmg, 1);
                a.kbx = pface * 10; a.kby = -4; a.stun = 34;
                addFx(F_RING, hx + pface * 14, hy, 0, 0, 16, 26, busoOn ? 0xFF7A3AA8 : 0xFFFFFFFF);
                for (int i = 0; i < 8; i++) addFx(F_SPARK, hx + pface * 14, hy, pface * rnd(2, 7), rnd(-4, 4), 12, 0, INK);
                shake = 6; break;
            }
            case P_WAVE: {
                Atk a = proj(hx, hy, pface * 9, 0, 34, 76, dmg, 9, 46, true);
                a.pierce = true; a.stun = 20;
                a.col = slot == 1 ? (busoOn ? 0xFF9A6AC8 : SLASH_COL[sword]) : 0xFFB8F0B8;
                break;
            }
            case P_PROJ: {
                int kind = el == 2 ? 2 : el == 3 ? 3 : el == 12 ? 24 : 20;
                float spd = el == 3 ? 15 : el == 6 ? 14 : el == 11 ? 9 : 8.5f, sz = el == 7 ? 34 : 24;
                Atk a = proj(hx, hy, pface * spd, 0, sz, kind == 2 ? 16 : sz, dmg, kind, 60, true);
                a.elem = el; applyElem(a);
                if (el == 3 || el == 6 || el == 12) a.pierce = true;
                break;
            }
            case P_MULTI: {
                for (int i = -1; i <= 1; i++) {
                    Atk a = proj(hx, hy, pface * (el == 6 ? 13 : 8), i * 1.3f, 18, 18, dmg, el == 12 ? 24 : 20, 56, true);
                    a.elem = el; applyElem(a);
                    if (el == 8) a.vy = -3 + i * 1.5f;
                }
                break;
            }
            case P_PILLAR: {
                Atk a = new Atk();
                a.fromP = true; a.x = px + pface * 95; a.y = py - 60; a.w = 56; a.h = 130; a.dmg = dmg; a.src = slot;
                a.life = 44; a.tick = 10; a.elem = el; a.kind = 6; a.kby = -4; a.stun = 18; a.face = pface;
                applyElem(a); atks.add(a); shake = 4; break;
            }
            case P_LINE: {
                for (int i = 0; i < 6; i++) {
                    Atk a = new Atk();
                    a.fromP = true; a.x = px + pface * (40 + i * 34); a.y = py - 22; a.w = 34; a.h = 46; a.src = slot;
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
                if (slot == 1) for (int i = 0; i < 4; i++) { Fx f = addSlash(px + rnd(-60, 60), py - 36 + rnd(-30, 30), rnd(-1.5f, 1.5f), 50, SLASH_COL[sword]); f.face = i % 2 == 0 ? 1 : -1; }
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
            case P_SPREAD: {
                for (int i = 0; i < 10; i++) {
                    float an = -0.55f + i * 0.11f;
                    Atk a = proj(hx, hy, pface * cos(an) * 9.5f, sin(an) * 9.5f, 16, 16, dmg, 20, 50, true);
                    a.elem = el; applyElem(a);
                }
                addFx(F_RING, hx, hy, 0, 0, 14, 30, ECOL[el]); shake = 4; break;
            }
            case P_BEAM: {
                Atk a = new Atk();
                a.fromP = true; a.x = px + pface * 200; a.y = py - 38; a.w = 380; a.h = 34; a.dmg = dmg; a.life = 14; a.elem = el; a.kind = 21; a.face = pface; a.stun = 20; a.kbx = pface * 3; a.src = slot;
                applyElem(a);
                atks.add(a);
                addFx(F_RING, hx, hy, 0, 0, 12, 24, ECOL[el]);
                shake = 5; break;
            }
            case P_PULL: {
                Atk a = new Atk();
                a.fromP = true; a.x = px + pface * 140; a.y = py - 40; a.w = 170; a.h = 130; a.dmg = dmg; a.life = 54; a.tick = 12; a.elem = el; a.kind = 22; a.face = pface; a.stun = 14; a.src = slot;
                atks.add(a); break;
            }
            case P_TP: {
                float ox = px, nx = clamp(px + pface * 230, 15, WORLD - 15);
                Atk a = new Atk();
                a.fromP = true; a.x = (ox + nx) / 2; a.y = py - 34; a.w = Math.abs(nx - ox) + 30; a.h = 60; a.src = slot;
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
        if (el == 3 || el == 6 || el == 16 || el == 0) {
            Atk a = new Atk();
            a.fromP = true; a.x = x; a.y = y - 60; a.w = 50; a.h = 130; a.dmg = dmg; a.life = 1; a.elem = el; a.stun = 30; a.kby = -3; a.face = pface; a.src = slot;
            atks.add(a);
            if (el == 3) bolt(x + rnd(-30, 30), y - 330, x, y, 4);
            else { Fx f = addFx(F_BEAM, x, y - 330, 0, 0, 12, 22, el == 0 ? 0xFFB8F0B8 : ECOL[el]); f.x2 = x; f.y2 = y; }
            addFx(F_RING, x, y - 4, 0, 0, 16, 34, ECOL[el]);
            shake = 7;
        } else {
            Atk a = proj(x - 70, y - 330, 2.2f, 10.5f, 38, 38, dmg, 23, 60, true);
            a.elem = el; a.oy = y; a.pierce = true; a.face = pface;
        }
    }
    private void explode(float x, float y, int el, float dmg) {
        Atk a = new Atk();
        a.fromP = true; a.x = x; a.y = y; a.w = 120; a.h = 96; a.dmg = dmg; a.life = 1; a.elem = el == 8 ? 0 : el; a.kby = -5; a.stun = 26; a.face = pface; a.src = slot;
        atks.add(a);
        int fc = el == 7 ? 1 : el == 9 || el == 5 ? 2 : el == 13 ? 3 : el == 14 || el == 2 ? 4 : 0;
        for (int i = 0; i < 22; i++) { float an = rnd(0, 6.28f), v = rnd(1, 5); addFx(F_FIRE, x, y, cos(an) * v, sin(an) * v - 1, rnd(18, 30), rnd(8, 15), fc); }
        addFx(F_RING, x, y, 0, 0, 16, 60, el == 9 ? ECOL[9] : el == 0 || el == 8 || el == 1 || el == 7 ? 0xFFFFC14D : ECOL[el]);
        puffs(x, y + 20, 5);
        shake = 9;
    }

    private void hurtPlayer(float d, int dir, boolean silent) {
        if (state != PLAY || dGod) return;
        if (!silent && pInv > 0) return;
        if (!silent && hasObs && obsOn && obsLeft > 0) {
            obsLeft--; obsRegen = 0;
            txt(px, py - 72, "회피 (" + obsLeft + ")", 0xFF9FE6FF, 14); pInv = 16;
            ghost();
            return;
        }
        int dm = Math.max(1, Math.round(d));
        php -= dm;
        txt(px, py - 72, "-" + fmt(dm), DMG, 17);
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
        e.type = type; e.lv = level > 0 ? level : ELV[type]; e.x = e.homeX = x;
        boolean boss = isBoss(type);
        e.s = boss ? 1.35f + (e.lv > 1000 ? 0.15f : 0) : type == SEA_T ? 1.9f : type == 10 ? 0.95f : 1f;
        e.hp = e.max = (int) ((30 + e.lv * 16) * (boss ? 10 : type == SEA_T ? 7 : 1));
        e.atk = (int) ((5 + e.lv * 1.0f) * (boss ? 1.8f : type == SEA_T ? 1.6f : 1));
        e.windMax = boss ? 30 : type == SEA_T ? 40 : EBEH[type] == 1 ? 30 : 24;
        e.cool = 40; e.walk = rnd(0, 6); e.wanderT = (int) rnd(30, 150);
        enemies.add(e);
        return e;
    }
    private int expOf(Enemy e) { return (int) (needExp(e.lv) * (isBoss(e.type) ? 2.5f : e.type == SEA_T ? 4 : 0.3f)); }
    private int beliOf(Enemy e) { return (int) ((30 + e.lv * 6) * (isBoss(e.type) ? 12 : e.type == SEA_T ? 15 : 1)); }
    private float espd(Enemy e) { return isBoss(e.type) ? 1.9f : e.type == 10 ? 1.0f : e.type == SEA_T ? 1.5f : 1.5f + Math.min(e.lv, 2000) / 3000f; }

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
                for (Spawn s : spawns) if (s.e == e) { s.e = null; s.timer = isBoss(e.type) ? 60 * 60 * 2 : 360; }
            }
        }
    }

    private void upSea() {
        int s = seaAt(px);
        boolean deep = onBoat && s >= 0 && px - islX1(s) > 180 && islX0(s + 1) - px > 180;
        boolean exists = false;
        for (Enemy e : enemies) if (e.type == SEA_T && !e.dead) exists = true;
        if (deep && !exists && --seaTimer <= 0) {
            seaTimer = (int) rnd(1500, 2600);
            float x = clamp(px + pface * 320, islX1(s) + 120, islX0(s + 1) - 120);
            Enemy e = mkEnemy(SEA_T, x, Math.max(ISL_LV[s + 1], 30));
            e.y = 20; e.minX = islX1(s) + 60; e.maxX = islX0(s + 1) - 60; e.homeX = x; e.aggro = true; e.life = 1500;
            showToast("해왕류 출현!", 24); shake = 10;
            for (int i = 0; i < 16; i++) addFx(F_PUFF, x + rnd(-40, 40), 16, rnd(-2, 2), rnd(-5, -1), rnd(20, 34), rnd(5, 9), 0xFFFFFFFF);
        }
    }

    private void upWorldFruit() {
        if (--fruitSpawnT <= 0) {
            fruitSpawnT = FRUIT_EVERY;
            if (wfruits.size() < 2) {
                WFruit f = new WFruit();
                int i = rng.nextInt(NI);
                f.x = islX0(i) + rnd(120, ISL_W - 120); f.type = rollFruit();
                wfruits.add(f);
                showToast(ISL[i] + "에 열매가 떨어졌다!", 18);
            }
        }
        for (int i = wfruits.size() - 1; i >= 0; i--) {
            WFruit f = wfruits.get(i);
            if (++f.t > FRUIT_LIFE) { wfruits.remove(i); continue; }
            if (Math.abs(px - f.x) < 22 && py > -30) { pickFruit = f.type; wfruits.remove(i); menu = M_FRUIT; clearHeld(); }
        }
    }
    private int rollFruit() {
        float r = rng.nextFloat();
        int want = r < 0.04f ? 4 : r < 0.16f ? 3 : r < 0.40f ? 2 : r < 0.68f ? 1 : 0;
        ArrayList<Integer> c = new ArrayList<>();
        for (int i = 1; i <= NF; i++) if (F_RAR[i] == want) c.add(i);
        if (c.isEmpty()) for (int i = 1; i <= NF; i++) if (F_RAR[i] <= want) c.add(i);
        return c.get(rng.nextInt(c.size()));
    }

    private void upEnemy(Enemy e) {
        if (e.flash > 0) e.flash--;
        if (e.slow > 0) e.slow--;
        boolean sea = e.type == SEA_T;
        if (!sea) e.vy += G;
        e.x += e.vx; e.y += e.vy;
        float gnd = sea ? 20 : 0;
        if (e.y >= gnd) { e.y = gnd; if (e.vy > 0) e.vy = 0; if (e.dead || e.stun > 0 || e.freeze > 0) e.vx *= 0.84f; }
        if (sea && e.y < gnd) e.vy += 0.4f;
        e.x = clamp(e.x, e.minX, e.maxX);
        if (sea) {
            if (!e.dead && e.rise < 1) e.rise = Math.min(1, e.rise + 0.02f);
            if (e.life > 0 && --e.life <= 0) e.aggro = false;
            if (e.life <= 0 || e.dead) { e.rise -= 0.015f; if (e.rise <= 0) e.gone = true; }
            if (seaAt(px) < 0 && !e.dead) e.life = Math.min(e.life, 60);
        }
        if (e.dead) { e.dt++; return; }

        if (e.burn > 0 && --e.burnT <= 0) {
            e.burnT = 30; e.burn--;
            e.hp -= e.burnDmg; txt(e.x, e.y - 70 * e.s, fmt(e.burnDmg), e.burnEl == 13 ? 0xFFC08AF0 : 0xFFFF8A2A, 13);
            for (int i = 0; i < 5; i++) burstParticle(e.x + rnd(-8, 8), e.y - rnd(10, 55) * e.s, rnd(-0.5f, 0.5f), -1.5f, e.burnEl);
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
        float spd = espd(e) * (e.slow > 0 ? 0.4f : 1);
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
            if (Math.abs(e.x - e.homeX) > 100) e.wdir = e.x > e.homeX ? -1 : 1;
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
                if (EWEP[e.type] == 1 || EWEP[e.type] == 5 || EWEP[e.type] == 6) { Fx f = addSlash(e.x + e.face * 26, e.y - 36, 0.8f, 34, 0xFFFFFFFF); f.face = e.face; }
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
                else if (EWEP[e.type] == 0) { for (int i = -1; i <= 1; i++) { Atk a = proj(e.x + e.face * 22, e.y - 60, e.face * 6, i * 1.2f, 20, 20, e.atk * 0.8f, 10, 80, false); a.face = e.face; } }
                else { Atk a = proj(e.x + e.face * 30, e.y - 50, e.face * 8, 0, 34, 80, e.atk, 9, 50, false); a.pierce = true; a.face = e.face; a.col = 0xFFFFE0E0; }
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
                boolean orb = EWEP[e.type] == 0;
                Atk a = proj(e.x + e.face * 30, e.y - 52, e.face * 8, 0, orb ? 18 : 12, orb ? 18 : 8, e.atk / 2f, orb ? 10 : 4, 60, false); a.face = e.face;
            }
        } else {
            e.vx = e.face * 10;
            addFx(F_SPEED, e.x - e.face * 20, e.y - rnd(20, 70), 0, 0, 10, 0, INK);
            if (e.act == 4) { enemyHitbox(e, 80, 70, e.atk); Fx f = addSlash(e.x + e.face * 40, e.y - 50, 0, 56, 0xFFFFFFFF); f.face = e.face; }
        }
    }

    private void hitEnemy(Enemy e, Atk a) {
        boolean boss = isBoss(e.type) || e.type == SEA_T;
        float d = a.dmg * rnd(0.9f, 1.1f);
        boolean crit = rng.nextFloat() < 0.1f;
        if (crit) d *= 1.6f;
        int dm = dOneShot ? e.hp : Math.max(1, Math.round(d));
        e.hp -= dm; e.flash = 5; e.aggro = true; e.wind = 0;
        lastSlotHit = a.src;
        if (boss) e.act = 0;
        if (e.freeze <= 0) {
            e.stun = Math.max(e.stun, boss ? a.stun / 3 : a.stun);
            if (a.kbx != 0) e.vx = a.kbx * (boss ? 0.25f : 1);
            if (a.kby != 0 && e.type != SEA_T) e.vy = a.kby * (boss ? 0.2f : 1);
        }
        if (a.elem == 1 || a.elem == 7 || a.elem == 13) { e.burn = a.elem == 7 ? 6 : 4; e.burnT = 30; e.burnEl = a.elem; e.burnDmg = Math.max(1, Math.round(a.dmg * (a.elem == 7 ? 0.25f : 0.15f))); }
        if (a.freeze > 0) e.freeze = boss ? a.freeze / 3 : a.freeze;
        if (a.elem == 4 || a.elem == 14) e.slow = 150;
        float hx = e.x - a.face * 6, hy = e.y - 40 * e.s;
        addFx(F_STAR, hx, hy, 0, 0, 8, crit ? 18 : 12, a.elem > 0 ? ECOL[a.elem] : 0xFFFFFFFF);
        addFx(F_FLARE, hx, hy, 0, 0, 10, crit ? 46 : 30, a.elem > 0 ? ECOL[a.elem] : 0xFFFFD8A0);
        for (int i = 0; i < (crit ? 10 : 6); i++) addFx(F_SPARK, hx, hy, a.face * rnd(2, 8), rnd(-5, 3), 14, 0, a.elem > 0 ? ECOL[a.elem] : INK);
        if (crit) { zoom = Math.max(zoom, 1.05f); flashT = 3; }
        if (a.elem > 0) elemPuff(hx, hy, a.elem, 4);
        txt(e.x + rnd(-6, 6), e.y - 74 * e.s, (crit ? "!" : "") + fmt(dm), crit ? 0xFFFFD23A : 0xFFFFFFFF, crit ? 21 : 16);
        hitStop = crit ? 5 : 2;
        shake = Math.max(shake, crit ? 6 : 3);
        if (e.hp <= 0) killEnemy(e, a.face);
    }

    private void killEnemy(Enemy e, int dir) {
        e.dead = true; e.dt = 0; e.vx = dir * 5; e.vy = e.type == SEA_T ? 0 : -6; e.freeze = 0; e.burn = 0;
        boolean boss = isBoss(e.type) || e.type == SEA_T;
        int gx = expOf(e), gb = beliOf(e);
        addExp(gx); beli += gb;
        txt(e.x, e.y - 96 * e.s, "+" + fmt(gx) + " XP", 0xFF7FE3FF, 13);
        txt(e.x, e.y - 82 * e.s, "+" + fmt(gb) + " B", EXPY, 13);
        // 숙련도
        int mg = boss ? 5 : 1;
        if (lastSlotHit == 0) mStyle[style] += mg; else if (lastSlotHit == 1) mSword[sword] += mg; else if (fruit > 0) mFruit[fruit] += mg;
        if (boss) {
            showToast(EN[e.type] + " 격파!", 26);
            if (SWORD_DROP[e.type] >= 0 && rng.nextFloat() < 0.15f) {
                int s = SWORD_DROP[e.type];
                if ((swordOwn & (1 << s)) == 0) { swordOwn |= 1 << s; showToast(SWORD[s] + " 획득! (보스 드랍)", 24); }
            }
            if (rng.nextFloat() < 0.04f) { pickFruit = rollFruit(); menu = M_FRUIT; clearHeld(); showToast("보스가 열매를 떨어뜨렸다!", 20); }
        }
        if (qTarget == e.type) {
            qProg++;
            if (qProg >= qNeed) {
                addExp(qExp); beli += qBeli;
                showToast("퀘스트 완료!  +" + fmt(qExp) + " XP  +" + fmt(qBeli) + " B", 17);
                qTarget = -1; qProg = 0;
            }
        }
        save();
    }
    private void addExp(int g) {
        if (lv >= MAX_LV) return;
        exp += g;
        int gained = 0;
        while (exp >= needExp(lv) && lv < MAX_LV) { exp -= needExp(lv); lv++; pts += 3; gained++; }
        if (lv >= MAX_LV) exp = 0;
        if (gained > 0) {
            php = maxHp(); en = maxEn();
            showToast("레벨 업!  Lv." + lv + (gained > 1 ? "  (+" + gained + ")" : ""), 28);
            addFx(F_RING, px, py - 36, 0, 0, 24, 60, EXPY);
            for (int i = 0; i < 14; i++) addFx(F_STAR, px + rnd(-30, 30), py - rnd(0, 80), 0, -1, rnd(14, 24), rnd(6, 10), EXPY);
        }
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
                    if (e.dead || Math.abs(e.x - a.x) > 190 || e.type == SEA_T) continue;
                    e.vx += Math.signum(a.x - e.x) * (isBoss(e.type) ? 0.3f : 0.9f);
                    e.vx = clamp(e.vx, -6, 6);
                }
                if (tick % 2 == 0) { float an = rnd(0, 6.28f); addFx(F_PUFF, a.x + cos(an) * 70, a.y + sin(an) * 50, -cos(an) * 3, -sin(an) * 2, 18, 5, ECOL[a.elem]); }
                if (a.life == 1) {
                    Atk b = new Atk(); b.fromP = true; b.x = a.x; b.y = a.y; b.w = 180; b.h = 130; b.dmg = a.dmg * 4; b.life = 1; b.elem = a.elem; b.kby = -5; b.stun = 26; b.face = a.face; b.src = a.src; atks.add(b);
                    addFx(F_RING, a.x, a.y, 0, 0, 20, 90, ECOL[a.elem]); shake = 9;
                }
            }

            if (a.fromP) {
                for (int j = 0; j < enemies.size(); j++) {
                    Enemy e = enemies.get(j);
                    if (e.dead || a.hit.contains(e) || (e.type == SEA_T && e.rise < 0.5f)) continue;
                    if (overlap(a, e.x, e.y - 62 * e.s, 24 * e.s, 62 * e.s)) {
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
            case 24: if (tick % 3 == 0) addFx(F_SPEED, a.x - a.face * 16, a.y + rnd(-6, 6), 0, 0, 8, 0, 0xFFFFFFFF); break;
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
    private void elemPuff(float x, float y, int el, int n) { for (int i = 0; i < n; i++) burstParticle(x, y, rnd(-2.5f, 2.5f), rnd(-3, 0.5f), el); }
    private void burstParticle(float x, float y, float vx, float vy, int el) {
        switch (el) {
            case 1: addFx(F_FIRE, x, y, vx, vy, rnd(14, 22), rnd(5, 10), 0); break;
            case 7: addFx(F_FIRE, x, y, vx, vy, rnd(16, 26), rnd(6, 12), 1); break;
            case 8: addFx(F_FIRE, x, y, vx, vy, rnd(12, 18), rnd(5, 9), 0); if (rng.nextFloat() < 0.3f) addFx(F_PUFF, x, y, vx * 0.5f, vy * 0.5f, 22, 6, 0xFF6A6A6A); break;
            case 2: addFx(F_SHARD, x, y, vx, vy, 20, rnd(4, 8), ECOL[2]); break;
            case 14: addFx(F_SHARD, x, y, vx, vy, 22, rnd(3, 6), 0xFFFFFFFF); break;
            case 3: case 6: case 16: addFx(F_SPARK, x, y, vx * 2, vy * 2, 10, 0, ECOL[el]); break;
            case 0: case 12: case 15: addFx(F_SPARK, x, y, vx * 2, vy * 2, 10, 0, 0xFFFFFFFF); break;
            default: addFx(F_PUFF, x, y, vx, vy, rnd(18, 28), rnd(4, 8), ECOL[el]); break;
        }
    }
    private void pillarParticle(Atk a) {
        int el = a.elem;
        float x = a.x + rnd(-22, 22), y = a.y + 55;
        if (el == 1 || el == 7 || el == 0) addFx(F_FIRE, x, y, rnd(-0.6f, 0.6f), rnd(-5, -2.5f), rnd(18, 28), rnd(7, 13), el == 7 ? 1 : 0);
        else if (el == 2 || el == 14) addFx(F_SHARD, x, y, rnd(-0.5f, 0.5f), rnd(-5, -2), 22, rnd(5, 8), ECOL[el]);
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
        boolean swim = !onBoat && inSea(px) && py >= 19;
        if (swim) { float r = pT * 0.15f; p[FUA] = 2.4f + sin(r) * 0.6f; p[FFA] = p[FUA] + 0.4f; p[BUA] = 2.4f - sin(r) * 0.6f; p[BFA] = p[BUA] + 0.4f; p[LEAN] = 0.5f; }
        else if (!pOnG) {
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
        if (e.type == 10) { p[FUA] = 1.5f; p[FFA] = 1.6f; p[BUA] = 1.4f; p[BFA] = 1.5f; p[LEAN] = 0.2f; }
        if (Math.abs(e.vx) > 0.3f && e.stun <= 0 && e.freeze <= 0) { runPose(p, e.walk, clamp(Math.abs(e.vx) / 2f, 0.4f, 1)); if (e.type == 10) { p[FUA] = 1.5f; p[FFA] = 1.6f; } }
        int w = EWEP[e.type];
        if (w == 1 || w == 5) { p[FFA] = p[FUA] + 1.2f; p[WA] = p[FFA] + 1.1f; }
        if (w == 4 || w == 6) { p[FFA] = p[FUA] + 1.0f; p[WA] = p[FFA] + 1.3f; }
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

        if (hat == 6 || hat == 13 || hat == 17) {
            fill(); col(hat == 13 ? 0xFF2A1A1A : hat == 17 ? 0xFF2A2A2A : 0xFFF4F4F4, a);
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
        stroke(3.1f); col(body, a);
        path.reset();
        float[][] legs = {{p[LT], p[LK]}, {p[RT], p[RK]}};
        for (float[] l : legs) {
            float[] kn = seg(hx, hy, l[0], 14), ft = seg(kn[0], kn[1], l[0] - l[1], 14);
            path.moveTo(hx, hy); path.lineTo(kn[0], kn[1]); path.lineTo(ft[0], ft[1]);
            float fa = l[0] - l[1] + 1.57f;
            path.lineTo(ft[0] + sin(fa) * 3.5f, ft[1] + cos(fa) * 3.5f);
        }
        c.drawPath(path, pt);
        stroke(haki ? 3.8f : 3.1f); col(armC, a);
        path.reset(); path.moveTo(shx, shy); path.lineTo(be[0], be[1]); path.lineTo(bh[0], bh[1]);
        c.drawPath(path, pt);
        stroke(3.8f); col(body, a);
        c.drawLine(hx, hy, nx, ny, pt);
        fill(); col(armC, a); c.drawCircle(bh[0], bh[1], haki ? 2.6f : 1.9f, pt);
        col(body, a); c.drawCircle(hdx, hdy, 8.6f, pt);
        drawHat(c, hat, hdx, hdy, a);
        float[] fe = seg(shx, shy, p[FUA], 11), fh = seg(fe[0], fe[1], p[FFA], 11);
        stroke(haki ? 3.8f : 3.1f); col(armC, a);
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
                for (int i = -2; i <= 2; i++) { path.reset(); path.moveTo(x + i * 4 - 2, y - 6); path.lineTo(x + i * 4, y - 14 + Math.abs(i)); path.lineTo(x + i * 4 + 2, y - 6); path.close(); c.drawPath(path, pt); }
                break;
            }
            case 13: {
                fill(); col(0xFF1A1A1A, a);
                path.reset(); path.moveTo(x - 15, y - 6); path.quadTo(x, y - 24, x + 15, y - 6); path.quadTo(x, y - 10, x - 15, y - 6); path.close(); c.drawPath(path, pt);
                fill(); col(0xFFFFFFFF, a); c.drawCircle(x, y - 12, 2.4f, pt);
                stroke(1.2f); c.drawLine(x - 3, y - 8.5f, x + 3, y - 7, pt); c.drawLine(x + 3, y - 8.5f, x - 3, y - 7, pt);
                break;
            }
            case 14: {   // 광대: 빨간 코 + 삐죽 머리
                fill(); col(0xFF3A7AD8, a);
                for (int i = -1; i <= 1; i += 2) { path.reset(); path.moveTo(x + i * 4, y - 6); path.lineTo(x + i * 14, y - 14); path.lineTo(x + i * 7, y - 2); path.close(); c.drawPath(path, pt); }
                col(0xFFE8322B, a); c.drawCircle(x + 8, y + 0.5f, 3, pt);
                break;
            }
            case 15: {   // 지느러미
                fill(); col(0xFF3A6AAA, a);
                path.reset(); path.moveTo(x - 6, y - 6); path.lineTo(x - 2, y - 19); path.lineTo(x + 5, y - 7); path.close(); c.drawPath(path, pt);
                stroke(1.2f); col(INK, a); c.drawPath(path, pt);
                break;
            }
            case 16: {   // 요리사 모자
                fill(); col(0xFFFFFFFF, a);
                c.drawRect(x - 7, y - 14, x + 7, y - 5, pt);
                c.drawCircle(x - 4, y - 16, 5, pt); c.drawCircle(x + 4, y - 16, 5, pt); c.drawCircle(x, y - 19, 5, pt);
                stroke(1.2f); col(INK, a); c.drawRect(x - 7, y - 14, x + 7, y - 5, pt);
                break;
            }
            case 17: {   // 정장 모자
                fill(); col(0xFF1A1A1A, a);
                c.drawRect(x - 6, y - 20, x + 6, y - 7, pt); c.drawRect(x - 11, y - 8, x + 11, y - 5.5f, pt);
                break;
            }
            case 18: {   // 왕관
                fill(); col(0xFFFFD23A, a);
                path.reset(); path.moveTo(x - 9, y - 6); path.lineTo(x - 9, y - 16); path.lineTo(x - 4, y - 11); path.lineTo(x, y - 18); path.lineTo(x + 4, y - 11); path.lineTo(x + 9, y - 16); path.lineTo(x + 9, y - 6); path.close();
                c.drawPath(path, pt); stroke(1.2f); col(INK, a); c.drawPath(path, pt);
                break;
            }
            case 19: {   // 뿔
                stroke(2.4f); col(0xFF8A5A2B, a);
                c.drawLine(x - 4, y - 7, x - 10, y - 20, pt); c.drawLine(x - 8, y - 15, x - 14, y - 16, pt);
                c.drawLine(x + 4, y - 7, x + 10, y - 20, pt); c.drawLine(x + 8, y - 15, x + 14, y - 16, pt);
                fill(); col(0xFFE8A0B0, a); c.drawRect(x - 9, y - 9, x + 9, y - 5, pt);
                break;
            }
            case 20: {   // 늑대 귀
                fill(); col(0xFF5A5A5A, a);
                for (int i = -1; i <= 1; i += 2) { path.reset(); path.moveTo(x + i * 2, y - 7); path.lineTo(x + i * 8, y - 18); path.lineTo(x + i * 9, y - 5); path.close(); c.drawPath(path, pt); }
                break;
            }
        }
    }

    // weapon: 0 없음 1 도 2 단검 3 총 4 도끼 5 대검 6 창 / 10+n = 플레이어 검 n
    private void drawWeapon(Canvas c, int w, float hx, float hy, float ang, int a) {
        if (w == 0) return;
        float dx = sin(ang), dy = cos(ang);
        int shape = w >= 10 ? SWORD_SHAPE[w - 10] : w == 1 || w == 5 ? 0 : w == 4 ? 1 : w == 6 ? 2 : -1;
        int bladeC = w >= 10 ? (busoOn ? 0xFF3A1A4A : SWORD_COL[w - 10]) : w == 5 ? 0xFFF2E7B0 : 0xFFE8EEF4;
        if (shape == 0 || shape == 5) {
            float L = w == 5 ? 40 : 36;
            for (int n = 0; n < (shape == 5 ? 3 : 1); n++) {
                float off = (n - (shape == 5 ? 1 : 0)) * 0.35f;
                float ddx = sin(ang + off), ddy = cos(ang + off);
                float tx = hx + ddx * L, ty = hy + ddy * L, mx = hx + ddx * L * 0.5f - ddy * 3, my = hy + ddy * L * 0.5f + ddx * 3;
                stroke(3.6f); col(INK, a);
                path.reset(); path.moveTo(hx, hy); path.quadTo(mx, my, tx, ty); c.drawPath(path, pt);
                stroke(2f); col(bladeC, a); c.drawPath(path, pt);
            }
            stroke(3); col(INK, a);
            c.drawLine(hx - dx * 6, hy - dy * 6, hx, hy, pt);
            c.drawLine(hx + dy * 4, hy - dx * 4, hx - dy * 4, hy + dx * 4, pt);
        } else if (shape == 1) {
            stroke(3.2f); col(0xFF6B4423, a); c.drawLine(hx - dx * 4, hy - dy * 4, hx + dx * 32, hy + dy * 32, pt);
            fill(); col(w >= 10 ? bladeC : 0xFF9AA3AA, a);
            float bx = hx + dx * 28, by = hy + dy * 28;
            path.reset(); path.moveTo(bx, by); path.lineTo(bx + dy * 12 + dx * 6, by - dx * 12 + dy * 6); path.lineTo(bx + dy * 12 - dx * 8, by - dx * 12 - dy * 8); path.close();
            c.drawPath(path, pt); stroke(1.5f); col(INK, a); c.drawPath(path, pt);
        } else if (shape == 2) {
            stroke(2.6f); col(0xFF8A6A3A, a); c.drawLine(hx - dx * 14, hy - dy * 14, hx + dx * 40, hy + dy * 40, pt);
            fill(); col(w >= 10 ? bladeC : 0xFFD8D8D8, a);
            float bx = hx + dx * 40, by = hy + dy * 40;
            path.reset(); path.moveTo(bx + dx * 12, by + dy * 12); path.lineTo(bx + dy * 4, by - dx * 4); path.lineTo(bx - dy * 4, by + dx * 4); path.close();
            c.drawPath(path, pt); stroke(1.3f); col(INK, a); c.drawPath(path, pt);
        } else if (shape == 3) {
            stroke(4.4f); col(INK, a); c.drawLine(hx - dx * 6, hy - dy * 6, hx + dx * 34, hy + dy * 34, pt);
            stroke(2.6f); col(bladeC, a); c.drawLine(hx - dx * 6, hy - dy * 6, hx + dx * 34, hy + dy * 34, pt);
        } else if (shape == 4) {
            stroke(3); col(0xFF5A3A1A, a); c.drawLine(hx - dx * 4, hy - dy * 4, hx + dx * 24, hy + dy * 24, pt);
            float bx = hx + dx * 28, by = hy + dy * 28;
            fill(); col(bladeC, a); c.drawCircle(bx, by, 7, pt);
            stroke(1.6f); col(INK, a); c.drawCircle(bx, by, 7, pt);
            for (int i = 0; i < 6; i++) { float an = i * 1.05f; c.drawLine(bx + cos(an) * 7, by + sin(an) * 7, bx + cos(an) * 11, by + sin(an) * 11, pt); }
        } else if (w == 2) {
            stroke(2.4f); col(0xFFB0B8C0, a); c.drawLine(hx, hy, hx + dx * 14, hy + dy * 14, pt);
        } else if (w == 3) {
            stroke(4.2f); col(0xFF3B2A1A, a); c.drawLine(hx - dx * 4, hy - dy * 4, hx + dx * 20, hy + dy * 20, pt);
            stroke(2); col(INK, a); c.drawLine(hx + dx * 20, hy + dy * 20, hx + dx * 30, hy + dy * 30, pt);
        }
    }

    private void drawBoat(Canvas c, float x) {
        float bob = sin(tick * 0.08f) * 1.2f, k = boat == 2 ? 1.35f : boat == 1 ? 1.15f : 1f;
        int dir = onBoat ? pface : 1;
        c.save(); c.translate(x, 14 + bob); c.scale(k, k);
        fill(); col(boat == 2 ? 0xFF6A3A1A : 0xFF8A5A2B, 255);
        path.reset(); path.moveTo(-40, -10); path.lineTo(40, -10); path.lineTo(30, 6); path.lineTo(-32, 6); path.close(); c.drawPath(path, pt);
        stroke(2.2f); col(INK, 255); c.drawPath(path, pt);
        stroke(1.2f); col(0xFF5E3A1A, 255); c.drawLine(-36, -3, 35, -3, pt);
        if (boat == 2) { fill(); col(0xFF2A1A0A, 255); for (int i = -2; i <= 2; i++) c.drawCircle(i * 13, -5, 2, pt); }
        int masts = boat == 2 ? 2 : 1;
        for (int m = 0; m < masts; m++) {
            float mx = masts == 2 ? (m == 0 ? -12 : 14) : 0;
            stroke(3); col(0xFF5E3A1A, 255); c.drawLine(mx, -10, mx, -78, pt);
            float bill = 8 + Math.abs(pvx) * 1.5f + sin(tick * 0.1f) * 1.5f;
            fill(); col(0xFFF6F1E4, 255);
            path.reset(); path.moveTo(mx + 2, -74); path.quadTo(mx + 2 + bill * dir, -50, mx + 2, -24); path.close(); c.drawPath(path, pt);
            stroke(1.8f); col(INK, 255); c.drawPath(path, pt);
            if (boat >= 1) { fill(); col(0xFFD8352A, 255); c.drawRect(mx - 1, -60, mx + 3, -54, pt); }
        }
        fill(); col(INK, 255); path.reset(); path.moveTo(0, -78); path.lineTo(16 * dir, -74); path.lineTo(0, -70); path.close(); c.drawPath(path, pt);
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

    private final float[] labs = new float[80]; private int nLab;
    private void drawEnemy(Canvas c, Enemy e) {
        boolean sea = e.type == SEA_T;
        if (sea) drawSerpent(c, e);
        else {
            float al = e.dead ? 1 - Math.max(0, (e.dt - 50) / 30f) : 1;
            int tint = impactT > 3 ? 0xFFF8F4EC : e.freeze > 0 ? 0xFF5FA8D8 : e.flash > 3 ? 0xFFFFFFFF : e.flash > 0 ? 0xFFFF5A4A : e.slow > 0 ? 0xFF8A7A4A : 0;
            float rot = e.dead ? Math.min(1.5f, e.dt * 0.09f) : 0;
            drawStick(c, e.x, e.y, e.s, e.face, ECOLR[e.type], poseE(e), EHAT[e.type], EWEP[e.type], e.y >= -1, rot, al, tint, isBoss(e.type) && e.lv >= 1000);
            if (e.freeze > 0) {
                fill(); col(0xFFBFEFFF, 110); c.drawRect(e.x - 16 * e.s, e.y - 76 * e.s, e.x + 16 * e.s, e.y, pt);
                stroke(1.5f); col(0xFFFFFFFF, 200); c.drawRect(e.x - 16 * e.s, e.y - 76 * e.s, e.x + 16 * e.s, e.y, pt);
            }
            if (EBEH[e.type] == 5 && e.wind > 0) { fill(); col(0xFFFFF4A0, 180); c.drawCircle(e.x + e.face * 20, e.y - 70 * e.s, 6 + (1 - e.wind / (float) e.windMax) * 6, pt); }
        }
        if (!e.dead && (!sea || e.rise > 0.5f)) {
            boolean boss = isBoss(e.type) || sea;
            float ty = sea ? 20 - 110 : e.y - 84 * e.s;
            boolean clash = false;
            for (int i = 0; i < nLab; i += 2) if (Math.abs(labs[i] - e.x) < 78 && Math.abs(labs[i + 1] - ty) < 14) { clash = true; break; }
            if (clash && !(e.hp < e.max || e.aggro)) return;
            if (nLab < labs.length) { labs[nLab++] = e.x; labs[nLab++] = ty; }
            if (clash) { hpBar(c, e.x - 22 * e.s, ty - 2, 44 * e.s, 4, e.hp / (float) e.max, DMG); return; }
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(boss ? 12 : 10);
            outlineText(c, EN[e.type] + " Lv." + fmt(e.lv), e.x, ty - 6, boss ? 0xFFFFD23A : (e.lv > lv + 30 ? 0xFFFF7A6A : 0xFFFFFFFF));
            if (e.hp < e.max || e.aggro) hpBar(c, e.x - 22 * e.s, ty - 2, 44 * e.s, 4, e.hp / (float) e.max, DMG);
            if (e.wind > 0 && e.wind < 14) { pt.setTextSize(18); outlineText(c, "!", e.x, ty - 18, 0xFFFF4A3A); }
        }
    }

    private void drawNpc(Canvas c, int i) {
        float x = npcX(i);
        int[] n = npcs.get(i);
        float[] p = basePose();
        p[FUA] = 0.25f + sin(tick * 0.05f + i) * 0.15f;
        int kind = n[2];
        int hat = kind == K_MARKET ? 3 : kind == K_GACHA ? 7 : kind == K_SWORD ? 2 : kind == K_BUSO ? 5 : kind == K_STYLE ? (n[3] == 1 ? 16 : n[3] == 4 ? 15 : 10)
                : kind == K_OBS ? 11 : kind == K_SORU ? 4 : kind == K_SPAWN ? 0 : kind == K_SAILOR ? 13 : 8;
        int face = px < x ? -1 : 1;
        if (kind == K_BUSO) { p[FUA] = 1.2f; p[FFA] = 2.6f; }
        if (kind == K_SPAWN) {     // 스폰 포인트: 빛나는 표석
            fill(); col(spawnIsl == n[0] ? 0xFF8AE0FF : 0xFFCFCFCF, 255); c.drawRect(x - 10, -36, x + 10, 0, pt);
            stroke(2); col(INK, 255); c.drawRect(x - 10, -36, x + 10, 0, pt);
            if (spawnIsl == n[0]) { stroke(1.5f); col(0xFF8AE0FF, (int) (120 + 100 * sin(tick * 0.1f))); c.drawCircle(x, -18, 22, pt); }
        } else drawStick(c, x, 0, 1, face, 0xFF4A3B30, p, hat, kind == K_SWORD ? 10 + n[3] : 0, true, 0, 1, 0, kind == K_BUSO);
        pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(10);
        outlineText(c, npcName(i), x, kind == K_SPAWN ? -46 : -84, kind == K_QUEST ? EXPY : 0xFFFFF2C8);
        if (kind == K_QUEST && qTarget < 0 && lv >= ISL_LV[n[0]]) { pt.setTextSize(20); outlineText(c, "!", x, -98 + sin(tick * 0.1f) * 3, EXPY); }
    }

    // ================= 렌더: 배경 =================
    private float islBlend() {
        float cx = camX + W / 2;
        int i = islAt(cx);
        if (i >= 0) return i;
        int s = seaAt(cx);
        if (s < 0) return 0;
        return s + clamp((cx - islX1(s)) / (islX0(s + 1) - islX1(s)), 0, 1);
    }
    private void drawWorld(Canvas c) {
        float b = islBlend();
        int i0 = (int) Math.floor(b), i1 = Math.min(NI - 1, i0 + 1);
        float t = b - i0;
        int top = lerpColor(SKY[i0][0], SKY[i1][0], t), bot = lerpColor(SKY[i0][1], SKY[i1][1], t);
        fill(); pt.setShader(new LinearGradient(0, 0, 0, H, top, bot, Shader.TileMode.CLAMP)); col(0xFFFFFFFF, 255);
        c.drawRect(0, 0, W, H, pt); pt.setShader(null);
        boolean dark = Math.abs(b - 10) < 0.6f;
        float sx = W * 0.82f, sy = 62;
        glow(c, sx, sy, 120, dark ? 0xFF8A8AB0 : 0xFFFFE6A0, dark ? 70 : 90);
        if (!dark) {
            afill();
            for (int i = 0; i < 6; i++) {
                float an = 1.75f + i * 0.28f + sin(tick * 0.004f + i) * 0.05f, w = 0.05f + (i % 3) * 0.025f;
                path.reset(); path.moveTo(sx, sy);
                path.lineTo(sx + cos(an - w) * 700, sy + sin(an - w) * 700); path.lineTo(sx + cos(an + w) * 700, sy + sin(an + w) * 700); path.close();
                acol(0xFFFFF4D0, 6); c.drawPath(path, ap);
            }
        }
        fill(); col(dark ? 0xFFE8E8C8 : 0xFFFFF8E0, 255); c.drawCircle(sx, sy, dark ? 22 : 24, pt);
        for (float[] cl : clouds) {
            float x = ((cl[0] - camX * 0.15f) % (W + 300) + W + 300) % (W + 300) - 150, y = cl[1], k = cl[2];
            col(dark ? 0xFF4A4A5A : 0xFFFFFFFF, 220);
            c.drawOval(new RectF(x, y, x + 70 * k, y + 22 * k), pt);
            c.drawOval(new RectF(x + 18 * k, y - 12 * k, x + 54 * k, y + 14 * k), pt);
        }
        float hor = gy - 40 - camY * 0.3f;
        col(dark ? 0xFF2A3A4A : b > 11.5f ? 0xFF2A7AAA : 0xFF4FA7DA, 255); c.drawRect(0, hor, W, H, pt);
        stroke(1.5f); col(0xFFFFFFFF, 70);
        pt.setShader(new LinearGradient(0, hor, 0, H, 0x00000000, 0x55001020, Shader.TileMode.CLAMP)); col(0xFFFFFFFF, 255); c.drawRect(0, hor, W, H, pt); pt.setShader(null);
        glowE(c, sx, hor + 6, 160, 10, 0xFFFFF0C0, dark ? 30 : 120);
        for (int i = 0; i < 14; i++) {
            float xx = ((i * 137 + tick * 0.4f * (1 + i % 3) - camX * 0.3f) % (W + 40) + W + 40) % (W + 40) - 20, yy = hor + 4 + (i * 23 % 50);
            float tw = 0.5f + 0.5f * sin(tick * 0.09f + i * 1.7f);
            glowE(c, xx, yy, 10 * tw + 2, 2.5f, 0xFFFFFFFF, (int) (160 * tw));
        }
        stroke(1.5f); col(0xFFFFFFFF, 70);
        for (int i = 0; i < 6; i++) {
            float yy = hor + 6 + i * 9, off = ((tick * (0.3f + i * 0.1f) - camX * (0.2f + i * 0.05f)) % 60 + 60) % 60;
            for (float xx = -60 + off; xx < W; xx += 60) c.drawLine(xx, yy, xx + 18, yy, pt);
        }
        fill(); col(dark ? 0xFF3A3A4A : 0xFF8DBFD6, 255);
        float off = camX * 0.25f;
        for (int i = 0; i < 4; i++) {
            float bx = i * 700 - off % 2800;
            if (bx < -400) bx += 2800;
            c.drawOval(new RectF(bx, hor - 18, bx + 260, hor + 10), pt);
        }

        c.save();
        c.translate(-camX, gy - camY);
        for (int i = 0; i < NI; i++) drawIsland(c, i);
        for (int s = 0; s < NI - 1; s++) {
            float a = islX1(s), bb = islX0(s + 1);
            if (bb < camX - 20 || a > camX + W + 20) continue;
            fill(); col(0xFF2F8BC9, 255); c.drawRect(Math.max(a, camX - 20), 14, Math.min(bb, camX + W + 20), H + 300, pt);
            col(0xFF266FA3, 255); c.drawRect(Math.max(a, camX - 20), 60, Math.min(bb, camX + W + 20), H + 300, pt);
            drawWaveLine(c, Math.max(a, camX - 20), Math.min(bb, camX + W + 20), 14, 0xFFBFE6FF);
        }
        c.restore();
    }

    private void drawIsland(Canvas c, int idx) {
        float x0 = islX0(idx), x1 = islX1(idx);
        if (x1 < camX - 60 || x0 > camX + W + 60) return;
        boolean ship = idx == 4;
        switch (idx) {
            case 0: for (float hx : new float[]{180, 300}) drawHouse(c, x0 + hx, ((int) hx / 10) % 3); for (float k : new float[]{20, 480, 700, 860}) drawPalm(c, x0 + k, 1); break;
            case 1: drawTent(c, x0 + 260, 0xFFD84A3A); drawTent(c, x0 + 420, 0xFF3A7AD8); flag(c, x0 + 560, 0, 0xFF111111, 0xFFFFFFFF, true); for (float k : new float[]{700, 840}) drawPalm(c, x0 + k, 1); break;
            case 2: drawFort(c, x0 + 220, x0 + 600, 0xFFC9CDD2); break;
            case 3: drawArch(c, x0 + 300); drawArch(c, x0 + 520); for (float k : new float[]{40, 760}) drawPalm(c, x0 + k, 1); break;
            case 4: drawShipDeck(c, x0, x1); break;
            case 5: for (float k : new float[]{30, 260, 420, 560, 720, 860}) drawPine(c, x0 + k); break;
            case 6: drawPyramid(c, x0 + 560); for (float k : new float[]{60, 300, 420, 820}) drawCactus(c, x0 + k); break;
            case 7: drawTemple(c, x0 + 480); break;
            case 8: for (float k : new float[]{40, 360, 560, 800}) drawMangrove(c, x0 + k); break;
            case 9: drawCourt(c, x0 + 420); break;
            case 10: for (float k : new float[]{40, 260, 480, 720}) drawDeadTree(c, x0 + k); for (float k : new float[]{330, 400, 560, 640}) drawGrave(c, x0 + k); break;
            case 11: drawFort(c, x0 + 260, x0 + 860, 0xFF8A7A6A); flag(c, x0 + 500, -84, 0xFFFFFFFF, 0xFF2B5EA8, false); break;
            case 12: drawDome(c, x0 + 500); for (float k : new float[]{60, 260, 760}) drawCoral(c, x0 + k); break;
        }
        if (ship) return;
        boolean sky = idx == 7;
        fill(); pt.setShader(new LinearGradient(0, 0, 0, 150, DIRT[idx], lerpColor(DIRT[idx], 0xFF1A1008, 0.55f), Shader.TileMode.CLAMP));
        col(0xFFFFFFFF, 255); c.drawRect(x0, 0, x1, H + 300, pt); pt.setShader(null);
        col(lerpColor(GRASS[idx], 0xFF000000, 0.25f), 255); c.drawRect(x0, 4, x1, 11, pt);
        col(GRASS[idx], 255); c.drawRect(x0, -2, x1, 7, pt);
        col(0xFFFFFFFF, 70); c.drawRect(x0, -1, x1, 1.5f, pt);
        if (sky) { col(0xFFFFFFFF, 255); for (float x = x0; x < x1; x += 26) c.drawCircle(x + 13, 4, 15, pt); }
        stroke(2.2f); col(INK, 255); c.drawLine(x0, -2, x1, -2, pt);
        float s0 = Math.max(x0, camX - 20), s1 = Math.min(x1, camX + W + 20);
        if (idx <= 3 || idx == 8) {
            stroke(1.6f); col(0xFF2E6B2E, 140);
            for (float x = s0 - (s0 % 23); x < s1; x += 23) { c.drawLine(x, -2, x - 2, -7, pt); c.drawLine(x + 3, -2, x + 4, -6, pt); }
        }
        fill(); col(0xFF000000, 25);
        for (float x = s0 - (s0 % 61); x < s1; x += 61) { float yy = 24 + (Math.abs(x) % 40); c.drawOval(new RectF(x, yy, x + 14, yy + 6), pt); }
        stroke(2.2f); col(INK, 255);
        if (idx > 0) { c.drawLine(x0, -2, x0, H + 300, pt); drawDock(c, x0, -1); }
        if (idx < NI - 1) { c.drawLine(x1, -2, x1, H + 300, pt); drawDock(c, x1, 1); }
        sign(c, x0 + 20, idx);
    }
    private void sign(Canvas c, float sx, int idx) {
        stroke(3); col(0xFF6B4423, 255); c.drawLine(sx, 0, sx, -34, pt);
        fill(); col(0xFFD9B98A, 255); c.drawRect(sx - 4, -48, sx + 78, -30, pt);
        stroke(1.6f); col(INK, 255); c.drawRect(sx - 4, -48, sx + 78, -30, pt);
        pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(8.5f); fill(); col(INK, 255);
        c.drawText(ISL[idx], sx, -40, pt);
        pt.setTextSize(7); c.drawText("Lv." + ISL_LV[idx] + "~" + ISL_LV2[idx], sx, -32.5f, pt);
    }
    private void drawShipDeck(Canvas c, float x0, float x1) {
        fill(); col(0xFF2F8BC9, 255); c.drawRect(x0, 14, x1, H + 300, pt);
        col(0xFF7A5230, 255);
        path.reset(); path.moveTo(x0 - 20, -6); path.lineTo(x1 + 20, -6); path.lineTo(x1 - 30, 60); path.lineTo(x0 + 30, 60); path.close(); c.drawPath(path, pt);
        stroke(2.4f); col(INK, 255); c.drawPath(path, pt);
        stroke(1.2f); col(0xFF5E3A1A, 255); for (float y = 8; y < 60; y += 12) c.drawLine(x0 + 10, y, x1 - 10, y, pt);
        fill(); col(0xFF9A6A3A, 255); c.drawRect(x0, -6, x1, 2, pt);
        stroke(2); col(INK, 255); c.drawLine(x0, -2, x1, -2, pt);
        stroke(2); col(0xFF5E3A1A, 255);
        for (float x = x0 + 10; x < x1; x += 30) c.drawLine(x, -2, x, -16, pt);
        c.drawLine(x0, -16, x1, -16, pt);
        for (float mx : new float[]{x0 + 250, x0 + 620}) {
            stroke(5); col(0xFF5E3A1A, 255); c.drawLine(mx, -2, mx, -190, pt);
            fill(); col(0xFFF6F1E4, 255);
            path.reset(); path.moveTo(mx, -180); path.quadTo(mx + 60, -130, mx, -60); path.close(); c.drawPath(path, pt);
            stroke(1.8f); col(INK, 255); c.drawPath(path, pt);
        }
        fill(); col(0xFFFFFFFF, 255); c.drawRect(x0 + 380, -70, x0 + 520, -2, pt);
        stroke(2); col(INK, 255); c.drawRect(x0 + 380, -70, x0 + 520, -2, pt);
        pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(14); fill(); col(0xFFB8482F, 255); c.drawText("요리선", x0 + 450, -40, pt);
        drawWaveLine(c, Math.max(x0, camX - 20), Math.min(x1, camX + W + 20), 14, 0xFFBFE6FF);
        sign(c, x0 + 20, 4);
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
    private void drawTent(Canvas c, float x, int color) {
        fill(); col(color, 255);
        path.reset(); path.moveTo(x - 50, 0); path.lineTo(x, -70); path.lineTo(x + 50, 0); path.close(); c.drawPath(path, pt);
        col(0xFFFFFFFF, 255); path.reset(); path.moveTo(x - 25, 0); path.lineTo(x, -70); path.lineTo(x - 8, 0); path.close(); c.drawPath(path, pt);
        stroke(2); col(INK, 255); path.reset(); path.moveTo(x - 50, 0); path.lineTo(x, -70); path.lineTo(x + 50, 0); c.drawPath(path, pt);
        flag(c, x, -70, color, 0xFFFFFFFF, false);
    }
    private void drawArch(Canvas c, float x) {
        fill(); col(0xFFE8E0C8, 255);
        c.drawRect(x - 50, -90, x - 34, 0, pt); c.drawRect(x + 34, -90, x + 50, 0, pt);
        c.drawRect(x - 56, -104, x + 56, -88, pt);
        stroke(1.8f); col(INK, 255);
        c.drawRect(x - 50, -90, x - 34, 0, pt); c.drawRect(x + 34, -90, x + 50, 0, pt); c.drawRect(x - 56, -104, x + 56, -88, pt);
        fill(); col(0xFF3A6AAA, 255);
        path.reset(); path.moveTo(x - 12, -104); path.lineTo(x, -124); path.lineTo(x + 12, -104); path.close(); c.drawPath(path, pt);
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
    private void drawMangrove(Canvas c, float x) {
        stroke(4); col(0xFF6B5A3A, 255);
        for (int i = -2; i <= 2; i++) { path.reset(); path.moveTo(x + i * 10, 0); path.quadTo(x + i * 4, -30, x, -70); c.drawPath(path, pt); }
        fill(); col(0xFF4A9A6A, 255);
        c.drawCircle(x - 24, -84, 26, pt); c.drawCircle(x + 22, -88, 28, pt); c.drawCircle(x, -108, 26, pt);
        stroke(1.4f); col(INK, 120); c.drawCircle(x, -108, 26, pt);
    }
    private void drawCourt(Canvas c, float x) {
        fill(); col(0xFFDCD8D0, 255); c.drawRect(x - 160, -110, x + 160, 0, pt);
        col(0xFFB8B0A0, 255); for (int i = 0; i < 7; i++) c.drawRect(x - 150 + i * 48, -100, x - 140 + i * 48, -8, pt);
        col(0xFF6A6A72, 255); path.reset(); path.moveTo(x - 170, -110); path.lineTo(x, -150); path.lineTo(x + 170, -110); path.close(); c.drawPath(path, pt);
        stroke(2); col(INK, 255); c.drawRect(x - 160, -110, x + 160, 0, pt); c.drawPath(path, pt);
        fill(); col(0xFFFFD23A, 255); c.drawCircle(x, -126, 8, pt);
        flag(c, x + 120, -110, 0xFFFFFFFF, 0xFF2B5EA8, false);
    }
    private void drawDeadTree(Canvas c, float x) {
        stroke(5); col(0xFF2A2420, 255);
        c.drawLine(x, 0, x + 4, -80, pt);
        stroke(3); c.drawLine(x + 3, -50, x - 20, -76, pt); c.drawLine(x + 4, -64, x + 26, -88, pt); c.drawLine(x - 12, -66, x - 22, -64, pt);
    }
    private void drawGrave(Canvas c, float x) {
        fill(); col(0xFF8A8A8A, 255); c.drawRoundRect(new RectF(x - 10, -28, x + 10, 0), 8, 8, pt);
        stroke(1.6f); col(INK, 255); c.drawRoundRect(new RectF(x - 10, -28, x + 10, 0), 8, 8, pt);
        c.drawLine(x, -22, x, -10, pt); c.drawLine(x - 5, -17, x + 5, -17, pt);
    }
    private void drawDome(Canvas c, float x) {
        fill(); col(0xFFF0D8E8, 255); c.drawRect(x - 120, -60, x + 120, 0, pt);
        col(0xFFE8A0C8, 255); c.drawOval(new RectF(x - 100, -150, x + 100, -30), pt);
        stroke(2); col(INK, 255); c.drawRect(x - 120, -60, x + 120, 0, pt); c.drawArc(new RectF(x - 100, -150, x + 100, -30), 180, 180, false, pt);
        fill(); col(0xFF8AD0E0, 255); c.drawCircle(x, -100, 14, pt);
    }
    private void drawCoral(Canvas c, float x) {
        stroke(6); col(0xFFFF8A9A, 255);
        c.drawLine(x, 0, x, -40, pt); c.drawLine(x, -20, x - 14, -36, pt); c.drawLine(x, -28, x + 12, -46, pt);
        fill(); col(0xFFFFB8C0, 255); c.drawCircle(x, -42, 5, pt); c.drawCircle(x - 14, -38, 4, pt); c.drawCircle(x + 12, -48, 4, pt);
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
    private void drawFort(Canvas c, float x0, float x1, int wall) {
        fill(); col(wall, 255); c.drawRect(x0, -70, x1, 0, pt);
        for (float x = x0; x < x1; x += 30) c.drawRect(x, -84, x + 16, -70, pt);
        stroke(2); col(INK, 255); c.drawRect(x0, -70, x1, 0, pt);
        stroke(1); col(0xFF000000, 50);
        for (float y = -60; y < 0; y += 14) c.drawLine(x0, y, x1, y, pt);
        flag(c, x0 + 120, -84, 0xFFFFFFFF, 0xFF2B5EA8, false);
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
                    for (int i = 1; i <= 4; i++) glow(c, a.x - a.vx * i * 1.2f, a.y, 18 - i * 3, ec, 120 - i * 25);
                    glowE(c, a.x, a.y, 40, 22, ec, 230);
                    fill(); col(0xFFE6F8FF, 255);
                    path.reset(); path.moveTo(a.x + a.face * 24, a.y); path.lineTo(a.x - a.face * 18, a.y - 7); path.lineTo(a.x - a.face * 10, a.y); path.lineTo(a.x - a.face * 18, a.y + 7); path.close();
                    c.drawPath(path, pt); stroke(1.4f); col(0xFF6FC8FF, 255); c.drawPath(path, pt); break;
                }
                case 3: {
                    glowE(c, a.x, a.y, 46, 20, ec, 255);
                    astroke(7); acol(ec, 200); c.drawLine(a.x - a.face * 30, a.y, a.x + a.face * 20, a.y, ap);
                    astroke(2.5f); acol(0xFFFFFFFF, 255); c.drawLine(a.x - a.face * 26, a.y, a.x + a.face * 22, a.y, ap); break;
                }
                case 4: { glow(c, a.x, a.y, 10, 0xFFFFC86A, 200); fill(); col(0xFF2A2A2A, 255); c.drawCircle(a.x, a.y, 3.2f, pt); astroke(1.6f); acol(0xFFFFE08A, 200); c.drawLine(a.x - a.face * 18, a.y, a.x, a.y, ap); break; }
                case 5: {
                    fill(); col(0xFFEADBC0, 200);
                    path.reset(); path.moveTo(a.x - 16, a.y + 14); path.quadTo(a.x + a.face * 4, a.y - 26, a.x + 16, a.y + 14); path.close();
                    c.drawPath(path, pt); stroke(1.8f); col(INK, 160); c.drawPath(path, pt); break;
                }
                case 6: {   // 기둥
                    float k = Math.min(1, a.age / 6f) * Math.min(1, a.life / 8f);
                    int oc = a.elem == 0 || a.elem == 1 ? 0xFFFF7A22 : ec;
                    boolean dark = a.elem == 5;
                    glowE(c, a.x, a.y + 62, 90 * k, 26 * k, oc, 230);
                    for (int i = 0; i < 6; i++) glowE(c, a.x, a.y - 60 + i * 24, 46 * k, 34, oc, (int) (60 * k));
                    if (dark) { fill(); col(0xFF14051E, (int) (220 * k)); c.drawRect(a.x - 18 * k, a.y - 70, a.x + 18 * k, a.y + 65, pt); }
                    if (!dark) { fill(); col(lerpColor(oc, 0xFF000000, 0.15f), (int) (170 * k)); c.drawRect(a.x - 22 * k, a.y - 70, a.x + 22 * k, a.y + 65, pt); }
                    afill(); acol(oc, (int) (110 * k)); c.drawRect(a.x - 15 * k, a.y - 70, a.x + 15 * k, a.y + 65, ap);
                    acol(dark ? 0xFFB070E0 : 0xFFFFF0C0, (int) (190 * k)); c.drawRect(a.x - 5 * k, a.y - 70, a.x + 5 * k, a.y + 65, ap);
                    astroke(3); 
                    for (int i = 0; i < 5; i++) {
                        float yy = a.y + 65 - ((tick * 5 + i * 28) % 140), w = 26 * k + 6 * sin(tick * 0.3f + i);
                        acol(oc, (int) (220 * k)); rf.left = a.x - w; rf.right = a.x + w; rf.top = yy - 7; rf.bottom = yy + 7;
                        c.drawArc(rf, (tick * 17 + i * 70) % 360, 200, false, ap);
                    }
                    break;
                }
                case 7: {   // 가시
                    float k = Math.min(1, a.age / 4f), top = a.y + 23 - 50 * k;
                    int sc2 = a.elem == 0 ? 0xFFDDDDDD : ec;
                    glowE(c, a.x, a.y + 20, 34, 12, sc2, 200);
                    fill(); col(lerpColor(sc2, INK, 0.25f), 245);
                    path.reset(); path.moveTo(a.x - 15, a.y + 23); path.lineTo(a.x - 2, top); path.lineTo(a.x + 7, top + 14); path.lineTo(a.x + 15, a.y + 23); path.close();
                    c.drawPath(path, pt);
                    col(lerpColor(sc2, 0xFFFFFFFF, 0.5f), 255);
                    path.reset(); path.moveTo(a.x - 9, a.y + 23); path.lineTo(a.x - 2, top + 4); path.lineTo(a.x + 1, a.y + 23); path.close(); c.drawPath(path, pt);
                    break;
                }
                case 9: slashArc(c, a.x, a.y, a.face, 0, 42, a.col != 0 ? a.col : 0xFFFFFFFF, 255, true); break;
                case 10: { glow(c, a.x, a.y, a.w * 2, 0xFFFFE070, 230); fill(); col(0xFFFFFFFF, 255); c.drawCircle(a.x, a.y, a.w * 0.3f, pt); break; }
                case 24: {
                    float r = a.w / 2;
                    glow(c, a.x, a.y, r * 2.6f, 0xFFB8C8FF, 200);
                    fill(); col(0xFFE8ECFF, 230); c.drawCircle(a.x, a.y, r, pt);
                    stroke(2.2f); col(0xFF6A7AB8, 230); c.drawCircle(a.x, a.y, r, pt);
                    for (int i = 0; i < 3; i++) { float an = a.age * 0.6f + i * 2.09f; c.drawLine(a.x, a.y, a.x + cos(an) * r, a.y + sin(an) * r, pt); }
                    break;
                }
                case 20: case 23: {
                    float r = a.w / 2;
                    if (a.elem == 8) { glow(c, a.x + 4, a.y - r * 1.3f, 12, 0xFFFF8A3A, 255); fill(); col(0xFF2A2A2A, 255); c.drawCircle(a.x, a.y, r * 0.8f, pt); stroke(2); col(0xFFFF8A3A, 255); c.drawLine(a.x, a.y - r * 0.8f, a.x + 4, a.y - r * 1.3f, pt); fill(); col(0xFFFFFFFF, 120); c.drawCircle(a.x - r * 0.3f, a.y - r * 0.3f, r * 0.2f, pt); break; }
                    float sp = (float) Math.hypot(a.vx, a.vy) + 0.01f, ux = a.vx / sp, uy = a.vy / sp;
                    boolean dark = a.elem == 5 || a.elem == 9;
                    int gc = dark ? 0xFF9A4AE0 : ec;
                    for (int i = 6; i >= 1; i--) glow(c, a.x - ux * i * r * 0.7f, a.y - uy * i * r * 0.7f, r * (1.6f - i * 0.15f), gc, 170 - i * 22);
                    glow(c, a.x, a.y, r * 3f, gc, 230);
                    if (dark) { fill(); col(0xFF0C0414, 255); c.drawCircle(a.x, a.y, r * 0.9f, pt); astroke(2.5f); acol(0xFFC890FF, 255); c.drawCircle(a.x, a.y, r * 0.9f, ap); }
                    else {
                        fill(); col(lerpColor(ec, 0xFF000000, 0.2f), 255); c.drawCircle(a.x, a.y, r, pt);
                        col(lerpColor(ec, 0xFFFFFFFF, 0.45f), 255); c.drawCircle(a.x, a.y, r * 0.72f, pt);
                        col(0xFFFFFFFF, 255); c.drawCircle(a.x - r * 0.08f * a.face, a.y, r * 0.42f, pt);
                    }
                    break;
                }
                case 21: {   // 빔
                    float k = a.life / 14f, x0 = a.x - a.w / 2, x1 = a.x + a.w / 2;
                    float j = rnd(-1.5f, 1.5f);
                    for (float xx = x0; xx <= x1; xx += 26) glowE(c, xx, a.y + j, 30, 30 * k + 6, ec, (int) (130 * k));
                    fill(); col(lerpColor(ec, 0xFF000000, 0.15f), (int) (230 * k)); c.drawRect(x0, a.y - 15 * k + j, x1, a.y + 15 * k + j, pt);
                    afill(); acol(ec, (int) (160 * k)); c.drawRect(x0, a.y - 10 * k + j, x1, a.y + 10 * k + j, ap);
                    acol(0xFFFFFFFF, (int) (255 * k)); c.drawRect(x0, a.y - 5 * k + j, x1, a.y + 5 * k + j, ap);
                    float ox = a.face > 0 ? x0 : x1;
                    glow(c, ox, a.y, 52 * k + 10, ec, 255); glow(c, ox, a.y, 22, 0xFFFFFFFF, (int) (255 * k));
                    if (a.elem == 15) { stroke(2); col(INK, (int) (200 * k)); for (float xx = x0; xx < x1; xx += 30) c.drawLine(xx, a.y - 14 * k, xx + 8, a.y + 14 * k, pt); }
                    break;
                }
                case 22: {   // 소용돌이
                    float k = Math.min(1, a.age / 8f) * Math.min(1, a.life / 10f);
                    boolean dark = a.elem == 5 || a.elem == 9;
                    int gc = dark ? 0xFF9A4AE0 : ec;
                    glow(c, a.x, a.y, 90 * k, gc, 200);
                    if (dark) { fill(); col(0xFF07020C, (int) (255 * k)); c.drawCircle(a.x, a.y, 24 * k, pt); }
                    for (int i = 0; i < 4; i++) {
                        astroke(4 - i * 0.6f); acol(i % 2 == 0 ? gc : 0xFFFFFFFF, (int) (220 * k));
                        rf.left = a.x - 34 - i * 14; rf.top = a.y - 26 - i * 10; rf.right = a.x + 34 + i * 14; rf.bottom = a.y + 26 + i * 10;
                        c.drawArc(rf, -tick * (11 - i * 2) + i * 90, 120, false, ap);
                    }
                    astroke(2.5f); acol(0xFFFFFFFF, (int) (220 * k)); c.drawCircle(a.x, a.y, 25 * k, ap);
                    break;
                }
            }
        }
    }
    /** 검기: 바깥 빛 + 본체 + 하얀 심 */
    private void crescentPath(float x, float y, int face, float rot, float r, float th) {
        path.reset();
        int n = 16;
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n, an = rot - 1.35f + u * 2.7f;
            float ox = x + face * cos(an) * r, oy = y + sin(an) * r;
            if (i == 0) path.moveTo(ox, oy); else path.lineTo(ox, oy);
        }
        for (int i = n; i >= 0; i--) {
            float u = i / (float) n, an = rot - 1.35f + u * 2.7f, rr = r * (1 - th * sin(u * 3.1416f));
            path.lineTo(x + face * (cos(an) * rr - r * th * 0.25f), y + sin(an) * rr);
        }
        path.close();
    }
    private void slashArc(Canvas c, float x, float y, int face, float rot, float r, int color, int alpha, boolean big) {
        glow(c, x + face * r * 0.5f, y, r * 1.3f, color, (int) (alpha * 0.45f));
        afill();
        crescentPath(x, y, face, rot, r * 1.1f, 0.5f); acol(color, (int) (alpha * 0.45f)); c.drawPath(path, ap);
        crescentPath(x, y, face, rot, r, 0.34f);
        fill(); col(lerpColor(color, INK, 0.15f), alpha); c.drawPath(path, pt);
        crescentPath(x, y, face, rot, r * 0.98f, 0.13f); acol(0xFFFFFFFF, alpha); c.drawPath(path, ap);
        if (big) { astroke(1.5f); acol(color, alpha); crescentPath(x, y, face, rot, r * 1.22f, 0.04f); c.drawPath(path, ap); }
    }
    private void crescent(Canvas c, float x, float y, int face, float rot, float r, int color, int alpha) { slashArc(c, x, y, face, rot, r, color, alpha, false); }

    private int firePal(int pal, float k) {
        switch (pal) {
            case 1: return k > 0.66f ? 0xFFFFA040 : k > 0.33f ? 0xFFE8401C : 0xFF601810;
            case 2: return k > 0.5f ? 0xFFD090FF : 0xFF6A2AA0;
            case 3: return k > 0.5f ? 0xFFD0B0F0 : 0xFF7AA05A;
            case 4: return 0xFFE0F4FF;
            case 5: return k > 0.6f ? 0xFFB8F0FF : k > 0.3f ? 0xFF3AA0FF : 0xFF1A3AA0;
            default: return k > 0.66f ? 0xFFFFE07A : k > 0.33f ? 0xFFFF7A1A : 0xFFB8280C;
        }
    }
    private void drawFx(Canvas c) {
        for (Fx f : fx) {
            float k = f.life / f.max;
            switch (f.kind) {
                case F_SPARK: {
                    astroke(3.2f); acol(f.c == INK ? 0xFFFFE8B0 : f.c, (int) (255 * k)); c.drawLine(f.x, f.y, f.x - f.vx * 2.4f, f.y - f.vy * 2.4f, ap);
                    astroke(1.2f); acol(0xFFFFFFFF, (int) (255 * k)); c.drawLine(f.x, f.y, f.x - f.vx * 1.2f, f.y - f.vy * 1.2f, ap); break;
                }
                case F_RING: {
                    float r = f.size * (1.25f - k);
                    stroke(5 * k + 1); col(lerpColor(f.c, 0xFF000000, 0.2f), (int) (200 * k)); c.drawCircle(f.x, f.y, r, pt);
                    astroke(8 * k + 1); acol(f.c, (int) (170 * k)); c.drawCircle(f.x, f.y, r, ap);
                    astroke(2 * k + 0.5f); acol(0xFFFFFFFF, (int) (255 * k)); c.drawCircle(f.x, f.y, r, ap);
                    break;
                }
                case F_SLASH: slashArc(c, f.x, f.y, f.face, f.rot, f.size * (1.12f - k * 0.2f), f.c, (int) (255 * Math.min(1, k * 1.6f)), false); break;
                case F_FIRE: {
                    int cc = firePal(f.c, k);
                    float r = f.size * (0.5f + k * 0.7f);
                    if (f.c == 3) { fill(); col(cc, (int) (180 * k)); c.drawCircle(f.x, f.y, r, pt); }
                    else if (f.c == 1 && k < 0.3f) { fill(); col(0xFF2A1410, (int) (200 * k / 0.3f)); c.drawCircle(f.x, f.y, r * 0.8f, pt); }
                    else {
                        glow(c, f.x, f.y, r * 2.2f, cc, (int) (255 * Math.min(1, k * 1.8f)));
                        if (k > 0.35f) { fill(); col(lerpColor(cc, 0xFF000000, 0.1f), (int) (210 * (k - 0.35f) / 0.65f)); c.drawCircle(f.x, f.y, r * 0.75f, pt); col(0xFFFFFFFF, (int) (200 * (k - 0.35f))); c.drawCircle(f.x, f.y, r * 0.35f, pt); }
                    }
                    break;
                }
                case F_SHARD: {
                    float s = f.size;
                    glow(c, f.x, f.y, s * 1.8f, f.c, (int) (110 * k));
                    fill(); col(f.c, (int) (255 * k));
                    path.reset(); path.moveTo(f.x + cos(f.rot) * s, f.y + sin(f.rot) * s);
                    path.lineTo(f.x + cos(f.rot + 2.3f) * s * 0.5f, f.y + sin(f.rot + 2.3f) * s * 0.5f);
                    path.lineTo(f.x + cos(f.rot + 3.9f) * s * 0.5f, f.y + sin(f.rot + 3.9f) * s * 0.5f); path.close();
                    c.drawPath(path, pt); break;
                }
                case F_BOLT: {
                    path.reset();
                    for (int i = 0; i < f.pts.length; i += 2) { if (i == 0) path.moveTo(f.pts[0], f.pts[1]); else path.lineTo(f.pts[i], f.pts[i + 1]); }
                    astroke(14); acol(f.c, (int) (90 * k)); c.drawPath(path, ap);
                    stroke(5); col(lerpColor(f.c, 0xFF000000, 0.2f), (int) (255 * k)); c.drawPath(path, pt);
                    astroke(2.4f); acol(0xFFFFFFFF, (int) (255 * k)); c.drawPath(path, ap);
                    glow(c, f.x2, f.y2, 40 * k, f.c, (int) (255 * k));
                    break;
                }
                case F_BEAM: {
                    astroke(f.size * 2.2f * k); acol(f.c, (int) (90 * k)); c.drawLine(f.x, f.y, f.x2, f.y2, ap);
                    stroke(f.size * k); col(lerpColor(f.c, 0xFF000000, 0.15f), (int) (230 * k)); c.drawLine(f.x, f.y, f.x2, f.y2, pt);
                    astroke(f.size * 0.35f * k); acol(0xFFFFFFFF, (int) (255 * k)); c.drawLine(f.x, f.y, f.x2, f.y2, ap);
                    glow(c, f.x2, f.y2, f.size * 3 * k, f.c, 255); break;
                }
                case F_PUFF: {
                    float r = f.size * (1.6f - k * 0.6f);
                    fill(); col(f.c, (int) (170 * k)); c.drawCircle(f.x, f.y, r, pt);
                    col(0xFFFFFFFF, (int) (60 * k)); c.drawCircle(f.x - r * 0.25f, f.y - r * 0.25f, r * 0.5f, pt); break;
                }
                case F_SPEED: { astroke(1.8f); acol(f.c == INK ? 0xFFFFFFFF : f.c, (int) (200 * k)); c.drawLine(f.x - 30, f.y, f.x + 30, f.y, ap); break; }
                case F_SNOW: fill(); col(0xFFFFFFFF, 220); c.drawCircle(f.x, f.y, f.size, pt); break;
                case F_GHOST: if (f.pose != null) drawStick(c, f.x, f.y, 1, f.face, f.c == INK ? 0xFF6A8AC8 : f.c, f.pose, 0, 0, true, 0, k * 0.45f, 0, false); break;
                case F_FLARE: {
                    glow(c, f.x, f.y, f.size * (1.4f - k * 0.4f), f.c, (int) (255 * k));
                    astroke(2.2f * k); acol(0xFFFFFFFF, (int) (255 * k));
                    float l = f.size * (1.5f - k * 0.5f);
                    c.drawLine(f.x - l, f.y, f.x + l, f.y, ap); c.drawLine(f.x, f.y - l * 0.5f, f.x, f.y + l * 0.5f, ap);
                    break;
                }
                case F_STAR: {
                    float s = f.size * (0.7f + (1 - k) * 0.7f);
                    glow(c, f.x, f.y, s * 2.4f, f.c == 0xFFFFFFFF ? 0xFFFFE2A0 : f.c, (int) (230 * k));
                    path.reset();
                    for (int i = 0; i < 8; i++) {
                        float an = f.rot + i * 0.785f, rr = i % 2 == 0 ? s * 1.3f : s * 0.3f;
                        if (i == 0) path.moveTo(f.x + cos(an) * rr, f.y + sin(an) * rr); else path.lineTo(f.x + cos(an) * rr, f.y + sin(an) * rr);
                    }
                    path.close();
                    afill(); acol(0xFFFFFFFF, (int) (255 * k)); c.drawPath(path, ap); break;
                }
            }
        }
    }
    private void drawFruitIcon(Canvas c, float x, float y, float r, int type) {
        fill(); col(ECOL[F_ELEM[type]] == 0xFFFFFFFF ? 0xFFEEEEEE : ECOL[F_ELEM[type]], 255); c.drawCircle(x, y, r, pt);
        stroke(1.2f); col(INK, 200);
        c.drawArc(new RectF(x - r * 0.6f, y - r * 0.6f, x + r * 0.6f, y + r * 0.6f), 0, 270, false, pt);
        stroke(1.6f); col(INK, 255); c.drawCircle(x, y, r, pt);
        stroke(2); col(0xFF3E7A2E, 255); c.drawLine(x, y - r, x + 3, y - r - 5, pt);
        fill(); col(0xFF4FA650, 255); c.drawOval(new RectF(x + 2, y - r - 7, x + 10, y - r - 2), pt);
    }
    private void drawWorldFruit(Canvas c, WFruit f) {
        float y = -14 + sin(f.t * 0.08f) * 3;
        stroke(1.5f); col(RAR_COL[F_RAR[f.type]], 150);
        for (int i = 0; i < 6; i++) { float an = f.t * 0.03f + i * 1.05f; c.drawLine(f.x + cos(an) * 12, y + sin(an) * 12, f.x + cos(an) * 20, y + sin(an) * 20, pt); }
        drawFruitIcon(c, f.x, y, 8, f.type);
    }

    // ================= 렌더: HUD/UI =================
    private void outlineText(Canvas c, String s, float x, float y, int color) {
        stroke(3.2f); col(INK, 230); c.drawText(s, x, y, pt);
        fill(); col(color, 255); c.drawText(s, x, y, pt);
    }
    private void hpBar(Canvas c, float x, float y, float w, float h, float v, int color) {
        fill(); col(0xFF0A0C12, 200); c.drawRect(x - 1, y - 1, x + w + 1, y + h + 1, pt);
        col(color, 255); c.drawRect(x, y, x + w * clamp(v, 0, 1), y + h, pt);
        col(0xFFFFFFFF, 60); c.drawRect(x, y, x + w * clamp(v, 0, 1), y + h * 0.4f, pt);
    }
    private void slantBar(Canvas c, float x, float y, float w, float h, float v, int color) {
        path.reset(); path.moveTo(x + h, y); path.lineTo(x + w + h, y); path.lineTo(x + w, y + h); path.lineTo(x, y + h); path.close();
        fill(); col(0xFF0B0E15, 215); c.drawPath(path, pt);
        float ww = w * clamp(v, 0, 1);
        if (ww > 1) {
            Path p2 = new Path(); p2.moveTo(x + h, y); p2.lineTo(x + ww + h, y); p2.lineTo(x + ww, y + h); p2.lineTo(x, y + h); p2.close();
            pt.setShader(new LinearGradient(0, y, 0, y + h, lerpColor(color, 0xFFFFFFFF, 0.35f), lerpColor(color, 0xFF000000, 0.25f), Shader.TileMode.CLAMP));
            col(0xFFFFFFFF, 255); c.drawPath(p2, pt); pt.setShader(null);
            glowE(c, x + ww, y + h / 2, h * 1.4f, h * 1.4f, color, 140);
        }
        stroke(1.4f); col(0xFFFFFFFF, 70); c.drawPath(path, pt);
    }
    private void paper(Canvas c, RectF r) {
        fill(); col(0xFF000000, 120); c.drawRoundRect(new RectF(r.left + 3, r.top + 5, r.right + 3, r.bottom + 5), 12, 12, pt);
        pt.setShader(new LinearGradient(0, r.top, 0, r.bottom, 0xFF1C2333, 0xFF0D1018, Shader.TileMode.CLAMP));
        col(0xFFFFFFFF, 240); c.drawRoundRect(r, 12, 12, pt); pt.setShader(null);
        stroke(2); col(PGOLD, 230); c.drawRoundRect(r, 12, 12, pt);
        stroke(1); col(0xFFFFFFFF, 30); c.drawRoundRect(new RectF(r.left + 5, r.top + 5, r.right - 5, r.bottom - 5), 8, 8, pt);
        fill(); col(PGOLD, 255); c.drawRect(r.left + 18, r.top - 1.5f, r.left + 70, r.top + 1.5f, pt); c.drawRect(r.right - 70, r.bottom - 1.5f, r.right - 18, r.bottom + 1.5f, pt);
    }
    private void glass(Canvas c, RectF r, float rad, int a) {
        fill(); col(0xFF0B0E15, a); c.drawRoundRect(r, rad, rad, pt);
        stroke(1.2f); col(0xFFFFFFFF, 45); c.drawRoundRect(r, rad, rad, pt);
    }

    private void drawMinimap(Canvas c) {
        float mw = Math.min(340, W - 470), mx = W / 2 - mw / 2, my = 10;
        if (mw < 120) return;
        glass(c, new RectF(mx - 8, my - 4, mx + mw + 8, my + 16), 8, 170);
        for (int i = 0; i < NI; i++) {
            float a = mx + islX0(i) / WORLD * mw, b = mx + islX1(i) / WORLD * mw;
            fill(); col(i == lastIsland ? PGOLD : lv >= ISL_LV[i] ? 0xFF6FCF7A : 0xFF4A5468, 255); c.drawRoundRect(new RectF(a, my + 3, b, my + 9), 2, 2, pt);
        }
        for (WFruit f : wfruits) glow(c, mx + f.x / WORLD * mw, my + 6, 7, RAR_COL[F_RAR[f.type]], 255);
        if (boatX >= 0) { fill(); col(0xFFC08A4E, 255); c.drawRect(mx + boatX / WORLD * mw - 2, my + 9, mx + boatX / WORLD * mw + 2, my + 13, pt); }
        float pxm = mx + px / WORLD * mw;
        glow(c, pxm, my + 6, 10, 0xFFFF5A4A, 255);
        fill(); col(0xFFFFFFFF, 255); c.drawCircle(pxm, my + 6, 2.4f, pt);
        int il = islAt(px);
        pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(10);
        outlineText(c, il >= 0 ? ISL[il] : "바다", W / 2, my + 30, 0xFFFFFFFF);
    }

    private void drawHud(Canvas c) {
        // 레벨 배지
        glow(c, 30, 32, 40, PGOLD, 70);
        fill(); pt.setShader(new LinearGradient(0, 10, 0, 54, 0xFF2A3246, 0xFF0B0E15, Shader.TileMode.CLAMP)); col(0xFFFFFFFF, 255);
        c.drawCircle(30, 32, 22, pt); pt.setShader(null);
        stroke(2.5f); col(PGOLD, 255); c.drawCircle(30, 32, 22, pt);
        stroke(1); col(PGOLD, 120); c.drawCircle(30, 32, 18, pt);
        pt.setTextAlign(Paint.Align.CENTER);
        fill(); col(PGOLD, 255); pt.setTextSize(8.5f); c.drawText("LV", 30, 23, pt);
        col(0xFFFFFFFF, 255); pt.setTextSize(lv >= 1000 ? 12 : lv >= 100 ? 14 : 16); c.drawText("" + lv, 30, 41, pt);
        slantBar(c, 56, 13, 176, 13, php / maxHp(), php / maxHp() < 0.3f ? 0xFFFF4A3A : 0xFF4FD86A);
        slantBar(c, 56, 29, 152, 8, en / maxEn(), busoOn ? 0xFFA06AE8 : 0xFF3FA8FF);
        slantBar(c, 56, 40, 132, 5, lv >= MAX_LV ? 1 : exp / (float) needExp(lv), PGOLD);
        pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(9.5f);
        outlineText(c, fmt((int) Math.ceil(php)) + " / " + fmt(maxHp()), 72, 23.5f, 0xFFFFFFFF);
        glass(c, new RectF(56, 50, 76 + Math.max(60, fmt(beli).length() * 8f), 68), 9, 170);
        fill(); col(PGOLD, 255); c.drawCircle(66, 59, 6, pt);
        pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(8); col(0xFF3A2A08, 255); c.drawText("B", 66, 62, pt);
        pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(11.5f); fill(); col(0xFFFFE9A8, 255); c.drawText(fmt(beli), 76, 63.5f, pt);
        float qy = 76;
        if (qTarget >= 0) {
            glass(c, new RectF(10, qy, 210, qy + 36), 8, 185);
            fill(); col(PGOLD, 255); c.drawRect(10, qy + 6, 13, qy + 30, pt);
            pt.setTextAlign(Paint.Align.LEFT);
            pt.setTextSize(9); col(PGOLD, 255); c.drawText("QUEST", 20, qy + 13, pt);
            pt.setTextSize(11.5f); col(0xFFFFFFFF, 255); c.drawText(EN[qTarget] + " 처치", 20, qy + 29, pt);
            pt.setTextAlign(Paint.Align.RIGHT); col(qProg >= qNeed ? 0xFF6AFF8A : 0xFFFFE9A8, 255); c.drawText(qProg + " / " + qNeed, 202, qy + 29, pt);
            qy += 42;
        }
        pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(10.5f);
        if (hasObs && obsOn) { outlineText(c, "견문색  " + obsLeft + "/8", 14, qy + 12, 0xFF9FE6FF); qy += 16; }
        if (buffT > 0) { outlineText(c, "아쥬르 플레임  " + (buffT / 60 + 1) + "s", 14, qy + 12, 0xFF6AC8FF); qy += 16; }
        if (flyT > 0) { outlineText(c, "비행  " + (flyT / 60 + 1) + "s", 14, qy + 12, 0xFFFFE9A8); }
        drawMinimap(c);
        float[] m = bp[B_MENU];
        fill(); col(0xFF0B0E15, 200); c.drawCircle(m[0], m[1], m[2], pt);
        stroke(2); col(PGOLD, 255); c.drawCircle(m[0], m[1], m[2], pt);
        stroke(2.2f); col(0xFFFFFFFF, 255);
        for (int i = -1; i <= 1; i++) c.drawLine(m[0] - 8, m[1] + i * 5.5f, m[0] + 8, m[1] + i * 5.5f, pt);
        if (pts > 0) { glow(c, m[0] + 14, m[1] - 14, 12, 0xFFFF4A3A, 255); fill(); col(0xFFFF4A3A, 255); c.drawCircle(m[0] + 14, m[1] - 14, 5, pt); }
        if (toastT > 0) {
            float k = Math.min(1, toastT / 20f) * Math.min(1, (130 - toastT) / 10f + 0.2f);
            float pop = toastT > 120 ? 1 + (toastT - 120) / 40f : 1;
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(toastZ * pop);
            float tw = pt.measureText(toast);
            fill(); pt.setShader(new LinearGradient(W / 2 - tw / 2 - 60, 0, W / 2 + tw / 2 + 60, 0, 0x000B0E15, 0x000B0E15, Shader.TileMode.CLAMP)); pt.setShader(null);
            col(0xFF0B0E15, (int) (130 * k)); c.drawRect(W / 2 - tw / 2 - 40, H * 0.3f - toastZ * 1.05f, W / 2 + tw / 2 + 40, H * 0.3f + toastZ * 0.4f, pt);
            col(PGOLD, (int) (220 * k)); c.drawRect(W / 2 - tw / 2 - 40, H * 0.3f + toastZ * 0.4f, W / 2 + tw / 2 + 40, H * 0.3f + toastZ * 0.4f + 1.5f, pt);
            stroke(4); col(INK, (int) (230 * k)); c.drawText(toast, W / 2, H * 0.3f, pt);
            fill(); col(0xFFFFF2C8, (int) (255 * k)); c.drawText(toast, W / 2, H * 0.3f, pt);
        }
        if (state == DEAD) return;
        if (joyId >= 0) {
            float kx = joyBX + clamp(joyX - joyBX, -42, 42);
            fill(); col(0xFF0B0E15, 90); c.drawCircle(joyBX, joyBY, 46, pt);
            stroke(2); col(0xFFFFFFFF, 110); c.drawCircle(joyBX, joyBY, 46, pt);
            glow(c, kx, joyBY, 34, 0xFFFFFFFF, 60);
            fill(); col(0xFFFFFFFF, 200); c.drawCircle(kx, joyBY, 19, pt);
        } else {
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(10.5f); fill(); col(0xFFFFFFFF, 120);
            c.drawText("‹  드래그로 이동  ›", 120, H - 30, pt);
        }
        int elem = slot == 2 ? F_ELEM[fruit] : slot == 0 ? STYLE_ELEM[style] : SWORD_ELEM[sword];
        int acc = elem > 0 ? ECOL[elem] : slot == 1 ? SLASH_COL[sword] : PGOLD;
        drawBtn(c, B_ATK, slot == 1 ? "검" : slot == 2 ? "열매" : "격투", "", 0, false, acc);
        drawBtn(c, B_JUMP, onBoat ? "하선" : flyT > 0 ? "착지" : "점프", "", 0, false, 0xFFFFFFFF);
        if (!onBoat) drawBtn(c, B_DASH, hasSoru ? "소루" : "대시", "", 0, false, hasSoru ? 0xFF9FE6FF : 0xFFFFFFFF);
        int st = slotStat();
        for (int k = 0; k < NS; k++) {
            if (!hasSkill(k)) continue;
            int[] d = skillDef(k);
            boolean locked = st < d[3];
            drawBtn(c, k == 4 ? B_E : B_Z + k, skillKey(k), locked ? statName() + " " + d[3] : skillName(k),
                    !locked && cd[slot][k] > 0 ? cd[slot][k] / (float) d[2] : 0, locked, acc);
            if (!locked && cd[slot][k] > 0) {
                float[] b = bp[k == 4 ? B_E : B_Z + k];
                pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(12); outlineText(c, String.format("%.1f", cd[slot][k] / 60f), b[0], b[1] + 1, 0xFFFFFFFF);
            }
        }
        if (hasBuso) drawBtn(c, B_BUSO, "무장", "", 0, false, busoOn ? 0xFFA06AE8 : 0xFF8A8A9A);
        if (hasObs) drawBtn(c, B_OBS, "견문", "", 0, false, obsOn ? 0xFF6FC8F0 : 0xFF8A8A9A);
        String[] sl = {STYLE[style], ownSword() ? SWORD[sword] : "검", fruit > 0 ? FRUIT[fruit].replace(" 열매", "") : "열매"};
        for (int i = 0; i < 3; i++) {
            float[] b = bp[B_S1 + i];
            boolean own = i == 0 || (i == 1 && ownSword()) || (i == 2 && fruit != 0);
            RectF r = new RectF(b[0] - 23, b[1] - 18, b[0] + 23, b[1] + 18);
            if (slot == i) glowE(c, b[0], b[1], 40, 30, acc, 80);
            glass(c, r, 7, slot == i ? 230 : 160);
            stroke(slot == i ? 2.2f : 1f); col(slot == i ? acc : 0xFFFFFFFF, own ? (slot == i ? 255 : 90) : 40); c.drawRoundRect(r, 7, 7, pt);
            boolean fr = i == 2 && fruit != 0;
            if (fr) drawFruitIcon(c, b[0], b[1] - 4, 6f, fruit);
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(sl[i].length() > 4 ? 8 : 9.5f);
            fill(); col(0xFFFFFFFF, own ? 255 : 80);
            c.drawText(sl[i], b[0], b[1] + (fr ? 12 : 4), pt);
            pt.setTextSize(7.5f); col(PGOLD, own ? 255 : 80); c.drawText("" + (i + 1), r.left + 6, r.top + 9, pt);
        }
        if (nearNpc >= 0) drawBtn(c, B_TALK, "대화", "", 0, false, PGOLD);
    }
    private void drawBtn(Canvas c, int b, String label, String sub, float cdv, boolean locked, int accent) {
        float x = bp[b][0], y = bp[b][1], r = bp[b][2];
        boolean down = held[b];
        if (locked) accent = 0xFF6A6E7A;
        boolean ready = !locked && cdv <= 0;
        if (ready && b != B_JUMP && b != B_DASH) glow(c, x, y, r * 1.7f, accent, down ? 160 : 55);
        fill(); pt.setShader(new LinearGradient(0, y - r, 0, y + r, down ? lerpColor(accent, 0xFF000000, 0.3f) : 0xFF262D3E, down ? lerpColor(accent, 0xFF000000, 0.6f) : 0xFF0A0D14, Shader.TileMode.CLAMP));
        col(0xFFFFFFFF, locked ? 170 : 215); c.drawCircle(x, y, r, pt); pt.setShader(null);
        stroke(b == B_ATK ? 3 : 2.2f); col(accent, ready ? 255 : 150); c.drawCircle(x, y, r, pt);
        stroke(1); col(0xFFFFFFFF, 40); rf.left = x - r + 3; rf.top = y - r + 3; rf.right = x + r - 3; rf.bottom = y + r - 3; c.drawArc(rf, 200, 140, false, pt);
        if (cdv > 0) {
            fill(); col(0xFF000000, 150); c.drawArc(new RectF(x - r, y - r, x + r, y + r), -90, 360 * cdv, true, pt);
            stroke(2.4f); col(accent, 255); c.drawArc(new RectF(x - r, y - r, x + r, y + r), -90 + 360 * cdv, 360 * (1 - cdv), false, pt);
        }
        pt.setTextAlign(Paint.Align.CENTER);
        if (locked) {
            stroke(2); col(0xFFB8BCC8, 255); c.drawArc(new RectF(x - 5, y - 11, x + 5, y - 1), 180, 180, false, pt);
            fill(); col(0xFFB8BCC8, 255); c.drawRoundRect(new RectF(x - 7, y - 5, x + 7, y + 6), 2, 2, pt);
        } else if (cdv <= 0) {
            boolean two = !sub.isEmpty();
            pt.setTextSize(label.length() > 1 ? (r > 30 ? 15 : 11) : (two ? 14 : 17));
            fill(); col(accent == 0xFFFFFFFF || !two ? 0xFFFFFFFF : lerpColor(accent, 0xFFFFFFFF, 0.5f), 255); c.drawText(label, x, y + (two ? -2 : label.length() > 1 ? 5 : 6), pt);
        }
        if (!sub.isEmpty()) {
            pt.setTextSize(sub.length() > 6 ? 6.5f : 7.5f);
            fill(); col(locked ? 0xFFB8BCC8 : 0xFFFFFFFF, cdv > 0 ? 120 : 255); c.drawText(sub, x, y + (locked ? 16 : 11), pt);
        }
    }


    // ================= 관리자 디버그 =================
    private void drawAdmin(Canvas c, float lx, float rx, float y) {
        float w = rx - lx;
        pButton(c, new RectF(rx - 150, y - 50, rx - 78, y - 22), adminPage == 0 ? "▶ 1" : "1", 3300, true);
        pButton(c, new RectF(rx - 72, y - 50, rx, y - 22), adminPage == 1 ? "▶ 2" : "2", 3301, true);
        pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(11.5f); fill(); col(PGOLD, 255);
        if (adminPage == 0) {
            c.drawText("레벨  Lv." + lv, lx, y, pt);
            String[] lb = {"-100", "+1", "+10", "+100", "MAX"};
            for (int i = 0; i < 5; i++) pButton(c, new RectF(lx + 110 + i * (w - 110) / 5, y - 16, lx + 110 + (i + 1) * (w - 110) / 5 - 5, y + 10), lb[i], 3000 + i, true);
            y += 34; fill(); col(PGOLD, 255); pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(11.5f);
            c.drawText("베리  " + fmt(beli), lx, y, pt);
            String[] bb = {"+100만", "+1000만", "+1억", "0으로"};
            for (int i = 0; i < 4; i++) pButton(c, new RectF(lx + 150 + i * (w - 150) / 4, y - 16, lx + 150 + (i + 1) * (w - 150) / 4 - 5, y + 10), bb[i], 3010 + i, true);
            y += 22;
            String[] ul = {"전부 해금", "스탯 초기화", "스탯 자동분배", "체력/기력 회복"};
            for (int i = 0; i < 4; i++) pButton(c, new RectF(lx + i * w / 4, y, lx + (i + 1) * w / 4 - 5, y + 30), ul[i], 3020 + i, true);
            y += 38;
            String[] tg = {"무적", "쿨타임 0", "원킬", "히트박스", "FPS"};
            boolean[] on = {dGod, dNoCd, dOneShot, dHitbox, dFps};
            for (int i = 0; i < 5; i++) pButton(c, new RectF(lx + i * w / 5, y, lx + (i + 1) * w / 5 - 5, y + 30), (on[i] ? "● " : "○ ") + tg[i], 3030 + i, true);
            y += 38;
            String[] mi = {"주변 적 처치", "땅 열매 소환", "암시장 갱신", "세이브 초기화"};
            for (int i = 0; i < 4; i++) pButton(c, new RectF(lx + i * w / 4, y, lx + (i + 1) * w / 4 - 5, y + 30), mi[i], 3040 + i, true);
        } else {
            c.drawText("열매 바로 먹기", lx, y, pt);
            y += 8;
            for (int f = 1; f <= NF; f++) {
                int i = f - 1; float bw = w / 7;
                pButton(c, new RectF(lx + (i % 7) * bw, y + (i / 7) * 34, lx + (i % 7 + 1) * bw - 5, y + (i / 7) * 34 + 28), (fruit == f ? "● " : "") + FRUIT[f].replace(" 열매", ""), 3100 + f, true);
            }
            y += 84; fill(); col(PGOLD, 255); pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(11.5f);
            c.drawText("섬 텔레포트", lx, y, pt);
            y += 8;
            for (int i = 0; i < NI; i++) {
                float bw = w / 7;
                pButton(c, new RectF(lx + (i % 7) * bw, y + (i / 7) * 34, lx + (i % 7 + 1) * bw - 5, y + (i / 7) * 34 + 28), ISL[i], 3200 + i, true);
            }
        }
    }
    private void adminSetLv(int n) {
        n = Math.max(1, Math.min(MAX_LV, n));
        lv = n; exp = 0;
        int spent = sMel + sDef + sSwd + sFru, total = 3 * (lv - 1);
        if (spent > total) { sMel = sDef = sSwd = sFru = 0; spent = 0; }
        pts = total - spent; php = maxHp(); en = maxEn();
    }
    private void adminAct(int a) {
        switch (a) {
            case 3000: adminSetLv(lv - 100); break;
            case 3001: adminSetLv(lv + 1); break;
            case 3002: adminSetLv(lv + 10); break;
            case 3003: adminSetLv(lv + 100); break;
            case 3004: adminSetLv(MAX_LV); break;
            case 3010: beli = (int) Math.min(Integer.MAX_VALUE, beli + 1_000_000L); break;
            case 3011: beli = (int) Math.min(Integer.MAX_VALUE, beli + 10_000_000L); break;
            case 3012: beli = (int) Math.min(Integer.MAX_VALUE, beli + 100_000_000L); break;
            case 3013: beli = 0; break;
            case 3020: styleOwn = (1 << STYLE.length) - 1; swordOwn = (1 << SWORD.length) - 1; boatOwn = (1 << BOAT.length) - 1;
                hasBuso = hasObs = hasSoru = true; showToast("전부 해금!", 18); break;
            case 3021: sMel = sDef = sSwd = sFru = 0; pts = 3 * (lv - 1); php = Math.min(php, maxHp()); break;
            case 3022: { int q = pts / 4; sMel += q; sDef += q; sSwd += q; sFru += pts - q * 3; pts = 0; php = maxHp(); break; }
            case 3023: php = maxHp(); en = maxEn(); break;
            case 3030: dGod = !dGod; break;
            case 3031: dNoCd = !dNoCd; if (dNoCd) for (int[] r : cd) java.util.Arrays.fill(r, 0); break;
            case 3032: dOneShot = !dOneShot; break;
            case 3033: dHitbox = !dHitbox; break;
            case 3034: dFps = !dFps; break;
            case 3040: for (Enemy e : enemies) if (!e.dead && Math.abs(e.x - px) < 700) killEnemy(e, e.x > px ? 1 : -1); break;
            case 3041: fruitSpawnT = 1; break;
            case 3042: rollMarket(); showToast("암시장 재고 갱신", 16); break;
            case 3043: resetSave(); respawnPlayer(); menu = M_NONE; showToast(ISL[0], 30); break;
            case 3300: case 3301: adminPage = a - 3300; return;
            default:
                if (a >= 3101 && a <= 3100 + NF) { fruit = a - 3100; slot = 2; java.util.Arrays.fill(cd[2], 0); showToast(FRUIT[fruit], 18); }
                else if (a >= 3200 && a < 3200 + NI) { px = islX0(a - 3200) + 200; py = 0; pvx = pvy = 0; onBoat = false; flyT = 0; menu = M_NONE; showToast(ISL[a - 3200], 26); }
        }
        save();
    }

    // ================= 패널 =================
    private void pButton(Canvas c, RectF r, String s, int act, boolean en) {
        fill(); col(0xFF000000, 90); c.drawRoundRect(new RectF(r.left + 1, r.top + 3, r.right + 1, r.bottom + 3), 7, 7, pt);
        pt.setShader(new LinearGradient(0, r.top, 0, r.bottom, en ? 0xFF3A4560 : 0xFF22283A, en ? 0xFF1A2030 : 0xFF141824, Shader.TileMode.CLAMP));
        col(0xFFFFFFFF, 255); c.drawRoundRect(r, 7, 7, pt); pt.setShader(null);
        stroke(1.6f); col(en ? PGOLD : 0xFF555A68, en ? 230 : 160); c.drawRoundRect(r, 7, 7, pt);
        pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(12); fill(); col(en ? 0xFFFFF2D8 : 0xFF7A7E8A, 255);
        c.drawText(s, r.centerX(), r.centerY() + 4.5f, pt);
        if (en) { pBtn.add(r); pAct.add(act); }
    }
    private void panelTap(float x, float y) {
        for (int i = 0; i < pBtn.size(); i++) if (pBtn.get(i).contains(x, y)) { doAct(pAct.get(i)); return; }
    }
    private void acceptQuest(int target, int need, int isl) {
        int L = ELV[target];
        qTarget = target; qNeed = need; qProg = 0;
        qExp = (int) (needExp(L) * (isBoss(target) ? 14 : 7));
        qBeli = (int) ((L * 400L + 2000) * (isBoss(target) ? 3 : 1));
        menu = M_NONE; showToast("퀘스트 수락!", 20); save();
    }
    private void doAct(int a) {
        if (a == 900) { menu = M_NONE; return; }
        if (a == 901) { state = PLAY; respawnPlayer(); showToast(ISL[spawnIsl], 30); return; }
        if (a == 902) { resetSave(); state = PLAY; respawnPlayer(); showToast(ISL[0], 30); return; }
        if (a >= 1000 && a < 1100) { int t = a - 1000; acceptQuest(t, isBoss(t) ? 1 : 5, EISL[t]); return; }
        if (a == 200) { qTarget = -1; qProg = 0; save(); return; }
        if (a >= 300 && a < 308) {                     // 검 구매/장착
            int s = a - 300;
            if ((swordOwn & (1 << s)) == 0) {
                if (SWORD_COST[s] <= 0 || beli < SWORD_COST[s] || lv < SWORD_LV[s]) return;
                beli -= SWORD_COST[s]; swordOwn |= 1 << s; showToast(SWORD[s] + " 획득!", 22);
            }
            sword = s; slot = 1; save(); return;
        }
        if (a == 400 || a == 401) {                    // 암시장 구매
            int f = market[a - 400];
            if (beli < F_PRICE[f]) return;
            beli -= F_PRICE[f]; pickFruit = f; menu = M_FRUIT; save(); return;
        }
        if (a == 402) { if (beli < gachaCost()) return; beli -= gachaCost(); pickFruit = rollFruit(); menu = M_FRUIT; save(); return; }
        if (a == 410) {
            fruit = pickFruit; slot = 2; java.util.Arrays.fill(cd[2], 0);
            showToast(FRUIT[fruit] + "을(를) 먹었다! [" + RAR_NAME[F_RAR[fruit]] + "]", 20); menu = M_NONE; save(); return;
        }
        if (a == 411) { menu = M_NONE; return; }
        if (a == 420) { if (beli >= BUSO_COST && lv >= BUSO_LV) { beli -= BUSO_COST; hasBuso = true; showToast("무장색 패기 습득!", 22); save(); } return; }
        if (a == 421) { if (beli >= OBS_COST && lv >= OBS_LV) { beli -= OBS_COST; hasObs = true; obsOn = true; obsLeft = 8; showToast("견문색 패기 습득! (회피 8회)", 20); save(); } return; }
        if (a == 422) { if (beli >= SORU_COST && lv >= SORU_LV) { beli -= SORU_COST; hasSoru = true; showToast("소루 습득! 대시가 순간이동이 된다", 18); save(); } return; }
        if (a >= 430 && a < 435) {
            int s = a - 430;
            if ((styleOwn & (1 << s)) == 0) {
                if (beli < STYLE_COST[s] || lv < STYLE_LV[s]) return;
                beli -= STYLE_COST[s]; styleOwn |= 1 << s; showToast(STYLE[s] + " 습득!", 22);
            }
            style = s; slot = 0; java.util.Arrays.fill(cd[0], 0); save(); return;
        }
        if (a == 440) { spawnIsl = NPCSafeIsl(); showToast("스폰 포인트 설정: " + ISL[spawnIsl], 20); menu = M_NONE; save(); return; }
        if (a >= 450 && a < 453) {                     // 배 구매/선택
            int b = a - 450;
            if ((boatOwn & (1 << b)) == 0) {
                if (beli < BOAT_COST[b]) return;
                beli -= BOAT_COST[b]; boatOwn |= 1 << b; showToast(BOAT[b] + " 구매!", 20);
            }
            boat = b; save(); return;
        }
        if (a == 460 || a == 461) {                    // 배 소환 (오른쪽/왼쪽 부두)
            int isl = npcs.get(talkNpc)[0];
            boolean right = a == 460;
            if ((right && isl >= NI - 1) || (!right && isl == 0)) return;
            boatX = right ? islX1(isl) + 50 : islX0(isl) - 50;
            px = boatX; py = DECK; pvx = 0; pvy = 0; onBoat = true; pface = right ? 1 : -1;
            puffs(boatX, 16, 8); menu = M_NONE;
            showToast(BOAT[boat] + " 출항! → " + ISL[clampI(isl + (right ? 1 : -1))], 18);
            return;
        }
        if (a >= 500 && a < 504 && pts > 0) { addStat(a - 500, 1); return; }
        if (a >= 510 && a < 514 && pts > 0) { addStat(a - 510, 10); return; }
        if (a >= 520 && a < 524 && pts > 0) { addStat(a - 520, 100); return; }
        if (a >= 600 && a < 605) { int s = a - 600; if ((styleOwn & (1 << s)) != 0) { style = s; java.util.Arrays.fill(cd[0], 0); save(); } return; }
        if (a >= 610 && a < 618) { int s = a - 610; if ((swordOwn & (1 << s)) != 0) { sword = s; save(); } return; }
        if (a >= 700 && a < 704) { statsTab = a - 700; }
        if (a >= 3000 && a < 3400) { adminAct(a); return; }
    }
    private int clampI(int v) { return v < 0 ? 0 : v >= NI ? NI - 1 : v; }
    private int NPCSafeIsl() { return talkNpc >= 0 ? npcs.get(talkNpc)[0] : 0; }
    private void addStat(int which, int n) {
        n = Math.min(n, pts); pts -= n;
        int before = slotStat();
        if (which == 0) sMel += n; else if (which == 1) { sDef += n; php += 15 * n; } else if (which == 2) sSwd += n; else sFru += n;
        for (int k = 0; k < NS; k++) { int[] d = skillDef(k); if (d[0] != P_NONE && before < d[3] && slotStat() >= d[3]) showToast(skillName(k) + " 해금!", 20); }
        save();
    }

    private static final int PTXT = 0xFFEDE6D6, PGOLD = 0xFFFFC94A;
    private String skillList(int f) {
        StringBuilder b = new StringBuilder();
        for (int k = 0; k < NS; k++) if (!FS_NAME[f][k].isEmpty()) { if (b.length() > 0) b.append(" · "); b.append(FS_NAME[f][k]); }
        return b.toString();
    }
    private void drawPanels(Canvas c) {
        pBtn.clear(); pAct.clear();
        if (state == TITLE) {
            fill(); col(0xFF000000, 90); c.drawRect(0, 0, W, H, pt);
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(48);
            stroke(7); col(INK, 255); c.drawText("스틱 피스", W / 2, H * 0.27f, pt);
            fill(); col(0xFFFFF2C8, 255); c.drawText("스틱 피스", W / 2, H * 0.27f, pt);
            pt.setTextSize(13); outlineText(c, "First Sea — 시작의 섬에서 어인섬까지, Lv.2250", W / 2, H * 0.27f + 28, 0xFFFFFFFF);
            float bw = 260;
            pButton(c, new RectF(W / 2 - bw / 2, H * 0.47f, W / 2 + bw / 2, H * 0.47f + 40), lv > 1 || beli > 0 ? "이어하기  (Lv." + fmt(lv) + " · " + ISL[spawnIsl] + ")" : "출항하기", 901, true);
            pButton(c, new RectF(W / 2 - bw / 2, H * 0.47f + 52, W / 2 + bw / 2, H * 0.47f + 92), "처음부터", 902, true);
            return;
        }
        if (menu == M_NONE) return;
        fill(); col(0xFF05070C, 150); c.drawRect(0, 0, W, H, pt);
        float pw = Math.min(560, W - 40), ph = 340;
        RectF r = new RectF(W / 2 - pw / 2, H / 2 - ph / 2, W / 2 + pw / 2, H / 2 + ph / 2);
        paper(c, r);
        float lx = r.left + 22, y = r.top + 32, rx = r.right - 22;
        pt.setTextAlign(Paint.Align.LEFT);
        RectF closeR = new RectF(W / 2 - 60, r.bottom - 42, W / 2 + 60, r.bottom - 12);

        if (menu == M_FRUIT) {
            pt.setTextSize(18); fill(); col(PGOLD, 255); c.drawText("열매를 손에 넣었다!", lx, y, pt);
            drawFruitIcon(c, W / 2, r.top + 100, 26, pickFruit);
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(20); fill(); col(PTXT, 255); c.drawText(FRUIT[pickFruit], W / 2, r.top + 160, pt);
            int rc = RAR_COL[F_RAR[pickFruit]];
            pt.setTextSize(13); col(rc, 255);
            c.drawText("[" + RAR_NAME[F_RAR[pickFruit]] + "]   " + skillList(pickFruit), W / 2, r.top + 182, pt);
            col(PTXT, 255); pt.setTextSize(11);
            c.drawText(fruit != 0 ? "먹으면 지금 열매(" + FRUIT[fruit] + ")는 사라진다. 숙련도는 열매마다 따로 남는다." : "열매 능력자는 바다에서 헤엄칠 수 없다.", W / 2, r.top + 204, pt);
            pButton(c, new RectF(lx, r.bottom - 92, W / 2 - 8, r.bottom - 56), "먹는다", 410, true);
            pButton(c, new RectF(W / 2 + 8, r.bottom - 92, rx, r.bottom - 56), "버린다", 411, true);
            return;
        }
        if (menu == M_STATS) {
            String[] tabs = {"스탯", "장비", "정보", "관리자"};
            for (int i = 0; i < 4; i++) pButton(c, new RectF(lx + i * 90, r.top + 12, lx + i * 90 + 82, r.top + 40), (statsTab == i ? "▶ " : "") + tabs[i], 700 + i, true);
            y = r.top + 62;
            pt.setTextAlign(Paint.Align.LEFT);
            if (statsTab == 0) {
                pt.setTextSize(12); fill(); col(PTXT, 255);
                c.drawText("Lv." + fmt(lv) + "    남은 포인트 " + fmt(pts) + "    (레벨당 3포인트)", lx, y, pt);
                String[] nm = {"근력 (격투 스타일)", "방어 (체력)", "검 (검술)", "열매 (열매 스킬)"};
                int[] v = {sMel, sDef, sSwd, sFru};
                for (int i = 0; i < 4; i++) {
                    float yy = y + 14 + i * 40;
                    pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(13.5f); fill(); col(PTXT, 255);
                    c.drawText(nm[i] + "   " + fmt(v[i]), lx, yy + 20, pt);
                    pButton(c, new RectF(rx - 186, yy, rx - 130, yy + 30), "+1", 500 + i, pts > 0);
                    pButton(c, new RectF(rx - 124, yy, rx - 66, yy + 30), "+10", 510 + i, pts > 0);
                    pButton(c, new RectF(rx - 60, yy, rx, yy + 30), "+100", 520 + i, pts > 0);
                }
            } else if (statsTab == 1) {
                pt.setTextSize(12); fill(); col(PTXT, 255);
                c.drawText("격투 스타일", lx, y, pt);
                for (int s = 0; s < 5; s++) {
                    boolean own = (styleOwn & (1 << s)) != 0;
                    float bx = lx + (s % 3) * ((rx - lx) / 3), by = y + 8 + (s / 3) * 36;
                    pButton(c, new RectF(bx, by, bx + (rx - lx) / 3 - 6, by + 30), (style == s ? "● " : "") + (own ? STYLE[s] + " M" + mStyle[s] : "잠김"), 600 + s, own);
                }
                fill(); col(PTXT, 255); pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(12);
                c.drawText("검", lx, y + 96, pt);
                for (int s = 0; s < 8; s++) {
                    boolean own = (swordOwn & (1 << s)) != 0;
                    float bx = lx + (s % 4) * ((rx - lx) / 4), by = y + 104 + (s / 4) * 36;
                    pButton(c, new RectF(bx, by, bx + (rx - lx) / 4 - 6, by + 30), (sword == s && own ? "● " : "") + (own ? SWORD[s] : "???"), 610 + s, own);
                }
            } else if (statsTab == 3) {
                drawAdmin(c, lx, rx, y);
            } else {
                pt.setTextSize(12); fill(); col(PTXT, 255);
                String[] lines = {
                        "열매: " + FRUIT[fruit] + (fruit > 0 ? "  [" + RAR_NAME[F_RAR[fruit]] + "]  숙련도 " + mFruit[fruit] : ""),
                        "패기: 무장색 " + (hasBuso ? "O" : "X (거품섬 Lv.1000, 50만)") + "   견문색 " + (hasObs ? "O" : "X (하늘섬 Lv.800, 150만)"),
                        "소루: " + (hasSoru ? "O" : "X (해군섬 Lv.100, 5만)") + "    배: " + BOAT[boat],
                        "스폰 포인트: " + ISL[spawnIsl],
                        "스킬 해금: 스탯 요구치 (열매=열매 스탯, 격투=근접, 검=검)",
                        "땅 열매: 15분마다 섬 어딘가에 떨어지고 5분 뒤 사라진다",
                        "암시장 재고 변경까지 " + mmss(marketT)};
                for (int i = 0; i < lines.length; i++) c.drawText(lines[i], lx, y + i * 24, pt);
            }
            pButton(c, closeR, "닫기", 900, true);
            return;
        }
        int[] n = npcs.get(talkNpc);
        int kind = n[2], par = n[3], isl = n[0];
        pt.setTextSize(18); fill(); col(PGOLD, 255); c.drawText(npcName(talkNpc) + "  ·  " + ISL[isl], lx, y, pt);
        pt.setTextSize(12); col(PTXT, 255);
        switch (kind) {
            case K_QUEST: {
                c.drawText(qTarget >= 0 ? "이미 받은 일이 있잖아. 끝내고 와." : "어떤 일을 맡을래? (반복해서 받을 수 있다)", lx, y + 22, pt);
                float yy = y + 36;
                int mob = isl;
                pButton(c, new RectF(lx, yy, rx, yy + 32), EN[mob] + " 5명 처치   (Lv." + ELV[mob] + ")   " + fmt(needExp(ELV[mob]) * 7L) + " XP", 1000 + mob, qTarget < 0 && lv >= ISL_LV[isl]);
                yy += 38;
                for (int t = 13; t < SEA_T; t++) {
                    if (EISL[t] != isl) continue;
                    pButton(c, new RectF(lx, yy, rx, yy + 32), EN[t] + " 처치   (Lv." + ELV[t] + ")   " + fmt(needExp(ELV[t]) * 14L) + " XP", 1000 + t, qTarget < 0 && lv >= ELV[t] - 10);
                    yy += 38;
                }
                if (qTarget >= 0) pButton(c, new RectF(lx, yy, rx, yy + 32), "지금 퀘스트 포기하기", 200, true);
                break;
            }
            case K_SWORD: {
                boolean own = (swordOwn & (1 << par)) != 0;
                c.drawText(SWORD[par] + " — 공격 배율 x" + SWORD_MUL[par] + (SWORD_LV[par] > 1 ? "   (Lv." + SWORD_LV[par] + "+)" : ""), lx, y + 22, pt);
                c.drawText("검 스킬: 일섬 · 회전베기 · 비검 · 천참 (숙련도로 해금)", lx, y + 42, pt);
                c.drawText("다른 검은 보스가 떨어뜨린다: 타시·야만인·상어인간·도리·사자", lx, y + 62, pt);
                pButton(c, new RectF(lx, y + 80, rx, y + 116), own ? (sword == par ? "장착 중" : "장착하기") : SWORD[par] + " 구매  (" + fmt(SWORD_COST[par]) + " B)", 300 + par,
                        own ? sword != par : beli >= SWORD_COST[par] && lv >= SWORD_LV[par]);
                break;
            }
            case K_MARKET: {
                c.drawText("오늘의 물건이다. 다음 입고까지 " + mmss(marketT), lx, y + 22, pt);
                for (int i = 0; i < 2; i++) {
                    int f = market[i];
                    float yy = y + 40 + i * 64;
                    drawFruitIcon(c, lx + 18, yy + 22, 14, f);
                    pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(14); fill(); col(PTXT, 255); c.drawText(FRUIT[f], lx + 44, yy + 18, pt);
                    pt.setTextSize(11); col(RAR_COL[F_RAR[f]], 255); c.drawText("[" + RAR_NAME[F_RAR[f]] + "]", lx + 44, yy + 34, pt);
                    pButton(c, new RectF(rx - 170, yy + 6, rx, yy + 40), "구매  " + fmt(F_PRICE[f]) + " B", 400 + i, beli >= F_PRICE[f]);
                }
                break;
            }
            case K_GACHA: {
                c.drawText("무슨 열매가 나올지는 아무도 몰라. 레벨이 오를수록 비싸진다.", lx, y + 22, pt);
                c.drawText("확률  일반 32% · 고급 28% · 희귀 24% · 에픽 12% · 전설 4%", lx, y + 42, pt);
                for (int i = 1; i <= NF; i++) {
                    float cx = lx + 10 + ((i - 1) % 7) * ((rx - lx) / 7), cy = y + 70 + ((i - 1) / 7) * 32;
                    drawFruitIcon(c, cx, cy, 7, i);
                    fill(); col(RAR_COL[F_RAR[i]], 255); pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(9.5f);
                    c.drawText(FRUIT[i].replace(" 열매", ""), cx + 11, cy + 4, pt);
                }
                pButton(c, new RectF(lx, y + 140, rx, y + 176), "뽑기  (" + fmt(gachaCost()) + " B)", 402, beli >= gachaCost());
                break;
            }
            case K_BUSO: {
                c.drawText("팔에 의지를 두른다. 주먹과 검이 30% 강해지고 검이 검게 물든다.", lx, y + 22, pt);
                c.drawText("켜 둔 동안 기력이 줄어든다.   (Lv." + BUSO_LV + "+)", lx, y + 42, pt);
                pButton(c, new RectF(lx, y + 62, rx, y + 100), hasBuso ? "이미 익혔다" : "무장색 패기 배우기  (" + fmt(BUSO_COST) + " B)", 420, !hasBuso && beli >= BUSO_COST && lv >= BUSO_LV);
                break;
            }
            case K_OBS: {
                c.drawText("기척을 읽는다. 켜 두면 공격을 8번까지 자동으로 피한다.", lx, y + 22, pt);
                c.drawText("다 쓰면 10초 뒤 다시 8번으로 회복.   (Lv." + OBS_LV + "+)", lx, y + 42, pt);
                pButton(c, new RectF(lx, y + 62, rx, y + 100), hasObs ? "이미 익혔다" : "견문색 패기 배우기  (" + fmt(OBS_COST) + " B)", 421, !hasObs && beli >= OBS_COST && lv >= OBS_LV);
                break;
            }
            case K_SORU: {
                c.drawText("땅을 차고 순간 이동하는 기술. 대시가 더 빠르고 멀리 간다.", lx, y + 22, pt);
                c.drawText("(Lv." + SORU_LV + "+)", lx, y + 42, pt);
                pButton(c, new RectF(lx, y + 62, rx, y + 100), hasSoru ? "이미 익혔다" : "소루 배우기  (" + fmt(SORU_COST) + " B)", 422, !hasSoru && beli >= SORU_COST && lv >= SORU_LV);
                break;
            }
            case K_STYLE: {
                boolean own = (styleOwn & (1 << par)) != 0;
                c.drawText(STYLE[par] + " — " + ST_NAME[par][0] + " · " + ST_NAME[par][1] + " · " + ST_NAME[par][2] + " · " + ST_NAME[par][3], lx, y + 22, pt);
                c.drawText("근력 스탯으로 강해진다.   (Lv." + STYLE_LV[par] + "+)", lx, y + 42, pt);
                pButton(c, new RectF(lx, y + 62, rx, y + 100), own ? (style == par ? "사용 중" : "이 스타일로 바꾸기") : STYLE[par] + " 배우기  (" + fmt(STYLE_COST[par]) + " B)", 430 + par,
                        own ? style != par : beli >= STYLE_COST[par] && lv >= STYLE_LV[par]);
                break;
            }
            case K_SPAWN: {
                c.drawText("여기를 부활 장소로 정할까?   지금: " + ISL[spawnIsl], lx, y + 22, pt);
                pButton(c, new RectF(lx, y + 44, rx, y + 82), spawnIsl == isl ? "이미 여기로 설정됨" : "스폰 포인트 설정", 440, spawnIsl != isl);
                break;
            }
            case K_SAILOR: {
                c.drawText("배가 필요하면 말해. 지금 배: " + BOAT[boat] + " (속도 " + BOAT_SPD[boat] + ")", lx, y + 22, pt);
                boolean canR = isl < NI - 1, canL = isl > 0;
                pButton(c, new RectF(lx, y + 36, W / 2 - 6, y + 72), canL ? "← " + ISL[isl - 1] + " 쪽으로 출항" : "← (없음)", 461, canL);
                pButton(c, new RectF(W / 2 + 6, y + 36, rx, y + 72), canR ? ISL[isl + 1] + " 쪽으로 출항 →" : "(없음) →", 460, canR);
                for (int b = 0; b < 3; b++) {
                    boolean own = (boatOwn & (1 << b)) != 0;
                    float yy = y + 84 + b * 38;
                    pButton(c, new RectF(lx, yy, rx, yy + 32), (boat == b ? "● " : "") + BOAT[b] + "  속도 " + BOAT_SPD[b] + "   " + (own ? (boat == b ? "사용 중" : "선택") : fmt(BOAT_COST[b]) + " B"), 450 + b,
                            own ? boat != b : beli >= BOAT_COST[b]);
                }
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
        float zx = px - camX, zy = gy - camY + py - 40;
        if (zoom > 1.001f) { c.translate(zx, zy); c.scale(zoom, zoom); c.translate(-zx, -zy); }
        drawWorld(c);
        boolean imp = impactT > 0;
        if (imp) {      // 임팩트 프레임: 배경을 어둡게 + 집중선
            fill(); col(0xFF06040C, Math.min(185, impactT * 30)); c.drawRect(-50, -50, W + 50, H + 50, pt);
            astroke(2.2f);
            for (int i = 0; i < 40; i++) {
                float an = i * 0.157f + (tick % 3) * 0.05f, r0 = 70 + (i * 37 % 60), r1 = 700;
                acol(i % 3 == 0 ? 0xFFFFFFFF : impactC, 120);
                c.drawLine(zx + cos(an) * r0, zy + sin(an) * r0, zx + cos(an) * r1, zy + sin(an) * r1, ap);
            }
            glow(c, zx, zy, 160, impactC, 160);
        }
        c.translate(-camX, gy - camY);
        for (WFruit f : wfruits) if (Math.abs(f.x - camX - W / 2) < W) drawWorldFruit(c, f);
        for (int i = 0; i < npcs.size(); i++) if (Math.abs(npcX(i) - camX - W / 2) < W) drawNpc(c, i);
        if (boatX >= 0 && Math.abs(boatX - camX - W / 2) < W) drawBoat(c, boatX);
        nLab = 0;
        for (int i = enemies.size() - 1; i >= 0; i--) { Enemy e = enemies.get(i); if (isBoss(e.type) && Math.abs(e.x - camX - W / 2) < W) drawEnemy(c, e); }
        for (Enemy e : enemies) if (!isBoss(e.type) && Math.abs(e.x - camX - W / 2) < W) drawEnemy(c, e);
        float pa = state == DEAD ? 0.4f : (pInv > 0 && (pInv >> 2) % 2 == 1 ? 0.45f : 1);
        int wep = slot == 1 ? 10 + sword : 0;
        // 오라
        if (auraT > 0) { float k = auraT / 18f; glowE(c, px, py - 34, 46 + 20 * (1 - k), 56 + 16 * (1 - k), auraC, (int) (200 * k)); }
        if (busoOn) glowE(c, px, py - 34, 34, 46, 0xFF8A3AE0, 70 + (int) (30 * sin(tick * 0.2f)));
        if (buffT > 0) { glowE(c, px, py - 12, 26, 16, 0xFF3AA0FF, 150); if (tick % 2 == 0) addFx(F_FIRE, px + rnd(-8, 8), py - rnd(0, 18), rnd(-0.5f, 0.5f), rnd(-1.6f, -0.6f), 16, rnd(3, 6), 5); }
        if (flyT > 0) glowE(c, px, py + 4, 36, 10, ECOL[flyElem], 170);
        if (castT > 0) { float k = castT / (float) castMax; glow(c, px + pface * 26, py - 40, 30 + 26 * (1 - k), ECOL[castElem], 220); }
        drawStick(c, px, py, 1, pface, INK, pose, 1, wep, pOnG && flyT <= 0, state == DEAD ? 1.5f : 0, pa, impactT > 3 ? 0xFFF8F4EC : 0, busoOn);
        if (busoOn && tick % 4 == 0) addFx(F_SPARK, px + rnd(-10, 10), py - rnd(20, 50), rnd(-1, 1), rnd(-2, -0.5f), 10, 0, 0xFF9A6AC8);
        drawAtks(c);
        drawFx(c);
        if (dHitbox) {
            stroke(1.2f);
            for (Atk a : atks) { col(a.fromP ? 0xFF30FF60 : 0xFFFF3030, 230); c.drawRect(a.x - a.w / 2, a.y - a.h / 2, a.x + a.w / 2, a.y + a.h / 2, pt); }
            col(0xFF30C0FF, 230);
            for (Enemy e : enemies) if (!e.dead) c.drawRect(e.x - 12 * e.s, e.y - 62 * e.s, e.x + 12 * e.s, e.y, pt);
            col(0xFFFFFF30, 230); c.drawRect(px - 11, py - 60, px + 11, py, pt);
        }
        for (int s = 0; s < NI - 1; s++) {
            float a = islX1(s), b = islX0(s + 1);
            if (b < camX || a > camX + W) continue;
            fill(); col(0xFF2F8BC9, 140); c.drawRect(Math.max(a, camX - 10), 16, Math.min(b, camX + W + 10), 40, pt);
            drawWaveLine(c, Math.max(a, camX - 10), Math.min(b, camX + W + 10), 16, 0xFFE6F6FF);
        }
        for (Txt t : texts) {
            float pop = t.l > 40 ? 1 + (t.l - 40) / 18f : 1;
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(t.z * pop);
            int a = (int) (255 * Math.min(1, t.l / 16f));
            float ty = t.y - (t.l > 40 ? (t.l - 40) * 1.2f : 0);
            stroke(4.2f); col(0xFF0A0A0A, a); c.drawText(t.s, t.x, ty, pt);
            fill();
            if (t.c == 0xFFFFD23A) { pt.setShader(new LinearGradient(0, ty - t.z, 0, ty, 0xFFFFF4A0, 0xFFFF6A1A, Shader.TileMode.CLAMP)); col(0xFFFFFFFF, a); c.drawText(t.s, t.x, ty, pt); pt.setShader(null); }
            else { col(t.c, a); c.drawText(t.s, t.x, ty, pt); }
        }
        c.restore();
        if (vignette != null) { bp2.setAlpha(255); c.drawBitmap(vignette, null, new RectF(0, 0, W, H), bp2); }
        if (flashT > 0) { fill(); col(0xFFFFFFFF, 60 * flashT); c.drawRect(0, 0, W, H, pt); }

        if (state != TITLE) drawHud(c);
        if (dFps || dGod || dNoCd || dOneShot) {
            pt.setTextAlign(Paint.Align.RIGHT); pt.setTextSize(10);
            String t = (dFps ? fpsShow + " FPS  " : "") + (dGod ? "[무적] " : "") + (dNoCd ? "[쿨0] " : "") + (dOneShot ? "[원킬]" : "");
            outlineText(c, t, W - 70, 70, 0xFFFF6A6A);
        }
        drawPanels(c);
        c.restore();
    }
}
