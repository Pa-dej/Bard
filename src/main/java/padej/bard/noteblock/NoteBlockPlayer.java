package padej.bard.noteblock;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.NoteBlock;
import net.minecraft.block.enums.NoteBlockInstrument;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import padej.bard.game.NBSNotePattern;
import padej.bard.nbs.NBSSongManager;
import padej.bard.noteblock.rotation.RotationController;

import java.util.*;

/**
 * Система автоматического воспроизведения NBS песен через нотные блоки в мире
 */
public class NoteBlockPlayer implements ClientTickEvents.EndTick {
    private static NoteBlockPlayer instance;
    private static boolean isPlaying = false;
    
    private final List<NBSNotePattern.NBSPatternNote> songNotes = new ArrayList<>();
    private final List<NoteBlockInfo> availableNoteBlocks = new ArrayList<>();
    private final Map<NBSNotePattern.NBSPatternNote, NoteBlockInfo> noteAssignments = new HashMap<>();
    
    private String currentSong;
    private long playbackStartTime;
    private int currentNoteIndex = 0;
    private boolean isInitialized = false;
    
    // Режим практики
    private boolean practiceMode = false;
    private float practiceStartTempo = 10.0f;
    private float practiceEndTempo = 20.0f;
    private float practiceStepTempo = 1.0f;
    private float practiceCurrentTempo = 10.0f;
    private float originalTempo = 10.0f;
    private int currentCycle = 0;
    private long cycleStartTime = 0;
    private long cycleDuration = 0;
    
    // Параметры поиска нотных блоков
    private static final int SEARCH_RADIUS = 10; // Радиус поиска нотных блоков
    private static final int MAX_REACH_DISTANCE = 5; // Максимальная дистанция для клика
    
    // НОВОЕ: Система контроля пакетов для предотвращения кика с сервера
    private long last100MsSpanAt = -1L;
    private int last100MsSpanEstimatedPackets = 0;
    private final int last100MsReducePacketsAfter = 30; // 300/10 пакетов за 100мс
    private final int last100MsStopPacketsAfter = 45; // 450/10 пакетов за 100мс
    private long reducePacketsUntil = -1L;
    private long stopPacketsUntil = -1L;
    private long lastLookSentAt = -1L;
    private long lastSwingSentAt = -1L;
    
    // НОВОЕ: Контроллер ротации для точного поворота к блокам
    private final RotationController rotationController = new RotationController();
    
    // НОВОЕ: Менеджер нотных блоков с поддержкой NBT
    private final NoteBlockManager noteBlockManager = new NoteBlockManager();
    
    private NoteBlockPlayer() {
        ClientTickEvents.END_CLIENT_TICK.register(this);
    }
    
    public static void startPlayback(String songName) {
        if (instance != null && isPlaying) {
            stop();
        }
        
        instance = new NoteBlockPlayer();
        instance.initializePlayback(songName, false, 0, 0, 0);
    }
    
    public static void startPracticePlayback(String songName, float startTempo, float endTempo, float stepTempo) {
        if (instance != null && isPlaying) {
            stop();
        }
        
        instance = new NoteBlockPlayer();
        instance.initializePlayback(songName, true, startTempo, endTempo, stepTempo);
    }
    
