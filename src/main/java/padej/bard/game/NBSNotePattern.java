package padej.bard.game;

import padej.bard.nbs.NBSNote;
import padej.bard.nbs.NBSSong;

import java.util.ArrayList;
import java.util.List;

/**
 * Специальный паттерн для NBS песен, который хранит оригинальную звуковую информацию
 */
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
    
    /**
     * ИСПРАВЛЕНО: Создает NBS паттерн из песни БЕЗ дедупликации, сохраняя точный порядок
     * ВАЖНО: Плотность нот всегда рассчитывается по оригинальному темпу NBS
     */
    public static NBSNotePattern fromNBSSong(NBSSong song, int startTick, int endTick, int laneCount) {
        String patternName = song.header().songName() + " (Part " + (startTick / 1000) + ")";
        NBSNotePattern pattern = new NBSNotePattern(patternName, song.header().tempo());
        
        // ИСПРАВЛЕНО: ВСЕГДА используем оригинальный темп NBS для расчета плотности нот
        float originalTempo = song.header().tempo();
        
        // ВАЖНО: НЕ используем дедупликацию - каждая нота из NBS файла важна!
        for (NBSNote nbsNote : song.notes()) {
            if (nbsNote.tick() >= startTick && nbsNote.tick() < endTick) {
                // Конвертируем в игровую дорожку
                Note.NoteType gameNoteType = convertToGameNoteType(nbsNote, laneCount);
                
                // ИСПРАВЛЕНО: Точное время ВСЕГДА рассчитывается по оригинальному темпу
                // Это сохраняет оригинальную плотность нот независимо от темпа практики
                float exactTimeOffset = (nbsNote.tick() - startTick) / originalTempo;
                
                // Добавляем каждую ноту как есть
                pattern.addNote(gameNoteType, exactTimeOffset, 
                              nbsNote.instrument(), nbsNote.key(), nbsNote.pitch());
            }
        }
        
        return pattern;
    }
    
    /**
     * ИСПРАВЛЕНО: Создает упрощенный NBS паттерн БЕЗ дедупликации
     * ВАЖНО: Плотность нот всегда рассчитывается по оригинальному темпу NBS
     */
    public static NBSNotePattern fromNBSSongSimplified(NBSSong song, int maxNotesPerSecond, int laneCount) {
        String patternName = song.header().songName() + " (Simplified)";
        NBSNotePattern pattern = new NBSNotePattern(patternName, song.header().tempo());
        
        // ИСПРАВЛЕНО: ВСЕГДА используем оригинальный темп NBS для расчета плотности нот
        float originalTempo = song.header().tempo();
        
        // Группируем ноты по секундам для ограничения плотности
        int currentSecond = -1;
        int notesInCurrentSecond = 0;
        
        for (NBSNote nbsNote : song.notes()) {
            // ИСПРАВЛЕНО: Используем оригинальный темп для группировки по секундам
            int noteSecond = (int) (nbsNote.tick() / originalTempo);
            
            if (noteSecond != currentSecond) {
                currentSecond = noteSecond;
                notesInCurrentSecond = 0;
            }
            
            // Добавляем ноту только если не превышен лимит
            if (notesInCurrentSecond < maxNotesPerSecond) {
                Note.NoteType gameNoteType = convertToGameNoteType(nbsNote, laneCount);
                
                // ИСПРАВЛЕНО: Время ВСЕГДА рассчитывается по оригинальному темпу
                // Это сохраняет оригинальную плотность нот независимо от темпа практики
                float exactTimeOffset = nbsNote.tick() / originalTempo;
                
                // Добавляем ноту как есть, без дедупликации
                pattern.addNote(gameNoteType, exactTimeOffset,
                              nbsNote.instrument(), nbsNote.key(), nbsNote.pitch());
                notesInCurrentSecond++;
            }
        }
        
        return pattern;
    }
    
    private static Note.NoteType convertToGameNoteType(NBSNote nbsNote, int laneCount) {
        // ИСПРАВЛЕНО: Используем более предсказуемый алгоритм распределения
        // Основываемся на клавише (key), которая определяет высоту ноты в NBS
        int key = nbsNote.key();
        
        // Распределяем по дорожкам на основе клавиши
        int lane = key % laneCount;
        
        if (laneCount == 4) {
            // 4 дорожки: X, C, M, < (по центру)
            return switch (lane) {
                case 0 -> Note.NoteType.X;
                case 1 -> Note.NoteType.C;
                case 2 -> Note.NoteType.M;
                case 3 -> Note.NoteType.COMMA; // <
                default -> Note.NoteType.X; // Fallback
            };
        } else {
            // 6 дорожек: Z, X, C, M, <, >
            return switch (lane) {
                case 0 -> Note.NoteType.Z;
                case 1 -> Note.NoteType.X;
                case 2 -> Note.NoteType.C;
                case 3 -> Note.NoteType.M;
                case 4 -> Note.NoteType.COMMA;
                case 5 -> Note.NoteType.PERIOD;
                default -> Note.NoteType.Z; // Fallback
            };
        }
    }
    
    /**
     * Нота в NBS паттерне с звуковой информацией
     */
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