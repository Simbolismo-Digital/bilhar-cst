package br.unicamp.abwm.bilhar;

import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.abwm.bilhar.world.Recording;
import br.unicamp.cst.core.entities.Codelet;
import br.unicamp.cst.core.entities.MemoryObject;
import br.unicamp.cst.core.entities.Mind;
import br.unicamp.cst.representation.idea.Idea;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.Semaphore;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import javax.swing.table.AbstractTableModel;

/**
 * Base dos depuradores ({@link SensorDebug}, {@link PerceiveDebug},
 * {@link EpisodeDebug}, {@link AffordancesDebug}, {@link CausalDebug}): uma
 * rodada da gravacao
 * numa Mind do CST, com o {@link CameraSensorCodelet}
 * publicando em CAMERA e um codelet observador numa memoria escolhida pela
 * subclasse. O observador so enfileira a chegada (o CST o chama na thread de
 * quem escreveu na memoria, e trabalho ali atrasaria o sensor); uma thread
 * de analise mede, imprime e desenha depois.
 *
 * <p>Janela: o frame (com a sobreposicao que a subclasse quiser) em cima;
 * embaixo, uma tabela com rolagem, uma linha por frame, preenchida ao vivo,
 * ao lado das abas "Idea" ({@link IdeaView}), "Idea (texto)", a aba extra da
 * subclasse, se houver, e "Resumo".
 * Clicar numa linha mostra aquele frame; o botao "ao vivo" volta ao ultimo;
 * no fim, o botao "repetir a rodada" roda tudo de novo, numa Mind nova, na
 * mesma janela (as threads de Timer da Mind anterior ficam vivas, bug A, ate
 * a janela fechar).
 * Sem tela, so console e o arquivo {@code build/<nome>/resumo.txt}.
 *
 * <p>Tudo vem do que o observador leu das memorias; nada vem da verdade de campo.
 *
 * @param <R> a linha que a subclasse produz por frame
 */
abstract class DebugRun<R extends DebugRun.Row> {

    /** O que a janela e a tabela precisam de cada frame analisado. */
    interface Row {
        int index();

        double t();

        long timestamp();

        /** Pixels do frame, para desenhar. */
        int[][] pixels();

        /** A Idea mostrada na aba "Idea" e impressa na aba "Idea (texto)". */
        Idea shown();

        /** O {@code toStringFull(true)} da Idea mostrada, calculado na analise. */
        String ideaTree();

        /** Legenda da {@link IdeaView}. */
        String caption();

        /** Linha de estado no alto da janela. */
        String status(int seq, int total);

        /** Sobreposicao sobre o frame; por padrao nenhuma. */
        default void overlay(BufferedImage image) { }

        /** Idea da aba extra ({@link #extraTab()}), ou nula. */
        default Idea extra() {
            return null;
        }

        /** Legenda da aba extra. */
        default String extraCaption() {
            return "";
        }
    }

    /** Uma chegada, anotada pelo observador: o frame em CAMERA, o que estava na memoria observada e o timestamp dela. */
    record Arrival(Idea frame, Idea payload, long timestamp) { }

    /** Nome da pasta do resumo em {@code build/}. */
    abstract String name();

    abstract String windowTitle();

    abstract String[] columns();

    /** Formato ({@code String.format}) de uma linha da tabela em texto, com uma conversao por coluna e {@code %n} no fim. */
    abstract String tableFormat();

    /** Liga o que a subclasse precisa na Mind e devolve a memoria que o observador acompanha. Pode imprimir no console. */
    abstract MemoryObject wire(Mind mind, MemoryObject camera);

    /** Nome da memoria observada, para o {@code getInput} do observador. */
    abstract String watched();

    /** Analisa uma chegada (na thread de analise). */
    abstract R analyze(int seq, Arrival arrival, R previous);

    /** Linha de console de um frame (e o que mais a subclasse quiser imprimir). */
    abstract void print(R row);

    /** Celulas da linha {@code i} da tabela, na ordem de {@link #columns()}. */
    abstract Object[] cells(List<R> rows, int i);

    abstract String summaryTitle();

    /**
     * Nome de uma aba extra com uma segunda {@link IdeaView}, para a Idea de
     * {@link Row#extra()}; nulo para nao ter. A aba comeca recolhida (so a raiz
     * aberta) e e atualizada ao clicar numa linha e no fim da rodada, nao a
     * cada frame (a Idea pode ter milhares de nos), salvo com {@link #liveUpdates()}.
     */
    String extraTab() {
        return null;
    }

    /**
     * Ao vivo: a cada chegada, a aba extra acompanha o frame mostrado e a tabela
     * inteira e repintada (celulas de linhas antigas podem mudar com o que
     * chegou depois). Padrao: nao; os depuradores da F3 a F5 ficam como eram.
     */
    boolean liveUpdates() {
        return false;
    }

