package br.unicamp.abwm.bilhar;

import br.unicamp.abwm.bilhar.abwm.Comparison;
import br.unicamp.abwm.bilhar.abwm.Experience;
import br.unicamp.abwm.bilhar.abwm.Prediction;
import br.unicamp.abwm.bilhar.abwm.Shot;
import br.unicamp.abwm.bilhar.affordance.Model;
import br.unicamp.abwm.bilhar.causal.CausalEpisodes;
import br.unicamp.abwm.bilhar.causal.CausalHabit;
import br.unicamp.abwm.bilhar.episode.Episode;
import br.unicamp.abwm.bilhar.episode.EpisodeHabit;
import br.unicamp.abwm.bilhar.perception.Perception;
import br.unicamp.abwm.bilhar.perception.PerceptionHabit;
import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.abwm.bilhar.world.Recording;
import br.unicamp.cst.core.entities.MemoryObject;
import br.unicamp.cst.core.entities.Mind;
import br.unicamp.cst.representation.idea.HabitExecutionerCodelet;
import br.unicamp.cst.representation.idea.Idea;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * ABWM (F8): previsao contra realidade, episodio a episodio, no mesmo layout
 * dos outros depuradores ({@link DebugRun}).
 *
 * <p>A rodada 1 e sempre a jogada padrao: roda ao vivo numa Mind do CST
 * (sensor, percepcao, Observational Episode, Causal Episodes), sem previsao, e
 * no fim o modelo dos Habits e estimado dela (F6). O modelo aprende em curso:
 * ao fim de cada episodio, o que der para estimar dele entra na experiencia, e
 * o modelo passa a ser a media dela; cada episodio e previsto com o modelo de
 * todos os anteriores. "Repetir a rodada" roda de
 * novo a jogada do episodio selecionado. O botao "novo episodio" sorteia uma
 * jogada (o simulador grava os frames), preve o que vai acontecer so a partir
 * da Situation inicial percebida, do modelo aprendido e da intervencao (quando
 * e com que forca o taco e empurrado), e roda a jogada ao vivo. Os episodios
 * ficam no seletor da linha de estado para revisao.
 *
 * <p>Tabela: por frame, o que a previsao diz, o que a observacao viu ate ali e
 * o erro de posicao de A e B. Sobre o frame: as Entities percebidas, o
 * previsto em amarelo (rastro inteiro e posicao no frame), o observado em azul
 * (rastro ate o frame e posicao no frame) e, onde o previsto fica por cima do
 * observado, verde. Linha de estado: o veredito do episodio. Aba "Causal Episodes": a
 * cadeia observada no frame; aba "Causal Episodes previstos": a cadeia prevista
 * antes de rodar. Resumo: a comparacao, com a cadeia alinhada, e o modelo
 * usado e o aprendido depois do episodio.
 *
 * <pre>
 * uso: AbwmDebug [--recording pasta-da-jogada-padrao] [--sim "comando"] [--sim-dir pasta] [--episodes pasta]
 *                [--seed base] [--no-window [--novos N] [--snapshot pasta]]
 * </pre>
 * O simulador e chamado como {@code <comando> random --seed S --out pasta}, na
 * pasta do simulador; o comando e a pasta vem de BILHAR_SIM e BILHAR_SIM_DIR
 * (o {@code ./run abwm} os define) ou de {@code --sim} e {@code --sim-dir}.
 * Sem janela, roda a jogada padrao e mais N sorteadas. As comparacoes se
 * acumulam em {@code episodios.txt}, ao lado da pasta dos episodios
 * ({@code build/abwm/episodios.txt} por padrao).
 */
public class AbwmDebug extends DebugRun<AbwmDebug.FrameStat> {

    static final String[] COLUMNS = {
        "#", "index", "t (s)", "previsto em curso", "observado em curso", "erro A (px)", "erro B (px)"
    };

