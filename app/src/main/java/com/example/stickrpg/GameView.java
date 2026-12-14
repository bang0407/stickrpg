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
    private static final int MAX_LV = 5450;

    // ================= 섬 (킹레거시 First Sea) =================
    // 1세계 0~12, 2세계 13~20, 3세계 21~27 (킹 레거시 First/Second/Third Sea)
    private static final int NI = 28;
    private static final String[] ISL = {"시작의 섬", "해적섬", "해군섬", "상어섬", "요리선", "설원섬", "모래왕국", "하늘섬", "거품섬", "사법섬", "좀비섬", "전쟁섬", "어인섬",
            "재팬 섬", "해골섬", "데드 툰드라", "로프 섬", "쉬레드 섬", "해적 해골섬", "해군 본부", "피오레",
            "언얼슬리", "섈로우", "드라켄홀드 요새", "잊힌 콜로세움", "구금의 땅", "크라운폴 섬", "원시의 섬"};
    private static final int[] ISL_LV = {1, 50, 100, 180, 250, 400, 525, 800, 1000, 1250, 1500, 1700, 2000,
            2250, 3025, 3100, 3200, 3300, 3400, 3500, 3600, 4000, 4300, 4400, 4550, 4800, 4900, 5000};
    private static final int[] ISL_LV2 = {50, 100, 180, 250, 400, 500, 800, 1000, 1250, 1500, 1700, 2000, 2250,
            3025, 3100, 3200, 3300, 3400, 3500, 3600, 4000, 4300, 4400, 4550, 4800, 4900, 5000, 5450};
    private static final int[] SEA_FIRST = {0, 13, 21}, SEA_LAST = {12, 20, 27}, SEA_REQ = {1, 2250, 4000};
    private static final String[] SEA_NAME = {"1세계", "2세계", "3세계"};
    private static int seaOf(int isl) { return isl >= 21 ? 2 : isl >= 13 ? 1 : 0; }
    // 섬은 2배 넓게, 바다는 배 없이는 못 건널 만큼 넓게
    private static final float ISL_W = 1800, ISL_STEP = 5000, WORLD = ISL_STEP * (NI - 1) + ISL_W;
    private static final int[][] SKY = {{0xFF6EC1EE, 0xFFE3F5FF}, {0xFF68B6E6, 0xFFF1E9D6}, {0xFF5F9FD6, 0xFFDCEBF7}, {0xFF4AA0C8, 0xFFCDEBF0},
            {0xFFF0A868, 0xFFFFE6C8}, {0xFFA9C6DA, 0xFFF0F6FA}, {0xFFE9AE5A, 0xFFFCE8C0}, {0xFF8FD0FF, 0xFFFFFFFF},
            {0xFF8AC8E8, 0xFFE6F6FF}, {0xFF7A8AA8, 0xFFDCE0EA}, {0xFF2E2A3E, 0xFF6A6A7A}, {0xFF6A4A4A, 0xFFD8A87A}, {0xFF1E6A9A, 0xFF8AD0E0},
            {0xFFF2B8C8, 0xFFFFF0F0}, {0xFF3A3A4A, 0xFF8A8A9A}, {0xFFD8A060, 0xFFF8E0B0}, {0xFFF0C890, 0xFFFFF4E0}, {0xFF8AB0D8, 0xFFFFC8A0},
            {0xFF4A3A5A, 0xFFB89AA8}, {0xFF6A9AD0, 0xFFE8F0FA}, {0xFFE8A8D8, 0xFFFFF0FA},
            {0xFF1A2A4A, 0xFF5A7A9A}, {0xFF5AC8E8, 0xFFE0FAFF}, {0xFF4A4A5A, 0xFFC09080}, {0xFFE0A060, 0xFFFFE0B0}, {0xFF5A5A6A, 0xFFB0B0C0},
            {0xFF3A6A9A, 0xFFF0D8A0}, {0xFF6AA87A, 0xFFE8F0C8}};
    private static final int[] GRASS = {0xFF7CC86A, 0xFF8FB86B, 0xFF7CB86A, 0xFFE6D69A, 0xFF9A6A3A, 0xFFF4F8FB, 0xFFE6CB86, 0xFFFFFFFF,
            0xFF6AB88A, 0xFF9AA0AA, 0xFF4A5A3A, 0xFF8A7A5A, 0xFFE6C8D8,
            0xFFE89AB0, 0xFF6A6A6A, 0xFFE0C080, 0xFFF0D8A8, 0xFFF4F8FB, 0xFF5A4A3A, 0xFF8A9AAA, 0xFFE8A8D8,
            0xFF2A4A5A, 0xFFF0E0A0, 0xFF5A4A4A, 0xFFD8B070, 0xFF7A7A7A, 0xFFE8D8A0, 0xFF5A9A3A};
    private static final int[] DIRT = {0xFFC9965A, 0xFFB8925A, 0xFFB7A48A, 0xFFD8C08A, 0xFF7A5230, 0xFFAFB8C2, 0xFFD8B26E, 0xFFD6E8F7,
            0xFF7A9A8A, 0xFF6A6E78, 0xFF3A3A30, 0xFF6A5A4A, 0xFFB89AB0,
            0xFF9A6A4A, 0xFF4A4A50, 0xFFC8A060, 0xFFC89A60, 0xFF9A8070, 0xFF4A3A30, 0xFF7A8090, 0xFFB08AA0,
            0xFF1A3040, 0xFFD8C890, 0xFF3A3434, 0xFFB08850, 0xFF5A5A60, 0xFFB8A070, 0xFF6A5030};
    private static float islX0(int i) { return i * ISL_STEP; }
    private static float islX1(int i) { return i * ISL_STEP + ISL_W; }
    private static int islAt(float x) { int i = (int) (x / ISL_STEP); return i >= 0 && i < NI && x <= islX1(i) ? i : -1; }
    private static boolean inSea(float x) { return islAt(x) < 0; }
    private static int seaAt(float x) { return inSea(x) ? (int) (x / ISL_STEP) : -1; }
    private int curSea() { return seaOf(Math.max(0, lastIsland)); }
    private float seaLo() { int f = SEA_FIRST[curSea()]; return f == 0 ? 15 : islX0(f) + 15; }
    private float seaHi() { return islX1(SEA_LAST[curSea()]) - 15; }

    // ================= 원소 =================
    // 0 없음 1 불꽃 2 얼음 3 번개 4 모래 5 어둠 6 빛 7 마그마 8 폭탄 9 중력 10 연기 11 물 12 회전 13 가스 14 눈 15 지진 16 레이저 17 독 18 루인(에레보스)
    private static final int[] ECOL = {0xFFFFFFFF, 0xFFFF6A1F, 0xFF7FD3FF, 0xFFFFE04A, 0xFFD9B36A, 0xFF6A2A8A, 0xFFFFF4A0,
            0xFFD8321C, 0xFF555555, 0xFF8A4FD8, 0xFFA8A8A8, 0xFF3FA0FF, 0xFFDDE0F0, 0xFFB08AE0, 0xFFF4FAFF, 0xFFEFEFD8, 0xFFFF4A4A, 0xFFB04AF0, 0xFF5AD8FF,
            // 19 가시 20 배리어 21 러브 22 그림자 23 실 24 염력 25 황금 26 룸 27 발바닥 28 자석 29 영혼 30 도우 31 게이트 32 음악 33 푸른불꽃 34 장난감 35 나무 36 바람 37 야수
            0xFFC8CCD8, 0xFFBFF4FF, 0xFFFF7AB8, 0xFF4A3A6A, 0xFFF4F4FF, 0xFF9A7AFF, 0xFFFFC83A, 0xFF8AD0FF, 0xFFFFB0C8, 0xFFE84A4A,
            0xFFB8F0FF, 0xFFE8C890, 0xFF5A4AD8, 0xFFFF9AE0, 0xFF4AC8FF, 0xFFFFE04A, 0xFF6AB84A, 0xFFD8F4FF, 0xFFD8B080};

    // ================= 열매 (킹 레거시 1st Sea 기준) =================
    private static final String[] FRUIT = {"없음", "스핀 열매", "폭탄 열매", "연기 열매", "모래 열매", "얼음 열매", "어둠 열매", "마그마 열매",
            "럼블 열매", "불꽃 열매", "빛 열매", "가스 열매", "눈 열매", "지진 열매", "중력 열매",
            "드래곤 열매", "에레보스 열매", "독독 열매", "알로 열매",
            "스파이크 열매", "배리어 열매", "기린 열매", "러브 열매", "섀도 열매", "실 열매", "염력 열매", "늑대 열매",
            "브라키오 열매", "부처 열매", "컨트롤 열매", "표범 열매", "매머드 열매", "발바닥 열매", "고무 열매", "스피노 열매",
            "골드 열매", "자석 열매", "영혼 열매", "데몬 열매", "도우 열매", "게이트 열매", "멜로디 열매", "피닉스 열매",
            "토이 열매", "나무 열매", "프테라노돈 열매"};
    private static final int NF = 45;
    private static final int F_DRAGON = 15, F_EREBUS = 16, F_VENOM = 17, F_TREX = 18;
    private static final int[] F_ELEM = {0, 12, 8, 10, 4, 2, 5, 7, 3, 1, 6, 13, 14, 15, 9, 1, 18, 17, 37,
            19, 20, 37, 21, 22, 23, 24, 37, 37, 25, 26, 37, 37, 27, 0, 37, 25, 28, 29, 1, 30, 31, 32, 33, 34, 35, 36};
    // 0 커먼 1 언커먼 2 레어 3 에픽 4 레전더리 5 미시컬
    private static final int[] F_RAR = {0, 0, 0, 1, 2, 3, 2, 3, 3, 3, 3, 3, 3, 3, 2, 5, 5, 2, 2,
            0, 1, 1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 2, 2, 2, 3, 3, 3, 4, 4, 4, 4, 4, 4, 4, 5};
    private static final int[] F_PRICE = {0, 1700000, 2100000, 4000000, 5100000, 8100000, 7000000, 10500000, 12250000, 11500000, 12500000, 9250000, 11250000, 10500000, 6750000,
            50000000, 60000000, 6950000, 6500000,
            2500000, 3700000, 4750000, 6500000, 4100000, 5100000, 2750000, 5250000, 5950000, 5500000, 6900000, 5500000, 6250000, 3500000, 6250000, 6000000,
            13500000, 11850000, 9000000, 44000000, 28500000, 39500000, 33000000, 47000000, 45000000, 30000000, 51000000};
    // 동물계(변신) 열매
    private static boolean isZoan(int f) { return f == 15 || f == 16 || f == 17 || f == 18 || f == 21 || f == 26 || f == 27 || f == 28 || f == 30 || f == 31 || f == 34 || f == 38 || f == 42 || f == 45; }
    private static final String[] RAR_NAME = {"커먼", "언커먼", "레어", "에픽", "레전더리", "미시컬"};
    private static final int[] RAR_COL = {0xFFDDDDDD, 0xFF8FE08A, 0xFF6FC3FF, 0xFFC08AFF, 0xFFFFC23A, 0xFFFF4A6A};
    private static final float[] RAR_MUL = {1f, 1.08f, 1.16f, 1.26f, 1.38f, 1.55f};
    private static final int P_PROJ = 0, P_MULTI = 1, P_PILLAR = 2, P_LINE = 3, P_BURST = 4, P_DASH = 5, P_SKY = 6, P_BEAM = 7, P_PULL = 8, P_TP = 9,
            P_PUNCH = 10, P_RAPID = 11, P_SWDASH = 12, P_SPIN = 13, P_WAVE = 14, P_FLY = 15, P_BUFF = 16, P_HEAL = 17, P_SPREAD = 18, P_MORPH = 19, P_STREAM = 20, P_NONE = -1;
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
            {{P_LINE, 12, 300, 0}, {P_SKY, 20, 600, 50}, {P_FLY, 0, 450, 100}, {P_SKY, 24, 1080, 150}, {P_PROJ, 28, 1200, 250}},
            {{P_MULTI, 14, 390, 0}, {P_DASH, 18, 480, 500}, {P_BURST, 16, 510, 1000}, {P_MORPH, 0, 600, 1500}, {P_STREAM, 5, 1200, 2000}},
            {{P_MULTI, 18, 390, 0}, {P_SKY, 18, 450, 200}, {P_DASH, 16, 540, 1500}, {P_MORPH, 0, 600, 5450}, X_},
            {{P_MULTI, 10, 360, 0}, {P_STREAM, 6, 540, 100}, {P_MULTI, 14, 600, 250}, {P_MORPH, 0, 600, 500}, X_},
            {{P_SPIN, 10, 300, 0}, {P_BURST, 12, 480, 100}, {P_DASH, 16, 420, 200}, {P_MORPH, 0, 600, 400}, X_},
            {{P_PROJ, 14, 300, 0}, {P_LINE, 13, 420, 50}, {P_BURST, 18, 540, 150}, {P_SKY, 22, 720, 250}, X_},                       // 19 스파이크
            {{P_PUNCH, 12, 300, 0}, {P_PILLAR, 10, 480, 50}, {P_PROJ, 14, 420, 100}, {P_BURST, 18, 720, 200}, {P_HEAL, 0, 1200, 250}}, // 20 배리어
            {{P_PUNCH, 16, 300, 0}, {P_LINE, 14, 420, 50}, {P_BURST, 16, 540, 100}, {P_MORPH, 0, 600, 150}, X_},                       // 21 기린
            {{P_PROJ, 12, 300, 0}, {P_MULTI, 12, 420, 50}, {P_BEAM, 15, 540, 100}, {P_BURST, 18, 720, 200}, X_},                       // 22 러브
            {{P_MULTI, 12, 300, 0}, {P_PULL, 8, 420, 50}, {P_DASH, 15, 540, 100}, {P_SKY, 20, 720, 200}, X_},                          // 23 섀도
            {{P_LINE, 13, 300, 0}, {P_MULTI, 12, 420, 50}, {P_PULL, 9, 540, 100}, {P_SKY, 22, 720, 200}, X_},                          // 24 실
            {{P_PROJ, 13, 300, 0}, {P_PULL, 9, 420, 50}, {P_SKY, 20, 600, 100}, {P_BURST, 20, 720, 200}, X_},                          // 25 염력
            {{P_MULTI, 14, 300, 0}, {P_DASH, 15, 420, 50}, {P_BURST, 16, 540, 100}, {P_MORPH, 0, 600, 150}, X_},                       // 26 늑대
            {{P_BURST, 16, 300, 0}, {P_LINE, 15, 420, 50}, {P_SKY, 20, 600, 100}, {P_MORPH, 0, 600, 200}, X_},                         // 27 브라키오
            {{P_PUNCH, 18, 300, 0}, {P_BURST, 18, 480, 50}, {P_SKY, 22, 600, 100}, {P_MORPH, 0, 600, 200}, X_},                        // 28 부처
            {{P_BURST, 14, 300, 0}, {P_LINE, 15, 420, 50}, {P_TP, 14, 480, 100}, {P_BEAM, 20, 600, 200}, {P_SKY, 24, 900, 300}},       // 29 컨트롤
            {{P_MULTI, 14, 300, 0}, {P_DASH, 16, 420, 50}, {P_RAPID, 6, 540, 100}, {P_MORPH, 0, 600, 150}, X_},                        // 30 표범
            {{P_BURST, 16, 300, 0}, {P_DASH, 16, 480, 50}, {P_SKY, 20, 600, 100}, {P_MORPH, 0, 600, 200}, X_},                         // 31 매머드
            {{P_PROJ, 13, 300, 0}, {P_BEAM, 15, 420, 50}, {P_BURST, 18, 540, 100}, {P_TP, 12, 480, 150}, X_},                          // 32 발바닥
            {{P_PUNCH, 16, 240, 0}, {P_RAPID, 6, 420, 50}, {P_LINE, 16, 480, 100}, {P_SKY, 22, 720, 200}, X_},                         // 33 고무
            {{P_MULTI, 14, 300, 0}, {P_PROJ, 14, 420, 50}, {P_BURST, 18, 540, 100}, {P_MORPH, 0, 600, 200}, X_},                       // 34 스피노
            {{P_PROJ, 15, 300, 0}, {P_PILLAR, 12, 420, 50}, {P_MULTI, 14, 480, 100}, {P_SKY, 24, 720, 200}, {P_BURST, 26, 900, 300}},  // 35 골드
            {{P_PROJ, 14, 300, 0}, {P_PULL, 10, 420, 50}, {P_SKY, 22, 600, 100}, {P_BURST, 24, 720, 200}, {P_BEAM, 20, 900, 300}},     // 36 자석
            {{P_MULTI, 13, 300, 0}, {P_PULL, 9, 420, 50}, {P_SKY, 22, 600, 100}, {P_BURST, 24, 720, 200}, {P_HEAL, 0, 1200, 300}},     // 37 영혼
            {{P_PROJ, 16, 300, 0}, {P_PILLAR, 14, 420, 50}, {P_BURST, 20, 540, 100}, {P_MORPH, 0, 600, 200}, X_},                      // 38 데몬
            {{P_PUNCH, 18, 300, 0}, {P_RAPID, 7, 420, 50}, {P_LINE, 16, 480, 100}, {P_SKY, 24, 720, 200}, {P_BURST, 26, 900, 300}},    // 39 도우
            {{P_PROJ, 14, 300, 0}, {P_TP, 14, 420, 50}, {P_SKY, 22, 600, 100}, {P_BURST, 24, 720, 200}, {P_BEAM, 22, 900, 300}},       // 40 게이트
            {{P_MULTI, 14, 300, 0}, {P_WAVE, 15, 420, 50}, {P_PULL, 10, 540, 100}, {P_BURST, 24, 720, 200}, X_},                       // 41 멜로디
            {{P_PROJ, 16, 300, 0}, {P_HEAL, 0, 900, 50}, {P_DASH, 18, 480, 100}, {P_MORPH, 0, 600, 200}, X_},                          // 42 피닉스
            {{P_MULTI, 14, 300, 0}, {P_LINE, 15, 420, 50}, {P_SKY, 22, 600, 100}, {P_BURST, 24, 720, 200}, X_},                        // 43 토이
            {{P_LINE, 15, 300, 0}, {P_PILLAR, 13, 420, 50}, {P_PULL, 10, 540, 100}, {P_SKY, 24, 720, 200}, X_},                        // 44 나무
            {{P_PROJ, 18, 300, 0}, {P_DASH, 18, 420, 50}, {P_SKY, 24, 540, 100}, {P_MORPH, 0, 600, 200}, X_}};                        // 45 프테라노돈
    // 새 동물계 변신 스킬: 기린 늑대 브라키오 부처 표범 매머드 스피노 데몬 피닉스 프테라
    private static final int[] ZN = {21, 26, 27, 28, 30, 31, 34, 38, 42, 45};
    private static int zIdx(int f) { for (int i = 0; i < ZN.length; i++) if (ZN[i] == f) return i; return -1; }
    private static final int[] MORPH_ = {P_MORPH, 0, 60, 0};
    private static final int[][][] MS2 = {
            {{P_PUNCH, 26, 300, 0}, {P_LINE, 24, 420, 0}, {P_BURST, 26, 540, 0}, MORPH_, X_},
            {{P_MULTI, 24, 300, 0}, {P_DASH, 26, 420, 0}, {P_BURST, 26, 540, 0}, MORPH_, X_},
            {{P_BURST, 28, 360, 0}, {P_LINE, 26, 420, 0}, {P_SKY, 30, 600, 0}, MORPH_, X_},
            {{P_PUNCH, 30, 300, 0}, {P_BURST, 30, 480, 0}, {P_SKY, 32, 600, 0}, MORPH_, X_},
            {{P_MULTI, 26, 300, 0}, {P_DASH, 28, 360, 0}, {P_RAPID, 9, 480, 0}, MORPH_, X_},
            {{P_BURST, 28, 360, 0}, {P_DASH, 30, 420, 0}, {P_SKY, 32, 600, 0}, MORPH_, X_},
            {{P_MULTI, 26, 300, 0}, {P_PROJ, 26, 420, 0}, {P_BURST, 28, 540, 0}, MORPH_, X_},
            {{P_PROJ, 30, 300, 0}, {P_PILLAR, 26, 420, 0}, {P_BURST, 32, 540, 0}, MORPH_, X_},
            {{P_MULTI, 28, 300, 0}, {P_DASH, 30, 420, 0}, {P_BURST, 30, 540, 0}, MORPH_, X_},
            {{P_PROJ, 30, 300, 0}, {P_DASH, 32, 360, 0}, {P_SKY, 34, 540, 0}, MORPH_, X_}};
    private static final String[][] MS2_NAME = {{"박치기", "목 채찍", "짓밟기", "인간형", ""}, {"늑대 이빨", "사냥 돌진", "하울링", "인간형", ""},
            {"대지 짓밟기", "꼬리 채찍", "거체 낙하", "인간형", ""}, {"대불 손바닥", "충격파", "천지 붕괴", "인간형", ""},
            {"표범 발톱", "섬광 돌진", "난도질", "인간형", ""}, {"코 휘두르기", "상아 돌진", "대지 짓밟기", "인간형", ""},
            {"물어뜯기", "물 포효", "꼬리 회전", "인간형", ""}, {"지옥구", "지옥 불기둥", "마왕의 포효", "인간형", ""},
            {"푸른 깃털", "불사조 강하", "재생의 불길", "인간형", ""}, {"바람 칼날", "급강하", "폭풍", "인간형", ""}};
    // 변신 상태 스킬 (용용 / 에레보스 / 독독 / 티렉스)
    private static final int[][][] MS = {
            {{P_MULTI, 24, 390, 0}, {P_PILLAR, 16, 600, 0}, {P_BURST, 26, 510, 0}, {P_MORPH, 0, 60, 0}, {P_STREAM, 9, 900, 0}},
            {{P_MULTI, 30, 390, 0}, {P_SKY, 30, 540, 0}, {P_DASH, 30, 420, 0}, {P_MORPH, 0, 60, 0}, {P_STREAM, 12, 720, 0}},
            {{P_PROJ, 28, 360, 0}, {P_STREAM, 9, 540, 0}, {P_MULTI, 24, 600, 0}, {P_MORPH, 0, 60, 0}, X_},
            {{P_PUNCH, 30, 240, 0}, {P_SPIN, 14, 420, 0}, {P_BURST, 26, 540, 0}, {P_MORPH, 0, 60, 0}, {P_BURST, 12, 900, 0}}};
    private static final String[][] MS_NAME = {{"블레이징 불릿", "레킹 해벅", "로어", "인간형", "드래곤 브레스"},
            {"트리플 루인 클로", "루인 로어", "급강하", "인간형", "루인 브레스"},
            {"베놈 볼", "히드라", "트리플 히드라", "인간형", ""},
            {"물어뜯기", "꼬리치기", "지진 발구르기", "인간형", "고대의 포효"}};
    // 각성 (V2) — 불꽃 / 빛 / 어둠 / 중력
    private static final int[] AW_FRUITS = {9, 10, 6, 14};
    private static final int[][][] AWS = {
            {{P_MULTI, 18, 360, 0}, {P_BURST, 20, 540, 50}, {P_STREAM, 7, 600, 150}, {P_SKY, 40, 1200, 300}, {P_DASH, 16, 300, 100}},
            {{P_SKY, 18, 360, 0}, {P_BEAM, 26, 480, 25}, {P_SKY, 24, 540, 50}, {P_SKY, 40, 1200, 100}, {P_TP, 20, 240, 150}},
            {{P_PULL, 14, 360, 0}, {P_PULL, 14, 600, 25}, {P_PILLAR, 14, 600, 75}, {P_PROJ, 36, 900, 150}, {P_SKY, 40, 960, 2500}},
            {{P_LINE, 18, 300, 0}, {P_SKY, 28, 600, 50}, {P_PROJ, 30, 900, 100}, {P_SKY, 30, 1080, 150}, {P_SKY, 46, 1800, 250}}};
    private static final String[][] AWS_NAME = {{"파이어 모스", "그레이트 파이로 배리어", "미니건", "트루 칼라미티 킹", "플레임 제트"},
            {"뤼미에르 드 쥐스티스", "카오스 빔", "갓즈 앵거", "래스 오브 갓", "스피드 오브 라이트"},
            {"데빌먼트 풀", "몬스트러스 블랙홀", "크루얼 다크 토네이도", "다크 디멘션 볼", "다크 포레이"},
            {"프레셔", "메테오라이트", "그래비티 락", "메테오 레인", "루이나"}};
    private static int awIdx(int f) { for (int i = 0; i < AW_FRUITS.length; i++) if (AW_FRUITS[i] == f) return i; return -1; }
    // 킹 레거시에서 각성 가능한 나머지 열매: 폭탄 얼음 마그마 번개 눈 지진 독 러브 부처 컨트롤 도우 피닉스
    private static final int[] AW2_FRUITS = {2, 5, 7, 8, 12, 13, 17, 22, 28, 29, 39, 42};
    private static final String[][] AW2_NAME = {
            {"미니 봄", "봄 스로우", "익스플로전", "카오스 익스플로전", "봄 대시"},
            {"킹 글레이시어", "아이스 샤드", "아이스 이럽션", "보티누스", "아비스"},
            {"프레시피테이트", "옥팅겐티 펀치", "마그마 이럽션", "어나일레이트", "그리펨"},
            {"스톰 샷", "스톰스 디스차지", "페럴 블리츠", "아크 저지먼트", "아크 스텝"},
            {"프로스트플레이크", "블리자드 발레", "프로스트 카드플레이", "블리자드 존", "윈터 윙"},
            {"디바우어 스매시", "바이올런트 크런치", "풀미네이트", "벨리저런스 쓰나미", "퀴버 더 월드"},
            {"멀티플라잉 샷", "히드라 데버스테이션", "히드라 어설트", "데몬 폼", ""},
            {"레킹 본드", "래비징 본드니스", "큐피드 애로우스톰", "큐피드 사이클론", ""},
            {"자이언트 트랜스폼", "디바인 임프린트", "헤븐리 샷", "셀레스티얼 빔", ""},
            {"존 컨트롤", "스톤크래프트", "일렉트로하트", "태스크 필러", "퓨전 컷"},
            {"바운시 피스트", "미사일 도우", "글루티너스 바인드", "스티키 어설트", "스파이크 스파이럴"},
            {"파이로 샷", "오라 힐", "버닝 스파이럴", "트랜스폼", ""}};
    private static int aw2Idx(int f) { for (int i = 0; i < AW2_FRUITS.length; i++) if (AW2_FRUITS[i] == f) return i; return -1; }
    private static boolean canAwaken(int f) { return awIdx(f) >= 0 || aw2Idx(f) >= 0; }
    private static String awName(int f, int k) { int i = awIdx(f); if (i >= 0) return AWS_NAME[i][k]; i = aw2Idx(f); return i >= 0 ? AW2_NAME[i][k] : ""; }
    private static final String[][] FS_NAME = {{"", "", "", "", ""},
            {"스핀", "", "", "", ""}, {"샷", "펀치", "트리플", "익스플로전", "봄 대시"}, {"화이트 아웃", "화이트 스네이크", "화이트 플로어", "화이트 히드라", ""},
            {"샌드 불릿", "샌드 스파이크", "퀵샌드", "샌드 스톰", "샌드 플라이"}, {"아이스 피전", "아이스 배라지", "아이스 이럽션", "보티누스", "아비스"},
            {"스톤 배라지", "블랙홀", "다크 토네이도", "다크 볼", "다크 포레이"}, {"마그마 피스트", "마그마 하운드", "마그마 플로어", "마그마 메테오", "마그마 플라이"},
            {"일렉트릭 샷", "썬더 빔", "스카이 썬더", "블랙 볼", "일렉트로포트"}, {"플레임 피스트", "인페르노 필라", "파이어플라이", "파이어 엠퍼러", "플레임 플라이"},
            {"라이트 불릿", "라이트 매그넘", "라이트 미러", "라이트 배라지", "라이트 플라이"}, {"파이어리 컷", "가스틸", "디토네이트", "가스 존", "플라이"},
            {"스노우 브레스", "임프리즌 볼", "스노우스톰", "프리고키네시스", "트랜스퍼"}, {"크랙 볼", "스맥 플로어", "디스트로이어", "더블 웨이브", "퀴버 더 월드"},
            {"플로어", "메테오", "락 플라이", "메테오 레인", "그래비티 락"},
            {"블레이징 불릿", "레킹 해벅", "로어", "풀 폼", "이그니션 브레스"}, {"트리플 루인 클로", "셀레스티얼 루인", "루이너스 임팩트", "드래곤 어센션", ""},
            {"샷", "히드라", "트리플 히드라", "데몬", ""}, {"꼬리 휘두르기", "포효", "돌진", "변신: 알로사우루스", ""},
            {"스파이크 샷", "스파이크 라인", "고슴도치", "스파이크 레인", ""}, {"배리어 펀치", "배리어 월", "배리어 큐브", "배리어 돔", "배리어 실드"},
            {"킥", "목 휘두르기", "스톰프", "변신: 기린", ""}, {"러브 하트", "하트 샤워", "슬레이브 애로우", "퍼퓸 퓨즈", ""},
            {"섀도 박쥐", "섀도 늪", "섀도 대시", "브릭 배트", ""}, {"실 베기", "실 채찍", "버드 케이지", "실 소나기", ""},
            {"사이킥 볼", "끌어당기기", "바위 던지기", "사이킥 폭발", ""}, {"할퀴기", "돌진", "하울링", "변신: 늑대", ""},
            {"스톰프", "꼬리 휩", "대지 진동", "변신: 브라키오", ""}, {"부처 손바닥", "충격파", "천수 손바닥", "변신: 대불", ""},
            {"룸", "앰퓨테이트", "셔터", "감마 나이프", "카운터 쇼크"}, {"할퀴기", "표범 돌진", "난도질", "변신: 표범", ""},
            {"코 휘두르기", "상아 돌진", "대지 짓밟기", "변신: 매머드", ""}, {"패드 포", "압축 충격파", "우르수스 쇼크", "튕겨 이동", ""},
            {"고무 피스톨", "고무 개틀링", "고무 바주카", "자이언트 피스톨", ""}, {"할퀴기", "물 포효", "꼬리 회전", "변신: 스피노", ""},
            {"골드 코인", "골드 기둥", "골드 스피어", "골드 레인", "황금 감옥"}, {"자력탄", "끌어당기기", "고철 폭풍", "반발 폭발", "레일건"},
            {"소울 위스프", "영혼 흡수", "번개 구름", "프로메테우스", "수명 흡수"}, {"데몬 볼", "지옥 불기둥", "데몬 포효", "변신: 데몬", ""},
            {"도우 피스트", "도우 개틀링", "도우 기둥", "쥬얼리 도우", "도우 바주카"}, {"게이트 포탈", "게이트 이동", "공기문", "차원 붕괴", "게이트 캐논"},
            {"음표탄", "소닉 웨이브", "자장가", "피날레", ""}, {"푸른 불꽃", "재생의 불꽃", "불사조 돌진", "변신: 불사조", ""},
            {"장난감 병정", "태엽 칼날", "장난감 폭격", "장난감 변환", ""}, {"뿌리 찌르기", "나무 기둥", "덩굴 속박", "세계수", ""},
            {"바람 칼날", "급강하", "폭풍 날개", "변신: 프테라노돈", ""}};
    private static String fKeys(int f) { return f == 6 || f == 13 || f == 14 ? "ZXCVB" : "ZXCVE"; }

    // ================= 격투 스타일 (요구: 근접 스탯) =================
    private static final String[] STYLE = {"컴뱃", "흑각", "사이보그", "용조권", "수격권", "일렉트로"};
    private static final int[] STYLE_LV = {1, 300, 200, 1700, 2000, 2300}, STYLE_COST = {0, 150000, 300000, 1250000, 1500000, 8000000}, STYLE_ELEM = {0, 1, 16, 0, 11, 3};
    private static final int[][][] ST = {
            {{P_PUNCH, 26, 240, 0}, {P_RAPID, 6, 360, 25}, X_, X_, X_},
            {{P_BURST, 18, 300, 0}, {P_WAVE, 15, 360, 50}, {P_TP, 18, 420, 100}, {P_RAPID, 7, 600, 150}, {P_BUFF, 0, 900, 200}},
            {{P_BEAM, 15, 300, 0}, {P_MULTI, 11, 420, 50}, {P_BURST, 17, 540, 100}, {P_SKY, 22, 720, 150}, {P_HEAL, 0, 1200, 200}},
            {{P_WAVE, 17, 300, 0}, {P_BURST, 18, 480, 100}, {P_DASH, 16, 480, 200}, {P_SKY, 24, 720, 300}, X_},
            {{P_BURST, 15, 300, 0}, {P_SPREAD, 12, 600, 150}, {P_PILLAR, 10, 480, 300}, {P_DASH, 17, 600, 400}, X_},
            {{P_BEAM, 22, 300, 0}, {P_RAPID, 9, 420, 100}, {P_SKY, 28, 600, 200}, {P_DASH, 24, 600, 300}, X_}};
    private static final String[][] ST_NAME = {{"강펀치", "연타", "", "", ""}, {"콩카세", "샷", "코멧", "래피들리 킥", "아쥬르 플레임"},
            {"레이저 빔", "미사일", "방전", "궤도 포격", "자가 수리"}, {"드래곤 클로", "드래곤 로어", "드래곤 러시", "승룡", ""},
            {"아퀴어스 펄스", "아퀴어스 스프레드", "물기둥", "상어 돌진", ""}, {"일렉트릭 펀치", "전격 연타", "천둥 강림", "번개 돌진", ""}};

    // ================= 검 (스킬 2개, 요구: 검 스탯) =================
    private static final String[] SWORD = {"카타나", "타시의 검", "야만 도끼", "상어검", "폴", "파이프", "미니 메이스", "삼도류", "무라마사", "헬 소드", "아누비스 도끼", "심연의 검"};
    private static final float[] SWORD_MUL = {1f, 1.12f, 1.2f, 1.28f, 1.35f, 1.45f, 1.6f, 1.75f, 1.9f, 2.05f, 2.2f, 2.45f};
    private static final int[] SWORD_SHAPE = {0, 0, 1, 0, 2, 3, 4, 5, 0, 0, 1, 0};      // 0 도 1 도끼 2 창 3 파이프 4 철퇴 5 삼도
    private static final int[] SWORD_ELEM = {0, 0, 0, 11, 3, 0, 0, 0, 0, 1, 4, 5};
    private static final int[] SWORD_COL = {0xFFE8EEF4, 0xFFD8E0FF, 0xFFB8B8B8, 0xFF9FD8E8, 0xFFFFD86A, 0xFF8A8A8A, 0xFF7A7A7A, 0xFFEFEFEF, 0xFFE8D0D8, 0xFFFF6A3A, 0xFFE8C04A, 0xFF8A5AC8};
    private static final int[] SLASH_COL = {0xFFBFE4FF, 0xFFB8C8FF, 0xFFFFD8A8, 0xFF7FD8FF, 0xFFFFE86A, 0xFFE0E0E0, 0xFFFFB86A, 0xFF8AFFB8, 0xFFFF5A7A, 0xFFFF7A2A, 0xFFFFD86A, 0xFFB07AFF};
    private static final int[][][] SW_SK = {
            {{P_SWDASH, 18, 300, 0}, {P_SPIN, 9, 420, 50}, X_, X_, X_},
            {{P_WAVE, 18, 300, 0}, {P_SWDASH, 20, 420, 50}, X_, X_, X_},
            {{P_LINE, 16, 360, 0}, {P_SPIN, 11, 480, 100}, X_, X_, X_},
            {{P_SWDASH, 20, 300, 0}, {P_WAVE, 20, 420, 150}, X_, X_, X_},
            {{P_BEAM, 18, 360, 0}, {P_SKY, 22, 480, 200}, X_, X_, X_},
            {{P_PUNCH, 24, 300, 0}, {P_RAPID, 8, 480, 300}, X_, X_, X_},
            {{P_BURST, 22, 360, 0}, {P_LINE, 18, 540, 400}, X_, X_, X_},
            {{P_WAVE, 22, 300, 0}, {P_SPIN, 14, 540, 500}, X_, X_, X_},
            {{P_SWDASH, 28, 300, 0}, {P_WAVE, 28, 480, 600}, X_, X_, X_},
            {{P_WAVE, 30, 300, 0}, {P_PILLAR, 16, 480, 700}, X_, X_, X_},
            {{P_LINE, 30, 360, 0}, {P_SKY, 34, 540, 800}, X_, X_, X_},
            {{P_SWDASH, 34, 300, 0}, {P_BURST, 38, 600, 1000}, X_, X_, X_}};
    private static final String[][] SW_NAME = {{"일섬", "회전베기"}, {"섬광베기", "연참"}, {"대지 가르기", "회전 도끼"}, {"상어 이빨", "상어 해일"},
            {"번개 찌르기", "낙뢰"}, {"강타", "연속 강타"}, {"지면 강타", "충격파"}, {"트리플 슬래시", "3도류 템페스트"},
            {"요도 일섬", "피의 초승달"}, {"인페르노 컷", "지옥의 참격"}, {"사막 가르기", "아누비스의 심판"}, {"심연 베기", "심연 폭발"}};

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
    // 변신·각성·열매 가방·스트림
    private int morph, morphAnim, biteT, streamT, streamSid, streamEl, castSid, dodgeT, dodgeDir, diveT; private long awk;
    private float streamDmg, diveDmg;
    private final int[] bag = new int[NF + 1];
    private final float[] ltx = new float[22], lty = new float[22];
    private final int[] mFruit = new int[NF + 1], mSword = new int[12], mStyle = new int[6];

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
            "격투 어인", "검 어인", "노련한 어인", "해왕류",
            "사무라이", "해골 병사", "미라", "쿠키 병사", "혹한 병사", "해적 검사", "본부 해병", "꽃 기사",
            "심해 도망자", "얕은 바다 해적", "용성 기사", "검투사", "죄수", "게 병사", "원시 탐험가",
            "키츠네 사무라이", "킹 사무라이", "정예 해골", "본 드래곤", "아누비스", "파라오", "비스킷맨", "도우 마스터",
            "얼음 왕", "크림슨 데몬", "최강 검사", "다크 비어드", "폰데레", "헤프티", "로메오", "류",
            "딥 원", "세이버 로드", "사이보그 고릴라", "대양의 검투사", "템페스트 타이드브레이커", "심연의 검사", "중력의 죄수",
            "베이조르", "카오스 크랩", "알로사우루스", "스피노사우루스"};
    private static final int NE = 81, SEA_T = 40;
    private static int mobOf(int isl) { return isl < 13 ? isl : 41 + isl - 13; }
    private static final int[] ELV = {5, 60, 110, 190, 270, 420, 550, 820, 1020, 1270, 1520, 1720, 2020,
            25, 40, 90, 140, 170, 210, 240, 300, 350, 450, 480, 600, 700, 780, 880, 980, 1100, 1200, 1300, 1400, 1480, 1650, 1850, 1980, 2100, 2180, 2240, 0,
            2300, 3040, 3120, 3220, 3320, 3420, 3520, 3650, 4050, 4320, 4420, 4600, 4820, 4920, 5050,
            2500, 2950, 3060, 3095, 3140, 3190, 3240, 3290, 3340, 3390, 3440, 3495, 3540, 3590, 3800, 3980,
            4150, 4280, 4380, 4500, 4650, 4780, 4880, 4940, 4990, 5200, 5430};
    private static final int[] EISL = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 0, 0, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 6, 7, 7, 8, 8, 9, 9, 9, 10, 11, 11, 12, 12, 12, -1,
            13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27,
            13, 13, 14, 14, 15, 15, 16, 16, 17, 17, 18, 18, 19, 19, 20, 20, 21, 21, 22, 23, 24, 24, 25, 26, 26, 27, 27};
    // 행동: 0 근접, 1 총, 2 강타보스, 3 복합보스, 4 해왕류, 5 마법
    private static final int[] EBEH = {0, 0, 0, 0, 0, 1, 0, 5, 1, 0, 0, 0, 0,
            3, 3, 3, 3, 2, 2, 3, 3, 2, 3, 2, 3, 3, 3, 2, 3, 3, 2, 3, 2, 3, 3, 2, 2, 2, 3, 3, 4,
            0, 0, 0, 0, 1, 0, 1, 5, 0, 1, 0, 0, 0, 0, 1,
            3, 2, 2, 3, 3, 3, 2, 3, 3, 3, 2, 3, 3, 2, 3, 3, 3, 2, 2, 2, 3, 2, 3, 3, 2, 2, 2};
    // 모자: 0 없음 1 스카프 2 빨간두건 3 검은두건 4 해군모 5 투구 6 대령모+코트 7 상인모 8 밀짚모 9 터번 10 털모자 11 후광 12 잎관 13 삼각모
    //       14 광대 15 지느러미 16 요리사모 17 정장모 18 왕관 19 뿔 20 늑대귀
    private static final int[] EHAT = {4, 14, 4, 15, 16, 10, 9, 11, 4, 17, 0, 13, 15,
            6, 0, 14, 6, 5, 15, 15, 16, 5, 18, 19, 0, 0, 9, 11, 11, 4, 16, 20, 17, 20, 13, 15, 18, 15, 15, 15, 0,
            5, 0, 9, 16, 10, 2, 4, 12, 15, 3, 5, 5, 0, 15, 7,
            20, 18, 5, 19, 20, 18, 16, 16, 18, 19, 13, 13, 6, 6, 17, 19, 15, 17, 0, 5, 15, 3, 0, 18, 15, 19, 19};
    // 무기: 0 없음 1 도 2 단검 3 총 4 도끼 5 대검 6 창
    private static final int[] EWEP = {0, 1, 1, 0, 2, 3, 1, 0, 3, 1, 0, 1, 6,
            0, 1, 2, 5, 4, 0, 1, 0, 6, 5, 0, 0, 0, 0, 0, 0, 5, 6, 0, 0, 1, 1, 0, 0, 0, 1, 6, 0,
            1, 2, 0, 0, 3, 1, 3, 6, 2, 3, 5, 6, 0, 0, 6,
            1, 5, 1, 0, 6, 0, 0, 4, 5, 1, 5, 1, 0, 4, 1, 0, 6, 5, 0, 6, 6, 5, 0, 1, 0, 0, 0};
    private static final int[] ECOLR = {0xFF22324A, 0xFF5A2A2A, 0xFF22324A, 0xFF2A4A7A, 0xFF4A3B30, 0xFF2A3A4A, 0xFF5A3A1A, 0xFF3A4A6A, 0xFF1E2A3A, 0xFF1A1A1A, 0xFF3A5A2A, 0xFF1A1A1A, 0xFF1E4A6A,
            0xFF2A2A2A, INK, 0xFF6A1A1A, INK, 0xFF4A2E1A, 0xFF1E3A6A, 0xFF1E4A6A, 0xFF2A1A1A, 0xFF4A3A1A, 0xFF2A3A5A, 0xFF6A4A2A,
            0xFF4A4A2A, 0xFF3A2A2A, 0xFF6A4A1A, 0xFF3A3A6A, 0xFF3A3A6A, 0xFF1E2A3A, 0xFF4A2A2A, 0xFF3A3A3A, 0xFF5A4A2A, 0xFF5A3A1A, 0xFF1A0A1A, 0xFF1E3A6A, 0xFF4A2A3A,
            0xFF1E3A6A, 0xFF1E4A6A, 0xFF143A5A, 0xFF1E4A4A,
            0xFF3A1A2A, 0xFFD8D0C0, 0xFF8A7A5A, 0xFF8A5A2A, 0xFF4A6A8A, 0xFF3A1A1A, 0xFF22324A, 0xFF6A3A6A,
            0xFF143A5A, 0xFF2A5A7A, 0xFF4A1A1A, 0xFF6A4A2A, 0xFF5A5A5A, 0xFFA03A2A, 0xFF4A6A2A,
            0xFFC86A2A, 0xFF5A1A1A, 0xFFE0D8C8, 0xFF3A3A3A, 0xFF1A1A1A, 0xFFB08A2A, 0xFFB07A3A, 0xFF8A5A3A,
            0xFF4A8AC8, 0xFF8A1A2A, 0xFF2A2A2A, 0xFF1A1A2A, 0xFF22324A, 0xFF4A3A2A, 0xFF6A2A5A, 0xFF1A3A4A,
            0xFF0E2A3A, 0xFF3A3A5A, 0xFF5A5A6A, 0xFF1E4A6A, 0xFF2A5A8A, 0xFF1A1A3A, 0xFF4A2A6A,
            0xFF6A2A2A, 0xFFB03A2A, 0xFF5A6A2A, 0xFF3A5A3A};
    private static final int[] SWORD_DROP = new int[NE];
    static {
        for (int i = 0; i < NE; i++) SWORD_DROP[i] = -1;
        SWORD_DROP[14] = 1; SWORD_DROP[17] = 2; SWORD_DROP[19] = 3; SWORD_DROP[21] = 4; SWORD_DROP[33] = 7;
    }
    private static boolean isBoss(int t) { return (t >= 13 && t < SEA_T) || t >= 56; }

    private static class Enemy {
        int type, lv, face = -1, hp, max, atk, wind, windMax, cool, stun, freeze, burn, burnT, burnDmg, burnEl, slow, flash, act, actT, atkCount, dt, wanderT, life;
        float x, y, vx, vy, homeX, minX, maxX, walk, s, wdir, rise;
        boolean dead, aggro, gone, clone; int cf;
    }
    private static class Spawn { int type, timer; float x, minX, maxX; Enemy e; }
    private final ArrayList<Spawn> spawns = new ArrayList<>();
    private final ArrayList<Enemy> enemies = new ArrayList<>();

    // ================= NPC =================
    // 종류: 0 퀘스트 1 검상인 2 암시장 3 열매뽑기 4 무장색 5 견문색 6 격투스승 7 소루 8 스폰포인트 9 선원
    private static final int K_QUEST = 0, K_SWORD = 1, K_MARKET = 2, K_GACHA = 3, K_BUSO = 4, K_OBS = 5, K_STYLE = 6, K_SORU = 7, K_SPAWN = 8, K_SAILOR = 9, K_AWAKE = 10;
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
            case K_AWAKE: return "각성 마스터";
            default: return "선원";
        }
    }
    private static final int[] SWORD_COST = {5000, 0, 0, 0, 0, 800000, 2000000, 0, 15000000, 25000000, 35000000, 60000000};
    private static final int[] SWORD_LV = {1, 0, 0, 0, 0, 1000, 1700, 0, 2400, 3000, 3150, 4200};
    private static final int SORU_COST = 50000, SORU_LV = 100, OBS_COST = 1500000, OBS_LV = 800, BUSO_COST = 500000, BUSO_LV = 1000;
    private final int[] market = new int[2];
    private int marketT = 0;
    private int gachaCost() { return 50000 + lv * 1500; }

    // ================= 공격 =================
    private static class Atk {
        float x, y, w, h, vx, vy, kbx, kby, ox, oy, dmg;
        int life, elem, stun, freeze, tick, tickT, kind, delay, age, face, col, src;
        boolean fromP, follow, pierce, proj;
        float grav, p1, p2, rot; int land; boolean home;
        final HashSet<Object> hit = new HashSet<>();
    }
    private final ArrayList<Atk> atks = new ArrayList<>();

    // ================= 월드 열매 =================
    private static class WFruit { float x; int type, t; }
    private final ArrayList<WFruit> wfruits = new ArrayList<>();
    private int fruitSpawnT = 60 * 60 * 3;
    private static final int FRUIT_EVERY = 60 * 60 * 15, FRUIT_LIFE = 60 * 60 * 5;


    // ================= 열매 스킬: 스킬마다 고유 연출 =================
    private float gyAt(float x) { return inSea(x) ? 20 : 0; }
    private Enemy nearE(float range) {
        Enemy b = null; float bd = range;
        for (Enemy e : enemies) {
            if (e.dead || (e.type == SEA_T && e.rise < 0.5f)) continue;
            float d = Math.abs(e.x - px);
            if (d < bd) { bd = d; b = e; }
        }
        return b;
    }
    private float targetX(float ahead) { Enemy e = nearE(360); return e != null ? e.x : px + pface * ahead; }
    private Atk pa(float x, float y, float vx, float vy, float w, float h, float dmg, int kind, int life, int el) {
        Atk a = proj(x, y, vx, vy, w, h, dmg, kind, life, true);
        a.elem = el; applyElem(a);
        return a;
    }
    private Atk zone(float x, float y, float w, float h, float dmg, int kind, int life, int tick, int el) {
        Atk a = new Atk();
        a.fromP = true; a.x = x; a.y = y; a.w = w; a.h = h; a.dmg = dmg; a.kind = kind; a.life = life; a.tick = tick;
        a.elem = el; a.face = pface; a.src = slot; a.stun = 14;
        applyElem(a); atks.add(a);
        return a;
    }
    /** 일정 시간 뒤 터지는 예약 공격. mode: 1 폭발 2 낙뢰 3 빛기둥 4 메테오 5 어둠가시 6 얼음가시 7 화염기둥 8 빛의 검 9 독방울 */
    private Atk timer(float x, float y, int delay, float dmg, int el, int mode, float size) {
        Atk a = new Atk();
        a.fromP = true; a.x = x; a.y = y; a.w = 1; a.h = 1; a.dmg = dmg; a.kind = 77; a.life = delay + 1; a.elem = el; a.land = mode; a.p1 = size;
        a.face = pface; a.src = slot; a.hit.add(this);
        atks.add(a);
        return a;
    }
    private void boomBig(float x, float y, int el, float dmg, float sz) {
        Atk a = new Atk();
        a.fromP = true; a.x = x; a.y = y; a.w = 120 * sz; a.h = 100 * sz; a.dmg = dmg; a.life = 1; a.elem = el == 8 ? 0 : el; a.kby = -5; a.stun = 26; a.face = pface; a.src = slot;
        atks.add(a);
        int pal = el == 7 ? 1 : el == 9 || el == 5 || el == 18 ? 2 : el == 13 || el == 17 ? 3 : el == 14 || el == 2 ? 4 : 0;
        int n = (int) (22 * sz);
        for (int i = 0; i < n; i++) { float an = rnd(0, 6.28f), v = rnd(1, 6) * sz; addFx(F_FIRE, x, y, cos(an) * v, sin(an) * v * 0.8f - 1, rnd(18, 32), rnd(8, 16) * Math.min(sz, 1.6f), pal); }
        for (int i = 0; i < 6 * sz; i++) addFx(F_SMOKE, x + rnd(-30, 30) * sz, y + rnd(-10, 20), rnd(-1.2f, 1.2f), rnd(-1.8f, -0.6f), rnd(40, 70), rnd(12, 22) * sz, el == 9 || el == 5 ? 0xFF3A2A4A : 0xFF4A4440);
        for (int i = 0; i < 8 * sz; i++) addFx(F_DEBRIS, x, gyAt(x) - 4, rnd(-6, 6), rnd(-9, -3), rnd(40, 60), rnd(3, 6), el == 9 || el == 5 ? 0xFF3A2A4A : 0xFF5A4A3A);
        addFx(F_RING, x, y, 0, 0, 18, 60 * sz, el == 9 ? ECOL[9] : el == 7 ? 0xFFE0300E : el == 0 || el == 8 || el == 1 ? 0xFFFFC14D : ECOL[el]);
        addFx(F_FLARE, x, y, 0, 0, 12, 70 * sz, el == 0 || el == 8 ? 0xFFFFC14D : ECOL[el]);
        addFx(F_SCORCH, x, gyAt(x) + 1, 0, 0, 260, 50 * sz, el == 17 ? 0xFF3A1A4A : 0xFF1A1410);
        shake = Math.max(shake, 7 + 3 * sz); flashT = Math.max(flashT, sz >= 1.8f ? 2 : 0);
    }
    private void spike(float x, int delay, float dmg, int el, float sz) {
        Atk a = new Atk();
        a.fromP = true; a.x = x; a.y = gyAt(x) - 22 * sz; a.w = 34 * sz; a.h = 46 * sz; a.src = slot;
        a.dmg = dmg; a.life = 24; a.delay = delay; a.elem = el; a.kind = 7; a.kby = -5; a.stun = 18; a.face = pface; a.p1 = sz;
        applyElem(a); if (el == 2 || el == 14) a.freeze = 70;
        atks.add(a);
    }
    private void pullEnemies(float x, float range, float pow) {
        for (Enemy e : enemies) {
            if (e.dead || Math.abs(e.x - x) > range || e.type == SEA_T) continue;
            e.vx += Math.signum(x - e.x) * (isBoss(e.type) ? pow * 0.35f : pow);
            e.vx = clamp(e.vx, -9, 9);
        }
    }
    private void teleportTo(float nx) {
        nx = clamp(nx, seaLo(), seaHi());
        if (inSea(nx) && fruit != 0 && !onBoat && flyT <= 0 && morph == 0) {           // 바다 위로는 순간이동하지 않는다
            int s = seaAt(nx);
            if (s >= 0) nx = pface > 0 ? islX1(s) - 10 : islX0(s + 1) + 10;
        }
        px = nx; pvx = 0;
    }

    private int curSid(int k) {
        if (morph >= 19) return 6000 + morph * 10 + k;
        int base = fruit >= 19 ? 5000 + fruit * 10 + k : fruit * 10 + k;
        if (morph == 0 && awakened2()) return 8000 + base;          // 새 각성: 기본 기술 + 각성 효과
        if (morph == 0 && fruit >= 19) return base;
        return morph > 0 ? 200 + morph * 10 + k : awakened() ? 400 + fruit * 10 + k : fruit * 10 + k;
    }

    private void fruitUse(int k, int[] d, float dmg, int el) {
        int sid = curSid(k);
        switch (d[0]) {
            case P_MORPH: toggleMorph(); return;
            case P_FLY: startFly(el, k); return;
            case P_HEAL: {
                php = Math.min(maxHp(), php + maxHp() * 0.3f);
                int hc = fruit >= 19 ? ECOL[F_ELEM[fruit]] : 0xFFFF9A3A;
                addFx(F_RING, px, py - 40, 0, 0, 24, 90, hc);
                if (fruit >= 19) { for (int i = 0; i < 30; i++) addFx(F_SPARK, px + rnd(-60, 60), py - rnd(0, 80), 0, rnd(-3, -1), rnd(20, 34), 0, hc); if (fruit == 20) barrierT = 300; glowFx2(px, py - 40, hc); }
                else for (int i = 0; i < 30; i++) addFx(F_FIRE, px + rnd(-60, 60), py - rnd(0, 80), 0, rnd(-3, -1), rnd(20, 34), rnd(6, 12), 0);
                txt(px, py - 110, "+" + (int) (maxHp() * 0.3f), 0xFF6AFF8A, 18);
                return;
            }
        }
        // 지속 발사형(스트림)
        int aw = sid >= 8000 ? 1 : 0; if (aw == 1) sid -= 8000;
        int st = sid == 103 ? 70 : sid == 492 ? 70 : sid == 154 ? 90 : sid == 354 ? 110 : sid == 364 ? 60 : sid == 171 || sid == 371 ? 50 : sid == 120 ? 40 : 0;
        if (st > 0) {
            if (aw == 1) { st += st / 2; awakenFx(fruit, k); }
            streamT = st; streamSid = sid; streamDmg = dmg; streamEl = el;
            if (sid == 154 || sid == 354 || sid == 120) {        // 브레스: 입에서 뿜는 불길 원뿔
                boolean big = sid == 354;
                float mx = mouthX() - px, my = mouthY() - py, len = big ? 260 : sid == 120 ? 150 : 170;
                Atk a = hitbox(mx * pface + len / 2, my + (big ? 18 : 6), len, big ? 100 : 64, dmg / 6f, st);
                a.ox = Math.abs(mx) + len / 2; a.follow = true; a.tick = 7; a.elem = el; a.kind = 67; a.stun = 10; a.kbx = pface * 1.2f; a.p1 = big ? 1.6f : 1;
                applyElem(a); breathA = a; aimAng = morphAim();
            }
            if (sid == 364) {                                   // 루인 브레스: 빔 → 끝나면 에너지 기둥
                float mx = Math.abs(mouthX() - px), my = mouthY() - py;
                Atk a = hitbox(mx + 170, my, 340, 46, dmg / 5f, st);
                a.ox = mx + 170; a.follow = true; a.tick = 6; a.elem = 18; a.kind = 21; a.p1 = 1.4f; a.stun = 14; applyElem(a); breathA = a; aimAng = morphAim();
            }
            return;
        }
        boolean big = k >= 3 || (sid >= 400 && sid < 1000) || aw == 1;
        castSid = aw == 1 ? sid + 8000 : sid;
        startCast(d[0], el, dmg, big ? 30 : k >= 2 ? 24 : 16, big ? 12 : k >= 2 ? 10 : 7);
    }

    private Atk breathA;
    private float aimAng;
    /** 변신 상태에서 입 높이가 높으니까, 앞에 있는 적 몸통(없으면 앞쪽 땅)을 향해 아래로 겨눈다 */
    private float morphAim() {
        if (morph == 0) return 0;
        float mx = mouthX(), my = mouthY(); Enemy best = null; float bd = 560;
        for (Enemy e : enemies) { if (e.dead) continue; float dx = (e.x - mx) * pface; if (dx > -10 && dx < bd && Math.abs(e.y - py) < 240) { bd = dx; best = e; } }
        float ty, dx;
        if (best != null) { ty = best.y - 22 * best.s; dx = Math.max(60, Math.abs(best.x - mx)); }
        else { ty = gyAt(mx + pface * 180) - 20; dx = 180; }
        return clamp((float) Math.atan2(ty - my, dx), -0.15f, 0.85f);
    }
    /** 방금 만든 직선 투사체들을 조준 각도로 꺾는다 */
    private void aimNew(int n0) {
        if (morph == 0) return;
        float an = morphAim(), ca = cos(an), sa = sin(an);
        for (int i = n0; i < atks.size(); i++) {
            Atk a = atks.get(i);
            if (a.follow || a.grav != 0 || Math.abs(a.vx) < 3 || Math.abs(a.vy) > 2.5f) continue;
            float sp = Math.abs(a.vx); a.vx = Math.signum(a.vx) * ca * sp; a.vy += sa * sp; if (a.kind == 90) a.rot = an * Math.signum(a.vx);
        }
    }
    private void updStream() {
        if (streamT <= 0) return;
        streamT--;
        if (breathA != null && morph > 0 && atks.contains(breathA)) {      // 브레스·빔을 적 쪽으로 기울인다
            aimAng = lerp(aimAng, morphAim(), 0.15f);
            float len = breathA.w, mx = Math.abs(mouthX() - px), my = mouthY() - py, off = breathA.kind == 67 ? (breathA.p1 > 1.2f ? 18 : 6) : 0;
            breathA.rot = aimAng;
            breathA.ox = mx + cos(aimAng) * len / 2; breathA.oy = my + off + sin(aimAng) * len / 2;
            breathA.h = (breathA.kind == 67 ? (breathA.p1 > 1.2f ? 100 : 64) : 46) + sin(Math.abs(aimAng)) * len * 0.9f;
        }
        float hx = px + pface * 30, hy = py - 40;
        if (morph > 0) { hx = px + pface * 70; hy = py - 46; }
        switch (streamSid) {
            case 103: {   // 라이트 배라지: 빛 알갱이를 퍼붓는다
                for (int i = 0; i < 2; i++) {
                    float an = rnd(-0.16f, 0.16f);
                    Atk a = pa(hx, hy + rnd(-6, 6), pface * cos(an) * 24, sin(an) * 24, 16, 10, streamDmg / 9f, 45, 26, 6);
                    a.stun = 6; a.kbx = pface * 0.6f;
                }
                if (streamT % 3 == 0) addFx(F_FLARE, hx, hy, 0, 0, 5, 26, 0xFFFFF4A0);
                shake = Math.max(shake, 1.5f);
                break;
            }
            case 492: {   // 미니건
                if (streamT % 2 == 0) {
                    float an = rnd(-0.1f, 0.1f);
                    Atk a = pa(hx, hy + rnd(-4, 4), pface * cos(an) * 19, sin(an) * 19, 18, 12, streamDmg / 5f, 57, 30, 1);
                    a.p1 = 0.4f; a.stun = 8;
                    addFx(F_FLARE, hx, hy, 0, 0, 4, 22, 0xFFFF8A3A);
                    shake = Math.max(shake, 2);
                }
                break;
            }
            case 154: case 354: {   // 이그니션 / 드래곤 브레스
                float mx = mouthX(), my = mouthY(), len = streamSid == 354 ? 260 : 170, ca = cos(aimAng), sa = sin(aimAng);
                for (int i = 0; i < (streamSid == 354 ? 4 : 2); i++) { float d = rnd(len * 0.5f, len); addFx(F_FIRE, mx + pface * ca * d, my + sa * d + rnd(-20, 20) * (streamSid == 354 ? 1.6f : 1), pface * rnd(1, 3), rnd(-1.5f, -0.3f), rnd(14, 22), rnd(5, 9), 0); }
                if (streamT % 4 == 0) addFx(F_SMOKE, mx + pface * ca * len, my + sa * len - 10, pface * 0.8f, -0.9f, 50, rnd(10, 16), 0xFF3A2A2A);
                shake = Math.max(shake, 1.5f);
                break;
            }
            case 364: {   // 루인 브레스
                float mx = mouthX(), my = mouthY();
                if (streamT % 2 == 0) { float d = rnd(0, 340); addFx(F_SPARK, mx + pface * cos(aimAng) * d, my + sin(aimAng) * d + rnd(-14, 14), pface * rnd(2, 6), rnd(-2, 2), 14, 0, 0xFF5AD8FF); }
                glowFxAt(mx, my);
                if (streamT == 1) { float ex = mx + pface * cos(aimAng) * 320; timer(ex, gyAt(ex), 0, streamDmg * 4, 18, 3, 2.2f); }
                shake = Math.max(shake, 2.5f);
                break;
            }
            case 171: case 371: {   // 히드라: 독 뱀을 연달아 쏜다
                if (streamT % 5 == 0) {
                    boolean red = streamSid == 371;
                    float hx2 = mouthX(), hy2 = mouthY() + (red ? 30 : 20);
                    float sp = rnd(6, 8), an = morphAim();
                    Atk a = pa(hx2, hy2, pface * sp * cos(an), sp * sin(an) + rnd(-1.2f, 1f), red ? 54 : 40, red ? 40 : 30, streamDmg, 48, 110, 17);
                    a.col = red ? 0xFFC8203A : 0xFFA040E0; a.pierce = true; a.tick = 14; a.p1 = red ? 1.5f : 1.05f;
                }
                break;
            }
            case 120: {   // 스노우 브레스
                for (int i = 0; i < 3; i++) addFx(F_SNOWJET, hx, hy + rnd(-3, 3), pface * rnd(6, 10), rnd(-1.5f, 1.5f), rnd(16, 24), rnd(3, 6), 0xFFFFFFFF);
                if (streamT % 2 == 0) addFx(F_PUFF, hx + pface * rnd(40, 140), hy + rnd(-16, 16), pface * 1.5f, 0, 26, rnd(8, 14), 0xFFEAF6FF);
                break;
            }
        }
    }

    // ================= 새 각성 (12종) =================
    private void awakenFx(int f, int k) {
        int c = ECOL[F_ELEM[f]];
        addFx(F_LINES, px, py - 40, 0, 0, 12, 110, c); addFx(F_FLARE, px, py - 40, 0, 0, 12, 70, c);
        for (int i = 0; i < 8; i++) addFx(F_SPARK, px + rnd(-20, 20), py - rnd(10, 70), rnd(-2, 2), rnd(-4, -1), 14, 0, i % 2 == 0 ? c : 0xFFFFFFFF);
    }
    private void awakenCast(int f, int k, int el, float dmg) {
        awakenFx(f, k);
        float tx = targetX(180), gy = gyAt(tx), hx = px + pface * 28, hy = py - 38;
        switch (f) {
            case 2:  // 폭탄: 주변에 연쇄 소형 폭발
                for (int i = 0; i < 4; i++) timer(tx + rnd(-90, 90), gy - rnd(10, 60), 8 + i * 7, dmg / 4f, 8, 1, 0.8f); break;
            case 5:  // 얼음: 빙결 가시 줄
                for (int i = 0; i < 5; i++) spike(px + pface * (60 + i * 50), 4 + i * 3, dmg / 3f, 2, 1.2f + i * 0.08f); break;
            case 7: { // 마그마: 용암 웅덩이 / C는 마그마 이럽션(땅에서 솟는 용암 돔)
                Atk p = zone(tx, gy - 8, 140, 26, dmg / 5f, 41, 220, 18, 7); p.p2 = 120;
                if (k == 2) for (int i = 0; i < 3; i++) { float dx = tx + (i - 1) * 110; Atk d = shZone(dx, gyAt(dx) - 40, 150, 80, dmg / 3f, 43, 1.1f - Math.abs(i - 1) * 0.25f, 70, 14, 7); d.delay = i * 6; d.kby = -7; }
                break; }
            case 8: { // 번개: 가까운 적 셋에게 연쇄 번개
                int n = 0;
                for (Enemy e : enemies) { if (e.dead || Math.abs(e.x - px) > 420 || n >= 3) continue; bolt(px, py - 60, e.x, e.y - 40, 2); timer(e.x, e.y - 40, 4 + n * 4, dmg / 3f, 3, 1, 0.8f); n++; }
                flashT = 2; break; }
            case 12: { // 눈: 눈보라 장판(빙결)
                Atk a = zone(tx, gy - 40, 200, 90, dmg / 6f, 59, 150, 20, 14); a.col = 0xFFE8F4FF; a.stun = 30; break; }
            case 13: // 지진: 앞쪽 땅이 연달아 터진다
                for (int i = 0; i < 4; i++) timer(px + pface * (90 + i * 80), gyAt(px + pface * (90 + i * 80)) - 10, 6 + i * 5, dmg / 3f, 15, 1, 1.1f);
                shake = Math.max(shake, 14); break;
            case 17: { // 독: 독 늪
                Atk p = zone(tx, gy - 8, 160, 26, dmg / 6f, 66, 220, 18, 17); p.p2 = 120; break; }
            case 22: // 러브: 추적 하트
                for (int i = 0; i < 3; i++) { Atk a = sh(hx, hy - 10, pface * rnd(5, 8), rnd(-3, -1), 24, 22, dmg / 4f, 4, 0.9f, 90, 21); a.home = true; a.delay = 6 + i * 4; a.stun = 50; } break;
            case 28: { // 부처: 하늘에서 황금 손바닥
                Atk a = sh(tx, py - 420, 0, 18, 110, 130, dmg / 2f, 11, 2.4f, 60, 25); a.rot = 1.57f; a.land = 3; a.pierce = true; break; }
            case 29: { // 컨트롤: 룸 전개 + 절단
                if (roomT <= 0) { Atk r = shZone(px, py - 60, 380, 220, 0, 12, 1, 150, 99, 26); r.follow = true; r.ox = 0; r.oy = -60; roomT = 150; }
                Atk h = hitbox(120, -40, 240, 90, dmg / 3f, 1); h.stun = 30; Fx s1 = addSlash(px + pface * 120, py - 40, 0.1f, 160, ECOL[26]); s1.face = pface; break; }
            case 39: // 도우: 도우 주먹 연타
                for (int i = 0; i < 4; i++) { Atk a = sh(hx, hy + rnd(-20, 20), pface * 15, 0, 34, 28, dmg / 5f, 26, 0.9f, 24, 30); a.delay = 4 + i * 4; } break;
            case 42: // 피닉스: 푸른 불꽃탄 + 소량 회복
                for (int i = 0; i < 3; i++) { Atk a = sh(hx, hy + (i - 1) * 16, pface * 12, (i - 1) * 0.8f, 40, 30, dmg / 4f, 32, 1.1f, 60, 33); a.delay = i * 3; }
                php = Math.min(maxHp(), php + maxHp() * 0.04f); break;
        }
    }

    // ================= 새 열매 (19~45) =================
    /** 받침 있으면 "으로", 없거나 ㄹ받침이면 "로" */
    private static String ro(String w) { char ch = w.charAt(w.length() - 1); if (ch < 0xAC00 || ch > 0xD7A3) return w + "(으)로"; int jong = (ch - 0xAC00) % 28; return w + (jong == 0 || jong == 8 ? "로" : "으로"); }
    private void glowFx2(float x, float y, int c) { addFx(F_FLARE, x, y, 0, 0, 14, 90, c); }
    /** 모양 투사체 (kind 90): shape = a.p2 */
    private Atk sh(float x, float y, float vx, float vy, float w, float h, float dmg, int shape, float size, int life, int el) {
        Atk a = pa(x, y, vx, vy, w, h, dmg, 90, life, el); a.p2 = shape; a.p1 = size; a.face = pface; return a;
    }
    private Atk shZone(float x, float y, float w, float h, float dmg, int shape, float size, int life, int tick, int el) {
        Atk a = zone(x, y, w, h, dmg, 90, life, tick, el); a.p2 = shape; a.p1 = size; return a;
    }
    private void ringBurst(float x, float y, int c, float sz) {
        addFx(F_LINES, x, y, 0, 0, 12, 110 * sz, c); addFx(F_FLARE, x, y, 0, 0, 12, 70 * sz, c);
        for (int i = 0; i < 6 * sz; i++) { float an = rnd(0, 6.28f), v = rnd(2, 5) * Math.min(sz, 1.5f); addFx(F_SPARK, x, y, cos(an) * v, sin(an) * v, rnd(8, 13), 0, i % 2 == 0 ? c : 0xFFFFFFFF); }
        shake = Math.max(shake, 5 + 3 * sz);
    }
    private void newFruitCast(int sid, int el, float dmg) {
        boolean m = sid >= 6000;
        int f = (sid % 1000) / 10, k = sid % 10;
        float hx = m ? mouthX() : px + pface * 28, hy = m ? mouthY() : py - 38, gy = gyAt(px);
        int ec = ECOL[el];
        if (m) { beastCast(f, k, el, dmg, hx, hy); return; }
        switch (f * 10 + k) {
            // ----- 스파이크 -----
            case 190: for (int i = 0; i < 3; i++) { Atk a = sh(hx, hy + (i - 1) * 8, pface * 14, (i - 1) * 0.6f, 30, 14, dmg / 1.6f, 0, 1, 60, el); a.delay = i * 3; } break;
            case 191: for (int i = 0; i < 8; i++) spike(px + pface * (50 + i * 40), i * 3, dmg, el, 1.1f + i * 0.05f); break;
            case 192: for (int i = 0; i < 14; i++) { float an = i / 14f * 6.28f; sh(px, py - 40, cos(an) * 11, sin(an) * 11, 26, 26, dmg / 3f, 0, 1.2f, 30, el).rot = an; } ringBurst(px, py - 40, ec, 1); break;
            case 193: { float tx = targetX(160); for (int i = 0; i < 16; i++) { Atk a = sh(tx + rnd(-140, 140), py - 360 - i * 18, 0, 13, 22, 40, dmg / 4f, 0, 1.4f, 60, el); a.rot = 1.57f; a.land = 1; } break; }
            // ----- 배리어 -----
            case 200: { Atk h = hitbox(40, -36, 70, 60, dmg, 1); h.kbx = pface * 10; h.stun = 30; shZone(px + pface * 46, py - 40, 50, 70, 0, 1, 0.8f, 14, 99, el); ringBurst(px + pface * 46, py - 40, ec, 0.6f); break; }
            case 201: { Atk a = shZone(px + pface * 90, py - 60, 40, 120, dmg, 1, 1.4f, 160, 14, el); a.kbx = pface * 6; a.stun = 30; break; }
            case 202: { Atk a = sh(hx, hy, pface * 7, 0, 46, 46, dmg, 2, 1.2f, 90, el); a.pierce = true; a.tick = 12; break; }
            case 203: { Atk a = shZone(px, py - 50, 220, 160, dmg / 3f, 3, 1.6f, 120, 18, el); a.follow = true; a.ox = 0; a.oy = -50; a.kbx = 0; barrierT = 120; ringBurst(px, py - 50, ec, 1.4f); break; }
            // ----- 기린 (인간형) -----
            case 210: { Atk h = hitbox(46, -20, 80, 50, dmg, 1); h.kbx = pface * 12; h.kby = -6; h.stun = 30; ringBurst(px + pface * 50, py - 24, 0xFFE8B860, 0.6f); break; }
            case 211: { Atk h = hitbox(80, -60, 160, 60, dmg, 1); h.kbx = pface * 10; for (int i = 0; i < 3; i++) { Fx s1 = addSlash(px + pface * (40 + i * 40), py - 60, 0.2f, 70, 0xFFE8B860); s1.face = pface; } break; }
            case 212: boomBig(px + pface * 40, gy - 6, 0, dmg, 1.3f); for (int i = 0; i < 5; i++) addFx(F_DEBRIS, px + pface * 40, gy - 4, rnd(-6, 6), rnd(-9, -3), 50, 5, 0xFF8A5A2A); break;
            // ----- 러브 -----
            case 220: { Atk a = sh(hx, hy, pface * 9, 0, 34, 30, dmg, 4, 1.3f, 80, el); a.home = true; break; }
            case 221: for (int i = 0; i < 10; i++) { Atk a = sh(hx, hy - 10, pface * rnd(5, 9), rnd(-6, -2), 22, 20, dmg / 3f, 4, 0.8f, 80, el); a.grav = 0.18f; a.delay = i * 2; } break;
            case 222: { Atk a = sh(hx, hy, pface * 16, 0, 60, 16, dmg, 5, 1.2f, 50, el); a.pierce = true; a.stun = 90; break; }
            case 223: { shZone(px, py - 40, 300, 140, dmg / 4f, 4, 3.2f, 70, 12, el).stun = 60; ringBurst(px, py - 40, ec, 1.8f); for (int i = 0; i < 20; i++) addFx(F_PUFF, px + rnd(-150, 150), py - rnd(0, 120), 0, -1, 40, 10, 0xFFFFB8DC); break; }
            // ----- 섀도 -----
            case 230: for (int i = 0; i < 6; i++) { Atk a = sh(hx, hy + rnd(-20, 20), pface * rnd(7, 10), rnd(-2, 2), 24, 18, dmg / 2f, 6, 1, 90, el); a.home = true; a.delay = i * 3; } break;
            case 231: { float tx = targetX(150); shZone(tx, gyAt(tx) - 10, 220, 30, dmg / 4f, 7, 2.2f, 150, 15, el).stun = 30; pullEnemies(tx, 260, 4); break; }
            case 232: startDash(dmg, el, 14, 14, 60); for (int i = 0; i < 6; i++) ghost(); break;
            case 233: { float tx = targetX(180); for (int i = 0; i < 24; i++) { Atk a = sh(tx + rnd(-60, 60) - pface * 400, py - 60 + rnd(-60, 30), pface * rnd(9, 13), 0, 20, 16, dmg / 6f, 6, 0.9f, 80, el); a.delay = i * 2; } break; }
            // ----- 실 -----
            case 240: { Atk h = hitbox(90, -40, 200, 80, dmg, 1); h.stun = 40; for (int i = 0; i < 5; i++) { Fx s1 = addSlash(px + pface * (60 + i * 30), py - 40 + rnd(-30, 30), rnd(-1, 1), 120, 0xFFFFFFFF); s1.face = pface; } break; }
            case 241: for (int i = 0; i < 5; i++) { Atk a = sh(hx, hy, pface * 16, (i - 2) * 1.4f, 70, 6, dmg / 2f, 8, 1, 30, el); a.pierce = true; a.delay = i * 2; } break;
            case 242: { Atk a = shZone(px, py - 120, 520, 260, dmg / 5f, 9, 1, 200, 18, el); a.stun = 50; pullEnemies(px, 300, 3); ringBurst(px, py - 80, 0xFFFFFFFF, 1.2f); break; }
            case 243: { float tx = targetX(150); for (int i = 0; i < 16; i++) { Atk a = sh(tx + rnd(-160, 160), py - 380, 0, 16, 6, 70, dmg / 4f, 8, 1, 50, el); a.rot = 1.57f; a.delay = i * 2; a.pierce = true; } break; }
            // ----- 염력 -----
            case 250: { Atk a = sh(hx, hy, pface * 8, 0, 40, 40, dmg, 10, 1.2f, 90, el); a.home = true; a.pierce = true; a.tick = 14; break; }
            case 251: { float tx = targetX(200); pullEnemies(tx, 400, 9); shZone(tx, py - 50, 160, 120, dmg / 3f, 10, 2.6f, 50, 10, el); break; }
            case 252: { float tx = targetX(180); Atk a = pa(px, py - 200, pface * 0.1f + (tx - px) / 40f, 3, 80, 80, dmg, 50, 80, el); a.grav = 0.25f; a.land = 3; a.p1 = 1.6f; addFx(F_RING, px, py - 200, 0, 0, 20, 80, ec); break; }
            case 253: { ringBurst(px, py - 40, ec, 2); Atk h = hitbox(0, -40, 380, 220, dmg, 1); h.kbx = pface * 12; h.kby = -8; h.stun = 40; for (Enemy e : enemies) if (!e.dead && Math.abs(e.x - px) < 200) e.vy = -9; impactT = 10; impactC = ec; break; }
            // ----- 늑대 (인간형) -----
            case 260: for (int i = 0; i < 3; i++) { Atk h = hitbox(40 + i * 10, -36, 70, 60, dmg / 2f, 1); Fx s1 = addSlash(px + pface * 40, py - 46 + i * 10, 0.6f, 60, 0xFFD8D8DC); s1.face = pface; } break;
            case 261: startDash(dmg, el, 15, 16, 60); break;
            case 262: { ringBurst(px, py - 50, 0xFFD8D8DC, 1.3f); Atk h = hitbox(0, -40, 300, 120, dmg, 1); h.stun = 60; break; }
            // ----- 브라키오 (인간형) -----
            case 270: boomBig(px, gy - 6, 0, dmg, 1.4f); break;
            case 271: { Atk h = hitbox(100, -30, 200, 60, dmg, 1); h.kbx = pface * 14; h.kby = -6; Fx s1 = addSlash(px + pface * 90, py - 30, 0.1f, 160, 0xFF6A8A5A); s1.face = pface; break; }
            case 272: for (int i = 0; i < 6; i++) timer(px + pface * (80 + i * 70), gyAt(px + pface * (80 + i * 70)), 6 + i * 6, dmg / 2f, 0, 1, 1.1f); shake = 14; break;
            // ----- 부처 (인간형) -----
            case 280: { Atk a = sh(hx, hy, pface * 9, 0, 80, 90, dmg, 11, 1.5f, 40, el); a.pierce = true; a.kbx = pface * 14; break; }
            case 281: { ringBurst(px, py - 40, 0xFFFFD86A, 2); Atk h = hitbox(0, -40, 360, 160, dmg, 1); h.kbx = pface * 14; h.kby = -6; break; }
            case 282: { float tx = targetX(180); Atk a = sh(tx, py - 420, 0, 18, 140, 160, dmg, 11, 3, 60, el); a.rot = 1.57f; a.land = 3; a.pierce = true; break; }
            // ----- 컨트롤 (룸) -----
            case 290: { Atk a = shZone(px, py - 60, 420, 240, dmg / 5f, 12, 1, 240, 24, el); a.follow = true; a.ox = 0; a.oy = -60; roomT = 240; ringBurst(px, py - 60, ec, 1.5f); break; }
            case 291: { Atk h = hitbox(90, -40, 200, 90, dmg * (roomT > 0 ? 1.4f : 1), 1); h.stun = 40; for (int i = 0; i < 3; i++) { Fx s1 = addSlash(px + pface * (70 + i * 40), py - 40, -0.3f + i * 0.3f, 130, ec); s1.face = pface; } break; }
            case 292: { Enemy e = nearE(roomT > 0 ? 420 : 260); if (e != null) { float ox = px; teleportTo(e.x - pface * 40); e.x = ox; e.stun = 40; ringBurst(px, py - 40, ec, 0.8f); addFx(F_RING, ox, py - 40, 0, 0, 14, 60, ec); } break; }
            case 293: beamAt(hx, hy, 320, 30, dmg * (roomT > 0 ? 1.4f : 1), el, 14); break;
            case 294: { Enemy e = nearE(300); float tx = e != null ? e.x : px + pface * 80; timer(tx, py - 40, 6, dmg, 3, 2, 1.4f); bolt(px + pface * 20, py - 40, tx, py - 40, 2); flashT = 3; break; }
            // ----- 표범 (인간형) -----
            case 300: for (int i = 0; i < 4; i++) { hitbox(40, -36, 70, 60, dmg / 3f, 1); Fx s1 = addSlash(px + pface * 44, py - 40 + rnd(-10, 10), rnd(-1, 1), 56, 0xFFE8B040); s1.face = pface; } break;
            case 301: startDash(dmg, el, 18, 12, 60); break;
            case 302: rapidT = 40; rapidDmg = dmg; rapidElem = el; break;
            // ----- 매머드 (인간형) -----
            case 310: { Atk h = hitbox(60, -40, 140, 80, dmg, 1); h.kbx = pface * 14; h.kby = -6; ringBurst(px + pface * 60, py - 40, 0xFFF4EEDC, 0.8f); break; }
            case 311: startDash(dmg, el, 13, 18, 70); break;
            case 312: for (int i = -2; i <= 2; i++) timer(px + i * 90, gyAt(px + i * 90), 4 + Math.abs(i) * 6, dmg / 2f, 0, 1, 1.2f); shake = 16; break;
            // ----- 발바닥 -----
            case 320: { Atk a = sh(hx, hy, pface * 12, 0, 40, 40, dmg, 13, 1, 60, el); a.pierce = true; break; }
            case 321: { Atk a = sh(hx, hy, pface * 18, 0, 70, 80, dmg, 13, 2, 40, el); a.pierce = true; addFx(F_RING, hx, hy, 0, 0, 14, 60, ec); break; }
            case 322: { Atk a = sh(hx + pface * 30, hy, pface * 3, 0, 110, 110, dmg, 14, 2.4f, 80, el); a.pierce = true; a.tick = 12; impactT = 8; impactC = ec; break; }
            case 323: { float ox = px; teleportTo(px + pface * 320); Fx t1 = addFx(F_BEAM, ox, py - 40, 0, 0, 12, 14, ec); t1.x2 = px; t1.y2 = py - 40; Atk h = hitbox(0, -40, 80, 80, dmg, 1); h.kby = -8; break; }
            // ----- 고무 -----
            case 330: { Atk a = sh(hx, hy, pface * 20, 0, 40, 30, dmg, 15, 1, 16, el); a.kbx = pface * 12; break; }
            case 331: rapidT = 48; rapidDmg = dmg; rapidElem = 0; for (int i = 0; i < 8; i++) { Atk a = sh(hx, hy + rnd(-20, 20), pface * 20, 0, 26, 20, dmg / 8f, 15, 0.7f, 12, el); a.delay = i * 5; } break;
            case 332: { Atk a = sh(hx, hy, pface * 18, 0, 70, 60, dmg, 15, 1.6f, 20, el); a.kbx = pface * 18; a.kby = -6; a.pierce = true; addFx(F_RING, hx, hy, 0, 0, 14, 70, 0xFFFFFFFF); break; }
            case 333: { Atk a = sh(hx, hy, pface * 14, 0, 140, 130, dmg, 15, 3.4f, 30, el); a.kbx = pface * 20; a.kby = -8; a.pierce = true; impactT = 10; impactC = 0xFFFFE0C0; break; }
            // ----- 스피노 (인간형) -----
            case 340: for (int i = 0; i < 3; i++) { hitbox(40, -36, 70, 60, dmg / 2f, 1); Fx s1 = addSlash(px + pface * 44, py - 44 + i * 10, 0.5f, 60, 0xFF4A6A6A); s1.face = pface; } break;
            case 341: { Atk a = pa(hx, hy, pface * 10, 0, 50, 40, dmg, 9, 60, 11); a.pierce = true; break; }
            case 342: spinT = 30; { Atk h = hitbox(0, -30, 160, 70, dmg, 1); h.kbx = pface * 12; } break;
            // ----- 골드 -----
            case 350: for (int i = 0; i < 5; i++) { Atk a = sh(hx, hy, pface * rnd(9, 13), rnd(-3, 1), 20, 20, dmg / 3f, 16, 1, 70, el); a.grav = 0.12f; a.delay = i * 3; } break;
            case 351: for (int i = 0; i < 5; i++) { Atk a = shZone(px + pface * (70 + i * 55), gy - 60, 34, 120, dmg / 2f, 17, 1, 40, 99, el); a.delay = i * 4; a.kby = -8; } break;
            case 352: for (int i = 0; i < 3; i++) { Atk a = sh(hx, hy + (i - 1) * 14, pface * 15, 0, 70, 14, dmg / 2f, 18, 1, 40, el); a.pierce = true; a.delay = i * 4; } break;
            case 353: { float tx = targetX(160); for (int i = 0; i < 20; i++) { Atk a = sh(tx + rnd(-170, 170), py - 360 - i * 14, rnd(-1, 1), 12, 24, 24, dmg / 5f, 16, 1.3f, 70, el); a.land = 1; } break; }
            case 354: { Enemy e = nearE(300); float tx = e != null ? e.x : px + pface * 120; Atk a = shZone(tx, gyAt(tx) - 60, 120, 130, dmg / 3f, 19, 1, 120, 20, el); a.stun = 120; ringBurst(tx, gyAt(tx) - 60, ec, 1.3f); break; }
            // ----- 자석 -----
            case 360: { Atk a = sh(hx, hy, pface * 12, 0, 30, 30, dmg, 20, 1.2f, 60, el); a.home = true; break; }
            case 361: { float tx = targetX(220); pullEnemies(px, 420, 10); shZone(px + pface * 40, py - 40, 120, 100, dmg / 3f, 21, 1.6f, 40, 10, el); break; }
            case 362: { for (int i = 0; i < 18; i++) { float an = rnd(0, 6.28f); Atk a = sh(px + cos(an) * 160, py - 60 + sin(an) * 90, -cos(an) * 6, -sin(an) * 4, 26, 26, dmg / 5f, 22, 1, 50, el); a.rot = an; a.delay = i; } ringBurst(px, py - 50, ec, 1); break; }
            case 363: { ringBurst(px, py - 40, ec, 2.2f); Atk h = hitbox(0, -40, 400, 200, dmg, 1); h.kbx = pface * 16; h.kby = -8; for (Enemy e : enemies) if (!e.dead && Math.abs(e.x - px) < 220) e.vx = Math.signum(e.x - px) * 12; impactT = 10; impactC = ec; break; }
            case 364: beamAt(hx, hy, 700, 34, dmg, el, 10); flashT = 2; for (int i = 0; i < 20; i++) addFx(F_SPARK, hx + pface * rnd(0, 600), hy + rnd(-10, 10), 0, rnd(-2, 2), 16, 0, 0xFF6AA0FF); break;
            // ----- 영혼 -----
            case 370: for (int i = 0; i < 5; i++) { Atk a = sh(hx, hy + rnd(-20, 20), pface * rnd(6, 9), rnd(-2, 2), 24, 24, dmg / 2.4f, 23, 1, 100, el); a.home = true; a.delay = i * 4; } break;
            case 371: { float tx = targetX(150); pullEnemies(tx, 300, 6); Atk a = shZone(tx, py - 50, 200, 120, dmg / 4f, 23, 3, 90, 12, el); a.stun = 30; php = Math.min(maxHp(), php + maxHp() * 0.06f); break; }
            case 372: { float tx = targetX(160); shZone(tx, py - 260, 180, 60, 0, 24, 1, 120, 99, el); for (int i = 0; i < 6; i++) timer(tx + rnd(-90, 90), gyAt(tx), 10 + i * 12, dmg / 3f, 3, 2, 1.2f); break; }
            case 373: { Atk a = sh(px, py - 200, pface * 2, 2, 120, 120, dmg, 25, 2.4f, 80, 1); a.home = true; a.land = 1; a.pierce = true; a.tick = 10; ringBurst(px, py - 200, 0xFFFF8A2A, 1.2f); break; }
            // ----- 도우 -----
            case 390: { Atk a = sh(hx, hy, pface * 15, 0, 50, 40, dmg, 26, 1.2f, 24, el); a.kbx = pface * 12; break; }
            case 391: rapidT = 50; rapidDmg = dmg; rapidElem = el; for (int i = 0; i < 10; i++) { Atk a = sh(hx, hy + rnd(-24, 24), pface * 18, 0, 30, 24, dmg / 10f, 26, 0.7f, 14, el); a.delay = i * 5; } break;
            case 392: for (int i = 0; i < 6; i++) { Atk a = shZone(px + pface * (60 + i * 50), gy - 50, 40, 100, dmg / 2f, 27, 1, 40, 99, el); a.delay = i * 3; a.kby = -9; } break;
            case 393: { float tx = targetX(170); for (int i = 0; i < 10; i++) { Atk a = sh(tx + rnd(-130, 130), py - 380 - i * 20, 0, 13, 40, 40, dmg / 3f, 26, 1.4f, 70, el); a.rot = 1.57f; a.land = 1; } break; }
            case 394: { Atk a = sh(hx, hy, pface * 13, 0, 150, 120, dmg, 26, 3.4f, 40, el); a.pierce = true; a.kbx = pface * 18; impactT = 10; impactC = ec; break; }
            // ----- 게이트 -----
            case 400: { Atk a = sh(hx, hy, pface * 8, 0, 50, 70, dmg, 28, 1.2f, 80, el); a.pierce = true; a.tick = 12; break; }
            case 401: { float ox = px; addFx(F_RING, ox, py - 40, 0, 0, 20, 60, ec); teleportTo(targetX(240) - pface * 50); shZone(px, py - 40, 60, 90, dmg, 28, 1.4f, 20, 99, el); addFx(F_RING, px, py - 40, 0, 0, 20, 80, ec); break; }
            case 402: { float tx = targetX(170); shZone(tx, py - 260, 160, 60, 0, 28, 2, 60, 99, el); for (int i = 0; i < 8; i++) { Atk a = pa(tx + rnd(-60, 60), py - 260, rnd(-1, 1), 10, 40, 40, dmg / 4f, 50, 60, el); a.land = 1; a.delay = 10 + i * 4; } break; }
            case 403: { float tx = targetX(170); Atk a = shZone(tx, py - 60, 280, 200, dmg / 4f, 29, 2.6f, 90, 12, el); a.stun = 40; pullEnemies(tx, 300, 6); impactT = 12; impactC = ec; break; }
            case 404: beamAt(hx, hy, 640, 80, dmg, el, 18); shZone(hx, hy, 60, 100, 0, 28, 1.6f, 18, 99, el); break;
            // ----- 멜로디 -----
            case 410: for (int i = 0; i < 6; i++) { Atk a = sh(hx, hy + rnd(-16, 16), pface * rnd(8, 11), rnd(-1.5f, 1.5f), 24, 24, dmg / 3f, 30, 1, 80, el); a.delay = i * 3; } break;
            case 411: for (int i = 0; i < 3; i++) { Atk a = sh(hx, hy, pface * 10, 0, 40, 110, dmg / 2f, 31, 1 + i * 0.3f, 50, el); a.pierce = true; a.delay = i * 6; } break;
            case 412: { Atk a = shZone(px, py - 50, 340, 160, dmg / 5f, 30, 3, 150, 20, el); a.stun = 70; a.follow = true; a.ox = 0; a.oy = -50; break; }
            case 413: { ringBurst(px, py - 40, ec, 2.4f); Atk h = hitbox(0, -40, 420, 220, dmg, 1); h.kby = -8; h.stun = 40; impactT = 12; impactC = ec; break; }
            // ----- 데몬 (인간형) -----
            case 380: { Atk a = sh(hx, hy, pface * 10, 0, 40, 40, dmg, 25, 0.9f, 70, 1); a.pierce = true; a.tick = 14; break; }
            case 381: for (int i = 0; i < 4; i++) { Atk a = shZone(px + pface * (70 + i * 60), gy - 70, 40, 140, dmg / 2f, 42, 1, 40, 99, 1); a.delay = i * 4; a.kby = -8; } break;
            case 382: { ringBurst(px, py - 50, 0xFFFF5A1A, 1.8f); Atk h = hitbox(0, -40, 360, 160, dmg, 1); h.stun = 50; h.kby = -6; impactT = 10; impactC = 0xFFFF5A1A; break; }
            // ----- 피닉스 (인간형) -----
            case 420: { Atk a = sh(hx, hy, pface * 11, 0, 46, 36, dmg, 32, 1.3f, 70, el); a.pierce = true; a.tick = 14; break; }
            case 422: startDash(dmg, el, 16, 16, 70); for (int i = 0; i < 20; i++) addFx(F_SPARK, px, py - 40, rnd(-6, 6), rnd(-6, 6), 20, 0, ec); break;
            // ----- 토이 -----
            case 430: for (int i = 0; i < 4; i++) { Atk a = sh(px + pface * (30 + i * 20), gy - 20, pface * 3.5f, 0, 30, 40, dmg / 2f, 33, 1, 120, el); a.delay = i * 6; a.pierce = true; a.tick = 18; } break;
            case 431: for (int i = 0; i < 3; i++) { Atk a = sh(hx, hy + (i - 1) * 20, pface * 13, 0, 40, 40, dmg / 2f, 34, 1, 50, el); a.pierce = true; a.delay = i * 3; } break;
            case 432: { float tx = targetX(170); for (int i = 0; i < 12; i++) { Atk a = sh(tx + rnd(-150, 150), py - 360 - i * 16, 0, 12, 30, 30, dmg / 4f, 35, 1.2f, 70, el); a.land = 1; } break; }
            case 433: { ringBurst(px, py - 40, ec, 2); Atk h = hitbox(0, -40, 380, 200, dmg, 1); h.stun = 90; for (Enemy e : enemies) if (!e.dead && Math.abs(e.x - px) < 200) { addFx(F_RING, e.x, e.y - 40, 0, 0, 16, 40, ec); for (int i = 0; i < 6; i++) addFx(F_PUFF, e.x, e.y - 40, rnd(-3, 3), rnd(-3, 1), 26, 8, 0xFFFFE04A); } impactT = 10; impactC = ec; break; }
            // ----- 나무 -----
            case 440: for (int i = 0; i < 6; i++) { Atk a = shZone(px + pface * (50 + i * 42), gy - 30, 34, 70, dmg / 2f, 36, 1 + i * 0.1f, 30, 99, el); a.delay = i * 3; a.kby = -7; } break;
            case 441: for (int i = 0; i < 3; i++) { Atk a = shZone(px + pface * (80 + i * 90), gy - 80, 50, 160, dmg / 2f, 37, 1.2f, 60, 99, el); a.delay = i * 5; a.kby = -9; } break;
            case 442: { float tx = targetX(150); Atk a = shZone(tx, gyAt(tx) - 40, 240, 80, dmg / 4f, 38, 1.8f, 160, 16, el); a.stun = 60; pullEnemies(tx, 300, 4); break; }
            case 443: { float tx = targetX(150); Atk a = shZone(tx, gyAt(tx) - 160, 240, 320, dmg / 3f, 39, 2.4f, 120, 14, el); a.kby = -10; impactT = 12; impactC = ec; shake = 16; break; }
            // ----- 프테라노돈 (인간형) -----
            case 450: for (int i = 0; i < 3; i++) { Atk a = sh(hx, hy + (i - 1) * 16, pface * 16, (i - 1) * 0.8f, 60, 20, dmg / 2f, 40, 1, 40, el); a.pierce = true; a.delay = i * 2; } break;
            case 451: startDash(dmg, el, 20, 12, 60); break;
            case 452: { float tx = targetX(150); Atk a = pa(tx, gyAt(tx) - 80, 0, 0, 160, 200, dmg / 5f, 49, 130, el); a.col = 0xFFD8F4FF; a.p1 = 1.4f; a.pierce = true; a.tick = 10; pullEnemies(tx, 300, 5); break; }
            default: break;
        }
    }
    /** 변신 상태 스킬 (새 동물계) */
    private void beastCast(int f, int k, int el, float dmg, float hx, float hy) {
        int bc = BEAST_C2[zIdx(f)];
        switch (k) {
            case 0: {
                if (f == 38) { Atk a = sh(hx, hy, pface * 10, 0, 60, 60, dmg, 25, 1.6f, 70, 1); a.pierce = true; a.tick = 12; break; }
                if (f == 45) { for (int i = 0; i < 4; i++) { Atk a = sh(hx, hy + (i - 2) * 14, pface * 18, 0, 80, 24, dmg / 2f, 40, 1.4f, 40, el); a.pierce = true; a.delay = i * 2; } break; }
                if (f == 42) { for (int i = 0; i < 8; i++) { Atk a = sh(hx, hy, pface * rnd(10, 14), rnd(-3, 3), 30, 14, dmg / 4f, 41, 1, 50, el); a.delay = i * 2; } break; }
                if (f == 28) { Atk a = sh(hx, hy, pface * 10, 0, 140, 160, dmg, 11, 3, 40, el); a.pierce = true; a.kbx = pface * 18; break; }
                Atk h = hitbox(Math.abs(hx - px), (hy - py) / 2, 140, Math.abs(hy - py) + 60, dmg, 1); h.kbx = pface * 10; h.kby = -5; biteT = 14;
                for (int i = 0; i < 4; i++) { Fx s1 = addSlash(hx, hy + i * 14, rnd(-0.8f, 0.8f), 80, i % 2 == 0 ? bc : 0xFFFFFFFF); s1.face = pface; }
                ringBurst(hx + pface * 30, hy + 20, bc, 0.8f); break;
            }
            case 1: {
                if (f == 38) { for (int i = 0; i < 5; i++) { Atk a = shZone(px + pface * (80 + i * 70), gyAt(px) - 100, 60, 200, dmg / 2f, 42, 1.4f, 40, 99, 1); a.delay = i * 4; a.kby = -8; } break; }
                if (f == 34) { Atk a = pa(hx, hy, pface * 12, 0, 90, 70, dmg, 9, 70, 11); a.pierce = true; a.p1 = 2; break; }
                if (f == 21 || f == 27) { Atk h = hitbox(160, -60, 320, 100, dmg, 1); h.kbx = pface * 16; h.kby = -6; for (int i = 0; i < 3; i++) { Fx s1 = addSlash(px + pface * (80 + i * 70), py - 60, 0.15f, 200, bc); s1.face = pface; } break; }
                startDash(dmg, el, f == 45 ? 22 : f == 30 ? 22 : 16, 18, 110); if (f == 45 || f == 42) { pvy = 10; diveT = 20; } break;
            }
            case 2: {
                if (f == 30) { rapidT = 50; rapidDmg = dmg; rapidElem = el; break; }
                if (f == 34) { spinT = 40; Atk h = hitbox(0, -40, 260, 110, dmg, 1); h.kbx = pface * 14; break; }
                if (f == 27 || f == 31 || f == 21) { for (int i = -2; i <= 2; i++) timer(px + i * 110, gyAt(px + i * 110), 4 + Math.abs(i) * 6, dmg / 2f, 0, 1, 1.6f); shake = 20; impactT = 10; impactC = bc; break; }
                if (f == 28) { float tx = targetX(160); Atk a = sh(tx, py - 460, 0, 20, 220, 240, dmg, 11, 4.4f, 60, el); a.rot = 1.57f; a.land = 3; a.pierce = true; impactT = 12; impactC = 0xFFFFD86A; break; }
                if (f == 45) { float tx = targetX(150); Atk a = pa(tx, gyAt(tx) - 100, 0, 0, 260, 240, dmg / 5f, 49, 150, el); a.col = 0xFFD8F4FF; a.p1 = 2; a.pierce = true; a.tick = 10; pullEnemies(tx, 400, 6); break; }
                if (f == 42) php = Math.min(maxHp(), php + maxHp() * 0.2f);
                ringBurst(px, py - 60, bc, 2.2f); Atk h = hitbox(0, -50, 420, 200, dmg, 1); h.stun = 50; h.kby = -6; impactT = 10; impactC = bc;

                break;
            }
        }
    }

    // ----- 동물계 변신 모습 -----
    // {형태 0 네발 1 날짐승 2 거대 인간 3 악마, 몸길이, 몸높이, 다리, 목길이, 목각도, 머리폭, 머리높이, 꼬리, 특징}
    // 특징: 1 기린 2 늑대 3 브라키오 5 표범 6 매머드 7 스피노 8 불사조 9 프테라
    private static final float[][] BEAST = {
            {0, 70, 34, 74, 96, 1.25f, 30, 14, 34, 1}, {0, 84, 32, 38, 24, 0.5f, 36, 20, 46, 2}, {0, 140, 62, 64, 140, 1.0f, 30, 16, 130, 3},
            {2, 0, 0, 0, 0, 0, 0, 0, 0, 4}, {0, 88, 30, 40, 18, 0.35f, 30, 20, 64, 5}, {0, 120, 74, 56, 16, 0.2f, 50, 44, 22, 6},
            {0, 130, 46, 52, 30, 0.35f, 62, 18, 120, 7}, {3, 0, 0, 0, 0, 0, 0, 0, 0, 0}, {1, 50, 24, 0, 0, 0, 30, 16, 60, 8}, {1, 50, 18, 0, 0, 0, 60, 12, 30, 9}};
    private static final int[] BEAST_C1 = {0xFFE8B860, 0xFF6A6A74, 0xFF6A8A5A, 0xFFE8B030, 0xFFE8B040, 0xFF7A4A2A, 0xFF3E5E62, 0xFF1E1420, 0xFF2A8AE8, 0xFF8A7A6A};
    private static final int[] BEAST_C2 = {0xFF8A5A2A, 0xFFD8D8DC, 0xFFB8C890, 0xFFFFE07A, 0xFF3A2A1A, 0xFFF4EEDC, 0xFFC86A3A, 0xFFFF6A1A, 0xFF7AE0FF, 0xFFD8A070};
    private float[] beastHead() {
        int z = zIdx(morph); if (z < 0) return new float[]{14, -62};
        float[] b = BEAST[z];
        if (b[0] == 1) return new float[]{b[1] * 0.5f + b[6] * 0.8f, -92};
        if (b[0] == 2) return new float[]{40, -150};
        if (b[0] == 3) return new float[]{26, -130};
        float ny = -(b[3] + b[2] * 0.6f);
        return new float[]{b[1] * 0.5f + cos(b[5]) * b[4] + b[6] * 0.5f, ny - sin(b[5]) * b[4]};
    }
    private void drawBeast(Canvas c, int kind, int a, float t) {
        int z = zIdx(kind); if (z < 0) return;
        float[] b = BEAST[z]; int c1 = BEAST_C1[z], c2 = BEAST_C2[z], ft = (int) b[9];
        int dark = lerpColor(c1, 0xFF000000, 0.35f);
        if (b[0] == 3) return;                     // 데몬은 독독 악마 그림을 다른 색으로 쓴다
        if (b[0] == 2) {                           // 대불: 거대한 황금 스틱맨 + 후광
            glowE(c, 0, -130, 120, 120, 0xFFFFD86A, 140);
            astroke(4); acol(0xFFFFE8A0, 200); c.drawCircle(4, -176, 44 + sin(t * 0.1f) * 3, ap);
            for (int i = 0; i < 12; i++) { float an = i * 0.52f + t * 0.01f; astroke(2); acol(0xFFFFE8A0, 140); c.drawLine(4 + cos(an) * 50, -176 + sin(an) * 50, 4 + cos(an) * 70, -176 + sin(an) * 70, ap); }
            drawStick(c, 0, 0, 2.6f, 1, 0xFFE0A020, pose, 0, 0, true, 0, a / 255f, 0, false);
            return;
        }
        if (b[0] == 1) {                           // 날짐승: 불사조 / 프테라노돈
            boolean phx = ft == 8;
            float bob = sin(t * 0.08f) * 4, flap = sin(t * (phx ? 0.18f : 0.14f)), by = -92 + bob, bl = b[1];
            if (phx) glowE(c, 0, by, 150, 80, 0xFF2A9AFF, 110);
            for (int w = 0; w < 2; w++) {          // 0 먼 날개 1 가까운 날개
                float sp = ft == 9 ? 150 : 120, wy = by - 4 - w * 2, tipX = -sp * 0.75f + w * 10, tipY = wy - 70 * flap - 6;
                path.reset(); path.moveTo(10, wy);
                path.quadTo(-sp * 0.25f, wy - 46 * flap - 26, tipX, tipY);
                int nf = 5;
                for (int i = 1; i <= nf; i++) {      // 뒷날개 가장자리: 깃털(불사조) 또는 막(프테라)
                    float u = i / (float) nf, ex = lerp(tipX, -bl * 0.3f, u), ey = lerp(tipY, wy + 10, u) + (phx ? 18 * sin(u * 3.14f) : 8 * sin(u * 3.14f));
                    if (phx) { path.lineTo(ex - 10, ey + 16 + sin(t * 0.3f + i) * 4); path.lineTo(ex, ey); }
                    else path.quadTo(ex + 6, ey - 10, ex, ey);
                }
                path.close();
                fill(); col(w == 0 ? dark : c1, a); c.drawPath(path, pt);
                if (phx) { afill(); acol(c2, w == 0 ? 50 : 120); c.drawPath(path, ap); if (w == 1 && tick % 2 == 0) addFx(F_SPARK, px + pface * (tipX + rnd(0, 60)), py + tipY + rnd(0, 40), 0, rnd(-1, 1), 16, 0, c2); }
                else { stroke(2); col(dark, a); c.drawLine(10, wy, tipX, tipY, pt); }
            }
            // 몸
            fill(); col(c1, a); c.drawOval(new RectF(-bl * 0.5f, by - b[2] * 0.5f, bl * 0.5f, by + b[2] * 0.5f), pt);
            if (phx) { col(c2, a); c.drawOval(new RectF(-bl * 0.3f, by - 2, bl * 0.4f, by + b[2] * 0.45f), pt); }
            // 꼬리
            if (phx) { for (int i = 0; i < 3; i++) { path.reset(); path.moveTo(-bl * 0.4f, by); path.quadTo(-bl * 0.9f, by + 10 + i * 8, -bl * 1.4f - i * 10, by + 30 + i * 14 + sin(t * 0.1f + i) * 6); path.quadTo(-bl * 0.9f, by + 6 + i * 6, -bl * 0.4f, by + 6); fill(); col(i == 1 ? 0xFFFFD84A : c1, a); c.drawPath(path, pt); } }
            else { stroke(4); col(c1, a); c.drawLine(-bl * 0.5f, by, -bl * 0.9f, by + 6, pt); }
            // 목·머리
            float hxx = bl * 0.5f, hyy = by - 12;
            stroke(8); col(c1, a); c.drawLine(bl * 0.3f, by - 4, hxx, hyy, pt);
            fill(); col(c1, a); c.drawOval(new RectF(hxx - 10, hyy - 9, hxx + 12, hyy + 7), pt);
            col(phx ? 0xFFFFD84A : c2, a); path.reset(); path.moveTo(hxx + 8, hyy - 4); path.lineTo(hxx + b[6] * 0.9f, hyy + (biteT > 0 ? -6 : 0)); path.lineTo(hxx + 8, hyy + 4); path.close(); c.drawPath(path, pt);
            if (!phx) { col(c1, a); path.reset(); path.moveTo(hxx - 4, hyy - 6); path.lineTo(hxx - 34, hyy - 22); path.lineTo(hxx + 2, hyy - 2); path.close(); c.drawPath(path, pt); }
            else { for (int i = 0; i < 3; i++) { path.reset(); path.moveTo(hxx - 2, hyy - 6); path.quadTo(hxx - 10 - i * 6, hyy - 24 - i * 4, hxx - 22 - i * 8, hyy - 20 - i * 6); path.lineTo(hxx, hyy - 2); path.close(); fill(); col(0xFFFFD84A, a); c.drawPath(path, pt); } }
            fill(); col(phx ? 0xFFFFFFFF : 0xFFFFE04A, a); c.drawCircle(hxx + 2, hyy - 3, 2.6f, pt);
            // 다리
            stroke(3); col(dark, a); c.drawLine(-4, by + 10, -10, by + 30, pt); c.drawLine(6, by + 10, 2, by + 30, pt);
            return;
        }
        // 네발짐승
        float walk = Math.abs(pvx) > 0.4f ? pWalk * 1.4f : 0, bob = Math.abs(sin(walk)) * 2;
        float L = b[1], Hh = b[2], leg = b[3], bodyY = -(leg + Hh * 0.5f) - bob;
        for (int pass = 0; pass < 2; pass++) {     // 먼 다리 → 몸 → 가까운 다리
            if (pass == 1) {
                // 꼬리
                stroke(ft == 3 ? 18 : ft == 7 ? 14 : 6); col(c1, a);
                path.reset(); path.moveTo(-L * 0.45f, bodyY - Hh * 0.1f);
                float tw = sin(t * 0.1f) * 8;
                path.quadTo(-L * 0.45f - b[8] * 0.5f, bodyY - (ft == 2 ? 20 : -6) + tw, -L * 0.45f - b[8], bodyY + (ft == 3 || ft == 7 ? 10 : -10) + tw); c.drawPath(path, pt);
                if (ft == 2) { fill(); col(c2, a); c.drawCircle(-L * 0.45f - b[8], bodyY - 10 + tw, 6, pt); }
                // 스피노 돛
                if (ft == 7) { path.reset(); path.moveTo(-L * 0.35f, bodyY - Hh * 0.4f); for (int i = 0; i <= 6; i++) { float u = i / 6f; path.lineTo(-L * 0.35f + u * L * 0.6f, bodyY - Hh * 0.4f - (i % 2 == 0 ? 44 : 30) * sin(u * 3.14f + 0.2f)); } path.lineTo(L * 0.25f, bodyY - Hh * 0.4f); path.close(); fill(); col(c2, a); c.drawPath(path, pt); stroke(1.5f); col(dark, a); for (int i = 1; i < 6; i++) { float u = i / 6f; c.drawLine(-L * 0.35f + u * L * 0.6f, bodyY - Hh * 0.4f, -L * 0.35f + u * L * 0.6f, bodyY - Hh * 0.4f - 36 * sin(u * 3.14f + 0.2f), pt); } }
                // 몸통
                fill(); col(c1, a); c.drawOval(new RectF(-L * 0.55f, bodyY - Hh * 0.5f, L * 0.55f, bodyY + Hh * 0.5f), pt);
                if (ft == 2 || ft == 3 || ft == 7) { col(c2, a); c.drawOval(new RectF(-L * 0.4f, bodyY, L * 0.45f, bodyY + Hh * 0.5f), pt); }
                if (ft == 6) { col(lerpColor(c1, 0xFF000000, 0.2f), a); for (int i = 0; i < 14; i++) { float xx = -L * 0.45f + i * L * 0.07f; c.drawRect(xx, bodyY + Hh * 0.2f, xx + 3, bodyY + Hh * 0.55f + (i % 3) * 3, pt); } }
                if (ft == 1 || ft == 5) { col(c2, a); for (int i = 0; i < 12; i++) { float xx = -L * 0.4f + (i * 37 % 80) / 80f * L * 0.8f, yy = bodyY - Hh * 0.3f + (i * 23 % 50) / 50f * Hh * 0.6f; if (ft == 1) c.drawRect(xx - 5, yy - 4, xx + 5, yy + 4, pt); else { stroke(2); col(c2, a); c.drawCircle(xx, yy, 3.5f, pt); fill(); } } }
                // 목 + 머리
                float nx0 = L * 0.4f, ny0 = bodyY - Hh * 0.2f, hx2 = L * 0.5f + cos(b[5]) * b[4], hy2 = bodyY - Hh * 0.1f - sin(b[5]) * b[4];
                stroke(ft == 3 ? 22 : ft == 1 ? 14 : 20); col(c1, a); c.drawLine(nx0, ny0, hx2, hy2, pt);
                if (ft == 1) { fill(); col(c2, a); for (int i = 1; i < 5; i++) { float u = i / 5f; c.drawRect(lerp(nx0, hx2, u) - 4, lerp(ny0, hy2, u) - 3, lerp(nx0, hx2, u) + 4, lerp(ny0, hy2, u) + 3, pt); } }
                if (ft == 2) { fill(); col(c2, a); c.drawOval(new RectF(nx0 - 10, ny0 - 18, hx2 + 6, hy2 + 22), pt); }
                float hw = b[6], hh = b[7];
                boolean open = biteT > 0;
                fill(); col(c1, a);
                c.drawOval(new RectF(hx2 - hw * 0.3f, hy2 - hh * 0.6f, hx2 + hw * 0.8f, hy2 + hh * 0.5f), pt);
                if (open && ft != 6) { col(0xFF8A1A1A, a); path.reset(); path.moveTo(hx2 + hw * 0.1f, hy2 + 2); path.lineTo(hx2 + hw * 0.85f, hy2 - 2); path.lineTo(hx2 + hw * 0.8f, hy2 + hh * 0.6f); path.close(); c.drawPath(path, pt); }
                fill(); col(0xFF111111, a); c.drawCircle(hx2 + hw * 0.2f, hy2 - hh * 0.2f, 2.6f, pt);
                if (ft == 2 || ft == 5) { col(c1, a); for (int s2 = 0; s2 < 2; s2++) { path.reset(); path.moveTo(hx2 - 4 + s2 * 6, hy2 - hh * 0.5f); path.lineTo(hx2 - 2 + s2 * 6, hy2 - hh * 0.5f - 12); path.lineTo(hx2 + 4 + s2 * 6, hy2 - hh * 0.5f); path.close(); c.drawPath(path, pt); } }
                if (ft == 1) { stroke(3); col(c2, a); c.drawLine(hx2, hy2 - hh * 0.5f, hx2 - 2, hy2 - hh * 0.5f - 12, pt); c.drawLine(hx2 + 6, hy2 - hh * 0.5f, hx2 + 6, hy2 - hh * 0.5f - 12, pt); fill(); c.drawCircle(hx2 - 2, hy2 - hh * 0.5f - 13, 3, pt); c.drawCircle(hx2 + 6, hy2 - hh * 0.5f - 13, 3, pt); }
                if (ft == 6) {   // 매머드: 상아 + 코
                    stroke(7); col(c1, a); path.reset(); path.moveTo(hx2 + hw * 0.6f, hy2); path.quadTo(hx2 + hw * 0.9f, hy2 + 40, hx2 + hw * 0.6f + sin(t * 0.1f) * 6, hy2 + 60 + (open ? -30 : 0)); c.drawPath(path, pt);
                    stroke(6); col(c2, a); path.reset(); path.moveTo(hx2 + hw * 0.4f, hy2 + hh * 0.3f); path.quadTo(hx2 + hw * 1.1f, hy2 + hh * 0.9f, hx2 + hw * 1.2f, hy2 - 4); c.drawPath(path, pt);
                    fill(); col(lerpColor(c1, 0xFF000000, 0.25f), a); c.drawOval(new RectF(hx2 - hw * 0.4f, hy2 - hh * 0.4f, hx2 + hw * 0.1f, hy2 + hh * 0.5f), pt);
                }
                if (ft == 7) { fill(); col(0xFFFFFFF0, a); for (int i = 0; i < 5; i++) { path.reset(); path.moveTo(hx2 + hw * 0.2f + i * 8, hy2 + 2); path.lineTo(hx2 + hw * 0.2f + i * 8 + 3, hy2 + 7); path.lineTo(hx2 + hw * 0.2f + i * 8 + 6, hy2 + 2); path.close(); c.drawPath(path, pt); } }
            }
            // 다리 (pass 0: 먼 다리, pass 1 끝난 뒤 가까운 다리)
            int lc = pass == 0 ? dark : c1;
            float lw = ft == 6 || ft == 3 ? 18 : ft == 1 ? 7 : 10;
            for (int i = 0; i < 2; i++) {
                float lx = (i == 0 ? -L * 0.35f : L * 0.32f) + (pass == 0 ? 6 : 0), ph = walk + i * 3.14f + pass * 1.57f;
                float sw = sin(ph) * 0.45f;
                float kx = lx + sin(sw) * leg * 0.5f, ky = bodyY + Hh * 0.3f + cos(sw) * leg * 0.5f;
                float fx = kx + sin(sw - (i == 0 ? 0.3f : -0.3f)) * leg * 0.5f, fy = Math.min(0, ky + leg * 0.5f);
                stroke(lw); col(lc, a); c.drawLine(lx, bodyY + Hh * 0.2f, kx, ky, pt); c.drawLine(kx, ky, fx, fy, pt);
            }
        }
    }
    // ----- 모양 투사체 그리기 -----
    private void drawShape(Canvas c, Atk a) {
        int ec = ECOL[a.elem], sp = (int) a.p2; float s = a.p1 <= 0 ? 1 : a.p1, t = a.age, f = a.face == 0 ? 1 : a.face;
        float k = Math.min(1, a.age / 4f) * Math.min(1, a.life / 8f);
        int al = (int) (255 * k);
        c.save(); c.translate(a.x, a.y);
        switch (sp) {
            case 0: {  // 가시
                c.rotate((float) Math.toDegrees(a.rot != 0 ? a.rot : (f > 0 ? 0 : 3.14f)));
                glowE(c, 0, 0, 24 * s, 10 * s, ec, 140);
                path.reset(); path.moveTo(20 * s, 0); path.lineTo(-14 * s, -6 * s); path.lineTo(-8 * s, 0); path.lineTo(-14 * s, 6 * s); path.close();
                fill(); col(0xFFE8ECF4, al); c.drawPath(path, pt); stroke(1.2f); col(0xFF6A6E7A, al); c.drawPath(path, pt); break;
            }
            case 1: case 2: case 3: {  // 배리어 판 / 큐브 / 돔
                float w = a.w / 2, h = a.h / 2;
                if (sp == 2) c.rotate(t * 4);
                if (sp == 3) { afill(); acol(ec, (int) (60 * k)); c.drawOval(new RectF(-w, -h, w, h), ap); astroke(3); acol(0xFFFFFFFF, (int) (200 * k)); c.drawOval(new RectF(-w, -h, w, h), ap);
                    for (int i = 0; i < 6; i++) { float an = i * 1.047f + t * 0.02f; astroke(1.4f); acol(ec, (int) (160 * k)); c.drawLine(cos(an) * w * 0.3f, sin(an) * h * 0.3f, cos(an) * w, sin(an) * h, ap); } break; }
                afill(); acol(ec, (int) (90 * k)); c.drawRect(-w, -h, w, h, ap);
                astroke(2.5f); acol(0xFFFFFFFF, (int) (230 * k)); c.drawRect(-w, -h, w, h, ap);
                astroke(1); acol(ec, (int) (180 * k)); c.drawLine(-w, -h, w, h, ap); c.drawLine(w, -h, -w, h, ap); break;
            }
            case 4: {  // 하트
                c.scale(s, s); glow(c, 0, 0, 22, ec, 180);
                path.reset(); path.moveTo(0, 8); path.cubicTo(-16, -2, -10, -16, 0, -8); path.cubicTo(10, -16, 16, -2, 0, 8); path.close();
                fill(); col(0xFFFF5AA0, al); c.drawPath(path, pt); col(0xFFFFFFFF, al); c.drawCircle(-5, -6, 2.4f, pt); break;
            }
            case 5: {  // 러브 화살
                c.scale(f, 1); glowE(c, 0, 0, 40 * s, 8, ec, 200);
                stroke(3); col(0xFFFF5AA0, al); c.drawLine(-30 * s, 0, 22 * s, 0, pt);
                path.reset(); path.moveTo(30 * s, 0); path.cubicTo(18 * s, -10, 18 * s, -4, 22 * s, 0); path.cubicTo(18 * s, 4, 18 * s, 10, 30 * s, 0); fill(); c.drawPath(path, pt); break;
            }
            case 6: {  // 그림자 박쥐
                c.scale(f * s, s); float fl = sin(t * 0.6f) * 6;
                path.reset(); path.moveTo(0, 0); path.lineTo(-14, -6 - fl); path.lineTo(-10, 0); path.lineTo(-18, 2 - fl); path.lineTo(-6, 6); path.lineTo(6, 6); path.lineTo(18, 2 - fl); path.lineTo(10, 0); path.lineTo(14, -6 - fl); path.close();
                fill(); col(0xFF1A1028, al); c.drawPath(path, pt); fill(); col(0xFFFF4A4A, al); c.drawCircle(-2, 0, 1.2f, pt); c.drawCircle(2, 0, 1.2f, pt); break;
            }
            case 7: {  // 그림자 늪
                float w = a.w / 2; fill(); col(0xFF1A1028, (int) (200 * k)); c.drawOval(new RectF(-w, -8, w, 10), pt);
                for (int i = 0; i < 5; i++) { float xx = -w * 0.8f + i * w * 0.4f, hh = 20 + 14 * sin(t * 0.15f + i * 2); stroke(4); col(0xFF2A1A3A, (int) (220 * k)); c.drawLine(xx, 0, xx + sin(t * 0.1f + i) * 6, -hh, pt); } break;
            }
            case 8: {  // 실
                c.rotate((float) Math.toDegrees(a.rot != 0 ? a.rot : Math.atan2(a.vy, a.vx)));
                astroke(1.6f); acol(0xFFFFFFFF, al); c.drawLine(-a.w * 0.5f, 0, a.w * 0.5f, 0, ap); astroke(4); acol(0xFFD8E8FF, (int) (80 * k)); c.drawLine(-a.w * 0.5f, 0, a.w * 0.5f, 0, ap); break;
            }
            case 9: {  // 버드 케이지
                float w = a.w / 2, h = a.h / 2;
                for (int i = -6; i <= 6; i++) { float xx = i * w / 6f; astroke(1.4f); acol(0xFFFFFFFF, (int) (220 * k)); c.drawLine(0, -h, xx, h, ap); }
                astroke(1); acol(0xFFFFFFFF, (int) (120 * k)); for (int j = 1; j < 4; j++) c.drawLine(-w * j / 4f, -h + j * h * 0.5f, w * j / 4f, -h + j * h * 0.5f, ap); break;
            }
            case 10: {  // 염력 구
                float r = 16 * s; glow(c, 0, 0, r * 1.6f, ec, 170);
                path.reset();                         // 일렁이는 염력 덩어리
                for (int i = 0; i <= 12; i++) { float an = i / 12f * 6.28f, rr = r * (0.75f + 0.2f * sin(t * 0.5f + i * 2.1f)); if (i == 0) path.moveTo(cos(an) * rr, sin(an) * rr); else path.lineTo(cos(an) * rr, sin(an) * rr); }
                path.close(); fill(); col(0xFF6A4AE0, (int) (200 * k)); c.drawPath(path, pt);
                for (int i = 0; i < 4; i++) { float an = t * 0.2f + i * 1.57f; rock(c, cos(an) * r * 1.5f, sin(an) * r * 0.8f, 4, 3, an, 0xFF5A5060); }
                fill(); col(0xFFE8E0FF, al); c.drawCircle(-r * 0.2f, -r * 0.2f, r * 0.25f, pt); break;
            }
            case 11: {  // 황금 손바닥 (부처)
                c.rotate((float) Math.toDegrees(a.rot)); c.scale(f * s, s); glowE(c, 0, 0, 40, 44, 0xFFFFD86A, 220);
                fill(); col(0xFFFFD86A, al); c.drawRoundRect(new RectF(-14, -18, 10, 18), 6, 6, pt);
                for (int i = 0; i < 4; i++) c.drawRoundRect(new RectF(10, -18 + i * 9, 22 + (i == 1 || i == 2 ? 4 : 0), -11 + i * 9), 3, 3, pt);
                c.drawRoundRect(new RectF(-6, -26, 2, -14), 3, 3, pt);
                stroke(1.2f); col(0xFFB07A10, al); c.drawRoundRect(new RectF(-14, -18, 10, 18), 6, 6, pt); break;
            }
            case 12: {  // 룸
                float w = a.w / 2, h = a.h / 2; afill(); acol(ec, (int) (40 * k)); c.drawOval(new RectF(-w, -h, w, h), ap);
                astroke(2); acol(ec, (int) (220 * k)); c.drawOval(new RectF(-w, -h, w, h), ap); astroke(1); c.drawOval(new RectF(-w * 0.97f, -h * 0.97f, w * 0.97f, h * 0.97f), ap); break;
            }
            case 13: case 14: {  // 발바닥 충격파
                c.scale(f * s, s); glow(c, 0, 0, 30, ec, 200);
                fill(); col(0xFFFFE0EA, al); c.drawOval(new RectF(-12, -8, 10, 12), pt);
                for (int i = 0; i < 4; i++) c.drawCircle(-12 + i * 7, -14 + (i == 0 || i == 3 ? 4 : 0), 4, pt);
                col(0xFFFF9AC0, al); c.drawOval(new RectF(-8, -4, 6, 8), pt);
                if (sp == 14) { astroke(3); acol(ec, al); c.drawCircle(0, 0, 26 + sin(t * 0.4f) * 3, ap); } break;
            }
            case 15: {  // 고무 주먹: 몸에서 뻗어 나간 팔
                float dx = px + pface * 20 - a.x, dy = py - 40 - a.y;
                stroke(4 * s); col(INK, al); c.drawLine(0, 0, dx, dy, pt);
                c.scale(f * s, s); fill(); col(0xFFFFE0C0, al); c.drawCircle(0, 0, 12, pt); stroke(2); col(INK, al); c.drawCircle(0, 0, 12, pt); c.drawLine(-4, -6, -4, 6, pt); c.drawLine(2, -7, 2, 7, pt); break;
            }
            case 16: {  // 금화
                c.rotate(t * 10); glow(c, 0, 0, 16 * s, 0xFFFFD84A, 200);
                fill(); col(0xFFFFC83A, al); c.drawOval(new RectF(-9 * s, -9 * s, 9 * s, 9 * s), pt); col(0xFFFFF0A0, al); c.drawOval(new RectF(-5 * s, -5 * s, 5 * s, 5 * s), pt); break;
            }
            case 17: case 27: case 36: case 37: {  // 땅에서 솟는 기둥: 금 / 도우 / 뿌리 / 나무
                float w = a.w / 2, h = a.h, gyl = a.h / 2, rise = Math.min(1, a.age / 6f);
                int cc = sp == 17 ? 0xFFFFC83A : sp == 27 ? 0xFFE8C890 : 0xFF6A4A2A, ch = sp == 17 ? 0xFFFFF0A0 : sp == 27 ? 0xFFFFF0D0 : 0xFF6AB84A;
                path.reset(); path.moveTo(-w, gyl); path.lineTo(-w * 0.5f, gyl - h * rise); path.lineTo(w * 0.2f, gyl - h * rise - 10); path.lineTo(w, gyl); path.close();
                fill(); col(cc, al); c.drawPath(path, pt); col(ch, al); c.drawRect(-w * 0.3f, gyl - h * rise * 0.9f, -w * 0.1f, gyl, pt);
                if (sp == 37 && rise >= 1) { col(0xFF4A9A3A, al); c.drawCircle(0, gyl - h - 10, w * 1.6f, pt); col(0xFF6AB84A, al); c.drawCircle(-w * 0.6f, gyl - h, w, pt); }
                break;
            }
            case 18: case 22: {  // 황금 창 / 고철
                c.rotate((float) Math.toDegrees(a.rot != 0 ? a.rot : (f > 0 ? 0 : 3.14f))); glowE(c, 0, 0, 30 * s, 8, sp == 18 ? 0xFFFFD84A : ec, 160);
                fill(); col(sp == 18 ? 0xFFFFC83A : 0xFF8A8A9A, al);
                if (sp == 18) { path.reset(); path.moveTo(34, 0); path.lineTo(18, -6); path.lineTo(-30, -2); path.lineTo(-30, 2); path.lineTo(18, 6); path.close(); c.drawPath(path, pt); }
                else { c.drawRect(-10, -6, 10, 6, pt); col(0xFF5A5A6A, al); c.drawRect(-4, -10, 4, 10, pt); } break;
            }
            case 19: {  // 황금 감옥
                float w = a.w / 2, h = a.h / 2; fill(); col(0xFFFFC83A, (int) (220 * k)); c.drawRect(-w, -h, w, -h + 10, pt); c.drawRect(-w, h - 10, w, h, pt);
                for (int i = 0; i <= 6; i++) c.drawRect(-w + i * w / 3 - 3, -h, -w + i * w / 3 + 3, h, pt);
                glowE(c, 0, 0, w, h, 0xFFFFD84A, (int) (80 * k)); break;
            }
            case 20: case 21: {  // 자석
                if (sp == 21) { for (int i = 0; i < 4; i++) { astroke(2); acol(i % 2 == 0 ? 0xFFE84A4A : 0xFF4A8AE8, al); float r = (40 + ((t * 3 + i * 20) % 60)) * s; c.drawCircle(0, 0, r, ap); } break; }
                c.scale(f * s, s); c.rotate(t * 6);
                stroke(7); col(0xFFE84A4A, al); rf.left = -10; rf.top = -10; rf.right = 10; rf.bottom = 10; c.drawArc(rf, 90, 180, false, pt);
                col(0xFF4A8AE8, al); c.drawArc(rf, 270, 180, false, pt); glow(c, 0, 0, 22, ec, 120); break;
            }
            case 23: {  // 영혼 위스프
                c.scale(s, s); glow(c, 0, 0, 24, ec, 220);
                path.reset(); path.moveTo(0, -12); path.quadTo(10, -2, 6, 8); path.quadTo(0, 14 + sin(t * 0.3f) * 3, -6, 8); path.quadTo(-10, -2, 0, -12); path.close();
                fill(); col(0xFFEAFBFF, al); c.drawPath(path, pt); col(0xFF2A3A4A, al); c.drawCircle(-3, 0, 1.6f, pt); c.drawCircle(3, 0, 1.6f, pt); break;
            }
            case 24: {  // 번개 구름 (제우스)
                float w = a.w / 2; fill(); col(0xFF3A3A4A, (int) (230 * k)); for (int i = 0; i < 5; i++) c.drawCircle(-w + i * w / 2, sin(i * 2f) * 6, 26, pt);
                if (tick % 6 == 0) bolt(a.x + rnd(-w, w), a.y + 20, a.x + rnd(-w, w), gyAt(a.x) , 1); break;
            }
            case 25: {  // 태양 (프로메테우스) / 지옥구
                float r = 26 * s; glow(c, 0, 0, r * 2.4f, 0xFFFF7A1A, 240); fill(); col(0xFFFF9A2A, al); c.drawCircle(0, 0, r, pt);
                col(0xFFFFE07A, al); c.drawCircle(-r * 0.2f, -r * 0.2f, r * 0.6f, pt);
                for (int i = 0; i < 2; i++) addFx(F_FIRE, a.x + rnd(-r, r), a.y + rnd(-r, r), rnd(-1, 1), rnd(-2, 0), 16, rnd(6, 12), 0); break;
            }
            case 26: {  // 도우 주먹
                c.rotate((float) Math.toDegrees(a.rot)); c.scale(f * s, s);
                fill(); col(0xFFE8C890, al); c.drawRoundRect(new RectF(-16, -12, 14, 12), 8, 8, pt);
                col(0xFFFFF0D0, al); c.drawRoundRect(new RectF(-10, -10, 4, -4), 3, 3, pt);
                stroke(1.2f); col(0xFF9A7A4A, al); for (int i = 0; i < 3; i++) c.drawLine(6, -8 + i * 7, 14, -8 + i * 7, pt); break;
            }
            case 28: case 29: {  // 게이트 포탈 / 차원 붕괴
                float w = a.w / 2, h = a.h / 2;
                fill(); col(0xFF0A0820, (int) (230 * k)); c.drawOval(new RectF(-w * 0.8f, -h, w * 0.8f, h), pt);
                astroke(3); acol(ec, al); c.drawOval(new RectF(-w * 0.8f, -h, w * 0.8f, h), ap);
                for (int i = 0; i < 3; i++) { astroke(1.4f); acol(0xFFB8A8FF, (int) (160 * k)); float r = (t * 2 + i * 10) % 30 / 30f; c.drawOval(new RectF(-w * 0.8f * r, -h * r, w * 0.8f * r, h * r), ap); }
                if (sp == 29) { for (int i = 0; i < 8; i++) { float an = i * 0.785f + t * 0.05f; astroke(2); acol(ec, 160); c.drawLine(cos(an) * w, sin(an) * h, cos(an) * w * 1.4f, sin(an) * h * 1.4f, ap); } } break;
            }
            case 30: {  // 음표
                c.scale(s, s); glow(c, 0, 0, 18, ec, 160);
                fill(); col(0xFF2A1A3A, al); c.drawOval(new RectF(-8, 2, 2, 9), pt); stroke(2); c.drawLine(1, 5, 1, -12, pt); c.drawLine(1, -12, 9, -8, pt);
                if (a.w > 100) { for (int i = 0; i < 6; i++) { float an = i * 1.05f + t * 0.05f; fill(); col(ec, al); c.drawCircle(cos(an) * a.w * 0.4f, sin(an) * a.h * 0.4f, 4, pt); } } break;
            }
            case 31: {  // 소닉 웨이브
                c.scale(f, 1); for (int i = 0; i < 3; i++) { astroke(3 - i); acol(ec, (int) ((220 - i * 60) * k)); rf.left = -20 * s - i * 8; rf.top = -a.h * 0.5f; rf.right = 20 * s - i * 8; rf.bottom = a.h * 0.5f; c.drawArc(rf, -60, 120, false, ap); } break;
            }
            case 32: case 41: {  // 푸른 불꽃 / 깃털
                c.scale(f * s, s); glowE(c, 0, 0, 34, 20, 0xFF2A9AFF, 220);
                path.reset(); path.moveTo(20, 0); path.quadTo(0, -14, -24, -4 + sin(t * 0.5f) * 4); path.quadTo(-10, 0, -24, 6 + sin(t * 0.6f) * 4); path.quadTo(0, 14, 20, 0); path.close();
                fill(); col(0xFF4AC8FF, al); c.drawPath(path, pt); col(0xFFFFE07A, al); c.drawCircle(10, 0, 5, pt); break;
            }
            case 33: {  // 장난감 병정
                c.scale(f * s, s); float st = sin(t * 0.4f) * 3;
                fill(); col(0xFFD83A3A, al); c.drawRect(-6, -30, 6, -12, pt); col(0xFF2A3A8A, al); c.drawRect(-6, -12, 6, 4, pt);
                col(0xFFFFE0C0, al); c.drawCircle(0, -36, 6, pt); col(0xFF1A1A1A, al); c.drawRect(-6, -48, 6, -40, pt);
                stroke(2); col(0xFF1A1A1A, al); c.drawLine(-3, 4, -3 - st, 20, pt); c.drawLine(3, 4, 3 + st, 20, pt); stroke(1.5f); col(0xFFB8B8B8, al); c.drawLine(8, -20, 22, -30, pt); break;
            }
            case 34: case 35: {  // 태엽 칼날 / 장난감 블록
                c.rotate(t * 12); fill(); col(sp == 34 ? 0xFFB8C0D0 : (int) (0xFF000000 | (((int) a.x * 997) & 0x00FFFFFF) | 0x00404040), al);
                if (sp == 34) { for (int i = 0; i < 4; i++) { c.rotate(90); path.reset(); path.moveTo(0, 0); path.lineTo(20 * s, -5); path.lineTo(16 * s, 6); path.close(); c.drawPath(path, pt); } fill(); col(0xFFFFE04A, al); c.drawCircle(0, 0, 5, pt); }
                else { c.drawRect(-10 * s, -10 * s, 10 * s, 10 * s, pt); fill(); col(0xFFFFFFFF, al); c.drawCircle(-4 * s, -4 * s, 3, pt); } break;
            }
            case 38: {  // 덩굴 속박
                float w = a.w / 2;
                for (int i = 0; i < 7; i++) { float xx = -w + i * w / 3; stroke(5); col(0xFF3A7A2A, al); path.reset(); path.moveTo(xx, 20); path.quadTo(xx + 20 * sin(t * 0.1f + i), -20, xx + 10, -40 - 10 * sin(t * 0.13f + i)); c.drawPath(path, pt); fill(); col(0xFF6AB84A, al); c.drawOval(new RectF(xx + 4, -48, xx + 18, -38), pt); } break;
            }
            case 39: {  // 세계수
                float h = a.h, rise = Math.min(1, a.age / 14f);
                fill(); col(0xFF5A3A1A, al); path.reset(); path.moveTo(-30, h / 2); path.lineTo(-14, h / 2 - h * rise); path.lineTo(14, h / 2 - h * rise); path.lineTo(30, h / 2); path.close(); c.drawPath(path, pt);
                if (rise >= 1) { col(0xFF3A8A2A, al); c.drawCircle(0, -h / 2, a.w * 0.45f, pt); col(0xFF6AB84A, al); c.drawCircle(-a.w * 0.25f, -h / 2 + 20, a.w * 0.3f, pt); c.drawCircle(a.w * 0.25f, -h / 2 + 10, a.w * 0.3f, pt); } break;
            }
            case 40: {  // 바람 칼날
                c.scale(f * s, s); glowE(c, 0, 0, 40, 10, 0xFFD8F4FF, 200);
                astroke(4); acol(0xFFFFFFFF, al); rf.left = -30; rf.top = -14; rf.right = 30; rf.bottom = 14; c.drawArc(rf, -70, 140, false, ap);
                astroke(1.6f); acol(0xFFBFE8FF, al); rf.left = -40; rf.top = -18; rf.right = 22; rf.bottom = 18; c.drawArc(rf, -60, 120, false, ap); break;
            }
            case 43: {  // 마그마 이럽션: 반구 모양 용암 돔 (검은 바위 + 갈라진 틈 사이 빨간 용암)
                float w = a.w / 2 * s, h = a.h * s, gy2 = a.h / 2, rise = Math.min(1, a.age / 8f), fade = Math.min(1, a.life / 12f);
                int al2 = (int) (255 * fade);
                glowE(c, 0, gy2 - h * 0.4f, w * 1.3f, h * 0.9f, 0xFFE01010, (int) (130 * fade));
                c.save(); c.translate(0, gy2); c.scale(1, rise);
                rf.left = -w; rf.top = -h; rf.right = w; rf.bottom = h;
                fill(); col(0xFF120A0A, al2); c.drawArc(rf, 180, 180, true, pt);
                c.save(); path.reset(); path.addRect(-w, -h, w, 0, Path.Direction.CW); c.clipPath(path);
                boolean ov = magV2; magV2 = true; magmaCracks(c, 0, -h * 0.35f, w * 1.05f, h * 0.75f, a.x * 0.013f); magmaCracks(c, -w * 0.4f, -h * 0.2f, w * 0.6f, h * 0.5f, a.x * 0.021f); magV2 = ov;
                c.restore();
                astroke(1.5f); acol(0xFF5A3A3A, (int) (al2 * 0.6f)); rf.left = -w * 0.8f; rf.top = -h * 0.85f; rf.right = w * 0.6f; rf.bottom = h * 0.6f; c.drawArc(rf, 200, 60, false, ap);
                c.restore();
                if (a.age % 3 == 0) addFx(F_DRIP, a.x + rnd(-w, w) * 0.6f, a.y - h * 0.5f, rnd(-2, 2), rnd(-5, -2), 40, rnd(3, 6), 0xFFE01010);
                break;
            }
            case 42: {  // 지옥 불기둥
                float w = a.w / 2, h = a.h / 2; glowE(c, 0, 0, w * 1.6f, h, 0xFFFF5A1A, (int) (200 * k));
                fill(); col(0xFF2A0A10, (int) (200 * k)); c.drawRect(-w * 0.6f, -h, w * 0.6f, h, pt); col(0xFFFF6A1A, (int) (240 * k)); c.drawRect(-w * 0.3f, -h, w * 0.3f, h, pt);
                for (int i = 0; i < 2; i++) addFx(F_FIRE, a.x + rnd(-w * 0.5f, w * 0.5f), a.y + h, 0, rnd(-6, -3), 20, rnd(8, 12), 0); break;
            }
            default: { glow(c, 0, 0, 20 * s, ec, 200); fill(); col(0xFFFFFFFF, al); c.drawCircle(0, 0, 6 * s, pt); }
        }
        c.restore();
    }
    private void glowFxAt(float x, float y) { if (tick % 3 == 0) addFx(F_FLARE, x, y, 0, 0, 6, 34, 0xFF5AD8FF); }
    private void fruitCast(int sid, int el, float dmg) {
        if (sid >= 8000) {                       // 새 각성: 기본 기술을 강화해서 쓰고, 열매별 각성 효과를 얹는다
            int bs = sid - 8000;
            fruitCast(bs, el, dmg);
            awakenCast(fruit, bs % 10, el, dmg);
            return;
        }
        if (sid >= 5000) { newFruitCast(sid, el, dmg); return; }
        float hx = px + pface * 28, hy = py - 38;
        if (morph > 0) { hx = mouthX(); hy = mouthY(); }
        float gy = gyAt(px);
        switch (sid) {
            // ---------- 스핀 ----------
            case 10: { Atk a = pa(hx, hy, pface * 12, 0, 34, 34, dmg, 24, 100, el); a.pierce = true; a.tick = 10; a.p1 = 1; break; }
            // ---------- 폭탄 ----------
            case 20: { Atk a = pa(hx, hy - 6, pface * 7.5f, -5.5f, 20, 20, dmg, 51, 140, 8); a.grav = 0.32f; a.land = 2; break; }
            case 21: { Atk h = hitbox(40, -36, 64, 54, dmg * 0.5f, 1); h.kbx = pface * 9; h.stun = 30; boomBig(hx + pface * 34, hy, 8, dmg, 1); break; }
            case 22: for (int i = 0; i < 3; i++) { Atk a = pa(hx, hy - 6, pface * (5 + i * 2.6f), -6 + i * 0.6f, 20, 20, dmg, 51, 160, 8); a.grav = 0.32f; a.land = 2; } break;
            case 23: {
                boomBig(px, py - 30, 8, dmg, 2.3f);
                for (int i = 0; i < 6; i++) timer(px + rnd(-170, 170), gy - rnd(10, 70), 6 + i * 5, dmg * 0.4f, 8, 1, 1.1f);
                addFx(F_MUSH, px, gy, 0, 0, 90, 80, 0xFF5A5048); impactT = 10; impactC = 0xFFFFA040; zoom = 1.1f; break;
            }
            case 24: startDash(dmg, 8, 11, 16, 52); break;
            // ---------- 연기 ----------
            case 30: { Atk a = zone(px + pface * 80, py - 34, 150, 84, dmg, 59, 50, 12, 10); a.col = 0xFFF2F2F2; a.p2 = 0; a.follow = false;
                for (int i = 0; i < 18; i++) addFx(F_PUFF, hx, hy + rnd(-10, 10), pface * rnd(3, 8), rnd(-1.5f, 1.5f), rnd(30, 46), rnd(10, 20), 0xFFF4F4F4); break; }
            case 31: { Atk a = pa(hx, hy, pface * 7, 0, 40, 30, dmg, 48, 110, 10); a.col = 0xFFF0F0F0; a.home = true; a.pierce = true; a.tick = 14; a.p1 = 1; break; }
            case 32: { Atk a = zone(px + pface * 140, gy - 14, 260, 34, dmg, 59, 110, 16, 10); a.col = 0xFFF0F0F0; a.p2 = 1; a.stun = 24; break; }
            case 33: for (int i = -1; i <= 1; i++) { Atk a = pa(hx, hy + i * 22, pface * 6.5f, i * 1.2f, 46, 34, dmg, 48, 130, 10); a.col = 0xFFF4F4F4; a.home = true; a.pierce = true; a.tick = 14; a.p1 = 1.3f; a.delay = (i + 1) * 5; } break;
            // ---------- 모래 ----------
            case 40: for (int i = 0; i < 14; i++) { float an = rnd(-0.28f, 0.28f); Atk a = pa(hx, hy, pface * cos(an) * rnd(11, 15), sin(an) * 13, 10, 10, dmg / 3f, 60, 30, 4); a.delay = i / 3; } break;
            case 41: for (int i = 0; i < 7; i++) spike(px + pface * (46 + i * 36), i * 3, dmg, 4, 1.15f); break;
            case 42: { float tx = targetX(150); Atk a = zone(tx, gyAt(tx) - 16, 180, 44, dmg, 69, 170, 15, 4); a.stun = 20; break; }
            case 43: { Atk a = pa(hx + pface * 30, py - 70, pface * 2.6f, 0, 100, 150, dmg, 49, 170, 4); a.pierce = true; a.tick = 9; a.p1 = 1; a.col = 0xFFD9B36A; break; }
            // ---------- 얼음 ----------
            case 50: { Atk a = pa(hx, hy, pface * 10, 0, 46, 30, dmg, 47, 80, 2); a.freeze = 90; break; }
            case 51: for (int i = 0; i < 9; i++) { Atk a = pa(hx, hy + rnd(-14, 14), pface * rnd(12, 15), rnd(-0.8f, 0.8f), 26, 14, dmg / 2f, 2, 50, 2); a.delay = i * 2; } break;
            case 52: { float tx = targetX(150); for (int i = 0; i < 6; i++) spike(tx + rnd(-55, 55), i * 2, dmg / 2f, 2, rnd(1.1f, 1.8f)); addFx(F_RING, tx, gyAt(tx) - 6, 0, 0, 16, 70, ECOL[2]); break; }
            case 53: {
                for (int i = 0; i < 9; i++) { spike(px + (60 + i * 34), i * 2, dmg / 2f, 2, 1.3f + i * 0.05f); spike(px - (60 + i * 34), i * 2, dmg / 2f, 2, 1.3f + i * 0.05f); }
                for (int i = 0; i < 30; i++) addFx(F_SNOW, px + rnd(-300, 300), gy - rnd(0, 140), rnd(-1, 1), rnd(0.2f, 1), rnd(60, 100), rnd(1.5f, 3), 0xFFFFFFFF);
                addFx(F_RING, px, gy - 10, 0, 0, 24, 200, ECOL[2]); break;
            }
            case 54: startDash(dmg, 2, 11, 16, 52); break;
            // ---------- 어둠 ----------
            case 60: for (int i = 0; i < 6; i++) { Atk a = pa(hx, hy + rnd(-12, 12), pface * rnd(9, 12), rnd(-1, 1), 22, 22, dmg / 2f, 50, 60, 5); a.p1 = 0.45f; a.p2 = 1; a.delay = i * 4; } break;
            case 61: case 461: {
                boolean m = sid == 461; float tx = px + pface * (m ? 170 : 130);
                Atk a = zone(tx, py - 50, m ? 300 : 190, m ? 200 : 130, dmg * 0.35f, 44, m ? 160 : 120, 12, 5); a.p1 = m ? 1.8f : 1; break;
            }
            case 62: case 462: {
                boolean m = sid == 462;
                Atk a = pa(hx + pface * 30, py - (m ? 100 : 70), pface * (m ? 2 : 3), 0, m ? 150 : 90, m ? 210 : 150, dmg, 49, m ? 200 : 140, 5);
                a.pierce = true; a.tick = 8; a.p1 = m ? 1.5f : 1; a.col = 0xFF2A0E3A; break;
            }
            case 63: case 463: {
                boolean m = sid == 463;
                Atk a = pa(hx, hy - 10, pface * (m ? 2.6f : 4.5f), 0, m ? 120 : 60, m ? 120 : 60, dmg, 61, m ? 170 : 110, 5);
                a.pierce = true; a.tick = 10; a.p1 = 1; a.p2 = m ? 2 : 1; a.land = 1; break;
            }
            case 64: case 464: {
                int n = sid == 464 ? 14 : 9;
                for (int i = 0; i < n; i++) timer(px + pface * (50 + i * 36), gy, i * 3, dmg / 2.5f, 5, 5, sid == 464 ? 1.5f : 1.1f);
                break;
            }
            case 460: {
                pullEnemies(px, 280, 9);
                Atk a = hitbox(60, -38, 200, 90, dmg, 1); a.stun = 30;
                for (int i = 0; i < 6; i++) { Fx f = addFx(F_TENDRIL, px, py - 38, 0, 0, 24, rnd(140, 260), 0xFF2A0E3A); f.rot = rnd(-0.4f, 0.4f); f.face = pface; }
                break;
            }
            // ---------- 마그마 ----------
            case 70: { Atk a = pa(hx, hy, pface * 8.5f, 0, 64, 54, dmg, 42, 70, 7); a.land = 1; break; }
            case 71: { Atk a = pa(hx, py - 26, pface * 7.5f, 0, 70, 44, dmg, 43, 100, 7); a.grav = 0.5f; a.pierce = true; a.tick = 12; break; }
            case 72: { Atk a = zone(px + pface * 140, gy - 8, 240, 30, dmg / 2f, 41, 260, 18, 7); a.p1 = 0; a.p2 = 120; break; }
            case 73: { float tx = targetX(150);
                for (int i = 0; i < 6; i++) { Atk a = pa(tx + rnd(-100, 60) - pface * 40, py - 360 - i * 30, pface * rnd(0.5f, 1.5f), 7, 36, 36, dmg / 2f, 40, 120, 7); a.grav = 0.22f; a.land = 1; a.delay = i * 6; a.pierce = true; }
                break; }
            // ---------- 럼블 ----------
            case 80: { Atk a = pa(hx, hy, pface * 17, 0, 44, 16, dmg, 3, 40, 3); a.pierce = true; for (int i = 0; i < 3; i++) bolt(hx, hy, hx + pface * rnd(60, 120), hy + rnd(-40, 40), 1); break; }
            case 81: beamAt(hx, hy, 380, 34, dmg, 3, 16); for (int i = 0; i < 5; i++) bolt(hx + pface * i * 70, hy + rnd(-20, 20), hx + pface * (i + 1) * 70, hy + rnd(-20, 20), 2); break;
            case 82: { int n = 0; for (Enemy e : enemies) { if (e.dead || Math.abs(e.x - px) > 360 || n >= 5) continue; timer(e.x, e.y, n * 7, dmg, 3, 2, 1); n++; }
                for (int i = n; i < 5; i++) timer(px + pface * (80 + i * 50), gy, i * 7, dmg, 3, 2, 1); break; }
            case 83: { Atk a = pa(hx, hy - 20, pface * 3.2f, 0, 90, 90, dmg, 61, 150, 3); a.pierce = true; a.tick = 8; a.p1 = 0; a.p2 = 1.4f; a.land = 1; break; }
            case 84: { float ox = px; teleportTo(px + pface * 190); bolt(ox, py - 40, px, py - 40, 3); bolt(ox, py - 20, px, py - 50, 2);
                Atk a = new Atk(); a.fromP = true; a.x = (ox + px) / 2; a.y = py - 38; a.w = Math.abs(px - ox) + 40; a.h = 70; a.dmg = dmg; a.life = 1; a.elem = 3; a.stun = 34; a.face = pface; a.src = slot; atks.add(a);
                addFx(F_FLARE, px, py - 40, 0, 0, 12, 70, ECOL[3]); break; }
            // ---------- 불꽃 ----------
            case 90: { Atk a = pa(hx, hy, pface * 9.5f, 0, 58, 50, dmg, 57, 60, 1); a.p1 = 1; a.land = 1; break; }
            case 91: pillarAt(px + pface * 95, dmg, 1, 1); break;
            case 92: for (int i = 0; i < 8; i++) { Atk a = pa(hx, hy, pface * rnd(3, 6), rnd(-4, 2), 16, 16, dmg / 2f, 55, 140, 1); a.home = true; a.delay = i * 3; a.p1 = 0; } break;
            case 93: case 493: {
                boolean m = sid == 493; float tx = targetX(170);
                Atk a = pa(tx - pface * 40, py - 330, pface * 0.6f, 2.4f, m ? 190 : 120, m ? 190 : 120, dmg, 56, 260, 1); a.grav = 0.07f; a.land = 2; a.pierce = true; a.p1 = m ? 1.6f : 1;
                if (m) for (int i = 0; i < 6; i++) timer(tx + (i - 2.5f) * 70, gyAt(tx), 60 + i * 5, dmg / 3f, 1, 7, 1);
                break;
            }
            // ---------- 빛 ----------
            case 100: for (int i = 0; i < 2; i++) { Atk a = pa(hx, hy + (i == 0 ? -4 : 4), pface * 22, 0, 26, 12, dmg / 1.6f, 46, 40, 6); a.pierce = true; a.delay = i * 4; } addFx(F_FLARE, hx, hy, 0, 0, 10, 50, 0xFFFFF4A0); break;
            case 101: beamAt(hx, hy, 460, 46, dmg, 6, 18); addFx(F_FLARE, hx, hy, 0, 0, 18, 110, 0xFFFFF4A0); flashT = 2; break;
            case 102: {
                float ox = px; Fx m1 = addFx(F_MIRROR, ox + pface * 20, py - 40, 0, 0, 30, 40, 0xFFFFF4A0); m1.face = pface;
                teleportTo(targetX(170) - pface * 30);
                Fx m2 = addFx(F_MIRROR, px - pface * 20, py - 40, 0, 0, 30, 40, 0xFFFFF4A0); m2.face = -pface;
                Fx t = addFx(F_BEAM, ox, py - 40, 0, 0, 10, 10, 0xFFFFF4A0); t.x2 = px; t.y2 = py - 40;
                Atk a = hitbox(40, -40, 90, 70, dmg, 1); a.kbx = pface * 10; a.kby = -5; a.stun = 30; a.elem = 6;
                addFx(F_STAR, px + pface * 40, py - 40, 0, 0, 10, 26, 0xFFFFF4A0); break;
            }
            // ---------- 가스 ----------
            case 110: { Atk a = pa(hx, hy, pface * 9, 0, 40, 80, dmg, 9, 46, 13); a.pierce = true; a.col = 0xFFC08AF0; for (int i = 0; i < 10; i++) addFx(F_PUFF, hx, hy + rnd(-30, 30), pface * rnd(2, 5), 0, 30, rnd(6, 10), 0xFF9AC07A); break; }
            case 111: beamAt(hx, hy, 340, 40, dmg, 13, 18); for (int i = 0; i < 14; i++) addFx(F_PUFF, hx + pface * rnd(0, 340), hy + rnd(-20, 20), 0, rnd(-1, 0), rnd(30, 50), rnd(8, 14), i % 2 == 0 ? 0xFFB08AE0 : 0xFF9AC07A); break;
            case 112: { float tx = targetX(140); Atk a = zone(tx, py - 40, 160, 110, dmg / 4f, 59, 34, 12, 13); a.col = 0xFFB08AE0; timer(tx, py - 40, 30, dmg, 13, 1, 1.8f); break; }
            case 113: { Atk a = zone(px + pface * 60, py - 50, 360, 150, dmg / 3f, 59, 260, 20, 13); a.col = 0xFF9AC07A; a.p2 = 3; break; }
            // ---------- 눈 ----------
            case 121: { Atk a = pa(hx, hy, pface * 6, 0, 48, 48, dmg, 58, 90, 14); a.freeze = 160; break; }
            case 122: { Atk a = zone(px, py - 60, 380, 170, dmg / 3f, 59, 200, 15, 14); a.col = 0xFFF4FAFF; a.p2 = 2; a.follow = true; a.ox = 0; a.oy = -60; break; }
            case 123: { Atk a = pa(px + pface * 30, gy - 50, pface * 5.5f, 0, 140, 100, dmg, 70, 110, 14); a.pierce = true; a.tick = 10; a.freeze = 100; break; }
            case 124: { puffs(px, py - 20, 10); for (int i = 0; i < 14; i++) addFx(F_SNOW, px + rnd(-20, 20), py - rnd(0, 60), rnd(-2, 2), rnd(-2, 1), 40, 2.5f, 0xFFFFFFFF);
                teleportTo(px + pface * 170); puffs(px, py - 20, 10); Atk a = hitbox(0, -36, 110, 80, dmg, 1); a.freeze = 90; a.elem = 14; break; }
            // ---------- 지진 ----------
            case 130: { Atk a = pa(hx, hy, pface * 7, 0, 46, 46, dmg, 52, 80, 15); a.land = 3; break; }
            case 131: { Atk a = pa(px + pface * 30, gy - 16, pface * 9, 0, 60, 46, dmg, 53, 44, 15); a.pierce = true; a.kby = -7; break; }
            case 132: beamAt(hx, hy, 420, 60, dmg, 15, 18); { Fx f = addFx(F_AIRCRACK, hx + pface * 20, hy, 0, 0, 40, 70, 0xFFFFFFFF); f.face = pface; } shake = 14; break;
            case 133: for (int d = -1; d <= 1; d += 2) { Atk a = pa(px + d * 30, py - 50, d * 7, 0, 70, 120, dmg, 74, 56, 15); a.pierce = true; a.face = d; a.kbx = d * 10; }
                { Fx f = addFx(F_AIRCRACK, px - 40, py - 50, 0, 0, 50, 80, 0xFFFFFFFF); f.face = -1; Fx g = addFx(F_AIRCRACK, px + 40, py - 50, 0, 0, 50, 80, 0xFFFFFFFF); g.face = 1; } shake = 16; break;
            case 134: {
                for (Enemy e : enemies) if (!e.dead && Math.abs(e.x - px) < 520) { Atk a = new Atk(); a.fromP = true; a.x = e.x; a.y = e.y - 30; a.w = 60; a.h = 90; a.dmg = dmg; a.life = 1; a.elem = 15; a.kby = -8; a.kbx = Math.signum(e.x - px) * 9; a.stun = 40; a.face = pface; a.src = slot; atks.add(a); }
                addFx(F_SCRCRACK, px, py - 60, 0, 0, 80, 1, 0xFFFFFFFF); shake = 26; impactT = 12; impactC = 0xFFFFFFFF; zoom = 1.12f; break;
            }
            // ---------- 중력 ----------
            case 140: case 540: { boolean m = sid == 540; Atk a = zone(px + pface * (m ? 140 : 110), gy - 70, m ? 260 : 170, 150, dmg / 3f, 62, 60, 12, 9); a.stun = 30; a.p1 = m ? 1.5f : 1; break; }
            case 141: case 541: { boolean m = sid == 541; float tx = targetX(170);
                Atk a = pa(tx - pface * 110, py - 380, pface * 2.6f, 8, m ? 140 : 80, m ? 140 : 80, dmg, 50, 120, 9); a.grav = 0.1f; a.land = 3; a.p1 = m ? 2.2f : 1.3f; a.pierce = true; break; }
            case 143: case 543: { int n = sid == 543 ? 12 : 8; float tx = targetX(170);
                for (int i = 0; i < n; i++) { Atk a = pa(tx + rnd(-160, 120) - pface * 60, py - 380, pface * 2, 8, 50, 50, dmg / 2f, 50, 120, 9); a.grav = 0.1f; a.land = 3; a.p1 = 0.8f; a.delay = i * 6; a.pierce = true; }
                break; }
            case 144: case 542: { boolean m = sid == 542; Atk a = pa(hx, hy - 30, pface * 4.5f, 0, m ? 130 : 96, m ? 130 : 96, dmg, 50, 110, 9); a.pierce = true; a.tick = 10; a.p1 = m ? 1.8f : 1.4f; a.land = 1; break; }
            case 544: { float tx = targetX(170);
                Atk a = pa(tx - pface * 140, py - 420, pface * 2.2f, 7, 260, 260, dmg, 50, 160, 9); a.grav = 0.08f; a.land = 3; a.p1 = 3.6f; a.pierce = true;
                Atk f = zone(tx, gyAt(tx) - 70, 320, 150, dmg / 5f, 62, 80, 12, 9); f.p1 = 1.8f; impactT = 12; impactC = ECOL[9]; break; }
            // ---------- 드래곤 (인간형) ----------
            case 150: case 350: {   // 블레이징 불릿: 목표 지점에 불덩이 여러 개
                boolean m = sid == 350; float tx = targetX(170); int n = m ? 9 : 5;
                for (int i = 0; i < n; i++) {
                    float dx = tx + rnd(-60, 60) * (m ? 1.6f : 1) - hx, t2 = 26;
                    Atk a = pa(hx, hy, dx / t2, -7, m ? 34 : 26, m ? 34 : 26, dmg / (m ? 3 : 2.5f), 20, 80, 1); a.grav = 0.5f; a.land = 2; a.p1 = m ? 0.8f : 0.6f; a.delay = i * 3; a.pierce = true;
                }
                break;
            }
            case 151: {   // 레킹 해벅: 앞으로 돌진하며 적을 붙잡는다
                startDash(dmg, 1, 13, 18, 60); grabT = 18; break;
            }
            case 351: {   // 변신 레킹 해벅: 제자리에서 돌며 보라색 폭풍
                Atk a = zone(px, py - 70, 300, 190, dmg / 4f, 49, 110, 8, 9); a.follow = true; a.ox = 0; a.oy = -70; a.p1 = 1.5f; a.col = 0xFF7A2AC8; a.stun = 20; a.kby = -4;
                spinT = 30; break;
            }
            case 152: case 352: {   // 로어: 보라색 원형 충격파
                boolean m = sid == 352; float mx = mouthX(), my = mouthY();
                for (int i = 0; i < 4; i++) addFx(F_RING, mx, my, 0, 0, 18 + i * 6, (m ? 120 : 70) + i * (m ? 60 : 36), 0xFFB04AFF);
                addFx(F_FLARE, mx, my, 0, 0, 16, m ? 120 : 70, 0xFFB04AFF);
                Atk a = new Atk(); a.fromP = true; a.x = mx; a.y = my; a.w = m ? 420 : 260; a.h = m ? 300 : 180; a.dmg = dmg; a.life = 24; a.tick = 3; a.elem = 9; a.stun = 50; a.face = pface; a.src = slot; atks.add(a);
                shake = 12; zoom = 1.07f; biteT = 26; break;
            }
            // ---------- 에레보스 (인간형) ----------
            case 160: case 360: {   // 트리플 루인 클로: 앞·위·아래로 발톱 3개
                boolean m = sid == 360;
                if (m) { hx = px + pface * 60; hy = py - 96; }
                for (int i = -1; i <= 1; i++) {
                    Atk a = pa(hx, hy + i * 6, pface * 11, i * 3.2f, m ? 70 : 48, m ? 60 : 44, dmg / 2f, 78, m ? 36 : 30, 18);
                    a.pierce = true; a.p1 = m ? 1.5f : 1; a.rot = i * 0.3f;
                }
                break;
            }
            case 161: case 361: {   // 셀레스티얼 루인 / 루인 로어: 하늘에서 운석 파편
                boolean m = sid == 361; float tx = targetX(170); int n = m ? 10 : 7;
                if (m) for (int i = 0; i < 3; i++) addFx(F_RING, mouthX(), mouthY(), 0, 0, 20 + i * 6, 90 + i * 50, 0xFF5AD8FF);
                for (int i = 0; i < n; i++) { Atk a = pa(tx + rnd(-140, 120) - pface * 70, py - 380 - i * 20, pface * 2.2f, 8, m ? 54 : 44, m ? 54 : 44, dmg / 2.4f, 50, 120, 18); a.grav = 0.12f; a.land = 3; a.p1 = m ? 1 : 0.8f; a.p2 = 2; a.delay = i * 5; a.pierce = true; }
                break;
            }
            case 162: {   // 루이너스 임팩트: 돌진 후 회전 → 터지는 토네이도
                startDash(dmg / 2f, 18, 12, 14, 56); ruinT = 16; ruinDmg = dmg; break;
            }
            // ---------- 독독 ----------
            case 170: {   // 샷: 독 방울을 흩뿌린다
                for (int i = 0; i < 12; i++) { Atk a = pa(hx, hy, pface * rnd(5, 9), rnd(-5, -1), 14, 14, dmg / 4f, 71, 80, 17); a.grav = 0.32f; a.land = 6; a.delay = i / 2; }
                break;
            }
            case 172: case 372: {   // 트리플 히드라: 3마리가 알아서 쫓아간다
                boolean red = sid == 372;
                for (int i = -1; i <= 1; i++) { Atk a = pa(hx, hy + i * 26, pface * 6.5f, i * 1.5f, red ? 64 : 48, red ? 46 : 34, dmg, 48, 150, 17); a.col = red ? 0xFFC8203A : 0xFF9A30E0; a.home = true; a.pierce = true; a.tick = 12; a.p1 = red ? 1.7f : 1.25f; a.delay = (i + 1) * 6; }
                break;
            }
            case 370: { Atk a = pa(hx, hy, pface * 8, -2, 46, 46, dmg, 71, 90, 17); a.grav = 0.12f; a.land = 4; a.p1 = 1.8f; a.col = 0xFFC8203A; break; }
            // ---------- 티렉스 (인간형) ----------
            case 180: { Atk a = hitbox(0, -26, 170, 60, dmg, 18); a.follow = true; a.tick = 9; a.stun = 24; a.kbx = pface * 7;
                Fx f = addSlash(px, py - 20, 1.4f, 70, 0xFFC8B08A); f.face = pface; puffs(px + pface * 50, py, 8); spinT = 18; break; }
            case 181: case 384: roar(sid == 384 ? 1.6f : 1, dmg); break;
            case 183: break;
            case 182: startDash(dmg, 0, 12, 16, 60); break;
            case 362: { diveT = 26; diveDmg = dmg; break; }
            // ---------- 변신: 티렉스 ----------
            case 380: { biteT = 18; Atk a = hitbox(80, -50, 100, 80, dmg, 1); a.stun = 30; a.kbx = pface * 8; a.kby = -4; addFx(F_BITE, px + pface * 96, py - 56, 0, 0, 16, 46, 0xFFFFFFFF); shake = 8; break; }
            case 381: { spinT = 28; Atk a = hitbox(0, -40, 280, 90, dmg, 28); a.follow = true; a.tick = 9; a.stun = 22; a.kbx = pface * 10; puffs(px, py, 14); break; }
            case 382: {
                for (int d = -1; d <= 1; d += 2) { Atk a = pa(px + d * 50, gy - 30, d * 8, 0, 80, 70, dmg, 74, 46, 15); a.pierce = true; a.face = d; a.kby = -8; }
                for (int i = 0; i < 6; i++) { Fx f = addFx(F_CRACK, px + rnd(-120, 120), gy, 0, 0, 160, rnd(30, 60), 0xFF2A1E14); f.rot = rnd(0, 6.28f); }
                boomBig(px, gy - 10, 0, dmg / 3f, 1.2f); break;
            }
            // ---------- 각성: 불꽃 ----------
            case 490: for (int i = 0; i < 5; i++) { Atk a = pa(hx, hy, pface * rnd(4, 7), rnd(-4, 3), 28, 28, dmg, 55, 160, 1); a.home = true; a.delay = i * 4; a.p1 = 1; a.pierce = false; } break;
            case 491: {
                Atk r = zone(px, py - 50, 280, 130, dmg / 3f, 75, 120, 12, 1); r.follow = true; r.oy = -50; r.ox = 0;
                for (int i = 0; i < 4; i++) pillarAt(px + (i < 2 ? -1 : 1) * (70 + (i % 2) * 70), dmg / 2f, 1, 0.8f);
                barrierT = 120; break;
            }
            case 494: startDash(dmg, 1, 15, 18, 60); break;
            // ---------- 각성: 빛 ----------
            case 500: { int n = 0; for (Enemy e : enemies) { if (e.dead || Math.abs(e.x - px) > 380 || n >= 6) continue; timer(e.x, e.y, 4 + n * 4, dmg, 6, 8, 1); n++; }
                for (int i = n; i < 6; i++) timer(px + pface * (70 + i * 40), gy, 4 + i * 4, dmg, 6, 8, 1); break; }
            case 501: beamAt(hx, hy, 640, 90, dmg, 6, 30); addFx(F_FLARE, hx, hy, 0, 0, 30, 160, 0xFFFFF4A0); flashT = 3; zoom = 1.08f; break;
            case 502: { int n = 0; for (Enemy e : enemies) { if (e.dead || Math.abs(e.x - px) > 400 || n >= 5) continue; timer(e.x, e.y, n * 6, dmg, 6, 3, 1); n++; }
                for (int i = n; i < 5; i++) timer(px + pface * (80 + i * 60), gy, i * 6, dmg, 6, 3, 1); break; }
            case 503: { float tx = targetX(180); timer(tx, gyAt(tx), 10, dmg, 6, 3, 3.2f); impactT = 14; impactC = 0xFFFFF4A0; flashT = 3; break; }
            case 504: { float ox = px; teleportTo(px + pface * 280);
                Fx t = addFx(F_BEAM, ox, py - 40, 0, 0, 16, 20, 0xFFFFF4A0); t.x2 = px; t.y2 = py - 40;
                Atk a = new Atk(); a.fromP = true; a.x = (ox + px) / 2; a.y = py - 38; a.w = Math.abs(px - ox) + 40; a.h = 80; a.dmg = dmg; a.life = 1; a.elem = 6; a.stun = 30; a.face = pface; a.src = slot; atks.add(a);
                for (int i = 0; i < 8; i++) { Fx g = addFx(F_GHOST, lerp(ox, px, i / 8f), py, 0, 0, 20, 0, 0xFFFFF4A0); g.pose = poseP(); g.face = pface; }
                break; }
            default: break;
        }
    }
    private int barrierT, grabT, ruinT, roomT; private float ruinDmg;

    private void beamAt(float hx, float hy, float len, float h, float dmg, int el, int life) {
        Atk a = new Atk();
        a.fromP = true; a.x = hx + pface * len / 2; a.y = hy; a.w = len; a.h = h; a.dmg = dmg; a.life = life; a.elem = el; a.kind = 21; a.face = pface; a.stun = 20; a.kbx = pface * 3; a.src = slot;
        a.tick = life > 16 ? 6 : 0; a.p1 = h / 34f;
        applyElem(a); atks.add(a);
        addFx(F_RING, hx, hy, 0, 0, 14, 30 * a.p1, ECOL[el]);
        shake = Math.max(shake, 5);
    }
    private void pillarAt(float x, float dmg, int el, float sz) {
        Atk a = new Atk();
        a.fromP = true; a.x = x; a.y = gyAt(x) - 60 * sz; a.w = 56 * sz; a.h = 130 * sz; a.dmg = dmg; a.src = slot;
        a.life = 44; a.tick = 10; a.elem = el; a.kind = 6; a.kby = -4; a.stun = 18; a.face = pface; a.p1 = sz;
        applyElem(a); atks.add(a);
        addFx(F_SCORCH, x, gyAt(x) + 1, 0, 0, 240, 40 * sz, 0xFF1A1410);
        shake = Math.max(shake, 4);
    }
    private void roarSmall() {   // 드래곤 평타 막타: 포효와 함께 번개
        addFx(F_RING, px + pface * 20, py - 56, 0, 0, 16, 60, 0xFFB04AFF);
        for (int i = 0; i < 3; i++) bolt(px + pface * 20, py - 56, px + pface * rnd(50, 110), py - rnd(10, 90), 9);
        Atk a = hitbox(60, -50, 110, 90, fruitDmg() * 0.6f, 1); a.elem = 3; a.stun = 24;
    }
    private void roar(float sz, float dmg) {
        for (int i = 0; i < 3; i++) addFx(F_RING, px + pface * 40, py - 60, 0, 0, 20 + i * 6, (80 + i * 50) * sz, 0xFFFFFFFF);
        for (Enemy e : enemies) if (!e.dead && Math.abs(e.x - px) < 260 * sz) { e.stun = Math.max(e.stun, (int) (80 * sz)); e.vx += Math.signum(e.x - px) * 4; }
        Atk a = hitbox(0, -40, 300 * sz, 120, dmg, 1); a.stun = 60;
        shake = 12; zoom = 1.06f;
    }

    // ----- 비행 (열매마다 다른 모습) -----
    private void startFly(int el, int k) {
        flyT = el == 6 ? 300 : 320; flyElem = el; pvy = el == 6 ? -14 : -7; pOnG = false;
        if (el == 6) { for (int i = 0; i < ltx.length; i++) { ltx[i] = px; lty[i] = py - 40; } flashT = 2; addFx(F_FLARE, px, py - 40, 0, 0, 14, 90, 0xFFFFF4A0); }
        else { addFx(F_RING, px, py - 30, 0, 0, 18, 50, ECOL[el]); elemPuff(px, py - 10, el, 14); }
    }
    private void flyFx() {
        switch (flyElem) {
            case 6:
                for (int i = ltx.length - 1; i > 0; i--) { ltx[i] = ltx[i - 1]; lty[i] = lty[i - 1]; }
                ltx[0] = px; lty[0] = py - 36;
                if (tick % 2 == 0) addFx(F_SPARK, px + rnd(-8, 8), py - 36 + rnd(-8, 8), -pvx * 0.15f + rnd(-1.5f, 1.5f), -pvy * 0.15f + rnd(-1.5f, 1.5f), 14, 0, 0xFFFFF4A0);
                if (Math.abs(pvx) + Math.abs(pvy) > 12 && tick % 3 == 0) addFx(F_SPARK, px, py - 36 + rnd(-20, 20), -pvx * 0.6f, 0, 8, 0, 0xFFFFFFFF);
                break;
            case 7: if (tick % 3 == 0) addFx(F_DRIP, px + rnd(-26, 26), py + 10, pvx * 0.2f, 1, 80, rnd(3, 6), 0xFFD8300E); break;
            case 1: {
                float[] ft = flameFeet();
                for (int i = 0; i < 3; i++) addFx(F_FIRE, ft[0] + rnd(-3, 3), ft[1] + rnd(-3, 3), ft[2] * rnd(2, 4), ft[3] * rnd(2, 4), rnd(10, 16), rnd(5, 9), 0);
                if (tick % 4 == 0) addFx(F_PUFF, ft[0], ft[1], ft[2] * 1.5f, ft[3] * 1.5f, 30, rnd(6, 10), 0xFF5A4A44);
                break;
            }
            case 4: if (tick % 2 == 0) addFx(F_PUFF, px + rnd(-10, 10), py + 4, -pvx * 0.3f + rnd(-1, 1), rnd(0.2f, 1), 26, rnd(4, 7), 0xFFD9B36A); break;
            case 13: if (tick % 2 == 0) addFx(F_PUFF, px - pface * rnd(20, 40), py - rnd(0, 20), -pvx * 0.2f, rnd(-0.5f, 0.3f), 34, rnd(7, 11), tick % 4 == 0 ? 0xFFB08AE0 : 0xFF9AC07A); break;
            case 9: if (tick % 4 == 0) addFx(F_DEBRIS, px + rnd(-14, 14), py + 12, rnd(-0.5f, 0.5f), 1, 40, rnd(2, 3), 0xFF4A3A5A); break;
            default: if (tick % 3 == 0) elemPuff(px - pface * 6, py - 8, flyElem, 1);
        }
    }
    /** 불꽃 비행: 발 끝 위치와 분사 방향 {x, y, dx, dy} */
    private float[] flameFeet() {
        float L = pose[LT];
        float hx = px, hy = py - 26 + 0;
        float dx = sin(L) * pface, dy = cos(L);
        return new float[]{hx + dx * 28, hy + dy * 28, dx, dy};
    }
    /** 비행 탈것/날개: 몸 뒤(behind=true) 또는 몸 앞 */
    private void drawFlyRide(Canvas c, boolean behind) {
        if (flyT <= 0 || morph > 0) return;
        float t = tick;
        switch (flyElem) {
            case 6: {    // 빛: 사람 형체 없이 빛줄기 그 자체
                if (!behind) return;
                for (int i = ltx.length - 1; i >= 1; i--) {
                    float k = 1 - i / (float) ltx.length;
                    astroke(30 * k + 2); acol(0xFFFFD84A, (int) (90 * k)); c.drawLine(ltx[i], lty[i], ltx[i - 1], lty[i - 1], ap);
                    astroke(12 * k + 1); acol(0xFFFFF4C0, (int) (200 * k)); c.drawLine(ltx[i], lty[i], ltx[i - 1], lty[i - 1], ap);
                    astroke(4 * k + 1); acol(0xFFFFFFFF, (int) (255 * k)); c.drawLine(ltx[i], lty[i], ltx[i - 1], lty[i - 1], ap);
                }
                float sp = (float) Math.hypot(pvx, pvy), an = sp > 1 ? (float) Math.atan2(pvy, pvx) : 0;
                float stretch = 1 + Math.min(sp / 8f, 2.2f);
                c.save(); c.translate(px, py - 36); c.rotate((float) Math.toDegrees(an));
                glowE(c, 0, 0, 34 * stretch, 26, 0xFFFFE070, 255);
                glowE(c, 0, 0, 18 * stretch, 13, 0xFFFFFFFF, 255);
                for (int i = 0; i < 6; i++) { float r = t * 0.3f + i * 1.05f; astroke(1.6f); acol(0xFFFFF8D0, 200); c.drawLine(0, 0, cos(r) * 30, sin(r) * 30, ap); }
                c.restore();
                glow(c, px, py - 36, 60, 0xFFFFE070, 120);
                break;
            }
            case 1: {    // 불꽃: 두 발에서 불기둥을 뿜는다
                if (!behind) return;
                float[] ft = flameFeet();
                float ang = (float) Math.atan2(ft[3], ft[2]);
                for (int L = 0; L < 3; L++) {
                    float len = (46 - L * 12) * (1 + 0.15f * sin(t * 0.9f + L)), w = 11 - L * 3;
                    c.save(); c.translate(ft[0], ft[1]); c.rotate((float) Math.toDegrees(ang));
                    path.reset(); path.moveTo(-2, -w * 0.6f);
                    path.quadTo(len * 0.5f, -w - sin(t * 0.7f) * 3, len, 0);
                    path.quadTo(len * 0.5f, w + sin(t * 0.8f) * 3, -2, w * 0.6f); path.close();
                    fill(); col(L == 0 ? 0xFFE8401A : L == 1 ? 0xFFFF9A2A : 0xFFFFF0A0, 235); c.drawPath(path, pt);
                    c.restore();
                }
                glow(c, ft[0], ft[1], 22, 0xFFFF8A2A, 220);
                break;
            }
            case 7: {   // 마그마: 끈적한 용암 보드
                if (behind) return;
                magmaBlob(c, px, py + 8, 42, 12, 0, t);
                break;
            }
            case 9: {   // 중력: 떠 있는 바위 + 도는 중력 고리
                if (behind) {
                    c.save(); c.translate(px, py + 14); c.scale(1, 0.32f);
                    for (int i = 0; i < 2; i++) { astroke(2); acol(ECOL[9], 170); c.drawCircle(0, 0, 40 + i * 12 + sin(t * 0.1f + i) * 3, ap); }
                    c.restore();
                    return;
                }
                glowE(c, px, py + 14, 46, 16, ECOL[9], 140);
                rock(c, px, py + 16, 30, 12, 0.3f, 0xFF4A3A5A);
                for (int i = 0; i < 3; i++) { float r = t * 0.06f + i * 2.1f; float rx = px + cos(r) * 48, ry = py + 14 + sin(r) * 14; if (sin(r) > 0) rock(c, rx, ry, 6, 5, r, 0xFF5A4A6A); }
                break;
            }
            case 4: {   // 모래: 하반신이 회오리 모래바람
                if (behind) return;
                for (int i = 0; i < 9; i++) {
                    float u = i / 8f, yy = py - 24 + u * 40, ww = 10 + u * 20 + sin(t * 0.3f + i) * 3, off = sin(t * 0.25f + i * 0.9f) * 6 * u;
                    fill(); col(i % 2 == 0 ? 0xFFD9B36A : 0xFFC09A52, 225); c.drawOval(new RectF(px + off - ww, yy - 5, px + off + ww, yy + 5), pt);
                }
                stroke(1.2f); col(0xFFF2DCA0, 200);
                for (int i = 0; i < 4; i++) { float yy = py - 18 + i * 10, r = t * 0.4f + i; c.drawLine(px - 8 - i * 4 + sin(r) * 4, yy, px + 8 + i * 4 + sin(r) * 4, yy + 2, pt); }
                break;
            }
            case 13: {  // 가스: 램프 요정처럼 하반신이 연기 꼬리
                if (behind) return;
                for (int L = 0; L < 2; L++) {
                    path.reset(); path.moveTo(px - 13, py - 30);
                    float tx = px - pface * (56 + L * 12) + sin(t * 0.1f) * 6, ty = py + 18 + sin(t * 0.13f + L) * 8;
                    path.cubicTo(px - 22, py + 2, px - pface * 14, py + 30, tx, ty);
                    path.cubicTo(px + pface * 14, py + 14, px + 22, py - 4, px + 13, py - 30); path.close();
                    fill(); col(L == 0 ? 0xFF8A6AC0 : 0xFF9AC07A, L == 0 ? 220 : 170); c.drawPath(path, pt);
                }
                for (int i = 0; i < 4; i++) { float r = t * 0.12f + i * 1.6f; fill(); col(0xFFB08AE0, 150); c.drawCircle(px + cos(r) * 14, py - 6 + sin(r) * 8, 7 - i, pt); }
                break;
            }
            case 15: case 16: case 17: break;
        }
        if (behind && (flyElem == 1 || flyElem == 18) && (fruit == F_DRAGON || fruit == F_EREBUS)) { /* 날개만 */ }
    }

    // ----- 변신 -----
    private void toggleMorph() {
        if (morph > 0) { endMorph(); return; }
        morph = fruit; morphAnim = 30; streamT = 0;
        if (morph == F_DRAGON || morph == F_EREBUS) { pvy = -6; pOnG = false; }
        int c = morph >= 19 ? BEAST_C2[zIdx(morph)] : morph == F_DRAGON ? 0xFFB04AFF : morph == F_EREBUS ? 0xFF5AD8FF : morph == F_VENOM ? 0xFFC8203A : 0xFFC8A060;
        if (morphFlies()) { pvy = -6; pOnG = false; }
        addFx(F_LINES, px, py - 50, 0, 0, 16, 170, c);
        for (int i = 0; i < 40; i++) { float an = rnd(0, 6.28f); addFx(F_PUFF, px, py - 40, cos(an) * rnd(2, 7), sin(an) * rnd(2, 5), rnd(30, 50), rnd(10, 18), morph == F_VENOM ? 0xFF8A1A2A : morph == F_EREBUS ? 0xFF10141E : morph == F_DRAGON ? 0xFF6A2AA8 : 0xFFE8E0D0); }
        impactT = 14; impactC = c; zoom = 1.12f; shake = 12;
        showToast(morph >= 19 ? ro(FS_NAME[morph][3].replace("변신: ", "")) + " 변신했어요" : morph == F_DRAGON ? "드래곤으로 변신했어요" : morph == F_EREBUS ? "에레보스로 변신했어요" : morph == F_VENOM ? "베놈 데몬으로 변신했어요" : "알로사우루스로 변신했어요", 20);
        java.util.Arrays.fill(cd[2], 0);
    }
    private void endMorph() {
        if (morph == 0) return;
        for (int i = 0; i < 24; i++) { float an = rnd(0, 6.28f); addFx(F_PUFF, px, py - 40, cos(an) * rnd(2, 6), sin(an) * rnd(2, 4), rnd(24, 40), rnd(8, 14), 0xFFE8E0D0); }
        morph = 0; diveT = 0; streamT = 0; cd[2][3] = 600;
        showToast("원래 모습으로 돌아왔어요", 16);
    }
    private boolean morphFlies() { return morph == F_DRAGON || morph == F_EREBUS || morph == 42 || morph == 45; }
    private void updMorph() {
        if (grabT > 0) {
            grabT--;
            for (Enemy e : enemies) if (!e.dead && !isBoss(e.type) && e.type != SEA_T && Math.abs(e.x - (px + pface * 30)) < 46 && Math.abs(e.y - py) < 80) { e.x = px + pface * 30; e.vx = pvx; e.stun = Math.max(e.stun, 20); }
            if (tick % 2 == 0) addFx(F_FIRE, px + rnd(-10, 10), py - rnd(10, 60), -pface * 2, rnd(-1, 0), 16, rnd(5, 9), 0);
        }
        if (ruinT > 0 && --ruinT == 0) {
            Atk a = zone(px, py - 70, 170, 170, ruinDmg / 6f, 49, 60, 7, 18); a.col = 0xFF1A2A3A; a.p1 = 1.2f; a.follow = true; a.ox = 0; a.oy = -70; a.stun = 18; a.kby = -3;
            timer(px, py - 60, 58, ruinDmg, 18, 1, 1.8f); spinT = 40;
        }
        if (morph == 0) return;
        if (fruit != morph) { morph = 0; return; }
        if (morphAnim > 0) morphAnim--;
        en -= 0.12f;
        if (en <= 0) { en = 0; endMorph(); return; }
        if (biteT > 0) biteT--;
        if (diveT > 0) {
            diveT--;
            pvx = pface * 9; pvy = 14;
            if (tick % 2 == 0) addFx(F_SPEED, px - pface * 40, py - rnd(20, 90), 0, 0, 10, 0, morph == F_EREBUS ? 0xFF5AD8FF : 0xFFFF9A3A);
            if (py >= gyAt(px) - 2 || diveT == 0) {
                diveT = 0; pvy = -9;
                boomBig(px + pface * 40, gyAt(px) - 20, morph == F_EREBUS ? 18 : 1, diveDmg, 2);
                for (int i = 0; i < 6; i++) { Fx f = addFx(F_CRACK, px + rnd(-120, 120), gyAt(px), 0, 0, 160, rnd(30, 60), 0xFF2A1E14); f.rot = rnd(0, 6.28f); }
            }
        }
    }

    // ================= 이펙트 =================
    private static final int F_SPARK = 0, F_RING = 1, F_SLASH = 2, F_FIRE = 3, F_SHARD = 4, F_BOLT = 5, F_PUFF = 6, F_SPEED = 7, F_STAR = 8, F_BEAM = 9, F_SNOW = 10, F_GHOST = 11, F_FLARE = 12, F_SMOKE = 13, F_DEBRIS = 14, F_SCORCH = 15, F_DRIP = 16, F_CRACK = 17,
            F_SNOWJET = 18, F_MUSH = 19, F_TENDRIL = 20, F_MIRROR = 21, F_AIRCRACK = 22, F_SCRCRACK = 23, F_BITE = 24, F_LINES = 25;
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
            int mt = mobOf(i);
            for (int k = 0; k < 4; k++) addSpawn(mt, x0 + 460 + k * 110, x0 + 400, x0 + 860);           // 1무리
            for (int k = 0; k < 3; k++) addSpawn(mt, x0 + 980 + k * 120, x0 + 940, x0 + 1300);          // 2무리
            int bi = 0;
            for (int t = 13; t < NE; t++) if (isBoss(t) && EISL[t] == i) { addSpawn(t, x0 + 1420 + bi * 220, x0 + 1380 + bi * 200, islX1(i) - 80); bi++; }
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
        addNpc(12, 210, K_STYLE, 4); addNpc(12, 330, K_AWAKE, 0);
        addNpc(13, 210, K_MARKET, 0); addNpc(13, 270, K_SWORD, 8); addNpc(13, 330, K_STYLE, 5); addNpc(13, 390, K_GACHA, 0);
        addNpc(15, 210, K_SWORD, 10); addNpc(17, 210, K_SWORD, 9);
        addNpc(21, 210, K_MARKET, 0); addNpc(21, 270, K_AWAKE, 0); addNpc(21, 330, K_SWORD, 11); addNpc(21, 390, K_GACHA, 0);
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
    private boolean flatProps;
    private void col(int c, int a) { pt.setColor(c); pt.setAlpha(flatProps && c == INK && pt.getStyle() == Paint.Style.STROKE ? 0 : a); }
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
        split(sp.getString("bag", ""), bag); awk = sp.contains("awkL") ? sp.getLong("awkL", 0) : sp.getInt("awk", 0);
        if (fruit > NF) fruit = 0;
    }
    public void save() {
        sp.edit().putInt("lv", lv).putInt("exp", exp).putInt("beli", beli).putInt("pts", pts)
                .putInt("mel", sMel).putInt("def", sDef).putInt("swd", sSwd).putInt("fru", sFru)
                .putInt("fruit", fruit).putInt("swo", swordOwn).putInt("sw", sword).putInt("sto", styleOwn).putInt("st", style)
                .putInt("bto", boatOwn).putInt("bt", boat)
                .putBoolean("buso", hasBuso).putBoolean("obs", hasObs).putBoolean("soru", hasSoru)
                .putInt("spi", spawnIsl).putInt("isl", lastIsland)
                .putInt("qt", qTarget).putInt("qn", qNeed).putInt("qp", qProg).putInt("qx", qExp).putInt("qb", qBeli)
                .putString("mf", join(mFruit)).putString("ms", join(mSword)).putString("mst", join(mStyle))
                .putString("bag", join(bag)).putLong("awkL", awk).apply();
    }
    private void resetSave() {
        lv = 1; exp = 0; beli = 0; pts = 0; sMel = sDef = sSwd = sFru = 0; fruit = 0; swordOwn = 0; sword = 0; styleOwn = 1; style = 0;
        boatOwn = 1; boat = 0; hasBuso = hasObs = hasSoru = false; busoOn = obsOn = false;
        spawnIsl = 0; lastIsland = 0; qTarget = -1; qProg = 0; slot = 0;
        java.util.Arrays.fill(mFruit, 0); java.util.Arrays.fill(mSword, 0); java.util.Arrays.fill(mStyle, 0);
        java.util.Arrays.fill(bag, 0); awk = 0; morph = 0;
        save();
    }
    private int maxHp() { return 100 + sDef * 15 + lv * 4; }
    private boolean awakened() { return fruit > 0 && (awk & (1L << fruit)) != 0 && canAwaken(fruit); }
    private boolean awakened2() { return awakened() && aw2Idx(fruit) >= 0; }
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
    private float joyAxisY() { return joyId < 0 ? 0 : clamp((joyY - joyBY) / 42f, -1, 1); }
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
        if (--marketT <= 0) { rollMarket(); if (state == PLAY) showToast("암시장에 새 물건이 들어왔어요", 16); }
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
            if (--deadT <= 0) { respawnPlayer(); state = PLAY; showToast(ISL[spawnIsl] + "에서 다시 시작해요", 18); }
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
        morph = 0; streamT = 0; diveT = 0; castSid = 0; dodgeT = 0; barrierT = 0;
        atks.clear();
    }

    // ================= 플레이어 =================
    /** 공중 점프 횟수: 레벨 비례 (Lv1 1회 → Lv2250 10회) */
    private int maxAirJumps() { return 1 + lv / 250; }
    private boolean busy() { return atkT > 0 || castT > 0 || rapidT > 0 || spinT > 0 || skDashT > 0 || (streamT > 0 && streamSid != 154 && streamSid != 354) || diveT > 0; }
    private float mouthX() {
        if (morph >= 19) return px + pface * beastHead()[0];
        if (morph == F_DRAGON) return px + pface * 122;
        if (morph == F_EREBUS) return px + pface * 82;
        if (morph == F_VENOM) return px + pface * 26;
        if (morph == F_TREX) return px + pface * 96;
        return px + pface * 14;
    }
    private float mouthY() {
        if (morph >= 19) return py + beastHead()[1];
        if (morph == F_DRAGON) return py - 84;
        if (morph == F_EREBUS) return py - 128;
        if (morph == F_VENOM) return py - 130;
        if (morph == F_TREX) return py - 116;
        return py - 62;
    }

    private void upPlayer() {
        pT++;
        if (pInv > 0) pInv--;
        if (dashCd > 0) dashCd--;
        if (comboWin > 0) comboWin--;
        if (atkDelay > 0) atkDelay--;
        for (int[] r : cd) for (int k = 0; k < NS; k++) if (r[k] > 0) r[k]--;
        if (buffT > 0) buffT--; if (auraT > 0) auraT--; if (barrierT > 0) barrierT--; if (roomT > 0) roomT--;
        if (dodgeT > 0) { dodgeT--; if (dodgeT % 3 == 0) ghost(); }
        if ((Math.abs(pvx) > 6.5f || flyT > 0 && flyElem != 6 && Math.abs(pvx) > 4) && morph == 0 && tick % 3 == 0) ghost();   // 빠를 때 잔상
        updMorph();
        if (morph > 0) slot = 2;
        if (busoOn) { en -= 0.08f; if (en <= 0) { en = 0; busoOn = false; showToast("기력이 다 떨어졌어요", 16); } }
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
            float tv = morph > 0 ? jx * (morphFlies() ? 6 : 3.4f) * (busy() ? 0.4f : 1) : flyT > 0 ? jx * (flyElem == 6 ? 24 : flyElem == 1 ? 9 : 6.5f) : jx * 3.6f * (water ? (fruit == 0 ? 0.7f : 0.4f) : 1f) * (busy() ? 0.25f : 1f);
            pvx += (tv - pvx) * (flyT > 0 && flyElem == 6 ? 0.4f : 0.3f);
            if (Math.abs(jx) > 0.2f && !busy()) pface = jx > 0 ? 1 : -1;
        }

        if (edge[B_JUMP] && pHurt <= 0) {
            if (onBoat) { onBoat = false; pvy = -10.5f; puffs(px, py, 3); }
            else if (flyT > 0) { flyT = 0; }
            else if (morphFlies()) { pvy = -6; }
            else if (pOnG || (water && fruit == 0)) { pvy = -10.5f; pOnG = false; puffs(px, py, 4); }
            else if (airJumps < maxAirJumps()) { airJumps++; pvy = -9f; addFx(F_RING, px, py, 0, 0, 14, 10, 0xFFFFFFFF); puffs(px, py, 2); }
        }
        if (edge[B_DASH] && dashT <= 0 && pHurt <= 0 && !busy() && !onBoat) { dashT = hasSoru ? 10 : 9; pInv = Math.max(pInv, dashT); }
        if (edge[B_BUSO] && hasBuso) { busoOn = !busoOn; if (busoOn) { addFx(F_RING, px, py - 36, 0, 0, 16, 40, 0xFF7A3AA8); showToast("무장색 패기 발동", 18); } }
        if (edge[B_OBS] && hasObs) { obsOn = !obsOn; showToast(obsOn ? "견문색 패기 켜짐 (회피 " + obsLeft + "회)" : "견문색 패기 꺼짐", 16); }

        if (onBoat) {
            px = clamp(px + pvx, seaLo(), seaHi());
            py = DECK + sin(tick * 0.08f) * 1.2f; pvy = 0; pOnG = true; airJumps = 0;
            if (!inSea(px)) {
                onBoat = false; py = 0;
                int s = seaAt(px - pface * 40);
                boatX = s >= 0 ? clamp(px - pface * 40, islX1(s) + 30, islX0(s + 1) - 30) : -1;
                pvx *= 0.3f;
            } else boatX = px;
        } else {
            boolean fly = dashT > 0 || skDashT > 0;
            if (morphFlies() && diveT <= 0) {
                fly = true;
                pvy += (((morph == F_EREBUS ? -24 : -60) + sin(tick * 0.05f) * 6) - py) * 0.05f; pvy *= 0.86f;
            } else if (flyT > 0) {
                flyT--; fly = true;
                float jy = joyAxisY(), vs = flyElem == 6 ? 20 : flyElem == 1 ? 8 : 5.5f;
                if (Math.abs(jy) > 0.25f) pvy += (jy * vs - pvy) * (flyElem == 6 ? 0.4f : 0.25f);   // 위아래도 자유롭게
                else { pvy *= 0.8f; pvy += sin(tick * 0.07f) * 0.08f; if (py > -60) pvy += (-70 - py) * 0.03f; }
                if (py > -16 && pvy > 0) pvy *= 0.3f;
                flyFx();
                if (flyT == 0) showToast("비행이 끝났어요", 14);
            }
            if (diveT > 0) fly = true;
            if (!fly) pvy += water && fruit == 0 ? G * 0.3f : G;
            if (spinT > 0 && pvy > 1) pvy = 1;
            px = clamp(px + pvx, seaLo(), seaHi());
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
            if (waterTick == 1) showToast("열매 능력자는 수영을 못 해요. 선원에게 배를 받으세요", 15);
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

        if (edge[B_S1] && morph == 0) slot = 0;
        if (edge[B_S2] && morph == 0) { if (ownSword()) slot = 1; else showToast("검이 없어요. 시작의 섬 카타나 상인에게서 살 수 있어요", 15); }
        if (edge[B_S3]) { if (fruit != 0) slot = 2; else showToast("열매가 없어요. 암시장, 뽑기, 땅에 떨어진 열매로 구할 수 있어요", 14); }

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
            } else if (slot == 2 && morph > 0) {
                float md = fruitDmg() * 1.6f;
                if (morph == F_TREX) { a = hitbox(90, -54, 110, 80, md, 1); biteT = 14; addFx(F_BITE, px + pface * 100, py - 58, 0, 0, 14, 40, 0xFFFFFFFF); }
                else if (morph == F_VENOM) { a = hitbox(70, -60, 110, 90, md, 1); a.elem = 17; for (int i = 0; i < 8; i++) addFx(F_PUFF, px + pface * 80, py - 50, pface * rnd(1, 4), rnd(-3, 2), 26, rnd(6, 10), 0xFF9A3AC8); }
                else if (morph >= 19) {
                    float[] hd = beastHead(); int bc = BEAST_C2[zIdx(morph)];
                    a = hitbox(hd[0] - 10, hd[1] / 2, 130, Math.abs(hd[1]) + 50, md, 1); a.elem = F_ELEM[morph]; biteT = 12;
                    for (int i = 0; i < 3; i++) { Fx f = addSlash(px + pface * hd[0], py + hd[1] + 8 + i * 14, comboStep % 2 == 0 ? 0.5f : -0.5f, 54, i == 1 ? 0xFFFFFFFF : bc); f.face = pface; }
                    if (morph == 28) addFx(F_RING, px + pface * hd[0], py + hd[1], 0, 0, 14, 80, 0xFFFFD86A);
                }
                else {
                    boolean blk = morph == F_EREBUS;
                    float mx = mouthX() - px, my = mouthY() - py;
                    a = hitbox(Math.abs(mx) - 10, my / 2, 140, Math.abs(my) + 50, md, 1); a.elem = blk ? 18 : 1; biteT = 10;
                    for (int i = 0; i < 3; i++) { Fx f = addSlash(mouthX() - pface * 6, mouthY() + 4 + i * 18, 0.2f, 50, blk ? 0xFF5AD8FF : 0xFFFF9A3A); f.face = pface; }
                }
                shake = Math.max(shake, 4);
            } else if (slot == 2 && (fruit == F_DRAGON || fruit == F_EREBUS)) {
                boolean er = fruit == F_EREBUS;
                if (er && last) {          // 에레보스 막타: 적 위로 순간이동해서 내려찍기
                    Enemy e = nearE(220);
                    if (e != null) { px = e.x - pface * 8; py = Math.min(py, e.y - 70); pvy = 10; addFx(F_FLARE, px, py - 40, 0, 0, 10, 50, 0xFF5AD8FF); }
                    a = hitbox(10, -10, 90, 110, fruitDmg() * 1.1f, 1); a.kby = 6;
                } else a = hitbox(34, -36, 56, 44, fruitDmg() * 0.75f, 1);
                a.elem = er ? 18 : 1;
                for (int i = 0; i < 3; i++) { Fx f = addSlash(px + pface * 32, py - 48 + i * 10, comboStep % 2 == 0 ? 0.5f : -0.5f, 30, er ? 0xFF5AD8FF : 0xFFFF9A3A); f.face = pface; }
                if (!er && last) { roarSmall(); }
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
    private int[] skillDef(int k) {
        if (slot == 0) return ST[style][k];
        if (slot == 1) return SW_SK[sword][k];
        if (morph > 0) return morph >= 19 ? MS2[zIdx(morph)][k] : MS[morph - F_DRAGON][k];
        if (awakened2() && morph == 0) { int[] b = fruit >= 19 ? FS[fruit][k] : FS[fruit][k]; return b[0] == P_NONE ? b : new int[]{b[0], b[1] * 3 / 2, b[2] * 4 / 5, b[3]}; }
        if (awakened() && awIdx(fruit) >= 0) return AWS[awIdx(fruit)][k];
        return FS[fruit][k];
    }
    private String skillName(int k) {
        if (slot == 0) return ST_NAME[style][k];
        if (slot == 1) return k < 2 ? SW_NAME[sword][k] : "";
        if (morph > 0) return morph >= 19 ? MS2_NAME[zIdx(morph)][k] : MS_NAME[morph - F_DRAGON][k];
        if (awakened() && morph == 0) { String n = awName(fruit, k); if (!n.isEmpty()) return n; }
        return FS_NAME[fruit][k];
    }
    private String skillKey(int k) { return slot == 2 && morph == 0 ? fKeys(fruit).substring(k, k + 1) : "ZXCVE".substring(k, k + 1); }
    private int slotStat() { return slot == 0 ? sMel : slot == 1 ? sSwd : sFru; }
    private String statName() { return slot == 0 ? "근접" : slot == 1 ? "검" : "열매"; }
    private boolean hasSkill(int k) { return skillDef(k)[0] != P_NONE; }
    private void useSkill(int k) {
        int[] d = skillDef(k);
        if (d[0] == P_NONE || cd[slot][k] > 0) return;
        if (slotStat() < d[3] && !(slot == 2 && morph > 0)) { showToast(skillName(k) + ": " + statName() + " 스탯 " + d[3] + " 이상 필요해요 (지금 " + slotStat() + ")", 15); return; }
        int cost = k == 0 ? 10 : k == 1 ? 15 : k == 2 ? 25 : k == 3 ? 35 : 20;
        if (en < cost) { showToast("기력이 부족해요", 16); return; }
        int elem = slot == 0 ? STYLE_ELEM[style] : slot == 1 ? SWORD_ELEM[sword] : F_ELEM[fruit];
        float base = slot == 0 ? fistDmg() : slot == 1 ? swordDmg() : fruitDmg();
        float dmg = base * d[1] / 10f * (buffT > 0 ? 1.25f : 1f);
        en -= cost; cd[slot][k] = d[2];
        if (dNoCd) { cd[slot][k] = 0; en += cost; }
        skillFlash(k, elem);
        // 스킬 발동: 발밑 충격파 + 방사 속도선
        int sc2 = elem > 0 ? ECOL[elem] : 0xFFFFFFFF;
        for (int i = 0; i < 5; i++) addFx(F_PUFF, px + rnd(-14, 14), py - 2, rnd(-3, 3), rnd(-1, 0), rnd(14, 20), rnd(4, 7), 0xFFE8E0D0);   // 발밑 먼지
        for (int i = 0; i < 6; i++) { float an = rnd(0, 6.28f); addFx(F_SPARK, px + cos(an) * 20, py - 40 + sin(an) * 20, cos(an) * 7, sin(an) * 7, 10, 0, i % 2 == 0 ? sc2 : 0xFFFFFFFF); }
        zoom = Math.max(zoom, 1.02f + k * 0.01f);
        castSid = 0;
        if (slot == 2) { fruitUse(k, d, dmg, elem); return; }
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
                showToast("아쥬르 플레임: 잠시 공격력이 올라가요", 17); break;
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
        if (a.elem == 21 || a.elem == 23 || a.elem == 24 || a.elem == 32) a.stun = Math.max(a.stun, 40);   // 매혹·실·염력·자장가: 묶기
        if (a.elem == 27 || a.elem == 28) { a.kbx = a.face * 10; a.kby = -5; }
        if (a.elem == 33) { a.stun = Math.max(a.stun, 16); }
    }

    private void updSkills() {
        updStream();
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
        if (castSid > 0) { int sid = castSid; castSid = 0; int n0 = atks.size(); fruitCast(sid, el, dmg); aimNew(n0); return; }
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
                float ox = px, nx = clamp(px + pface * 230, seaLo(), seaHi());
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
        addFx(F_RING, x, y, 0, 0, 16, 60, el == 9 ? ECOL[9] : el == 7 ? 0xFFE0300E : el == 0 || el == 8 || el == 1 ? 0xFFFFC14D : ECOL[el]);
        puffs(x, y + 20, 5);
        shake = 9;
    }

    private void hurtPlayer(float d, int dir, boolean silent) {
        if (state != PLAY || dGod) return;
        if (!silent && pInv > 0) return;
        if (!silent && hasObs && obsOn && obsLeft > 0) {
            obsLeft--; obsRegen = 0;
            txt(px, py - 72, "회피 (" + obsLeft + ")", 0xFF9FE6FF, 14); pInv = 18;
            dodgeT = 16; dodgeDir = dir == 0 ? -pface : dir; pvx = dodgeDir * 7; if (pOnG) pvy = -3;
            ghost(); addFx(F_RING, px, py - 40, 0, 0, 14, 40, 0xFF9FE6FF);
            ghost();
            return;
        }
        if (morph > 0) d *= 0.65f;
        if (barrierT > 0) d *= 0.5f;
        int dm = Math.max(1, Math.round(d));
        php -= dm;
        txt(px, py - 72, "-" + fmt(dm), DMG, 17);
        if (!silent) {
            pInv = 34; pHurt = 14; pvx = dir * (onBoat ? 1.5f : 5); if (!onBoat) pvy = -3.5f;
            atkT = castT = rapidT = spinT = skDashT = 0; streamT = 0; castSid = 0;
            if (morph > 0) { pHurt = 4; pvx *= 0.3f; }
            shake = Math.max(shake, 7);
            for (int i = 0; i < 6; i++) addFx(F_SPARK, px, py - 36, -dir * rnd(1, 5), rnd(-4, 2), 12, 0, DMG);
        }
        if (php <= 0) { php = 0; state = DEAD; deadT = 140; showToast("쓰러졌어요…", 30); }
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
            showToast("해왕류가 나타났어요!", 24); shake = 10;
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
                showToast(ISL[i] + "에 열매가 떨어졌어요!", 18);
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
        int want = r < 0.01f ? 5 : r < 0.04f ? 4 : r < 0.16f ? 3 : r < 0.40f ? 2 : r < 0.68f ? 1 : 0;
        ArrayList<Integer> c = new ArrayList<>();
        for (int i = 1; i <= NF; i++) if (F_RAR[i] == want) c.add(i);
        if (c.isEmpty()) for (int i = 1; i <= NF; i++) if (F_RAR[i] <= want) c.add(i);
        return c.get(rng.nextInt(c.size()));
    }

    private void upEnemy(Enemy e) {
        if (!e.dead && Math.abs(e.x - px) > 2400) return;      // 멀리 있는 섬은 쉰다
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
        if (e.clone) { cloneAI(e); return; }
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
        if (a.elem == 1 || a.elem == 7 || a.elem == 13 || a.elem == 33) { e.burn = a.elem == 7 ? 6 : 4; e.burnT = 30; e.burnEl = a.elem; e.burnDmg = Math.max(1, Math.round(a.dmg * (a.elem == 7 ? 0.25f : 0.15f))); }
        if (a.freeze > 0) e.freeze = boss ? a.freeze / 3 : a.freeze;
        if (a.elem == 4 || a.elem == 14) e.slow = 150;
        float hx = e.x - a.face * 6, hy = e.y - 40 * e.s;
        addFx(F_STAR, hx, hy, 0, 0, 8, crit ? 18 : 12, a.elem > 0 ? ECOL[a.elem] : 0xFFFFFFFF);
        addFx(F_FLARE, hx, hy, 0, 0, 10, crit ? 46 : 30, a.elem > 0 ? ECOL[a.elem] : 0xFFFFD8A0);
        for (int i = 0; i < (crit ? 10 : 6); i++) addFx(F_SPARK, hx, hy, a.face * rnd(2, 8), rnd(-5, 3), 14, 0, a.elem > 0 ? ECOL[a.elem] : INK);
        if (crit) { zoom = Math.max(zoom, 1.05f); flashT = 3; }
        if (a.elem > 0) elemPuff(hx, hy, a.elem, 4);
        // 타격 연출: 하얀 베기선 + 충격 고리 + 먹물 튀김
        int ec = a.elem > 0 ? ECOL[a.elem] : 0xFFFFFFFF;
        Fx sl = addSlash(hx, hy, rnd(-0.9f, 0.9f), crit ? 110 : 76, 0xFFFFFFFF); sl.face = a.face;
        if (crit || boss) { Fx s2 = addSlash(hx, hy, rnd(-0.9f, 0.9f) + 1.57f, crit ? 90 : 60, ec); s2.face = -a.face; }
        addFx(F_LINES, hx, hy, 0, 0, 8, crit ? 90 : 56, ec);
        for (int i = 0; i < (crit ? 4 : 2); i++) addFx(F_PUFF, hx, hy, a.face * rnd(1, 5), rnd(-3, 1), rnd(12, 18), rnd(3, 5), 0xFF111111);
        txt(e.x + rnd(-6, 6), e.y - 74 * e.s, (crit ? "!" : "") + fmt(dm), crit ? 0xFFFFD23A : 0xFFFFFFFF, crit ? 21 : 16);
        hitStop = crit ? 5 : 2;
        shake = Math.max(shake, crit ? 6 : 3);
        if (e.hp <= 0) killEnemy(e, a.face);
    }

    private void killEnemy(Enemy e, int dir) {
        e.dead = true; e.dt = 0; e.vx = dir * 5; e.vy = e.type == SEA_T ? 0 : -6; e.freeze = 0; e.burn = 0;
        boolean boss = isBoss(e.type) || e.type == SEA_T;
        if (e.clone) {
            awk |= 1L << e.cf; save();
            showToast(FRUIT[e.cf] + " 각성 완료! 새 기술을 쓸 수 있어요", 18);
            impactT = 14; impactC = ECOL[F_ELEM[e.cf]]; zoom = 1.12f; flashT = 3;
            return;
        }
        // 처치 연출: 충격파 + 방사 섬광 + 먹물 폭발
        float kx = e.x, ky = e.y - 40 * e.s;
        addFx(F_LINES, kx, ky, 0, 0, 12, boss ? 200 : 120, 0xFFFFD23A);
        addFx(F_FLARE, kx, ky, 0, 0, 12, boss ? 120 : 70, 0xFFFFF4D0);
        for (int i = 0; i < (boss ? 12 : 6); i++) { float an = rnd(0, 6.28f), sp = rnd(3, 7); addFx(F_SPARK, kx, ky, cos(an) * sp, sin(an) * sp, rnd(8, 13), 0, i % 2 == 0 ? 0xFFFFFFFF : 0xFFFFD23A); }
        for (int i = 0; i < (boss ? 14 : 7); i++) addFx(F_PUFF, kx, ky, rnd(-5, 5), rnd(-5, 2), rnd(20, 34), rnd(6, 12), 0xFF111111);
        hitStop = Math.max(hitStop, boss ? 10 : 4); shake = Math.max(shake, boss ? 12 : 5); zoom = Math.max(zoom, boss ? 1.1f : 1.03f);
        if (boss) { impactT = 10; impactC = 0xFFFFD23A; }
        int gx = expOf(e), gb = beliOf(e);
        addExp(gx); beli = (int) Math.min(Integer.MAX_VALUE, (long) beli + gb);
        txt(e.x, e.y - 96 * e.s, "+" + fmt(gx) + " XP", 0xFF7FE3FF, 13);
        txt(e.x, e.y - 82 * e.s, "+" + fmt(gb) + " B", EXPY, 13);
        // 숙련도
        int mg = boss ? 5 : 1;
        if (lastSlotHit == 0) mStyle[style] += mg; else if (lastSlotHit == 1) mSword[sword] += mg; else if (fruit > 0) mFruit[fruit] += mg;
        if (boss) {
            showToast(EN[e.type] + " 격파!", 26);
            if (SWORD_DROP[e.type] >= 0 && rng.nextFloat() < 0.15f) {
                int s = SWORD_DROP[e.type];
                if ((swordOwn & (1 << s)) == 0) { swordOwn |= 1 << s; showToast(SWORD[s] + " 획득! (보스 드롭)", 24); }
            }
            if (rng.nextFloat() < 0.04f) { pickFruit = rollFruit(); menu = M_FRUIT; clearHeld(); showToast("보스가 열매를 떨어뜨렸어요!", 20); }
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
                if (a.home && a.fromP) {          // 유도
                    Enemy e = null; float bd = 320;
                    for (Enemy q : enemies) { if (q.dead) continue; float d = Math.abs(q.x - a.x) + Math.abs(q.y - 36 - a.y) * 0.5f; if (d < bd) { bd = d; e = q; } }
                    if (e != null) {
                        float tx = e.x - a.x, ty = e.y - 36 * e.s - a.y, l = (float) Math.hypot(tx, ty) + 0.01f, sp = (float) Math.hypot(a.vx, a.vy);
                        a.vx += (tx / l * sp - a.vx) * 0.08f; a.vy += (ty / l * sp - a.vy) * 0.08f;
                        a.face = a.vx >= 0 ? 1 : -1;
                    }
                    if (a.kind == 55) a.vy += sin(a.age * 0.4f) * 0.4f;
                }
                if (a.kind == 48) a.vy += sin(a.age * 0.18f) * 0.35f;
                if (a.kind == 24 && a.p1 > 0 && a.age > 26) {   // 스핀 부메랑
                    float tx = px - a.x, ty = py - 38 - a.y, l = (float) Math.hypot(tx, ty) + 0.01f;
                    a.vx += (tx / l * 13 - a.vx) * 0.12f; a.vy += (ty / l * 13 - a.vy) * 0.12f;
                    if (l < 26) a.life = 0;
                }
                a.vy += a.grav;
                a.x += a.vx; a.y += a.vy;
                if (a.elem == 8 && a.kind == 20) a.vy += 0.15f;
                trailFx(a);
                if (a.kind == 5 && inSea(a.x)) a.life = 0;
                if (a.kind == 23 && a.y >= a.oy - 14) { explode(a.x, a.oy - 20, a.elem, a.dmg); a.life = 0; }
                if (a.grav > 0 && a.y + a.h / 2 >= gyAt(a.x)) {
                    if (a.kind == 43) { a.y = gyAt(a.x) - a.h / 2; a.vy = 0; }
                    else { a.y = gyAt(a.x) - a.h / 2; if (a.fromP) atkEnd(a); a.life = 0; }
                }
            }
            if (a.tick > 0 && ++a.tickT >= a.tick) { a.tickT = 0; a.hit.clear(); }
            if (a.kind == 6 && tick % 2 == 0) for (int k = 0; k < 3; k++) pillarParticle(a);
            if (a.kind == 77) { if (a.life == 1) fireTimer(a); if (--a.life <= 0 && i < atks.size() && atks.get(i) == a) atks.remove(i); continue; }
            if (a.kind == 22 || a.kind == 44) {
                float range = a.kind == 44 ? 220 * Math.max(1, a.p1) : 190;
                for (Enemy e : enemies) {
                    if (e.dead || Math.abs(e.x - a.x) > range || e.type == SEA_T) continue;
                    e.vx += Math.signum(a.x - e.x) * (isBoss(e.type) ? 0.3f : 0.9f);
                    e.vx = clamp(e.vx, -6, 6);
                    if (a.kind == 44 && !isBoss(e.type) && Math.abs(e.x - a.x) < 80) e.vy = Math.min(e.vy, -1.5f);
                }
                if (tick % 2 == 0) {
                    float an = rnd(0, 6.28f), r = a.kind == 44 ? 110 * Math.max(1, a.p1) : 70;
                    if (a.kind == 44) addFx(F_SPARK, a.x + cos(an) * r, a.y + sin(an) * r * 0.5f, -cos(an) * 5, -sin(an) * 2.5f, 20, 0, 0xFFC890FF);
                    else addFx(F_PUFF, a.x + cos(an) * 70, a.y + sin(an) * 50, -cos(an) * 3, -sin(an) * 2, 18, 5, ECOL[a.elem]);
                }
                if (a.life == 1) {
                    float s = a.kind == 44 ? Math.max(1, a.p1) : 1;
                    Atk b = new Atk(); b.fromP = true; b.x = a.x; b.y = a.y; b.w = 180 * s; b.h = 130 * s; b.dmg = a.dmg * 4; b.life = 1; b.elem = a.elem; b.kby = -5; b.stun = 26; b.face = a.face; b.src = a.src; atks.add(b);
                    addFx(F_RING, a.x, a.y, 0, 0, 20, 90 * s, ECOL[a.elem]); addFx(F_FLARE, a.x, a.y, 0, 0, 14, 90 * s, 0xFFC890FF); shake = 10;
                }
            }
            switch (a.kind) {
                case 41: if (a.p1 < a.p2) { a.p1 += 6; a.w = a.p1 * 2 + 40; } if (tick % 9 == 0) addFx(F_FIRE, a.x + rnd(-a.w / 2, a.w / 2), gyAt(a.x) - 8, 0, rnd(-1.5f, -0.5f), 20, rnd(4, 7), 1); break;
                case 49: for (Enemy e : enemies) if (!e.dead && Math.abs(e.x - a.x) < a.w * 0.7f && !isBoss(e.type)) { e.vx += Math.signum(a.x - e.x) * 0.5f; e.vy = Math.min(e.vy, -2f); } break;
                case 53: if (a.age % 3 == 0) { Fx f = addFx(F_CRACK, a.x, gyAt(a.x), 0, 0, 120, rnd(30, 50), 0xFF2A1E14); f.rot = rnd(0, 6.28f); } break;
                case 59: {
                    for (Enemy e : enemies) if (!e.dead && Math.abs(e.x - a.x) < a.w / 2 && Math.abs(e.y - 30 - a.y) < a.h) e.slow = Math.max(e.slow, 20);
                    if (a.p2 == 2 && tick % 2 == 0) addFx(F_SNOW, a.x + rnd(-a.w / 2, a.w / 2), a.y - a.h / 2, rnd(-2, -0.5f), rnd(1, 2.5f), 60, rnd(1.5f, 3), 0xFFFFFFFF);
                    if (a.p2 == 3 && tick % 4 == 0) for (Enemy e : enemies) if (!e.dead && Math.abs(e.x - a.x) < a.w / 2 && e.burn <= 0) { e.burn = 4; e.burnT = 30; e.burnDmg = Math.max(1, (int) (a.dmg * 0.4f)); e.burnEl = 13; }
                    break;
                }
                case 62: for (Enemy e : enemies) if (!e.dead && Math.abs(e.x - a.x) < a.w / 2) { e.vy = Math.max(e.vy, 3); e.vx *= 0.7f; e.slow = Math.max(e.slow, 20); } break;
                case 66: if (tick % 10 == 0) for (Enemy e : enemies) if (!e.dead && Math.abs(e.x - a.x) < a.w / 2 && e.y > -10 && e.burn <= 0) { e.burn = 5; e.burnT = 30; e.burnDmg = Math.max(1, (int) (a.dmg * 0.5f)); e.burnEl = 13; } break;
                case 69: for (Enemy e : enemies) if (!e.dead && Math.abs(e.x - a.x) < a.w / 2 && e.y > -10) { e.vx += Math.signum(a.x - e.x) * 0.4f; e.slow = Math.max(e.slow, 20); } break;
                case 70: if (tick % 2 == 0) addFx(a.elem == 17 ? F_PUFF : F_SNOW, a.x + rnd(-40, 40), gyAt(a.x) - rnd(0, a.h), a.face * rnd(1, 3), rnd(-2, 0), 30, a.elem == 17 ? 8 : 2.5f, a.elem == 17 ? 0xFF9A3AC8 : 0xFFFFFFFF); break;
                case 74: a.h += 2; break;
            }

            if (a.fromP) {
                for (int j = 0; j < enemies.size(); j++) {
                    Enemy e = enemies.get(j);
                    if (e.dead || a.hit.contains(e) || (e.type == SEA_T && e.rise < 0.5f)) continue;
                    if (overlap(a, e.x, e.y - 62 * e.s, 24 * e.s, 62 * e.s)) {
                        a.hit.add(e); hitEnemy(e, a);
                        if (a.proj && !a.pierce) {
                            a.life = 0;
                            if (a.land > 0) atkEnd(a);
                            else if (a.elem == 1 || a.elem == 7 || a.elem == 8) explode(a.x, a.y, a.elem, a.dmg * 0.6f);
                            if (a.kind == 47) for (int q = 0; q < 10; q++) addFx(F_SHARD, a.x, a.y, rnd(-5, 5), rnd(-5, 3), 22, rnd(4, 8), ECOL[2]);
                            if (a.kind == 58) for (int q = 0; q < 14; q++) addFx(F_SNOW, a.x, a.y, rnd(-4, 4), rnd(-4, 2), 40, 3, 0xFFFFFFFF);
                            break;
                        }
                    }
                }
            } else if (!a.hit.contains(this) && state == PLAY && overlap(a, px, py - 60, 22, 60)) {
                a.hit.add(this);
                if (pInv <= 0) { hurtPlayer(a.dmg, a.face, false); if (a.proj && !a.pierce) a.life = 0; }
            }
            if (--a.life <= 0) {
                if (a.fromP && a.land > 0) atkEnd(a);
                if (i < atks.size() && atks.get(i) == a) atks.remove(i);
            }
        }
    }
    /** 투사체가 사라질 때: 1 터짐/웅덩이 2 큰 폭발 3 운석 충돌 4 독 웅덩이 5 빛 폭발 */
    private void atkEnd(Atk a) {
        int m = a.land; a.land = 0;
        float gy = gyAt(a.x);
        switch (m) {
            case 1:
                if (a.elem == 7) {
                    float y = Math.min(a.y, gy - 10);
                    for (int q = 0; q < 16; q++) addFx(F_DRIP, a.x + rnd(-10, 10), y, rnd(-4, 4), rnd(-6, -1), 90, rnd(3, 6), 0xFFE84A1A);
                    if (gy - a.y < 90) { Atk p = zone(a.x, gy - 8, 70, 26, a.dmg / 4f, 41, 200, 18, 7); p.p1 = 0; p.p2 = 60; }
                    boomBig(a.x, y, 7, a.dmg * 0.5f, 0.9f);
                } else boomBig(a.x, a.y, a.elem, a.dmg * 0.6f, Math.max(0.8f, a.w / 60f));
                break;
            case 2: boomBig(a.x, Math.min(a.y, gy - 20), a.elem, a.dmg, 1.3f * Math.max(1, a.p1)); break;
            case 3: {
                float s = Math.max(0.8f, a.p1);
                boomBig(a.x, gy - 20 * s, a.elem, a.dmg, s);
                for (int q = 0; q < 4 + (int) (s * 2); q++) { Fx f = addFx(F_CRACK, a.x + rnd(-40, 40) * s, gy, 0, 0, 200, rnd(30, 60) * s, 0xFF2A1E14); f.rot = rnd(0, 6.28f); }
                if (a.elem == 7) { Atk p = zone(a.x, gy - 8, 80, 26, a.dmg / 4f, 41, 200, 18, 7); p.p2 = 70; }
                if (s >= 2) { impactT = 10; impactC = ECOL[a.elem]; zoom = 1.1f; }
                break;
            }
            case 4: {
                for (int q = 0; q < 10; q++) addFx(F_DRIP, a.x, Math.min(a.y, gy - 6), rnd(-3, 3), rnd(-5, -1), 80, rnd(2, 4), 0xFF9A3AC8);
                zone(a.x, gy - 8, 110, 26, a.dmg / 3f, 66, 220, 18, 17);
                break;
            }
            case 5: boomBig(a.x, gy - 20, 6, a.dmg * 0.5f, 0.9f); break;
            case 6: {
                for (int q = 0; q < 5; q++) addFx(F_DRIP, a.x, Math.min(a.y, gy - 4), rnd(-2, 2), rnd(-3, -1), 60, rnd(2, 3), 0xFF9A3AC8);
                Atk b = new Atk(); b.fromP = true; b.x = a.x; b.y = gy - 14; b.w = 40; b.h = 30; b.dmg = a.dmg; b.life = 1; b.elem = 17; b.face = a.face; b.src = a.src; atks.add(b);
                addFx(F_PUFF, a.x, gy - 8, 0, -0.5f, 24, 10, 0xFF9A3AC8);
                break;
            }
        }
    }
    private void fireTimer(Atk a) {
        float gy = gyAt(a.x);
        switch (a.land) {
            case 1: boomBig(a.x, a.y, a.elem, a.dmg, a.p1); break;
            case 2: skyHit(a.x, gy, 3, a.dmg); bolt(a.x + rnd(-40, 40), gy - 330, a.x, gy, 3); addFx(F_SCORCH, a.x, gy + 1, 0, 0, 200, 30, 0xFF1A1410); addFx(F_FLARE, a.x, gy - 10, 0, 0, 12, 60, ECOL[3]); break;
            case 3: { Atk z = zone(a.x, gy - 150, 50 * a.p1, 300, a.dmg, 73, 26, 8, 6); z.p1 = a.p1; z.stun = 30; z.kby = -4; flashT = Math.max(flashT, 1); shake = Math.max(shake, 5 + 3 * a.p1); break; }
            case 5: { Atk z = zone(a.x, gy - 40 * a.p1, 40 * a.p1, 80 * a.p1, a.dmg, 65, 28, 0, 5); z.p1 = a.p1; z.kby = -7; z.stun = 26; break; }
            case 6: spike(a.x, 0, a.dmg, 2, a.p1); break;
            case 7: pillarAt(a.x, a.dmg, 1, a.p1); break;
            case 8: { Atk s = pa(a.x, gy - 320, 0, 24, 24, 60, a.dmg, 72, 30, 6); s.grav = 0.5f; s.land = 5; s.face = 1; break; }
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
            case 40: case 42: case 43: if (tick % 3 == 0) addFx(F_DRIP, a.x + rnd(-a.w / 3, a.w / 3), a.y + a.h * 0.3f, a.vx * 0.2f, 0.5f, 90, rnd(3, 5), 0xFFE84A1A); if (tick % 4 == 0) addFx(F_SMOKE, a.x - a.vx * 3, a.y - a.h * 0.4f, 0, -0.8f, 40, rnd(6, 10), 0xFF3A3030); break;
            case 71: if (tick % 4 == 0) addFx(F_DRIP, a.x, a.y + 6, 0, 0.5f, 80, 3, 0xFF9A3AC8); break;
            case 57: case 56: for (int q = 0; q < (a.kind == 56 ? 3 : 1); q++) addFx(F_FIRE, a.x + rnd(-a.w / 3, a.w / 3), a.y + rnd(-a.h / 3, a.h / 3), -a.vx * 0.3f + rnd(-1, 1), rnd(-2, 0), rnd(14, 22), rnd(5, 10) * (a.kind == 56 ? 2 : 1), 0); break;
            case 46: if (tick % 2 == 0) addFx(F_SPARK, a.x, a.y, -a.vx * 0.1f + rnd(-1, 1), rnd(-1.5f, 1.5f), 10, 0, 0xFFFFF4A0); break;
            case 47: if (tick % 2 == 0) addFx(F_SHARD, a.x - a.face * 20, a.y + rnd(-6, 6), -a.vx * 0.2f, rnd(-1, 1), 18, 4, 0xFFDDF4FF); break;
            case 50: if (a.vy > 3 && tick % 2 == 0) addFx(F_SMOKE, a.x - a.vx * 2, a.y - a.vy * 2, 0, -0.5f, 40, a.w * 0.25f, 0xFF3A3030); else if (a.p2 == 1 && tick % 2 == 0) addFx(F_SPARK, a.x, a.y, rnd(-1, 1), rnd(-1, 1), 10, 0, 0xFFC890FF); break;
            case 51: if (tick % 2 == 0) addFx(F_SPARK, a.x + 4, a.y - 20, rnd(-1, 1), rnd(-2, 0), 8, 0, 0xFFFFC04A); break;
            case 52: if (tick % 4 == 0) addFx(F_RING, a.x, a.y, 0, 0, 10, 30, 0xFFFFFFFF); break;
            case 55: if (tick % 2 == 0) addFx(F_FIRE, a.x, a.y, 0, 0, 12, 3, 0); break;
            case 58: if (tick % 2 == 0) addFx(F_SNOW, a.x + rnd(-10, 10), a.y + rnd(-10, 10), -a.vx * 0.2f, rnd(-0.5f, 0.5f), 30, 2, 0xFFFFFFFF); break;
            case 61: if (tick % 2 == 0) addFx(F_SPARK, a.x + rnd(-a.w / 2, a.w / 2), a.y + rnd(-a.w / 2, a.w / 2), rnd(-2, 2), rnd(-2, 2), 10, 0, a.p1 > 0 ? 0xFFC890FF : 0xFFFFF070); break;
        }
    }

    // ================= 이펙트 =================
    private int ringsAlive() { int n = 0; for (Fx q : fx) if (q.kind == F_RING) n++; return n; }
    private Fx addFx(int kind, float x, float y, float vx, float vy, float life, float size, int c) {
        if (kind == F_RING) {   // 퍼지는 원은 최소한만: 동시에 2개까지, 크기 제한, 짧게
            if (ringsAlive() >= 2) { Fx d = new Fx(); d.kind = -1; return d; }
            size = Math.min(size, 110); life = Math.min(life, 12);
        }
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
            case 7: { Fx d = addFx(F_DRIP, x, y, vx, vy - 2, rnd(30, 50), rnd(4, 8), MP); if (rnd(0, 1) < 0.4f) addFx(F_SMOKE, x, y, vx * 0.3f, -1, 40, rnd(8, 12), 0xFF2A2020); break; }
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
        if (el == 7) { addFx(F_DRIP, x, y, rnd(-3, 3), rnd(-6, -2), rnd(30, 50), rnd(4, 8), MP); addFx(F_SMOKE, x, y, rnd(-0.6f, 0.6f), rnd(-2, -1), 46, rnd(9, 14), 0xFF2A2020); }
        else if (el == 1 || el == 0) addFx(F_FIRE, x, y, rnd(-0.6f, 0.6f), rnd(-5, -2.5f), rnd(18, 28), rnd(7, 13), 0);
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
            if (f.kind == F_DEBRIS) { f.vy += 0.4f; float g = gyAt(f.x); if (f.y > g - f.size) { f.y = g - f.size; f.vy *= -0.35f; f.vx *= 0.6f; } }
            if (f.kind == F_DRIP && f.rot > -50) { f.vy += 0.3f; float g = gyAt(f.x); if (f.y > g - 1) { f.y = g - 1; f.vx = f.vy = 0; f.rot = -100; f.life = Math.min(f.life, 40); } }
            if (f.kind == F_SMOKE) { f.vx *= 0.97f; f.vy *= 0.985f; }
            if (f.kind == F_SNOWJET) { f.vx *= 0.96f; }
            if (f.kind == F_FIRE) { f.vx *= 0.95f; f.vy -= 0.05f; }
            if (f.kind == F_PUFF) { f.vx *= 0.92f; f.vy *= 0.95f; }
            if (f.kind == F_SNOW) { f.x += sin(f.life * 0.05f) * 0.3f; if (f.y > 30) f.life = 0; }
            if (f.kind != F_SLASH && f.kind != F_DRIP && f.kind != F_CRACK && f.kind != F_TENDRIL && f.kind != F_SCRCRACK && f.kind != F_AIRCRACK) f.rot += f.kind == F_DEBRIS ? 0.1f : 0.2f;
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
        if (dodgeT > 0) {
            float k = dodgeT / 16f; int away = dodgeDir == pface ? 1 : -1;
            p[LEAN] = -0.7f * k * away; p[LT] = 0.9f * k; p[LK] = 1.4f * k; p[RT] = -0.5f * k; p[RK] = 0.8f * k;
            p[FUA] = -1.4f * k; p[FFA] = -0.9f * k; p[BUA] = -2.2f * k; p[BFA] = -2.6f * k;
        }
        if (streamT > 0) { p[FUA] = 1.57f; p[FFA] = 1.57f; p[BUA] = 1.3f; p[BFA] = 1.5f; p[LEAN] = 0.2f; p[LT] = 0.5f; p[RT] = -0.45f; }
        if (flyT > 0 && morph == 0 && atkT <= 0 && castT <= 0) flyPose(p);
        if (pHurt > 0) { p[LEAN] = -0.45f; p[FUA] = -1.2f; p[FFA] = -0.6f; p[BUA] = -1.6f; p[BFA] = -1.0f; p[LT] = 0.3f; p[RT] = -0.4f; }
        return p;
    }
    /** 열매마다 비행 자세가 다르다 */
    private void flyPose(float[] p) {
        float k = clamp(Math.abs(pvx) / 7f, 0, 1), t = tick;
        switch (flyElem) {
            case 1: {   // 불꽃: 발에서 불을 뿜는 로켓 비행. 빠를수록 몸이 눕는다
                float ln = 1.25f * k;
                p[LEAN] = ln; p[LT] = -ln * 0.9f + 0.08f; p[RT] = -ln * 0.9f - 0.1f; p[LK] = 0.1f; p[RK] = 0.25f;
                p[FUA] = lerp(0.9f, 2.9f - ln * 0.6f, k); p[FFA] = p[FUA] + 0.1f; p[BUA] = lerp(-0.9f, -ln, k); p[BFA] = p[BUA] - 0.1f;
                break;
            }
            case 4: case 13: {   // 모래/가스: 하반신이 바람처럼 흩어진다 (다리는 모아서 감춘다)
                p[LT] = 0.05f; p[RT] = -0.05f; p[LK] = 0; p[RK] = 0; p[LEAN] = 0.25f * k + 0.05f;
                p[FUA] = 1.1f + sin(t * 0.08f) * 0.15f; p[FFA] = p[FUA] + 0.6f; p[BUA] = -0.9f; p[BFA] = -0.5f;
                break;
            }
            case 7: {   // 마그마: 용암을 타고 서핑
                p[LT] = 0.75f; p[LK] = 0.9f; p[RT] = -0.65f; p[RK] = 0.7f; p[LEAN] = 0.2f + 0.2f * k;
                p[FUA] = 1.5f; p[FFA] = 1.3f; p[BUA] = -1.4f; p[BFA] = -1.2f;
                break;
            }
            case 9: {   // 중력: 바위 위에 쭈그려 한 손을 든다
                p[LT] = 0.6f; p[LK] = 1.5f; p[RT] = -0.2f; p[RK] = 1.3f; p[LEAN] = 0.15f;
                p[FUA] = 2.6f; p[FFA] = 2.8f; p[BUA] = -0.4f; p[BFA] = 0.2f;
                break;
            }
        }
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
    private boolean magmaSkin;     // 마그마 각성: 몸이 굳은 용암 + 갈라진 틈에서 용암이 빛남, 오니 가면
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
        int body = tint != 0 ? tint : magmaSkin ? 0xFF2A1612 : color;
        int armC = haki ? 0xFF2A0F3A : body;

        if (hat == 6 || hat == 13 || hat == 17) {
            fill(); col(hat == 13 ? 0xFF2A1A1A : hat == 17 ? 0xFF2A2A2A : 0xFFF4F4F4, a);
            path.reset(); path.moveTo(shx - 2, shy); path.lineTo(hx - 13 - sin(tick * 0.1f) * 2, hy + 10); path.lineTo(hx + 4, hy + 6); path.close();
            c.drawPath(path, pt);
            stroke(1.6f); col(INK, a); c.drawPath(path, pt);
        }

        float[] be = seg(shx, shy, p[BUA], 11), bh = seg(be[0], be[1], p[BFA], 11);
        pt.setStrokeJoin(Paint.Join.MITER); pt.setStrokeCap(Paint.Cap.BUTT);
        stroke(2.1f); col(body, a);
        path.reset();
        float[][] legs = {{p[LT], p[LK]}, {p[RT], p[RK]}};
        for (float[] l : legs) {
            float[] kn = seg(hx, hy, l[0], 14), ft = seg(kn[0], kn[1], l[0] - l[1], 14);
            path.moveTo(hx, hy); path.lineTo(kn[0], kn[1]); path.lineTo(ft[0], ft[1]);
        }
        c.drawPath(path, pt);
        if (magmaSkin) { astroke(1); acol(0xFFFF5A1E, (int) (a * (0.7f + 0.3f * sin(tick * 0.3f)))); c.drawPath(path, ap); }
        stroke(haki ? 2.8f : magmaSkin ? 3.2f : 2.1f); col(armC, a);
        path.reset(); path.moveTo(shx, shy); path.lineTo(be[0], be[1]); path.lineTo(bh[0], bh[1]);
        c.drawPath(path, pt);
        if (magmaSkin) { astroke(1.4f); acol(0xFFFF6A1E, a); c.drawPath(path, ap); }
        stroke(magmaSkin ? 2.8f : 2.1f); col(body, a);
        c.drawLine(hx, hy, nx, ny, pt);
        if (magmaSkin) { astroke(1.2f); acol(0xFFFF5A1E, a); c.drawLine(hx, hy, nx, ny, ap); }
        fill(); col(body, a); c.drawCircle(hdx + sin(lean) * 1.2f, hdy - 1, 9.6f, pt);
        if (magmaSkin) {   // 오니 가면 (마그마 각성 재료)
            float mx = hdx + sin(lean) * 1.2f + 3, my = hdy - 1;
            fill(); col(0xFFB8201A, a); c.drawOval(new RectF(mx - 5, my - 7, mx + 8, my + 7), pt);
            col(0xFFE8E0D0, a); path.reset(); path.moveTo(mx - 3, my - 6); path.lineTo(mx - 6, my - 15); path.lineTo(mx, my - 7); path.close(); c.drawPath(path, pt);
            path.reset(); path.moveTo(mx + 3, my - 7); path.lineTo(mx + 5, my - 16); path.lineTo(mx + 7, my - 6); path.close(); c.drawPath(path, pt);
            glow(c, mx + 4, my - 2, 5, 0xFFFFC04A, 255); fill(); col(0xFFFFF0A0, a); c.drawCircle(mx + 4, my - 2, 1.4f, pt);
            col(0xFF1A0A08, a); c.drawRect(mx - 1, my + 3, mx + 7, my + 4.5f, pt);
        }
        drawHat(c, magmaSkin ? 0 : hat, hdx, hdy, a);
        float[] fe = seg(shx, shy, p[FUA], 11), fh = seg(fe[0], fe[1], p[FFA], 11);
        stroke(haki ? 2.8f : magmaSkin ? 3.2f : 2.1f); col(armC, a);
        path.reset(); path.moveTo(shx, shy); path.lineTo(fe[0], fe[1]); path.lineTo(fh[0], fh[1]);
        c.drawPath(path, pt);
        if (magmaSkin) { astroke(1.4f); acol(0xFFFF6A1E, a); c.drawPath(path, ap); glow(c, fh[0], fh[1], 9, 0xFFE0300E, 220); fill(); col(0xFFD8300E, a); c.drawCircle(fh[0], fh[1], 3.4f, pt); }
        if (haki) { stroke(0.9f); col(0xFFB78AE0, (int) (a * 0.8f)); c.drawLine(fe[0], fe[1], fh[0], fh[1], pt); }
        pt.setStrokeJoin(Paint.Join.ROUND); pt.setStrokeCap(Paint.Cap.ROUND);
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
            if (e.clone) { glowE(c, e.x, e.y - 40, 40, 56, 0xFF8A3AFF, 150); drawStick(c, e.x, e.y, e.s, e.face, 0xFF1A0E26, poseE(e), 1, 0, e.y >= -1, rot, al, tint, true); }
            else drawStick(c, e.x, e.y, e.s, e.face, ECOLR[e.type], poseE(e), EHAT[e.type], EWEP[e.type], e.y >= -1, rot, al, tint, isBoss(e.type) && e.lv >= 1000);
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
            outlineText(c, (e.clone ? "그림자 분신" : EN[e.type]) + " Lv." + fmt(e.lv), e.x, ty - 6, boss ? 0xFFFFD23A : (e.lv > lv + 30 ? 0xFFFF7A6A : 0xFFFFFFFF));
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
                : kind == K_OBS ? 11 : kind == K_AWAKE ? 5 : kind == K_SORU ? 4 : kind == K_SPAWN ? 0 : kind == K_SAILOR ? 13 : 8;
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
        float hor = gy - 40 - camY * 0.3f;
        // 먼 실루엣 두 겹 (플래시 게임식 단색 패럴랙스)
        for (int L = 0; L < 2; L++) {
            float par = L == 0 ? 0.1f : 0.2f, base = hor - (L == 0 ? 0 : 0);
            fill(); col(lerpColor(bot, top, L == 0 ? 0.25f : 0.45f), 255);
            path.reset(); path.moveTo(0, base + 2);
            float off = camX * par;
            for (float x = -40; x <= W + 40; x += 40) {
                float wx = x + off, k = (float) Math.floor(wx / 40);
                float hgt = (L == 0 ? 30 : 18) + ((k * 37 + L * 11) % 7 + 7) % 7 * (L == 0 ? 9 : 6);
                path.lineTo(x - (wx - k * 40), base - hgt); path.lineTo(x - (wx - k * 40) + 40, base - hgt);
            }
            path.lineTo(W + 40, base + 2); path.close(); c.drawPath(path, pt);
        }
        fill(); col(dark ? 0xFF2A3A4A : b > 11.5f ? 0xFF2A7AAA : 0xFF4FA7DA, 255); c.drawRect(0, hor, W, H, pt);
        col(dark ? 0xFF3A4A5A : 0xFF7CC0E6, 255); c.drawRect(0, hor, W, hor + 5, pt);
        c.save();
        c.translate(-camX, gy - camY);
        magmaPal(fruit == 7 && awakened());
        flatProps = true;
        for (int i = 0; i < NI; i++) drawIsland(c, i);
        flatProps = false;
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
            case 0: for (float hx : new float[]{180, 300, 620}) drawHouse(c, x0 + hx * 2, ((int) hx / 10) % 3); for (float k : new float[]{20, 480, 700, 860}) drawPalm(c, x0 + k * 2, 1); break;
            case 1: drawTent(c, x0 + 520, 0xFFD84A3A); drawTent(c, x0 + 840, 0xFF3A7AD8); flag(c, x0 + 1120, 0, 0xFF111111, 0xFFFFFFFF, true); for (float k : new float[]{700, 840}) drawPalm(c, x0 + k * 2, 1); break;
            case 2: drawFort(c, x0 + 440, x0 + 1200, 0xFFC9CDD2); break;
            case 3: drawArch(c, x0 + 600); drawArch(c, x0 + 1040); for (float k : new float[]{40, 760}) drawPalm(c, x0 + k * 2, 1); break;
            case 4: drawShipDeck(c, x0, x1); break;
            case 5: for (float k : new float[]{30, 260, 420, 560, 720, 860}) drawPine(c, x0 + k * 2); break;
            case 6: drawPyramid(c, x0 + 1120); for (float k : new float[]{60, 300, 420, 820}) drawCactus(c, x0 + k * 2); break;
            case 7: drawTemple(c, x0 + 960); break;
            case 8: for (float k : new float[]{40, 360, 560, 800}) drawMangrove(c, x0 + k * 2); break;
            case 9: drawCourt(c, x0 + 840); break;
            case 10: for (float k : new float[]{40, 260, 480, 720}) drawDeadTree(c, x0 + k * 2); for (float k : new float[]{330, 400, 560, 640}) drawGrave(c, x0 + k * 2); break;
            case 11: drawFort(c, x0 + 520, x0 + 1720, 0xFF8A7A6A); flag(c, x0 + 1000, -84, 0xFFFFFFFF, 0xFF2B5EA8, false); break;
            case 12: drawDome(c, x0 + 1000); for (float k : new float[]{60, 260, 760}) drawCoral(c, x0 + k * 2); break;
            // ----- 2세계 -----
            case 13: drawTemple(c, x0 + 700); for (float hx : new float[]{300, 1300}) drawHouse(c, x0 + hx, 2); for (float k : new float[]{100, 1100, 1650}) drawCherry(c, x0 + k); break;
            case 14: for (float k : new float[]{80, 520, 1000, 1500}) drawDeadTree(c, x0 + k); for (float k : new float[]{300, 700, 1200, 1400}) drawGrave(c, x0 + k); drawSkullRock(c, x0 + 900); break;
            case 15: drawPyramid(c, x0 + 900); drawPyramid(c, x0 + 1500); for (float k : new float[]{120, 600, 1250}) drawCactus(c, x0 + k); break;
            case 16: for (float hx : new float[]{300, 800, 1300}) drawHouse(c, x0 + hx, 1); drawCake(c, x0 + 1050); break;
            case 17: for (float k : new float[]{80, 400, 640}) drawPine(c, x0 + k); for (float k : new float[]{1100, 1350, 1650}) drawDeadTree(c, x0 + k); break;
            case 18: drawSkullRock(c, x0 + 1000); flag(c, x0 + 600, 0, 0xFF111111, 0xFFFFFFFF, true); for (float k : new float[]{150, 1500}) drawPalm(c, x0 + k, 1); break;
            case 19: drawFort(c, x0 + 400, x0 + 1500, 0xFFDCE0E6); flag(c, x0 + 950, -84, 0xFFFFFFFF, 0xFF2B5EA8, false); break;
            case 20: drawCourt(c, x0 + 900); for (float k : new float[]{100, 500, 1400, 1700}) drawCherry(c, x0 + k); break;
            // ----- 3세계 -----
            case 21: drawDome(c, x0 + 900); for (float k : new float[]{150, 500, 1300, 1600}) drawCoral(c, x0 + k); break;
            case 22: for (float k : new float[]{100, 500, 900, 1300, 1700}) drawPalm(c, x0 + k, 1); break;
            case 23: drawFort(c, x0 + 300, x0 + 1600, 0xFF5A4A4A); flag(c, x0 + 950, -84, 0xFF8A1A1A, 0xFF111111, false); break;
            case 24: drawCourt(c, x0 + 900); drawArch(c, x0 + 400); drawArch(c, x0 + 1450); break;
            case 25: drawFort(c, x0 + 500, x0 + 1400, 0xFF8A8A90); for (float k : new float[]{150, 1600}) drawDeadTree(c, x0 + k); break;
            case 26: drawArch(c, x0 + 600); drawArch(c, x0 + 1200); for (float k : new float[]{150, 900, 1650}) drawPalm(c, x0 + k, 1); break;
            case 27: for (float k : new float[]{80, 360, 700, 1050, 1400, 1700}) drawMangrove(c, x0 + k); drawSkullRock(c, x0 + 1200); break;
        }
        if (ship) return;
        boolean sky = idx == 7;
        fill(); col(DIRT[idx], 255); c.drawRect(x0, 0, x1, H + 300, pt);      // 단색 땅
        col(GRASS[idx], 255); c.drawRect(x0, -2, x1, 5, pt);
        if (sky) { col(0xFFFFFFFF, 255); for (float x = x0; x < x1; x += 26) c.drawCircle(x + 13, 4, 15, pt); }
        if (idx > 0) drawDock(c, x0, -1);
        if (idx < NI - 1) drawDock(c, x1, 1);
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
    private void drawCherry(Canvas c, float x) {   // 벚나무
        stroke(6); col(0xFF5A3A2A, 255); c.drawLine(x, 0, x + 4, -60, pt); c.drawLine(x + 3, -40, x + 22, -62, pt);
        fill(); col(0xFFF4B8C8, 255);
        c.drawCircle(x - 14, -70, 22, pt); c.drawCircle(x + 14, -78, 24, pt); c.drawCircle(x + 30, -62, 18, pt); c.drawCircle(x, -90, 18, pt);
        col(0xFFE890A8, 255); c.drawCircle(x + 20, -70, 10, pt); c.drawCircle(x - 10, -64, 8, pt);
    }
    private void drawSkullRock(Canvas c, float x) {   // 해골 바위
        fill(); col(0xFFD8D0C0, 255); c.drawOval(new RectF(x - 70, -150, x + 70, -10), pt); c.drawRect(x - 40, -40, x + 40, 0, pt);
        col(0xFF2A2A2A, 255); c.drawOval(new RectF(x - 44, -110, x - 10, -70), pt); c.drawOval(new RectF(x + 10, -110, x + 44, -70), pt);
        path.reset(); path.moveTo(x, -66); path.lineTo(x - 8, -48); path.lineTo(x + 8, -48); path.close(); c.drawPath(path, pt);
        for (int i = -3; i <= 3; i++) c.drawRect(x + i * 10 - 3, -30, x + i * 10 + 3, -12, pt);
    }
    private void drawCake(Canvas c, float x) {   // 거대 케이크 성
        fill(); col(0xFFF8E8D0, 255); c.drawRect(x - 90, -60, x + 90, 0, pt);
        col(0xFFF0C8D8, 255); c.drawRect(x - 64, -120, x + 64, -60, pt);
        col(0xFFFFF4F8, 255); c.drawRect(x - 40, -170, x + 40, -120, pt);
        col(0xFFE84A6A, 255); c.drawCircle(x, -180, 12, pt);
        col(0xFF8A5A3A, 255); for (int i = 0; i < 3; i++) c.drawRect(x - 90 + i * 26 * 0, -64 + 0, x + 90, -56, pt);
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
                    float ay0 = a.y, ax0 = a.x;
                    if (a.rot != 0) {   // 기울어진 빔: 입을 축으로 돌려 그린다
                        float mx = a.x - a.face * cos(a.rot) * a.w / 2, my = a.y - sin(a.rot) * a.w / 2;
                        c.save(); c.rotate((float) Math.toDegrees(a.rot) * a.face, mx, my); a.x = mx + a.face * a.w / 2; a.y = my;
                    }
                    float k = a.life / 14f, x0 = a.x - a.w / 2, x1 = a.x + a.w / 2;
                    float j = rnd(-1.5f, 1.5f);
                    for (float xx = x0; xx <= x1; xx += 26) glowE(c, xx, a.y + j, 30, 30 * k + 6, ec, (int) (130 * k));
                    fill(); col(lerpColor(ec, 0xFF000000, 0.15f), (int) (230 * k)); c.drawRect(x0, a.y - 15 * k + j, x1, a.y + 15 * k + j, pt);
                    afill(); acol(ec, (int) (160 * k)); c.drawRect(x0, a.y - 10 * k + j, x1, a.y + 10 * k + j, ap);
                    acol(0xFFFFFFFF, (int) (255 * k)); c.drawRect(x0, a.y - 5 * k + j, x1, a.y + 5 * k + j, ap);
                    float ox = a.face > 0 ? x0 : x1;
                    glow(c, ox, a.y, 52 * k + 10, ec, 255); glow(c, ox, a.y, 22, 0xFFFFFFFF, (int) (255 * k));
                    if (a.elem == 15) { stroke(2); col(INK, (int) (200 * k)); for (float xx = x0; xx < x1; xx += 30) c.drawLine(xx, a.y - 14 * k, xx + 8, a.y + 14 * k, pt); }
                    if (a.rot != 0) { c.restore(); a.x = ax0; a.y = ay0; }
                    break;
                }
                case 90: drawShape(c, a); break;
                default: drawSkillAtk(c, a); break;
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
    /** 베기 자국: 반달 대신 얇고 날카로운 직선 궤적 */
    private void slashArc(Canvas c, float x, float y, int face, float rot, float r, int color, int alpha, boolean big) {
        c.save(); c.translate(x, y); c.rotate((float) Math.toDegrees(rot) * face * 0.6f - 18 * face);
        float L = r * 1.3f, w = r * (big ? 0.11f : 0.07f);
        path.reset(); path.moveTo(-face * L, 0); path.quadTo(0, -w, face * L, 0); path.quadTo(0, w * 0.4f, -face * L, 0); path.close();
        afill(); acol(color, (int) (alpha * 0.5f)); c.save(); c.scale(1, 2.2f); c.drawPath(path, ap); c.restore();
        fill(); col(lerpColor(color, INK, 0.1f), alpha); c.drawPath(path, pt);
        c.save(); c.scale(0.8f, 0.45f); acol(0xFFFFFFFF, alpha); c.drawPath(path, ap); c.restore();
        c.restore();
    }
    private void crescent(Canvas c, float x, float y, int face, float rot, float r, int color, int alpha) { slashArc(c, x, y, face, rot, r, color, alpha, false); }

    private int firePal(int pal, float k) {
        switch (pal) {
            case 1: return k > 0.7f ? 0xFFFF6A1E : k > 0.4f ? 0xFFC0200C : 0xFF2A1C1A;   // 마그마: 주홍 용암 → 검은 연기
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
                    float r = f.size * (1.1f - k * k);
                    astroke(3 * k + 0.5f); acol(f.c, (int) (120 * k)); c.drawCircle(f.x, f.y, r, ap);
                    astroke(1.2f * k + 0.3f); acol(0xFFFFFFFF, (int) (200 * k)); c.drawCircle(f.x, f.y, r, ap);
                    break;
                }
                case F_LINES: {
                    float sz = Math.min(f.size, 130), r0 = sz * (0.18f + (1 - k) * 0.35f), r1 = sz * (0.55f + (1 - k) * 0.35f);
                    int n = 8; long sd = (long) (f.rot * 1000);
                    for (int i = 0; i < n; i++) {
                        sd = sd * 6364136223846793005L + 1442695040888963407L;
                        float an = (i + ((sd >>> 33) % 100) / 200f) * 6.2832f / n, len = 0.7f + ((sd >>> 40) % 100) / 200f, w = sz * 0.07f * k + 0.8f;
                        float ca = cos(an), sa = sin(an), ex = f.x + ca * r1 * len, ey = f.y + sa * r1 * len;
                        path.reset(); path.moveTo(f.x + ca * r0 - sa * w, f.y + sa * r0 + ca * w); path.lineTo(ex, ey); path.lineTo(f.x + ca * r0 + sa * w, f.y + sa * r0 - ca * w); path.close();
                        afill(); acol(i % 3 == 0 ? f.c : 0xFFFFFFFF, (int) (255 * k)); c.drawPath(path, ap);
                    }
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
                default: drawFx2(c, f); break;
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


    // ================= 렌더: 고유 스킬 그림 =================
    // 마그마 팔레트: 기본 = 주홍 용암 / 각성 = 새빨간 용암에 검은 얼룩
    private int MG = 0xFFE0300E, MC = 0xFF1E1412, MH = 0xFFFF6A1E, MD = 0xFFB01A0A, MK = 0xFFFF9A3A, MP = 0xFFD8300E;
    private boolean magV2;
    /** 각성 마그마: 검은 바위 위로 쩍쩍 갈라진 틈, 그 사이로 새빨간 용암이 빛난다 */
    private void magmaCracks(Canvas c, float cx, float cy, float rx, float ry, float seed) {
        if (!magV2) return;
        long sd = (long) (seed * 7919) + 12345;
        float flick = 0.8f + 0.2f * sin(tick * 0.25f + seed);
        for (int L = 0; L < 2; L++) {
            if (L == 0) astroke(Math.max(2.5f, rx * 0.12f)); else astroke(Math.max(1f, rx * 0.04f));
            acol(L == 0 ? 0xFFE01010 : 0xFFFF6A4A, (int) ((L == 0 ? 150 : 255) * flick));
            long q = sd;
            for (int b = 0; b < 5; b++) {        // 갈래 5개, 중심 근처에서 바깥으로 지그재그
                q = q * 6364136223846793005L + 1442695040888963407L;
                float an = (q >>> 33) % 628 / 100f, r0 = rx * 0.1f;
                float x = cx + cos(an) * r0, y = cy + sin(an) * r0 * ry / rx;
                path.reset(); path.moveTo(x, y);
                for (int j = 0; j < 4; j++) {
                    q = q * 6364136223846793005L + 1442695040888963407L;
                    float ja = an + (((q >>> 35) % 100) / 100f - 0.5f) * 1.2f, st = rx * 0.22f;
                    x += cos(ja) * st; y += sin(ja) * st * ry / rx;
                    if ((x - cx) * (x - cx) / (rx * rx) + (y - cy) * (y - cy) / (ry * ry) > 0.85f) break;
                    path.lineTo(x, y);
                }
                c.drawPath(path, ap);
            }
        }
    }
    private void magmaPal(boolean v2) {
        magV2 = v2;
        if (v2) { MG = 0xFFE01010; MC = 0xFF0E0808; MH = 0xFF221614; MD = 0xFF120A0A; MK = 0xFFFF2A1A; MP = 0xFF1A1010; }
        else { MG = 0xFFE0300E; MC = 0xFF1E1412; MH = 0xFFFF6A1E; MD = 0xFFB01A0A; MK = 0xFFFF9A3A; MP = 0xFFD8300E; }
    }
    private void magmaBlob(Canvas c, float x, float y, float rx, float ry, float seed, float t) {
        glowE(c, x, y, rx * 1.7f, ry * 1.7f, MG, 120);
        path.reset();
        int n = 16;
        for (int i = 0; i <= n; i++) {
            float an = i / (float) n * 6.2832f;
            float w = 1 + 0.13f * sin(t * 0.21f + i * 1.7f + seed) + 0.06f * sin(t * 0.37f + i * 2.9f);
            float yy = y + sin(an) * ry * w + (sin(an) > 0.6f ? (0.25f + 0.2f * sin(t * 0.15f + i)) * ry * sin(an) : 0);   // 아래로 처지는 끈적함
            if (i == 0) path.moveTo(x + cos(an) * rx * w, yy); else path.lineTo(x + cos(an) * rx * w, yy);
        }
        path.close();
        fill(); col(MC, 255); c.drawPath(path, pt);
        if (magV2) { glowE(c, x, y, rx * 1.2f, ry * 1.2f, 0xFFE01010, 70); magmaCracks(c, x, y, rx, ry, seed + 1); stroke(2); col(0xFF060303, 255); c.drawPath(path, pt); return; }
        // 안쪽 용암
        c.save(); c.translate(x, y); c.scale(0.78f, 0.72f); c.translate(-x, -y - ry * 0.05f);
        pt.setShader(new LinearGradient(0, y - ry, 0, y + ry, MH, MD, Shader.TileMode.CLAMP));
        col(0xFFFFFFFF, 255); c.drawPath(path, pt); pt.setShader(null);
        c.restore();
        // 굳은 껍질 조각
        fill(); col(MC, 235);
        for (int i = 0; i < 4; i++) {
            float a = seed * 3 + i * 1.6f + t * 0.01f;
            float cx = x + cos(a) * rx * 0.42f, cy = y + sin(a) * ry * 0.38f;
            c.drawOval(new RectF(cx - rx * 0.16f, cy - ry * 0.1f, cx + rx * 0.16f, cy + ry * 0.1f), pt);
        }
        // 갈라진 틈 빛
        astroke(1.4f); acol(MH, 220);
        c.drawLine(x - rx * 0.3f, y - ry * 0.1f, x + rx * 0.05f, y + ry * 0.15f, ap);
        c.drawLine(x + rx * 0.05f, y + ry * 0.15f, x + rx * 0.35f, y - ry * 0.05f, ap);
        fill(); col(0xFFFFF0C0, 200); c.drawCircle(x - rx * 0.3f, y - ry * 0.45f, Math.max(1.5f, rx * 0.12f), pt);
        stroke(2); col(0xFF1A0402, 255); c.drawPath(path, pt);
    }
    private void rock(Canvas c, float x, float y, float rx, float ry, float rot, int color) {
        path.reset();
        int n = 9;
        for (int i = 0; i < n; i++) {
            float an = rot + i / (float) n * 6.2832f, j = 0.78f + 0.22f * ((i * 7919 + (int) rx) % 5) / 4f;
            float xx = x + cos(an) * rx * j, yy = y + sin(an) * ry * j;
            if (i == 0) path.moveTo(xx, yy); else path.lineTo(xx, yy);
        }
        path.close();
        fill(); col(color, 255); c.drawPath(path, pt);
        col(lerpColor(color, 0xFFFFFFFF, 0.25f), 255); c.drawCircle(x - rx * 0.25f, y - ry * 0.3f, Math.min(rx, ry) * 0.35f, pt);
        col(lerpColor(color, 0xFF000000, 0.35f), 255); c.drawCircle(x + rx * 0.3f, y + ry * 0.25f, Math.min(rx, ry) * 0.3f, pt);
        stroke(2); col(INK, 255); c.drawPath(path, pt);
    }
    private void fistPath(float x, float y, int face, float s) {
        // 옆에서 본 주먹: 손바닥 덩어리 + 앞쪽 손가락 마디 4개 + 엄지
        path.reset();
        path.addRoundRect(new RectF(x - 22 * s, y - 16 * s, x + 14 * s, y + 18 * s), 9 * s, 9 * s, Path.Direction.CW);
        for (int i = 0; i < 4; i++) path.addCircle(x + face * 16 * s, y - 12 * s + i * 9.5f * s, 6.5f * s, Path.Direction.CW);
        path.addOval(new RectF(x - 8 * s, y + 8 * s, x + 10 * s, y + 22 * s), Path.Direction.CW);
    }
    private void drawSkillAtk(Canvas c, Atk a) {
        int ec = ECOL[a.elem];
        float t = a.age;
        switch (a.kind) {
            case 40: magmaBlob(c, a.x, a.y, a.w * 0.55f, a.h * 0.5f, a.x * 0.01f, t); break;
            case 41: {   // 용암 웅덩이
                float hw = a.w / 2, gy = gyAt(a.x), k = Math.min(1, a.life / 30f);
                glowE(c, a.x, gy - 10, hw * 1.1f, 40, MG, (int) (120 * k));
                path.reset(); path.moveTo(a.x - hw, gy + 2);
                for (int i = 0; i <= 10; i++) { float u = i / 10f; path.lineTo(a.x - hw + u * a.w, gy - 6 - 5 * sin(u * 3.14f) - 2 * sin(t * 0.1f + i)); }
                path.lineTo(a.x + hw, gy + 2); path.close();
                fill(); col(MC, (int) (255 * k)); c.drawPath(path, pt);
                c.save(); c.translate(a.x, gy - 3); c.scale(0.92f, 0.55f); c.translate(-a.x, -(gy - 3));
                pt.setShader(new LinearGradient(0, gy - 12, 0, gy + 2, MH, MD, Shader.TileMode.CLAMP));
                col(0xFFFFFFFF, (int) (255 * k)); c.drawPath(path, pt); pt.setShader(null); c.restore();
                fill(); col(MC, (int) (220 * k));
                for (int i = 0; i < (int) (a.w / 40); i++) { float xx = a.x - hw + 20 + i * 40 + sin(t * 0.02f + i) * 8; c.drawOval(new RectF(xx - 9, gy - 7, xx + 9, gy - 3), pt); }
                magmaCracks(c, a.x, gy - 5, hw * 0.9f, 7, a.x * 0.017f);
                for (int i = 0; i < 3; i++) {
                    float ph = (t * 0.06f + i * 0.37f) % 1, xx = a.x - hw * 0.8f + ((i * 97 + (int) (t / 17) * 31) % 100) / 100f * a.w * 0.8f;
                    stroke(1.4f); col(0xFFFFD27A, (int) (220 * (1 - ph) * k)); c.drawCircle(xx, gy - 8 - ph * 6, 2 + ph * 4, pt);
                }
                break;
            }
            case 42: {   // 마그마 주먹
                float s = a.w / 40f;
                glowE(c, a.x, a.y, a.w * 1.1f, a.h, MG, 170);
                fistPath(a.x, a.y, a.face, s);
                fill(); col(MC, 255); c.drawPath(path, pt);
                c.save(); c.translate(a.x, a.y); c.scale(0.8f, 0.8f); c.translate(-a.x, -a.y);
                pt.setShader(new LinearGradient(0, a.y - 20 * s, 0, a.y + 20 * s, MH, MD, Shader.TileMode.CLAMP));
                col(0xFFFFFFFF, 255); c.drawPath(path, pt); pt.setShader(null); c.restore();
                stroke(1.6f); col(MC, 230);
                for (int i = 0; i < 3; i++) c.drawLine(a.x + a.face * 6 * s, a.y - 8 * s + i * 9 * s, a.x + a.face * 14 * s, a.y - 8 * s + i * 9 * s, pt);
                // 뒤로 늘어지는 마그마 꼬리
                for (int i = 1; i <= 4; i++) magmaBlob(c, a.x - a.face * (18 + i * 12) * s, a.y + i * 2, (10 - i * 1.6f) * s, (8 - i * 1.2f) * s, i, t);
                magmaCracks(c, a.x, a.y, 20 * s, 18 * s, a.x * 0.01f);
                stroke(2.2f); col(0xFF1A0402, 255); fistPath(a.x, a.y, a.face, s); c.drawPath(path, pt);
                break;
            }
            case 43: {   // 마그마 하운드
                float s = a.w / 70f, x = a.x, y = a.y, f = a.face;
                float jaw = 0.35f + 0.3f * Math.abs(sin(t * 0.3f));
                magmaBlob(c, x - f * 26 * s, y + 6 * s, 26 * s, 16 * s, 2, t);
                for (int i = 1; i <= 3; i++) magmaBlob(c, x - f * (46 + i * 12) * s, y + 10 * s, (9 - i * 2) * s, (7 - i * 1.5f) * s, i + 4, t);
                // 머리
                c.save(); c.translate(x, y); c.scale(f * s, s);
                glowE(c, 10, -4, 50, 34, MG, 160);
                path.reset(); path.moveTo(-20, -10); path.quadTo(-10, -30, 14, -22); path.lineTo(40, -12); path.lineTo(42, -2); path.lineTo(8, -2); path.quadTo(-14, 6, -20, -10); path.close();
                fill(); col(MC, 255); c.drawPath(path, pt);
                col(MH, 255); c.drawOval(new RectF(-12, -22, 24, -6), pt);
                // 아래턱
                c.save(); c.rotate((float) Math.toDegrees(jaw * 0.6f), 0, -4);
                path.reset(); path.moveTo(-6, -2); path.lineTo(36, 0); path.lineTo(30, 8); path.quadTo(4, 10, -6, -2); path.close();
                fill(); col(MC, 255); c.drawPath(path, pt); col(MH, 255); c.drawRect(4, 0, 28, 4, pt);
                fill(); col(0xFFFFE6B0, 255); for (int i = 0; i < 4; i++) { path.reset(); path.moveTo(8 + i * 6, 0); path.lineTo(11 + i * 6, -5); path.lineTo(14 + i * 6, 0); path.close(); c.drawPath(path, pt); }
                c.restore();
                fill(); col(0xFFFFE6B0, 255); for (int i = 0; i < 4; i++) { path.reset(); path.moveTo(12 + i * 6, -3); path.lineTo(15 + i * 6, 3); path.lineTo(18 + i * 6, -3); path.close(); c.drawPath(path, pt); }
                // 귀 (뾰족한 마그마)
                fill(); col(MC, 255); path.reset(); path.moveTo(-8, -18); path.lineTo(-20, -40); path.lineTo(2, -24); path.close(); c.drawPath(path, pt);
                glow(c, 18, -15, 10, 0xFFFFE070, 255); fill(); col(0xFFFFF4C0, 255); c.drawCircle(18, -15, 2.6f, pt);
                c.restore();
                break;
            }
            case 44: {   // 블랙홀
                float s = a.p1 <= 0 ? 1 : a.p1, k = Math.min(1, a.age / 12f) * Math.min(1, a.life / 10f), x = a.x, y = a.y;
                glowE(c, x, y, 120 * s * k, 70 * s * k, 0xFF7A2AE0, 200);
                for (int r = 0; r < 4; r++) {    // 강착 원반
                    float rx = (70 - r * 10) * s * k, ry = (20 - r * 3) * s * k;
                    astroke(6 - r); acol(r % 2 == 0 ? 0xFFD070FF : 0xFFFF8AE0, 200);
                    rf.left = x - rx; rf.right = x + rx; rf.top = y - ry; rf.bottom = y + ry;
                    c.drawArc(rf, (-t * (9 + r * 3)) % 360, 250, false, ap);
                }
                fill(); col(0xFF050008, 255); c.drawCircle(x, y, 30 * s * k, pt);
                astroke(3); acol(0xFFE0B0FF, 230); c.drawCircle(x, y, 31 * s * k, ap);          // 광자 고리
                astroke(1.2f); acol(0xFFFFFFFF, 160); c.drawCircle(x, y, 38 * s * k + sin(t * 0.3f) * 2, ap);
                // 원반 앞쪽 (블랙홀 앞을 지나가는 부분)
                astroke(5); acol(0xFFFFB0F0, 220); rf.left = x - 70 * s * k; rf.right = x + 70 * s * k; rf.top = y - 14 * s * k; rf.bottom = y + 14 * s * k; c.drawArc(rf, 20, 140, false, ap);
                if (tick % 6 == 0) { float an = rnd(0, 6.28f); bolt(x + cos(an) * 34 * s, y + sin(an) * 34 * s, x + cos(an) * 90 * s, y + sin(an) * 60 * s, 1); }
                break;
            }
            case 45: {
                astroke(5); acol(0xFFFFE070, 170); c.drawLine(a.x - a.face * 26, a.y, a.x + a.face * 6, a.y, ap);
                astroke(2); acol(0xFFFFFFFF, 255); c.drawLine(a.x - a.face * 20, a.y, a.x + a.face * 6, a.y, ap);
                glow(c, a.x + a.face * 4, a.y, 9, 0xFFFFF4A0, 255);
                break;
            }
            case 46: {
                glowE(c, a.x - a.face * 14, a.y, 54, 12, 0xFFFFE070, 220);
                astroke(4); acol(0xFFFFFFFF, 255); c.drawLine(a.x - a.face * 46, a.y, a.x + a.face * 10, a.y, ap);
                star4(c, a.x + a.face * 8, a.y, 16, t * 0.3f);
                break;
            }
            case 47: {   // 아이스 피전
                float x = a.x, y = a.y, f = a.face, flap = sin(t * 0.5f);
                glowE(c, x, y, 50, 30, ECOL[2], 170);
                c.save(); c.translate(x, y); c.scale(f, 1);
                fill(); col(0xFFE8F8FF, 240);
                path.reset(); path.moveTo(-4, -2); path.lineTo(-24, -6 - flap * 26); path.lineTo(-10, -6 - flap * 12); path.lineTo(2, -4); path.close(); c.drawPath(path, pt);   // 먼쪽 날개
                stroke(1.4f); col(0xFF4FA8D8, 255); c.drawPath(path, pt);
                fill(); col(0xFFD8F2FF, 255); c.drawOval(new RectF(-22, -8, 14, 8), pt);       // 몸
                path.reset(); path.moveTo(-20, -2); path.lineTo(-36, -8); path.lineTo(-34, 4); path.close(); c.drawPath(path, pt);   // 꼬리
                c.drawCircle(14, -6, 7, pt);                                                        // 머리
                col(0xFF7FD3FF, 255); path.reset(); path.moveTo(20, -7); path.lineTo(28, -4); path.lineTo(20, -2); path.close(); c.drawPath(path, pt);
                fill(); col(0xFF1A3A5A, 255); c.drawCircle(16, -8, 1.6f, pt);
                fill(); col(0xFFFFFFFF, 255);
                path.reset(); path.moveTo(-6, -2); path.lineTo(-20, -4 - flap * 30); path.lineTo(-30, -2 - flap * 22); path.lineTo(-14, 2); path.close(); c.drawPath(path, pt);  // 가까운 날개
                stroke(1.4f); col(0xFF4FA8D8, 255); c.drawPath(path, pt); c.drawOval(new RectF(-22, -8, 14, 8), pt);
                astroke(1.2f); acol(0xFFFFFFFF, 220); c.drawLine(-14, -3, 8, -5, ap);
                c.restore();
                break;
            }
            case 48: {   // 뱀 (연기 / 독 히드라)
                float s = a.p1 <= 0 ? 1 : a.p1, sp = (float) Math.hypot(a.vx, a.vy) + 0.01f, ux = a.vx / sp, uy = a.vy / sp;
                int cc = a.col;
                boolean poison = a.elem == 17;
                for (int i = 9; i >= 0; i--) {
                    float d = i * 9 * s, wob = sin(t * 0.25f - i * 0.6f) * 8 * s;
                    float xx = a.x - ux * d - uy * wob, yy = a.y - uy * d + ux * wob, r = (11 - i * 0.7f) * s;
                    fill(); col(poison ? lerpColor(cc, 0xFF000000, 0.25f) : lerpColor(cc, 0xFF9A9A9A, i / 14f), poison ? 255 : 220 - i * 10); c.drawCircle(xx, yy, r, pt);
                    if (poison && i % 3 == 0) { fill(); col(0xFF6AE04A, 180); c.drawCircle(xx, yy - r * 0.4f, r * 0.25f, pt); }
                }
                float ang = (float) Math.atan2(uy, ux);
                c.save(); c.translate(a.x, a.y); c.rotate((float) Math.toDegrees(ang)); c.scale(s, s);
                float op = 0.3f + 0.25f * Math.abs(sin(t * 0.2f));
                fill(); col(poison ? lerpColor(cc, 0xFF000000, 0.15f) : cc, 255);
                path.reset(); path.moveTo(-6, -8); path.quadTo(14, -14, 22, -4); path.lineTo(4, -1); path.close(); c.drawPath(path, pt);
                c.save(); c.rotate((float) Math.toDegrees(op), -4, 0);
                path.reset(); path.moveTo(-6, 6); path.quadTo(14, 10, 20, 3); path.lineTo(4, 1); path.close(); c.drawPath(path, pt); c.restore();
                fill(); col(poison ? 0xFFFFE04A : 0xFF3A3A3A, 255); c.drawCircle(6, -7, 2, pt);
                if (poison) { fill(); col(0xFFFFFFFF, 255); path.reset(); path.moveTo(14, -4); path.lineTo(16, 2); path.lineTo(18, -4); path.close(); c.drawPath(path, pt); }
                c.restore();
                break;
            }
            case 49: {   // 토네이도
                float s = a.p1 <= 0 ? 1 : a.p1, gy = gyAt(a.x), top = gy - 150 * s;
                int cc = a.col; boolean dark = a.elem == 5;
                if (dark) glowE(c, a.x, gy - 75 * s, 70 * s, 90 * s, 0xFF7A2AE0, 120);
                for (int i = 0; i < 12; i++) {
                    float u = i / 11f, yy = gy - u * 150 * s, w = (10 + u * u * 60) * s, off = sin(t * 0.15f + u * 4) * 12 * s * u;
                    stroke(5 - u * 2); col(i % 2 == 0 ? cc : lerpColor(cc, dark ? 0xFF9A4AE0 : 0xFFFFFFFF, 0.35f), 220);
                    rf.left = a.x + off - w; rf.right = a.x + off + w; rf.top = yy - 6 * s; rf.bottom = yy + 6 * s;
                    c.drawArc(rf, (t * 20 + i * 40) % 360, 260, false, pt);
                }
                for (int i = 0; i < 6; i++) { float an = t * 0.2f + i * 1.05f, h = (i * 0.15f + t * 0.01f) % 1; fill(); col(dark ? 0xFF2A1A3A : 0xFF8A6A3A, 255);
                    c.drawRect(a.x + cos(an) * (20 + h * 50) * s - 3, gy - h * 140 * s - 3, a.x + cos(an) * (20 + h * 50) * s + 3, gy - h * 140 * s + 3, pt); }
                break;
            }
            case 50: {   // 운석 / 바위
                float s = a.p1 <= 0 ? 1 : a.p1, r = 20 * s;
                boolean dark = a.p2 == 1, ru = a.p2 == 2;
                if (ru) {            // 에레보스 운석 파편: 검은 돌 + 청록 균열
                    for (int i = 1; i <= 5; i++) glow(c, a.x - a.vx * i * 1.6f, a.y - a.vy * i * 1.6f, r * (1.5f - i * 0.2f), 0xFF5AD8FF, 180 - i * 30);
                    glow(c, a.x, a.y, r * 2.2f, 0xFF5AD8FF, 170);
                    rock(c, a.x, a.y, r, r * 0.9f, t * 0.08f, 0xFF161A24);
                    astroke(1.6f); acol(0xFF9AF0FF, 255); c.drawLine(a.x - r * 0.5f, a.y - r * 0.2f, a.x + r * 0.1f, a.y + r * 0.3f, ap); c.drawLine(a.x + r * 0.1f, a.y + r * 0.3f, a.x + r * 0.5f, a.y - r * 0.1f, ap);
                    break;
                }
                if (a.vy > 3) {      // 낙하 중: 뒤로 불꼬리
                    for (int i = 1; i <= 6; i++) glow(c, a.x - a.vx * i * 1.6f, a.y - a.vy * i * 1.6f, r * (1.6f - i * 0.18f), a.elem == 9 ? 0xFFB07AFF : 0xFFFF8A3A, 200 - i * 25);
                    glow(c, a.x, a.y, r * 2.4f, 0xFFFF9A4A, 200);
                }
                if (dark) glow(c, a.x, a.y, r * 2.2f, 0xFF9A4AE0, 190);
                else if (a.elem == 9) glow(c, a.x, a.y, r * 2, ECOL[9], 140);
                rock(c, a.x, a.y, r, r * 0.9f, t * 0.08f, dark ? 0xFF2A1A3A : a.elem == 9 ? 0xFF5A4A6A : 0xFF6A5A4A);
                if (a.vy > 3) { astroke(2); acol(0xFFFFC07A, 220); c.drawCircle(a.x, a.y, r * 0.95f, ap); }
                break;
            }
            case 51: {   // 폭탄
                float r = 10;
                fill(); col(0xFF1A1A1A, 255); c.drawCircle(a.x, a.y, r, pt);
                col(0xFF5A5A5A, 255); c.drawCircle(a.x - 3, a.y - 3, r * 0.4f, pt);
                fill(); col(0xFF8A6A3A, 255); c.drawRect(a.x - 3, a.y - r - 4, a.x + 3, a.y - r + 1, pt);
                stroke(1.6f); col(0xFFC8A060, 255); c.drawLine(a.x, a.y - r - 4, a.x + 4, a.y - r - 10, pt);
                glow(c, a.x + 4, a.y - r - 10, 10 + 3 * sin(t), 0xFFFF9A3A, 255);
                break;
            }
            case 52: {   // 크랙 볼
                float r = a.w / 2;
                glow(c, a.x, a.y, r * 2.2f, 0xFFFFFFFF, 90);
                fill(); col(0xFFFFFFFF, 70); c.drawCircle(a.x, a.y, r, pt);
                stroke(2.2f); col(0xFFFFFFFF, 230); c.drawCircle(a.x, a.y, r, pt);
                stroke(1.4f); col(0xFF8A8A9A, 230);
                for (int i = 0; i < 6; i++) { float an = i * 1.05f + 0.3f; float mx = a.x + cos(an) * r * 0.45f, my = a.y + sin(an) * r * 0.45f;
                    c.drawLine(a.x, a.y, mx, my, pt); c.drawLine(mx, my, a.x + cos(an + 0.3f) * r, a.y + sin(an + 0.3f) * r, pt); }
                astroke(2); acol(0xFFFFFFFF, 160); c.drawCircle(a.x, a.y, r * (1.2f + 0.2f * sin(t * 0.4f)), ap);
                break;
            }
            case 53: {   // 땅 균열 충격파
                float gy = gyAt(a.x);
                fill(); col(0xFFFFFFFF, 160);
                path.reset(); path.moveTo(a.x - a.face * 30, gy); path.quadTo(a.x, gy - 60, a.x + a.face * 22, gy); path.close(); c.drawPath(path, pt);
                stroke(2.5f); col(0xFFFFFFFF, 255); c.drawPath(path, pt);
                for (int i = 0; i < 3; i++) { fill(); col(0xFF8A7A6A, 255); rock(c, a.x + rnd(-20, 20), gy - rnd(4, 30), rnd(4, 7), rnd(3, 6), rnd(0, 6), 0xFF7A6A5A); }
                break;
            }
            case 55: {   // 반딧불 / 파이어 모스
                boolean moth = a.p1 > 0;
                float flap = Math.abs(sin(t * 0.6f));
                glow(c, a.x, a.y, moth ? 34 : 20, 0xFFFF8A2A, 230);
                if (moth) {
                    afill(); acol(0xFFFF6A1A, 220);
                    for (int s = -1; s <= 1; s += 2) { path.reset(); path.moveTo(a.x, a.y); path.quadTo(a.x - 6, a.y + s * (8 + 14 * flap), a.x - 18, a.y + s * (6 + 18 * flap)); path.quadTo(a.x - 4, a.y + s * 4, a.x, a.y); c.drawPath(path, ap); }
                }
                fill(); col(0xFFFFF0B0, 255); c.drawCircle(a.x, a.y, moth ? 4.5f : 3, pt);
                break;
            }
            case 56: {   // 태양 (파이어 엠퍼러)
                float s = a.p1 <= 0 ? 1 : a.p1, r = 54 * s;
                glow(c, a.x, a.y, r * 3, 0xFFFF7A1A, 230);
                for (int i = 0; i < 14; i++) {   // 코로나
                    float an = i * 0.449f + t * 0.03f, l = r * (1.25f + 0.2f * sin(t * 0.3f + i * 2));
                    afill(); acol(0xFFFFA040, 180);
                    path.reset(); path.moveTo(a.x + cos(an - 0.12f) * r * 0.9f, a.y + sin(an - 0.12f) * r * 0.9f);
                    path.lineTo(a.x + cos(an) * l, a.y + sin(an) * l); path.lineTo(a.x + cos(an + 0.12f) * r * 0.9f, a.y + sin(an + 0.12f) * r * 0.9f); path.close(); c.drawPath(path, ap);
                }
                pt.setShader(new LinearGradient(a.x - r, a.y - r, a.x + r, a.y + r, 0xFFFFF0A0, 0xFFE0400E, Shader.TileMode.CLAMP));
                fill(); col(0xFFFFFFFF, 255); c.drawCircle(a.x, a.y, r, pt); pt.setShader(null);
                fill(); col(0xFFB8280C, 120); c.drawCircle(a.x + r * 0.3f, a.y + r * 0.2f, r * 0.18f, pt); c.drawCircle(a.x - r * 0.35f, a.y + r * 0.35f, r * 0.12f, pt);
                glow(c, a.x - r * 0.2f, a.y - r * 0.25f, r * 0.7f, 0xFFFFFFFF, 200);
                break;
            }
            case 57: {   // 불꽃 주먹 / 미니건 탄
                if (a.p1 < 1) { glowE(c, a.x - a.face * 8, a.y, 22, 8, 0xFFFF7A1A, 230); astroke(3); acol(0xFFFFF0B0, 255); c.drawLine(a.x - a.face * 14, a.y, a.x + a.face * 4, a.y, ap); break; }
                float s = a.w / 46f;
                for (int i = 1; i <= 5; i++) glow(c, a.x - a.face * i * 12 * s, a.y + sin(t * 0.5f + i) * 4, (26 - i * 3) * s, 0xFFFF6A1A, 200 - i * 30);
                glowE(c, a.x, a.y, a.w * 1.2f, a.h, 0xFFFF7A1A, 230);
                fistPath(a.x, a.y, a.face, s);
                fill(); col(0xFFFF8A2A, 240); c.drawPath(path, pt);
                c.save(); c.translate(a.x, a.y); c.scale(0.7f, 0.7f); c.translate(-a.x, -a.y);
                afill(); acol(0xFFFFF0A0, 255); c.drawPath(path, ap); c.restore();
                stroke(1.8f); col(0xFFB8280C, 255); fistPath(a.x, a.y, a.face, s); c.drawPath(path, pt);
                break;
            }
            case 58: {   // 임프리즌 볼
                float r = a.w / 2;
                glow(c, a.x, a.y, r * 2, 0xFFDDF0FF, 200);
                pt.setShader(new LinearGradient(a.x - r, a.y - r, a.x + r, a.y + r, 0xFFFFFFFF, 0xFFA8C8E8, Shader.TileMode.CLAMP));
                fill(); col(0xFFFFFFFF, 255); c.drawCircle(a.x, a.y, r, pt); pt.setShader(null);
                stroke(2); col(0xFF6A98C8, 255); c.drawCircle(a.x, a.y, r, pt);
                for (int i = 0; i < 6; i++) { float an = t * 0.1f + i * 1.05f; fill(); col(0xFFFFFFFF, 255); c.drawCircle(a.x + cos(an) * r * 1.3f, a.y + sin(an) * r * 0.5f, 2.5f, pt); }
                break;
            }
            case 59: {   // 구름 (연기 / 가스 / 눈보라 / 독)
                float k = Math.min(1, a.age / 10f) * Math.min(1, a.life / 20f);
                int cc = a.col == 0 ? 0xFFF0F0F0 : a.col;
                boolean floor = a.p2 == 1;
                int n = (int) clamp(a.w / 30, 4, 14);
                for (int i = 0; i < n; i++) {
                    float u = i / (float) (n - 1) - 0.5f, xx = a.x + u * a.w * 0.9f + sin(t * 0.05f + i) * 8;
                    float yy = floor ? a.y + a.h * 0.2f - Math.abs(sin(i * 1.3f)) * 10 : a.y + sin(i * 2.1f + t * 0.04f) * a.h * 0.3f;
                    float r = (floor ? 16 : a.h * 0.42f) * (0.8f + 0.3f * sin(i * 1.7f + t * 0.06f));
                    fill(); col(lerpColor(cc, 0xFF000000, a.p2 == 3 ? 0.25f : 0.08f), (int) (150 * k)); c.drawCircle(xx, yy + r * 0.2f, r, pt);
                    col(cc, (int) (190 * k)); c.drawCircle(xx - r * 0.15f, yy - r * 0.1f, r * 0.8f, pt);
                }
                if (a.p2 == 3) for (int i = 0; i < 3; i++) { float ph = (t * 0.04f + i * 0.33f) % 1; stroke(1.5f); col(0xFF6AE04A, (int) (200 * (1 - ph) * k)); c.drawCircle(a.x + (i - 1) * a.w * 0.3f, a.y - ph * 20, 3 + ph * 4, pt); }
                break;
            }
            case 60: { fill(); col(0xFFD9B36A, 255); c.drawCircle(a.x, a.y, 3.5f, pt); stroke(2); col(0xFFC09A58, 150); c.drawLine(a.x, a.y, a.x - a.vx * 1.5f, a.y - a.vy * 1.5f, pt); break; }
            case 61: {   // 큰 구체: 0 전기(블랙 볼) 1 어둠
                float r = a.w / 2;
                boolean dark = a.p1 > 0;
                glow(c, a.x, a.y, r * 2.4f, dark ? (a.elem == 18 ? 0xFF8A3AFF : 0xFF7A2AE0) : 0xFF4A8AFF, 220);
                fill(); col(dark ? 0xFF07020C : 0xFF0A1020, 255); c.drawCircle(a.x, a.y, r, pt);
                if (dark) {
                    for (int i = 0; i < 3; i++) { astroke(2.5f - i * 0.5f); acol(0xFFC890FF, 220); rf.left = a.x - r * (1.15f + i * 0.15f); rf.right = a.x + r * (1.15f + i * 0.15f); rf.top = a.y - r * 0.35f; rf.bottom = a.y + r * 0.35f;
                        c.drawArc(rf, (t * (12 + i * 5)) % 360, 220, false, ap); }
                    astroke(2.5f); acol(0xFFE0B0FF, 240); c.drawCircle(a.x, a.y, r, ap);
                } else {
                    astroke(2.5f); acol(0xFF8AC8FF, 230); c.drawCircle(a.x, a.y, r, ap);
                    for (int i = 0; i < 5; i++) {
                        float an = rnd(0, 6.28f), l = r * rnd(1.2f, 1.9f);
                        path.reset(); path.moveTo(a.x + cos(an) * r * 0.9f, a.y + sin(an) * r * 0.9f);
                        for (int j = 1; j <= 4; j++) { float u = j / 4f; path.lineTo(a.x + cos(an) * lerp(r, l, u) + rnd(-6, 6), a.y + sin(an) * lerp(r, l, u) + rnd(-6, 6)); }
                        astroke(2.2f); acol(0xFFFFF070, 255); c.drawPath(path, ap);
                    }
                }
                break;
            }
            case 62: {   // 중력장
                float s = a.p1 <= 0 ? 1 : a.p1, k = Math.min(1, a.age / 8f) * Math.min(1, a.life / 10f), gy = gyAt(a.x), top = gy - a.h - 20;
                fill(); col(ECOL[9], (int) (60 * k)); c.drawRect(a.x - a.w / 2, top, a.x + a.w / 2, gy, pt);
                astroke(2.2f);
                for (int i = 0; i < 9; i++) {
                    float xx = a.x - a.w / 2 + (i + 0.5f) * a.w / 9, ph = ((t * 0.08f + i * 0.31f) % 1);
                    acol(0xFFC8A0FF, (int) (220 * k));
                    float yy = top + ph * (gy - top);
                    c.drawLine(xx, yy - 18, xx, yy, ap); c.drawLine(xx - 5, yy - 6, xx, yy, ap); c.drawLine(xx + 5, yy - 6, xx, yy, ap);
                }
                for (int i = 0; i < 3; i++) { float ph = (t * 0.05f + i / 3f) % 1; astroke(2); acol(ECOL[9], (int) (200 * (1 - ph) * k));
                    rf.left = a.x - a.w / 2 * (1 - ph * 0.5f); rf.right = a.x + a.w / 2 * (1 - ph * 0.5f); rf.top = gy - 8; rf.bottom = gy + 4; c.drawOval(rf, ap); }
                break;
            }
            case 65: {   // 어둠 가시 분출
                float k = Math.min(1, a.age / 5f), gy = gyAt(a.x), s = a.p1 <= 0 ? 1 : a.p1;
                glowE(c, a.x, gy - 10, 40 * s, 16 * s, 0xFF7A2AE0, 200);
                for (int i = -1; i <= 1; i++) {
                    float h = (60 + (i == 0 ? 30 : 0)) * s * k, bx = a.x + i * 14 * s;
                    fill(); col(0xFF0E0418, 255);
                    path.reset(); path.moveTo(bx - 8 * s, gy); path.quadTo(bx + i * 10 * s, gy - h * 0.6f, bx + i * 16 * s, gy - h); path.quadTo(bx + 2, gy - h * 0.5f, bx + 8 * s, gy); path.close(); c.drawPath(path, pt);
                    astroke(1.5f); acol(0xFFC890FF, 200); c.drawPath(path, ap);
                }
                break;
            }
            case 66: {   // 독 늪
                float hw = a.w / 2, gy = gyAt(a.x), k = Math.min(1, a.age / 15f) * Math.min(1, a.life / 30f);
                glowE(c, a.x, gy - 10, hw, 30, 0xFFB04AF0, (int) (90 * k));
                fill(); col(0xFF4A1A6A, (int) (240 * k)); c.drawOval(new RectF(a.x - hw * k, gy - 8, a.x + hw * k, gy + 4), pt);
                col(0xFF8A3AC8, (int) (240 * k)); c.drawOval(new RectF(a.x - hw * k * 0.85f, gy - 7, a.x + hw * k * 0.85f, gy + 1), pt);
                for (int i = 0; i < 5; i++) { float ph = (t * 0.05f + i * 0.21f) % 1, xx = a.x + (((i * 53) % 100) / 100f - 0.5f) * hw * 1.6f;
                    stroke(1.5f); col(0xFFB8F07A, (int) (230 * (1 - ph) * k)); c.drawCircle(xx, gy - 6 - ph * 14, 2 + ph * 5, pt); }
                break;
            }
            case 67: {   // 브레스: 입에서 앞으로 넓어지는 불길
                boolean snow = a.elem == 14;
                float s2 = a.p1 <= 0 ? 1 : a.p1, f = a.face;
                float mx = a.x - f * cos(a.rot) * a.w / 2, my = a.y - sin(a.rot) * a.w / 2 - (s2 > 1.2f ? 18 : 6), len = a.w;
                c.save(); c.rotate((float) Math.toDegrees(a.rot) * f, mx, my);
                float k = Math.min(1, a.age / 6f);
                int[] cs = snow ? new int[]{0xFFB8E0FF, 0xFFE0F4FF, 0xFFFFFFFF} : new int[]{0xFFD8300E, 0xFFFF8A1A, 0xFFFFE07A};
                glowE(c, mx + f * len * 0.55f, my, len * 0.6f, 40 * s2, snow ? 0xFFDDF0FF : 0xFFFF7A1A, 150);
                for (int L = 0; L < 3; L++) {
                    float wMul = 1 - L * 0.3f, lMul = 1 - L * 0.18f;
                    path.reset(); path.moveTo(mx, my - 4 * wMul);
                    int n = 10;
                    for (int i = 1; i <= n; i++) { float u = i / (float) n, hw = (5 + u * 34 * s2) * wMul + sin(tick * 0.6f + i * 1.9f + L) * 5 * u * s2;
                        path.lineTo(mx + f * u * len * lMul * k, my - hw); }
                    path.quadTo(mx + f * (len * lMul * k + 18 * s2), my, mx + f * len * lMul * k, my + (5 + 34 * s2) * wMul * 0.8f);
                    for (int i = n - 1; i >= 1; i--) { float u = i / (float) n, hw = (5 + u * 30 * s2) * wMul + sin(tick * 0.5f + i * 2.3f + L + 3) * 5 * u * s2;
                        path.lineTo(mx + f * u * len * lMul * k, my + hw); }
                    path.lineTo(mx, my + 4 * wMul); path.close();
                    fill(); col(cs[L], L == 0 ? 210 : 235); c.drawPath(path, pt);
                }
                glow(c, mx + f * 6, my, 20 * s2, 0xFFFFFFFF, 230);
                c.restore();
                break;
            }
            case 78: {   // 루인 클로: 청록 발톱 자국 3줄
                float s2 = a.p1 <= 0 ? 1 : a.p1;
                c.save(); c.translate(a.x, a.y); c.rotate((float) Math.toDegrees(a.rot) * a.face); c.scale(a.face * s2, s2);
                glowE(c, 0, 0, 34, 30, 0xFF5AD8FF, 200);
                for (int i = -1; i <= 1; i++) {
                    path.reset(); path.moveTo(-18, -16 + i * 11); path.quadTo(6, -10 + i * 11, 24, 4 + i * 11); path.quadTo(4, -4 + i * 11, -18, -12 + i * 11); path.close();
                    fill(); col(0xFF2AA8E0, 230); c.drawPath(path, pt);
                    afill(); acol(0xFFD8FBFF, 230); c.drawPath(path, ap);
                }
                c.restore();
                if (a.age % 2 == 0) addFx(F_SPARK, a.x, a.y + rnd(-10, 10), -a.vx * 0.2f, rnd(-1, 1), 10, 0, 0xFF5AD8FF);
                break;
            }
            case 69: {   // 퀵샌드
                float gy = gyAt(a.x), hw = a.w / 2, k = Math.min(1, a.age / 15f) * Math.min(1, a.life / 30f);
                fill(); col(0xFF8A6A3A, (int) (230 * k)); c.drawOval(new RectF(a.x - hw * k, gy - 9, a.x + hw * k, gy + 5), pt);
                for (int i = 0; i < 4; i++) { astroke(2); acol(0xFFF0D8A0, (int) (180 * k)); float r = (0.25f + i * 0.2f) * hw * k;
                    rf.left = a.x - r; rf.right = a.x + r; rf.top = gy - 2 - r * 0.07f - 3; rf.bottom = gy - 2 + r * 0.07f + 3; c.drawArc(rf, (t * (8 - i) + i * 90) % 360, 200, false, ap); }
                fill(); col(0xFF3A2A14, (int) (220 * k)); c.drawOval(new RectF(a.x - 14 * k, gy - 4, a.x + 14 * k, gy + 1), pt);
                break;
            }
            case 70: {   // 눈사태 / 독 해일
                float gy = gyAt(a.x); int cc = a.col == 0 ? 0xFFF4FAFF : a.col;
                float hh = a.h, f = a.face;
                path.reset(); path.moveTo(a.x - f * a.w * 0.7f, gy);
                path.quadTo(a.x - f * a.w * 0.3f, gy - hh * 0.6f, a.x + f * a.w * 0.15f, gy - hh);
                path.quadTo(a.x + f * a.w * 0.5f, gy - hh * 1.05f, a.x + f * a.w * 0.45f, gy - hh * 0.6f);
                path.quadTo(a.x + f * a.w * 0.3f, gy - hh * 0.75f, a.x + f * a.w * 0.25f, gy - hh * 0.5f);
                path.quadTo(a.x + f * a.w * 0.5f, gy - hh * 0.2f, a.x + f * a.w * 0.55f, gy); path.close();
                fill(); col(lerpColor(cc, 0xFF000000, 0.2f), 230); c.drawPath(path, pt);
                c.save(); c.translate(a.x, gy); c.scale(0.85f, 0.85f); c.translate(-a.x, -gy); col(cc, 240); c.drawPath(path, pt); c.restore();
                stroke(2.2f); col(lerpColor(cc, 0xFF000000, 0.5f), 255); c.drawPath(path, pt);
                for (int i = 0; i < 6; i++) { fill(); col(0xFFFFFFFF, 220); c.drawCircle(a.x + f * rnd(0, a.w * 0.5f), gy - rnd(0, hh), rnd(2, 4), pt); }
                break;
            }
            case 71: {   // 독 방울
                float r = a.w / 2;
                glow(c, a.x, a.y, r * 1.8f, 0xFFB04AF0, 170);
                fill(); col(0xFF6A1A9A, 255);
                path.reset(); path.moveTo(a.x, a.y - r * 1.5f); path.quadTo(a.x + r * 1.1f, a.y, a.x, a.y + r); path.quadTo(a.x - r * 1.1f, a.y, a.x, a.y - r * 1.5f); path.close(); c.drawPath(path, pt);
                col(0xFFB04AF0, 255); c.drawCircle(a.x, a.y + r * 0.1f, r * 0.6f, pt);
                col(0xFFE8C8FF, 255); c.drawCircle(a.x - r * 0.3f, a.y - r * 0.3f, r * 0.2f, pt);
                break;
            }
            case 72: {   // 빛의 검 (아래로)
                glowE(c, a.x, a.y, 20, 50, 0xFFFFE070, 230);
                fill(); col(0xFFFFFFF0, 255);
                path.reset(); path.moveTo(a.x - 5, a.y - 30); path.lineTo(a.x + 5, a.y - 30); path.lineTo(a.x + 4, a.y + 22); path.lineTo(a.x, a.y + 32); path.lineTo(a.x - 4, a.y + 22); path.close(); c.drawPath(path, pt);
                col(0xFFFFD040, 255); c.drawRect(a.x - 13, a.y - 34, a.x + 13, a.y - 29, pt); c.drawRect(a.x - 2.5f, a.y - 46, a.x + 2.5f, a.y - 34, pt);
                glow(c, a.x, a.y - 48, 8, 0xFFFFFFFF, 255);
                break;
            }
            case 73: {   // 하늘에서 내려오는 빛기둥
                float s = a.p1 <= 0 ? 1 : a.p1, k = Math.min(1, a.life / 14f), gy = gyAt(a.x), w = 22 * s * (0.6f + 0.4f * k);
                boolean ru = a.elem == 18; int pc = ru ? 0xFF2AA8E0 : 0xFFFFD040, pc2 = ru ? 0xFFD0F8FF : 0xFFFFF8D0;
                for (int i = 0; i < 8; i++) glowE(c, a.x, gy - i * 50, w * 2.2f, 40, ru ? 0xFF5AD8FF : 0xFFFFE070, (int) (60 * k));
                fill(); col(pc, (int) (170 * k)); c.drawRect(a.x - w, gy - 420, a.x + w, gy, pt);
                col(pc2, (int) (230 * k)); c.drawRect(a.x - w * 0.45f, gy - 420, a.x + w * 0.45f, gy, pt);
                afill(); acol(0xFFFFFFFF, (int) (120 * k)); c.drawRect(a.x - w * 0.2f, gy - 420, a.x + w * 0.2f, gy, ap);
                for (int i = 0; i < 3; i++) { astroke(3); acol(0xFFFFFFFF, (int) (200 * k)); float r = (40 + i * 30 + (1 - k) * 60) * s; rf.left = a.x - r; rf.right = a.x + r; rf.top = gy - r * 0.15f; rf.bottom = gy + r * 0.15f; c.drawOval(rf, ap); }
                break;
            }
            case 74: {   // 공기 충격파
                float k = Math.min(1, a.life / 20f), f = a.face, s = a.h / 110f;
                int cc = a.elem == 17 ? 0xFFB04AF0 : 0xFFFFFFFF;
                astroke(10 * k + 2); acol(cc, (int) (140 * k));
                rf.left = a.x - 30 * s; rf.right = a.x + 30 * s; rf.top = a.y - a.h / 2; rf.bottom = a.y + a.h / 2;
                c.drawArc(rf, f > 0 ? -70 : 110, 140, false, ap);
                astroke(3); acol(0xFFFFFFFF, (int) (255 * k)); c.drawArc(rf, f > 0 ? -60 : 120, 120, false, ap);
                if (a.age % 3 == 0) addFx(F_PUFF, a.x, gyAt(a.x), -f * rnd(0.5f, 2), rnd(-2, -0.5f), 26, rnd(6, 10), 0xFFE8E0D0);
                break;
            }
            case 75: {   // 파이로 배리어
                float k = Math.min(1, a.age / 10f) * Math.min(1, a.life / 15f);
                for (int i = 0; i < 18; i++) {
                    float an = t * 0.07f + i * 0.349f, xx = a.x + cos(an) * a.w / 2, yy = a.y + sin(an) * 20;
                    glow(c, xx, yy - 10, 22, 0xFFFF7A1A, (int) (230 * k * (sin(an) > 0 ? 1 : 0.5f)));
                }
                astroke(3); acol(0xFFFFC04A, (int) (200 * k)); rf.left = a.x - a.w / 2; rf.right = a.x + a.w / 2; rf.top = a.y - 20; rf.bottom = a.y + 20; c.drawOval(rf, ap);
                break;
            }
        }
    }
    private void star4(Canvas c, float x, float y, float r, float rot) {
        path.reset();
        for (int i = 0; i < 8; i++) { float an = rot + i * 0.785f, rr = i % 2 == 0 ? r : r * 0.22f; if (i == 0) path.moveTo(x + cos(an) * rr, y + sin(an) * rr); else path.lineTo(x + cos(an) * rr, y + sin(an) * rr); }
        path.close(); afill(); acol(0xFFFFFFFF, 255); c.drawPath(path, ap);
    }

    /** 바닥에 남는 흔적: 그을음 / 균열 (캐릭터보다 먼저 그린다) */
    private void drawDecals(Canvas c) {
        for (Fx f : fx) {
            if (f.kind == F_SCORCH) {
                float k = Math.min(1, f.life / 60f);
                fill(); col(f.c, (int) (110 * k)); c.drawOval(new RectF(f.x - f.size, f.y - f.size * 0.14f, f.x + f.size, f.y + f.size * 0.1f), pt);
            } else if (f.kind == F_CRACK) {
                float k = Math.min(1, f.life / 40f);
                stroke(2); col(f.c, (int) (220 * k));
                for (int i = 0; i < 5; i++) {
                    float an = f.rot + i * 1.25f, l = f.size * (0.6f + ((i * 37) % 10) / 20f);
                    float mx = f.x + cos(an) * l * 0.5f, my = f.y + sin(an) * l * 0.08f;
                    c.drawLine(f.x, f.y, mx, my, pt); c.drawLine(mx, my, f.x + cos(an + 0.3f) * l, f.y + sin(an + 0.3f) * l * 0.12f, pt);
                }
            }
        }
    }
    private void drawFx2(Canvas c, Fx f) {
        float k = f.life / f.max;
        switch (f.kind) {
            case F_SMOKE: { float r = f.size * (1.6f - k * 0.6f); fill(); col(f.c, (int) (150 * k)); c.drawCircle(f.x, f.y, r, pt); col(lerpColor(f.c, 0xFFFFFFFF, 0.2f), (int) (90 * k)); c.drawCircle(f.x - r * 0.2f, f.y - r * 0.25f, r * 0.6f, pt); break; }
            case F_DEBRIS: rock(c, f.x, f.y, f.size, f.size * 0.8f, f.rot, f.c); break;
            case F_DRIP: {
                if (f.rot < -50) { fill(); col(f.c, (int) (220 * k)); c.drawOval(new RectF(f.x - f.size * 1.6f, f.y - 2, f.x + f.size * 1.6f, f.y + 1), pt); break; }
                glow(c, f.x, f.y, f.size * 2.5f, f.c, 160);
                fill(); col(f.c, 255);
                path.reset(); path.moveTo(f.x, f.y - f.size * 2); path.quadTo(f.x + f.size, f.y, f.x, f.y + f.size); path.quadTo(f.x - f.size, f.y, f.x, f.y - f.size * 2); path.close(); c.drawPath(path, pt);
                break;
            }
            case F_SNOWJET: { astroke(f.size); acol(0xFFFFFFFF, (int) (230 * k)); c.drawLine(f.x, f.y, f.x - f.vx * 1.5f, f.y - f.vy * 1.5f, ap); glow(c, f.x, f.y, f.size * 2.5f, 0xFFBFE8FF, (int) (150 * k)); break; }
            case F_MUSH: {
                float g = 1 - k, h = f.size * 2.2f * Math.min(1, g * 3), cap = f.size * (0.6f + g);
                fill(); col(f.c, (int) (200 * k)); c.drawRect(f.x - cap * 0.18f, f.y - h, f.x + cap * 0.18f, f.y, pt);
                for (int i = 0; i < 7; i++) { float an = i * 0.9f; col(i % 2 == 0 ? f.c : lerpColor(f.c, 0xFFFF9A3A, 0.3f), (int) (210 * k));
                    c.drawCircle(f.x + cos(an) * cap * 0.55f, f.y - h + sin(an) * cap * 0.25f, cap * 0.42f, pt); }
                glowE(c, f.x, f.y - h + cap * 0.3f, cap * 1.1f, cap * 0.4f, 0xFFFF7A1A, (int) (200 * k));
                break;
            }
            case F_TENDRIL: {
                float g = k > 0.5f ? (1 - k) * 2 : k * 2, l = f.size * g;
                path.reset(); path.moveTo(f.x, f.y);
                path.quadTo(f.x + f.face * l * 0.5f, f.y + sin(f.rot * 5) * 40, f.x + f.face * cos(f.rot) * l, f.y + sin(f.rot) * l);
                stroke(9 * k + 2); col(f.c, 255); c.drawPath(path, pt);
                astroke(2); acol(0xFFC890FF, 200); c.drawPath(path, ap);
                break;
            }
            case F_MIRROR: {
                float h = f.size * 1.6f, w = 6, sh = 1 - k;
                glowE(c, f.x, f.y, 30, h, 0xFFFFF4A0, (int) (200 * k));
                fill(); col(0xFFFFFFFF, (int) (220 * k));
                path.reset(); path.moveTo(f.x - w, f.y - h); path.lineTo(f.x + w, f.y - h + 10); path.lineTo(f.x + w, f.y + h); path.lineTo(f.x - w, f.y + h - 10); path.close(); c.drawPath(path, pt);
                stroke(2); col(0xFFFFD040, (int) (255 * k)); c.drawPath(path, pt);
                astroke(1.5f); acol(0xFFFFFFFF, (int) (255 * k)); c.drawLine(f.x - 3, f.y - h * 0.6f + sh * 40, f.x + 3, f.y - h * 0.3f + sh * 40, ap);
                break;
            }
            case F_AIRCRACK: {
                astroke(2.2f); acol(0xFFFFFFFF, (int) (255 * k));
                for (int i = 0; i < 10; i++) {
                    float an = i * 0.628f, l = f.size * (0.7f + ((i * 41) % 10) / 15f);
                    float mx = f.x + cos(an) * l * 0.45f, my = f.y + sin(an) * l * 0.45f;
                    c.drawLine(f.x, f.y, mx, my, ap); c.drawLine(mx, my, f.x + cos(an + 0.2f) * l, f.y + sin(an + 0.2f) * l, ap);
                    c.drawLine(mx, my, f.x + cos(an + 0.31f) * l * 0.55f, f.y + sin(an + 0.31f) * l * 0.55f, ap);
                }
                astroke(1.5f); c.drawCircle(f.x, f.y, f.size * 0.35f, ap);
                glow(c, f.x, f.y, f.size * 0.7f, 0xFFFFFFFF, (int) (180 * k));
                break;
            }
            case F_SCRCRACK: {
                astroke(3); acol(0xFFFFFFFF, (int) (255 * Math.min(1, k * 2)));
                for (int i = 0; i < 16; i++) {
                    float an = i * 0.3927f + 0.1f, l = 700;
                    float px1 = f.x, py1 = f.y;
                    path.reset(); path.moveTo(px1, py1);
                    for (int j = 1; j <= 5; j++) { float u = j / 5f; path.lineTo(f.x + cos(an + ((i * j * 13) % 7 - 3) * 0.03f) * l * u, f.y + sin(an + ((i * j * 7) % 5 - 2) * 0.03f) * l * u); }
                    c.drawPath(path, ap);
                }
                for (int r = 1; r <= 3; r++) { astroke(2); c.drawCircle(f.x, f.y, r * 90, ap); }
                break;
            }
            case F_BITE: {
                float cl = Math.min(1, (1 - k) * 3), gap = 26 * (1 - cl);
                fill(); col(0xFFFFFFFF, (int) (255 * k));
                for (int i = 0; i < 5; i++) {
                    float xx = f.x - 28 + i * 14;
                    path.reset(); path.moveTo(xx - 6, f.y - gap - 14); path.lineTo(xx, f.y - gap); path.lineTo(xx + 6, f.y - gap - 14); path.close(); c.drawPath(path, pt);
                    path.reset(); path.moveTo(xx - 6, f.y + gap + 14); path.lineTo(xx, f.y + gap); path.lineTo(xx + 6, f.y + gap + 14); path.close(); c.drawPath(path, pt);
                }
                stroke(2); col(INK, (int) (255 * k)); c.drawLine(f.x - 36, f.y - gap - 14, f.x + 36, f.y - gap - 14, pt); c.drawLine(f.x - 36, f.y + gap + 14, f.x + 36, f.y + gap + 14, pt);
                break;
            }
        }
    }

    // ================= 변신 모습 =================
    private void drawCreature(Canvas c, float x, float y, int face, int kind, float alpha) {
        int a = (int) (255 * alpha);
        float t = tick;
        c.save(); c.translate(x, y); c.scale(face, 1);
        if (morphAnim > 0) { float s = 1 - morphAnim / 30f * 0.5f; c.scale(s, s); }
        if (kind >= 19) {
            drawBeast(c, kind, a, t);
        } else if (kind == F_DRAGON) {
            glowE(c, 0, -86, 200, 90, 0xFF8A3AE0, 60 + (int) (20 * sin(t * 0.1f)));
            drawEastDragon(c, true, a, t);
        } else if (kind == F_EREBUS) {
            drawNidhogg(c, a, t);
        } else if (kind == F_TREX) {
            int body = 0xFF5A6A32, belly = 0xFFC8B880;
            float walk = Math.abs(pvx) > 0.4f ? pWalk : 0, bob = Math.abs(sin(walk)) * 3;
            float hipY = -64 - bob;
            // 다리
            for (int s = -1; s <= 1; s += 2) {
                float ph = walk + (s > 0 ? 0 : 3.14f), th = sin(ph) * 0.6f;
                float kx = -6 + s * 6 + sin(th) * 22, ky = hipY + 30, fx2 = kx - 6 + sin(th + 0.6f) * 16, fy = -2 - Math.max(0, sin(ph + 1.6f)) * 8;
                stroke(s > 0 ? 16 : 13); col(s > 0 ? body : lerpColor(body, 0xFF000000, 0.3f), a);
                c.drawLine(-6, hipY, kx, ky, pt); c.drawLine(kx, ky, fx2, fy, pt);
                stroke(2.5f); col(INK, a); c.drawLine(fx2 - 8, fy, fx2 + 14, fy, pt);
            }
            // 꼬리
            path.reset(); path.moveTo(-30, hipY - 6); path.cubicTo(-70, hipY - 10, -110, hipY - 20 + sin(t * 0.08f) * 8, -150, hipY - 34 + sin(t * 0.08f + 1) * 10);
            stroke(26); col(body, a); c.drawPath(path, pt); stroke(12); col(body, a); c.drawPath(path, pt);
            // 몸통
            fill(); col(body, a);
            path.reset(); path.moveTo(-40, hipY - 18); path.quadTo(-10, hipY - 46, 30, hipY - 40); path.quadTo(48, hipY - 20, 30, hipY + 10); path.quadTo(-10, hipY + 22, -40, hipY + 4); path.close(); c.drawPath(path, pt);
            col(belly, a); c.drawOval(new RectF(-20, hipY - 6, 34, hipY + 14), pt);
            stroke(2.5f); col(INK, a); c.drawPath(path, pt);
            // 짧은 팔
            stroke(5); col(body, a); c.drawLine(30, hipY - 14, 42, hipY - 4, pt); c.drawLine(42, hipY - 4, 46, hipY + 2, pt);
            // 머리
            float hx = 44, hy = hipY - 52 + sin(t * 0.07f) * 2;
            boolean open = biteT > 0;
            float jaw = open ? 0.6f * Math.min(1, biteT / 9f) : 0.06f;
            fill(); col(body, a);
            path.reset(); path.moveTo(hx - 16, hy - 10); path.quadTo(hx + 10, hy - 26, hx + 50, hy - 12); path.lineTo(hx + 54, hy); path.lineTo(hx - 6, hy + 4); path.close(); c.drawPath(path, pt);
            stroke(2.5f); col(INK, a); c.drawPath(path, pt);
            c.save(); c.rotate((float) Math.toDegrees(jaw), hx - 8, hy + 2);
            fill(); col(lerpColor(body, 0xFF000000, 0.15f), a);
            path.reset(); path.moveTo(hx - 8, hy + 2); path.lineTo(hx + 48, hy + 2); path.lineTo(hx + 42, hy + 14); path.quadTo(hx + 10, hy + 18, hx - 8, hy + 8); path.close(); c.drawPath(path, pt);
            stroke(2); col(INK, a); c.drawPath(path, pt);
            fill(); col(0xFFFFFFF0, a); for (int i = 0; i < 6; i++) { path.reset(); path.moveTo(hx + 4 + i * 7, hy + 3); path.lineTo(hx + 7 + i * 7, hy - 4); path.lineTo(hx + 10 + i * 7, hy + 3); path.close(); c.drawPath(path, pt); }
            c.restore();
            fill(); col(0xFFFFFFF0, a); for (int i = 0; i < 6; i++) { path.reset(); path.moveTo(hx + 4 + i * 7, hy); path.lineTo(hx + 7 + i * 7, hy + 6); path.lineTo(hx + 10 + i * 7, hy); path.close(); c.drawPath(path, pt); }
            fill(); col(0xFFFFE04A, a); c.drawCircle(hx + 14, hy - 12, 3.5f, pt); col(INK, a); c.drawCircle(hx + 15, hy - 12, 1.6f, pt);
            stroke(2.5f); col(INK, a); c.drawLine(hx + 6, hy - 18, hx + 22, hy - 16, pt);
        }
        if (kind == F_VENOM || kind == 38) {
            boolean dm = kind == 38;
            int body = dm ? 0xFF1E1420 : 0xFF7A1020, hi = dm ? 0xFFFF6A1A : 0xFFD8304A;
            float br = sin(t * 0.08f) * 3;
            glowE(c, 0, -70, 90, 90, dm ? 0xFFFF5A1A : 0xFFC8203A, 110);
            // 다리
            stroke(16); col(body, a); c.drawLine(-12, -40, -18, -2, pt); c.drawLine(12, -40, 18, -2, pt);
            // 몸 (흘러내리는 독)
            path.reset();
            int n = 18;
            for (int i = 0; i <= n; i++) {
                float an = i / (float) n * 6.2832f, r = 44 + 5 * sin(t * 0.2f + i * 1.9f);
                float xx = cos(an) * r * 0.9f, yy = -82 + br + sin(an) * r * 1.05f + (sin(an) > 0.5f ? 6 * sin(t * 0.15f + i) : 0);
                if (i == 0) path.moveTo(xx, yy); else path.lineTo(xx, yy);
            }
            path.close();
            fill(); col(body, a); c.drawPath(path, pt);
            col(hi, a); c.drawOval(new RectF(-22, -110 + br, 18, -70 + br), pt);
            stroke(2.5f); col(0xFF2A0610, a); c.drawPath(path, pt);
            // 팔
            for (int s = -1; s <= 1; s += 2) {
                float sw = sin(t * 0.1f + s) * 0.3f + (atkT > 0 && s > 0 ? -1.2f : 0);
                stroke(14); col(body, a);
                float ex = s * 40 + 10, ey = -96 + br, hx = ex + cos(1.2f + sw) * 36 * (s > 0 ? 1 : -0.6f), hy = ey + sin(1.2f + sw) * 36;
                c.drawLine(s * 30, -104 + br, ex, ey, pt); c.drawLine(ex, ey, hx, hy, pt);
                fill(); col(hi, a); c.drawCircle(hx, hy, 9, pt);
            }
            // 머리 + 뿔
            fill(); col(body, a); c.drawCircle(6, -136 + br, 18, pt);
            stroke(2.5f); col(0xFF2A0610, a); c.drawCircle(6, -136 + br, 18, pt);
            fill(); col(0xFFE8D8F8, a);
            for (int s = -1; s <= 1; s += 2) { path.reset(); path.moveTo(6 + s * 10, -148 + br); path.quadTo(6 + s * 24, -166 + br, 6 + s * 18, -178 + br); path.quadTo(6 + s * 14, -160 + br, 6 + s * 4, -150 + br); path.close(); c.drawPath(path, pt); }
            glow(c, 14, -138 + br, 10, 0xFFFFE04A, 255); fill(); col(0xFFFFF0B0, a); c.drawCircle(14, -138 + br, 3, pt);
            if (tick % 5 == 0) addFx(dm ? F_FIRE : F_DRIP, x + face * rnd(-30, 30), y - rnd(50, 110), 0, dm ? -1.5f : 0.5f, dm ? 24 : 80, rnd(3, 5), dm ? 0 : 0xFFC8203A);
            if (tick % 30 == 0 && morph == F_VENOM) zone(px, gyAt(px) - 8, 160, 26, fruitDmg() * 0.3f, 66, 120, 18, 17);
        }
        c.restore();
    }

    // 동양 용 (용용: 청룡 / 에레보스: 흑룡) — 날개 없이 몸을 굽이치며 떠다닌다
    private final float[] dsx = new float[26], dsy = new float[26];
    private void drawEastDragon(Canvas c, boolean blk, int a, float t) {
        int body = 0xFF16121C, body2 = 0xFF3A2E40, belly = 0xFFE0542A;
        int mane = 0xFF0A080E, horn = 0xFFE8DCC0, eye = 0xFFFF7A1A;
        int n = dsx.length;
        float sp = diveT > 0 ? 0.25f : 0.09f;
        // 척추: 머리(0)에서 꼬리(n-1)로, 사인파로 굽이친다
        for (int i = 0; i < n; i++) {
            float s = i / (float) (n - 1);
            dsx[i] = 70 - s * 300;
            dsy[i] = -86 + sin(s * 7.5f - t * sp) * 26 * (0.35f + s) + s * 30;
        }
        if (diveT > 0) for (int i = 0; i < n; i++) dsy[i] -= (n - i) * 2.2f;
        // 구름 (발밑)
        for (int i = 0; i < 4; i++) {
            float cx = dsx[6 + i * 5], cy = dsy[6 + i * 5] + 26;
            fill(); col(0xFFFFFFFF, (int) (a * 0.85f)); c.drawCircle(cx, cy, 14, pt); c.drawCircle(cx + 14, cy + 2, 11, pt); c.drawCircle(cx - 13, cy + 3, 10, pt);
            stroke(1.6f); col(0xFFC8B890, a);
            rf.left = cx - 8; rf.top = cy - 8; rf.right = cx + 8; rf.bottom = cy + 8; c.drawArc(rf, 90, 270, false, pt);
        }
        if (blk) glowE(c, dsx[n / 2], dsy[n / 2], 190, 80, 0xFF7A2AE0, 70);
        // 갈기(등 위) — 몸보다 먼저
        for (int i = 2; i < n - 2; i += 2) {
            float s = i / (float) (n - 1), r = rad(s);
            float nx = dsy[i + 1] - dsy[i - 1], ny = -(dsx[i + 1] - dsx[i - 1]); float l = (float) Math.hypot(nx, ny) + 0.01f; nx /= l; ny /= l;
            if (ny > 0) { nx = -nx; ny = -ny; }
            float bx = dsx[i] + nx * r * 0.7f, by = dsy[i] + ny * r * 0.7f, len = (blk ? 24 : 16) * (1 - s * 0.5f) + 4 * sin(t * 0.2f + i);
            fill(); col(mane, a);
            path.reset(); path.moveTo(bx - 6, by); path.quadTo(bx + nx * len * 0.6f + 6, by + ny * len * 0.6f, bx + nx * len + 12, by + ny * len - 2); path.quadTo(bx + nx * len * 0.3f + 8, by + ny * len * 0.3f, bx + 8, by); path.close();
            c.drawPath(path, pt);
            if (blk && i % 4 == 0 && tick % 3 == 0) addFx(F_SMOKE, px + pface * (bx), py + by, -pface * 0.6f, -0.8f, 30, rnd(5, 9), 0xFF0E0A14);
        }
        // 몸통 다각형
        path.reset();
        for (int i = 0; i < n; i++) { float[] q = edge(i, 1); if (i == 0) path.moveTo(q[0], q[1]); else path.lineTo(q[0], q[1]); }
        for (int i = n - 1; i >= 0; i--) { float[] q = edge(i, -1); path.lineTo(q[0], q[1]); }
        path.close();
        fill(); col(body, a); c.drawPath(path, pt);
        // 배 비늘 띠
        stroke(1); 
        for (int i = 1; i < n - 1; i++) {
            float s = i / (float) (n - 1), r = rad(s);
            float[] lo = edge(i, -1);
            float cx = (lo[0] * 2 + dsx[i]) / 3, cy = (lo[1] * 2 + dsy[i]) / 3;
            fill(); col(belly, a); c.drawCircle(cx, cy, r * 0.45f, pt);
            stroke(1.2f); col(lerpColor(belly, 0xFF000000, 0.35f), a); c.drawLine(cx - r * 0.4f, cy, cx + r * 0.4f, cy, pt);
        }
        // 등 비늘 무늬
        for (int i = 1; i < n - 1; i += 1) {
            float s = i / (float) (n - 1), r = rad(s);
            stroke(1.4f); col(body2, (int) (a * 0.8f));
            rf.left = dsx[i] - r * 0.5f; rf.right = dsx[i] + r * 0.5f; rf.top = dsy[i] - r * 0.6f; rf.bottom = dsy[i] + r * 0.2f;
            c.drawArc(rf, 200, 140, false, pt);
        }
        stroke(2.4f); col(INK, a); c.drawPath(path, pt);
        // 다리 2쌍 (발톱)
        for (int li : new int[]{5, 15}) {
            float s = li / (float) (n - 1), r = rad(s);
            float[] lo = edge(li, -1);
            float sw = sin(t * 0.15f + li) * 0.4f;
            float kx = lo[0] + 10 + sw * 8, ky = lo[1] + 14, fx2 = kx + 10, fy = ky + 8;
            stroke(r * 0.55f); col(body, a); c.drawLine(lo[0], lo[1] - 2, kx, ky, pt); c.drawLine(kx, ky, fx2, fy, pt);
            stroke(2); col(horn, a); for (int k = -1; k <= 1; k++) c.drawLine(fx2, fy, fx2 + 6, fy + 4 + k * 4, pt);
        }
        // 꼬리 끝 털
        fill(); col(mane, a);
        float tx = dsx[n - 1], ty = dsy[n - 1];
        path.reset(); path.moveTo(tx + 4, ty - 4); path.quadTo(tx - 20, ty - 18 + sin(t * 0.2f) * 6, tx - 34, ty - 6); path.quadTo(tx - 18, ty + 2, tx - 30, ty + 12); path.quadTo(tx - 10, ty + 8, tx + 4, ty + 5); path.close(); c.drawPath(path, pt);
        // 머리
        float hx = dsx[0], hy = dsy[0];
        float ang = (float) Math.atan2(dsy[0] - dsy[2], dsx[0] - dsx[2]);
        boolean open = streamT > 0 || biteT > 0;
        float jaw = open ? 0.5f + 0.08f * sin(t * 0.5f) : 0.1f;
        c.save(); c.translate(hx, hy); c.rotate((float) Math.toDegrees(ang * 0.6f));
        // 목 갈기
        fill(); col(mane, a);
        for (int k = 0; k < 4; k++) { path.reset(); path.moveTo(-6, -10 + k * 6); path.quadTo(-26 - k * 4, -18 + k * 8 + sin(t * 0.2f + k) * 4, -40 - k * 3, -12 + k * 10); path.quadTo(-22, -4 + k * 6, -6, -4 + k * 6); path.close(); c.drawPath(path, pt); }
        // 뿔 (사슴뿔처럼 갈라진다)
        c.save(); if (blk) { c.translate(2, -14); c.scale(1.6f, 1.6f); c.translate(-2, 14); }
        stroke(4); col(horn, a);
        c.drawLine(2, -14, -22, -38, pt); c.drawLine(-12, -27, -8, -44, pt); c.drawLine(-22, -38, -34, -42, pt); c.drawLine(-22, -38, -20, -54, pt);
        c.drawLine(10, -14, -6, -42, pt); c.drawLine(-2, -32, 6, -46, pt);
        stroke(1.5f); col(INK, a); c.drawLine(2, -14, -22, -38, pt);
        c.restore();
        // 위턱 + 주둥이
        fill(); col(body, a);
        path.reset(); path.moveTo(-10, -14); path.quadTo(14, -22, 34, -14); path.quadTo(48, -14, 52, -6); path.lineTo(50, 0); path.lineTo(6, 2); path.quadTo(-10, 4, -14, -4); path.close(); c.drawPath(path, pt);
        stroke(2.4f); col(INK, a); c.drawPath(path, pt);
        fill(); col(belly, a); c.drawOval(new RectF(36, -12, 50, -6), pt);   // 코
        // 아래턱
        c.save(); c.rotate((float) Math.toDegrees(jaw), 0, 0);
        fill(); col(lerpColor(body, 0xFF000000, 0.2f), a);
        path.reset(); path.moveTo(-6, 0); path.lineTo(46, 2); path.lineTo(40, 9); path.quadTo(10, 12, -6, 5); path.close(); c.drawPath(path, pt);
        stroke(2); col(INK, a); c.drawPath(path, pt);
        fill(); col(0xFFE0303A, a); c.drawRect(6, 1, 38, 4, pt);   // 혀
        fill(); col(0xFFFFFFF0, a); for (int i = 0; i < 5; i++) { path.reset(); path.moveTo(10 + i * 7, 2); path.lineTo(13 + i * 7, -4); path.lineTo(16 + i * 7, 2); path.close(); c.drawPath(path, pt); }
        c.restore();
        fill(); col(0xFFFFFFF0, a); for (int i = 0; i < 5; i++) { path.reset(); path.moveTo(10 + i * 7, 0); path.lineTo(13 + i * 7, 6); path.lineTo(16 + i * 7, 0); path.close(); c.drawPath(path, pt); }
        if (open) glow(c, 52, 0, 24, blk ? 0xFF9A4AFF : 0xFF7AD0FF, 220);
        // 수염
        stroke(1.8f); col(blk ? 0xFFE8DCC0 : 0xFFFFFFFF, a);
        path.reset(); path.moveTo(40, -6); path.cubicTo(20, 10 + sin(t * 0.1f) * 6, 0, 30, -30, 26 + sin(t * 0.12f) * 8); c.drawPath(path, pt);
        path.reset(); path.moveTo(44, -8); path.cubicTo(30, -30, 10, -26 + sin(t * 0.1f + 1) * 6, -20, -40); c.drawPath(path, pt);
        // 눈 + 눈썹 장식
        glow(c, 18, -12, 12, eye, 255);
        fill(); col(eye, a); c.drawOval(new RectF(12, -15, 24, -9), pt); col(INK, a); c.drawCircle(19, -12, 1.8f, pt);
        stroke(2.4f); col(blk ? 0xFFC8963A : 0xFFF0E2B0, a); c.drawLine(8, -18, 26, -16, pt);
        if (blk) { fill(); col(0xFFC8302A, a); c.drawCircle(0, -16, 3, pt); col(0xFFC8963A, a); c.drawCircle(0, -16, 1.6f, pt); }
        c.restore();
    }
    private float rad(float s) { return 17 * (1 - s * 0.72f) + 3; }
    private float[] edge(int i, int side) {
        int n = dsx.length; float s = i / (float) (n - 1), r = rad(s);
        int a0 = Math.max(0, i - 1), a1 = Math.min(n - 1, i + 1);
        float tx = dsx[a1] - dsx[a0], ty = dsy[a1] - dsy[a0], l = (float) Math.hypot(tx, ty) + 0.01f;
        float nx = -ty / l, ny = tx / l;            // 아래쪽 법선
        if (ny < 0) { nx = -nx; ny = -ny; }
        return new float[]{dsx[i] - side * nx * r, dsy[i] - side * ny * r};
    }

    // 에레보스 = 니드호그: 고어 마갈라 느낌의 검은 서양 용. 큰 날개막에 청록 균열이 빛나고 배·꼬리 아래는 주황.
    private static final float[][] NID_VEIN = {
            {-20, -20, -55, -40}, {-55, -40, -95, -35}, {-55, -40, -70, -80}, {-70, -80, -110, -95}, {-70, -80, -60, -115},
            {-95, -35, -130, -60}, {-130, -60, -150, -40}, {-110, -95, -140, -110}, {-40, -10, -80, 0}, {-80, 0, -115, -12},
            {-30, -60, -45, -100}, {-45, -100, -30, -130}, {-120, -130, -150, -150}, {-90, -120, -120, -130}, {-150, -95, -170, -120}};
    private void drawNidhogg(Canvas c, int a, float t) {
        c.scale(0.85f, 0.85f);
        int black = 0xFF10131C, dark = 0xFF1C2230, orange = 0xFFC8843A, cyan = 0xFF5AD8FF;
        float bob = sin(t * 0.07f) * 4, flap = sin(t * (diveT > 0 ? 0.5f : 0.13f));
        float sy = -128 + bob;                       // 어깨
        // 먼쪽 날개
        nidWing(c, -4, sy, flap * 0.85f - 0.1f, a, true);
        // 꼬리 (아래로 늘어짐, 아랫면 주황)
        path.reset(); path.moveTo(-6, sy + 70);
        path.cubicTo(-10, sy + 130, -50 + sin(t * 0.08f) * 10, sy + 160, -96 + sin(t * 0.08f + 1) * 16, sy + 176);
        stroke(18); col(black, a); c.drawPath(path, pt);
        path.reset(); path.moveTo(-2, sy + 74);
        path.cubicTo(-2, sy + 130, -44 + sin(t * 0.08f) * 10, sy + 164, -94 + sin(t * 0.08f + 1) * 16, sy + 182);
        stroke(6); col(orange, a); c.drawPath(path, pt);
        fill(); col(black, a);
        for (int i = 0; i < 5; i++) { float u = 0.2f + i * 0.15f, tx = lerp(-6, -96, u * u), ty = sy + 80 + u * 92;
            path.reset(); path.moveTo(tx - 6, ty - 4); path.lineTo(tx - 14, ty - 16); path.lineTo(tx + 2, ty - 6); path.close(); c.drawPath(path, pt); }
        // 뒷다리 (늘어뜨림)
        for (int sd = 0; sd < 2; sd++) {
            int lc = sd == 0 ? dark : black; float off = sd == 0 ? -8 : 6, sw = sin(t * 0.09f + sd) * 4;
            stroke(sd == 0 ? 11 : 13); col(lc, a);
            c.drawLine(off, sy + 64, off + 14, sy + 92 + sw, pt); c.drawLine(off + 14, sy + 92 + sw, off + 4, sy + 120 + sw, pt);
            stroke(3); col(lc, a); for (int k = -1; k <= 1; k++) c.drawLine(off + 4, sy + 120 + sw, off + 10 + k * 6, sy + 132 + sw, pt);
        }
        // 몸통 (약간 서 있는 자세)
        path.reset(); path.moveTo(-14, sy + 72); path.quadTo(-26, sy + 30, -4, sy - 4); path.quadTo(18, sy - 14, 30, sy + 6); path.quadTo(34, sy + 46, 14, sy + 76); path.close();
        fill(); col(black, a); c.drawPath(path, pt);
        // 배 비늘 (주황 판)
        path.reset(); path.moveTo(16, sy + 2); path.quadTo(32, sy + 40, 12, sy + 74); path.lineTo(2, sy + 72); path.quadTo(18, sy + 40, 6, sy + 4); path.close();
        fill(); col(orange, a); c.drawPath(path, pt);
        stroke(1.4f); col(0xFF7A4A1A, a); for (int i = 1; i < 7; i++) { float u = i / 7f; float yy = sy + 4 + u * 68, xx = 10 + sin(u * 3.14f) * 14; c.drawLine(xx - 6, yy, xx + 6, yy + 1, pt); }
        stroke(2.2f); col(INK, a); path.reset(); path.moveTo(-14, sy + 72); path.quadTo(-26, sy + 30, -4, sy - 4); path.quadTo(18, sy - 14, 30, sy + 6); path.quadTo(34, sy + 46, 14, sy + 76); c.drawPath(path, pt);
        // 팔 (발톱)
        float aw = biteT > 0 ? -0.6f : sin(t * 0.1f) * 0.15f;
        stroke(8); col(dark, a);
        float ex = 34, ey = sy + 30, hx2 = ex + 12 + aw * 10, hy2 = ey + 22 + aw * 20;
        c.drawLine(22, sy + 14, ex, ey, pt); c.drawLine(ex, ey, hx2, hy2, pt);
        stroke(2.5f); col(0xFFD8D0C0, a); for (int k = -1; k <= 1; k++) c.drawLine(hx2, hy2, hx2 + 8, hy2 + 6 + k * 5, pt);
        // 목 + 갈기 가시
        float nx = 44, ny = sy - 22 + sin(t * 0.06f) * 2;
        path.reset(); path.moveTo(4, sy); path.quadTo(22, sy - 30, nx, ny);
        stroke(18); col(black, a); c.drawPath(path, pt);
        stroke(7); col(orange, a); path.reset(); path.moveTo(16, sy + 6); path.quadTo(32, sy - 14, nx + 6, ny + 8); c.drawPath(path, pt);
        fill(); col(black, a);
        for (int i = 0; i < 6; i++) { float u = i / 5f, bx = lerp(-2, nx - 6, u), by = lerp(sy - 4, ny - 8, u) - 6;
            path.reset(); path.moveTo(bx - 6, by + 4); path.lineTo(bx - 16 - i, by - 14 - i * 1.5f); path.lineTo(bx + 4, by); path.close(); c.drawPath(path, pt); }
        // 머리
        boolean open = streamT > 0 || biteT > 0;
        float jaw = open ? 0.45f : 0.06f;
        c.save(); c.translate(nx, ny);
        // 뒤통수 갈기 (뾰족뾰족)
        fill(); col(black, a);
        for (int i = 0; i < 7; i++) { float an = -2.6f + i * 0.28f; path.reset(); path.moveTo(-4, -8); path.lineTo(-4 + cos(an) * (24 + (i % 2) * 10), -8 + sin(an) * (24 + (i % 2) * 10)); path.lineTo(4, -4); path.close(); c.drawPath(path, pt); }
        // 위턱
        path.reset(); path.moveTo(-8, -14); path.lineTo(18, -16); path.lineTo(44, -6); path.lineTo(48, 0); path.lineTo(8, 2); path.lineTo(-10, 0); path.close();
        fill(); col(black, a); c.drawPath(path, pt); stroke(2); col(INK, a); c.drawPath(path, pt);
        // 뿔 2개 (앞으로 길게)
        fill(); col(dark, a);
        path.reset(); path.moveTo(6, -14); path.quadTo(30, -34, 58, -30); path.quadTo(32, -26, 12, -10); path.close(); c.drawPath(path, pt);
        path.reset(); path.moveTo(0, -12); path.quadTo(20, -40, 46, -44); path.quadTo(22, -34, 6, -8); path.close(); c.drawPath(path, pt);
        // 아래턱
        c.save(); c.rotate((float) Math.toDegrees(jaw), -6, 0);
        path.reset(); path.moveTo(-6, 0); path.lineTo(40, 2); path.lineTo(34, 9); path.lineTo(-4, 8); path.close();
        fill(); col(dark, a); c.drawPath(path, pt); stroke(1.8f); col(INK, a); c.drawPath(path, pt);
        fill(); col(0xFFE8E8F0, a); for (int i = 0; i < 5; i++) { path.reset(); path.moveTo(6 + i * 7, 2); path.lineTo(9 + i * 7, -4); path.lineTo(12 + i * 7, 2); path.close(); c.drawPath(path, pt); }
        c.restore();
        fill(); col(0xFFE8E8F0, a); for (int i = 0; i < 5; i++) { path.reset(); path.moveTo(6 + i * 7, 0); path.lineTo(9 + i * 7, 6); path.lineTo(12 + i * 7, 0); path.close(); c.drawPath(path, pt); }
        if (open) { glow(c, 46, 2, 26, cyan, 240); glow(c, 46, 2, 10, 0xFFFFFFFF, 255); }
        // 눈 (청록 발광)
        glow(c, 22, -9, 11, cyan, 255); fill(); col(0xFFD8FBFF, a); c.drawOval(new RectF(17, -11, 27, -7), pt);
        c.restore();
        // 가까운 날개
        nidWing(c, 4, sy - 4, flap, a, false);
    }
    /** 니드호그 날개: 팔뼈 + 손가락뼈 4개 사이 막, 막 위로 청록 균열이 빛난다 */
    private void nidWing(Canvas c, float x, float y, float flap, int a, boolean far) {
        c.save(); c.translate(x, y); c.rotate(-20 + flap * 24);
        if (far) c.scale(0.85f, 0.85f);
        float wx = -60, wy = -96;                   // 손목
        float[][] tip = {{-190, -150}, {-205, -80}, {-185, -20}, {-130, 20}};
        path.reset(); path.moveTo(0, 0); path.lineTo(-30, -70); path.lineTo(wx, wy);
        path.lineTo(tip[0][0], tip[0][1]);
        for (int i = 1; i < 4; i++) { float mx = (tip[i - 1][0] + tip[i][0]) / 2 + 22, my = (tip[i - 1][1] + tip[i][1]) / 2 + 6; path.quadTo(mx, my, tip[i][0], tip[i][1]); }
        path.quadTo(-70, 30, -20, 60); path.close();
        fill(); col(far ? 0xFF0A0C12 : 0xFF141824, a); c.drawPath(path, pt);
        // 균열 빛
        astroke(far ? 1.2f : 2); acol(0xFF5AD8FF, far ? 120 : 230);
        for (float[] v : NID_VEIN) c.drawLine(v[0], v[1], v[2], v[3], ap);
        if (!far) { astroke(0.8f); acol(0xFFFFFFFF, 220); for (int i = 0; i < NID_VEIN.length; i += 2) c.drawLine(NID_VEIN[i][0], NID_VEIN[i][1], NID_VEIN[i][2], NID_VEIN[i][3], ap);
            glowE(c, -90, -50, 70, 50, 0xFF5AD8FF, 70); }
        // 뼈대
        stroke(far ? 4 : 6); col(far ? 0xFF0A0C12 : 0xFF1C2230, a);
        c.drawLine(0, 0, -30, -70, pt); c.drawLine(-30, -70, wx, wy, pt);
        stroke(far ? 2.5f : 3.5f); for (float[] tp : tip) c.drawLine(wx, wy, tp[0], tp[1], pt);
        fill(); col(0xFF1C2230, a); path.reset(); path.moveTo(wx - 4, wy); path.lineTo(wx - 2, wy - 20); path.lineTo(wx + 6, wy - 2); path.close(); c.drawPath(path, pt);   // 엄지 발톱
        stroke(2); col(INK, a); c.drawPath(path, pt);
        c.restore();
    }
    private void drawWing(Canvas c, float x, float y, float flap, int color, int a, float s) {
        float tipY = y - 70 * s - flap * 50 * s, tipX = x - 40 * s;
        path.reset(); path.moveTo(x, y);
        path.lineTo(tipX + 10 * s, tipY);
        path.lineTo(tipX - 50 * s, tipY + 30 * s + flap * 10 * s);
        path.quadTo(tipX - 30 * s, y - 10 * s, tipX - 40 * s, y + 6 * s);
        path.quadTo(x - 30 * s, y - 6 * s, x - 22 * s, y + 10 * s);
        path.quadTo(x - 10 * s, y, x, y + 6 * s); path.close();
        fill(); col(color, a); c.drawPath(path, pt);
        stroke(2.5f); col(INK, a); c.drawPath(path, pt);
        stroke(2); col(lerpColor(color, 0xFF000000, 0.5f), a);
        c.drawLine(x, y, tipX - 50 * s, tipY + 30 * s + flap * 10 * s, pt); c.drawLine(x, y, tipX - 40 * s, y + 6 * s, pt);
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

    private float mmX, mmLo, mmSpan = 1, mmW;
    private float mm(float v) { return mmX + (v - mmLo) / mmSpan * mmW; }
    private void drawMinimap(Canvas c) {
        float mw = Math.min(340, W - 470), mx = W / 2 - mw / 2, my = 10;
        if (mw < 120) return;
        fill(); col(0xFFFFFFFF, 150); c.drawRoundRect(new RectF(mx - 8, my - 4, mx + mw + 8, my + 33), 6, 6, pt);
        stroke(1); col(0xFF333333, 255); c.drawLine(mx, my + 6, mx + mw, my + 6, pt);
        mmX = mx; mmLo = seaLo(); mmSpan = seaHi() - mmLo; mmW = mw;
        float lo = mmLo, span = mmSpan;
        for (int i = SEA_FIRST[curSea()]; i <= SEA_LAST[curSea()]; i++) {
            float a = mm(islX0(i)), b = mm(islX1(i));
            fill(); col(i == lastIsland ? 0xFFE07000 : lv >= ISL_LV[i] ? 0xFF8A6A3A : 0xFFAAAAAA, 255); c.drawRect(a, my + 3, b, my + 9, pt);
        }
        for (WFruit f : wfruits) if (f.x >= lo && f.x <= lo + span) { fill(); col(RAR_COL[F_RAR[f.type]], 255); c.drawCircle(mm(f.x), my + 6, 3, pt); }
        if (boatX >= 0) { float bx = mm(boatX); fill(); col(0xFF6B4423, 255); c.drawRect(bx - 2, my + 9, bx + 2, my + 13, pt); }
        float pxm = mm(px);
        fill(); col(0xFF111111, 255); c.drawCircle(pxm, my + 6, 3.5f, pt);
        int il = islAt(px);
        pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(11); col(0xFF222222, 255);
        c.drawText(SEA_NAME[curSea()] + "  ·  " + (il >= 0 ? ISL[il] : "바다"), W / 2, my + 28, pt);
    }

    private void flatBar(Canvas c, float x, float y, float w, float h, float v, int color) {
        fill(); col(0xFFFFFFFF, 255); c.drawRect(x, y, x + w, y + h, pt);
        col(color, 255); c.drawRect(x, y, x + w * clamp(v, 0, 1), y + h, pt);
        stroke(1); col(0xFF333333, 255); c.drawRect(x, y, x + w, y + h, pt);
    }
    private void drawHud(Canvas c) {
        // 플래시 게임식: 단순한 글자 + 테두리 막대
        fill(); col(0xFFFFFFFF, 150); c.drawRoundRect(new RectF(4, 6, 262, 86), 6, 6, pt);
        pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(9); fill(); col(0xFF222222, 255);
        c.drawText("Lv", 12, 24, pt); pt.setTextSize(18); c.drawText("" + lv, 26, 25, pt);
        pt.setTextSize(9);
        c.drawText("HP", 12, 40, pt); flatBar(c, 32, 32, 170, 9, php / maxHp(), php / maxHp() < 0.3f ? 0xFFE03020 : 0xFF00A000);
        c.drawText("EN", 12, 53, pt); flatBar(c, 32, 46, 140, 7, en / maxEn(), busoOn ? 0xFF8A4AC8 : 0xFF2080E0);
        c.drawText("EXP", 12, 64, pt); flatBar(c, 32, 58, 110, 5, lv >= MAX_LV ? 1 : exp / (float) needExp(lv), 0xFFE0B000);
        pt.setTextSize(8); col(0xFF222222, 255); c.drawText(fmt((int) Math.ceil(php)) + " / " + fmt(maxHp()), 206, 40, pt);
        pt.setTextSize(11); c.drawText(fmt(beli) + " B", 12, 80, pt);
        float qy = 88;
        if (qTarget >= 0) {
            pt.setTextAlign(Paint.Align.LEFT);
            pt.setTextSize(10.5f); fill(); col(0xFF222222, 255); c.drawText("퀘스트: " + EN[qTarget] + " 처치  " + qProg + "/" + qNeed, 12, qy + 12, pt);
            qy += 16;
            qy += 42;
        }
        pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(10.5f);
        pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(10.5f); fill(); col(0xFF222222, 255);
        if (hasObs && obsOn) { c.drawText("견문색  " + obsLeft + "/8", 12, qy + 12, pt); qy += 14; }
        if (buffT > 0) { c.drawText("아쥬르 플레임  " + (buffT / 60 + 1) + "s", 12, qy + 12, pt); qy += 14; }
        if (flyT > 0) { c.drawText("비행  " + (flyT / 60 + 1) + "s", 12, qy + 12, pt); }
        drawMinimap(c);
        float[] m = bp[B_MENU];
        flatBtnBg(c, m[0], m[1], m[2] * 0.85f, false);
        stroke(2.2f); col(0xFF333333, 255);
        for (int i = -1; i <= 1; i++) c.drawLine(m[0] - 8, m[1] + i * 5.5f, m[0] + 8, m[1] + i * 5.5f, pt);
        if (pts > 0) { glow(c, m[0] + 14, m[1] - 14, 12, 0xFFFF4A3A, 255); fill(); col(0xFFFF4A3A, 255); c.drawCircle(m[0] + 14, m[1] - 14, 5, pt); }
        if (toastT > 0) {
            float k = Math.min(1, toastT / 20f) * Math.min(1, (130 - toastT) / 10f + 0.2f);
            float pop = toastT > 120 ? 1 + (toastT - 120) / 40f : 1;
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(toastZ * pop);
            float tw = pt.measureText(toast);
            fill(); pt.setShader(new LinearGradient(W / 2 - tw / 2 - 60, 0, W / 2 + tw / 2 + 60, 0, 0x000B0E15, 0x000B0E15, Shader.TileMode.CLAMP)); pt.setShader(null);
            stroke(3); col(0xFFFFFFFF, (int) (200 * k)); c.drawText(toast, W / 2, H * 0.3f, pt);
            fill(); col(0xFF222222, (int) (255 * k)); c.drawText(toast, W / 2, H * 0.3f, pt);
        }
        if (state == DEAD) return;
        if (joyId >= 0) {
            float kx = joyBX + clamp(joyX - joyBX, -42, 42), ky = flyT > 0 ? joyBY + clamp(joyY - joyBY, -42, 42) : joyBY;
            stroke(1.5f); col(0xFF555555, 160); c.drawCircle(joyBX, joyBY, 46, pt);
            fill(); col(0xFFCCCCCC, 200); c.drawCircle(kx, ky, 19, pt);
            stroke(1.5f); col(0xFF555555, 255); c.drawCircle(kx, ky, 19, pt);
        } else {
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(10.5f); fill(); col(0xFF000000, 90);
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
                pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(12); fill(); col(0xFFFFFFFF, 255); c.drawText(String.format("%.1f", cd[slot][k] / 60f), b[0], b[1] + 1, pt);
            }
        }
        if (hasBuso) drawBtn(c, B_BUSO, "무장", "", 0, false, busoOn ? 0xFFA06AE8 : 0xFF8A8A9A);
        if (hasObs) drawBtn(c, B_OBS, "견문", "", 0, false, obsOn ? 0xFF6FC8F0 : 0xFF8A8A9A);
        String[] sl = {STYLE[style], ownSword() ? SWORD[sword] : "검", fruit > 0 ? FRUIT[fruit].replace(" 열매", "") : "열매"};
        for (int i = 0; i < 3; i++) {
            float[] b = bp[B_S1 + i];
            boolean own = i == 0 || (i == 1 && ownSword()) || (i == 2 && fruit != 0);
            RectF r = new RectF(b[0] - 23, b[1] - 18, b[0] + 23, b[1] + 18);
            fill(); pt.setShader(new LinearGradient(0, r.top, 0, r.bottom, 0xFFF4F4F4, 0xFFBDBDBD, Shader.TileMode.CLAMP)); col(0xFFFFFFFF, own ? 230 : 120); c.drawRoundRect(r, 5, 5, pt); pt.setShader(null);
            stroke(slot == i ? 2.4f : 1.2f); col(slot == i ? 0xFF111111 : 0xFF777777, 255); c.drawRoundRect(r, 5, 5, pt);
            boolean fr = i == 2 && fruit != 0;
            if (fr) drawFruitIcon(c, b[0], b[1] - 4, 6f, fruit);
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(sl[i].length() > 4 ? 8 : 9.5f);
            fill(); col(0xFF222222, own ? 255 : 90);
            c.drawText(sl[i], b[0], b[1] + (fr ? 12 : 4), pt);
            pt.setTextSize(7.5f); col(0xFF666666, own ? 255 : 80); c.drawText("" + (i + 1), r.left + 6, r.top + 9, pt);
        }
        if (nearNpc >= 0) drawBtn(c, B_TALK, "대화", "", 0, false, PGOLD);
    }
    /** 플래시 게임 기본 버튼: 회색 그라데이션 + 진회색 테두리 */
    private void flatBtnBg(Canvas c, float x, float y, float r, boolean down) {
        RectF rr = new RectF(x - r, y - r, x + r, y + r);
        fill(); pt.setShader(new LinearGradient(0, y - r, 0, y + r, down ? 0xFFB0B0B0 : 0xFFF6F6F6, down ? 0xFF8A8A8A : 0xFFB8B8B8, Shader.TileMode.CLAMP));
        col(0xFFFFFFFF, 215); c.drawRoundRect(rr, r * 0.28f, r * 0.28f, pt); pt.setShader(null);
        stroke(1.4f); col(0xFF555555, 255); c.drawRoundRect(rr, r * 0.28f, r * 0.28f, pt);
    }
    private void drawBtn(Canvas c, int b, String label, String sub, float cdv, boolean locked, int accent) {
        float x = bp[b][0], y = bp[b][1], r = bp[b][2];
        boolean down = held[b];
        flatBtnBg(c, x, y, r * 0.9f, down);
        if (!locked && accent != 0xFFFFFFFF) { fill(); col(accent, 255); c.drawRect(x - r * 0.9f + 3, y + r * 0.9f - 4, x + r * 0.9f - 3, y + r * 0.9f - 2, pt); }
        if (cdv > 0) {
            float rr = r * 0.9f;
            fill(); col(0xFF000000, 110); c.drawRect(x - rr, y - rr + 2 * rr * (1 - cdv), x + rr, y + rr, pt);
        }
        pt.setTextAlign(Paint.Align.CENTER);
        if (locked) {
            stroke(2); col(0xFF777777, 255); c.drawArc(new RectF(x - 5, y - 11, x + 5, y - 1), 180, 180, false, pt);
            fill(); col(0xFF777777, 255); c.drawRoundRect(new RectF(x - 7, y - 5, x + 7, y + 6), 2, 2, pt);
        } else if (cdv <= 0) {
            boolean two = !sub.isEmpty();
            pt.setTextSize(label.length() > 1 ? (r > 30 ? 15 : 11) : (two ? 14 : 17));
            fill(); col(0xFF222222, 255); c.drawText(label, x, y + (two ? -2 : label.length() > 1 ? 5 : 6), pt);
        }
        if (!sub.isEmpty()) {
            pt.setTextSize(sub.length() > 6 ? 6.5f : 7.5f);
            fill(); col(locked ? 0xFF888888 : 0xFF333333, cdv > 0 ? 160 : 255); c.drawText(sub, x, y + (locked ? 16 : 11), pt);
        }
    }


    private void eatFruit(int f) {
        morph = 0; streamT = 0;
        fruit = f; slot = 2; java.util.Arrays.fill(cd[2], 0);
        showToast(FRUIT[fruit] + "을(를) 먹었어요 [" + RAR_NAME[F_RAR[fruit]] + "]", 20); save();
    }

    // ================= 각성 =================
    private static final int AWAKE_LV = 2000, AWAKE_COST = 10000000, AWAKE_COPIES = 2;
    private boolean canTrial() { return canAwaken(fruit) && !awakened() && lv >= AWAKE_LV && beli >= AWAKE_COST && bag[fruit] >= AWAKE_COPIES && !trialOn(); }
    private boolean trialOn() { for (Enemy e : enemies) if (e.clone && !e.dead) return true; return false; }
    private void startTrial() {
        if (!canTrial()) return;
        beli -= AWAKE_COST; bag[fruit] -= AWAKE_COPIES; menu = M_NONE;
        Enemy e = mkEnemy(39, px + pface * 230, lv);
        e.clone = true; e.cf = fruit; e.s = 1.15f;
        e.hp = e.max = (int) (maxHp() * 5 + fruitDmg() * 45);
        e.atk = (int) Math.max(20, maxHp() * 0.07f);
        int isl = islAt(px);
        e.minX = isl >= 0 ? islX0(isl) + 20 : px - 400; e.maxX = isl >= 0 ? islX1(isl) - 20 : px + 400;
        e.aggro = true; e.cool = 60;
        for (int i = 0; i < 30; i++) addFx(F_PUFF, e.x, e.y - 40, rnd(-5, 5), rnd(-5, 2), 40, rnd(8, 14), 0xFF1A0E26);
        impactT = 12; impactC = 0xFF8A3AFF; zoom = 1.1f;
        showToast("각성의 시련: 그림자 분신을 쓰러뜨리세요", 18); save();
    }
    private void cloneAI(Enemy e) {
        float dx = px - e.x, ad = Math.abs(dx);
        e.face = dx > 0 ? 1 : -1;
        float want = ad > 230 ? e.face * 2.4f : ad < 110 ? -e.face * 2.2f : 0;
        e.vx += (want - e.vx) * 0.15f; if (want != 0) e.walk += 0.15f;
        if (e.y >= -1 && rng.nextFloat() < 0.012f) e.vy = -9;
        if (tick % 3 == 0) addFx(F_PUFF, e.x + rnd(-10, 10), e.y - rnd(10, 70), 0, -0.6f, 26, rnd(4, 7), 0xFF2A1A3A);
        if (e.cool > 0) { e.cool--; return; }
        e.cool = 75;
        float hx = e.x + e.face * 26, hy = e.y - 40;
        switch (e.cf) {
            case 9: { Atk a = proj(hx, hy, e.face * 8, 0, 50, 44, e.atk, 57, 70, false); a.p1 = 1; a.face = e.face; break; }
            case 10: for (int i = 0; i < 3; i++) { Atk a = proj(hx, hy + (i - 1) * 8, e.face * 15, 0, 24, 10, e.atk * 0.5f, 46, 50, false); a.face = e.face; a.delay = i * 5; } break;
            case 6: { Atk a = proj(hx, hy, e.face * 4.5f, 0, 54, 54, e.atk, 61, 110, false); a.p1 = 1; a.pierce = true; a.face = e.face; break; }
            default: { Atk a = proj(px - e.face * 60, py - 360, e.face * 1.5f, 8, 56, 56, e.atk, 50, 120, false); a.grav = 0.1f; a.p1 = 1.3f; a.face = e.face; break; }
        }
        addFx(F_FLARE, hx, hy, 0, 0, 10, 40, 0xFF8A3AFF);
    }

    // ================= 관리자 디버그 =================
    private void drawAdmin(Canvas c, float lx, float rx, float y, float by) {
        float w = rx - lx;
        pButton(c, new RectF(lx, by, lx + 70, by + 30), adminPage == 0 ? "▶ 1쪽" : "1쪽", 3300, true);
        pButton(c, new RectF(lx + 76, by, lx + 146, by + 30), adminPage == 1 ? "▶ 2쪽" : "2쪽", 3301, true);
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
            String[] mi = {"주변 적 처치", "땅 열매 소환", "암시장 갱신", "지금 열매 각성", "세이브 초기화"};
            for (int i = 0; i < 5; i++) pButton(c, new RectF(lx + i * w / 5, y, lx + (i + 1) * w / 5 - 5, y + 30), mi[i], i == 4 ? 3043 : i == 3 ? 3044 : 3040 + i, true);
        } else {
            c.drawText("열매 바로 먹기", lx, y, pt);
            y += 8;
            for (int f = 1; f <= NF; f++) {
                int i = f - 1; float bw = w / 10;
                pButton(c, new RectF(lx + (i % 10) * bw, y + (i / 10) * 26, lx + (i % 10 + 1) * bw - 4, y + (i / 10) * 26 + 22), (fruit == f ? "●" : "") + FRUIT[f].replace(" 열매", ""), 3100 + f, true);
            }
            y += 136; fill(); col(PGOLD, 255); pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(11.5f);
            c.drawText("섬 텔레포트", lx, y, pt);
            y += 8;
            for (int i = 0; i < NI; i++) {
                float bw = w / 10;
                pButton(c, new RectF(lx + (i % 10) * bw, y + (i / 10) * 30, lx + (i % 10 + 1) * bw - 4, y + (i / 10) * 30 + 26), ISL[i], 3200 + i, true);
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
            case 3044: if (canAwaken(fruit)) { awk ^= 1L << fruit; showToast(awakened() ? "각성 켜짐" : "각성 꺼짐", 16); } else showToast("이 열매는 각성이 없어요", 16); break;
            case 3043: resetSave(); respawnPlayer(); menu = M_NONE; showToast(ISL[0], 30); break;
            case 3300: case 3301: adminPage = a - 3300; return;
            default:
                if (a >= 3101 && a <= 3100 + NF) { fruit = a - 3100; slot = 2; java.util.Arrays.fill(cd[2], 0); showToast(FRUIT[fruit], 18); }
                else if (a >= 3200 && a < 3200 + NI) { travelTo(a - 3200); menu = M_NONE; showToast(ISL[a - 3200], 26); }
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
        float tw = pt.measureText(s); if (tw > r.width() - 6) pt.setTextSize(Math.max(6, 12 * (r.width() - 6) / tw));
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
        if (a >= 300 && a < 312) {                     // 검 구매/장착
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
            eatFruit(pickFruit); menu = M_NONE; return;
        }
        if (a == 411) { menu = M_NONE; return; }
        if (a == 412) { bag[pickFruit]++; showToast(FRUIT[pickFruit] + "을(를) 가방에 넣었어요", 18); menu = M_NONE; save(); return; }
        if (a >= 3500 && a <= 3500 + NF) { int f = a - 3500; if (bag[f] > 0) { bag[f]--; eatFruit(f); menu = M_NONE; } return; }
        if (a == 470) { startTrial(); return; }
        if (a == 420) { if (beli >= BUSO_COST && lv >= BUSO_LV) { beli -= BUSO_COST; hasBuso = true; showToast("무장색 패기 습득!", 22); save(); } return; }
        if (a == 421) { if (beli >= OBS_COST && lv >= OBS_LV) { beli -= OBS_COST; hasObs = true; obsOn = true; obsLeft = 8; showToast("견문색 패기 습득! (회피 8회)", 20); save(); } return; }
        if (a == 422) { if (beli >= SORU_COST && lv >= SORU_LV) { beli -= SORU_COST; hasSoru = true; showToast("소루를 배웠어요. 대시가 순간이동으로 바뀌어요", 17); save(); } return; }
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
            int sea = seaOf(isl);
            if ((right && isl >= SEA_LAST[sea]) || (!right && isl <= SEA_FIRST[sea])) return;
            boatX = right ? islX1(isl) + 50 : islX0(isl) - 50;
            px = boatX; py = DECK; pvx = 0; pvy = 0; onBoat = true; pface = right ? 1 : -1;
            puffs(boatX, 16, 8); menu = M_NONE;
            showToast(BOAT[boat] + " 출항! → " + ISL[clampI(isl + (right ? 1 : -1))], 18);
            return;
        }
        if (a == 480 || a == 481) {                    // 다른 세계로 이동
            int sea = seaOf(npcs.get(talkNpc)[0]) + (a == 480 ? 1 : -1);
            if (sea < 0 || sea > 2 || lv < SEA_REQ[sea]) return;
            int to = a == 480 ? SEA_FIRST[sea] : SEA_LAST[sea];
            travelTo(to); menu = M_NONE;
            impactT = 16; impactC = 0xFF3AA0FF; zoom = 1.12f; flashT = 4;
            addFx(F_LINES, px, py - 40, 0, 0, 16, 180, 0xFF7FD3FF);
            showToast(SEA_NAME[sea] + " 도착!  " + ISL[to], 28);
            return;
        }
        if (a >= 500 && a < 504 && pts > 0) { addStat(a - 500, 1); return; }
        if (a >= 510 && a < 514 && pts > 0) { addStat(a - 510, 10); return; }
        if (a >= 520 && a < 524 && pts > 0) { addStat(a - 520, 100); return; }
        if (a >= 600 && a < 606) { int s = a - 600; if ((styleOwn & (1 << s)) != 0) { style = s; java.util.Arrays.fill(cd[0], 0); save(); } return; }
        if (a >= 610 && a < 622) { int s = a - 610; if ((swordOwn & (1 << s)) != 0) { sword = s; save(); } return; }
        if (a >= 700 && a < 705) { statsTab = a - 700; }
        if (a >= 3000 && a < 3400) { adminAct(a); return; }
    }
    private int clampI(int v) { return v < 0 ? 0 : v >= NI ? NI - 1 : v; }
    private void travelTo(int isl) {
        lastIsland = isl; px = islX0(isl) + 200; py = 0; pvx = pvy = 0; onBoat = false; boatX = -1; flyT = 0;
        camX = clamp(px - W * 0.45f, seaLo() - 15, Math.max(seaLo() - 15, seaHi() + 15 - W)); save();
    }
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
            pt.setTextSize(18); fill(); col(PGOLD, 255); c.drawText("열매를 얻었어요!", lx, y, pt);
            drawFruitIcon(c, W / 2, r.top + 100, 26, pickFruit);
            pt.setTextAlign(Paint.Align.CENTER); pt.setTextSize(20); fill(); col(PTXT, 255); c.drawText(FRUIT[pickFruit], W / 2, r.top + 160, pt);
            int rc = RAR_COL[F_RAR[pickFruit]];
            pt.setTextSize(13); col(rc, 255);
            c.drawText("[" + RAR_NAME[F_RAR[pickFruit]] + "]   " + skillList(pickFruit), W / 2, r.top + 182, pt);
            col(PTXT, 255); pt.setTextSize(11);
            c.drawText(fruit != 0 ? "먹으면 지금 열매(" + FRUIT[fruit] + ")는 사라져요. 보관해 두면 나중에 먹거나 각성에 쓸 수 있어요." : "열매를 먹으면 바다에서 수영할 수 없어요. 보관해 두면 나중에 먹을 수 있어요.", W / 2, r.top + 204, pt);
            float bw3 = (rx - lx - 16) / 3;
            pButton(c, new RectF(lx, r.bottom - 92, lx + bw3, r.bottom - 56), "먹기", 410, true);
            pButton(c, new RectF(lx + bw3 + 8, r.bottom - 92, lx + bw3 * 2 + 8, r.bottom - 56), "보관하기 (" + bag[pickFruit] + ")", 412, true);
            pButton(c, new RectF(lx + bw3 * 2 + 16, r.bottom - 92, rx, r.bottom - 56), "버리기", 411, true);
            return;
        }
        if (menu == M_STATS) {
            String[] tabs = {"스탯", "장비", "정보", "가방", "관리자"};
            float tw = Math.min(90, (rx - lx) / 5);
            for (int i = 0; i < 5; i++) pButton(c, new RectF(lx + i * tw, r.top + 12, lx + i * tw + tw - 6, r.top + 40), (statsTab == i ? "▶ " : "") + tabs[i], 700 + i, true);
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
                for (int s = 0; s < STYLE.length; s++) {
                    boolean own = (styleOwn & (1 << s)) != 0;
                    float bx = lx + (s % 3) * ((rx - lx) / 3), by = y + 8 + (s / 3) * 36;
                    pButton(c, new RectF(bx, by, bx + (rx - lx) / 3 - 6, by + 30), (style == s ? "● " : "") + (own ? STYLE[s] + " M" + mStyle[s] : "잠김"), 600 + s, own);
                }
                fill(); col(PTXT, 255); pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(12);
                c.drawText("검", lx, y + 96, pt);
                for (int s = 0; s < SWORD.length; s++) {
                    boolean own = (swordOwn & (1 << s)) != 0;
                    float bx = lx + (s % 4) * ((rx - lx) / 4), by = y + 104 + (s / 4) * 36;
                    pButton(c, new RectF(bx, by, bx + (rx - lx) / 4 - 6, by + 30), (sword == s && own ? "● " : "") + (own ? SWORD[s] : "???"), 610 + s, own);
                }
            } else if (statsTab == 4) {
                drawAdmin(c, lx, rx, y, closeR.top);
            } else if (statsTab == 3) {
                pt.setTextSize(12); fill(); col(PTXT, 255); pt.setTextAlign(Paint.Align.LEFT);
                c.drawText("보관 중인 열매예요. 누르면 먹을 수 있어요 (지금 열매는 사라져요). 각성에도 써요.", lx, y, pt);
                int n = 0;
                for (int f = 1; f <= NF; f++) {
                    if (bag[f] <= 0) continue;
                    float bw = (rx - lx) / 3, bx = lx + (n % 3) * bw, by = y + 12 + (n / 3) * 36;
                    pButton(c, new RectF(bx, by, bx + bw - 6, by + 30), FRUIT[f].replace(" 열매", "") + " ×" + bag[f] + "  먹기", 3500 + f, true);
                    n++;
                }
                if (n == 0) { fill(); col(PTXT, 160); c.drawText("비어 있어요. 열매를 얻으면 \"보관하기\"를 누르세요.", lx, y + 30, pt); }
            } else {
                pt.setTextSize(12); fill(); col(PTXT, 255);
                String[] lines = {
                        "열매: " + FRUIT[fruit] + (fruit > 0 ? "  [" + RAR_NAME[F_RAR[fruit]] + "]  숙련도 " + mFruit[fruit] : ""),
                        "패기: 무장색 " + (hasBuso ? "O" : "X (거품섬 Lv.1000, 50만)") + "   견문색 " + (hasObs ? "O" : "X (하늘섬 Lv.800, 150만)"),
                        "소루: " + (hasSoru ? "O" : "X (해군섬 Lv.100, 5만)") + "    배: " + BOAT[boat],
                        "스폰 포인트: " + ISL[spawnIsl],
                        "스킬 해금: 스탯 요구치 (열매=열매 스탯, 격투=근접, 검=검)",
                        "땅 열매: 15분마다 섬 어딘가에 떨어지고 5분 뒤 사라져요",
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
                c.drawText(qTarget >= 0 ? "이미 받은 퀘스트가 있어요. 먼저 끝내고 오세요." : "어떤 일을 맡으시겠어요? 몇 번이든 다시 받을 수 있어요.", lx, y + 22, pt);
                float yy = y + 36;
                int mob = mobOf(isl);
                pButton(c, new RectF(lx, yy, rx, yy + 32), EN[mob] + " 5명 처치   (Lv." + ELV[mob] + ")   " + fmt(needExp(ELV[mob]) * 7L) + " XP", 1000 + mob, qTarget < 0 && lv >= ISL_LV[isl]);
                yy += 38;
                for (int t = 13; t < NE; t++) {
                    if (!isBoss(t) || EISL[t] != isl) continue;
                    pButton(c, new RectF(lx, yy, rx, yy + 32), EN[t] + " 처치   (Lv." + ELV[t] + ")   " + fmt(needExp(ELV[t]) * 14L) + " XP", 1000 + t, qTarget < 0 && lv >= ELV[t] - 10);
                    yy += 38;
                }
                if (qTarget >= 0) pButton(c, new RectF(lx, yy, rx, yy + 32), "지금 퀘스트 포기하기", 200, true);
                break;
            }
            case K_SWORD: {
                boolean own = (swordOwn & (1 << par)) != 0;
                c.drawText(SWORD[par] + " — 공격 배율 x" + SWORD_MUL[par] + (SWORD_LV[par] > 1 ? "   (Lv." + SWORD_LV[par] + "+)" : ""), lx, y + 22, pt);
                c.drawText("검 스킬: " + SW_NAME[par][0] + " · " + SW_NAME[par][1] + "  (검 스탯으로 해금돼요)", lx, y + 42, pt);
                c.drawText("다른 검은 보스가 떨어뜨려요: 타시 · 야만인 · 상어인간 · 도리 · 사자", lx, y + 62, pt);
                pButton(c, new RectF(lx, y + 80, rx, y + 116), own ? (sword == par ? "장착 중" : "장착하기") : SWORD[par] + " 구매  (" + fmt(SWORD_COST[par]) + " B)", 300 + par,
                        own ? sword != par : beli >= SWORD_COST[par] && lv >= SWORD_LV[par]);
                break;
            }
            case K_MARKET: {
                c.drawText("지금 들어와 있는 물건이에요. 다음 입고까지 " + mmss(marketT), lx, y + 22, pt);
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
                c.drawText("어떤 열매가 나올지는 아무도 몰라요. 레벨이 오를수록 값이 올라가요.", lx, y + 22, pt);
                c.drawText("확률  커먼 32% · 언커먼 28% · 레어 24% · 에픽 12% · 레전더리 3% · 미시컬 1%", lx, y + 42, pt);
                for (int i = 1; i <= NF; i++) {
                    float cx = lx + 8 + ((i - 1) % 9) * ((rx - lx) / 9), cy = y + 62 + ((i - 1) / 9) * 17;
                    drawFruitIcon(c, cx, cy, 5, i);
                    fill(); col(RAR_COL[F_RAR[i]], 255); pt.setTextAlign(Paint.Align.LEFT); pt.setTextSize(8);
                    c.drawText(FRUIT[i].replace(" 열매", ""), cx + 11, cy + 4, pt);
                }
                pButton(c, new RectF(lx, y + 150, rx, y + 184), "뽑기  (" + fmt(gachaCost()) + " B)", 402, beli >= gachaCost());
                break;
            }
            case K_BUSO: {
                c.drawText("몸에 의지를 두르는 힘이에요. 주먹과 검이 30% 강해지고 검이 검게 물들어요.", lx, y + 22, pt);
                c.drawText("켜 두는 동안 기력이 줄어들어요.   (Lv." + BUSO_LV + " 이상)", lx, y + 42, pt);
                pButton(c, new RectF(lx, y + 62, rx, y + 100), hasBuso ? "이미 배웠어요" : "무장색 패기 배우기  (" + fmt(BUSO_COST) + " B)", 420, !hasBuso && beli >= BUSO_COST && lv >= BUSO_LV);
                break;
            }
            case K_OBS: {
                c.drawText("상대의 기척을 읽는 힘이에요. 켜 두면 공격을 8번까지 알아서 피해요.", lx, y + 22, pt);
                c.drawText("다 쓰면 10초 뒤에 다시 8번으로 돌아와요.   (Lv." + OBS_LV + " 이상)", lx, y + 42, pt);
                pButton(c, new RectF(lx, y + 62, rx, y + 100), hasObs ? "이미 배웠어요" : "견문색 패기 배우기  (" + fmt(OBS_COST) + " B)", 421, !hasObs && beli >= OBS_COST && lv >= OBS_LV);
                break;
            }
            case K_SORU: {
                c.drawText("땅을 박차고 순식간에 이동하는 기술이에요. 대시가 더 빠르고 멀리 가요.", lx, y + 22, pt);
                c.drawText("(Lv." + SORU_LV + " 이상)", lx, y + 42, pt);
                pButton(c, new RectF(lx, y + 62, rx, y + 100), hasSoru ? "이미 배웠어요" : "소루 배우기  (" + fmt(SORU_COST) + " B)", 422, !hasSoru && beli >= SORU_COST && lv >= SORU_LV);
                break;
            }
            case K_STYLE: {
                boolean own = (styleOwn & (1 << par)) != 0;
                c.drawText(STYLE[par] + " — " + ST_NAME[par][0] + " · " + ST_NAME[par][1] + " · " + ST_NAME[par][2] + " · " + ST_NAME[par][3], lx, y + 22, pt);
                c.drawText("근접 스탯을 올릴수록 강해져요.   (Lv." + STYLE_LV[par] + " 이상)", lx, y + 42, pt);
                pButton(c, new RectF(lx, y + 62, rx, y + 100), own ? (style == par ? "사용 중" : "이 스타일로 바꾸기") : STYLE[par] + " 배우기  (" + fmt(STYLE_COST[par]) + " B)", 430 + par,
                        own ? style != par : beli >= STYLE_COST[par] && lv >= STYLE_LV[par]);
                break;
            }
            case K_SPAWN: {
                c.drawText("여기를 부활 장소로 정할까요?   지금: " + ISL[spawnIsl], lx, y + 22, pt);
                pButton(c, new RectF(lx, y + 44, rx, y + 82), spawnIsl == isl ? "이미 여기로 설정됨" : "스폰 포인트 설정", 440, spawnIsl != isl);
                break;
            }
            case K_AWAKE: {
                c.drawText("열매의 진짜 힘을 깨워 드릴게요. 대신 자신의 그림자를 이겨야 해요.", lx, y + 22, pt);
                pt.setTextSize(10); c.drawText("각성 가능: 폭탄 얼음 어둠 마그마 번개 불꽃 빛 눈 지진 중력 독 러브 부처 컨트롤 도우 피닉스", lx, y + 42, pt); pt.setTextSize(11.5f);
                String st = fruit == 0 ? "먼저 열매를 먹고 오세요." : !canAwaken(fruit) ? FRUIT[fruit] + "은(는) 각성할 수 없어요."
                        : awakened() ? FRUIT[fruit] + "은(는) 이미 각성했어요." : "필요: Lv." + AWAKE_LV + " · 가방에 같은 열매 " + AWAKE_COPIES + "개 (지금 " + bag[fruit] + "개) · " + fmt(AWAKE_COST) + " B";
                c.drawText(st, lx, y + 66, pt);
                if (canAwaken(fruit) && !awakened()) {
                    StringBuilder b = new StringBuilder("각성 기술: ");
                    for (int k = 0; k < NS; k++) { String an = awName(fruit, k); if (an.isEmpty()) continue; if (k > 0) b.append(" · "); b.append(an); }
                    pt.setTextSize(10.5f); c.drawText(b.toString(), lx, y + 88, pt); pt.setTextSize(12);
                }
                pButton(c, new RectF(lx, y + 104, rx, y + 142), trialOn() ? "시련 진행 중" : "각성 시련 시작", 470, canTrial());
                break;
            }
            case K_SAILOR: {
                c.drawText("배가 필요하면 말씀하세요. 지금 배: " + BOAT[boat] + " (속도 " + BOAT_SPD[boat] + ")", lx, y + 22, pt);
                int sea = seaOf(isl);
                boolean canR = isl < SEA_LAST[sea], canL = isl > SEA_FIRST[sea];
                if (isl == SEA_LAST[sea] && sea < 2) { canR = false; pButton(c, new RectF(lx, y + 206, rx, y + 240), SEA_NAME[sea + 1] + "로 건너가기  (Lv." + SEA_REQ[sea + 1] + " 이상)", 480, lv >= SEA_REQ[sea + 1]); }
                if (isl == SEA_FIRST[sea] && sea > 0) { canL = false; pButton(c, new RectF(lx, y + 206, rx, y + 240), SEA_NAME[sea - 1] + "로 돌아가기", 481, true); }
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
        camX = lerp(camX, clamp(px - W * 0.45f, seaLo() - 15, Math.max(seaLo() - 15, seaHi() + 15 - W)), 0.12f);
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
        drawDecals(c);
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

        if (castT > 0) { float k = castT / (float) castMax; glow(c, px + pface * 26, py - 40, 30 + 26 * (1 - k), ECOL[castElem], 220); }
        if (morph > 0) drawCreature(c, px, py, pface, morph, pa);
        else {
            drawFlyRide(c, true);
            if (dodgeT > 0) glowE(c, px, py - 36, 30, 44, 0xFF9FE6FF, 120);
            boolean lightBody = flyT > 0 && flyElem == 6;   // 빛 비행: 몸 자체가 빛이 된다
            magmaSkin = false;   // 킹 레거시 마그마 각성은 몸은 그대로, 스킬 색만 바뀐다
            if (magmaSkin) {
                glowE(c, px, py - 34, 34, 46, 0xFFE0300E, 90 + (int) (30 * sin(tick * 0.12f)));
                if (tick % 6 == 0) addFx(F_DRIP, px + rnd(-10, 10), py - rnd(20, 50), pvx * 0.2f, 0.5f, 60, rnd(2.5f, 4), 0xFFD8300E);
                if (tick % 5 == 0) addFx(F_SMOKE, px + rnd(-6, 6), py - rnd(40, 62), rnd(-0.4f, 0.4f), -0.8f, 40, rnd(5, 8), 0xFF2A2020);
            }
            if (!lightBody) drawStick(c, px, py, 1, pface, INK, pose, 1, wep, pOnG && flyT <= 0, state == DEAD ? 1.5f : 0, pa,
                    impactT > 3 ? 0xFFF8F4EC : dodgeT > 8 ? 0xFF9FE6FF : 0, busoOn);
            magmaSkin = false;
            drawFlyRide(c, false);
        }
        if (barrierT > 0) glowE(c, px, py - 40, 60, 60, 0xFFFF7A1A, 60);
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
