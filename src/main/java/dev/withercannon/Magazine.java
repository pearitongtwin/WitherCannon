/*
 * Wither Cannon - Made by Pearit.
 * All credit goes to Pearit. If anyone else claims they made this, they didn't.
 */
package dev.withercannon;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.io.BufferedWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class Magazine {

    public record Spot(ResourceKey<Level> dim, Vec3 pos, float yRot, float xRot) {}

    private static class Run {
        int shot;
        int wait;
    }

    private static final Map<UUID, List<Spot>> spots = new HashMap<>();
    private static final Map<UUID, Run> running = new HashMap<>();
    private static final Set<UUID> magMode = new HashSet<>();
    private static final Map<UUID, UUID> targets = new HashMap<>();
    private static final Map<UUID, String> targetNames = new HashMap<>();
    private static final Map<UUID, Double> targetHeights = new HashMap<>();
    private static int ticks;

    private Magazine() {}

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("withercannon-spots.txt");
    }

    public static boolean isMagazineMode(ServerPlayer p) {
        return magMode.contains(p.getUUID());
    }

    public static void setMagazineMode(ServerPlayer p, boolean on) {
        if (on) magMode.add(p.getUUID());
        else magMode.remove(p.getUUID());
    }

    public static List<Spot> spots(UUID id) {
        return spots.computeIfAbsent(id, k -> new ArrayList<>());
    }

    public static int addSpot(ServerPlayer p) {
        List<Spot> list = spots(p.getUUID());
        list.add(new Spot(p.level().dimension(), p.position(), p.getYRot(), p.getXRot()));
        save();
        return list.size();
    }

    public static boolean removeLast(ServerPlayer p) {
        List<Spot> list = spots(p.getUUID());
        if (list.isEmpty()) return false;
        list.remove(list.size() - 1);
        save();
        return true;
    }

    public static boolean removeAt(ServerPlayer p, int num) {
        List<Spot> list = spots(p.getUUID());
        if (num < 1 || num > list.size()) return false;
        list.remove(num - 1);
        save();
        return true;
    }

    public static void clear(ServerPlayer p) {
        spots(p.getUUID()).clear();
        save();
    }

    public static void setTarget(ServerPlayer shooter, ServerPlayer target, Double height) {
        targets.put(shooter.getUUID(), target.getUUID());
        targetNames.put(shooter.getUUID(), target.getName().getString());
        if (height != null) targetHeights.put(shooter.getUUID(), height);
        else targetHeights.remove(shooter.getUUID());
    }

    public static void clearTarget(ServerPlayer shooter) {
        targets.remove(shooter.getUUID());
        targetNames.remove(shooter.getUUID());
        targetHeights.remove(shooter.getUUID());
    }

    public static String targetName(ServerPlayer shooter) {
        return targetNames.get(shooter.getUUID());
    }

    public static double targetHeight(ServerPlayer shooter, CannonConfig cfg) {
        return targetHeights.getOrDefault(shooter.getUUID(), cfg.launchHeight);
    }

    public static int shots(UUID id, CannonConfig cfg) {
        int n = spots(id).size();
        if (n == 0 && targets.containsKey(id)) return cfg.magazineTargetShots;
        return n;
    }

    public static boolean isRunning(ServerPlayer p) {
        return running.containsKey(p.getUUID());
    }

    public static boolean begin(ServerPlayer p, CannonConfig cfg) {
        if (shots(p.getUUID(), cfg) == 0) return false;
        running.put(p.getUUID(), new Run());
        return true;
    }

    public static void halt(ServerPlayer p) {
        running.remove(p.getUUID());
    }

    public static void reset() {
        running.clear();
        magMode.clear();
        targets.clear();
        targetNames.clear();
        targetHeights.clear();
    }

    public static void tick(MinecraftServer server, CannonConfig cfg) {
        Iterator<Map.Entry<UUID, Run>> it = running.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Run> e = it.next();
            UUID id = e.getKey();
            Run run = e.getValue();
            if (run.wait > 0) {
                run.wait--;
                continue;
            }

            int total = shots(id, cfg);
            if (total == 0) {
                it.remove();
                continue;
            }
            if (run.shot >= total) run.shot = 0;

            ServerPlayer owner = server.getPlayerList().getPlayer(id);
            String num = (run.shot + 1) + "/" + total;
            UUID targetId = targets.get(id);
            if (targetId != null) {
                ServerPlayer t = server.getPlayerList().getPlayer(targetId);
                if (t != null && t.isAlive()) {
                    double h = targetHeights.getOrDefault(id, cfg.launchHeight);
                    Cannon.fire(t.level(), t.position().add(0, h, 0), t.getYRot(), 90, cfg.count, cfg, owner);
                    notify(owner, "Magazine: fired above " + t.getName().getString() + " " + num);
                } else {
                    notify(owner, "Magazine: target isn't online, skipped shot " + num);
                }
            } else {
                Spot s = spots(id).get(run.shot);
                ServerLevel level = server.getLevel(s.dim());
                if (level != null) Cannon.fire(level, s.pos(), s.yRot(), s.xRot(), cfg.count, cfg, owner);
                notify(owner, "Magazine: fired spot " + num);
            }

            run.shot++;
            run.wait = cfg.magazineDelayTicks - 1;
            if (run.shot >= total && !cfg.magazineLoop) {
                it.remove();
                notify(owner, "Magazine finished.");
            }
        }

        if (++ticks % 10 != 0) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!isMagazineMode(p) || !WitherCannonMod.isCannon(p.getMainHandItem())) continue;
            List<Spot> list = spots(p.getUUID());
            ServerLevel level = p.level();
            for (int i = 0; i < list.size(); i++) {
                Spot s = list.get(i);
                if (!s.dim().equals(level.dimension())) continue;
                level.sendParticles(p, i == 0 ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.SOUL_FIRE_FLAME,
                        true, true, s.pos().x, s.pos().y + 0.2, s.pos().z, 6, 0.15, 0.15, 0.15, 0);
            }
        }
    }

    private static void notify(ServerPlayer p, String text) {
        if (p != null) WitherCannonMod.actionBar(p, text);
    }

    public static void load() {
        spots.clear();
        if (!Files.exists(file())) return;
        try {
            for (String line : Files.readAllLines(file())) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] a = line.trim().split("\\|");
                try {
                    UUID id = UUID.fromString(a[0]);
                    ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, Identifier.parse(a[1]));
                    Vec3 pos = new Vec3(Double.parseDouble(a[2]), Double.parseDouble(a[3]), Double.parseDouble(a[4]));
                    spots(id).add(new Spot(dim, pos, Float.parseFloat(a[5]), Float.parseFloat(a[6])));
                } catch (Exception ex) {
                    WitherCannonMod.LOG.warn("Skipping bad line in withercannon-spots.txt: {}", line);
                }
            }
        } catch (Exception e) {
            WitherCannonMod.LOG.warn("Couldn't read withercannon-spots.txt: {}", e.toString());
        }
    }

    private static void save() {
        try (BufferedWriter w = Files.newBufferedWriter(file())) {
            w.write("# Wither Cannon magazine spots - made by Pearit.\n# uuid|dimension|x|y|z|yaw|pitch\n");
            for (Map.Entry<UUID, List<Spot>> e : spots.entrySet()) {
                for (Spot s : e.getValue()) {
                    w.write(e.getKey() + "|" + s.dim().identifier() + "|" + s.pos().x + "|" + s.pos().y + "|" + s.pos().z
                            + "|" + s.yRot() + "|" + s.xRot() + "\n");
                }
            }
        } catch (Exception e) {
            WitherCannonMod.LOG.warn("Couldn't save withercannon-spots.txt: {}", e.toString());
        }
    }
}
