package padej.bard.nbs;

public class NBSHeader {
    private final int version;
    private final int vanillaInstruments;
    private final int songLength;
    private final int layerCount;
    private final String songName;
    private final String songAuthor;
    private final String originalAuthor;
    private final String description;
    private final float tempo; // в тиках в секунду
    private final boolean autoSave;
    private final int autoSaveDuration;
    private final int timeSignature;
    private final int minutesSpent;
    private final int leftClicks;
    private final int rightClicks;
    private final int blocksAdded;
    private final int blocksRemoved;
    private final String songOrigin;
    private final boolean loop;
    private final int maxLoopCount;
    private final int loopStart;
    
    public NBSHeader(int version, int vanillaInstruments, int songLength, int layerCount,
                     String songName, String songAuthor, String originalAuthor, String description,
                     float tempo, boolean autoSave, int autoSaveDuration, int timeSignature,
                     int minutesSpent, int leftClicks, int rightClicks, int blocksAdded,
                     int blocksRemoved, String songOrigin, boolean loop, int maxLoopCount, int loopStart) {
        this.version = version;
        this.vanillaInstruments = vanillaInstruments;
        this.songLength = songLength;
        this.layerCount = layerCount;
        this.songName = songName;
        this.songAuthor = songAuthor;
        this.originalAuthor = originalAuthor;
        this.description = description;
        this.tempo = tempo;
        this.autoSave = autoSave;
        this.autoSaveDuration = autoSaveDuration;
        this.timeSignature = timeSignature;
        this.minutesSpent = minutesSpent;
        this.leftClicks = leftClicks;
        this.rightClicks = rightClicks;
        this.blocksAdded = blocksAdded;
        this.blocksRemoved = blocksRemoved;
        this.songOrigin = songOrigin;
        this.loop = loop;
        this.maxLoopCount = maxLoopCount;
        this.loopStart = loopStart;
    }
    
    // Getters
    public int getVersion() { return version; }
    public int getVanillaInstruments() { return vanillaInstruments; }
    public int getSongLength() { return songLength; }
    public int getLayerCount() { return layerCount; }
    public String getSongName() { return songName; }
    public String getSongAuthor() { return songAuthor; }
    public String getOriginalAuthor() { return originalAuthor; }
    public String getDescription() { return description; }
    public float getTempo() { return tempo; }
    public boolean isAutoSave() { return autoSave; }
    public int getAutoSaveDuration() { return autoSaveDuration; }
    public int getTimeSignature() { return timeSignature; }
    public int getMinutesSpent() { return minutesSpent; }
    public int getLeftClicks() { return leftClicks; }
    public int getRightClicks() { return rightClicks; }
    public int getBlocksAdded() { return blocksAdded; }
    public int getBlocksRemoved() { return blocksRemoved; }
    public String getSongOrigin() { return songOrigin; }
    public boolean isLoop() { return loop; }
    public int getMaxLoopCount() { return maxLoopCount; }
    public int getLoopStart() { return loopStart; }
}