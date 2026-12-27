package org.geysermc.hydraulic.block;

import net.kyori.adventure.key.Key;
import org.geysermc.hydraulic.pack.ModelAssets;
import org.junit.jupiter.api.Test;
import team.unnamed.creative.base.CubeFace;
import team.unnamed.creative.base.Vector3Float;
import team.unnamed.creative.blockstate.Condition;
import team.unnamed.creative.blockstate.MultiVariant;
import team.unnamed.creative.blockstate.Selector;
import team.unnamed.creative.blockstate.Variant;
import team.unnamed.creative.model.*;
import team.unnamed.creative.texture.TextureUV;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CompositeModelsTest {
    private final Key body = Key.key("test:block/body");
    private final Key branch = Key.key("test:block/branch");
    private final Variant centre = Variant.builder().model(body).build();
    private final Variant side = Variant.builder().model(branch).y(90).build();

    @Test
    void variantFallbackAndNestedMultipart() {
        var values = Map.of("axis", "z", "east", "low", "waterlogged", "false");
        var base = MultiVariant.of(centre);
        var part = MultiVariant.of(side, centre);
        assertSame(part, StateConditions.variant(values, Map.of("", base, "axis=z,waterlogged=false", part)));
        assertSame(base, StateConditions.variant(values, Map.of("", base, "axis=x", part)));
        assertEquals(List.of(centre, side), StateConditions.parts(values, List.of(
                Selector.of(base),
                Selector.of(Condition.and(Condition.match("axis", "!x|y"), Condition.or(
                        Condition.match("east", "low|tall"), Condition.match("missing", 42))), part),
                Selector.of(Condition.match("axis", "!x|z"), part),
                Selector.of(Condition.match("missing", "!false"), part),
                Selector.of(Condition.match("waterlogged", true), part))));
    }

    @Test
    void declarativeConditionsKeepGroupingAndNegation() {
        var condition = Condition.and(Condition.match("axis", "!x|z"), Condition.or(
                Condition.match("east", "low|tall"), Condition.match("waterlogged", true)));
        assertEquals("(!((axis=x) || (axis=z))) && (((east=low) || (east=tall)) || (waterlogged=true))",
                StateConditions.expression(condition, (key, value) -> key + "=" + value));
        assertEquals("1.0", StateConditions.expression(Condition.NONE, (k, v) -> fail()));
    }

    private Model model(Key id) {
        return Model.model().key(id).elements(Element.element().from(4, 0, 0).to(12, 8, 8)
                .addFace(CubeFace.NORTH, ElementFace.face(null, "#side", CubeFace.NORTH, 0, -1))
                .addFace(CubeFace.UP, ElementFace.face(TextureUV.uv(0, 0, .25f, .5f), "#side", null, 0, -1))
                .build()).textures(ModelTextures.builder()
                        .addVariable("side", ModelTexture.ofReference("actual"))
                        .addVariable("actual", ModelTexture.ofKey(id)).build()).build();
    }

    @Test
    void independentTexturesAndQuarterTurns() {
        var block = UvLockBaker.orient(model(body), 0, 0, false);
        var arm = UvLockBaker.orient(model(branch), 0, 90, false);
        var joined = CompositeModels.combine(CompositeModels.key(body, "test"), List.of(block, arm));
        assertEquals(2, joined.elements().size());
        var images = ModelAssets.variables(joined.textures());
        var first = joined.elements().getFirst().faces().get(CubeFace.NORTH);
        var second = joined.elements().getLast().faces().get(CubeFace.EAST);
        assertEquals(body, ModelAssets.resolve(images, first.texture()));
        assertEquals(branch, ModelAssets.resolve(images, second.texture()));
        assertEquals(CubeFace.EAST, second.cullFace());
        assertEquals(first.uv(), second.uv());
        assertEquals(90, joined.elements().getLast().faces().get(CubeFace.UP).rotation());
        assertEquals(new Vector3Float(8, 0, 4), joined.elements().getLast().from());
    }

    @Test
    void rotatingAroundAPivotRoundTrips() {
        Model m = model(body);
        var rotated = m.elements().getFirst().toBuilder().rotation(ElementRotation.builder()
                .origin(new Vector3Float(2, 3, 4)).rotation(new Vector3Float(22.5f, 0, 0)).build()).build();
        m = DefaultUvs.fill(m.toBuilder().elements(rotated).build());
        var arm = UvLockBaker.orient(m, 0, 90, false);
        assertEquals(new Vector3Float(12, 3, 2), arm.elements().getFirst().rotation().origin());
        assertEquals(22.5, arm.elements().getFirst().rotation().rotation().z());
        for (int i = 0; i < 3; i++) arm = UvLockBaker.orient(arm, 0, 90, false);
        assertEquals(m.elements(), arm.elements());
    }
}
