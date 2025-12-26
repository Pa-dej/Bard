package padej.bard.screen;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import padej.bard.game.GameLogic;
import padej.bard.game.GameState;
import padej.bard.game.Note;
import padej.bard.game.RenderFunctions;

public class RhythmGameScreen extends Screen {
    private GameState state;
    private int tickCounter = 0;

    public RhythmGameScreen() {
        super(Text.of("Rhythm Game"));
        this.state = GameState.initial();
    }

    @Override
    public void tick() {
        tickCounter++;
        float deltaTime = 0.05f;

        state = switch (state.phase()) {
            case COUNTDOWN -> GameLogic.updateCountdown(state, deltaTime);
            case PLAYING -> GameLogic.updateNotes(state);
            case FINISHED -> state;
        };
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);

        if (state.phase() == GameState.GamePhase.COUNTDOWN) {
            RenderFunctions.renderCountdown(
                context,
                this.width,
                this.height,
                state.countdownTimer()
            );
        } else if (state.phase() == GameState.GamePhase.PLAYING) {
            RenderFunctions.renderLanes(context, this.height, state.keyStates());
            RenderFunctions.renderHitZone(context);
            RenderFunctions.renderNotes(context, state.notes(), delta);
            RenderFunctions.renderLaneLabels(context, this.height);
            RenderFunctions.renderScore(context, state.score(), state.combo());
        }

        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        Note.NoteType noteType = Note.NoteType.fromKeyCode(keyCode);

        if (noteType != null) {
            state = GameLogic.handleKeyPress(state, noteType);
            state = GameLogic.updateKeyState(state, noteType.getLane(), true);
            return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        Note.NoteType noteType = Note.NoteType.fromKeyCode(keyCode);

        if (noteType != null) {
            state = GameLogic.updateKeyState(state, noteType.getLane(), false);
            return true;
        }

        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public void close() {
        super.close();
    }
}
