package io.github.rakleed.commentanchors;

import java.util.List;

/** Dependency-free focused regression checks, run by the local build script. */
public final class AnchorParserTest {
    public static void main(String[] args) {
        AnchorParser parser = new AnchorParser(AnchorParser.DEFAULT_TAGS, AnchorParser.DEFAULT_PREFIXES, true);
        String text = "! [AdGuard]\n! SECTION: Regular rules\n||example.com^$script\n!   NOTE: Important\n" +
                "! START: Group\n!END: Group\n! TODO: Fix\n! LINK: some.txt\n! note: irrelevant\n" +
                "const s = \"// NOTE: string\";\n// ANCHOR: Section\n// !SECTION\n<!-- REVIEW: HTML -->\n" +
                "/* FIXME: block */\n||example.com/NOTE^\n";
        List<AnchorParser.Anchor> anchors = parser.parse(text);
        assert anchors.stream().map(AnchorParser.Anchor::tag).toList().equals(List.of(
                "SECTION", "NOTE", "START", "END", "TODO", "LINK", "ANCHOR", "SECTION", "REVIEW", "FIXME")) : anchors;
        assert anchors.get(0).line() == 1;
        assert anchors.get(1).line() == 3;
        assert anchors.get(1).label().equals("Important");
        assert text.substring(anchors.get(1).startOffset(), anchors.get(1).endOffset()).equals("NOTE");
        assert anchors.get(7).closing();
        assert anchors.get(8).label().equals("HTML");
        assert anchors.get(9).label().equals("block");
        assert parser.parse("! NOTE: one\r\n! NOTE: two\r! NOTE: three").get(2).line() == 2;
        assert new AnchorParser("CUSTOM", "!", false).parse("! custom: accepted\n// CUSTOM: ignored").size() == 1;
        assert parser.parse("\n! NOTE: last").getFirst().line() == 1;
        System.out.println("AnchorParser regression checks passed");
    }
}
