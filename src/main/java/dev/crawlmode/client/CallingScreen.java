package dev.crawlmode.client;

import dev.crawlmode.CrawlMode;
import dev.crawlmode.calling.Passives;
import dev.crawlmode.engine.LootItem;
import dev.crawlmode.engine.calling.Calling;
import dev.crawlmode.engine.calling.CallingView;
import dev.crawlmode.engine.calling.Gift;
import dev.crawlmode.engine.calling.Improvement;
import dev.crawlmode.magic.Magic;
import dev.crawlmode.network.ChooseCallingPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

final class CallingScreen extends Screen {
    private static final int TICKS_BEFORE_A_CLICK_COUNTS = 12;
    private static final int HEADER_BACKGROUND = 0xF0181622;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int QUIET_TEXT = 0xFFB4B4C0;
    private static final int REASON_TEXT = 0xFFFFD04A;
    private static final int STAT_TEXT = 0xFF8CE68C;
    private static final int SCROLL_BAR = 0xFF9090A0;
    private static final int COLOUR_BAR_END = 6;

    private final List<Button> buttons = new ArrayList<>();
    private int openFor;
    private int scroll;
    private CallingLayout layout;

    private final List<Card> cards;

    private sealed interface Card {
        String id();

        Calling calling();

        record Offer(Calling calling, String reason) implements Card {
            @Override
            public String id() {
                return calling.id();
            }
        }

        record Growth(Calling calling, Improvement improvement) implements Card {
            @Override
            public String id() {
                return improvement.id();
            }
        }
    }

    CallingScreen() {
        super(Component.translatable(CallingClient.view() instanceof CallingView.Growing
                ? "screen.crawlmode.calling.grow" : "screen.crawlmode.calling"));
        cards = cards(CallingClient.view());
    }

    private static List<Card> cards(CallingView view) {
        return switch (view) {
            case CallingView.Choosing choosing -> choosing.offers().stream().flatMap(offer -> Passives.rules().find(offer.calling())
                    .<Card>map(calling -> new Card.Offer(calling, offer.reason())).stream()).toList();
            case CallingView.Growing ignored -> CallingClient.calling().stream().flatMap(calling -> calling.improvements().stream()
                    .<Card>map(improvement -> new Card.Growth(calling, improvement))).toList();
            case CallingView.None ignored -> List.of();
            case CallingView.Called ignored -> List.of();
            case CallingView.Grown ignored -> List.of();
        };
    }

    private static CallingLayout.Words words(Card card) {
        Calling calling = card.calling();
        return switch (card) {
            case Card.Offer offer -> {
                List<Component> stats = new ArrayList<>();
                calling.stats().forEach((stat, change) -> stats.add(Component.translatable("screen.crawlmode.calling.stat", change,
                        Component.translatable("stat.crawlmode." + stat.key() + ".name"))));
                List<CallingLayout.Part> parts = List.of(
                        part(CallingLayout.Kind.REASON,
                                Component.translatable("screen.crawlmode.calling.because", offer.reason())),
                        part(CallingLayout.Kind.TEXT, Component.literal(calling.text())),
                        part(CallingLayout.Kind.STATS, stats.stream()
                                .reduce((one, other) -> Component.empty().append(one).append(", ").append(other))
                                .orElse(Component.empty())));
                yield switch (calling.gift()) {
                    case Gift.Spell spell -> new CallingLayout.Words(calling.name(), parts, 1, Magic.rules().find(spell.id())
                            .map(known -> Component.translatable("screen.crawlmode.calling.gift.spell", known.name()).getString()));
                    case Gift.Items items -> new CallingLayout.Words(calling.name(), parts, items.items().size(),
                            items.items().size() == 1
                                    ? Optional.of(stack(items.items().getFirst()).getHoverName().getString()) : Optional.empty());
                };
            }
            case Card.Growth growth -> new CallingLayout.Words(growth.improvement().name(), List.of(
                    part(CallingLayout.Kind.TEXT, Component.literal(growth.improvement().text())),
                    part(CallingLayout.Kind.QUIET, Component.translatable("screen.crawlmode.calling.until_now", calling.text()))),
                    0, Optional.empty());
        };
    }

    private static CallingLayout.Part part(CallingLayout.Kind kind, Component text) {
        return new CallingLayout.Part(kind, text.getString());
    }

