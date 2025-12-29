package padej.bard.game;

import net.minecraft.client.MinecraftClient;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import org.lwjgl.glfw.GLFW;
import padej.bard.util.BardLogger;

import java.util.*;

public class RhythmGame {
    private final List<Note> notes = new ArrayList<>();
    private final List<Note> notesToRemove = new ArrayList<>();
    private final List<NoteParticle> particles = new ArrayList<>();
    private final List<LoopLine> loopLines = new ArrayList<>();
    private final Random random = new Random();
    private final List<NotePattern> patterns = new ArrayList<>();
    private final List<NBSNotePattern> nbsPatterns = new ArrayList<>();
    private boolean usingNBSPatterns = false;
    private float songTempo = 10.0f;
    private int laneCount = 4;
    private int screenWidth = 800;

    private final Map<Note.NoteType, Long> keyPressTime = new HashMap<>();
    private final long keyHighlightDuration = 150;

    private boolean practiceMode = false;
    private float practiceStartTempo = 10.0f;
    private float practiceEndTempo = 20.0f;
    private float practiceStepTempo = 1.0f;
    private float practiceCurrentTempo = 10.0f;

    private boolean autoMode = false;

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

    private final float baseNoteSpeed = 200.0f;
    private final float hitZoneY = 450.0f;
    private final float hitTolerance = 50.0f;

    private long lastPatternSpawn = 0;
    private long patternSpawnInterval = 3000;
    private int currentPatternIndex = 0;

    private boolean songCycleActive = false;
    private long songCycleStartTime = 0;
    private long songCycleDuration = 0;
    private int currentLoopNumber = 0;
    private boolean waitingForNotesToFinish = false;

    public RhythmGame() {
        this.gameStartTime = System.currentTimeMillis();
        initializePatterns();
    }

    public RhythmGame(String songName) {
        this(songName, 4);
    }

    public RhythmGame(String songName, int laneCount) {
        this.gameStartTime = System.currentTimeMillis();
        this.laneCount = Math.max(4, Math.min(6, laneCount));

        if (songName != null) {
            initializePatternsFromNBS(songName);
        } else {
            initializePatterns();
        }
    }

    public RhythmGame(String songName, int laneCount, boolean serverMode) {
        this.gameStartTime = System.currentTimeMillis();
        this.laneCount = Math.max(4, Math.min(6, laneCount));
        this.serverMode = serverMode;

        if (serverMode) {
            this.noteBlockManager = new padej.bard.noteblock.NoteBlockManager();

            if (songName != null && !noteBlockManager.checkSongCompatibility(songName, this.laneCount)) {
                throw new RuntimeException("Недостаточно подходящих нотных блоков для воспроизведения песни!");
            }

            // Set up continuous rotation for the song
            if (songName != null) {
                noteBlockManager.setupContinuousRotationForSong(songName, this.laneCount);
            }
        }

        if (songName != null) {
            initializePatternsFromNBS(songName);
        } else {
            initializePatterns();
        }
    }

    public RhythmGame(String songName, int laneCount, float startTempo, float endTempo, float stepTempo) {
        this.gameStartTime = System.currentTimeMillis();
        this.laneCount = Math.max(4, Math.min(6, laneCount));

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

        if (practiceMode) {
            songTempo = practiceCurrentTempo;
        }
    }

