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
 * Depuracao do sensor (F3): uma unica rodada da gravacao numa Mind do CST,
 * com o CameraSensorCodelet publicando na memoria CAMERA e um codelet
 * observador registrando o que chega. Ao final, um resumo de todos os frames
 * recebidos: numa tabela com rolagem na janela (clicar numa linha mostra
 * aquele frame e a visualizacao da sua Idea, em {@link IdeaView}), no console e em
 * {@code build/sensor-debug/resumo.txt}. Sem tela, so console e arquivo.
 *
 * <p>Tudo vem do que o observador leu da memoria; nada vem da verdade de campo.
 *
 * <pre>
 * uso: SensorDebug [--recording pasta] [--no-window]
 * </pre>
 */
public final class SensorDebug {

    /** Soma das diferencas absolutas de R, G e B acima da qual um pixel conta como mudado (ruido do JPEG fica abaixo). */
    static final int CHANGE_THRESHOLD = 60;

    private SensorDebug() { }

    /** O que o observador registrou de um frame recebido. */
    record FrameStat(
            int seq, int index, double t, long timestamp, long ideaId, String ideaTree,
            int width, int height, double meanR, double meanG, double meanB,
            int changed, int x0, int y0, int x1, int y1, Idea idea) {

        String region() {
            return changed == 0 ? "-" : String.format("(%d,%d)-(%d,%d)", x0, y0, x1, y1);
        }
    }

