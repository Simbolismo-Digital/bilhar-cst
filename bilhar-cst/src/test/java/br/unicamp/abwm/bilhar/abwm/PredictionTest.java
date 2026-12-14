package br.unicamp.abwm.bilhar.abwm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.unicamp.abwm.bilhar.affordance.Collide;
import br.unicamp.abwm.bilhar.affordance.Model;
import br.unicamp.abwm.bilhar.affordance.Move;
import br.unicamp.abwm.bilhar.causal.CausalEpisodes;
import br.unicamp.abwm.bilhar.episode.Episode;
import br.unicamp.abwm.bilhar.perception.Perception;
import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.cst.representation.idea.Idea;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * F8. Dada so a Situation inicial, o modelo aprendido da jogada padrao e a
 * intervencao, a previsao roda os Habits para a frente e e comparada com a
 * realidade (o que a camera viu), nos dois casos do plano: uma tacada mais
 * forte e B em outra posicao. Os erros medidos vao para o relatorio da F8; o
 * teste confere o que tem de valer e imprime o resto.
 */
class PredictionTest {

    static final Path RECORDINGS = Path.of("src/test/resources/recordings");
    static Shot padrao;
    static Model learned;

    @BeforeAll
    static void learn() {
        padrao = Shot.load(1, RECORDINGS.resolve("padrao"));
        learned = Model.estimate(observedEpisode(padrao));
    }

    static List<Idea> observe(Shot shot) {
        return Episode.situations(observedEpisode(shot));
    }

    /** O Observational Episode percebido da gravacao, frame a frame (F4 e F5). */
    static Idea observedEpisode(Shot shot) {
        Idea episode = Episode.create();
        Idea previous = null;
        for (int i = 0; i < shot.recording().frames(); i++) {
            Idea entities = Perception.perceive(CameraSensorCodelet.frameIdea(shot.recording(), i), previous);
            Episode.append(episode, entities);
            previous = entities;
        }
        return episode;
    }

    /** Preve a jogada so da Situation inicial e compara com a realidade percebida. */
    static Comparison predictAndCompare(String name) {
        Shot shot = Shot.load(2, RECORDINGS.resolve(name));
        List<Idea> observed = observe(shot);
        Prediction p = Prediction.of(observed.get(0), learned, shot.intervention(padrao.speed()), shot.recording().fps(), 10.0);
        Comparison c = Comparison.of(p.situations(), p.chain(), observed, CausalEpisodes.segment(observed, Model.contacts(observed)));
        System.out.println("== " + name + ": " + String.join("; ", shot.description().subList(1, 3)));
        c.summary().forEach(l -> System.out.println("   " + l));
        for (Comparison.Row r : c.rows()) {
            System.out.printf("   %s %-48s | %-48s inicio %s fim %s%n", r.match() ? "=" : "x", r.predicted(), r.observed(),
                r.triggeringDelta(), r.terminalDelta());
        }
        return c;
    }

    @Test
    void naJogadaPadraoAPrevisaoEAObservacao() {
        // dentro da amostra: o modelo saiu desta jogada
        Comparison c = predictAndCompare("padrao");
        assertTrue(c.sameChain(), "a mesma cadeia de Causal Episodes");
        assertTrue(c.finalA() <= 5, "A final: " + c.finalA());
        assertTrue(c.maxB() <= 30, "B, pior erro: " + c.maxB());
    }

    @Test
    void tacadaMaisForte() {
        Comparison c = predictAndCompare("forte");
        // tudo o que foi previsto aconteceu, na ordem; o que a realidade tem a mais e A seguindo depois de
        // bater em B, pelo efeito da tacada, que os Habits nao modelam
        assertEquals(c.predicted(), c.matched(), "cada Causal Episode previsto tem par na realidade");
        for (Comparison.Row r : c.rows()) {
            if (r.match()) {
                assertTrue(Math.abs(Integer.parseInt(r.triggeringDelta())) <= 3, "inicio de " + r.predicted());
            } else {
                assertTrue(r.observed().startsWith("red -> red.Move"), "so falta o A seguindo: " + r.observed());
            }
        }
    }

