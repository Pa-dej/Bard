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
    
    public Note(NoteType type, long spawnTime, float speed) {
        this.type = type;
        this.spawnTime = spawnTime;
        this.speed = speed;
        this.currentY = -50; // Начинаем выше экрана
    }
    
    public void update(float deltaTime, long currentTime) {
        if (hit || missed) return;
        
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
        return Math.abs(noteCenterY - hitZoneY) <= tolerance && !hit && !missed;
    }
    
    public HitResult hit(float hitZoneY) {
        if (hit || missed) return HitResult.MISS;
        
        // Вычисляем расстояние от центра ноты до зоны попадания
        float noteCenterY = currentY + 30; // NOTE_SIZE/2 = 30
        float distance = Math.abs(noteCenterY - hitZoneY);
        hit = true;
        
        if (distance <= 15) return HitResult.PERFECT;
        if (distance <= 30) return HitResult.GOOD;
        if (distance <= 50) return HitResult.OK;
        return HitResult.MISS;
    }
    
    // Getters
    public NoteType getType() { return type; }
    public float getCurrentY() { return currentY; }
    public boolean isHit() { return hit; }
    public boolean isMissed() { return missed; }
    public boolean shouldRemove() { return hit || missed; }
    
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