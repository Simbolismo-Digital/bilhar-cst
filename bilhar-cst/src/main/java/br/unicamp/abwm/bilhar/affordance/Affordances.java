package br.unicamp.abwm.bilhar.affordance;

import br.unicamp.abwm.bilhar.perception.Perception;
import br.unicamp.cst.representation.idea.Habit;
import br.unicamp.cst.representation.idea.Idea;

/**
 * Pendura numa Entity as affordances dela (F6): os Habits {@link Move} e
 * {@link Collide}, cada um como uma Idea de categoria "Action" com o Habit
 * por valor (tipo 17, escopo 2), como na secao 6.3 do artigo, em que a
 * affordance pertence a Entity que a sofre. Cada Idea de Habit leva como
 * filhos (Properties) os parametros do {@link Model} que ele usa para
 * aquela Entity, os que ja foram estimados.
 *
 * <p>Quem tem o que: as bolas andam e sao atingidas ({@code Move} e
 * {@code Collide}); o taco so anda, empurrado pelo jogador ({@code Move});
 * a borda nao anda e so e atingida ({@code Collide}).
 */
public final class Affordances {

    public static final String CATEGORY = "Action";

    private Affordances() {
    }

    /** A Entity da cor tem a affordance Move? */
    public static boolean moves(String color) {
        return Perception.RED.equals(color) || Perception.WHITE.equals(color) || Perception.STICK.equals(color);
    }

    /** A Entity da cor tem a affordance Collide? */
    public static boolean collides(String color) {
        return Perception.RED.equals(color) || Perception.WHITE.equals(color) || Perception.BORDER.equals(color);
    }

    /** Acrescenta a Entity (alterada no lugar) as affordances que ela tem e a devolve. */
    public static Idea attach(Idea entity, Model model) {
        String color = color(entity);
        if (moves(color)) {
            attachMove(entity, model);
        }
        if (collides(color)) {
            attachCollide(entity, model, null);
        }
        return entity;
    }

    /** Acrescenta Move a Entity e devolve a Idea do Habit. */
    public static Idea attachMove(Idea entity, Model model) {
        Idea move = move(entity, model);
        entity.add(move);
        return move;
    }

    /** Idea do Habit Move da Entity, com os parametros que ele usa para ela, sem pendurar. */
    public static Idea move(Idea entity, Model model) {
        Idea move = habitIdea(Move.NAME, new Move(entity, model));
        if (Perception.STICK.equals(color(entity))) {
            parameter(move, "stickAcceleration", model.stickAcceleration());
        } else {
            parameter(move, "slideDeceleration", model.slideDeceleration());
            parameter(move, "rollDeceleration", model.rollDeceleration());
            parameter(move, "rollFraction", model.rollFraction());
        }
        return move;
    }

    /**
     * Acrescenta Collide, com os parametros que ele usa para a Entity, e
     * devolve a Idea do Habit. Se {@code agent} nao for nulo (o Collide agiu),
     * leva tambem o Link {@code agent} para quem encostou.
     */
    public static Idea attachCollide(Idea entity, Model model, Idea agent) {
        Idea collide = collide(entity, model, agent);
        entity.add(collide);
        return collide;
    }

    /** Idea do Habit Collide da Entity (com o Link para o agente, se houver), sem pendurar. */
    public static Idea collide(Idea entity, Model model, Idea agent) {
        Idea collide = habitIdea(Collide.NAME, new Collide(entity, model));
        if (Perception.BORDER.equals(color(entity))) {
            parameter(collide, "restitutionNormal", model.restitutionNormal());
            parameter(collide, "restitutionTangent", model.restitutionTangent());
            parameter(collide, "cushionInset", model.cushionInset());
        } else {
            boolean byStick = agent != null && Perception.STICK.equals(color(agent));
            if (agent == null || byStick) {
                parameter(collide, "stickGain", model.stickGain());
            }
            if (agent == null || !byStick) {
                parameter(collide, "ballGain", model.ballGain());
            }
        }
        if (agent != null) {
            collide.add(new Idea(Collide.AGENT, agent, 2));
        }
        return collide;
    }

    /** Idea de categoria Action com o Habit por valor (o construtor do CST da tipo 17). */
    static Idea habitIdea(String name, Habit habit) {
        return new Idea(name, habit, CATEGORY, 1.0);
    }

    private static String color(Idea entity) {
        return (String) entity.get(Perception.COLOR).getValue();
    }

    /** Parametro como filho do Habit; um parametro ainda nao estimado (NaN) fica de fora. */
    private static void parameter(Idea habit, String name, double value) {
        if (!Double.isNaN(value)) {
            habit.add(new Idea(name, value, 1));
        }
    }
}
