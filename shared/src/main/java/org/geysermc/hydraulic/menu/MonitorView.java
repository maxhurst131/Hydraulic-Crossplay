package org.geysermc.hydraulic.menu;

import dan200.computercraft.shared.computer.terminal.TerminalState;
import dan200.computercraft.shared.peripheral.monitor.MonitorBlockEntity;
import dan200.computercraft.shared.peripheral.monitor.ServerMonitor;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayList;

import static org.geysermc.hydraulic.menu.BedrockMenu.Button;

/** Read an existing CC monitor without creating a peripheral or sending touch events. */
final class MonitorView extends FormView {
    private final MonitorBlockEntity panel;
    private final MonitorBlockEntity origin;
    private final ServerMonitor display;
    private int column;
    private int row;

    private MonitorView(int container, MonitorBlockEntity panel, MonitorBlockEntity origin) {
        super(container, "hydraulic:monitor");
        this.panel = panel;
        this.origin = origin;
        this.display = origin.getCachedServerMonitor();
    }

    private static MonitorBlockEntity selected(ServerPlayer player) {
        var level = player.level();
        if (!(player.pick(player.blockInteractionRange(), 1, false) instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK || !level.isLoaded(hit.getBlockPos())
                || !player.mayInteract(level, hit.getBlockPos())) return null;
        if (!(level.getBlockEntity(hit.getBlockPos()) instanceof MonitorBlockEntity monitor)
                || monitor.isRemoved() || hit.getDirection() != monitor.getFront()) return null;
        return monitor;
    }

    private static MonitorBlockEntity origin(MonitorBlockEntity panel) {
        var level = panel.getLevel();
        if (level == null || panel.isRemoved()) return null;
        var pos = panel.getBlockPos().relative(panel.getRight(), -panel.getXIndex())
                .relative(panel.getDown(), -panel.getYIndex());
        if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof MonitorBlockEntity parent)) return null;
        if (parent.isRemoved() || parent.getXIndex() != 0 || parent.getYIndex() != 0
                || parent.getWidth() != panel.getWidth() || parent.getHeight() != panel.getHeight()
                || parent.getFront() != panel.getFront() || parent.getRight() != panel.getRight()) return null;
        return parent;
    }

    static int open(ServerPlayer player) {
        var panel = selected(player);
        if (panel == null) {
            player.sendSystemMessage(Component.literal("Look at the front of a nearby monitor."));
            return 0;
        }
        var origin = origin(panel);
        var display = origin == null ? null : origin.getCachedServerMonitor();
        if (display == null || display.getTerminal() == null) {
            player.sendSystemMessage(Component.literal("The monitor has no active display."));
            return 0;
        }
        var result = player.openMenu(new SimpleMenuProvider(
                (id, inventory, owner) -> new MonitorView(id, panel, origin), Component.literal("Monitor")));
        return result.isPresent() ? 1 : 0;
    }

    @Override public boolean stillValid(Player player) {
        return player instanceof ServerPlayer server && !panel.isRemoved() && !origin.isRemoved()
                && selected(server) == panel && origin(panel) == origin && display != null
                && origin.getCachedServerMonitor() == display && display.getTerminal() != null;
    }

    @Override void show(BedrockMenu ui) {
        var snapshot = TerminalState.create(display.getTerminal());
        if (snapshot == null) {
            ui.close();
            return;
        }
        var screen = snapshot.create();
        var page = TerminalPage.render(screen.getWidth(), screen.getHeight(), screen.getCursorX(), screen.getCursorY(),
                column, row, y -> screen.getLine(y).toString());
        var buttons = new ArrayList<Button>();
        buttons.add(new Button("Refresh", () -> show(ui)));
        if (page.top() > 0) buttons.add(new Button("Previous rows", () -> {
            row = Math.max(0, page.top() - TerminalPage.ROWS);
            show(ui);
        }));
        if (page.bottom() < screen.getHeight()) buttons.add(new Button("Next rows", () -> {
            row = page.bottom();
            show(ui);
        }));
        if (page.left() > 0) buttons.add(new Button("Earlier columns", () -> {
            column = Math.max(0, page.left() - TerminalPage.COLUMNS);
            show(ui);
        }));
        if (page.right() < screen.getWidth()) buttons.add(new Button("Later columns", () -> {
            column = page.right();
            show(ui);
        }));
        ui.show("Monitor · " + origin.getWidth() + " × " + origin.getHeight(), page.text(), buttons);
    }
}
