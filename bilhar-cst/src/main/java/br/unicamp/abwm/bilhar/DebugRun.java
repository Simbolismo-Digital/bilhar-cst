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
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import javax.swing.JButton;
import javax.swing.JComboBox;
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
 * ao lado das abas "Idea" ({@link IdeaView}), "Idea (texto)", as abas extras
 * da subclasse, se houver (uma {@link IdeaView} cada; as primeiras
 * {@link #tabsBeforeIdea()} ficam a esquerda de "Idea"), e "Resumo".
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

        /** Idea da segunda aba extra ({@link #extraTab2()}), ou nula. */
        default Idea extra2() {
            return null;
        }

        /** Legenda da segunda aba extra. */
        default String extra2Caption() {
            return "";
        }

        /** Idea da aba extra {@code k} ({@link #extraTabs()}), ou nula; por padrao, as duas de {@link #extra()} e {@link #extra2()}. */
        default Idea extra(int k) {
            return k == 0 ? extra() : k == 1 ? extra2() : null;
        }

        /** Legenda da aba extra {@code k}. */
        default String extraCaption(int k) {
            return k == 0 ? extraCaption() : k == 1 ? extra2Caption() : "";
        }
    }

    /**
     * Uma chegada, anotada pelo observador: o frame em CAMERA, o que estava na
     * memoria observada, o timestamp dela e o que mais a subclasse pediu para
     * capturar no mesmo instante ({@link #alsoCaptured()}).
     */
    record Arrival(Idea frame, Idea payload, long timestamp, List<Idea> others) {
        Arrival(Idea frame, Idea payload, long timestamp) {
            this(frame, payload, timestamp, List.of());
        }
    }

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

    /**
     * Gravacao de uma rodada nova (2 em diante), pedida no botao de
     * {@link #newRoundLabel()} ou, sem janela, a cada rodada seguida; padrao: a
     * mesma da primeira. Roda fora da janela e pode demorar (o ABWM grava uma
     * jogada nova aqui).
     */
    Recording nextRecording(int round, Recording first) throws Exception {
        return first;
    }

    /** A janela, quando ha (para {@link #progress}). */
    private volatile Viewer viewer;

    /** Mensagem na linha de estado (e no console), para avisar o que uma preparacao demorada esta fazendo. */
    void progress(String s) {
        System.out.println(s);
        Viewer v = viewer;
        if (v != null) {
            v.status(s);
        }
    }

    /** Antes de cada rodada (a primeira inclusive), com a gravacao dela; padrao: nada. */
    void beforeRound(int round, Recording rec) {
    }

    /**
     * Rotulo de um segundo botao, ao lado de "repetir a rodada", que pede uma
     * rodada com outra gravacao ({@link #nextRecording}); nulo (padrao) para nao
     * ter o botao.
     */
    String newRoundLabel() {
        return null;
    }

    /**
     * Guardar as rodadas anteriores e mostrar um seletor delas na linha de
     * estado, para revisar qualquer uma? Padrao: nao (cada rodada substitui a
     * anterior).
     */
    boolean keepRounds() {
        return false;
    }

    /** Nome da rodada no seletor; padrao "rodada N". */
    String roundTitle(int round, Recording rec) {
        return "rodada " + round;
    }

    /** Rodadas seguidas sem janela (com {@code --no-window}); padrao 1. */
    int headlessRounds() {
        return 1;
    }

    /**
     * Argumento proprio da subclasse em {@code args[i]}: devolve quantos
     * elementos consumiu (0 se nao e dela). Padrao: nenhum.
     */
    int parseArg(String[] args, int i) {
        return 0;
    }

    /** Nome de uma segunda aba extra, para {@link Row#extra2()}, depois da primeira; nulo (padrao) para nao ter. */
    String extraTab2() {
        return null;
    }

    /** A aba extra comeca expandida? Padrao: recolhida (o Episode da F5 tem milhares de nos). */
    boolean extraExpanded() {
        return false;
    }

    /** A aba extra {@code k} comeca expandida? Padrao: o que {@link #extraExpanded()} diz, para todas. */
    boolean extraExpanded(int k) {
        return extraExpanded();
    }

    /**
     * Nomes das abas extras, na ordem; {@link Row#extra(int)} da a Idea de
     * cada uma. Padrao: {@link #extraTab()} e {@link #extraTab2()}, as que
     * houver.
     */
    List<String> extraTabs() {
        List<String> out = new ArrayList<>();
        if (extraTab() != null) {
            out.add(extraTab());
        }
        if (extraTab2() != null) {
            out.add(extraTab2());
        }
        return out;
    }

    /** Quantas das abas extras (as primeiras da lista) ficam a esquerda de "Idea"; padrao nenhuma. */
    int tabsBeforeIdea() {
        return 0;
    }

    /**
     * Ideas de outras memorias a capturar na chegada, no mesmo instante e na
     * mesma thread em que a memoria observada mudou (a do sensor, em
     * publish/subscribe), para {@link Arrival#others()}. So leitura e, no
     * maximo, copias pequenas: trabalho aqui atrasa o sensor. Padrao: nenhuma.
     */
    List<Idea> alsoCaptured() {
        return List.of();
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
        Path snapshots = null;
        Path video = null;
        List<String> tabSchedules = new ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            int used = parseArg(args, i);
            if (used > 0) {
                i += used - 1;
                continue;
            }
            switch (args[i]) {
                case "--recording" -> dir = Path.of(args[++i]);
                case "--no-window" -> noWindow = true;
                case "--snapshot" -> snapshots = Path.of(args[++i]);
                case "--video" -> video = Path.of(args[++i]);
                case "--tabs" -> tabSchedules.add(args[++i]);
                default -> {
                    System.err.println("argumento desconhecido: " + args[i]);
                    System.exit(2);
                }
            }
        }

        Recording first = Recording.load(dir);
        Recording rec = first;
        String header = header(rec);
        System.out.println(header);

        boolean window = !noWindow && !GraphicsEnvironment.isHeadless();
        // sem tela, com --snapshot, a janela e montada sem JFrame so para ser gravada em PNG
        Viewer viewer = window || snapshots != null || video != null
            ? new Viewer(rec.width(), rec.height(), header, window, roundTitle(1, rec), rec) : null;
        if (!window) {
            System.out.println("sem janela (" + (noWindow ? "--no-window" : "ambiente sem tela") + "): so console");
        }
        this.viewer = viewer;
        int round = 1;
        while (true) {
            if (viewer != null) {
                // ja mostra o primeiro frame da rodada enquanto ela se prepara
                viewer.preview(rec);
            }
            beforeRound(round, rec);
            round(rec, header, viewer);
            if (snapshots != null) {
                viewer.snapshot(snapshots.resolve(String.format("%s-rodada-%02d.png", name(), round)));
            }
            if (video != null) {
                String schedule = tabSchedules.isEmpty() ? "" : tabSchedules.get(Math.min(round, tabSchedules.size()) - 1);
                viewer.exportFrames(video.resolve(String.format("rodada-%02d", round)), schedule);
            }
            if (!window) {
                if (round < headlessRounds()) {
                    round++;
                    reset();
                    rec = nextRecordingOrExit(round, first);
                    header = header(rec);
                    System.out.println();
                    System.out.println("=== rodada " + round + " ===");
                    System.out.println(header);
                    if (viewer != null) {
                        viewer.restart(header, roundTitle(round, rec), rec);
                    }
                    continue;
                }
                // Os codelets do CST usam java.util.Timer, cuja thread nao e daemon
                // (bug A em BUGS_CST.md): sem isto a JVM ficaria viva depois do fim.
                System.exit(0);
            }
            System.out.println("feche a janela para sair, ou clique em \"repetir a rodada\""
                + (newRoundLabel() == null ? "" : " ou \"" + newRoundLabel() + "\""));
            Recording next = null;
            while (next == null) {
                // "repetir a rodada" traz a gravacao da rodada mostrada; o outro botao, nada (gravacao nova)
                Recording asked = viewer.awaitRequest();
                if (asked != null) {
                    next = asked;
                    break;
                }
                viewer.status("preparando a rodada " + (round + 1) + "...");
                try {
                    next = nextRecording(round + 1, first);
                } catch (Exception e) {
                    // com janela, uma falha ao preparar a rodada nao fecha nada: avisa e deixa tentar de novo
                    System.err.println("nao consegui preparar a rodada " + (round + 1) + ": " + e.getMessage());
                    String firstLine = String.valueOf(e.getMessage()).lines().findFirst().orElse("");
                    viewer.status("nao consegui preparar a rodada " + (round + 1) + " (detalhes no console): " + firstLine);
                    viewer.enableReplay();
                }
            }
            round++;
            reset();
            rec = next;
            header = header(rec);
            viewer.restart(header, roundTitle(round, rec), rec);
            System.out.println();
            System.out.println("=== rodada " + round + " ===");
            System.out.println(header);
        }
    }

    private Recording nextRecordingOrExit(int round, Recording first) {
        try {
            return nextRecording(round, first);
        } catch (Exception e) {
            System.err.println("nao consegui preparar a rodada " + round + ": " + e.getMessage());
            System.exit(1);
            return null;
        }
    }

    static String header(Recording rec) {
        return String.format("gravacao %s: %d frames %dx%d a %.0f fps, t de %.2f a %.2f s",
            rec.dir(), rec.frames(), rec.width(), rec.height(), rec.fps(), rec.time(0), rec.time(rec.frames() - 1));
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
                arrivals.add(new Arrival((Idea) camera.getI(), (Idea) in.getI(), in.getTimestamp(), alsoCaptured()));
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
        /** Uma IdeaView por aba extra, na ordem de {@link #extraTabs()}. */
        private final IdeaView[] extraViews;
        private final JTextArea ideaText;
        private final JTextArea summaryText;
        private final JTabbedPane tabs;
        private final JLabel status;
        private final JTable table;
        private final RowsModel model = new RowsModel();
        private final JButton replay = new JButton("repetir a rodada");
        private final JButton newRound = newRoundLabel() == null ? null : new JButton(newRoundLabel());
        /** Pedidos dos botoes: a gravacao a repetir, ou {@link #NEW} para uma gravacao nova. */
        private final BlockingQueue<Object> requests = new LinkedBlockingQueue<>();
        private final Object NEW = new Object();
        private final JPanel content = new JPanel(new BorderLayout());
        /** Rodadas guardadas ({@link #keepRounds()}): linhas e resumo de cada uma; a ultima e a corrente. */
        private final List<Round> rounds = new ArrayList<>();
        private final JComboBox<String> roundSelector = new JComboBox<>();
        private boolean selectingRound;
        /** Verdadeiro enquanto a selecao da tabela vem de um clique na aba extra. */
        private boolean selectingFromExtra;

        Viewer(int width, int height, String header, boolean withFrame, String firstTitle, Recording firstRec) {
            rounds.add(new Round(firstTitle, model.rows, firstRec));
            List<String> extraNames = extraTabs();
            extraViews = new IdeaView[extraNames.size()];
            for (int k = 0; k < extraViews.length; k++) {
                extraViews[k] = new IdeaView(extraExpanded(k));
            }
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
            for (IdeaView v : extraViews) {
                // clicar num no de uma aba extra pode levar a um frame; a aba fica como esta
                v.onSelect(path -> {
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
            tabs = singleRowTabs();
            int before = Math.min(tabsBeforeIdea(), extraViews.length);
            for (int k = 0; k < before; k++) {
                tabs.addTab(extraNames.get(k), extraViews[k]);
            }
            tabs.addTab("Idea", ideaView);
            tabs.addTab("Idea (texto)", new JScrollPane(ideaText));
            for (int k = before; k < extraViews.length; k++) {
                tabs.addTab(extraNames.get(k), extraViews[k]);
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
                setButtons(false);
                // repete a rodada mostrada (com o seletor, pode ser uma anterior)
                Round shown = rounds.stream().filter(r -> r.rows == model.rows).findFirst().orElse(current());
                requests.add(shown.rec);
            });
            JPanel buttons = new JPanel();
            if (newRound != null) {
                newRound.setEnabled(false);
                newRound.addActionListener(e -> {
                    setButtons(false);
                    requests.add(NEW);
                });
                buttons.add(newRound);
            }
            buttons.add(replay);
            buttons.add(live);
            JPanel top = new JPanel(new BorderLayout());
            top.add(status, BorderLayout.CENTER);
            top.add(buttons, BorderLayout.EAST);
            if (keepRounds()) {
                // seletor das rodadas guardadas, a esquerda da linha de estado
                roundSelector.addItem(firstTitle);
                roundSelector.addActionListener(e -> {
                    if (!selectingRound && roundSelector.getSelectedIndex() >= 0) {
                        showRound(rounds.get(roundSelector.getSelectedIndex()));
                    }
                });
                top.add(roundSelector, BorderLayout.WEST);
            }

            JSplitPane main = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(canvas), bottom);
            main.setResizeWeight(0.6);

            content.add(top, BorderLayout.NORTH);
            content.add(main, BorderLayout.CENTER);
            if (withFrame) {
                frame = new JFrame(windowTitle());
                frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
                frame.setLayout(new BorderLayout());
                frame.add(content, BorderLayout.CENTER);
                frame.pack();
                frame.setLocationByPlatform(true);
                frame.setVisible(true);
            } else {
                frame = null;
            }
        }

        private Round current() {
            return rounds.get(rounds.size() - 1);
        }

        /** Mostra as linhas e o resumo de uma rodada guardada, no ultimo frame dela. */
        private void showRound(Round r) {
            table.clearSelection();
            model.setRows(r.rows);
            summaryText.setText(r.summary == null ? r.title + "\n(rodando...)" : r.summary);
            if (model.getRowCount() > 0) {
                display(model.get(model.getRowCount() - 1), model.getRowCount() - 1);
                showExtra(model.get(model.getRowCount() - 1));
            }
        }

        void status(String s) {
            SwingUtilities.invokeLater(() -> status.setText("  " + s));
        }

        /** Desenha o primeiro frame da gravacao, sem sobreposicao, antes da rodada comecar. */
        void preview(Recording rec) {
            int[][] px = rec.frame(0);
            SwingUtilities.invokeLater(() -> {
                int w = Math.min(image.getWidth(), px[0].length);
                for (int y = 0; y < Math.min(image.getHeight(), px.length); y++) {
                    image.setRGB(0, y, w, 1, px[y], 0, w);
                }
                canvas.repaint();
            });
        }

        void enableReplay() {
            SwingUtilities.invokeLater(() -> setButtons(true));
        }

        private void setButtons(boolean enabled) {
            replay.setEnabled(enabled);
            if (newRound != null) {
                newRound.setEnabled(enabled);
            }
        }

        /** Grava o conteudo da janela, num frame do meio da rodada, em PNG (sem tela). */
        void snapshot(Path file) {
            try {
                SwingUtilities.invokeAndWait(() -> {
                    if (model.getRowCount() > 0) {
                        int k = model.getRowCount() * 2 / 5;
                        table.setRowSelectionInterval(k, k);
                    }
                    content.setSize(1100, 1000);
                    layoutAll(content);
                    layoutAll(content);
                    BufferedImage img = new BufferedImage(1100, 1000, BufferedImage.TYPE_INT_RGB);
                    Graphics2D g = img.createGraphics();
                    content.printAll(g);
                    g.dispose();
                    try {
                        Files.createDirectories(file.getParent());
                        javax.imageio.ImageIO.write(img, "png", file.toFile());
                    } catch (IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                    table.clearSelection();
                });
                System.out.println("janela gravada em " + file.toAbsolutePath());
            } catch (Exception e) {
                System.err.println("nao consegui gravar a janela: " + e.getMessage());
            }
        }

        /**
         * Grava a janela, frame a frame, em PNG de 1920 x 1080 (sem tela), para
         * montar um video: para cada linha da tabela, seleciona a linha (o frame,
         * a sobreposicao e as abas acompanham) e a aba que o cronograma manda.
         * Cronograma: "Sensor:0,Idea:25,Causal_Episodes:60,Resumo:-6" (aba a partir do
         * frame; negativo conta do fim; sublinhado vale espaco).
         */
        void exportFrames(Path dir, String schedule) {
            try {
                Files.createDirectories(dir);
                SwingUtilities.invokeAndWait(() -> {
                    // frame negativo conta do fim ("Resumo:-6": os seis ultimos frames)
                    java.util.TreeMap<Integer, String> plan = new java.util.TreeMap<>();
                    for (String item : schedule.split(",")) {
                        int colon = item.lastIndexOf(':');
                        if (colon > 0) {
                            int k = Integer.parseInt(item.substring(colon + 1).trim());
                            // sublinhado vale espaco: o ./run passa os argumentos ao gradle separados por espaco
                            plan.put(k < 0 ? model.getRowCount() + k : k, item.substring(0, colon).trim().replace('_', ' '));
                        }
                    }
                    content.setSize(1920, 1080);
                    layoutAll(content);
                    layoutAll(content);
                    BufferedImage img = new BufferedImage(1920, 1080, BufferedImage.TYPE_INT_RGB);
                    for (int k = 0; k < model.getRowCount(); k++) {
                        table.setRowSelectionInterval(k, k);
                        table.scrollRectToVisible(table.getCellRect(k, 0, true));
                        var at = plan.floorEntry(model.get(k).index());
                        if (at != null) {
                            int exact = tabs.indexOfTab(at.getValue());
                            for (int t = 0; t < tabs.getTabCount() && exact < 0; t++) {
                                // "Resumo" vale para "Resumo (fim)"
                                if (tabs.getTitleAt(t).startsWith(at.getValue())) {
                                    exact = t;
                                }
                            }
                            if (exact >= 0) {
                                tabs.setSelectedIndex(exact);
                            }
                        }
                        layoutAll(content);
                        Graphics2D g = img.createGraphics();
                        content.printAll(g);
                        g.dispose();
                        try {
                            javax.imageio.ImageIO.write(img, "png", dir.resolve(String.format("frame-%04d.png", k)).toFile());
                        } catch (IOException e) {
                            throw new java.io.UncheckedIOException(e);
                        }
                    }
                    table.clearSelection();
                });
                System.out.println("frames da janela gravados em " + dir.toAbsolutePath());
            } catch (Exception e) {
                System.err.println("nao consegui gravar os frames da janela: " + e.getMessage());
            }
        }

        private void layoutAll(java.awt.Container c) {
            c.doLayout();
            for (java.awt.Component k : c.getComponents()) {
                if (k instanceof java.awt.Container cc) {
                    layoutAll(cc);
                }
            }
        }

        /** Chamado pela analise a cada frame. */
        void received(R row) {
            SwingUtilities.invokeLater(() -> {
                current().rows.add(row);
                if (model.rows != current().rows) {
                    // revendo outra rodada: a corrente segue guardando os frames
                    return;
                }
                model.fireTableRowsInserted(model.getRowCount() - 1, model.getRowCount() - 1);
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
            for (int k = 0; k < extraViews.length; k++) {
                Idea idea = row.extra(k);
                if (idea != null) {
                    extraViews[k].show(idea, row.extraCaption(k));
                } else {
                    extraViews[k].clear(row.extraCaption(k));
                }
            }
        }

        void finished(List<String> summary) {
            SwingUtilities.invokeLater(() -> {
                if (frame != null) {
                    frame.setTitle(windowTitle() + "  (fim da gravacao, clique numa linha para ver o frame)");
                }
                current().summary = String.join("\n", summary);
                if (model.rows != current().rows) {
                    setButtons(true);
                    return;
                }
                summaryText.setText(current().summary);
                tabs.setTitleAt(tabs.getTabCount() - 1, "Resumo (fim)");
                if (liveUpdates() && model.getRowCount() > 0) {
                    // o resumo pode completar celulas e a linha de estado (o ABWM compara no fim):
                    // repinta a tabela e redesenha o frame mostrado
                    model.fireTableRowsUpdated(0, model.getRowCount() - 1);
                    int shown = table.getSelectedRow() >= 0 ? table.getSelectedRow() : model.getRowCount() - 1;
                    display(model.get(shown), shown);
                }
                if (model.getRowCount() > 0) {
                    int shown = table.getSelectedRow() >= 0 ? table.getSelectedRow() : model.getRowCount() - 1;
                    showExtra(model.get(shown));
                }
                setButtons(true);
            });
        }

        /** Espera um clique: a gravacao a repetir, ou nulo para uma gravacao nova. */
        Recording awaitRequest() throws InterruptedException {
            Object r = requests.take();
            return r == NEW ? null : (Recording) r;
        }

        /** Limpa a janela para uma rodada nova (com {@link #keepRounds()}, guarda a anterior no seletor). */
        void restart(String header, String title, Recording rec) throws InterruptedException {
            try {
                SwingUtilities.invokeAndWait(() -> {
                    table.clearSelection();
                    Round r = new Round(title, new CopyOnWriteArrayList<>(), rec);
                    if (keepRounds()) {
                        rounds.add(r);
                        selectingRound = true;
                        roundSelector.addItem(title);
                        roundSelector.setSelectedIndex(roundSelector.getItemCount() - 1);
                        selectingRound = false;
                    } else {
                        rounds.set(0, r);
                    }
                    model.setRows(r.rows);
                    if (frame != null) {
                        frame.setTitle(windowTitle());
                    }
                    summaryText.setText(header + "\n(rodando...)");
                    tabs.setTitleAt(tabs.getTabCount() - 1, "Resumo");
                    status.setText(" ");
                    for (IdeaView v : extraViews) {
                        v.clear("");
                    }
                });
            } catch (java.lang.reflect.InvocationTargetException e) {
                throw new IllegalStateException(e.getCause());
            }
        }
    }

    /** Folga por aba, alem do texto do titulo (bordas e margens do Metal), e da faixa inteira, em pixels. */
    static final int TAB_PADDING = 36;
    static final int TAB_STRIP_INSETS = 16;

    /**
     * Abas que cabem numa linha so: a largura preferida e a maior entre a do
     * conteudo e a da faixa de titulos (estimada pela fonte, com folga para o
     * "Resumo" virar "Resumo (fim)"). Com oito abas elas quebravam em duas
     * linhas, e o Swing poe embaixo a linha da aba selecionada: "Sensor"
     * trocava de linha a cada clique. Com ate cinco abas nada muda, porque a
     * faixa e mais estreita que a {@link IdeaView}.
     */
    static JTabbedPane singleRowTabs() {
        return new JTabbedPane() {
            @Override
            public Dimension getPreferredSize() {
                Dimension d = super.getPreferredSize();
                java.awt.FontMetrics fm = getFontMetrics(getFont());
                int strip = TAB_STRIP_INSETS + fm.stringWidth(" (fim)");
                for (int i = 0; i < getTabCount(); i++) {
                    strip += fm.stringWidth(getTitleAt(i)) + TAB_PADDING;
                }
                return new Dimension(Math.max(d.width, strip), d.height);
            }
        };
    }

    /** Uma rodada guardada: o nome, as linhas e o resumo (nulo enquanto roda). */
    final class Round {
        final String title;
        final List<R> rows;
        final Recording rec;
        volatile String summary;

        Round(String title, List<R> rows, Recording rec) {
            this.title = title;
            this.rows = rows;
            this.rec = rec;
        }
    }

    /** Modelo da tabela: uma linha por frame analisado, da rodada mostrada. */
    final class RowsModel extends AbstractTableModel {
        private List<R> rows = new CopyOnWriteArrayList<>();

        R get(int i) {
            return rows.get(i);
        }

        /** Passa a mostrar estas linhas (a lista e da rodada; nao e copiada). */
        void setRows(List<R> rows) {
            this.rows = rows;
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