    /**
     * Frame (o {@code index} da linha) a selecionar quando o usuario clica num
     * no da aba extra, dado o caminho de Ideas da raiz ate o no; nulo para nao
     * fazer nada. Padrao: nulo.
     */
    Integer frameOfExtraSelection(List<Idea> path) {
        return null;
    }

    /** Zera o estado da subclasse antes de repetir a rodada; padrao: nada. */
    void reset() {
    }

    /** A aba extra comeca expandida? Padrao: recolhida (o Episode da F5 tem milhares de nos). */
    boolean extraExpanded() {
        return false;
    }

    abstract List<String> summary(List<R> rows, Recording rec, CameraSensorCodelet sensor, long elapsed);

    /** Tabela em texto: cabecalho e uma linha por frame. */
    String table(List<R> rows) {
        String fmt = tableFormat();
        StringBuilder sb = new StringBuilder(String.format(fmt, (Object[]) columns()));
        for (int i = 0; i < rows.size(); i++) {
            Object[] r = cells(rows, i);
            String[] text = new String[r.length];
            for (int k = 0; k < r.length; k++) {
                text[k] = String.valueOf(r[k]);
            }
            sb.append(String.format(fmt, (Object[]) text));
        }
        return sb.toString();
    }

    /**
     * Roda a depuracao com os argumentos da linha de comando. Com janela, no
     * fim de cada rodada o botao "repetir a rodada" roda tudo de novo, numa
     * Mind nova, na mesma janela; fechar a janela encerra.
     */
    void run(String[] args) throws InterruptedException {
        Path dir = Path.of("src/test/resources/recordings/padrao");
        boolean noWindow = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--recording" -> dir = Path.of(args[++i]);
                case "--no-window" -> noWindow = true;
                default -> {
                    System.err.println("argumento desconhecido: " + args[i]);
                    System.exit(2);
                }
            }
        }

        Recording rec = Recording.load(dir);
        String header = String.format("gravacao %s: %d frames %dx%d a %.0f fps, t de %.2f a %.2f s",
            dir, rec.frames(), rec.width(), rec.height(), rec.fps(), rec.time(0), rec.time(rec.frames() - 1));
        System.out.println(header);

        boolean window = !noWindow && !GraphicsEnvironment.isHeadless();
        Viewer viewer = window ? new Viewer(rec.width(), rec.height(), header) : null;
        if (!window) {
            System.out.println("sem janela (" + (noWindow ? "--no-window" : "ambiente sem tela") + "): so console");
        }
        while (true) {
            round(rec, header, viewer);
            if (viewer == null) {
                // Os codelets do CST usam java.util.Timer, cuja thread nao e daemon
                // (bug A em BUGS_CST.md): sem isto a JVM ficaria viva depois do fim.
                System.exit(0);
            }
            System.out.println("feche a janela para sair, ou clique em \"repetir a rodada\"");
            viewer.awaitReplay();
            reset();
            viewer.restart(header);
            System.out.println();
            System.out.println("=== nova rodada ===");
        }
    }

    /** Uma rodada: Mind nova, sensor do primeiro ao ultimo frame, resumo. */
    private void round(Recording rec, String header, Viewer viewer) throws InterruptedException {
        Mind mind = new Mind();
        MemoryObject camera = mind.createMemoryObject(CameraSensorCodelet.MEMORY);
        CameraSensorCodelet sensor = new CameraSensorCodelet(rec);
        sensor.addOutput(camera);
        MemoryObject watched = wire(mind, camera);

        List<R> rows = new CopyOnWriteArrayList<>();
        BlockingQueue<Arrival> arrivals = new LinkedBlockingQueue<>();
        final String watchedName = watched();
        Codelet observer = new Codelet() {
            MemoryObject in;

            @Override
            public void accessMemoryObjects() {
                in = (MemoryObject) getInput(watchedName, 0);
            }

            @Override
            public void calculateActivation() {
                // nao usa ativacao
            }

            @Override
            public void proc() {
                arrivals.add(new Arrival((Idea) camera.getI(), (Idea) in.getI(), in.getTimestamp()));
            }
        };
        Thread analysis = new Thread(() -> {
            R previous = null;
            try {
                while (true) {
                    Arrival a = arrivals.take();
                    if (a.payload() == null) {
                        return;
                    }
                    R row = analyze(rows.size(), a, previous);
                    previous = row;
                    rows.add(row);
                    print(row);
                    if (viewer != null) {
                        viewer.received(row);
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "analise");
        analysis.setDaemon(true);
        analysis.start();
        observer.setName(getClass().getSimpleName() + "Observer");
        observer.setIsMemoryObserver(true);
        observer.addInput(watched);

        mind.insertCodelet(sensor);
        mind.insertCodelet(observer);
        long start = System.currentTimeMillis();
        // Prazo: o dobro da duracao da gravacao mais 10 s. Se o sensor nao
        // achar a memoria de saida, o CST so registra um erro por ciclo e o
        // sensor nunca termina; sem prazo a rodada ficaria parada para sempre.
        long deadline = start + Math.round(2000.0 * rec.frames() / rec.fps()) + 10_000;
        mind.start();
        while (!sensor.finished() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        if (!sensor.finished()) {
            System.out.printf("AVISO: o sensor nao terminou no prazo; publicou %d de %d frames. "
                + "Confira se a memoria %s esta ligada como saida do sensor.%n",
                sensor.published(), rec.frames(), CameraSensorCodelet.MEMORY);
        }
        Thread.sleep(sensor.periodMillis());
        mind.shutDown();
        long elapsed = System.currentTimeMillis() - start;
        arrivals.add(new Arrival(null, null, 0));
        analysis.join();

        List<String> summary = summary(rows, rec, sensor, elapsed);
        String table = table(rows);
        System.out.println();
        System.out.println("=== " + summaryTitle() + " ===");
        System.out.print(table);
        summary.forEach(System.out::println);
        Path out = Path.of("build/" + name() + "/resumo.txt");
        try {
            Files.createDirectories(out.getParent());
            Files.writeString(out, header + "\n\n" + table + String.join("\n", summary) + "\n");
            System.out.println("resumo gravado em " + out.toAbsolutePath());
        } catch (IOException e) {
            System.err.println("nao consegui gravar " + out + ": " + e.getMessage());
        }

        if (viewer != null) {
            viewer.finished(summary);
        }
    }

    /** Janela: frame atual (ou o selecionado), abas da Idea e do resumo, e a tabela de todos os frames. */
    final class Viewer {
        private final JFrame frame;
        private final JPanel canvas;
        private final BufferedImage image;
        private final IdeaView ideaView = new IdeaView();
        private final IdeaView extraView = extraTab() == null ? null : new IdeaView(extraExpanded());
        private final JTextArea ideaText;
        private final JTextArea summaryText;
        private final JTabbedPane tabs;
        private final JLabel status;
        private final JTable table;
        private final RowsModel model = new RowsModel();
        private final JButton replay = new JButton("repetir a rodada");
        private final Semaphore replayRequests = new Semaphore(0);
        /** Verdadeiro enquanto a selecao da tabela vem de um clique na aba extra. */
        private boolean selectingFromExtra;

        Viewer(int width, int height, String header) {
            image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            canvas = new JPanel() {
                @Override
                protected void paintComponent(Graphics g) {
                    super.paintComponent(g);
                    g.drawImage(image, 0, 0, null);
                }
            };
            canvas.setPreferredSize(new Dimension(width, height));

            table = new JTable(model);
            table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            table.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            table.setAutoCreateRowSorter(false);
            table.getSelectionModel().addListSelectionListener(e -> {
                if (!e.getValueIsAdjusting() && table.getSelectedRow() >= 0) {
                    display(model.get(table.getSelectedRow()), table.getSelectedRow());
                    if (!selectingFromExtra) {
                        showExtra(model.get(table.getSelectedRow()));
                    }
                }
            });
            if (extraView != null) {
                // clicar num no da aba extra pode levar a um frame; a aba extra fica como esta
                extraView.onSelect(path -> {
                    Integer frameIndex = frameOfExtraSelection(path);
                    if (frameIndex == null) {
                        return;
                    }
                    for (int i = 0; i < model.getRowCount(); i++) {
                        if (model.get(i).index() == frameIndex) {
                            selectingFromExtra = true;
                            try {
                                table.setRowSelectionInterval(i, i);
                                table.scrollRectToVisible(table.getCellRect(i, 0, true));
                            } finally {
                                selectingFromExtra = false;
                            }
                            return;
                        }
                    }
                });
            }
            JScrollPane tableScroll = new JScrollPane(table);
            tableScroll.setPreferredSize(new Dimension(width, 300));

            ideaText = new JTextArea(8, 60);
            ideaText.setEditable(false);
            ideaText.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
            summaryText = new JTextArea(6, 40);
            summaryText.setEditable(false);
            summaryText.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            summaryText.setText(header + "\n(rodando...)");
            tabs = new JTabbedPane();
            tabs.addTab("Idea", ideaView);
            tabs.addTab("Idea (texto)", new JScrollPane(ideaText));
            if (extraView != null) {
                tabs.addTab(extraTab(), extraView);
            }
            tabs.addTab("Resumo", new JScrollPane(summaryText));

            JSplitPane bottom = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, tableScroll, tabs);
            bottom.setResizeWeight(0.55);

            status = new JLabel(" ");
            JButton live = new JButton("ao vivo / ultimo frame");
            live.addActionListener(e -> {
                table.clearSelection();
                if (model.getRowCount() > 0) {
                    display(model.get(model.getRowCount() - 1), model.getRowCount() - 1);
                    showExtra(model.get(model.getRowCount() - 1));
                }
            });
            replay.setEnabled(false);
            replay.addActionListener(e -> {
                replay.setEnabled(false);
                replayRequests.release();
            });
            JPanel buttons = new JPanel();
            buttons.add(replay);
            buttons.add(live);
            JPanel top = new JPanel(new BorderLayout());
            top.add(status, BorderLayout.CENTER);
            top.add(buttons, BorderLayout.EAST);

            JSplitPane main = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(canvas), bottom);
            main.setResizeWeight(0.6);

            frame = new JFrame(windowTitle());
            frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
            frame.setLayout(new BorderLayout());
            frame.add(top, BorderLayout.NORTH);
            frame.add(main, BorderLayout.CENTER);
            frame.pack();
            frame.setLocationByPlatform(true);
            frame.setVisible(true);
        }

        /** Chamado pela analise a cada frame. */
        void received(R row) {
            SwingUtilities.invokeLater(() -> {
                model.add(row);
                if (liveUpdates() && model.getRowCount() > 1) {
                    model.fireTableRowsUpdated(0, model.getRowCount() - 2);
                }
                if (table.getSelectedRow() < 0) {
                    int last = model.getRowCount() - 1;
                    display(row, last);
                    if (liveUpdates()) {
                        showExtra(row);
                    }
                    table.scrollRectToVisible(table.getCellRect(last, 0, true));
                }
            });
        }

        private void display(R row, int seq) {
            int[][] px = row.pixels();
            int w = Math.min(image.getWidth(), px[0].length);
            for (int y = 0; y < Math.min(image.getHeight(), px.length); y++) {
                image.setRGB(0, y, w, 1, px[y], 0, w);
            }
            row.overlay(image);
            status.setText(row.status(seq, model.getRowCount()));
            ideaText.setText(String.format("memoria %s  timestamp=%d%nframe index=%d  t=%.3f s%n%s",
                watched(), row.timestamp(), row.index(), row.t(), row.ideaTree()));
            ideaView.show(row.shown(), row.caption());
            canvas.repaint();
        }

        private void showExtra(R row) {
            if (extraView == null) {
                return;
            }
            if (row.extra() != null) {
                extraView.show(row.extra(), row.extraCaption());
            } else {
                extraView.clear(row.extraCaption());
            }
        }

        void finished(List<String> summary) {
            SwingUtilities.invokeLater(() -> {
                frame.setTitle(windowTitle() + "  (fim da gravacao, clique numa linha para ver o frame)");
                summaryText.setText(String.join("\n", summary));
                tabs.setTitleAt(tabs.getTabCount() - 1, "Resumo (fim)");
                if (model.getRowCount() > 0) {
                    int shown = table.getSelectedRow() >= 0 ? table.getSelectedRow() : model.getRowCount() - 1;
                    showExtra(model.get(shown));
                }
                replay.setEnabled(true);
            });
        }

        /** Espera o clique em "repetir a rodada". */
        void awaitReplay() throws InterruptedException {
            replayRequests.acquire();
        }

        /** Limpa a janela para uma rodada nova. */
        void restart(String header) throws InterruptedException {
            try {
                SwingUtilities.invokeAndWait(() -> {
                    table.clearSelection();
                    model.clear();
                    frame.setTitle(windowTitle());
                    summaryText.setText(header + "\n(rodando...)");
                    tabs.setTitleAt(tabs.getTabCount() - 1, "Resumo");
                    status.setText(" ");
                    if (extraView != null) {
                        extraView.clear("");
                    }
                });
            } catch (java.lang.reflect.InvocationTargetException e) {
                throw new IllegalStateException(e.getCause());
            }
        }
    }

    /** Modelo da tabela: uma linha por frame analisado. */
    final class RowsModel extends AbstractTableModel {
        private final List<R> rows = new CopyOnWriteArrayList<>();

        void add(R row) {
            rows.add(row);
            fireTableRowsInserted(rows.size() - 1, rows.size() - 1);
        }

        R get(int i) {
            return rows.get(i);
        }

        void clear() {
            rows.clear();
            fireTableDataChanged();
        }

        @Override
        public int getRowCount() {
            return rows.size();
        }

        @Override
        public int getColumnCount() {
            return columns().length;
        }

        @Override
        public String getColumnName(int column) {
            return columns()[column];
        }

        @Override
        public Object getValueAt(int rowIndex, int columnIndex) {
            return cells(rows, rowIndex)[columnIndex];
        }
    }
}
