package padej.bard.game;

public record Note(
    NoteType type,
    float yPosition,
    float previousYPosition,
    long spawnTime,
    boolean isHit
) {
    public Note withYPosition(float newY) {
        return new Note(type, newY, yPosition, spawnTime, isHit);
    }

    public Note markAsHit() {
        return new Note(type, yPosition, previousYPosition, spawnTime, true);
    }

    public enum NoteType {
        S(0), D(1), J(2), K(3);

        private final int lane;

        NoteType(int lane) {
            this.lane = lane;
        }

        public int getLane() {
            return lane;
        }

        public static NoteType fromKeyCode(int keyCode) {
            return switch (keyCode) {
                case 83 -> S;  // S key
                case 68 -> D;  // D key
                case 74 -> J;  // J key
                case 75 -> K;  // K key
                default -> null;
            };
        }
    }
}
