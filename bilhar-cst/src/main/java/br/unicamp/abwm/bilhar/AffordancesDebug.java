package br.unicamp.abwm.bilhar;

import br.unicamp.abwm.bilhar.affordance.AffordanceHabit;
import br.unicamp.abwm.bilhar.affordance.Collide;
import br.unicamp.abwm.bilhar.affordance.Model;
import br.unicamp.abwm.bilhar.affordance.Move;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Depuracao das affordances (F6), ao vivo: roda a gravacao numa Mind do CST
 * com sensor, percepcao, Episode e o codelet de affordances
 * ({@link AffordanceHabit}), e acompanha a memoria AFFORDANCES.
 *
 * <p>A cada frame, so as affordances que agiram nele: {@code Move} na Entity
 * que anda; {@code Collide} na Entity atingida, quando o contato e reconhecido
 * (na tabela, um frame depois), com o Link para o agente. Os parametros dentro
 * de cada Habit sao os estimados com as Situations vistas ate aquele frame; o
 * que ainda nao pode ser estimado nao aparece. A aba "Affordances" mostra a
 * Idea publicada em AFFORDANCES, vazia quando nada agiu; a aba "Idea", a
 * Situation do frame. A tabela diz o que agiu e que parametro cada Situation
 * alimenta na estimativa mais recente (por isso as linhas antigas podem mudar
 * enquanto a gravacao corre).
 *
 * <pre>
 * uso: AffordancesDebug [--recording pasta] [--no-window]
 * </pre>
 */
public final class AffordancesDebug extends DebugRun<AffordancesDebug.FrameStat> {

    static final String[] COLUMNS = {
        "#", "index", "t (s)", "affordances que agiram", "A alimenta", "B alimenta", "taco alimenta"
    };

    /** Nome curto de cada Entity, como no artigo e nos relatorios. */
    static final Map<String, String> SHORT = Map.of(
        Perception.RED, "A", Perception.WHITE, "B", Perception.STICK, "taco", Perception.BORDER, "borda");

    /** Estimativa mais recente, feita na analise com as Situations ate o ultimo frame chegado. */
    static final class Latest {
        volatile int firstIndex;
        volatile Map<String, String[]> sources = Map.of();
    }

    private Latest latest = new Latest();
    private MemoryObject episodeMemory;

    record FrameStat(int seq, int index, double t, long timestamp, Idea frame, Idea situation, String ideaTree,
                     Idea affordances, List<String> active, Latest latest) implements Row {

        /** Parametro que a Entity da cor alimenta nesta Situation, na estimativa mais recente, ou vazio. */
        String feeds(String color) {
            String[] row = latest.sources.get(color);
            int i = index - latest.firstIndex;
            return row != null && i >= 0 && i < row.length && row[i] != null ? row[i] : "";
        }

        String activeText() {
            return String.join(", ", active);
        }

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

        @Override
        public String status(int seq, int total) {
            return String.format("  frame %d de %d   %s   %s", seq + 1, total, situation.getName(),
                active.isEmpty() ? "nenhuma affordance agiu" : "agiram: " + activeText());
        }

        @Override
        public Idea extra() {
            return active.isEmpty() ? null : affordances;
        }

        @Override
        public String extraCaption() {
            return active.isEmpty()
                ? String.format("frame %d: nenhuma affordance agiu", index)
                : String.format("frame %d, affordances que agiram: %s (parametros estimados ate este frame)", index, activeText());
        }

        @Override
        public void overlay(BufferedImage image) {
            PerceiveDebug.drawEntities(image, situation);
            EpisodeDebug.drawVelocities(image, situation);
            if (active.isEmpty()) {
                return;
            }
            Graphics2D g = image.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setFont(g.getFont().deriveFont(Font.BOLD, 14f));
            for (String color : new String[] {Perception.RED, Perception.WHITE, Perception.STICK, Perception.BORDER}) {
                List<String> mine = new ArrayList<>();
                for (String s : active) {
                    if (s.startsWith(SHORT.get(color) + ".")) {
                        mine.add(Perception.BORDER.equals(color) ? s : s.substring(s.indexOf('.') + 1));
                    }
                }
                // a borda e o quadro inteiro: o rotulo dela vai junto da bola que bateu
                Idea at = Perception.byColor(situation, Perception.BORDER.equals(color) ? Perception.WHITE : color);
                if (mine.isEmpty() || at == null) {
                    continue;
                }
                String label = String.join(", ", mine);
                int x = (int) Perception.x(at) + 14;
                int y = (int) Perception.y(at) + (Perception.BORDER.equals(color) ? 40 : 24);
                g.setColor(Color.BLACK);
                g.drawString(label, x + 1, y + 1);
                g.setColor(Color.ORANGE);
                g.drawString(label, x, y);
            }
            g.dispose();
        }
    }

