package padej.bard.nbs;

import java.io.*;
import java.nio.charset.StandardCharsets;

public class NBSReader implements AutoCloseable {
    private final DataInputStream stream;
    
    public NBSReader(InputStream inputStream) {
        this.stream = new DataInputStream(inputStream);
    }
    
    public NBSReader(File file) throws FileNotFoundException {
        this(new FileInputStream(file));
    }
    
    public byte readByte() throws IOException {
        return stream.readByte();
    }
    
    public int readUnsignedByte() throws IOException {
        return stream.readUnsignedByte();
    }
    
    public short readShort() throws IOException {
        // NBS использует little-endian, а Java по умолчанию big-endian
        int low = stream.readUnsignedByte();
        int high = stream.readUnsignedByte();
        return (short) ((high << 8) | low);
    }
    
    public int readInt() throws IOException {
        // Little-endian int
        int b1 = stream.readUnsignedByte();
        int b2 = stream.readUnsignedByte();
        int b3 = stream.readUnsignedByte();
        int b4 = stream.readUnsignedByte();
        return (b4 << 24) | (b3 << 16) | (b2 << 8) | b1;
    }
    
    public String readString() throws IOException {
        int length = readInt();
        if (length > 0) {
            byte[] bytes = new byte[length];
            stream.readFully(bytes);
            return new String(bytes, StandardCharsets.UTF_8);
        }
        return "";
    }
    
    @Override
    public void close() throws IOException {
        stream.close();
    }
}