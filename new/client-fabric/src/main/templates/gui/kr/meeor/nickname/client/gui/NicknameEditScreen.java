package kr.meeor.nickname.client.gui;

import kr.meeor.nickname.client.network.NicknameClientNetwork;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.@graphicsClass@;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.narration.NarrationElementOutput;
@renderLayerImport@
@mouseEventImport@
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.@identifierClass@;

public final class NicknameEditScreen extends Screen {
    private static final @identifierClass@ BACKGROUND_TEXTURE = @identifierClass@.tryParse("bbnicknames:textures/gui/nickname_background.png");
    private static final int BACKGROUND_WIDTH = 2172;
    private static final int BACKGROUND_HEIGHT = 724;
    private static final int BACKGROUND_CONTENT_X = 455;
    private static final int BACKGROUND_CONTENT_Y = 159;
    private static final int BACKGROUND_CONTENT_WIDTH = 1263;
    private static final int BACKGROUND_CONTENT_HEIGHT = 404;
    private static final double MAX_SCREEN_WIDTH = 0.72D;
    private static final double MAX_SCREEN_HEIGHT = 0.46D;
    private static final double GUI_SIZE_MULTIPLIER = 0.5D;
    private static final double INPUT_X = 0.055D;
    private static final double INPUT_Y = 0.525D;
    private static final double INPUT_WIDTH = 0.640D;
    private static final double INPUT_HEIGHT = 0.250D;
    private static final double BUTTON_X = 0.720D;
    private static final double BUTTON_Y = 0.525D;
    private static final double BUTTON_WIDTH = 0.245D;
    private static final double BUTTON_HEIGHT = 0.250D;

    private final long requestId;
    private EditBox input;
    private boolean submitted;

    public NicknameEditScreen(long requestId) {
        super(Component.literal("닉네임 변경"));
        this.requestId = requestId;
    }

    public long requestId() {
        return requestId;
    }

    public static void open(long requestId) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> minecraft@screenOwner@.setScreen(new NicknameEditScreen(requestId)));
    }

    public static void closeFromServer(long requestId) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft@currentScreen@ instanceof NicknameEditScreen screen && screen.requestId == requestId) {
                minecraft@screenOwner@.setScreen(null);
            }
        });
    }

    @Override
    protected void init() {
        Bounds panel = panelBounds();
        Bounds inputBounds = relativeBounds(panel, INPUT_X, INPUT_Y, INPUT_WIDTH, INPUT_HEIGHT);
        Bounds buttonBounds = relativeBounds(panel, BUTTON_X, BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT);

        input = new EditBox(font, inputBounds.x(), inputBounds.y(), inputBounds.width(), inputBounds.height(), Component.literal(""));
        input.setMaxLength(64);
        addRenderableWidget(input);
        addRenderableWidget(new GreenConfirmButton(font, buttonBounds, Component.literal("확인"), this::submit));
        setInitialFocus(input);
    }

    @Override
    public void @renderMethod@(@graphicsClass@ graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0x4D000000);
        Bounds panel = panelBounds();
        graphics.blit(
                @blitArguments@
        );
        super.@renderMethod@(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (!submitted) {
            NicknameClientNetwork.sendGuiClosed(requestId);
        }
        super.onClose();
    }

    private void submit() {
        if (submitted) {
            return;
        }
        submitted = true;
        NicknameClientNetwork.sendNicknameSubmit(requestId, input == null ? "" : input.getValue());
    }

    private Bounds panelBounds() {
        double guiScale = Math.max(1.0D, Minecraft.getInstance().getWindow().getGuiScale());
        double scale = Math.min(width * MAX_SCREEN_WIDTH / BACKGROUND_CONTENT_WIDTH, height * MAX_SCREEN_HEIGHT / BACKGROUND_CONTENT_HEIGHT)
                / Math.sqrt(guiScale)
                * GUI_SIZE_MULTIPLIER;
        int panelWidth = Math.max(95, (int) Math.round(BACKGROUND_CONTENT_WIDTH * scale));
        int panelHeight = Math.max(31, (int) Math.round(BACKGROUND_CONTENT_HEIGHT * scale));
        return new Bounds((width - panelWidth) / 2, (height - panelHeight) / 2, panelWidth, panelHeight);
    }

    private static Bounds relativeBounds(Bounds parent, double x, double y, double width, double height) {
        int widgetX = parent.x() + (int) Math.round(parent.width() * x);
        int widgetY = parent.y() + (int) Math.round(parent.height() * y);
        int widgetWidth = Math.max(20, (int) Math.round(parent.width() * width));
        int widgetHeight = Math.max(20, (int) Math.round(parent.height() * height));
        return new Bounds(widgetX, widgetY, widgetWidth, widgetHeight);
    }

    private record Bounds(int x, int y, int width, int height) {
    }

    private static final class GreenConfirmButton extends AbstractWidget {
        private final Font font;
        private final Runnable onPress;

        private GreenConfirmButton(Font font, Bounds bounds, Component message, Runnable onPress) {
            super(bounds.x(), bounds.y(), bounds.width(), bounds.height(), message);
            this.font = font;
            this.onPress = onPress;
        }

        @Override
        protected void @widgetMethod@(@graphicsClass@ graphics, int mouseX, int mouseY, float partialTick) {
            int fill = isHoveredOrFocused() ? 0xFF55CC22 : 0xFF43AA19;
            int top = isHoveredOrFocused() ? 0xFF7EE845 : 0xFF64D12E;
            int bottom = isHoveredOrFocused() ? 0xFF248A10 : 0xFF1D710D;
            int right = getX() + getWidth();
            int bottomEdge = getY() + getHeight();
            graphics.fill(getX(), getY(), right, bottomEdge, 0xFF050505);
            graphics.fill(getX() + 2, getY() + 2, right - 2, bottomEdge - 2, fill);
            graphics.fill(getX() + 4, getY() + 4, right - 4, getY() + Math.max(5, getHeight() / 3), top);
            graphics.fill(getX() + 4, getY() + Math.max(5, getHeight() / 2), right - 4, bottomEdge - 4, bottom);

            int textY = getY() + (getHeight() - 8) / 2;
            graphics.@centeredText@(font, getMessage(), getX() + getWidth() / 2, textY, 0xFFFFFFFF);
        }

        @Override
        public void onClick(@clickArguments@) {
            onPress.run();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
