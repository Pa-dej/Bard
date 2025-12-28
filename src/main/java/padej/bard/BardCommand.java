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
    
    public static void register(
            CommandDispatcher<FabricClientCommandSource> dispatcher,
            CommandRegistryAccess registryAccess
    ) {
        dispatcher.register(
            ClientCommandManager.literal("bard")
                .executes(context -> {
                    // Команда без аргументов - запускает игру с дефолтными паттернами
                    scheduleScreenOpen(null, 4);
                    return 1;
                })
                .then(ClientCommandManager.argument("song", StringArgumentType.string())
                    .suggests(SONG_SUGGESTIONS) // Добавляем автодополнение
                    .executes(context -> {
                        String songName = StringArgumentType.getString(context, "song");
                        return handleSongCommand(context, songName, 4); // По умолчанию 4 дорожки
                    })
                    .then(ClientCommandManager.argument("lanes", IntegerArgumentType.integer(4, 6))
                        .executes(context -> {
                            String songName = StringArgumentType.getString(context, "song");
                            int laneCount = IntegerArgumentType.getInteger(context, "lanes");
                            return handleSongCommand(context, songName, laneCount);
                        })
                        .then(ClientCommandManager.literal("practice")
                            .then(ClientCommandManager.argument("startTempo", FloatArgumentType.floatArg(0.1f, 50.0f))
                                .then(ClientCommandManager.argument("endTempo", FloatArgumentType.floatArg(0.1f, 50.0f))
                                    .then(ClientCommandManager.argument("stepTempo", FloatArgumentType.floatArg(0.1f, 10.0f))
                                        .executes(context -> {
                                            String songName = StringArgumentType.getString(context, "song");
                                            int laneCount = IntegerArgumentType.getInteger(context, "lanes");
                                            float startTempo = FloatArgumentType.getFloat(context, "startTempo");
                                            float endTempo = FloatArgumentType.getFloat(context, "endTempo");
                                            float stepTempo = FloatArgumentType.getFloat(context, "stepTempo");
                                            return handlePracticeCommand(context, songName, laneCount, startTempo, endTempo, stepTempo);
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
                        .suggests(SONG_SUGGESTIONS) // Добавляем автодополнение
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
                        .suggests(SONG_SUGGESTIONS) // Добавляем автодополнение
                        .executes(context -> {
                            String songName = StringArgumentType.getString(context, "song");
                            return refreshSong(context, songName);
                        })
                    )
                )
        );
    }
    
    private static int handleSongCommand(CommandContext<FabricClientCommandSource> context, String songName, int laneCount) {
        // Автоматически проверяем обновления перед загрузкой
        NBSSongManager.checkForUpdates();
        
        if (!NBSSongManager.songExists(songName)) {
            context.getSource().sendFeedback(Text.of("§cПесня '" + songName + "' не найдена!"));
            context.getSource().sendFeedback(Text.of("§7Используйте §e/bard list§7 для просмотра доступных песен"));
            return 0;
        }
        
        String lanesText = laneCount == 4 ? "4 дорожки (XCM<)" : "6 дорожек (ZXCM<>)";
        context.getSource().sendFeedback(Text.of("§aЗагружается песня: " + songName + " (" + lanesText + ")"));
        scheduleScreenOpen(songName, laneCount);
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
            context.getSource().sendFeedback(Text.of("§7Используйте: §e/bard <название> [4|6]"));
            context.getSource().sendFeedback(Text.of("§7Пример: §e/bard mysong 6 §7(6 дорожек)"));
            context.getSource().sendFeedback(Text.of("§7Обновить кэш: §e/bard refresh"));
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

    private static int handlePracticeCommand(CommandContext<FabricClientCommandSource> context, String songName, int laneCount, float startTempo, float endTempo, float stepTempo) {
        // Автоматически проверяем обновления перед загрузкой
        NBSSongManager.checkForUpdates();
        
        if (!NBSSongManager.songExists(songName)) {
            context.getSource().sendFeedback(Text.of("§cПесня '" + songName + "' не найдена!"));
            context.getSource().sendFeedback(Text.of("§7Используйте §e/bard list§7 для просмотра доступных песен"));
            return 0;
        }
        
        // Валидация параметров
        if (startTempo > endTempo) {
            context.getSource().sendFeedback(Text.of("§cНачальный темп не может быть больше конечного!"));
            return 0;
        }
        
        String lanesText = laneCount == 4 ? "4 дорожки (XCM<)" : "6 дорожек (ZXCM<>)";
        context.getSource().sendFeedback(Text.of("§aЗагружается режим практики: " + songName + " (" + lanesText + ")"));
        context.getSource().sendFeedback(Text.of("§7Темп: " + startTempo + " → " + endTempo + " TPS (шаг: " + stepTempo + ")"));
        
        schedulePracticeScreenOpen(songName, laneCount, startTempo, endTempo, stepTempo);
        return 1;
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
