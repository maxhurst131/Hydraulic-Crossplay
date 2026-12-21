package org.geysermc.hydraulic.menu;

import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.security.IActionHost;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AmountFormat;
import appeng.api.storage.ITerminalHost;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import appeng.menu.AEBaseMenu;
import appeng.menu.me.crafting.CraftAmountMenu;
import appeng.menu.me.crafting.CraftConfirmMenu;
import appeng.menu.me.crafting.CraftingCPUMenu;
import appeng.menu.me.crafting.CraftingPlanSummary;
import appeng.menu.me.crafting.CraftingStatusMenu;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.hydraulic.mixin.menu.CraftingCpuAccessor;
import org.geysermc.hydraulic.mixin.menu.CraftingPlanAccessor;

import java.util.ArrayList;
import java.util.List;

import static org.geysermc.hydraulic.menu.BedrockMenu.Button;
import static org.geysermc.hydraulic.menu.FormText.clean;

/**
 * Keep AE2 in charge of planning, storage, CPU selection, job submission and cancellation.
 * A plan can finish between two forms. Never wait for the crafting worker on a server tick.
 */
final class AutocraftingForms {
    private static final int PAGE = 8;
    private final BedrockMenu ui;
    private int page;
    private String notice = "";

    private AutocraftingForms(BedrockMenu ui) {
        this.ui = ui;
    }

    static boolean open(BedrockMenu ui, AEBaseMenu menu) {
        switch (ui.id) {
            case "ae2:craftamount" -> {
                if (menu.getClass() != CraftAmountMenu.class) return false;
                new AutocraftingForms(ui).amount((CraftAmountMenu) menu);
            }
            case "ae2:craftconfirm" -> {
                if (menu.getClass() != CraftConfirmMenu.class) return false;
                new AutocraftingForms(ui).plan((CraftConfirmMenu) menu);
            }
            case "ae2:craftingstatus", "ae2:craftingcpu" -> {
                if (menu.getClass() != (ui.id.equals("ae2:craftingstatus") ? CraftingStatusMenu.class : CraftingCPUMenu.class)) return false;
                new AutocraftingForms(ui).jobs((CraftingCPUMenu) menu);
            }
            default -> { return false; }
        }
        return true;
    }

    static String name(AEKey key) {
        String name = clean(key.getDisplayName().getString(), 48);
        return name.startsWith("item.") || name.startsWith("block.") ? key.getId().getPath().replace('_', ' ') : name;
    }

    private static String count(AEKey key, long count) {
        return key instanceof AEItemKey ? Long.toString(count) : clean(key.formatAmount(count, AmountFormat.FULL), 32);
    }

    private static String stack(AEKey key, long amount) {
        return count(key, amount) + " × " + name(key);
    }

    private boolean live(AEBaseMenu menu) {
        if (!ui.owns(ui.player.containerMenu)) return false;
        menu.broadcastChanges();
        if (!ui.owns(ui.player.containerMenu)) return false;
        if (!menu.stillValid(ui.player) || !AppliedMenus.valid(ui)
                || (menu.getTarget() instanceof ITerminalHost host && !host.getLinkStatus().connected())
                || !(menu.getTarget() instanceof IActionHost action)
                || action.getActionableNode() == null || !action.getActionableNode().isActive()) {
            ui.close();
            return false;
        }
        return true;
    }

    private String takeNotice() {
        String value = notice;
        notice = "";
        return value;
    }

