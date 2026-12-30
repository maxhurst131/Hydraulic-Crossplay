package org.geysermc.hydraulic.item;

import com.google.auto.service.AutoService;
import net.kyori.adventure.key.Key;
import net.minecraft.core.DefaultedRegistry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.locale.Language;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineCustomItemsEvent;
import org.geysermc.geyser.api.item.custom.v2.CustomItemBedrockOptions;
import org.geysermc.geyser.api.item.custom.v2.NonVanillaCustomItemDefinition;
import org.geysermc.geyser.api.item.custom.v2.component.geyser.GeyserBlockPlacer;
import org.geysermc.geyser.api.item.custom.v2.component.geyser.GeyserChargeable;
import org.geysermc.geyser.api.item.custom.v2.component.geyser.GeyserItemDataComponents;
import org.geysermc.geyser.api.util.Unit;
import org.geysermc.hydraulic.pack.PackLogListener;
import org.geysermc.hydraulic.pack.PackModule;
import org.geysermc.hydraulic.pack.TexturePackModule;
import org.geysermc.hydraulic.pack.context.PackEventContext;
import org.geysermc.hydraulic.pack.context.PackPostProcessContext;
import org.geysermc.hydraulic.pack.context.PackPreProcessContext;
import org.geysermc.hydraulic.component.ComponentConverter;
import org.geysermc.hydraulic.util.ImageUtil;
import org.geysermc.hydraulic.util.PackUtil;
import org.geysermc.pack.converter.type.model.ModelStitcher;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import team.unnamed.creative.item.ItemModel;
import team.unnamed.creative.item.ReferenceItemModel;
import team.unnamed.creative.item.tint.KeyedAndBackedTintSource;
import team.unnamed.creative.item.tint.CustomModelDataTintSource;
import team.unnamed.creative.item.tint.ConstantTintSource;
import team.unnamed.creative.item.tint.GrassTintSource;
import team.unnamed.creative.model.Model;
import team.unnamed.creative.texture.Texture;

import java.awt.image.BufferedImage;
import java.util.*;

@AutoService(PackModule.class)
public class ItemPackModule extends TexturePackModule<ItemPackModule> {
    private final Map<Identifier, byte[]> icons = new HashMap<>();
    private final Set<Identifier> handheldItems = new HashSet<>();
    private final SmithingTags smithing = new SmithingTags();
    private BufferedImage grassColormap;

    public ItemPackModule() {
        this.listenOn(GeyserDefineCustomItemsEvent.class, this::onDefineCustomItems);
        this.preProcess(this::preProcess);
        this.postProcess(this::postProcess);
    }

    private int[] tints(PackPreProcessContext<ItemPackModule> context, ReferenceItemModel reference) {
        int[] tints = new int[reference.tints().size()];
        for (int i = 0; i < tints.length; i++) {
            tints[i] = switch (reference.tints().get(i)) {
                case ConstantTintSource c -> c.tint();
                case KeyedAndBackedTintSource s -> s.defaultTint();
                case CustomModelDataTintSource s -> s.defaultTint();
                case GrassTintSource grass -> Objects.requireNonNullElse(
                        grassColor(context, grass.temperature(), grass.downfall()), -1);
                default -> -1;
            };
        }
        return tints;
    }

    /**
     * Gets the grass colour for the given climate from the vanilla grass colormap, the same way Java does.
     *
     * @param context the pre-process context
     * @param temperature the temperature
     * @param downfall the downfall
     * @return the grass colour in RGB, or null if the colormap couldn't be read
     */
    @Nullable
    private Integer grassColor(@NotNull PackPreProcessContext<ItemPackModule> context, float temperature, float downfall) {
        if (grassColormap == null) {
            Texture texture = context.vanillaPack().texture(Key.key("colormap/grass.png"));
            grassColormap = texture == null ? null : ImageUtil.read(texture.data());
            if (grassColormap == null) {
                return null;
            }
        }

        temperature = Math.clamp(temperature, 0, 1);
        downfall = Math.clamp(downfall, 0, 1) * temperature;
        int x = (int) ((1 - temperature) * 255);
        int y = (int) ((1 - downfall) * 255);
        return grassColormap.getRGB(x, y) & 0xFFFFFF;
    }

