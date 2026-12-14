package br.unicamp.abwm.bilhar.affordance;

import br.unicamp.abwm.bilhar.episode.Episode;
import br.unicamp.abwm.bilhar.perception.Perception;
import br.unicamp.cst.representation.idea.Habit;
import br.unicamp.cst.representation.idea.Idea;

/**
 * Affordance Collide (F6): Habit que pertence a Entity paciente e e
 * executado pelo agente que encosta nela.
 *
 * <p>Paciente bola atingida pelo taco: recebe a velocidade do taco vezes
 * {@code stickGain}, no sentido em que o taco anda, e o taco deixa de agir
 * ({@code gone}). Paciente bola atingida por outra bola: recebe a componente
 * da velocidade do agente na linha dos centros, vezes {@code ballGain}, sem
 * giro; o agente fica com a componente de lado e com o giro que tinha, que o
 * atrito converte em movimento depois (Adicional: num choque de frente sem
 * giro, o agente para, como na tacada "stun" e no episodio 4 do artigo; com
 * giro para a frente, segue; para tras, volta). O taco da a bola um giro de
 * {@code stickSpin} vezes a velocidade. Paciente borda: a
 * velocidade do agente e refletida, a componente normal com
 * {@code restitutionNormal} e a tangencial com {@code restitutionTangent},
 * e o agente sai rolando; a borda nao muda.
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
            // sai da borda rolando, com o giro do rolamento
            Move.setSpin(agent, horizontal ? vt : vn, horizontal ? vn : vt);
            Move.setState(agent, Move.ROLL);
            return patient;
        }

        if (Perception.STICK.equals(agentColor)) {
            // o taco empurra a bola no sentido em que anda e deixa de agir
            double[] dir = Move.stickDirection(agent);
            double speed = model.stickGain() * aspeed;
            Move.setVelocity(patient, speed * dir[0], speed * dir[1]);
            // o efeito da tacada: o giro e stickSpin vezes a velocidade (sem estimativa, nenhum)
            double k = Double.isNaN(model.stickSpin()) ? 0.0 : model.stickSpin();
            Move.setSpin(patient, k * speed * dir[0], k * speed * dir[1]);
            Move.setState(patient, Move.SLIDE);
            Move.setVelocity(agent, 0, 0);
            Move.setState(agent, GONE);
            return patient;
        }
        // Choque entre bolas: a paciente recebe a componente da velocidade do agente na linha dos
        // centros (vezes o ganho); o agente fica com a componente de lado e com uma fracao da frontal.
        double dx = Perception.x(patient) - Perception.x(agent);
        double dy = Perception.y(patient) - Perception.y(agent);
        double len = Math.hypot(dx, dy);
        double nx = len < 1e-9 ? avx / aspeed : dx / len;
        double ny = len < 1e-9 ? avy / aspeed : dy / len;
        double vn = avx * nx + avy * ny;
        double tx = avx - vn * nx;
        double ty = avy - vn * ny;
        double speed = model.ballGain() * vn;
        Move.setVelocity(patient, speed * nx, speed * ny);
        // a paciente sai sem giro, deslizando
        Move.setSpin(patient, 0, 0);
        Move.setState(patient, Move.SLIDE);
        // o agente fica com a componente de lado e com o giro que tinha; o atrito converte o giro
        // em movimento depois (Adicional: segue com giro para a frente, volta com giro para tras,
        // para se chega sem giro, como na tacada "stun" e no episodio 4 do artigo)
        double[] w = Move.spin(agent);
        if (w == null) {
            w = Move.SLIDE.equals(Move.state(agent)) ? new double[] {0, 0} : new double[] {avx, avy};
        }
        Move.setVelocity(agent, tx, ty);
        Move.setSpin(agent, w[0], w[1]);
        boolean still = Math.hypot(tx, ty) == 0 && Math.hypot(w[0], w[1]) == 0;
        Move.setState(agent, still ? Move.REST : Move.SLIDE);
        return patient;
    }
}
