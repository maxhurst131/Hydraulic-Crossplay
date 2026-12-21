package org.geysermc.hydraulic.protocol;

import net.minecraft.network.protocol.game.ClientboundRecipeBookAddPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.display.FurnaceRecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SmithingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.item.crafting.display.StonecutterRecipeDisplay;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Geyser uses the recipe display and server display ID. Loader-specific ingredient
 * predicates belong to the Java client recipe book and have no generic wire length.
 * Project displays before encoding, leaving the server manager and Java recipients intact.
 */
public final class RecipeBookView {
    private static final Logger LOG = LoggerFactory.getLogger("Hydraulic/Recipes");
    private static final Set<String> REPORTED = new HashSet<>();
    private final ContextMap context;

    private RecipeBookView(ServerPlayer player) {
        context = SlotDisplayContext.fromLevel(player.level());
    }

    public static ClientboundRecipeBookAddPacket project(ServerPlayer player, ClientboundRecipeBookAddPacket book) {
        var view = new RecipeBookView(player);
        var entries = new ArrayList<ClientboundRecipeBookAddPacket.Entry>(book.entries().size());
        for (var entry : book.entries()) {
            var source = entry.contents();
            try {
                RecipeDisplay display = view.display(source.display());
                if (display == null) {
                    report(source.display(), "custom workstation or grid larger than 3 by 3");
                    continue;
                }
                var contents = new RecipeDisplayEntry(source.id(), display, source.group(), source.category(), Optional.empty());
                entries.add(new ClientboundRecipeBookAddPacket.Entry(contents, entry.notification(), entry.highlight()));
            } catch (RuntimeException | LinkageError ex) {
                report(source.display(), ex.getClass().getSimpleName());
            }
        }
        return new ClientboundRecipeBookAddPacket(entries, book.replace());
    }

    private static synchronized void report(RecipeDisplay display, String reason) {
        String type = display.getClass().getName();
        if (REPORTED.size() < 16 && REPORTED.add(type)) {
            LOG.info("Keeping {} on its Java workstation only ({})", type, reason);
        }
    }

    private RecipeDisplay display(RecipeDisplay d) {
        return switch (d) {
            case ShapedCraftingRecipeDisplay shaped when shaped.width() <= 3 && shaped.height() <= 3 ->
                    new ShapedCraftingRecipeDisplay(shaped.width(), shaped.height(), slots(shaped.ingredients()),
                            slot(d.result()), slot(d.craftingStation()));
            case ShapelessCraftingRecipeDisplay loose when loose.ingredients().size() <= 9 ->
                    new ShapelessCraftingRecipeDisplay(slots(loose.ingredients()), slot(d.result()), slot(d.craftingStation()));
            case SmithingRecipeDisplay smith -> new SmithingRecipeDisplay(slot(smith.template()), slot(smith.base()),
                    slot(smith.addition()), slot(d.result()), slot(d.craftingStation()));
            case FurnaceRecipeDisplay furnace -> new FurnaceRecipeDisplay(slot(furnace.ingredient()), slot(furnace.fuel()),
                    slot(d.result()), slot(d.craftingStation()), furnace.duration(), furnace.experience());
            case StonecutterRecipeDisplay cutter -> new StonecutterRecipeDisplay(slot(cutter.input()), slot(d.result()),
                    slot(d.craftingStation()));
            default -> null;
        };
    }

    private List<SlotDisplay> slots(List<SlotDisplay> parts) {
        return parts.stream().map(this::slot).toList();
    }

    private SlotDisplay slot(SlotDisplay s) {
        return switch (s) {
            case SlotDisplay.Composite c -> new SlotDisplay.Composite(slots(c.contents()));
            case SlotDisplay.WithRemainder r -> new SlotDisplay.WithRemainder(slot(r.input()), slot(r.remainder()));
            case SlotDisplay.SmithingTrimDemoSlotDisplay t ->
                    new SlotDisplay.SmithingTrimDemoSlotDisplay(slot(t.base()), slot(t.material()), t.pattern());
            case SlotDisplay.DyedSlotDemo dye -> new SlotDisplay.DyedSlotDemo(slot(dye.dye()), slot(dye.target()));
            case SlotDisplay.WithAnyPotion p -> new SlotDisplay.WithAnyPotion(slot(p.display()));
            case SlotDisplay.OnlyWithComponent c -> new SlotDisplay.OnlyWithComponent(slot(c.source()), c.component());
            case SlotDisplay.ItemSlotDisplay ignored -> s;
            case SlotDisplay.ItemStackSlotDisplay ignored -> s;
            case SlotDisplay.TagSlotDisplay ignored -> s;
            case SlotDisplay.AnyFuel ignored -> s;
            case SlotDisplay.Empty ignored -> s;
            default -> {
                // A custom ingredient can often supply ordinary display stacks. The server
                // continues to own the actual matching predicate and crafting result.
                var candidates = s.resolveForStacks(context).stream().filter(stack -> !stack.isEmpty())
                        .map(ItemStackTemplate::fromNonEmptyStack)
                        .<SlotDisplay>map(SlotDisplay.ItemStackSlotDisplay::new).distinct().limit(257).toList();
                if (candidates.isEmpty() || candidates.size() > 256) {
                    throw new IllegalArgumentException("Cannot represent " + s.getClass().getName());
                }
                yield candidates.size() == 1 ? candidates.getFirst() : new SlotDisplay.Composite(candidates);
            }
        };
    }
}
