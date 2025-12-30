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
import padej.bard.noteblock.rotation.MovementController;
import padej.bard.util.BardLogger;
import padej.bard.noteblock.util.NoteBlockUtils;

import java.util.*;

public class NoteBlockManager {
    private final List<NoteBlockInfo> availableNoteBlocks = new ArrayList<>();
    private final Map<Note, NoteBlockInfo> noteAssignments = new HashMap<>();
    private boolean isInitialized = false;

    private static final int SEARCH_RADIUS = 10;
    private static final int MAX_REACH_DISTANCE = 5;

    private final RotationController rotationController = new RotationController();
    private final MovementController movementController = new MovementController();

    // Информация о текущей песне для пересчета аима
    private String currentSongName;
    private int currentLaneCount;

    public NoteBlockManager() {
        initialize();
    }

    public void initialize() {
        scanForNoteBlocks();
        isInitialized = true;
    }

    public boolean checkSongCompatibility(String songName, int laneCount) {
        CompatibilityResult result = checkSongCompatibilityDetailed(songName, laneCount);
        return result.isCompatible();
    }

    public CompatibilityResult checkSongCompatibilityDetailed(String songName, int laneCount) {
        if (!isInitialized || availableNoteBlocks.isEmpty()) {
            return new CompatibilityResult(false, new ArrayList<>(), 0, 0, availableNoteBlocks.size());
        }

        try {
            List<padej.bard.game.NBSNotePattern> patterns = padej.bard.nbs.NBSSongManager.getNBSSongPatterns(songName, laneCount);
            if (patterns.isEmpty()) {
                BardLogger.warn("Не удалось загрузить паттерны песни для проверки совместимости");
                return new CompatibilityResult(false, new ArrayList<>(), 0, 0, availableNoteBlocks.size());
            }

            Set<String> requiredNoteTypes = new HashSet<>();
            Set<String> availableNoteTypes = new HashSet<>();

            NBSNotePattern pattern = patterns.get(0);
            for (NBSNotePattern.NBSPatternNote note : pattern.getNotes()) {
                int convertedNote = NoteBlockUtils.convertNBSKeyToNoteBlock(note.getNbsKey());
                String noteKey = note.getNbsInstrument() + "_" + convertedNote;
                requiredNoteTypes.add(noteKey);
            }

            for (NoteBlockInfo block : availableNoteBlocks) {
                for (int nbsInstrument = 0; nbsInstrument <= 15; nbsInstrument++) {
                    if (NoteBlockUtils.isInstrumentMatch(block.getInstrument(), nbsInstrument)) {
                        String noteKey = nbsInstrument + "_" + block.getNote();
                        availableNoteTypes.add(noteKey);
                    }
                }
            }

            Set<String> missingNotes = new HashSet<>(requiredNoteTypes);
            missingNotes.removeAll(availableNoteTypes);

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
                BardLogger.warn("Отсутствующие ноты для песни:");
                for (CompatibilityResult.MissingNoteInfo missingNote : missingNotesList) {
                    BardLogger.warn("  - " + missingNote);
                }
            }

            return new CompatibilityResult(compatible, missingNotesList,
                    requiredNoteTypes.size(), availableNoteTypes.size(),
                    availableNoteBlocks.size());

        } catch (Exception e) {
            return new CompatibilityResult(false, new ArrayList<>(), 0, 0, availableNoteBlocks.size());
        }
    }

    private void scanForNoteBlocks() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        ClientPlayerEntity player = client.player;

        if (world == null || player == null) return;

        BlockPos playerPos = player.getBlockPos();
        availableNoteBlocks.clear();

        for (int x = -SEARCH_RADIUS; x <= SEARCH_RADIUS; x++) {
            for (int y = -SEARCH_RADIUS; y <= SEARCH_RADIUS; y++) {
                for (int z = -SEARCH_RADIUS; z <= SEARCH_RADIUS; z++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    BlockState state = world.getBlockState(pos);

                    if (state.getBlock() == Blocks.NOTE_BLOCK) {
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
    }

    private NoteBlockInfo analyzeNoteBlock(ClientWorld world, BlockPos pos, BlockState state) {
        try {
            int note = state.get(NoteBlock.NOTE);

            NoteBlockInstrument instrument = getInstrumentFromBlockState(state);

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

    private NoteBlockInstrument getInstrumentFromBlockState(BlockState state) {
        try {
            NoteBlockInstrument instrument = NoteBlockUtils.getInstrumentFromBlock(state);
            
            return instrument;
            
        } catch (Exception e) {
            System.err.println("Ошибка получения инструмента из block state: " + e.getMessage());
            e.printStackTrace();
            return null;
        }
    }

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
            return NoteBlockInstrument.HARP;
        }
    }

    public void playNote(Note note) {
        if (!isInitialized) return;

        NoteBlockInfo blockInfo = findBestMatchingBlock(note);
        if (blockInfo == null) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;

        if (player == null || client.getNetworkHandler() == null) return;

        if (!rotationController.canRotateToBlock(player, blockInfo.getPos())) {
            return;
        }

        boolean directRotationSuccess = rotationController.rotateToBlockDirect(player, blockInfo.getPos());

        if (directRotationSuccess) {
            try { Thread.sleep(10); } catch (InterruptedException ignored) {}
            boolean isLookingAtBlock = rotationController.isLookingAtBlock(player, blockInfo.getPos(), 15.0f);

            if (!isLookingAtBlock) {
                rotationController.rotateToBlock(client, player, blockInfo.getPos());
            }
        }

        NoteBlockUtils.clickNoteBlockImproved(client, blockInfo.getPos());
    }

    public NoteBlockInfo findBestMatchingBlock(Note note) {
        NoteBlockInfo bestMatch = null;
        int bestScore = -1;

        for (NoteBlockInfo blockInfo : availableNoteBlocks) {
            int score = calculateMatchScore(note, blockInfo);
            if (score > bestScore) {
                bestScore = score;
                bestMatch = blockInfo;
            }
        }

        return bestScore >= 75 ? bestMatch : null;
    }

    private int calculateMatchScore(Note note, NoteBlockInfo blockInfo) {
        int score = 0;

        if (note.hasNbsSound()) {
            if (NoteBlockUtils.isInstrumentMatch(blockInfo.getInstrument(), note.getNbsInstrument())) {
                score += 100;
            } else {
                score -= 50;
            }

            int expectedNote = NoteBlockUtils.convertNBSKeyToNoteBlock(note.getNbsKey());
            if (expectedNote == blockInfo.getNote()) {
                score += 50;
            } else {
                int noteDifference = Math.abs(expectedNote - blockInfo.getNote());
                score -= noteDifference * 10;
            }

        } else {
            score += 25;
        }

        return Math.max(0, score);
    }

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

        for (int x = -SEARCH_RADIUS; x <= SEARCH_RADIUS; x++) {
            for (int y = -SEARCH_RADIUS; y <= SEARCH_RADIUS; y++) {
                for (int z = -SEARCH_RADIUS; z <= SEARCH_RADIUS; z++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    BlockState state = world.getBlockState(pos);

                    if (state.getBlock() == Blocks.NOTE_BLOCK) {
                        testedBlocks++;
                        System.out.println("DEBUG: Тестируем нотный блок в позиции " + pos);

                        NoteBlockInstrument blockStateInstrument = getInstrumentFromBlockState(state);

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

    public boolean isInitialized() {
        return isInitialized;
    }

    public int getAvailableBlockCount() {
        return availableNoteBlocks.size();
    }

    public void setupContinuousRotationForSong(String songName, int laneCount) {
        if (!isInitialized || availableNoteBlocks.isEmpty()) {
            return;
        }

        try {
            // Сохраняем информацию о песне для пересчета аима
            this.currentSongName = songName;
            this.currentLaneCount = laneCount;

            List<padej.bard.game.NBSNotePattern> patterns = padej.bard.nbs.NBSSongManager.getNBSSongPatterns(songName, laneCount);
            if (patterns.isEmpty()) {
                BardLogger.warn("Не удалось загрузить паттерны песни для настройки непрерывного вращения");
                return;
            }

            MinecraftClient client = MinecraftClient.getInstance();
            ClientPlayerEntity player = client.player;
            if (player == null) {
                return;
            }

            List<RotationController.NoteBlockTiming> noteTimings = new ArrayList<>();
            NBSNotePattern pattern = patterns.get(0);

            for (NBSNotePattern.NBSPatternNote patternNote : pattern.getNotes()) {
                Note mockNote = new Note(getNoteTypeForLaneIndex(0, laneCount), 0, 0,
                    patternNote.getNbsInstrument(), patternNote.getNbsKey(), patternNote.getNbsPitch());

                NoteBlockInfo blockInfo = findBestMatchingBlock(mockNote);
                if (blockInfo != null) {
                    noteTimings.add(new RotationController.NoteBlockTiming(blockInfo.getPos(), patternNote.getTimeOffset()));
                }
            }

            float songTempo = pattern.getTempo();
            rotationController.setupContinuousRotation(player, noteTimings, songTempo);

            // Запускаем контроллер движения и устанавливаем callback для пересчета аима
            movementController.start(player);
            movementController.setOnMovementFinished(() -> recalculateAimPath());
        } catch (Exception e) {
            BardLogger.error("Ошибка настройки непрерывного вращения: " + e.getMessage());
        }
    }

    private void recalculateAimPath() {
        if (currentSongName == null) return;

        try {
            MinecraftClient client = MinecraftClient.getInstance();
            ClientPlayerEntity player = client.player;
            if (player == null) return;

            List<padej.bard.game.NBSNotePattern> patterns = padej.bard.nbs.NBSSongManager.getNBSSongPatterns(currentSongName, currentLaneCount);
            if (patterns.isEmpty()) return;

            List<RotationController.NoteBlockTiming> noteTimings = new ArrayList<>();
            NBSNotePattern pattern = patterns.get(0);

            for (NBSNotePattern.NBSPatternNote patternNote : pattern.getNotes()) {
                Note mockNote = new Note(getNoteTypeForLaneIndex(0, currentLaneCount), 0, 0,
                    patternNote.getNbsInstrument(), patternNote.getNbsKey(), patternNote.getNbsPitch());

                NoteBlockInfo blockInfo = findBestMatchingBlock(mockNote);
                if (blockInfo != null) {
                    noteTimings.add(new RotationController.NoteBlockTiming(blockInfo.getPos(), patternNote.getTimeOffset()));
                }
            }

            float songTempo = pattern.getTempo();
            rotationController.setupContinuousRotation(player, noteTimings, songTempo);

            System.out.println("DEBUG: Aim path recalculated after movement");
        } catch (Exception e) {
            BardLogger.error("Ошибка пересчета пути аима: " + e.getMessage());
        }
    }

    public void updateContinuousRotation() {
        rotationController.updateContinuousRotation();
    }

    public void updateContinuousRotationWithTime(float absoluteGameTime) {
        rotationController.updateContinuousRotation(absoluteGameTime);
    }

    public void updateContinuousRotationWithSync(float absoluteGameTime) {
        rotationController.updateContinuousRotationForCyclic(absoluteGameTime);
    }

    public void updateContinuousRotationForCyclic(float absoluteGameTime) {
        rotationController.updateContinuousRotationForCyclic(absoluteGameTime);
    }

    public void updateContinuousRotationForGameplay(float absoluteGameTime, float noteFallTime) {
        rotationController.updateContinuousRotationForGameplay(absoluteGameTime, noteFallTime);

        // Обновляем движение персонажа
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && movementController.isActive()) {
            movementController.update(client.player);
        }
    }

    public void stopMovement() {
        movementController.stop();
    }

    public MovementController getMovementController() {
        return movementController;
    }

    private Note.NoteType getNoteTypeForLaneIndex(int laneIndex, int laneCount) {
        if (laneCount == 4) {
            return switch (laneIndex) {
                case 0 -> Note.NoteType.X;
                case 1 -> Note.NoteType.C;
                case 2 -> Note.NoteType.M;
                case 3 -> Note.NoteType.COMMA;
                default -> Note.NoteType.X;
            };
        } else {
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

    public static class NoteBlockInfo {
        private final BlockPos pos;
        private final int note;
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