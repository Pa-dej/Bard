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
    
    // НОВОЕ: Серые текстуры нот для зоны попадания
    private static final Identifier[] GRAY_NOTE_TEXTURES = {
        Identifier.of("bard", "textures/notes/note_0_gs.png"), // Z серая
        Identifier.of("bard", "textures/notes/note_1_gs.png"), // X серая
        Identifier.of("bard", "textures/notes/note_2_gs.png"), // C серая
        Identifier.of("bard", "textures/notes/note_3_gs.png"), // M серая
        Identifier.of("bard", "textures/notes/note_4_gs.png"), // , серая
        Identifier.of("bard", "textures/notes/note_5_gs.png")  // . серая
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
    
    public RhythmGameScreen(String songName, int laneCount, float startTempo, float endTempo, float stepTempo) {
        super(Text.of("Practice Mode - " + songName + " (" + laneCount + " lanes) - " + startTempo + "→" + endTempo + " TPS"));
        this.game = new RhythmGame(songName, laneCount, startTempo, endTempo, stepTempo);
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
        
        // ИСПРАВЛЕНО: Серые ноты в зоне попадания с активацией при нажатии
        int hitZoneY = (int) game.getHitZoneY();
        
        // Рендерим ноты в зоне попадания для каждой дорожки
        for (int i = 0; i < laneCount; i++) {
            int laneX = startX + i * LANE_WIDTH;
            int noteX = laneX + (LANE_WIDTH - NOTE_SIZE) / 2;
            int noteY = hitZoneY - NOTE_SIZE / 2; // Центрируем ноту по зоне попадания
            
            // Определяем тип ноты для этой дорожки
            Note.NoteType noteType = getNoteTypeForLaneIndex(i, laneCount);
            
            try {
                // ИСПРАВЛЕНО: Получаем правильный индекс текстуры для этой дорожки
                int textureIndex = getTextureIndexForLane(i, laneCount, noteType);
                
                // НОВОЕ: Выбираем текстуру в зависимости от состояния клавиши
                Identifier noteTexture;
                float scale = 1.0f;
                if (game.isKeyHighlighted(noteType)) {
                    // При нажатии используем цветную текстуру (без _gs) и увеличиваем размер
                    noteTexture = NOTE_TEXTURES[textureIndex];
                    scale = 1.1f; // Увеличиваем на 10%
                } else {
                    // Обычно используем серую текстуру (с _gs)
                    noteTexture = GRAY_NOTE_TEXTURES[textureIndex];
                }
                
                // Рендерим ноту с масштабированием
                if (scale != 1.0f) {
                    context.getMatrices().push();
                    
                    // Центрируем масштабирование
                    float centerX = noteX + NOTE_SIZE / 2.0f;
                    float centerY = noteY + NOTE_SIZE / 2.0f;
                    
                    context.getMatrices().translate(centerX, centerY, 0);
                    context.getMatrices().scale(scale, scale, 1.0f);
                    context.getMatrices().translate(-centerX, -centerY, 0);
                    
                    context.drawTexture(RenderLayer::getGuiTextured, noteTexture, 
                                      noteX, noteY, 0, 0, NOTE_SIZE, NOTE_SIZE, NOTE_SIZE, NOTE_SIZE);
                    
                    context.getMatrices().pop();
                } else {
                    context.drawTexture(RenderLayer::getGuiTextured, noteTexture, 
                                      noteX, noteY, 0, 0, NOTE_SIZE, NOTE_SIZE, NOTE_SIZE, NOTE_SIZE);
                }
            } catch (Exception e) {
                // Fallback: рендерим квадрат с соответствующим цветом и масштабированием
                int fallbackColor;
                float scale = 1.0f;
                if (game.isKeyHighlighted(noteType)) {
                    // Цветной квадрат при нажатии с увеличением
                    fallbackColor = getLaneColor(i, laneCount) | 0xFF000000;
                    scale = 1.1f;
                } else {
                    // Серый квадрат обычно
                    fallbackColor = 0x80808080;
                }
                
                if (scale != 1.0f) {
                    context.getMatrices().push();
                    
                    float centerX = noteX + NOTE_SIZE / 2.0f;
                    float centerY = noteY + NOTE_SIZE / 2.0f;
                    
                    context.getMatrices().translate(centerX, centerY, 0);
                    context.getMatrices().scale(scale, scale, 1.0f);
                    context.getMatrices().translate(-centerX, -centerY, 0);
                    
                    context.fill(noteX, noteY, noteX + NOTE_SIZE, noteY + NOTE_SIZE, fallbackColor);
                    
                    context.getMatrices().pop();
                } else {
                    context.fill(noteX, noteY, noteX + NOTE_SIZE, noteY + NOTE_SIZE, fallbackColor);
                }
            }
        }
        
        // ИСПРАВЛЕНО: Подписи клавиш с подсветкой при нажатии (сдвинуты ниже серых нот)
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
            
            // Рендерим увеличенный текст (масштаб 2x) ниже серых нот
            context.getMatrices().push();
            context.getMatrices().translate(x, hitZoneY + 50, 0); // Сдвинуто с +35 на +50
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
     * НОВОЕ: Получает правильный индекс текстуры для дорожки
     */
    private int getTextureIndexForLane(int laneIndex, int laneCount, Note.NoteType noteType) {
        if (laneCount == 4) {
            // Для 4 дорожек сопоставляем с правильными текстурами из 6-дорожечного набора
            return switch (laneIndex) {
                case 0 -> 1; // X -> note_1 (зеленая)
                case 1 -> 2; // C -> note_2 (желтая)
                case 2 -> 3; // M -> note_3 (голубая)
                case 3 -> 4; // < -> note_4 (фиолетовая)
                default -> 1; // Fallback на X
            };
        } else {
            // Для 6 дорожек используем прямое сопоставление
            return noteType.getLane();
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
                renderNoteWithAlpha(context, note, noteX, renderY, alpha, laneCount);
                
                context.getMatrices().pop();
            } else {
                // Обычный рендеринг
                renderNoteWithAlpha(context, note, noteX, renderY, 1.0f, laneCount);
            }
        }
        
        // Рендерим партиклы
        renderParticles(context, delta);
    }
    
    private void renderNoteWithAlpha(DrawContext context, Note note, int noteX, int renderY, float alpha, int laneCount) {
        try {
            // ИСПРАВЛЕНО: Используем правильный индекс текстуры для количества дорожек
            int laneIndex = getLaneIndexForNoteType(note.getType(), laneCount);
            int textureIndex = getTextureIndexForLane(laneIndex, laneCount, note.getType());
            Identifier noteTexture = NOTE_TEXTURES[textureIndex];
            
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
        
        // НОВОЕ: Информация о режиме практики
        int yOffset = 45;
        if (game.isPracticeMode()) {
            context.drawTextWithShadow(this.textRenderer, game.getPracticeModeInfo(), 
                                     10, yOffset, 0xFF00FFFF);
            yOffset += 15;
            context.drawTextWithShadow(this.textRenderer, "Loop: " + game.getCurrentLoopNumber(), 
                                     10, yOffset, 0xFFFFFF88);
            yOffset += 15;
        }
        
        // Статистика
        context.drawTextWithShadow(this.textRenderer, "Perfect: " + game.getPerfectHits(), 
                                 10, yOffset, 0xFF00FF00);
        context.drawTextWithShadow(this.textRenderer, "Good: " + game.getGoodHits(), 
                                 10, yOffset + 15, 0xFFFFFF00);
        context.drawTextWithShadow(this.textRenderer, "OK: " + game.getOkHits(), 
                                 10, yOffset + 30, 0xFFFF8800);
        context.drawTextWithShadow(this.textRenderer, "Miss: " + game.getMissedHits(), 
                                 10, yOffset + 45, 0xFFFF0000);
        
        // Инструкции
        String instructionText = game.getLaneCount() == 4 ? 
            "Press X, C, M, < when notes reach the gray notes!" :
            "Press Z, X, C, M, <, > when notes reach the gray notes!";
        
        context.drawCenteredTextWithShadow(this.textRenderer, instructionText, 
                                         this.width / 2, this.height - 45, 0xFFFFFFFF);
        
        // НОВОЕ: Инструкция по перезапуску цикла
        context.drawCenteredTextWithShadow(this.textRenderer, 
                                         "Press R to restart current cycle", 
                                         this.width / 2, this.height - 30, 0xFFFFFF88);
        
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
        
        // НОВОЕ: Обработка клавиши R для перезапуска цикла
        if (keyCode == GLFW.GLFW_KEY_R) {
            game.restartCurrentCycle();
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
