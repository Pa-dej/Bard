package padej.bard.game;

import java.util.ArrayList;
import java.util.List;

public class NotePattern {
    private final List<PatternNote> notes;
    private final String name;
    
    public NotePattern(String name) {
        this.name = name;
        this.notes = new ArrayList<>();
    }
    
    public void addNote(Note.NoteType type, float timeOffset) {
        notes.add(new PatternNote(type, timeOffset));
    }
    
    public List<PatternNote> getNotes() {
        return notes;
    }
    
    public String getName() {
        return name;
    }
    
    public static class PatternNote {
        private final Note.NoteType type;
        private final float timeOffset; // в секундах от начала паттерна
        
        public PatternNote(Note.NoteType type, float timeOffset) {
            this.type = type;
            this.timeOffset = timeOffset;
        }
        
        public Note.NoteType getType() { return type; }
        public float getTimeOffset() { return timeOffset; }
    }
    
    // Предустановленные паттерны
    public static NotePattern createSimplePattern() {
        NotePattern pattern = new NotePattern("Simple");
        pattern.addNote(Note.NoteType.Z, 0.0f);
        pattern.addNote(Note.NoteType.X, 0.5f);
        pattern.addNote(Note.NoteType.C, 1.0f);
        pattern.addNote(Note.NoteType.M, 1.5f);
        return pattern;
    }
    
    public static NotePattern createComplexPattern() {
        NotePattern pattern = new NotePattern("Complex");
        pattern.addNote(Note.NoteType.Z, 0.0f);
        pattern.addNote(Note.NoteType.X, 0.25f);
        pattern.addNote(Note.NoteType.C, 0.5f);
        pattern.addNote(Note.NoteType.Z, 0.75f);
        pattern.addNote(Note.NoteType.M, 1.0f);
        pattern.addNote(Note.NoteType.COMMA, 1.25f);
        pattern.addNote(Note.NoteType.PERIOD, 1.5f);
        pattern.addNote(Note.NoteType.M, 1.75f);
        return pattern;
    }
    
    public static NotePattern createRapidPattern() {
        NotePattern pattern = new NotePattern("Rapid");
        pattern.addNote(Note.NoteType.Z, 0.0f);
        pattern.addNote(Note.NoteType.Z, 0.1f);
        pattern.addNote(Note.NoteType.X, 0.2f);
        pattern.addNote(Note.NoteType.X, 0.3f);
        pattern.addNote(Note.NoteType.C, 0.4f);
        pattern.addNote(Note.NoteType.C, 0.5f);
        pattern.addNote(Note.NoteType.M, 0.6f);
        pattern.addNote(Note.NoteType.M, 0.7f);
        return pattern;
    }
}