    public static void main(String[] args) throws InterruptedException {
        new AffordancesDebug().run(args);
    }

    @Override
    String name() {
        return "affordances-debug";
    }

    @Override
    String windowTitle() {
        return "bilhar: affordances Move e Collide que agiram em cada frame (ao vivo)";
    }

    @Override
    String[] columns() {
        return COLUMNS;
    }

    @Override
    String tableFormat() {
        return "%4s %5s %7s %-44s %-36s %-40s %-30s%n";
    }

    @Override
    String extraTab() {
        return "Affordances";
    }

    @Override
    boolean extraExpanded() {
        // so as affordances que agiram: poucos nos, abertos ja mostram os parametros
        return true;
    }

    @Override
    boolean liveUpdates() {
        return true;
    }

    @Override
    void reset() {
        latest = new Latest();
    }

    @Override
    MemoryObject wire(Mind mind, MemoryObject camera) {
        System.out.println("percepcao -> ENTITIES; episode -> EPISODE; affordances -> AFFORDANCES (a cada Situation)");
        HabitExecutionerCodelet perception = PerceptionHabit.install(mind, camera);
        MemoryObject entities = (MemoryObject) perception.getOutput(PerceptionHabit.MEMORY, 0);
        HabitExecutionerCodelet episode = EpisodeHabit.install(mind, entities);
        episodeMemory = (MemoryObject) episode.getOutput(EpisodeHabit.MEMORY, 0);
        HabitExecutionerCodelet affordances = AffordanceHabit.install(mind, episodeMemory);
        return (MemoryObject) affordances.getOutput(AffordanceHabit.MEMORY, 0);
    }

    @Override
    String watched() {
        return AffordanceHabit.MEMORY;
    }

    @Override
    FrameStat analyze(int seq, Arrival a, FrameStat previous) {
        Idea affordances = a.payload();
        Idea situation = AffordanceHabit.situation(affordances);
        int index = Episode.index(situation);

        // De onde sai cada parametro, com as Situations ate este frame. So contas:
        // nenhuma Idea e criada aqui, fora da thread do sensor (bug F).
        List<Idea> all = Episode.situations((Idea) episodeMemory.getI());
        int first = Episode.index(all.get(0));
        Map<String, String[]> sources = new TreeMap<>();
        Model.estimateSoFar(all.subList(0, Math.min(all.size(), index - first + 1)), sources, null, null);
        latest.firstIndex = first;
        latest.sources = sources;

        return new FrameStat(seq, index, Episode.time(situation), a.timestamp(), a.frame(), situation,
            situation.toStringFull(true), affordances, active(affordances, index), latest);
    }

    /** As affordances que agiram, lidas da Idea publicada em AFFORDANCES no frame {@code index}: "A.Move", "B.Collide <- A". */
    static List<String> active(Idea affordances, int index) {
        List<String> active = new ArrayList<>();
        for (Idea owner : AffordanceHabit.owners(affordances)) {
            String who = SHORT.get((String) ((Idea) owner.getValue()).get(Perception.COLOR).getValue());
            for (Idea h : owner.getL()) {
                if (Move.NAME.equals(h.getName())) {
                    active.add(who + ".Move");
                } else if (Collide.NAME.equals(h.getName())) {
                    Idea agent = h.get(Collide.AGENT);
                    String by = agent == null ? "?" : SHORT.get((String) ((Idea) agent.getValue()).get(Perception.COLOR).getValue());
                    int at = (Integer) h.get(CameraSensorCodelet.INDEX).getValue();
                    active.add(who + ".Collide <- " + by + (at == index ? "" : " (contato no frame " + at + ")"));
                }
            }
        }
        return active;
    }

