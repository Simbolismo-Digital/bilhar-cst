package br.unicamp.abwm.bilhar.affordance;

import br.unicamp.abwm.bilhar.episode.Episode;
import br.unicamp.abwm.bilhar.perception.Perception;
import br.unicamp.cst.representation.idea.Habit;
import br.unicamp.cst.representation.idea.Idea;

/**
 * Affordance Move (F6): muda a posicao da Entity dona conforme a velocidade,
 * enquanto ela for maior que zero, e atualiza a velocidade. Habit que
 * pertence a Entity paciente, como define o artigo (secao 6.3): executa-la
 * e o que um agente faz ao intervir (o jogador no taco, a propria bola em
 * autointervencao).
 *
 * <p>Bola: desacelera com {@code slideDeceleration} enquanto desliza (logo
 * depois de uma colisao, ate a velocidade cair a {@code rollFraction} da que
 * tinha) e com {@code rollDeceleration} rolando; para quando chega a zero.
 * Taco: acelera com {@code stickAcceleration} no sentido da ponta, enquanto
 * o impulso externo durar ({@link #STATE} igual a {@code pushed}).
 *
 * <p>Argumento: Idea com o filho {@code dt} (segundos). Devolve a propria
 * Entity, alterada no lugar.
 */
public final class Move implements Habit {

    public static final String NAME = "Move";
    public static final String DT = "dt";
    /** Characteristic inferida: rest, slide, roll ou pushed. */
    public static final String STATE = "motion";
    /** Velocidade de referencia do deslizamento (a de logo apos a colisao). */
    public static final String REFERENCE = "reference";
    public static final String REST = "rest";
    public static final String SLIDE = "slide";
    public static final String ROLL = "roll";
    public static final String PUSHED = "pushed";

    private final Idea entity;
    private final Model model;

    public Move(Idea entity, Model model) {
        this.entity = entity;
        this.model = model;
    }

    @Override
    public Idea exec(Idea args) {
        double dt = (Double) args.get(DT).getValue();
        double vx = Episode.vx(entity);
        double vy = Episode.vy(entity);
        double speed = Math.hypot(vx, vy);
        String state = state(entity);
        boolean stick = Perception.STICK.equals(entity.get(Perception.COLOR).getValue());

        if (stick) {
            if (!PUSHED.equals(state)) {
                return entity;
            }
            double[] dir = stickDirection(entity);
            double next = speed + model.stickAcceleration() * dt;
            setVelocity(entity, next * dir[0], next * dir[1]);
            translate(entity, (speed + next) / 2 * dt * dir[0], (speed + next) / 2 * dt * dir[1]);
            return entity;
        }

        if (speed <= 0) {
            return entity;
        }
        double reference = entity.get(REFERENCE) == null ? speed : (Double) entity.get(REFERENCE).getValue();
        if (SLIDE.equals(state) && speed <= model.rollFraction() * reference) {
            state = ROLL;
            setState(entity, ROLL);
        }
        double a = SLIDE.equals(state) ? model.slideDeceleration() : model.rollDeceleration();
        double next = Math.max(0.0, speed - a * dt);
        double ux = vx / speed;
        double uy = vy / speed;
        translate(entity, (speed + next) / 2 * dt * ux, (speed + next) / 2 * dt * uy);
        setVelocity(entity, next * ux, next * uy);
        if (next == 0.0) {
            setState(entity, REST);
        }
        return entity;
    }

    public static String state(Idea entity) {
        Idea s = entity.get(STATE);
        return s == null ? REST : (String) s.getValue();
    }

    public static void setState(Idea entity, String state) {
        Idea s = entity.get(STATE);
        if (s == null) {
            entity.add(new Idea(STATE, state, 1));
        } else {
            s.setValue(state);
        }
    }

    static void setReference(Idea entity, double speed) {
        Idea r = entity.get(REFERENCE);
        if (r == null) {
            entity.add(new Idea(REFERENCE, speed, 1));
        } else {
            r.setValue(speed);
        }
    }

    public static void setVelocity(Idea entity, double vx, double vy) {
        Idea v = entity.get(Episode.VELOCITY);
        if (v == null) {
            v = new Idea(Episode.VELOCITY, "", 1);
            v.add(new Idea(Episode.VX, 0.0, 3));
            v.add(new Idea(Episode.VY, 0.0, 3));
            v.add(new Idea(Episode.SPEED, 0.0, 1));
            entity.add(v);
        }
        v.get(Episode.VX).setValue(vx);
        v.get(Episode.VY).setValue(vy);
        v.get(Episode.SPEED).setValue(Math.hypot(vx, vy));
    }

    /** Desloca a posicao e, se houver, a ponta e a caixa. */
    static void translate(Idea entity, double dx, double dy) {
        Idea p = entity.get(Perception.POSITION);
        p.get(Perception.X).setValue(Perception.x(entity) + dx);
        p.get(Perception.Y).setValue(Perception.y(entity) + dy);
        Idea tip = entity.get(Perception.TIP);
        if (tip != null) {
            tip.get(Perception.X).setValue((Double) tip.get(Perception.X).getValue() + dx);
            tip.get(Perception.Y).setValue((Double) tip.get(Perception.Y).getValue() + dy);
        }
        Idea box = entity.get(Perception.BOX);
        if (box != null) {
            for (String k : new String[] {"x0", "x1"}) {
                box.get(k).setValue((int) Math.round((Integer) box.get(k).getValue() + dx));
            }
            for (String k : new String[] {"y0", "y1"}) {
                box.get(k).setValue((int) Math.round((Integer) box.get(k).getValue() + dy));
            }
        }
    }

    /** Sentido em que o taco anda: do centro da parte visivel para a ponta. */
    static double[] stickDirection(Idea stick) {
        Idea tip = stick.get(Perception.TIP);
        double dx = (Double) tip.get(Perception.X).getValue() - Perception.x(stick);
        double dy = (Double) tip.get(Perception.Y).getValue() - Perception.y(stick);
        double n = Math.hypot(dx, dy);
        return n < 1e-9 ? new double[] {1, 0} : new double[] {dx / n, dy / n};
    }
}
