package br.unicamp.abwm.bilhar;

import br.unicamp.abwm.bilhar.affordance.AffordanceHabit;
import br.unicamp.abwm.bilhar.episode.Episode;
import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.abwm.bilhar.world.Recording;
import br.unicamp.cst.core.entities.MemoryObject;
import br.unicamp.cst.core.entities.Mind;
import br.unicamp.cst.representation.idea.Idea;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Depuracao completa ({@code ./run}, o mesmo que {@code ./run complete}): a
 * sessao do ABWM (F8, {@link AbwmDebug}: jogada padrao, "novo episodio",
 * previsao x realidade, aprendizado em curso) com as abas de todas as fases.
 * O layout e o do {@link DebugRun}; o que muda sao as abas e uma coluna.
 *
 * <p>Abas, na ordem: "Sensor" (F3: a Idea publicada em CAMERA para o frame,
 * sem a matriz de pixels, que e relida da gravacao), "Idea" (a Situation do
 * frame, F5 em diante), "Idea (texto)", "Episode" (F5: o Observational
 * Episode inteiro), "Affordances" (F6: as que agiram no frame, vazia quando
 * nenhuma), "Causal Episodes" (F7: a cadeia observada ate o frame), "Causal
 * Episodes previstos" (F8) e "Resumo". "Sensor" fica a esquerda de "Idea"
 * porque mostra outra coisa: o que a camera entregou, antes de qualquer
 * percepcao. A Idea de ENTITIES (F4) nao tem aba propria: a Situation e as
 * mesmas Entities, com a velocidade.
 *
 * <p>Na Mind, alem de sensor, percepcao, Episode e Causal Episodes, roda o
 * codelet de affordances, inscrito em EPISODE antes do dos Causal Episodes:
 * quando CAUSAL muda, AFFORDANCES e CAMERA ja sao deste frame, e o
 * observador os captura no mesmo instante. Tabela: a do ABWM mais
 * "affordances que agiram". Clicar numa Situation na aba "Episode" ou num
 * Causal Episode nas abas de Causal Episodes leva ao frame.
 *
 * <pre>
 * uso: CompleteDebug [os mesmos argumentos do AbwmDebug]
 * </pre>
 * Gravacoes dos episodios em {@code build/complete/episodios}, comparacoes em
 * {@code build/complete/episodios.txt}, resumo em {@code build/complete/resumo.txt}.
 */
public final class CompleteDebug extends DebugRun<CompleteDebug.FrameStat> {

    static final String[] COLUMNS = {
        "#", "index", "t (s)", "affordances que agiram", "previsto em curso", "observado em curso", "erro A (px)", "erro B (px)"
    };

    static final List<String> TABS = List.of("Sensor", "Episode", "Affordances", "Causal Episodes", "Causal Episodes previstos");

    /** Posicao de cada aba extra em {@link #TABS}. */
    static final int SENSOR = 0;
    static final int EPISODE = 1;
    static final int AFFORDANCES = 2;
    static final int CAUSAL = 3;
    static final int PREDICTED = 4;

    /** A camera e as memorias ligadas aqui, capturadas a cada chegada. */
    private volatile MemoryObject camera;
    private volatile MemoryObject episodeMemory;
    private volatile MemoryObject affordancesMemory;

    /** A sessao do ABWM, com o codelet de affordances ligado em EPISODE. */
    private final AbwmDebug abwm = new AbwmDebug(Path.of("build/complete/episodios")) {
        @Override
        void onEpisode(Mind mind, MemoryObject episode) {
            episodeMemory = episode;
            affordancesMemory = (MemoryObject) AffordanceHabit.install(mind, episode).getOutput(AffordanceHabit.MEMORY, 0);
        }
    };

