package padej.bard.game;

import net.minecraft.client.MinecraftClient;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import org.lwjgl.glfw.GLFW;

import java.util.*;

public class RhythmGame {
    private final List<Note> notes = new ArrayList<>();
    private final List<Note> notesToRemove = new ArrayList<>();
    private final List<NoteParticle> particles = new ArrayList<>();
    private final List<LoopLine> loopLines = new ArrayList<>(); // Линии зацикливания
    private final Random random = new Random();
    private final List<NotePattern> patterns = new ArrayList<>();
    private final List<NBSNotePattern> nbsPatterns = new ArrayList<>();
    private boolean usingNBSPatterns = false;
    private float songTempo = 10.0f; // Темп песни (тиков в секунду), дефолт для обычных паттернов
    private int laneCount = 4; // Количество дорожек: 4 (ZXCM) или 6 (ZXCM<>)
    private int screenWidth = 800; // Ширина экрана для правильного расчета позиций
    
    // Система подсветки клавиш
    private final Map<Note.NoteType, Long> keyPressTime = new HashMap<>(); // Время нажатия клавиши
    private final long keyHighlightDuration = 150; // Длительность подсветки в миллисекундах
    
    // НОВОЕ: Режим практики с прогрессивным темпом
    private boolean practiceMode = false;
    private float practiceStartTempo = 10.0f;
    private float practiceEndTempo = 20.0f;
    private float practiceStepTempo = 1.0f;
    private float practiceCurrentTempo = 10.0f;
    
    // НОВОЕ: Автоматический режим
    private boolean autoMode = false;
    
    // НОВОЕ: Серверный режим (нотные блоки)
    private boolean serverMode = false;
    private padej.bard.noteblock.NoteBlockManager noteBlockManager;
    
    private long gameStartTime;
    private int score = 0;
    private int combo = 0;
    private int maxCombo = 0;
    private int perfectHits = 0;
    private int goodHits = 0;
    private int okHits = 0;
    private int missedHits = 0;
    
    private final float baseNoteSpeed = 200.0f; // базовая скорость нот (пикселей в секунду)
    private final float hitZoneY = 450.0f; // Y координата зоны попадания
    private final float hitTolerance = 50.0f; // Толерантность для попадания
    
    private long lastPatternSpawn = 0;
    private long patternSpawnInterval = 3000; // миллисекунды между паттернами (может изменяться)
    private int currentPatternIndex = 0;
    
    // Управление циклами песни
    private boolean songCycleActive = false; // Активен ли цикл песни
    private long songCycleStartTime = 0; // Время начала текущего цикла
    private long songCycleDuration = 0; // Длительность полного цикла песни
    private int currentLoopNumber = 0; // Номер текущего цикла
    private boolean waitingForNotesToFinish = false; // Ждем завершения всех нот
    
    public RhythmGame() {
        this.gameStartTime = System.currentTimeMillis();
        initializePatterns();
    }
    
    public RhythmGame(String songName) {
        this(songName, 4); // По умолчанию 4 дорожки
    }
    
    public RhythmGame(String songName, int laneCount) {
        this.gameStartTime = System.currentTimeMillis();
        this.laneCount = Math.max(4, Math.min(6, laneCount)); // Ограничиваем 4-6 дорожками
        
        if (songName != null) {
            initializePatternsFromNBS(songName);
        } else {
            initializePatterns();
        }
    }
    
    /**
     * НОВОЕ: Конструктор с поддержкой серверного режима
     */
    public RhythmGame(String songName, int laneCount, boolean serverMode) {
        this.gameStartTime = System.currentTimeMillis();
        this.laneCount = Math.max(4, Math.min(6, laneCount));
        this.serverMode = serverMode;
        
        if (serverMode) {
            // Инициализируем менеджер нотных блоков
            this.noteBlockManager = new padej.bard.noteblock.NoteBlockManager();
            
            // ИСПРАВЛЕНО: Используем поле this.laneCount вместо параметра laneCount
            if (songName != null && !noteBlockManager.checkSongCompatibility(songName, this.laneCount)) {
                throw new RuntimeException("Недостаточно подходящих нотных блоков для воспроизведения песни!");
            }
        }
        
        if (songName != null) {
            initializePatternsFromNBS(songName);
        } else {
            initializePatterns();
        }
    }
    
