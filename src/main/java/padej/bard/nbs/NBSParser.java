package padej.bard.nbs;

import java.io.*;
import java.util.ArrayList;
import java.util.List;

public class NBSParser {
    
    public static NBSSong parse(File file) throws IOException {
        try (NBSReader reader = new NBSReader(file)) {
            return parse(reader);
        }
    }
    
    public static NBSSong parse(InputStream inputStream) throws IOException {
        try (NBSReader reader = new NBSReader(inputStream)) {
            return parse(reader);
        }
    }
    
    private static NBSSong parse(NBSReader reader) throws IOException {
        // 1. Определение версии
        VersionInfo versionInfo = detectVersion(reader);
        
        // 2. Парсинг заголовка
        NBSHeader header = parseHeader(reader, versionInfo);
        
        // 3. Парсинг нот
        List<NBSNote> notes = parseNotes(reader, versionInfo.version);
        
        return new NBSSong(header, notes);
    }
    
    private static VersionInfo detectVersion(NBSReader reader) throws IOException {
        short firstShort = reader.readShort();
        
        if (firstShort == 0) {
            // Новый формат (версии 1-5)
            int version = reader.readUnsignedByte();
            int vanillaInstruments = reader.readUnsignedByte();
            return new VersionInfo(version, vanillaInstruments, -1);
        } else {
            // Классический формат (версия 0)
            return new VersionInfo(0, 9, firstShort);
        }
    }
    
    private static NBSHeader parseHeader(NBSReader reader, VersionInfo versionInfo) throws IOException {
        int version = versionInfo.version;
        int vanillaInstruments = versionInfo.vanillaInstruments;
        
        // Длина песни
        int songLength;
        if (version >= 3) {
            songLength = reader.readShort();
        } else if (versionInfo.songLength != -1) {
            songLength = versionInfo.songLength;
        } else {
            songLength = 0; // Будет вычислена позже
        }
        
        // Основные поля заголовка
        int layerCount = reader.readShort();
        String songName = reader.readString();
        String songAuthor = reader.readString();
        String originalAuthor = reader.readString();
        String description = reader.readString();
        float tempo = reader.readShort() / 100.0f; // Конвертируем в тики/секунду
        boolean autoSave = reader.readByte() != 0;
        int autoSaveDuration = reader.readUnsignedByte();
        int timeSignature = reader.readUnsignedByte();
        int minutesSpent = reader.readInt();
        int leftClicks = reader.readInt();
        int rightClicks = reader.readInt();
        int blocksAdded = reader.readInt();
        int blocksRemoved = reader.readInt();
        String songOrigin = reader.readString();
        
        // Поля для версии 4+
        boolean loop = false;
        int maxLoopCount = 0;
        int loopStart = 0;
        
        if (version >= 4) {
            loop = reader.readByte() != 0;
            maxLoopCount = reader.readUnsignedByte();
            loopStart = reader.readShort();
        }
        
        return new NBSHeader(version, vanillaInstruments, songLength, layerCount,
                           songName, songAuthor, originalAuthor, description,
                           tempo, autoSave, autoSaveDuration, timeSignature,
                           minutesSpent, leftClicks, rightClicks, blocksAdded,
                           blocksRemoved, songOrigin, loop, maxLoopCount, loopStart);
    }
    
    private static List<NBSNote> parseNotes(NBSReader reader, int version) throws IOException {
        List<NBSNote> notes = new ArrayList<>();
        int currentTick = -1;
        
        while (true) {
            // Прыжки к следующему тику
            short tickJumps = reader.readShort();
            if (tickJumps == 0) {
                break; // Конец секции нот
            }
            
            currentTick += tickJumps;
            int currentLayer = -1;
            
            while (true) {
                // Прыжки к следующему слою
                short layerJumps = reader.readShort();
                if (layerJumps == 0) {
                    break; // Конец нот в этом тике
                }
                
                currentLayer += layerJumps;
                
                // Чтение данных ноты
                int instrument = reader.readUnsignedByte();
                int key = reader.readUnsignedByte();
                
                // Дополнительные параметры для версии 4+
                int velocity = 100;
                int panning = 100;
                int pitch = 0;
                
                if (version >= 4) {
                    velocity = reader.readUnsignedByte();
                    panning = reader.readUnsignedByte();
                    pitch = reader.readShort();
                }
                
                NBSNote note = new NBSNote(currentTick, currentLayer, instrument, key, 
                                         velocity, panning, pitch);
                notes.add(note);
            }
        }
        
        return notes;
    }
    
    private static class VersionInfo {
        final int version;
        final int vanillaInstruments;
        final int songLength; // -1 если не определена
        
        VersionInfo(int version, int vanillaInstruments, int songLength) {
            this.version = version;
            this.vanillaInstruments = vanillaInstruments;
            this.songLength = songLength;
        }
    }
}