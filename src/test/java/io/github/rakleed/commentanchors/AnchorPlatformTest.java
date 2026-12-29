package io.github.rakleed.commentanchors;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.EditorFactory;
import com.intellij.openapi.editor.EditorKind;
import com.intellij.openapi.editor.markup.HighlighterLayer;
import com.intellij.openapi.util.Disposer;
import com.intellij.testFramework.PlatformTestUtil;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import com.intellij.ui.components.JBTextField;

import javax.swing.*;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreePath;
import java.awt.Component;
import java.awt.Container;
import java.util.Arrays;

public final class AnchorPlatformTest extends BasePlatformTestCase {
    public void testFilterFileHighlightAndNavigationTree() {
        String text = "! SECTION: Rules\n! START: Group\n! NOTE: Important\n! END: Group\n||example.org^\n! TODO: Check\n";
        myFixture.configureByText("filters.txt", text);
        EditorFactory factory = EditorFactory.getInstance();
        Editor editor = factory.createEditor(myFixture.getEditor().getDocument(), getProject(),
                myFixture.getFile().getVirtualFile(), false, EditorKind.MAIN_EDITOR);
        try {
            AnchorPanel panel = new AnchorPanel(getProject());
            try {
                int noteOffset = text.indexOf("NOTE");
                PlatformTestUtil.waitWithEventsDispatching("The editor must highlight a plain-text NOTE tag",
                        () -> hasHighlight(editor, noteOffset, "NOTE"), 5000);

                panel.updateCurrent(new AnchorService.FileAnchors(myFixture.getFile().getVirtualFile(),
                        AnchorSettings.get(getProject()).parser().parse(text)));
                JTabbedPane tabs = findComponent(panel, JTabbedPane.class);
                JTree tree = findComponent(tabs.getComponentAt(0), JTree.class);
                DefaultMutableTreeNode root = (DefaultMutableTreeNode) tree.getModel().getRoot();
                assertEquals(1, root.getChildCount());
                DefaultMutableTreeNode section = (DefaultMutableTreeNode) root.getChildAt(0);
                assertEquals(2, section.getChildCount());
                assertEquals("Expansion must be managed explicitly for anchor clicks", 0, tree.getToggleClickCount());
                assertTrue(tree.isExpanded(new TreePath(section.getPath())));
                DefaultMutableTreeNode group = (DefaultMutableTreeNode) section.getChildAt(0);
                assertEquals(2, group.getChildCount());

                findComponent(panel, JBTextField.class).setText("Important");
                DefaultMutableTreeNode filtered = (DefaultMutableTreeNode) tree.getModel().getRoot();
                assertEquals(1, filtered.getChildCount());
                assertEquals(1, tree.getRowCount());

                WriteCommandAction.runWriteCommandAction(getProject(), () -> {
                    editor.getDocument().replaceString(noteOffset, noteOffset + 4, "FIXME");
                });
                PlatformTestUtil.waitWithEventsDispatching("Editing a tag must refresh its highlight",
                        () -> hasHighlight(editor, noteOffset, "FIXME") && !hasHighlight(editor, noteOffset, "NOTE"), 5000);
            } finally {
                Disposer.dispose(panel);
            }
        } finally {
            factory.releaseEditor(editor);
        }
    }

    private static boolean hasHighlight(Editor editor, int offset, String tag) {
        return Arrays.stream(editor.getMarkupModel().getAllHighlighters())
                .anyMatch(highlighter -> highlighter.getLayer() == HighlighterLayer.ADDITIONAL_SYNTAX
                        && highlighter.getStartOffset() == offset && highlighter.getEndOffset() == offset + tag.length()
                        && highlighter.getTextAttributes(editor.getColorsScheme()) != null
                        && AnchorColors.forTag(tag).equals(highlighter.getTextAttributes(editor.getColorsScheme()).getForegroundColor()));
    }

    private static <T extends Component> T findComponent(Component component, Class<T> type) {
        if (type.isInstance(component)) return type.cast(component);
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                T result = findComponent(child, type);
                if (result != null) return result;
            }
        }
        return null;
    }
}