    /**
     * НОВОЕ: Конструктор для режима практики с прогрессивным темпом
     */
    public RhythmGame(String songName, int laneCount, float startTempo, float endTempo, float stepTempo) {
        this.gameStartTime = System.currentTimeMillis();
        this.laneCount = Math.max(4, Math.min(6, laneCount));
        
        // Настройка режима практики
        this.practiceMode = true;
        this.practiceStartTempo = Math.max(1.0f, startTempo);
        this.practiceEndTempo = Math.max(startTempo, endTempo);
        this.practiceStepTempo = Math.max(0.1f, stepTempo);
        this.practiceCurrentTempo = this.practiceStartTempo;
        
        if (songName != null) {
            initializePatternsFromNBS(songName);
        } else {
            initializePatterns();
        }
        
        // ИСПРАВЛЕНО: Принудительно устанавливаем темп практики после инициализации
        if (practiceMode) {
            songTempo = practiceCurrentTempo;
        }
    }
    
    /**
     * НОВОЕ: Конструктор для режима практики с поддержкой серверного режима
     */
    public RhythmGame(String songName, int laneCount, float startTempo, float endTempo, float stepTempo, boolean serverMode) {
        this.gameStartTime = System.currentTimeMillis();
        this.laneCount = Math.max(4, Math.min(6, laneCount));
        this.serverMode = serverMode;
        
        // Настройка режима практики
        this.practiceMode = true;
        this.practiceStartTempo = Math.max(1.0f, startTempo);
        this.practiceEndTempo = Math.max(startTempo, endTempo);
        this.practiceStepTempo = Math.max(0.1f, stepTempo);
        this.practiceCurrentTempo = this.practiceStartTempo;
        
        if (serverMode) {
            // Инициализируем менеджер нотных блоков
            this.noteBlockManager = new padej.bard.noteblock.NoteBlockManager();
            
            // ИСПРАВЛЕНО: Используем поле this.laneCount вместо параметра laneCount
            if (songName != null && !noteBlockManager.checkSongCompatibility(songName, this.laneCount)) {
                throw new RuntimeException("Недостаточно подходящих нотных блоков для воспроизведения песни!");
            }
        }
        
        if (songName != null) {
            initializePatternsFromNBS(songName);
        } else {
            initializePatterns();
        }
        
        // ИСПРАВЛЕНО: Принудительно устанавливаем темп практики после инициализации
        if (practiceMode) {
            songTempo = practiceCurrentTempo;
        }
    }
    
    private void initializePatterns() {
        patterns.add(NotePattern.createSimplePattern());
        patterns.add(NotePattern.createComplexPattern());
        patterns.add(NotePattern.createRapidPattern());
    }
    
    private void initializePatternsFromNBS(String songName) {
        try {
            List<NBSNotePattern> nbsPatternsList = padej.bard.nbs.NBSSongManager.getNBSSongPatterns(songName, laneCount);
            if (!nbsPatternsList.isEmpty()) {
                nbsPatterns.addAll(nbsPatternsList);
                usingNBSPatterns = true;
                
                // ИСПРАВЛЕНО: В режиме практики ВСЕГДА используем темп практики
                if (practiceMode) {
                    // В режиме практики используем текущий темп практики
                    songTempo = practiceCurrentTempo;
                    System.out.println("Режим практики: установлен начальный темп " + practiceCurrentTempo + " TPS (оригинальный NBS темп: " + nbsPatternsList.get(0).getTempo() + " TPS)");
                } else {
                    // Обычный режим - используем оригинальный темп
                    songTempo = nbsPatternsList.get(0).getTempo();
                }
                
                // Вычисляем длительность полного цикла песни
                calculateSongCycleDuration();
                
                // ИСПРАВЛЕНО: Фиксированный интервал спавна независимо от темпа
                // Темп влияет только на скорость падения нот, не на частоту спавна паттернов
                patternSpawnInterval = 1000; // Фиксированный интервал 1 секунда между паттернами
            } else {
                // Fallback к дефолтным паттернам
                initializePatterns();
            }
        } catch (Exception e) {
            System.err.println("Ошибка загрузки NBS песни: " + e.getMessage());
            // Fallback к дефолтным паттернам
            initializePatterns();
        }
    }
    