    private void amount(CraftAmountMenu menu) {
        if (!live(menu)) return;
        var requested = menu.getWhatToCraft();
        if (requested == null || menu.getLocator() == null) {
            ui.close();
            return;
        }
        var key = requested.what();
        String units = key instanceof AEItemKey ? "items" : "base units (" + key.getAmountPerUnit() + " per unit)";
        var form = CustomForm.builder().title("Request crafting")
                .label(name(key) + "\n" + key.getId() + takeNotice())
                .input("Amount in " + units, "1", Long.toString(requested.amount()))
                .toggle("Only craft the shortfall after counting stored items", false);
        ui.input(form, response -> {
            if (!live(menu) || !requested.equals(menu.getWhatToCraft())) return;
            String raw = response.asInput(1).trim();
            int amount;
            try {
                if (raw.isEmpty() || raw.length() > 10) throw new NumberFormatException();
                amount = Integer.parseInt(raw);
                if (amount <= 0) throw new NumberFormatException();
            } catch (NumberFormatException e) {
                notice = "\nEnter a positive whole number up to 2147483647.";
                amount(menu);
                return;
            }
            // Always ask for the plan first, including on a network with an idle CPU.
            menu.confirm(amount, response.asToggle(2), false);
        }, () -> menu.getHost().returnToMainMenu(ui.player, menu));
    }

    private void plan(CraftConfirmMenu menu) {
        if (!live(menu)) return;
        var info = (CraftingPlanAccessor) menu;
        var plan = menu.getPlan();
        var cpu = info.hydraulic$selectedCpu();
        var back = new Button("Change amount", menu::goBack);
        var refresh = new Button("Refresh", () -> plan(menu));
        String text = info.hydraulic$output() == null ? "" : stack(info.hydraulic$output(), info.hydraulic$amount()) + "\n";
        if (plan == null) {
            ui.show("Crafting plan", text + "AE2 is calculating the plan. Refresh to check progress.",
                    List.of(refresh, back), menu::goBack);
            return;
        }
        var buttons = new ArrayList<Button>();
        text += plan.getUsedBytes() + " bytes required";
        if (plan.isSimulation()) text += "\nMissing ingredients. This plan cannot start.";
        if (menu.hasNoCPU()) text += "\nNo available crafting CPU.";
        else if (cpu == null) text += "\nAutomatic CPU selection";
        else text += "\n" + cpuName(cpu) + " · " + cpu.getAvailableStorage() + " bytes";
        var error = menu.submitError.result();
        if (error != null) text += "\nAE2 declined the job · " + error.errorCode();
        if (!plan.isSimulation() && !menu.hasNoCPU()) {
            buttons.add(new Button("Start crafting", () -> start(menu, plan, cpu)));
        }
        if (!menu.hasNoCPU()) {
            buttons.add(new Button("Next CPU", () -> {
                if (!live(menu)) return;
                menu.cycleSelectedCPU(true);
                plan(menu);
            }));
        }
        var entries = plan.getEntries();
        int pages = pages(entries.size());
        text += "\nMaterials " + (page + 1) + "/" + pages + takeNotice();
        var content = new StringBuilder(text);
        for (var row : entries.subList(page * PAGE, Math.min(entries.size(), (page + 1) * PAGE))) {
            var key = row.getWhat();
            content.append("\n").append(name(key));
            if (row.getMissingAmount() > 0) content.append(" · missing ").append(count(key, row.getMissingAmount()));
            if (row.getStoredAmount() > 0) content.append(" · use ").append(count(key, row.getStoredAmount()));
            if (row.getCraftAmount() > 0) content.append(" · craft ").append(count(key, row.getCraftAmount()));
        }
        navigation(buttons, pages, () -> plan(menu));
        buttons.add(refresh);
        buttons.add(back);
        ui.show("Crafting plan", content.toString(), buttons, menu::goBack);
    }

    private void start(CraftConfirmMenu menu, CraftingPlanSummary seen, ICraftingCPU selected) {
        if (!live(menu)) return;
        if (seen != menu.getPlan() || seen.isSimulation() || menu.hasNoCPU()
                || ((CraftingPlanAccessor) menu).hydraulic$selectedCpu() != selected
                || selected != null && (selected.isBusy() || selected.getAvailableStorage() < seen.getUsedBytes())) {
            notice = "\nThe plan or CPU changed. Review again.";
        } else {
            menu.startJob();
        }
        if (ui.owns(ui.player.containerMenu)) plan(menu);
    }

