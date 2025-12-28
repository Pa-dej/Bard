package padej.bard.nbs;

import java.util.List;

public record NBSSong(NBSHeader header, List<NBSNote> notes) {

    public float getDurationInSeconds() {
        return header.songLength() / header.tempo();
    }

    @Override
    public String toString() {
        return String.format("NBSSong{name='%s', author='%s', notes=%d, duration=%.2fs}",
                header.songName(), header.songAuthor(),
                notes.size(), getDurationInSeconds());
    }
}