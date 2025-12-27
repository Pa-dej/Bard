package padej.bard.nbs;

public class NBSNote {
    private final int tick;
    private final int layer;
    private final int instrument;
    private final int key;
    private final int velocity;
    private final int panning;
    private final int pitch;
    
    public NBSNote(int tick, int layer, int instrument, int key, int velocity, int panning, int pitch) {
        this.tick = tick;
        this.layer = layer;
        this.instrument = instrument;
        this.key = key;
        this.velocity = velocity;
        this.panning = panning;
        this.pitch = pitch;
    }
    
    public int getTick() { return tick; }
    public int getLayer() { return layer; }
    public int getInstrument() { return instrument; }
    public int getKey() { return key; }
    public int getVelocity() { return velocity; }
    public int getPanning() { return panning; }
    public int getPitch() { return pitch; }
    
    @Override
    public String toString() {
        return String.format("NBSNote{tick=%d, layer=%d, instrument=%d, key=%d}", 
                           tick, layer, instrument, key);
    }
}