    private int pages(int size) {
        int pages = Math.max(1, Math.ceilDiv(size, PAGE));
        page = Math.clamp(page, 0, pages - 1);
        return pages;
    }

    private void navigation(List<Button> buttons, int pages, Runnable render) {
        if (page > 0) buttons.add(new Button("Previous page", () -> { page--; render.run(); }));
        if (page + 1 < pages) buttons.add(new Button("Next page", () -> { page++; render.run(); }));
    }

    private static String cpuName(ICraftingCPU cpu) {
        return cpu.getName() == null ? "Crafting CPU" : clean(cpu.getName().getString(), 56);
    }

    private static CraftingCPUCluster cpu(CraftingCPUMenu menu) {
        return ((CraftingCpuAccessor) menu).hydraulic$cpu();
    }

    private void jobs(CraftingCPUMenu menu) {
        if (!live(menu)) return;
        var cpu = cpu(menu);
        var buttons = new ArrayList<Button>();
        String text = "No crafting CPU on the network.";
        if (cpu != null) {
            text = cpuName(cpu) + " · " + cpu.getAvailableStorage() + " bytes · " + cpu.getCoProcessors() + " co-processors";
            var job = cpu.getJobStatus();
            var link = cpu.craftingLogic.getLastLink();
            if (job == null || link == null) text += "\nIdle";
            else {
                String output = stack(job.crafting().what(), job.crafting().amount());
                text += "\n" + output + "\n" + job.progress() + "/" + job.totalItems()
                        + " steps · " + (job.elapsedTimeNanos() / 1_000_000_000L) + " s";
                if (menu.isCantStoreItems()) text += "\nWaiting for storage space.";
                buttons.add(new Button(job.suspended() ? "Resume job" : "Pause job", () -> {
                    if (current(menu, cpu, link) && cpu.craftingLogic.isJobSuspended() == job.suspended()) menu.toggleScheduling();
                    jobs(menu);
                }));
                buttons.add(new Button("Cancel job", () -> {
                    if (!current(menu, cpu, link)) {
                        jobs(menu);
                        return;
                    }
                    ui.show("Cancel crafting?", output + "\nAE2 will stop this job. Work already performed cannot be undone.",
                            List.of(new Button("Stop this job", () -> {
                                if (current(menu, cpu, link)) menu.cancelCrafting();
                                jobs(menu);
                            }), new Button("Keep crafting", () -> jobs(menu))), () -> jobs(menu));
                }));
            }
        }
        if (menu instanceof CraftingStatusMenu status) {
            var rows = status.cpuList.cpus();
            int pages = pages(rows.size());
            for (var row : rows.subList(page * PAGE, Math.min(rows.size(), (page + 1) * PAGE))) {
                var name = row.name() == null ? "CPU " + row.serial() : clean(row.name().getString(), 50);
                var output = row.currentJob();
                buttons.add(new Button(name + " · " + (output == null ? "Idle" : stack(output.what(), output.amount())), () -> {
                    if (!live(menu)) return;
                    status.selectCpu(row.serial());
                    jobs(menu);
                }));
            }
            navigation(buttons, pages, () -> jobs(menu));
            buttons.add(new Button("Back to storage", () -> status.getHost().returnToMainMenu(ui.player, status)));
        }
        buttons.add(new Button("Refresh", () -> jobs(menu)));
        ui.show("Crafting jobs", text + takeNotice(), buttons);
    }

    private boolean current(CraftingCPUMenu menu, CraftingCPUCluster seen, ICraftingLink link) {
        if (!live(menu)) return false;
        var host = (IActionHost) menu.getTarget();
        if (seen == cpu(menu) && seen.craftingLogic.getLastLink() == link && !link.isCanceled() && !link.isDone()
                && host.getActionableNode().getGrid().getCraftingService().getCpus().contains(seen)) return true;
        notice = "\nThe selected job changed. Select it again.";
        return false;
    }
}
