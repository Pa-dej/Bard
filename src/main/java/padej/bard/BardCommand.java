package padej.bard;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.command.CommandRegistryAccess;
import net.minecraft.text.Text;
import padej.bard.nbs.NBSSongManager;
import padej.bard.nbs.NBSSong;
import padej.bard.nbs.NBSNote;
import padej.bard.screen.RhythmGameScreen;
import padej.bard.noteblock.NoteBlockPlayer;
import padej.bard.noteblock.NoteBlockManager;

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
    
    private static final SuggestionProvider<FabricClientCommandSource> PLAY_MODE_SUGGESTIONS = (context, builder) -> {
        builder.suggest("client");
        builder.suggest("server");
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
                        .then(ClientCommandManager.argument("mode", StringArgumentType.string())
                            .suggests(PLAY_MODE_SUGGESTIONS)
                            .executes(context -> {
                                String songName = StringArgumentType.getString(context, "song");
                                String mode = StringArgumentType.getString(context, "mode");
                                return handlePlayCommand(context, songName, mode, 4);
                            })
                            .then(ClientCommandManager.argument("lanes", IntegerArgumentType.integer(4, 6))
                                .executes(context -> {
                                    String songName = StringArgumentType.getString(context, "song");
                                    String mode = StringArgumentType.getString(context, "mode");
                                    int laneCount = IntegerArgumentType.getInteger(context, "lanes");
                                    return handlePlayCommand(context, songName, mode, laneCount);
                                })
                                .then(ClientCommandManager.literal("practice")
                                    .then(ClientCommandManager.argument("startTempo", FloatArgumentType.floatArg(0.1f, 50.0f))
                                        .then(ClientCommandManager.argument("endTempo", FloatArgumentType.floatArg(0.1f, 50.0f))
                                            .then(ClientCommandManager.argument("stepTempo", FloatArgumentType.floatArg(0.1f, 10.0f))
                                                .executes(context -> {
                                                    String songName = StringArgumentType.getString(context, "song");
                                                    String mode = StringArgumentType.getString(context, "mode");
                                                    int laneCount = IntegerArgumentType.getInteger(context, "lanes");
                                                    float startTempo = FloatArgumentType.getFloat(context, "startTempo");
                                                    float endTempo = FloatArgumentType.getFloat(context, "endTempo");
                                                    float stepTempo = FloatArgumentType.getFloat(context, "stepTempo");
                                                    return handlePlayPracticeCommand(context, songName, mode, laneCount, startTempo, endTempo, stepTempo);
                                                })
                                            )
                                        )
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
                    .then(ClientCommandManager.literal("stop")
                    .executes(context -> {
                        return stopNoteBlockPlayback(context);
                    })
                )
                    .then(ClientCommandManager.literal("test-instrument")
                    .executes(context -> {
                        return testInstrumentReading(context);
                    })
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
        context.getSource().sendFeedback(Text.of("§e/bard play <song> client [lanes] §7- Ритм-игра (звуки через клиент)"));
        context.getSource().sendFeedback(Text.of("§e/bard play <song> server §7- Автоигра через нотные блоки"));
        context.getSource().sendFeedback(Text.of("§e/bard play <song> <mode> <lanes> practice <start> <end> <step> §7- Режим практики"));
        context.getSource().sendFeedback(Text.of("§e/bard list §7- Список доступных песен"));
        context.getSource().sendFeedback(Text.of("§e/bard info <song> §7- Информация о песне"));
        context.getSource().sendFeedback(Text.of("§e/bard stop §7- Остановить воспроизведение"));
        context.getSource().sendFeedback(Text.of("§e/bard refresh §7- Обновить кэш песен"));
        context.getSource().sendFeedback(Text.of("§e/bard test-instrument §7- Тестировать чтение инструментов нотных блоков"));
        context.getSource().sendFeedback(Text.of("§e/bard instrumental <song> §7- Показать инструменты и ноты в песне"));
        context.getSource().sendFeedback(Text.of("§7Режимы: §eclient §7(звуки клиента), §eserver §7(нотные блоки)"));
        context.getSource().sendFeedback(Text.of("§7Практика доступна для обоих режимов!"));
    }
    
    private static int handlePlayCommand(CommandContext<FabricClientCommandSource> context, String songName, String mode, int laneCount) {
        if (!validateMode(context, mode)) return 0;
        if (!validateSong(context, songName)) return 0;
        
        NBSSongManager.checkForUpdates();
        
        if ("server".equals(mode)) {
            return startNoteBlockPlayback(context, songName, laneCount);
        } else {
            return startClientPlayback(context, songName, laneCount);
        }
    }
    
    private static int handlePlayPracticeCommand(CommandContext<FabricClientCommandSource> context, String songName, String mode, int laneCount, float startTempo, float endTempo, float stepTempo) {
        if (!validateMode(context, mode)) return 0;
        if (!validateSong(context, songName)) return 0;
        if (!validatePracticeParams(context, startTempo, endTempo)) return 0;

        if ("server".equals(mode)) {
            context.getSource().sendFeedback(Text.of("§cРежим практики недоступен для server mode!"));
            context.getSource().sendFeedback(Text.of("§7Используйте client mode для практики"));
            return 0;
        }

        NBSSongManager.checkForUpdates();

        return startClientPracticePlayback(context, songName, laneCount, startTempo, endTempo, stepTempo);
    }
    
    private static boolean validateMode(CommandContext<FabricClientCommandSource> context, String mode) {
        if (!"client".equals(mode) && !"server".equals(mode)) {
            context.getSource().sendFeedback(Text.of("§cНеверный режим! Используйте: client или server"));
            return false;
        }
        return true;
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
    
    private static boolean validateNoteBlockCompatibility(CommandContext<FabricClientCommandSource> context, String songName, int laneCount) {
        padej.bard.noteblock.NoteBlockManager tempManager = new padej.bard.noteblock.NoteBlockManager();

        padej.bard.noteblock.CompatibilityResult result = tempManager.checkSongCompatibilityDetailed(songName, laneCount);
        
        if (!result.isCompatible()) {
            context.getSource().sendFeedback(Text.of("§cНедостаточно подходящих нотных блоков для воспроизведения песни!"));
            context.getSource().sendFeedback(Text.of("§7Требуется: " + result.getTotalRequired() + " типов нот, доступно: " + result.getTotalAvailable()));
            context.getSource().sendFeedback(Text.of("§7Найдено нотных блоков: " + result.getAvailableBlocks()));

            if (!result.getMissingNotes().isEmpty()) {
                context.getSource().sendFeedback(Text.of("§cНедостающие ноты:"));

                java.util.Map<String, java.util.List<Integer>> groupedMissing = new java.util.HashMap<>();
                for (padej.bard.noteblock.CompatibilityResult.MissingNoteInfo missing : result.getMissingNotes()) {
                    groupedMissing.computeIfAbsent(missing.getInstrumentName(), k -> new java.util.ArrayList<>())
                                  .add(missing.getNote());
                }

                for (java.util.Map.Entry<String, java.util.List<Integer>> entry : groupedMissing.entrySet()) {
                    String instrumentName = entry.getKey();
                    java.util.List<Integer> notes = entry.getValue();

                    notes.sort(Integer::compareTo);

                    StringBuilder notesStr = new StringBuilder();
                    for (int i = 0; i < notes.size(); i++) {
                        if (i > 0) notesStr.append(", ");
                        notesStr.append(notes.get(i));

                        if (i >= 4 && notes.size() > 5) {
                            notesStr.append(" и ещё ").append(notes.size() - 5);
                            break;
                        }
                    }
                    
                    context.getSource().sendFeedback(Text.of("§7  - " + instrumentName + ": ноты " + notesStr));
                }
                
                context.getSource().sendFeedback(Text.of("§7Добавьте нотные блоки с указанными инструментами и нотами"));
            }
            
            return false;
        }
        
        return true;
    }
    
    private static int startNoteBlockPlayback(CommandContext<FabricClientCommandSource> context, String songName, int laneCount) {
        context.getSource().sendFeedback(Text.of("§7Поиск подходящих нотных блоков для песни: " + songName));

        if (!validateNoteBlockCompatibility(context, songName, laneCount)) {
            return 0;
        }
        
        context.getSource().sendFeedback(Text.of("§aВсе необходимые нотные блоки найдены! Запуск ритм-игры..."));

        scheduleNoteBlockGameScreen(songName, laneCount);
        return 1;
    }
    
    private static int startClientPlayback(CommandContext<FabricClientCommandSource> context, String songName, int laneCount) {
        String lanesText = laneCount == 4 ? "4 дорожки (XCM<)" : "6 дорожек (ZXCM<>)";
        context.getSource().sendFeedback(Text.of("§aЗагружается ритм-игра: " + songName + " (" + lanesText + ")"));
        scheduleScreenOpen(songName, laneCount);
        return 1;
    }
    
    private static int startClientPracticePlayback(CommandContext<FabricClientCommandSource> context, String songName, int laneCount, float startTempo, float endTempo, float stepTempo) {
        String lanesText = laneCount == 4 ? "4 дорожки (XCM<)" : "6 дорожек (ZXCM<>)";
        context.getSource().sendFeedback(Text.of("§aЗагружается режим практики: " + songName + " (" + lanesText + ")"));
        context.getSource().sendFeedback(Text.of("§7Темп: " + startTempo + " → " + endTempo + " TPS (шаг: " + stepTempo + ")"));
        schedulePracticeScreenOpen(songName, laneCount, startTempo, endTempo, stepTempo);
        return 1;
    }
    
    private static int stopNoteBlockPlayback(CommandContext<FabricClientCommandSource> context) {
        if (NoteBlockPlayer.isPlaying()) {
            NoteBlockPlayer.stop();
            context.getSource().sendFeedback(Text.of("§aВоспроизведение остановлено"));
        } else {
            context.getSource().sendFeedback(Text.of("§7Воспроизведение не активно"));
        }
        return 1;
    }
    
    private static void scheduleNoteBlockPracticePlayback(String songName, float startTempo, float endTempo, float stepTempo) {
        new TickScheduler(5, () -> {
            NoteBlockPlayer.startPracticePlayback(songName, startTempo, endTempo, stepTempo);
        });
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
            context.getSource().sendFeedback(Text.of("§7Используйте: §e/bard play <название> <client|server> [4|6]"));
            context.getSource().sendFeedback(Text.of("§7Пример: §e/bard play mysong client 6"));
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

    private static void scheduleNoteBlockGameScreen(String songName, int laneCount) {
        new TickScheduler(10, () -> {
            MinecraftClient client = MinecraftClient.getInstance();
            client.setScreen(new RhythmGameScreen(songName, laneCount, true));
        });
    }

    private static void schedulePracticeScreenOpen(String songName, int laneCount, float startTempo, float endTempo, float stepTempo) {
        new TickScheduler(10, () -> {
            MinecraftClient client = MinecraftClient.getInstance();
            client.setScreen(new RhythmGameScreen(songName, laneCount, startTempo, endTempo, stepTempo));
        });
    }

    private static void scheduleScreenOpen(String songName, int laneCount) {
        new TickScheduler(10, () -> {
            MinecraftClient client = MinecraftClient.getInstance();
            client.setScreen(new RhythmGameScreen(songName, laneCount));
        });
    }

    private static class TickScheduler implements ClientTickEvents.EndTick {
        private int ticksRemaining;
        private final Runnable action;
        private boolean executed = false;

        public TickScheduler(int ticks, Runnable action) {
            this.ticksRemaining = ticks;
            this.action = action;
            ClientTickEvents.END_CLIENT_TICK.register(this);
        }

        @Override
        public void onEndTick(MinecraftClient client) {
            if (executed) return;

            ticksRemaining--;
            if (ticksRemaining <= 0) {
                action.run();
                executed = true;
            }
        }
    }
    
    private static int testInstrumentReading(CommandContext<FabricClientCommandSource> context) {
        context.getSource().sendFeedback(Text.of("§6Тестирование чтения инструментов нотных блоков..."));
        
        try {
            NoteBlockPlayer player = NoteBlockPlayer.getInstance();
            if (player == null) {
                context.getSource().sendFeedback(Text.of("§cОшибка: NoteBlockPlayer не инициализирован"));
                return 0;
            }
            
            NoteBlockManager manager = player.getNoteBlockManager();
            if (manager == null) {
                context.getSource().sendFeedback(Text.of("§cОшибка: NoteBlockManager недоступен в упрощенной версии"));
                return 0;
            }

            manager.testNBTReading();
            
            context.getSource().sendFeedback(Text.of("§aТестирование завершено. Проверьте консоль для подробной информации."));
            return 1;
            
        } catch (Exception e) {
            context.getSource().sendFeedback(Text.of("§cОшибка при тестировании инструментов: " + e.getMessage()));
            e.printStackTrace();
            return 0;
        }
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