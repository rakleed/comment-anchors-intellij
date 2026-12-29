package io.github.rakleed.commentanchors;

import com.intellij.openapi.options.Configurable;
import com.intellij.openapi.options.ConfigurationException;
import com.intellij.openapi.project.Project;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.components.JBTextField;
import com.intellij.util.ui.FormBuilder;
import org.jetbrains.annotations.Nls;

import javax.swing.JComponent;

public final class AnchorConfigurable implements Configurable {
    private final Project project;
    private final JBTextField tags = new JBTextField();
    private final JBTextField prefixes = new JBTextField();
    private final JBCheckBox caseSensitive = new JBCheckBox("Match tag case");
    private final JBCheckBox highlighting = new JBCheckBox("Highlight tags in the editor");

    public AnchorConfigurable(Project project) { this.project = project; }
    @Override public @Nls String getDisplayName() { return "Comment Anchors"; }

    @Override public JComponent createComponent() {
        return FormBuilder.createFormBuilder()
                .addLabeledComponent("Tags (comma-separated):", tags)
                .addLabeledComponent("Comment prefixes (comma-separated):", prefixes)
                .addComponent(caseSensitive)
                .addComponent(highlighting)
                .addComponentFillVertically(new javax.swing.JPanel(), 0)
                .getPanel();
    }

    @Override public boolean isModified() {
        AnchorSettings.Data state = AnchorSettings.get(project).getState();
        return !tags.getText().equals(state.tags) || !prefixes.getText().equals(state.prefixes)
                || caseSensitive.isSelected() != state.caseSensitive || highlighting.isSelected() != state.highlighting;
    }

    @Override public void apply() throws ConfigurationException {
        if (AnchorParser.split(tags.getText()).isEmpty() || AnchorParser.split(tags.getText()).stream()
                .anyMatch(tag -> !tag.matches("[A-Za-z][A-Za-z0-9_-]*"))) {
            throw new ConfigurationException("Enter one or more valid tags, separated by commas.");
        }
        if (AnchorParser.split(prefixes.getText()).isEmpty()) {
            throw new ConfigurationException("Enter at least one comment prefix.");
        }
        AnchorSettings.Data state = AnchorSettings.get(project).getState();
        state.tags = tags.getText();
        state.prefixes = prefixes.getText();
        state.caseSensitive = caseSensitive.isSelected();
        state.highlighting = highlighting.isSelected();
        project.getService(AnchorService.class).settingsChanged();
    }

    @Override public void reset() {
        AnchorSettings.Data state = AnchorSettings.get(project).getState();
        tags.setText(state.tags);
        prefixes.setText(state.prefixes);
        caseSensitive.setSelected(state.caseSensitive);
        highlighting.setSelected(state.highlighting);
    }
}
