package br.unicamp.abwm.bilhar;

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
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Depuracao dos Causal Episodes (F7), ao vivo: roda a gravacao numa Mind do
 * CST com sensor, percepcao, Episode e o codelet dos Causal Episodes
 * ({@link CausalHabit}), e acompanha a memoria CAUSAL.
 *
 * <p>A cada frame, a cadeia como estava naquele momento: a aba "Causal
 * Episodes" mostra a Idea publicada (cada {@code causalEpisode[k]} com o
 * resumo no valor; expandindo, agente, paciente, a affordance, a Triggering
 * Situation com o tipo da Intervention e a Terminal Situation); a tabela diz
 * quantos Causal Episodes ha, qual esta em curso e qual fechou naquele frame;
 * sobre o frame, o rotulo do Causal Episode em curso ao lado do paciente. A
 * aba "Idea" mostra a Situation do frame. Clicar num Causal Episode na aba
 * (ou em qualquer no dentro dele) seleciona o frame da sua Triggering
 * Situation, sem mudar a aba.
 *
 * <pre>
 * uso: CausalDebug [--recording pasta] [--no-window]
 * </pre>
 */
public final class CausalDebug extends DebugRun<CausalDebug.FrameStat> {

    static final String[] COLUMNS = {"#", "index", "t (s)", "Causal Episodes", "em curso", "fechou neste frame"};

    /** Um frame: a Situation e a cadeia publicada depois dela. */
    record FrameStat(int seq, int index, double t, long timestamp, Idea frame, Idea situation, String ideaTree,
                     Idea chain, List<String> open, List<String> closed, List<Idea> openEpisodes,
                     Set<String> closedKeys) implements Row {

        @Override
        public int[][] pixels() {
            return (int[][]) frame.getValue();
        }

        @Override
        public Idea shown() {
            return situation;
        }

        @Override
        public String caption() {
            return String.format("%s observada no frame %d (t=%.3f s)", situation.getName(), index, t);
        }

        int count() {
            return (Integer) chain.get(CausalEpisodes.COUNT).getValue();
        }

        @Override
        public String status(int seq, int total) {
            return String.format("  frame %d de %d   %d Causal Episodes   %s", seq + 1, total, count(),
                open.isEmpty() ? "nenhum em curso" : "em curso: " + String.join(", ", open));
        }

        @Override
        public Idea extra() {
            return count() == 0 ? null : chain;
        }

        @Override
        public String extraCaption() {
            return count() == 0
                ? String.format("frame %d: nenhum Causal Episode ainda (nada mudou de velocidade)", index)
                : String.format("frame %d: cadeia com %d Causal Episodes, refeita com as Situations ate aqui", index, count());
        }

        @Override
        public void overlay(BufferedImage image) {
            PerceiveDebug.drawEntities(image, situation);
            EpisodeDebug.drawVelocities(image, situation);
            if (openEpisodes.isEmpty()) {
                return;
            }
            Graphics2D g = image.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setFont(g.getFont().deriveFont(Font.BOLD, 14f));
            int line = 0;
            for (Idea ce : openEpisodes) {
                Idea link = ce.get(CausalEpisodes.PATIENT);
                Idea at = link == null ? null : Perception.byColor(situation, color((Idea) link.getValue()));
                if (at == null) {
                    continue;
                }
                String label = label(ce);
                int x = (int) Perception.x(at) + 14;
                int y = (int) Perception.y(at) + 24 + 18 * line++;
                g.setColor(Color.BLACK);
                g.drawString(label, x + 1, y + 1);
                g.setColor(Color.ORANGE);
                g.drawString(label, x, y);
            }
            g.dispose();
        }
    }

    public static void main(String[] args) throws InterruptedException {
        new CausalDebug().run(args);
    }

    static String color(Idea entity) {
        Idea c = entity.get(Perception.COLOR);
        return c == null ? null : (String) c.getValue();
    }

    /** Nome curto da Entity (A, B, taco, borda) ou "externo" para o agente fora da imagem. */
    static String shortName(Idea entity) {
        String c = color(entity);
        return c == null ? "externo" : AffordancesDebug.SHORT.get(c);
    }

    /** "5: B -> B.Move (auto)", com nomes curtos. */
    static String label(Idea ce) {
        String habit = ce.get("Move") != null ? "Move" : ce.get("Collide") != null ? "Collide" : "?";
        String kind = (String) ce.get(CausalEpisodes.TRIGGERING).get(CausalEpisodes.KIND).getValue();
        return String.format("%d: %s -> %s.%s (%s)", CausalEpisodes.number(ce), linked(ce, CausalEpisodes.AGENT),
            linked(ce, CausalEpisodes.PATIENT), habit, kind);
    }

    /** Nome curto da Entity de um Link do Causal Episode, ou "?" se o Link nao existe. */
    static String linked(Idea ce, String link) {
        Idea l = ce.get(link);
        return l == null ? "?" : shortName((Idea) l.getValue());
    }

    /**
     * Chave de um Causal Episode entre publicacoes: o rotulo sem o numero (a
     * cadeia pode renumerar quando um contato e reconhecido depois) e o frame
     * em que comeca.
     */
    static String key(Idea ce) {
        String l = label(ce);
        return l.substring(l.indexOf(": ") + 2) + "@" + Episode.index((Idea) ce.get(CausalEpisodes.TRIGGERING).getValue());
    }

