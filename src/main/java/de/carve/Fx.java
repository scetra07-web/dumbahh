package de.carve;

import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/** The additional player, combat, world and sky visuals. */
final class Fx {
    private record Step(Vec3 pos, double yaw, int side, long start) {}
    private record Burst(Vec3 pos, long start) {}
    private record Number(Vec3 pos, String text, long start) {}

    private static final List<Step> steps = new ArrayList<>();
    private static final List<Burst> rings = new ArrayList<>(), beams = new ArrayList<>();
    private static final List<Number> numbers = new ArrayList<>();
    private static LivingEntity watched;
    private static float watchedHealth;
    private static int side = 1;

    static void clear() {
        steps.clear();
        rings.clear();
        beams.clear();
        numbers.clear();
        watched = null;
    }

    static void hit(LivingEntity e) {
        if (Settings.on("Hit Ring")) rings.add(new Burst(e.position().add(0, e.getBbHeight() * 0.55, 0), System.currentTimeMillis()));
        if (watched != e) {
            watched = e;
            watchedHealth = e.getHealth();
        }
    }

    static void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (watched != null) {
            float health = watched.getHealth();
            if (health < watchedHealth && Settings.on("Damage Numbers")) {
                Vec3 at = watched.position().add(Math.random() * 0.8 - 0.4, watched.getBbHeight() + 0.1, Math.random() * 0.8 - 0.4);
                numbers.add(new Number(at, String.valueOf(Math.max(1, Math.round(watchedHealth - health))), now));
            }
            watchedHealth = health;
            if (!watched.isAlive()) {
                if (Settings.on("Kill Beam")) beams.add(new Burst(watched.position(), now));
                watched = null;
            }
        }
        if (Settings.on("Footsteps") && mc.player.onGround()
                && (steps.isEmpty() || steps.get(steps.size() - 1).pos().distanceTo(mc.player.position()) > 0.7)) {
            side = -side;
            steps.add(new Step(mc.player.position(), Math.toRadians(mc.player.getYRot()), side, now));
        }
        steps.removeIf(s -> now - s.start() > 3000);
    }

    private static double hash(int i, int salt) {
        double v = Math.sin(i * 127.1 + salt * 311.7) * 43758.5453;
        return v - Math.floor(v);
    }

    /** Wraps a fixed world coordinate into a box around the player. */
    private static double wrap(double value, double center, double size) {
        return center + Math.floorMod((long) Math.floor((value - center + size / 2) * 1000), (long) (size * 1000)) / 1000.0 - size / 2;
    }

    private static void fill(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) { CarveVisuals.quad(a, b, c, d, color); }

    private static void dot(Vec3 p, Vec3 right, Vec3 up, double size, int color) {
        fill(p.add(right.scale(size)), p.add(up.scale(size)), p.subtract(right.scale(size)), p.subtract(up.scale(size)), color);
    }

    private static Vec3 sky(Vec3 eye, double azimuth, double elevation, double radius) {
        return eye.add(Math.cos(azimuth) * Math.cos(elevation) * radius, Math.sin(elevation) * radius,
                Math.sin(azimuth) * Math.cos(elevation) * radius);
    }

    static void render(Minecraft mc, float partial, long now) {
        double time = now / 1000.0;
        Vec3 pos = mc.player.getPosition(partial), eye = pos.add(0, 1.6, 0);
        double yaw = Math.toRadians(mc.player.getViewYRot(partial)), pitch = Math.toRadians(mc.player.getViewXRot(partial));
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3 up = new Vec3(-Math.sin(yaw) * Math.sin(pitch), Math.cos(pitch), Math.cos(yaw) * Math.sin(pitch));
        boolean visible = !mc.options.getCameraType().isFirstPerson() && !mc.player.isInvisible();
        double head = mc.player.isCrouching() ? 1.5 : 1.85;

        player(pos, head, visible, time, right, up);
        combat(now, right, up);
        world(mc, pos, time, right, up);
        rain(mc, pos, time);
        if (Settings.on("Wet Floor")) wetFloor(mc, partial, pos, time, visible);
        if (Settings.on("Glow Particles")) glowParticles(pos, time, right, up);
        skyFx(eye, time, now, right, up);
    }

    private static void player(Vec3 pos, double head, boolean visible, double time, Vec3 right, Vec3 up) {
        if (visible && Settings.on("Crown")) {
            Vec3 base = pos.add(0, head + 0.12, 0);
            for (int i = 0; i < 40; i++) {
                double a = i * Math.PI / 20 + time, b = (i + 1) * Math.PI / 20 + time;
                Vec3 p = base.add(Math.cos(a) * 0.3, 0, Math.sin(a) * 0.3), q = base.add(Math.cos(b) * 0.3, 0, Math.sin(b) * 0.3);
                double ha = 0.08 + 0.14 * Math.abs(i % 8 - 4) / 4.0, hb = 0.08 + 0.14 * Math.abs((i + 1) % 8 - 4) / 4.0;
                fill(p, q, q.add(0, hb, 0), p.add(0, ha, 0), Settings.wave(i * Math.PI / 20, 120));
                Gizmos.line(p.add(0, ha, 0), q.add(0, hb, 0), Settings.wave(i * Math.PI / 20, 255), 2.0f);
                Gizmos.line(p, q, Settings.wave(i * Math.PI / 20, 255), 2.0f);
            }
        }
        if (visible && Settings.on("Spiral Aura")) {
            for (int k = 0; k < 2; k++) {
                for (int i = 0; i < 60; i++) {
                    double a = time * 3 + k * Math.PI + i * 0.2, b = a + 0.2;
                    int alpha = (int) (255 * Math.sin(Math.PI * i / 60));
                    CarveVisuals.glow(pos.add(Math.cos(a) * 0.65, i * 0.033, Math.sin(a) * 0.65),
                            pos.add(Math.cos(b) * 0.65, (i + 1) * 0.033, Math.sin(b) * 0.65), i * 0.05 + k * 3, alpha);
                }
            }
        }
        if (visible && Settings.on("Atom Rings")) {
            Vec3 center = pos.add(0, 1, 0);
            for (int k = 0; k < 3; k++) {
                double turn = k * Math.PI / 3 + time * 0.6;
                Vec3 axis = new Vec3(Math.cos(turn), 0, Math.sin(turn));
                Vec3 tilted = new Vec3(-Math.sin(turn) * 0.7, k == 1 ? -0.7 : 0.7, Math.cos(turn) * 0.7);
                Vec3 last = center.add(axis.scale(1.05));
                for (int i = 1; i <= 40; i++) {
                    double a = i * Math.PI / 20;
                    Vec3 p = center.add(axis.scale(Math.cos(a) * 1.05)).add(tilted.scale(Math.sin(a) * 1.05));
                    Gizmos.line(last, p, Settings.wave(k * 2, 110), 1.5f);
                    last = p;
                }
                double a = time * 3 + k * 2;
                dot(center.add(axis.scale(Math.cos(a) * 1.05)).add(tilted.scale(Math.sin(a) * 1.05)), right, up, 0.06, Settings.wave(k * 2, 255));
            }
        }
        if (Settings.on("Sparkles") && visible) {
            for (int i = 0; i < 24; i++) {
                double life = (time * (0.4 + hash(i, 1) * 0.5) + hash(i, 2)) % 1;
                double a = hash(i, 3) * Math.PI * 2, r = 0.45 + hash(i, 4) * 0.5;
                Vec3 p = pos.add(Math.cos(a) * r, life * 2.2, Math.sin(a) * r);
                double s = 0.06 * Math.sin(Math.PI * life);
                Gizmos.line(p.subtract(right.scale(s)), p.add(right.scale(s)), Settings.wave(i, 255), 2.0f);
                Gizmos.line(p.subtract(up.scale(s * 1.5)), p.add(up.scale(s * 1.5)), Settings.wave(i, 255), 2.0f);
            }
        }
        if (Settings.on("Butterflies") && visible) {
            for (int i = 0; i < 3; i++) {
                double a = time * 0.9 + i * 2.1;
                Vec3 p = pos.add(Math.cos(a) * 1.2, 1.3 + Math.sin(a * 2.3) * 0.5, Math.sin(a) * 1.2);
                Vec3 forward = new Vec3(-Math.sin(a), 0, Math.cos(a)), out = new Vec3(Math.cos(a), 0, Math.sin(a));
                double flap = Math.sin(time * 14 + i) * 0.9;
                for (int d = -1; d <= 1; d += 2) {
                    Vec3 wing = out.scale(d * Math.cos(flap) * 0.2).add(0, Math.sin(flap) * 0.2, 0);
                    fill(p, p.add(wing).add(forward.scale(0.14)), p.add(wing.scale(0.75)), p, Settings.wave(i * 2, 220));
                    fill(p, p.add(wing.scale(0.7)), p.add(wing.scale(0.55)).add(forward.scale(-0.12)), p, Settings.wave(i * 2 + 1, 180));
                }
            }
        }
        if (Settings.on("Footsteps")) {
            long now = System.currentTimeMillis();
            for (Step s : steps) {
                int alpha = (int) (200 * Math.max(0, 1 - (now - s.start()) / 3000.0));
                Vec3 ahead = new Vec3(-Math.sin(s.yaw()), 0, Math.cos(s.yaw())), across = new Vec3(Math.cos(s.yaw()), 0, Math.sin(s.yaw()));
                Vec3 c = s.pos().add(across.scale(s.side() * 0.16)).add(0, 0.02, 0);
                dot(c, across.scale(0.6), ahead, 0.16, Settings.wave(s.side(), alpha));
            }
        }
    }

    private static void combat(long now, Vec3 right, Vec3 up) {
        rings.removeIf(r -> now - r.start() > 400);
        for (Burst r : rings) {
            double t = (now - r.start()) / 400.0, radius = 0.2 + (1 - Math.pow(1 - t, 3)) * 1.1;
            Vec3 last = r.pos().add(right.scale(radius));
            for (int i = 1; i <= 40; i++) {
                double a = i * Math.PI / 20;
                Vec3 p = r.pos().add(right.scale(Math.cos(a) * radius)).add(up.scale(Math.sin(a) * radius));
                CarveVisuals.glow(last, p, i * 0.15, (int) (255 * (1 - t)));
                last = p;
            }
        }
        beams.removeIf(b -> now - b.start() > 1200);
        for (Burst b : beams) {
            double t = (now - b.start()) / 1200.0;
            int alpha = (int) (255 * (1 - t));
            Vec3 top = b.pos().add(0, 14, 0);
            Gizmos.line(b.pos(), top, Settings.wave(0, alpha / 6), (float) (40 * (1 - t) + 4));
            Gizmos.line(b.pos(), top, Settings.wave(1, alpha / 3), (float) (18 * (1 - t) + 2));
            Gizmos.line(b.pos(), top, (alpha << 24) | 0xFFFFFF, 3.0f);
            CarveVisuals.glowRing(b.pos().add(0, 0.05, 0), 0.3 + t * 2, 0, alpha);
        }
        numbers.removeIf(n -> now - n.start() > 900);
        for (Number n : numbers) {
            double t = (now - n.start()) / 900.0;
            int alpha = (int) (255 * (1 - t * t));
            Vec3 origin = n.pos().add(0, t * 0.7, 0);
            double cursor = -StrokeFont.width(n.text()) / 2, size = 0.3;
            for (char c : n.text().toCharArray()) {
                StrokeFont.Glyph glyph = StrokeFont.glyph(c);
                for (double[][] stroke : glyph.strokes()) {
                    for (int i = 1; i < stroke.length; i++) {
                        Vec3 a = origin.add(right.scale((cursor + stroke[i - 1][0] / 6) * size)).add(up.scale(stroke[i - 1][1] / 6 * size));
                        Vec3 b = origin.add(right.scale((cursor + stroke[i][0] / 6) * size)).add(up.scale(stroke[i][1] / 6 * size));
                        Gizmos.line(a, b, Settings.wave(0, alpha / 3), 8.0f);
                        Gizmos.line(a, b, (alpha << 24) | 0xFFFFFF, 3.0f);
                    }
                }
                cursor += glyph.width() / 6 + 0.26;
            }
        }
    }

    private static void world(Minecraft mc, Vec3 pos, double time, Vec3 right, Vec3 up) {
        if (Settings.on("Fireflies")) {
            for (int i = 0; i < (int) (60 * Settings.opt("Fireflies", "Menge")); i++) {
                Vec3 p = new Vec3(wrap(hash(i, 1) * 28 + Math.sin(time * 0.5 + i) * 1.2, pos.x, 28),
                        pos.y + 0.4 + hash(i, 2) * 3 + Math.sin(time * 0.8 + i * 3) * 0.4,
                        wrap(hash(i, 3) * 28 + Math.cos(time * 0.4 + i) * 1.2, pos.z, 28));
                double pulse = 0.5 + 0.5 * Math.sin(time * 2 + i * 1.7);
                dot(p, right, up, 0.09, ((int) (50 * pulse) << 24) | 0xD8FF6A);
                dot(p, right, up, 0.028, ((int) (80 + 175 * pulse) << 24) | 0xF4FFB0);
            }
        }
        if (Settings.on("Sakura Petals")) {
            for (int i = 0; i < (int) (90 * Settings.opt("Sakura Petals", "Menge")); i++) {
                Vec3 p = new Vec3(wrap(hash(i, 4) * 24 + time * 0.5 + Math.sin(time + i) * 0.5, pos.x, 24),
                        wrap(hash(i, 5) * 10 - time * (0.45 + hash(i, 6) * 0.3), pos.y + 3, 10),
                        wrap(hash(i, 7) * 24 + Math.cos(time * 0.7 + i) * 0.5, pos.z, 24));
                double spin = time * 2 + i;
                Vec3 a = right.scale(Math.cos(spin) * 0.08).add(up.scale(Math.sin(spin) * 0.08));
                Vec3 b = right.scale(-Math.sin(spin) * 0.045).add(up.scale(Math.cos(spin) * 0.045));
                fill(p.add(a), p.add(b), p.subtract(a.scale(0.6)), p.subtract(b), i % 3 == 0 ? 0xE0FFE3EF : 0xE0FFA9CB);
            }
        }
        if (Settings.on("Block Outline") && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            var shape = mc.level.getBlockState(hit.getBlockPos()).getShape(mc.level, hit.getBlockPos());
            if (!shape.isEmpty()) {
                var box = shape.bounds().inflate(0.004).move(hit.getBlockPos());
                Vec3[] c = new Vec3[8];
                for (int i = 0; i < 8; i++) {
                    c[i] = new Vec3((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ);
                }
                for (int i = 0; i < 8; i++) {
                    for (int bit = 1; bit <= 4; bit <<= 1) {
                        if ((i & bit) == 0) CarveVisuals.glow(c[i], c[i | bit], i * 0.7, 230);
                    }
                }
            }
        }
    }

    private static double smooth(double from, double to, double v) {
        double t = Math.max(0, Math.min(1, (v - from) / (to - from)));
        return t * t * (3 - 2 * t);
    }

    private static void aurora(Vec3 eye, double clock, Vec3 right, Vec3 up) {
        Minecraft mc = Minecraft.getInstance();
        double quality = Settings.opt("Aurora", "Qualität"), bright = Settings.opt("Aurora", "Helligkeit");
        double tall = Settings.opt("Aurora", "Höhe"), gaps = Settings.opt("Aurora", "Lücken");
        double time = clock % 100000 * Settings.opt("Aurora", "Tempo");
        int bands = (int) Settings.opt("Aurora", "Bänder");
        int parts = (int) (160 * quality), rows = Math.max(8, (int) (18 * quality));

        double[] height = new double[rows + 1], glow = new double[rows];
        for (int r = 0; r <= rows; r++) height[r] = Math.pow(r / (double) rows, 1.35) * 0.2 * tall;
        for (int r = 0; r < rows; r++) {
            double u = (r + 0.5) / rows;
            glow[r] = smooth(0, 0.12, u) * Math.exp(-2.6 * u) * (1 - u) * 1.55;
        }
        // only draw the half of the sky you can see, that pays for the finer steps
        double viewYaw = Math.toRadians(mc.player.getYRot()) + (mc.options.getCameraType().isMirrored() ? Math.PI : 0);
        double facing = Math.atan2(Math.cos(viewYaw), -Math.sin(viewYaw));
        boolean cull = Math.abs(mc.player.getXRot()) < 45;

        double step = Math.PI * 2 / parts;
        for (int band = 0; band < bands; band++) {
            for (int i = 0; i < parts; i++) {
                double a = i * step, b = a + step, mid = a + step / 2;
                if (cull && Math.cos(mid - facing) < -0.3) continue;
                double drift = Math.sin(mid * 2 + time * 0.21 + band * 2.1) + Math.sin(mid * 3 - time * 0.13 + band * 4.7);
                double visible = 1 - Math.min(1, gaps) * (1 - smooth(-0.9 + (gaps - 1), 0.9 + (gaps - 1), drift));
                double shimmer = 0.88 + 0.12 * Math.sin(mid * 7 - time * 0.7 + band * 2);
                double strength = 84 * bright * visible * shimmer;
                if (strength < 3) continue;
                double ea = wave(a, time, band), eb = wave(b, time, band);
                for (int r = 0; r < rows; r++) {
                    int alpha = (int) Math.min(255, strength * glow[r]);
                    if (alpha < 2) continue;
                    fill(sky(eye, a, ea + height[r], 55), sky(eye, a, ea + height[r + 1], 55),
                            sky(eye, b, eb + height[r + 1], 55), sky(eye, b, eb + height[r], 55),
                            Settings.wave(band * 1.5 + mid + r * 1.4 / rows, alpha));
                }
            }
        }
    }

    /** Lower edge of a curtain; only whole multiples of a, so the ring has no seam. */
    private static double wave(double a, double time, int band) {
        return 0.36 + band * 0.13 + Math.sin(a * 2 + time * 0.16 + band * 2) * 0.06 + Math.sin(a * 5 - time * 0.23 + band) * 0.018;
    }

    /** Soft color gradient over the whole sky, behind the other sky visuals. */
    private static void skyColor(Vec3 eye) {
        double strength = Settings.opt("Sky Color", "Stärke");
        for (int r = 0; r < 14; r++) {
            double low = -0.08 + r * 0.118, high = low + 0.118;
            int alpha = (int) ((26 + 48 * Math.exp(-r / 3.0)) * strength);
            // primary color at the horizon, blending into the secondary one higher up
            int color = (alpha << 24) | mix(skyRgb(0), skyRgb(1), Math.max(0, Math.min(1, (r - 3) / 7.0)));
            for (int i = 0; i < 32; i++) {
                double a = i * Math.PI / 16, b = a + Math.PI / 16;
                fill(sky(eye, a, low, 75), sky(eye, a, Math.min(1.57, high), 75),
                        sky(eye, b, Math.min(1.57, high), 75), sky(eye, b, low, 75), color);
            }
        }
    }

    /** 0 = horizon, 1 = zenith. Style 1: your colors, 2: sunset, 3: deep blue night. */
    private static int skyRgb(int end) {
        return switch ((int) Settings.opt("Sky Color", "Stil")) {
            case 2 -> end == 0 ? 0xFFB347 : 0xFF4F6D;
            case 3 -> end == 0 ? 0x2FB8E6 : 0x2A2F9E;
            default -> Settings.rgb(end);
        };
    }

    private static int mix(int a, int b, double t) {
        int out = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int x = (a >> shift) & 255, y = (b >> shift) & 255;
            out |= (int) (x + (y - x) * t) << shift;
        }
        return out;
    }

    private static int ground(Minecraft mc, double x, double z) {
        return mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
    }

    private static void rain(Minecraft mc, Vec3 pos, double time) {
        if (Settings.on("Rain")) {
            double speed = 14 * Settings.opt("Rain", "Tempo"), length = 0.7 * Settings.opt("Rain", "Länge");
            int count = (int) (220 * Settings.opt("Rain", "Menge"));
            for (int i = 0; i < count; i++) {
                double x = wrap(hash(i, 30) * 24, pos.x, 24), z = wrap(hash(i, 31) * 24, pos.z, 24);
                double y = wrap(hash(i, 32) * 14 - time % 10000 * speed, pos.y + 5, 14);
                if (y < ground(mc, x, z)) continue;
                Gizmos.line(new Vec3(x, y, z), new Vec3(x, y + length, z), 0x70DCE6FF, 1.2f);
            }
        }
        if (Settings.on("Rain Ripples")) {
            int count = (int) (70 * Settings.opt("Rain Ripples", "Menge"));
            double size = 0.45 * Settings.opt("Rain Ripples", "Größe");
            for (int i = 0; i < count; i++) {
                double cycle = time % 10000 * 1.2 + hash(i, 33), t = cycle % 1;
                int n = (int) cycle;
                double x = wrap(hash(i * 131 + n, 34) * 18, pos.x, 18), z = wrap(hash(i * 131 + n, 35) * 18, pos.z, 18);
                double y = ground(mc, x, z) + 0.015;
                if (Math.abs(y - pos.y) > 6) continue;
                int color = Settings.wave(i, (int) (170 * (1 - t)));
                Vec3 last = new Vec3(x + t * size, y, z);
                for (int k = 1; k <= 16; k++) {
                    double a = k * Math.PI / 8;
                    Vec3 p = new Vec3(x + Math.cos(a) * t * size, y, z + Math.sin(a) * t * size);
                    Gizmos.line(last, p, color, 1.5f);
                    last = p;
                }
            }
        }
    }

    /** Where the camera roughly is; needed to place reflections correctly. */
    private static Vec3 camera(Minecraft mc, Vec3 eye, float partial) {
        if (mc.options.getCameraType().isFirstPerson()) return eye;
        double yaw = Math.toRadians(mc.player.getViewYRot(partial)), pitch = Math.toRadians(mc.player.getViewXRot(partial));
        Vec3 look = new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
        return eye.add(look.scale(mc.options.getCameraType().isMirrored() ? 4 : -4));
    }

    private static double noise(int x, int z) {
        double v = Math.sin(x * 127.1 + z * 311.7) * 43758.5453;
        return v - Math.floor(v);
    }

    private static double puddle(double x, double z) {
        int xi = (int) Math.floor(x / 2.5), zi = (int) Math.floor(z / 2.5);
        double fx = x / 2.5 - xi, fz = z / 2.5 - zi;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = noise(xi, zi) + (noise(xi + 1, zi) - noise(xi, zi)) * fx;
        double b = noise(xi, zi + 1) + (noise(xi + 1, zi + 1) - noise(xi, zi + 1)) * fx;
        return a + (b - a) * fz;
    }

    /** Glossy puddles that mirror the sky and aurora, plus your own reflection. */
    private static void wetFloor(Minecraft mc, float partial, Vec3 pos, double clock, boolean visible) {
        int level = (int) Math.round(pos.y);
        if (!mc.player.onGround()) level = ground(mc, pos.x, pos.z);
        double y = level + 0.012;
        Vec3 cam = camera(mc, pos.add(0, 1.6, 0), partial);
        if (cam.y <= y) return;
        double mirror = Settings.opt("Wet Floor", "Spiegelung"), amount = Settings.opt("Wet Floor", "Pfützen");
        double time = clock % 100000 * Settings.opt("Aurora", "Tempo");
        double cell = 0.5, threshold = 0.82 - 0.32 * amount;
        double startX = Math.floor(pos.x) - 9, startZ = Math.floor(pos.z) - 9;
        for (int i = 0; i < 36; i++) {
            for (int k = 0; k < 36; k++) {
                double x = startX + i * cell, z = startZ + k * cell, cx = x + cell / 2, cz = z + cell / 2;
                double wet = smooth(threshold - 0.08, threshold + 0.1, puddle(cx, cz));
                double edge = 1 - smooth(6, 9, Math.hypot(cx - pos.x, cz - pos.z));
                if (wet * edge < 0.03 || ground(mc, cx, cz) != level) continue;
                // the view ray bounces off the floor and goes up into the sky
                double dx = cx - cam.x, dz = cz - cam.z, flat = Math.hypot(dx, dz);
                double azimuth = Math.atan2(dz, dx), elevation = Math.atan2(cam.y - y, flat);
                double gloss = 0.3 + 0.7 * (1 - Math.min(1, elevation / 1.3));
                int color = 0x0A1020;
                if (Settings.on("Sky Color")) color = mix(color, skyRgb(elevation > 0.6 ? 1 : 0), 0.5 * gloss);
                else color = mix(color, Settings.rgb(1), 0.12 * gloss);
                if (Settings.on("Aurora")) {
                    double light = 0;
                    for (int band = 0; band < 3; band++) {
                        double above = elevation - wave(azimuth, time, band);
                        if (above > 0 && above < 0.2) light += 1 - above / 0.2;
                    }
                    color = mix(color, Settings.wave(azimuth, 0) & 0xFFFFFF, Math.min(1, light) * 0.8);
                }
                double ripple = Math.sin(cx * 5 + clock * 2) * Math.sin(cz * 4 - clock * 1.6);
                int alpha = (int) Math.min(230, (105 + 14 * ripple) * wet * edge * mirror);
                fill(new Vec3(x, y, z), new Vec3(x + cell, y, z), new Vec3(x + cell, y, z + cell), new Vec3(x, y, z + cell),
                        (alpha << 24) | color);
            }
        }
        if (visible) reflection(mc, partial, pos, cam, level + 0.02, mirror);
    }

    /** Your figure mirrored below the floor, drawn where the view ray crosses the floor. */
    private static void reflection(Minecraft mc, float partial, Vec3 pos, Vec3 cam, double y, double mirror) {
        double yaw = Math.toRadians(mc.player.getPreciseBodyRotation(partial));
        double sneak = mc.player.isCrouching() ? 0.25 : 0;
        double walk = mc.player.walkAnimation.position(partial), speed = Math.min(1, mc.player.walkAnimation.speed(partial));
        double swing = Math.cos(walk * 0.6662) * 1.2 * speed;
        int color = Settings.wave(1, (int) Math.min(200, 70 * mirror));
        box(pos, cam, y, color, yaw, 0, 0.235, 0.235, 0.235, 1.645 - sneak, 0, 0);
        box(pos, cam, y, color, yaw, 0, 0.235, 0.355, 0.118, 1.055 - sneak, 0, 0);
        for (int s = -1; s <= 1; s += 2) {
            box(pos, cam, y, color, yaw, s * 0.353, 0.118, 0.355, 0.118, 1.055 - sneak, s * swing * 0.8, 1.3 - sneak);
            box(pos, cam, y, color, yaw, s * 0.118, 0.118, 0.352, 0.118, 0.352, -s * swing, 0.704);
        }
    }

    private static void box(Vec3 pos, Vec3 cam, double floor, int color, double yaw, double offset, double hx, double hy,
                            double hz, double cy, double swing, double pivot) {
        Vec3 side = new Vec3(Math.cos(yaw), 0, Math.sin(yaw)), front = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3[] c = new Vec3[8];
        for (int i = 0; i < 8; i++) {
            double x = offset + ((i & 1) == 0 ? -hx : hx);
            double height = cy + ((i & 2) == 0 ? -hy : hy);
            double z = (i & 4) == 0 ? -hz : hz;
            double dy = height - pivot;
            double ry = swing == 0 ? height : pivot + dy * Math.cos(swing) - z * Math.sin(swing);
            double rz = swing == 0 ? z : dy * Math.sin(swing) + z * Math.cos(swing);
            Vec3 below = pos.add(side.scale(x)).add(front.scale(rz));
            below = new Vec3(below.x, floor - Math.max(0, pos.y + ry - floor), below.z);
            double t = (cam.y - floor) / Math.max(0.01, cam.y - below.y);
            c[i] = cam.add(below.subtract(cam).scale(t));
        }
        // the two broad sides are enough, more faces would only stack up opacity
        fill(c[4], c[5], c[7], c[6], color);
        fill(c[0], c[4], c[6], c[2], color);
    }

    private static void glowParticles(Vec3 pos, double time, Vec3 right, Vec3 up) {
        int count = (int) (70 * Settings.opt("Glow Particles", "Menge"));
        for (int i = 0; i < count; i++) {
            Vec3 p = new Vec3(wrap(hash(i, 40) * 22 + Math.sin(time * 0.3 + i) * 0.8, pos.x, 22),
                    wrap(hash(i, 41) * 8 + time % 10000 * (0.15 + hash(i, 42) * 0.2), pos.y + 3, 8),
                    wrap(hash(i, 43) * 22 + Math.cos(time * 0.25 + i) * 0.8, pos.z, 22));
            double fade = Math.max(0, Math.min(1, (pos.y + 7 - p.y) / 2));
            double size = 0.035 + 0.04 * hash(i, 44);
            dot(p, right, up.scale(1.5), size * 2.6, Settings.wave(i, (int) (35 * fade)));
            dot(p, right, up.scale(1.5), size, Settings.wave(i, (int) (220 * fade)));
        }
    }

    private static void skyFx(Vec3 eye, double time, long now, Vec3 right, Vec3 up) {
        if (Settings.on("Sky Color")) skyColor(eye);
        if (Settings.on("Aurora")) aurora(eye, time, right, up);
        if (Settings.on("Starfield")) {
            for (int i = 0; i < (int) (220 * Settings.opt("Starfield", "Menge")); i++) {
                Vec3 p = sky(eye, hash(i, 8) * Math.PI * 2, Math.asin(0.12 + hash(i, 9) * 0.86), 60);
                double twinkle = 0.55 + 0.45 * Math.sin(time * (1 + hash(i, 10) * 2) + i);
                dot(p, right, up, 0.08 + hash(i, 11) * 0.1, ((int) (230 * twinkle) << 24) | 0xFFFFFF);
            }
        }
        if (Settings.on("Shooting Stars")) {
            for (int i = 0; i < 3; i++) {
                double cycle = time / (3.5 + i) + i * 0.37;
                int n = (int) (cycle % 10000);
                double t = (cycle % 1) * 3.5;
                if (t > 1) continue;
                double a = hash(n, 12 + i) * Math.PI * 2 + t * 0.45, e = 0.85 - hash(n, 15 + i) * 0.3 - t * 0.25;
                Vec3 last = sky(eye, a, e, 50);
                for (int k = 1; k <= 8; k++) {
                    Vec3 p = sky(eye, a - k * 0.018, e + k * 0.01, 50);
                    int alpha = (int) (255 * Math.sin(Math.PI * t) * (1 - k / 9.0));
                    Gizmos.line(last, p, (alpha << 24) | 0xFFFFFF, 3.5f - k * 0.3f);
                    Gizmos.line(last, p, Settings.wave(i, alpha / 3), 9.0f - k * 0.8f);
                    last = p;
                }
            }
        }
        if (Settings.on("Sky Lanterns")) {
            for (int i = 0; i < 24; i++) {
                double rise = (time * 0.01 + hash(i, 16)) % 1;
                Vec3 p = sky(eye, hash(i, 17) * Math.PI * 2 + time * 0.005, 0.12 + rise * 0.8, 40);
                int alpha = (int) (230 * Math.min(1, Math.sin(Math.PI * rise) * 3));
                if (alpha <= 8) continue;
                dot(p, right, up, 0.9, ((alpha / 8) << 24) | 0xFF9A3C);
                Vec3 w = right.scale(0.28), h = up.scale(0.38);
                fill(p.subtract(w.scale(0.7)).subtract(h), p.add(w.scale(0.7)).subtract(h), p.add(w).add(h), p.subtract(w).add(h), (alpha << 24) | 0xFFB55A);
                dot(p.subtract(h.scale(0.5)), right, up, 0.14, (alpha << 24) | 0xFFF0B8);
            }
        }
        if (Settings.on("Sky Ring")) {
            for (int i = 0; i < 90; i++) {
                double a = i * Math.PI / 45, b = (i + 1) * Math.PI / 45;
                for (int k = 0; k < 2; k++) {
                    Vec3 p = eye.add(Math.cos(a) * (18 + k * 2), 14 + k, Math.sin(a) * (18 + k * 2));
                    Vec3 q = eye.add(Math.cos(b) * (18 + k * 2), 14 + k, Math.sin(b) * (18 + k * 2));
                    int alpha = (int) (110 + 110 * Math.sin(a * 2 + time * (k == 0 ? 1.5 : -1)));
                    CarveVisuals.glow(p, q, a + k * 2, Math.max(0, alpha));
                }
            }
        }
    }
}
