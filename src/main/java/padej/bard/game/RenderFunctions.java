package padej.bard.game;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;

import java.util.List;

public class RenderFunctions {
    private static final int LANE_WIDTH = 60;
    private static final int LANE_SPACING = 10;
    private static final int LANES_START_X = 300;
    private static final int[] LANE_COLORS = {0xFF00FF00, 0xFF0000FF, 0xFFFFFF00, 0xFFFF0000};
    private static final String[] LANE_KEYS = {"S", "D", "J", "K"};

    public static void renderCountdown(DrawContext context, int screenWidth, int screenHeight, double countdown) {
        int countdownInt = (int) Math.ceil(countdown);
        String text = countdownInt > 0 ? String.valueOf(countdownInt) : "GO!";

        int x = screenWidth / 2;
        int y = screenHeight / 2;

        context.drawText(
            net.minecraft.client.MinecraftClient.getInstance().textRenderer,
            text,
            x - 10,
            y,
            0xFFFFFFFF,
            true
        );
    }

    public static void renderLanes(DrawContext context, int screenHeight, List<Boolean> keyStates) {
        for (int i = 0; i < 4; i++) {
            int x = LANES_START_X + i * (LANE_WIDTH + LANE_SPACING);
            int color = keyStates.get(i) ? 0x88FFFFFF : 0x44FFFFFF;

            context.fill(x, 0, x + LANE_WIDTH, screenHeight, color);

            context.drawBorder(x, 0, LANE_WIDTH, screenHeight, 0xFFFFFFFF);
        }
    }

    public static void renderHitZone(DrawContext context) {
        int hitZoneY = (int) GameLogic.getHitZoneY();
        int startX = LANES_START_X;
        int endX = LANES_START_X + 4 * (LANE_WIDTH + LANE_SPACING) - LANE_SPACING;

        context.fill(startX, hitZoneY - 3, endX, hitZoneY + 3, 0xFFFFFFFF);
    }

    public static void renderNotes(DrawContext context, List<Note> notes, float tickDelta) {
        notes.stream()
            .filter(note -> !note.isHit())
            .forEach(note -> renderNote(context, note, tickDelta));
    }

    private static void renderNote(DrawContext context, Note note, float tickDelta) {
        int lane = note.type().getLane();
        float baseX = LANES_START_X + lane * (LANE_WIDTH + LANE_SPACING) + 5;

        float interpolatedY = MathHelper.lerp(
            tickDelta,
            note.previousYPosition(),
            note.yPosition()
        );

        int color = LANE_COLORS[lane];

        var matrices = context.getMatrices();
        matrices.push();
        matrices.translate(baseX, interpolatedY - 10, 0);

        context.fill(0, 0, LANE_WIDTH - 10, 20, color);
        context.drawBorder(0, 0, LANE_WIDTH - 10, 20, 0xFFFFFFFF);

        matrices.pop();
    }

    public static void renderLaneLabels(DrawContext context, int screenHeight) {
        int labelY = (int) GameLogic.getHitZoneY() + 40;
        var textRenderer = net.minecraft.client.MinecraftClient.getInstance().textRenderer;

        for (int i = 0; i < 4; i++) {
            int x = LANES_START_X + i * (LANE_WIDTH + LANE_SPACING) + LANE_WIDTH / 2;
            String key = LANE_KEYS[i];

            context.drawText(
                textRenderer,
                key,
                x - textRenderer.getWidth(key) / 2,
                labelY,
                0xFFFFFFFF,
                true
            );
        }
    }

    public static void renderScore(DrawContext context, int score, int combo) {
        var textRenderer = net.minecraft.client.MinecraftClient.getInstance().textRenderer;

        context.drawText(
            textRenderer,
            "Score: " + score,
            10,
            10,
            0xFFFFFFFF,
            true
        );

        if (combo > 0) {
            context.drawText(
                textRenderer,
                "Combo: " + combo,
                10,
                25,
                0xFFFFFF00,
                true
            );
        }
    }
}
