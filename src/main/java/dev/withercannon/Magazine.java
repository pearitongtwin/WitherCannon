/*
 * Wither Cannon - Made by Pearit.
 * All credit goes to Pearit. If anyone else claims they made this, they didn't.
 */
package dev.withercannon;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.*;

public final class Magazine {

    private static class Run {
        int shot;
        int wait;
    }

    private final WitherCannonPlugin plugin;
    private final File file;
    private final Map<UUID, List<Location>> spots = new HashMap<>();
    private final Map<UUID, Run> running = new HashMap<>();
    private final Set<UUID> magMode = new HashSet<>();
    private final Map<UUID, UUID> targets = new HashMap<>();
    private final Map<UUID, Double> targetHeights = new HashMap<>();
    private BukkitTask task;
    private int ticks;

    public Magazine(WitherCannonPlugin plugin) {
        this.plugin = plugin;
        file = new File(plugin.getDataFolder(), "spots.yml");
    }

    public void start() {
        load();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public void stop() {
        if (task != null) task.cancel();
        running.clear();
        save();
    }

    public boolean isMagazineMode(Player p) {
        return magMode.contains(p.getUniqueId());
    }

    public void setMagazineMode(Player p, boolean on) {
        if (on) magMode.add(p.getUniqueId());
        else magMode.remove(p.getUniqueId());
    }

    public List<Location> spots(UUID id) {
        return spots.computeIfAbsent(id, k -> new ArrayList<>());
    }

    public int addSpot(Player p) {
        List<Location> list = spots(p.getUniqueId());
        list.add(p.getLocation());
        save();
        return list.size();
    }

    public boolean removeLast(Player p) {
        List<Location> list = spots(p.getUniqueId());
        if (list.isEmpty()) return false;
        list.remove(list.size() - 1);
        save();
        return true;
    }

    public boolean removeAt(Player p, int num) {
        List<Location> list = spots(p.getUniqueId());
        if (num < 1 || num > list.size()) return false;
        list.remove(num - 1);
        save();
        return true;
    }

    public void clear(Player p) {
        spots(p.getUniqueId()).clear();
        save();
    }

    public void setTarget(Player shooter, Player target, Double height) {
        targets.put(shooter.getUniqueId(), target.getUniqueId());
        if (height != null) targetHeights.put(shooter.getUniqueId(), height);
        else targetHeights.remove(shooter.getUniqueId());
    }

    public void clearTarget(Player shooter) {
        targets.remove(shooter.getUniqueId());
        targetHeights.remove(shooter.getUniqueId());
    }

    public String targetName(Player shooter) {
        UUID t = targets.get(shooter.getUniqueId());
        if (t == null) return null;
        String name = Bukkit.getOfflinePlayer(t).getName();
        return name != null ? name : t.toString();
    }

    public double targetHeight(Player shooter) {
        return targetHeights.getOrDefault(shooter.getUniqueId(), plugin.settings().launchHeight());
    }

    private int shots(UUID id) {
        int n = spots(id).size();
        if (n == 0 && targets.containsKey(id)) return plugin.settings().magazineTargetShots();
        return n;
    }

    public boolean isRunning(Player p) {
        return running.containsKey(p.getUniqueId());
    }

    public boolean begin(Player p) {
        if (shots(p.getUniqueId()) == 0) return false;
        running.put(p.getUniqueId(), new Run());
        return true;
    }

    public void halt(Player p) {
        running.remove(p.getUniqueId());
    }

    private void tick() {
        Settings cfg = plugin.settings();

        Iterator<Map.Entry<UUID, Run>> it = running.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Run> e = it.next();
            UUID id = e.getKey();
            Run run = e.getValue();
            if (run.wait > 0) {
                run.wait--;
                continue;
            }

            int total = shots(id);
            if (total == 0) {
                it.remove();
                continue;
            }
            if (run.shot >= total) run.shot = 0;

            Player owner = Bukkit.getPlayer(id);
            String num = (run.shot + 1) + "/" + total;
            UUID targetId = targets.get(id);
            if (targetId != null) {
                Player t = Bukkit.getPlayer(targetId);
                if (t != null && !t.isDead()) {
                    double h = targetHeights.getOrDefault(id, cfg.launchHeight());
                    plugin.cannon().fire(t.getLocation().add(0, h, 0), cfg.count(), owner);
                    notify(owner, "Magazine: fired above " + t.getName() + " " + num);
                } else {
                    notify(owner, "Magazine: target isn't online, skipped shot " + num);
                }
            } else {
                plugin.cannon().fire(spots(id).get(run.shot), cfg.count(), owner);
                notify(owner, "Magazine: fired spot " + num);
            }

            run.shot++;
            run.wait = cfg.magazineDelayTicks() - 1;
            if (run.shot >= total && !cfg.magazineLoop()) {
                it.remove();
                notify(owner, "Magazine finished.");
            }
        }

        if (++ticks % 10 != 0) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!isMagazineMode(p) || !plugin.isCannon(p.getInventory().getItemInMainHand())) continue;
            List<Location> list = spots(p.getUniqueId());
            for (int i = 0; i < list.size(); i++) {
                Location l = list.get(i);
                if (l.getWorld() != p.getWorld()) continue;
                Particle particle = i == 0 ? Particle.HAPPY_VILLAGER : Particle.SOUL_FIRE_FLAME;
                p.spawnParticle(particle, l.getX(), l.getY() + 0.2, l.getZ(), 6, 0.15, 0.15, 0.15, 0);
            }
        }
    }

    private void notify(Player p, String text) {
        if (p != null) plugin.actionBar(p, text);
    }

    private void load() {
        spots.clear();
        if (!file.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        for (String key : yml.getKeys(false)) {
            try {
                List<Location> list = new ArrayList<>();
                for (String line : yml.getStringList(key)) {
                    String[] a = line.split(";");
                    World w = Bukkit.getWorld(a[0]);
                    if (w == null) continue;
                    list.add(new Location(w, Double.parseDouble(a[1]), Double.parseDouble(a[2]), Double.parseDouble(a[3]),
                            Float.parseFloat(a[4]), Float.parseFloat(a[5])));
                }
                spots.put(UUID.fromString(key), list);
            } catch (Exception ex) {
                plugin.getLogger().warning("Skipping bad entry in spots.yml: " + key);
            }
        }
    }

    private void save() {
        YamlConfiguration yml = new YamlConfiguration();
        yml.options().setHeader(List.of("Wither Cannon magazine spots - made by Pearit."));
        spots.forEach((id, list) -> {
            if (list.isEmpty()) return;
            List<String> lines = new ArrayList<>();
            for (Location l : list) {
                if (l.getWorld() == null) continue;
                lines.add(l.getWorld().getName() + ";" + l.getX() + ";" + l.getY() + ";" + l.getZ() + ";" + l.getYaw() + ";" + l.getPitch());
            }
            yml.set(id.toString(), lines);
        });
        try {
            yml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Couldn't save spots.yml: " + ex.getMessage());
        }
    }
}