    /** Um episodio da sessao: a jogada, a previsao e, no fim, a comparacao. */
    static final class Ep {
        final Shot shot;
        volatile Prediction prediction;
        volatile Comparison comparison;
        volatile MemoryObject episodeMemory;
        /** O episodio de que o modelo foi aprendido (o primeiro): nao tem previsao. */
        volatile boolean learning;
        /** O modelo usado na previsao e de quantos episodios ele saiu. */
        volatile Model modelUsed;
        volatile int experienceUsed;
        /** A cadeia prevista, como Idea (a mesma forma da observada), para a aba propria. */
        volatile Idea predictedChain;

        Ep(Shot shot) {
            this.shot = shot;
        }

        /** Situations observadas ate aqui (a memoria EPISODE da Mind do episodio). */
        List<Idea> observed() {
            return episodeMemory == null ? List.of() : Episode.situations((Idea) episodeMemory.getI());
        }

        String verdict() {
            if (learning) {
                return "aprendizado, sem previsao: o modelo dos Habits comecou deste episodio";
            }
            if (prediction == null) {
                return "aprendizado, sem previsao: o modelo sai deste episodio no fim";
            }
            if (comparison == null) {
                return "previsao feita, realidade rodando";
            }
            Comparison c = comparison;
            return String.format("cadeia prevista %s (%d de %d previstos batem, %d observados), erro final A %.0f px, B %.0f px",
                c.sameChain() ? "igual a observada" : "diferente da observada", c.matched(), c.predicted(), c.observed(),
                c.finalA(), c.finalB());
        }
    }

