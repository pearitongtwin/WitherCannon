/*
 * Wither Cannon - Made by Pearit.
 * All credit goes to Pearit. If anyone else claims they made this, they didn't.
 */
package dev.withercannon;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.WitherSkull;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public final class Cannon {

    public enum Launch { FEET, TARGET, ABOVE }

    private record Shot(WitherSkull skull, Vector velocity) {}

    private final WitherCannonPlugin plugin;
    private final List<Shot> live = new ArrayList<>();
    private final Map<UUID, UUID> shooters = new HashMap<>();
    private BukkitTask task;

    public Cannon(WitherCannonPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public void stop() {
        if (task != null) task.cancel();
        live.clear();
        shooters.clear();
    }

    public int liveCount() {
        return live.size();
    }

    public UUID shooterOf(WitherSkull skull) {
        return shooters.get(skull.getUniqueId());
    }

    private void tick() {
        Iterator<Shot> it = live.iterator();
        while (it.hasNext()) {
            Shot s = it.next();
            if (!s.skull().isValid()) {
                shooters.remove(s.skull().getUniqueId());
                it.remove();
            } else if (plugin.settings().lockVelocity()) {
                s.skull().setVelocity(s.velocity());
            }
        }
    }

    public Location origin(Player player, Launch mode, double height) {
        Location feet = player.getLocation();
        switch (mode) {
            case FEET:
                return feet;
            case ABOVE:
                return feet.clone().add(0, height, 0);
            default:
                RayTraceResult hit = player.rayTraceBlocks(256, FluidCollisionMode.NEVER);
                if (hit == null) return null;
                Vector at = hit.getHitPosition();
                return new Location(player.getWorld(), at.getX(), at.getY() + height, at.getZ(), feet.getYaw(), feet.getPitch());
        }
    }

    public void fire(Location origin, int count, Player owner) {
        Settings cfg = plugin.settings();
        World world = origin.getWorld();
        if (world == null) return;
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        for (int i = 0; i < count; i++) {
            double r = cfg.spread() * Math.sqrt(rng.nextDouble());
            double a = rng.nextDouble() * Math.PI * 2;
            Vector vel = new Vector(r * Math.cos(a), -1, r * Math.sin(a)).normalize().multiply(cfg.speed());

            WitherSkull skull = world.spawn(origin, WitherSkull.class, s -> {
                s.setCharged(cfg.blue());
                s.setGravity(!cfg.noGravity());
                s.setVelocity(vel);
                s.setShooter(cfg.setOwner() && owner != null && owner.isOnline() ? owner : null);
                s.addScoreboardTag("made_by_pearit");
            });
            live.add(new Shot(skull, vel));
            if (owner != null) shooters.put(skull.getUniqueId(), owner.getUniqueId());
        }
    }
}