    public static void main(String[] args) throws InterruptedException {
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

        List<FrameStat> stats = new CopyOnWriteArrayList<>();
        // O CST chama o observador na thread do sensor (quem escreve na memoria
        // notifica). Para nao atrasar o sensor, o observador so anota a chegada
        // nesta fila; a thread "analise" mede, imprime e desenha depois. Cada
        // frame e uma matriz nova que ninguem altera, entao processar depois
        // da o mesmo resultado; o timestamp e o capturado na chegada.
        BlockingQueue<Arrival> arrivals = new LinkedBlockingQueue<>();
        Mind mind = new Mind();
        MemoryObject camera = mind.createMemoryObject(CameraSensorCodelet.MEMORY);
        CameraSensorCodelet sensor = new CameraSensorCodelet(rec);
        sensor.addOutput(camera);

        Codelet observer = new Codelet() {
            MemoryObject in;

            @Override
            public void accessMemoryObjects() {
                in = (MemoryObject) getInput(CameraSensorCodelet.MEMORY, 0);
            }

            @Override
            public void calculateActivation() {
                // nao usa ativacao
            }

            @Override
            public void proc() {
                arrivals.add(new Arrival((Idea) in.getI(), in.getTimestamp()));
            }
        };
        Thread analysis = new Thread(() -> {
            int[][] previous = null;
            try {
                while (true) {
                    Arrival a = arrivals.take();
                    if (a.idea() == null) {
                        return;
                    }
                    FrameStat s = measure(stats.size(), a.idea(), a.timestamp(), previous);
                    previous = (int[][]) a.idea().getValue();
                    stats.add(s);
                    System.out.printf("CAMERA  index=%3d  t=%6.3f s  timestamp=%d  idea<%d>%n", s.index(), s.t(), s.timestamp(), s.ideaId());
                    if (s.seq() == 0) {
                        System.out.print(s.ideaTree());
                    }
                    if (viewer != null) {
                        viewer.received(s);
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "analise");
        analysis.setDaemon(true);
        analysis.start();
        observer.setName("SensorDebugObserver");
        observer.setIsMemoryObserver(true);
        observer.addInput(camera);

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
        arrivals.add(new Arrival(null, 0));
        analysis.join();

        List<String> summary = summary(stats, rec, sensor, elapsed);
        String table = table(stats);
        System.out.println();
        System.out.println("=== resumo dos frames recebidos em CAMERA ===");
        System.out.print(table);
        summary.forEach(System.out::println);
        Path out = Path.of("build/sensor-debug/resumo.txt");
        try {
            Files.createDirectories(out.getParent());
            Files.writeString(out, header + "\n\n" + table + String.join("\n", summary) + "\n");
            System.out.println("resumo gravado em " + out.toAbsolutePath());
        } catch (IOException e) {
            System.err.println("nao consegui gravar " + out + ": " + e.getMessage());
        }

        if (viewer != null) {
            viewer.finished(summary);
            System.out.println("feche a janela para sair");
        } else {
            // Os codelets do CST usam java.util.Timer, cuja thread nao e daemon:
            // sem isto a JVM ficaria viva depois do fim da gravacao.
            System.exit(0);
        }
    }

    /** Uma chegada na memoria CAMERA, anotada pelo observador; {@code idea == null} encerra a analise. */
    record Arrival(Idea idea, long timestamp) { }

    /** Mede um frame recebido: cor media e pixels que mudaram em relacao ao frame anterior. */
    static FrameStat measure(int seq, Idea idea, long timestamp, int[][] previous) {
        int[][] px = (int[][]) idea.getValue();
        int h = px.length;
        int w = px[0].length;
        long sr = 0;
        long sg = 0;
        long sb = 0;
        int changed = 0;
        int x0 = Integer.MAX_VALUE;
        int y0 = Integer.MAX_VALUE;
        int x1 = -1;
        int y1 = -1;
        for (int y = 0; y < h; y++) {
            int[] row = px[y];
            for (int x = 0; x < w; x++) {
                int v = row[x];
                int r = (v >> 16) & 0xFF;
                int g = (v >> 8) & 0xFF;
                int b = v & 0xFF;
                sr += r;
                sg += g;
                sb += b;
                if (previous != null) {
                    int p = previous[y][x];
                    int d = Math.abs(r - ((p >> 16) & 0xFF)) + Math.abs(g - ((p >> 8) & 0xFF)) + Math.abs(b - (p & 0xFF));
                    if (d > CHANGE_THRESHOLD) {
                        changed++;
                        x0 = Math.min(x0, x);
                        y0 = Math.min(y0, y);
                        x1 = Math.max(x1, x);
                        y1 = Math.max(y1, y);
                    }
                }
            }
        }
        double n = (double) w * h;
        int index = (Integer) idea.get(CameraSensorCodelet.INDEX).getValue();
        double t = (Double) idea.get(CameraSensorCodelet.TIME).getValue();
        return new FrameStat(seq, index, t, timestamp, idea.getId(), idea.toStringFull(true),
            w, h, sr / n, sg / n, sb / n, changed, x0, y0, x1, y1, idea);
    }

    static final String[] COLUMNS = {
        "#", "index", "t (s)", "dt (s)", "chegada (ms)", "intervalo (ms)", "idea id",
        "tamanho", "RGB medio", "pixels mudados", "regiao mudada", "ordem"
    };

    /** Valores de uma linha da tabela, na ordem de {@link #COLUMNS}. */
    static Object[] row(List<FrameStat> stats, int i) {
        FrameStat s = stats.get(i);
        FrameStat p = i > 0 ? stats.get(i - 1) : null;
        long first = stats.get(0).timestamp();
        String order;
        if (p == null) {
            order = s.index() == 0 ? "ok" : "comeca em " + s.index();
        } else if (s.index() == p.index() + 1) {
            order = "ok";
        } else if (s.index() == p.index()) {
            order = "REPETIDO";
        } else {
            order = "PULOU " + (s.index() - p.index() - 1);
        }
        return new Object[] {
            s.seq(),
            s.index(),
            String.format("%.3f", s.t()),
            p == null ? "-" : String.format("%.3f", s.t() - p.t()),
            s.timestamp() - first,
            p == null ? "-" : String.valueOf(s.timestamp() - p.timestamp()),
            s.ideaId(),
            s.width() + "x" + s.height(),
            String.format("%3.0f %3.0f %3.0f", s.meanR(), s.meanG(), s.meanB()),
            p == null ? "-" : String.valueOf(s.changed()),
            p == null ? "-" : s.region(),
            order,
        };
    }

    static String table(List<FrameStat> stats) {
        String fmt = "%4s %5s %7s %6s %12s %14s %7s %8s %12s %14s %22s  %s%n";
        StringBuilder sb = new StringBuilder(String.format(fmt, (Object[]) COLUMNS));
        for (int i = 0; i < stats.size(); i++) {
            Object[] r = row(stats, i);
            String[] cells = new String[r.length];
            for (int k = 0; k < r.length; k++) {
                cells[k] = String.valueOf(r[k]);
            }
            sb.append(String.format(fmt, (Object[]) cells));
        }
        return sb.toString();
    }

    static List<String> summary(List<FrameStat> stats, Recording rec, CameraSensorCodelet sensor, long elapsed) {
        if (stats.isEmpty()) {
            return List.of(
                String.format("frames recebidos: 0 de %d na gravacao (o sensor publicou %d)", rec.frames(), sensor.published()),
                "nenhum frame chegou ao observador: confira o nome da memoria e as ligacoes de entrada/saida",
                String.format("duracao da rodada: %.2f s", elapsed / 1000.0));
        }
        int repeated = 0;
        int skipped = 0;
        long minGap = Long.MAX_VALUE;
        long maxGap = 0;
        long sumGap = 0;
        int moving = 0;
        for (int i = 1; i < stats.size(); i++) {
            FrameStat s = stats.get(i);
            FrameStat p = stats.get(i - 1);
            if (s.index() == p.index()) {
                repeated++;
            } else if (s.index() > p.index() + 1) {
                skipped += s.index() - p.index() - 1;
            }
            long gap = s.timestamp() - p.timestamp();
            minGap = Math.min(minGap, gap);
            maxGap = Math.max(maxGap, gap);
            sumGap += gap;
            if (s.changed() > 0) {
                moving++;
            }
        }
        int gaps = Math.max(1, stats.size() - 1);
        return List.of(
            String.format("frames recebidos: %d de %d na gravacao (repetidos %d, pulados %d)",
                stats.size(), rec.frames(), repeated, skipped),
            String.format("t: de %.3f a %.3f s", stats.get(0).t(), stats.get(stats.size() - 1).t()),
            String.format("intervalo entre chegadas: medio %.1f ms, min %d ms, max %d ms (periodo da gravacao %.1f ms)",
                (double) sumGap / gaps, minGap == Long.MAX_VALUE ? 0 : minGap, maxGap, 1000.0 / rec.fps()),
            String.format("frames com pixels mudados em relacao ao anterior: %d de %d (limiar %d na soma |dR|+|dG|+|dB|)",
                moving, stats.size() - 1, CHANGE_THRESHOLD),
            String.format("duracao da rodada: %.2f s", elapsed / 1000.0));
    }

    /** Janela: frame atual (ou o selecionado), Idea impressa e a tabela de todos os frames recebidos. */
    static final class Viewer {
        private final JFrame frame;
        private final JPanel canvas;
        private final IdeaView ideaView = new IdeaView();
        private final JTextArea ideaText;
        private final JTextArea summaryText;
        private final JTabbedPane tabs;
        private final BufferedImage image;
        private final JLabel status;
        private final JTable table;
        private final StatsModel model = new StatsModel();

        Viewer(int width, int height, String header) {
            canvas = new JPanel() {
                @Override
                protected void paintComponent(Graphics g) {
                    super.paintComponent(g);
                    g.drawImage(image, 0, 0, null);
                }
            };
            canvas.setPreferredSize(new Dimension(width, height));
            image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);

            table = new JTable(model);
            table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            table.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            table.setAutoCreateRowSorter(false);
            table.getSelectionModel().addListSelectionListener(e -> {
                if (!e.getValueIsAdjusting() && table.getSelectedRow() >= 0) {
                    display(model.get(table.getSelectedRow()));
                }
            });
            JScrollPane tableScroll = new JScrollPane(table);
            tableScroll.setPreferredSize(new Dimension(width, 300));

            ideaText = new JTextArea(8, 40);
            ideaText.setEditable(false);
            ideaText.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            summaryText = new JTextArea(6, 40);
            summaryText.setEditable(false);
            summaryText.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            summaryText.setText(header + "\n(rodando...)");
            tabs = new JTabbedPane();
            tabs.addTab("Idea", ideaView);
            tabs.addTab("Idea (texto)", new JScrollPane(ideaText));
            tabs.addTab("Resumo", new JScrollPane(summaryText));

            JSplitPane bottom = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, tableScroll, tabs);
            bottom.setResizeWeight(0.55);

            status = new JLabel(" ");
            JButton live = new JButton("ao vivo / ultimo frame");
            live.addActionListener(e -> {
                table.clearSelection();
                if (model.getRowCount() > 0) {
                    display(model.get(model.getRowCount() - 1));
                }
            });
            JPanel top = new JPanel(new BorderLayout());
            top.add(status, BorderLayout.CENTER);
            top.add(live, BorderLayout.EAST);

            JSplitPane main = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(canvas), bottom);
            main.setResizeWeight(0.6);

            frame = new JFrame("bilhar: sensor CAMERA");
            frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
            frame.setLayout(new BorderLayout());
            frame.add(top, BorderLayout.NORTH);
            frame.add(main, BorderLayout.CENTER);
            frame.pack();
            frame.setLocationByPlatform(true);
            frame.setVisible(true);
        }

        /** Chamado pelo observador a cada frame recebido. */
        void received(FrameStat s) {
            SwingUtilities.invokeLater(() -> {
                model.add(s);
                if (table.getSelectedRow() < 0) {
                    display(s);
                    int last = model.getRowCount() - 1;
                    table.scrollRectToVisible(table.getCellRect(last, 0, true));
                }
            });
        }

        private void display(FrameStat s) {
            int[][] px = (int[][]) s.idea().getValue();
            int w = Math.min(image.getWidth(), px[0].length);
            for (int y = 0; y < Math.min(image.getHeight(), px.length); y++) {
                image.setRGB(0, y, w, 1, px[y], 0, w);
            }
            status.setText(String.format("  frame %d de %d recebidos   index=%d   t=%.3f s   idea<%d>",
                s.seq() + 1, model.getRowCount(), s.index(), s.t(), s.ideaId()));
            ideaText.setText(String.format("memoria CAMERA  timestamp=%d%n%s", s.timestamp(), s.ideaTree()));
            ideaView.show(s.idea(), String.format("Idea publicada em CAMERA no frame %d (t=%.3f s, timestamp %d)",
                s.index(), s.t(), s.timestamp()));
            canvas.repaint();
        }

        void finished(List<String> summary) {
            SwingUtilities.invokeLater(() -> {
                frame.setTitle("bilhar: sensor CAMERA  (fim da gravacao, clique numa linha para ver o frame)");
                summaryText.setText(String.join("\n", summary));
                tabs.setTitleAt(2, "Resumo (fim)");
            });
        }
    }

    /** Modelo da tabela: uma linha por frame recebido. */
    static final class StatsModel extends AbstractTableModel {
        private final List<FrameStat> stats = new CopyOnWriteArrayList<>();

        void add(FrameStat s) {
            stats.add(s);
            fireTableRowsInserted(stats.size() - 1, stats.size() - 1);
        }

        FrameStat get(int row) {
            return stats.get(row);
        }

        @Override
        public int getRowCount() {
            return stats.size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int column) {
            return COLUMNS[column];
        }

        @Override
        public Object getValueAt(int rowIndex, int columnIndex) {
            return row(stats, rowIndex)[columnIndex];
        }
    }
}
