package padej.bard.screen;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import padej.bard.game.Note;
import padej.bard.game.RhythmGame;

public class RhythmGameScreen extends Screen {
    private RhythmGame game;
    private long lastUpdateTime;
    
    // Константы для отображения
    private static final int LANE_WIDTH = 80;
    private static final int LANE_HEIGHT = 500;
    private static final int LANES_START_X = 200;
    private static final int NOTE_SIZE = 60;
    
    // Новые цвета для клавиш
    private static final int[] LANE_COLORS = {
        0xe91e63, // Z - красный
        0x2ecc71, // X - зеленый
        0xf1c40f, // C - желтый
        0x34dadb, // M - голубой
        0xa582ed, // , - фиолетовый
        0x3574f0  // . - синий
    };
    
    private static final String[] KEY_LABELS = {"Z", "X", "C", "M", "<", ">"};
    
    // Текстуры нот
    private static final Identifier[] NOTE_TEXTURES = {
        Identifier.of("bard", "textures/notes/note_0.png"), // Z
        Identifier.of("bard", "textures/notes/note_1.png"), // X
        Identifier.of("bard", "textures/notes/note_2.png"), // C
        Identifier.of("bard", "textures/notes/note_3.png"), // M
        Identifier.of("bard", "textures/notes/note_4.png"), // ,
        Identifier.of("bard", "textures/notes/note_5.png")  // .
    };
    
    private static GameOptions options = MinecraftClient.getInstance().options;
    private static int saveFPS;
    private static boolean saveVSync;

    public RhythmGameScreen() {
        super(Text.of("Rhythm Game"));
        this.game = new RhythmGame();
        this.lastUpdateTime = System.nanoTime();
    }

    @Override
    protected void init() {
        super.init();
        
        // Сохраняем текущие настройки и устанавливаем фиксированный FPS
        saveFPS = options.getMaxFps().getValue();
        saveVSync = options.getEnableVsync().getValue();
        options.getMaxFps().setValue(100); // Фиксированный 100 FPS
        options.getEnableVsync().setValue(false); // Отключаем VSync
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);

