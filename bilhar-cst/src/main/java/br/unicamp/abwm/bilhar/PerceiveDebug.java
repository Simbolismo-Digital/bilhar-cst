package br.unicamp.abwm.bilhar;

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
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Depuracao da percepcao (F4): uma unica rodada da gravacao numa Mind do
 * CST com o CameraSensorCodelet (CAMERA) e o HabitExecutionerCodelet de
 * percepcao (ENTITIES). O observador acompanha ENTITIES; o codelet de
 * percepcao roda na thread do sensor logo apos cada frame, entao, quando
 * ENTITIES muda, CAMERA ainda guarda o frame correspondente.
 *
 * <p>Sobre o frame, cada Entity: caixa e nome na cor da classe, cruz no
 * centro, circulo na ponta e eixo do taco. A Idea mostrada e a de
 * {@code entities}; a tabela traz, por frame, o numero de Entities, as
 * posicoes de A, B, da ponta do taco e da borda, e os nomes. Janela, console
 * e {@code build/perceive-debug/resumo.txt} como em {@link DebugRun}.
 *
 * <pre>
 * uso: PerceiveDebug [--recording pasta] [--no-window]
 * </pre>
 */
public final class PerceiveDebug extends DebugRun<PerceiveDebug.FrameStat> {

    static final String[] COLUMNS = {
        "#", "index", "t (s)", "chegada (ms)", "n", "red (x,y)", "white (x,y)", "stick tip (x,y)", "border (x,y)", "entities"
    };

    /** O que o observador registrou de um frame percebido. */
    record FrameStat(int seq, int index, double t, long timestamp, long ideaId, String ideaTree,
                     Idea frame, Idea entities, List<Idea> list) implements Row {

        /** Nome e cor de cada Entity, separados por espaco. */
        String names() {
            StringBuilder sb = new StringBuilder();
            for (Idea e : list) {
                if (sb.length() > 0) {
                    sb.append(' ');
                }
                sb.append(e.getName()).append('=').append(e.get(Perception.COLOR).getValue());
            }
            return sb.length() == 0 ? "nenhuma" : sb.toString();
        }

        /** Posicao de uma cor, "x,y" com uma casa, ou "-". */
        String position(String color) {
            Idea e = Perception.byColor(entities, color);
            return e == null ? "-" : String.format("%.1f,%.1f", Perception.x(e), Perception.y(e));
        }

        @Override
        public int[][] pixels() {
            return (int[][]) frame.getValue();
        }

        @Override
        public Idea shown() {
            return entities;
        }

        @Override
        public String caption() {
            return String.format("Idea publicada em ENTITIES para o frame %d (t=%.3f s, timestamp %d)", index, t, timestamp);
        }

        @Override
        public String status(int seq, int total) {
            return String.format("  frame %d de %d percebidos   index=%d   t=%.3f s   entities<%d>   %s",
                seq + 1, total, index, t, ideaId, names());
        }

        @Override
        public void overlay(BufferedImage image) {
            drawEntities(image, entities);
        }
    }

    public static void main(String[] args) throws InterruptedException {
        new PerceiveDebug().run(args);
    }

    @Override
    String name() {
        return "perceive-debug";
    }

    @Override
    String windowTitle() {
        return "bilhar: percepcao ENTITIES";
    }

    @Override
    String[] columns() {
        return COLUMNS;
    }

    @Override
    String tableFormat() {
        return "%4s %5s %7s %12s %2s %13s %13s %15s %13s  %s%n";
    }

    @Override
    MemoryObject wire(Mind mind, MemoryObject camera) {
        System.out.println("percepcao: " + PerceptionHabit.CODELET + " (HabitExecutionerCodelet, habit em "
            + PerceptionHabit.HABITS_MEMORY + ") -> memoria " + PerceptionHabit.MEMORY);
        HabitExecutionerCodelet perception = PerceptionHabit.install(mind, camera);
        return (MemoryObject) perception.getOutput(PerceptionHabit.MEMORY, 0);
    }

    @Override
    String watched() {
        return PerceptionHabit.MEMORY;
    }

    @Override
    FrameStat analyze(int seq, Arrival a, FrameStat previous) {
        Idea entities = a.payload();
        int index = (Integer) entities.get(CameraSensorCodelet.INDEX).getValue();
        double t = (Double) entities.get(CameraSensorCodelet.TIME).getValue();
        return new FrameStat(seq, index, t, a.timestamp(), entities.getId(), entities.toStringFull(true),
            a.frame(), entities, Perception.entitiesOf(entities));
    }

    @Override
    void print(FrameStat s) {
        System.out.printf("ENTITIES  index=%3d  t=%6.3f s  timestamp=%d  idea<%d>  %s%n",
            s.index(), s.t(), s.timestamp(), s.ideaId(), s.names());
        if (s.seq() == 0) {
            System.out.print(s.ideaTree());
        }
    }

