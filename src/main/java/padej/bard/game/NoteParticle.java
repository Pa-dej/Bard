package padej.bard.game;

import java.util.Random;

public class NoteParticle {
    private float x, y;
    private float velocityX, velocityY;
    private final int color;
    private float life;
    private final float maxLife;
    private final int size;
    
    private static final Random random = new Random();
    
    public NoteParticle(float startX, float startY, int noteColor) {
        this.x = startX;
        this.y = startY;
        this.color = noteColor;
        
        // Случайная скорость в разные стороны
        this.velocityX = (random.nextFloat() - 0.5f) * 100.0f; // -50 до 50 пикселей/сек
        this.velocityY = (random.nextFloat() - 0.5f) * 100.0f;
        
        // Случайное время жизни
        this.maxLife = 0.5f + random.nextFloat() * 0.5f; // 0.5-1.0 секунды
        this.life = maxLife;
        
        // Случайный размер
        this.size = 2 + random.nextInt(4); // 2-5 пикселей
    }
    
    public void update(float deltaTime) {
        // Обновляем позицию
        x += velocityX * deltaTime;
        y += velocityY * deltaTime;
        
        // Применяем гравитацию
        velocityY += 50.0f * deltaTime; // Гравитация
        
        // Уменьшаем время жизни
        life -= deltaTime;
    }
    
    public boolean isAlive() {
        return life > 0;
    }
    
    public float getX() { return x; }
    public float getY() { return y; }
    public int getColor() { return color; }
    public int getSize() { return size; }
    
    public float getAlpha() {
        return Math.max(0, life / maxLife); // Затухаем со временем
    }
    
    public int getColorWithAlpha() {
        int alpha = (int)(getAlpha() * 255);
        return (alpha << 24) | (color & 0xFFFFFF);
    }
}