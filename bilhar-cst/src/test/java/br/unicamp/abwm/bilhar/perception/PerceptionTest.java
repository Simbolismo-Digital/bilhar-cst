package br.unicamp.abwm.bilhar.perception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.abwm.bilhar.world.GroundTruth;
import br.unicamp.abwm.bilhar.world.GroundTruth.Frame;
import br.unicamp.abwm.bilhar.world.Recording;
import br.unicamp.cst.core.entities.Codelet;
import br.unicamp.cst.core.entities.MemoryObject;
import br.unicamp.cst.core.entities.Mind;
import br.unicamp.cst.representation.idea.HabitExecutionerCodelet;
import br.unicamp.cst.representation.idea.Idea;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * F4. Em todos os frames aparecem exatamente as Entities visiveis (A, B,
 * borda, e o taco enquanto esta na imagem), com identidade estavel e erro
 * de posicao de no maximo 1 pixel em relacao a projecao da verdade de campo.
 */
class PerceptionTest {

    static final Path DIR = Path.of("src/test/resources/recordings/padrao");
    static final double MAX_ERROR_PX = 1.0;
    static Recording rec;
    static GroundTruth g;

    @BeforeAll
    static void load() {
        rec = Recording.load(DIR);
        g = GroundTruth.load(DIR.resolve("truth.json"));
    }

    @Test
    void cadaFrameTemAsEntitiesVisiveisComIdentidadeEstavelEPosicaoCerta() {
        Idea previous = null;
        String redId = null;
        String whiteId = null;
        String borderId = null;
        String stickId = null;
        int borderSize = -1;
        double worstBall = 0;
        double worstTipAxis = 0;
        long elapsed = 0;
        for (int i = 0; i < rec.frames(); i++) {
            Idea frame = CameraSensorCodelet.frameIdea(rec, i);
            long t0 = System.nanoTime();
            Idea entities = Perception.perceive(frame, previous);
            elapsed += System.nanoTime() - t0;
            Frame truth = g.frame(i);

            assertEquals(i, entities.get(CameraSensorCodelet.INDEX).getValue());
            assertEquals(rec.time(i), (double) entities.get(CameraSensorCodelet.TIME).getValue(), 1e-9);

            // exatamente as Entities visiveis
            List<Idea> list = Perception.entitiesOf(entities);
            Set<String> colors = list.stream().map(e -> (String) e.get(Perception.COLOR).getValue()).collect(Collectors.toSet());
            Set<String> expected = new HashSet<>(List.of(Perception.RED, Perception.WHITE, Perception.BORDER));
            if (truth.stickVisible()) {
                expected.add(Perception.STICK);
            }
            assertEquals(expected, colors, "cores no frame " + i);
            assertEquals(expected.size(), list.size(), "uma Entity por cor no frame " + i);

            // identidade estavel
            Idea red = Perception.byColor(entities, Perception.RED);
            Idea white = Perception.byColor(entities, Perception.WHITE);
            Idea border = Perception.byColor(entities, Perception.BORDER);
            redId = sameId(redId, red.getName(), "A", i);
            whiteId = sameId(whiteId, white.getName(), "B", i);
            borderId = sameId(borderId, border.getName(), "borda", i);
            assertTrue(!redId.equals(whiteId) && !redId.equals(borderId) && !whiteId.equals(borderId));

            // posicao das bolas, em pixels, contra a projecao da verdade de campo
            worstBall = Math.max(worstBall, check(red, truth.ballPx(GroundTruth.BALL_A), "A", i));
            worstBall = Math.max(worstBall, check(white, truth.ballPx(GroundTruth.BALL_B), "B", i));
            int ballPx = (Integer) red.get(Perception.SIZE).getValue();
            assertTrue(ballPx > 120 && ballPx < 400, "tamanho de A no frame " + i + ": " + ballPx);

            // borda: presente, tamanho estavel, centro no meio do pano
            int bs = (Integer) border.get(Perception.SIZE).getValue();
            if (borderSize < 0) {
                borderSize = bs;
            }
            assertEquals(borderSize, bs, borderSize * 0.01, "tamanho da borda no frame " + i);
            assertEquals(rec.width() / 2.0, Perception.x(border), 15, "centro da borda em x");
            assertEquals(rec.height() / 2.0, Perception.y(border), 15, "centro da borda em y");

            // taco: so antes do impacto; a ponta visivel sobre o eixo registrado na verdade de campo
            Idea stick = Perception.byColor(entities, Perception.STICK);
            if (truth.stickVisible()) {
                assertNotNull(stick);
                stickId = sameId(stickId, stick.getName(), "taco", i);
                double[] tipTruth = truth.stickTipPx();
                double[] butt = truth.stickButtPx();
                double dx = butt[0] - tipTruth[0];
                double dy = butt[1] - tipTruth[1];
                double len = Math.hypot(dx, dy);
                dx /= len;
                dy /= len;
                double tx = (Double) stick.get(Perception.TIP).get(Perception.X).getValue();
                double ty = (Double) stick.get(Perception.TIP).get(Perception.Y).getValue();
                double along = (tx - tipTruth[0]) * dx + (ty - tipTruth[1]) * dy;
                double perp = Math.abs(-(tx - tipTruth[0]) * dy + (ty - tipTruth[1]) * dx);
                worstTipAxis = Math.max(worstTipAxis, perp);
                assertTrue(perp <= 2.0, "ponta do taco fora do eixo no frame " + i + ": " + perp + " px");
                // a ponta visivel fica alem da origem do no do taco (um raio de bola mais a ferrula)
                assertTrue(along > 5 && along < 20, "ponta do taco ao longo do eixo no frame " + i + ": " + along + " px");
                double angle = (Double) stick.get(Perception.ANGLE).getValue();
                double truthAngle = Math.toDegrees(Math.atan2(dy, dx));
                if (truthAngle < 0) {
                    truthAngle += 180;
                }
                assertEquals(truthAngle, angle, 1.0, "angulo do taco no frame " + i);
            } else {
                assertNull(stick, "taco percebido sem taco na imagem, frame " + i);
            }
            previous = entities;
        }
        System.out.printf("percepcao: pior erro das bolas %.2f px, pior desvio da ponta do taco %.2f px, %.1f ms por frame%n",
            worstBall, worstTipAxis, elapsed / 1e6 / rec.frames());
    }

