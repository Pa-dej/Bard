package padej.bard.practice;

import padej.bard.nbs.NBSSong;
import padej.bard.game.NBSNotePattern;
import padej.bard.util.BardLogger;

import java.util.List;

/**
 * Класс для управления режимом практики
 * Позволяет постепенно увеличивать темп воспроизведения песни
 */
public class PracticeMode {
    private final String songName;
    private final NBSSong song;
    private final float startTempo;
    private final float endTempo;
    private final float stepTempo;
    private final int laneCount;
    
    private float currentTempo;
    private int currentCycle;
    private boolean isActive;
    
    public PracticeMode(String songName, NBSSong song, float startTempo, float endTempo, float stepTempo, int laneCount) {
        this.songName = songName;
        this.song = song;
        this.startTempo = startTempo;
        this.endTempo = endTempo;
        this.stepTempo = stepTempo;
        this.laneCount = laneCount;
        
        this.currentTempo = startTempo;
        this.currentCycle = 1;
        this.isActive = false;
    }
    
    /**
     * Запускает режим практики
     */
    public void start() {
        isActive = true;
        currentTempo = startTempo;
        currentCycle = 1;
        
        BardLogger.info("Запуск режима практики для песни: " + songName);
        BardLogger.info("Темп: " + startTempo + " → " + endTempo + " TPS (шаг: " + stepTempo + ")");
        BardLogger.info("Количество дорожек: " + laneCount);
        
        logCurrentCycle();
    }
    
    /**
     * Переходит к следующему циклу с увеличенным темпом
     * @return true если есть следующий цикл, false если достигнут конечный темп
     */
    public boolean nextCycle() {
        if (!isActive) return false;
        
        currentTempo += stepTempo;
        
        if (currentTempo > endTempo) {
            complete();
            return false;
        }
        
        currentCycle++;
        logCurrentCycle();
        return true;
    }
    
    /**
     * Завершает режим практики
     */
    public void complete() {
        isActive = false;
        BardLogger.info("Режим практики завершен! Пройдено циклов: " + (currentCycle - 1));
        BardLogger.info("Финальный темп: " + (currentTempo - stepTempo) + " TPS");
    }
    
    /**
     * Останавливает режим практики
     */
    public void stop() {
        isActive = false;
        BardLogger.info("Режим практики остановлен на цикле " + currentCycle);
    }
    
    /**
     * Получает текущий темп
     */
    public float getCurrentTempo() {
        return currentTempo;
    }
    
    /**
     * Получает номер текущего цикла
     */
    public int getCurrentCycle() {
        return currentCycle;
    }
    
    /**
     * Проверяет, активен ли режим практики
     */
    public boolean isActive() {
        return isActive;
    }
    
    /**
     * Получает прогресс в процентах (0-100)
     */
    public float getProgress() {
        if (startTempo >= endTempo) return 100.0f;
        
        float totalRange = endTempo - startTempo;
        float currentProgress = currentTempo - startTempo;
        
        return Math.min(100.0f, (currentProgress / totalRange) * 100.0f);
    }
    
    /**
     * Получает общее количество циклов
     */
    public int getTotalCycles() {
        if (stepTempo <= 0) return 1;
        return (int) Math.ceil((endTempo - startTempo) / stepTempo) + 1;
    }
    
    /**
     * Создает паттерн нот с текущим темпом
     */
    public NBSNotePattern createCurrentPattern() {
        if (!isActive) return null;
        
        // Создаем модифицированную версию песни с текущим темпом
        String patternName = songName + " (Practice Cycle " + currentCycle + " - " + currentTempo + " TPS)";
        NBSNotePattern pattern = new NBSNotePattern(patternName, currentTempo);
        
        // Пересчитываем временные смещения для нового темпа
        float tempoRatio = currentTempo / song.header().tempo();
        
        for (padej.bard.nbs.NBSNote nbsNote : song.notes()) {
            float adjustedTimeOffset = nbsNote.tick() / currentTempo;
            int lane = nbsNote.key() % laneCount;
            
            pattern.addNote(lane, adjustedTimeOffset, 
                          nbsNote.instrument(), nbsNote.key(), nbsNote.pitch());
        }
        
        return pattern;
    }
    
    private void logCurrentCycle() {
        BardLogger.info("Цикл " + currentCycle + "/" + getTotalCycles() + 
                       ": темп " + currentTempo + " TPS (" + 
                       String.format("%.1f", getProgress()) + "%)");
    }
    
    /**
     * Создает статистику режима практики
     */
    public PracticeStats getStats() {
        return new PracticeStats(
            songName,
            startTempo,
            endTempo,
            stepTempo,
            currentTempo,
            currentCycle,
            getTotalCycles(),
            getProgress(),
            isActive
        );
    }
    
    /**
     * Класс для хранения статистики режима практики
     */
    public static class PracticeStats {
        private final String songName;
        private final float startTempo;
        private final float endTempo;
        private final float stepTempo;
        private final float currentTempo;
        private final int currentCycle;
        private final int totalCycles;
        private final float progress;
        private final boolean isActive;
        
        public PracticeStats(String songName, float startTempo, float endTempo, float stepTempo,
                           float currentTempo, int currentCycle, int totalCycles, 
                           float progress, boolean isActive) {
            this.songName = songName;
            this.startTempo = startTempo;
            this.endTempo = endTempo;
            this.stepTempo = stepTempo;
            this.currentTempo = currentTempo;
            this.currentCycle = currentCycle;
            this.totalCycles = totalCycles;
            this.progress = progress;
            this.isActive = isActive;
        }
        
        // Геттеры
        public String getSongName() { return songName; }
        public float getStartTempo() { return startTempo; }
        public float getEndTempo() { return endTempo; }
        public float getStepTempo() { return stepTempo; }
        public float getCurrentTempo() { return currentTempo; }
        public int getCurrentCycle() { return currentCycle; }
        public int getTotalCycles() { return totalCycles; }
        public float getProgress() { return progress; }
        public boolean isActive() { return isActive; }
        
        @Override
        public String toString() {
            return String.format("PracticeStats{song='%s', tempo=%.1f/%.1f, cycle=%d/%d, progress=%.1f%%, active=%s}",
                               songName, currentTempo, endTempo, currentCycle, totalCycles, progress, isActive);
        }
    }
}