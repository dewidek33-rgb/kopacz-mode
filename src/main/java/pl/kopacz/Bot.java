package pl.kopacz;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public final class Bot {
    public static final int MAX_VOLUME = 20000;
    private static final float MIN_HEALTH = 14.0f;   // 7 serc
    private static final int MIN_FOOD = 7;
    private static final int MIN_DURABILITY = 20;
    private static final double MOB_RADIUS = 8.0;

    public static BlockPos pos1, pos2;
    private static boolean running;
    private static Level level;
    private static BlockPos min, max;
    private static final Set<Planner.Pos> skipped = new HashSet<>();
    private static List<Planner.Pos> path = new ArrayList<>();
    private static Planner.Pos target;
    private static float lastHealth;
    private static int idleTicks, replanIn, failures;

    public static boolean isRunning() { return running; }

    public static void say(String text) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null) p.sendSystemMessage(Component.literal("[Kopacz] " + text));
    }

    public static boolean start() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || pos1 == null || pos2 == null) { say("Najpierw ustaw oba rogi obszaru."); return false; }
        min = new BlockPos(Math.min(pos1.getX(), pos2.getX()), Math.min(pos1.getY(), pos2.getY()), Math.min(pos1.getZ(), pos2.getZ()));
        max = new BlockPos(Math.max(pos1.getX(), pos2.getX()), Math.max(pos1.getY(), pos2.getY()), Math.max(pos1.getZ(), pos2.getZ()));
        long volume = (long) (max.getX() - min.getX() + 1) * (max.getY() - min.getY() + 1) * (max.getZ() - min.getZ() + 1);
        if (volume > MAX_VOLUME) { say("Obszar za duży: " + volume + " (limit " + MAX_VOLUME + ")."); return false; }
        level = mc.level;
        skipped.clear();
        path.clear();
        target = null;
        idleTicks = replanIn = failures = 0;
        lastHealth = mc.player.getHealth();
        running = true;
        say("Start. Klawisz K zatrzymuje.");
        return true;
    }

    public static void stop(String why) {
        if (!running) return;
        running = false;
        releaseKeys();
        say("STOP: " + why);
    }

    private static void releaseKeys() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.keyUp.setDown(false);
        mc.options.keyJump.setDown(false);
        mc.options.keyAttack.setDown(false);
    }

    public static void tick(Minecraft mc) {
        if (!running) return;
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.level != level) { running = false; releaseKeys(); return; }
        String danger = danger(mc, p);
        if (danger != null) { stop(danger); return; }
        lastHealth = p.getHealth();
        releaseKeys();
        if (mc.gui.screen() != null) return; // otwarte menu = pauza

        BlockPos feetPos = BlockPos.containing(p.getX(), p.getY() + 0.5, p.getZ());
        Planner.Pos feet = new Planner.Pos(feetPos.getX(), feetPos.getY(), feetPos.getZ());

        if (++idleTicks > 400) {
            if (target != null) skipped.add(target);
            target = null;
            idleTicks = 0;
            if (++failures >= 5) { stop("utknąłem. Ustaw postać na wierzchu obszaru i spróbuj ponownie."); return; }
        }

        if (target == null || (!path.isEmpty() && --replanIn <= 0) || !mineable(p, pos(target))) {
            if (!p.onGround()) return;
            Set<Planner.Pos> work = work(p);
            if (work.isEmpty()) { stop("gotowe. Pominięte bloki: " + skipped.size()); return; }
            Planner.Plan plan = Planner.plan(grid(), feet, work, pp(min), pp(max), p.blockInteractionRange() - 0.4);
            if (plan == null) { stop("nie mam bezpiecznej drogi do reszty bloków (" + work.size() + ")."); return; }
            if (!plan.target().equals(target)) idleTicks = 0;
            target = plan.target();
            path = new ArrayList<>(plan.path());
            replanIn = 40;
        }

        if (!path.isEmpty()) { walk(mc, p, feet); return; }
        mine(mc, p, feet);
    }

    private static String danger(Minecraft mc, LocalPlayer p) {
        if (p.isDeadOrDying()) return "postać nie żyje";
        if (p.getHealth() < lastHealth) return "otrzymałeś obrażenia!";
        if (p.getHealth() < MIN_HEALTH) return "mało zdrowia";
        if (p.getFoodData().getFoodLevel() < MIN_FOOD) return "jesteś głodny, zjedz coś";
        if (p.isInLava() || p.isOnFire()) return "ogień lub lawa!";
        if (p.isInWater()) return "woda";
        if (p.getInventory().getFreeSlot() < 0) return "ekwipunek pełny";
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof Enemy && e.isAlive() && e.distanceTo(p) < MOB_RADIUS) return "potwór w pobliżu: " + e.getName().getString();
        }
        return null;
    }

    private static void walk(Minecraft mc, LocalPlayer p, Planner.Pos feet) {
        Planner.Pos next = path.get(0);
        double dx = next.x() + 0.5 - p.getX(), dz = next.z() + 0.5 - p.getZ();
        if (dx * dx + dz * dz < 0.06 && feet.y() == next.y()) {
            path.remove(0);
            idleTicks = 0;
            return;
        }
        if (!Planner.standable(grid(), next) || Math.abs(next.y() - feet.y()) > 1) { target = null; return; }
        p.setYRot((float) Math.toDegrees(Math.atan2(-dx, dz)));
        p.setXRot(20.0f);
        mc.options.keyUp.setDown(true);
        if (next.y() > p.getY() + 0.6) mc.options.keyJump.setDown(true);
    }

    private static void mine(Minecraft mc, LocalPlayer p, Planner.Pos feet) {
        BlockPos t = pos(target);
        Vec3 eye = p.getEyePosition();
        double dx = t.getX() + 0.5 - eye.x, dy = t.getY() + 0.5 - eye.y, dz = t.getZ() + 0.5 - eye.z;
        p.setYRot((float) Math.toDegrees(Math.atan2(-dx, dz)));
        p.setXRot((float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))));

        HitResult hit = p.pick(p.blockInteractionRange(), 1.0f, false);
        if (!(hit instanceof BlockHitResult bhr) || hit.getType() != HitResult.Type.BLOCK) return;
        BlockPos h = bhr.getBlockPos();
        // Nigdy nie kopiemy poza obszarem ani bloków, które nie przeszły kontroli.
        if (!inArea(h) || !mineable(p, h) || !safeUnderBody(p, h)) return;
        if (!selectTool(p, level.getBlockState(h))) return;
        mc.options.keyAttack.setDown(true);
        failures = 0;
    }

    /** Sprawdza wszystkie kolumny, na których stoi hitbox postaci. */
    private static boolean safeUnderBody(LocalPlayer p, BlockPos h) {
        if (h.getY() >= BlockPos.containing(p.getX(), p.getY() + 0.5, p.getZ()).getY()) return true;
        double half = 0.31;
        boolean under = h.getX() + 1 > p.getX() - half && h.getX() < p.getX() + half
                && h.getZ() + 1 > p.getZ() - half && h.getZ() < p.getZ() + half;
        if (!under) return true;
        return h.getY() >= p.getY() - 1.6 && grid().ground(pp(h.below()));
    }

    private static boolean inArea(BlockPos b) {
        return b.getX() >= min.getX() && b.getX() <= max.getX() && b.getY() >= min.getY() && b.getY() <= max.getY()
                && b.getZ() >= min.getZ() && b.getZ() <= max.getZ();
    }

    private static Set<Planner.Pos> work(LocalPlayer p) {
        Set<Planner.Pos> out = new HashSet<>();
        for (BlockPos b : BlockPos.betweenClosed(min, max)) {
            Planner.Pos q = pp(b);
            if (!skipped.contains(q) && mineable(p, b.immutable())) out.add(q);
        }
        return out;
    }

    /** Czy blok wolno i da się bezpiecznie wykopać. */
    private static boolean mineable(LocalPlayer p, BlockPos b) {
        BlockState s = level.getBlockState(b);
        if (s.isAir() || !s.getFluidState().isEmpty()) return false;
        if (s.hasBlockEntity()) return false;                 // skrzynie, piece, spawnery...
        if (s.getDestroySpeed(level, b) < 0) return false;    // bedrock itp.
        for (Direction d : Direction.values()) {
            if (!level.getBlockState(b.relative(d)).getFluidState().isEmpty()) return false; // woda/lawa obok
        }
        if (level.getBlockState(b.above()).getBlock() instanceof FallingBlock) return false;
        return !s.requiresCorrectToolForDrops() || bestSlot(p, s, true) >= 0;
    }

    private static int bestSlot(LocalPlayer p, BlockState s, boolean mustDrop) {
        Inventory inv = p.getInventory();
        int best = -1;
        float speed = -1;
        for (int i = 0; i < 9; i++) {
            ItemStack item = inv.getItem(i);
            if (item.isDamageableItem() && item.getMaxDamage() - item.getDamageValue() < MIN_DURABILITY) continue;
            if (mustDrop && !item.isCorrectToolForDrops(s)) continue;
            float v = item.getDestroySpeed(s);
            // przy równej szybkości wolimy przedmiot, który się nie zużywa
            if (!item.isDamageableItem()) v += 0.001f;
            if (v > speed) { speed = v; best = i; }
        }
        return best;
    }

    private static boolean selectTool(LocalPlayer p, BlockState s) {
        int slot = bestSlot(p, s, s.requiresCorrectToolForDrops());
        if (slot < 0) { stop("narzędzia w pasku są prawie zniszczone"); return false; }
        p.getInventory().setSelectedSlot(slot);
        return true;
    }

    private static boolean hazard(BlockState s) {
        Block b = s.getBlock();
        return b == Blocks.LAVA || b == Blocks.FIRE || b == Blocks.SOUL_FIRE || b == Blocks.MAGMA_BLOCK
                || b == Blocks.CACTUS || b == Blocks.CAMPFIRE || b == Blocks.SOUL_CAMPFIRE
                || b == Blocks.POWDER_SNOW || b == Blocks.SWEET_BERRY_BUSH || b == Blocks.WITHER_ROSE
                || b == Blocks.COBWEB || b == Blocks.POINTED_DRIPSTONE;
    }

    private static Planner.Grid grid() {
        return new Planner.Grid() {
            public boolean passable(Planner.Pos q) {
                BlockPos b = pos(q);
                BlockState s = level.getBlockState(b);
                return !hazard(s) && s.getFluidState().isEmpty() && s.getCollisionShape(level, b).isEmpty();
            }
            public boolean ground(Planner.Pos q) {
                BlockPos b = pos(q);
                BlockState s = level.getBlockState(b);
                return !hazard(s) && s.getFluidState().isEmpty() && !s.getCollisionShape(level, b).isEmpty();
            }
            public boolean opaque(Planner.Pos q) {
                BlockPos b = pos(q);
                return !level.getBlockState(b).getShape(level, b).isEmpty();
            }
        };
    }

    private static BlockPos pos(Planner.Pos q) { return new BlockPos(q.x(), q.y(), q.z()); }
    private static Planner.Pos pp(BlockPos b) { return new Planner.Pos(b.getX(), b.getY(), b.getZ()); }

    private Bot() {}
}