    /** Um frame: so o indice (os pixels sao relidos da gravacao), a Situation e a cadeia observada publicada. */
    record FrameStat(int seq, int index, double t, long timestamp, Idea situation, String ideaTree, Idea chain, Ep ep,
                     String observed, Set<String> closedKeys) implements Row {

        @Override
        public int[][] pixels() {
            return ep.shot.recording().frame(index);
        }

        @Override
        public Idea shown() {
            return situation;
        }

        @Override
        public String caption() {
            return String.format("%s observada no frame %d (t=%.3f s)", situation.getName(), index, t);
        }

        /** A Situation prevista para este frame (a ultima, se a previsao ja parou). */
        Idea predicted() {
            Prediction p = ep.prediction;
            if (p == null) {
                return null;
            }
            List<Idea> ps = p.situations();
            return ps.get(Math.min(index, ps.size() - 1));
        }

        String error(String color) {
            Idea p = predicted();
            double e = p == null ? -1 : Comparison.error(p, situation, color);
            return e < 0 ? "" : String.format("%.0f", e);
        }

        /**
         * O que a previsao, feita antes de rodar, diz para este frame: o Causal
         * Episode previsto que comeca neste frame ou antes e termina depois.
         */
        String predictedOpen() {
            Prediction p = ep.prediction;
            if (p == null) {
                return "";
            }
            List<String> out = new ArrayList<>();
            for (CausalEpisodes.Step st : p.chain()) {
                if (st.triggering() <= index && (st.open() || st.terminal() > index)) {
                    out.add(label(st));
                }
            }
            return String.join(", ", out);
        }

        /** O que a observacao mostrou ate este frame (calculado na chegada, nunca reescrito). */
        String observedOpen() {
            return observed;
        }

        @Override
        public String status(int seq, int total) {
            String err = ep.prediction == null ? "" : String.format("   erro neste frame: A %s px, B %s px", error(Perception.RED), error(Perception.WHITE));
            return String.format("  episodio %d: %s   |   frame %d de %d%s", ep.shot.number(), ep.verdict(), seq + 1, total, err);
        }

        @Override
        public Idea extra() {
            return CausalEpisodes.episodes(chain).isEmpty() ? null : chain;
        }

        @Override
        public Idea extra2() {
            return ep.predictedChain;
        }

        @Override
        public String extra2Caption() {
            return ep.predictedChain == null
                ? String.format("episodio %d: sem previsao (o modelo sai deste episodio)", ep.shot.number())
                : String.format("episodio %d: cadeia prevista antes de rodar, com o modelo de %d episodio(s)",
                    ep.shot.number(), ep.experienceUsed);
        }

        @Override
        public String extraCaption() {
            return String.format("episodio %d, frame %d: cadeia observada ate aqui", ep.shot.number(), index);
        }

        /**
         * Previsto em amarelo, observado em azul e, onde o previsto fica por cima
         * do observado, verde. Cada um e desenhado numa camada propria (rastro e
         * a posicao neste frame); o verde e o pixel que esta nas duas.
         */
        @Override
        public void overlay(BufferedImage image) {
            PerceiveDebug.drawEntities(image, situation);
            int w = image.getWidth();
            int h = image.getHeight();
            // observado: o rastro ate este frame e as posicoes neste frame
            BufferedImage seen = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            List<Idea> obs = ep.observed();
            draw(seen, obs.subList(0, Math.min(obs.size(), index + 1)), situation);
            // previsto: o rastro inteiro (a previsao e feita antes) e as posicoes neste frame
            BufferedImage foreseen = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Prediction p = ep.prediction;
            if (p != null) {
                draw(foreseen, p.situations(), predicted());
            }
            int[] a = seen.getRGB(0, 0, w, h, null, 0, w);
            int[] b = foreseen.getRGB(0, 0, w, h, null, 0, w);
            int[] out = image.getRGB(0, 0, w, h, null, 0, w);
            for (int k = 0; k < out.length; k++) {
                boolean inSeen = (a[k] >>> 24) != 0;
                boolean inForeseen = (b[k] >>> 24) != 0;
                if (inSeen && inForeseen) {
                    out[k] = GREEN;
                } else if (inSeen) {
                    out[k] = BLUE;
                } else if (inForeseen) {
                    out[k] = YELLOW;
                }
            }
            image.setRGB(0, 0, w, h, out, 0, w);
            legend(image);
        }

        /** Legenda no canto de baixo: faixa escura e cada item com um quadrado e o texto na sua cor. */
        private static void legend(BufferedImage image) {
            String[] labels = {"previsto", "observado", "previsto sobre o observado"};
            int[] colors = {YELLOW, BLUE, GREEN};
            Graphics2D g = image.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setFont(g.getFont().deriveFont(java.awt.Font.BOLD, 16f));
            java.awt.FontMetrics fm = g.getFontMetrics();
            int box = 14;
            int gap = 22;
            int width = 12;
            for (String l : labels) {
                width += box + 6 + fm.stringWidth(l) + gap;
            }
            width -= gap - 12;
            int height = fm.getHeight() + 10;
            int x = 8;
            int y = image.getHeight() - height - 8;
            g.setColor(new Color(0, 0, 0, 190));
            g.fillRoundRect(x, y, width, height, 10, 10);
            int cx = x + 12;
            int baseline = y + (height + fm.getAscent() - fm.getDescent()) / 2;
            for (int i = 0; i < labels.length; i++) {
                Color c = new Color(colors[i]);
                g.setColor(c);
                g.fillRect(cx, y + (height - box) / 2, box, box);
                cx += box + 6;
                g.drawString(labels[i], cx, baseline);
                cx += fm.stringWidth(labels[i]) + gap;
            }
            g.dispose();
        }

        static final int YELLOW = 0xFFFFE000;
        static final int BLUE = 0xFF2080FF;
        static final int GREEN = 0xFF00D040;

        /** Numa camada: o rastro de A e B e um circulo em A, B e na ponta do taco na Situation {@code now}. */
        private static void draw(BufferedImage layer, List<Idea> trail, Idea now) {
            Graphics2D g = layer.createGraphics();
            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke(2f));
            trail(g, trail);
            g.setStroke(new BasicStroke(2.5f));
            if (now != null) {
                for (String color : new String[] {Perception.RED, Perception.WHITE, Perception.STICK}) {
                    Idea e = Perception.byColor(now, color);
                    if (e == null) {
                        continue;
                    }
                    Idea tip = e.get(Perception.TIP);
                    double x = tip != null ? (Double) tip.get(Perception.X).getValue() : Perception.x(e);
                    double y = tip != null ? (Double) tip.get(Perception.Y).getValue() : Perception.y(e);
                    double r = tip != null ? 5 : 10;
                    g.draw(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
                }
            }
            g.dispose();
        }

        private static void trail(Graphics2D g, List<Idea> situations) {
            for (String color : new String[] {Perception.RED, Perception.WHITE}) {
                double[] prev = null;
                for (Idea s : situations) {
                    Idea e = Perception.byColor(s, color);
                    if (e == null) {
                        continue;
                    }
                    double[] now = {Perception.x(e), Perception.y(e)};
                    if (prev != null) {
                        g.draw(new Line2D.Double(prev[0], prev[1], now[0], now[1]));
                    }
                    prev = now;
                }
            }
        }
    }

