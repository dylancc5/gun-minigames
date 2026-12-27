package games.gungames.core;

import games.gungames.modes.Gadgets;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.network.PacketDistributor;

/** The only way player state is cleared: used on join, match start, respawn and match end. */
public final class PlayerReset {
    public static void run(ServerPlayer p) {
        p.closeContainer();
        p.getInventory().clearContent();
        p.inventoryMenu.getCraftSlots().clearContent();
        p.serverLevel().getEntities(EntityType.ENDER_PEARL, pearl -> pearl.getOwner() == p).forEach(Entity::discard);
        p.removeAllEffects();
        Twist.clear(p);
        Freeze.clear(p);
        p.setGameMode(GameType.ADVENTURE);
        GameType.ADVENTURE.updatePlayerAbilities(p.getAbilities());
        p.onUpdateAbilities();
        if (Hub.get() != null) Hub.get().follow.stop(p);
        p.setCamera(p);
        p.setForcedPose(null);
        p.stopFallFlying();
        p.setInvulnerable(false);
        p.setInvisible(false);
        p.setGlowingTag(false);
        p.setHealth(p.getMaxHealth());
        p.setAbsorptionAmount(0);
        p.getFoodData().setFoodLevel(20);
        p.clearFire();
        p.setTicksFrozen(0);
        p.setExperienceLevels(0);
        p.setExperiencePoints(0);
        p.setArrowCount(0);
        p.resetFallDistance();
        Gadgets.refillPearls(p);
        PacketDistributor.sendToPlayer(p, Net.ShotHint.CLEAR);
        var board = p.server.getScoreboard();
        if (board.getPlayersTeam(p.getScoreboardName()) != null) board.removePlayerFromTeam(p.getScoreboardName());
    }
}
