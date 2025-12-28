package padej.bard.nbs;

import net.minecraft.client.MinecraftClient;
import padej.bard.game.NBSNotePattern;
import padej.bard.game.Note;
import padej.bard.game.NotePattern;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class NBSSongManager {
    private static final String SONGS_FOLDER = "bard_songs";
    private static final Map<String, NBSSong> loadedSongs = new HashMap<>();
    private static final Map<String, List<NotePattern>> songPatterns = new HashMap<>();
    private static final Map<String, Long> fileTimestamps = new HashMap<>(); // Для отслеживания изменений файлов
    
    /**
     * Получает папку с песнями в директории Minecraft
     */
    public static File getSongsFolder() {
        MinecraftClient client = MinecraftClient.getInstance();
        File gameDir = client.runDirectory;
        File songsFolder = new File(gameDir, SONGS_FOLDER);
        
        // Создаем папку если её нет
        if (!songsFolder.exists()) {
            songsFolder.mkdirs();
        }
        
        return songsFolder;
    }
    
    /**
     * Загружает песню по имени файла
     */
    public static NBSSong loadSong(String songName) throws IOException {
        // Ищем файл
        File songsFolder = getSongsFolder();
        File songFile = new File(songsFolder, songName + ".nbs");
        
        if (!songFile.exists()) {
            throw new IOException("Файл песни не найден: " + songFile.getAbsolutePath());
        }
        
        long currentTimestamp = songFile.lastModified();
        String cacheKey = songName;
        
        // Проверяем кэш и время изменения файла
        if (loadedSongs.containsKey(cacheKey)) {
            Long cachedTimestamp = fileTimestamps.get(cacheKey);
            if (cachedTimestamp != null && cachedTimestamp == currentTimestamp) {
                // Файл не изменился, возвращаем из кэша
                return loadedSongs.get(cacheKey);
            } else {
                // Файл изменился, очищаем связанный кэш
                invalidateSongCache(songName);
            }
        }
        
        // Парсим файл
        NBSSong song = NBSParser.parse(songFile);
        
        // Кэшируем с временной меткой
        loadedSongs.put(cacheKey, song);
        fileTimestamps.put(cacheKey, currentTimestamp);
        
        return song;
    }
    
    /**
     * Очищает кэш для конкретной песни
     */
    private static void invalidateSongCache(String songName) {
        loadedSongs.remove(songName);
        fileTimestamps.remove(songName);
        
        // Очищаем все связанные паттерны
        songPatterns.entrySet().removeIf(entry -> entry.getKey().startsWith(songName + "_nbs"));
    }
    
    /**
     * Получает NBS паттерны для песни
     */
    public static List<NBSNotePattern> getNBSSongPatterns(String songName) throws IOException {
        return getNBSSongPatterns(songName, 4); // По умолчанию 4 дорожки
    }
    
    /**
     * Получает NBS паттерны для песни с указанным количеством дорожек
     */
    public static List<NBSNotePattern> getNBSSongPatterns(String songName, int laneCount) throws IOException {
        // Проверяем кэш паттернов
        String cacheKey = songName + "_nbs_" + laneCount;
        if (songPatterns.containsKey(cacheKey)) {
            // Конвертируем обычные паттерны в NBS паттерны (это не идеально, но работает)
            return convertToNBSPatterns(songPatterns.get(cacheKey));
        }
        
        // Загружаем песню
        NBSSong song = loadSong(songName);
        
        // ИСПРАВЛЕНО: Создаем один большой паттерн, сохраняющий точный порядок нот из NBS
        List<NBSNotePattern> nbsPatterns = new ArrayList<>();
        
        // Создаем единый паттерн со всеми нотами в правильном порядке
        NBSNotePattern singlePattern = createOrderedNBSPattern(song, laneCount);
        nbsPatterns.add(singlePattern);
        return nbsPatterns;
    }
    
    /**
     * ИСПРАВЛЕНО: Создает единый NBS паттерн с умным распределением нот по дорожкам
     * ВАЖНО: Плотность нот всегда рассчитывается по оригинальному темпу NBS
     */
    private static NBSNotePattern createOrderedNBSPattern(NBSSong song, int laneCount) {
        String patternName = song.header().songName() + " (Complete)";
        NBSNotePattern pattern = new NBSNotePattern(patternName, song.header().tempo());
        
        // ИСПРАВЛЕНО: ВСЕГДА используем оригинальный темп NBS для расчета плотности нот
        float originalTempo = song.header().tempo();
        
        // НОВОЕ: Система умного распределения нот по дорожкам
        SmartLaneDistributor distributor = new SmartLaneDistributor(laneCount);
        
        // ВАЖНО: Сохраняем точный порядок нот из NBS файла
        // Ноты в NBS уже отсортированы по тикам, не нарушаем этот порядок!
        for (NBSNote nbsNote : song.notes()) {
            // ИСПРАВЛЕНО: Конвертируем тик в секунды ВСЕГДА по оригинальному темпу
            // Это сохраняет оригинальную плотность нот независимо от темпа практики
            float exactTimeOffset = nbsNote.tick() / originalTempo;
            
            // НОВОЕ: Умное распределение по дорожкам с учетом конфликтов
            Note.NoteType gameNoteType = distributor.assignLane(nbsNote, exactTimeOffset, laneCount);
            
            // Добавляем ноту БЕЗ дедупликации - каждая нота из NBS важна!
            pattern.addNote(gameNoteType, exactTimeOffset, 
                          nbsNote.instrument(), nbsNote.key(), nbsNote.pitch());
        }
        
        return pattern;
    }
    
    /**
     * ИСПРАВЛЕНО: Улучшенная конвертация NBS ноты в игровую дорожку
     */
    private static Note.NoteType convertToGameNoteType(NBSNote nbsNote, int laneCount) {
        // Используем более предсказуемый алгоритм распределения
        // Основываемся на клавише (key), которая определяет высоту ноты
        int key = nbsNote.key();
        
        // Распределяем по дорожкам на основе клавиши
        int lane = key % laneCount;
        
        if (laneCount == 4) {
            // 4 дорожки: X, C, M, < (по центру)
            return switch (lane) {
                case 0 -> Note.NoteType.X;
                case 1 -> Note.NoteType.C;
                case 2 -> Note.NoteType.M;
                case 3 -> Note.NoteType.COMMA; // <
                default -> Note.NoteType.X; // Fallback
            };
        } else {
            // 6 дорожек: Z, X, C, M, <, >
            return switch (lane) {
                case 0 -> Note.NoteType.Z;
                case 1 -> Note.NoteType.X;
                case 2 -> Note.NoteType.C;
                case 3 -> Note.NoteType.M;
                case 4 -> Note.NoteType.COMMA;
                case 5 -> Note.NoteType.PERIOD;
                default -> Note.NoteType.Z; // Fallback
            };
        }
    }
    
    /**
     * Система умного распределения нот по дорожкам для избежания конфликтов
     */
    private static class SmartLaneDistributor {
        private final Map<Integer, Float> laneLastNoteTime; // Время последней ноты на каждой дорожке
        private final Map<String, Integer> keyToPreferredLane; // Предпочтительная дорожка для каждой клавиши
        private final int[] laneUsageCount; // Счетчик использования дорожек
        private final float conflictThreshold = 0.3f; // Порог конфликта в секундах
        
        public SmartLaneDistributor(int laneCount) {
            this.laneLastNoteTime = new HashMap<>();
            this.keyToPreferredLane = new HashMap<>();
            this.laneUsageCount = new int[laneCount];
            
            // Инициализируем время последних нот
            for (int i = 0; i < laneCount; i++) {
                laneLastNoteTime.put(i, -1.0f);
            }
        }
        
        /**
         * Умно назначает дорожку для ноты, избегая конфликтов
         */
        public Note.NoteType assignLane(NBSNote nbsNote, float timeOffset, int laneCount) {
            int key = nbsNote.key();
            String keyStr = String.valueOf(key);
            
            // Определяем предпочтительную дорожку на основе клавиши
            int preferredLane = key % laneCount;
            
            // Проверяем, есть ли конфликт на предпочтительной дорожке
            Float lastTime = laneLastNoteTime.get(preferredLane);
            boolean hasConflict = lastTime != null && Math.abs(timeOffset - lastTime) < conflictThreshold;
            
            int assignedLane;
            
            if (!hasConflict) {
                // Нет конфликта, используем предпочтительную дорожку
                assignedLane = preferredLane;
                keyToPreferredLane.put(keyStr, preferredLane);
            } else {
                // Есть конфликт, ищем альтернативную дорожку
                assignedLane = findAlternativeLane(timeOffset, preferredLane, laneCount);
                
                // Если у этой клавиши еще нет предпочтительной дорожки, запоминаем альтернативную
                if (!keyToPreferredLane.containsKey(keyStr)) {
                    keyToPreferredLane.put(keyStr, assignedLane);
                }
            }
            
            // Обновляем время последней ноты на назначенной дорожке
            laneLastNoteTime.put(assignedLane, timeOffset);
            laneUsageCount[assignedLane]++;
            
            // Конвертируем номер дорожки в тип ноты
            return laneIndexToNoteType(assignedLane, laneCount);
        }
        
        /**
         * Находит альтернативную дорожку без конфликтов
         */
        private int findAlternativeLane(float timeOffset, int preferredLane, int laneCount) {
            // Сначала проверяем соседние дорожки
            int[] searchOrder = createSearchOrder(preferredLane, laneCount);
            
            for (int lane : searchOrder) {
                Float lastTime = laneLastNoteTime.get(lane);
                if (lastTime == null || Math.abs(timeOffset - lastTime) >= conflictThreshold) {
                    return lane;
                }
            }
            
            // Если все дорожки заняты, выбираем наименее используемую
            int leastUsedLane = 0;
            int minUsage = laneUsageCount[0];
            
            for (int i = 1; i < laneCount; i++) {
                if (laneUsageCount[i] < minUsage) {
                    minUsage = laneUsageCount[i];
                    leastUsedLane = i;
                }
            }
            
            return leastUsedLane;
        }
        
        /**
         * Создает порядок поиска дорожек, начиная с ближайших к предпочтительной
         */
        private int[] createSearchOrder(int preferredLane, int laneCount) {
            int[] order = new int[laneCount];
            int index = 0;
            
            // Добавляем предпочтительную дорожку первой
            order[index++] = preferredLane;
            
            // Добавляем соседние дорожки по спирали
            for (int distance = 1; distance < laneCount; distance++) {
                // Справа
                int rightLane = (preferredLane + distance) % laneCount;
                if (index < laneCount) {
                    order[index++] = rightLane;
                }
                
                // Слева
                int leftLane = (preferredLane - distance + laneCount) % laneCount;
                if (index < laneCount && leftLane != rightLane) {
                    order[index++] = leftLane;
                }
            }
            
            return order;
        }
        
        /**
         * Конвертирует индекс дорожки в тип ноты
         */
        private Note.NoteType laneIndexToNoteType(int laneIndex, int laneCount) {
            if (laneCount == 4) {
                // 4 дорожки: X, C, M, < (по центру)
                return switch (laneIndex) {
                    case 0 -> Note.NoteType.X;
                    case 1 -> Note.NoteType.C;
                    case 2 -> Note.NoteType.M;
                    case 3 -> Note.NoteType.COMMA; // <
                    default -> Note.NoteType.X; // Fallback
                };
            } else {
                // 6 дорожек: Z, X, C, M, <, >
                return switch (laneIndex) {
                    case 0 -> Note.NoteType.Z;
                    case 1 -> Note.NoteType.X;
                    case 2 -> Note.NoteType.C;
                    case 3 -> Note.NoteType.M;
                    case 4 -> Note.NoteType.COMMA;
                    case 5 -> Note.NoteType.PERIOD;
                    default -> Note.NoteType.Z; // Fallback
                };
            }
        }
        
        /**
         * Возвращает статистику распределения для отладки
         */
        public String getDistributionStats() {
            StringBuilder stats = new StringBuilder();
            for (int i = 0; i < laneUsageCount.length; i++) {
                if (i > 0) stats.append(", ");
                stats.append("Lane ").append(i).append(": ").append(laneUsageCount[i]);
            }
            return stats.toString();
        }
    }
    
    private static List<NBSNotePattern> convertToNBSPatterns(List<NotePattern> regularPatterns) {
        // Заглушка для конвертации - в реальности это не используется для NBS песен
        return new ArrayList<>();
    }
    
    /**
     * Получает список доступных песен
     */
    public static List<String> getAvailableSongs() {
        List<String> songs = new ArrayList<>();
        File songsFolder = getSongsFolder();
        
        File[] files = songsFolder.listFiles((dir, name) -> name.toLowerCase().endsWith(".nbs"));
        if (files != null) {
            for (File file : files) {
                String name = file.getName();
                // Убираем расширение .nbs
                songs.add(name.substring(0, name.length() - 4));
            }
        }
        
        return songs;
    }
    
    /**
     * Проверяет, существует ли песня
     */
    public static boolean songExists(String songName) {
        File songsFolder = getSongsFolder();
        File songFile = new File(songsFolder, songName + ".nbs");
        return songFile.exists();
    }
    
    /**
     * Получает информацию о песне без полной загрузки
     */
    public static String getSongInfo(String songName) {
        try {
            NBSSong song = loadSong(songName);
            NBSHeader header = song.header();
            
            return String.format("§e%s§r by §b%s§r\n§7Duration: %.1fs, Notes: %d§r",
                                header.songName(),
                                header.songAuthor(),
                                song.getDurationInSeconds(),
                                song.notes().size());
        } catch (IOException e) {
            return "§cError loading song: " + e.getMessage();
        }
    }
    
    /**
     * Очищает кэш
     */
    public static void clearCache() {
        loadedSongs.clear();
        songPatterns.clear();
        fileTimestamps.clear();
    }
    
    /**
     * Принудительно обновляет кэш для конкретной песни
     */
    public static void refreshSong(String songName) {
        invalidateSongCache(songName);
    }
    
    /**
     * Проверяет и обновляет все песни при необходимости
     */
    public static void checkForUpdates() {
        List<String> songsToUpdate = new ArrayList<>();
        
        for (String songName : new ArrayList<>(loadedSongs.keySet())) {
            File songFile = new File(getSongsFolder(), songName + ".nbs");
            if (songFile.exists()) {
                long currentTimestamp = songFile.lastModified();
                Long cachedTimestamp = fileTimestamps.get(songName);
                
                if (cachedTimestamp == null || cachedTimestamp != currentTimestamp) {
                    songsToUpdate.add(songName);
                }
            } else {
                // Файл удален
                songsToUpdate.add(songName);
            }
        }
        
        for (String songName : songsToUpdate) {
            invalidateSongCache(songName);
        }
    }
}