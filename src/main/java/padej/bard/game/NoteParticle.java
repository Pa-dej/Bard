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

        this.velocityX = (random.nextFloat() - 0.5f) * 100.0f;
        this.velocityY = (random.nextFloat() - 0.5f) * 100.0f;

        this.maxLife = 0.5f + random.nextFloat() * 0.5f;
        this.life = maxLife;

        this.size = 2 + random.nextInt(4);
    }
    
    public void update(float deltaTime) {
        x += velocityX * deltaTime;
        y += velocityY * deltaTime;

        velocityY += 50.0f * deltaTime;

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
        return Math.max(0, life / maxLife);
    }
    
    public int getColorWithAlpha() {
        int alpha = (int)(getAlpha() * 255);
        return (alpha << 24) | (color & 0xFFFFFF);
    }
}