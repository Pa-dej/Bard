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

import java.util.*;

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
    
    public RhythmGameScreen(String songName, int laneCount, boolean serverMode) {
        super(Text.of(songName != null ? "Rhythm Game - " + songName + " (" + laneCount + " lanes)" + (serverMode ? " [Note Blocks]" : "") : "Rhythm Game"));
        try {
            this.game = new RhythmGame(songName, laneCount, serverMode);
            this.lastUpdateTime = System.nanoTime();
        } catch (RuntimeException e) {
            // Если не удалось инициализировать server режим, показываем ошибку и закрываем экран
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null) {
                client.player.sendMessage(net.minecraft.text.Text.of("§c" + e.getMessage()), false);
                client.player.sendMessage(net.minecraft.text.Text.of("§7Добавьте больше нотных блоков с нужными инструментами и нотами"), false);
            }
            // Возвращаемся к предыдущему экрану
            client.setScreen(null);
            return;
        }
    }
    
    public RhythmGameScreen(String songName, int laneCount, float startTempo, float endTempo, float stepTempo) {
        super(Text.of("Practice Mode - " + songName + " (" + laneCount + " lanes) - " + startTempo + "→" + endTempo + " TPS"));
        this.game = new RhythmGame(songName, laneCount, startTempo, endTempo, stepTempo);
        this.lastUpdateTime = System.nanoTime();
    }
    
    public RhythmGameScreen(String songName, int laneCount, float startTempo, float endTempo, float stepTempo, boolean serverMode) {
        super(Text.of("Practice Mode - " + songName + " (" + laneCount + " lanes) - " + startTempo + "→" + endTempo + " TPS" + (serverMode ? " [Note Blocks]" : "")));
        try {
            this.game = new RhythmGame(songName, laneCount, startTempo, endTempo, stepTempo, serverMode);
            this.lastUpdateTime = System.nanoTime();
        } catch (RuntimeException e) {
            // Если не удалось инициализировать server режим, показываем ошибку и закрываем экран
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null) {
                client.player.sendMessage(net.minecraft.text.Text.of("§c" + e.getMessage()), false);
                client.player.sendMessage(net.minecraft.text.Text.of("§7Добавьте больше нотных блоков с нужными инструментами и нотами"), false);
            }
            // Возвращаемся к предыдущему экрану
            client.setScreen(null);
            return;
        }
    }

    @Override
    protected void init() {
        super.init();
        
        if (game == null) return; // Защита от null если инициализация не удалась
        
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
        if (game == null) return; // Защита от null если инициализация не удалась
        
        long currentTime = System.nanoTime();
        float deltaTime = (currentTime - lastUpdateTime) / 1_000_000_000.0f; // Конвертируем в секунды
        lastUpdateTime = currentTime;
        
        deltaTime = Math.min(deltaTime, 1.0f / 30.0f);
        
        game.update(deltaTime);
    }
    
    private void renderGameField(DrawContext context) {
        if (game == null) return; // Защита от null если инициализация не удалась
        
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
        
        // ИСПРАВЛЕНО: Серые ноты в зоне попадания с правильным батчингом
        int hitZoneY = (int) game.getHitZoneY();
        
        // Группируем ноты по состоянию для батчинга
        List<Integer> normalNotes = new ArrayList<>();
        List<Integer> highlightedNotes = new ArrayList<>();
        
        for (int i = 0; i < laneCount; i++) {
            Note.NoteType noteType = getNoteTypeForLaneIndex(i, laneCount);
            if (game.isKeyHighlighted(noteType)) {
                highlightedNotes.add(i);
            } else {
                normalNotes.add(i);
            }
        }
        
        // Рендерим обычные серые ноты без MatrixStack
        for (int i : normalNotes) {
            renderHitZoneNote(context, i, startX, hitZoneY, laneCount, false);
        }
        
        // ИСПРАВЛЕНО: Рендерим подсвеченные ноты с индивидуальным масштабированием
        // (батчинг здесь менее эффективен из-за необходимости центрирования каждой ноты)
        for (int i : highlightedNotes) {
            int laneX = startX + i * LANE_WIDTH;
            int noteX = laneX + (LANE_WIDTH - NOTE_SIZE) / 2;
            int noteY = hitZoneY - NOTE_SIZE / 2;
            
            context.getMatrices().push();
            
            // Центрируем масштабирование для каждой ноты
            float centerX = noteX + NOTE_SIZE / 2.0f;
            float centerY = noteY + NOTE_SIZE / 2.0f;
            
            context.getMatrices().translate(centerX, centerY, 0);
            context.getMatrices().scale(1.1f, 1.1f, 1.0f);
            context.getMatrices().translate(-centerX, -centerY, 0);
            
            renderHitZoneNote(context, i, startX, hitZoneY, laneCount, true, noteX, noteY);
            
            context.getMatrices().pop();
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
     * ОПТИМИЗАЦИЯ: Рендерит ноту в зоне попадания
     */
    private void renderHitZoneNote(DrawContext context, int laneIndex, int startX, int hitZoneY, int laneCount, boolean highlighted) {
        int laneX = startX + laneIndex * LANE_WIDTH;
        int noteX = laneX + (LANE_WIDTH - NOTE_SIZE) / 2;
        int noteY = hitZoneY - NOTE_SIZE / 2;
        
        renderHitZoneNote(context, laneIndex, startX, hitZoneY, laneCount, highlighted, noteX, noteY);
    }
    
    /**
     * ОПТИМИЗАЦИЯ: Рендерит ноту в зоне попадания с кастомными координатами
     */
    private void renderHitZoneNote(DrawContext context, int laneIndex, int startX, int hitZoneY, int laneCount, boolean highlighted, int noteX, int noteY) {
        Note.NoteType noteType = getNoteTypeForLaneIndex(laneIndex, laneCount);
        
        try {
            int textureIndex = getTextureIndexForLane(laneIndex, laneCount, noteType);
            Identifier noteTexture = highlighted ? NOTE_TEXTURES[textureIndex] : GRAY_NOTE_TEXTURES[textureIndex];
            
            context.drawTexture(RenderLayer::getGuiTextured, noteTexture, 
                              noteX, noteY, 0, 0, NOTE_SIZE, NOTE_SIZE, NOTE_SIZE, NOTE_SIZE);
        } catch (Exception e) {
            // Fallback: рендерим квадрат
            int fallbackColor = highlighted ? 
                (getLaneColor(laneIndex, laneCount) | 0xFF000000) : 
                0x80808080;
            context.fill(noteX, noteY, noteX + NOTE_SIZE, noteY + NOTE_SIZE, fallbackColor);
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
        if (game == null) return; // Защита от null если инициализация не удалась
        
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
        if (game == null) return; // Защита от null если инициализация не удалась
        
        int laneCount = game.getLaneCount();
        int startX = calculateLanesStartX(laneCount);
        
        // ОПТИМИЗАЦИЯ: Группируем ноты по типу рендеринга для батчинга
        List<Note> normalNotes = new ArrayList<>();
        List<Note> disappearingNotes = new ArrayList<>();
        
        for (Note note : game.getNotes()) {
            if (note.shouldRemove()) continue;
            
            if (note.isDisappearing()) {
                disappearingNotes.add(note);
            } else {
                normalNotes.add(note);
            }
        }
        
        // Рендерим обычные ноты одним батчем (без MatrixStack операций)
        renderNormalNotesBatch(context, normalNotes, startX, laneCount);
        
        // Рендерим исчезающие ноты батчами по масштабу
        renderDisappearingNotesBatch(context, disappearingNotes, startX, laneCount);
        
        // Рендерим партиклы
        renderParticles(context, delta);
    }
    
    /**
     * ОПТИМИЗАЦИЯ: Рендерит обычные ноты одним батчем без MatrixStack операций
     */
    private void renderNormalNotesBatch(DrawContext context, List<Note> notes, int startX, int laneCount) {
        for (Note note : notes) {
            int laneX = startX + getLaneIndexForNoteType(note.getType(), laneCount) * LANE_WIDTH;
            int noteX = laneX + (LANE_WIDTH - NOTE_SIZE) / 2;
            int renderY = Math.round(note.getCurrentY());
            
            // Рендерим без MatrixStack операций
            renderNoteWithAlpha(context, note, noteX, renderY, 1.0f, laneCount);
        }
    }
    
    /**
     * ИСПРАВЛЕНО: Рендерит исчезающие ноты с правильным индивидуальным центрированием
     */
    private void renderDisappearingNotesBatch(DrawContext context, List<Note> notes, int startX, int laneCount) {
        // Группируем по масштабу для частичной оптимизации
        Map<Float, List<Note>> scaleGroups = new HashMap<>();
        
        for (Note note : notes) {
            float scale = note.getScale();
            scaleGroups.computeIfAbsent(scale, k -> new ArrayList<>()).add(note);
        }
        
        // Рендерим каждую группу масштаба
        for (Map.Entry<Float, List<Note>> entry : scaleGroups.entrySet()) {
            float scale = entry.getKey();
            List<Note> scaleNotes = entry.getValue();
            
            if (Math.abs(scale - 1.0f) < 0.001f) {
                // Масштаб = 1.0, рендерим без MatrixStack (полная оптимизация)
                for (Note note : scaleNotes) {
                    int laneX = startX + getLaneIndexForNoteType(note.getType(), laneCount) * LANE_WIDTH;
                    int noteX = laneX + (LANE_WIDTH - NOTE_SIZE) / 2;
                    int renderY = Math.round(note.getCurrentY());
                    
                    renderNoteWithAlpha(context, note, noteX, renderY, note.getAlpha(), laneCount);
                }
            } else {
                // ИСПРАВЛЕНО: Масштаб != 1.0, используем индивидуальное центрирование для каждой ноты
                // (необходимо для правильной анимации исчезновения)
                for (Note note : scaleNotes) {
                    int laneX = startX + getLaneIndexForNoteType(note.getType(), laneCount) * LANE_WIDTH;
                    int noteX = laneX + (LANE_WIDTH - NOTE_SIZE) / 2;
                    int renderY = Math.round(note.getCurrentY());
                    
                    context.getMatrices().push();
                    
                    // Центрируем масштабирование для каждой ноты индивидуально
                    float centerX = noteX + NOTE_SIZE / 2.0f;
                    float centerY = renderY + NOTE_SIZE / 2.0f;
                    
                    context.getMatrices().translate(centerX, centerY, 0);
                    context.getMatrices().scale(scale, scale, 1.0f);
                    context.getMatrices().translate(-centerX, -centerY, 0);
                    
                    renderNoteWithAlpha(context, note, noteX, renderY, note.getAlpha(), laneCount);
                    
                    context.getMatrices().pop();
                }
            }
        }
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
    
    /**
     * ОПТИМИЗАЦИЯ: Рендерит частицы батчами по цвету и размеру
     */
    private void renderParticles(DrawContext context, float delta) {
        // Группируем частицы по цвету и размеру для батчинга
        Map<String, List<NoteParticle>> particleGroups = new HashMap<>();
        
        for (NoteParticle particle : game.getParticles()) {
            String groupKey = particle.getColorWithAlpha() + "_" + particle.getSize();
            particleGroups.computeIfAbsent(groupKey, k -> new ArrayList<>()).add(particle);
        }
        
        // Рендерим каждую группу за один проход
        for (List<NoteParticle> group : particleGroups.values()) {
            if (group.isEmpty()) continue;
            
            // Получаем общие параметры группы
            NoteParticle firstParticle = group.get(0);
            int color = firstParticle.getColorWithAlpha();
            int size = firstParticle.getSize();
            
            // Рендерим все частицы группы с одинаковыми параметрами
            for (NoteParticle particle : group) {
                int x = Math.round(particle.getX());
                int y = Math.round(particle.getY());
                
                // Рендерим партикл как маленький квадрат
                context.fill(x - size/2, y - size/2, x + size/2, y + size/2, color);
            }
        }
    }
    
    private void renderUI(DrawContext context) {
        if (game == null) return; // Защита от null если инициализация не удалась
        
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
        
        // НОВОЕ: Информация об автоматическом режиме
        if (game.isAutoMode()) {
            context.drawTextWithShadow(this.textRenderer, "AUTO MODE: ON", 
                                     10, yOffset, 0xFF00FF00);
            yOffset += 15;
        }
        
        // НОВОЕ: Информация о серверном режиме
        if (game.isServerMode()) {
            context.drawTextWithShadow(this.textRenderer, "NOTE BLOCKS MODE: ON", 
                                     10, yOffset, 0xFFFFAA00);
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
        
        if (game.isServerMode()) {
            instructionText += " (Sounds via Note Blocks)";
        }
        
        context.drawCenteredTextWithShadow(this.textRenderer, instructionText, 
                                         this.width / 2, this.height - 45, 0xFFFFFFFF);
        
        // Инструкция по перезапуску цикла и авто режиму
        context.drawCenteredTextWithShadow(this.textRenderer, 
                                         "Press R to restart current cycle | Press A to toggle auto mode", 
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
        
        if (game == null) return super.keyPressed(keyCode, scanCode, modifiers); // Защита от null если инициализация не удалась
        
        // НОВОЕ: Обработка клавиши R для перезапуска цикла
        if (keyCode == GLFW.GLFW_KEY_R) {
            game.restartCurrentCycle();
            return true;
        }
        
        // НОВОЕ: Обработка клавиши A для переключения автоматического режима
        if (keyCode == GLFW.GLFW_KEY_A) {
            game.toggleAutoMode();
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
