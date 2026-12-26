package dev.crawlmode.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;

record CallingLayout(int left, int top, int cardWidth, int cardHeight, int scrollRange, List<Face> faces) {
    static final int GAP = 6;
    static final int HEADER = 26;
    static final int PADDING = 8;
    static final int LINE = 9;
    static final int ICON = 32;
    static final int ICON_TOP = 9;
    static final int GIFT_ICON = 16;
    static final int GIFT_STEP = GIFT_ICON + 3;
    static final int BUTTON_HEIGHT = 18;
    private static final int WIDEST_CARD = 170;
    private static final int USUAL_CARD_HEIGHT = 196;
    private static final int PART_GAP = 4;
    private static final int TIGHT_PART_GAP = 2;
    private static final int EDGE = 2;
    private static final int ABOVE_BUTTON = 3;

    enum Kind { NAME, REASON, TEXT, STATS, QUIET }

    record Part(Kind kind, String text) {}

    record Words(String name, List<Part> parts, int giftIcons, Optional<String> giftLabel) {}

    record Line(Kind kind, String text, int x, int y) {}

    record Face(List<Line> lines, int giftTop, int giftHeight) {}

    int cardLeft(int index) {
        return left + index * (cardWidth + GAP);
    }

    int width() {
        return faces.size() * (cardWidth + GAP) - GAP;
    }

    int buttonTop() {
        return buttonTop(cardHeight);
    }

    int bodyBottom() {
        return buttonTop() - ABOVE_BUTTON;
    }

    int scrolled(int from, int by) {
        return Math.clamp(from + by, 0, scrollRange);
    }

    private static int buttonTop(int cardHeight) {
        return cardHeight - PADDING - BUTTON_HEIGHT;
    }

    static CallingLayout of(int screenWidth, int screenHeight, List<Words> cards, ToIntFunction<String> measure) {
        int cardWidth = Math.min(WIDEST_CARD, (screenWidth - GAP) / Math.max(1, cards.size()) - GAP);
        int tallest = screenHeight - HEADER - 2 * EDGE;
        List<Body> bodies = bodies(cards, cardWidth, PART_GAP, measure);
        if (needed(bodies) > tallest) {
            bodies = bodies(cards, cardWidth, TIGHT_PART_GAP, measure);
        }
        int needed = needed(bodies);
        int cardHeight = Math.min(Math.max(USUAL_CARD_HEIGHT, needed), tallest);
        int bottom = buttonTop(cardHeight) - ABOVE_BUTTON;
        List<Face> faces = bodies.stream().map(body -> body.face(bottom)).toList();
        int all = cards.size() * (cardWidth + GAP) - GAP;
        return new CallingLayout((screenWidth - all) / 2, (screenHeight - HEADER - cardHeight) / 2 + HEADER, cardWidth, cardHeight,
                Math.max(0, needed - cardHeight), faces);
    }

    private static List<Body> bodies(List<Words> cards, int cardWidth, int gap, ToIntFunction<String> measure) {
        return cards.stream().map(words -> body(words, cardWidth, gap, measure)).toList();
    }

    private static int needed(List<Body> bodies) {
        return bodies.stream().mapToInt(body -> body.end() + ABOVE_BUTTON + BUTTON_HEIGHT + PADDING).max().orElse(0);
    }

    private record Body(List<Line> lines, int textEnd, List<String> label, int labelLeft, int giftHeight) {
        int end() {
            return textEnd + giftHeight;
        }

        Face face(int bottom) {
            int giftTop = Math.max(textEnd, bottom - giftHeight);
            List<Line> all = new ArrayList<>(lines);
            int y = giftTop + (giftHeight - label.size() * LINE + 1) / 2;
            for (String line : label) {
                all.add(new Line(Kind.QUIET, line, labelLeft, y));
                y += LINE;
            }
            return new Face(all, giftTop, giftHeight);
        }
    }

    private static Body body(Words words, int cardWidth, int gap, ToIntFunction<String> measure) {
        int inner = cardWidth - 2 * PADDING;
        List<Line> lines = new ArrayList<>();
        int y = ICON_TOP + ICON + 3;
        for (String line : wrap(words.name(), inner, measure)) {
            lines.add(new Line(Kind.NAME, line, (cardWidth - measure.applyAsInt(line)) / 2, y));
            y += LINE;
        }
        y += gap;
        for (Part part : words.parts()) {
            for (String line : wrap(part.text(), inner, measure)) {
                lines.add(new Line(part.kind(), line, PADDING, y));
                y += LINE;
            }
            y += gap;
        }
        int icons = words.giftIcons() * GIFT_STEP;
        List<String> label = words.giftLabel().map(text -> wrap(text, inner - icons, measure)).orElse(List.of());
        int giftHeight = words.giftIcons() == 0 ? 0 : Math.max(GIFT_ICON, label.size() * LINE);
        return new Body(lines, y, label, PADDING + icons, giftHeight);
    }

    private static List<String> wrap(String text, int width, ToIntFunction<String> measure) {
        List<String> lines = new ArrayList<>();
        String line = "";
        for (String word : text.split(" ")) {
            String longer = line.isEmpty() ? word : line + " " + word;
            if (measure.applyAsInt(longer) <= width) {
                line = longer;
                continue;
            }
            if (!line.isEmpty()) {
                lines.add(line);
            }
            line = word;
            while (measure.applyAsInt(line) > width && line.length() > 1) {
                int cut = line.length() - 1;
                while (cut > 1 && measure.applyAsInt(line.substring(0, cut)) > width) {
                    cut--;
                }
                lines.add(line.substring(0, cut));
                line = line.substring(cut);
            }
        }
        lines.add(line);
        return lines;
    }
}