    private void preProcess(@NotNull PackPreProcessContext<ItemPackModule> context) {
        var items = context.registryValues(BuiltInRegistries.ITEM);
        var renderer = new ItemIconRenderer(context::texture);
        var listener = new PackLogListener(context.logger());
        int count = 0;
        for (Item item : items) {
            var id = BuiltInRegistries.ITEM.getKey(item);
            try {
                var definitionId = item.components().get(DataComponents.ITEM_MODEL);
                if (definitionId == null) definitionId = id;
                context.report().modelAlias(id, definitionId);
                var key = Key.key(definitionId.getNamespace(), definitionId.getPath());
                var definition = context.definition(key);
                var parts = definition == null ? List.<ReferenceItemModel>of() :
                        ItemIconModel.parts(definition.model(), ref -> context.modelProvider().model(ref.model()) != null
                                || context.texture(ref.model()) != null);
                if (parts.isEmpty()) {
                    var fallback = Key.key(key.namespace(), "item/" + key.value());
                    if (context.modelProvider().model(fallback) != null) parts = List.of(ItemModel.reference(fallback));
                }
                List<BufferedImage> layers = new ArrayList<>();
                for (var ref : parts) {
                    var raw = context.modelProvider().model(ref.model());
                    if (raw == null) {
                        var image = renderer.image(ref.model());
                        if (image != null) layers.add(image);
                        continue;
                    }
                    if (PackUtil.modelParents(context.modelProvider(), raw).contains(Model.ITEM_HANDHELD)) handheldItems.add(id);
                    var stitched = new ModelStitcher(context.modelProvider(), raw, listener).stitch();
                    if (stitched == null) continue;
                    var layer = renderer.render(stitched, tints(context, ref));
                    if (layer == null) layer = renderer.image(ItemIconRenderer.materialSprite(raw));
                    if (layer != null) layers.add(layer);
                }
                var icon = ItemIconRenderer.overlay(layers);
                if (icon == null) icon = renderer.image(Key.key(key.namespace(), "item/" + key.value()));
                if (icon == null && item instanceof BlockItem block) {
                    var blockKey = Key.key(BuiltInRegistries.BLOCK.getKey(block.getBlock()).toString());
                    var view = context.generated().blockIcon(blockKey);
                    if (view != null) icon = renderer.render(view, new int[0]);
                }
                if (icon == null && id.toString().equals("ae2:facade")) {
                    // The cover material varies per stack. Use AE2's translucent cover for its static icon.
                    icon = renderer.image(Key.key("ae2:part/translucent_facade"));
                }
                if (icon == null && !(item instanceof BlockItem)) {
                    icon = FluidIcons.render(context.mod(), key, renderer::image);
                    if (icon != null) context.report().fluidIcon(id);
                }
                if (icon == null && !(item instanceof BlockItem)) {
                    // Custom Java-only renderers still need a defined atlas entry on Bedrock.
                    // An explicit stack marker is preferable to suggesting a specific material.
                    icon = ItemIconRenderer.stackMarker();
                    context.report().genericIcon(id);
                    context.logger().info("Using a generic inventory marker for {}", id);
                }
                byte[] png = icon == null ? null : ImageUtil.toPng(icon);
                if (png != null) {
                    icons.put(id, png);
                    count++;
                } else {
                    context.logger().debug("No static GUI sprite for {}", id);
                }
            } catch (RuntimeException e) {
                context.logger().warn("Unable to render inventory icon {}: {}", id, e.getMessage());
            }
        }
        for (Item item : items) {
            if (item instanceof BlockItem blockItem) {
                context.families().itemIcon(BuiltInRegistries.BLOCK.getKey(blockItem.getBlock()),
                        icons.containsKey(BuiltInRegistries.ITEM.getKey(item)));
            }
        }
        if (!items.isEmpty()) context.logger().info("Inventory icons for {}: {} of {}", context.mod().id(), count, items.size());
    }

