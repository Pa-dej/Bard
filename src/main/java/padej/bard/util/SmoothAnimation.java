package padej.bard.util;

import net.minecraft.util.math.MathHelper;

/**
 * Утилита для создания плавных анимаций независимых от FPS
 */
public class SmoothAnimation {
    
    /**
     * Плавная интерполяция с учетом deltaTime для FPS-независимой анимации
     * @param deltaTime время между кадрами в секундах
     * @param current текущее значение
     * @param target целевое значение
     * @param speed скорость интерполяции (чем больше, тем быстрее)
     * @return новое интерполированное значение
     */
    public static float smoothLerp(float deltaTime, float current, float target, float speed) {
        // Используем экспоненциальную интерполяцию для плавности
        float factor = 1.0f - (float) Math.exp(-speed * deltaTime);
        return MathHelper.lerp(factor, current, target);
    }
    
    /**
     * Линейная анимация с постоянной скоростью
     * @param deltaTime время между кадрами в секундах
     * @param startValue начальное значение
     * @param endValue конечное значение
     * @param duration длительность анимации в секундах
     * @param elapsedTime прошедшее время в секундах
     * @return текущее значение анимации
     */
    public static float linearAnimation(float deltaTime, float startValue, float endValue, 
                                      float duration, float elapsedTime) {
        if (duration <= 0) return endValue;
        
        float progress = Math.min(elapsedTime / duration, 1.0f);
        return MathHelper.lerp(progress, startValue, endValue);
    }
    
    /**
     * Easing функция для более естественной анимации
     * @param progress прогресс от 0 до 1
     * @return значение с примененным easing
     */
    public static float easeInOutQuad(float progress) {
        if (progress < 0.5f) {
            return 2 * progress * progress;
        } else {
            return 1 - 2 * (1 - progress) * (1 - progress);
        }
    }
    
    /**
     * Анимация с easing эффектом
     * @param deltaTime время между кадрами в секундах
     * @param startValue начальное значение
     * @param endValue конечное значение
     * @param duration длительность анимации в секундах
     * @param elapsedTime прошедшее время в секундах
     * @return текущее значение анимации с easing
     */
    public static float easedAnimation(float deltaTime, float startValue, float endValue, 
                                     float duration, float elapsedTime) {
        if (duration <= 0) return endValue;
        
        float progress = Math.min(elapsedTime / duration, 1.0f);
        float easedProgress = easeInOutQuad(progress);
        return MathHelper.lerp(easedProgress, startValue, endValue);
    }
}