    /** "taco -> A.Collide", com nomes curtos; o agente externo e "externo". */
    static String label(CausalEpisodes.Step st) {
        String agent = st.agent() == null ? "externo" : AffordancesDebug.SHORT.get(st.agent());
        return agent + " -> " + AffordancesDebug.SHORT.get(st.patient()) + "." + st.affordance();
    }

    /** O mesmo rotulo, lido de um Causal Episode publicado. */
    static String label(Idea ce) {
        Idea agent = ce.get(CausalEpisodes.AGENT);
        Idea patient = ce.get(CausalEpisodes.PATIENT);
        String a = agent == null ? "?" : CausalDebug.shortName((Idea) agent.getValue());
        String p = patient == null ? "?" : CausalDebug.shortName((Idea) patient.getValue());
        return a + " -> " + p + "." + (ce.get("Move") != null ? "Move" : "Collide");
    }

    private Path episodesDir;
    private List<String> simCommand = Arrays.asList(
        System.getenv().getOrDefault("BILHAR_SIM", "uv run -q bilhar-sim").trim().split("\\s+"));
    private Path simDir = Path.of(System.getenv().getOrDefault("BILHAR_SIM_DIR", "../sim"));
    private long seedBase = System.currentTimeMillis() % 100_000;
    private int extra;
    /** O modelo aprendido em curso: a media da experiencia; nulo antes do primeiro episodio terminar. */
    private volatile Model learned;
    /** Velocidade da jogada padrao: a forca 1 das intervencoes. */
    private volatile double learnedSpeed;
    /** O que cada episodio observado deu para estimar (o modelo e a media; o giro do taco, uma constante por efeito). */
    private final Experience experience = new Experience();
    private volatile Ep current;
    private final List<Ep> episodes = new CopyOnWriteArrayList<>();

    public AbwmDebug() {
        this(Path.of("build/abwm/episodios"));
    }

    /** Com outra pasta para as gravacoes dos episodios (o {@code episodios.txt} fica ao lado dela). */
    AbwmDebug(Path episodesDir) {
        this.episodesDir = episodesDir;
    }

    Path episodesDir() {
        return episodesDir;
    }

    public static void main(String[] args) throws Exception {
        AbwmDebug d = new AbwmDebug();
        clean(d.episodesDir);
        d.run(args);
    }

    @Override
    int parseArg(String[] args, int i) {
        switch (args[i]) {
            case "--episodes" -> episodesDir = Path.of(args[i + 1]);
            case "--sim" -> simCommand = Arrays.asList(args[i + 1].trim().split("\\s+"));
            case "--sim-dir" -> simDir = Path.of(args[i + 1]);
            case "--seed" -> seedBase = Long.parseLong(args[i + 1]);
            case "--novos" -> extra = Integer.parseInt(args[i + 1]);
            default -> {
                return 0;
            }
        }
        return 2;
    }

