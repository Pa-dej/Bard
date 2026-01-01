package padej.bard.util;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import java.util.OptionalDouble;

public class EspRenderLayer {
    private static final RenderLayer.MultiPhase DEBUG_QUADS;
    private static final RenderLayer.MultiPhase LINES;

    public static RenderLayer getDebugQuads() {
        return DEBUG_QUADS;
    }

    public static RenderLayer getLines() {
        return LINES;
    }

    static {
        DEBUG_QUADS = RenderLayer.of("debug_quads",
                VertexFormats.POSITION_COLOR,
                VertexFormat.DrawMode.QUADS,
                1536,
                false,
                true,
                RenderLayer.MultiPhaseParameters
                        .builder()
                        .program(RenderPhase.POSITION_COLOR_PROGRAM)
                        .transparency(RenderPhase.TRANSLUCENT_TRANSPARENCY)
                        .cull(RenderPhase.DISABLE_CULLING)
                        .depthTest(RenderPhase.ALWAYS_DEPTH_TEST)
                        .build(false));
        LINES = RenderLayer.of("lines",
                VertexFormats.LINES,
                VertexFormat.DrawMode.LINES,
                1536,
                RenderLayer.MultiPhaseParameters
                        .builder()
                        .program(RenderPhase.LINES_PROGRAM)
                        .lineWidth(
                                new RenderPhase.LineWidth(OptionalDouble.empty())
                        )
                        .layering(RenderPhase.VIEW_OFFSET_Z_LAYERING)
                        .transparency(RenderPhase.TRANSLUCENT_TRANSPARENCY)
                        .target(RenderPhase.ITEM_ENTITY_TARGET)
                        .writeMaskState(RenderPhase.ALL_MASK)
                        .cull(RenderPhase.DISABLE_CULLING)
                        .build(false));
    }
}
