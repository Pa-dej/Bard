package padej.bard;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;


import net.minecraft.command.CommandRegistryAccess;
import net.minecraft.text.Text;
import padej.bard.nbs.NBSSongManager;
import padej.bard.nbs.NBSSong;
import padej.bard.nbs.NBSNote;
import padej.bard.practice.PracticeMode;

import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;
import java.util.TreeSet;
import java.util.ArrayList;
import java.util.stream.Collectors;

public class BardCommand {
    private static final SuggestionProvider<FabricClientCommandSource> SONG_SUGGESTIONS = (context, builder) -> {
        List<String> songs = NBSSongManager.getAvailableSongs();
        for (String song : songs) {
            builder.suggest(song);
        }
        return builder.buildFuture();
    };
    

    
    public static void register(
            CommandDispatcher<FabricClientCommandSource> dispatcher,
            CommandRegistryAccess registryAccess
    ) {
        dispatcher.register(
            ClientCommandManager.literal("bard")
                .executes(context -> {
                    showHelp(context);
                    return 1;
                })
                    .then(ClientCommandManager.literal("play")
                    .then(ClientCommandManager.argument("song", StringArgumentType.string())
                        .suggests(SONG_SUGGESTIONS)
                        .executes(context -> {
                            String songName = StringArgumentType.getString(context, "song");
                            return handlePlayCommand(context, songName);
                        })
                        .then(ClientCommandManager.literal("practice")
                            .then(ClientCommandManager.argument("startTempo", FloatArgumentType.floatArg(0.1f, 50.0f))
                                .then(ClientCommandManager.argument("endTempo", FloatArgumentType.floatArg(0.1f, 50.0f))
                                    .then(ClientCommandManager.argument("stepTempo", FloatArgumentType.floatArg(0.1f, 10.0f))
                                        .executes(context -> {
                                            String songName = StringArgumentType.getString(context, "song");
                                            float startTempo = FloatArgumentType.getFloat(context, "startTempo");
                                            float endTempo = FloatArgumentType.getFloat(context, "endTempo");
                                            float stepTempo = FloatArgumentType.getFloat(context, "stepTempo");
                                            return handlePlayPracticeCommand(context, songName, startTempo, endTempo, stepTempo);
                                        })
                                    )
                                )
                            )
                        )
                    )
                )
                .then(ClientCommandManager.literal("list")
                    .executes(context -> {
                        return listSongs(context);
                    })
                )
                .then(ClientCommandManager.literal("info")
                    .then(ClientCommandManager.argument("song", StringArgumentType.string())
                        .suggests(SONG_SUGGESTIONS)
                        .executes(context -> {
                            String songName = StringArgumentType.getString(context, "song");
                            return showSongInfo(context, songName);
                        })
                    )
                )
                .then(ClientCommandManager.literal("refresh")
                    .executes(context -> {
                        return refreshCache(context);
                    })
                    .then(ClientCommandManager.argument("song", StringArgumentType.string())
                        .suggests(SONG_SUGGESTIONS)
                        .executes(context -> {
                            String songName = StringArgumentType.getString(context, "song");
                            return refreshSong(context, songName);
                        })
                    )
                )
                    .then(ClientCommandManager.literal("instrumental")
                    .then(ClientCommandManager.argument("song", StringArgumentType.string())
                        .suggests(SONG_SUGGESTIONS)
                        .executes(context -> {
                            String songName = StringArgumentType.getString(context, "song");
                            return showInstrumentalInfo(context, songName);
                        })
                    )
                )
        );
    }
    
    private static void showHelp(CommandContext<FabricClientCommandSource> context) {
        context.getSource().sendFeedback(Text.of("§6=== Bard Mod Commands ==="));
        context.getSource().sendFeedback(Text.of("§e/bard play <song> §7- Воспроизвести песню"));
        context.getSource().sendFeedback(Text.of("§e/bard play <song> practice <start> <end> <step> §7- Режим практики"));
        context.getSource().sendFeedback(Text.of("§e/bard list §7- Список доступных песен"));
        context.getSource().sendFeedback(Text.of("§e/bard info <song> §7- Информация о песне"));
        context.getSource().sendFeedback(Text.of("§e/bard refresh §7- Обновить кэш песен"));
        context.getSource().sendFeedback(Text.of("§e/bard instrumental <song> §7- Показать инструменты и ноты в песне"));
    }
    
    private static int handlePlayCommand(CommandContext<FabricClientCommandSource> context, String songName) {
        if (!validateSong(context, songName)) return 0;
        
        NBSSongManager.checkForUpdates();
        
        return startPlayback(context, songName);
    }
    
