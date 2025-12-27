package padej.bard.screen;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import padej.bard.game.LoopLine;
import padej.bard.game.Note;
import padej.bard.game.NoteParticle;
import padej.bard.game.RhythmGame;

public class RhythmGameScreen extends Screen {
    private RhythmGame game;
    private long lastUpdateTime;
    
    // Константы для отображения
    private static final int LANE_WIDTH = 80;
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
    
    public RhythmGameScreen(String songName) {
        this(songName, 4); // По умолчанию 4 дорожки
    }
    
    public RhythmGameScreen(String songName, int laneCount) {
        super(Text.of(songName != null ? "Rhythm Game - " + songName + " (" + laneCount + " lanes)" : "Rhythm Game"));
        this.game = new RhythmGame(songName, laneCount);
        this.lastUpdateTime = System.nanoTime();
    }

    @Override
    protected void init() {
        super.init();
        
        // Передаем ширину экрана в игру для правильного расчета позиций частиц
        game.setScreenWidth(this.width);
        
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
        renderLoopLines(context); // Рендерим линии зацикливания перед нотами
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
        int laneCount = game.getLaneCount();
        int startX = calculateLanesStartX(laneCount);
        
        // ИСПРАВЛЕНО: Столбики на весь экран с подсветкой при нажатии
        for (int i = 0; i < laneCount; i++) {
            int x = startX + i * LANE_WIDTH;
            int color = getLaneColor(i, laneCount);
            
            // Определяем тип ноты для этой дорожки
            Note.NoteType noteType = getNoteTypeForLaneIndex(i, laneCount);
            
            // Увеличиваем яркость дорожки при нажатии клавиши
            int backgroundColor;
            if (game.isKeyHighlighted(noteType)) {
                // Более яркий фон при нажатии (60% прозрачности)
                backgroundColor = (color & 0xFFFFFF) | 0x60000000;
            } else {
                // Обычный фон (30% прозрачности)
                backgroundColor = (color & 0xFFFFFF) | 0x30000000;
            }
            
            // Рендерим столбик на всю высоту экрана
            context.fill(x, 0, x + LANE_WIDTH - 5, this.height, backgroundColor);
        }
        
        // Зона попадания - делаем её более заметной
        int hitZoneY = (int) game.getHitZoneY();
        int totalWidth = laneCount * LANE_WIDTH - 5;
        
        // Основная зона попадания (желтая)
        context.fill(startX, hitZoneY - 5, 
                    startX + totalWidth, hitZoneY + 5, 0xFFFFFF00);
        
        // Perfect зона (зеленая)
        context.fill(startX, hitZoneY - 15, 
                    startX + totalWidth, hitZoneY - 10, 0xFF00FF00);
        context.fill(startX, hitZoneY + 10, 
                    startX + totalWidth, hitZoneY + 15, 0xFF00FF00);
        
        // Good зона (оранжевая)
        context.fill(startX, hitZoneY - 30, 
                    startX + totalWidth, hitZoneY - 25, 0xFFFF8800);
        context.fill(startX, hitZoneY + 25, 
                    startX + totalWidth, hitZoneY + 30, 0xFFFF8800);
        
        // ИСПРАВЛЕНО: Подписи клавиш с подсветкой при нажатии
        for (int i = 0; i < laneCount; i++) {
            int x = startX + i * LANE_WIDTH + LANE_WIDTH / 2;
            String keyLabel = getLaneKeyLabel(i, laneCount);
            
            // Определяем тип ноты для этой дорожки
            Note.NoteType noteType = getNoteTypeForLaneIndex(i, laneCount);
            
            // Выбираем цвет: белый если клавиша нажата, иначе цвет дорожки
            int labelColor;
            if (game.isKeyHighlighted(noteType)) {
                labelColor = 0xFFFFFFFF; // Белый цвет при нажатии
            } else {
                labelColor = getLaneColor(i, laneCount) | 0xFF000000; // Цвет дорожки
            }
            
            // Рендерим увеличенный текст (масштаб 2x)
            context.getMatrices().push();
            context.getMatrices().translate(x, hitZoneY + 35, 0);
            context.getMatrices().scale(2.0f, 2.0f, 1.0f);
            context.drawCenteredTextWithShadow(this.textRenderer, keyLabel, 
                                             0, 0, labelColor);
            context.getMatrices().pop();
        }
    }
    
