package padej.bard.nbs;

import org.jetbrains.annotations.NotNull;

public record NBSNote(int tick, int layer, int instrument, int key, int velocity, int panning, int pitch) {

    @Override
    public @NotNull String toString() {
        return String.format("NBSNote{tick=%d, layer=%d, instrument=%d, key=%d}",
                tick, layer, instrument, key);
    }
}