    @Test
    void bEmOutraPosicao() {
        Comparison c = predictAndCompare("posicao");
        // a tacada, o contato em A, A andando e o contato em B saem como na realidade, no mesmo frame ou um depois
        List<Comparison.Row> rows = c.rows();
        for (int k = 0; k < 4; k++) {
            assertTrue(rows.get(k).match(), "Causal Episode " + (k + 1) + ": " + rows.get(k));
            assertTrue(Math.abs(Integer.parseInt(rows.get(k).triggeringDelta())) <= 1, "inicio de " + rows.get(k).predicted());
        }
    }

    @Test
    void aForcaDaIntervencaoEscalaAAceleracaoDoTacoAoQuadrado() {
        Intervention twice = new Intervention(0.0, 2.0);
        assertEquals(4 * learned.stickAcceleration(), twice.apply(learned).stickAcceleration(), 1e-9);
        // e a bola sai mais rapido: com o dobro da forca, A sai com o dobro da velocidade
        Idea initial = observe(padrao).get(0);
        double start = padrao.interventionStart();
        double v1 = speedAfterHit(Prediction.of(initial, learned, new Intervention(start, 1.0), 30, 10));
        double v2 = speedAfterHit(Prediction.of(initial, learned, new Intervention(start, 1.3), 30, 10));
        System.out.printf("A logo depois do impacto: %.0f px/s com forca 1, %.0f px/s com forca 1,3%n", v1, v2);
        assertEquals(1.3, v2 / v1, 0.1);
    }

    /** Velocidade de A na segunda Situation em que ela anda (a primeira e parcial). */
    private static double speedAfterHit(Prediction p) {
        int seen = 0;
        for (Idea s : p.situations()) {
            Idea a = Perception.byColor(s, Perception.RED);
            if (a != null && Episode.speed(a) > Model.STILL && ++seen == 2) {
                return Episode.speed(a);
            }
        }
        return 0;
    }

    @Test
    void oModeloAprendeEmCursoPelaMediaDoQueCadaEpisodioEstimou() {
        // um episodio sem tabela nao estima a tabela: ela fica so com o que os outros viram
        Model a = new Model(500, 60, 0.8, 0.9, 1.3, 700, 0.6, 0.7, 15);
        Model b = new Model(600, 62, 0.6, 0.8, 1.4, 720, Double.NaN, Double.NaN, Double.NaN);
        Model m = Model.average(List.of(a, b));
        assertEquals(550, m.slideDeceleration(), 1e-9);
        assertEquals(0.7, m.rollFraction(), 1e-9);
        assertEquals(0.6, m.restitutionNormal(), 1e-9, "so o episodio que bateu na tabela conta para ela");
        assertEquals(15, m.cushionInset(), 1e-9);
        // nenhum episodio estimou: segue sem estimativa, nada inventado
        assertTrue(Double.isNaN(Model.average(List.of(b)).cushionInset()));
    }

    // ---- a Simulation nao deixa a ponta do taco nem uma bola atravessar outra num passo ----

    static Idea entity(String name, String color, double x, double y, int size) {
        Idea e = new Idea(name, "", 0);
        e.add(new Idea(Perception.COLOR, color, 1));
        Idea p = new Idea(Perception.POSITION, "", 1);
        p.add(new Idea(Perception.X, x, 3));
        p.add(new Idea(Perception.Y, y, 3));
        e.add(p);
        e.add(new Idea(Perception.SIZE, size, 1));
        return e;
    }

