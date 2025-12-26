package padej.bard.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class GameLogic {
    private static final float NOTE_SPEED = 2.0f;
    private static final float HIT_ZONE_Y = 400.0f;
    private static final float HIT_THRESHOLD = 30.0f;
    private static final long SPAWN_INTERVAL = 1000;
    private static final Random RANDOM = new Random();

    public static GameState updateCountdown(GameState state, float deltaTime) {
        double newCountdown = state.countdownTimer() - deltaTime;

        if (newCountdown <= 0) {
            return state
                .withPhase(GameState.GamePhase.PLAYING)
                .withCountdown(0)
                .withStartTime(System.currentTimeMillis());
        }

        return state.withCountdown(newCountdown);
    }

    public static GameState updateNotes(GameState state) {
        long currentTime = System.currentTimeMillis();

        List<Note> updatedNotes = state.notes().stream()
            .map(note -> note.withYPosition(note.yPosition() + NOTE_SPEED))
            .filter(note -> note.yPosition() < 600)
            .toList();

        List<Note> newNotes = new ArrayList<>(updatedNotes);

        if (shouldSpawnNote(state, currentTime)) {
            newNotes.add(createRandomNote(currentTime));
        }

        return state.withNotes(List.copyOf(newNotes));
    }

    public static GameState handleKeyPress(GameState state, Note.NoteType noteType) {
        if (state.phase() != GameState.GamePhase.PLAYING) {
            return state;
        }

        Note hitNote = findHittableNote(state.notes(), noteType);

        if (hitNote != null) {
            List<Note> updatedNotes = state.notes().stream()
                .map(note -> note == hitNote ? note.markAsHit() : note)
                .filter(note -> !note.isHit())
                .toList();

            return state
                .withNotes(List.copyOf(updatedNotes))
                .withScore(state.score() + calculateScore(hitNote))
                .withCombo(state.combo() + 1);
        } else {
            return state.withCombo(0);
        }
    }

    public static GameState updateKeyState(GameState state, int laneIndex, boolean pressed) {
        List<Boolean> newKeyStates = new ArrayList<>(state.keyStates());
        if (laneIndex >= 0 && laneIndex < newKeyStates.size()) {
            newKeyStates.set(laneIndex, pressed);
        }
        return state.withKeyStates(List.copyOf(newKeyStates));
    }

    private static boolean shouldSpawnNote(GameState state, long currentTime) {
        if (state.notes().isEmpty()) {
            return currentTime - state.startTime() > SPAWN_INTERVAL;
        }

        Note lastNote = state.notes().get(state.notes().size() - 1);
        return currentTime - lastNote.spawnTime() > SPAWN_INTERVAL;
    }

    private static Note createRandomNote(long spawnTime) {
        Note.NoteType[] types = Note.NoteType.values();
        Note.NoteType randomType = types[RANDOM.nextInt(types.length)];
        return new Note(randomType, 0, 0, spawnTime, false);
    }

    private static Note findHittableNote(List<Note> notes, Note.NoteType type) {
        return notes.stream()
            .filter(note -> !note.isHit())
            .filter(note -> note.type() == type)
            .filter(note -> Math.abs(note.yPosition() - HIT_ZONE_Y) < HIT_THRESHOLD)
            .findFirst()
            .orElse(null);
    }

    private static int calculateScore(Note note) {
        float distance = Math.abs(note.yPosition() - HIT_ZONE_Y);
        if (distance < 10) return 300;
        if (distance < 20) return 200;
        return 100;
    }

    public static float getHitZoneY() {
        return HIT_ZONE_Y;
    }
}
