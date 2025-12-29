package padej.bard.game;

public class LoopLine {
    private float currentY;
    private final float speed;
    private final long spawnTime;
    private final int loopNumber;
    private boolean shouldRemove = false;
    
    public LoopLine(long spawnTime, float speed, int loopNumber) {
        this.spawnTime = spawnTime;
        this.speed = speed;
        this.loopNumber = loopNumber;
        this.currentY = -10;
    }
    
    public void update(float deltaTime, long currentTime) {
        if (shouldRemove) return;

        float timeElapsed = (currentTime - spawnTime) / 1000.0f;
        currentY = -10 + timeElapsed * speed;

        if (currentY > 600) {
            shouldRemove = true;
        }
    }
    
    public float getCurrentY() { return currentY; }
    public int getLoopNumber() { return loopNumber; }
    public boolean shouldRemove() { return shouldRemove; }
    
    public int getColor() {
        return 0xFF808080;
    }
    
    public float getAlpha() {
        float baseAlpha;
        
        if (currentY < 50) {
            baseAlpha = Math.max(0.0f, (currentY + 10) / 60.0f);
        } else if (currentY > 500) {
            baseAlpha = Math.max(0.0f, (600 - currentY) / 100.0f);
        } else {
            baseAlpha = 1.0f;
        }

        return baseAlpha * 0.3f;
    }
}