    private static int handlePlayPracticeCommand(CommandContext<FabricClientCommandSource> context, String songName, float startTempo, float endTempo, float stepTempo) {
        if (!validateSong(context, songName)) return 0;
        if (!validatePracticeParams(context, startTempo, endTempo)) return 0;

        NBSSongManager.checkForUpdates();

        return startPracticePlayback(context, songName, startTempo, endTempo, stepTempo);
    }
    

    
    private static boolean validateSong(CommandContext<FabricClientCommandSource> context, String songName) {
        if (!NBSSongManager.songExists(songName)) {
            context.getSource().sendFeedback(Text.of("§cПесня '" + songName + "' не найдена!"));
            context.getSource().sendFeedback(Text.of("§7Используйте §e/bard list§7 для просмотра доступных песен"));
            return false;
        }
        return true;
    }
    
    private static boolean validatePracticeParams(CommandContext<FabricClientCommandSource> context, float startTempo, float endTempo) {
        if (startTempo > endTempo) {
            context.getSource().sendFeedback(Text.of("§cНачальный темп не может быть больше конечного!"));
            return false;
        }
        return true;
    }
    

    
    private static int startPlayback(CommandContext<FabricClientCommandSource> context, String songName) {
        context.getSource().sendFeedback(Text.of("§aВоспроизводится песня: " + songName));
        
        try {
            NBSSong song = NBSSongManager.loadSong(songName);
            context.getSource().sendFeedback(Text.of("§7Песня загружена: " + song.header().songName()));
            context.getSource().sendFeedback(Text.of("§7Темп: " + song.header().tempo() + " TPS"));
            context.getSource().sendFeedback(Text.of("§7Длительность: " + song.header().songLength() + " тиков"));
            context.getSource().sendFeedback(Text.of("§7Количество нот: " + song.notes().size()));
        } catch (Exception e) {
            context.getSource().sendFeedback(Text.of("§cОшибка при загрузке песни: " + e.getMessage()));
            return 0;
        }
        
        return 1;
    }
    
    private static int startPracticePlayback(CommandContext<FabricClientCommandSource> context, String songName, float startTempo, float endTempo, float stepTempo) {
        context.getSource().sendFeedback(Text.of("§aЗапуск режима практики: " + songName));
        context.getSource().sendFeedback(Text.of("§7Темп: " + startTempo + " → " + endTempo + " TPS (шаг: " + stepTempo + ")"));
        
        try {
            NBSSong song = NBSSongManager.loadSong(songName);
            context.getSource().sendFeedback(Text.of("§7Песня загружена: " + song.header().songName()));
            
            // Создаем режим практики
            PracticeMode practiceMode = new PracticeMode(songName, song, startTempo, endTempo, stepTempo, 4);
            practiceMode.start();
            
            // Получаем статистику
            PracticeMode.PracticeStats stats = practiceMode.getStats();
            context.getSource().sendFeedback(Text.of("§aРежим практики настроен на " + stats.getTotalCycles() + " циклов"));
            
            // Демонстрируем несколько циклов
            int cycleCount = 0;
            while (practiceMode.isActive() && cycleCount < 3) {
                context.getSource().sendFeedback(Text.of("§7Цикл " + practiceMode.getCurrentCycle() + 
                                                        ": темп " + practiceMode.getCurrentTempo() + " TPS"));
                
                if (!practiceMode.nextCycle()) {
                    break;
                }
                cycleCount++;
            }
            
            if (practiceMode.isActive()) {
                context.getSource().sendFeedback(Text.of("§7... (остальные циклы будут выполнены автоматически)"));
                practiceMode.complete();
            }
            
        } catch (Exception e) {
            context.getSource().sendFeedback(Text.of("§cОшибка при загрузке песни: " + e.getMessage()));
            return 0;
        }
        
        return 1;
    }
    

    
    private static int listSongs(CommandContext<FabricClientCommandSource> context) {
        List<String> songs = NBSSongManager.getAvailableSongs();
        
        if (songs.isEmpty()) {
            context.getSource().sendFeedback(Text.of("§cНет доступных песен!"));
            context.getSource().sendFeedback(Text.of("§7Поместите .nbs файлы в папку: §e" + 
                                                   NBSSongManager.getSongsFolder().getAbsolutePath()));
        } else {
            context.getSource().sendFeedback(Text.of("§aДоступные песни:"));
            for (String song : songs) {
                context.getSource().sendFeedback(Text.of("§7- §e" + song));
            }
            context.getSource().sendFeedback(Text.of("§7Используйте: §e/bard play <название>"));
            context.getSource().sendFeedback(Text.of("§7Пример: §e/bard play mysong"));
        }
        
        return 1;
    }
    
