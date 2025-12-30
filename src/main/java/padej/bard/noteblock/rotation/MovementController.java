package padej.bard.noteblock.rotation;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.GameOptions;
import net.minecraft.util.math.Vec3d;

import java.util.Random;

public class MovementController {
    private Vec3d originPosition;
    private boolean isActive = false;

    // Отслеживание "долгов" по направлениям (в тиках)
    private int forwardDebt = 0;  // Положительное = нужно идти назад, отрицательное = нужно идти вперед
    private int rightDebt = 0;    // Положительное = нужно идти влево, отрицательное = нужно идти вправо

    // Текущее движение
    private MovementDirection currentDirection = MovementDirection.NONE;
    private int ticksRemaining = 0;
    private int ticksExecuted = 0;

    // Пауза между движениями
    private int pauseTicksRemaining = 0;

    // Параметры движения
    private final Random random = new Random();
    private final int minMoveTicks = 3;
    private final int maxMoveTicks = 6;
    private final int minPauseTicks = 40;  // Минимальная пауза между движениями (2 секунды)
    private final int maxPauseTicks = 80;  // Максимальная пауза между движениями (4 секунды)
    private final int maxTotalDebt = 20; // Максимальный суммарный долг по одному направлению

    // Callback для пересчета аима после движения
    private Runnable onMovementFinished;

    private GameOptions options;

