package br.unicamp.abwm.bilhar.affordance;

import br.unicamp.abwm.bilhar.episode.Episode;
import br.unicamp.abwm.bilhar.perception.Perception;
import br.unicamp.cst.representation.idea.Habit;
import br.unicamp.cst.representation.idea.Idea;

/**
 * Affordance Collide (F6): Habit que pertence a Entity paciente e e
 * executado pelo agente que encosta nela.
 *
 * <p>Paciente bola: recebe a velocidade do agente (vezes o ganho estimado,
 * {@code stickGain} ou {@code ballGain}) na direcao do agente para ela, e o
 * agente para, como na tacada "stun" da gravacao e na descricao do artigo.
 * Um taco que bate deixa de agir ({@code gone}). Paciente borda: a
 * velocidade do agente e refletida, a componente normal com
 * {@code restitutionNormal} e a tangencial com {@code restitutionTangent};
 * a borda nao muda.
 *
 * <p>Argumento: Idea com o filho {@code agent}, um Link (tipo 2) cujo valor e
 * a Entity agente, e, para a borda, {@code side} (x0, x1, y0 ou y1: qual
 * contorno interno foi tocado).
 * Devolve a Entity paciente.
 */
public final class Collide implements Habit {

    public static final String NAME = "Collide";
    public static final String AGENT = "agent";
    public static final String SIDE = "side";
    public static final String GONE = "gone";

    private final Idea patient;
    private final Model model;

    public Collide(Idea patient, Model model) {
        this.patient = patient;
        this.model = model;
    }

    @Override
    public Idea exec(Idea args) {
        // o agente chega como um Link (tipo 2) cujo valor e a Entity agente
        Idea agent = (Idea) args.get(AGENT).getValue();
        String patientColor = (String) patient.get(Perception.COLOR).getValue();
        String agentColor = (String) agent.get(Perception.COLOR).getValue();
        double avx = Episode.vx(agent);
        double avy = Episode.vy(agent);
        double aspeed = Math.hypot(avx, avy);

        if (Perception.BORDER.equals(patientColor)) {
            String side = (String) args.get(SIDE).getValue();
            boolean horizontal = side.startsWith("y");
            double vn = horizontal ? avy : avx;
            double vt = horizontal ? avx : avy;
            vn = -vn * model.restitutionNormal();
            vt = vt * model.restitutionTangent();
            Move.setVelocity(agent, horizontal ? vt : vn, horizontal ? vn : vt);
            Move.setState(agent, Move.ROLL);
            return patient;
        }

        double gain = Perception.STICK.equals(agentColor) ? model.stickGain() : model.ballGain();
        double[] dir;
        if (Perception.STICK.equals(agentColor)) {
            dir = Move.stickDirection(agent);
        } else {
            double dx = Perception.x(patient) - Perception.x(agent);
            double dy = Perception.y(patient) - Perception.y(agent);
            double n = Math.hypot(dx, dy);
            dir = n < 1e-9 ? new double[] {avx / aspeed, avy / aspeed} : new double[] {dx / n, dy / n};
        }
        double speed = gain * aspeed;
        Move.setVelocity(patient, speed * dir[0], speed * dir[1]);
        Move.setState(patient, Move.SLIDE);
        Move.setReference(patient, speed);
        Move.setVelocity(agent, 0, 0);
        Move.setState(agent, Perception.STICK.equals(agentColor) ? GONE : Move.REST);
        return patient;
    }
}
