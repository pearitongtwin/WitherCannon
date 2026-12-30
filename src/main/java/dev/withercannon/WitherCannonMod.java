/*
 * Wither Cannon - Made by Pearit.
 * All credit goes to Pearit. If anyone else claims they made this, they didn't.
 */
package dev.withercannon;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

public final class WitherCannonMod implements ModInitializer {

    public static final Logger LOG = LoggerFactory.getLogger("withercannon");
    private static final String TAG = "withercannon";

    private static CannonConfig cfg;
    private static final Map<UUID, Integer> lastShot = new HashMap<>();
    private static final Map<UUID, Cannon.Launch> launchMode = new HashMap<>();
    private static final Map<UUID, Double> launchHeight = new HashMap<>();

    @Override
    public void onInitialize() {
        LOG.info("Wither Cannon - made by Pearit. All credit goes to Pearit.");
        cfg = CannonConfig.load();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> Magazine.load());
        ServerTickEvents.START_SERVER_TICK.register(server -> {
            Cannon.tick(cfg);
            Magazine.tick(server, cfg);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            Cannon.clear();
            Magazine.reset();
            lastShot.clear();
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, env) -> register(dispatcher));

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!cfg.protectShooter) return true;
            UUID shooter = Cannon.shooterOf(source.getDirectEntity());
            return shooter == null || !shooter.equals(entity.getUUID());
        });

        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            if (!isCannon(player.getItemInHand(hand))) return InteractionResult.PASS;
            if (level.isClientSide()) return InteractionResult.SUCCESS;
            if (!(player instanceof ServerPlayer sp)) return InteractionResult.FAIL;
            if (!Commands.LEVEL_GAMEMASTERS.check(sp.permissions())) return InteractionResult.FAIL;

            if (Magazine.isMagazineMode(sp)) {
                if (sp.isShiftKeyDown()) {
                    int n = Magazine.addSpot(sp);
                    actionBar(sp, String.format("Spot %d set at %.1f %.1f %.1f", n, sp.getX(), sp.getY(), sp.getZ()));
                } else if (Magazine.isRunning(sp)) {
                    Magazine.halt(sp);
                    actionBar(sp, "Magazine stopped.");
                } else if (!Magazine.begin(sp, cfg)) {
                    actionBar(sp, "No spots or target yet - sneak + right-click to set a spot.");
                }
                return InteractionResult.SUCCESS;
            }

            int now = sp.level().getServer().getTickCount();
            Integer last = lastShot.get(sp.getUUID());
            if (last != null && now - last < cfg.cooldownTicks) return InteractionResult.FAIL;
            if (fireFor(sp, cfg.count)) lastShot.put(sp.getUUID(), now);
            else actionBar(sp, "Nothing to aim at - look at a block.");
            return InteractionResult.SUCCESS;
        });
    }

    private static Cannon.Launch launchOf(ServerPlayer p) {
        return launchMode.getOrDefault(p.getUUID(), cfg.launchMode);
    }

    private static double heightOf(ServerPlayer p) {
        return launchHeight.getOrDefault(p.getUUID(), cfg.launchHeight);
    }

    private static String describe(ServerPlayer p) {
        return switch (launchOf(p)) {
            case FEET -> "your feet";
            case TARGET -> heightOf(p) + " blocks above where you look";
            case ABOVE -> heightOf(p) + " blocks above you";
        };
    }

    private static boolean fireFor(ServerPlayer p, int count) {
        Vec3 o = Cannon.origin(p, launchOf(p), heightOf(p));
        if (o == null) return false;
        Cannon.fire(p.level(), o, p.getYRot(), p.getXRot(), count, cfg, p);
        return true;
    }

    private static int setLaunch(CommandContext<CommandSourceStack> ctx, Cannon.Launch m, Double height) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        launchMode.put(p.getUUID(), m);
        if (height != null) launchHeight.put(p.getUUID(), height);
        msg(ctx.getSource(), "Shots now launch from " + describe(p) + ".");
        return 1;
    }

    public static boolean onSwapHands(ServerPlayer p) {
        if (!isCannon(p.getMainHandItem())) return false;
        if (Commands.LEVEL_GAMEMASTERS.check(p.permissions())) {
            boolean on = !Magazine.isMagazineMode(p);
            Magazine.setMagazineMode(p, on);
            String tn = Magazine.targetName(p);
            actionBar(p, on ? "Magazine mode (" + Magazine.spots(p.getUUID()).size() + " spots"
                    + (tn != null ? ", target: " + tn : "") + ")" : "Normal mode");
        }
        p.inventoryMenu.sendAllDataToRemote();
        return true;
    }

    public static void actionBar(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text).withStyle(ChatFormatting.DARK_AQUA), true);
    }

    private static ItemStack cannonItem() {
        ItemStack it = new ItemStack(Items.FISHING_ROD);
        it.set(DataComponents.ITEM_NAME, Component.literal("Wither Cannon"));
        it.setDamageValue(it.getMaxDamage() - 1);
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(TAG, true);
        tag.putString("made_by", "Pearit");
        it.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return it;
    }

    public static boolean isCannon(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().contains(TAG);
    }

    private static void msg(CommandSourceStack src, String text) {
        src.sendSuccess(() -> Component.literal("[WitherCannon by Pearit] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal(text).withStyle(ChatFormatting.GRAY)), false);
    }

    private static int fire(CommandContext<CommandSourceStack> ctx, int n) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        if (!fireFor(p, n)) { msg(ctx.getSource(), "Nothing to aim at - look at a block."); return 0; }
        msg(ctx.getSource(), "Fired " + n + " wither skulls from " + describe(p) + ".");
        return n;
    }

    private static int give(CommandSourceStack src, Collection<ServerPlayer> targets) {
        for (ServerPlayer t : targets) {
            ItemStack it = cannonItem();
            if (!t.getInventory().add(it)) t.drop(it, false);
            msg(src, "Gave a Wither Cannon to " + t.getName().getString() + ".");
        }
        return targets.size();
    }

    private static int listSpots(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        List<Magazine.Spot> spots = Magazine.spots(p.getUUID());
        if (spots.isEmpty()) { msg(ctx.getSource(), "No spots. Hold the rod in magazine mode and sneak + right-click."); return 0; }
        msg(ctx.getSource(), spots.size() + " spot(s), " + (cfg.magazineDelayTicks / 20.0) + "s apart"
                + (cfg.magazineLoop ? ", looping" : "") + ":");
        for (int i = 0; i < spots.size(); i++) {
            Magazine.Spot s = spots.get(i);
            msg(ctx.getSource(), String.format(" %d. %s %.1f %.1f %.1f", i + 1, s.dim().identifier(), s.pos().x, s.pos().y, s.pos().z));
        }
        return spots.size();
    }

    private static int setTarget(CommandContext<CommandSourceStack> ctx, Double height) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        ServerPlayer t = EntityArgument.getPlayer(ctx, "player");
        Magazine.setTarget(p, t, height);
        int spotsN = Magazine.spots(p.getUUID()).size();
        msg(ctx.getSource(), "Target: " + t.getName().getString() + " - every magazine shot now fires "
                + Magazine.targetHeight(p, cfg) + " blocks above them ("
                + (spotsN > 0 ? spotsN + " shots, one per spot" : cfg.magazineTargetShots + " shots") + ").");
        return 1;
    }

    private static void register(CommandDispatcher<CommandSourceStack> d) {
        LiteralCommandNode<CommandSourceStack> root = d.register(Commands.literal("withercannon")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(ctx -> fire(ctx, cfg.count))
                .then(Commands.literal("fire")
                        .executes(ctx -> fire(ctx, cfg.count))
                        .then(Commands.argument("count", IntegerArgumentType.integer(1))
                                .executes(ctx -> fire(ctx, IntegerArgumentType.getInteger(ctx, "count")))))
                .then(Commands.literal("give")
                        .executes(ctx -> give(ctx.getSource(), List.of(ctx.getSource().getPlayerOrException())))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> give(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets")))))
                .then(Commands.literal("launch")
                        .executes(ctx -> { msg(ctx.getSource(), "Launch: " + describe(ctx.getSource().getPlayerOrException())); return 1; })
                        .then(Commands.literal("feet")
                                .executes(ctx -> setLaunch(ctx, Cannon.Launch.FEET, null))
                                .then(Commands.argument("height", DoubleArgumentType.doubleArg(0))
                                        .executes(ctx -> setLaunch(ctx, Cannon.Launch.FEET, DoubleArgumentType.getDouble(ctx, "height")))))
                        .then(Commands.literal("target")
                                .executes(ctx -> setLaunch(ctx, Cannon.Launch.TARGET, null))
                                .then(Commands.argument("height", DoubleArgumentType.doubleArg(0))
                                        .executes(ctx -> setLaunch(ctx, Cannon.Launch.TARGET, DoubleArgumentType.getDouble(ctx, "height")))))
                        .then(Commands.literal("above")
                                .executes(ctx -> setLaunch(ctx, Cannon.Launch.ABOVE, null))
                                .then(Commands.argument("height", DoubleArgumentType.doubleArg(0))
                                        .executes(ctx -> setLaunch(ctx, Cannon.Launch.ABOVE, DoubleArgumentType.getDouble(ctx, "height"))))))
                .then(Commands.literal("mode")
                        .executes(ctx -> { msg(ctx.getSource(), "Mode: " + (Magazine.isMagazineMode(ctx.getSource().getPlayerOrException()) ? "magazine" : "normal")); return 1; })
                        .then(Commands.literal("normal").executes(ctx -> {
                            Magazine.setMagazineMode(ctx.getSource().getPlayerOrException(), false); msg(ctx.getSource(), "Mode set to normal."); return 1; }))
                        .then(Commands.literal("magazine").executes(ctx -> {
                            Magazine.setMagazineMode(ctx.getSource().getPlayerOrException(), true); msg(ctx.getSource(), "Mode set to magazine."); return 1; })))
                .then(Commands.literal("mag")
                        .executes(WitherCannonMod::listSpots)
                        .then(Commands.literal("list").executes(WitherCannonMod::listSpots))
                        .then(Commands.literal("add").executes(ctx -> {
                            msg(ctx.getSource(), "Spot " + Magazine.addSpot(ctx.getSource().getPlayerOrException()) + " set where you're standing."); return 1; }))
                        .then(Commands.literal("undo").executes(ctx -> {
                            msg(ctx.getSource(), Magazine.removeLast(ctx.getSource().getPlayerOrException()) ? "Removed the last spot." : "No spots to remove."); return 1; }))
                        .then(Commands.literal("remove").then(Commands.argument("number", IntegerArgumentType.integer(1)).executes(ctx -> {
                            int n = IntegerArgumentType.getInteger(ctx, "number");
                            msg(ctx.getSource(), Magazine.removeAt(ctx.getSource().getPlayerOrException(), n) ? "Removed spot " + n + "." : "No spot " + n + "."); return 1; })))
                        .then(Commands.literal("clear").executes(ctx -> {
                            Magazine.clear(ctx.getSource().getPlayerOrException()); msg(ctx.getSource(), "All spots cleared."); return 1; }))
                        .then(Commands.literal("start").executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            msg(ctx.getSource(), Magazine.begin(p, cfg) ? "Magazine started (" + Magazine.shots(p.getUUID(), cfg) + " shots)." : "No spots or target yet."); return 1; }))
                        .then(Commands.literal("stop").executes(ctx -> {
                            Magazine.halt(ctx.getSource().getPlayerOrException()); msg(ctx.getSource(), "Magazine stopped."); return 1; }))
                        .then(Commands.literal("delay")
                                .executes(ctx -> { msg(ctx.getSource(), "Delay: " + (cfg.magazineDelayTicks / 20.0) + " seconds"); return 1; })
                                .then(Commands.argument("seconds", DoubleArgumentType.doubleArg(0.05)).executes(ctx -> {
                                    cfg.magazineDelayTicks = Math.max(1, (int) Math.round(DoubleArgumentType.getDouble(ctx, "seconds") * 20)); cfg.save();
                                    msg(ctx.getSource(), "Magazine delay set to " + (cfg.magazineDelayTicks / 20.0) + " seconds."); return 1; })))
                        .then(Commands.literal("target")
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    String tn = Magazine.targetName(p);
                                    msg(ctx.getSource(), tn == null ? "No target. /withercannon mag target <player> [height]"
                                            : "Target: " + tn + " (" + Magazine.targetHeight(p, cfg) + " blocks above them). /withercannon mag target off to clear.");
                                    return 1; })
                                .then(Commands.literal("off").executes(ctx -> {
                                    Magazine.clearTarget(ctx.getSource().getPlayerOrException());
                                    msg(ctx.getSource(), "Target cleared - magazine fires from your spots again."); return 1; }))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> setTarget(ctx, null))
                                        .then(Commands.argument("height", DoubleArgumentType.doubleArg(0))
                                                .executes(ctx -> setTarget(ctx, DoubleArgumentType.getDouble(ctx, "height"))))))
                        .then(Commands.literal("loop")
                                .then(Commands.literal("on").executes(ctx -> {
                                    cfg.magazineLoop = true; cfg.save(); msg(ctx.getSource(), "Magazine loop on - cycles until you stop it."); return 1; }))
                                .then(Commands.literal("off").executes(ctx -> {
                                    cfg.magazineLoop = false; cfg.save(); msg(ctx.getSource(), "Magazine loop off - stops after the last spot."); return 1; }))))
                .then(Commands.literal("count")
                        .executes(ctx -> { msg(ctx.getSource(), "Count: " + cfg.count); return cfg.count; })
                        .then(Commands.argument("n", IntegerArgumentType.integer(1)).executes(ctx -> {
                            cfg.count = IntegerArgumentType.getInteger(ctx, "n"); cfg.save();
                            msg(ctx.getSource(), "Skulls per shot set to " + cfg.count + "."); return 1; })))
                .then(Commands.literal("cooldown")
                        .executes(ctx -> { msg(ctx.getSource(), "Cooldown: " + cfg.cooldownTicks + " ticks"); return 1; })
                        .then(Commands.argument("ticks", IntegerArgumentType.integer(0)).executes(ctx -> {
                            cfg.cooldownTicks = IntegerArgumentType.getInteger(ctx, "ticks"); cfg.save();
                            msg(ctx.getSource(), "Cooldown set to " + cfg.cooldownTicks + " ticks."); return 1; })))
                .then(Commands.literal("credits").executes(ctx -> {
                    msg(ctx.getSource(), "Wither Cannon - made by Pearit. All credit goes to Pearit."); return 1; }))
                .then(Commands.literal("reload").executes(ctx -> {
                    cfg = CannonConfig.load(); msg(ctx.getSource(), "Config reloaded."); return 1; }))
                .then(Commands.literal("status").executes(ctx -> {
                    msg(ctx.getSource(), "Skulls in flight (velocity-locked): " + Cannon.liveCount()); return 1; })));
        d.register(Commands.literal("wcannon").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(ctx -> fire(ctx, cfg.count)).redirect(root));
    }
}
