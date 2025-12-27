package padej.bard.game;

/**
 * Визуальная линия, показывающая момент зацикливания песни
 */
public class LoopLine {
    private float currentY;
    private final float speed;
    private final long spawnTime;
    private final int loopNumber;
    private boolean shouldRemove = false;
    
    public LoopLine(long spawnTime, float speed, int loopNumber) {
        this.spawnTime = spawnTime;
        this.speed = speed;
        this.loopNumber = loopNumber;
        this.currentY = -10; // Начинаем выше экрана
    }
    
    public void update(float deltaTime, long currentTime) {
        if (shouldRemove) return;
        
        // Прямое вычисление позиции без интерполяции для плавного движения
        float timeElapsed = (currentTime - spawnTime) / 1000.0f;
        currentY = -10 + timeElapsed * speed;
        
        // Проверяем, не ушла ли линия за нижний край экрана
        if (currentY > 600) {
            shouldRemove = true;
        }
    }
    
    public float getCurrentY() { return currentY; }
    public int getLoopNumber() { return loopNumber; }
    public boolean shouldRemove() { return shouldRemove; }
    
    /**
     * ИСПРАВЛЕНО: Получает цвет линии - тонкий серый для незаметности
     */
    public int getColor() {
        // Используем тонкий серый цвет, чтобы не бросался в глаза
        return 0xFF808080; // Серый цвет
    }
    
    /**
     * ИСПРАВЛЕНО: Получает прозрачность линии - более тонкая и незаметная
     */
    public float getAlpha() {
        float baseAlpha;
        
        if (currentY < 50) {
            // Появляется сверху
            baseAlpha = Math.max(0.0f, (currentY + 10) / 60.0f);
        } else if (currentY > 500) {
            // Исчезает снизу
            baseAlpha = Math.max(0.0f, (600 - currentY) / 100.0f);
        } else {
            // Полная видимость в середине
            baseAlpha = 1.0f;
        }
        
        // Делаем линии тонкими и незаметными (30% прозрачности)
        return baseAlpha * 0.3f;
    }
}