    @Override
    String name() {
        return "abwm";
    }

    @Override
    String windowTitle() {
        return "bilhar: ABWM, previsao x realidade";
    }

    @Override
    String[] columns() {
        return COLUMNS;
    }

    @Override
    String tableFormat() {
        return "%4s %5s %7s %-34s %-34s %11s %11s%n";
    }

    @Override
    String extraTab() {
        return "Causal Episodes";
    }

    @Override
    String extraTab2() {
        return "Causal Episodes previstos";
    }

    @Override
    boolean liveUpdates() {
        return true;
    }

    @Override
    boolean keepRounds() {
        return true;
    }

    @Override
    String newRoundLabel() {
        return "novo episodio";
    }

    @Override
    int headlessRounds() {
        return 1 + extra;
    }

    @Override
    String roundTitle(int round, Recording rec) {
        return Shot.load(round, rec.dir()).title();
    }

    @Override
    Integer frameOfExtraSelection(List<Idea> path) {
        for (Idea idea : path) {
            if (CausalEpisodes.CATEGORY.equals(idea.getCategory())) {
                return Episode.index((Idea) idea.get(CausalEpisodes.TRIGGERING).getValue());
            }
        }
        return null;
    }

    /** Episodio novo: sorteia e grava a jogada com o simulador. */
    @Override
    Recording nextRecording(int round, Recording first) throws Exception {
        long seed = seedBase + round;
        Path dir = episodesDir.resolve(String.format("%02d-semente-%d", round, seed));
        System.out.printf("episodio %d: sorteando e gravando a jogada (semente %d)...%n", round, seed);
        generate(seed, dir);
        return Recording.load(dir);
    }

    /** Antes de rodar: a previsao, so da Situation inicial percebida, do modelo aprendido e da intervencao. */
    @Override
    void beforeRound(int round, Recording rec) {
        Ep ep = new Ep(Shot.load(round, rec.dir()));
        if (learned != null) {
            Idea entities = Perception.perceive(CameraSensorCodelet.frameIdea(rec, 0), null);
            Idea episode = Episode.create();
            Episode.append(episode, entities);
            // o modelo da experiencia, com o giro do taco lido no efeito desta jogada
            ep.modelUsed = experience.modelFor(ep.shot.spin());
            ep.experienceUsed = experience.size();
            ep.prediction = Prediction.of(Episode.initial(episode), ep.modelUsed, ep.shot.intervention(learnedSpeed), rec.fps(), 10.0);
            ep.predictedChain = CausalEpisodes.build(ep.prediction.situations(), ep.prediction.model(), ep.prediction.chain());
            System.out.printf("previsao: %d Causal Episodes, tudo parado no frame %d%n",
                ep.prediction.chain().size(), ep.prediction.situations().size() - 1);
        }
        episodes.add(ep);
        current = ep;
    }

    @Override
    MemoryObject wire(Mind mind, MemoryObject camera) {
        System.out.println("percepcao -> ENTITIES; episode -> EPISODE; causal -> CAUSAL; previsao x realidade no fim");
        HabitExecutionerCodelet perception = PerceptionHabit.install(mind, camera);
        MemoryObject entities = (MemoryObject) perception.getOutput(PerceptionHabit.MEMORY, 0);
        HabitExecutionerCodelet episode = EpisodeHabit.install(mind, entities);
        current.episodeMemory = (MemoryObject) episode.getOutput(EpisodeHabit.MEMORY, 0);
        onEpisode(mind, current.episodeMemory);
        HabitExecutionerCodelet causal = CausalHabit.install(mind, current.episodeMemory);
        return (MemoryObject) causal.getOutput(CausalHabit.MEMORY, 0);
    }

