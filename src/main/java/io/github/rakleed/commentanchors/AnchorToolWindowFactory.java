package io.github.rakleed.commentanchors;

import com.intellij.openapi.actionSystem.DefaultActionGroup;
import com.intellij.openapi.options.ShowSettingsUtil;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowFactory;
import com.intellij.ui.content.Content;
import com.intellij.ui.content.ContentFactory;
import org.jetbrains.annotations.NotNull;

public final class AnchorToolWindowFactory implements ToolWindowFactory, DumbAware {
    @Override public void init(@NotNull ToolWindow toolWindow) {
        // JetBrains 263 left-aligns two stripe labels with equal character counts.
        // A zero-width word joiner keeps both words independently centered.
        toolWindow.setStripeShortTitleProvider(() -> "Comment Anchors\u2060");
    }

    @Override public void createToolWindowContent(@NotNull Project project, @NotNull ToolWindow toolWindow) {
        AnchorPanel panel = new AnchorPanel(project);
        Content content = ContentFactory.getInstance().createContent(panel, "", false);
        content.setDisposer(panel);
        toolWindow.getContentManager().addContent(content);
        toolWindow.setAdditionalGearActions(new DefaultActionGroup(
                DumbAwareAction.create("Settings…", event ->
                        ShowSettingsUtil.getInstance().showSettingsDialog(project, AnchorConfigurable.class))));
    }
}
