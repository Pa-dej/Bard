package padej.bard.noteblock.rotation;

import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public class Angle {
    private float yaw;
    private float pitch;
    
    public Angle(float yaw, float pitch) {
        this.yaw = MathHelper.wrapDegrees(yaw);
        this.pitch = MathHelper.clamp(pitch, -90.0f, 90.0f);
    }
    
    public float getYaw() {
        return yaw;
    }
    
    public float getPitch() {
        return pitch;
    }
    
    public void setYaw(float yaw) {
        this.yaw = MathHelper.wrapDegrees(yaw);
    }
    
    public void setPitch(float pitch) {
        this.pitch = MathHelper.clamp(pitch, -90.0f, 90.0f);
    }
    
    public Vec3d toVector() {
        float yawRad = (float) Math.toRadians(yaw);
        float pitchRad = (float) Math.toRadians(pitch);
        
        float cosYaw = MathHelper.cos(yawRad);
        float sinYaw = MathHelper.sin(yawRad);
        float cosPitch = MathHelper.cos(-pitchRad);
        float sinPitch = MathHelper.sin(-pitchRad);
        
        return new Vec3d(sinYaw * cosPitch, sinPitch, cosYaw * cosPitch);
    }
    
    public Angle adjustSensitivity(Angle previousAngle) {
        if (previousAngle == null) return this;
        
        double gcd = computeGcd();
        float adjustedYaw = adjustAxis(yaw, previousAngle.yaw, gcd);
        float adjustedPitch = adjustAxis(pitch, previousAngle.pitch, gcd);
        
        return new Angle(adjustedYaw, MathHelper.clamp(adjustedPitch, -90f, 90f));
    }
    
    private double computeGcd() {
        return 0.5;
    }
    
    private float adjustAxis(float axisValue, float previousValue, double gcd) {
        float delta = axisValue - previousValue;
        return previousValue + Math.round(delta / gcd) * (float) gcd;
    }
    
    public static Angle calculateDelta(Angle current, Angle target) {
        float yawDelta = MathHelper.wrapDegrees(target.yaw - current.yaw);
        float pitchDelta = target.pitch - current.pitch;
        return new Angle(yawDelta, pitchDelta);
    }
    
    public static Angle lerp(Angle from, Angle to, float factor) {
        float yaw = MathHelper.lerp(factor, from.yaw, to.yaw);
        float pitch = MathHelper.lerp(factor, from.pitch, to.pitch);
        return new Angle(yaw, pitch);
    }
    
    public static Angle lookAt(Vec3d from, Vec3d to) {
        Vec3d direction = to.subtract(from).normalize();
        
        float yaw = (float) (Math.atan2(direction.z, direction.x) * 180.0 / Math.PI) - 90.0f;
        float pitch = (float) (-Math.asin(direction.y) * 180.0 / Math.PI);
        
        return new Angle(yaw, pitch);
    }
    
    @Override
    public String toString() {
        return String.format("Angle[yaw=%.2f, pitch=%.2f]", yaw, pitch);
    }
    
    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        Angle angle = (Angle) obj;
        return Float.compare(angle.yaw, yaw) == 0 && Float.compare(angle.pitch, pitch) == 0;
    }
    
    @Override
    public int hashCode() {
        return Float.hashCode(yaw) * 31 + Float.hashCode(pitch);
    }
}