    /**
     * Вычисляет длительность полного цикла песни
     */
    private void calculateSongCycleDuration() {
        if (nbsPatterns.isEmpty()) return;
        
        // ИСПРАВЛЕНО: Для единого паттерна находим максимальное время последней ноты
        NBSNotePattern singlePattern = nbsPatterns.get(0);
        float maxTime = 0;
        
        for (NBSNotePattern.NBSPatternNote note : singlePattern.getNotes()) {
            maxTime = Math.max(maxTime, note.getTimeOffset());
        }
        
        // ИСПРАВЛЕНО: В режиме практики используем темп практики для расчета длительности цикла
        float effectiveTempo = practiceMode ? practiceCurrentTempo : songTempo;
        
        // Добавляем время на обработку последних нот (время падения + буфер)
        // ВАЖНО: Используем эффективный темп для расчета скорости нот
        float noteSpeed = baseNoteSpeed * (float) Math.sqrt(effectiveTempo / 10.0f);
        noteSpeed = Math.max(0.7f, Math.min(2.0f, noteSpeed / baseNoteSpeed)) * baseNoteSpeed;
        
        float noteProcessingTime = (600 + 50) / noteSpeed; // высота экрана + буфер / скорость
        songCycleDuration = (long)((maxTime + noteProcessingTime) * 1000); // конвертируем в миллисекунды
    }
    
    /**
     * Вычисляет скорость нот на основе темпа песни
     * Более быстрый темп = более быстрые ноты, но с разумными ограничениями
     */
    private float calculateNoteSpeed() {
        // ИСПРАВЛЕНО: В режиме практики принудительно используем темп практики
        float effectiveTempo = practiceMode ? practiceCurrentTempo : songTempo;
        
        float speedMultiplier;
        
        if (practiceMode) {
            // ИСПРАВЛЕНО: В режиме практики используем более чувствительную линейную формулу
            // Это обеспечивает заметную разницу даже при небольших изменениях темпа
            speedMultiplier = effectiveTempo / 10.0f; // Прямая пропорция
            
            // Очень широкие ограничения для практики, чтобы разница была заметна даже при низких темпах
            speedMultiplier = Math.max(0.1f, Math.min(5.0f, speedMultiplier));
        } else {
            // Для обычного режима используем консервативную формулу
            speedMultiplier = (float) Math.sqrt(effectiveTempo / 10.0f);
            speedMultiplier = Math.max(0.7f, Math.min(2.0f, speedMultiplier));
        }
        
        float finalSpeed = baseNoteSpeed * speedMultiplier;
        
        return finalSpeed;
    }
    
    public void update(float deltaTime) {
        long currentTime = System.currentTimeMillis();
        
        // НОВОЕ: Автоматическое прожимание нот в идеальный тайминг
        if (autoMode) {
            autoHitNotes(currentTime);
        }
        
        // Управление циклами песни
        if (usingNBSPatterns && !nbsPatterns.isEmpty()) {
            manageSongCycle(currentTime);
        } else {
            // Для обычных паттернов используем старую логику
            if (currentTime - lastPatternSpawn > patternSpawnInterval) {
                spawnPattern(currentTime);
                lastPatternSpawn = currentTime;
            }
        }
        
        // Обновляем существующие ноты
        notesToRemove.clear();
        for (Note note : notes) {
            note.update(deltaTime, currentTime);
            
            if (note.shouldRemove()) {
                if (note.isMissed() && !note.isHit()) {
                    missedHits++;
                    combo = 0;
                }
                notesToRemove.add(note);
            }
        }
        
        // Удаляем обработанные ноты
        notes.removeAll(notesToRemove);
        
        // Обновляем партиклы
        particles.removeIf(particle -> {
            particle.update(deltaTime);
            return !particle.isAlive();
        });
        
        // Обновляем линии зацикливания
        loopLines.removeIf(loopLine -> {
            loopLine.update(deltaTime, currentTime);
            return loopLine.shouldRemove();
        });
    }
    
    /**
     * НОВОЕ: Автоматически прожимает ноты в идеальный тайминг
     */
    private void autoHitNotes(long currentTime) {
        List<Note> notesToAutoHit = new ArrayList<>();
        
        // Ищем ноты, которые находятся в идеальной зоне попадания для Perfect результата
        for (Note note : notes) {
            if (!note.isHit() && !note.isMissed()) {
                // ИСПРАВЛЕНО: Проверяем центр ноты, как в методе hit() класса Note
                float noteCenterY = note.getCurrentY() + 30; // NOTE_SIZE/2 = 30
                float distanceFromHitZone = Math.abs(noteCenterY - hitZoneY);
                
                // ИСПРАВЛЕНО: Используем зону Perfect из Note.java (расстояние <= 15 пикселей)
                // Но делаем еще более точную зону для гарантированного Perfect (5 пикселей)
                if (distanceFromHitZone <= 5.0f) { 
                    notesToAutoHit.add(note);
                }
            }
        }
        
        // Прожимаем найденные ноты
        for (Note note : notesToAutoHit) {
            // Симулируем нажатие клавиши для подсветки
            keyPressTime.put(note.getType(), currentTime);
            
            // Прожимаем ноту с идеальным результатом
            Note.HitResult result = note.hit(hitZoneY);
            handleHitResult(result, note.getType().getLane(), note);
            
            // Воспроизводим звук
            if (note.hasNbsSound()) {
                playNoteSound(note);
            } else {
                playDefaultNoteSound(note.getType());
            }
            
            // Создаем партиклы при попадании
            if (result != Note.HitResult.MISS) {
                createHitParticles(note);
            }
        }
    }
    