    @Test
    void contatoRapidoNaoAtravessa() {
        // taco apontado para A, A apontada para B; aceleracao alta: a ponta e A andam mais de dois raios por passo
        Idea frame = new Idea(Perception.ENTITIES, "", 0);
        frame.add(new Idea(CameraSensorCodelet.INDEX, 0, 1));
        frame.add(new Idea(CameraSensorCodelet.TIME, 0.0, 1));
        Idea stick = entity("e0", Perception.STICK, 100, 300, 800);
        Idea tip = new Idea(Perception.TIP, "", 1);
        tip.add(new Idea(Perception.X, 130.0, 3));
        tip.add(new Idea(Perception.Y, 300.0, 3));
        stick.add(tip);
        frame.add(stick);
        frame.add(entity("e1", Perception.RED, 200, 300, 210));
        frame.add(entity("e2", Perception.WHITE, 420, 300, 210));
        Idea border = entity("e3", Perception.BORDER, 480, 300, 100000);
        Idea inner = new Idea(Perception.INNER, "", 1);
        inner.add(new Idea("x0", 30, 3));
        inner.add(new Idea("x1", 930, 3));
        inner.add(new Idea("y0", 70, 3));
        inner.add(new Idea("y1", 530, 3));
        border.add(inner);
        frame.add(border);
        Idea episode = Episode.create();
        Episode.append(episode, frame);
        Model fast = new Model(500, 60, 0.7, 1.0, 1.3, 60000, 0.6, 0.7, 15);
        Simulation sim = new Simulation(Episode.initial(episode), fast, 0.0);
        // passo a passo ate A bater em B, para ver a velocidade de B logo depois do toque
        for (int k = 0; k < 20 && sim.contacts().size() < 2; k++) {
            sim.step(1.0 / 30);
        }
        List<Idea> contacts = sim.contacts();
        assertTrue(contacts.size() >= 2, "o taco bate em A e A bate em B: " + contacts.size());
        assertEquals(Perception.STICK, contacts.get(0).get(Collide.AGENT).getValue());
        assertEquals(Perception.RED, contacts.get(1).get(Collide.AGENT).getValue());
        assertEquals(Perception.WHITE, contacts.get(1).get("patient").getValue());
        // B sai na direcao do toque (de A para B, ao longo do eixo x), nao de uma sobreposicao
        Idea white = sim.entity(Perception.WHITE);
        assertNotNull(white);
        assertTrue(Episode.vx(white) > 0, "B sai para longe de A: vx = " + Episode.vx(white));
        assertTrue(Math.abs(Episode.vy(white)) < 1e-6 * Math.abs(Episode.vx(white)), "B sai ao longo de x: vy = " + Episode.vy(white));
    }

    @Test
    void aComparacaoAlinhaACadeiaPelaMaiorSubsequenciaComum() {
        // previsto: taco, Collide de A, Move de A, Collide de B, Move de B
        // observado: o mesmo, com A seguindo depois de bater em B
        List<CausalEpisodes.Step> pred = List.of(
            new CausalEpisodes.Step(Move.NAME, null, Perception.STICK, CausalEpisodes.INTERVAL, 0, 2, Perception.RED),
            new CausalEpisodes.Step(Collide.NAME, Perception.STICK, Perception.RED, CausalEpisodes.INSTANT, 2, 3, null),
            new CausalEpisodes.Step(Move.NAME, Perception.RED, Perception.RED, CausalEpisodes.AUTO, 3, 5, Perception.WHITE),
            new CausalEpisodes.Step(Collide.NAME, Perception.RED, Perception.WHITE, CausalEpisodes.INSTANT, 5, 6, null),
            new CausalEpisodes.Step(Move.NAME, Perception.WHITE, Perception.WHITE, CausalEpisodes.AUTO, 6, 9, null));
        List<CausalEpisodes.Step> obs = List.of(pred.get(0), pred.get(1), pred.get(2), pred.get(3),
            new CausalEpisodes.Step(Move.NAME, Perception.RED, Perception.RED, CausalEpisodes.AUTO, 6, 8, null),
            new CausalEpisodes.Step(Move.NAME, Perception.WHITE, Perception.WHITE, CausalEpisodes.AUTO, 6, 9, null));
        List<Idea> sits = new java.util.ArrayList<>();
        for (int i = 0; i < 10; i++) {
            Idea s = new Idea("situation[" + i + "]", "", 0);
            s.add(new Idea(CameraSensorCodelet.INDEX, i, 1));
            sits.add(s);
        }
        Comparison c = Comparison.of(sits, pred, sits, obs);
        assertEquals(5, c.matched());
        assertEquals(6, c.rows().size());
        assertTrue(!c.rows().get(4).match() && c.rows().get(4).predicted().isEmpty(), "o Move a mais de A fica sem par");
        assertTrue(c.rows().get(5).match(), "e o Move de B continua alinhado depois dele");
        assertTrue(!c.sameChain());
    }
}
