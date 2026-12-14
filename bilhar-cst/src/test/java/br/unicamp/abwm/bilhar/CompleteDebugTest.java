package br.unicamp.abwm.bilhar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.unicamp.abwm.bilhar.episode.Episode;
import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.abwm.bilhar.world.Recording;
import br.unicamp.cst.core.entities.Codelet;
import br.unicamp.cst.core.entities.MemoryObject;
import br.unicamp.cst.core.entities.Mind;
import br.unicamp.cst.representation.idea.Idea;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;

/**
 * Depurador completo ({@code ./run}): na Mind real, com a jogada padrao, o que
 * o observador captura quando CAUSAL muda e deste mesmo frame (CAMERA e
 * AFFORDANCES, inscrita antes de CAUSAL em EPISODE); a aba "Sensor" traz a
 * Idea de CAMERA sem os pixels; as affordances que agiram sao as da F6; e
 * clicar numa Situation da aba "Episode" leva ao frame dela.
 */
class CompleteDebugTest {

    @Test
    void oQueChegaComACadeiaEDoMesmoFrameEAsAbasTemOQueCadaFaseMostra() throws InterruptedException {
        Recording rec = Recording.load(Path.of("src/test/resources/recordings/padrao"));
        CompleteDebug debug = new CompleteDebug();
        debug.beforeRound(1, rec);

        Mind mind = new Mind();
        MemoryObject camera = mind.createMemoryObject(CameraSensorCodelet.MEMORY);
        CameraSensorCodelet sensor = new CameraSensorCodelet(rec);
        sensor.addOutput(camera);
        MemoryObject watched = debug.wire(mind, camera);
        assertEquals(debug.watched(), watched.getName());

        // o mesmo observador do DebugRun: enfileira a chegada, com o que a subclasse pede para capturar
        List<DebugRun.Arrival> arrivals = new CopyOnWriteArrayList<>();
        Codelet observer = new Codelet() {
            MemoryObject in;

            @Override
            public void accessMemoryObjects() {
                in = (MemoryObject) getInput(debug.watched(), 0);
            }

            @Override
            public void calculateActivation() {
                // nao usa ativacao
            }

            @Override
            public void proc() {
                arrivals.add(new DebugRun.Arrival((Idea) camera.getI(), (Idea) in.getI(), in.getTimestamp(), debug.alsoCaptured()));
            }
        };
        observer.setName("Coletor");
        observer.setIsMemoryObserver(true);
        observer.addInput(watched);
        mind.insertCodelet(sensor);
        mind.insertCodelet(observer);
        long deadline = System.currentTimeMillis() + 60_000;
        mind.start();
        while (!sensor.finished() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        Thread.sleep(100);
        mind.shutDown();
        assertEquals(rec.frames(), arrivals.size(), "uma chegada por frame");

        CompleteDebug.FrameStat previous = null;
        List<CompleteDebug.FrameStat> rows = new ArrayList<>();
        for (int i = 0; i < arrivals.size(); i++) {
            CompleteDebug.FrameStat row = debug.analyze(i, arrivals.get(i), previous);
            assertTrue(row.sameFrame(), "frame " + i + ": CAMERA e AFFORDANCES capturadas sao do frame da cadeia");
            assertEquals(i, row.index());
            // aba Sensor: a Idea de CAMERA sem a matriz (e sem ser a publicada, que tem os pixels)
            Idea sensorIdea = row.extra(CompleteDebug.SENSOR);
            assertEquals(CameraSensorCodelet.FRAME, sensorIdea.getName());
            assertFalse(sensorIdea.getValue() instanceof int[][], "sem os pixels na memoria");
            assertEquals(i, (Integer) sensorIdea.get(CameraSensorCodelet.INDEX).getValue());
            assertEquals(arrivals.get(i).frame().getId(), row.sensorId(), "o id da Idea publicada");
            // aba Episode: o Episode da Mind; aba Idea: a Situation deste frame
            assertEquals(Episode.situations(row.extra(CompleteDebug.EPISODE)).size() >= i + 1, true);
            assertEquals(i, Episode.index(row.shown()));
            rows.add(row);
            previous = row;
        }

        // as affordances que agiram, como na F6: A.Move depois do taco, B.Collide <- A no frame do contato
        List<String> at38 = rows.get(38).active();
        assertTrue(at38.stream().anyMatch(x -> x.startsWith("B.Collide <- A")), "frame 38: " + at38);
        assertNotNull(rows.get(38).extra(CompleteDebug.AFFORDANCES));
        assertTrue(rows.get(33).active().contains("A.Move"), "frame 33: " + rows.get(33).active());
        assertEquals(null, rows.get(5).extra(CompleteDebug.AFFORDANCES), "nada agiu no frame 5: aba vazia");
        assertEquals("", rows.get(5).activeText());
        // a coluna nova fica entre t e o previsto
        Object[] cells = debug.cells(rows, 38);
        assertEquals(CompleteDebug.COLUMNS.length, cells.length);
        assertEquals(rows.get(38).activeText(), cells[3]);

        // clicar numa Situation da aba Episode leva ao frame dela; um Causal Episode, ao da Triggering Situation
        Idea episode = rows.get(rows.size() - 1).extra(CompleteDebug.EPISODE);
        Idea situation = Episode.situations(episode).get(45);
        assertEquals(45, debug.frameOfExtraSelection(List.of(episode, situation)));
        assertEquals(45, debug.frameOfExtraSelection(List.of(episode, situation, situation.get(Episode.ROLE))));
        assertEquals(null, debug.frameOfExtraSelection(List.of(episode)));

        // abas: Sensor antes de Idea, e as outras depois
        assertEquals(List.of("Sensor", "Episode", "Affordances", "Causal Episodes", "Causal Episodes previstos"), debug.extraTabs());
        assertEquals(1, debug.tabsBeforeIdea());
    }
}