    private static ItemStack stack(LootItem item) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(item.id())), item.count());
    }

    @Override
    protected void init() {
        buttons.clear();
        layout = CallingLayout.of(width, height, cards.stream().map(CallingScreen::words).toList(), font::width);
        scroll = layout.scrolled(scroll, 0);
        for (int i = 0; i < cards.size(); i++) {
            String id = cards.get(i).id();
            buttons.add(addRenderableWidget(Button.builder(Component.translatable("screen.crawlmode.calling.choose"),
                            button -> ClientPacketDistributor.sendToServer(new ChooseCallingPayload(id)))
                    .bounds(layout.cardLeft(i) + CallingLayout.PADDING, layout.top() + layout.buttonTop(),
                            layout.cardWidth() - 2 * CallingLayout.PADDING, CallingLayout.BUTTON_HEIGHT)
                    .build()));
        }
        refreshButtons();
    }

    private void refreshButtons() {
        buttons.forEach(button -> button.active = openFor >= TICKS_BEFORE_A_CLICK_COUNTS);
    }

    @Override
    public void tick() {
        openFor++;
        refreshButtons();
        if (!cards.equals(cards(CallingClient.view()))) {
            minecraft.gui.setScreen(null);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        int headerTop = layout.top() - CallingLayout.HEADER;
        graphics.fill(layout.left(), headerTop, layout.left() + layout.width(), layout.top() - 2, HEADER_BACKGROUND);
        graphics.centeredText(font, title, width / 2, headerTop + 3, TEXT);
        graphics.centeredText(font, Component.translatable("screen.crawlmode.calling.time", CallingClient.secondsLeft()), width / 2,
                headerTop + 14, REASON_TEXT);
        for (int i = 0; i < cards.size(); i++) {
            drawCard(graphics, cards.get(i), layout.faces().get(i), layout.cardLeft(i));
        }
    }

    private void drawCard(GuiGraphicsExtractor graphics, Card card, CallingLayout.Face face, int left) {
        Calling calling = card.calling();
        int top = layout.top();
        int cardWidth = layout.cardWidth();
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, CharacterSheetScreen.PANEL, left, top, cardWidth, layout.cardHeight());
        graphics.fill(left + 4, top + 4, left + cardWidth - 4, top + COLOUR_BAR_END, ARGB.opaque(calling.colour()));
        graphics.enableScissor(left, top + COLOUR_BAR_END, left + cardWidth, top + layout.bodyBottom());
        int from = top - scroll;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, CallingClient.icon(calling),
                left + (cardWidth - CallingLayout.ICON) / 2, from + CallingLayout.ICON_TOP, CallingLayout.ICON, CallingLayout.ICON);
        for (CallingLayout.Line line : face.lines()) {
            int colour = switch (line.kind()) {
                case NAME -> Mesh.mix(calling.colour(), TEXT, 0.4F);
                case REASON -> REASON_TEXT;
                case TEXT -> TEXT;
                case STATS -> STAT_TEXT;
                case QUIET -> QUIET_TEXT;
            };
            graphics.text(font, line.text(), left + line.x(), from + line.y(), colour);
        }
        if (card instanceof Card.Offer) {
            drawGift(graphics, calling.gift(), left + CallingLayout.PADDING, from + face.giftTop()
                    + (face.giftHeight() - CallingLayout.GIFT_ICON) / 2);
        }
        graphics.disableScissor();
        drawScrollBar(graphics, left + cardWidth - 5);
    }

    private void drawScrollBar(GuiGraphicsExtractor graphics, int left) {
        if (layout.scrollRange() == 0) {
            return;
        }
        int top = layout.top() + COLOUR_BAR_END;
        int track = layout.bodyBottom() - COLOUR_BAR_END;
        int thumb = track * track / (track + layout.scrollRange());
        int y = top + (track - thumb) * scroll / layout.scrollRange();
        graphics.fill(left, y, left + 2, y + thumb, SCROLL_BAR);
    }

    private void drawGift(GuiGraphicsExtractor graphics, Gift gift, int left, int top) {
        switch (gift) {
            case Gift.Spell spell -> graphics.blitSprite(RenderPipelines.GUI_TEXTURED,
                    Identifier.fromNamespaceAndPath(CrawlMode.MOD_ID, "spell/" + spell.id()), left, top,
                    CallingLayout.GIFT_ICON, CallingLayout.GIFT_ICON);
            case Gift.Items items -> {
                int x = left;
                for (LootItem item : items.items()) {
                    ItemStack stack = stack(item);
                    graphics.item(stack, x, top);
                    graphics.itemDecorations(font, stack, x, top);
                    x += CallingLayout.GIFT_STEP;
                }
            }
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        scroll = layout.scrolled(scroll, (int) Math.round(-scrollY * CallingLayout.LINE));
        return true;
    }

    @Override
    public void onClose() {
        CallingClient.putAside();
        super.onClose();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (CallingClient.KEY.matches(event)) {
            onClose();
            return true;
        }
        if (layout.scrollRange() > 0 && (event.isUp() || event.isDown())) {
            scroll = layout.scrolled(scroll, event.isUp() ? -CallingLayout.LINE : CallingLayout.LINE);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean isInGameUi() {
        return true;
    }
}
