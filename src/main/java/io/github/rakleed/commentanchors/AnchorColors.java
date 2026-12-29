package io.github.rakleed.commentanchors;

import com.intellij.ui.JBColor;
import java.awt.Color;

final class AnchorColors {
    static Color forTag(String tag) {
        return switch (tag) {
            case "TODO", "STUB" -> color(0x986001, 0xE7B45B);
            case "FIXME", "REVIEW" -> color(0xBE3645, 0xFF7785);
            case "NOTE" -> color(0x247C74, 0x57C7BC);
            case "SECTION", "START", "END" -> color(0x7854AC, 0xC19AE6);
            case "LINK" -> color(0x276AB3, 0x7DAEFF);
            default -> color(0x437D33, 0x8ACD70);
        };
    }

    private static Color color(int light, int dark) {
        return new JBColor(new Color(light), new Color(dark));
    }
}
