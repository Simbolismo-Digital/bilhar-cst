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
 * <p>Bola: tem velocidade e giro ({@link #SPIN}, a velocidade de rolamento
 * que o giro daria). Enquanto os dois diferem, desliza: o atrito muda a
 * velocidade em {@code slideDeceleration} por segundo, na direcao da
 * diferenca, e o giro em {@code spinConversion} vezes isso, no sentido oposto,
 * ate se igualarem; dai rola, freando {@code rollDeceleration}, e para em
 * zero. Sem giro, passa a rolar com {@code rollFraction} da velocidade
 * inicial; com giro para tras, freia mais e pode voltar; com giro para a
 * frente, ganha velocidade; com velocidade e giro em direcoes diferentes, faz
 * curva (Adicional).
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
    /**
     * Characteristic de trabalho: o giro da bola, como a velocidade de
     * rolamento que ele daria ({@code wx}, {@code wy}, px/s).
     */
    public static final String SPIN = "spin";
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

        // Bola: velocidade V e giro W (a velocidade de rolamento que o giro daria). Deslizando
        // (V diferente de W), o atrito tira a dt de V na direcao de V - W e poe c a dt em W, ate os
        // dois se igualarem; dai rola, freando rollDeceleration (Adicional).
        double[] w = spin(entity);
        if (w == null) {
            // sem giro conhecido: deslizando, nenhum; rolando, o do rolamento
            w = SLIDE.equals(state) ? new double[] {0, 0} : new double[] {vx, vy};
        }
        double ux = vx - w[0];
        double uy = vy - w[1];
        double u = Math.hypot(ux, uy);
        if (speed <= 0 && u <= SPIN_EPSILON) {
            return entity;
        }
        double t = 0;
        if (u > SPIN_EPSILON) {
            double a = model.slideDeceleration();
            double c = model.spinConversion();
            // a diferenca entre velocidade e giro cai (1 + c) a por segundo
            t = Math.min(dt, u / ((1 + c) * a));
            double nvx = vx - a * t * ux / u;
            double nvy = vy - a * t * uy / u;
            translate(entity, (vx + nvx) / 2 * t, (vy + nvy) / 2 * t);
            w[0] += c * a * t * ux / u;
            w[1] += c * a * t * uy / u;
            vx = nvx;
            vy = nvy;
            if (t < dt) {
                // passou a rolar no meio do passo: dai em diante giro e velocidade andam juntos
                w[0] = vx;
                w[1] = vy;
            }
        }
        double rest = dt - t;
        if (rest > 0) {
            double sp = Math.hypot(vx, vy);
            double next = Math.max(0.0, sp - model.rollDeceleration() * rest);
            if (sp > 0) {
                translate(entity, (sp + next) / 2 * rest * vx / sp, (sp + next) / 2 * rest * vy / sp);
                vx = next * vx / sp;
                vy = next * vy / sp;
            }
            w[0] = vx;
            w[1] = vy;
        }
        setVelocity(entity, vx, vy);
        setSpin(entity, w[0], w[1]);
        boolean sliding = Math.hypot(vx - w[0], vy - w[1]) > SPIN_EPSILON;
        setState(entity, sliding ? SLIDE : Math.hypot(vx, vy) > 0 ? ROLL : REST);
        return entity;
    }

    /** Diferenca (px/s) entre velocidade e giro abaixo da qual a bola rola. */
    static final double SPIN_EPSILON = 0.5;

    /** O giro da bola (px/s), ou nulo se ela ainda nao tem. */
    public static double[] spin(Idea entity) {
        Idea s = entity.get(SPIN);
        return s == null ? null : new double[] {(Double) s.get("wx").getValue(), (Double) s.get("wy").getValue()};
    }

    public static void setSpin(Idea entity, double wx, double wy) {
        Idea s = entity.get(SPIN);
        if (s == null) {
            s = new Idea(SPIN, "", 1);
            s.add(new Idea("wx", 0.0, 3));
            s.add(new Idea("wy", 0.0, 3));
            entity.add(s);
        }
        s.get("wx").setValue(wx);
        s.get("wy").setValue(wy);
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
