package io.github.rakleed.commentanchors;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.EditorFactory;
import com.intellij.openapi.editor.EditorKind;
import com.intellij.openapi.editor.event.DocumentEvent;
import com.intellij.openapi.editor.event.DocumentListener;
import com.intellij.openapi.editor.event.EditorFactoryEvent;
import com.intellij.openapi.editor.event.EditorFactoryListener;
import com.intellij.openapi.editor.markup.HighlighterLayer;
import com.intellij.openapi.editor.markup.HighlighterTargetArea;
import com.intellij.openapi.editor.markup.RangeHighlighter;
import com.intellij.openapi.editor.markup.TextAttributes;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.fileEditor.FileEditorManagerEvent;
import com.intellij.openapi.fileEditor.FileEditorManagerListener;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ProjectFileIndex;
import com.intellij.openapi.vfs.VfsUtilCore;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;

import javax.swing.Timer;
import java.awt.Font;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class AnchorService implements Disposable {
    private static final long MAX_FILE_SIZE = 16L * 1024 * 1024;
    record FileAnchors(VirtualFile file, List<AnchorParser.Anchor> anchors) {}
    private record Rendered(long modificationStamp, int settingsRevision, List<AnchorParser.Anchor> anchors,
                            List<RangeHighlighter> highlighters) {}

    private final Project project;
    private final Timer refreshTimer;
    private final Map<Editor, Rendered> rendered = new IdentityHashMap<>();
    private final Map<VirtualFile, FileAnchors> projectAnchors = new HashMap<>();
    private AnchorPanel panel;
    private volatile ProgressIndicator scanIndicator;
    private volatile int scanGeneration;
    private int settingsRevision;
    private boolean started;
    private boolean disposed;

    public AnchorService(Project project) {
        this.project = project;
        refreshTimer = new Timer(180, event -> refreshOpenEditors());
        refreshTimer.setRepeats(false);
    }

    void start() {
        if (started || disposed || project.isDisposed()) return;
        started = true;
        EditorFactory factory = EditorFactory.getInstance();
        factory.addEditorFactoryListener(new EditorFactoryListener() {
            @Override public void editorCreated(@NotNull EditorFactoryEvent event) {
                if (owns(event.getEditor())) scheduleRefresh();
            }
            @Override public void editorReleased(@NotNull EditorFactoryEvent event) {
                rendered.remove(event.getEditor());
            }
        }, this);
        factory.getEventMulticaster().addDocumentListener(new DocumentListener() {
            @Override public void documentChanged(@NotNull DocumentEvent event) {
                if (factory.getEditors(event.getDocument(), project).length > 0) scheduleRefresh();
            }
        }, this);
        project.getMessageBus().connect(this).subscribe(FileEditorManagerListener.FILE_EDITOR_MANAGER,
                new FileEditorManagerListener() {
                    @Override public void selectionChanged(@NotNull FileEditorManagerEvent event) { scheduleRefresh(); }
                    @Override public void fileClosed(@NotNull FileEditorManager source, @NotNull VirtualFile file) {
                        scheduleRefresh();
                    }
                });
        scheduleRefresh();
    }

    private boolean owns(Editor editor) {
        return editor.getProject() == project && editor.getEditorKind() == EditorKind.MAIN_EDITOR && !editor.isDisposed();
    }

    private void scheduleRefresh() {
        if (disposed || project.isDisposed()) return;
        if (ApplicationManager.getApplication().isDispatchThread()) refreshTimer.restart();
        else ApplicationManager.getApplication().invokeLater(() -> {
            if (!disposed && !project.isDisposed()) refreshTimer.restart();
        });
    }

    private void clearHighlights(Editor editor) {
        Rendered old = rendered.remove(editor);
        if (old != null && !editor.isDisposed()) {
            for (RangeHighlighter highlighter : old.highlighters()) {
                if (highlighter.isValid()) editor.getMarkupModel().removeHighlighter(highlighter);
            }
        }
    }

    private void refreshOpenEditors() {
        if (disposed || project.isDisposed()) return;
        AnchorParser parser = AnchorSettings.get(project).parser();
        boolean highlighting = AnchorSettings.get(project).getState().highlighting;
        Map<Document, List<AnchorParser.Anchor>> parsedDocuments = new IdentityHashMap<>();
        FileDocumentManager documents = FileDocumentManager.getInstance();
        FileEditorManager editors = FileEditorManager.getInstance(project);
        Editor selected = editors.getSelectedTextEditor();
        FileAnchors current = null;
        for (Editor editor : EditorFactory.getInstance().getAllEditors()) {
            if (!owns(editor)) continue;
            VirtualFile file = documents.getFile(editor.getDocument());
            if (file == null || !scannable(file)) {
                clearHighlights(editor);
                continue;
            }
            long modificationStamp = editor.getDocument().getModificationStamp();
            Rendered previous = rendered.get(editor);
            List<AnchorParser.Anchor> anchors;
            if (previous != null && previous.modificationStamp() == modificationStamp
                    && previous.settingsRevision() == settingsRevision) {
                anchors = previous.anchors();
            } else {
                clearHighlights(editor);
                anchors = parsedDocuments.computeIfAbsent(editor.getDocument(),
                        document -> parser.parse(document.getImmutableCharSequence()));
                List<RangeHighlighter> added = new ArrayList<>();
                if (highlighting) for (AnchorParser.Anchor anchor : anchors) {
                    TextAttributes attributes = new TextAttributes(AnchorColors.forTag(anchor.tag()), null, null,
                            null, Font.BOLD);
                    added.add(editor.getMarkupModel().addRangeHighlighter(anchor.startOffset(), anchor.endOffset(),
                            HighlighterLayer.ADDITIONAL_SYNTAX, attributes, HighlighterTargetArea.EXACT_RANGE));
                }
                rendered.put(editor, new Rendered(modificationStamp, settingsRevision, anchors, added));
            }
            FileAnchors fileAnchors = new FileAnchors(file, anchors);
            if (editor == selected) current = fileAnchors;
            if (panel != null && ReadAction.computeBlocking(() -> ProjectFileIndex.getInstance(project).isInContent(file))) {
                if (anchors.isEmpty()) projectAnchors.remove(file);
                else projectAnchors.put(file, fileAnchors);
            }
        }
        if (panel != null) {
            projectAnchors.keySet().removeIf(file -> !file.isValid());
            panel.updateCurrent(current);
            panel.updateProject(List.copyOf(projectAnchors.values()));
        }
    }

    void attach(AnchorPanel panel) {
        start();
        this.panel = panel;
        refreshOpenEditors();
    }

    void detach(AnchorPanel panel) {
        if (this.panel == panel) {
            this.panel = null;
            if (scanIndicator != null) scanIndicator.cancel();
            scanGeneration++;
            projectAnchors.clear();
        }
    }

    void settingsChanged() {
        settingsRevision++;
        scheduleRefresh();
        if (panel != null && panel.hasRequestedProjectScan()) scanProject();
    }

    void refreshCurrent() { scheduleRefresh(); }

    private static boolean scannable(VirtualFile file) {
        return file.isValid() && !file.isDirectory() && !file.getFileType().isBinary()
                && file.getLength() <= MAX_FILE_SIZE;
    }

    void scanProject() {
        if (disposed || panel == null) return;
        if (scanIndicator != null) scanIndicator.cancel();
        int generation = ++scanGeneration;
        AnchorParser parser = AnchorSettings.get(project).parser();
        panel.setScanStatus("Scanning project…");
        new Task.Backgroundable(project, "Scan comment anchors", true) {
            private final Map<VirtualFile, FileAnchors> result = new LinkedHashMap<>();

            @Override public void run(@NotNull ProgressIndicator indicator) {
                if (generation != scanGeneration) return;
                scanIndicator = indicator;
                List<VirtualFile> files = ReadAction.computeBlocking(() -> {
                    ArrayList<VirtualFile> collected = new ArrayList<>();
                    ProjectFileIndex.getInstance(project).iterateContent(file -> {
                        indicator.checkCanceled();
                        if (generation != scanGeneration) return false;
                        if (scannable(file)) collected.add(file);
                        return true;
                    });
                    return collected;
                });
                indicator.setIndeterminate(false);
                for (int i = 0; i < files.size(); i++) {
                    indicator.checkCanceled();
                    if (generation != scanGeneration) return;
                    VirtualFile file = files.get(i);
                    indicator.setFraction((double) i / files.size());
                    indicator.setText2(file.getPresentableUrl());
                    if (!scannable(file)) continue;
                    try {
                        CharSequence source = ReadAction.computeBlocking(() -> {
                            Document document = FileDocumentManager.getInstance().getCachedDocument(file);
                            return document == null ? null : document.getImmutableCharSequence();
                        });
                        if (source == null) source = VfsUtilCore.loadText(file);
                        List<AnchorParser.Anchor> anchors = parser.parse(source);
                        if (!anchors.isEmpty()) result.put(file, new FileAnchors(file, anchors));
                    } catch (IOException ignored) {
                        // The file may have been deleted or temporarily unavailable while scanning.
                    }
                }
            }

            @Override public void onSuccess() {
                if (disposed || panel == null || generation != scanGeneration) return;
                projectAnchors.clear();
                projectAnchors.putAll(result);
                refreshOpenEditors();
                panel.setScanStatus("");
            }

            @Override public void onCancel() {
                if (panel != null && generation == scanGeneration) panel.setScanStatus("Scan cancelled");
            }

            @Override public void onThrowable(@NotNull Throwable error) {
                if (panel != null && generation == scanGeneration) panel.setScanStatus("Scan failed: " + error.getMessage());
            }
        }.queue();
    }

    @Override public void dispose() {
        disposed = true;
        scanGeneration++;
        refreshTimer.stop();
        if (scanIndicator != null) scanIndicator.cancel();
        for (Editor editor : List.copyOf(rendered.keySet())) clearHighlights(editor);
        rendered.clear();
        projectAnchors.clear();
        panel = null;
    }
}
