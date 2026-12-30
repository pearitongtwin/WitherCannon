/*
 * Wither Cannon - Made by Pearit.
 * All credit goes to Pearit. If anyone else claims they made this, they didn't.
 */
package dev.withercannon;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.entity.WitherSkull;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.stream.Collectors;

public final class WitherCannonPlugin extends JavaPlugin implements TabExecutor, Listener {

    private Settings settings;
    private Cannon cannon;
    private Magazine magazine;
    private NamespacedKey itemKey;
    private final Map<UUID, Long> lastShot = new HashMap<>();
    private final Map<UUID, Cannon.Launch> launchMode = new HashMap<>();
    private final Map<UUID, Double> launchHeight = new HashMap<>();

    @Override
    public void onEnable() {
        getLogger().info("Wither Cannon v" + getPluginMeta().getVersion() + " - made by Pearit. All credit goes to Pearit.");
        saveDefaultConfig();
        if (getConfig().getInt("config-version", 1) < 2) {
            getConfig().set("launch.mode", "target");
            getConfig().set("config-version", 2);
        }
        getConfig().options().copyDefaults(true);
        saveConfig();
        settings = Settings.from(getConfig());
        itemKey = new NamespacedKey(this, "wither_cannon");
        cannon = new Cannon(this);
        cannon.start();
        magazine = new Magazine(this);
        magazine.start();
        Objects.requireNonNull(getCommand("withercannon")).setExecutor(this);
        Objects.requireNonNull(getCommand("withercannon")).setTabCompleter(this);
        getServer().getPluginManager().registerEvents(this, this);
    }

    @Override
    public void onDisable() {
        if (magazine != null) magazine.stop();
        if (cannon != null) cannon.stop();
    }

    public Settings settings() { return settings; }
    public Cannon cannon() { return cannon; }

    private ItemStack cannonItem() {
        ItemStack it = new ItemStack(Material.FISHING_ROD);
        ItemMeta m = it.getItemMeta();
        m.itemName(Component.text("Wither Cannon"));
        if (m instanceof Damageable d) d.setDamage(Material.FISHING_ROD.getMaxDurability() - 1);
        m.getPersistentDataContainer().set(itemKey, PersistentDataType.BYTE, (byte) 1);
        m.getPersistentDataContainer().set(new NamespacedKey(this, "made_by"), PersistentDataType.STRING, "Pearit");
        it.setItemMeta(m);
        return it;
    }

    public boolean isCannon(ItemStack it) {
        return it != null && it.hasItemMeta()
                && it.getItemMeta().getPersistentDataContainer().has(itemKey, PersistentDataType.BYTE);
    }

    public void actionBar(Player p, String text) {
        p.sendActionBar(Component.text(text, NamedTextColor.DARK_AQUA));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!isCannon(e.getItem())) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (!p.hasPermission("withercannon.use")) return;

        if (magazine.isMagazineMode(p)) {
            if (p.isSneaking()) {
                int n = magazine.addSpot(p);
                Location l = p.getLocation();
                actionBar(p, String.format("Spot %d set at %.1f %.1f %.1f", n, l.getX(), l.getY(), l.getZ()));
            } else if (magazine.isRunning(p)) {
                magazine.halt(p);
                actionBar(p, "Magazine stopped.");
            } else if (!magazine.begin(p)) {
                actionBar(p, "No spots or target yet - sneak + right-click to set a spot.");
            }
            return;
        }

