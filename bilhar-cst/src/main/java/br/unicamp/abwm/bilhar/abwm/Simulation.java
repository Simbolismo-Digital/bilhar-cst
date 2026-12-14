package br.unicamp.abwm.bilhar.abwm;

import br.unicamp.abwm.bilhar.affordance.Affordances;
import br.unicamp.abwm.bilhar.affordance.Collide;
import br.unicamp.abwm.bilhar.affordance.Model;
import br.unicamp.abwm.bilhar.affordance.Move;
import br.unicamp.abwm.bilhar.episode.Episode;
import br.unicamp.abwm.bilhar.perception.Perception;
import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.cst.representation.idea.Idea;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Simulacao (F8, o "rodar o modelo para frente" do ABWM): aplica os Habits
 * Move e Collide passo a passo a partir de uma Situation inicial. Copia as
 * Entities, pendura nelas as affordances ({@link Affordances#attach}) e, a
 * cada passo, executa os Moves, ve quem encostou em quem e executa o Collide
 * do paciente. As posicoes de cada passo ficam numa Situation, montada com
 * {@link Episode#append}: o resultado e um Observational Episode imaginado,
 * com a mesma forma do percebido. Na F6 esta mesma classe era o auxiliar do
 * teste do criterio de pronto.
 *
 * <p>Contatos: ponta do taco a menos de um raio do centro de uma bola; duas
 * bolas a menos de dois raios e se aproximando; centro de bola alem da linha
 * de contato da borda (contorno interno menos {@code cushionInset} menos o
 * raio). O raio vem da Characteristic {@code size}. O impulso externo no taco
 * (o jogador, fora da imagem) comeca no instante dado.
 */
public final class Simulation {

    private final Model model;
    private final double interventionTime;
    private final Map<String, Idea> entities = new LinkedHashMap<>();
    private final Idea episode = Episode.create();
    private final List<Idea> contacts = new ArrayList<>();
    private double time;
    private int index;
    private boolean pushed;
    /** Posicao (a ponta, no taco) de cada Entity no comeco do passo. */
    private final Map<String, double[]> before = new LinkedHashMap<>();

    /**
     * @param initial          Situation inicial (as Entities sao clonadas)
     * @param model            parametros dos Habits
     * @param interventionTime instante em que o impulso externo no taco comeca
     */
    public Simulation(Idea initial, Model model, double interventionTime) {
        this.model = model;
        this.interventionTime = interventionTime;
        this.time = Episode.time(initial);
        this.index = Episode.index(initial);
        for (Idea e : Episode.entities(initial)) {
            Idea copy = e.clone();
            Move.setVelocity(copy, 0, 0);
            Move.setState(copy, Move.REST);
            Affordances.attach(copy, model);
            entities.put(copy.getName(), copy);
        }
        record();
    }

    public Idea episode() {
        return episode;
    }

    /** Um {@code contact} (t, index, agent, patient) por colisao, na ordem. */
    public List<Idea> contacts() {
        return contacts;
    }

    public Idea entity(String color) {
        for (Idea e : entities.values()) {
            if (color.equals(e.get(Perception.COLOR).getValue())) {
                return e;
            }
        }
        return null;
    }

    /**
     * Avanca de {@code dt} em {@code dt} ate tudo parar depois da intervencao
     * (o taco ja empurrado e sumido ou parado, as bolas paradas) e mais
     * {@code tail} passos, ou ate {@code maxSteps}. Devolve os passos dados.
     */
    public int runUntilRest(double dt, int tail, int maxSteps) {
        int steps = 0;
        int quiet = 0;
        while (steps < maxSteps && quiet < tail) {
            step(dt);
            steps++;
            quiet = pushed && resting() ? quiet + 1 : 0;
        }
        return steps;
    }

    /** Nenhuma Entity se mexe (velocidade zero em todas). */
    public boolean resting() {
        for (Idea e : entities.values()) {
            if (e.get(Episode.VELOCITY) != null && Episode.speed(e) > 0) {
                return false;
            }
            if (Move.PUSHED.equals(Move.state(e))) {
                return false;
            }
        }
        return true;
    }

    /** Avanca {@code steps} passos de {@code dt} segundos. */
    public void run(int steps, double dt) {
        for (int i = 0; i < steps; i++) {
            step(dt);
        }
    }

    public void step(double dt) {
        time += dt;
        index++;
        Idea stick = entity(Perception.STICK);
        if (!pushed && stick != null && time >= interventionTime - 1e-9) {
            pushed = true;
            Move.setState(stick, Move.PUSHED);
        }
        // posicoes antes do passo: o contato e testado ao longo do passo, nao so no fim
        // (a 17 px por passo a ponta do taco pula por cima de uma bola de 8 px de raio)
        before.clear();
        for (Idea e : entities.values()) {
            before.put(e.getName(), point(e));
        }
        Idea args = new Idea("args", "");
        args.add(new Idea(Move.DT, dt, 1));
        for (Idea e : entities.values()) {
            Idea move = e.get(Move.NAME);
            if (move != null) {
                move.exec(args);
            }
        }
        detectContacts();
        record();
    }

    private void detectContacts() {
        Idea stick = entity(Perception.STICK);
        Idea red = entity(Perception.RED);
        Idea white = entity(Perception.WHITE);
        Idea border = entity(Perception.BORDER);
        List<Idea> balls = new ArrayList<>();
        for (Idea e : entities.values()) {
            String c = (String) e.get(Perception.COLOR).getValue();
            if (Perception.RED.equals(c) || Perception.WHITE.equals(c)) {
                balls.add(e);
            }
        }
        if (stick != null && Move.PUSHED.equals(Move.state(stick))) {
            double[] t0 = before.getOrDefault(stick.getName(), point(stick));
            double[] t1 = point(stick);
            for (Idea ball : balls) {
                // a ponta passou a menos de um raio do centro da bola em algum ponto do passo
                if (segmentDistance(t0, t1, point(ball)) <= radius(ball)) {
                    collide(ball, stick, null);
                    return;
                }
            }
        }
        if (red != null && white != null) {
            // instante do passo em que as bolas se tocam: o movimento relativo entra no circulo
            // de raio r1 + r2; as duas voltam para as posicoes daquele instante antes do Collide,
            // para a direcao do impacto ser a do toque e nao a de bolas ja sobrepostas
            double[] r0 = before.getOrDefault(red.getName(), point(red));
            double[] w0 = before.getOrDefault(white.getName(), point(white));
            double[] r1 = point(red);
            double[] w1 = point(white);
            double u = firstTouch(new double[] {w0[0] - r0[0], w0[1] - r0[1]},
                new double[] {(w1[0] - r1[0]) - (w0[0] - r0[0]), (w1[1] - r1[1]) - (w0[1] - r0[1])},
                radius(red) + radius(white));
            if (u >= 0) {
                moveTo(red, r0[0] + u * (r1[0] - r0[0]), r0[1] + u * (r1[1] - r0[1]));
                moveTo(white, w0[0] + u * (w1[0] - w0[0]), w0[1] + u * (w1[1] - w0[1]));
                Idea agent = Episode.speed(red) >= Episode.speed(white) ? red : white;
                Idea patient = agent == red ? white : red;
                if (Episode.speed(agent) > 0) {
                    collide(patient, agent, null);
                }
            }
        }
        if (border != null) {
            Idea inner = border.get(Perception.INNER);
            for (Idea ball : balls) {
                if (Episode.speed(ball) <= 0) {
                    continue;
                }
                double r = radius(ball) + model.cushionInset();
                double x = Perception.x(ball);
                double y = Perception.y(ball);
                String side = null;
                if (y >= (Integer) inner.get("y1").getValue() - r && Episode.vy(ball) > 0) {
                    side = "y1";
                } else if (y <= (Integer) inner.get("y0").getValue() + r && Episode.vy(ball) < 0) {
                    side = "y0";
                } else if (x >= (Integer) inner.get("x1").getValue() - r && Episode.vx(ball) > 0) {
                    side = "x1";
                } else if (x <= (Integer) inner.get("x0").getValue() + r && Episode.vx(ball) < 0) {
                    side = "x0";
                }
                if (side != null) {
                    collide(border, ball, side);
                }
            }
        }
    }

    private void collide(Idea patient, Idea agent, String side) {
        Idea args = new Idea("args", "");
        // o agente entra como um Link (tipo 2) cujo valor e a Entity agente
        args.add(new Idea(Collide.AGENT, agent, 2));
        if (side != null) {
            args.add(new Idea(Collide.SIDE, side, 1));
        }
        patient.get(Collide.NAME).exec(args);
        Idea contact = new Idea("contact", "", 1);
        contact.add(new Idea("t", time, 1));
        contact.add(new Idea("index", index, 1));
        contact.add(new Idea(Collide.AGENT, agent.get(Perception.COLOR).getValue(), 1));
        contact.add(new Idea("patient", patient.get(Perception.COLOR).getValue(), 1));
        contacts.add(contact);
        if (Collide.GONE.equals(Move.state(agent))) {
            entities.remove(agent.getName());
        }
    }

    /**
     * Primeiro {@code u} em [0, 1] em que |a + u b| cai a {@code r} ou menos,
     * entrando (as bolas se aproximam); -1 se nao ha. {@code a} e a posicao
     * relativa no comeco do passo e {@code b}, quanto ela muda no passo.
     */
    static double firstTouch(double[] a, double[] b, double r) {
        double bb = b[0] * b[0] + b[1] * b[1];
        double ab = a[0] * b[0] + a[1] * b[1];
        double aa = a[0] * a[0] + a[1] * a[1];
        if (aa <= r * r) {
            return ab < 0 ? 0 : -1;
        }
        if (bb < 1e-12) {
            return -1;
        }
        double disc = ab * ab - bb * (aa - r * r);
        if (disc < 0) {
            return -1;
        }
        double u = (-ab - Math.sqrt(disc)) / bb;
        return u >= 0 && u <= 1 ? u : -1;
    }

    /** Poe o centro da bola em (x, y). */
    static void moveTo(Idea ball, double x, double y) {
        Idea p = ball.get(Perception.POSITION);
        p.get(Perception.X).setValue(x);
        p.get(Perception.Y).setValue(y);
    }

    /** Posicao da Entity: a ponta, no taco; o centro, nas outras. */
    static double[] point(Idea e) {
        Idea tip = e.get(Perception.TIP);
        return tip != null
            ? new double[] {(Double) tip.get(Perception.X).getValue(), (Double) tip.get(Perception.Y).getValue()}
            : new double[] {Perception.x(e), Perception.y(e)};
    }

    /** Distancia do ponto {@code p} ao segmento de {@code a} a {@code b}. */
    static double segmentDistance(double[] a, double[] b, double[] p) {
        double dx = b[0] - a[0];
        double dy = b[1] - a[1];
        double len2 = dx * dx + dy * dy;
        double u = len2 < 1e-12 ? 0 : Math.max(0, Math.min(1, ((p[0] - a[0]) * dx + (p[1] - a[1]) * dy) / len2));
        return Math.hypot(a[0] + u * dx - p[0], a[1] + u * dy - p[1]);
    }

    static double radius(Idea ball) {
        return Math.sqrt((Integer) ball.get(Perception.SIZE).getValue() / Math.PI);
    }

    private void record() {
        Idea frame = new Idea(Perception.ENTITIES, "", 0);
        frame.add(new Idea(CameraSensorCodelet.INDEX, index, 1));
        frame.add(new Idea(CameraSensorCodelet.TIME, time, 1));
        for (Idea e : entities.values()) {
            Idea copy = e.clone();
            // os Habits e o estado de trabalho nao entram na Situation registrada
            copy.getL().removeIf(c -> Move.NAME.equals(c.getName()) || Collide.NAME.equals(c.getName())
                || Move.STATE.equals(c.getName()) || Move.REFERENCE.equals(c.getName()) || Episode.VELOCITY.equals(c.getName()));
            frame.add(copy);
        }
        Episode.append(episode, frame);
    }
}