    @Override
    void print(FrameStat s) {
        if (s.active().stream().anyMatch(x -> x.contains("Collide")) || s.seq() % 25 == 0) {
            System.out.printf("AFFORDANCES  index=%3d  t=%6.3f s  %s%n", s.index(), s.t(),
                s.active().isEmpty() ? "nenhuma affordance agiu" : s.activeText());
        }
    }

    @Override
    Object[] cells(List<FrameStat> stats, int i) {
        FrameStat s = stats.get(i);
        return new Object[] {
            s.seq(), s.index(), String.format("%.3f", s.t()), s.activeText(),
            s.feeds(Perception.RED), s.feeds(Perception.WHITE), s.feeds(Perception.STICK),
        };
    }

    @Override
    String summaryTitle() {
        return "affordances que agiram em cada frame e de onde sai cada parametro";
    }

    @Override
    List<String> summary(List<FrameStat> stats, Recording rec, CameraSensorCodelet sensor, long elapsed) {
        if (stats.isEmpty()) {
            return List.of("nenhuma Situation chegou ao observador", String.format("duracao da rodada: %.2f s", elapsed / 1000.0));
        }
        List<String> out = new ArrayList<>();
        Idea episode = (Idea) episodeMemory.getI();
        Map<String, String> missing = new LinkedHashMap<>();
        Map<String, String[]> sources = new TreeMap<>();
        Model model = Model.estimateSoFar(Episode.situations(episode), sources, null, missing);
        out.add("parametros estimados do Episode inteiro: " + model);
        missing.forEach((p, why) -> out.add("  nao estimado: " + p + " (" + why + ")"));

        out.add("affordances que agiram:");
        Map<String, List<String>> when = new LinkedHashMap<>();
        for (FrameStat s : stats) {
            for (String a : s.active()) {
                when.computeIfAbsent(a, k -> new ArrayList<>()).add("@" + s.index());
            }
        }
        when.forEach((a, frames) -> out.add(String.format("  %-44s frames %s", a, compact(frames).replace("@", ""))));

        List<Idea> situations = Episode.situations(episode);
        Map<String, List<String>> where = new TreeMap<>();
        for (Map.Entry<String, String[]> e : sources.entrySet()) {
            String[] row = e.getValue();
            for (int i = 0; i < row.length; i++) {
                if (row[i] == null) {
                    continue;
                }
                for (String p : row[i].split(", ")) {
                    where.computeIfAbsent(p, k -> new ArrayList<>()).add(e.getKey() + "@" + Episode.index(situations.get(i)));
                }
            }
        }
        out.add("de onde sai cada parametro:");
        for (Map.Entry<String, List<String>> e : where.entrySet()) {
            out.add(String.format("  %-20s %s", e.getKey(), compact(e.getValue())));
        }
        out.add(String.format("duracao da rodada: %.2f s", elapsed / 1000.0));
        return out;
    }

    /** "red@31, red@32, red@33" vira "red@31-33" (o prefixo antes do @ pode ser vazio). */
    static String compact(List<String> marks) {
        List<String> out = new ArrayList<>();
        String color = null;
        int from = -1;
        int to = -1;
        for (String m : marks) {
            String c = m.substring(0, m.indexOf('@'));
            int i = Integer.parseInt(m.substring(m.indexOf('@') + 1));
            if (c.equals(color) && i == to + 1) {
                to = i;
                continue;
            }
            if (color != null) {
                out.add(color + "@" + (from == to ? from : from + "-" + to));
            }
            color = c;
            from = i;
            to = i;
        }
        if (color != null) {
            out.add(color + "@" + (from == to ? from : from + "-" + to));
        }
        return out.isEmpty() ? "-" : String.join(", ", out);
    }
}
