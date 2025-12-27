package padej.bard.game;

import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.util.*;

public class RhythmGame {
    private final List<Note> notes = new ArrayList<>();
    private final List<Note> notesToRemove = new ArrayList<>();
    private final Random random = new Random();
    private final List<NotePattern> patterns = new ArrayList<>();
    
    private long gameStartTime;
    private int score = 0;
    private int combo = 0;
    private int maxCombo = 0;
    private int perfectHits = 0;
    private int goodHits = 0;
    private int okHits = 0;
    private int missedHits = 0;
    
    private final float noteSpeed = 200.0f; // пикселей в секунду
    private final float hitZoneY = 450.0f; // Y координата зоны попадания
    private final float hitTolerance = 50.0f; // Толерантность для попадания
    
    private long lastPatternSpawn = 0;
    private final long patternSpawnInterval = 3000; // миллисекунды между паттернами
    private int currentPatternIndex = 0;
    
    // Эффекты
    private final List<HitEffect> hitEffects = new ArrayList<>();
    
    public RhythmGame() {
        this.gameStartTime = System.currentTimeMillis();
        initializePatterns();
    }
    
    private void initializePatterns() {
        patterns.add(NotePattern.createSimplePattern());
        patterns.add(NotePattern.createComplexPattern());
        patterns.add(NotePattern.createRapidPattern());
    }
    
    public void update(float deltaTime) {
        long currentTime = System.currentTimeMillis();
        
        // Спавним новые паттерны
        if (currentTime - lastPatternSpawn > patternSpawnInterval) {
            spawnPattern(currentTime);
            lastPatternSpawn = currentTime;
        }
        
        // Обновляем существующие ноты
        notesToRemove.clear();
        for (Note note : notes) {
            note.update(deltaTime, currentTime);
            
            if (note.shouldRemove()) {
                if (note.isMissed() && !note.isHit()) {
                    missedHits++;
                    combo = 0;
                    addHitEffect(note.getType().getLane(), HitEffect.EffectType.MISS);
                }
                notesToRemove.add(note);
            }
        }
        
        // Удаляем обработанные ноты
        notes.removeAll(notesToRemove);
        
        // Обновляем эффекты
        hitEffects.removeIf(effect -> {
            effect.update(deltaTime);
            return effect.isFinished();
        });
    }
    
    private void spawnPattern(long currentTime) {
        if (patterns.isEmpty()) return;
        
        NotePattern pattern = patterns.get(currentPatternIndex);
        currentPatternIndex = (currentPatternIndex + 1) % patterns.size();
        
        for (NotePattern.PatternNote patternNote : pattern.getNotes()) {
            long spawnTime = currentTime + (long)(patternNote.getTimeOffset() * 1000);
            notes.add(new Note(patternNote.getType(), spawnTime, noteSpeed));
        }
    }
    
    public boolean handleKeyPress(int keyCode) {
        Note.NoteType noteType = getNoteTypeFromKey(keyCode);
        if (noteType == null) return false;
        
        // Ищем ближайшую ноту нужного типа в зоне попадания
        Note closestNote = null;
        float closestDistance = Float.MAX_VALUE;
        
        for (Note note : notes) {
            if (note.getType() == noteType && note.canHit(hitZoneY, hitTolerance)) {
                float distance = Math.abs(note.getCurrentY() - hitZoneY);
                if (distance < closestDistance) {
                    closestDistance = distance;
                    closestNote = note;
                }
            }
        }
        
        if (closestNote != null) {
            Note.HitResult result = closestNote.hit(hitZoneY);
            handleHitResult(result, noteType.getLane());
            return true;
        } else {
            // Промах - сбрасываем комбо
            combo = 0;
            addHitEffect(noteType.getLane(), HitEffect.EffectType.MISS);
            return false;
        }
    }
    
    private void handleHitResult(Note.HitResult result, int lane) {
        int baseScore = result.getScore();
        int comboBonus = combo / 10;
        score += baseScore * (1 + comboBonus);
        
        HitEffect.EffectType effectType;
        
        switch (result) {
            case PERFECT:
                perfectHits++;
                combo++;
                effectType = HitEffect.EffectType.PERFECT;
                break;
            case GOOD:
                goodHits++;
                combo++;
                effectType = HitEffect.EffectType.GOOD;
                break;
            case OK:
                okHits++;
                combo++;
                effectType = HitEffect.EffectType.OK;
                break;
            case MISS:
                missedHits++;
                combo = 0;
                effectType = HitEffect.EffectType.MISS;
                break;
            default:
                effectType = HitEffect.EffectType.MISS;
        }
        
        addHitEffect(lane, effectType);
        
        if (combo > maxCombo) {
            maxCombo = combo;
        }
    }
    
    private void addHitEffect(int lane, HitEffect.EffectType type) {
        hitEffects.add(new HitEffect(lane, type, hitZoneY));
    }
    
    private Note.NoteType getNoteTypeFromKey(int keyCode) {
        return switch (keyCode) {
            case GLFW.GLFW_KEY_Z -> Note.NoteType.Z;
            case GLFW.GLFW_KEY_X -> Note.NoteType.X;
            case GLFW.GLFW_KEY_C -> Note.NoteType.C;
            case GLFW.GLFW_KEY_M -> Note.NoteType.M;
            case GLFW.GLFW_KEY_COMMA -> Note.NoteType.COMMA;
            case GLFW.GLFW_KEY_PERIOD -> Note.NoteType.PERIOD;
            default -> null;
        };
    }
    
    // Getters
    public List<Note> getNotes() { return notes; }
    public List<HitEffect> getHitEffects() { return hitEffects; }
    public int getScore() { return score; }
    public int getCombo() { return combo; }
    public int getMaxCombo() { return maxCombo; }
    public int getPerfectHits() { return perfectHits; }
    public int getGoodHits() { return goodHits; }
    public int getOkHits() { return okHits; }
    public int getMissedHits() { return missedHits; }
    public float getHitZoneY() { return hitZoneY; }
    public float getHitTolerance() { return hitTolerance; }
    
    // Класс для эффектов попаданий
    public static class HitEffect {
        private final int lane;
        private final EffectType type;
        private final float startY;
        private float currentAlpha = 1.0f;
        private float currentScale = 1.0f;
        private final float duration = 0.5f; // секунды
        private float timeElapsed = 0.0f;
        
        public HitEffect(int lane, EffectType type, float y) {
            this.lane = lane;
            this.type = type;
            this.startY = y;
        }
        
        public void update(float deltaTime) {
            timeElapsed += deltaTime;
            float progress = timeElapsed / duration;
            
            currentAlpha = Math.max(0, 1.0f - progress);
            currentScale = 1.0f + progress * 0.5f;
        }
        
        public boolean isFinished() {
            return timeElapsed >= duration;
        }
        
        public int getLane() { return lane; }
        public EffectType getType() { return type; }
        public float getY() { return startY; }
        public float getAlpha() { return currentAlpha; }
        public float getScale() { return currentScale; }
        
        public enum EffectType {
            PERFECT(0x00FF00, "PERFECT!"),
            GOOD(0xFFFF00, "GOOD"),
            OK(0xFF8800, "OK"),
            MISS(0xFF0000, "MISS");
            
            private final int color;
            private final String text;
            
            EffectType(int color, String text) {
                this.color = color;
                this.text = text;
            }
            
            public int getColor() { return color; }
            public String getText() { return text; }
        }
    }
}