    @Override
    Object[] cells(List<FrameStat> stats, int i) {
        FrameStat s = stats.get(i);
        long first = stats.get(0).timestamp();
        Idea stick = Perception.byColor(s.entities(), Perception.STICK);
        String tip = "-";
        if (stick != null) {
            Idea tipIdea = stick.get(Perception.TIP);
            tip = String.format("%.1f,%.1f", (Double) tipIdea.get(Perception.X).getValue(), (Double) tipIdea.get(Perception.Y).getValue());
        }
        return new Object[] {
            s.seq(), s.index(), String.format("%.3f", s.t()), s.timestamp() - first, s.list().size(),
            s.position(Perception.RED), s.position(Perception.WHITE), tip, s.position(Perception.BORDER), s.names(),
        };
    }

    @Override
    String summaryTitle() {
        return "resumo das Entities recebidas em ENTITIES";
    }

    @Override
    List<String> summary(List<FrameStat> stats, Recording rec, CameraSensorCodelet sensor, long elapsed) {
        if (stats.isEmpty()) {
            return List.of(
                String.format("frames percebidos: 0 de %d na gravacao", rec.frames()),
                "nenhuma Idea entities chegou ao observador: confira as memorias CAMERA, " + PerceptionHabit.HABITS_MEMORY + " e " + PerceptionHabit.MEMORY,
                String.format("duracao da rodada: %.2f s", elapsed / 1000.0));
        }
        int min = Integer.MAX_VALUE;
        int max = 0;
        int withStick = 0;
        List<String> ids = new ArrayList<>();
        for (FrameStat s : stats) {
            int n = s.list().size();
            min = Math.min(min, n);
            max = Math.max(max, n);
            if (Perception.byColor(s.entities(), Perception.STICK) != null) {
                withStick++;
            }
            for (Idea e : s.list()) {
                String id = e.getName() + "=" + e.get(Perception.COLOR).getValue();
                if (!ids.contains(id)) {
                    ids.add(id);
                }
            }
        }
        return List.of(
            String.format("frames percebidos: %d de %d na gravacao", stats.size(), rec.frames()),
            String.format("entities por frame: de %d a %d; taco presente em %d frames", min, max, withStick),
            "identidades vistas: " + String.join(" ", ids) + (ids.size() > max ? "  (ATENCAO: mais nomes que entities por frame, identidade trocou)" : ""),
            String.format("duracao da rodada: %.2f s", elapsed / 1000.0));
    }

    /** Desenha cada Entity sobre o frame: caixa e nome na cor da classe, cruz no centro, ponta e eixo do taco. */
    public static void drawEntities(BufferedImage image, Idea entities) {
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        for (Idea e : Perception.entitiesOf(entities)) {
            String color = (String) e.get(Perception.COLOR).getValue();
            Color c = switch (color) {
                case Perception.RED -> Color.YELLOW;
                case Perception.WHITE -> Color.CYAN;
                case Perception.STICK -> Color.MAGENTA;
                default -> Color.LIGHT_GRAY;
            };
            Idea box = e.get(Perception.BOX);
            int x0 = (Integer) box.get("x0").getValue();
            int y0 = (Integer) box.get("y0").getValue();
            int x1 = (Integer) box.get("x1").getValue();
            int y1 = (Integer) box.get("y1").getValue();
            g.setColor(c);
            g.setStroke(new BasicStroke(1.5f));
            g.drawRect(x0, y0, x1 - x0 + 1, y1 - y0 + 1);
            double cx = Perception.x(e);
            double cy = Perception.y(e);
            g.draw(new Line2D.Double(cx - 6, cy, cx + 6, cy));
            g.draw(new Line2D.Double(cx, cy - 6, cx, cy + 6));
            String label = e.getName() + " " + color;
            int lx = Math.min(Math.max(2, x0), image.getWidth() - 90);
            int ly = y0 > 16 ? y0 - 3 : (y1 + 15 < image.getHeight() ? y1 + 15 : y0 + 15);
            g.setColor(Color.BLACK);
            g.drawString(label, lx + 1, ly + 1);
            g.setColor(c);
            g.drawString(label, lx, ly);
            Idea tip = e.get(Perception.TIP);
            if (tip != null) {
                double tx = (Double) tip.get(Perception.X).getValue();
                double ty = (Double) tip.get(Perception.Y).getValue();
                g.draw(new Ellipse2D.Double(tx - 5, ty - 5, 10, 10));
                double a = Math.toRadians((Double) e.get(Perception.ANGLE).getValue());
                g.draw(new Line2D.Double(cx - 60 * Math.cos(a), cy - 60 * Math.sin(a), cx + 60 * Math.cos(a), cy + 60 * Math.sin(a)));
            }
        }
        g.dispose();
    }
}
