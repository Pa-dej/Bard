package padej.bard.nbs;

import padej.bard.game.Note;
import padej.bard.game.NotePattern;

import java.util.ArrayList;
import java.util.List;

public class NBSToGameConverter {
    
    /**
     * Конвертирует NBS песню в игровые паттерны
     */
    public static List<NotePattern> convertToPatterns(NBSSong song) {
        List<NotePattern> patterns = new ArrayList<>();
        List<NBSNote> notes = song.getNotes();
        
        if (notes.isEmpty()) {
            return patterns;
        }
        
        // Группируем ноты по временным интервалам (каждые 4 секунды)
        float tempo = song.getHeader().getTempo();
        int ticksPerPattern = (int) (tempo * 4.0f); // 4 секунды на паттерн
        
        int currentPatternStart = 0;
        int patternIndex = 0;
        
        while (currentPatternStart < getMaxTick(notes)) {
            NotePattern pattern = new NotePattern("Pattern " + (patternIndex + 1));
            
            int patternEnd = currentPatternStart + ticksPerPattern;
            
            for (NBSNote nbsNote : notes) {
                if (nbsNote.getTick() >= currentPatternStart && nbsNote.getTick() < patternEnd) {
                    // Конвертируем NBS ноту в игровую ноту
                    Note.NoteType gameNoteType = convertToGameNoteType(nbsNote);
                    if (gameNoteType != null) {
                        // Вычисляем время относительно начала паттерна
                        float timeOffset = (nbsNote.getTick() - currentPatternStart) / tempo;
                        pattern.addNote(gameNoteType, timeOffset);
                    }
                }
            }
            
            // Добавляем паттерн только если в нем есть ноты
            if (!pattern.getNotes().isEmpty()) {
                patterns.add(pattern);
            }
            
            currentPatternStart = patternEnd;
            patternIndex++;
        }
        
        return patterns;
    }
    
    /**
     * Конвертирует одну NBS ноту в тип игровой ноты
     */
    private static Note.NoteType convertToGameNoteType(NBSNote nbsNote) {
        // Конвертируем на основе клавиши (key) и инструмента
        int key = nbsNote.getKey();
        int instrument = nbsNote.getInstrument();
        
        // Используем модуло для распределения по 6 дорожкам
        int lane = (key + instrument) % 6;
        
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
    
    /**
     * Создает игровую ноту с NBS звуковой информацией
     */
    private static Note createGameNote(NBSNote nbsNote, Note.NoteType gameNoteType, float timeOffset, long spawnTime, float speed) {
        return new Note(gameNoteType, spawnTime, speed, 
                       nbsNote.getInstrument(), nbsNote.getKey(), nbsNote.getPitch());
    }
    
    /**
     * Создает один большой паттерн из всей песни
     */
    public static NotePattern convertToSinglePattern(NBSSong song, String patternName) {
        NotePattern pattern = new NotePattern(patternName);
        List<NBSNote> notes = song.getNotes();
        float tempo = song.getHeader().getTempo();
        
        for (NBSNote nbsNote : notes) {
            Note.NoteType gameNoteType = convertToGameNoteType(nbsNote);
            if (gameNoteType != null) {
                float timeOffset = nbsNote.getTick() / tempo;
                pattern.addNote(gameNoteType, timeOffset);
            }
        }
        
        return pattern;
    }
    
    /**
     * Создает упрощенную версию песни с меньшим количеством нот
     */
    public static NotePattern convertToSimplifiedPattern(NBSSong song, String patternName, int maxNotesPerSecond) {
        NotePattern pattern = new NotePattern(patternName);
        List<NBSNote> notes = song.getNotes();
        float tempo = song.getHeader().getTempo();
        
        // Группируем ноты по секундам
        int currentSecond = -1;
        int notesInCurrentSecond = 0;
        
        for (NBSNote nbsNote : notes) {
            int noteSecond = (int) (nbsNote.getTick() / tempo);
            
            if (noteSecond != currentSecond) {
                currentSecond = noteSecond;
                notesInCurrentSecond = 0;
            }
            
            // Добавляем ноту только если не превышен лимит
            if (notesInCurrentSecond < maxNotesPerSecond) {
                Note.NoteType gameNoteType = convertToGameNoteType(nbsNote);
                if (gameNoteType != null) {
                    float timeOffset = nbsNote.getTick() / tempo;
                    pattern.addNote(gameNoteType, timeOffset);
                    notesInCurrentSecond++;
                }
            }
        }
        
        return pattern;
    }
    
    private static int getMaxTick(List<NBSNote> notes) {
        return notes.stream()
                   .mapToInt(NBSNote::getTick)
                   .max()
                   .orElse(0);
    }
}