    private static int showSongInfo(CommandContext<FabricClientCommandSource> context, String songName) {
        if (!NBSSongManager.songExists(songName)) {
            context.getSource().sendFeedback(Text.of("§cПесня '" + songName + "' не найдена!"));
            return 0;
        }
        
        String info = NBSSongManager.getSongInfo(songName);
        context.getSource().sendFeedback(Text.of(info));
        return 1;
    }
    
    private static int refreshCache(CommandContext<FabricClientCommandSource> context) {
        context.getSource().sendFeedback(Text.of("§7Проверяем обновления файлов..."));
        NBSSongManager.checkForUpdates();
        context.getSource().sendFeedback(Text.of("§aКэш обновлен!"));
        return 1;
    }
    
    private static int refreshSong(CommandContext<FabricClientCommandSource> context, String songName) {
        if (!NBSSongManager.songExists(songName)) {
            context.getSource().sendFeedback(Text.of("§cПесня '" + songName + "' не найдена!"));
            return 0;
        }
        
        NBSSongManager.refreshSong(songName);
        context.getSource().sendFeedback(Text.of("§aКэш для песни '" + songName + "' обновлен!"));
        return 1;
    }


    

    
    private static int showInstrumentalInfo(CommandContext<FabricClientCommandSource> context, String songName) {
        context.getSource().sendFeedback(Text.of("§6Анализ инструментов в песне: §e" + songName));
        
        try {
            if (!NBSSongManager.songExists(songName)) {
                context.getSource().sendFeedback(Text.of("§cПесня не найдена: " + songName));
                return 0;
            }

            NBSSong song = NBSSongManager.loadSong(songName);

            InstrumentAnalysis analysis = analyzeInstruments(song);

            displayInstrumentAnalysis(context, analysis);
            
            return 1;
            
        } catch (Exception e) {
            context.getSource().sendFeedback(Text.of("§cОшибка при анализе песни: " + e.getMessage()));
            e.printStackTrace();
            return 0;
        }
    }
    
    private static InstrumentAnalysis analyzeInstruments(NBSSong song) {
        InstrumentAnalysis analysis = new InstrumentAnalysis();

        List<NBSNote> sortedNotes = new ArrayList<>(song.notes());
        sortedNotes.sort((a, b) -> Integer.compare(a.tick(), b.tick()));

        Map<Integer, Integer> lastNoteByInstrument = new HashMap<>();

        for (NBSNote note : sortedNotes) {
            int instrument = note.instrument();
            int key = note.key();

            analysis.addNote(instrument, key);

            Integer previousKey = lastNoteByInstrument.get(instrument);
            if (previousKey != null && previousKey != key) {
                analysis.addTransition(instrument, previousKey, key);
            }

            lastNoteByInstrument.put(instrument, key);
        }

        return analysis;
    }
    
    private static void displayInstrumentAnalysis(CommandContext<FabricClientCommandSource> context, InstrumentAnalysis analysis) {
        context.getSource().sendFeedback(Text.of(""));
        context.getSource().sendFeedback(Text.of("§6=== Инструменты в песне ==="));

        List<Integer> instruments = analysis.getInstruments();

        if (instruments.isEmpty()) {
            context.getSource().sendFeedback(Text.of("§7Инструменты не найдены"));
            return;
        }

        for (int instrument : instruments) {
            String instrumentName = getInstrumentName(instrument);
            List<Integer> keys = analysis.getOptimizedKeysForInstrument(instrument);

            StringBuilder notesStr = new StringBuilder();
            for (int i = 0; i < keys.size(); i++) {
                if (i > 0) notesStr.append(" ");

                int key = keys.get(i);
                String noteName = getNoteName(key);
                int noteBlockNote = convertNBSKeyToNoteBlock(key);

                notesStr.append(String.format("§e%s§7(§f%d§7)", noteName, noteBlockNote));
            }

            context.getSource().sendFeedback(Text.of(String.format("§b%s§7: %s", instrumentName, notesStr.toString())));
        }

        context.getSource().sendFeedback(Text.of(""));
        context.getSource().sendFeedback(Text.of(String.format("§7Всего инструментов: §f%d", instruments.size())));
        context.getSource().sendFeedback(Text.of(String.format("§7Всего уникальных нот: §f%d", analysis.getTotalUniqueNotes())));
        context.getSource().sendFeedback(Text.of(String.format("§7Всего переходов: §f%d", analysis.getTotalTransitions())));
        context.getSource().sendFeedback(Text.of("§a(Ноты отсортированы по частоте переходов для улучшения эргономичности)"));
    }
    
