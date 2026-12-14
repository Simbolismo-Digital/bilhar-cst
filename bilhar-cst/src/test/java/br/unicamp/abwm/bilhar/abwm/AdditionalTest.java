package br.unicamp.abwm.bilhar.abwm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.unicamp.abwm.bilhar.affordance.Collide;
import br.unicamp.abwm.bilhar.affordance.Model;
import br.unicamp.abwm.bilhar.affordance.Move;
import br.unicamp.abwm.bilhar.causal.CausalEpisodes;
import br.unicamp.abwm.bilhar.episode.Episode;
import br.unicamp.abwm.bilhar.perception.Perception;
import br.unicamp.cst.representation.idea.Idea;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Adicional. A bola tem velocidade e giro; o taco da um giro proporcional ao
 * efeito da tacada, o choque entre bolas reparte a velocidade pela linha dos
 * centros e o agente fica com o giro, que o atrito converte em movimento
 * depois. O giro que o taco deu e estimado do que A fez depois de bater em B,
 * e a experiencia ajusta a constante giro/efeito.
 */
class AdditionalTest {

    static final Path RECORDINGS = Path.of("src/test/resources/recordings");

    @Test
    void oGiroDoTacoSaiDoQueAFazDepoisDoChoque() {
        Model padrao = Model.estimate(PredictionTest.observedEpisode(Shot.load(1, RECORDINGS.resolve("padrao"))));
        Model seguir = Model.estimate(PredictionTest.observedEpisode(Shot.load(2, RECORDINGS.resolve("seguir"))));
        System.out.println("padrao (efeito -0,3): " + padrao);
        System.out.println("seguir (efeito +0,4): " + seguir);
        assertTrue(padrao.stickSpin() < 0, "efeito para baixo: giro para tras: " + padrao.stickSpin());
        assertTrue(seguir.stickSpin() > 0, "efeito para cima: giro para a frente: " + seguir.stickSpin());
    }

    @Test
    void aExperienciaPreveAOSeguirComOEfeitoDaJogada() {
        Shot padrao = Shot.load(1, RECORDINGS.resolve("padrao"));
        Shot seguir = Shot.load(2, RECORDINGS.resolve("seguir"));
        Experience experience = new Experience();
        for (Shot shot : List.of(padrao, seguir)) {
            Idea episode = PredictionTest.observedEpisode(shot);
            experience.add(shot.dir(), Model.estimate(episode), shot.spin(), Episode.situations(episode));
        }
        System.out.println("pares: " + experience.spinPairs() + ", giro por efeito " + experience.perEffect());
        assertTrue(experience.perEffect() > 0, "mais efeito para cima, mais giro para a frente");
        assertEquals(0.0, experience.stickSpinFor(0.0), 1e-9, "sem efeito, sem giro");

        // previsao da jogada com efeito: A bate em B e segue (um Move de A depois do Collide de B)
        List<Idea> observed = Episode.situations(PredictionTest.observedEpisode(seguir));
        Prediction p = Prediction.of(observed.get(0), experience.modelFor(seguir.spin()), seguir.intervention(padrao.speed()), 30, 10);
        Comparison c = Comparison.of(p.situations(), p.chain(), observed, CausalEpisodes.segment(observed, Model.contacts(observed)));
        c.summary().forEach(l -> System.out.println("seguir: " + l));
        boolean followsAfterHit = false;
        boolean hitB = false;
        for (CausalEpisodes.Step st : p.chain()) {
            if (Collide.NAME.equals(st.affordance()) && Perception.WHITE.equals(st.patient())) {
                hitB = true;
            } else if (hitB && Move.NAME.equals(st.affordance()) && Perception.RED.equals(st.patient())) {
                followsAfterHit = true;
            }
        }
        assertTrue(followsAfterHit, "a previsao tem A seguindo depois de bater em B");
        assertEquals(c.predicted(), c.matched(), "cada Causal Episode previsto acontece");
    }