    public static void stop() {
        if (instance != null) {
            isPlaying = false;
            instance.cleanup();
            instance = null;
            
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null) {
                client.player.sendMessage(Text.of("§aВоспроизведение остановлено"), false);
            }
        }
    }
    
    public static boolean isPlaying() {
        return isPlaying;
    }
    
    /**
     * НОВОЕ: Получает экземпляр NoteBlockPlayer (создает если не существует)
     */
    public static NoteBlockPlayer getInstance() {
        if (instance == null) {
            instance = new NoteBlockPlayer();
        }
        return instance;
    }
    
    /**
     * НОВОЕ: Получает менеджер нотных блоков для доступа к block state функциональности
     */
    public NoteBlockManager getNoteBlockManager() {
        return noteBlockManager;
    }
    
    private void initializePlayback(String songName, boolean practiceMode, float startTempo, float endTempo, float stepTempo) {
        this.currentSong = songName;
        this.practiceMode = practiceMode;
        
        if (practiceMode) {
            this.practiceStartTempo = startTempo;
            this.practiceEndTempo = endTempo;
            this.practiceStepTempo = stepTempo;
            this.practiceCurrentTempo = startTempo;
        }
        
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            client.player.sendMessage(Text.of("§cОшибка: игрок или мир не доступны"), false);
            return;
        }
        
        // Загружаем ноты песни
        loadSongNotes(songName);
        
        // Ищем доступные нотные блоки
        scanForNoteBlocks();
        
        // Назначаем ноты на блоки
        assignNotesToBlocks();
        
        if (noteAssignments.isEmpty()) {
            client.player.sendMessage(Text.of("§cНе найдено подходящих нотных блоков для воспроизведения!"), false);
            client.player.sendMessage(Text.of("§7Убедитесь, что рядом есть настроенные нотные блоки"), false);
            return;
        }
        
        // Начинаем воспроизведение
        isPlaying = true;
        isInitialized = true;
        playbackStartTime = System.currentTimeMillis();
        currentNoteIndex = 0;
        
        if (practiceMode) {
            currentCycle = 1;
            cycleStartTime = playbackStartTime;
            calculateCycleDuration();
            
            client.player.sendMessage(Text.of("§aНачинается режим практики через нотные блоки: " + songName), false);
            client.player.sendMessage(Text.of("§7Темп: " + practiceCurrentTempo + " → " + practiceEndTempo + " TPS (шаг: " + practiceStepTempo + ")"), false);
        } else {
            client.player.sendMessage(Text.of("§aНачинается воспроизведение: " + songName), false);
        }
        
        client.player.sendMessage(Text.of("§7Найдено нотных блоков: " + availableNoteBlocks.size()), false);
        client.player.sendMessage(Text.of("§7Назначено нот: " + noteAssignments.size() + "/" + songNotes.size()), false);
    }
    
    private void loadSongNotes(String songName) {
        try {
            List<NBSNotePattern> patterns = NBSSongManager.getNBSSongPatterns(songName, 6);
            if (!patterns.isEmpty()) {
                NBSNotePattern pattern = patterns.get(0);
                songNotes.addAll(pattern.getNotes());
                originalTempo = pattern.getTempo();
                
                // Сортируем ноты по времени
                songNotes.sort(Comparator.comparing(NBSNotePattern.NBSPatternNote::getTimeOffset));
                
                System.out.println("Загружено нот для воспроизведения: " + songNotes.size());
                System.out.println("Оригинальный темп песни: " + originalTempo + " TPS");
            }
        } catch (Exception e) {
            System.err.println("Ошибка загрузки песни: " + e.getMessage());
        }
    }
    
    private void calculateCycleDuration() {
        if (songNotes.isEmpty()) return;
        
        // Находим максимальное время последней ноты
        float maxTime = 0;
        for (NBSNotePattern.NBSPatternNote note : songNotes) {
            maxTime = Math.max(maxTime, note.getTimeOffset());
        }
        
        // Добавляем буфер для завершения последних нот
        cycleDuration = (long)((maxTime + 2.0f) * 1000); // +2 секунды буфер
        
        System.out.println("Длительность цикла: " + (cycleDuration / 1000.0f) + " секунд");
    }
    
    private void scanForNoteBlocks() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        ClientPlayerEntity player = client.player;
        
        if (world == null || player == null) return;
        
        BlockPos playerPos = player.getBlockPos();
        availableNoteBlocks.clear();
        
        // Сканируем область вокруг игрока
        for (int x = -SEARCH_RADIUS; x <= SEARCH_RADIUS; x++) {
            for (int y = -SEARCH_RADIUS; y <= SEARCH_RADIUS; y++) {
                for (int z = -SEARCH_RADIUS; z <= SEARCH_RADIUS; z++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    BlockState state = world.getBlockState(pos);
                    
                    if (state.getBlock() == Blocks.NOTE_BLOCK) {
                        // Проверяем, можем ли мы достать до блока
                        double distance = player.getPos().distanceTo(Vec3d.ofCenter(pos));
                        if (distance <= MAX_REACH_DISTANCE) {
                            NoteBlockInfo info = analyzeNoteBlock(world, pos, state);
                            if (info != null) {
                                availableNoteBlocks.add(info);
                            }
                        }
                    }
                }
            }
        }
        
        System.out.println("Найдено доступных нотных блоков: " + availableNoteBlocks.size());
    }
    
    private NoteBlockInfo analyzeNoteBlock(ClientWorld world, BlockPos pos, BlockState state) {
        try {
            // Получаем ноту блока (0-24)
            int note = state.get(NoteBlock.NOTE);
            
            // Определяем инструмент на основе блока под нотным блоком
            BlockPos belowPos = pos.down();
            BlockState belowState = world.getBlockState(belowPos);
            
            // Используем простую логику определения инструмента по блоку
            NoteBlockInstrument instrument = getInstrumentFromBlock(belowState);
            
            return new NoteBlockInfo(pos, note, instrument);
        } catch (Exception e) {
            System.err.println("Ошибка анализа нотного блока в " + pos + ": " + e.getMessage());
            return null;
        }
    }
    
    /**
     * Определяет инструмент нотного блока на основе блока под ним
     */
    private NoteBlockInstrument getInstrumentFromBlock(BlockState belowState) {
        // Упрощенная логика определения инструмента
        // В реальной игре логика более сложная, но для наших целей этого достаточно
        
        String blockName = belowState.getBlock().toString().toLowerCase();
        
        if (blockName.contains("wood") || blockName.contains("log") || blockName.contains("plank")) {
            return NoteBlockInstrument.BASS;
        } else if (blockName.contains("stone") || blockName.contains("cobblestone")) {
            return NoteBlockInstrument.BASEDRUM;
        } else if (blockName.contains("sand")) {
            return NoteBlockInstrument.SNARE;
        } else if (blockName.contains("glass")) {
            return NoteBlockInstrument.HAT;
        } else if (blockName.contains("wool")) {
            return NoteBlockInstrument.GUITAR;
        } else if (blockName.contains("clay")) {
            return NoteBlockInstrument.FLUTE;
        } else if (blockName.contains("gold")) {
            return NoteBlockInstrument.BELL;
        } else if (blockName.contains("ice")) {
            return NoteBlockInstrument.CHIME;
        } else if (blockName.contains("bone")) {
            return NoteBlockInstrument.XYLOPHONE;
        } else if (blockName.contains("iron")) {
            return NoteBlockInstrument.IRON_XYLOPHONE;
        } else if (blockName.contains("soul")) {
            return NoteBlockInstrument.COW_BELL;
        } else if (blockName.contains("pumpkin")) {
            return NoteBlockInstrument.DIDGERIDOO;
        } else if (blockName.contains("emerald")) {
            return NoteBlockInstrument.BIT;
        } else if (blockName.contains("hay")) {
            return NoteBlockInstrument.BANJO;
        } else if (blockName.contains("glowstone")) {
            return NoteBlockInstrument.PLING;
        } else {
            return NoteBlockInstrument.HARP; // По умолчанию
        }
    }
    
    private void assignNotesToBlocks() {
        noteAssignments.clear();
        
        // Простая стратегия назначения: ищем ближайший подходящий блок для каждой ноты
        for (NBSNotePattern.NBSPatternNote songNote : songNotes) {
            NoteBlockInfo bestMatch = findBestMatchingBlock(songNote);
            if (bestMatch != null) {
                noteAssignments.put(songNote, bestMatch);
            }
        }
    }
    
    private NoteBlockInfo findBestMatchingBlock(NBSNotePattern.NBSPatternNote songNote) {
        NoteBlockInfo bestMatch = null;
        int bestScore = -1;
        
        for (NoteBlockInfo blockInfo : availableNoteBlocks) {
            int score = calculateMatchScore(songNote, blockInfo);
            if (score > bestScore) {
                bestScore = score;
                bestMatch = blockInfo;
            }
        }
        
        return bestScore > 0 ? bestMatch : null;
    }
    
    private int calculateMatchScore(NBSNotePattern.NBSPatternNote songNote, NoteBlockInfo blockInfo) {
        int score = 0;
        
        // Проверяем соответствие инструмента (приоритет)
        if (isInstrumentMatch(songNote.getNbsInstrument(), blockInfo.getInstrument())) {
            score += 100;
        }
        
        // Проверяем соответствие ноты (конвертируем NBS ключ в нотный блок)
        int expectedNote = convertNBSKeyToNoteBlock(songNote.getNbsKey());
        if (expectedNote == blockInfo.getNote()) {
            score += 50;
        } else {
            // Штраф за несоответствие ноты
            int noteDifference = Math.abs(expectedNote - blockInfo.getNote());
            score -= noteDifference * 5;
        }
        
        return Math.max(0, score);
    }
    
    private boolean isInstrumentMatch(int nbsInstrument, NoteBlockInstrument blockInstrument) {
        // Маппинг NBS инструментов на инструменты нотных блоков
        return switch (nbsInstrument) {
            case 0 -> blockInstrument == NoteBlockInstrument.HARP; // Пианино -> Арфа
            case 1 -> blockInstrument == NoteBlockInstrument.BASS; // Бас -> Бас
            case 2 -> blockInstrument == NoteBlockInstrument.BASEDRUM; // Большой барабан
            case 3 -> blockInstrument == NoteBlockInstrument.SNARE; // Малый барабан
            case 4 -> blockInstrument == NoteBlockInstrument.HAT; // Хай-хэт
            case 5 -> blockInstrument == NoteBlockInstrument.GUITAR; // Гитара
            case 6 -> blockInstrument == NoteBlockInstrument.FLUTE; // Флейта
            case 7 -> blockInstrument == NoteBlockInstrument.BELL; // Колокольчик
            case 8 -> blockInstrument == NoteBlockInstrument.CHIME; // Куранты
            case 9 -> blockInstrument == NoteBlockInstrument.XYLOPHONE; // Ксилофон
            case 10 -> blockInstrument == NoteBlockInstrument.IRON_XYLOPHONE; // Железный ксилофон
            case 11 -> blockInstrument == NoteBlockInstrument.COW_BELL; // Коровий колокольчик
            case 12 -> blockInstrument == NoteBlockInstrument.DIDGERIDOO; // Диджериду
            case 13 -> blockInstrument == NoteBlockInstrument.BIT; // Бит
            case 14 -> blockInstrument == NoteBlockInstrument.BANJO; // Банджо
            case 15 -> blockInstrument == NoteBlockInstrument.PLING; // Плинг
            default -> blockInstrument == NoteBlockInstrument.HARP; // По умолчанию арфа
        };
    }
    
    private int convertNBSKeyToNoteBlock(int nbsKey) {
        // NBS ключи: 0-87, нотные блоки: 0-24
        // В стандарте NBS: ключ 33 = F4, что должно соответствовать ноте 0 в нотных блоках
        // ИСПРАВЛЕНО: Используем смещение -33 для приведения к базовым нотам
        int adjustedKey = nbsKey - 33; // Приводим к базе, где 33 становится 0
        return Math.max(0, Math.min(24, adjustedKey)); // Ограничиваем диапазоном 0-24
    }
    
    @Override
    public void onEndTick(MinecraftClient client) {
        if (!isPlaying || !isInitialized || client.player == null) return;
        
        long currentTime = System.currentTimeMillis();
        
        if (practiceMode) {
            handlePracticeMode(client, currentTime);
        } else {
            handleNormalMode(client, currentTime);
        }
    }
    
    private void handleNormalMode(MinecraftClient client, long currentTime) {
        float elapsedSeconds = (currentTime - playbackStartTime) / 1000.0f;
        
        // Проверяем, есть ли ноты для воспроизведения
        while (currentNoteIndex < songNotes.size()) {
            NBSNotePattern.NBSPatternNote note = songNotes.get(currentNoteIndex);
            
            if (note.getTimeOffset() <= elapsedSeconds) {
                playNote(note);
                currentNoteIndex++;
            } else {
                break; // Еще не время для следующей ноты
            }
        }
        
        // Проверяем, закончилась ли песня
        if (currentNoteIndex >= songNotes.size()) {
            // Добавляем небольшую задержку для завершения последних нот
            if (elapsedSeconds > songNotes.get(songNotes.size() - 1).getTimeOffset() + 2.0f) {
                client.player.sendMessage(Text.of("§aВоспроизведение завершено: " + currentSong), false);
                stop();
            }
        }
    }
    
    private void handlePracticeMode(MinecraftClient client, long currentTime) {
        long cycleElapsed = currentTime - cycleStartTime;
        float cycleElapsedSeconds = cycleElapsed / 1000.0f;
        
        // Воспроизводим ноты в текущем цикле с учетом темпа практики
        float tempoMultiplier = practiceCurrentTempo / originalTempo;
        
        while (currentNoteIndex < songNotes.size()) {
            NBSNotePattern.NBSPatternNote note = songNotes.get(currentNoteIndex);
            float adjustedTime = note.getTimeOffset() / tempoMultiplier; // Ускоряем/замедляем время
            
            if (adjustedTime <= cycleElapsedSeconds) {
                playNote(note);
                currentNoteIndex++;
            } else {
                break;
            }
        }
        
        // Проверяем, завершился ли цикл
        if (cycleElapsed >= cycleDuration / tempoMultiplier) {
            // Цикл завершен
            if (practiceCurrentTempo < practiceEndTempo) {
                // Увеличиваем темп и начинаем новый цикл
                practiceCurrentTempo = Math.min(practiceCurrentTempo + practiceStepTempo, practiceEndTempo);
                currentCycle++;
                
                client.player.sendMessage(Text.of("§aЦикл " + (currentCycle - 1) + " завершен! Новый темп: " + practiceCurrentTempo + " TPS"), false);
                
                // Сбрасываем для нового цикла
                currentNoteIndex = 0;
                cycleStartTime = currentTime;
            } else {
                // Достигли максимального темпа
                client.player.sendMessage(Text.of("§aРежим практики завершен! Достигнут максимальный темп: " + practiceEndTempo + " TPS"), false);
                client.player.sendMessage(Text.of("§7Всего циклов: " + currentCycle), false);
                stop();
            }
        }
    }
    
    private void playNote(NBSNotePattern.NBSPatternNote note) {
        NoteBlockInfo blockInfo = noteAssignments.get(note);
        if (blockInfo == null) return;
        
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        
        if (player == null || client.getNetworkHandler() == null) return;
        
        // Обновляем счетчики пакетов
        updatePacketCounters();
        
        // Проверяем, можем ли мы достать до блока
        if (!rotationController.canRotateToBlock(player, blockInfo.getPos())) {
            System.out.println("Предупреждение: Нотный блок " + blockInfo.getPos() + " слишком далеко");
            return;
        }
        
        // Поворачиваем игрока к нотному блоку (улучшенная система ротации)
        System.out.println("DEBUG: Attempting rotation to block " + blockInfo.getPos());
        boolean rotationSuccess = rotationController.rotateToBlock(client, player, blockInfo.getPos());
        System.out.println("DEBUG: Rotation success: " + rotationSuccess);
        if (!rotationSuccess) {
            // Если не удалось повернуться (лимиты пакетов), используем fallback
            System.out.println("DEBUG: Using fallback rotation method");
            turnPlayerToBlockImproved(client, player, blockInfo.getPos());
        }
        
        // ВРЕМЕННО: Также пробуем старый метод для сравнения
        System.out.println("DEBUG: Also trying old rotation method for comparison");
        turnPlayerToBlock(player, blockInfo.getPos());
        
        // Кликаем по нотному блоку (улучшенный метод)
        clickNoteBlockImproved(client, blockInfo.getPos());
    }
    
    /**
     * НОВОЕ: Обновляет счетчики пакетов для контроля частоты отправки
     */
    private void updatePacketCounters() {
        long now = System.currentTimeMillis();
        
        if (last100MsSpanAt != -1L && now - last100MsSpanAt >= 100) {
            last100MsSpanEstimatedPackets = 0;
            last100MsSpanAt = now;
        } else if (last100MsSpanAt == -1L) {
            last100MsSpanAt = now;
            last100MsSpanEstimatedPackets = 0;
        }
    }
    
    /**
     * НОВОЕ: Проверяет, можем ли мы взаимодействовать с блоком
     */
    private boolean canInteractWith(ClientPlayerEntity player, BlockPos blockPos) {
        Vec3d eyePos = player.getEyePos();
        return eyePos.squaredDistanceTo(blockPos.toCenterPos()) <= 6.0 * 6.0;
    }
    
    /**
     * НОВОЕ: Улучшенный поворот игрока к нотному блоку через пакеты
     */
    private void turnPlayerToBlockImproved(MinecraftClient client, ClientPlayerEntity player, BlockPos blockPos) {
        long now = System.currentTimeMillis();
        
        System.out.println("DEBUG: Fallback rotation (Player) - checking cooldown");
        // Ограничиваем частоту поворотов головы
        if (lastLookSentAt != -1L && now - lastLookSentAt < 50) {
            System.out.println("DEBUG: Fallback rotation (Player) skipped - cooldown active");
            return;
        }
        
        // Проверяем лимиты пакетов
        if (last100MsSpanEstimatedPackets >= last100MsReducePacketsAfter || 
            (reducePacketsUntil != -1L && reducePacketsUntil >= now)) {
            if (last100MsSpanEstimatedPackets >= last100MsReducePacketsAfter) {
                reducePacketsUntil = Math.max(reducePacketsUntil, now + 500);
            }
            System.out.println("DEBUG: Fallback rotation (Player) skipped - packet limit exceeded");
            return;
        }
        
        Vec3d playerPos = player.getEyePos();
        // ИСПРАВЛЕНО: Используем центр блока без дополнительного смещения
        Vec3d blockCenter = Vec3d.ofCenter(blockPos);
        Vec3d unit = blockCenter.subtract(playerPos).normalize();
        
        System.out.println("DEBUG: Fallback (Player) - Player eye pos: " + playerPos);
        System.out.println("DEBUG: Fallback (Player) - Block center: " + blockCenter);
        System.out.println("DEBUG: Fallback (Player) - Direction vector: " + unit);
        
        float yaw = MathHelper.wrapDegrees((float) (MathHelper.atan2(unit.z, unit.x) * 57.2957763671875) - 90.0f);
        // ИСПРАВЛЕНО: Улучшенное вычисление pitch
        double horizontalDistance = Math.sqrt(unit.x * unit.x + unit.z * unit.z);
        float pitch = MathHelper.wrapDegrees((float) (-(MathHelper.atan2(unit.y, horizontalDistance) * 57.2957763671875)));
        
        System.out.println("DEBUG: Fallback rotation (Player) - sending packet yaw: " + yaw + ", pitch: " + pitch);
        System.out.println("DEBUG: Fallback (Player) - Horizontal distance: " + horizontalDistance);
        try {
            client.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(yaw, pitch, true, false));
            System.out.println("DEBUG: Fallback rotation (Player) packet sent successfully");
        } catch (Exception e) {
            System.err.println("DEBUG: Fallback rotation (Player) packet failed: " + e.getMessage());
            e.printStackTrace();
        }
        
        last100MsSpanEstimatedPackets++;
        lastLookSentAt = now;
    }
    
    /**
     * НОВОЕ: Улучшенный клик по нотному блоку через пакеты
     */
    private void clickNoteBlockImproved(MinecraftClient client, BlockPos pos) {
        long now = System.currentTimeMillis();
        
        // Проверяем лимиты пакетов
        if (last100MsSpanEstimatedPackets >= last100MsStopPacketsAfter || 
            (stopPacketsUntil != -1L && stopPacketsUntil >= now)) {
            if (last100MsSpanEstimatedPackets >= last100MsStopPacketsAfter) {
                stopPacketsUntil = Math.max(stopPacketsUntil, now + 250);
                reducePacketsUntil = Math.max(reducePacketsUntil, now + 10000);
            }
            return;
        }
        
        // Отправляем пакеты атаки блока
        client.player.networkHandler.sendPacket(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos, Direction.UP, 0));
        last100MsSpanEstimatedPackets++;
        
        if (last100MsSpanEstimatedPackets < last100MsReducePacketsAfter && 
            (reducePacketsUntil == -1L || reducePacketsUntil < now)) {
            client.player.networkHandler.sendPacket(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.ABORT_DESTROY_BLOCK, pos, Direction.UP, 0));
            last100MsSpanEstimatedPackets++;
        } else if (last100MsSpanEstimatedPackets >= last100MsReducePacketsAfter) {
            reducePacketsUntil = Math.max(reducePacketsUntil, now + 500);
        }
        
        // Анимация взмаха рукой
        if ((lastSwingSentAt == -1L || now - lastSwingSentAt >= 50) && 
            last100MsSpanEstimatedPackets < last100MsReducePacketsAfter && 
            (reducePacketsUntil == -1L || reducePacketsUntil < now)) {
            client.executeSync(() -> client.player.swingHand(Hand.MAIN_HAND));
            lastSwingSentAt = now;
            last100MsSpanEstimatedPackets++;
        } else if (last100MsSpanEstimatedPackets >= last100MsReducePacketsAfter) {
            reducePacketsUntil = Math.max(reducePacketsUntil, now + 500);
        }
    }
    
    private void turnPlayerToBlock(ClientPlayerEntity player, BlockPos blockPos) {
        Vec3d playerPos = player.getPos();
        Vec3d blockCenter = Vec3d.ofCenter(blockPos);
        
        Vec3d direction = blockCenter.subtract(playerPos).normalize();
        
        // Вычисляем yaw и pitch
        float yaw = (float) (Math.atan2(direction.z, direction.x) * 180.0 / Math.PI) - 90.0f;
        float pitch = (float) (-Math.asin(direction.y) * 180.0 / Math.PI);
        
        // Плавно поворачиваем игрока
        player.setYaw(yaw);
        player.setPitch(pitch);
    }
    
    private void clickNoteBlock(MinecraftClient client, BlockPos pos) {
        if (client.interactionManager == null) return;
        
        // Создаем BlockHitResult для клика
        BlockHitResult hitResult = new BlockHitResult(
            Vec3d.ofCenter(pos),
            Direction.UP,
            pos,
            false
        );
        
        // Кликаем правой кнопкой мыши по блоку
        client.interactionManager.interactBlock(client.player, Hand.MAIN_HAND, hitResult);
    }
    
    private void cleanup() {
        songNotes.clear();
        availableNoteBlocks.clear();
        noteAssignments.clear();
        isInitialized = false;
        practiceMode = false;
        currentCycle = 0;
        cycleStartTime = 0;
        cycleDuration = 0;
        
        // Сбрасываем состояние контроллера ротации
        rotationController.reset();
    }
    
    /**
     * Информация о нотном блоке в мире
     */
    private static class NoteBlockInfo {
        private final BlockPos pos;
        private final int note; // 0-24
        private final NoteBlockInstrument instrument;
        
        public NoteBlockInfo(BlockPos pos, int note, NoteBlockInstrument instrument) {
            this.pos = pos;
            this.note = note;
            this.instrument = instrument;
        }
        
        public BlockPos getPos() { return pos; }
        public int getNote() { return note; }
        public NoteBlockInstrument getInstrument() { return instrument; }
        
        @Override
        public String toString() {
            return String.format("NoteBlock[%s, note=%d, instrument=%s]", pos, note, instrument);
        }
    }
}