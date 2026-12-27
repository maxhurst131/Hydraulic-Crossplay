package qa;

import net.blay09.mods.waystones.block.entity.WaystoneBlockEntity;
import net.blay09.mods.waystones.config.WaystonesConfig;
import net.blay09.mods.waystones.core.PlayerWaystoneManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.geysermc.hydraulic.block.WaystoneViews;

import static qa.Fixture.*;

final class JourneyChecks {
    private JourneyChecks() {}

    static void activation() throws Exception {
        var owner = player;
        var first = session;
        var mode = WaystonesConfig.getActive().inventoryButton;
        var previous = mode.inventoryButton;
        var base = (WaystoneBlockEntity) home;
        try {
            createPlayer(level.getServer());
            check(!player.getUUID().equals(owner.getUUID()), "two distinct server players");
            session = interactionSession();
            check(session.protocolVersion() == first.protocolVersion(), "visitor uses the selected protocol");
            connection = session;
            session.watchHome();
            check(!WaystoneViews.isActive(player, base) && WaystoneViews.isActive(owner, base), "independent activation before use");
            check(session.runeUpdates().isEmpty(), "unactivated player has no bright update");
            useBlock(HOME);
            check(WaystoneViews.isActive(player, base) && WaystoneViews.isActive(owner, base), "activation by a second user");
            session.runeChanged(HOME, true);
            session = interactionSession();
            check(session.protocolVersion() == first.protocolVersion(), "replacement uses the selected protocol");
            connection = session;
            session.trackedRunes();
            mode.inventoryButton = "any";
            int opened = level.getServer().getCommands().getDispatcher().execute("hydraulic waystones", player.createCommandSourceStack());
            tickMenu();
            check(opened == 1 && form != null, "visitor list");
            click("Harbour");
            click("Forget for me");
            click("Forget destination");
            check(!WaystoneViews.isActive(player, base) && WaystoneViews.isActive(owner, base), "personal removal leaves owner active");
            session.runeChanged(HOME, false);
            if (form != null) click("Close");
            closed();
        } finally {
            mode.inventoryButton = previous;
            if (player != owner && player.containerMenu != player.inventoryMenu) player.closeContainer();
            player = owner;
            connection = first;
            session = first;
            reset();
        }
        // The stone's public 'seen' flag may have changed. Only the owner's local view remains bright.
        session.runeUpdates();
        check(PlayerWaystoneManager.isWaystoneActivated(owner, base.getWaystone()) && base.getWaystone().isOwner(owner), "owner retained");
        log("Waystone activation · independent players, visitor activation, fresh Geyser session and personal forget");
    }

    static void dimensions() throws Exception {
        reset();
        var primaryLevel = level;
        var nether = primaryLevel.getServer().getLevel(Level.NETHER);
        check(nether != null, "Nether available");
        var destination = new BlockPos(7, 72, 7);
        try {
            level = nether;
            prepare(destination);
            var other = stone(destination, "Basalt");
            level = primaryLevel;
            check(other.getWaystone().getDimension() == Level.NETHER, "destination registered in Nether");
            useBlock(HOME);
            click("Basalt");
            check(json().get("content").getAsString().contains("27 XP"), "cross-dimension cost");
            int before = WaystoneChecks.points();
            click("Travel");
            closed();
            check(player.level() == nether && player.blockPosition().distSqr(destination) < 25, "travelled to Nether");
            check(before - WaystoneChecks.points() == 27, "charged interdimensional cost");
            level = nether;
            useBlock(destination);
            click("Landing");
            click("Travel");
            closed();
            check(player.level() == primaryLevel && player.blockPosition().distSqr(HOME) < 25, "returned to overworld");
            check(before - WaystoneChecks.points() == 54, "charged exactly for both trips");
            log("Waystones · Overworld to Nether and back via forms, 27 XP charged each way");
        } finally {
            level = primaryLevel;
        }
    }
}
