package pl.kopacz;

import java.util.*;

/** Czysta logika wyboru bloku i drogi (bez zależności od Minecrafta). */
public final class Planner {
    public record Pos(int x, int y, int z) {
        public Pos add(int dx, int dy, int dz) { return new Pos(x + dx, y + dy, z + dz); }
    }

    public interface Grid {
        /** Można w tym miejscu stać ciałem (bez kolizji, płynów i zagrożeń). */
        boolean passable(Pos p);
        /** Bezpieczne podłoże. */
        boolean ground(Pos p);
        /** Zasłania widok. */
        boolean opaque(Pos p);
    }

    /** path: kolejne pozycje stóp (bez startowej); pusta = kop z miejsca. */
    public record Plan(Pos target, List<Pos> path) {}

    public static final double EYE = 1.62;
    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int MAX_NODES = 4000;

    public static boolean standable(Grid g, Pos p) {
        return g.ground(p.add(0, -1, 0)) && g.passable(p) && g.passable(p.add(0, 1, 0));
    }

    /** Blok pod stopami wolno wykopać tylko, gdy spadek wyniesie 1 kratkę na bezpieczne podłoże. */
    public static boolean safeToDigFrom(Grid g, Pos feet, Pos target) {
        if (target.x() != feet.x() || target.z() != feet.z() || target.y() >= feet.y()) return true;
        return target.y() == feet.y() - 1 && g.ground(target.add(0, -1, 0));
    }

    public static boolean canReach(Grid g, Pos feet, Pos t, Set<Pos> work, double reach) {
        double ex = feet.x() + 0.5, ey = feet.y() + EYE, ez = feet.z() + 0.5;
        double dx = t.x() + 0.5 - ex, dy = t.y() + 0.5 - ey, dz = t.z() + 0.5 - ez;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist > reach || !safeToDigFrom(g, feet, t)) return false;
        int steps = (int) Math.ceil(dist * 10);
        for (int i = 1; i <= steps; i++) {
            double f = (double) i / steps;
            Pos c = new Pos((int) Math.floor(ex + dx * f), (int) Math.floor(ey + dy * f), (int) Math.floor(ez + dz * f));
            if (c.equals(t)) return true;
            // zasłaniający blok z obszaru też można najpierw wykopać
            if (g.opaque(c)) return work.contains(c) && safeToDigFrom(g, feet, c);
        }
        return true;
    }

    /** Najwyższa warstwa ma pierwszeństwo; w niej blok dostępny po najkrótszej drodze. */
    public static Plan plan(Grid g, Pos start, Set<Pos> work, Pos min, Pos max, double reach) {
        if (work.isEmpty()) return null;
        Map<Pos, Pos> parent = new HashMap<>();
        ArrayDeque<Pos> queue = new ArrayDeque<>();
        parent.put(start, null);
        queue.add(start);
        Pos bestTarget = null, bestNode = null;
        int top = work.stream().mapToInt(Pos::y).max().getAsInt();
        while (!queue.isEmpty() && parent.size() < MAX_NODES) {
            Pos n = queue.poll();
            int r = (int) Math.ceil(reach);
            for (int y = Math.min(top, n.y() + r); y >= n.y() - r; y--) {
                if (bestTarget != null && y <= bestTarget.y()) break;
                Pos found = null;
                double best = Double.MAX_VALUE;
                for (int x = n.x() - r; x <= n.x() + r; x++) {
                    for (int z = n.z() - r; z <= n.z() + r; z++) {
                        Pos t = new Pos(x, y, z);
                        if (!work.contains(t)) continue;
                        double d = (x - n.x()) * (x - n.x()) + (z - n.z()) * (z - n.z());
                        if (d < best && canReach(g, n, t, work, reach)) { best = d; found = t; }
                    }
                }
                if (found != null) { bestTarget = found; bestNode = n; break; }
            }
            if (bestTarget != null && bestTarget.y() == top) break;
            for (int[] d : DIRS) {
                for (int dy : new int[]{0, 1, -1}) {
                    Pos m = n.add(d[0], dy, d[1]);
                    if (parent.containsKey(m)) continue;
                    if (m.x() < min.x() - 6 || m.x() > max.x() + 6 || m.z() < min.z() - 6 || m.z() > max.z() + 6) continue;
                    if (!standable(g, m)) continue;
                    if (dy == 1 && !g.passable(n.add(0, 2, 0))) continue;
                    if (dy == -1 && !g.passable(m.add(0, 2, 0))) continue;
                    parent.put(m, n);
                    queue.add(m);
                }
            }
        }
        if (bestTarget == null) return null;
        LinkedList<Pos> path = new LinkedList<>();
        for (Pos p = bestNode; parent.get(p) != null; p = parent.get(p)) path.addFirst(p);
        return new Plan(bestTarget, path);
    }

    private Planner() {}
}