    private static String getInstrumentName(int instrument) {
        return switch (instrument) {
            case 0 -> "Harp";
            case 1 -> "Double Bass";
            case 2 -> "Bass Drum";
            case 3 -> "Snare Drum";
            case 4 -> "Click";
            case 5 -> "Guitar";
            case 6 -> "Flute";
            case 7 -> "Bell";
            case 8 -> "Chime";
            case 9 -> "Xylophone";
            case 10 -> "Iron Xylophone";
            case 11 -> "Cow Bell";
            case 12 -> "Didgeridoo";
            case 13 -> "Bit";
            case 14 -> "Banjo";
            case 15 -> "Pling";
            default -> "Unknown Instrument " + instrument;
        };
    }
    
    private static String getNoteName(int key) {
        String[] noteNames = {"C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"};

        int noteIndex = key % 12;
        int octave = key / 12;
        
        return noteNames[noteIndex] + octave;
    }
    
    private static int convertNBSKeyToNoteBlock(int nbsKey) {
        int adjustedKey = nbsKey - 33;
        return Math.max(0, Math.min(24, adjustedKey));
    }
    
    private static class NoteTransition {
        private final int fromKey;
        private final int toKey;

        public NoteTransition(int fromKey, int toKey) {
            this.fromKey = fromKey;
            this.toKey = toKey;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof NoteTransition)) return false;
            NoteTransition other = (NoteTransition) obj;
            return fromKey == other.fromKey && toKey == other.toKey;
        }

        @Override
        public int hashCode() {
            return fromKey * 31 + toKey;
        }
    }

    private static class InstrumentAnalysis {
        private final Map<Integer, Set<Integer>> instrumentToKeys = new HashMap<>();
        private final Map<Integer, Map<NoteTransition, Integer>> instrumentToTransitions = new HashMap<>();

        public void addNote(int instrument, int key) {
            instrumentToKeys.computeIfAbsent(instrument, k -> new TreeSet<>()).add(key);
        }

        public void addTransition(int instrument, int fromKey, int toKey) {
            Map<NoteTransition, Integer> transitions = instrumentToTransitions.computeIfAbsent(instrument, k -> new HashMap<>());
            NoteTransition transition = new NoteTransition(fromKey, toKey);
            transitions.put(transition, transitions.getOrDefault(transition, 0) + 1);
        }

        public List<Integer> getInstruments() {
            return instrumentToKeys.keySet().stream().sorted().collect(Collectors.toList());
        }

        public List<Integer> getKeysForInstrument(int instrument) {
            Set<Integer> keys = instrumentToKeys.get(instrument);
            return keys != null ? new ArrayList<>(keys) : new ArrayList<>();
        }

        public List<Integer> getOptimizedKeysForInstrument(int instrument) {
            Set<Integer> keys = instrumentToKeys.get(instrument);
            if (keys == null || keys.isEmpty()) {
                return new ArrayList<>();
            }

            Map<NoteTransition, Integer> transitions = instrumentToTransitions.get(instrument);
            if (transitions == null || transitions.isEmpty()) {
                return new ArrayList<>(keys);
            }

            return optimizeNoteOrder(new ArrayList<>(keys), transitions);
        }

        private List<Integer> optimizeNoteOrder(List<Integer> keys, Map<NoteTransition, Integer> transitions) {
            if (keys.size() <= 1) {
                return keys;
            }

            List<Integer> optimized = new ArrayList<>();
            Set<Integer> remaining = new TreeSet<>(keys);

            Integer current = keys.get(0);
            optimized.add(current);
            remaining.remove(current);

            while (!remaining.isEmpty()) {
                Integer next = findBestNextNote(current, remaining, transitions);
                optimized.add(next);
                remaining.remove(next);
                current = next;
            }

            return optimized;
        }

        private Integer findBestNextNote(int currentKey, Set<Integer> remaining, Map<NoteTransition, Integer> transitions) {
            int bestScore = -1;
            Integer bestNote = null;

            for (Integer candidate : remaining) {
                NoteTransition forward = new NoteTransition(currentKey, candidate);
                NoteTransition backward = new NoteTransition(candidate, currentKey);

                int score = transitions.getOrDefault(forward, 0) + transitions.getOrDefault(backward, 0);

                if (score > bestScore) {
                    bestScore = score;
                    bestNote = candidate;
                }
            }

            if (bestNote == null) {
                bestNote = remaining.iterator().next();
            }

            return bestNote;
        }

        public int getTotalUniqueNotes() {
            return instrumentToKeys.values().stream()
                    .mapToInt(Set::size)
                    .sum();
        }

        public int getTotalTransitions() {
            return instrumentToTransitions.values().stream()
                    .mapToInt(map -> map.values().stream().mapToInt(Integer::intValue).sum())
                    .sum();
        }
    }
}