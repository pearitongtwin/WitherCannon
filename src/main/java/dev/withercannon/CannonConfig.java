/*
 * Wither Cannon - Made by Pearit.
 * All credit goes to Pearit. If anyone else claims they made this, they didn't.
 */
package dev.withercannon;

import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

public final class CannonConfig {

    public int count = 2000;
    public double speed = 1.6;
    public double spread = 2.0;
    public boolean blue = true;
    public boolean noGravity = true;
    public boolean lockVelocity = true;
    public boolean setOwner = false;
    public int cooldownTicks = 20;
    public int magazineDelayTicks = 100;
    public boolean magazineLoop = false;
    public int magazineTargetShots = 5;
    public Cannon.Launch launchMode = Cannon.Launch.TARGET;
    public double launchHeight = 25;
    public boolean protectShooter = true;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("withercannon.properties");
    }

    public static Cannon.Launch parseLaunch(String s, Cannon.Launch def) {
        if (s == null) return def;
        try {
            return Cannon.Launch.valueOf(s.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return def;
        }
    }

    public static CannonConfig load() {
        CannonConfig c = new CannonConfig();
        if (Files.exists(file())) {
            Properties p = new Properties();
            try (Reader r = Files.newBufferedReader(file())) {
                p.load(r);
                c.count = Math.max(1, getInt(p, "count", c.count));
                c.speed = getDouble(p, "speed", c.speed);
                c.spread = Math.max(0, getDouble(p, "spread", c.spread));
                c.blue = getBool(p, "blue", c.blue);
                c.noGravity = getBool(p, "no-gravity", c.noGravity);
                c.lockVelocity = getBool(p, "lock-velocity", c.lockVelocity);
                c.setOwner = getBool(p, "set-owner", c.setOwner);
                c.cooldownTicks = Math.max(0, getInt(p, "cooldown-ticks", c.cooldownTicks));
                c.magazineDelayTicks = Math.max(1, getInt(p, "magazine-delay-ticks", c.magazineDelayTicks));
                c.magazineLoop = getBool(p, "magazine-loop", c.magazineLoop);
                c.magazineTargetShots = Math.max(1, getInt(p, "magazine-target-shots", c.magazineTargetShots));
                if (p.getProperty("config-version") != null) {
                    c.launchMode = parseLaunch(p.getProperty("launch-mode"), Cannon.Launch.TARGET);
                }
                c.launchHeight = Math.max(0, getDouble(p, "launch-height", c.launchHeight));
                c.protectShooter = getBool(p, "protect-shooter", c.protectShooter);
            } catch (Exception e) {
                WitherCannonMod.LOG.warn("Bad withercannon.properties, using defaults: {}", e.toString());
            }
        }
        c.save();
        return c;
    }

    private static int getInt(Properties p, String key, int def) {
        String v = p.getProperty(key);
        return v == null ? def : Integer.parseInt(v.trim());
    }

    private static double getDouble(Properties p, String key, double def) {
        String v = p.getProperty(key);
        return v == null ? def : Double.parseDouble(v.trim());
    }

    private static boolean getBool(Properties p, String key, boolean def) {
        String v = p.getProperty(key);
        return v == null ? def : Boolean.parseBoolean(v.trim());
    }

    public void save() {
        String text = """
                # Wither Cannon - Made by Pearit. All credit goes to Pearit.
                # defaults match the "Wither Cannon Fail #9" recording

                # skulls per shot (2000 lagged the server in the recording)
                count=%d
                # blocks per tick
                speed=%s
                # how wide the skulls spread out
                spread=%s
                blue=%s
                no-gravity=%s
                # keep skulls flying straight at full speed
                lock-velocity=%s
                # set the player as the skulls' owner
                set-owner=%s
                # ticks between shots (20 = 1 second)
                cooldown-ticks=%d

                # ticks between magazine shots (100 = 5 seconds)
                magazine-delay-ticks=%d
                # start over at spot 1 after the last one
                magazine-loop=%s
                # shots fired when you set a target but no spots
                magazine-target-shots=%d

                # where shots come from: target (above where you look), feet, or above (above you)
                launch-mode=%s
                launch-height=%s

                # your own skulls don't hurt you
                protect-shooter=%s

                # don't touch
                config-version=2
                """.formatted(count, speed, spread, blue, noGravity, lockVelocity, setOwner, cooldownTicks,
                magazineDelayTicks, magazineLoop, magazineTargetShots,
                launchMode.name().toLowerCase(Locale.ROOT), launchHeight, protectShooter);
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), text);
        } catch (Exception e) {
            WitherCannonMod.LOG.warn("Couldn't save withercannon.properties: {}", e.toString());
        }
    }
}
