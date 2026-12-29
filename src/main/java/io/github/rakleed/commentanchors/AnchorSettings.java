package io.github.rakleed.commentanchors;

import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.openapi.components.StoragePathMacros;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;

@State(name = "CommentAnchors", storages = @Storage(StoragePathMacros.WORKSPACE_FILE))
public final class AnchorSettings implements PersistentStateComponent<AnchorSettings.Data> {
    public static final class Data {
        public String tags = AnchorParser.DEFAULT_TAGS;
        public String prefixes = AnchorParser.DEFAULT_PREFIXES;
        public boolean caseSensitive = true;
        public boolean highlighting = true;
    }

    private Data data = new Data();

    static AnchorSettings get(Project project) {
        return project.getService(AnchorSettings.class);
    }

    @Override public @NotNull Data getState() { return data; }
    @Override public void loadState(@NotNull Data data) { this.data = data; }

    AnchorParser parser() {
        return new AnchorParser(data.tags, data.prefixes, data.caseSensitive);
    }
}
