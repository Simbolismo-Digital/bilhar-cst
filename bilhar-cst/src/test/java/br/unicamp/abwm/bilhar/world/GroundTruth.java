package br.unicamp.abwm.bilhar.world;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Verdade de campo de uma {@link Recording} ({@code truth.json} na pasta da
 * gravacao): eventos do simulador, estado real das bolas em cada frame e a
 * projecao em pixels de bolas e taco. Vive no conjunto de testes de
 * proposito: o codigo de producao (percepcao, interpretacao) nao enxerga
 * esta classe nem o arquivo.
 *
 * <p>Ids: bola A e {@code "red"}, bola B e {@code "white"}, o taco e
 * {@code "cue_stick"}; as tabelas (borda) aparecem com ids numericos nos
 * eventos {@code ball_linear_cushion}.
 */
public final class GroundTruth {

    public static final String BALL_A = "red";
    public static final String BALL_B = "white";
    public static final String CUE_STICK = "cue_stick";

    public static final String STICK_BALL = "stick_ball";
    public static final String BALL_BALL = "ball_ball";
    public static final String BALL_CUSHION = "ball_linear_cushion";
    public static final String ROLLING_STATIONARY = "rolling_stationary";

    /** Evento do simulador no instante {@code t}. */
    public static final class Event {
        public double t;
        public String type;
        public List<String> ids;

        public boolean involves(String id) {
            return ids != null && ids.contains(id);
        }

        @Override
        public String toString() {
            return String.format("%.3f %s %s", t, type, ids);
        }
    }

    /** Estado real de uma bola num frame: posicao e velocidade na mesa, em metros e m/s. */
    public static final class BallState {
        public double x;
        public double y;
        public double vx;
        public double vy;
        public double speed;
        public String state;

        public boolean stationary() {
            return "stationary".equals(state);
        }
    }

    /** Um frame: instante, estado das bolas, centro das bolas em pixels e pontas do taco em pixels. */
    public static final class Frame {
        public int index;
        public double t;
        public Map<String, BallState> balls;
        public Map<String, double[]> balls_px;
        public double[][] stick_px;

        public BallState ball(String id) {
            return balls.get(id);
        }

        /** Centro da bola em pixels (x, y) ou {@code null} se fora da imagem. */
        public double[] ballPx(String id) {
            return balls_px == null ? null : balls_px.get(id);
        }

        /** Ponta do taco em pixels, ou {@code null} se o taco nao esta visivel. */
        public double[] stickTipPx() {
            return stick_px == null ? null : stick_px[0];
        }

        public double[] stickButtPx() {
            return stick_px == null ? null : stick_px[1];
        }

        public boolean stickVisible() {
            return stick_px != null;
        }
    }

    /** Area de jogo entre as tabelas (w x l), largura da tabela e raio da bola, em metros. */
    public static final class Table {
        public double w;
        public double l;
        public double cushion_width;
        public double ball_radius;
    }

    private List<Event> events;
    private Table table;
    private List<Frame> frames;

    private GroundTruth() { }

    /** Le o {@code truth.json} de uma gravacao. */
    public static GroundTruth load(Path file) {
        try {
            GroundTruth g = new Gson().fromJson(Files.readString(file), GroundTruth.class);
            g.events = Collections.unmodifiableList(g.events);
            g.frames = Collections.unmodifiableList(g.frames);
            return g;
        } catch (IOException e) {
            throw new UncheckedIOException("nao consegui ler " + file, e);
        }
    }

    public List<Event> events() {
        return events;
    }

    public List<Event> events(String type) {
        return events.stream().filter(e -> type.equals(e.type)).toList();
    }

    public Table table() {
        return table;
    }

    public List<Frame> frames() {
        return frames;
    }

    public Frame frame(int i) {
        return frames.get(i);
    }

    /** Primeiro frame com {@code t >= time}. */
    public int frameAt(double time) {
        for (int i = 0; i < frames.size(); i++) {
            if (frames.get(i).t >= time) {
                return i;
            }
        }
        return frames.size() - 1;
    }
}