    /**
     * Вычисляет стартовую X позицию для центрирования дорожек по горизонтали
     */
    private int calculateLanesStartX(int laneCount) {
        // Центрируем дорожки по горизонтали экрана
        int totalLanesWidth = laneCount * LANE_WIDTH;
        return (this.width - totalLanesWidth) / 2;
    }
    
    /**
     * Получает цвет дорожки в зависимости от режима
     */
    private int getLaneColor(int laneIndex, int laneCount) {
        if (laneCount == 4) {
            // 4 дорожки: X(зеленый), C(желтый), M(голубой), <(фиолетовый)
            return switch (laneIndex) {
                case 0 -> 0x2ecc71; // X - зеленый
                case 1 -> 0xf1c40f; // C - желтый  
                case 2 -> 0x34dadb; // M - голубой
                case 3 -> 0xa582ed; // < - фиолетовый
                default -> LANE_COLORS[0];
            };
        } else {
            // 6 дорожек - используем оригинальные цвета
            return LANE_COLORS[laneIndex];
        }
    }
    
    /**
     * Получает тип ноты для индекса дорожки
     */
    private Note.NoteType getNoteTypeForLaneIndex(int laneIndex, int laneCount) {
        if (laneCount == 4) {
            // 4 дорожки: X, C, M, <
            return switch (laneIndex) {
                case 0 -> Note.NoteType.X;
                case 1 -> Note.NoteType.C;
                case 2 -> Note.NoteType.M;
                case 3 -> Note.NoteType.COMMA; // <
                default -> Note.NoteType.X;
            };
        } else {
            // 6 дорожек: Z, X, C, M, <, >
            return switch (laneIndex) {
                case 0 -> Note.NoteType.Z;
                case 1 -> Note.NoteType.X;
                case 2 -> Note.NoteType.C;
                case 3 -> Note.NoteType.M;
                case 4 -> Note.NoteType.COMMA;
                case 5 -> Note.NoteType.PERIOD;
                default -> Note.NoteType.Z;
            };
        }
    }
    
    /**
     * Получает подпись клавиши для дорожки
     */
    private String getLaneKeyLabel(int laneIndex, int laneCount) {
        if (laneCount == 4) {
            // 4 дорожки: X, C, M, <
            return switch (laneIndex) {
                case 0 -> "X";
                case 1 -> "C";
                case 2 -> "M";
                case 3 -> "<";
                default -> "?";
            };
        } else {
            // 6 дорожек - используем оригинальные подписи
            return KEY_LABELS[laneIndex];
        }
    }
    
    /**
     * Получает индекс дорожки для типа ноты в зависимости от режима
     */
    private int getLaneIndexForNoteType(Note.NoteType noteType, int laneCount) {
        if (laneCount == 4) {
            // 4 дорожки: X=0, C=1, M=2, <=3
            return switch (noteType) {
                case X -> 0;
                case C -> 1;
                case M -> 2;
                case COMMA -> 3; // <
                default -> 0; // Fallback
            };
        } else {
            // 6 дорожек - используем оригинальные индексы
            return noteType.getLane();
        }
    }
    
