package padej.bard.screen;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import padej.bard.game.LoopLine;
import padej.bard.game.Note;
import padej.bard.game.NoteParticle;
import padej.bard.game.RhythmGame;

import java.util.*;

public class RhythmGameScreen extends Screen {
    private RhythmGame game;
    private long lastUpdateTime;
    
    private static final int LANE_WIDTH = 80;
    private static final int NOTE_SIZE = 60;
    
    private static final int[] LANE_COLORS = {
        0xe91e63,
            0x2ecc71,
            0xf1c40f,
            0x34dadb,
            0xa582ed,
            0x3574f0
    };
    
    private static final String[] KEY_LABELS = {"Z", "X", "C", "M", "<", ">"};
    
    private static final Identifier[] NOTE_TEXTURES = {
        Identifier.of("bard", "textures/notes/note_0.png"),
            Identifier.of("bard", "textures/notes/note_1.png"),
            Identifier.of("bard", "textures/notes/note_2.png"),
            Identifier.of("bard", "textures/notes/note_3.png"),
            Identifier.of("bard", "textures/notes/note_4.png"),
            Identifier.of("bard", "textures/notes/note_5.png")
    };
    
    private static final Identifier[] GRAY_NOTE_TEXTURES = {
        Identifier.of("bard", "textures/notes/note_0_gs.png"),
            Identifier.of("bard", "textures/notes/note_1_gs.png"),
            Identifier.of("bard", "textures/notes/note_2_gs.png"),
            Identifier.of("bard", "textures/notes/note_3_gs.png"),
            Identifier.of("bard", "textures/notes/note_4_gs.png"),
            Identifier.of("bard", "textures/notes/note_5_gs.png")
    };
    
    private static GameOptions options = MinecraftClient.getInstance().options;
    private static int saveFPS;
    private static boolean saveVSync;

    public RhythmGameScreen() {
        super(Text.of("Rhythm Game"));
        this.game = new RhythmGame();
        this.lastUpdateTime = System.nanoTime();
    }
    
    public RhythmGameScreen(String songName) {
        this(songName, 4);
    }
    
    public RhythmGameScreen(String songName, int laneCount) {
        super(Text.of(songName != null ? "Rhythm Game - " + songName + " (" + laneCount + " lanes)" : "Rhythm Game"));
        this.game = new RhythmGame(songName, laneCount);
        this.lastUpdateTime = System.nanoTime();
    }
    
