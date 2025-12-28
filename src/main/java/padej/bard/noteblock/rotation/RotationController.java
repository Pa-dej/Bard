package padej.bard.noteblock.rotation;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * Профессиональный контроллер ротации основанный на системе Zenith
 * Поддерживает Silent Rotation, Snap режим и GCD коррекцию
 */
public class RotationController {
    private final SnapRotationMode snapMode;
    
    // Текущие углы ротации (для Silent Rotation)
    private Angle currentRotation;
    private Angle targetRotation;
    private Angle previousRotation;
    
    // Система контроля пакетов
    private long lastRotationSentAt = -1L;
    private final long rotationCooldown = 50; // Минимальный интервал между поворотами (мс)
    private long last100MsSpanAt = -1L;
    private int last100MsSpanEstimatedPackets = 0;
    private final int maxPacketsPer100Ms = 30; // Лимит пакетов за 100мс
    private long reducePacketsUntil = -1L;
    
    public RotationController() {
        this.snapMode = SnapRotationMode.createDefault();
        this.currentRotation = null;
        this.targetRotation = null;
        this.previousRotation = null;
    }
    
    /**
     * Устанавливает целевой угол ротации (для Silent Rotation)
     * Не применяет ротацию напрямую, а сохраняет для последующего применения через mixins
     */
    public void setRotation(Angle targetAngle) {
        this.previousRotation = this.currentRotation;
        this.targetRotation = targetAngle;
        
        // Применяем GCD коррекцию для snap эффекта
        if (previousRotation != null) {
            this.targetRotation = targetAngle.adjustSensitivity(previousRotation);
        }
        
        System.out.println("DEBUG: Target rotation set: " + targetRotation);
    }
    
    /**
     * Обновляет текущую ротацию с учетом snap режима
     * Должен вызываться каждый тик для плавной ротации
     */
    public void updateRotation(boolean isAttacking) {
        if (targetRotation == null) return;
        
        if (currentRotation == null) {
            // Первая ротация - устанавливаем сразу
            currentRotation = targetRotation;
            System.out.println("DEBUG: Initial rotation set: " + currentRotation);
            return;
        }
        
        // Применяем snap режим для плавного перехода
        Angle newRotation = snapMode.limitAngleChange(currentRotation, targetRotation, isAttacking);
        
        // Проверяем, достигли ли мы цели
        if (snapMode.isTargetReached(newRotation, targetRotation, 1.0f)) {
            currentRotation = targetRotation;
            System.out.println("DEBUG: Target rotation reached: " + currentRotation);
        } else {
            currentRotation = newRotation;
            System.out.println("DEBUG: Rotation updated: " + currentRotation + " (target: " + targetRotation + ")");
        }
    }
    
    /**
     * Получает текущий yaw для Silent Rotation
     * Этот метод должен быть вызван из mixin'а для перехвата getYaw()
     */
    public float getCurrentYaw(float originalYaw) {
        return currentRotation != null ? currentRotation.getYaw() : originalYaw;
    }
    
    /**
     * Получает текущий pitch для Silent Rotation
     * Этот метод должен быть вызван из mixin'а для перехвата getPitch()
     */
    public float getCurrentPitch(float originalPitch) {
        return currentRotation != null ? currentRotation.getPitch() : originalPitch;
    }
    
    /**
     * Проверяет, активна ли ротация
     */
    public boolean isRotationActive() {
        return currentRotation != null && targetRotation != null;
    }
    
    /**
     * Поворачивает игрока к указанному блоку используя новую систему ротации
     */
    public boolean rotateToBlock(MinecraftClient client, ClientPlayerEntity player, BlockPos blockPos) {
        if (client.getNetworkHandler() == null || player == null) {
            System.out.println("DEBUG: Rotation failed - client or player is null");
            return false;
        }
        
        long now = System.currentTimeMillis();
        
        // Обновляем счетчики пакетов
        updatePacketCounters(now);
        
        // Проверяем кулдаун ротации
        if (lastRotationSentAt != -1L && now - lastRotationSentAt < rotationCooldown) {
            System.out.println("DEBUG: Rotation skipped - cooldown active (" + (now - lastRotationSentAt) + "ms < " + rotationCooldown + "ms)");
            return false;
        }
        
        // Проверяем лимиты пакетов
        if (isPacketLimitExceeded(now)) {
            System.out.println("DEBUG: Rotation skipped - packet limit exceeded (" + last100MsSpanEstimatedPackets + " packets)");
            return false;
        }
        
        // Вычисляем целевой угол
        Angle targetAngle = calculateRotationToBlock(player, blockPos);
        System.out.println("DEBUG: Calculated rotation to " + blockPos + ": " + targetAngle);
        
        // Устанавливаем целевую ротацию (для Silent Rotation)
        setRotation(targetAngle);
        
        // Обновляем ротацию с snap эффектом (атакующий режим)
        updateRotation(true);
        
        // Отправляем пакет с текущей ротацией
        boolean success = sendRotationPacket(client, currentRotation);
        
        // Обновляем счетчики
        lastRotationSentAt = now;
        last100MsSpanEstimatedPackets++;
        
        System.out.println("DEBUG: Rotation packet sent: " + success + " (packets: " + last100MsSpanEstimatedPackets + "/100ms)");
        return success;
    }
    
