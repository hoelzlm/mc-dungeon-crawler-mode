package dev.crawlmode.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.Gson;
import dev.crawlmode.client.CallingLayout.Kind;
import dev.crawlmode.client.CallingLayout.Part;
import dev.crawlmode.client.CallingLayout.Words;
import dev.crawlmode.engine.LootItem;
import dev.crawlmode.engine.calling.Calling;
import dev.crawlmode.engine.calling.CallingRules;
import dev.crawlmode.engine.calling.Gift;
import dev.crawlmode.engine.magic.SpellRules;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class CallingLayoutTest {
    private record Window(int width, int height) {}

    private record Box(String what, int left, int top, int right, int bottom) {
        boolean overlaps(Box other) {
            return left < other.right && right > other.left && top < other.bottom && bottom > other.top;
        }
    }

    private static final List<Window> GUI_SIZES_2_TO_4 = List.of(new Window(540, 960), new Window(360, 640),
            new Window(960, 540), new Window(640, 360), new Window(480, 270), new Window(427, 240));
    private static final Window SMALLEST = new Window(320, 240);
    private static final int GLYPH_CELL = 8;
    private static final BufferedImage FONT = image("/assets/minecraft/textures/font/ascii.png");
    private static final Map<String, String> NAMES = names();

    @Test
    void everyCallingOfferedFitsItsCardAtGuiScalesTwoToFour() {
        assertEquals(List.of(), faults(GUI_SIZES_2_TO_4, offers(), 3, false));
    }

    @Test
    void everyImprovementFitsItsCardAtGuiScalesTwoToFour() {
        assertEquals(List.of(), faults(GUI_SIZES_2_TO_4, growths(), 2, false));
    }

    @Test
    void inTheSmallestWindowEveryCardCanBeReadByScrolling() {
        assertEquals(List.of(), faults(List.of(SMALLEST), offers(), 3, true));
        assertEquals(List.of(), faults(List.of(SMALLEST), growths(), 2, true));
    }

    private static List<String> faults(List<Window> windows, Map<String, Words> cards, int inARow, boolean mayScroll) {
        List<String> faults = new ArrayList<>();
        for (Window window : windows) {
            cards.forEach((name, words) -> {
                CallingLayout layout = CallingLayout.of(window.width(), window.height(),
                        IntStream.range(0, inARow).mapToObj(i -> words).toList(), CallingLayoutTest::width);
                faults(window, layout, words, mayScroll).forEach(fault -> faults.add(window + " " + name + ": " + fault));
            });
        }
        return faults;
    }

    private static List<String> faults(Window window, CallingLayout layout, Words words, boolean mayScroll) {
        List<String> faults = new ArrayList<>();
        CallingLayout.Face face = layout.faces().getFirst();
        if (layout.left() < 0 || layout.left() + layout.width() > window.width() || layout.top() < CallingLayout.HEADER
                || layout.top() + layout.cardHeight() > window.height()) {
            faults.add("the cards leave the screen");
        }
        if (!mayScroll && layout.scrollRange() > 0) {
            faults.add("needs scrolling");
        }
        List<Box> boxes = new ArrayList<>();
        face.lines().forEach(line -> boxes.add(new Box(line.text(), line.x(), line.y(), line.x() + width(line.text()),
                line.y() + CallingLayout.LINE - 1)));
        for (Box box : boxes) {
            if (box.left() < CallingLayout.PADDING || box.right() > layout.cardWidth() - CallingLayout.PADDING) {
                faults.add("over the edge: " + box.what());
            }
        }
        int icons = words.giftIcons() * CallingLayout.GIFT_STEP - 3;
        boxes.add(new Box("gift icons", CallingLayout.PADDING, face.giftTop(), CallingLayout.PADDING + icons,
                face.giftTop() + CallingLayout.GIFT_ICON));
        int end = layout.buttonTop() + layout.scrollRange();
        for (int i = 0; i < boxes.size(); i++) {
            Box box = boxes.get(i);
            if (box.right() > box.left() && box.bottom() > end) {
                faults.add("under the button: " + box.what());
            }
            boxes.subList(i + 1, boxes.size()).stream().filter(box::overlaps)
                    .forEach(other -> faults.add("overlap: " + box.what() + " / " + other.what()));
        }
        List<String> written = new ArrayList<>(List.of(words.name()));
        words.parts().forEach(part -> written.add(part.text()));
        words.giftLabel().ifPresent(written::add);
        String shown = String.join("", face.lines().stream().map(CallingLayout.Line::text).toList()).replace(" ", "");
        if (!shown.equals(String.join("", written).replace(" ", ""))) {
            faults.add("text is missing");
        }
        return faults;
    }

    private static Map<String, Words> offers() {
        Map<String, Words> cards = new HashMap<>();
        SpellRules spells = SpellRules.shipped();
        for (Calling calling : callings()) {
            String because = text("screen.crawlmode.calling.because", calling.because().replace("{count}", "9999"));
            String stats = String.join(", ", calling.stats().entrySet().stream().map(stat -> text("screen.crawlmode.calling.stat",
                    stat.getValue(), text("stat.crawlmode." + stat.getKey().key() + ".name"))).toList());
            List<Part> parts = List.of(new Part(Kind.REASON, because), new Part(Kind.TEXT, calling.text()),
                    new Part(Kind.STATS, stats));
            cards.put(calling.id(), switch (calling.gift()) {
                case Gift.Spell spell -> new Words(calling.name(), parts, 1, Optional.of(
                        text("screen.crawlmode.calling.gift.spell", spells.find(spell.id()).orElseThrow().name())));
                case Gift.Items items -> new Words(calling.name(), parts, items.items().size(),
                        items.items().size() == 1 ? Optional.of(itemName(items.items().getFirst())) : Optional.empty());
            });
        }
        return cards;
    }

    private static Map<String, Words> growths() {
        Map<String, Words> cards = new HashMap<>();
        for (Calling calling : callings()) {
            calling.improvements().forEach(improvement -> cards.put(improvement.id(), new Words(improvement.name(),
                    List.of(new Part(Kind.TEXT, improvement.text()),
                            new Part(Kind.QUIET, text("screen.crawlmode.calling.until_now", calling.text()))),
                    0, Optional.empty())));
        }
        return cards;
    }

    private static List<Calling> callings() {
        CallingRules rules = CallingRules.shipped();
        return data("/data/crawlmode/calling/callings.txt").lines().filter(line -> line.startsWith("calling |"))
                .map(line -> rules.find(line.split("\\|")[1].strip()).orElseThrow()).toList();
    }

    private static String itemName(LootItem item) {
        String key = item.id().replace(':', '.');
        return Optional.ofNullable(NAMES.get("item." + key)).or(() -> Optional.ofNullable(NAMES.get("block." + key))).orElseThrow();
    }

    private static String text(String key, Object... values) {
        return String.format(NAMES.get(key), values);
    }

    private static int width(String text) {
        return text.chars().map(CallingLayoutTest::advance).sum();
    }

    private static int advance(int character) {
        if (character == ' ') {
            return 4;
        }
        if (character < 33 || character > 126) {
            throw new IllegalArgumentException("not in the plain font: " + (char) character);
        }
        int left = character % 16 * GLYPH_CELL;
        int top = character / 16 * GLYPH_CELL;
        for (int x = GLYPH_CELL - 1; x >= 0; x--) {
            for (int y = 0; y < GLYPH_CELL; y++) {
                if (FONT.getRGB(left + x, top + y) >>> 24 != 0) {
                    return x + 2;
                }
            }
        }
        return 1;
    }

    private static BufferedImage image(String resource) {
        try (InputStream in = CallingLayoutTest.class.getResourceAsStream(resource)) {
            return ImageIO.read(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String data(String resource) {
        try (InputStream in = CallingLayoutTest.class.getResourceAsStream(resource)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Map<String, String> names() {
        Map<String, String> names = new HashMap<>();
        for (String resource : List.of("/assets/minecraft/lang/en_us.json", "/assets/crawlmode/lang/en_us.json")) {
            try (InputStreamReader reader = new InputStreamReader(
                    CallingLayoutTest.class.getResourceAsStream(resource), StandardCharsets.UTF_8)) {
                new Gson().fromJson(reader, Map.class).forEach((key, value) -> names.put((String) key, (String) value));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return names;
    }
}
