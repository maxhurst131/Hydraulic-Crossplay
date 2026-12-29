package org.geysermc.hydraulic.block;

import com.google.auto.service.AutoService;
import net.kyori.adventure.key.Key;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.DefaultedRegistry;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.geysermc.geyser.api.block.custom.CustomBlockData;
import org.geysermc.geyser.api.block.custom.CustomBlockState;
import org.geysermc.geyser.api.block.custom.component.BoxComponent;
import org.geysermc.geyser.api.block.custom.component.CustomBlockComponents;
import org.geysermc.geyser.api.block.custom.component.GeometryComponent;
import org.geysermc.geyser.api.block.custom.component.MaterialInstance;
import org.geysermc.geyser.api.block.custom.component.TransformationComponent;
import org.geysermc.geyser.api.block.custom.nonvanilla.JavaBlockState;
import org.geysermc.geyser.api.block.custom.nonvanilla.JavaBoundingBox;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineCustomBlocksEvent;
import org.geysermc.geyser.level.physics.PistonBehavior;
import org.geysermc.hydraulic.Constants;
import org.geysermc.hydraulic.pack.ModelAssets;
import org.geysermc.hydraulic.pack.PackLogListener;
import org.geysermc.hydraulic.pack.PackModule;
import org.geysermc.hydraulic.pack.context.PackContext;
import org.geysermc.hydraulic.pack.context.PackEventContext;
import org.geysermc.hydraulic.pack.context.PackPostProcessContext;
import org.geysermc.hydraulic.pack.context.PackPreProcessContext;
import org.geysermc.hydraulic.storage.ModStorage;
import org.geysermc.hydraulic.util.GeoUtil;
import org.geysermc.hydraulic.util.ImageUtil;
import org.geysermc.hydraulic.util.PackUtil;
import org.geysermc.pack.bedrock.resource.BedrockResourcePack;
import org.geysermc.pack.converter.type.model.ModelStitcher;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import team.unnamed.creative.ResourcePack;
import team.unnamed.creative.blockstate.MultiVariant;
import team.unnamed.creative.blockstate.Variant;
import team.unnamed.creative.metadata.animation.AnimationMeta;
import team.unnamed.creative.model.Element;
import team.unnamed.creative.model.ElementFace;
import team.unnamed.creative.model.Model;
import team.unnamed.creative.model.ModelTexture;
import team.unnamed.creative.texture.Texture;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

@AutoService(PackModule.class)
public class BlockPackModule extends PackModule<BlockPackModule> {
    // TODO: Use destructible_by_mining false for unbreakable blocks once Geyser's API supports it
    private static final float UNBREAKABLE_DESTROY_TIME = 1_000_000f;
    // Render methods without backface culling
    private static final Set<String> DOUBLE_SIDED_RENDER_METHODS = Set.of("double_sided", "alpha_test", "alpha_test_to_opaque");

    private final Map<BlockState, ModelDefinition> resolved = new HashMap<>();
    private final Map<Identifier, MultipartPlan> multipartPlans = new HashMap<>();
    private final Map<String, StateDefinition> blockStates = new HashMap<>();
    private final Set<String> emptyModels = new HashSet<>();
    private final Set<String> bakedModels = new HashSet<>();
    private final Map<String, String> renderMethods = new HashMap<>();
    private final CullingRules cullingRules = new CullingRules();
    private final TerrainBindings bindings = new TerrainBindings();
    private final CableModel cables = new CableModel();
    private final WaystoneRunes runes = new WaystoneRunes();
    private final TextureVariations textureVariations = new TextureVariations();

    public BlockPackModule() {
        this.listenOn(GeyserDefineCustomBlocksEvent.class, this::onDefineCustomBlocks);

        this.preProcess(this::preProcess);
        this.postProcess(this::postProcess);
    }