    /**
     * Управляет циклами песни - запускает новый цикл только после завершения предыдущего
     */
    private void manageSongCycle(long currentTime) {
        if (!songCycleActive) {
            // Начинаем первый цикл
            startNewSongCycle(currentTime);
        } else {
            // Проверяем, завершился ли текущий цикл
            long cycleElapsed = currentTime - songCycleStartTime;
            
            if (cycleElapsed >= songCycleDuration) {
                // Время цикла истекло, но проверяем, остались ли активные ноты
                if (notes.isEmpty() || allNotesProcessed()) {
                    // Все ноты обработаны, можем начать новый цикл
                    startNewSongCycle(currentTime);
                    waitingForNotesToFinish = false;
                } else {
                    // Ноты еще активны, ждем их завершения
                    if (!waitingForNotesToFinish) {
                        waitingForNotesToFinish = true;
                    }
                }
            } else {
                // ИСПРАВЛЕНО: Спавним весь паттерн сразу в начале цикла
                // Цикл еще активен, но паттерн спавним только один раз в начале
                if (currentPatternIndex == 0 && currentTime - songCycleStartTime > 100) { // Небольшая задержка
                    spawnNBSPattern(currentTime);
                    currentPatternIndex = 1; // Помечаем что паттерн уже заспавнен
                }
            }
        }
    }
    
    /**
     * Начинает новый цикл песни
     */
    private void startNewSongCycle(long currentTime) {
        startNewSongCycle(currentTime, false);
    }
    
    /**
     * Начинает новый цикл песни с возможностью перезапуска
     */
    private void startNewSongCycle(long currentTime, boolean isRestart) {
        if (!isRestart) {
            currentLoopNumber++;
        }
        
        songCycleActive = true;
        songCycleStartTime = currentTime;
        currentPatternIndex = 0;
        lastPatternSpawn = currentTime - patternSpawnInterval; // Сразу разрешаем спавн
        
        // НОВОЕ: В режиме практики увеличиваем темп после первого цикла (но не при перезапуске)
        if (practiceMode && currentLoopNumber > 1 && !isRestart) {
            float newTempo = practiceCurrentTempo + practiceStepTempo;
            if (newTempo <= practiceEndTempo) {
                practiceCurrentTempo = newTempo;
                songTempo = practiceCurrentTempo;
                
                // Пересчитываем длительность цикла с новым темпом
                calculateSongCycleDuration();
                
                System.out.println("Режим практики: темп увеличен до " + practiceCurrentTempo + " TPS");
            } else {
                System.out.println("Режим практики: достигнут максимальный темп " + practiceEndTempo + " TPS");
            }
        }
        
        // ИСПРАВЛЕНО: Принудительно устанавливаем темп практики если активен режим практики
        if (practiceMode) {
            songTempo = practiceCurrentTempo;
        }
        
        // Создаем линию начала нового цикла
        spawnLoopLine(currentTime, currentLoopNumber, true);
        
        String cycleInfo = practiceMode ? 
            "Начинается цикл " + currentLoopNumber + " песни (темп: " + songTempo + " TPS)" + (isRestart ? " [ПЕРЕЗАПУСК]" : "") :
            "Начинается цикл " + currentLoopNumber + " песни" + (isRestart ? " [ПЕРЕЗАПУСК]" : "");
        System.out.println(cycleInfo);
    }
    
    /**
     * Проверяет, обработаны ли все ноты (сыграны или пропущены)
     */
    private boolean allNotesProcessed() {
        for (Note note : notes) {
            // Если нота еще не достигла зоны пропуска, цикл не завершен
            if (note.getCurrentY() < 600) {
                return false;
            }
        }
        return true;
    }
    