        updateGame();
        renderGameField(context);
        renderNotes(context, delta);
        renderUI(context);
    }
    
    private void updateGame() {
        long currentTime = System.nanoTime();
        float deltaTime = (currentTime - lastUpdateTime) / 1_000_000_000.0f; // Конвертируем в секунды
        lastUpdateTime = currentTime;
        
        deltaTime = Math.min(deltaTime, 1.0f / 30.0f);
        
        game.update(deltaTime);
    }
    
    private void renderGameField(DrawContext context) {
        for (int i = 0; i < 6; i++) {
            int x = LANES_START_X + i * LANE_WIDTH;
            int color = LANE_COLORS[i];
            
            context.fill(x, 50, x + LANE_WIDTH - 5, 50 + LANE_HEIGHT,
                        (color & 0xFFFFFF) | 0x30000000);
            
            context.fill(x, 50, x + 2, 50 + LANE_HEIGHT, 0xFFFFFFFF);
            context.fill(x + LANE_WIDTH - 5, 50, x + LANE_WIDTH - 3, 50 + LANE_HEIGHT, 0xFFFFFFFF);
        }
        
        // Зона попадания - делаем её более заметной
        int hitZoneY = (int) game.getHitZoneY();
        
        // Основная зона попадания (желтая)
        context.fill(LANES_START_X, hitZoneY - 5, 
                    LANES_START_X + 6 * LANE_WIDTH - 5, hitZoneY + 5, 0xFFFFFF00);
        
        // Perfect зона (зеленая)
        context.fill(LANES_START_X, hitZoneY - 15, 
                    LANES_START_X + 6 * LANE_WIDTH - 5, hitZoneY - 10, 0xFF00FF00);
        context.fill(LANES_START_X, hitZoneY + 10, 
                    LANES_START_X + 6 * LANE_WIDTH - 5, hitZoneY + 15, 0xFF00FF00);
        
        // Good зона (оранжевая)
        context.fill(LANES_START_X, hitZoneY - 30, 
                    LANES_START_X + 6 * LANE_WIDTH - 5, hitZoneY - 25, 0xFFFF8800);
        context.fill(LANES_START_X, hitZoneY + 25, 
                    LANES_START_X + 6 * LANE_WIDTH - 5, hitZoneY + 30, 0xFFFF8800);
        
        // Подписи клавиш
        for (int i = 0; i < 6; i++) {
            int x = LANES_START_X + i * LANE_WIDTH + LANE_WIDTH / 2;
            context.drawCenteredTextWithShadow(this.textRenderer, KEY_LABELS[i], 
                                             x, hitZoneY + 20, 0xFFFFFFFF);
        }
    }
    
    private void renderNotes(DrawContext context, float delta) {
        for (Note note : game.getNotes()) {
            if (note.shouldRemove()) continue;
            
            int laneX = LANES_START_X + note.getType().getLane() * LANE_WIDTH;
            int noteX = laneX + (LANE_WIDTH - NOTE_SIZE) / 2;
            float noteY = note.getCurrentY();
            
            // Используем точные float координаты для плавного рендеринга
            int renderY = Math.round(noteY); // Округляем для четкости
            
            try {
                // Пытаемся рендерить ноту с текстурой
                Identifier noteTexture = NOTE_TEXTURES[note.getType().getLane()];
                context.drawTexture(RenderLayer::getGuiTextured, noteTexture, 
                                  noteX, renderY, 0, 0, NOTE_SIZE, NOTE_SIZE, NOTE_SIZE, NOTE_SIZE);
            } catch (Exception e) {
                // Fallback: рендерим цветной квадрат если текстура не загрузилась
                int color = note.getType().getColor() | 0xFF000000;
                context.fill(noteX, renderY, noteX + NOTE_SIZE, renderY + NOTE_SIZE, color);
                
                // Белая граница для fallback
                context.fill(noteX, renderY, noteX + NOTE_SIZE, renderY + 2, 0xFFFFFFFF);
                context.fill(noteX, renderY + NOTE_SIZE - 2, noteX + NOTE_SIZE, renderY + NOTE_SIZE, 0xFFFFFFFF);
                context.fill(noteX, renderY, noteX + 2, renderY + NOTE_SIZE, 0xFFFFFFFF);
                context.fill(noteX + NOTE_SIZE - 2, renderY, noteX + NOTE_SIZE, renderY + NOTE_SIZE, 0xFFFFFFFF);
            }
        }
        
        // Рендерим эффекты попаданий
        renderHitEffects(context, delta);
    }
    
    private void renderHitEffects(DrawContext context, float delta) {
        for (RhythmGame.HitEffect effect : game.getHitEffects()) {
            int laneX = LANES_START_X + effect.getLane() * LANE_WIDTH;
            int effectX = laneX + LANE_WIDTH / 2;
            int effectY = (int) effect.getY();
            
            context.getMatrices().push();
            
            // Применяем масштабирование и прозрачность
            float scale = effect.getScale();
            float alpha = effect.getAlpha();
            
            context.getMatrices().translate(effectX, effectY, 0);
            context.getMatrices().scale(scale, scale, 1.0f);
            
            // Цвет с альфа-каналом
            int color = effect.getType().getColor();
            int alphaColor = ((int)(alpha * 255) << 24) | (color & 0xFFFFFF);
            
            // Рендерим текст эффекта
            String text = effect.getType().getText();
            int textWidth = this.textRenderer.getWidth(text);
            context.drawTextWithShadow(this.textRenderer, text, 
                                     -textWidth / 2, -4, alphaColor);
            
            context.getMatrices().pop();
        }
    }
    
    private void renderUI(DrawContext context) {
        // Счет
        context.drawTextWithShadow(this.textRenderer, "Score: " + game.getScore(), 
                                 10, 10, 0xFFFFFFFF);
        
        // Комбо
        if (game.getCombo() > 0) {
            context.drawTextWithShadow(this.textRenderer, "Combo: " + game.getCombo(), 
                                     10, 25, 0xFFFFFF00);
        }
        
        // Статистика
        context.drawTextWithShadow(this.textRenderer, "Perfect: " + game.getPerfectHits(), 
                                 10, 45, 0xFF00FF00);
        context.drawTextWithShadow(this.textRenderer, "Good: " + game.getGoodHits(), 
                                 10, 60, 0xFFFFFF00);
        context.drawTextWithShadow(this.textRenderer, "OK: " + game.getOkHits(), 
                                 10, 75, 0xFFFF8800);
        context.drawTextWithShadow(this.textRenderer, "Miss: " + game.getMissedHits(), 
                                 10, 90, 0xFFFF0000);
        
        // FPS информация для отладки
        context.drawTextWithShadow(this.textRenderer, "FPS: 100 (Fixed)", 
                                 10, this.height - 20, 0xFF888888);
        
        // Инструкции
        context.drawCenteredTextWithShadow(this.textRenderer, 
                                         "Press Z, X, C, M, <, > when notes reach the yellow line!", 
                                         this.width / 2, this.height - 30, 0xFFFFFFFF);
        
        context.drawCenteredTextWithShadow(this.textRenderer, 
                                         "Press ESC to exit", 
                                         this.width / 2, this.height - 15, 0xFFAAAAAA);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.close();
            return true;
        }
        
        // Обрабатываем игровые клавиши
        boolean handled = game.handleKeyPress(keyCode);
        if (handled) {
            return true;
        }
        
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public void close() {
        // Восстанавливаем оригинальные настройки FPS
        options.getMaxFps().setValue(saveFPS);
        options.getEnableVsync().setValue(saveVSync);
        super.close();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
