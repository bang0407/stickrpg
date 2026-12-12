package com.example.stickrpg;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Build;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Random;

/**
 * 엔진 없이 SurfaceView + Canvas 로 만든 스틱맨 RPG (s_Mine 스타일)
 * 조작: 화면 탭 = 그 방향으로 돌진베기 / 꾹 눌렀다 떼기 = 모아베기(회전 돌진)
 *       공중 돌진 3회, 적을 맞히면 1회 회복 → 공중 콤보 가능
 */
public class GameView extends SurfaceView implements SurfaceHolder.Callback, Runnable {

    // ---------- 기본 ----------
    private Thread thread;
    private volatile boolean running;
    private final SurfaceHolder holder;
    private final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Random rng = new Random();
    private final Object lock = new Object();
    private final SharedPreferences sp;

    private volatile float sc = 1, W = 700, H = 400, gy = 288;   // 논리 해상도: 높이 400 고정
    private static final float WORLD = 1800, G = 0.55f;
    private static final int TITLE = 0, PLAY = 1, SHOP = 2, OVER = 3;
    private int state = TITLE;

    private static final int INK = 0xFF111111, RED = 0xFFE53935, ORANGE = 0xFFFF8800, BLUE = 0xFF3399FF,
            GREEN = 0xFF22AA22, FLASH = 0xFFFF4D4D, PETAL = 0xFFF4A7B9;

    // ---------- 저장 ----------
    private int lv, exp, gold, atkLv, hpLv, pot, wave;
    private static final int POT_COST = 15;

    // ---------- 입력 ----------
    private static class Tap { final float x, y; final boolean ch; Tap(float x, float y, boolean ch) { this.x = x; this.y = y; this.ch = ch; } }
    private final ArrayList<Tap> taps = new ArrayList<>();
    private boolean isDown;
    private long downT;
    private float downX, downY;

    // ---------- 플레이어 ----------
    private float px = 200, py, vx, vy, hp, dvx, dvy, flt, chargeLv;
    private int face = 1, t, dash, dmax, combo, airDash, hurt, inv;
    private boolean onG = true, ch, charging;
    private final HashSet<Enemy> hit = new HashSet<>();
    private final ArrayList<float[]> trail = new ArrayList<>();
    private float[] pose;
    private float markX, markY; private int markT;

    // pose 인덱스 (각도: 아래 = 0, 바라보는 방향 = +)
    private static final int LT = 0, LK = 1, RT = 2, RK = 3, BUA = 4, BFA = 5, FUA = 6, FFA = 7, SW = 8, LEAN = 9, SWL = 10;

    // ---------- 월드 ----------
    private static class Enemy {
        float x, y, vx, vy, s, spd, walk, bob, dtx, dty;
        int face = 1, hp, max, atk, w, exp, gold, col, wind, cool, stun, flash, punch, dive, dt;
        boolean boss, fly, club, dead;
    }
    private static class Fx { float x, y, vx, vy, l; int c; }
    private static class Txt { float x, y, l, z; String s; int c; }

    private final ArrayList<Enemy> enemies = new ArrayList<>();
    private final ArrayList<Fx> fx = new ArrayList<>();
    private final ArrayList<Txt> texts = new ArrayList<>();
    private final float[][] petals = new float[28][4];
    private int toSpawn, spawnT, hitStop, tick;
    private boolean bossPending;
    private float shake, camX;

    public GameView(Context ctx) {
        super(ctx);
        holder = getHolder();
        holder.addCallback(this);
        setFocusable(true);
        sp = ctx.getSharedPreferences("stickrpg", Context.MODE_PRIVATE);
        load();
        hp = maxHp();
        for (float[] p : petals) { p[0] = rng.nextFloat() * 1600; p[1] = rng.nextFloat() * 400; p[2] = rnd(0.4f, 1f); p[3] = rnd(0, 6.28f); }
        pt.setStrokeCap(Paint.Cap.ROUND);
        pt.setStrokeJoin(Paint.Join.ROUND);
        pt.setFakeBoldText(true);
        pose = poseP();
    }

    // ---------- 유틸 ----------
    private static float clamp(float v, float a, float b) { return v < a ? a : v > b ? b : v; }
    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    private static float ease(float t) { float u = 1 - t; return 1 - u * u * u; }
    private static float sin(float a) { return (float) Math.sin(a); }
    private static float cos(float a) { return (float) Math.cos(a); }
    private float rnd(float a, float b) { return a + rng.nextFloat() * (b - a); }
    private static float[] seg(float[] p, float a, float l) { return new float[]{p[0] + sin(a) * l, p[1] + cos(a) * l}; }
    private static float distSeg(float x, float y, float ax, float ay, float bx, float by) {
        float dx = bx - ax, dy = by - ay, l = dx * dx + dy * dy;
        float u = l == 0 ? 0 : clamp(((x - ax) * dx + (y - ay) * dy) / l, 0, 1);
        return (float) Math.hypot(x - (ax + dx * u), y - (ay + dy * u));   // 피타고라스
    }
    private void col(int c, int a) { pt.setColor(c); pt.setAlpha(a); }

