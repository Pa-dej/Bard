package padej.bard.game;

import padej.bard.nbs.NBSNote;
import padej.bard.nbs.NBSSong;

import java.util.ArrayList;
import java.util.List;

public class NBSNotePattern {
    private final String name;
    private final List<NBSPatternNote> notes;
    private final float tempo;
    
    public NBSNotePattern(String name, float tempo) {
        this.name = name;
        this.tempo = tempo;
        this.notes = new ArrayList<>();
    }
    
    public void addNote(Note.NoteType type, float timeOffset, int nbsInstrument, int nbsKey, int nbsPitch) {
        notes.add(new NBSPatternNote(type, timeOffset, nbsInstrument, nbsKey, nbsPitch));
    }
    
    public List<NBSPatternNote> getNotes() {
        return notes;
    }
    
    public String getName() {
        return name;
    }
    
    public float getTempo() {
        return tempo;
    }
    
    public static NBSNotePattern fromNBSSong(NBSSong song, int startTick, int endTick, int laneCount) {
        String patternName = song.header().songName() + " (Part " + (startTick / 1000) + ")";
        NBSNotePattern pattern = new NBSNotePattern(patternName, song.header().tempo());

        float originalTempo = song.header().tempo();

        for (NBSNote nbsNote : song.notes()) {
            if (nbsNote.tick() >= startTick && nbsNote.tick() < endTick) {
                Note.NoteType gameNoteType = convertToGameNoteType(nbsNote, laneCount);

                float exactTimeOffset = (nbsNote.tick() - startTick) / originalTempo;

                pattern.addNote(gameNoteType, exactTimeOffset,
                              nbsNote.instrument(), nbsNote.key(), nbsNote.pitch());
            }
        }
        
        return pattern;
    }
    
    public static NBSNotePattern fromNBSSongSimplified(NBSSong song, int maxNotesPerSecond, int laneCount) {
        String patternName = song.header().songName() + " (Simplified)";
        NBSNotePattern pattern = new NBSNotePattern(patternName, song.header().tempo());

        float originalTempo = song.header().tempo();

        int currentSecond = -1;
        int notesInCurrentSecond = 0;
        
        for (NBSNote nbsNote : song.notes()) {
            int noteSecond = (int) (nbsNote.tick() / originalTempo);
            
            if (noteSecond != currentSecond) {
                currentSecond = noteSecond;
                notesInCurrentSecond = 0;
            }

            if (notesInCurrentSecond < maxNotesPerSecond) {
                Note.NoteType gameNoteType = convertToGameNoteType(nbsNote, laneCount);

                float exactTimeOffset = nbsNote.tick() / originalTempo;

                pattern.addNote(gameNoteType, exactTimeOffset,
                              nbsNote.instrument(), nbsNote.key(), nbsNote.pitch());
                notesInCurrentSecond++;
            }
        }
        
        return pattern;
    }
    
    private static Note.NoteType convertToGameNoteType(NBSNote nbsNote, int laneCount) {
        int key = nbsNote.key();

        int lane = key % laneCount;
        
        if (laneCount == 4) {
            return switch (lane) {
                case 0 -> Note.NoteType.X;
                case 1 -> Note.NoteType.C;
                case 2 -> Note.NoteType.M;
                case 3 -> Note.NoteType.COMMA;
                default -> Note.NoteType.X;
            };
        } else {
            return switch (lane) {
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
    
    public static class NBSPatternNote {
        private final Note.NoteType type;
        private final float timeOffset;
        private final int nbsInstrument;
        private final int nbsKey;
        private final int nbsPitch;
        
        public NBSPatternNote(Note.NoteType type, float timeOffset, int nbsInstrument, int nbsKey, int nbsPitch) {
            this.type = type;
            this.timeOffset = timeOffset;
            this.nbsInstrument = nbsInstrument;
            this.nbsKey = nbsKey;
            this.nbsPitch = nbsPitch;
        }
        
        public Note.NoteType getType() { return type; }
        public float getTimeOffset() { return timeOffset; }
        public int getNbsInstrument() { return nbsInstrument; }
        public int getNbsKey() { return nbsKey; }
        public int getNbsPitch() { return nbsPitch; }
    }
}