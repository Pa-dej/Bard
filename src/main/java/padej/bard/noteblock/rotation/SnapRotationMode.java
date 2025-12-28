package padej.bard.noteblock.rotation;

import net.minecraft.util.math.MathHelper;

/**
 * Режим "Snap" ротации - мгновенный поворот к цели
 * Основан на SnapSmoothMode из Zenith
 */
public class SnapRotationMode {
    private final float snapSpeed;
    private final float returnSpeed;
    private final boolean addRandomization;
    
    public SnapRotationMode(float snapSpeed, float returnSpeed, boolean addRandomization) {
        this.snapSpeed = Math.max(0.1f, Math.min(1.0f, snapSpeed));
        this.returnSpeed = Math.max(0.1f, Math.min(1.0f, returnSpeed));
        this.addRandomization = addRandomization;
    }
    
    /**
     * Создает режим с настройками по умолчанию
     */
    public static SnapRotationMode createDefault() {
        return new SnapRotationMode(1.0f, 0.4f, true);
    }
    
    /**
     * Ограничивает изменение угла для создания snap эффекта
     */
    public Angle limitAngleChange(Angle currentAngle, Angle targetAngle, boolean isAttacking) {
        if (currentAngle == null) return targetAngle;
        
        Angle angleDelta = Angle.calculateDelta(currentAngle, targetAngle);
        float yawDelta = angleDelta.getYaw();
        float pitchDelta = angleDelta.getPitch();
        
        // Вычисляем общее расстояние поворота
        float rotationDifference = (float) Math.hypot(Math.abs(yawDelta), Math.abs(pitchDelta));
        
        if (rotationDifference < 0.1f) {
            return currentAngle; // Уже достаточно близко
        }
        
        // Выбираем скорость в зависимости от ситуации
        float speed = isAttacking ? snapSpeed : returnSpeed;
        
        // Добавляем рандомизацию для более естественного движения
        if (addRandomization) {
            float randomFactor = 0.8f + (float) Math.random() * 0.4f; // 0.8 - 1.2
            speed *= randomFactor;
        }
        
        // Вычисляем максимальное изменение для каждой оси
        float lineYaw = (Math.abs(yawDelta / rotationDifference) * 180.0f);
        float linePitch = (Math.abs(pitchDelta / rotationDifference) * 180.0f);
        
        // Ограничиваем изменение
        float moveYaw = MathHelper.clamp(yawDelta, -lineYaw, lineYaw);
        float movePitch = MathHelper.clamp(pitchDelta, -linePitch, linePitch);
        
        // Применяем интерполяцию
        float newYaw = MathHelper.lerp(speed, currentAngle.getYaw(), currentAngle.getYaw() + moveYaw);
        float newPitch = MathHelper.lerp(speed, currentAngle.getPitch(), currentAngle.getPitch() + movePitch);
        
        return new Angle(newYaw, newPitch);
    }
    
    /**
     * Проверяет, достигнут ли целевой угол с заданной точностью
     */
    public boolean isTargetReached(Angle currentAngle, Angle targetAngle, float tolerance) {
        if (currentAngle == null || targetAngle == null) return false;
        
        Angle delta = Angle.calculateDelta(currentAngle, targetAngle);
        float totalDifference = (float) Math.hypot(Math.abs(delta.getYaw()), Math.abs(delta.getPitch()));
        
        return totalDifference <= tolerance;
    }
    
    /**
     * Вычисляет оптимальную скорость поворота на основе расстояния до цели
     */
    public float calculateOptimalSpeed(Angle currentAngle, Angle targetAngle, boolean isAttacking) {
        if (currentAngle == null || targetAngle == null) return snapSpeed;
        
        Angle delta = Angle.calculateDelta(currentAngle, targetAngle);
        float distance = (float) Math.hypot(Math.abs(delta.getYaw()), Math.abs(delta.getPitch()));
        
        if (isAttacking) {
            // При атаке используем полную скорость для больших поворотов
            return distance > 45.0f ? snapSpeed : snapSpeed * 0.8f;
        } else {
            // При возврате используем более медленную скорость
            return returnSpeed;
        }
    }
    
    public float getSnapSpeed() {
        return snapSpeed;
    }
    
    public float getReturnSpeed() {
        return returnSpeed;
    }
    
    public boolean isRandomizationEnabled() {
        return addRandomization;
    }
}