    private void postProcess(@NotNull PackPostProcessContext<ItemPackModule> context) {
        var pack = context.bedrockResourcePack();
        for (Item item : context.registryValues(BuiltInRegistries.ITEM)) {
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            byte[] png = icons.get(id);
            if (png == null) continue;
            // Registry path, definition path and actual model paths can all differ.
            // Keep the atlas key, but publish a bounded, case-safe Bedrock file name.
            var hash = UUID.nameUUIDFromBytes(id.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            String path = "textures/items/hydraulic/" + hash;
            pack.addExtraFile(png, path + ".png");
            pack.addItemTexture(id.toString(), path);
        }
    }

    @Override
    public boolean test(@NotNull PackPostProcessContext<ItemPackModule> context) {
        return !context.registryValues(BuiltInRegistries.ITEM).isEmpty();
    }

    private void onDefineCustomItems(PackEventContext<GeyserDefineCustomItemsEvent, ItemPackModule> context) {
        GeyserDefineCustomItemsEvent event = context.event();
        List<Item> items = context.registryValues(BuiltInRegistries.ITEM);
        smithing.index(context.recipes());

        DefaultedRegistry<Item> registry = BuiltInRegistries.ITEM;
        for (Item item : items) {
            Identifier itemLocation = registry.getKey(item);

            try {
                NonVanillaCustomItemDefinition.Builder customItemDefinition = NonVanillaCustomItemDefinition.builder(
                        org.geysermc.geyser.api.util.Identifier.of(itemLocation.toString()),
                        org.geysermc.geyser.api.util.Identifier.of(itemLocation.toString()),
                        registry.getId(item)
                )
                        .displayName("%" + item.getDescriptionId());

                CustomItemBedrockOptions.Builder customItemOptions = CustomItemBedrockOptions.builder()
                        .allowOffhand(true);
                smithing.apply(item, customItemOptions);

                boolean is2d = icons.containsKey(itemLocation);
                if (is2d) customItemOptions.icon(itemLocation.toString());

                // Make it handheld if need be
                if (handheldItems.contains(itemLocation)) {
                    customItemOptions.displayHandheld(true);
                }

                // Set the creative mappings
                CreativeMappings.setup(item, customItemOptions);

                // Set all bedrock components using what java components we have
                ComponentConverter.setGeyserComponents(
                        item.components(),
                        customItemDefinition,
                        customItemOptions
                );

                // Set the needed component for bows to work correctly
                if (item instanceof BowItem) {
                    customItemDefinition.component(
                            GeyserItemDataComponents.CHARGEABLE,
                            GeyserChargeable.builder()
                                    .maxDrawDuration(1f)
                                    .chargeOnDraw(false)
                    );

                    // Include the default icon, this won't change in the hotbar when used but this works the best for now
                    customItemOptions.icon(itemLocation.toString());
                }

                // Set the needed component for crossbows to work correctly
                if (item instanceof CrossbowItem) {
                    customItemDefinition.component(
                            GeyserItemDataComponents.CHARGEABLE,
                            GeyserChargeable.builder()
                                    .maxDrawDuration(0f)
                                    .chargeOnDraw(true)
                    );

                    // Include the default icon, this won't change in the hotbar when used but this works the best for now
                    customItemOptions.icon(itemLocation.toString());
                }

                if (item instanceof BlockItem blockItem) {
                    // Set the block_placer component to the correct block
                    // This fixes animations sometimes not showing
                    Block block = blockItem.getBlock();

                    Identifier id = BuiltInRegistries.BLOCK.getKey(block);
                    var placement = org.geysermc.geyser.api.util.Identifier.of(id.getNamespace(), context.families().name(id));
                    customItemDefinition.component(GeyserItemDataComponents.BLOCK_PLACER, GeyserBlockPlacer.of(placement, !is2d));

                    CreativeMappings.setupBlock(block, customItemOptions);
                }

                // Put the song name onto a second line of the name like Bedrock does
                if (item instanceof SpawnEggItem) {
                    customItemDefinition.component(GeyserItemDataComponents.ENTITY_PLACER, Unit.INSTANCE);
                }
                JukeboxPlayable playable = item.components().get(DataComponents.JUKEBOX_PLAYABLE);
                if (playable != null && playable.song().isBound()) {
                    customItemDefinition.displayName(item.components().getOrDefault(DataComponents.RARITY, Rarity.COMMON).color()
                            + Language.getInstance().getOrDefault(item.getDescriptionId())
                            + "\n§7" + playable.song().value().description().getString() + "§f");
                }

                customItemDefinition.bedrockOptions(customItemOptions);

                event.register(customItemDefinition.build());
                context.report().registeredItem(itemLocation, is2d);
            } catch (Exception e) {
                context.logger().error("Unable to register {}:", itemLocation, e);
            }
        }
    }
}
