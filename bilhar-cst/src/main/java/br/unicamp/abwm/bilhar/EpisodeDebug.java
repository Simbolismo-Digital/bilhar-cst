package br.unicamp.abwm.bilhar;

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
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Depuracao do Observational Episode (F5): uma unica rodada da gravacao numa
 * Mind do CST com sensor (CAMERA), percepcao (ENTITIES) e o
 * HabitExecutionerCodelet do Episode (EPISODE). O observador acompanha
 * EPISODE; a cada frame a Situation nova e a ultima do Episode.
 *
 * <p>Sobre o frame: as Entities da Situation (como no {@code ./run
 * perceive}) e, em cada uma, a seta da velocidade (o deslocamento esperado
 * em 0,2 s). A aba "Idea" mostra a Situation do frame; a aba "Episode" mostra
 * o Episode inteiro, atualizado ao clicar numa linha e no fim da rodada (sao
 * milhares de nos); a tabela traz, por
 * frame, o numero de Situations, o papel da ultima, e a velocidade (px/s)
 * de A, B e do taco. Ao final, o Episode inteiro vai para
 * {@code build/episode-debug/episode.txt} (toStringFull com ids).
 *
 * <pre>
 * uso: EpisodeDebug [--recording pasta] [--no-window]
 * </pre>
 */
public final class EpisodeDebug extends DebugRun<EpisodeDebug.FrameStat> {

    static final String[] COLUMNS = {
        "#", "index", "t (s)", "chegada (ms)", "situations", "papel", "A v (px/s)", "A vx,vy", "B v (px/s)", "B vx,vy", "taco v (px/s)"
    };

    /** O que o observador registrou: o Episode (um unico objeto) e a Situation acrescentada neste frame. */
    record FrameStat(int seq, int index, double t, long timestamp, Idea frame, Idea episode, Idea situation, String ideaTree)
            implements Row {

        String speed(String color) {
            Idea e = Perception.byColor(situation, color);
            return e == null ? "-" : String.format("%.0f", Episode.speed(e));
        }

        String velocity(String color) {
            Idea e = Perception.byColor(situation, color);
            return e == null ? "-" : String.format("%.0f,%.0f", Episode.vx(e), Episode.vy(e));
        }

        long ideaId() {
            return situation.getId();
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
            return String.format("%s do Episode (id %d) no frame %d: papel %s, t=%.3f s",
                situation.getName(), episode.getId(), index, Episode.role(situation), t);
        }

        @Override
        public Idea extra() {
            return episode;
        }

        @Override
        public String extraCaption() {
            return String.format("Episode (id %d): %d Situations, t de %.3f a %.3f s (atualiza ao clicar numa linha e no fim)",
                episode.getId(), Episode.situations(episode).size(),
                (Double) episode.get(Episode.START).getValue(), (Double) episode.get(Episode.END).getValue());
        }

        @Override
        public String status(int seq, int total) {
            return String.format("  frame %d de %d   %s   %s   A %s px/s   B %s px/s   taco %s px/s",
                seq + 1, total, situation.getName(), Episode.role(situation),
                speed(Perception.RED), speed(Perception.WHITE), speed(Perception.STICK));
        }

        @Override
        public void overlay(BufferedImage image) {
            PerceiveDebug.drawEntities(image, situation);
            drawVelocities(image, situation);
        }
    }

    /** Desenha, em cada Entity da Situation com velocidade, a seta do deslocamento esperado em 0,2 s. */
    public static void drawVelocities(BufferedImage image, Idea situation) {
        {
            Graphics2D g = image.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(Color.ORANGE);
            g.setStroke(new BasicStroke(2f));
            for (Idea e : Episode.entities(situation)) {
                double speed = Episode.speed(e);
                if (speed < 20) {
                    continue;
                }
                double x = Perception.x(e);
                double y = Perception.y(e);
                double dx = Episode.vx(e) * 0.2;
                double dy = Episode.vy(e) * 0.2;
                g.draw(new Line2D.Double(x, y, x + dx, y + dy));
                double len = Math.hypot(dx, dy);
                double ux = dx / len;
                double uy = dy / len;
                g.draw(new Line2D.Double(x + dx, y + dy, x + dx - 8 * ux + 4 * uy, y + dy - 8 * uy - 4 * ux));
                g.draw(new Line2D.Double(x + dx, y + dy, x + dx - 8 * ux - 4 * uy, y + dy - 8 * uy + 4 * ux));
            }
            g.dispose();
        }
    }

    public static void main(String[] args) throws InterruptedException {
        new EpisodeDebug().run(args);
    }

    @Override
    String name() {
        return "episode-debug";
    }

    @Override
    String windowTitle() {
        return "bilhar: Observational Episode EPISODE";
    }

    @Override
    String[] columns() {
        return COLUMNS;
    }