    private void spawnPattern(long currentTime) {
        if (usingNBSPatterns && !nbsPatterns.isEmpty()) {
            spawnNBSPattern(currentTime);
        } else if (!patterns.isEmpty()) {
            spawnRegularPattern(currentTime);
        }
    }
    
    private void spawnNBSPattern(long currentTime) {
        if (currentPatternIndex >= nbsPatterns.size()) return;
        
        NBSNotePattern pattern = nbsPatterns.get(currentPatternIndex);
        currentPatternIndex++;
        
        float noteSpeed = calculateNoteSpeed(); // Используем темп-зависимую скорость
        
        // ИСПРАВЛЕНО: Рассчитываем коэффициент коррекции времени для постоянного визуального расстояния
        float originalTempo = pattern.getTempo(); // Оригинальный темп NBS
        float currentTempo = practiceMode ? practiceCurrentTempo : songTempo; // Текущий темп
        float timeScaleFactor = originalTempo / currentTempo; // Коэффициент масштабирования времени
        
        // ИСПРАВЛЕНО: Убираем дедупликацию - каждая нота из NBS важна!
        // Спавним все ноты в точном порядке из NBS файла
        int addedNoteCount = 0;
        
        for (NBSNotePattern.NBSPatternNote patternNote : pattern.getNotes()) {
            // ИСПРАВЛЕНО: Корректируем время спавна для постоянного визуального расстояния
            // При медленном темпе увеличиваем задержки, при быстром - уменьшаем
            float correctedTimeOffset = patternNote.getTimeOffset() * timeScaleFactor;
            long exactSpawnTime = currentTime + (long)(correctedTimeOffset * 1000);
            
            Note note = new Note(patternNote.getType(), exactSpawnTime, noteSpeed,
                               patternNote.getNbsInstrument(), patternNote.getNbsKey(), patternNote.getNbsPitch());
            notes.add(note);
            addedNoteCount++;
        }
        
    }
    
    private void spawnRegularPattern(long currentTime) {
        NotePattern pattern = patterns.get(currentPatternIndex);
        
        // Создаем линию зацикливания для обычных паттернов
        spawnLoopLine(currentTime, currentPatternIndex, currentPatternIndex == 0 && !loopLines.isEmpty());
        
        currentPatternIndex = (currentPatternIndex + 1) % patterns.size();
        
        float noteSpeed = calculateNoteSpeed(); // Используем базовую скорость для обычных паттернов
        
        for (NotePattern.PatternNote patternNote : pattern.getNotes()) {
            long spawnTime = currentTime + (long)(patternNote.getTimeOffset() * 1000);
            notes.add(new Note(patternNote.getType(), spawnTime, noteSpeed));
        }
    }
    
    /**
     * Создает линию зацикливания
     */
    private void spawnLoopLine(long currentTime, int loopNumber, boolean isLoopStart) {
        float lineSpeed = calculateNoteSpeed(); // Та же скорость, что и у нот
        LoopLine loopLine = new LoopLine(currentTime, lineSpeed, loopNumber);
        loopLines.add(loopLine);
    }
    
    public boolean handleKeyPress(int keyCode) {
        Note.NoteType noteType = getNoteTypeFromKey(keyCode);
        if (noteType == null) return false;
        
        // НОВОЕ: Записываем время нажатия клавиши для подсветки
        long currentTime = System.currentTimeMillis();
        keyPressTime.put(noteType, currentTime);
        
        // Ищем ближайшую ноту нужного типа в зоне попадания
        Note closestNote = null;
        float closestDistance = Float.MAX_VALUE;
        
        for (Note note : notes) {
            if (note.getType() == noteType && note.canHit(hitZoneY, hitTolerance)) {
                float distance = Math.abs(note.getCurrentY() - hitZoneY);
                if (distance < closestDistance) {
                    closestDistance = distance;
                    closestNote = note;
                }
            }
        }
        
        if (closestNote != null) {
            Note.HitResult result = closestNote.hit(hitZoneY);
            handleHitResult(result, noteType.getLane(), closestNote);
            
            // Воспроизводим звук - используем NBS информацию если доступна
            if (closestNote.hasNbsSound()) {
                playNoteSound(closestNote);
            } else {
                playDefaultNoteSound(noteType);
            }
            
            // Создаем партиклы при попадании
            if (result != Note.HitResult.MISS) {
                createHitParticles(closestNote);
            }
            
            return true;
        } else {
            // Промах - воспроизводим дефолтный звук тише
            playDefaultNoteSound(noteType, 0.3f);
            combo = 0;
            return false;
        }
    }
    
