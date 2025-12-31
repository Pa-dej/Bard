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
    
    public void addNote(int lane, float timeOffset, int nbsInstrument, int nbsKey, int nbsPitch) {
        notes.add(new NBSPatternNote(lane, timeOffset, nbsInstrument, nbsKey, nbsPitch));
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
                int lane = convertToLane(nbsNote, laneCount);

                float exactTimeOffset = (nbsNote.tick() - startTick) / originalTempo;

                pattern.addNote(lane, exactTimeOffset,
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
                int lane = convertToLane(nbsNote, laneCount);

                float exactTimeOffset = nbsNote.tick() / originalTempo;

                pattern.addNote(lane, exactTimeOffset,
                              nbsNote.instrument(), nbsNote.key(), nbsNote.pitch());
                notesInCurrentSecond++;
            }
        }
        
        return pattern;
    }
    
    private static int convertToLane(NBSNote nbsNote, int laneCount) {
        int key = nbsNote.key();
        return key % laneCount;
    }
    
    public static class NBSPatternNote {
        private final int lane;
        private final float timeOffset;
        private final int nbsInstrument;
        private final int nbsKey;
        private final int nbsPitch;
        
        public NBSPatternNote(int lane, float timeOffset, int nbsInstrument, int nbsKey, int nbsPitch) {
            this.lane = lane;
            this.timeOffset = timeOffset;
            this.nbsInstrument = nbsInstrument;
            this.nbsKey = nbsKey;
            this.nbsPitch = nbsPitch;
        }
        
        public int getLane() { return lane; }
        public float getTimeOffset() { return timeOffset; }
        public int getNbsInstrument() { return nbsInstrument; }
        public int getNbsKey() { return nbsKey; }
        public int getNbsPitch() { return nbsPitch; }
    }
}