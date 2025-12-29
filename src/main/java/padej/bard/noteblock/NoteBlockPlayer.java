package padej.bard.noteblock;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.NoteBlock;
import net.minecraft.block.enums.NoteBlockInstrument;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import padej.bard.game.NBSNotePattern;
import padej.bard.nbs.NBSSongManager;
import padej.bard.noteblock.rotation.RotationController;
import padej.bard.util.BardLogger;
import padej.bard.noteblock.util.NoteBlockUtils;

import java.util.*;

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
    
    private static final int SEARCH_RADIUS = 10;
    private static final int MAX_REACH_DISTANCE = 5;
    
    private final RotationController rotationController = new RotationController();
    
    private NoteBlockPlayer() {
        ClientTickEvents.END_CLIENT_TICK.register(this);
    }
    
    public static void startPlayback(String songName) {
        if (instance != null && isPlaying) {
            stop();
        }
        
        instance = new NoteBlockPlayer();
        instance.initializePlayback(songName);
    }
    
    public static void startPracticePlayback(String songName, float startTempo, float endTempo, float stepTempo) {
        startPlayback(songName);
    }
    
    public static NoteBlockPlayer getInstance() {
        return instance;
    }
    
    public NoteBlockManager getNoteBlockManager() {
        return null;
    }
    
    public static void stop() {
        if (instance != null) {
            isPlaying = false;
            instance.cleanup();
            instance = null;
        }
    }
    
    public static boolean isPlaying() {
        return isPlaying;
    }
    
    private void initializePlayback(String songName) {
        this.currentSong = songName;

        try {
            List<NBSNotePattern> patterns = NBSSongManager.getNBSSongPatterns(songName, 4);
            if (patterns.isEmpty()) {
                BardLogger.error("Не удалось загрузить паттерны песни: " + songName);
                return;
            }

            songNotes.clear();
            for (NBSNotePattern pattern : patterns) {
                songNotes.addAll(pattern.getNotes());
            }

            songNotes.sort(Comparator.comparing(NBSNotePattern.NBSPatternNote::getTimeOffset));

            scanForNoteBlocks();

            assignNotesToBlocks();

            // Set up continuous rotation for the entire song
            setupContinuousRotationForSong(songName, 4);

            isInitialized = true;
            isPlaying = true;
            playbackStartTime = System.currentTimeMillis();
            currentNoteIndex = 0;

        } catch (Exception e) {
            BardLogger.error("Ошибка инициализации воспроизведения: " + e.getMessage());
        }
    }
    
    private void scanForNoteBlocks() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        ClientPlayerEntity player = client.player;
        
        if (world == null || player == null) return;
        
        availableNoteBlocks.clear();
        BlockPos playerPos = player.getBlockPos();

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

            BlockPos belowPos = pos.down();
            BlockState belowState = world.getBlockState(belowPos);

            NoteBlockInstrument instrument = NoteBlockUtils.getInstrumentFromBlock(state);
            if (instrument == null) {
                instrument = getInstrumentFromBlockFallback(belowState);
            }
            
            return new NoteBlockInfo(pos, note, instrument);
        } catch (Exception e) {
            return null;
        }
    }
    
    private NoteBlockInstrument getInstrumentFromBlockFallback(BlockState belowState) {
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
    
    private void assignNotesToBlocks() {
        noteAssignments.clear();
        
        for (NBSNotePattern.NBSPatternNote songNote : songNotes) {
            NoteBlockInfo bestBlock = findBestMatchingBlock(songNote);
            if (bestBlock != null) {
                noteAssignments.put(songNote, bestBlock);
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
        
        return bestMatch;
    }
    
    private int calculateMatchScore(NBSNotePattern.NBSPatternNote songNote, NoteBlockInfo blockInfo) {
        int score = 0;

        if (NoteBlockUtils.isInstrumentMatch(blockInfo.instrument(), songNote.getNbsInstrument())) {
            score += 100;
        }

        int expectedNote = NoteBlockUtils.convertNBSKeyToNoteBlock(songNote.getNbsKey());
        if (expectedNote == blockInfo.note()) {
            score += 50;
        } else {
            int noteDifference = Math.abs(expectedNote - blockInfo.note());
            score -= noteDifference * 5;
        }
        
        return Math.max(0, score);
    }
    
    @Override
    public void onEndTick(MinecraftClient client) {
        if (!isPlaying || !isInitialized || client.player == null) return;

        long currentTime = System.currentTimeMillis();
        float elapsedSeconds = (currentTime - playbackStartTime) / 1000.0f;

        // Calculate the time it takes for a note to fall from top to hit zone
        // Using a standard note speed for the standalone player
        float noteSpeed = 200.0f; // Standard speed
        float distanceToHitZone = 500.0f; // Notes fall from y=-50 to hit zone at y=450 (500px total)
        float noteFallTime = distanceToHitZone / noteSpeed; // Time in seconds

        // Update continuous rotation with the absolute time using gameplay synchronization
        rotationController.updateContinuousRotationForGameplay(elapsedSeconds, noteFallTime);

        while (currentNoteIndex < songNotes.size()) {
            NBSNotePattern.NBSPatternNote note = songNotes.get(currentNoteIndex);

            if (note.getTimeOffset() <= elapsedSeconds) {
                playNote(note, client);
                currentNoteIndex++;
            } else {
                break;
            }
        }

        if (currentNoteIndex >= songNotes.size()) {
            stop();
        }
    }
    
    private void playNote(NBSNotePattern.NBSPatternNote note, MinecraftClient client) {
        NoteBlockInfo blockInfo = noteAssignments.get(note);
        if (blockInfo == null) {
            return;
        }

        if (NoteBlockUtils.canInteractWith(client.player, blockInfo.pos(), MAX_REACH_DISTANCE)) {
            NoteBlockUtils.clickNoteBlockImproved(client, blockInfo.pos());
        }
    }

    // Add method to set up continuous rotation for the entire song
    private void setupContinuousRotationForSong(String songName, int laneCount) {
        if (availableNoteBlocks.isEmpty()) {
            return;
        }

        try {
            List<NBSNotePattern> patterns = NBSSongManager.getNBSSongPatterns(songName, laneCount);
            if (patterns.isEmpty()) {
                BardLogger.warn("Не удалось загрузить паттерны песни для настройки непрерывного вращения");
                return;
            }

            MinecraftClient client = MinecraftClient.getInstance();
            ClientPlayerEntity player = client.player;
            if (player == null) {
                return;
            }

            // Collect all notes with their timing and find corresponding blocks
            List<RotationController.NoteBlockTiming> noteTimings = new ArrayList<>();
            NBSNotePattern pattern = patterns.get(0);

            for (NBSNotePattern.NBSPatternNote patternNote : pattern.getNotes()) {
                NoteBlockInfo blockInfo = findBestMatchingBlockForPatternNote(patternNote);
                if (blockInfo != null) {
                    noteTimings.add(new RotationController.NoteBlockTiming(blockInfo.pos(), patternNote.getTimeOffset()));
                }
            }

            // Set up the continuous rotation with the song's tempo
            float songTempo = pattern.getTempo(); // Get the tempo from the pattern
            rotationController.setupContinuousRotation(player, noteTimings, songTempo);
        } catch (Exception e) {
            BardLogger.error("Ошибка настройки непрерывного вращения: " + e.getMessage());
        }
    }

    // Helper method to find best matching block for a pattern note
    private NoteBlockInfo findBestMatchingBlockForPatternNote(NBSNotePattern.NBSPatternNote patternNote) {
        NoteBlockInfo bestMatch = null;
        int bestScore = -1;

        for (NoteBlockInfo blockInfo : availableNoteBlocks) {
            int score = calculateMatchScoreForPatternNote(patternNote, blockInfo);
            if (score > bestScore) {
                bestScore = score;
                bestMatch = blockInfo;
            }
        }

        return bestMatch;
    }

    // Helper method to calculate match score for pattern note
    private int calculateMatchScoreForPatternNote(NBSNotePattern.NBSPatternNote patternNote, NoteBlockInfo blockInfo) {
        int score = 0;

        if (NoteBlockUtils.isInstrumentMatch(blockInfo.instrument(), patternNote.getNbsInstrument())) {
            score += 100;
        }

        int expectedNote = NoteBlockUtils.convertNBSKeyToNoteBlock(patternNote.getNbsKey());
        if (expectedNote == blockInfo.note()) {
            score += 50;
        } else {
            int noteDifference = Math.abs(expectedNote - blockInfo.note());
            score -= noteDifference * 5;
        }

        return Math.max(0, score);
    }
    
    private void cleanup() {
        songNotes.clear();
        availableNoteBlocks.clear();
        noteAssignments.clear();
        isInitialized = false;

        rotationController.reset();
    }

    private record NoteBlockInfo(BlockPos pos, int note, NoteBlockInstrument instrument) {

        @Override
            public String toString() {
                return String.format("NoteBlock[%s, note=%d, instrument=%s]", pos, note, instrument);
            }
        }
}