    /**
     * ИСПРАВЛЕНО: Рендерит тонкие серые линии зацикливания
     */
    private void renderLoopLines(DrawContext context) {
        int laneCount = game.getLaneCount();
        int startX = calculateLanesStartX(laneCount);
        int totalWidth = laneCount * LANE_WIDTH - 5;
        
        for (LoopLine loopLine : game.getLoopLines()) {
            if (loopLine.shouldRemove()) continue;
            
            float lineY = loopLine.getCurrentY();
            int renderY = Math.round(lineY);
            
            // Получаем цвет и прозрачность линии
            int baseColor = loopLine.getColor();
            float alpha = loopLine.getAlpha();
            
            // Применяем прозрачность к цвету
            int alphaValue = Math.round(alpha * 255);
            int colorWithAlpha = (baseColor & 0x00FFFFFF) | (alphaValue << 24);
            
            // ИСПРАВЛЕНО: Рендерим очень тонкую линию (1 пиксель)
            context.fill(startX, renderY, startX + totalWidth, renderY + 1, colorWithAlpha);
        }
    }
    
    private void renderNotes(DrawContext context, float delta) {
        int laneCount = game.getLaneCount();
        int startX = calculateLanesStartX(laneCount);
        
        for (Note note : game.getNotes()) {
            if (note.shouldRemove()) continue;
            
            int laneX = startX + getLaneIndexForNoteType(note.getType(), laneCount) * LANE_WIDTH;
            int noteX = laneX + (LANE_WIDTH - NOTE_SIZE) / 2;
            float noteY = note.getCurrentY();
            
            // Используем точные float координаты для плавного рендеринга
            int renderY = Math.round(noteY); // Округляем для четкости
            
            // Применяем анимацию исчезновения
            if (note.isDisappearing()) {
                context.getMatrices().push();
                
                float scale = note.getScale();
                float alpha = note.getAlpha();
                
                // Центрируем масштабирование
                float centerX = noteX + NOTE_SIZE / 2.0f;
                float centerY = renderY + NOTE_SIZE / 2.0f;
                
                context.getMatrices().translate(centerX, centerY, 0);
                context.getMatrices().scale(scale, scale, 1.0f);
                context.getMatrices().translate(-centerX, -centerY, 0);
                
                // Рендерим с прозрачностью
                renderNoteWithAlpha(context, note, noteX, renderY, alpha);
                
                context.getMatrices().pop();
            } else {
                // Обычный рендеринг
                renderNoteWithAlpha(context, note, noteX, renderY, 1.0f);
            }
        }
        
        // Рендерим партиклы
        renderParticles(context, delta);
    }
    
    private void renderNoteWithAlpha(DrawContext context, Note note, int noteX, int renderY, float alpha) {
        try {
            // Пытаемся рендерить ноту с текстурой
            Identifier noteTexture = NOTE_TEXTURES[note.getType().getLane()];
            
            if (alpha < 1.0f) {
                // Для прозрачности используем цветной квадрат с альфа-каналом
                int color = note.getType().getColor();
                int alphaColor = ((int)(alpha * 255) << 24) | (color & 0xFFFFFF);
                context.fill(noteX, renderY, noteX + NOTE_SIZE, renderY + NOTE_SIZE, alphaColor);
            } else {
                // Обычный рендеринг текстуры
                context.drawTexture(RenderLayer::getGuiTextured, noteTexture, 
                                  noteX, renderY, 0, 0, NOTE_SIZE, NOTE_SIZE, NOTE_SIZE, NOTE_SIZE);
            }
        } catch (Exception e) {
            // Fallback: рендерим цветной квадрат если текстура не загрузилась
            int color = note.getType().getColor();
            int alphaColor = ((int)(alpha * 255) << 24) | (color & 0xFFFFFF);
            context.fill(noteX, renderY, noteX + NOTE_SIZE, renderY + NOTE_SIZE, alphaColor);
        }
    }
    
    private void renderParticles(DrawContext context, float delta) {
        for (NoteParticle particle : game.getParticles()) {
            int x = Math.round(particle.getX());
            int y = Math.round(particle.getY());
            int size = particle.getSize();
            int color = particle.getColorWithAlpha();
            
            // Рендерим партикл как маленький квадрат
            context.fill(x - size/2, y - size/2, x + size/2, y + size/2, color);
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