    private void preProcess(@NotNull PackPreProcessContext<BlockPackModule> context) {
        // Track which block textures use transparency, used to pick the render method
        Map<String, ImageUtil.Transparency> textureTransparency = new HashMap<>();
        // Non-animated block textures this mod adds to the terrain atlas, which texture variations can point at
        Set<String> atlasTextures = new HashSet<>();
        for (Texture texture : context.assets(ResourcePack::textures)) {
            if (!texture.key().value().startsWith("block/")) {
                continue;
            }

            if (!texture.hasMetadata() || texture.meta().meta(AnimationMeta.class) == null) {
                atlasTextures.add(texture.key().toString().replace(".png", ""));
            }

            ImageUtil.Transparency transparency = ImageUtil.transparency(texture.data());
            if (transparency != ImageUtil.Transparency.OPAQUE) {
                textureTransparency.put(texture.key().toString().replace(".png", ""), transparency);
            }
        }

        for (var blockState : context.assets(ResourcePack::blockStates)) {
            this.blockStates.put(blockState.key().toString(), new StateDefinition(blockState, context.modelProvider()));
        }

        ModStorage storage = context.storage();
        // Resolve materials lazily from the current source during the state pass below.
        // This also covers dependencies where the parent model comes from another mod.
        Map<Key, Model> stitchedModels = new HashMap<>();
        var packLog = new PackLogListener(context.logger());
        Function<Model, Model> stitch = model -> stitchedModels.computeIfAbsent(model.key(),
                ignored -> new ModelStitcher(context.modelProvider(), model, packLog).stitch());

        // Check for empty models and pick each block's render method
        List<Block> blocks = context.registryValues(BuiltInRegistries.BLOCK);
        DefaultedRegistry<Block> registry = BuiltInRegistries.BLOCK;
        for (Block block : blocks) {
            Identifier blockLocation = registry.getKey(block);
            cables.prepare(context, blockLocation);
            boolean hasRunes = runes.prepare(context, blockLocation, block.defaultBlockState());
            if (!hasRunes) {
                var plan = MultipartPlan.prepare(context, block, blockStates.get(blockLocation.toString()));
                if (plan != null) multipartPlans.put(blockLocation, plan);
            }
            Map<BlockState, Model> stateModels = new HashMap<>();
            Map<Key, Key> geometryCullingKeys = new HashMap<>(); // Geometry -> culling key
            Map<Key, Model> cullingModels = new HashMap<>(); // Culling key -> model
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                ModelDefinition definition;
                try {
                    definition = getModel(context, blockLocation, state);
                    if (definition != null && hasRunes) definition = runes.decorate(context, blockLocation, state, definition);
                } catch (RuntimeException | LinkageError invalid) {
                    if (state == block.defaultBlockState()) context.logger().warn("Using outline for {} after model error", blockLocation, invalid);
                    definition = null;
                }
                if (definition == null || definition.model().textures().variables().containsKey("hydraulic_surface")) {
                    definition = BlockFallback.resolve(context, blockLocation, state, definition == null ? null : definition.model());
                }
                resolved.put(state, definition);
                Model model = definition.model();
                Key key = model.key();
                stateModels.put(state, model);

                Model stitchedModel = stitch.apply(model);
                if (stitchedModel == null) {
                    resolved.remove(state);
                    continue;
                }
                if (stitchedModel.textures().variables().containsKey("hydraulic_approximation")) {
                    context.report().approximateBlock(blockLocation, "Static layered material");
                }
                if (state == block.defaultBlockState() && !stitchedModel.elements().isEmpty()) {
                    var icon = stitchedModel;
                    var plan = multipartPlans.get(blockLocation);
                    if (plan != null && definition == plan.shared()) {
                        var source = blockStates.get(blockLocation.toString()).state();
                        var parts = StateConditions.parts(StateConditions.properties(state), source.multipart());
                        icon = CompositeModels.multipart(context, source.key(), parts).model();
                    }
                    context.generated().blockIcon(Key.key(blockLocation.toString()), icon);
                }
                if (storage.materials().material(key.toString()) == null) {
                    var material = createMaterial(stitchedModel);
                    bindings.resolve(context, material, textureTransparency);
                    storage.materials().addMaterial(key.toString(), material);
                }

                this.textureVariations.collect(context, state, definition, storage.materials(), atlasTextures, stitch);

                // Skip unit cube models
                if (isUnitCube(model.parent())) {
                    continue;
                }

                // Track which uvlocked variants get baked geometry (generated in CustomModelConverter)
                Variant variant = definition.variant();
                Model geometryModel = stitchedModel;
                Key geometryKey = key;

                // Models inheriting the same elements share culling rules
                Key cullingKey = definition.elementsSource(context.modelProvider());
                if (UvLockBaker.needsBaking(variant) && UvLockBaker.canBake(stitchedModel)) {
                    geometryKey = UvLockBaker.bakedKey(key, variant.x(), variant.y());
                    cullingKey = UvLockBaker.bakedKey(cullingKey, variant.x(), variant.y());
                    bakedModels.add(geometryKey.toString());

                    Model bakedModel = UvLockBaker.bake(stitchedModel, variant.x(), variant.y());
                    if (bakedModel != null) {
                        geometryModel = bakedModel;
                    }
                }

                // Check if the model is empty
                if (stitchedModel.elements().isEmpty()) {
                    emptyModels.add(key.toString());
                    continue;
                }

                context.generated().select(context.mod().id(), geometryKey, geometryModel);
                geometryCullingKeys.put(geometryKey, cullingKey);
                cullingModels.put(cullingKey, geometryModel);
            }

            // Bedrock needs every material instance of a block to share one render method, so pick it across all states
            String renderMethod = getRenderMethod(block, stateModels, storage.materials(), textureTransparency);
            if (hasRunes && !"blend".equals(renderMethod)) renderMethod = "alpha_test_single_sided";
            renderMethods.put(blockLocation.toString(), renderMethod);

            // Without backface culling, faces against neighbours show through the block
            if (!DOUBLE_SIDED_RENDER_METHODS.contains(renderMethod)) {
                continue;
            }

            boolean leaves = block instanceof LeavesBlock;
            for (Map.Entry<Key, Key> entry : geometryCullingKeys.entrySet()) {
                cullingRules.register(context.mod().id(), entry.getKey(), entry.getValue(), cullingModels.get(entry.getValue()), leaves);
            }
        }
    }

    /**
     * Creates the material (resolved textures and tints) for a stitched model.
     */
    @NotNull
    static Materials.Material createMaterial(@NotNull Model stitchedModel) {
        Map<String, String> textures = new HashMap<>();
        Map<String, ModelTexture> modelTextures = ModelAssets.variables(stitchedModel.textures());
        for (var name : modelTextures.keySet()) {
            var image = ModelAssets.resolve(modelTextures, name);
            if (image != null) textures.put(name, image.asString());
        }

        Set<String> tinted = new HashSet<>();
        for (Element element : stitchedModel.elements()) {
            for (ElementFace face : element.faces().values()) {
                if (face.tintIndex() == ElementFace.DEFAULT_TINT_INDEX) {
                    continue;
                }

                // Remove the # from the texture name if it exists
                String texture = face.texture();
                texture = texture.startsWith("#") ? texture.substring(1) : texture;

                markTinted(modelTextures, texture, tinted);
            }
        }

        return new Materials.Material(textures, tinted);
    }

    private void postProcess(@NotNull PackPostProcessContext<BlockPackModule> context) {
        ResourcePack assets = context.javaResourcePack();
        BedrockResourcePack bedrockPack = context.bedrockResourcePack();

        for (Texture texture : context.generated().textures(context.mod().id())) {
            assets.texture(texture);
        }
        for (Texture texture : assets.textures()) {
            Key key = texture.key();
            String value = key.value();

            if (value.startsWith("block/")) {
                String outputLoc = PackUtil.blockTextureLocation(context.mod().id(), key);
                String id = PackUtil.blockTextureId(key);
                bedrockPack.addBlockTexture(id, outputLoc);
                // PackConverter has vanilla-specific texture rewrites, even for unrelated
                // mod IDs such as ae2:quartz_pillar_top. Keep a source image for every
                // local atlas entry that did not receive an output from the converter.
                String png = outputLoc + ".png";
                if (!java.nio.file.Files.isRegularFile(bedrockPack.directory().resolve(png))
                        && (bedrockPack.extraFiles() == null || !bedrockPack.extraFiles().containsKey(png))) {
                    try {
                        bedrockPack.addExtraFile(texture.data().toByteArray(), png);
                    } catch (java.io.IOException error) {
                        context.logger().warn("Unable to restore texture {}", key, error);
                    }
                }

                // If the texture is animated, add it to the flipbook textures
                if (texture.hasMetadata()) {
                    AnimationMeta animationMeta = texture.meta().meta(AnimationMeta.class);
                    if (animationMeta != null) {
                        FlipbookTiming.write(bedrockPack, id, outputLoc, animationMeta);
                    }
                }
            }
        }

        cullingRules.addTo(context.mod().id(), bedrockPack);

        // Blocks with weighted variants that only differ in textures pick one per position
        this.textureVariations.addTo(context.mod().id(), bedrockPack);
        bindings.write(context);
        runes.write(context);
        cables.write(context);
    }

    @Override
    public boolean test(@NotNull PackPostProcessContext<BlockPackModule> context) {
        return !context.registryValues(BuiltInRegistries.BLOCK).isEmpty();
    }

    // Keep only the compiled data and the inputs to registerStates. The per-state
    // component tables used to group blocks can be released before pack conversion.
    private record Target(Block block, Identifier id, BlockStateLayout layout, boolean personal) {
        Target(BlockFamilies.Member member) {
            this(member.block(), member.id(), member.layout(), member.personal());
        }
    }

    private record Definition(CustomBlockData data, List<Target> targets) {}
    private final Map<String, List<Definition>> startupDefinitions = new HashMap<>();

    /** Server thread only, after every module has selected its models and item icons. */
    public int prepareDefinitions(PackContext<BlockPackModule> context) {
        var definitions = new ArrayList<Definition>();
        compileDefinitions(context, definitions::add);
        // Publish only a complete mod. A failed preparation uses the usual event path.
        if (!definitions.isEmpty()) startupDefinitions.put(context.mod().id(), definitions);
        return definitions.size();
    }

    private void onDefineCustomBlocks(PackEventContext<GeyserDefineCustomBlocksEvent, BlockPackModule> context) {
        var prepared = startupDefinitions.remove(context.mod().id());
        if (prepared == null) {
            compileDefinitions(context, definition -> register(context, definition));
        } else {
            prepared.forEach(definition -> register(context, definition));
        }
    }

    private void compileDefinitions(PackContext<BlockPackModule> context, Consumer<Definition> emit) {
        List<Block> blocks = context.registryValues(BuiltInRegistries.BLOCK);

        DefaultedRegistry<Block> registry = BuiltInRegistries.BLOCK;
        var members = new ArrayList<BlockFamilies.Member>(blocks.size());
        for (Block block : blocks) {
            Identifier blockLocation = registry.getKey(block);
            BlockState defaultState = block.defaultBlockState();
            boolean personal = runes.personal(blockLocation);
            // Multipart bone queries and per-player views have their own externally
            // referenced keys. Retain those declarations, including their value types.
            boolean compact = context.generated().compact();
            boolean dense = compact && !personal && !multipartPlans.containsKey(blockLocation);
            var layout = new BlockStateLayout(defaultState, personal, dense);
            // Even two orientations can share an expensive material table. Carry
            // player-specific visuals as an extra axis so they can share the rest.
            var packed = defaultState.getProperties().isEmpty() ? null : new BlockPermutations(layout.sizes(), compact);
            String renderMethod = renderMethods.getOrDefault(blockLocation.toString(), "opaque");
            boolean fluid = block instanceof LiquidBlock;

            // Calculate the base selection and collision boxes for the block
            BoxComponent baseSelectionBox = BedrockBoxes.selection(BlockFallback.shape(context, blockLocation, defaultState, false), 0, 0);
            List<BoxComponent> baseCollisionBox = BedrockBoxes.collision(BlockFallback.shape(context, blockLocation, defaultState, true), 0, 0);

            CustomBlockComponents.Builder baseComponentBuilder = CustomBlockComponents.builder();
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                ModelDefinition definition = resolved.get(state);
                if (definition == null) {
                    continue;
                }

                var componentsBuilder = components(context, blockLocation, state, definition, fluid,
                        baseSelectionBox, baseCollisionBox, renderMethod, false);

                if (packed == null) {
                    baseComponentBuilder = componentsBuilder;
                    continue;
                }

                var ordinary = componentsBuilder.build();
                packed.add(layout.conditions(state, false), ordinary);
                if (personal) {
                    // The upper half has the same cap for both values. Including
                    // it completes the table without adding an activation effect.
                    var active = WaystoneRunes.lower(state)
                            ? components(context, blockLocation, state, definition, fluid,
                                    baseSelectionBox, baseCollisionBox, renderMethod, true).build()
                            : ordinary;
                    packed.add(layout.conditions(state, true), active);
                }
            }

            CustomBlockComponents.Builder componentsBuilder = baseComponentBuilder
                    .displayName("%" + block.getDescriptionId())
                    .friction(Math.min(1 - block.getFriction(), 0.9f))
                    .lightDampening(defaultState.getLightDampening())
                    .lightEmission(defaultState.getLightEmission())
                    .destructibleByMining(block.defaultDestroyTime() < 0 ? UNBREAKABLE_DESTROY_TIME : block.defaultDestroyTime()) // TODO: Check
                    .selectionBox(baseSelectionBox)
                    .collisionBoxes(baseCollisionBox);

            InteractableBlocks.apply(componentsBuilder, block);
            members.add(new BlockFamilies.Member(block, blockLocation, layout, personal, componentsBuilder, packed));
        }

        var groups = context.families().group(members);
        int definitions = 0;
        for (var group : groups) {
            definitions += emitFamily(context, group, emit);
        }
        if (definitions < blocks.size()) {
            context.logger().info("Packed {} {} blocks into {} Bedrock definitions", blocks.size(), context.mod().id(), definitions);
        }
    }

    private static int emitFamily(PackContext<BlockPackModule> context, List<BlockFamilies.Member> group, Consumer<Definition> emit) {
        var data = BlockFamilies.compile(group, context.logger());
        if (data != null) {
            emit.accept(new Definition(data, group.stream().map(Target::new).toList()));
            return 1;
        }
        int split = group.size() / 2;
        return emitFamily(context, group.subList(0, split), emit)
                + emitFamily(context, group.subList(split, group.size()), emit);
    }

    private void register(PackEventContext<GeyserDefineCustomBlocksEvent, BlockPackModule> context, Definition definition) {
        var data = definition.data();
        var group = definition.targets();
        try {
            context.event().register(data);
        } catch (IllegalArgumentException e) {
            context.logger().error("Failed to register {} covering {} blocks: {}", data.identifier(), group.size(), e.getMessage());
            return;
        }
        for (int i = 0; i < group.size(); i++) {
            registerStates(context, group.get(i), data, group.size() > 1 ? i : -1);
        }
    }

    private static boolean waterOverlay(BlockState state) {
        if (state.getBlock() instanceof LiquidBlock) return false;
        var fluid = state.getFluidState();
        if (!fluid.isEmpty()) return fluid.is(Fluids.WATER);
        // Some modded containers (e.g. the Infinity Chest) implement SimpleWaterloggedBlock
        // but inherit the empty fluid getter. Preserve their explicit state in layer two.
        return state.hasProperty(BlockStateProperties.WATERLOGGED) && state.getValue(BlockStateProperties.WATERLOGGED);
    }

    private void registerStates(PackEventContext<GeyserDefineCustomBlocksEvent, BlockPackModule> context,
                                Target member, CustomBlockData blockData, int variant) {
        var event = context.event();
        var registry = BuiltInRegistries.BLOCK;
        Block block = member.block();
        Identifier blockLocation = member.id();
        var states = block.getStateDefinition().getPossibleStates();
        context.families().registered(blockLocation, blockData.name());
        if (CableModel.SOURCE.equals(blockLocation.toString())) {
            cables.register(event, context.logger(), context.generated().compact());
        }
        int blockId = registry.getId(block);
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            PistonBehavior pistonBehavior = switch (state.getPistonPushReaction()) {
                case PUSH_PULL -> PistonBehavior.PUSH_PULL;
                case PUSH -> PistonBehavior.PUSH;
                case POPPED -> PistonBehavior.POPPED;
                case IMMOVEABLE -> PistonBehavior.IMMOVEABLE;
                case IGNORE_ENTITY -> PistonBehavior.IGNORE_ENTITY;
            };

            CustomBlockState customBlockState = member.layout().encode(blockData, state, false, variant);
            if (member.personal() && WaystoneRunes.lower(state)) {
                WaystoneViews.register(state, member.layout().encode(blockData, state, true));
            }
            JavaBlockState.Builder javaBlockStateBuilder = JavaBlockState.builder()
                    .identifier(BlockStateParser.serialize(state))
                    .javaId(Block.getId(state))
                    .blockHardness(block.defaultDestroyTime()) // TODO: Check
                    .canBreakWithHand(!state.requiresCorrectToolForDrops())
                    .waterlogged(waterOverlay(state))
                    .stateGroupId(blockId)
                    .pistonBehavior(pistonBehavior.name());

            // Geyser movement uses the Java shape in block coordinates, before any
            // Bedrock model transforms. The API takes centres and sizes, not corners.
            var shape = BlockFallback.shape(context, blockLocation, state, true);
            javaBlockStateBuilder.collision(javaCollision(shape));

            event.registerOverride(javaBlockStateBuilder.build(), customBlockState);
        }
        int missing = (int) states.stream().filter(state -> !resolved.containsKey(state)).count();
        context.report().registeredBlock(blockLocation, blockData.name(), states.size(), missing, variant);
    }

    private CustomBlockComponents.Builder components(PackContext<BlockPackModule> context,
            Identifier blockLocation, BlockState state, ModelDefinition definition, boolean fluid,
            BoxComponent baseSelectionBox, List<BoxComponent> baseCollisionBox, String renderMethod, boolean active) {
        Model model = definition.model();
        BlockState defaultState = state.getBlock().defaultBlockState();
        Key key = model.key();

        // Uvlocked variants use geometry with the rotation already baked in, as rotating
        // with the transformation would also rotate the textures. See UvLockBaker
        Variant variant = definition.variant();
        Key bakedKey = UvLockBaker.bakedKey(key, variant.x(), variant.y());
        boolean baked = !isUnitCube(model.parent()) && bakedModels.contains(bakedKey.toString());
        Key geometryKey = baked ? bakedKey : key;
        // Bedrock rejects transforming the empty geometry (it has no bounds), and rotating it does nothing anyway
        boolean empty = emptyModels.contains(key.toString());
        int rotX = baked || empty ? 0 : variant.x();
        int rotY = baked || empty ? 0 : variant.y();

        CustomBlockComponents.Builder componentsBuilder = CustomBlockComponents.builder();
        if (!empty) {
            componentsBuilder.transformation(new TransformationComponent(
                (360 - rotX) % 360, // Rotation X
                (360 - rotY) % 360, // Rotation Y
                0, // Rotation Z
                1, // Scale X
                1, // Scale Y
                1, // Scale Z
                0, // Translation X
                0, // Translation Y
                0 // Translation Z
            ));
        }

        if (fluid) {
            // Fluids have no block model, so use the shared geometry for the fluid height
            componentsBuilder.geometry(GeometryComponent.builder()
                    .identifier(GeoUtil.fluidGeometry(state.getValue(LiquidBlock.LEVEL)))
                    .culling(CullingRules.FLUID)
                    .build());
        } else if (!isUnitCube(model.parent())) {
            String geoName = context.generated().geometryId(context.mod().id(), geometryKey);

            if (empty) {
                // Dont warn for particle-only models as they are intentionally empty
                if (model.parent() != null && !model.parent().asString().equals("minecraft:block/block")) {
                    context.logger().warn("Missing block model for block {}", blockLocation);
                }
                geoName = GeoUtil.EMPTY_GEOMETRY;
            }

            var geometry = GeometryComponent.builder().identifier(geoName).culling(cullingRules.culling(geometryKey));
            var plan = multipartPlans.get(blockLocation);
            if (plan != null && plan.shared() == definition) geometry.boneVisibility(plan.visibility());
            componentsBuilder.geometry(geometry.build());
        } else if (hidesSameBlock(state)) {
            componentsBuilder.geometry(GeometryComponent.builder()
                    .identifier(GeoUtil.CUBE_GEOMETRY).culling(CullingRules.CUBE)
                    .build());
        } else {
            componentsBuilder.geometry(GeometryComponent.builder()
                    .identifier("minecraft:geometry.full_block")
                    .build());
        }

        // Override the base boxes if this state differs
        BoxComponent selectionBox = BedrockBoxes.selection(BlockFallback.shape(context, blockLocation, state, false), rotX, rotY);
        List<BoxComponent> collisionBox = BedrockBoxes.collision(BlockFallback.shape(context, blockLocation, state, true), rotX, rotY);
        if (!selectionBox.equals(baseSelectionBox)) {
            componentsBuilder.selectionBox(selectionBox);
        }
        if (!collisionBox.equals(baseCollisionBox)) {
            componentsBuilder.collisionBoxes(collisionBox);
        }

        // Override light emission if this state differs
        if (state.getLightEmission() != defaultState.getLightEmission()) {
            componentsBuilder.lightEmission(state.getLightEmission());
        }

        Block block = state.getBlock();
        // Tint colours are registered client side, so guess based on the block type
        String tintMethod = block instanceof LeavesBlock ? "default_foliage" : "grass";

        Materials materials = context.storage().materials();
        Materials.Material material = materials.material(key.toString());

        if (fluid && material != null && !material.textures().isEmpty()) {
            addFluidMaterials(context, componentsBuilder, material, renderMethod, model);
        } else if (material != null && !material.textures().isEmpty()) {
            // Add a default texture, can be replaced by the below (I think)
            Map.Entry<String, String> firstEntry = material.textures().entrySet().iterator().next();

            componentsBuilder.materialInstance("*", createMaterialInstance(state, firstEntry.getKey(), firstEntry.getValue(), renderMethod, model, material.tinted(firstEntry.getKey()) ? tintMethod : null));

            Map<String, String> faceMapping = getFaceMapping(model.parent());
            if (!faceMapping.isEmpty()) {
                for (Map.Entry<String, String> face : faceMapping.entrySet()) {
                    if (!material.textures().containsKey(face.getValue())) continue;

                    componentsBuilder.materialInstance(face.getKey(), createMaterialInstance(state, face.getValue(), material.textures().get(face.getValue()), renderMethod, model, material.tinted(face.getValue()) ? tintMethod : null));
                }
            } else {
                for (Map.Entry<String, String> entry : material.textures().entrySet()) {
                    String materialKey = entry.getKey();

                    if (materialKey.equals(WaystoneRunes.MATERIAL) && blockLocation.getNamespace().equals("waystones")) {
                        String runeTexture = runes.texture(blockLocation, state, active);
                        componentsBuilder.materialInstance(materialKey, MaterialInstance.builder()
                                .texture(runeTexture).renderMethod(renderMethod)
                                .faceDimming(!active && runes.personal(blockLocation))
                                .ambientOcclusionExponent(0f).build());
                        continue;
                    }
                    // Bedrock uses "*" for the particle texture
                    if ("particle".equals(materialKey)) {
                        materialKey = "*";
                    }

                    componentsBuilder.materialInstance(materialKey, createMaterialInstance(state, entry.getKey(), entry.getValue(), renderMethod, model, material.tinted(entry.getKey()) ? tintMethod : null));
                }
            }
        } else if (!empty) {
            componentsBuilder.materialInstance("*", createMaterialInstance(PackUtil.getTextureName(key.toString()), renderMethod, model, null, false));
            context.logger().warn("Could not find material for block {}", key);
        }
        return componentsBuilder;
    }

    @Nullable
    private ModelDefinition getModel(PackPreProcessContext<?> context, Identifier blockLocation, BlockState state) {
        StateDefinition definition = this.blockStates.get(blockLocation.toString());
        if (definition == null) {
            if (state == state.getBlock().defaultBlockState()) context.logger().debug("No parsed blockstate for {}", blockLocation);
            return null;
        }
        var packState = definition.state();
        var values = StateConditions.properties(state);
        MultiVariant variant = StateConditions.variant(values, packState.variants());
        if (variant == null && !packState.multipart().isEmpty()) {
            var parts = StateConditions.parts(values, packState.multipart());
            if (parts.size() != 1) {
                var plan = multipartPlans.get(blockLocation);
                if (plan != null) return plan.select(context, packState.key(), parts);
                return CompositeModels.multipart(context, packState.key(), parts);
            }
            variant = MultiVariant.of(parts.getFirst());
        }
        if (variant == null || variant.variants().isEmpty()) return null;
        Key modelKey = variant.variants().getFirst().model();
        var model = CompositeModels.find(definition.modelProvider(), modelKey);
        if (model == null) {
            context.logger().warn("Missing model {} for block {}", modelKey, blockLocation);
            return null;
        }
        return new ModelDefinition(model, variant.variants());
    }

    /**
     * Gets the Bedrock render method for a block from the most transparent texture across all of its states.
     * <p>
     * Bedrock requires every material instance of a block to use the same render method,
     * including across permutations, so this is worked out once per block.
     * @see <a href="https://wiki.bedrock.dev/blocks/block-visuals-intro#render-methods">Render methods</a>
     *
     * @param block the block
     * @param stateModels the model for each block state
     * @param materials the materials to look up each model's textures in
     * @param textureTransparency the transparency of each non-opaque block texture
     * @return the render method
     */
    private static String getRenderMethod(@NotNull Block block, @NotNull Map<BlockState, Model> stateModels, @NotNull Materials materials, @NotNull Map<String, ImageUtil.Transparency> textureTransparency) {
        ImageUtil.Transparency transparency = ImageUtil.Transparency.OPAQUE;
        boolean occludes = true;
        boolean cross = false;

        for (Map.Entry<BlockState, Model> entry : stateModels.entrySet()) {
            // Distance-based methods draw every state opaque far away, so only use them if every state occludes
            occludes &= entry.getKey().canOcclude();

            Model model = entry.getValue();
            String parent = model.parent() == null ? null : model.parent().value();
            cross |= "block/cross".equals(parent) || "block/tinted_cross".equals(parent);

            Materials.Material material = materials.material(model.key().toString());
            if (material == null) {
                continue;
            }

            for (String texture : material.textures().values()) {
                ImageUtil.Transparency textureValue = textureTransparency.getOrDefault(texture, ImageUtil.Transparency.OPAQUE);
                if (textureValue.compareTo(transparency) > 0) {
                    transparency = textureValue;
                }
            }
        }

        if (transparency == ImageUtil.Transparency.TRANSLUCENT) {
            return "blend";
        }

        if (block instanceof LeavesBlock) {
            return "alpha_test_to_opaque";
        }

        if (transparency == ImageUtil.Transparency.CUTOUT) {
            return occludes ? "alpha_test_single_sided_to_opaque" : "alpha_test_single_sided"; // E.g. overlays, or plants and doors
        }

        return cross ? "alpha_test_single_sided" : "opaque";
    }

    /**
     * Add the material instances for a fluid block
     * <p>
     * Fluid textures are registered client side, so guess them from the particle texture.
     *
     * @param context the resolved textures for the installed packs
     * @param componentsBuilder the components builder to add the material instances to
     * @param material the fluid block model's material
     * @param renderMethod the render method of the block
     * @param model the fluid block model
     */
    private static void addFluidMaterials(@NotNull PackContext<BlockPackModule> context,
            @NotNull CustomBlockComponents.Builder componentsBuilder, @NotNull Materials.Material material,
            @NotNull String renderMethod, @NotNull Model model) {
        String still = material.textures().getOrDefault("particle", material.textures().values().iterator().next());
        String flow = FluidTextures.flow(still, key -> context.texture(key) != null);

        String stillName = PackUtil.getTextureName(still);
        componentsBuilder.materialInstance("*", createMaterialInstance(PackUtil.getTextureName(flow), renderMethod, model, null, false));
        componentsBuilder.materialInstance("up", createMaterialInstance(stillName, renderMethod, model, null, false));
        componentsBuilder.materialInstance("down", createMaterialInstance(stillName, renderMethod, model, null, false));
    }

    /**
     * Creates the material instance for a texture slot of a block state, using its texture variations if it has any.
     */
    private MaterialInstance createMaterialInstance(@NotNull BlockState state, @NotNull String slot, @NotNull String texture,
                                                    @NotNull String renderMethod, @NotNull Model model, @Nullable String tintMethod) {
        String variationsId = this.textureVariations.variationsId(state, slot);
        return createMaterialInstance(variationsId != null ? variationsId : PackUtil.getTextureName(texture), renderMethod, model, tintMethod, variationsId != null);
    }

    private static MaterialInstance createMaterialInstance(@NotNull String texture, @NotNull String renderMethod, @NotNull Model model, @Nullable String tintMethod, boolean textureVariation) {
        return MaterialInstance.builder()
                .texture(texture)
                .renderMethod(renderMethod)
                .faceDimming(true)
                .ambientOcclusionExponent(model.ambientOcclusion() ? 1.0f : 0.0f)
                .tintMethod(tintMethod)
                // Without this the client always uses the first texture of a variations entry
                .textureVariation(textureVariation)
                .build();
    }

    private static void markTinted(@NotNull Map<String, ModelTexture> textures, @NotNull String key, @NotNull Set<String> tinted) {
        if (!tinted.add(key)) {
            return;
        }

        // Texture references the value of another texture
        ModelTexture value = textures.get(key);
        if (value != null && value.reference() != null) {
            markTinted(textures, value.reference(), tinted);
        }
    }

    private static boolean hidesSameBlock(BlockState state) {
        try {
            for (var direction : Direction.values()) {
                if (!state.skipRendering(state, direction)) return false;
            }
            return true;
        } catch (RuntimeException | LinkageError clientOnly) {
            // Some mod render hooks require client classes on a dedicated server.
            return false;
        }
    }

    private boolean isUnitCube(Key parent) {
        if (parent == null) {
            return false;
        }
        return parent.namespace().equals("minecraft") && (parent.value().startsWith("block/cube") || parent.value().startsWith("block/orientable"));
    }

    /**
     * Get the face mapping for the given parent model.
     * This is due to some cube models having texture names bedrock doesn't understand.
     *
     * @param parent The parent model
     * @return The face mapping if any
     */
    private Map<String, String> getFaceMapping(Key parent) {
        // Destination <- Source
        Map<String, String> mapping = new HashMap<>();
//        {{
//            put("*", "particle");
//            put("up", "up");
//            put("down", "down");
//            put("north", "north");
//            put("south", "south");
//            put("west", "west");
//            put("east", "east");
//        }};

        // No parent, so return empty
        if (parent == null) {
            return mapping;
        }

        if ("block/cube_all".equals(parent.value())) {
            mapping.put("*", "all");
        } else if ("block/cube_bottom_top".equals(parent.value())) {
            mapping.put("*", "side");
            mapping.put("up", "top");
            mapping.put("down", "bottom");
            mapping.put("north", "side");
            mapping.put("south", "side");
            mapping.put("west", "side");
            mapping.put("east", "side");
        } else if ("block/cube_column".equals(parent.value())) {
            mapping.put("*", "side");
            mapping.put("up", "end");
            mapping.put("down", "end");
            mapping.put("north", "side");
            mapping.put("south", "side");
            mapping.put("west", "side");
            mapping.put("east", "side");
        }

        return mapping;
    }

    static JavaBoundingBox[] javaCollision(VoxelShape shape) {
        List<AABB> boxes = shape.toAabbs();
        JavaBoundingBox[] result = new JavaBoundingBox[boxes.size()];
        for (int i = 0; i < boxes.size(); i++) {
            AABB box = boxes.get(i);
            result[i] = new JavaBoundingBox((box.minX + box.maxX) / 2,
                    (box.minY + box.maxY) / 2, (box.minZ + box.maxZ) / 2,
                    box.maxX - box.minX, box.maxY - box.minY, box.maxZ - box.minZ);
        }
        return result;
    }

}