    public MovementController() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null) {
            this.options = client.options;
        }
    }

    public void start(net.minecraft.client.network.ClientPlayerEntity player) {
        if (player == null) return;

        this.originPosition = player.getPos();
        this.isActive = true;
        this.forwardDebt = 0;
        this.rightDebt = 0;
        this.currentDirection = MovementDirection.NONE;
        this.ticksRemaining = 0;
        this.ticksExecuted = 0;
        this.pauseTicksRemaining = 0;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null) {
            this.options = client.options;
        }

        System.out.println("DEBUG: MovementController started at position: " + originPosition);
    }

    public void setOnMovementFinished(Runnable callback) {
        this.onMovementFinished = callback;
    }

    public void stop() {
        releaseAllKeys();
        this.isActive = false;
        this.originPosition = null;
        this.forwardDebt = 0;
        this.rightDebt = 0;
        this.currentDirection = MovementDirection.NONE;
        this.ticksRemaining = 0;

        System.out.println("DEBUG: MovementController stopped");
    }

    public void update(net.minecraft.client.network.ClientPlayerEntity player) {
        if (!isActive || player == null || options == null) return;

        // Если есть пауза - ждем
        if (pauseTicksRemaining > 0) {
            pauseTicksRemaining--;
            return;
        }

        // Если есть текущее движение - продолжаем его
        if (ticksRemaining > 0) {
            ticksRemaining--;
            ticksExecuted++;

            if (ticksRemaining == 0) {
                // Движение закончилось - отпускаем клавиши и обновляем долг
                releaseAllKeys();
                updateDebt(currentDirection, ticksExecuted);
                currentDirection = MovementDirection.NONE;
                ticksExecuted = 0;

                // Устанавливаем паузу перед следующим движением
                pauseTicksRemaining = minPauseTicks + random.nextInt(maxPauseTicks - minPauseTicks + 1);

                System.out.println("DEBUG: Movement finished. Debts - Forward: " + forwardDebt + ", Right: " + rightDebt + ". Pause: " + pauseTicksRemaining + " ticks");

                // Вызываем callback для пересчета аима
                if (onMovementFinished != null) {
                    onMovementFinished.run();
                }
            }
        } else {
            // Выбираем новое направление
            selectNewDirection();
        }
    }

    private void selectNewDirection() {
        // Проверяем, не превышен ли максимальный долг
        if (Math.abs(forwardDebt) > maxTotalDebt || Math.abs(rightDebt) > maxTotalDebt) {
            // Приоритетно компенсируем долг
            selectCompensationDirection();
        } else {
            // С вероятностью 50% выбираем случайное направление, иначе компенсируем долг
            if (random.nextBoolean() && (forwardDebt != 0 || rightDebt != 0)) {
                selectCompensationDirection();
            } else {
                selectRandomDirection();
            }
        }
    }

    private void selectCompensationDirection() {
        // Выбираем направление с наибольшим долгом
        boolean compensateForward = Math.abs(forwardDebt) >= Math.abs(rightDebt);

        if (compensateForward) {
            if (forwardDebt > 0) {
                // Нужно идти назад
                startMovement(MovementDirection.BACKWARD, Math.min(forwardDebt, maxMoveTicks));
            } else if (forwardDebt < 0) {
                // Нужно идти вперед
                startMovement(MovementDirection.FORWARD, Math.min(-forwardDebt, maxMoveTicks));
            }
        } else {
            if (rightDebt > 0) {
                // Нужно идти влево
                startMovement(MovementDirection.LEFT, Math.min(rightDebt, maxMoveTicks));
            } else if (rightDebt < 0) {
                // Нужно идти вправо
                startMovement(MovementDirection.RIGHT, Math.min(-rightDebt, maxMoveTicks));
            }
        }

        System.out.println("DEBUG: Compensating debt - " + currentDirection);
    }

    private void selectRandomDirection() {
        // Выбираем случайное направление с весами:
        // LEFT и RIGHT в 8 раз чаще, чем FORWARD и BACKWARD
        MovementDirection[] weightedDirections = {
            // FORWARD x1
            MovementDirection.FORWARD,
            // BACKWARD x1
            MovementDirection.BACKWARD,
            // LEFT x8
            MovementDirection.LEFT,
            MovementDirection.LEFT,
            MovementDirection.LEFT,
            MovementDirection.LEFT,
            MovementDirection.LEFT,
            MovementDirection.LEFT,
            MovementDirection.LEFT,
            MovementDirection.LEFT,
            // RIGHT x8
            MovementDirection.RIGHT,
            MovementDirection.RIGHT,
            MovementDirection.RIGHT,
            MovementDirection.RIGHT,
            MovementDirection.RIGHT,
            MovementDirection.RIGHT,
            MovementDirection.RIGHT,
            MovementDirection.RIGHT
        };

        MovementDirection direction = weightedDirections[random.nextInt(weightedDirections.length)];
        int ticks = minMoveTicks + random.nextInt(maxMoveTicks - minMoveTicks + 1);

        startMovement(direction, ticks);

        System.out.println("DEBUG: Random movement - " + direction + " for " + ticks + " ticks");
    }

    private void startMovement(MovementDirection direction, int ticks) {
        if (options == null) return;

        this.currentDirection = direction;
        this.ticksRemaining = ticks;
        this.ticksExecuted = 0;

        // Нажимаем соответствующую клавишу
        switch (direction) {
            case FORWARD:
                options.forwardKey.setPressed(true);
                break;
            case BACKWARD:
                options.backKey.setPressed(true);
                break;
            case LEFT:
                options.leftKey.setPressed(true);
                break;
            case RIGHT:
                options.rightKey.setPressed(true);
                break;
        }
    }

    private void releaseAllKeys() {
        if (options == null) return;

        options.forwardKey.setPressed(false);
        options.backKey.setPressed(false);
        options.leftKey.setPressed(false);
        options.rightKey.setPressed(false);
    }

    private void updateDebt(MovementDirection direction, int ticks) {
        switch (direction) {
            case FORWARD:
                forwardDebt += ticks;  // Теперь нужно идти назад
                break;
            case BACKWARD:
                forwardDebt -= ticks;  // Компенсировали долг вперед
                break;
            case LEFT:
                rightDebt -= ticks;    // Компенсировали долг вправо
                break;
            case RIGHT:
                rightDebt += ticks;    // Теперь нужно идти влево
                break;
        }
    }

    public boolean isActive() {
        return isActive;
    }

    public Vec3d getOriginPosition() {
        return originPosition;
    }

    public MovementStats getStats() {
        return new MovementStats(
            isActive,
            originPosition,
            forwardDebt,
            rightDebt,
            currentDirection,
            ticksRemaining
        );
    }

    private enum MovementDirection {
        NONE,
        FORWARD,
        BACKWARD,
        LEFT,
        RIGHT
    }

    public static class MovementStats {
        private final boolean isActive;
        private final Vec3d originPosition;
        private final int forwardDebt;
        private final int rightDebt;
        private final MovementDirection currentDirection;
        private final int ticksRemaining;

        public MovementStats(boolean isActive, Vec3d originPosition, int forwardDebt, int rightDebt,
                           MovementDirection currentDirection, int ticksRemaining) {
            this.isActive = isActive;
            this.originPosition = originPosition;
            this.forwardDebt = forwardDebt;
            this.rightDebt = rightDebt;
            this.currentDirection = currentDirection;
            this.ticksRemaining = ticksRemaining;
        }

        public boolean isActive() { return isActive; }
        public Vec3d getOriginPosition() { return originPosition; }
        public int getForwardDebt() { return forwardDebt; }
        public int getRightDebt() { return rightDebt; }

        @Override
        public String toString() {
            return String.format("MovementStats[active=%s, debts=(F:%d,R:%d), moving=%s(%d)]",
                isActive, forwardDebt, rightDebt, currentDirection, ticksRemaining);
        }
    }
}
