package padej.bard.noteblock.util;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.NoteBlock;
import net.minecraft.block.enums.NoteBlockInstrument;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import padej.bard.util.BardLogger;

public class NoteBlockUtils {
    
    private static long last100MsSpanAt = -1L;
    private static int last100MsSpanEstimatedPackets = 0;
    private static final int last100MsReducePacketsAfter = 30;
    private static final int last100MsStopPacketsAfter = 45;
    private static long reducePacketsUntil = -1L;
    private static long stopPacketsUntil = -1L;
    private static long lastSwingSentAt = -1L;
    
    public static NoteBlockInstrument getInstrumentFromBlock(BlockState state) {
        if (state.getBlock() != Blocks.NOTE_BLOCK) {
            return null;
        }

        return state.get(NoteBlock.INSTRUMENT);
    }
    
    public static int convertNBSKeyToNoteBlock(int nbsKey) {
        int noteBlockNote = (nbsKey - 33) % 25;

        if (noteBlockNote < 0) {
            noteBlockNote += 25;
        }
        
        return noteBlockNote;
    }
    
    public static boolean isInstrumentMatch(NoteBlockInstrument blockInstrument, int nbsInstrument) {
        if (blockInstrument == null) return false;

        return switch (nbsInstrument) {
            case 0 -> blockInstrument == NoteBlockInstrument.HARP;
            case 1 -> blockInstrument == NoteBlockInstrument.BASS;
            case 2 -> blockInstrument == NoteBlockInstrument.BASEDRUM;
            case 3 -> blockInstrument == NoteBlockInstrument.SNARE;
            case 4 -> blockInstrument == NoteBlockInstrument.HAT;
            case 5 -> blockInstrument == NoteBlockInstrument.GUITAR;
            case 6 -> blockInstrument == NoteBlockInstrument.FLUTE;
            case 7 -> blockInstrument == NoteBlockInstrument.BELL;
            case 8 -> blockInstrument == NoteBlockInstrument.CHIME;
            case 9 -> blockInstrument == NoteBlockInstrument.XYLOPHONE;
            case 10 -> blockInstrument == NoteBlockInstrument.IRON_XYLOPHONE;
            case 11 -> blockInstrument == NoteBlockInstrument.COW_BELL;
            case 12 -> blockInstrument == NoteBlockInstrument.DIDGERIDOO;
            case 13 -> blockInstrument == NoteBlockInstrument.BIT;
            case 14 -> blockInstrument == NoteBlockInstrument.BANJO;
            case 15 -> blockInstrument == NoteBlockInstrument.PLING;
            default -> false;
        };
    }
    
    public static void clickNoteBlockImproved(MinecraftClient client, BlockPos pos) {
        if (client.player == null || client.player.networkHandler == null) return;
        
        long now = System.currentTimeMillis();

        updatePacketCounters(now);

        if (stopPacketsUntil != -1L && stopPacketsUntil > now) {
            return;
        }
        
        if (last100MsSpanEstimatedPackets >= last100MsStopPacketsAfter) {
            stopPacketsUntil = Math.max(stopPacketsUntil, now + 250);
            reducePacketsUntil = Math.max(reducePacketsUntil, now + 10000);
            return;
        }

        client.player.networkHandler.sendPacket(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos, Direction.UP, 0));
        last100MsSpanEstimatedPackets++;
        
        if (last100MsSpanEstimatedPackets < last100MsReducePacketsAfter && 
            (reducePacketsUntil == -1L || reducePacketsUntil < now)) {
            client.player.networkHandler.sendPacket(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.ABORT_DESTROY_BLOCK, pos, Direction.UP, 0));
            last100MsSpanEstimatedPackets++;
        } else if (last100MsSpanEstimatedPackets >= last100MsReducePacketsAfter) {
            reducePacketsUntil = Math.max(reducePacketsUntil, now + 500);
        }

        if ((lastSwingSentAt == -1L || now - lastSwingSentAt >= 50) &&
            last100MsSpanEstimatedPackets < last100MsReducePacketsAfter && 
            (reducePacketsUntil == -1L || reducePacketsUntil < now)) {
            client.executeSync(() -> client.player.swingHand(Hand.MAIN_HAND));
            lastSwingSentAt = now;
            last100MsSpanEstimatedPackets++;
        } else if (last100MsSpanEstimatedPackets >= last100MsReducePacketsAfter) {
            reducePacketsUntil = Math.max(reducePacketsUntil, now + 500);
        }
    }
    
    private static void updatePacketCounters(long now) {
        if (last100MsSpanAt == -1L || now - last100MsSpanAt >= 100) {
            last100MsSpanAt = now;
            last100MsSpanEstimatedPackets = 0;
        }
    }
    
    public static boolean canInteractWith(ClientPlayerEntity player, BlockPos blockPos, double maxDistance) {
        Vec3d playerPos = player.getPos();
        Vec3d blockCenter = Vec3d.ofCenter(blockPos);
        double distance = playerPos.distanceTo(blockCenter);
        return distance <= maxDistance;
    }
}