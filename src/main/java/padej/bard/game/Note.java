package padej.bard.game;

import net.minecraft.util.math.MathHelper;
import padej.bard.util.SmoothAnimation;

public class Note {
    private final NoteType type;
    private final long spawnTime;
    private final float speed;
    private float currentY;
    private boolean hit = false;
    private boolean missed = false;
    
    // Информация о звуке из NBS файла
    private final int nbsInstrument;
    private final int nbsKey;
    private final int nbsPitch;
    
    // Анимация исчезновения
    private boolean isDisappearing = false;
    private float disappearProgress = 0.0f;
    private final float disappearDuration = 0.3f; // секунды
    
    public Note(NoteType type, long spawnTime, float speed) {
        this(type, spawnTime, speed, -1, -1, 0);
    }
    
    public Note(NoteType type, long spawnTime, float speed, int nbsInstrument, int nbsKey, int nbsPitch) {
        this.type = type;
        this.spawnTime = spawnTime;
        this.speed = speed;
        this.currentY = -50; // Начинаем выше экрана
        this.nbsInstrument = nbsInstrument;
        this.nbsKey = nbsKey;
        this.nbsPitch = nbsPitch;
    }
    
    public void update(float deltaTime, long currentTime) {
        if (missed && !isDisappearing) return;
        
        // Обновляем анимацию исчезновения
        if (isDisappearing) {
            disappearProgress += deltaTime / disappearDuration;
            if (disappearProgress >= 1.0f) {
                disappearProgress = 1.0f;
            }
            return;
        }
        
        // Прямое вычисление позиции без интерполяции для идеально плавного движения
        float timeElapsed = (currentTime - spawnTime) / 1000.0f;
        currentY = -50 + timeElapsed * speed;
        
        // Проверяем, не пропустили ли ноту
        if (currentY > 600) { // Если нота ушла за нижний край экрана
            missed = true;
        }
    }
    
    public boolean canHit(float hitZoneY, float tolerance) {
        // Проверяем попадание по центру ноты (noteY + NOTE_SIZE/2)
        float noteCenterY = currentY + 30; // NOTE_SIZE/2 = 30
        return Math.abs(noteCenterY - hitZoneY) <= tolerance && !hit && !missed && !isDisappearing;
    }
    
    public HitResult hit(float hitZoneY) {
        if (hit || missed || isDisappearing) return HitResult.MISS;
        
        // Вычисляем расстояние от центра ноты до зоны попадания
        float noteCenterY = currentY + 30; // NOTE_SIZE/2 = 30
        float distance = Math.abs(noteCenterY - hitZoneY);
        hit = true;
        
        // Начинаем анимацию исчезновения
        startDisappearing();
        
        if (distance <= 15) return HitResult.PERFECT;
        if (distance <= 30) return HitResult.GOOD;
        if (distance <= 50) return HitResult.OK;
        return HitResult.MISS;
    }
    
    public void startDisappearing() {
        isDisappearing = true;
        disappearProgress = 0.0f;
    }
    
    // Getters
    public NoteType getType() { return type; }
    public float getCurrentY() { return currentY; }
    public boolean isHit() { return hit; }
    public boolean isMissed() { return missed; }
    public boolean shouldRemove() { return (hit || missed) && (!isDisappearing || disappearProgress >= 1.0f); }
    public boolean isDisappearing() { return isDisappearing; }
    public float getDisappearProgress() { return disappearProgress; }
    public float getScale() { 
        if (!isDisappearing) return 1.0f;
        return 1.0f + disappearProgress * 0.5f; // Увеличиваемся при исчезновении
    }
    public float getAlpha() {
        if (!isDisappearing) return 1.0f;
        return 1.0f - disappearProgress; // Затухаем при исчезновении
    }
    
    // NBS звуковая информация
    public int getNbsInstrument() { return nbsInstrument; }
    public int getNbsKey() { return nbsKey; }
    public int getNbsPitch() { return nbsPitch; }
    public boolean hasNbsSound() { return nbsInstrument >= 0 && nbsKey >= 0; }
    
    public enum NoteType {
        Z(0, 0xe91e63), // Красный
        X(1, 0x2ecc71), // Зеленый
        C(2, 0xf1c40f), // Желтый
        M(3, 0x34dadb), // Голубой
        COMMA(4, 0xa582ed), // Фиолетовый
        PERIOD(5, 0x3574f0); // Синий
        
        private final int lane;
        private final int color;
        
        NoteType(int lane, int color) {
            this.lane = lane;
            this.color = color;
        }
        
        public int getLane() { return lane; }
        public int getColor() { return color; }
    }
    
    public enum HitResult {
        PERFECT(100),
        GOOD(75),
        OK(50),
        MISS(0);
        
        private final int score;
        
        HitResult(int score) {
            this.score = score;
        }
        
        public int getScore() { return score; }
    }
}