    /**
     * Um frame: a linha do ABWM e o que mais foi capturado na chegada. O
     * {@code sensor} e a Idea de CAMERA sem os pixels; {@code sensorId} e o id
     * da publicada. {@code sameFrame} diz se CAMERA e AFFORDANCES eram mesmo
     * deste frame na chegada.
     */
    record FrameStat(AbwmDebug.FrameStat base, Idea sensor, long sensorId, Idea episode, Idea affordances,
                     List<String> active, boolean sameFrame) implements Row {

        @Override
        public int index() {
            return base.index();
        }

        @Override
        public double t() {
            return base.t();
        }

        @Override
        public long timestamp() {
            return base.timestamp();
        }

        @Override
        public int[][] pixels() {
            return base.pixels();
        }

        @Override
        public Idea shown() {
            return base.shown();
        }

        @Override
        public String ideaTree() {
            return base.ideaTree();
        }

        @Override
        public String caption() {
            return base.caption();
        }

        @Override
        public String status(int seq, int total) {
            return base.status(seq, total);
        }

        @Override
        public void overlay(BufferedImage image) {
            base.overlay(image);
        }

        String activeText() {
            return String.join(", ", active);
        }

        @Override
        public Idea extra(int k) {
            return switch (k) {
                case SENSOR -> sensor;
                case EPISODE -> episode;
                case AFFORDANCES -> active.isEmpty() ? null : affordances;
                case CAUSAL -> base.extra();
                case PREDICTED -> base.extra2();
                default -> null;
            };
        }

        @Override
        public String extraCaption(int k) {
            return switch (k) {
                case SENSOR -> String.format("Idea publicada em CAMERA no frame %d (t=%.3f s, id %d), sem os pixels%s", index(), t(), sensorId,
                    sameFrame ? "" : " (ATENCAO: CAMERA nao era deste frame)");
                case EPISODE -> episode == null ? "" : String.format("Episode (id %d): %d Situations, t de %.3f a %.3f s; clicar numa Situation leva ao frame",
                    episode.getId(), Episode.situations(episode).size(),
                    (Double) episode.get(Episode.START).getValue(), (Double) episode.get(Episode.END).getValue());
                case AFFORDANCES -> active.isEmpty()
                    ? String.format("frame %d: nenhuma affordance agiu", index())
                    : String.format("frame %d, agiram: %s (parametros estimados ate aqui)%s", index(), activeText(),
                        sameFrame ? "" : " (ATENCAO: AFFORDANCES nao era deste frame)");
                case CAUSAL -> base.extraCaption();
                case PREDICTED -> base.extra2Caption();
                default -> "";
            };
        }
    }

    public static void main(String[] args) throws Exception {
        CompleteDebug d = new CompleteDebug();
        AbwmDebug.clean(d.abwm.episodesDir());
        d.run(args);
    }

    @Override
    int parseArg(String[] args, int i) {
        return abwm.parseArg(args, i);
    }

    @Override
    String name() {
        return "complete";
    }

    @Override
    String windowTitle() {
        return "bilhar: completo (sensor, percepcao, Episode, affordances, Causal Episodes, previsao x realidade)";
    }

    @Override
    String[] columns() {
        return COLUMNS;
    }

    @Override
    String tableFormat() {
        return "%4s %5s %7s %-44s %-34s %-34s %11s %11s%n";
    }

    @Override
    List<String> extraTabs() {
        return TABS;
    }

    @Override
    int tabsBeforeIdea() {
        return 1;
    }

    @Override
    boolean extraExpanded(int k) {
        // so as affordances que agiram: poucos nos, abertos ja mostram os parametros
        return k == AFFORDANCES;
    }

    @Override
    boolean liveUpdates() {
        return abwm.liveUpdates();
    }

    @Override
    boolean keepRounds() {
        return abwm.keepRounds();
    }

    @Override
    String newRoundLabel() {
        return abwm.newRoundLabel();
    }

    @Override
    int headlessRounds() {
        return abwm.headlessRounds();
    }

    @Override
    String roundTitle(int round, Recording rec) {
        return abwm.roundTitle(round, rec);
    }

    @Override
    void reset() {
        abwm.reset();
    }

    @Override
    Recording nextRecording(int round, Recording first) throws Exception {
        return abwm.nextRecording(round, first);
    }