    @Test
    void identidadeContinuaDepoisDoContatoEntreAsBolas() {
        // Em torno da colisao A-B (t = 0,26 s) as duas bolas se encostam e se separam; A continua A.
        int hit = g.frameAt(g.events(GroundTruth.BALL_BALL).get(0).t);
        Idea previous = null;
        String redId = null;
        for (int i = Math.max(0, hit - 5); i <= Math.min(rec.frames() - 1, hit + 10); i++) {
            Idea entities = Perception.perceive(CameraSensorCodelet.frameIdea(rec, i), previous);
            Idea red = Perception.byColor(entities, Perception.RED);
            redId = sameId(redId, red.getName(), "A", i);
            previous = entities;
        }
    }

    @Test
    void aIdeaDeEntitiesEhLegivel() {
        Idea entities = Perception.perceive(CameraSensorCodelet.frameIdea(rec, 10), null);
        // Com ids: sem eles, o toStringFull do CST marca como laco qualquer irmao que imprima igual
        // (bug E em BUGS_CST.md) e some com os filhos de position e box a partir da segunda Entity.
        String s = entities.toStringFull(true);
        assertTrue(s.startsWith("* entities"), s);
        assertTrue(s.contains("- color: red"), s);
        assertTrue(s.contains("- color: stick"), s);
        assertEquals(4, count(s, "- position: "), "uma position por Entity, todas expandidas");
        // 4 positions mais a ponta (tip) do taco, cada uma com um x
        assertEquals(5, count(s, "* x ["), "x de cada position e da ponta do taco");
        assertTrue(!s.contains(" #"), "nenhum no marcado como laco:\n" + s);
        System.out.print(s);
    }

    @Test
    void percepcaoRodaNoHabitExecutionerCodeletNaMind() throws InterruptedException {
        Mind mind = new Mind();
        MemoryObject camera = mind.createMemoryObject(CameraSensorCodelet.MEMORY);
        CameraSensorCodelet sensor = new CameraSensorCodelet(rec);
        sensor.addOutput(camera);
        HabitExecutionerCodelet perception = PerceptionHabit.install(mind, camera);
        MemoryObject entitiesMemory = (MemoryObject) perception.getOutput(PerceptionHabit.MEMORY, 0);

        List<Integer> seen = new CopyOnWriteArrayList<>();
        List<Integer> entityCounts = new CopyOnWriteArrayList<>();
        Codelet observer = new Codelet() {
            MemoryObject in;

            @Override
            public void accessMemoryObjects() {
                in = (MemoryObject) getInput(PerceptionHabit.MEMORY, 0);
            }

            @Override
            public void calculateActivation() {
                // nao usa ativacao
            }

            @Override
            public void proc() {
                Idea entities = (Idea) in.getI();
                seen.add((Integer) entities.get(CameraSensorCodelet.INDEX).getValue());
                entityCounts.add(Perception.entitiesOf(entities).size());
            }
        };
        observer.setName("Coletor");
        observer.setIsMemoryObserver(true);
        observer.addInput(entitiesMemory);

        mind.insertCodelet(sensor);
        mind.insertCodelet(observer);
        long deadline = System.currentTimeMillis() + 60_000;
        mind.start();
        while (!sensor.finished() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        Thread.sleep(100);
        mind.shutDown();

        List<Integer> expected = new ArrayList<>();
        for (int i = 0; i < rec.frames(); i++) {
            expected.add(i);
        }
        assertEquals(expected, seen, "uma Idea entities por frame, na ordem");
        int impact = g.frameAt(0.0);
        for (int i = 0; i < entityCounts.size(); i++) {
            assertEquals(i < impact ? 4 : 3, entityCounts.get(i), "entities no frame " + i);
        }
        Idea last = (Idea) entitiesMemory.getI();
        assertNotNull(Perception.byColor(last, Perception.RED));
        assertNotNull(Perception.byColor(last, Perception.WHITE));
        assertNotNull(Perception.byColor(last, Perception.BORDER));
    }

    private static int count(String s, String needle) {
        int n = 0;
        for (int i = s.indexOf(needle); i >= 0; i = s.indexOf(needle, i + 1)) {
            n++;
        }
        return n;
    }

    private static String sameId(String known, String now, String what, int frame) {
        if (known != null) {
            assertEquals(known, now, "identidade de " + what + " mudou no frame " + frame);
        }
        return now;
    }

    private static double check(Idea entity, double[] truthPx, String what, int frame) {
        double err = Math.hypot(Perception.x(entity) - truthPx[0], Perception.y(entity) - truthPx[1]);
        assertTrue(err <= MAX_ERROR_PX, String.format("posicao de %s no frame %d: erro %.2f px", what, frame, err));
        return err;
    }
}