    public RhythmGameScreen(String songName, int laneCount, boolean serverMode) {
        super(Text.of(songName != null ? "Rhythm Game - " + songName + " (" + laneCount + " lanes)" + (serverMode ? " [Note Blocks]" : "") : "Rhythm Game"));
        try {
            this.game = new RhythmGame(songName, laneCount, serverMode);
            this.lastUpdateTime = System.nanoTime();
        } catch (RuntimeException e) {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null) {
                client.player.sendMessage(net.minecraft.text.Text.of("§c" + e.getMessage()), false);
                client.player.sendMessage(net.minecraft.text.Text.of("§7Добавьте больше нотных блоков с нужными инструментами и нотами"), false);
            }
            client.setScreen(null);
            return;
        }
    }
    
    public RhythmGameScreen(String songName, int laneCount, float startTempo, float endTempo, float stepTempo) {
        super(Text.of("Practice Mode - " + songName + " (" + laneCount + " lanes) - " + startTempo + "→" + endTempo + " TPS"));
        this.game = new RhythmGame(songName, laneCount, startTempo, endTempo, stepTempo);
        this.lastUpdateTime = System.nanoTime();
    }
    
    public RhythmGameScreen(String songName, int laneCount, float startTempo, float endTempo, float stepTempo, boolean serverMode) {
        super(Text.of("Practice Mode - " + songName + " (" + laneCount + " lanes) - " + startTempo + "→" + endTempo + " TPS" + (serverMode ? " [Note Blocks]" : "")));
        try {
            this.game = new RhythmGame(songName, laneCount, startTempo, endTempo, stepTempo, serverMode);
            this.lastUpdateTime = System.nanoTime();
        } catch (RuntimeException e) {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null) {
                client.player.sendMessage(net.minecraft.text.Text.of("§c" + e.getMessage()), false);
                client.player.sendMessage(net.minecraft.text.Text.of("§7Добавьте больше нотных блоков с нужными инструментами и нотами"), false);
            }
            client.setScreen(null);
            return;
        }
    }

    @Override
    protected void init() {
        super.init();
        
        if (game == null) return;

        game.setScreenWidth(this.width);

        saveFPS = options.getMaxFps().getValue();
        saveVSync = options.getEnableVsync().getValue();
        options.getMaxFps().setValue(100);
        options.getEnableVsync().setValue(false);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);

        updateGame();

        applyContinuousRotation();

        renderGameField(context);
        renderLoopLines(context);
        renderNotes(context, delta);
        renderUI(context);
    }
    
    private void updateGame() {
        if (game == null) return;

        long currentTime = System.nanoTime();
        float deltaTime = (currentTime - lastUpdateTime) / 1_000_000_000.0f;
        lastUpdateTime = currentTime;

        deltaTime = Math.min(deltaTime, 1.0f / 30.0f);

        game.update(deltaTime);

        if (game.shouldCloseScreen()) {
            this.close();
        }
    }
    
    private void renderGameField(DrawContext context) {
        if (game == null) return;

        int laneCount = game.getLaneCount();
        int startX = calculateLanesStartX(laneCount);

        for (int i = 0; i < laneCount; i++) {
            int x = startX + i * LANE_WIDTH;
            int color = getLaneColor(i, laneCount);

            Note.NoteType noteType = getNoteTypeForLaneIndex(i, laneCount);

            int backgroundColor;
            if (game.isKeyHighlighted(noteType)) {
                backgroundColor = (color & 0xFFFFFF) | 0x60000000;
            } else {
                backgroundColor = (color & 0xFFFFFF) | 0x30000000;
            }

            context.fill(x, 0, x + LANE_WIDTH - 5, this.height, backgroundColor);
        }

        int hitZoneY = (int) game.getHitZoneY();

        List<Integer> normalNotes = new ArrayList<>();
        List<Integer> highlightedNotes = new ArrayList<>();
        
        for (int i = 0; i < laneCount; i++) {
            Note.NoteType noteType = getNoteTypeForLaneIndex(i, laneCount);
            if (game.isKeyHighlighted(noteType)) {
                highlightedNotes.add(i);
            } else {
                normalNotes.add(i);
            }
        }

        for (int i : normalNotes) {
            renderHitZoneNote(context, i, startX, hitZoneY, laneCount, false);
        }

        for (int i : highlightedNotes) {
            int laneX = startX + i * LANE_WIDTH;
            int noteX = laneX + (LANE_WIDTH - NOTE_SIZE) / 2;
            int noteY = hitZoneY - NOTE_SIZE / 2;
            
            context.getMatrices().push();

            float centerX = noteX + NOTE_SIZE / 2.0f;
            float centerY = noteY + NOTE_SIZE / 2.0f;
            
            context.getMatrices().translate(centerX, centerY, 0);
            context.getMatrices().scale(1.1f, 1.1f, 1.0f);
            context.getMatrices().translate(-centerX, -centerY, 0);
            
            renderHitZoneNote(context, i, startX, hitZoneY, laneCount, true, noteX, noteY);
            
            context.getMatrices().pop();
        }

        for (int i = 0; i < laneCount; i++) {
            int x = startX + i * LANE_WIDTH + LANE_WIDTH / 2;
            String keyLabel = getLaneKeyLabel(i, laneCount);

            Note.NoteType noteType = getNoteTypeForLaneIndex(i, laneCount);

            int labelColor;
            if (game.isKeyHighlighted(noteType)) {
                labelColor = 0xFFFFFFFF;
            } else {
                labelColor = getLaneColor(i, laneCount) | 0xFF000000;
            }

            context.getMatrices().push();
            context.getMatrices().translate(x, hitZoneY + 50, 0);
            context.getMatrices().scale(2.0f, 2.0f, 1.0f);
            context.drawCenteredTextWithShadow(this.textRenderer, keyLabel, 
                                             0, 0, labelColor);
            context.getMatrices().pop();
        }
    }
    
    private void renderHitZoneNote(DrawContext context, int laneIndex, int startX, int hitZoneY, int laneCount, boolean highlighted) {
        int laneX = startX + laneIndex * LANE_WIDTH;
        int noteX = laneX + (LANE_WIDTH - NOTE_SIZE) / 2;
        int noteY = hitZoneY - NOTE_SIZE / 2;
        
        renderHitZoneNote(context, laneIndex, startX, hitZoneY, laneCount, highlighted, noteX, noteY);
    }
    
    private void renderHitZoneNote(DrawContext context, int laneIndex, int startX, int hitZoneY, int laneCount, boolean highlighted, int noteX, int noteY) {
        Note.NoteType noteType = getNoteTypeForLaneIndex(laneIndex, laneCount);
        
        try {
            int textureIndex = getTextureIndexForLane(laneIndex, laneCount, noteType);
            Identifier noteTexture = highlighted ? NOTE_TEXTURES[textureIndex] : GRAY_NOTE_TEXTURES[textureIndex];
            
            context.drawTexture(RenderLayer::getGuiTextured, noteTexture, 
                              noteX, noteY, 0, 0, NOTE_SIZE, NOTE_SIZE, NOTE_SIZE, NOTE_SIZE);
        } catch (Exception e) {
            int fallbackColor = highlighted ?
                (getLaneColor(laneIndex, laneCount) | 0xFF000000) : 
                0x80808080;
            context.fill(noteX, noteY, noteX + NOTE_SIZE, noteY + NOTE_SIZE, fallbackColor);
        }
    }
    
    private int calculateLanesStartX(int laneCount) {
        int totalLanesWidth = laneCount * LANE_WIDTH;
        return (this.width - totalLanesWidth) / 2;
    }
    
    private int getLaneColor(int laneIndex, int laneCount) {
        if (laneCount == 4) {
            return switch (laneIndex) {
                case 0 -> 0x2ecc71;
                case 1 -> 0xf1c40f;
                case 2 -> 0x34dadb;
                case 3 -> 0xa582ed;
                default -> LANE_COLORS[0];
            };
        } else {
            return LANE_COLORS[laneIndex];
        }
    }
    
    private Note.NoteType getNoteTypeForLaneIndex(int laneIndex, int laneCount) {
        if (laneCount == 4) {
            return switch (laneIndex) {
                case 0 -> Note.NoteType.X;
                case 1 -> Note.NoteType.C;
                case 2 -> Note.NoteType.M;
                case 3 -> Note.NoteType.COMMA;
                default -> Note.NoteType.X;
            };
        } else {
            return switch (laneIndex) {
                case 0 -> Note.NoteType.Z;
                case 1 -> Note.NoteType.X;
                case 2 -> Note.NoteType.C;
                case 3 -> Note.NoteType.M;
                case 4 -> Note.NoteType.COMMA;
                case 5 -> Note.NoteType.PERIOD;
                default -> Note.NoteType.Z;
            };
        }
    }
    
    private String getLaneKeyLabel(int laneIndex, int laneCount) {
        if (laneCount == 4) {
            return switch (laneIndex) {
                case 0 -> "X";
                case 1 -> "C";
                case 2 -> "M";
                case 3 -> "<";
                default -> "?";
            };
        } else {
            return KEY_LABELS[laneIndex];
        }
    }
    
    private int getTextureIndexForLane(int laneIndex, int laneCount, Note.NoteType noteType) {
        if (laneCount == 4) {
            return switch (laneIndex) {
                case 0 -> 1;
                case 1 -> 2;
                case 2 -> 3;
                case 3 -> 4;
                default -> 1;
            };
        } else {
            return noteType.getLane();
        }
    }
    
    private int getLaneIndexForNoteType(Note.NoteType noteType, int laneCount) {
        if (laneCount == 4) {
            return switch (noteType) {
                case X -> 0;
                case C -> 1;
                case M -> 2;
                case COMMA -> 3;
                default -> 0;
            };
        } else {
            return noteType.getLane();
        }
    }
    
    private void renderLoopLines(DrawContext context) {
        if (game == null) return;

        int laneCount = game.getLaneCount();
        int startX = calculateLanesStartX(laneCount);
        int totalWidth = laneCount * LANE_WIDTH - 5;
        
        for (LoopLine loopLine : game.getLoopLines()) {
            if (loopLine.shouldRemove()) continue;
            
            float lineY = loopLine.getCurrentY();
            int renderY = Math.round(lineY);

            int baseColor = loopLine.getColor();
            float alpha = loopLine.getAlpha();

            int alphaValue = Math.round(alpha * 255);
            int colorWithAlpha = (baseColor & 0x00FFFFFF) | (alphaValue << 24);

            context.fill(startX, renderY, startX + totalWidth, renderY + 1, colorWithAlpha);
        }
    }
    
    private void renderNotes(DrawContext context, float delta) {
        if (game == null) return;

        int laneCount = game.getLaneCount();
        int startX = calculateLanesStartX(laneCount);

        List<Note> normalNotes = new ArrayList<>();
        List<Note> disappearingNotes = new ArrayList<>();
        
        for (Note note : game.getNotes()) {
            if (note.shouldRemove()) continue;
            
            if (note.isDisappearing()) {
                disappearingNotes.add(note);
            } else {
                normalNotes.add(note);
            }
        }

        renderNormalNotesBatch(context, normalNotes, startX, laneCount);

        renderDisappearingNotesBatch(context, disappearingNotes, startX, laneCount);

        renderParticles(context, delta);
    }
    
    private void renderNormalNotesBatch(DrawContext context, List<Note> notes, int startX, int laneCount) {
        for (Note note : notes) {
            int laneX = startX + getLaneIndexForNoteType(note.getType(), laneCount) * LANE_WIDTH;
            int noteX = laneX + (LANE_WIDTH - NOTE_SIZE) / 2;
            int renderY = Math.round(note.getCurrentY());

            renderNoteWithAlpha(context, note, noteX, renderY, 1.0f, laneCount);
        }
    }
    
    private void renderDisappearingNotesBatch(DrawContext context, List<Note> notes, int startX, int laneCount) {
        Map<Float, List<Note>> scaleGroups = new HashMap<>();
        
        for (Note note : notes) {
            float scale = note.getScale();
            scaleGroups.computeIfAbsent(scale, k -> new ArrayList<>()).add(note);
        }

        for (Map.Entry<Float, List<Note>> entry : scaleGroups.entrySet()) {
            float scale = entry.getKey();
            List<Note> scaleNotes = entry.getValue();
            
            if (Math.abs(scale - 1.0f) < 0.001f) {
                for (Note note : scaleNotes) {
                    int laneX = startX + getLaneIndexForNoteType(note.getType(), laneCount) * LANE_WIDTH;
                    int noteX = laneX + (LANE_WIDTH - NOTE_SIZE) / 2;
                    int renderY = Math.round(note.getCurrentY());
                    
                    renderNoteWithAlpha(context, note, noteX, renderY, note.getAlpha(), laneCount);
                }
            } else {
                for (Note note : scaleNotes) {
                    int laneX = startX + getLaneIndexForNoteType(note.getType(), laneCount) * LANE_WIDTH;
                    int noteX = laneX + (LANE_WIDTH - NOTE_SIZE) / 2;
                    int renderY = Math.round(note.getCurrentY());
                    
                    context.getMatrices().push();

                    float centerX = noteX + NOTE_SIZE / 2.0f;
                    float centerY = renderY + NOTE_SIZE / 2.0f;
                    
                    context.getMatrices().translate(centerX, centerY, 0);
                    context.getMatrices().scale(scale, scale, 1.0f);
                    context.getMatrices().translate(-centerX, -centerY, 0);
                    
                    renderNoteWithAlpha(context, note, noteX, renderY, note.getAlpha(), laneCount);
                    
                    context.getMatrices().pop();
                }
            }
        }
    }
    
    private void renderNoteWithAlpha(DrawContext context, Note note, int noteX, int renderY, float alpha, int laneCount) {
        try {
            int laneIndex = getLaneIndexForNoteType(note.getType(), laneCount);
            int textureIndex = getTextureIndexForLane(laneIndex, laneCount, note.getType());
            Identifier noteTexture = NOTE_TEXTURES[textureIndex];
            
            if (alpha < 1.0f) {
                int color = note.getType().getColor();
                int alphaColor = ((int)(alpha * 255) << 24) | (color & 0xFFFFFF);
                context.fill(noteX, renderY, noteX + NOTE_SIZE, renderY + NOTE_SIZE, alphaColor);
            } else {
                context.drawTexture(RenderLayer::getGuiTextured, noteTexture,
                                  noteX, renderY, 0, 0, NOTE_SIZE, NOTE_SIZE, NOTE_SIZE, NOTE_SIZE);
            }
        } catch (Exception e) {
            int color = note.getType().getColor();
            int alphaColor = ((int)(alpha * 255) << 24) | (color & 0xFFFFFF);
            context.fill(noteX, renderY, noteX + NOTE_SIZE, renderY + NOTE_SIZE, alphaColor);
        }
    }
    
    private void renderParticles(DrawContext context, float delta) {
        Map<String, List<NoteParticle>> particleGroups = new HashMap<>();
        
        for (NoteParticle particle : game.getParticles()) {
            String groupKey = particle.getColorWithAlpha() + "_" + particle.getSize();
            particleGroups.computeIfAbsent(groupKey, k -> new ArrayList<>()).add(particle);
        }

        for (List<NoteParticle> group : particleGroups.values()) {
            if (group.isEmpty()) continue;

            NoteParticle firstParticle = group.get(0);
            int color = firstParticle.getColorWithAlpha();
            int size = firstParticle.getSize();

            for (NoteParticle particle : group) {
                int x = Math.round(particle.getX());
                int y = Math.round(particle.getY());

                context.fill(x - size/2, y - size/2, x + size/2, y + size/2, color);
            }
        }
    }
    
    private void renderUI(DrawContext context) {
        if (game == null) return;

        context.drawTextWithShadow(this.textRenderer, "Score: " + game.getScore(),
                                 10, 10, 0xFFFFFFFF);

        if (game.getCombo() > 0) {
            context.drawTextWithShadow(this.textRenderer, "Combo: " + game.getCombo(), 
                                     10, 25, 0xFFFFFF00);
        }

        int yOffset = 45;
        if (game.isPracticeMode()) {
            context.drawTextWithShadow(this.textRenderer, game.getPracticeModeInfo(), 
                                     10, yOffset, 0xFF00FFFF);
            yOffset += 15;
            context.drawTextWithShadow(this.textRenderer, "Loop: " + game.getCurrentLoopNumber(), 
                                     10, yOffset, 0xFFFFFF88);
            yOffset += 15;
        }

        if (game.isAutoMode()) {
            context.drawTextWithShadow(this.textRenderer, "AUTO MODE: ON", 
                                     10, yOffset, 0xFF00FF00);
            yOffset += 15;
        }

        if (game.isServerMode()) {
            context.drawTextWithShadow(this.textRenderer, "NOTE BLOCKS MODE: ON", 
                                     10, yOffset, 0xFFFFAA00);
            yOffset += 15;
        }

        context.drawTextWithShadow(this.textRenderer, "Perfect: " + game.getPerfectHits(),
                                 10, yOffset, 0xFF00FF00);
        context.drawTextWithShadow(this.textRenderer, "Good: " + game.getGoodHits(), 
                                 10, yOffset + 15, 0xFFFFFF00);
        context.drawTextWithShadow(this.textRenderer, "OK: " + game.getOkHits(), 
                                 10, yOffset + 30, 0xFFFF8800);
        context.drawTextWithShadow(this.textRenderer, "Miss: " + game.getMissedHits(), 
                                 10, yOffset + 45, 0xFFFF0000);

        String instructionText = game.getLaneCount() == 4 ?
            "Press X, C, M, < when notes reach the gray notes!" :
            "Press Z, X, C, M, <, > when notes reach the gray notes!";
        
        if (game.isServerMode()) {
            instructionText += " (Sounds via Note Blocks)";
        }
        
        context.drawCenteredTextWithShadow(this.textRenderer, instructionText,
                                         this.width / 2, this.height - 45, 0xFFFFFFFF);

        if (!game.isServerMode()) {
            context.drawCenteredTextWithShadow(this.textRenderer,
                                             "Press R to restart current cycle | Press A to toggle auto mode",
                                             this.width / 2, this.height - 30, 0xFFFFFF88);
        } else {
            context.drawCenteredTextWithShadow(this.textRenderer,
                                             "Press A to toggle auto mode",
                                             this.width / 2, this.height - 30, 0xFFFFFF88);
        }

        context.drawCenteredTextWithShadow(this.textRenderer,
                                         "Press ESC to exit",
                                         this.width / 2, this.height - 15, 0xFFAAAAAA);
    }

    private void applyContinuousRotation() {
        if (game == null || !game.isServerMode()) {
            return;
        }

        Object noteBlockManagerObj = game.getNoteBlockManager();
        if (noteBlockManagerObj instanceof padej.bard.noteblock.NoteBlockManager) {
            padej.bard.noteblock.NoteBlockManager noteBlockManager =
                (padej.bard.noteblock.NoteBlockManager) noteBlockManagerObj;

            try {
                java.lang.reflect.Field rotationControllerField =
                    padej.bard.noteblock.NoteBlockManager.class.getDeclaredField("rotationController");
                rotationControllerField.setAccessible(true);
                padej.bard.noteblock.rotation.RotationController rotationController =
                    (padej.bard.noteblock.rotation.RotationController) rotationControllerField.get(noteBlockManager);

                if (rotationController != null && rotationController.isContinuousRotationActive()) {
                    MinecraftClient client = MinecraftClient.getInstance();
                    if (client.player != null) {
                        float currentYaw = rotationController.getCurrentYaw(client.player.getYaw());
                        float currentPitch = rotationController.getCurrentPitch(client.player.getPitch());

                        client.player.setYaw(currentYaw);
                        client.player.setPitch(currentPitch);
                    }
                }
            } catch (Exception e) {
                System.out.println("DEBUG: Error applying continuous rotation: " + e.getMessage());
            }
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.close();
            return true;
        }

        if (game == null) return super.keyPressed(keyCode, scanCode, modifiers);

        if (keyCode == GLFW.GLFW_KEY_R && !game.isServerMode()) {
            game.restartCurrentCycle();
            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_A) {
            game.toggleAutoMode();
            return true;
        }

        boolean handled = game.handleKeyPress(keyCode);
        if (handled) {
            return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public void close() {
        options.getMaxFps().setValue(saveFPS);
        options.getEnableVsync().setValue(saveVSync);

        // Останавливаем движение персонажа при закрытии экрана
        if (game != null && game.isServerMode()) {
            Object noteBlockManagerObj = game.getNoteBlockManager();
            if (noteBlockManagerObj instanceof padej.bard.noteblock.NoteBlockManager) {
                padej.bard.noteblock.NoteBlockManager noteBlockManager =
                    (padej.bard.noteblock.NoteBlockManager) noteBlockManagerObj;
                noteBlockManager.stopMovement();
            }
        }

        super.close();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
