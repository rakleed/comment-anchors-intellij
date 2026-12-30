package io.github.rakleed.commentanchors;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.EditorFactory;
import com.intellij.openapi.editor.EditorKind;
import com.intellij.openapi.editor.markup.HighlighterLayer;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.options.ConfigurationException;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.testFramework.PlatformTestUtil;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.components.JBTextField;

import javax.swing.*;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreePath;
import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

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

                TreePath sectionPath = new TreePath(section.getPath());
                clickAnchor(tree, sectionPath, 2);
                assertFalse(tree.isExpanded(sectionPath));
                clickAnchor(tree, sectionPath, 2);
                assertTrue(tree.isExpanded(sectionPath));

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

    public void testProjectScanFiltersAndNavigatesBetweenFiles() {
        VirtualFile first = myFixture.addFileToProject("first.txt", "! NOTE: First\n").getVirtualFile();
        VirtualFile second = myFixture.addFileToProject("nested/second.txt",
                "plain text\n! SECTION: Rules\n! START: Group\n! TODO: Target\n! END: Group\n").getVirtualFile();
        myFixture.addFileToProject("no-anchors.txt", "plain text\n");
        myFixture.openFileInEditor(first);

        AnchorPanel panel = new AnchorPanel(getProject());
        try {
            JTabbedPane tabs = findComponent(panel, JTabbedPane.class);
            tabs.setSelectedIndex(1);
            JTree tree = findComponent(tabs.getComponentAt(1), JTree.class);
            PlatformTestUtil.waitWithEventsDispatching("Project scan must find both files",
                    () -> rootOf(tree).getChildCount() == 2, 10000);

            JBTextField filter = findComponent(panel, JBTextField.class);
            filter.setText("SECOND.TXT");
            DefaultMutableTreeNode files = rootOf(tree);
            assertEquals(1, files.getChildCount());
            DefaultMutableTreeNode file = (DefaultMutableTreeNode) files.getChildAt(0);
            assertTrue(file.toString().endsWith("second.txt"));
            DefaultMutableTreeNode section = (DefaultMutableTreeNode) file.getChildAt(0);
            assertEquals(1, section.getChildCount());
            DefaultMutableTreeNode group = (DefaultMutableTreeNode) section.getChildAt(0);
            assertEquals(2, group.getChildCount());

            filter.setText("target");
            DefaultMutableTreeNode filteredFile = (DefaultMutableTreeNode) rootOf(tree).getChildAt(0);
            assertEquals(1, filteredFile.getChildCount());
            DefaultMutableTreeNode target = (DefaultMutableTreeNode) filteredFile.getChildAt(0);
            clickAnchor(tree, new TreePath(target.getPath()), 1);
            PlatformTestUtil.waitWithEventsDispatching("Single click must open the target file at its anchor",
                    () -> {
                        FileEditorManager manager = FileEditorManager.getInstance(getProject());
                        Editor selected = manager.getSelectedTextEditor();
                        return selected != null && second.equals(selected.getVirtualFile())
                                && selected.getCaretModel().getLogicalPosition().line == 3;
                    }, 5000);

            filter.setText("");
            myFixture.addFileToProject("new.txt", "! TODO: New anchor\n");
            findComponent(panel, JButton.class).doClick();
            PlatformTestUtil.waitWithEventsDispatching("Refresh must discover newly added files",
                    () -> rootOf(tree).getChildCount() == 3, 10000);
        } finally {
            Disposer.dispose(panel);
        }
    }

    public void testSettingsValidationAndHighlighting() throws ConfigurationException {
        String text = "! NOTE: Default\n# custom: Accepted\n// CUSTOM: Ignored\n";
        myFixture.configureByText("settings.txt", text);
        EditorFactory factory = EditorFactory.getInstance();
        Editor editor = factory.createEditor(myFixture.getEditor().getDocument(), getProject(),
                myFixture.getFile().getVirtualFile(), false, EditorKind.MAIN_EDITOR);
        try {
            AnchorPanel panel = new AnchorPanel(getProject());
            try {
                int noteOffset = text.indexOf("NOTE");
                int customOffset = text.indexOf("custom");
                PlatformTestUtil.waitWithEventsDispatching("Default tag must be highlighted",
                        () -> hasHighlight(editor, noteOffset, "NOTE"), 5000);

                AnchorConfigurable configurable = new AnchorConfigurable(getProject());
                JComponent component = configurable.createComponent();
                configurable.reset();
                assertFalse(configurable.isModified());
                List<JBTextField> fields = findComponents(component, JBTextField.class);
                assertEquals(2, fields.size());
                JBTextField tags = fields.get(0);
                JBTextField prefixes = fields.get(1);
                List<JBCheckBox> checkBoxes = findComponents(component, JBCheckBox.class);
                JBCheckBox matchCase = checkBoxes.stream().filter(box -> box.getText().equals("Match tag case"))
                        .findFirst().orElseThrow();
                JBCheckBox highlighting = checkBoxes.stream().filter(box -> box.getText().equals("Highlight tags in the editor"))
                        .findFirst().orElseThrow();

                tags.setText("invalid tag");
                assertTrue(configurable.isModified());
                assertConfigurationRejected(configurable);
                assertEquals(AnchorParser.DEFAULT_TAGS, AnchorSettings.get(getProject()).getState().tags);
                tags.setText("CUSTOM");
                prefixes.setText("");
                assertConfigurationRejected(configurable);
                assertEquals(AnchorParser.DEFAULT_PREFIXES, AnchorSettings.get(getProject()).getState().prefixes);

                prefixes.setText("#");
                matchCase.setSelected(false);
                highlighting.setSelected(false);
                configurable.apply();
                assertFalse(configurable.isModified());
                List<AnchorParser.Anchor> anchors = AnchorSettings.get(getProject()).parser().parse(text);
                assertEquals(1, anchors.size());
                assertEquals("CUSTOM", anchors.getFirst().tag());
                assertEquals("Accepted", anchors.getFirst().label());
                PlatformTestUtil.waitWithEventsDispatching("Disabling highlighting must remove the old tag",
                        () -> !hasHighlight(editor, noteOffset, "NOTE"), 5000);
                assertFalse(hasHighlight(editor, customOffset, "CUSTOM"));

                highlighting.setSelected(true);
                configurable.apply();
                PlatformTestUtil.waitWithEventsDispatching("Custom case-insensitive tag must be highlighted",
                        () -> hasHighlight(editor, customOffset, "CUSTOM"), 5000);
                assertFalse(hasHighlight(editor, noteOffset, "NOTE"));
                assertFalse(hasHighlight(editor, text.lastIndexOf("CUSTOM"), "CUSTOM"));
            } finally {
                Disposer.dispose(panel);
            }
        } finally {
            factory.releaseEditor(editor);
        }
    }

    private static void assertConfigurationRejected(AnchorConfigurable configurable) {
        try {
            configurable.apply();
            fail("Invalid settings must be rejected");
        } catch (ConfigurationException expected) {
            assertTrue(configurable.isModified());
        }
    }

    private static DefaultMutableTreeNode rootOf(JTree tree) {
        return (DefaultMutableTreeNode) tree.getModel().getRoot();
    }

    private static void clickAnchor(JTree tree, TreePath path, int clickCount) {
        Rectangle bounds = tree.getPathBounds(path);
        assertNotNull("Anchor row must be visible", bounds);
        MouseEvent click = new MouseEvent(tree, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0,
                bounds.x + bounds.width / 2, bounds.y + bounds.height / 2, clickCount, false, MouseEvent.BUTTON1);
        Arrays.stream(tree.getMouseListeners()).forEach(listener -> listener.mouseClicked(click));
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

    private static <T extends Component> List<T> findComponents(Component component, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (type.isInstance(component)) result.add(type.cast(component));
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) result.addAll(findComponents(child, type));
        }
        return result;
    }
}