    /**
     * Вычисляет углы поворота к блоку используя точную формулу
     */
    private Angle calculateRotationToBlock(ClientPlayerEntity player, BlockPos blockPos) {
        Vec3d playerEyePos = player.getEyePos();
        Vec3d blockCenter = Vec3d.ofCenter(blockPos);
        
        // Используем метод из класса Angle для точного вычисления
        Angle targetAngle = Angle.lookAt(playerEyePos, blockCenter);
        
        System.out.println("DEBUG: Player eye pos: " + playerEyePos);
        System.out.println("DEBUG: Block center: " + blockCenter);
        System.out.println("DEBUG: Calculated angle: " + targetAngle);
        
        return targetAngle;
    }
    
    /**
     * Отправляет пакет поворота головы
     */
    private boolean sendRotationPacket(MinecraftClient client, Angle angle) {
        if (angle == null) return false;
        
        try {
            System.out.println("DEBUG: Sending rotation packet - yaw: " + angle.getYaw() + ", pitch: " + angle.getPitch());
            
            // Метод 1: Прямая установка ротации игрока
            if (client.player != null) {
                client.player.setYaw(angle.getYaw());
                client.player.setPitch(angle.getPitch());
                System.out.println("DEBUG: Set player rotation directly");
            }
            
            // Метод 2: Отправка пакета через NetworkHandler
            client.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                angle.getYaw(), 
                angle.getPitch(), 
                true,  // onGround
                false  // horizontalCollision
            ));
            
            // Метод 3: Принудительная синхронизация через executeSync
            client.executeSync(() -> {
                if (client.player != null) {
                    client.player.setYaw(angle.getYaw());
                    client.player.setPitch(angle.getPitch());
                    System.out.println("DEBUG: Set player rotation via executeSync");
                }
            });
            
