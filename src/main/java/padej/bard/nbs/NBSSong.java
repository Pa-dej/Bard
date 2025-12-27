package padej.bard.nbs;

import java.util.List;

public class NBSSong {
    private final NBSHeader header;
    private final List<NBSNote> notes;
    
    public NBSSong(NBSHeader header, List<NBSNote> notes) {
        this.header = header;
        this.notes = notes;
    }
    
    public NBSHeader getHeader() { return header; }
    public List<NBSNote> getNotes() { return notes; }
    
    public float getDurationInSeconds() {
        return header.getSongLength() / header.getTempo();
    }
    
    @Override
    public String toString() {
        return String.format("NBSSong{name='%s', author='%s', notes=%d, duration=%.2fs}", 
                           header.getSongName(), header.getSongAuthor(), 
                           notes.size(), getDurationInSeconds());
    }
}