    private void createHitParticles(Note note) {
        // Создаем 8-12 партиклов в центре ноты
        int particleCount = 8 + random.nextInt(5);
        
        // ИСПРАВЛЕНО: Используем ту же логику, что и в RhythmGameScreen для рендеринга нот
        int laneIndex = getLaneIndexForNoteType(note.getType());
        
        // Вычисляем стартовую позицию дорожек (центрированную) - как в RhythmGameScreen
        int totalLanesWidth = laneCount * 80; // LANE_WIDTH = 80
        int startX = (screenWidth - totalLanesWidth) / 2;
        
        // Вычисляем позицию ноты - точно как в RhythmGameScreen
        int laneX = startX + laneIndex * 80; // LANE_WIDTH = 80
        int noteX = laneX + (80 - 60) / 2; // (LANE_WIDTH - NOTE_SIZE) / 2
        
        // Центр ноты
        float centerX = noteX + 30; // NOTE_SIZE / 2 = 30
        float centerY = note.getCurrentY() + 30; // Центр ноты по Y (как в анимации расширения)
        
        for (int i = 0; i < particleCount; i++) {
            particles.add(new NoteParticle(centerX, centerY, getNoteColor(note.getType())));
        }
    }
    
    /**
     * Получает индекс дорожки для типа ноты
     */
    private int getLaneIndexForNoteType(Note.NoteType noteType) {
        if (laneCount == 4) {
            return switch (noteType) {
                case X -> 0;
                case C -> 1;
                case M -> 2;
                case COMMA -> 3; // <
                default -> 0;
            };
        } else {
            return noteType.getLane();
        }
    }
    
    /**
     * Получает цвет ноты в зависимости от режима
     */
    private int getNoteColor(Note.NoteType noteType) {
        if (laneCount == 4) {
            return switch (noteType) {
                case X -> 0x2ecc71; // Зеленый
                case C -> 0xf1c40f; // Желтый
                case M -> 0x34dadb; // Голубой
                case COMMA -> 0xa582ed; // Фиолетовый
                default -> noteType.getColor();
            };
        } else {
            return noteType.getColor();
        }
    }
    
    private void handleHitResult(Note.HitResult result, int lane, Note note) {
        int baseScore = result.getScore();
        int comboBonus = combo / 10;
        score += baseScore * (1 + comboBonus);
        
        switch (result) {
            case PERFECT:
                perfectHits++;
                combo++;
                break;
            case GOOD:
                goodHits++;
                combo++;
                break;
            case OK:
                okHits++;
                combo++;
                break;
            case MISS:
                missedHits++;
                combo = 0;
                break;
        }
        
        if (combo > maxCombo) {
            maxCombo = combo;
        }
    }
    
    private Note.NoteType getNoteTypeFromKey(int keyCode) {
        if (laneCount == 4) {
            // 4 дорожки: X, C, M, < (по центру)
            return switch (keyCode) {
                case GLFW.GLFW_KEY_X -> Note.NoteType.X;
                case GLFW.GLFW_KEY_C -> Note.NoteType.C;
                case GLFW.GLFW_KEY_M -> Note.NoteType.M;
                case GLFW.GLFW_KEY_COMMA -> Note.NoteType.COMMA; // <
                default -> null;
            };
        } else {
            // 6 дорожек: Z, X, C, M, <, >
            return switch (keyCode) {
                case GLFW.GLFW_KEY_Z -> Note.NoteType.Z;
                case GLFW.GLFW_KEY_X -> Note.NoteType.X;
                case GLFW.GLFW_KEY_C -> Note.NoteType.C;
                case GLFW.GLFW_KEY_M -> Note.NoteType.M;
                case GLFW.GLFW_KEY_COMMA -> Note.NoteType.COMMA;
                case GLFW.GLFW_KEY_PERIOD -> Note.NoteType.PERIOD;
                default -> null;
            };
        }
    }
    
    /**
     * Воспроизводит звук ноты (через клиент или нотные блоки в зависимости от режима)
     */
    private void playNoteSound(Note note) {
        if (serverMode && noteBlockManager != null) {
            // В серверном режиме используем нотные блоки
            noteBlockManager.playNote(note);
        } else {
            // В клиентском режиме используем обычные звуки
            playNBSNoteSound(note);
        }
    }
    
