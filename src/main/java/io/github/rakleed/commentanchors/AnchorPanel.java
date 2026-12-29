package io.github.rakleed.commentanchors;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.fileEditor.OpenFileDescriptor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.project.ProjectUtil;
import com.intellij.openapi.vfs.VfsUtilCore;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.ColoredTreeCellRenderer;
import com.intellij.ui.SimpleTextAttributes;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.components.JBTextField;
import com.intellij.ui.treeStructure.Tree;
import com.intellij.util.ui.JBUI;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import java.awt.BorderLayout;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

final class AnchorPanel extends JPanel implements Disposable {
    private record Entry(VirtualFile file, AnchorParser.Anchor anchor) {}
    private record Region(DefaultMutableTreeNode node, String tag) {}

    private final Project project;
    private final AnchorService service;
    private final JTabbedPane tabs = new JTabbedPane();
    private final Tree currentTree = createTree();
    private final Tree projectTree = createTree();
    private final JBTextField filter = new JBTextField();
    private final JBLabel status = new JBLabel();
    private AnchorService.FileAnchors current;
    private List<AnchorService.FileAnchors> all = List.of();
    private boolean projectScanRequested;
    private String scanStatus = "";

    AnchorPanel(Project project) {
        super(new BorderLayout());
        this.project = project;
        service = project.getService(AnchorService.class);

        JPanel controls = new JPanel(new BorderLayout(JBUI.scale(6), 0));
        controls.setBorder(JBUI.Borders.empty(5));
        filter.getEmptyText().setText("Filter anchors");
        filter.setToolTipText("Filter by tag, description, or file name");
        controls.add(filter, BorderLayout.CENTER);
        JButton refresh = new JButton("Refresh");
        refresh.addActionListener(event -> {
            if (tabs.getSelectedIndex() == 1) requestProjectScan();
            else service.refreshCurrent();
        });
        controls.add(refresh, BorderLayout.EAST);
        add(controls, BorderLayout.NORTH);

        tabs.addTab("File", new JBScrollPane(currentTree));
        tabs.addTab("Project", new JBScrollPane(projectTree));
        tabs.addChangeListener(event -> {
            if (tabs.getSelectedIndex() == 1 && !projectScanRequested) requestProjectScan();
            updateStatus();
        });
        add(tabs, BorderLayout.CENTER);
        status.setBorder(JBUI.Borders.empty(4, 8));
        add(status, BorderLayout.SOUTH);
        filter.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { rebuild(); }
            @Override public void removeUpdate(DocumentEvent event) { rebuild(); }
            @Override public void changedUpdate(DocumentEvent event) { rebuild(); }
        });
        service.attach(this);
    }

    private Tree createTree() {
        Tree tree = new Tree(new DefaultTreeModel(new DefaultMutableTreeNode("root")));
        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        tree.setToggleClickCount(0);
        tree.setCellRenderer(new ColoredTreeCellRenderer() {
            @Override public void customizeCellRenderer(@NotNull JTree tree, Object value, boolean selected,
                                                         boolean expanded, boolean leaf, int row, boolean hasFocus) {
                Object item = ((DefaultMutableTreeNode) value).getUserObject();
                if (item instanceof Entry entry) {
                    AnchorParser.Anchor anchor = entry.anchor();
                    append((anchor.closing() ? "!" : "") + anchor.tag(),
                            new SimpleTextAttributes(SimpleTextAttributes.STYLE_BOLD, AnchorColors.forTag(anchor.tag())));
                    if (!anchor.label().isEmpty()) append("  " + anchor.label());
                    append("  :" + (anchor.line() + 1), SimpleTextAttributes.GRAYED_ATTRIBUTES);
                } else append(String.valueOf(item));
            }
        });
        tree.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                if (!SwingUtilities.isLeftMouseButton(event)) return;
                TreePath path = tree.getPathForLocation(event.getX(), event.getY());
                if (path == null) return;
                DefaultMutableTreeNode node = (DefaultMutableTreeNode) path.getLastPathComponent();
                if (event.getClickCount() == 1 && node.getUserObject() instanceof Entry) {
                    navigate(path);
                } else if (event.getClickCount() == 2 && !node.isLeaf()) {
                    if (tree.isExpanded(path)) tree.collapsePath(path);
                    else tree.expandPath(path);
                }
            }
        });
        tree.addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent event) {
                if (event.getKeyCode() == KeyEvent.VK_ENTER) {
                    navigate(tree.getSelectionPath());
                    event.consume();
                }
            }
        });
        return tree;
    }

    private void navigate(TreePath selection) {
        if (selection == null) return;
        Object value = ((DefaultMutableTreeNode) selection.getLastPathComponent()).getUserObject();
        if (value instanceof Entry entry && entry.file().isValid()) {
            new OpenFileDescriptor(project, entry.file(), entry.anchor().line(), 0).navigate(true);
        }
    }

    private void requestProjectScan() {
        projectScanRequested = true;
        service.scanProject();
    }

    boolean hasRequestedProjectScan() { return projectScanRequested; }
    void setScanStatus(String status) { scanStatus = status; updateStatus(); }

    void updateCurrent(AnchorService.FileAnchors file) {
        if (java.util.Objects.equals(current, file)) return;
        current = file;
        rebuildCurrent();
        updateStatus();
    }

    void updateProject(List<AnchorService.FileAnchors> files) {
        List<AnchorService.FileAnchors> sorted = files.stream()
                .sorted(Comparator.comparing(file -> relativePath(file.file()))).toList();
        if (all.equals(sorted)) return;
        all = sorted;
        if (projectScanRequested) rebuildProject();
        updateStatus();
    }

    private String relativePath(VirtualFile file) {
        VirtualFile root = ProjectUtil.guessProjectDir(project);
        String path = root != null ? VfsUtilCore.getRelativePath(file, root, '/') : null;
        return path == null ? file.getPresentableUrl() : path;
    }

    private String query() { return filter.getText().strip().toLowerCase(Locale.ROOT); }

    private boolean matches(VirtualFile file, AnchorParser.Anchor anchor, String query) {
        return query.isEmpty() || (anchor.tag() + " " + anchor.label() + " " + relativePath(file))
                .toLowerCase(Locale.ROOT).contains(query);
    }

    private void rebuild() {
        rebuildCurrent();
        if (projectScanRequested) rebuildProject();
        updateStatus();
    }

    private void rebuildCurrent() {
        DefaultMutableTreeNode root = new DefaultMutableTreeNode("root");
        if (current != null) populate(root, current, query());
        replaceModel(currentTree, root, true);
    }

    private void rebuildProject() {
        DefaultMutableTreeNode root = new DefaultMutableTreeNode("root");
        String query = query();
        for (AnchorService.FileAnchors file : all) {
            DefaultMutableTreeNode group = new DefaultMutableTreeNode(relativePath(file.file()));
            populate(group, file, query);
            if (group.getChildCount() != 0) root.add(group);
        }
        replaceModel(projectTree, root, !query.isEmpty());
    }

    private void populate(DefaultMutableTreeNode root, AnchorService.FileAnchors file, String query) {
        Deque<Region> regions = new ArrayDeque<>();
        for (AnchorParser.Anchor anchor : file.anchors()) {
            if (!matches(file.file(), anchor, query)) continue;
            String tag = anchor.tag();
            if (tag.equals("SECTION") && !anchor.closing()) {
                while (!regions.isEmpty() && regions.peek().tag().equals("SECTION")) regions.pop();
            }
            DefaultMutableTreeNode node = new DefaultMutableTreeNode(new Entry(file.file(), anchor));
            (regions.isEmpty() ? root : regions.peek().node()).add(node);
            if (anchor.closing() || tag.equals("END")) {
                String closingTag = tag.equals("END") ? "START" : tag;
                if (regions.stream().anyMatch(region -> region.tag().equals(closingTag))) {
                    while (!regions.pop().tag().equals(closingTag)) { /* close nested regions too */ }
                }
            } else if (tag.equals("SECTION") || tag.equals("START")) {
                regions.push(new Region(node, tag));
            }
        }
    }

    private static void replaceModel(Tree tree, DefaultMutableTreeNode root, boolean expand) {
        TreePath previous = tree.getSelectionPath();
        Object previousEntry = previous == null ? null : ((DefaultMutableTreeNode) previous.getLastPathComponent()).getUserObject();
        tree.setModel(new DefaultTreeModel(root));
        if (expand) for (int row = 0; row < tree.getRowCount(); row++) tree.expandRow(row);
        if (previousEntry != null) {
            var nodes = root.breadthFirstEnumeration();
            while (nodes.hasMoreElements()) {
                DefaultMutableTreeNode node = (DefaultMutableTreeNode) nodes.nextElement();
                if (previousEntry.equals(node.getUserObject())) {
                    tree.setSelectionPath(new TreePath(node.getPath()));
                    break;
                }
            }
        }
    }

    private void updateStatus() {
        if (tabs.getSelectedIndex() == 0) {
            status.setText(current == null ? "No file open" : current.anchors().size() + " anchors in " + current.file().getName());
        } else {
            int count = all.stream().mapToInt(file -> file.anchors().size()).sum();
            status.setText(scanStatus.isEmpty() ? count + " anchors in " + all.size() + " files" : scanStatus);
        }
    }

    @Override public void dispose() { service.detach(this); }
}
