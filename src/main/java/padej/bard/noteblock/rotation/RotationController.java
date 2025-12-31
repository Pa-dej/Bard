package padej.bard.noteblock.rotation;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class RotationController {
    private final SnapRotationMode snapMode;

    private Angle currentRotation;
    private Angle targetRotation;
    private Angle previousRotation;

    private List<RotationPoint> rotationTrajectory = new ArrayList<>();
    private long cycleStartTime = -1;
    private float cycleDuration = 0.0f;
    private boolean isContinuousRotationActive = false;
    private float currentProgress = 0.0f;

    private long lastRotationSentAt = -1L;
    private final long rotationCooldown = 50;
    private long last100MsSpanAt = -1L;
    private int last100MsSpanEstimatedPackets = 0;
    private final int maxPacketsPer100Ms = 40;
    private long reducePacketsUntil = -1L;

    public RotationController() {
        this.snapMode = SnapRotationMode.createDefault();
        this.currentRotation = null;
        this.targetRotation = null;
        this.previousRotation = null;
    }

    public void setRotation(Angle targetAngle) {
        this.previousRotation = this.currentRotation;
        this.targetRotation = targetAngle;

        if (previousRotation != null) {
            this.targetRotation = targetAngle.adjustSensitivity(previousRotation);
        }
    }

    public void updateRotation(boolean isAttacking) {
        if (targetRotation == null) return;

        if (currentRotation == null) {
            currentRotation = targetRotation;
            return;
        }

        Angle newRotation = snapMode.limitAngleChange(currentRotation, targetRotation, isAttacking);

        if (snapMode.isTargetReached(newRotation, targetRotation, 1.0f)) {
            currentRotation = targetRotation;
        } else {
            currentRotation = newRotation;
        }
    }

    public float getCurrentYaw(float originalYaw) {
        if (isContinuousRotationActive && !rotationTrajectory.isEmpty()) {
            Angle interpolatedAngle = getInterpolatedAngle();
            return interpolatedAngle != null ? interpolatedAngle.getYaw() : originalYaw;
        }
        return currentRotation != null ? currentRotation.getYaw() : originalYaw;
    }

    public float getCurrentPitch(float originalPitch) {
        if (isContinuousRotationActive && !rotationTrajectory.isEmpty()) {
            Angle interpolatedAngle = getInterpolatedAngle();
            return interpolatedAngle != null ? interpolatedAngle.getPitch() : originalPitch;
        }
        return currentRotation != null ? currentRotation.getPitch() : originalPitch;
    }

    public boolean isRotationActive() {
        return currentRotation != null && targetRotation != null || isContinuousRotationActive;
    }

    public void setupContinuousRotation(ClientPlayerEntity player, List<NoteBlockTiming> noteBlockTimings, float tempo) {
        if (player == null || noteBlockTimings.isEmpty()) {
            isContinuousRotationActive = false;
            rotationTrajectory.clear();
            return;
        }

        List<NoteBlockTiming> sortedTimings = new ArrayList<>(noteBlockTimings);
        sortedTimings.sort(Comparator.comparingDouble(NoteBlockTiming::timeOffset));

        rotationTrajectory.clear();
        Vec3d playerEyePos = player.getEyePos();

        double maxTime = sortedTimings.stream()
                .mapToDouble(NoteBlockTiming::timeOffset)
                .max()
                .orElse(0.0);

        double firstNoteTime = sortedTimings.stream()
                .mapToDouble(NoteBlockTiming::timeOffset)
                .min()
                .orElse(0.0);

        cycleDuration = (float) (maxTime - firstNoteTime);
        this.originalFirstNoteTime = (float) firstNoteTime;

        // Вычисляем среднее время между нотами для адаптивной генерации контрольных точек
        float avgTimeDelta = cycleDuration / Math.max(1, sortedTimings.size() - 1);

        // Создаем точки траектории с углами
        List<Angle> angles = new ArrayList<>();
        List<Float> times = new ArrayList<>();

        for (NoteBlockTiming timing : sortedTimings) {
            Vec3d blockCenter = Vec3d.ofCenter(timing.blockPos());
            Angle angle = Angle.lookAt(playerEyePos, blockCenter);
            float adjustedTime = (float) (timing.timeOffset() - firstNoteTime);

            angles.add(angle);
            times.add(adjustedTime);
        }

        // Добавляем первую точку без контрольных точек
        if (!angles.isEmpty()) {
            rotationTrajectory.add(new RotationPoint(times.get(0), angles.get(0)));
        }

        // Генерируем контрольные точки Безье для каждого последующего сегмента
        for (int i = 1; i < angles.size(); i++) {
            Angle prevAngle = angles.get(i - 1);
            Angle currentAngle = angles.get(i);
            float timeDelta = times.get(i) - times.get(i - 1);

            // Генерируем контрольные точки для перехода от prevAngle к currentAngle
            Angle[] controlPoints = BezierCurve.generateAdaptiveControlPoints(
                prevAngle,
                currentAngle,
                timeDelta,
                avgTimeDelta
            );

            rotationTrajectory.add(new RotationPoint(
                times.get(i),
                currentAngle,
                controlPoints[0],
                controlPoints[1]
            ));
        }

        isContinuousRotationActive = true;
        cycleStartTime = System.currentTimeMillis();
    }

    public void setupContinuousRotation(ClientPlayerEntity player, List<NoteBlockTiming> noteBlockTimings) {
        setupContinuousRotation(player, noteBlockTimings, 10.0f);
    }

    private float originalFirstNoteTime = 0.0f;

    public void updateContinuousRotation(float absoluteGameTime) {
        if (!isContinuousRotationActive || rotationTrajectory.isEmpty()) {
            return;
        }

        float timeRelativeToFirstNote = absoluteGameTime - originalFirstNoteTime;

        if (timeRelativeToFirstNote >= 0 && timeRelativeToFirstNote <= cycleDuration) {
            if (cycleDuration > 0) {
                currentProgress = timeRelativeToFirstNote / cycleDuration;
            } else {
                currentProgress = 0.0f;
            }
        } else if (timeRelativeToFirstNote > cycleDuration) {
            currentProgress = 1.0f;
        } else {
            currentProgress = 0.0f;
        }
    }

    public void updateContinuousRotation() {
        if (!isContinuousRotationActive || rotationTrajectory.isEmpty()) {
            return;
        }

        long currentTime = System.currentTimeMillis();
        float elapsedSeconds = (currentTime - cycleStartTime) / 1000.0f;

        if (cycleDuration > 0) {
            currentProgress = (elapsedSeconds % cycleDuration) / cycleDuration;
        } else {
            currentProgress = 0.0f;
        }
    }

    public void updateContinuousRotationWithSync(float absoluteGameTime) {
        if (!isContinuousRotationActive || rotationTrajectory.isEmpty()) {
            return;
        }

        float timeRelativeToFirstNote = absoluteGameTime - originalFirstNoteTime;

        if (timeRelativeToFirstNote >= 0 && timeRelativeToFirstNote <= cycleDuration) {
            if (cycleDuration > 0) {
                currentProgress = timeRelativeToFirstNote / cycleDuration;
            } else {
                currentProgress = 0.0f;
            }
        } else if (timeRelativeToFirstNote > cycleDuration) {
            currentProgress = 1.0f;
        } else {
            currentProgress = 0.0f;
        }
    }

    public void updateContinuousRotationForCyclic(float absoluteGameTime) {
        if (!isContinuousRotationActive || rotationTrajectory.isEmpty()) {
            return;
        }

        float timeRelativeToFirstNote = absoluteGameTime - originalFirstNoteTime;

        if (timeRelativeToFirstNote < 0) {
            currentProgress = 0.0f;
            return;
        }

        if (cycleDuration > 0) {
            float cyclePosition = timeRelativeToFirstNote % (cycleDuration);

            currentProgress = cyclePosition / cycleDuration;
        } else {
            currentProgress = 0.0f;
        }
    }

    public void updateContinuousRotationForGameplay(float absoluteGameTime, float noteFallTime) {
        if (!isContinuousRotationActive || rotationTrajectory.isEmpty()) {
            return;
        }

        float adjustedGameTime = absoluteGameTime - noteFallTime;

        float timeRelativeToFirstNote = adjustedGameTime - originalFirstNoteTime;

        if (timeRelativeToFirstNote < 0) {
            currentProgress = 0.0f;
            return;
        }

        if (cycleDuration > 0) {
            int currentCycle = (int) (timeRelativeToFirstNote / cycleDuration);

            float cyclePosition = timeRelativeToFirstNote - (currentCycle * cycleDuration);

            currentProgress = Math.max(0.0f, Math.min(1.0f, cyclePosition / cycleDuration));
        } else {
            currentProgress = 0.0f;
        }
    }

    /**
     * Получает интерполированный угол в текущий момент времени используя кубические кривые Безье.
     */
    private Angle getInterpolatedAngle() {
        if (rotationTrajectory.isEmpty()) {
            return null;
        }

        float absoluteTime = currentProgress * cycleDuration;

        RotationPoint before = null;
        RotationPoint after = null;

        // Находим два ближайших ротационных пойнта
        for (int i = 0; i < rotationTrajectory.size(); i++) {
            RotationPoint point = rotationTrajectory.get(i);
            if (point.time() <= absoluteTime) {
                before = point;
            } else {
                after = point;
                break;
            }
        }

        // Граничные случаи
        if (before == null) {
            return rotationTrajectory.get(0).angle();
        }

        if (after == null) {
            return before.angle();
        }

        float timeDiff = after.time() - before.time();
        if (timeDiff <= 0) {
            return before.angle();
        }

        // Вычисляем параметр t для кривой Безье (0 = начало, 1 = конец)
        float t = Math.min(1.0f, Math.max(0.0f, (absoluteTime - before.time()) / timeDiff));

        // Если у целевой точки нет контрольных точек, используем линейную интерполяцию
        if (after.controlPoint1() == null || after.controlPoint2() == null) {
            Angle beforeAngle = before.angle();
            Angle afterAngle = after.angle();

            float interpolatedYaw = interpolateAngle(beforeAngle.getYaw(), afterAngle.getYaw(), t);
            float interpolatedPitch = interpolateAngle(beforeAngle.getPitch(), afterAngle.getPitch(), t);

            return new Angle(interpolatedYaw, interpolatedPitch);
        }

        // Используем кубическую кривую Безье для плавной интерполяции
        return BezierCurve.interpolateAngle(
            t,
            before.angle(),
            after.angle(),
            after.controlPoint1(),
            after.controlPoint2()
        );
    }

    private float interpolateAngle(float start, float end, float factor) {
        float delta = MathHelper.wrapDegrees(end - start);
        return start + delta * factor;
    }

    public boolean rotateToBlock(MinecraftClient client, ClientPlayerEntity player, BlockPos blockPos) {
        if (client.getNetworkHandler() == null || player == null) {
            System.out.println("DEBUG: Rotation failed - client or player is null");
            return false;
        }

        long now = System.currentTimeMillis();

        updatePacketCounters(now);

        if (lastRotationSentAt != -1L && now - lastRotationSentAt < rotationCooldown) {
            System.out.println("DEBUG: Rotation skipped - cooldown active (" + (now - lastRotationSentAt) + "ms < " + rotationCooldown + "ms)");
            return false;
        }

        if (isPacketLimitExceeded(now)) {
            System.out.println("DEBUG: Rotation skipped - packet limit exceeded (" + last100MsSpanEstimatedPackets + " packets)");
            return false;
        }

        Angle targetAngle = calculateRotationToBlock(player, blockPos);
        System.out.println("DEBUG: Calculated rotation to " + blockPos + ": " + targetAngle);

        setRotation(targetAngle);

        updateRotation(true);

        boolean success = sendRotationPacket(client, currentRotation);

        lastRotationSentAt = now;
        last100MsSpanEstimatedPackets++;

        System.out.println("DEBUG: Rotation packet sent: " + success + " (packets: " + last100MsSpanEstimatedPackets + "/100ms)");
        return success;
    }

    private Angle calculateRotationToBlock(ClientPlayerEntity player, BlockPos blockPos) {
        Vec3d playerEyePos = player.getEyePos();
        Vec3d blockCenter = Vec3d.ofCenter(blockPos);

        Angle targetAngle = Angle.lookAt(playerEyePos, blockCenter);

        System.out.println("DEBUG: Player eye pos: " + playerEyePos);
        System.out.println("DEBUG: Block center: " + blockCenter);
        System.out.println("DEBUG: Calculated angle: " + targetAngle);

        return targetAngle;
    }

    private boolean sendRotationPacket(MinecraftClient client, Angle angle) {
        if (angle == null) return false;

        try {
            System.out.println("DEBUG: Sending rotation packet - yaw: " + angle.getYaw() + ", pitch: " + angle.getPitch());

            if (client.player != null) {
                client.player.setYaw(angle.getYaw());
                client.player.setPitch(angle.getPitch());
                System.out.println("DEBUG: Set player rotation directly");
            }

            client.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                angle.getYaw(),
                angle.getPitch(),
                client.player.isOnGround(),
                client.player.horizontalCollision
            ));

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

    private void updatePacketCounters(long now) {
        if (last100MsSpanAt != -1L && now - last100MsSpanAt >= 100) {
            last100MsSpanEstimatedPackets = 0;
            last100MsSpanAt = now;
        } else if (last100MsSpanAt == -1L) {
            last100MsSpanAt = now;
            last100MsSpanEstimatedPackets = 0;
        }
    }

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

    public boolean rotateToBlockDirect(ClientPlayerEntity player, BlockPos blockPos) {
        if (player == null) {
            System.out.println("DEBUG: Direct rotation failed - player is null");
            return false;
        }

        Angle targetAngle = calculateRotationToBlock(player, blockPos);
        System.out.println("DEBUG: Direct rotation calculated: " + targetAngle);

        setRotation(targetAngle);

        updateRotation(true);

        if (currentRotation != null) {
            player.setYaw(currentRotation.getYaw());
            player.setPitch(currentRotation.getPitch());

            System.out.println("DEBUG: Direct rotation applied - yaw: " + currentRotation.getYaw() + ", pitch: " + currentRotation.getPitch());
            return true;
        }

        return false;
    }

    /**
     * Поворачивается к блоку и отправляет пакет rotation БЕЗ cooldown.
     * Используется перед кликом по блоку для предотвращения RotationBreak от античита.
     */
    public boolean rotateToBlockForClick(MinecraftClient client, ClientPlayerEntity player, BlockPos blockPos) {
        if (client.getNetworkHandler() == null || player == null) {
            return false;
        }

        Angle targetAngle = calculateRotationToBlock(player, blockPos);
        setRotation(targetAngle);
        updateRotation(true);

        if (currentRotation == null) {
            return false;
        }

        // ВАЖНО: Устанавливаем rotation локально ПЕРЕД отправкой пакета
        player.setYaw(currentRotation.getYaw());
        player.setPitch(currentRotation.getPitch());

        // Отправляем Full пакет с позицией и rotation для лучшей синхронизации
        try {
            client.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.Full(
                player.getX(),
                player.getY(),
                player.getZ(),
                currentRotation.getYaw(),
                currentRotation.getPitch(),
                player.isOnGround(),
                player.horizontalCollision
            ));

            // Обновляем счетчики для следующих вызовов
            lastRotationSentAt = System.currentTimeMillis();
            updatePacketCounters(lastRotationSentAt);

            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public boolean canRotateToBlock(ClientPlayerEntity player, BlockPos blockPos) {
        if (player == null) return false;

        Vec3d eyePos = player.getEyePos();
        double distanceSquared = eyePos.squaredDistanceTo(blockPos.toCenterPos());

        boolean canReach = distanceSquared <= 6.0 * 6.0;

        System.out.println("DEBUG: Can rotate to block " + blockPos + ": " + canReach + " (distance: " + Math.sqrt(distanceSquared) + ")");

        return canReach;
    }

    public boolean isLookingAtBlock(ClientPlayerEntity player, BlockPos blockPos, float tolerance) {
        Vec3d eyePos = player.getEyePos();
        Vec3d blockCenter = Vec3d.ofCenter(blockPos);

        Vec3d directionToBlock = blockCenter.subtract(eyePos).normalize();

        Vec3d lookDirection = player.getRotationVec(1.0f);

        double dotProduct = lookDirection.dotProduct(directionToBlock);
        double angle = Math.acos(Math.max(-1.0, Math.min(1.0, dotProduct)));
        double angleDegrees = Math.toDegrees(angle);

        boolean isLooking = angleDegrees <= tolerance;

        System.out.println("DEBUG: Looking at block " + blockPos + ": " + isLooking + " (angle: " + angleDegrees + "°, tolerance: " + tolerance + "°)");
        System.out.println("DEBUG: Look direction: " + lookDirection + ", Direction to block: " + directionToBlock);

        return isLooking;
    }

    public void reset() {
        lastRotationSentAt = -1L;
        last100MsSpanAt = -1L;
        last100MsSpanEstimatedPackets = 0;
        reducePacketsUntil = -1L;

        currentRotation = null;
        targetRotation = null;
        previousRotation = null;

        isContinuousRotationActive = false;
        rotationTrajectory.clear();
        cycleStartTime = -1;
        cycleDuration = 0.0f;
        currentProgress = 0.0f;

        System.out.println("DEBUG: Rotation controller reset");
    }

    public RotationStats getStats() {
        return new RotationStats(
            lastRotationSentAt,
            last100MsSpanEstimatedPackets,
            reducePacketsUntil,
            currentRotation,
            targetRotation
        );
    }

    public boolean isContinuousRotationActive() {
        return isContinuousRotationActive;
    }

    public float getCurrentProgress() {
        return currentProgress;
    }

    public float getCycleDuration() {
        return cycleDuration;
    }

    public record NoteBlockTiming(BlockPos blockPos, double timeOffset) {}
    private record RotationPoint(float time, Angle angle, Angle controlPoint1, Angle controlPoint2) {
        public RotationPoint(float time, Angle angle) {
            this(time, angle, null, null);
        }
    }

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