    /** Frames da Triggering e da Terminal Situation: "31-37" ou "38-..." em curso. */
    static String span(Idea ce) {
        int from = Episode.index((Idea) ce.get(CausalEpisodes.TRIGGERING).getValue());
        Idea terminal = ce.get(CausalEpisodes.TERMINAL);
        return from + "-" + (terminal == null ? "..." : String.valueOf(Episode.index((Idea) terminal.getValue())));
    }

    @Override
    String name() {
        return "causal-debug";
    }

    @Override
    String windowTitle() {
        return "bilhar: Causal Episodes (ao vivo)";
    }

    @Override
    String[] columns() {
        return COLUMNS;
    }

    @Override
    String tableFormat() {
        return "%4s %5s %7s %15s %-36s %-44s%n";
    }

    @Override
    String extraTab() {
        return "Causal Episodes";
    }

    @Override
    boolean liveUpdates() {
        return true;
    }

    @Override
    Integer frameOfExtraSelection(List<Idea> path) {
        // um Causal Episode, ou qualquer no dentro dele, leva ao frame da sua Triggering Situation
        for (Idea idea : path) {
            if (CausalEpisodes.CATEGORY.equals(idea.getCategory())) {
                return Episode.index((Idea) idea.get(CausalEpisodes.TRIGGERING).getValue());
            }
        }
        return null;
    }

    @Override
    MemoryObject wire(Mind mind, MemoryObject camera) {
        System.out.println("percepcao -> ENTITIES; episode -> EPISODE; causal -> CAUSAL (cadeia refeita a cada Situation)");
        HabitExecutionerCodelet perception = PerceptionHabit.install(mind, camera);
        MemoryObject entities = (MemoryObject) perception.getOutput(PerceptionHabit.MEMORY, 0);
        HabitExecutionerCodelet episode = EpisodeHabit.install(mind, entities);
        MemoryObject episodeMemory = (MemoryObject) episode.getOutput(EpisodeHabit.MEMORY, 0);
        HabitExecutionerCodelet causal = CausalHabit.install(mind, episodeMemory);
        return (MemoryObject) causal.getOutput(CausalHabit.MEMORY, 0);
    }

    @Override
    String watched() {
        return CausalHabit.MEMORY;
    }

    @Override
    FrameStat analyze(int seq, Arrival a, FrameStat previous) {
        Idea chain = a.payload();
        Idea situation = (Idea) chain.get(CausalEpisodes.SITUATION).getValue();
        int index = Episode.index(situation);
        List<String> open = new ArrayList<>();
        List<String> closed = new ArrayList<>();
        List<Idea> openEpisodes = new ArrayList<>();
        Set<String> closedKeys = new HashSet<>();
        for (Idea ce : CausalEpisodes.episodes(chain)) {
            if (ce.get(CausalEpisodes.TERMINAL) == null) {
                open.add(label(ce));
                openEpisodes.add(ce);
            } else {
                closedKeys.add(key(ce));
                // fechou neste frame: fechado agora e nao fechado na publicacao anterior (estava em curso,
                // ou nem existia, como um Collide, que ja nasce fechado); a Terminal Situation pode ser anterior
                if (previous == null || !previous.closedKeys().contains(key(ce))) {
                    closed.add(label(ce) + " (" + span(ce) + ")");
                }
            }
        }
        return new FrameStat(seq, index, Episode.time(situation), a.timestamp(), a.frame(), situation,
            situation.toStringFull(true), chain, open, closed, openEpisodes, closedKeys);
    }

    @Override
    void print(FrameStat s) {
        if (!s.closed().isEmpty() || s.seq() % 25 == 0) {
            System.out.printf("CAUSAL  index=%3d  t=%6.3f s  %d CEs  em curso: %s  fechou: %s%n", s.index(), s.t(), s.count(),
                s.open().isEmpty() ? "-" : String.join(", ", s.open()), s.closed().isEmpty() ? "-" : String.join(", ", s.closed()));
        }
    }

    @Override
    Object[] cells(List<FrameStat> stats, int i) {
        FrameStat s = stats.get(i);
        return new Object[] {s.seq(), s.index(), String.format("%.3f", s.t()), s.count(),
            String.join(", ", s.open()), String.join(", ", s.closed())};
    }

    @Override
    String summaryTitle() {
        return "Causal Episodes";
    }

    @Override
    List<String> summary(List<FrameStat> stats, Recording rec, CameraSensorCodelet sensor, long elapsed) {
        if (stats.isEmpty()) {
            return List.of("nenhuma publicacao chegou ao observador", String.format("duracao da rodada: %.2f s", elapsed / 1000.0));
        }
        List<String> out = new ArrayList<>();
        Idea chain = stats.get(stats.size() - 1).chain();
        out.add("cadeia no fim da gravacao (Triggering Situation - Terminal Situation, em frames):");
        for (Idea ce : CausalEpisodes.episodes(chain)) {
            out.add(String.format("  %-34s %s", label(ce), span(ce)));
        }
        out.add(String.format("duracao da rodada: %.2f s", elapsed / 1000.0));
        return out;
    }
}