    @Override
    void beforeRound(int round, Recording rec) {
        abwm.beforeRound(round, rec);
    }

    @Override
    Integer frameOfExtraSelection(List<Idea> path) {
        // uma Situation (aba Episode) leva ao seu frame; um Causal Episode, ao da sua Triggering Situation
        for (Idea idea : path) {
            if ("Situation".equals(idea.getCategory()) && idea.get(CameraSensorCodelet.INDEX) != null) {
                return Episode.index(idea);
            }
        }
        return abwm.frameOfExtraSelection(path);
    }

    @Override
    MemoryObject wire(Mind mind, MemoryObject camera) {
        this.camera = camera;
        System.out.println("completo: sensor -> CAMERA; percepcao -> ENTITIES; episode -> EPISODE; affordances -> AFFORDANCES; "
            + "causal -> CAUSAL; previsao x realidade no fim");
        return abwm.wire(mind, camera);
    }

    @Override
    String watched() {
        return abwm.watched();
    }

    /**
     * Na thread do sensor, no instante em que CAUSAL muda: a Idea de CAMERA
     * sem os pixels (2,3 MB por frame; Ideas so se criam nesta thread, bug F),
     * o Episode e a Idea de AFFORDANCES.
     */
    @Override
    List<Idea> alsoCaptured() {
        Idea frame = (Idea) camera.getI();
        Idea light = new Idea(frame.getName(), "int[" + ((int[][]) frame.getValue()).length + "]["
            + ((int[][]) frame.getValue())[0].length + "] RGB, relido da gravacao", frame.getType());
        for (Idea child : frame.getL()) {
            light.add(new Idea(child.getName(), child.getValue(), child.getType()));
        }
        light.add(new Idea("id", frame.getId(), 1));
        List<Idea> out = new ArrayList<>();
        out.add(light);
        out.add((Idea) episodeMemory.getI());
        out.add((Idea) affordancesMemory.getI());
        return out;
    }

    @Override
    FrameStat analyze(int seq, Arrival a, FrameStat previous) {
        AbwmDebug.FrameStat base = abwm.analyze(seq, a, previous == null ? null : previous.base());
        Idea sensor = a.others().get(0);
        Idea episode = a.others().get(1);
        Idea affordances = a.others().get(2);
        long sensorId = (Long) sensor.get("id").getValue();
        int frameIndex = (Integer) sensor.get(CameraSensorCodelet.INDEX).getValue();
        int affordancesIndex = Episode.index(AffordanceHabit.situation(affordances));
        boolean same = frameIndex == base.index() && affordancesIndex == base.index();
        List<String> active = same ? AffordancesDebug.active(affordances, base.index()) : List.of();
        return new FrameStat(base, sensor, sensorId, episode, affordances, active, same);
    }

    @Override
    void print(FrameStat s) {
        abwm.print(s.base());
    }

    @Override
    Object[] cells(List<FrameStat> rows, int i) {
        FrameStat s = rows.get(i);
        Object[] b = abwm.cells(List.of(s.base()), 0);
        return new Object[] {b[0], b[1], b[2], s.activeText(), b[3], b[4], b[5], b[6]};
    }

    @Override
    String summaryTitle() {
        return abwm.summaryTitle();
    }

    @Override
    List<String> summary(List<FrameStat> rows, Recording rec, CameraSensorCodelet sensor, long elapsed) {
        List<AbwmDebug.FrameStat> bases = new ArrayList<>();
        int mismatched = 0;
        for (FrameStat r : rows) {
            bases.add(r.base());
            if (!r.sameFrame()) {
                mismatched++;
            }
        }
        List<String> out = new ArrayList<>(abwm.summary(bases, rec, sensor, elapsed));
        if (mismatched > 0) {
            out.add(String.format("ATENCAO: em %d frame(s) CAMERA ou AFFORDANCES nao eram do frame da cadeia na chegada", mismatched));
        }
        return out;
    }
}
