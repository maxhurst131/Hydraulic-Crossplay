package org.geysermc.hydraulic.menu;

import appeng.api.networking.IInWorldGridNodeHost;
import appeng.items.contents.NetworkToolMenuHost;
import appeng.menu.me.networktool.MachineGroup;
import appeng.menu.me.networktool.NetworkStatus;
import appeng.menu.me.networktool.NetworkStatusMenu;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.geysermc.hydraulic.menu.BedrockMenu.Button;

/** Read the same aggregate counters that AE2 sends to the network status screen. */
final class NetworkForms {
    private final BedrockMenu ui;
    private final NetworkStatusMenu menu;

    NetworkForms(BedrockMenu ui, NetworkStatusMenu menu) {
        this.ui = ui;
        this.menu = menu;
    }

    static IInWorldGridNodeHost host(NetworkStatusMenu menu) {
        var target = menu.getTarget();
        if (target instanceof NetworkToolMenuHost<?> tool) return tool.getGridHost();
        return target instanceof IInWorldGridNodeHost gridHost ? gridHost : null;
    }

    static boolean reachable(BedrockMenu ui, NetworkStatusMenu menu) {
        var host = host(menu);
        BlockEntity entity = host instanceof BlockEntity block ? block
                : host instanceof appeng.api.parts.IPartHost parts ? parts.getBlockEntity() : null;
        return entity != null && !entity.isRemoved() && entity.getLevel() == ui.player.level()
                && ui.player.isWithinBlockInteractionRange(entity.getBlockPos(), 4)
                && entity.getLevel().getBlockEntity(entity.getBlockPos()) == entity;
    }

    void show() {
        var host = host(menu);
        if (host != null && reachable(ui, menu)) {
            for (Direction face : Direction.values()) {
                var node = host.getGridNode(face);
                if (node == null) continue;
                var grid = node.getGrid();
                var status = NetworkStatus.fromGrid(grid);
                String text = String.format(Locale.ROOT,
                        "%s · %d channels used\nStored · %,.1f / %,.1f AE\nInput · %,.2f AE/t\nUsage · %,.2f AE/t\nChannel cost · %,.2f AE/t",
                        node.isPowered() ? "Powered" : "Unpowered", status.getChannelsUsed(),
                        status.getStoredPower(), status.getMaxStoredPower(), status.getAveragePowerInjection(),
                        status.getAveragePowerUsage(), status.getChannelPower());
                var machines = status.getGroupedMachines().stream().sorted(MachineGroup.COMPARATOR).toList();
                int count = machines.stream().mapToInt(MachineGroup::getCount).sum();
                ui.show("ME network status", text, List.of(
                        new Button("Devices (" + count + ")", () -> devices(machines, 0)),
                        new Button("Refresh", this::show)));
                return;
            }
        }
        ui.close();
    }

    private void devices(List<MachineGroup> machines, int page) {
        int pages = Math.max(1, Math.ceilDiv(machines.size(), 8));
        var buttons = new ArrayList<Button>();
        var text = new StringBuilder();
        for (var group : machines.subList(page * 8, Math.min(machines.size(), (page + 1) * 8))) {
            String name = SlotForms.name(group.getDisplay().toStack());
            if (!text.isEmpty()) text.append('\n');
            text.append(group.getCount()).append(" × ").append(name);
            if (group.isMissingChannel()) text.append(" · Missing channel");
            text.append(String.format(Locale.ROOT, "\nIdle · %,.2f AE/t", group.getIdlePowerUsage()));
            if (group.getPowerGenerationCapacity() > 0) {
                text.append(String.format(Locale.ROOT, " · Generates up to %,.2f AE/t", group.getPowerGenerationCapacity()));
            }
        }
        if (page > 0) buttons.add(new Button("Previous page", () -> devices(machines, page - 1)));
        if (page + 1 < pages) buttons.add(new Button("Next page", () -> devices(machines, page + 1)));
        buttons.add(new Button("Network status", this::show));
        ui.show("Network devices · " + (page + 1) + "/" + pages, text.toString(), buttons, this::show);
    }
}
