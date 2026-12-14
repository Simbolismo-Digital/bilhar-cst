package br.unicamp.abwm.bilhar.sensor;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.unicamp.abwm.bilhar.world.Recording;
import br.unicamp.cst.core.entities.Codelet;
import br.unicamp.cst.core.entities.MemoryObject;
import br.unicamp.cst.core.entities.Mind;
import br.unicamp.cst.representation.idea.Idea;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * F3. A memoria sensorial recebe uma Idea por frame, com imagem e instante
 * iguais aos da gravacao.
 */
class CameraSensorCodeletTest {

    static final Path DIR = Path.of("src/test/resources/recordings/padrao");
    static Recording rec;

    @BeforeAll
    static void load() {
        rec = Recording.load(DIR);
    }

    @Test
    void publicaUmaIdeaPorFrameComImagemEInstanteDaGravacao() {
        Mind mind = new Mind();
        MemoryObject camera = mind.createMemoryObject(CameraSensorCodelet.MEMORY);
        CameraSensorCodelet sensor = new CameraSensorCodelet(rec);
        sensor.addOutput(camera);
        sensor.accessMemoryObjects();

        long lastStamp = -1;
        Idea previous = null;
        for (int i = 0; i < rec.frames(); i++) {
            assertFalse(sensor.finished());
            sensor.proc();
            Idea idea = (Idea) camera.getI();
            assertEquals(CameraSensorCodelet.FRAME, idea.getName());
            assertEquals(1, idea.getType());
            assertArrayEquals(rec.frame(i), (int[][]) idea.getValue(), "imagem do frame " + i);
            assertEquals(i, idea.get(CameraSensorCodelet.INDEX).getValue());
            assertEquals(rec.time(i), (double) idea.get(CameraSensorCodelet.TIME).getValue(), 1e-9, "instante do frame " + i);
            assertTrue(camera.getTimestamp() >= lastStamp);
            lastStamp = camera.getTimestamp();
            if (previous != null) {
                assertNotSame(previous, idea, "cada frame e uma Idea nova");
            }
            previous = idea;
        }
        assertTrue(sensor.finished());
        assertEquals(rec.frames(), sensor.published());

        // depois do fim, o ciclo nao publica mais nada
        Idea last = (Idea) camera.getI();
        sensor.proc();
        assertEquals(last, camera.getI());
        assertFalse(sensor.shouldLoop());
    }

    @Test
    void aIdeaDoFrameEhLegivelEmToStringFull() {
        Idea idea = CameraSensorCodelet.frameIdea(rec, 36);
        String s = idea.toStringFull();
        assertTrue(s.startsWith("- frame: "), s);
        assertTrue(s.contains("- index: 36"), s);
        assertTrue(s.contains("- t: " + rec.time(36)), s);
        assertEquals(2, idea.getL().size());
    }

    @Test
    void rodaNaMindNaCadenciaDaGravacaoEPublicaTodosOsFrames() throws InterruptedException {
        Mind mind = new Mind();
        MemoryObject camera = mind.createMemoryObject(CameraSensorCodelet.MEMORY);
        CameraSensorCodelet sensor = new CameraSensorCodelet(rec);
        sensor.addOutput(camera);
        assertEquals(33L, sensor.periodMillis());

        List<Integer> seen = new CopyOnWriteArrayList<>();
        List<Double> times = new CopyOnWriteArrayList<>();
        List<Long> arrivals = new CopyOnWriteArrayList<>();
        Codelet observer = new Codelet() {
            MemoryObject in;

            @Override
            public void accessMemoryObjects() {
                in = (MemoryObject) getInput(CameraSensorCodelet.MEMORY, 0);
            }

            @Override
            public void calculateActivation() {
                // nao usa ativacao
            }

            @Override
            public void proc() {
                arrivals.add(System.nanoTime());
                Idea idea = (Idea) in.getI();
                seen.add((Integer) idea.get(CameraSensorCodelet.INDEX).getValue());
                times.add((Double) idea.get(CameraSensorCodelet.TIME).getValue());
            }
        };
        observer.setName("Coletor");
        observer.setIsMemoryObserver(true);
        observer.addInput(camera);

        mind.insertCodelet(sensor);
        mind.insertCodelet(observer);
        long deadline = System.currentTimeMillis() + 60_000;
        mind.start();
        while (!sensor.finished() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        mind.shutDown();

        assertTrue(sensor.finished(), "sensor nao terminou em 60 s");
        List<Integer> expected = new ArrayList<>();
        for (int i = 0; i < rec.frames(); i++) {
            expected.add(i);
        }
        assertEquals(expected, seen, "um frame por ciclo, na ordem, sem repetir nem pular");
        for (int i = 0; i < times.size(); i++) {
            assertEquals(rec.time(i), times.get(i), 1e-9);
        }
        // cadencia: do primeiro ao ultimo frame passam (n - 1) / fps segundos, com 5% de folga
        double expectedMs = (rec.frames() - 1) * 1000.0 / rec.fps();
        double spanMs = (arrivals.get(arrivals.size() - 1) - arrivals.get(0)) / 1e6;
        assertEquals(expectedMs, spanMs, expectedMs * 0.05,
            String.format("%d frames em %.0f ms, esperado %.0f ms", rec.frames(), spanMs, expectedMs));
        // e nenhum intervalo isolado foge muito do periodo (atraso pontual do agendador)
        double period = 1000.0 / rec.fps();
        for (int i = 1; i < arrivals.size(); i++) {
            double gap = (arrivals.get(i) - arrivals.get(i - 1)) / 1e6;
            assertTrue(gap < 3 * period, String.format("intervalo de %.1f ms entre os frames %d e %d", gap, i - 1, i));
        }
    }
}
