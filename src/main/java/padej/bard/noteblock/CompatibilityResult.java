package padej.bard.noteblock;

import java.util.List;
import java.util.ArrayList;

/**
 * Результат проверки совместимости песни с доступными нотными блоками
 */
public class CompatibilityResult {
    private final boolean compatible;
    private final List<MissingNoteInfo> missingNotes;
    private final int totalRequired;
    private final int totalAvailable;
    private final int availableBlocks;
    
    public CompatibilityResult(boolean compatible, List<MissingNoteInfo> missingNotes, 
                              int totalRequired, int totalAvailable, int availableBlocks) {
        this.compatible = compatible;
        this.missingNotes = new ArrayList<>(missingNotes);
        this.totalRequired = totalRequired;
        this.totalAvailable = totalAvailable;
        this.availableBlocks = availableBlocks;
    }
    
    public boolean isCompatible() {
        return compatible;
    }
    
    public List<MissingNoteInfo> getMissingNotes() {
        return missingNotes;
    }
    
    public int getTotalRequired() {
        return totalRequired;
    }
    
    public int getTotalAvailable() {
        return totalAvailable;
    }
    
    public int getAvailableBlocks() {
        return availableBlocks;
    }
    
    /**
     * Информация о недостающей ноте
     */
    public static class MissingNoteInfo {
        private final int instrument;
        private final int note;
        private final String instrumentName;
        
        public MissingNoteInfo(int instrument, int note, String instrumentName) {
            this.instrument = instrument;
            this.note = note;
            this.instrumentName = instrumentName;
        }
        
        public int getInstrument() {
            return instrument;
        }
        
        public int getNote() {
            return note;
        }
        
        public String getInstrumentName() {
            return instrumentName;
        }
        
        @Override
        public String toString() {
            return instrumentName + " (нота " + note + ")";
        }
    }
}