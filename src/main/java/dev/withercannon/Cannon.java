/*
 * Wither Cannon - Made by Pearit.
 * All credit goes to Pearit. If anyone else claims they made this, they didn't.
 */
package dev.withercannon;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.hurtingprojectile.WitherSkull;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public final class Cannon {

    public enum Launch { FEET, TARGET, ABOVE }

    private record Shot(WitherSkull skull, Vec3 velocity) {}

    private static final List<Shot> live = new ArrayList<>();
    private static final Map<Entity, UUID> shooters = new IdentityHashMap<>();

    private Cannon() {}

    public static int liveCount() {
        return live.size();
    }

    public static UUID shooterOf(Entity e) {
        return e == null ? null : shooters.get(e);
    }

    public static void clear() {
        live.clear();
        shooters.clear();
    }

    public static void tick(CannonConfig cfg) {
        Iterator<Shot> it = live.iterator();
        while (it.hasNext()) {
            Shot s = it.next();
            if (s.skull().isRemoved()) {
                shooters.remove(s.skull());
                it.remove();
            } else if (cfg.lockVelocity) {
                s.skull().setDeltaMovement(s.velocity());
                s.skull().hurtMarked = true;
            }
        }
    }

    public static Vec3 origin(ServerPlayer p, Launch mode, double height) {
        switch (mode) {
            case FEET:
                return p.position();
            case ABOVE:
                return p.position().add(0, height, 0);
            default:
                HitResult hit = p.pick(256, 1, false);
                if (!(hit instanceof BlockHitResult bhr) || hit.getType() != HitResult.Type.BLOCK) return null;
                return bhr.getLocation().add(0, height, 0);
        }
    }

    public static void fire(ServerLevel level, Vec3 pos, float yRot, float xRot, int count, CannonConfig cfg, ServerPlayer owner) {
        RandomSource rng = level.getRandom();

        for (int i = 0; i < count; i++) {
            double r = cfg.spread * Math.sqrt(rng.nextDouble());
            double a = rng.nextDouble() * Math.PI * 2;
            Vec3 vel = new Vec3(r * Math.cos(a), -1, r * Math.sin(a)).normalize().scale(cfg.speed);

            WitherSkull skull = new WitherSkull(EntityType.WITHER_SKULL, level);
            skull.snapTo(pos.x, pos.y, pos.z, yRot, xRot);
            skull.setDangerous(cfg.blue);
            skull.setNoGravity(cfg.noGravity);
            skull.setDeltaMovement(vel);
            if (cfg.setOwner && owner != null && !owner.isRemoved()) skull.setOwner(owner);
            skull.addTag("made_by_pearit");
            level.addFreshEntity(skull);

            live.add(new Shot(skull, vel));
            if (owner != null) shooters.put(skull, owner.getUUID());
        }
    }
}
