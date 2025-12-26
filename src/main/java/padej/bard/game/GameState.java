package padej.bard.game;

import java.util.List;

public record GameState(
    GamePhase phase,
    long startTime,
    double countdownTimer,
    List<Note> notes,
    int score,
    int combo,
    List<Boolean> keyStates
) {
    public enum GamePhase {
        COUNTDOWN,
        PLAYING,
        FINISHED
    }

    public static GameState initial() {
        return new GameState(
            GamePhase.COUNTDOWN,
            System.currentTimeMillis(),
            3.0,
            List.of(),
            0,
            0,
            List.of(false, false, false, false)
        );
    }

    public GameState withPhase(GamePhase newPhase) {
        return new GameState(newPhase, startTime, countdownTimer, notes, score, combo, keyStates);
    }

    public GameState withStartTime(long newStartTime) {
        return new GameState(phase, newStartTime, countdownTimer, notes, score, combo, keyStates);
    }

    public GameState withCountdown(double newCountdown) {
        return new GameState(phase, startTime, newCountdown, notes, score, combo, keyStates);
    }

    public GameState withNotes(List<Note> newNotes) {
        return new GameState(phase, startTime, countdownTimer, newNotes, score, combo, keyStates);
    }

    public GameState withScore(int newScore) {
        return new GameState(phase, startTime, countdownTimer, notes, newScore, combo, keyStates);
    }

    public GameState withCombo(int newCombo) {
        return new GameState(phase, startTime, countdownTimer, notes, score, newCombo, keyStates);
    }

    public GameState withKeyStates(List<Boolean> newKeyStates) {
        return new GameState(phase, startTime, countdownTimer, notes, score, combo, newKeyStates);
    }
}
