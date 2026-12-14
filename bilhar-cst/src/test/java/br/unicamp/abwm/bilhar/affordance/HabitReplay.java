package br.unicamp.abwm.bilhar.affordance;

import br.unicamp.abwm.bilhar.episode.Episode;
import br.unicamp.abwm.bilhar.perception.Perception;
import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.cst.representation.idea.Idea;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Auxiliar do teste da F6, nao produto: aplica os Habits Move e Collide
 * passo a passo a partir da Situation inicial, que e o que o criterio de
 * pronto da fase pede ("aplicar os Habits a partir da situacao inicial
 * reproduz, frame a frame, as posicoes"). Copia as Entities, pendura nelas
 * as affordances ({@link Affordances#attach}) e, a cada passo, executa os
 * Moves, ve quem encostou em quem e executa o Collide do paciente. As
 * posicoes de cada passo ficam numa Situation, montada com
 * {@link Episode#append}, para o teste comparar com a verdade de campo.
 *
 * <p>Contatos: ponta do taco a menos de um raio do centro de uma bola; duas
 * bolas a menos de dois raios e se aproximando; centro de bola alem da linha
 * de contato da borda (contorno interno menos {@code cushionInset} menos o
 * raio). O raio vem da Characteristic {@code size}. O impulso externo no taco
 * (o jogador, fora da imagem) comeca no instante dado.
 */
final class HabitReplay {

    private final Model model;
    private final double interventionTime;
    private final Map<String, Idea> entities = new LinkedHashMap<>();
    private final Idea episode = Episode.create();
    private final List<Idea> contacts = new ArrayList<>();
    private double time;
    private int index;
    private boolean pushed;

    /**
     * @param initial          Situation inicial (as Entities sao clonadas)
     * @param model            parametros dos Habits
     * @param interventionTime instante em que o impulso externo no taco comeca
     */
    HabitReplay(Idea initial, Model model, double interventionTime) {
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

    Idea episode() {
        return episode;
    }

    /** Um {@code contact} (t, index, agent, patient) por colisao, na ordem. */
    List<Idea> contacts() {
        return contacts;
    }

    Idea entity(String color) {
        for (Idea e : entities.values()) {
            if (color.equals(e.get(Perception.COLOR).getValue())) {
                return e;
            }
        }
        return null;
    }

    /** Avanca {@code steps} passos de {@code dt} segundos. */
    void run(int steps, double dt) {
        for (int i = 0; i < steps; i++) {
            step(dt);
        }
    }

    void step(double dt) {
        time += dt;
        index++;
        Idea stick = entity(Perception.STICK);
        if (!pushed && stick != null && time >= interventionTime - 1e-9) {
            pushed = true;
            Move.setState(stick, Move.PUSHED);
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
            Idea tip = stick.get(Perception.TIP);
            double tx = (Double) tip.get(Perception.X).getValue();
            double ty = (Double) tip.get(Perception.Y).getValue();
            for (Idea ball : balls) {
                if (Math.hypot(tx - Perception.x(ball), ty - Perception.y(ball)) <= radius(ball)) {
                    collide(ball, stick, null);
                    return;
                }
            }
        }
        if (red != null && white != null) {
            double d = Math.hypot(Perception.x(red) - Perception.x(white), Perception.y(red) - Perception.y(white));
            if (d <= radius(red) + radius(white)) {
                Idea agent = Episode.speed(red) >= Episode.speed(white) ? red : white;
                Idea patient = agent == red ? white : red;
                if (Episode.speed(agent) > 0 && approaching(agent, patient)) {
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

    private boolean approaching(Idea agent, Idea patient) {
        double dx = Perception.x(patient) - Perception.x(agent);
        double dy = Perception.y(patient) - Perception.y(agent);
        return dx * (Episode.vx(agent) - Episode.vx(patient)) + dy * (Episode.vy(agent) - Episode.vy(patient)) > 0;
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
