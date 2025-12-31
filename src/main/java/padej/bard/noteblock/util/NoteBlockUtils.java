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

import java.lang.reflect.Method;

public class NoteBlockUtils {
    
    private static long last100MsSpanAt = -1L;
    private static int last100MsSpanEstimatedPackets = 0;
    private static final int last100MsReducePacketsAfter = 30;
    private static final int last100MsStopPacketsAfter = 45;
    private static long reducePacketsUntil = -1L;
    private static long stopPacketsUntil = -1L;
    private static long lastSwingSentAt = -1L;

    // Кэшированный метод для получения sequence ID через рефлексию
    private static Method getPendingUpdateManagerMethod = null;
    private static Method getSequenceMethod = null;
    private static boolean reflectionFailed = false;
    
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
        if (client.player == null || client.interactionManager == null || client.world == null) return;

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

        Direction facing = Direction.UP;

        // ВАЖНО: Сначала отправляем swingHand, потом attackBlock
        // Это правильный порядок для античита Grim
        client.player.swingHand(Hand.MAIN_HAND);

        // attackBlock отправляет START_DESTROY_BLOCK с правильным sequence ID
        boolean success = client.interactionManager.attackBlock(pos, facing);

        if (success) {
            last100MsSpanEstimatedPackets++;
        }
    }
    
    /**
     * Получает и инкрементирует sequence ID для синхронизации пакетов с сервером.
     * Использует рефлексию для доступа к PendingUpdateManager.incrementSequence().
     * Если рефлексия не работает, возвращает 0 (клиент управляет sequence автоматически).
     */
    private static int getAndIncrementSequenceId(ClientWorld world) {
        if (world == null) {
            return 0;
        }

        // Если рефлексия уже не сработала, используем 0
        if (reflectionFailed) {
            return 0;
        }

        try {
            // Инициализируем методы рефлексии при первом вызове
            if (getPendingUpdateManagerMethod == null) {
                getPendingUpdateManagerMethod = ClientWorld.class.getDeclaredMethod("getPendingUpdateManager");
                getPendingUpdateManagerMethod.setAccessible(true);
            }

            Object pendingUpdateManager = getPendingUpdateManagerMethod.invoke(world);

            if (getSequenceMethod == null && pendingUpdateManager != null) {
                // Ищем метод incrementSequence() вместо getSequence()
                try {
                    getSequenceMethod = pendingUpdateManager.getClass().getDeclaredMethod("incrementSequence");
                } catch (NoSuchMethodException e) {
                    // Если incrementSequence не найден, пробуем getSequence
                    getSequenceMethod = pendingUpdateManager.getClass().getDeclaredMethod("getSequence");
                }
                getSequenceMethod.setAccessible(true);
            }

            if (getSequenceMethod != null) {
                Object result = getSequenceMethod.invoke(pendingUpdateManager);
                if (result instanceof Integer) {
                    return (Integer) result;
                }
            }
        } catch (Exception e) {
            // Если рефлексия не сработала, помечаем это и используем 0
            reflectionFailed = true;
            BardLogger.debug("Failed to get sequence ID via reflection, using 0: " + e.getMessage());
        }

        return 0;
    }

    /**
     * Вычисляет правильное направление взгляда на блок на основе позиции игрока.
     * Это важно для античита - нужно указывать реальное направление, с которого игрок смотрит на блок.
     */
    private static Direction calculateFacingDirection(ClientPlayerEntity player, BlockPos pos) {
        Vec3d eyePos = player.getEyePos();
        Vec3d blockCenter = Vec3d.ofCenter(pos);
        Vec3d direction = blockCenter.subtract(eyePos).normalize();

        // Определяем, с какой стороны игрок смотрит на блок
        double absX = Math.abs(direction.x);
        double absY = Math.abs(direction.y);
        double absZ = Math.abs(direction.z);

        // Находим максимальную компоненту направления
        if (absY > absX && absY > absZ) {
            return direction.y > 0 ? Direction.UP : Direction.DOWN;
        } else if (absX > absZ) {
            return direction.x > 0 ? Direction.EAST : Direction.WEST;
        } else {
            return direction.z > 0 ? Direction.SOUTH : Direction.NORTH;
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