    @Override
    String tableFormat() {
        return "%4s %5s %7s %12s %10s %12s %10s %12s %10s %12s  %s%n";
    }

    @Override
    MemoryObject wire(Mind mind, MemoryObject camera) {
        System.out.println("percepcao: " + PerceptionHabit.CODELET + " -> " + PerceptionHabit.MEMORY
            + "; episode: " + EpisodeHabit.CODELET + " (HabitExecutionerCodelet, habit em " + EpisodeHabit.HABITS_MEMORY
            + ") -> memoria " + EpisodeHabit.MEMORY);
        HabitExecutionerCodelet perception = PerceptionHabit.install(mind, camera);
        MemoryObject entities = (MemoryObject) perception.getOutput(PerceptionHabit.MEMORY, 0);
        HabitExecutionerCodelet episode = EpisodeHabit.install(mind, entities);
        return (MemoryObject) episode.getOutput(EpisodeHabit.MEMORY, 0);
    }

    @Override
    String watched() {
        return EpisodeHabit.MEMORY;
    }

    @Override
    FrameStat analyze(int seq, Arrival a, FrameStat previous) {
        Idea episode = a.payload();
        Idea situation = Episode.last(episode);
        return new FrameStat(seq, Episode.index(situation), Episode.time(situation), a.timestamp(),
            a.frame(), episode, situation, situation.toStringFull(true));
    }

    @Override
    void print(FrameStat s) {
        // Sem o papel: na chegada toda Situation e "final" e vira "intermediate" no frame
        // seguinte; o papel vivo esta na tabela e na aba Idea.
        System.out.printf("EPISODE  index=%3d  t=%6.3f s  timestamp=%d  %s  A %s  B %s  taco %s px/s%n",
            s.index(), s.t(), s.timestamp(), s.situation().getName(),
            s.speed(Perception.RED), s.speed(Perception.WHITE), s.speed(Perception.STICK));
        if (s.seq() == 0) {
            System.out.print(s.ideaTree());
        }
    }

    @Override
    Object[] cells(List<FrameStat> stats, int i) {
        FrameStat s = stats.get(i);
        long first = stats.get(0).timestamp();
        return new Object[] {
            s.seq(), s.index(), String.format("%.3f", s.t()), s.timestamp() - first,
            Episode.situations(s.episode()).size(), Episode.role(s.situation()),
            s.speed(Perception.RED), s.velocity(Perception.RED),
            s.speed(Perception.WHITE), s.velocity(Perception.WHITE),
            s.speed(Perception.STICK),
        };
    }

    @Override
    String summaryTitle() {
        return "resumo do Episode recebido em EPISODE";
    }

    @Override
    String extraTab() {
        return "Episode";
    }

    @Override
    List<String> summary(List<FrameStat> stats, Recording rec, CameraSensorCodelet sensor, long elapsed) {
        if (stats.isEmpty()) {
            return List.of(
                String.format("situations: 0 de %d frames na gravacao", rec.frames()),
                "nenhum Episode chegou ao observador: confira as memorias ENTITIES, " + EpisodeHabit.HABITS_MEMORY + " e " + EpisodeHabit.MEMORY,
                String.format("duracao da rodada: %.2f s", elapsed / 1000.0));
        }
        Idea episode = stats.get(stats.size() - 1).episode();
        List<Idea> situations = Episode.situations(episode);
        double maxA = 0;
        double maxB = 0;
        for (Idea s : situations) {
            Idea a = Perception.byColor(s, Perception.RED);
            Idea b = Perception.byColor(s, Perception.WHITE);
            maxA = Math.max(maxA, a == null ? 0 : Episode.speed(a));
            maxB = Math.max(maxB, b == null ? 0 : Episode.speed(b));
        }
        Path out = Path.of("build/" + name() + "/episode.txt");
        String where;
        try {
            Files.createDirectories(out.getParent());
            Files.writeString(out, episode.toStringFull(true));
            where = out.toAbsolutePath().toString();
        } catch (IOException e) {
            where = "nao gravado: " + e.getMessage();
        }
        return List.of(
            String.format("situations: %d de %d frames na gravacao (publicacoes recebidas: %d)", situations.size(), rec.frames(), stats.size()),
            String.format("episode: id %d, t de %.3f a %.3f s, papeis %s ... %s", episode.getId(),
                (Double) episode.get(Episode.START).getValue(), (Double) episode.get(Episode.END).getValue(),
                Episode.role(situations.get(0)), Episode.role(situations.get(situations.size() - 1))),
            String.format("velocidade maxima: A %.0f px/s, B %.0f px/s", maxA, maxB),
            "episode inteiro (toStringFull com ids) em " + where,
            String.format("duracao da rodada: %.2f s", elapsed / 1000.0));
    }
}