    /**
     * Para uma subclasse ligar mais codelets em EPISODE, antes do dos Causal
     * Episodes (o CST avisa os assinantes de uma memoria na ordem em que se
     * inscreveram, entao o que entra aqui ja publicou quando CAUSAL muda);
     * padrao: nada.
     */
    void onEpisode(Mind mind, MemoryObject episodeMemory) {
    }

    @Override
    String watched() {
        return CausalHabit.MEMORY;
    }

    /**
     * A observacao no frame, com o que a cadeia publicada naquele frame sabe:
     * o que esta em curso e o que ela acabou de reconhecer (um Collide aparece
     * no frame em que e visto; um Move que terminou aparece com "(fim)" no frame
     * em que se soube que terminou). Fica congelada: nada do que so se soube
     * depois entra.
     */
    @Override
    FrameStat analyze(int seq, Arrival a, FrameStat previous) {
        Idea chain = a.payload();
        Idea situation = (Idea) chain.get(CausalEpisodes.SITUATION).getValue();
        List<String> seen = new ArrayList<>();
        Set<String> closed = new HashSet<>();
        for (Idea ce : CausalEpisodes.episodes(chain)) {
            if (ce.get(CausalEpisodes.TERMINAL) == null) {
                seen.add(label(ce));
                continue;
            }
            String key = label(ce) + "@" + Episode.index((Idea) ce.get(CausalEpisodes.TRIGGERING).getValue());
            closed.add(key);
            if (previous == null || !previous.closedKeys().contains(key)) {
                seen.add(label(ce) + ("Move".equals(habit(ce)) ? " (fim)" : ""));
            }
        }
        return new FrameStat(seq, Episode.index(situation), Episode.time(situation), a.timestamp(), situation,
            situation.toStringFull(true), chain, current, String.join(", ", seen), closed);
    }

    private static String habit(Idea ce) {
        return ce.get("Move") != null ? "Move" : "Collide";
    }

    @Override
    void print(FrameStat s) {
        if (s.seq() % 25 == 0) {
            System.out.printf("ABWM  episodio %d  index=%3d  t=%6.3f s  observado: %s%n", s.ep().shot.number(), s.index(), s.t(),
                s.observedOpen().isEmpty() ? "-" : s.observedOpen());
        }
    }

    @Override
    Object[] cells(List<FrameStat> stats, int i) {
        FrameStat s = stats.get(i);
        return new Object[] {s.seq(), s.index(), String.format("%.3f", s.t()), s.predictedOpen(), s.observedOpen(),
            s.error(Perception.RED), s.error(Perception.WHITE)};
    }

    @Override
    String summaryTitle() {
        return "previsao x realidade";
    }

    @Override
    List<String> summary(List<FrameStat> stats, Recording rec, CameraSensorCodelet sensor, long elapsed) {
        Ep ep = current;
        List<Idea> observed = ep.observed();
        List<CausalEpisodes.Step> chain = CausalEpisodes.segment(observed, Model.contacts(observed));
        List<String> out = new ArrayList<>(ep.shot.description());
        out.add("");
        if (ep.prediction == null) {
            ep.learning = true;
        } else {
            ep.comparison = Comparison.of(ep.prediction.situations(), ep.prediction.chain(), observed, chain);
        }
        out.add("episodio " + ep.shot.number() + ": " + ep.verdict());
        if (ep.comparison != null) {
            out.addAll(ep.comparison.summary());
            out.add("");
            out.add(String.format("  %-38s %-38s %8s %8s", "previsto", "observado", "inicio", "fim"));
            for (Comparison.Row r : ep.comparison.rows()) {
                out.add(String.format("%s %-38s %-38s %8s %8s", r.match() ? "=" : "x", r.predicted(), r.observed(),
                    r.triggeringDelta(), r.terminalDelta()));
            }
            out.add("");
            out.add(String.format("modelo usado na previsao (de %d episodio(s)): %s", ep.experienceUsed, ep.modelUsed));
            out.add(String.format("intervencao: impulso no taco em t = %.3f s, forca %.2f vezes a da jogada padrao",
                ep.shot.interventionStart(), ep.shot.speed() / learnedSpeed));
        } else {
            out.add("cadeia observada:");
            chain.forEach(st -> out.add("  " + CausalEpisodes.describe(observed, st)));
        }
        out.addAll(learn(ep, observed));
        out.add(String.format("duracao da rodada: %.2f s", elapsed / 1000.0));
        appendLog(out);
        return out;
    }