    // ---------- 저장 ----------
    private void load() {
        lv = sp.getInt("lv", 1); exp = sp.getInt("exp", 0); gold = sp.getInt("gold", 0);
        atkLv = sp.getInt("atk", 0); hpLv = sp.getInt("hpl", 0); pot = sp.getInt("pot", 2); wave = sp.getInt("wave", 1);
    }
    public void save() {
        sp.edit().putInt("lv", lv).putInt("exp", exp).putInt("gold", gold).putInt("atk", atkLv)
                .putInt("hpl", hpLv).putInt("pot", pot).putInt("wave", wave).apply();
    }
    private void resetSave() { lv = 1; exp = 0; gold = 0; atkLv = 0; hpLv = 0; pot = 2; wave = 1; save(); }
    private int atkOf() { return 8 + atkLv * 4 + lv * 2; }
    private int maxHp() { return 100 + hpLv * 25 + (lv - 1) * 10; }
    private int needExp() { return 10 + lv * 15; }
    private int atkCost() { return 20 + atkLv * 15; }
    private int hpCost() { return 20 + hpLv * 15; }

    // ---------- Surface / 루프 ----------
    @Override public void surfaceCreated(SurfaceHolder h) { running = true; thread = new Thread(this); thread.start(); }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) { sc = hh / 400f; W = w / sc; H = 400; gy = H * 0.72f; }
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
            while (acc >= 16.667) { step(); acc -= 16.667; }      // 고정 60 FPS 로직
            Canvas c = Build.VERSION.SDK_INT >= 26 ? holder.lockHardwareCanvas() : holder.lockCanvas();
            if (c == null) continue;
            try { render(c); } finally { holder.unlockCanvasAndPost(c); }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX() / sc, y = e.getY() / sc;
        synchronized (lock) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: isDown = true; downT = SystemClock.uptimeMillis(); downX = x; downY = y; break;
                case MotionEvent.ACTION_MOVE: downX = x; downY = y; break;
                case MotionEvent.ACTION_UP:
                    if (isDown) taps.add(new Tap(x, y, SystemClock.uptimeMillis() - downT >= 350));
                    isDown = false; break;
                case MotionEvent.ACTION_CANCEL: isDown = false; break;
            }
        }
        return true;
    }
    private Tap peekTap() { synchronized (lock) { return taps.isEmpty() ? null : taps.get(0); } }
    private Tap popTap() { synchronized (lock) { return taps.isEmpty() ? null : taps.remove(0); } }
    private boolean inPot(float x, float y) { return x > W - 78 && x < W - 8 && y > 52 && y < 98; }

    // ---------- 업데이트 ----------
    private void step() {
        tick++;
        if (shake > 0) { shake *= 0.85f; if (shake < 0.3f) shake = 0; }
        for (float[] p : petals) {
            p[3] += 0.03f; p[0] += -0.6f * p[2] + sin(p[3]) * 0.4f; p[1] += 0.5f * p[2];
            if (p[1] > H) { p[1] = -10; p[0] = rng.nextFloat() * (W + 200); }
            if (p[0] < -20) p[0] += W + 40;
        }
        if (state != PLAY) {
            Tap tp = popTap();
            if (tp != null) uiTap(tp.x, tp.y);
            pose = poseP(); updFx(); return;
        }
        if (hitStop > 0) { hitStop--; return; }
        upP();
        for (int i = 0; i < enemies.size(); i++) upE(enemies.get(i));
        separate();
        waveLogic();
        updFx();
    }

    private void upP() {
        t++;
        if (inv > 0) inv--;
        if (markT > 0) markT--;
        synchronized (lock) { charging = isDown && SystemClock.uptimeMillis() - downT > 200 && !inPot(downX, downY) && hurt <= 0; }
        chargeLv = charging ? Math.min(1, chargeLv + 0.04f) : 0;

        Tap tp = peekTap();
        if (tp != null) {
            if (inPot(tp.x, tp.y)) { popTap(); usePot(); }
            else if (hurt > 0) popTap();
            else if (dash <= 0) { popTap(); startDash(tp.x + camX, tp.y - gy, tp.ch); }   // 돌진 중이면 버퍼에 남겨둠
        }
        if (hurt > 0) hurt--;

        if (dash > 0) {
            float ox = px, oy = py;
            px = clamp(px + dvx, 20, WORLD - 20);
            py = Math.min(0, py + dvy);
            dash--;
            dashHits(ox, oy);
            if (dash == 0) { vx = dvx * 0.25f; vy = Math.min(dvy * 0.3f, -1.5f); flt = 8; }
        } else {
            if (flt > 0) { flt--; vy *= 0.5f; }
            vy += G;
            if (charging && !onG) vy *= 0.85f;           // 공중에서 모으면 체공
            if (onG) vx *= charging ? 0.6f : 0.82f;
            px += vx; py += vy;
        }
        px = clamp(px, 20, WORLD - 20);
        if (py < -280) { py = -280; if (vy < 0) vy = 0; }
        if (py >= 0) { py = 0; if (vy > 0) vy = 0; onG = true; airDash = 0; } else onG = false;

        pose = poseP();
        if (dash > 0) { trail.add(bladePts(px, py, 1, face, pose)[2]); if (trail.size() > 7) trail.remove(0); }
        else if (!trail.isEmpty()) trail.remove(0);
    }

    private void startDash(float tx, float ty, boolean charged) {
        if (!onG && airDash >= 3 && !charged) return;
        float dx = tx - px, dy = ty - (py - 30), d = (float) Math.hypot(dx, dy);
        if (d < 15) { dx = face; dy = 0; d = 1; }
        float len = Math.max(70, Math.min(d, charged ? 320 : 200));
        int fr = charged ? 14 : 10;
        dvx = dx / d * len / fr;
        dvy = dy / d * len / fr;
        face = dx >= 0 ? 1 : -1;
        dash = dmax = fr; ch = charged; combo ^= 1; vy = 0;
        hit.clear(); trail.clear();
        if (!onG) airDash++;
        markX = tx; markY = Math.min(0, ty); markT = 20;
        if (charged) { shake = 6; burst(px, py - 30, face, 10, RED); }
    }

    private void dashHits(float ox, float oy) {
        for (Enemy e : enemies) {
            if (e.dead || hit.contains(e)) continue;
            float cy = e.fly ? e.y : e.y - 40 * e.s, r = 18 * e.s + (ch ? 45 : 28);
            if (distSeg(e.x, cy, ox, oy - 30, px, py - 30) < r) {
                hit.add(e);
                dmgE(e, ch ? 3f : 1f, face, ch);
                if (airDash > 0) airDash--;   // 맞히면 공중 돌진 회복
            }
        }
    }

    private void usePot() {
        if (pot <= 0 || hp >= maxHp()) return;
        pot--;
        int h = Math.round(maxHp() * 0.4f);
        hp = Math.min(maxHp(), hp + h);
        txt(px, py - 90, "+" + h, GREEN, 18);
    }

    private void dmgE(Enemy e, float mul, int dir, boolean big) {
        float d = atkOf() * mul * rnd(0.9f, 1.1f);
        boolean crit = rng.nextFloat() < 0.15f;
        if (crit) d *= 2;
        int dm = Math.round(d);
        e.hp -= dm; e.flash = 6; e.stun = e.boss ? 6 : 16; e.wind = 0; e.dive = 0;
        e.vx = dir * (big ? 9 : 4) / (e.boss ? 2.5f : 1);
        if (!onG || e.fly || big) e.vy = e.boss ? -2 : -6;     // 공중 히트 = 띄우기
        float hy = e.fly ? e.y - 20 : e.y - 70 * e.s;
        txt(e.x, hy, (crit ? "치명타 " : "") + dm, crit ? ORANGE : RED, crit ? 22 : 16);
        burst(e.x, e.fly ? e.y : e.y - 40 * e.s, dir, 8, INK);
        hitStop = crit || big ? 6 : 3;
        shake = Math.max(shake, crit ? 8 : 4);
        if (e.hp <= 0) killE(e, dir);
    }

    private void killE(Enemy e, int dir) {
        e.dead = true; e.dt = 0; e.vx = dir * 6; e.vy = -6;
        exp += e.exp; gold += e.gold;
        txt(e.x, e.y - 90 * e.s, "+" + e.exp + "XP  +" + e.gold + "G", BLUE, 13);
        while (exp >= needExp()) {
            exp -= needExp(); lv++; hp = maxHp();
            txt(px, py - 100, "LEVEL UP!", ORANGE, 24);
            burst(px, py - 40, 1, 10, ORANGE); burst(px, py - 40, -1, 10, ORANGE);
        }
    }

    private void hurtP(int d, int dir) {
        if (inv > 0 || (dash > 0 && ch)) return;
        hp -= d; inv = 45; vx = dir * 6; vy = -4; hurt = 12; dash = 0; trail.clear();
        txt(px, py - 80, "-" + d, 0xFFCC0000, 18);
        shake = 8;
        if (hp <= 0) { hp = 0; state = OVER; }
    }

    private void upE(Enemy e) {
        if (e.flash > 0) e.flash--;
        if (e.punch > 0) e.punch--;
        if (!e.fly || e.dead || e.stun > 0 && e.vy < 0) e.vy += G;
        e.x = clamp(e.x + e.vx, 5, WORLD - 5);
        e.y += e.vy;
        if (e.y >= 0) { e.y = 0; if (e.vy > 0) e.vy = 0; if (e.dead || e.stun > 0) e.vx *= 0.85f; }
        if (e.dead) { e.dt++; return; }
        if (e.stun > 0) { e.stun--; if (e.fly) { e.vx *= 0.9f; e.vy *= 0.9f; } return; }
        if (e.cool > 0) e.cool--;
        float dx = px - e.x, ad = Math.abs(dx);

        if (e.fly) {                                  // 까마귀: 맴돌다가 급강하
            e.bob += 0.06f;
            if (e.dive > 0) {
                e.dive--;
                e.vx = (e.dtx - e.x) * 0.12f; e.vy = (e.dty - e.y) * 0.12f;
                if (Math.hypot(px - e.x, py - 30 - e.y) < 26 && hp > 0) { hurtP(e.atk, dx > 0 ? 1 : -1); e.dive = 0; }
                if (e.dive == 0) e.cool = 80;
                return;
            }
            if (e.wind > 0) { e.wind--; e.vx *= 0.8f; e.vy *= 0.8f; if (e.wind == 0) { e.dive = 24; e.dtx = px; e.dty = py - 30; } return; }
            e.face = dx > 0 ? 1 : -1;
            e.vy = (-130 + sin(e.bob) * 15 - e.y) * 0.05f;
            e.vx += ((ad > 60 ? e.face * e.spd : 0) - e.vx) * 0.1f;
            if (ad < 90 && e.cool <= 0 && hp > 0) e.wind = e.w;
            return;
        }

        float range = 22 * e.s + 24;
        if (e.wind > 0) {
            e.vx *= 0.7f;
            if (--e.wind == 0) {
                e.punch = 10; e.cool = e.boss ? 60 : 70;
                if (ad < range + 14 && Math.abs(py - e.y) < 50 * e.s && hp > 0) hurtP(e.atk, e.face);
            }
            return;
        }
        e.face = dx > 0 ? 1 : -1;
        if (ad < range) { e.vx *= 0.7f; if (e.cool <= 0 && hp > 0) e.wind = e.w; }
        else { e.vx += (e.face * e.spd - e.vx) * 0.15f; e.walk += e.spd * 0.09f; }
    }

    private void separate() {
        for (int i = 0; i < enemies.size(); i++) {
            Enemy a = enemies.get(i);
            if (a.dead || a.fly) continue;
            for (int j = i + 1; j < enemies.size(); j++) {
                Enemy b = enemies.get(j);
                if (b.dead || b.fly) continue;
                float d = b.x - a.x, m = 14 * (a.s + b.s);
                if (Math.abs(d) < m) { float p = (m - Math.abs(d)) * 0.05f * (d >= 0 ? 1 : -1); a.x -= p; b.x += p; }
            }
        }
    }

    // ---------- 웨이브 ----------
    private void set(Enemy e, int hp, int atk, float spd, float s, int col, int exp, int gold, int w) {
        e.hp = hp; e.atk = atk; e.spd = spd; e.s = s; e.col = col; e.exp = exp; e.gold = gold; e.w = w;
    }
    private Enemy mkE(int type) {
        Enemy e = new Enemy();
        switch (type) {
            case 0: set(e, 28, 6, 1.3f, 1f, 0xFF444444, 6, 3, 28); break;               // 졸개
            case 1: set(e, 20, 5, 2.4f, 0.9f, 0xFFC0392B, 7, 4, 20); break;             // 돌격병
            case 2: set(e, 80, 13, 0.8f, 1.4f, 0xFF2C5AA0, 15, 9, 40); break;           // 거인
            case 3: set(e, 16, 5, 1.8f, 0.8f, 0xFF222222, 8, 5, 24); e.fly = true; break; // 까마귀
            default: set(e, 420, 20, 1.1f, 2.1f, 0xFF6C2B8F, 100, 70, 46); e.boss = true; e.club = true; // 두목
        }
        float m = 1 + (wave - 1) * 0.15f;
        e.hp = e.max = Math.round(e.hp * m);
        e.atk = Math.round(e.atk * (1 + (wave - 1) * 0.1f));
        int side = rng.nextBoolean() ? -1 : 1;
        float x = px + side * (W / 2 + 80);
        if (x < 10 || x > WORLD - 10) x = px - side * (W / 2 + 80);
        e.x = clamp(x, 10, WORLD - 10);
        e.y = e.fly ? -130 : 0;
        e.face = -side; e.walk = rnd(0, 6); e.cool = (int) rnd(20, 60); e.bob = rnd(0, 6);
        return e;
    }
    private int pickType() {
        float r = rng.nextFloat();
        if (wave >= 3 && r < 0.18f) return 2;
        if (wave >= 2 && r < 0.40f) return 3;
        if (wave >= 2 && r < 0.60f) return 1;
        return 0;
    }
    private void startWave() {
        state = PLAY; toSpawn = 3 + wave * 2; bossPending = wave % 5 == 0; spawnT = 50;
        enemies.clear(); trail.clear(); dash = 0;
        synchronized (lock) { taps.clear(); }
        txt(px, py - 110, "WAVE " + wave, INK, 26);
    }
    private void waveLogic() {
        int alive = 0;
        for (Enemy e : enemies) if (!e.dead) alive++;
        if (toSpawn > 0 || bossPending) {
            if (--spawnT <= 0 && alive < 4 + wave / 2) {
                if (toSpawn > 0) { enemies.add(mkE(pickType())); toSpawn--; }
                else { enemies.add(mkE(9)); bossPending = false; txt(px, py - 120, "두목 등장!", 0xFF6C2B8F, 24); shake = 10; }
                spawnT = (int) rnd(50, 110);
            }
        } else if (enemies.isEmpty()) waveClear();
        for (int i = enemies.size() - 1; i >= 0; i--) { Enemy e = enemies.get(i); if (e.dead && e.dt > 70) enemies.remove(i); }
    }
    private void waveClear() {
        state = SHOP;
        gold += 10 + wave * 5;
        wave++;
        hp = Math.min(maxHp(), hp + Math.round(maxHp() * 0.3f));
        save();
    }

    // ---------- UI ----------
    private RectF btn(int i) {
        float bw = Math.min(300, W * 0.7f), x = W / 2 - bw / 2, y0 = H * 0.34f;
        return new RectF(x, y0 + i * 50, x + bw, y0 + i * 50 + 42);
    }
    private void uiTap(float x, float y) {
        if (state == TITLE) {
            if (btn(0).contains(x, y)) { hp = maxHp(); startWave(); }
            else if (btn(1).contains(x, y)) { resetSave(); hp = maxHp(); startWave(); }
        } else if (state == SHOP) {
            if (btn(0).contains(x, y) && gold >= atkCost()) { gold -= atkCost(); atkLv++; save(); }
            else if (btn(1).contains(x, y) && gold >= hpCost()) { gold -= hpCost(); hpLv++; hp += 25; save(); }
            else if (btn(2).contains(x, y) && gold >= POT_COST) { gold -= POT_COST; pot++; save(); }
            else if (btn(3).contains(x, y)) startWave();
        } else if (state == OVER) {
            if (btn(0).contains(x, y)) { hp = maxHp(); inv = 60; save(); startWave(); }
        }
    }

    // ---------- 이펙트 ----------
    private void txt(float x, float y, String s, int c, float z) {
        Txt t = new Txt(); t.x = x; t.y = y; t.s = s; t.c = c; t.z = z; t.l = 50; texts.add(t);
    }
    private void burst(float x, float y, int dir, int n, int c) {
        for (int i = 0; i < n; i++) {
            Fx f = new Fx(); f.x = x; f.y = y; f.vx = dir * rnd(1, 6) + rnd(-2, 2); f.vy = rnd(-5, 1); f.l = rnd(20, 35); f.c = c; fx.add(f);
        }
    }
    private void updFx() {
        for (int i = fx.size() - 1; i >= 0; i--) { Fx f = fx.get(i); f.x += f.vx; f.y += f.vy; f.vy += 0.3f; if (--f.l <= 0) fx.remove(i); }
        for (int i = texts.size() - 1; i >= 0; i--) { Txt t = texts.get(i); t.y -= 0.8f; if (--t.l <= 0) texts.remove(i); }
    }

    // ---------- 포즈 ----------
    private float[] poseP() {
        float[] p = {0.05f, 0.1f, -0.05f, 0.1f, 0.25f, 0.5f, 0.35f, 1.3f, 2.5f, 0.05f, 32};
        float br = sin(t * 0.06f) * 0.05f;
        p[FUA] += br; p[BUA] += br;
        if (!onG) { p[LT] = 0.7f; p[LK] = 1.1f; p[RT] = -0.2f; p[RK] = 0.5f; p[BUA] = -1; p[BFA] = -0.5f; }
        else if (Math.abs(vx) > 0.8f) { p[LT] = 0.6f; p[LK] = 0.3f; p[RT] = -0.6f; p[RK] = 0.1f; p[LEAN] = -0.1f; } // 착지 미끄러짐
        if (charging) {                                       // 발도 자세
            p[FUA] = -1.0f; p[FFA] = -1.5f; p[SW] = -2.2f; p[BUA] = 0.6f; p[BFA] = 1.2f; p[LEAN] = 0.35f;
            if (onG) { p[LT] = 0.7f; p[LK] = 0.8f; p[RT] = -0.5f; p[RK] = 0.5f; }
        }
        if (dash > 0) {
            float pr = ease(1 - dash / (float) dmax), a;
            if (ch) a = (float) (Math.PI / 2 + pr * Math.PI * 4);      // 회전 모아베기
            else if (combo == 0) a = lerp(3.9f, 0.8f, pr);             // 내려베기
            else a = lerp(0.5f, 3.5f, pr);                             // 올려베기
            p[FUA] = p[FFA] = p[SW] = a;
            p[BUA] = -0.9f; p[BFA] = -0.4f; p[LEAN] = 0.4f;
            p[LT] = 0.9f; p[LK] = 1.2f; p[RT] = -0.6f; p[RK] = 0.4f;
        }
        if (hurt > 0) { p[LEAN] = -0.4f; p[FUA] = -0.6f; p[FFA] = -0.2f; p[SW] = 0.6f; }
        return p;
    }
    private float[] poseE(Enemy e) {
        float[] p = {0, 0.1f, 0, 0.1f, 0.2f, 0.3f, 0.25f, 0.4f, 0.4f, 0.08f, 0};
        if (!e.dead && Math.abs(e.vx) > 0.3f) {
            float r = e.walk;
            p[LT] = sin(r) * 0.7f; p[RT] = -p[LT];
            p[LK] = 0.2f + 0.6f * Math.max(0, sin(r + 1.6f)); p[RK] = 0.2f + 0.6f * Math.max(0, sin(r + 1.6f + (float) Math.PI));
            p[BUA] = -sin(r) * 0.6f; p[BFA] = p[BUA] + 0.4f; p[FUA] = sin(r) * 0.6f; p[FFA] = p[FUA] + 0.4f; p[LEAN] = 0.15f;
        }
        if (e.wind > 0) { float q = ease(1 - e.wind / (float) e.w); p[FUA] = lerp(0.3f, -2.7f, q); p[FFA] = p[FUA] - 0.6f; p[LEAN] = -0.15f * q; }
        if (e.punch > 0) { p[FUA] = 1.5f; p[FFA] = 1.6f; p[LEAN] = 0.3f; p[LT] = 0.5f; p[RT] = -0.4f; }
        if (e.stun > 0) { p[LEAN] = -0.35f; p[FUA] = -0.8f; p[BUA] = -1.2f; }
        return p;
    }
    // 칼 손잡이·중간·끝 월드 좌표
    private float[][] bladePts(float x, float y, float s, int f, float[] p) {
        float lean = p[LEAN];
        float[] nk = {sin(lean) * 28, -30 - cos(lean) * 28}, sh = {nk[0] * 0.9f, lerp(-30, nk[1], 0.9f)};
        float[] ha = seg(seg(sh, p[FUA], 12), p[FFA], 12);
        float[][] r = {ha, seg(ha, p[SW], p[SWL] * 0.5f), seg(ha, p[SW], p[SWL])};
        for (float[] q : r) { q[0] = x + f * s * q[0]; q[1] = y + s * q[1]; }
        return r;
    }

    // ---------- 렌더 ----------
    private void drawStick(Canvas c, float x, float y, float s, int f, int color, float[] p,
                           boolean sword, boolean club, boolean band, int eye, float rot, float alpha) {
        int a = (int) (clamp(alpha, 0, 1) * 255);
        c.save();
        c.translate(x, y);
        if (rot != 0) c.rotate((float) Math.toDegrees(-rot * f));
        c.scale(f * s, s);
        float lean = p[LEAN];
        float[] hip = {0, -30}, nk = {sin(lean) * 28, -30 - cos(lean) * 28};
        float[] sh = {nk[0] * 0.9f, lerp(-30, nk[1], 0.9f)}, hd = {nk[0] + sin(lean) * 10, nk[1] - cos(lean) * 10};
        pt.setStyle(Paint.Style.STROKE);
        if (band) {                                  // 빨간 머리띠
            col(RED, a); pt.setStrokeWidth(2.5f);
            float w = sin(t * 0.25f) * 3;
            path.reset(); path.moveTo(hd[0] - 7, hd[1] - 3); path.quadTo(hd[0] - 16, hd[1] - 6 + w, hd[0] - 24, hd[1] - 2 - w);
            c.drawPath(path, pt);
        }
        col(color, a); pt.setStrokeWidth(3.4f);
        float[] be = seg(sh, p[BUA], 12), bh = seg(be, p[BFA], 12);
        path.reset();
        path.moveTo(sh[0], sh[1]); path.lineTo(be[0], be[1]); path.lineTo(bh[0], bh[1]);
        float[][] legs = {{p[LT], p[LK]}, {p[RT], p[RK]}};
        for (float[] l : legs) {
            float[] kn = seg(hip, l[0], 15), ft = seg(kn, l[0] - l[1], 15);
            path.moveTo(hip[0], hip[1]); path.lineTo(kn[0], kn[1]); path.lineTo(ft[0], ft[1]);
        }
        path.moveTo(hip[0], hip[1]); path.lineTo(nk[0], nk[1]);
        c.drawPath(path, pt);
        pt.setStyle(Paint.Style.FILL);
        c.drawCircle(hd[0], hd[1], 9, pt);
        if (eye != 0) { col(eye, a); c.drawRect(hd[0] + 2, hd[1] - 3, hd[0] + 6, hd[1], pt); col(color, a); }
        pt.setStyle(Paint.Style.STROKE);
        float[] fe = seg(sh, p[FUA], 12), fh = seg(fe, p[FFA], 12);
        path.reset(); path.moveTo(sh[0], sh[1]); path.lineTo(fe[0], fe[1]); path.lineTo(fh[0], fh[1]);
        c.drawPath(path, pt);
        if (sword) {
            float[] tip = seg(fh, p[SW], p[SWL]), g0 = seg(fh, p[SW], 4), g1 = seg(g0, p[SW] + 1.57f, 5), g2 = seg(g0, p[SW] - 1.57f, 5);
            col(0xFF888888, a); pt.setStrokeWidth(2.6f); c.drawLine(fh[0], fh[1], tip[0], tip[1], pt);
            col(color, a); pt.setStrokeWidth(3f); c.drawLine(g1[0], g1[1], g2[0], g2[1], pt);
        }
        if (club) {
            float[] tip = seg(fh, p[FFA], 26);
            col(0xFF5B3A1E, a); pt.setStrokeWidth(7); c.drawLine(fh[0], fh[1], tip[0], tip[1], pt);
        }
        c.restore();
    }

    private void drawBird(Canvas c, Enemy e, float alpha) {
        int a = (int) (clamp(alpha, 0, 1) * 255);
        c.save();
        c.translate(e.x, e.y);
        if (e.dead) c.rotate(e.dt * 8 * e.face);
        c.scale(e.face * e.s, e.s);
        int color = e.flash > 0 ? FLASH : e.col;
        col(color, a); pt.setStyle(Paint.Style.STROKE); pt.setStrokeWidth(3.4f);
        float fl = e.wind > 0 ? 2 : sin(t * 0.4f + e.bob) * 14;
        path.reset();
        path.moveTo(-14, 0); path.lineTo(10, 0);
        path.moveTo(-14, 0); path.lineTo(-21, -5);
        path.moveTo(-2, 0); path.lineTo(-12, -fl);
        path.moveTo(2, 0); path.lineTo(6, -fl);
        path.moveTo(16, -2); path.lineTo(23, 0);
        c.drawPath(path, pt);
        pt.setStyle(Paint.Style.FILL);
        c.drawCircle(12, -2, 6, pt);
        if (!e.dead) { col(RED, a); c.drawRect(13, -5, 16, -2, pt); }
        c.restore();
    }

    private void bar(Canvas c, float x, float y, float w, float h, float v, int color) {
        pt.setStyle(Paint.Style.FILL);
        col(0xFFEEEEEE, 255); c.drawRect(x, y, x + w, y + h, pt);
        col(color, 255); c.drawRect(x, y, x + w * clamp(v, 0, 1), y + h, pt);
        pt.setStyle(Paint.Style.STROKE); pt.setStrokeWidth(2); col(INK, 255); c.drawRect(x, y, x + w, y + h, pt);
    }

    private void text(Canvas c, String s, float x, float y, float size, int color, Paint.Align al, boolean outline) {
        pt.setTextAlign(al); pt.setTextSize(size);
        if (outline) { pt.setStyle(Paint.Style.STROKE); pt.setStrokeWidth(4); col(Color.WHITE, pt.getAlpha()); c.drawText(s, x, y, pt); }
        int a = pt.getAlpha();
        pt.setStyle(Paint.Style.FILL); col(color, a); c.drawText(s, x, y, pt);
    }

    private void render(Canvas c) {
        c.drawColor(Color.WHITE);
        c.save();
        c.scale(sc, sc);
        camX = lerp(camX, clamp(px - W / 2, 0, Math.max(0, WORLD - W)), 0.12f);

        // 달 + 원경 산
        pt.setStyle(Paint.Style.FILL); col(0xFFF2F2F2, 255);
        c.drawCircle(W * 0.8f, H * 0.2f, 38, pt);
        float off = camX * 0.3f; int st = (int) Math.floor(off / 220) - 1;
        path.reset();
        for (int i = st; i < st + W / 220 + 3; i++) {
            float bx = i * 220 - off, h = 60 + ((((i * 53) % 7) + 7) % 7) * 12;
            path.moveTo(bx, gy); path.lineTo(bx + 110, gy - h); path.lineTo(bx + 220, gy);
        }
        pt.setStyle(Paint.Style.STROKE); pt.setStrokeWidth(2); col(0xFFE4E4E4, 255); c.drawPath(path, pt);
        // 벚꽃잎
        pt.setStyle(Paint.Style.FILL); col(PETAL, 200);
        for (float[] p : petals) c.drawOval(new RectF(p[0], p[1], p[0] + 5 * p[2] + 2, p[1] + 3 * p[2] + 1.5f), pt);

        c.save();
        if (shake > 0) c.translate(rnd(-shake, shake), rnd(-shake, shake));
        c.translate(-camX, gy);

        // 땅
        pt.setStyle(Paint.Style.STROKE); pt.setStrokeWidth(3); col(INK, 255);
        c.drawLine(0, 0, WORLD, 0, pt);
        for (float x = (float) Math.floor(camX / 40) * 40; x < camX + W + 40; x += 40) c.drawLine(x, 0, x + 6, -6, pt);
        c.drawLine(0, 0, 0, -160, pt); c.drawLine(WORLD, 0, WORLD, -160, pt);

        // 탭 위치 표시
        if (markT > 0) {
            col(INK, markT * 8); pt.setStrokeWidth(2);
            c.drawLine(markX - 6, markY - 6, markX + 6, markY + 6, pt); c.drawLine(markX - 6, markY + 6, markX + 6, markY - 6, pt);
        }

        // 적
        for (Enemy e : enemies) {
            float al = e.dead ? 1 - Math.max(0, (e.dt - 40) / 30f) : 1;
            if (e.fly) drawBird(c, e, al);
            else drawStick(c, e.x, e.y, e.s, e.face, e.flash > 0 ? FLASH : e.col, poseE(e), false, e.club, false,
                    e.dead ? 0 : RED, e.dead ? Math.min(1.5f, e.dt * 0.08f) : 0, al);
            if (!e.dead && e.hp < e.max && !e.boss) {
                float by = e.fly ? e.y - 24 : e.y - 92 * e.s;
                bar(c, e.x - 18 * e.s, by, 36 * e.s, 4, e.hp / (float) e.max, RED);
            }
        }

        // 칼 궤적
        pt.setStyle(Paint.Style.STROKE);
        for (int i = 1; i < trail.size(); i++) {
            float[] a0 = trail.get(i - 1), a1 = trail.get(i);
            col(INK, (int) (i / (float) trail.size() * 115)); pt.setStrokeWidth(2 + i * 1.4f);
            c.drawLine(a0[0], a0[1], a1[0], a1[1], pt);
        }

        // 모으기 링
        if (charging) {
            col(chargeLv >= 1 ? RED : INK, 160); pt.setStrokeWidth(2);
            c.drawCircle(px, py - 30, 22 + chargeLv * 22, pt);
        }

        // 플레이어
        float pa = inv > 0 && (inv >> 2) % 2 == 1 ? 0.35f : 1;
        drawStick(c, px, py, 1, face, INK, pose, true, false, true, 0, 0, pa);

        // 파편
        for (Fx f : fx) {
            col(f.c, (int) (Math.min(1, f.l / 25) * 255)); pt.setStrokeWidth(2);
            c.drawLine(f.x, f.y, f.x - f.vx * 1.6f, f.y - f.vy * 1.6f, pt);
        }
        // 데미지 텍스트
        for (Txt tx : texts) {
            pt.setAlpha((int) (Math.min(1, tx.l / 20) * 255));
            text(c, tx.s, tx.x, tx.y, tx.z, tx.c, Paint.Align.CENTER, true);
        }
        c.restore();
        pt.setAlpha(255);

        // HUD
        text(c, "Lv." + lv, 14, 26, 16, INK, Paint.Align.LEFT, false);
        bar(c, 68, 13, 150, 13, hp / maxHp(), RED);
        bar(c, 68, 31, 150, 6, exp / (float) needExp(), BLUE);
        text(c, (int) Math.ceil(hp) + " / " + maxHp(), 74, 24, 11, INK, Paint.Align.LEFT, false);
        text(c, "공격력 " + atkOf(), 14, 54, 12, INK, Paint.Align.LEFT, false);
        pt.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 3; i++) {                 // 공중 돌진 잔여
            col(i < 3 - airDash ? INK : 0xFFDDDDDD, 255);
            c.drawCircle(76 + i * 12, 50, 4, pt);
        }
        text(c, gold + " G", W - 14, 26, 16, INK, Paint.Align.RIGHT, false);
        int alive = 0; for (Enemy e : enemies) if (!e.dead) alive++;
        text(c, "WAVE " + wave + " · 남은 적 " + (toSpawn + (bossPending ? 1 : 0) + alive), W - 14, 44, 12, INK, Paint.Align.RIGHT, false);
        // 포션 버튼
        pt.setStyle(Paint.Style.STROKE); pt.setStrokeWidth(2.5f); col(INK, 255);
        c.drawRoundRect(new RectF(W - 76, 54, W - 10, 94), 10, 10, pt);
        text(c, "포션 " + pot, W - 43, 79, 14, pot > 0 ? GREEN : 0xFF999999, Paint.Align.CENTER, false);

        for (Enemy e : enemies) if (e.boss && !e.dead) {
            float bw = Math.min(300, W - 60);
            text(c, "두목", W / 2, 70, 13, INK, Paint.Align.CENTER, false);
            bar(c, W / 2 - bw / 2, 76, bw, 10, e.hp / (float) e.max, 0xFF6C2B8F);
            break;
        }
        if (state == PLAY && wave == 1)
            text(c, "탭: 돌진베기   ·   꾹 눌렀다 떼기: 모아베기   ·   공중 3연속", W / 2, H - 12, 12, 0xFF888888, Paint.Align.CENTER, false);

        // 오버레이
        if (state != PLAY) {
            pt.setStyle(Paint.Style.FILL); col(Color.WHITE, 205); c.drawRect(0, 0, W, H, pt);
            String title; String sub; String[] labels; boolean[] en;
            if (state == TITLE) {
                title = "스틱맨 RPG"; sub = "탭으로 베고, 꾹 눌러 모아베기";
                labels = new String[]{wave > 1 ? "이어하기 · WAVE " + wave : "시작", "처음부터"}; en = new boolean[]{true, true};
            } else if (state == SHOP) {
                title = "웨이브 클리어!"; sub = "보유 " + gold + " G · 체력 30% 회복";
                labels = new String[]{"공격력 강화 Lv" + atkLv + " (" + atkCost() + "G)", "최대체력 강화 Lv" + hpLv + " (" + hpCost() + "G)",
                        "포션 구매 · 보유 " + pot + " (" + POT_COST + "G)", "다음 웨이브 " + wave + " ▶"};
                en = new boolean[]{gold >= atkCost(), gold >= hpCost(), gold >= POT_COST, true};
            } else {
                title = "쓰러졌다…"; sub = "스탯과 골드는 유지돼";
                labels = new String[]{"WAVE " + wave + " 다시 도전"}; en = new boolean[]{true};
            }
            text(c, title, W / 2, H * 0.2f, 30, INK, Paint.Align.CENTER, false);
            text(c, sub, W / 2, H * 0.27f, 13, 0xFF555555, Paint.Align.CENTER, false);
            for (int i = 0; i < labels.length; i++) {
                RectF r = btn(i);
                boolean dark = (state == TITLE && i == 0) || (state == SHOP && i == 3) || state == OVER;
                pt.setStyle(Paint.Style.FILL); col(dark ? INK : Color.WHITE, en[i] ? 255 : 90);
                c.drawRoundRect(r, 10, 10, pt);
                pt.setStyle(Paint.Style.STROKE); pt.setStrokeWidth(2.5f); col(INK, en[i] ? 255 : 90);
                c.drawRoundRect(r, 10, 10, pt);
                pt.setAlpha(en[i] ? 255 : 90);
                text(c, labels[i], r.centerX(), r.centerY() + 6, 16, dark ? Color.WHITE : INK, Paint.Align.CENTER, false);
                pt.setAlpha(255);
            }
        }
        c.restore();
    }
}
