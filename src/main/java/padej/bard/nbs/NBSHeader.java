package padej.bard.nbs;

public record NBSHeader(int version, int vanillaInstruments, int songLength, int layerCount, String songName,
                        String songAuthor, String originalAuthor, String description, float tempo, boolean autoSave,
                        int autoSaveDuration, int timeSignature, int minutesSpent, int leftClicks, int rightClicks,
                        int blocksAdded, int blocksRemoved, String songOrigin, boolean loop, int maxLoopCount,
                        int loopStart) {
}