            System.out.println("DEBUG: All rotation methods applied");
            return true;
        } catch (Exception e) {
            System.err.println("Ошибка отправки пакета поворота: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }
    
    /**
     * Обновляет счетчики пакетов для контроля частоты
     */
    private void updatePacketCounters(long now) {
        if (last100MsSpanAt != -1L && now - last100MsSpanAt >= 100) {
            last100MsSpanEstimatedPackets = 0;
            last100MsSpanAt = now;
        } else if (last100MsSpanAt == -1L) {
            last100MsSpanAt = now;
            last100MsSpanEstimatedPackets = 0;
        }
    }
    
    /**
     * Проверяет, превышен ли лимит пакетов
     */
    private boolean isPacketLimitExceeded(long now) {
        if (last100MsSpanEstimatedPackets >= maxPacketsPer100Ms || 
            (reducePacketsUntil != -1L && reducePacketsUntil >= now)) {
            
            if (last100MsSpanEstimatedPackets >= maxPacketsPer100Ms) {
                reducePacketsUntil = Math.max(reducePacketsUntil, now + 500);
            }
            return true;
        }
        return false;
    }
    
    /**
     * Альтернативный метод ротации через прямую установку углов
     */
    public boolean rotateToBlockDirect(ClientPlayerEntity player, BlockPos blockPos) {
        if (player == null) {
            System.out.println("DEBUG: Direct rotation failed - player is null");
            return false;
        }
        
        // Вычисляем целевой угол
        Angle targetAngle = calculateRotationToBlock(player, blockPos);
        System.out.println("DEBUG: Direct rotation calculated: " + targetAngle);
        
        // Устанавливаем целевую ротацию
        setRotation(targetAngle);
        
        // Обновляем ротацию с snap эффектом (атакующий режим)
        updateRotation(true);
        
        // Устанавливаем ротацию напрямую
        if (currentRotation != null) {
            player.setYaw(currentRotation.getYaw());
            player.setPitch(currentRotation.getPitch());
            
            System.out.println("DEBUG: Direct rotation applied - yaw: " + currentRotation.getYaw() + ", pitch: " + currentRotation.getPitch());
            return true;
        }
        
        return false;
    }
    
    /**
     * Проверяет, может ли игрок повернуться к блоку (блок в пределах досягаемости)
     */
    public boolean canRotateToBlock(ClientPlayerEntity player, BlockPos blockPos) {
        if (player == null) return false;
        
        Vec3d eyePos = player.getEyePos();
        double distanceSquared = eyePos.squaredDistanceTo(blockPos.toCenterPos());
        
        // Используем консервативную проверку для совместимости со всеми версиями сервера
        boolean canReach = distanceSquared <= 6.0 * 6.0;
        
        System.out.println("DEBUG: Can rotate to block " + blockPos + ": " + canReach + " (distance: " + Math.sqrt(distanceSquared) + ")");
        
        return canReach;
    }
    
    /**
     * Проверяет точность текущего наведения на блок
     */
    public boolean isLookingAtBlock(ClientPlayerEntity player, BlockPos blockPos, float tolerance) {
        Vec3d eyePos = player.getEyePos();
        Vec3d blockCenter = Vec3d.ofCenter(blockPos);
        
        // Вычисляем направление к блоку
        Vec3d directionToBlock = blockCenter.subtract(eyePos).normalize();
        
        // Получаем текущее направление взгляда игрока
        Vec3d lookDirection = player.getRotationVec(1.0f);
        
        // Вычисляем угол между направлениями
        double dotProduct = lookDirection.dotProduct(directionToBlock);
        double angle = Math.acos(Math.max(-1.0, Math.min(1.0, dotProduct)));
        double angleDegrees = Math.toDegrees(angle);
        
        boolean isLooking = angleDegrees <= tolerance;
        
        System.out.println("DEBUG: Looking at block " + blockPos + ": " + isLooking + " (angle: " + angleDegrees + "°, tolerance: " + tolerance + "°)");
        System.out.println("DEBUG: Look direction: " + lookDirection + ", Direction to block: " + directionToBlock);
        
        return isLooking;
    }
    
    /**
     * Сбрасывает состояние контроллера
     */
    public void reset() {
        lastRotationSentAt = -1L;
        last100MsSpanAt = -1L;
        last100MsSpanEstimatedPackets = 0;
        reducePacketsUntil = -1L;
        
        // Сбрасываем ротацию
        currentRotation = null;
        targetRotation = null;
        previousRotation = null;
        
        System.out.println("DEBUG: Rotation controller reset");
    }
    
    /**
     * Получает текущую статистику контроллера ротации
     */
    public RotationStats getStats() {
        return new RotationStats(
            lastRotationSentAt,
            last100MsSpanEstimatedPackets,
            reducePacketsUntil,
            currentRotation,
            targetRotation
        );
    }
    
    /**
     * Статистика работы контроллера ротации
     */
    public static class RotationStats {
        private final long lastRotationTime;
        private final int packetsInLast100Ms;
        private final long packetReductionUntil;
        private final Angle currentRotation;
        private final Angle targetRotation;
        
        public RotationStats(long lastRotationTime, int packetsInLast100Ms, long packetReductionUntil, 
                           Angle currentRotation, Angle targetRotation) {
            this.lastRotationTime = lastRotationTime;
            this.packetsInLast100Ms = packetsInLast100Ms;
            this.packetReductionUntil = packetReductionUntil;
            this.currentRotation = currentRotation;
            this.targetRotation = targetRotation;
        }
        
        public long getLastRotationTime() { return lastRotationTime; }
        public int getPacketsInLast100Ms() { return packetsInLast100Ms; }
        public long getPacketReductionUntil() { return packetReductionUntil; }
        public Angle getCurrentRotation() { return currentRotation; }
        public Angle getTargetRotation() { return targetRotation; }
        
        public boolean isPacketReductionActive() {
            return packetReductionUntil > System.currentTimeMillis();
        }
        
        public boolean isRotationActive() {
            return currentRotation != null && targetRotation != null;
        }
        
        @Override
        public String toString() {
            return String.format("RotationStats[packets=%d/100ms, reduction=%s, rotation=%s]", 
                packetsInLast100Ms, isPacketReductionActive() ? "active" : "inactive",
                isRotationActive() ? "active" : "inactive");
        }
    }
}