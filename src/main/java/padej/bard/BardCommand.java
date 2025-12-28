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
import padej.bard.screen.RhythmGameScreen;
import padej.bard.noteblock.NoteBlockPlayer;

import java.util.List;

public class BardCommand {
    // Провайдер автодополнения для названий песен
    private static final SuggestionProvider<FabricClientCommandSource> SONG_SUGGESTIONS = (context, builder) -> {
        List<String> songs = NBSSongManager.getAvailableSongs();
        for (String song : songs) {
            builder.suggest(song);
        }
        return builder.buildFuture();
    };
    
    // Провайдер автодополнения для режимов воспроизведения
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
                    // Команда без аргументов - показываем помощь
                    showHelp(context);
                    return 1;
                })
                // /bard play <song> <client|server> [lanes] [practice args]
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
                // /bard stop - останавливает воспроизведение через нотные блоки
                .then(ClientCommandManager.literal("stop")
                    .executes(context -> {
                        return stopNoteBlockPlayback(context);
                    })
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
        
        NBSSongManager.checkForUpdates();
        
        if ("server".equals(mode)) {
            return startNoteBlockPracticePlayback(context, songName, laneCount, startTempo, endTempo, stepTempo);
        } else {
            return startClientPracticePlayback(context, songName, laneCount, startTempo, endTempo, stepTempo);
        }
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
    
    /**
     * НОВОЕ: Проверяет совместимость песни с доступными нотными блоками
     */
    private static boolean validateNoteBlockCompatibility(CommandContext<FabricClientCommandSource> context, String songName, int laneCount) {
        // Создаем временный менеджер нотных блоков для проверки
        padej.bard.noteblock.NoteBlockManager tempManager = new padej.bard.noteblock.NoteBlockManager();
        
        // Получаем детальную информацию о совместимости
        padej.bard.noteblock.CompatibilityResult result = tempManager.checkSongCompatibilityDetailed(songName, laneCount);
        
        if (!result.isCompatible()) {
            context.getSource().sendFeedback(Text.of("§cНедостаточно подходящих нотных блоков для воспроизведения песни!"));
            context.getSource().sendFeedback(Text.of("§7Требуется: " + result.getTotalRequired() + " типов нот, доступно: " + result.getTotalAvailable()));
            context.getSource().sendFeedback(Text.of("§7Найдено нотных блоков: " + result.getAvailableBlocks()));
            
            // Показываем список недостающих нот
            if (!result.getMissingNotes().isEmpty()) {
                context.getSource().sendFeedback(Text.of("§cНедостающие ноты:"));
                
                // Группируем по инструментам для более читаемого вывода
                java.util.Map<String, java.util.List<Integer>> groupedMissing = new java.util.HashMap<>();
                for (padej.bard.noteblock.CompatibilityResult.MissingNoteInfo missing : result.getMissingNotes()) {
                    groupedMissing.computeIfAbsent(missing.getInstrumentName(), k -> new java.util.ArrayList<>())
                                  .add(missing.getNote());
                }
                
                // Выводим сгруппированную информацию
                for (java.util.Map.Entry<String, java.util.List<Integer>> entry : groupedMissing.entrySet()) {
                    String instrumentName = entry.getKey();
                    java.util.List<Integer> notes = entry.getValue();
                    
                    // Сортируем ноты для лучшего отображения
                    notes.sort(Integer::compareTo);
                    
                    // Формируем строку с нотами
                    StringBuilder notesStr = new StringBuilder();
                    for (int i = 0; i < notes.size(); i++) {
                        if (i > 0) notesStr.append(", ");
                        notesStr.append(notes.get(i));
                        
                        // Ограничиваем количество показываемых нот чтобы не спамить чат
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
        
        // НОВОЕ: Проверяем совместимость ДО открытия экрана
        if (!validateNoteBlockCompatibility(context, songName, laneCount)) {
            return 0; // Не открываем экран если нет подходящих блоков
        }
        
        context.getSource().sendFeedback(Text.of("§aВсе необходимые нотные блоки найдены! Запуск ритм-игры..."));
        
        // Запускаем ритм-игру с режимом нотных блоков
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
    
    private static int startNoteBlockPracticePlayback(CommandContext<FabricClientCommandSource> context, String songName, int laneCount, float startTempo, float endTempo, float stepTempo) {
        context.getSource().sendFeedback(Text.of("§7Поиск подходящих нотных блоков для режима практики: " + songName));
        context.getSource().sendFeedback(Text.of("§7Темп: " + startTempo + " → " + endTempo + " TPS (шаг: " + stepTempo + ")"));
        
        // НОВОЕ: Проверяем совместимость ДО открытия экрана
        if (!validateNoteBlockCompatibility(context, songName, laneCount)) {
            return 0; // Не открываем экран если нет подходящих блоков
        }
        
        context.getSource().sendFeedback(Text.of("§aВсе необходимые нотные блоки найдены! Запуск режима практики..."));
        
        // Запускаем ритм-игру с режимом нотных блоков и практикой
        scheduleNoteBlockPracticeGameScreen(songName, laneCount, startTempo, endTempo, stepTempo);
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
            client.setScreen(new RhythmGameScreen(songName, laneCount, true)); // true = server mode
        });
    }
    
    private static void scheduleNoteBlockPracticeGameScreen(String songName, int laneCount, float startTempo, float endTempo, float stepTempo) {
        new TickScheduler(10, () -> {
            MinecraftClient client = MinecraftClient.getInstance();
            client.setScreen(new RhythmGameScreen(songName, laneCount, startTempo, endTempo, stepTempo, true)); // true = server mode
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
}