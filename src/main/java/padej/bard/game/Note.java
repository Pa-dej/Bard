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
    
    private final int nbsInstrument;
    private final int nbsKey;
    private final int nbsPitch;
    
    private boolean isDisappearing = false;
    private float disappearProgress = 0.0f;
    private final float disappearDuration = 0.3f;

    public Note(NoteType type, long spawnTime, float speed) {
        this(type, spawnTime, speed, -1, -1, 0);
    }
    
    public Note(NoteType type, long spawnTime, float speed, int nbsInstrument, int nbsKey, int nbsPitch) {
        this.type = type;
        this.spawnTime = spawnTime;
        this.speed = speed;
        this.currentY = -50;
        this.nbsInstrument = nbsInstrument;
        this.nbsKey = nbsKey;
        this.nbsPitch = nbsPitch;
    }
    
    public void update(float deltaTime, long currentTime) {
        if (missed && !isDisappearing) return;

        if (isDisappearing) {
            disappearProgress += deltaTime / disappearDuration;
            if (disappearProgress >= 1.0f) {
                disappearProgress = 1.0f;
            }
            return;
        }

        float timeElapsed = (currentTime - spawnTime) / 1000.0f;
        currentY = -50 + timeElapsed * speed;

        if (currentY > 600) {
            missed = true;
        }
    }
    
    public boolean canHit(float hitZoneY, float tolerance) {
        float noteCenterY = currentY + 30;
        return Math.abs(noteCenterY - hitZoneY) <= tolerance && !hit && !missed && !isDisappearing;
    }
    
    public HitResult hit(float hitZoneY) {
        if (hit || missed || isDisappearing) return HitResult.MISS;

        float noteCenterY = currentY + 30;
        float distance = Math.abs(noteCenterY - hitZoneY);
        hit = true;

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
    
    public NoteType getType() { return type; }
    public float getCurrentY() { return currentY; }
    public boolean isHit() { return hit; }
    public boolean isMissed() { return missed; }
    public boolean shouldRemove() { return (hit || missed) && (!isDisappearing || disappearProgress >= 1.0f); }
    public boolean isDisappearing() { return isDisappearing; }
    public float getDisappearProgress() { return disappearProgress; }
    public float getScale() { 
        if (!isDisappearing) return 1.0f;
        return 1.0f + disappearProgress * 0.5f;
    }
    public float getAlpha() {
        if (!isDisappearing) return 1.0f;
        return 1.0f - disappearProgress;
    }
    
    public int getNbsInstrument() { return nbsInstrument; }
    public int getNbsKey() { return nbsKey; }
    public int getNbsPitch() { return nbsPitch; }
    public boolean hasNbsSound() { return nbsInstrument >= 0 && nbsKey >= 0; }
    
    public enum NoteType {
        Z(0, 0xe91e63),
        X(1, 0x2ecc71),
        C(2, 0xf1c40f),
        M(3, 0x34dadb),
        COMMA(4, 0xa582ed),
        PERIOD(5, 0x3574f0);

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