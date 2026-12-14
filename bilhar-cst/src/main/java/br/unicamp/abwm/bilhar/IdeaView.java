package br.unicamp.abwm.bilhar;

import br.unicamp.cst.representation.idea.Category;
import br.unicamp.cst.representation.idea.Habit;
import br.unicamp.cst.representation.idea.Idea;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableColumn;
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
    private final JTable table;
    private final DefaultTableModel fields;
    private final JLabel title;
    private final JSplitPane split;
    private final boolean startExpanded;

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
        this(true);
    }

    /**
     * @param startExpanded se a arvore abre toda expandida ao mostrar uma Idea;
     *                      com {@code false} so a raiz fica aberta
     */
    public IdeaView(boolean startExpanded) {
        super(new BorderLayout());
        this.startExpanded = startExpanded;
        title = new JLabel(" nenhuma Idea selecionada");
        // A legenda nao impoe largura minima: o JLabel ja a corta com "..." quando falta espaco, e o
        // minimo do texto inteiro subia pelo JSplitPane do DebugRun ate esmagar a tabela de frames.
        title.setMinimumSize(new Dimension(0, title.getPreferredSize().height));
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
            if (selectionListener != null && e.getPath() != null && e.isAddedPath()) {
                List<Idea> ideas = new ArrayList<>();
                for (Object o : e.getPath().getPath()) {
                    if (o instanceof DefaultMutableTreeNode n && n.getUserObject() instanceof Node node) {
                        ideas.add(node.idea());
                    }
                }
                selectionListener.accept(ideas);
            }
        });

        fields = new DefaultTableModel(new Object[] {"campo", "valor"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        table = new JTable(fields);
        table.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        // Largura das colunas pelo conteudo (ver fitColumns); com AUTO_RESIZE o valor era cortado.
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);

        split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JScrollPane(tree), new JScrollPane(table));
        split.setResizeWeight(0.55);
        split.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                fit();
            }
        });
        JButton expandAll = new JButton("expandir tudo");
        expandAll.addActionListener(e -> expandAll());
        JButton collapseAll = new JButton("recolher tudo");
        collapseAll.addActionListener(e -> collapseAll());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        buttons.add(expandAll);
        buttons.add(collapseAll);
        JPanel top = new JPanel(new BorderLayout());
        top.add(title, BorderLayout.CENTER);
        top.add(buttons, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);
        setPreferredSize(new Dimension(700, 260));
    }

    /** Mostra a Idea com a raiz selecionada: a arvore toda expandida, ou so a raiz aberta, conforme o construtor. */
    /** Quem quer saber do no selecionado: recebe o caminho de Ideas da raiz ate ele. */
    private Consumer<List<Idea>> selectionListener;

    /** Avisa {@code listener} a cada selecao na arvore, com o caminho da raiz ate o no. */
    public void onSelect(Consumer<List<Idea>> listener) {
        this.selectionListener = listener;
    }

    /** Esvazia a arvore e os campos, deixando so a legenda. */
    public void clear(String caption) {
        title.setText(" " + caption);
        tree.setModel(new DefaultTreeModel(null));
        fields.setRowCount(0);
    }

    public void show(Idea idea, String caption) {
        title.setText(" " + caption);
        DefaultMutableTreeNode root = build(idea, Collections.newSetFromMap(new IdentityHashMap<>()));
        tree.setModel(new DefaultTreeModel(root));
        if (startExpanded) {
            expandAll();
        } else {
            collapseAll();
        }
        tree.setSelectionPath(new TreePath(root.getPath()));
        showFields(idea);
        fit();
    }

    /** Abre todos os nos. */
    public void expandAll() {
        for (int i = 0; i < tree.getRowCount(); i++) {
            tree.expandRow(i);
        }
        fit();
    }

    /** Fecha todos os nos, deixando so a raiz aberta (os filhos diretos visiveis). */
    public void collapseAll() {
        for (int i = tree.getRowCount() - 1; i > 0; i--) {
            tree.collapseRow(i);
        }
        tree.expandRow(0);
        fit();
    }

    /**
     * Ajusta a janela ao texto: o divisor vai para a largura da linha mais
     * longa da arvore (ate 70% do painel), e cada coluna da tabela fica com a
     * largura do seu conteudo mais longo, a de valor esticada ate o fim.
     */
    private void fit() {
        SwingUtilities.invokeLater(() -> {
            int treeWidth = tree.getPreferredSize().width + 28;
            int total = split.getWidth();
            if (total > 0) {
                split.setDividerLocation(Math.min(treeWidth, (int) (total * 0.7)));
            }
            fitColumns();
        });
    }

    private void fitColumns() {
        int sum = 0;
        for (int c = 0; c < table.getColumnCount(); c++) {
            TableColumn column = table.getColumnModel().getColumn(c);
            Component header = table.getTableHeader().getDefaultRenderer()
                .getTableCellRendererComponent(table, column.getHeaderValue(), false, false, 0, c);
            int width = header.getPreferredSize().width + 12;
            for (int r = 0; r < table.getRowCount(); r++) {
                Component cell = table.prepareRenderer(table.getCellRenderer(r, c), r, c);
                width = Math.max(width, cell.getPreferredSize().width + 12);
            }
            column.setPreferredWidth(width);
            sum += width;
        }
        Component viewport = table.getParent();
        if (viewport != null && table.getColumnCount() > 0 && viewport.getWidth() > sum) {
            TableColumn last = table.getColumnModel().getColumn(table.getColumnCount() - 1);
            last.setPreferredWidth(last.getPreferredWidth() + viewport.getWidth() - sum);
        }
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
        fitColumns();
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
        if (v instanceof Idea i) {
            // um Link: a Idea apontada, pelo nome (no CST 1.6.1 a propria Idea implementa Habit)
            return "-> " + i.getName() + " (id " + i.getId() + ")";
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
        return s.length() > 200 ? s.substring(0, 197) + "..." : s;
    }
}