    private void playNBSNoteSound(Note note) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && client.world != null) {
            // Используем оригинальную информацию из NBS файла
            float pitch = convertNBSKeyToPitch(note.getNbsKey(), note.getNbsPitch());
            
            // Выбираем инструмент на основе NBS инструмента
            var soundEvent = getNBSInstrumentSound(note.getNbsInstrument());
            
            client.world.playSound(
                client.player,
                client.player.getX(),
                client.player.getY(), 
                client.player.getZ(),
                soundEvent,
                SoundCategory.MASTER,
                0.5f, // Громкость
                pitch // Высота звука из NBS
            );
        }
    }
    
    private void playDefaultNoteSound(Note.NoteType noteType) {
        playDefaultNoteSound(noteType, 0.5f);
    }
    
    private void playDefaultNoteSound(Note.NoteType noteType, float volume) {
        if (serverMode && noteBlockManager != null) {
            // В серверном режиме создаем временную ноту для воспроизведения через нотные блоки
            Note tempNote = new Note(noteType, System.currentTimeMillis(), 0);
            noteBlockManager.playNote(tempNote);
        } else {
            // В клиентском режиме используем обычные звуки
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null && client.world != null) {
                // Используем простую схему для дефолтных звуков
                float pitch = 0.5f + (noteType.getLane() * 0.2f); // Простое распределение
                
                client.world.playSound(
                    client.player,
                    client.player.getX(),
                    client.player.getY(), 
                    client.player.getZ(),
                    SoundEvents.BLOCK_NOTE_BLOCK_HARP.value(),
                    SoundCategory.MASTER,
                    volume,
                    pitch
                );
            }
        }
    }
    
    private float convertNBSKeyToPitch(int nbsKey, int nbsPitch) {
        // Улучшенная конвертация NBS клавиши (0-87) в Minecraft pitch
        // NBS: 0-87 (где 45 = F#4, средняя нота)
        // Minecraft: 0.5-2.0 (где 1.0 = F#4, средняя нота)
        
        // Базовая высота на основе клавиши
        float basePitch = (nbsKey - 45) / 12.0f; // Октавы от средней ноты
        
        // Дополнительная модификация высоты из NBS (обычно 0, но может быть ±100)
        float pitchModifier = nbsPitch / 100.0f;
        
        // Вычисляем финальную высоту
        float finalPitch = (float) Math.pow(2.0, basePitch + pitchModifier);
        
        // Ограничиваем диапазон Minecraft (0.5-2.0)
        finalPitch = Math.max(0.5f, Math.min(2.0f, finalPitch));
        
        return finalPitch;
    }
    
    private net.minecraft.sound.SoundEvent getNBSInstrumentSound(int instrument) {
        // Расширенный маппинг NBS инструментов на звуки Minecraft
        return switch (instrument) {
            case 0 -> SoundEvents.BLOCK_NOTE_BLOCK_HARP.value();      // Пианино/Арфа
            case 1 -> SoundEvents.BLOCK_NOTE_BLOCK_BASS.value();      // Бас
            case 2 -> SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM.value();  // Большой барабан
            case 3 -> SoundEvents.BLOCK_NOTE_BLOCK_SNARE.value();     // Малый барабан
            case 4 -> SoundEvents.BLOCK_NOTE_BLOCK_HAT.value();       // Хай-хэт
            case 5 -> SoundEvents.BLOCK_NOTE_BLOCK_GUITAR.value();    // Гитара
            case 6 -> SoundEvents.BLOCK_NOTE_BLOCK_FLUTE.value();     // Флейта
            case 7 -> SoundEvents.BLOCK_NOTE_BLOCK_BELL.value();      // Колокольчик
            case 8 -> SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value();     // Куранты
            case 9 -> SoundEvents.BLOCK_NOTE_BLOCK_XYLOPHONE.value(); // Ксилофон
            case 10 -> SoundEvents.BLOCK_NOTE_BLOCK_IRON_XYLOPHONE.value(); // Железный ксилофон
            case 11 -> SoundEvents.BLOCK_NOTE_BLOCK_COW_BELL.value(); // Коровий колокольчик
            case 12 -> SoundEvents.BLOCK_NOTE_BLOCK_DIDGERIDOO.value(); // Диджериду
            case 13 -> SoundEvents.BLOCK_NOTE_BLOCK_BIT.value();      // Бит
            case 14 -> SoundEvents.BLOCK_NOTE_BLOCK_BANJO.value();    // Банджо
            case 15 -> SoundEvents.BLOCK_NOTE_BLOCK_PLING.value();    // Плинг
            // Дополнительные инструменты для расширенных NBS файлов
            case 16 -> SoundEvents.BLOCK_NOTE_BLOCK_HARP.value();     // Дополнительная арфа
            case 17 -> SoundEvents.BLOCK_NOTE_BLOCK_GUITAR.value();   // Дополнительная гитара
            case 18 -> SoundEvents.BLOCK_NOTE_BLOCK_FLUTE.value();    // Дополнительная флейта
            case 19 -> SoundEvents.BLOCK_NOTE_BLOCK_BELL.value();     // Дополнительный колокольчик
            case 20 -> SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value();    // Дополнительные куранты
            default -> SoundEvents.BLOCK_NOTE_BLOCK_HARP.value();     // Дефолт - арфа
        };
    }
    
    // Getters
    public List<Note> getNotes() { return notes; }
    public List<NoteParticle> getParticles() { return particles; }
    public List<LoopLine> getLoopLines() { return loopLines; }
    public int getScore() { return score; }
    public int getCombo() { return combo; }
    public int getMaxCombo() { return maxCombo; }
    public int getPerfectHits() { return perfectHits; }
    public int getGoodHits() { return goodHits; }
    public int getOkHits() { return okHits; }
    public int getMissedHits() { return missedHits; }
    public float getHitZoneY() { return hitZoneY; }
    public float getHitTolerance() { return hitTolerance; }
    public float getSongTempo() { 
        // ИСПРАВЛЕНО: В режиме практики возвращаем текущий темп практики
        return practiceMode ? practiceCurrentTempo : songTempo; 
    }
    public float getCurrentNoteSpeed() { return calculateNoteSpeed(); }
    public int getLaneCount() { return laneCount; }
    public int getCurrentLoopNumber() { return currentLoopNumber; }
    public boolean isWaitingForNotesToFinish() { return waitingForNotesToFinish; }
    
    /**
     * Устанавливает ширину экрана для правильного расчета позиций частиц
     */
    public void setScreenWidth(int screenWidth) {
        this.screenWidth = screenWidth;
    }
    
    /**
     * НОВОЕ: Проверяет, должна ли клавиша быть подсвечена
     */
    public boolean isKeyHighlighted(Note.NoteType noteType) {
        Long pressTime = keyPressTime.get(noteType);
        if (pressTime == null) return false;
        
        long currentTime = System.currentTimeMillis();
        return (currentTime - pressTime) < keyHighlightDuration;
    }
    
    /**
     * НОВОЕ: Проверяет, активен ли режим практики
     */
    public boolean isPracticeMode() {
        return practiceMode;
    }
    
    /**
     * НОВОЕ: Проверяет, активен ли автоматический режим
     */
    public boolean isAutoMode() {
        return autoMode;
    }
    
    /**
     * НОВОЕ: Проверяет, активен ли серверный режим
     */
    public boolean isServerMode() {
        return serverMode;
    }
    
    /**
     * НОВОЕ: Переключает автоматический режим
     */
    public void toggleAutoMode() {
        autoMode = !autoMode;
        System.out.println("Автоматический режим: " + (autoMode ? "ВКЛЮЧЕН" : "ВЫКЛЮЧЕН"));
    }
    
    /**
     * НОВОЕ: Получает информацию о режиме практики
     */
    public String getPracticeModeInfo() {
        if (!practiceMode) return "";
        return String.format("Practice: %.1f/%.1f TPS (step: %.1f)", 
                           practiceCurrentTempo, practiceEndTempo, practiceStepTempo);
    }
    
    /**
     * НОВОЕ: Перезапускает текущий цикл, сохраняя прогресс тренировки
     */
    public void restartCurrentCycle() {
        if (!usingNBSPatterns || nbsPatterns.isEmpty()) {
            return; // Перезапуск доступен только для NBS песен
        }
        
        System.out.println("Перезапуск цикла " + currentLoopNumber + " (темп: " + (practiceMode ? practiceCurrentTempo : songTempo) + " TPS)");
        
        // Очищаем все активные ноты и эффекты
        notes.clear();
        particles.clear();
        loopLines.clear();
        
        // Сбрасываем состояние цикла, но НЕ сбрасываем номер цикла и темп
        songCycleActive = false;
        waitingForNotesToFinish = false;
        currentPatternIndex = 0;
        
        // Немедленно запускаем новый цикл с текущими настройками (перезапуск)
        long currentTime = System.currentTimeMillis();
        startNewSongCycle(currentTime, true);
    }
}