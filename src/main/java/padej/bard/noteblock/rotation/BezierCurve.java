package padej.bard.noteblock.rotation;

import net.minecraft.util.math.MathHelper;

/**
 * Кубическая кривая Безье для плавной интерполяции между двумя углами.
 *
 * Формула: B(t) = (1-t)³·P₀ + 3(1-t)²·t·P₁ + 3(1-t)·t²·P₂ + t³·P₃
 * где t ∈ [0, 1]
 */
public class BezierCurve {

    /**
     * Вычисляет точку на кубической кривой Безье для заданного параметра t.
     *
     * @param t параметр от 0 до 1 (0 = начало, 1 = конец)
     * @param p0 начальная точка
     * @param p1 первая контрольная точка
     * @param p2 вторая контрольная точка
     * @param p3 конечная точка
     * @return интерполированное значение
     */
    public static float cubicBezier(float t, float p0, float p1, float p2, float p3) {
        float oneMinusT = 1.0f - t;
        float oneMinusT2 = oneMinusT * oneMinusT;
        float oneMinusT3 = oneMinusT2 * oneMinusT;
        float t2 = t * t;
        float t3 = t2 * t;

        // B(t) = (1-t)³·P₀ + 3(1-t)²·t·P₁ + 3(1-t)·t²·P₂ + t³·P₃
        return oneMinusT3 * p0 +
               3.0f * oneMinusT2 * t * p1 +
               3.0f * oneMinusT * t2 * p2 +
               t3 * p3;
    }

    /**
     * Вычисляет точку на кубической кривой Безье для углов (с учетом цикличности).
     *
     * @param t параметр от 0 до 1
     * @param angle0 начальный угол
     * @param angle1 первая контрольная точка (угол)
     * @param angle2 вторая контрольная точка (угол)
     * @param angle3 конечный угол
     * @return интерполированный угол
     */
    public static float cubicBezierAngle(float t, float angle0, float angle1, float angle2, float angle3) {
        // Нормализуем контрольные точки относительно начального угла
        float normalizedAngle1 = normalizeAngleDelta(angle0, angle1);
        float normalizedAngle2 = normalizeAngleDelta(angle0, angle2);
        float normalizedAngle3 = normalizeAngleDelta(angle0, angle3);

        // Вычисляем кривую Безье
        float result = cubicBezier(t, 0, normalizedAngle1, normalizedAngle2, normalizedAngle3);

        // Возвращаем результат относительно начального угла с нормализацией
        return MathHelper.wrapDegrees(angle0 + result);
    }

    /**
     * Нормализует разницу между двумя углами с учетом цикличности (360°).
     *
     * @param from базовый угол
     * @param to целевой угол
     * @return нормализованная разница
     */
    private static float normalizeAngleDelta(float from, float to) {
        return MathHelper.wrapDegrees(to - from);
    }

    /**
     * Интерполирует между двумя углами используя кубическую кривую Безье.
     *
     * @param t параметр от 0 до 1
     * @param startAngle начальный угол
     * @param endAngle конечный угол
     * @param controlPoint1 первая контрольная точка
     * @param controlPoint2 вторая контрольная точка
     * @return интерполированный угол
     */
    public static Angle interpolateAngle(float t, Angle startAngle, Angle endAngle,
                                         Angle controlPoint1, Angle controlPoint2) {
        float yaw = cubicBezierAngle(
            t,
            startAngle.getYaw(),
            controlPoint1.getYaw(),
            controlPoint2.getYaw(),
            endAngle.getYaw()
        );

        float pitch = cubicBezierAngle(
            t,
            startAngle.getPitch(),
            controlPoint1.getPitch(),
            controlPoint2.getPitch(),
            endAngle.getPitch()
        );

        return new Angle(yaw, pitch);
    }

    /**
     * Генерирует контрольные точки для плавного перехода между двумя углами.
     * Контрольные точки располагаются на 1/3 и 2/3 пути с небольшим смещением
     * для создания естественной кривизны.
     *
     * @param start начальный угол
     * @param end конечный угол
     * @param curvature степень кривизны (0.0 = прямая линия, 1.0 = максимальная кривизна)
     * @return массив из двух контрольных точек [cp1, cp2]
     */
    public static Angle[] generateControlPoints(Angle start, Angle end, float curvature) {
        // Вычисляем направление движения
        float yawDelta = MathHelper.wrapDegrees(end.getYaw() - start.getYaw());
        float pitchDelta = end.getPitch() - start.getPitch();

        // Создаем перпендикулярное смещение для кривизны
        // Для yaw смещаем pitch, для pitch смещаем yaw
        float curvatureOffset = curvature * 15.0f; // максимум 15 градусов отклонения

        // Первая контрольная точка на 1/3 пути + смещение
        Angle cp1 = new Angle(
            start.getYaw() + yawDelta * 0.33f + curvatureOffset,
            start.getPitch() + pitchDelta * 0.33f - curvatureOffset * 0.5f
        );

        // Вторая контрольная точка на 2/3 пути + смещение в обратную сторону
        Angle cp2 = new Angle(
            start.getYaw() + yawDelta * 0.67f - curvatureOffset * 0.5f,
            start.getPitch() + pitchDelta * 0.67f + curvatureOffset * 0.3f
        );

        return new Angle[] { cp1, cp2 };
    }

    /**
     * Генерирует контрольные точки с учетом скорости движения между точками.
     * Более быстрое движение создает более прямую траекторию.
     *
     * @param start начальный угол
     * @param end конечный угол
     * @param timeDelta время между точками
     * @param avgTimeDelta среднее время между всеми точками
     * @return массив из двух контрольных точек [cp1, cp2]
     */
    public static Angle[] generateAdaptiveControlPoints(Angle start, Angle end,
                                                        float timeDelta, float avgTimeDelta) {
        // Быстрые переходы = меньше кривизны (более прямая линия)
        // Медленные переходы = больше кривизны (более плавная дуга)
        float speedRatio = timeDelta / Math.max(avgTimeDelta, 0.001f);
        float curvature = Math.min(1.0f, 1.0f / Math.max(speedRatio, 0.5f)) * 0.5f;

        return generateControlPoints(start, end, curvature);
    }
}
