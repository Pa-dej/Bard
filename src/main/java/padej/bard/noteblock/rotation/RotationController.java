package padej.bard.noteblock.rotation;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public class RotationController {
    private final SnapRotationMode snapMode;
    
    private Angle currentRotation;
    private Angle targetRotation;
    private Angle previousRotation;
    
    private long lastRotationSentAt = -1L;
    private final long rotationCooldown = 50;
    private long last100MsSpanAt = -1L;
    private int last100MsSpanEstimatedPackets = 0;
    private final int maxPacketsPer100Ms = 30;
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
        return currentRotation != null ? currentRotation.getYaw() : originalYaw;
    }
    
    public float getCurrentPitch(float originalPitch) {
        return currentRotation != null ? currentRotation.getPitch() : originalPitch;
    }
    
    public boolean isRotationActive() {
        return currentRotation != null && targetRotation != null;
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