    @Test
    void aExperienciaSemEfeitoUsaAMediaENaoContaDuasVezes() {
        Experience e = new Experience();
        e.add(Path.of("a"), model(-0.2), 0.0);
        e.add(Path.of("b"), model(-0.4), 0.05);
        assertEquals(-0.3, e.stickSpinFor(0.5), 1e-9, "sem efeito nos pares: a media dos giros");
        e.add(Path.of("c"), model(1.0), 0.5);
        assertEquals(2.0, e.perEffect(), 1e-9, "so os pares com efeito entram no ajuste pela origem");
        assertEquals(-0.6, e.modelFor(-0.3).stickSpin(), 1e-9);
        assertTrue(!e.add(Path.of("a"), model(0.9), 0.4), "a mesma jogada nao conta duas vezes");
    }

    private static Model model(double stickSpin) {
        return new Model(500, 60, 0.7, 0.9, 1.3, 700, 0.6, 0.7, 15, stickSpin);
    }

    @Test
    void oGiroParaTrasFazOAgenteVoltarDepoisDoChoque() {
        Model m = model(0.0);
        Idea a = entity("e1", Perception.RED, 100, 100);
        Idea b = entity("e2", Perception.WHITE, 116, 100);
        Move.setVelocity(a, 300, 0);
        Move.setSpin(a, -200, 0);
        Move.setState(a, Move.SLIDE);
        Idea args = new Idea("args", "");
        args.add(new Idea(Collide.AGENT, a, 2));
        new Collide(b, m).exec(args);
        assertEquals(0.0, Episode.speed(a), 1e-9, "de frente, A passa a velocidade toda a B");
        Idea dt = new Idea("args", "");
        dt.add(new Idea(Move.DT, 0.1, 1));
        // deslizando: o atrito poe -500 por segundo na velocidade e tira c = 0,7 / 0,3 disso do giro
        new Move(a, m).exec(dt);
        assertEquals(-50.0, Episode.vx(a), 1e-9);
        assertEquals(-200 + 0.7 / 0.3 * 50, Move.spin(a)[0], 1e-9);
        assertEquals(Move.SLIDE, Move.state(a));
        // em 0,02 s os dois se igualam em -60 = -200 / (1 + c); dai rola, freando 60 por segundo
        new Move(a, m).exec(dt);
        assertEquals(-60 + 60 * 0.08, Episode.vx(a), 1e-9);
        assertEquals(Move.ROLL, Move.state(a));
        assertTrue(Perception.x(a) < 100, "A voltou");
    }

    @Test
    void numChoqueObliquoOAgenteFicaComALateralEAPacienteComAFrontal() {
        Idea agent = entity("e1", Perception.RED, 100, 100);
        Idea patient = entity("e2", Perception.WHITE, 110, 110);
        Move.setVelocity(agent, 300, 0);
        Move.setState(agent, Move.SLIDE);
        Model m = new Model(500, 60, 0.7, 1.0, 1.3, 700, 0.6, 0.7, 15, 0.0);
        Idea args = new Idea("args", "");
        args.add(new Idea(Collide.AGENT, agent, 2));
        new Collide(patient, m).exec(args);
        // linha dos centros a 45 graus: a frontal e 300 cos 45 = 212; B a leva toda, A fica com a lateral
        assertEquals(150.0, Episode.vx(patient), 1e-6);
        assertEquals(150.0, Episode.vy(patient), 1e-6);
        assertEquals(150.0, Episode.vx(agent), 1e-6);
        assertEquals(-150.0, Episode.vy(agent), 1e-6);
        // choque de frente sem giro: o agente para (a tacada stun do artigo)
        Idea a2 = entity("e1", Perception.RED, 100, 100);
        Idea p2 = entity("e2", Perception.WHITE, 116, 100);
        Move.setVelocity(a2, 300, 0);
        Move.setState(a2, Move.SLIDE);
        Idea args2 = new Idea("args", "");
        args2.add(new Idea(Collide.AGENT, a2, 2));
        new Collide(p2, m).exec(args2);
        assertEquals(0.0, Episode.speed(a2), 1e-9);
        assertEquals(300.0, Episode.vx(p2), 1e-6);
    }

    private static Idea entity(String name, String color, double x, double y) {
        Idea e = new Idea(name, "", 0);
        e.add(new Idea(Perception.COLOR, color, 1));
        Idea p = new Idea(Perception.POSITION, "", 1);
        p.add(new Idea(Perception.X, x, 3));
        p.add(new Idea(Perception.Y, y, 3));
        e.add(p);
        e.add(new Idea(Perception.SIZE, 210, 1));
        return e;
    }
}
