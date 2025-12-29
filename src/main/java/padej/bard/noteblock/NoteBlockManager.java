package padej.bard.noteblock;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.NoteBlock;
import net.minecraft.block.enums.NoteBlockInstrument;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import padej.bard.game.NBSNotePattern;
import padej.bard.game.Note;
import padej.bard.noteblock.rotation.RotationController;

import java.util.*;

/**
 * Менеджер для управления нотными блоками в server режиме ритм-игры
 */
public class NoteBlockManager {
    private final List<NoteBlockInfo> availableNoteBlocks = new ArrayList<>();
    private final Map<Note, NoteBlockInfo> noteAssignments = new HashMap<>();
    private boolean isInitialized = false;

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

    public NoteBlockManager() {
        // Инициализация при создании
        initialize();
    }

    /**
     * Инициализирует менеджер нотных блоков
     */
    public void initialize() {
        scanForNoteBlocks();
        isInitialized = true;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.sendMessage(net.minecraft.text.Text.of("§7Найдено нотных блоков: " + availableNoteBlocks.size()), false);
        }
    }

    /**
     * НОВОЕ: Проверяет совместимость с песней перед запуском игры
     */
    public boolean checkSongCompatibility(String songName, int laneCount) {
        CompatibilityResult result = checkSongCompatibilityDetailed(songName, laneCount);
        return result.isCompatible();
    }

    /**
     * НОВОЕ: Проверяет совместимость с песней и возвращает детальную информацию
     */
    public CompatibilityResult checkSongCompatibilityDetailed(String songName, int laneCount) {
        if (!isInitialized || availableNoteBlocks.isEmpty()) {
            return new CompatibilityResult(false, new ArrayList<>(), 0, 0, availableNoteBlocks.size());
        }

        try {
            // Загружаем паттерны песни для анализа
            List<padej.bard.game.NBSNotePattern> patterns = padej.bard.nbs.NBSSongManager.getNBSSongPatterns(songName, laneCount);
            if (patterns.isEmpty()) {
                System.out.println("Не удалось загрузить паттерны песни для проверки совместимости");
                return new CompatibilityResult(false, new ArrayList<>(), 0, 0, availableNoteBlocks.size());
            }

            // Анализируем все уникальные ноты в песне
            Set<String> requiredNoteTypes = new HashSet<>();
            Set<String> availableNoteTypes = new HashSet<>();

            // Собираем все уникальные комбинации инструмент+нота из песни
            NBSNotePattern pattern = patterns.get(0);
            for (NBSNotePattern.NBSPatternNote note : pattern.getNotes()) {
                int convertedNote = convertNBSKeyToNoteBlock(note.getNbsKey());
                String noteKey = note.getNbsInstrument() + "_" + convertedNote;
                requiredNoteTypes.add(noteKey);

                // ВРЕМЕННАЯ ОТЛАДКА: Проверяем новую конвертацию
                System.out.println("НОВАЯ конвертация - NBS ключ " + note.getNbsKey() + " -> нота " + convertedNote);
            }

            // Собираем все доступные комбинации инструмент+нота из блоков
            for (NoteBlockInfo block : availableNoteBlocks) {
                // Для каждого блока проверяем какие NBS инструменты он может воспроизводить
                for (int nbsInstrument = 0; nbsInstrument <= 15; nbsInstrument++) {
                    if (isInstrumentMatch(nbsInstrument, block.getInstrument())) {
                        String noteKey = nbsInstrument + "_" + block.getNote();
                        availableNoteTypes.add(noteKey);
                    }
                }
            }

            // Проверяем покрытие
            Set<String> missingNotes = new HashSet<>(requiredNoteTypes);
            missingNotes.removeAll(availableNoteTypes);

            // Создаем список недостающих нот с понятными названиями
            List<CompatibilityResult.MissingNoteInfo> missingNotesList = new ArrayList<>();
            for (String missing : missingNotes) {
                String[] parts = missing.split("_");
                int instrument = Integer.parseInt(parts[0]);
                int note = Integer.parseInt(parts[1]);
                String instrumentName = getNBSInstrumentName(instrument);
                missingNotesList.add(new CompatibilityResult.MissingNoteInfo(instrument, note, instrumentName));
            }

            boolean compatible = missingNotes.isEmpty();

            if (!compatible) {
                System.out.println("Отсутствующие ноты:");
                for (CompatibilityResult.MissingNoteInfo missingNote : missingNotesList) {
                    System.out.println("  - " + missingNote);
                }
            }

            return new CompatibilityResult(compatible, missingNotesList,
                    requiredNoteTypes.size(), availableNoteTypes.size(),
                    availableNoteBlocks.size());

        } catch (Exception e) {
            return new CompatibilityResult(false, new ArrayList<>(), 0, 0, availableNoteBlocks.size());
        }
    }

    /**
     * Сканирует область вокруг игрока в поисках нотных блоков
     */
    private void scanForNoteBlocks() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        ClientPlayerEntity player = client.player;

        if (world == null || player == null) return;

        BlockPos playerPos = player.getBlockPos();
        availableNoteBlocks.clear();

        System.out.println("DEBUG: Начинаем сканирование нотных блоков вокруг позиции " + playerPos);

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
                            System.out.println("DEBUG: Найден нотный блок в позиции " + pos + " (расстояние: " + String.format("%.2f", distance) + ")");
                            NoteBlockInfo info = analyzeNoteBlock(world, pos, state);
                            if (info != null) {
                                availableNoteBlocks.add(info);
                                System.out.println("DEBUG: Добавлен нотный блок: " + info);
                            } else {
                                System.out.println("DEBUG: Не удалось проанализировать нотный блок в " + pos);
                            }
                        } else {
                            System.out.println("DEBUG: Нотный блок в " + pos + " слишком далеко (расстояние: " + String.format("%.2f", distance) + ")");
                        }
                    }
                }
            }
        }

        System.out.println("Найдено доступных нотных блоков: " + availableNoteBlocks.size());
        
        // Выводим сводку по инструментам
        if (!availableNoteBlocks.isEmpty()) {
            System.out.println("DEBUG: Сводка по инструментам:");
            Map<NoteBlockInstrument, Integer> instrumentCounts = new HashMap<>();
            for (NoteBlockInfo block : availableNoteBlocks) {
                instrumentCounts.merge(block.getInstrument(), 1, Integer::sum);
            }
            for (Map.Entry<NoteBlockInstrument, Integer> entry : instrumentCounts.entrySet()) {
                System.out.println("  " + entry.getKey() + ": " + entry.getValue() + " блоков");
            }
        }
    }

    /**
     * Анализирует нотный блок и возвращает информацию о нем
     * ОБНОВЛЕНО: Теперь использует block state поле instrument вместо блока под нотным блоком
     */
    private NoteBlockInfo analyzeNoteBlock(ClientWorld world, BlockPos pos, BlockState state) {
        try {
            // Получаем ноту блока (0-24)
            int note = state.get(NoteBlock.NOTE);

            // НОВОЕ: Определяем инструмент из block state нотного блока
            NoteBlockInstrument instrument = getInstrumentFromBlockState(state);
            
            // Если не удалось получить инструмент из block state, используем fallback по блоку под ним
            if (instrument == null) {
                System.out.println("DEBUG: Не удалось получить инструмент из block state для блока " + pos + ", используем fallback");
                BlockPos belowPos = pos.down();
                BlockState belowState = world.getBlockState(belowPos);
                instrument = getInstrumentFromBlock(belowState);
            } else {
                System.out.println("DEBUG: Получен инструмент из block state для блока " + pos + ": " + instrument);
            }

            return new NoteBlockInfo(pos, note, instrument);
        } catch (Exception e) {
            System.err.println("Ошибка анализа нотного блока в " + pos + ": " + e.getMessage());
            return null;
        }
    }

    /**
     * НОВОЕ: Определяет инструмент нотного блока из block state
     */
    private NoteBlockInstrument getInstrumentFromBlockState(BlockState state) {
        try {
            // В Java Edition 1.13+ инструмент хранится в block state
            if (state.getBlock() != Blocks.NOTE_BLOCK) {
                System.out.println("DEBUG: Блок не является нотным блоком: " + state.getBlock());
                return null;
            }
            
            // Получаем инструмент из block state
            NoteBlockInstrument instrument = state.get(NoteBlock.INSTRUMENT);
            System.out.println("DEBUG: Найден инструмент в block state: " + instrument + " для блока");
            
            return instrument;
            
        } catch (Exception e) {
            System.err.println("Ошибка получения инструмента из block state: " + e.getMessage());
            e.printStackTrace();
            return null;
        }
    }

    /**
     * Определяет инструмент нотного блока на основе блока под ним (fallback метод)
     */
    private NoteBlockInstrument getInstrumentFromBlock(BlockState belowState) {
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

    /**
     * Воспроизводит ноту через нотный блок
     */
    public void playNote(Note note) {
        if (!isInitialized) return;

        // Обновляем счетчики пакетов
        updatePacketCounters();

        // Находим подходящий нотный блок для этой ноты
        NoteBlockInfo blockInfo = findBestMatchingBlock(note);
        if (blockInfo == null) {
            // Если нет подходящего блока, выводим предупреждение и не играем
            System.out.println("Предупреждение: Не найден подходящий нотный блок для ноты " + note.getType() +
                    (note.hasNbsSound() ? " (инструмент: " + note.getNbsInstrument() + ", ключ: " + note.getNbsKey() + ")" : ""));
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;

        if (player == null || client.getNetworkHandler() == null) return;

        // Проверяем, можем ли мы достать до блока
        if (!rotationController.canRotateToBlock(player, blockInfo.getPos())) {
            System.out.println("Предупреждение: Нотный блок " + blockInfo.getPos() + " слишком далеко");
            return;
        }

        // Поворачиваем игрока к нотному блоку (улучшенная система ротации)
        System.out.println("DEBUG: Attempting rotation to block " + blockInfo.getPos());
        
        // НОВОЕ: Сначала пробуем прямую ротацию
        boolean directRotationSuccess = rotationController.rotateToBlockDirect(player, blockInfo.getPos());
        System.out.println("DEBUG: Direct rotation success: " + directRotationSuccess);
        
        // Проверяем результат прямой ротации
        if (directRotationSuccess) {
            try { Thread.sleep(10); } catch (InterruptedException ignored) {}
            boolean isLookingAtBlock = rotationController.isLookingAtBlock(player, blockInfo.getPos(), 15.0f);
            System.out.println("DEBUG: Is looking at block after direct rotation: " + isLookingAtBlock);
            
            if (isLookingAtBlock) {
                System.out.println("DEBUG: Direct rotation successful, skipping packet-based rotation");
            } else {
                System.out.println("DEBUG: Direct rotation failed, trying packet-based rotation");
                boolean rotationSuccess = rotationController.rotateToBlock(client, player, blockInfo.getPos());
                System.out.println("DEBUG: Packet rotation success: " + rotationSuccess);
            }
        }
        
        // Убираем старые методы для упрощения отладки
        // if (!rotationSuccess) {
        //     System.out.println("DEBUG: Using fallback rotation method");
        //     turnPlayerToBlockImproved(client, player, blockInfo.getPos());
        // }
        // 
        // System.out.println("DEBUG: Also trying old rotation method for comparison");
        // turnPlayerToBlock(player, blockInfo.getPos());

        // Кликаем по нотному блоку (улучшенный метод)
        clickNoteBlockImproved(client, blockInfo.getPos());

        System.out.println("Играем ноту через блок: " + blockInfo + " для ноты " + note.getType());
    }

    /**
     * Находит наиболее подходящий нотный блок для ноты
     */
    private NoteBlockInfo findBestMatchingBlock(Note note) {
        NoteBlockInfo bestMatch = null;
        int bestScore = -1;

        for (NoteBlockInfo blockInfo : availableNoteBlocks) {
            int score = calculateMatchScore(note, blockInfo);
            if (score > bestScore) {
                bestScore = score;
                bestMatch = blockInfo;
            }
        }

        // ИСПРАВЛЕНО: Возвращаем блок только если он действительно хорошо подходит (score >= 75)
        // Это означает что должно быть хорошее соответствие инструмента И ноты
        return bestScore >= 75 ? bestMatch : null;
    }

    /**
     * Вычисляет оценку соответствия ноты и нотного блока
     */
    private int calculateMatchScore(Note note, NoteBlockInfo blockInfo) {
        int score = 0;

        // Проверяем соответствие инструмента (если у ноты есть NBS информация)
        if (note.hasNbsSound()) {
            if (isInstrumentMatch(note.getNbsInstrument(), blockInfo.getInstrument())) {
                score += 100; // Высокий приоритет для соответствия инструмента
            } else {
                score -= 50; // Штраф за несоответствие инструмента
            }

            // Проверяем соответствие ноты
            int expectedNote = convertNBSKeyToNoteBlock(note.getNbsKey());
            if (expectedNote == blockInfo.getNote()) {
                score += 50; // Бонус за точное соответствие ноты
            } else {
                // Штраф за несоответствие ноты (более строгий)
                int noteDifference = Math.abs(expectedNote - blockInfo.getNote());
                score -= noteDifference * 10; // Увеличенный штраф
            }

            System.out.println("Оценка блока " + blockInfo + " для NBS ноты (инструмент: " + note.getNbsInstrument() +
                    ", ключ: " + note.getNbsKey() + " -> " + expectedNote + "): " + score);
        } else {
            // Для нот без NBS информации используем минимальную оценку
            score += 25;
            System.out.println("Оценка блока " + blockInfo + " для обычной ноты " + note.getType() + ": " + score);
        }

        return Math.max(0, score);
    }

    /**
     * Получает понятное название NBS инструмента
     */
    private String getNBSInstrumentName(int instrument) {
        return switch (instrument) {
            case 0 -> "Арфа";
            case 1 -> "Бас";
            case 2 -> "Большой барабан";
            case 3 -> "Малый барабан";
            case 4 -> "Хай-хэт";
            case 5 -> "Гитара";
            case 6 -> "Флейта";
            case 7 -> "Колокольчик";
            case 8 -> "Куранты";
            case 9 -> "Ксилофон";
            case 10 -> "Железный ксилофон";
            case 11 -> "Коровий колокольчик";
            case 12 -> "Диджериду";
            case 13 -> "Бит";
            case 14 -> "Банджо";
            case 15 -> "Плинг";
            default -> "Неизвестный инструмент " + instrument;
        };
    }

    /**
     * Проверяет соответствие NBS инструмента и инструмента нотного блока
     */
    private boolean isInstrumentMatch(int nbsInstrument, NoteBlockInstrument blockInstrument) {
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

    /**
     * Конвертирует NBS ключ в ноту нотного блока
     */
    private int convertNBSKeyToNoteBlock(int nbsKey) {
        // NBS ключи: 0-87, нотные блоки: 0-24
        // В стандарте NBS: ключ 33 = F4, что должно соответствовать ноте 0 в нотных блоках
        // ИСПРАВЛЕНО: Используем смещение -33 для приведения к базовым нотам
        int adjustedKey = nbsKey - 33; // Приводим к базе, где 33 становится 0
        return Math.max(0, Math.min(24, adjustedKey)); // Ограничиваем диапазоном 0-24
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
     * НОВОЕ: Проверяет, можем ли мы взаимодействовать с блоком (учитывает версию сервера)
     */
    private boolean canInteractWith(ClientPlayerEntity player, BlockPos blockPos) {
        Vec3d eyePos = player.getEyePos();
        // Используем консервативную проверку для совместимости со всеми версиями
        return eyePos.squaredDistanceTo(blockPos.toCenterPos()) <= 6.0 * 6.0;
    }

    /**
     * НОВОЕ: Улучшенный поворот игрока к нотному блоку через пакеты
     */
    private void turnPlayerToBlockImproved(MinecraftClient client, ClientPlayerEntity player, BlockPos blockPos) {
        long now = System.currentTimeMillis();

        System.out.println("DEBUG: Fallback rotation - checking cooldown");
        // Ограничиваем частоту поворотов головы (не чаще чем раз в 50мс)
        if (lastLookSentAt != -1L && now - lastLookSentAt < 50) {
            System.out.println("DEBUG: Fallback rotation skipped - cooldown active");
            return;
        }

        // Проверяем лимиты пакетов
        if (last100MsSpanEstimatedPackets >= last100MsReducePacketsAfter ||
                (reducePacketsUntil != -1L && reducePacketsUntil >= now)) {
            if (last100MsSpanEstimatedPackets >= last100MsReducePacketsAfter) {
                reducePacketsUntil = Math.max(reducePacketsUntil, now + 500);
            }
            System.out.println("DEBUG: Fallback rotation skipped - packet limit exceeded");
            return;
        }

        Vec3d playerPos = player.getEyePos();
        // ИСПРАВЛЕНО: Используем центр блока без дополнительного смещения
        Vec3d blockCenter = Vec3d.ofCenter(blockPos);
        Vec3d unit = blockCenter.subtract(playerPos).normalize();

        System.out.println("DEBUG: Fallback - Player eye pos: " + playerPos);
        System.out.println("DEBUG: Fallback - Block center: " + blockCenter);
        System.out.println("DEBUG: Fallback - Direction vector: " + unit);

        // Вычисляем yaw и pitch как в Disc Jockey
        float yaw = MathHelper.wrapDegrees((float) (MathHelper.atan2(unit.z, unit.x) * 57.2957763671875) - 90.0f);
        // ИСПРАВЛЕНО: Улучшенное вычисление pitch
        double horizontalDistance = Math.sqrt(unit.x * unit.x + unit.z * unit.z);
        float pitch = MathHelper.wrapDegrees((float) (-(MathHelper.atan2(unit.y, horizontalDistance) * 57.2957763671875)));

        System.out.println("DEBUG: Fallback rotation - sending packet yaw: " + yaw + ", pitch: " + pitch);
        System.out.println("DEBUG: Fallback - Horizontal distance: " + horizontalDistance);
        // Отправляем пакет поворота головы
        try {
            client.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(yaw, pitch, true, false));
            System.out.println("DEBUG: Fallback rotation packet sent successfully");
        } catch (Exception e) {
            System.err.println("DEBUG: Fallback rotation packet failed: " + e.getMessage());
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

        // Отправляем пакеты атаки блока (как в Disc Jockey)
        client.player.networkHandler.sendPacket(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos, Direction.UP, 0));
        last100MsSpanEstimatedPackets++;

        // Проверяем лимиты перед отправкой второго пакета
        if (last100MsSpanEstimatedPackets < last100MsReducePacketsAfter &&
                (reducePacketsUntil == -1L || reducePacketsUntil < now)) {
            client.player.networkHandler.sendPacket(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.ABORT_DESTROY_BLOCK, pos, Direction.UP, 0));
            last100MsSpanEstimatedPackets++;
        } else if (last100MsSpanEstimatedPackets >= last100MsReducePacketsAfter) {
            reducePacketsUntil = Math.max(reducePacketsUntil, now + 500);
        }

        // Анимация взмаха рукой (с контролем частоты)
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

    /**
     * Поворачивает игрока к нотному блоку (старый метод, оставлен для совместимости)
     */
    private void turnPlayerToBlock(ClientPlayerEntity player, BlockPos blockPos) {
        System.out.println("DEBUG: Old rotation method - calculating angles");
        Vec3d playerPos = player.getPos();
        Vec3d blockCenter = Vec3d.ofCenter(blockPos);

        Vec3d direction = blockCenter.subtract(playerPos).normalize();

        // Вычисляем yaw и pitch
        float yaw = (float) (Math.atan2(direction.z, direction.x) * 180.0 / Math.PI) - 90.0f;
        float pitch = (float) (-Math.asin(direction.y) * 180.0 / Math.PI);

        System.out.println("DEBUG: Old rotation method - setting yaw: " + yaw + ", pitch: " + pitch);
        // Плавно поворачиваем игрока
        player.setYaw(yaw);
        player.setPitch(pitch);
        System.out.println("DEBUG: Old rotation method - player rotation set");
    }

    /**
     * Кликает по нотному блоку левой кнопкой мыши (старый метод, оставлен для совместимости)
     */
    private void clickNoteBlock(MinecraftClient client, BlockPos pos) {
        if (client.interactionManager == null) return;

        // Создаем BlockHitResult для клика
        BlockHitResult hitResult = new BlockHitResult(
                Vec3d.ofCenter(pos),
                Direction.UP,
                pos,
                false
        );

        // Кликаем ЛЕВОЙ кнопкой мыши по блоку (для воспроизведения звука)
        client.interactionManager.attackBlock(pos, Direction.UP);
    }

    /**
     * НОВОЕ: Тестовый метод для проверки block state функциональности
     * Можно вызвать из команды для отладки
     */
    public void testNBTReading() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        ClientPlayerEntity player = client.player;

        if (world == null || player == null) {
            System.out.println("DEBUG: Мир или игрок недоступны для тестирования block state");
            return;
        }

        BlockPos playerPos = player.getBlockPos();
        System.out.println("DEBUG: Тестирование чтения block state нотных блоков вокруг позиции " + playerPos);

        int testedBlocks = 0;
        int successfulReads = 0;

        // Сканируем область вокруг игрока
        for (int x = -SEARCH_RADIUS; x <= SEARCH_RADIUS; x++) {
            for (int y = -SEARCH_RADIUS; y <= SEARCH_RADIUS; y++) {
                for (int z = -SEARCH_RADIUS; z <= SEARCH_RADIUS; z++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    BlockState state = world.getBlockState(pos);

                    if (state.getBlock() == Blocks.NOTE_BLOCK) {
                        testedBlocks++;
                        System.out.println("DEBUG: Тестируем нотный блок в позиции " + pos);
                        
                        // Тестируем получение инструмента из block state
                        NoteBlockInstrument blockStateInstrument = getInstrumentFromBlockState(state);
                        
                        // Сравниваем с fallback методом
                        BlockPos belowPos = pos.down();
                        BlockState belowState = world.getBlockState(belowPos);
                        NoteBlockInstrument fallbackInstrument = getInstrumentFromBlock(belowState);
                        
                        System.out.println("DEBUG: Результаты для блока " + pos + ":");
                        System.out.println("  Block state инструмент: " + blockStateInstrument);
                        System.out.println("  Fallback инструмент: " + fallbackInstrument);
                        System.out.println("  Блок под нотным блоком: " + belowState.getBlock());
                        System.out.println("  Нота блока: " + state.get(NoteBlock.NOTE));
                        
                        if (blockStateInstrument != null) {
                            successfulReads++;
                            System.out.println("  ✓ Block state чтение успешно");
                        } else {
                            System.out.println("  ✗ Block state чтение неудачно, используется fallback");
                        }
                        
                        System.out.println();
                    }
                }
            }
        }

        System.out.println("DEBUG: Тестирование завершено:");
        System.out.println("  Всего нотных блоков: " + testedBlocks);
        System.out.println("  Успешных block state чтений: " + successfulReads);
        System.out.println("  Процент успеха: " + (testedBlocks > 0 ? (successfulReads * 100 / testedBlocks) : 0) + "%");
    }

    /**
     * Проверяет, инициализирован ли менеджер
     */
    public boolean isInitialized() {
        return isInitialized;
    }

    /**
     * Получает количество доступных нотных блоков
     */
    public int getAvailableBlockCount() {
        return availableNoteBlocks.size();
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

        public BlockPos getPos() {
            return pos;
        }

        public int getNote() {
            return note;
        }

        public NoteBlockInstrument getInstrument() {
            return instrument;
        }

        @Override
        public String toString() {
            return String.format("NoteBlock[%s, note=%d, instrument=%s]", pos, note, instrument);
        }
    }
}