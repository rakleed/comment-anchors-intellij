package io.github.rakleed.commentanchors;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class AnchorParser {
    static final String DEFAULT_TAGS = "ANCHOR, TODO, FIXME, STUB, NOTE, REVIEW, SECTION, LINK, START, END";
    static final String DEFAULT_PREFIXES = "!, //, #, --, ;, %, /*, *, <!--";

    record Anchor(String tag, String label, int line, int startOffset, int endOffset, boolean closing) {}

    private final Set<String> tags;
    private final Pattern pattern;
    private final boolean caseSensitive;

    AnchorParser(String tags, String prefixes, boolean caseSensitive) {
        this.caseSensitive = caseSensitive;
        this.tags = new HashSet<>();
        split(tags).forEach(tag -> this.tags.add(normalize(tag)));
        String alternatives = split(prefixes).stream()
                .sorted((a, b) -> Integer.compare(b.length(), a.length()))
                .map(Pattern::quote)
                .reduce((a, b) -> a + "|" + b).orElse("(?!)");
        pattern = Pattern.compile("(?m)^[ \\t]*(?:" + alternatives + ")[ \\t]*" +
                "(?<closing>!)?(?<tag>[A-Za-z][A-Za-z0-9_-]*)(?=[ \\t:\\[\\r\\n]|$)" +
                "(?<detail>[^\\r\\n]*)");
    }

    static List<String> split(String input) {
        return Arrays.stream(input.split(",")).map(String::strip).filter(s -> !s.isEmpty()).distinct().toList();
    }

    private String normalize(String tag) {
        return caseSensitive ? tag : tag.toUpperCase(Locale.ROOT);
    }

    List<Anchor> parse(CharSequence source) {
        ArrayList<Anchor> anchors = new ArrayList<>();
        Matcher matcher = pattern.matcher(source);
        int line = 0;
        int scanOffset = 0;
        while (matcher.find()) {
            while (scanOffset < matcher.start()) {
                char current = source.charAt(scanOffset++);
                if (current == '\n' || current == '\r' &&
                        (scanOffset == source.length() || source.charAt(scanOffset) != '\n')) line++;
            }
            String tag = matcher.group("tag");
            if (!tags.contains(normalize(tag))) continue;
            String label = matcher.group("detail").strip();
            if (label.startsWith(":")) label = label.substring(1).stripLeading();
            if (label.startsWith("- ")) label = label.substring(2).stripLeading();
            if (label.endsWith("-->")) label = label.substring(0, label.length() - 3).stripTrailing();
            else if (label.endsWith("*/")) label = label.substring(0, label.length() - 2).stripTrailing();
            boolean closing = matcher.group("closing") != null;
            anchors.add(new Anchor(tag.toUpperCase(Locale.ROOT), label, line,
                    matcher.start("tag"), matcher.end("tag"), closing));
        }
        return List.copyOf(anchors);
    }
}
