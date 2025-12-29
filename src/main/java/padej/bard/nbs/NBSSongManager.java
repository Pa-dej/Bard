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
    private static final Map<String, Long> fileTimestamps = new HashMap<>();

    public static File getSongsFolder() {
        MinecraftClient client = MinecraftClient.getInstance();
        File gameDir = client.runDirectory;
        File songsFolder = new File(gameDir, SONGS_FOLDER);

        if (!songsFolder.exists()) {
            songsFolder.mkdirs();
        }
        
        return songsFolder;
    }
    
    public static NBSSong loadSong(String songName) throws IOException {
        File songsFolder = getSongsFolder();
        File songFile = new File(songsFolder, songName + ".nbs");
        
        if (!songFile.exists()) {
            throw new IOException("Файл песни не найден: " + songFile.getAbsolutePath());
        }
        
        long currentTimestamp = songFile.lastModified();
        String cacheKey = songName;

        if (loadedSongs.containsKey(cacheKey)) {
            Long cachedTimestamp = fileTimestamps.get(cacheKey);
            if (cachedTimestamp != null && cachedTimestamp == currentTimestamp) {
                return loadedSongs.get(cacheKey);
            } else {
                invalidateSongCache(songName);
            }
        }

        NBSSong song = NBSParser.parse(songFile);

        loadedSongs.put(cacheKey, song);
        fileTimestamps.put(cacheKey, currentTimestamp);
        
        return song;
    }
    
    private static void invalidateSongCache(String songName) {
        loadedSongs.remove(songName);
        fileTimestamps.remove(songName);

        songPatterns.entrySet().removeIf(entry -> entry.getKey().startsWith(songName + "_nbs"));
    }
    
    public static List<NBSNotePattern> getNBSSongPatterns(String songName) throws IOException {
        return getNBSSongPatterns(songName, 4);
    }
    
    public static List<NBSNotePattern> getNBSSongPatterns(String songName, int laneCount) throws IOException {
        String cacheKey = songName + "_nbs_" + laneCount;
        if (songPatterns.containsKey(cacheKey)) {
            return convertToNBSPatterns(songPatterns.get(cacheKey));
        }

        NBSSong song = loadSong(songName);

        List<NBSNotePattern> nbsPatterns = new ArrayList<>();

        NBSNotePattern singlePattern = createOrderedNBSPattern(song, laneCount);
        nbsPatterns.add(singlePattern);
        return nbsPatterns;
    }
    
    private static NBSNotePattern createOrderedNBSPattern(NBSSong song, int laneCount) {
        String patternName = song.header().songName() + " (Complete)";
        NBSNotePattern pattern = new NBSNotePattern(patternName, song.header().tempo());

        float originalTempo = song.header().tempo();

        SmartLaneDistributor distributor = new SmartLaneDistributor(laneCount);

        for (NBSNote nbsNote : song.notes()) {
            float exactTimeOffset = nbsNote.tick() / originalTempo;

            Note.NoteType gameNoteType = distributor.assignLane(nbsNote, exactTimeOffset, laneCount);

            pattern.addNote(gameNoteType, exactTimeOffset,
                          nbsNote.instrument(), nbsNote.key(), nbsNote.pitch());
        }
        
        return pattern;
    }
    
    private static Note.NoteType convertToGameNoteType(NBSNote nbsNote, int laneCount) {
        int key = nbsNote.key();

        int lane = key % laneCount;
        
        if (laneCount == 4) {
            return switch (lane) {
                case 0 -> Note.NoteType.X;
                case 1 -> Note.NoteType.C;
                case 2 -> Note.NoteType.M;
                case 3 -> Note.NoteType.COMMA;
                default -> Note.NoteType.X;
            };
        } else {
            return switch (lane) {
                case 0 -> Note.NoteType.Z;
                case 1 -> Note.NoteType.X;
                case 2 -> Note.NoteType.C;
                case 3 -> Note.NoteType.M;
                case 4 -> Note.NoteType.COMMA;
                case 5 -> Note.NoteType.PERIOD;
                default -> Note.NoteType.Z;
            };
        }
    }
    
    private static class SmartLaneDistributor {
        private final Map<Integer, Float> laneLastNoteTime;
        private final Map<String, Integer> keyToPreferredLane;
        private final int[] laneUsageCount;
        private final float conflictThreshold = 0.3f;

        public SmartLaneDistributor(int laneCount) {
            this.laneLastNoteTime = new HashMap<>();
            this.keyToPreferredLane = new HashMap<>();
            this.laneUsageCount = new int[laneCount];

            for (int i = 0; i < laneCount; i++) {
                laneLastNoteTime.put(i, -1.0f);
            }
        }
        
        public Note.NoteType assignLane(NBSNote nbsNote, float timeOffset, int laneCount) {
            int key = nbsNote.key();
            String keyStr = String.valueOf(key);

            int preferredLane = key % laneCount;

            Float lastTime = laneLastNoteTime.get(preferredLane);
            boolean hasConflict = lastTime != null && Math.abs(timeOffset - lastTime) < conflictThreshold;
            
            int assignedLane;
            
            if (!hasConflict) {
                assignedLane = preferredLane;
                keyToPreferredLane.put(keyStr, preferredLane);
            } else {
                assignedLane = findAlternativeLane(timeOffset, preferredLane, laneCount);

                if (!keyToPreferredLane.containsKey(keyStr)) {
                    keyToPreferredLane.put(keyStr, assignedLane);
                }
            }

            laneLastNoteTime.put(assignedLane, timeOffset);
            laneUsageCount[assignedLane]++;

            return laneIndexToNoteType(assignedLane, laneCount);
        }
        
        private int findAlternativeLane(float timeOffset, int preferredLane, int laneCount) {
            int[] searchOrder = createSearchOrder(preferredLane, laneCount);
            
            for (int lane : searchOrder) {
                Float lastTime = laneLastNoteTime.get(lane);
                if (lastTime == null || Math.abs(timeOffset - lastTime) >= conflictThreshold) {
                    return lane;
                }
            }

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
        
        private int[] createSearchOrder(int preferredLane, int laneCount) {
            int[] order = new int[laneCount];
            int index = 0;

            order[index++] = preferredLane;

            for (int distance = 1; distance < laneCount; distance++) {
                int rightLane = (preferredLane + distance) % laneCount;
                if (index < laneCount) {
                    order[index++] = rightLane;
                }

                int leftLane = (preferredLane - distance + laneCount) % laneCount;
                if (index < laneCount && leftLane != rightLane) {
                    order[index++] = leftLane;
                }
            }
            
            return order;
        }
        
        private Note.NoteType laneIndexToNoteType(int laneIndex, int laneCount) {
            if (laneCount == 4) {
                return switch (laneIndex) {
                    case 0 -> Note.NoteType.X;
                    case 1 -> Note.NoteType.C;
                    case 2 -> Note.NoteType.M;
                    case 3 -> Note.NoteType.COMMA;
                    default -> Note.NoteType.X;
                };
            } else {
                return switch (laneIndex) {
                    case 0 -> Note.NoteType.Z;
                    case 1 -> Note.NoteType.X;
                    case 2 -> Note.NoteType.C;
                    case 3 -> Note.NoteType.M;
                    case 4 -> Note.NoteType.COMMA;
                    case 5 -> Note.NoteType.PERIOD;
                    default -> Note.NoteType.Z;
                };
            }
        }
        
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
        return new ArrayList<>();
    }
    
    public static List<String> getAvailableSongs() {
        List<String> songs = new ArrayList<>();
        File songsFolder = getSongsFolder();
        
        File[] files = songsFolder.listFiles((dir, name) -> name.toLowerCase().endsWith(".nbs"));
        if (files != null) {
            for (File file : files) {
                String name = file.getName();
                songs.add(name.substring(0, name.length() - 4));
            }
        }
        
        return songs;
    }
    
    public static boolean songExists(String songName) {
        File songsFolder = getSongsFolder();
        File songFile = new File(songsFolder, songName + ".nbs");
        return songFile.exists();
    }
    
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
    
    public static void clearCache() {
        loadedSongs.clear();
        songPatterns.clear();
        fileTimestamps.clear();
    }
    
    public static void refreshSong(String songName) {
        invalidateSongCache(songName);
    }
    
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
                songsToUpdate.add(songName);
            }
        }
        
        for (String songName : songsToUpdate) {
            invalidateSongCache(songName);
        }
    }
}