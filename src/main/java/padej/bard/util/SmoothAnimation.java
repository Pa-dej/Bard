package padej.bard.util;

import net.minecraft.util.math.MathHelper;

public class SmoothAnimation {
    
    public static float smoothLerp(float deltaTime, float current, float target, float speed) {
        float factor = 1.0f - (float) Math.exp(-speed * deltaTime);
        return MathHelper.lerp(factor, current, target);
    }
    
    public static float linearAnimation(float deltaTime, float startValue, float endValue,
                                      float duration, float elapsedTime) {
        if (duration <= 0) return endValue;
        
        float progress = Math.min(elapsedTime / duration, 1.0f);
        return MathHelper.lerp(progress, startValue, endValue);
    }
    
    public static float easeInOutQuad(float progress) {
        if (progress < 0.5f) {
            return 2 * progress * progress;
        } else {
            return 1 - 2 * (1 - progress) * (1 - progress);
        }
    }
    
    public static float easedAnimation(float deltaTime, float startValue, float endValue,
                                     float duration, float elapsedTime) {
        if (duration <= 0) return endValue;
        
        float progress = Math.min(elapsedTime / duration, 1.0f);
        float easedProgress = easeInOutQuad(progress);
        return MathHelper.lerp(easedProgress, startValue, endValue);
    }
}