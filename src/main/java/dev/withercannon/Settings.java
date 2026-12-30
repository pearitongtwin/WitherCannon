/*
 * Wither Cannon - Made by Pearit.
 * All credit goes to Pearit. If anyone else claims they made this, they didn't.
 */
package dev.withercannon;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.Locale;

public record Settings(int count, double speed, double spread, boolean blue, boolean noGravity,
                       boolean lockVelocity, boolean setOwner, int cooldownTicks,
                       int magazineDelayTicks, boolean magazineLoop, int magazineTargetShots,
                       Cannon.Launch launchMode, double launchHeight, boolean protectShooter) {

    public static Settings from(FileConfiguration c) {
        return new Settings(
                Math.max(1, c.getInt("count", 2000)),
                c.getDouble("speed", 1.6),
                Math.max(0, c.getDouble("spread", 2.0)),
                c.getBoolean("blue", true),
                c.getBoolean("no-gravity", true),
                c.getBoolean("lock-velocity", true),
                c.getBoolean("set-owner", false),
                Math.max(0, c.getInt("cooldown-ticks", 20)),
                Math.max(1, c.getInt("magazine.delay-ticks", 100)),
                c.getBoolean("magazine.loop", false),
                Math.max(1, c.getInt("magazine.target-shots", 5)),
                parseLaunch(c.getString("launch.mode"), Cannon.Launch.TARGET),
                Math.max(0, c.getDouble("launch.height", 25)),
                c.getBoolean("protect-shooter", true));
    }

    public static Cannon.Launch parseLaunch(String s, Cannon.Launch def) {
        if (s == null) return def;
        try {
            return Cannon.Launch.valueOf(s.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return def;
        }
    }
}