    /**
     * Aprende em curso: o que der para estimar deste episodio (F6) entra na
     * experiencia, e o modelo passa a ser a media dela, parametro a parametro.
     * A aceleracao do taco depende da forca da tacada, entao entra normalizada
     * para a forca da jogada padrao (dividida pela forca ao quadrado). Uma
     * jogada repetida nao conta de novo.
     */
    private List<String> learn(Ep ep, List<Idea> observed) {
        List<String> out = new ArrayList<>();
        if (learnedSpeed == 0) {
            learnedSpeed = ep.shot.speed();
        }
        java.util.Map<String, String> missing = new java.util.LinkedHashMap<>();
        Model m = Model.estimateSoFar(observed, null, null, missing);
        double r = ep.shot.speed() / learnedSpeed;
        m = m.withStickAcceleration(m.stickAcceleration() / (r * r));
        if (!experience.add(ep.shot.dir(), m, ep.shot.spin(), observed)) {
            out.add(String.format("jogada ja aprendida: o modelo segue o de %d episodio(s)", experience.size()));
            return out;
        }
        learned = experience.model();
        out.add(String.format("estimado deste episodio, efeito %.2f (aceleracao do taco normalizada para a forca 1): %s",
            ep.shot.spin(), m));
        if (!missing.isEmpty()) {
            out.add("  nao estimados aqui: " + String.join(", ", missing.keySet()));
        }
        out.add(String.format("modelo depois deste episodio (media de %d episodio(s)): %s", experience.size(), learned));
        out.add(String.format("giro do taco, pares (efeito, giro) observados: %s; giro por efeito: %.2f",
            experience.spinPairs(), experience.perEffect()));
        return out;
    }

    /** Acumula as comparacoes de todos os episodios da sessao em build/abwm/episodios.txt. */
    private void appendLog(List<String> lines) {
        // ao lado da pasta dos episodios: com --episodes noutra pasta, nada se mistura com outra sessao
        Path log = episodesDir.toAbsolutePath().getParent().resolve("episodios.txt");
        try {
            Files.createDirectories(log.getParent());
            List<String> all = new ArrayList<>();
            all.add("=== " + current.shot.title() + " ===");
            all.addAll(lines);
            all.add("");
            if (current.shot.number() == 1) {
                Files.write(log, all);
            } else {
                Files.write(log, all, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
            }
        } catch (IOException e) {
            System.err.println("nao consegui gravar " + log + ": " + e.getMessage());
        }
    }

    /** Sorteia e grava uma jogada com o simulador (bilhar-sim random). */
    private void generate(long seed, Path dir) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>(simCommand);
        cmd.addAll(List.of("random", "--seed", String.valueOf(seed), "--out", dir.toAbsolutePath().toString()));
        Process p = new ProcessBuilder(cmd).directory(simDir.toFile()).redirectErrorStream(true).start();
        StringBuilder out = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                out.append(line).append('\n');
                if (line.startsWith("jogada sorteada") || line.startsWith("gravado")) {
                    System.out.println(line);
                }
            }
        }
        if (p.waitFor() != 0 || !Files.exists(dir.resolve("meta.json"))) {
            throw new IOException("o simulador falhou (" + String.join(" ", cmd) + "):\n" + out);
        }
    }

    static void clean(Path dir) throws IOException {
        if (Files.exists(dir)) {
            try (var walk = Files.walk(dir)) {
                for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(p);
                }
            }
        }
        Files.createDirectories(dir);
    }
}
