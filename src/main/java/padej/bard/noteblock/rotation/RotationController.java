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

    // Continuous rotation fields
    private List<RotationPoint> rotationTrajectory = new ArrayList<>();
    private long cycleStartTime = -1;
    private float cycleDuration = 0.0f;
    private boolean isContinuousRotationActive = false;
    private float currentProgress = 0.0f; // 0.0 to 1.0 representing progress through the cycle

    private long lastRotationSentAt = -1L;
    private final long rotationCooldown = 50; // Reduced for smoother movement
    private long last100MsSpanAt = -1L;
    private int last100MsSpanEstimatedPackets = 0;
    private final int maxPacketsPer100Ms = 40; // Increased to allow for smoother rotation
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

    /**
     * Sets up a continuous rotation trajectory based on note timing
     * @param player The player entity
     * @param noteBlocks List of note blocks with their timing
     * @param tempo The tempo of the song to properly scale the timing
     */
    public void setupContinuousRotation(ClientPlayerEntity player, List<NoteBlockTiming> noteBlockTimings, float tempo) {
        if (player == null || noteBlockTimings.isEmpty()) {
            isContinuousRotationActive = false;
            rotationTrajectory.clear();
            return;
        }

        // Sort by timing to ensure proper order
        List<NoteBlockTiming> sortedTimings = new ArrayList<>(noteBlockTimings);
        sortedTimings.sort(Comparator.comparingDouble(NoteBlockTiming::timeOffset));

        rotationTrajectory.clear();
        Vec3d playerEyePos = player.getEyePos();

        // Calculate the total duration of the cycle
        double maxTime = sortedTimings.stream()
                .mapToDouble(NoteBlockTiming::timeOffset)
                .max()
                .orElse(0.0);

        // Find the first note time to use as offset
        double firstNoteTime = sortedTimings.stream()
                .mapToDouble(NoteBlockTiming::timeOffset)
                .min()
                .orElse(0.0);

        cycleDuration = (float) (maxTime - firstNoteTime);
        this.originalFirstNoteTime = (float) firstNoteTime;

        // Create rotation points for each note block, adjusting for the first note offset
        for (NoteBlockTiming timing : sortedTimings) {
            Vec3d blockCenter = Vec3d.ofCenter(timing.blockPos());
            Angle angle = Angle.lookAt(playerEyePos, blockCenter);
            float adjustedTime = (float) (timing.timeOffset() - firstNoteTime);
            rotationTrajectory.add(new RotationPoint(adjustedTime, angle));
        }

        isContinuousRotationActive = true;
        cycleStartTime = System.currentTimeMillis();
    }

    /**
     * Sets up a continuous rotation trajectory based on note timing (with default tempo handling)
     * @param player The player entity
     * @param noteBlocks List of note blocks with their timing
     */
    public void setupContinuousRotation(ClientPlayerEntity player, List<NoteBlockTiming> noteBlockTimings) {
        setupContinuousRotation(player, noteBlockTimings, 10.0f); // Default tempo
    }

    // Store the original first note time for synchronization
    private float originalFirstNoteTime = 0.0f;

    /**
     * Updates the continuous rotation based on absolute game time
     * @param absoluteGameTime The absolute time in seconds since the game started
     */
    public void updateContinuousRotation(float absoluteGameTime) {
        if (!isContinuousRotationActive || rotationTrajectory.isEmpty()) {
            return;
        }

        // Calculate the time relative to the first note in the cycle
        float timeRelativeToFirstNote = absoluteGameTime - originalFirstNoteTime;

        // Only update rotation if we're within the note timing range
        if (timeRelativeToFirstNote >= 0 && timeRelativeToFirstNote <= cycleDuration) {
            // Calculate progress based on the time relative to the first note
            if (cycleDuration > 0) {
                currentProgress = timeRelativeToFirstNote / cycleDuration;
            } else {
                currentProgress = 0.0f;
            }
        } else if (timeRelativeToFirstNote > cycleDuration) {
            // If we're past the last note, maintain the final rotation
            currentProgress = 1.0f;
        } else {
            // If we're before the first note, maintain the initial rotation
            currentProgress = 0.0f;
        }
    }

    /**
     * Updates the continuous rotation based on current time
     */
    public void updateContinuousRotation() {
        if (!isContinuousRotationActive || rotationTrajectory.isEmpty()) {
            return;
        }

        long currentTime = System.currentTimeMillis();
        float elapsedSeconds = (currentTime - cycleStartTime) / 1000.0f;

        // Calculate progress in the cycle (0.0 to 1.0)
        if (cycleDuration > 0) {
            currentProgress = (elapsedSeconds % cycleDuration) / cycleDuration;
        } else {
            currentProgress = 0.0f;
        }
    }

    /**
     * Updates the continuous rotation based on absolute game time with proper synchronization
     * @param absoluteGameTime The absolute time in seconds since the game started
     */
    public void updateContinuousRotationWithSync(float absoluteGameTime) {
        if (!isContinuousRotationActive || rotationTrajectory.isEmpty()) {
            return;
        }

        // Calculate the time relative to the first note in the cycle
        float timeRelativeToFirstNote = absoluteGameTime - originalFirstNoteTime;

        // Only update rotation if we're within the note timing range
        if (timeRelativeToFirstNote >= 0 && timeRelativeToFirstNote <= cycleDuration) {
            // Calculate progress based on the time relative to the first note
            if (cycleDuration > 0) {
                currentProgress = timeRelativeToFirstNote / cycleDuration;
            } else {
                currentProgress = 0.0f;
            }
        } else if (timeRelativeToFirstNote > cycleDuration) {
            // If we're past the last note, maintain the final rotation
            currentProgress = 1.0f;
        } else {
            // If we're before the first note, maintain the initial rotation
            currentProgress = 0.0f;
        }
    }

    /**
     * Updates the continuous rotation for cyclic gameplay (repeating the same song pattern)
     * @param absoluteGameTime The absolute time in seconds since the game started
     */
    public void updateContinuousRotationForCyclic(float absoluteGameTime) {
        if (!isContinuousRotationActive || rotationTrajectory.isEmpty()) {
            return;
        }

        // Calculate the time relative to the first note in the cycle
        float timeRelativeToFirstNote = absoluteGameTime - originalFirstNoteTime;

        // Handle cyclic behavior - if we're before the first note, don't start rotation yet
        if (timeRelativeToFirstNote < 0) {
            currentProgress = 0.0f; // Stay at initial position
            return;
        }

        // Calculate which cycle we're in and the position within that cycle
        if (cycleDuration > 0) {
            // Use modulo to handle repeating cycles, but only after the first cycle starts
            float cyclePosition = timeRelativeToFirstNote % (cycleDuration);

            // Calculate progress within the current cycle
            currentProgress = cyclePosition / cycleDuration;
        } else {
            currentProgress = 0.0f;
        }
    }

    /**
     * Updates the continuous rotation synchronized with actual gameplay timing
     * @param absoluteGameTime The absolute time in seconds since the game started
     * @param noteFallTime The time it takes for a note to fall from top to hit zone
     */
    public void updateContinuousRotationForGameplay(float absoluteGameTime, float noteFallTime) {
        if (!isContinuousRotationActive || rotationTrajectory.isEmpty()) {
            return;
        }

        // Adjust the game time to account for the time it takes for notes to fall
        // The rotation should be synchronized with when notes reach the hit zone, not when they appear
        float adjustedGameTime = absoluteGameTime - noteFallTime;

        // Calculate the time relative to the first note in the cycle
        float timeRelativeToFirstNote = adjustedGameTime - originalFirstNoteTime;

        // Handle cyclic behavior - if we're before the first note, don't start rotation yet
        if (timeRelativeToFirstNote < 0) {
            currentProgress = 0.0f; // Stay at initial position
            return;
        }

        // Calculate which cycle we're in and the position within that cycle
        if (cycleDuration > 0) {
            // Calculate which specific cycle we're in
            int currentCycle = (int) (timeRelativeToFirstNote / cycleDuration);

            // Calculate position within the current cycle
            float cyclePosition = timeRelativeToFirstNote - (currentCycle * cycleDuration);

            // Calculate progress within the current cycle (0.0 to 1.0)
            currentProgress = Math.max(0.0f, Math.min(1.0f, cyclePosition / cycleDuration));
        } else {
            currentProgress = 0.0f;
        }
    }

    /**
     * Gets the interpolated angle based on current progress through the trajectory
     */
    private Angle getInterpolatedAngle() {
        if (rotationTrajectory.isEmpty()) {
            return null;
        }

        // Calculate the absolute time in the cycle
        float absoluteTime = currentProgress * cycleDuration;

        // Find the two points to interpolate between
        RotationPoint before = null;
        RotationPoint after = null;

        for (int i = 0; i < rotationTrajectory.size(); i++) {
            RotationPoint point = rotationTrajectory.get(i);
            if (point.time() <= absoluteTime) {
                before = point;
            } else {
                after = point;
                break;
            }
        }

        // If we're past the last point, use the last point
        if (before == null) {
            return rotationTrajectory.get(0).angle();
        }

        if (after == null) {
            return before.angle();
        }

        // Interpolate between the two points
        float timeDiff = after.time() - before.time();
        if (timeDiff <= 0) {
            return before.angle();
        }

        float factor = Math.min(1.0f, Math.max(0.0f, (absoluteTime - before.time()) / timeDiff));

        Angle beforeAngle = before.angle();
        Angle afterAngle = after.angle();

        // Interpolate yaw and pitch separately
        float interpolatedYaw = interpolateAngle(beforeAngle.getYaw(), afterAngle.getYaw(), factor);
        float interpolatedPitch = interpolateAngle(beforeAngle.getPitch(), afterAngle.getPitch(), factor);

        return new Angle(interpolatedYaw, interpolatedPitch);
    }

    /**
     * Interpolates between two angles, handling angle wrapping for yaw
     */
    private float interpolateAngle(float start, float end, float factor) {
        // Handle yaw wrapping (angles can go beyond 360 or below 0)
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
                true,
                    false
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

    // Records for trajectory management
    public record NoteBlockTiming(BlockPos blockPos, double timeOffset) {}
    private record RotationPoint(float time, Angle angle) {}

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