package padej.bard.util;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public class Render3D {
    public static void draw(WorldRenderContext context) {
        MatrixStack matrix = context.matrixStack();
        Camera camera = context.camera();
        VertexConsumerProvider vcp = context.consumers();

        // Смещение относительно камеры
        matrix.push();
        matrix.translate(-camera.getPos().x, -camera.getPos().y, -camera.getPos().z);
        
        drawCube(
                matrix, vcp,
                new BlockPos(0, 0 ,0), 1.0f, 0x80_FF0000
        );
        
        matrix.pop();
    }
    
    /**
     * Рисует куб в центре указанного блока с контуром и заполненными сторонами
     * @param matrices MatrixStack для трансформаций
     * @param vcp VertexConsumerProvider для получения буферов рендеринга
     * @param pos позиция блока
     * @param scale размер куба (1.0f = полный размер блока)
     * @param color цвет в формате ARGB
     */
    public static void drawCube(MatrixStack matrices, VertexConsumerProvider vcp, BlockPos pos, float scale, int color) {
        // Извлекаем компоненты цвета из ARGB
        float alpha = ((color >> 24) & 0xFF) / 255.0f;
        float red = ((color >> 16) & 0xFF) / 255.0f;
        float green = ((color >> 8) & 0xFF) / 255.0f;
        float blue = (color & 0xFF) / 255.0f;
        
        // Центр блока
        double centerX = pos.getX() + 0.5;
        double centerY = pos.getY() + 0.5;
        double centerZ = pos.getZ() + 0.5;
        
        // Половина размера куба
        double halfSize = scale * 0.5;
        
        // Координаты куба
        double minX = centerX - halfSize;
        double minY = centerY - halfSize;
        double minZ = centerZ - halfSize;
        double maxX = centerX + halfSize;
        double maxY = centerY + halfSize;
        double maxZ = centerZ + halfSize;
        
        // Рисуем заполненные полупрозрачные стороны
        VertexConsumer filledBuffer = vcp.getBuffer(EspRenderLayer.getDebugQuads());
        drawFilledCubeSides(matrices, filledBuffer, (float)minX, (float)minY, (float)minZ, (float)maxX, (float)maxY, (float)maxZ, red, green, blue, alpha);
        
        // Рисуем контур из линий (непрозрачный)
        VertexConsumer lineBuffer = vcp.getBuffer(EspRenderLayer.getLines());
        VertexRendering.drawBox(matrices, lineBuffer, minX, minY, minZ, maxX, maxY, maxZ, red, green, blue, 1.0f);
    }
    
    /**
     * Рисует заполненные стороны куба
     */
    private static void drawFilledCubeSides(MatrixStack matrices, VertexConsumer vertexConsumer, float minX, float minY, float minZ, float maxX, float maxY, float maxZ, float red, float green, float blue, float alpha) {
        // Рисуем каждую сторону куба
        VertexRendering.drawSide(matrices, vertexConsumer, Direction.DOWN, minX, minY, minZ, maxX, maxY, maxZ, red, green, blue, alpha);
        VertexRendering.drawSide(matrices, vertexConsumer, Direction.UP, minX, minY, minZ, maxX, maxY, maxZ, red, green, blue, alpha);
        VertexRendering.drawSide(matrices, vertexConsumer, Direction.NORTH, minX, minY, minZ, maxX, maxY, maxZ, red, green, blue, alpha);
        VertexRendering.drawSide(matrices, vertexConsumer, Direction.SOUTH, minX, minY, minZ, maxX, maxY, maxZ, red, green, blue, alpha);
        VertexRendering.drawSide(matrices, vertexConsumer, Direction.WEST, minX, minY, minZ, maxX, maxY, maxZ, red, green, blue, alpha);
        VertexRendering.drawSide(matrices, vertexConsumer, Direction.EAST, minX, minY, minZ, maxX, maxY, maxZ, red, green, blue, alpha);
    }
}