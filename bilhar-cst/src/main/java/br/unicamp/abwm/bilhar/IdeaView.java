package br.unicamp.abwm.bilhar;

import br.unicamp.cst.representation.idea.Category;
import br.unicamp.cst.representation.idea.Habit;
import br.unicamp.cst.representation.idea.Idea;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.lang.reflect.Array;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTree;
import javax.swing.table.DefaultTableModel;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;

/**
 * Visualizacao de uma {@link Idea} do CST: a arvore de Ideas a esquerda, um
 * no por Idea com nome, valor resumido e tipo; a direita, todos os campos do
 * no selecionado (id, nome completo, tipo, categoria, escopo, crenca, limiar,
 * classe e valor). Ideas ja visitadas (lacos) aparecem marcadas e nao sao
 * expandidas de novo.
 *
 * <p>Componente Swing simples, para os depuradores; nao altera a Idea.
 */
public final class IdeaView extends JPanel {

    /** Nomes dos tipos de Idea, na tabela de {@code Idea.getType()} do CST (Idea.java:489-507). */
    static final String[] TYPE_NAMES = {
        "AbstractObject", "Property", "Link", "QualityDimension", "Episode", "Composite",
        "Aggregate", "Configuration", "TimeStep", "Property (lei)", "AbstractObject (lei)",
        "Episode (lei)", "Property (possibilidade)", "AbstractObject (possibilidade)",
        "Episode (possibilidade)", "ActionPossibility", "Action", "ActionCategory", "Goal",
    };

    static final String[] SCOPE_NAMES = {"possibilidade", "existente", "lei"};

    private final JTree tree;
    private final DefaultTableModel fields;
    private final JLabel title;

    /** Um no da arvore: a Idea e se ela ja apareceu antes no caminho (laco). */
    record Node(Idea idea, boolean repeated) {
        @Override
        public String toString() {
            String s = idea.getName() + " = " + summarize(idea.getValue())
                + "   [" + typeName(idea.getType()) + ", id " + idea.getId() + "]";
            return repeated ? s + "   (ja mostrada, laco)" : s;
        }
    }

    public IdeaView() {
        super(new BorderLayout());
        title = new JLabel(" nenhuma Idea selecionada");
        tree = new JTree(new DefaultTreeModel(new DefaultMutableTreeNode("(vazio)")));
        tree.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        tree.setRowHeight(0);
        DefaultTreeCellRenderer renderer = new DefaultTreeCellRenderer() {
            @Override
            public Component getTreeCellRendererComponent(JTree t, Object value, boolean sel, boolean expanded,
                    boolean leaf, int row, boolean hasFocus) {
                super.getTreeCellRendererComponent(t, value, sel, expanded, leaf, row, hasFocus);
                setIcon(null);
                return this;
            }
        };
        tree.setCellRenderer(renderer);
        tree.addTreeSelectionListener(e -> {
            Object last = e.getPath() == null ? null : e.getPath().getLastPathComponent();
            if (last instanceof DefaultMutableTreeNode n && n.getUserObject() instanceof Node node) {
                showFields(node.idea());
            }
        });

        fields = new DefaultTableModel(new Object[] {"campo", "valor"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable table = new JTable(fields);
        table.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        table.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
        table.getColumnModel().getColumn(0).setMinWidth(120);
        table.getColumnModel().getColumn(0).setMaxWidth(140);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JScrollPane(tree), new JScrollPane(table));
        split.setResizeWeight(0.55);
        add(title, BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);
        setPreferredSize(new Dimension(700, 260));
    }

    /** Mostra a Idea, com a arvore toda expandida e a raiz selecionada. */
    public void show(Idea idea, String caption) {
        title.setText(" " + caption);
        DefaultMutableTreeNode root = build(idea, Collections.newSetFromMap(new IdentityHashMap<>()));
        tree.setModel(new DefaultTreeModel(root));
        for (int i = 0; i < tree.getRowCount(); i++) {
            tree.expandRow(i);
        }
        tree.setSelectionPath(new TreePath(root.getPath()));
        showFields(idea);
    }

    private static DefaultMutableTreeNode build(Idea idea, Set<Idea> path) {
        boolean repeated = path.contains(idea);
        DefaultMutableTreeNode node = new DefaultMutableTreeNode(new Node(idea, repeated));
        if (!repeated) {
            path.add(idea);
            for (Idea child : idea.getL()) {
                node.add(build(child, path));
            }
            path.remove(idea);
        }
        return node;
    }

    private void showFields(Idea idea) {
        fields.setRowCount(0);
        Object v = idea.getValue();
        int scope = idea.getScope();
        fields.addRow(new Object[] {"id", idea.getId()});
        fields.addRow(new Object[] {"nome", idea.getName()});
        fields.addRow(new Object[] {"nome completo", idea.getFullName()});
        fields.addRow(new Object[] {"tipo", idea.getType() + " (" + typeName(idea.getType()) + ")"});
        fields.addRow(new Object[] {"categoria", idea.getCategory()});
        fields.addRow(new Object[] {"escopo", scope + " (" + (scope >= 0 && scope < SCOPE_NAMES.length ? SCOPE_NAMES[scope] : "?") + ")"});
        fields.addRow(new Object[] {"crenca", idea.getBelief()});
        fields.addRow(new Object[] {"limiar", idea.getThreshold()});
        fields.addRow(new Object[] {"filhos", idea.getL().size()});
        fields.addRow(new Object[] {"classe do valor", v == null ? "null" : v.getClass().getSimpleName()});
        fields.addRow(new Object[] {"valor", summarize(v)});
        if (v instanceof int[][] m && m.length > 0) {
            int c = m[m.length / 2][m[0].length / 2];
            fields.addRow(new Object[] {"pixel central", String.format("(%d,%d) = #%06X  R=%d G=%d B=%d",
                m[0].length / 2, m.length / 2, c & 0xFFFFFF, (c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF)});
        }
    }

    static String typeName(int type) {
        return type >= 0 && type < TYPE_NAMES.length ? TYPE_NAMES[type] : "tipo " + type;
    }

    /** Valor em uma linha: matrizes e arrays pelo formato, Habits e Categories pela classe. */
    static String summarize(Object v) {
        if (v == null) {
            return "null";
        }
        if (v instanceof int[][] m) {
            int w = m.length == 0 ? 0 : m[0].length;
            return "matriz " + w + "x" + m.length + " RGB (int[" + m.length + "][" + w + "])";
        }
        if (v.getClass().isArray()) {
            return v.getClass().getComponentType().getSimpleName() + "[" + Array.getLength(v) + "]";
        }
        if (v instanceof Habit) {
            return "Habit " + v.getClass().getSimpleName();
        }
        if (v instanceof Category) {
            return "Category " + v.getClass().getSimpleName();
        }
        if (v instanceof Double d) {
            return String.format("%.4f", d);
        }
        String s = String.valueOf(v);
        return s.length() > 60 ? s.substring(0, 57) + "..." : s;
    }
}