        long now = Bukkit.getCurrentTick();
        Long last = lastShot.get(p.getUniqueId());
        if (last != null && now - last < settings.cooldownTicks()) return;
        if (fireFor(p, settings.count())) lastShot.put(p.getUniqueId(), now);
        else actionBar(p, "Nothing to aim at - look at a block.");
    }

    private Cannon.Launch launchOf(Player p) {
        return launchMode.getOrDefault(p.getUniqueId(), settings.launchMode());
    }

    private double heightOf(Player p) {
        return launchHeight.getOrDefault(p.getUniqueId(), settings.launchHeight());
    }

    private String describe(Player p) {
        return switch (launchOf(p)) {
            case FEET -> "your feet";
            case TARGET -> heightOf(p) + " blocks above where you look";
            case ABOVE -> heightOf(p) + " blocks above you";
        };
    }

    private boolean fireFor(Player p, int count) {
        Location origin = cannon.origin(p, launchOf(p), heightOf(p));
        if (origin == null) return false;
        cannon.fire(origin, count, p);
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSkullDamage(EntityDamageByEntityEvent e) {
        if (!settings.protectShooter() || !(e.getDamager() instanceof WitherSkull skull)) return;
        UUID shooter = cannon.shooterOf(skull);
        if (shooter != null && shooter.equals(e.getEntity().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFish(PlayerFishEvent e) {
        if (e.getState() == PlayerFishEvent.State.FISHING && isCannon(e.getPlayer().getInventory().getItemInMainHand())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(PlayerItemDamageEvent e) {
        if (isCannon(e.getItem())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        if (!isCannon(p.getInventory().getItemInMainHand())) return;
        e.setCancelled(true);
        if (!p.hasPermission("withercannon.use")) return;
        boolean on = !magazine.isMagazineMode(p);
        magazine.setMagazineMode(p, on);
        String tn = magazine.targetName(p);
        actionBar(p, on ? "Magazine mode (" + magazine.spots(p.getUniqueId()).size() + " spots"
                + (tn != null ? ", target: " + tn : "") + ")" : "Normal mode");
    }

    @EventHandler
    public void onCommandSend(PlayerCommandSendEvent e) {
        e.getCommands().removeIf(c -> c.startsWith("withercannon:"));
    }

    private void msg(CommandSender s, String text) {
        s.sendMessage(Component.text("[WitherCannon by Pearit] ", NamedTextColor.DARK_AQUA)
                .append(Component.text(text, NamedTextColor.GRAY)));
    }

    private void setAndSave(String path, Object value) {
        getConfig().set(path, value);
        saveConfig();
        settings = Settings.from(getConfig());
    }

    private Integer parseInt(CommandSender s, String v) {
        try { return Integer.parseInt(v); }
        catch (NumberFormatException ex) { msg(s, "Not a number: " + v); return null; }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "fire" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "fire" -> {
                if (!(sender instanceof Player p)) { msg(sender, "Players only."); return true; }
                int n = settings.count();
                if (args.length >= 2) { Integer v = parseInt(sender, args[1]); if (v == null) return true; n = Math.max(1, v); }
                if (fireFor(p, n)) msg(sender, "Fired " + n + " wither skulls from " + describe(p) + ".");
                else msg(sender, "Nothing to aim at - look at a block.");
            }
            case "give" -> {
                Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1])
                        : (sender instanceof Player p ? p : null);
                if (target == null) { msg(sender, "Player not found."); return true; }
                target.getInventory().addItem(cannonItem());
                msg(sender, "Gave a Wither Cannon to " + target.getName() + ".");
            }
            case "mode" -> {
                if (!(sender instanceof Player p)) { msg(sender, "Players only."); return true; }
                if (args.length < 2) { msg(sender, "Mode: " + (magazine.isMagazineMode(p) ? "magazine" : "normal")); return true; }
                boolean on = args[1].equalsIgnoreCase("magazine") || args[1].equalsIgnoreCase("mag");
                magazine.setMagazineMode(p, on);
                msg(sender, "Mode set to " + (on ? "magazine" : "normal") + ".");
            }
            case "launch" -> {
                if (!(sender instanceof Player p)) { msg(sender, "Players only."); return true; }
                if (args.length < 2) { msg(sender, "Launch: " + describe(p) + "  (/withercannon launch <feet|target|above> [height])"); return true; }
                Cannon.Launch m = Settings.parseLaunch(args[1], null);
                if (m == null) { msg(sender, "Use feet, target or above."); return true; }
                launchMode.put(p.getUniqueId(), m);
                if (args.length >= 3) {
                    try { launchHeight.put(p.getUniqueId(), Math.max(0, Double.parseDouble(args[2]))); }
                    catch (NumberFormatException ex) { msg(sender, "Not a number: " + args[2]); return true; }
                }
                msg(sender, "Shots now launch from " + describe(p) + ".");
            }
            case "mag", "magazine" -> {
                if (!(sender instanceof Player p)) { msg(sender, "Players only."); return true; }
                return magazineCommand(p, args);
            }
            case "count" -> {
                if (args.length < 2) { msg(sender, "Count: " + settings.count()); return true; }
                Integer v = parseInt(sender, args[1]); if (v == null) return true;
                setAndSave("count", Math.max(1, v));
                msg(sender, "Skulls per shot set to " + settings.count() + ".");
            }
            case "cooldown" -> {
                if (args.length < 2) { msg(sender, "Cooldown: " + settings.cooldownTicks() + " ticks"); return true; }
                Integer v = parseInt(sender, args[1]); if (v == null) return true;
                setAndSave("cooldown-ticks", Math.max(0, v));
                msg(sender, "Cooldown set to " + settings.cooldownTicks() + " ticks.");
            }
            case "credits", "about" -> msg(sender, "Wither Cannon v" + getPluginMeta().getVersion() + " - made by Pearit. All credit goes to Pearit.");
            case "reload" -> {
                reloadConfig();
                settings = Settings.from(getConfig());
                msg(sender, "Config reloaded.");
            }
            case "status" -> msg(sender, "Skulls in flight (velocity-locked): " + cannon.liveCount());
            default -> msg(sender, "/withercannon <fire [count]|give [player]|launch <feet|target|above> [height]|mode <normal|magazine>|mag ...|count <n>|cooldown <ticks>|reload|status|credits>  - made by Pearit");
        }
        return true;
    }

    private boolean magazineCommand(Player p, String[] args) {
        String op = args.length < 2 ? "list" : args[1].toLowerCase(Locale.ROOT);
        List<Location> spots = magazine.spots(p.getUniqueId());
        switch (op) {
            case "add" -> msg(p, "Spot " + magazine.addSpot(p) + " set where you're standing.");
            case "undo" -> msg(p, magazine.removeLast(p) ? "Removed the last spot." : "No spots to remove.");
            case "remove" -> {
                if (args.length < 3) { msg(p, "/withercannon mag remove <number>"); return true; }
                Integer v = parseInt(p, args[2]); if (v == null) return true;
                msg(p, magazine.removeAt(p, v) ? "Removed spot " + v + "." : "No spot " + v + ".");
            }
            case "clear" -> { magazine.clear(p); msg(p, "All spots cleared."); }
            case "list" -> {
                if (spots.isEmpty()) { msg(p, "No spots. Hold the rod in magazine mode and sneak + right-click."); return true; }
                msg(p, spots.size() + " spot(s), " + (settings.magazineDelayTicks() / 20.0) + "s apart"
                        + (settings.magazineLoop() ? ", looping" : "") + ":");
                for (int i = 0; i < spots.size(); i++) {
                    Location l = spots.get(i);
                    msg(p, String.format(" %d. %s %.1f %.1f %.1f", i + 1,
                            l.getWorld() == null ? "?" : l.getWorld().getName(), l.getX(), l.getY(), l.getZ()));
                }
            }
            case "start" -> {
                if (!magazine.begin(p)) msg(p, "No spots or target yet.");
                else msg(p, "Magazine started (" + spots.size() + " spots).");
            }
            case "stop" -> { magazine.halt(p); msg(p, "Magazine stopped."); }
            case "delay" -> {
                if (args.length < 3) { msg(p, "Delay: " + (settings.magazineDelayTicks() / 20.0) + " seconds"); return true; }
                double sec;
                try { sec = Double.parseDouble(args[2]); } catch (NumberFormatException ex) { msg(p, "Not a number: " + args[2]); return true; }
                setAndSave("magazine.delay-ticks", Math.max(1, (int) Math.round(sec * 20)));
                msg(p, "Magazine delay set to " + (settings.magazineDelayTicks() / 20.0) + " seconds.");
            }
            case "target" -> {
                if (args.length < 3) {
                    String tn = magazine.targetName(p);
                    msg(p, tn == null ? "No target. /withercannon mag target <player> [height]"
                            : "Target: " + tn + " (" + magazine.targetHeight(p) + " blocks above them). /withercannon mag target off to clear.");
                    return true;
                }
                if (args[2].equalsIgnoreCase("off") || args[2].equalsIgnoreCase("clear")) {
                    magazine.clearTarget(p);
                    msg(p, "Target cleared - magazine fires from your spots again.");
                    return true;
                }
                Player t = Bukkit.getPlayerExact(args[2]);
                if (t == null) { msg(p, "Player not found (must be online): " + args[2]); return true; }
                Double h = null;
                if (args.length >= 4) {
                    try { h = Math.max(0, Double.parseDouble(args[3])); }
                    catch (NumberFormatException ex) { msg(p, "Not a number: " + args[3]); return true; }
                }
                magazine.setTarget(p, t, h);
                int spotsN = spots.size();
                msg(p, "Target: " + t.getName() + " - every magazine shot now fires " + magazine.targetHeight(p)
                        + " blocks above them (" + (spotsN > 0 ? spotsN + " shots, one per spot" : settings.magazineTargetShots() + " shots") + ").");
            }
            case "loop" -> {
                boolean on = args.length >= 3 ? (args[2].equalsIgnoreCase("on") || args[2].equalsIgnoreCase("true"))
                        : !settings.magazineLoop();
                setAndSave("magazine.loop", on);
                msg(p, "Magazine loop " + (on ? "on - cycles until you stop it." : "off - stops after the last spot."));
            }
            default -> msg(p, "/withercannon mag <add|undo|remove <n>|clear|list|start|stop|delay <seconds>|loop <on|off>|target <player|off> [height]>");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return filter(List.of("fire", "give", "launch", "mode", "mag", "count", "cooldown", "reload", "status", "credits"), args[0]);
        String first = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2) {
            switch (first) {
                case "mode": return filter(List.of("normal", "magazine"), args[1]);
                case "launch": return filter(List.of("feet", "target", "above"), args[1]);
                case "mag": case "magazine": return filter(List.of("add", "undo", "remove", "clear", "list", "start", "stop", "delay", "loop", "target"), args[1]);
                case "give": return filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[1]);
                case "fire": case "count": return filter(List.of("2000", "500", "100"), args[1]);
                default: return List.of();
            }
        }
        if (args.length == 4 && (first.equals("mag") || first.equals("magazine")) && args[1].equalsIgnoreCase("target"))
            return filter(List.of("25", "15", "40"), args[3]);
        if (args.length == 3 && first.equals("launch")) return filter(List.of("25", "15", "40"), args[2]);
        if (args.length == 3 && (first.equals("mag") || first.equals("magazine"))) {
            switch (args[1].toLowerCase(Locale.ROOT)) {
                case "delay": return filter(List.of("5", "3", "10"), args[2]);
                case "loop": return filter(List.of("on", "off"), args[2]);
                case "target": {
                    List<String> opts = new ArrayList<>(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList());
                    opts.add("off");
                    return filter(opts, args[2]);
                }
                default: return List.of();
            }
        }
        return List.of();
    }

    private static List<String> filter(List<String> opts, String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        return opts.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(p)).collect(Collectors.toList());
    }
}