    public RhythmGame(String songName, int laneCount, float startTempo, float endTempo, float stepTempo, boolean serverMode) {
        this.gameStartTime = System.currentTimeMillis();
        this.laneCount = Math.max(4, Math.min(6, laneCount));
        this.serverMode = serverMode;

        this.practiceMode = true;
        this.practiceStartTempo = Math.max(1.0f, startTempo);
        this.practiceEndTempo = Math.max(startTempo, endTempo);
        this.practiceStepTempo = Math.max(0.1f, stepTempo);
        this.practiceCurrentTempo = this.practiceStartTempo;

        if (serverMode) {
            this.noteBlockManager = new padej.bard.noteblock.NoteBlockManager();

            if (songName != null && !noteBlockManager.checkSongCompatibility(songName, this.laneCount)) {
                throw new RuntimeException("Недостаточно подходящих нотных блоков для воспроизведения песни!");
            }

            // Set up continuous rotation for the song
            if (songName != null) {
                noteBlockManager.setupContinuousRotationForSong(songName, this.laneCount);
            }
        }

        if (songName != null) {
            initializePatternsFromNBS(songName);
        } else {
            initializePatterns();
        }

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

                if (practiceMode) {
                    songTempo = practiceCurrentTempo;
                } else {
                    songTempo = nbsPatternsList.getFirst().getTempo();
                }

                calculateSongCycleDuration();

                patternSpawnInterval = 1000;
            } else {
                initializePatterns();
            }
        } catch (Exception e) {
            System.err.println("Ошибка загрузки NBS песни: " + e.getMessage());
            initializePatterns();
        }
    }

    private void calculateSongCycleDuration() {
        if (nbsPatterns.isEmpty()) return;

        NBSNotePattern singlePattern = nbsPatterns.get(0);
        float maxTime = 0;

        for (NBSNotePattern.NBSPatternNote note : singlePattern.getNotes()) {
            maxTime = Math.max(maxTime, note.getTimeOffset());
        }

        float effectiveTempo = practiceMode ? practiceCurrentTempo : songTempo;

        float noteSpeed = baseNoteSpeed * (float) Math.sqrt(effectiveTempo / 10.0f);
        noteSpeed = Math.max(0.7f, Math.min(2.0f, noteSpeed / baseNoteSpeed)) * baseNoteSpeed;

        float noteProcessingTime = (600 + 50) / noteSpeed;
        songCycleDuration = (long) ((maxTime + noteProcessingTime) * 1000);
    }

    private float calculateNoteSpeed() {
        float effectiveTempo = practiceMode ? practiceCurrentTempo : songTempo;

        float speedMultiplier;

        if (practiceMode) {
            speedMultiplier = effectiveTempo / 10.0f;

            speedMultiplier = Math.max(0.1f, Math.min(5.0f, speedMultiplier));
        } else {
            speedMultiplier = (float) Math.sqrt(effectiveTempo / 10.0f);
            speedMultiplier = Math.max(0.7f, Math.min(2.0f, speedMultiplier));
        }

        float finalSpeed = baseNoteSpeed * speedMultiplier;

        return finalSpeed;
    }

    public void update(float deltaTime) {
        long currentTime = System.currentTimeMillis();

        if (autoMode) {
            autoHitNotes(currentTime);
        }

        // Update continuous rotation if in server mode
        if (serverMode && noteBlockManager != null) {
            // Calculate the elapsed time since the game started
            float elapsedSeconds = (currentTime - gameStartTime) / 1000.0f;

            // Calculate the time it takes for a note to fall from top to hit zone
            float noteSpeed = getCurrentNoteSpeed();
            float distanceToHitZone = 450.0f; // Assuming notes fall from y=-50 to hit zone at y=450 (400px total)
            float noteFallTime = distanceToHitZone / noteSpeed; // Time in seconds

            noteBlockManager.updateContinuousRotationForGameplay(elapsedSeconds, noteFallTime);
        }

        if (usingNBSPatterns && !nbsPatterns.isEmpty()) {
            manageSongCycle(currentTime);
        } else {
            if (currentTime - lastPatternSpawn > patternSpawnInterval) {
                spawnPattern(currentTime);
                lastPatternSpawn = currentTime;
            }
        }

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

        notes.removeAll(notesToRemove);

        particles.removeIf(particle -> {
            particle.update(deltaTime);
            return !particle.isAlive();
        });

        loopLines.removeIf(loopLine -> {
            loopLine.update(deltaTime, currentTime);
            return loopLine.shouldRemove();
        });
    }

    private void autoHitNotes(long currentTime) {
        List<Note> notesToAutoHit = new ArrayList<>();

        for (Note note : notes) {
            if (!note.isHit() && !note.isMissed()) {
                float noteCenterY = note.getCurrentY() + 30;
                float distanceFromHitZone = Math.abs(noteCenterY - hitZoneY);

                if (distanceFromHitZone <= 5.0f) {
                    notesToAutoHit.add(note);
                }
            }
        }

        for (Note note : notesToAutoHit) {
            keyPressTime.put(note.getType(), currentTime);

            Note.HitResult result = note.hit(hitZoneY);
            handleHitResult(result, note.getType().getLane(), note);

            if (note.hasNbsSound()) {
                playNoteSound(note);
            } else {
                playDefaultNoteSound(note.getType());
            }

            if (result != Note.HitResult.MISS) {
                createHitParticles(note);
            }
        }
    }

    private void manageSongCycle(long currentTime) {
        if (!songCycleActive) {
            startNewSongCycle(currentTime);
        } else {
            long cycleElapsed = currentTime - songCycleStartTime;

            if (cycleElapsed >= songCycleDuration) {
                if (notes.isEmpty() || allNotesProcessed()) {
                    startNewSongCycle(currentTime);
                    waitingForNotesToFinish = false;
                } else {
                    if (!waitingForNotesToFinish) {
                        waitingForNotesToFinish = true;
                    }
                }
            } else {
                if (currentPatternIndex == 0 && currentTime - songCycleStartTime > 100) {
                    spawnNBSPattern(currentTime);
                    currentPatternIndex = 1;
                }
            }
        }
    }

    private void startNewSongCycle(long currentTime) {
        startNewSongCycle(currentTime, false);
    }

    private void startNewSongCycle(long currentTime, boolean isRestart) {
        if (!isRestart) {
            currentLoopNumber++;
        }

        songCycleActive = true;
        songCycleStartTime = currentTime;
        currentPatternIndex = 0;
        lastPatternSpawn = currentTime - patternSpawnInterval;

        if (practiceMode && currentLoopNumber > 1 && !isRestart) {
            float newTempo = practiceCurrentTempo + practiceStepTempo;
            if (newTempo <= practiceEndTempo) {
                practiceCurrentTempo = newTempo;
                songTempo = practiceCurrentTempo;

                calculateSongCycleDuration();
            }
        }

        if (practiceMode) {
            songTempo = practiceCurrentTempo;
        }

        spawnLoopLine(currentTime, currentLoopNumber, true);
    }

    private boolean allNotesProcessed() {
        for (Note note : notes) {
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

        float noteSpeed = calculateNoteSpeed();

        float originalTempo = pattern.getTempo();
        float currentTempo = practiceMode ? practiceCurrentTempo : songTempo;
        float timeScaleFactor = originalTempo / currentTempo;

        int addedNoteCount = 0;

        for (NBSNotePattern.NBSPatternNote patternNote : pattern.getNotes()) {
            float correctedTimeOffset = patternNote.getTimeOffset() * timeScaleFactor;
            long exactSpawnTime = currentTime + (long) (correctedTimeOffset * 1000);

            Note note = new Note(patternNote.getType(), exactSpawnTime, noteSpeed,
                    patternNote.getNbsInstrument(), patternNote.getNbsKey(), patternNote.getNbsPitch());
            notes.add(note);
            addedNoteCount++;
        }

    }

    private void spawnRegularPattern(long currentTime) {
        NotePattern pattern = patterns.get(currentPatternIndex);

        spawnLoopLine(currentTime, currentPatternIndex, currentPatternIndex == 0 && !loopLines.isEmpty());

        currentPatternIndex = (currentPatternIndex + 1) % patterns.size();

        float noteSpeed = calculateNoteSpeed();

        for (NotePattern.PatternNote patternNote : pattern.getNotes()) {
            long spawnTime = currentTime + (long) (patternNote.getTimeOffset() * 1000);
            notes.add(new Note(patternNote.getType(), spawnTime, noteSpeed));
        }
    }

    private void spawnLoopLine(long currentTime, int loopNumber, boolean isLoopStart) {
        float lineSpeed = calculateNoteSpeed();
        LoopLine loopLine = new LoopLine(currentTime, lineSpeed, loopNumber);
        loopLines.add(loopLine);
    }

    public boolean handleKeyPress(int keyCode) {
        Note.NoteType noteType = getNoteTypeFromKey(keyCode);
        if (noteType == null) return false;

        long currentTime = System.currentTimeMillis();
        keyPressTime.put(noteType, currentTime);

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

            if (closestNote.hasNbsSound()) {
                playNoteSound(closestNote);
            } else {
                playDefaultNoteSound(noteType);
            }

            if (result != Note.HitResult.MISS) {
                createHitParticles(closestNote);
            }

            return true;
        } else {
            playDefaultNoteSound(noteType, 0.3f);
            combo = 0;
            return false;
        }
    }

    private void createHitParticles(Note note) {
        int particleCount = 8 + random.nextInt(5);

        int laneIndex = getLaneIndexForNoteType(note.getType());

        int totalLanesWidth = laneCount * 80;
        int startX = (screenWidth - totalLanesWidth) / 2;

        int laneX = startX + laneIndex * 80;
        int noteX = laneX + (80 - 60) / 2;

        float centerX = noteX + 30;
        float centerY = note.getCurrentY() + 30;

        for (int i = 0; i < particleCount; i++) {
            particles.add(new NoteParticle(centerX, centerY, getNoteColor(note.getType())));
        }
    }

    private int getLaneIndexForNoteType(Note.NoteType noteType) {
        if (laneCount == 4) {
            return switch (noteType) {
                case X -> 0;
                case C -> 1;
                case M -> 2;
                case COMMA -> 3;
                default -> 0;
            };
        } else {
            return noteType.getLane();
        }
    }

    private int getNoteColor(Note.NoteType noteType) {
        if (laneCount == 4) {
            return switch (noteType) {
                case X -> 0x2ecc71;
                case C -> 0xf1c40f;
                case M -> 0x34dadb;
                case COMMA -> 0xa582ed;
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
            return switch (keyCode) {
                case GLFW.GLFW_KEY_X -> Note.NoteType.X;
                case GLFW.GLFW_KEY_C -> Note.NoteType.C;
                case GLFW.GLFW_KEY_M -> Note.NoteType.M;
                case GLFW.GLFW_KEY_COMMA -> Note.NoteType.COMMA;
                default -> null;
            };
        } else {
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

    private void playNoteSound(Note note) {
        if (serverMode && noteBlockManager != null) {
            // With continuous rotation, we just trigger the note block without additional rotation
            // The player's view is already continuously moving along the trajectory
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null) {
                // Find the best matching block for this note and trigger it
                padej.bard.noteblock.NoteBlockManager.NoteBlockInfo blockInfo = noteBlockManager.findBestMatchingBlock(note);
                if (blockInfo != null) {
                    padej.bard.noteblock.util.NoteBlockUtils.clickNoteBlockImproved(client, blockInfo.getPos());
                }
            }
        } else {
            playNBSNoteSound(note);
        }
    }

    private void playNBSNoteSound(Note note) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && client.world != null) {
            float pitch = convertNBSKeyToPitch(note.getNbsKey(), note.getNbsPitch());

            var soundEvent = getNBSInstrumentSound(note.getNbsInstrument());

            client.world.playSound(
                    client.player,
                    client.player.getX(),
                    client.player.getY(),
                    client.player.getZ(),
                    soundEvent,
                    SoundCategory.MASTER,
                    0.5f,
                    pitch
            );
        }
    }

    private void playDefaultNoteSound(Note.NoteType noteType) {
        playDefaultNoteSound(noteType, 0.5f);
    }

    private void playDefaultNoteSound(Note.NoteType noteType, float volume) {
        if (serverMode && noteBlockManager != null) {
            Note tempNote = new Note(noteType, System.currentTimeMillis(), 0);
            // With continuous rotation, we just trigger the note block without additional rotation
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null) {
                // Find the best matching block for this note and trigger it
                padej.bard.noteblock.NoteBlockManager.NoteBlockInfo blockInfo = noteBlockManager.findBestMatchingBlock(tempNote);
                if (blockInfo != null) {
                    padej.bard.noteblock.util.NoteBlockUtils.clickNoteBlockImproved(client, blockInfo.getPos());
                }
            }
        } else {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null && client.world != null) {
                float pitch = 0.5f + (noteType.getLane() * 0.2f);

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

        float basePitch = (nbsKey - 45) / 12.0f;

        float pitchModifier = nbsPitch / 100.0f;

        float finalPitch = (float) Math.pow(2.0, basePitch + pitchModifier);

        finalPitch = Math.max(0.5f, Math.min(2.0f, finalPitch));

        return finalPitch;
    }

    private net.minecraft.sound.SoundEvent getNBSInstrumentSound(int instrument) {
        return switch (instrument) {
            case 0 -> SoundEvents.BLOCK_NOTE_BLOCK_HARP.value();
            case 1 -> SoundEvents.BLOCK_NOTE_BLOCK_BASS.value();
            case 2 -> SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM.value();
            case 3 -> SoundEvents.BLOCK_NOTE_BLOCK_SNARE.value();
            case 4 -> SoundEvents.BLOCK_NOTE_BLOCK_HAT.value();
            case 5 -> SoundEvents.BLOCK_NOTE_BLOCK_GUITAR.value();
            case 6 -> SoundEvents.BLOCK_NOTE_BLOCK_FLUTE.value();
            case 7 -> SoundEvents.BLOCK_NOTE_BLOCK_BELL.value();
            case 8 -> SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value();
            case 9 -> SoundEvents.BLOCK_NOTE_BLOCK_XYLOPHONE.value();
            case 10 -> SoundEvents.BLOCK_NOTE_BLOCK_IRON_XYLOPHONE.value();
            case 11 -> SoundEvents.BLOCK_NOTE_BLOCK_COW_BELL.value();
            case 12 -> SoundEvents.BLOCK_NOTE_BLOCK_DIDGERIDOO.value();
            case 13 -> SoundEvents.BLOCK_NOTE_BLOCK_BIT.value();
            case 14 -> SoundEvents.BLOCK_NOTE_BLOCK_BANJO.value();
            case 15 -> SoundEvents.BLOCK_NOTE_BLOCK_PLING.value();
            case 16 -> SoundEvents.BLOCK_NOTE_BLOCK_HARP.value();
            case 17 -> SoundEvents.BLOCK_NOTE_BLOCK_GUITAR.value();
            case 18 -> SoundEvents.BLOCK_NOTE_BLOCK_FLUTE.value();
            case 19 -> SoundEvents.BLOCK_NOTE_BLOCK_BELL.value();
            case 20 -> SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value();
            default -> SoundEvents.BLOCK_NOTE_BLOCK_HARP.value();
        };
    }

    public List<Note> getNotes() {
        return notes;
    }

    public List<NoteParticle> getParticles() {
        return particles;
    }

    public List<LoopLine> getLoopLines() {
        return loopLines;
    }

    public int getScore() {
        return score;
    }

    public int getCombo() {
        return combo;
    }

    public int getMaxCombo() {
        return maxCombo;
    }

    public int getPerfectHits() {
        return perfectHits;
    }

    public int getGoodHits() {
        return goodHits;
    }

    public int getOkHits() {
        return okHits;
    }

    public int getMissedHits() {
        return missedHits;
    }

    public float getHitZoneY() {
        return hitZoneY;
    }

    public float getHitTolerance() {
        return hitTolerance;
    }

    public float getSongTempo() {
        return practiceMode ? practiceCurrentTempo : songTempo;
    }

    public float getCurrentNoteSpeed() {
        return calculateNoteSpeed();
    }

    public int getLaneCount() {
        return laneCount;
    }

    public int getCurrentLoopNumber() {
        return currentLoopNumber;
    }

    public boolean isWaitingForNotesToFinish() {
        return waitingForNotesToFinish;
    }

    public void setScreenWidth(int screenWidth) {
        this.screenWidth = screenWidth;
    }

    public boolean isKeyHighlighted(Note.NoteType noteType) {
        Long pressTime = keyPressTime.get(noteType);
        if (pressTime == null) return false;

        long currentTime = System.currentTimeMillis();
        return (currentTime - pressTime) < keyHighlightDuration;
    }

    public boolean isPracticeMode() {
        return practiceMode;
    }

    public boolean isAutoMode() {
        return autoMode;
    }

    public boolean isServerMode() {
        return serverMode;
    }

    public void toggleAutoMode() {
        autoMode = !autoMode;
    }

    public Object getNoteBlockManager() {
        return noteBlockManager;
    }

    public String getPracticeModeInfo() {
        if (!practiceMode) return "";
        return String.format("Practice: %.1f/%.1f TPS (step: %.1f)",
                practiceCurrentTempo, practiceEndTempo, practiceStepTempo);
    }

    public void restartCurrentCycle() {
        if (!usingNBSPatterns || nbsPatterns.isEmpty()) {
            return;
        }

        notes.clear();
        particles.clear();
        loopLines.clear();

        songCycleActive = false;
        waitingForNotesToFinish = false;
        currentPatternIndex = 0;

        long currentTime = System.currentTimeMillis();
        startNewSongCycle(currentTime, true);

        // Reset the rotation system when restarting the cycle
        if (serverMode && noteBlockManager != null) {
            // Re-setup the rotation for the new cycle to ensure proper synchronization
            try {
                // Use reflection to reset the rotation controller
                java.lang.reflect.Field rotationControllerField =
                    padej.bard.noteblock.NoteBlockManager.class.getDeclaredField("rotationController");
                rotationControllerField.setAccessible(true);
                padej.bard.noteblock.rotation.RotationController rotationController =
                    (padej.bard.noteblock.rotation.RotationController) rotationControllerField.get(noteBlockManager);

                // Reset the controller to start fresh with the new cycle
                rotationController.reset();

                // Since we don't have access to the original song name in RhythmGame,
                // we'll just reset the rotation timing to match the new cycle start
                // The rotation will resynchronize based on the new game start time
            } catch (Exception e) {
                System.out.println("DEBUG: Error resetting rotation on cycle restart: " + e.getMessage());
            }
        }
    }

}