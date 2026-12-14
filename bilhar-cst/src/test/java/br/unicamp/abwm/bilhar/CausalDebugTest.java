package br.unicamp.abwm.bilhar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.unicamp.abwm.bilhar.causal.CausalEpisodes;
import br.unicamp.abwm.bilhar.causal.CausalHabit;
import br.unicamp.abwm.bilhar.episode.Episode;
import br.unicamp.abwm.bilhar.perception.Perception;
import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.abwm.bilhar.world.Recording;
import br.unicamp.cst.representation.idea.Idea;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * F7, depurador: a coluna "fechou neste frame" do {@code ./run causal} traz cada
 * Causal Episode uma vez, no frame em que se soube que ele fechou, inclusive os
 * Move fechados por um contato reconhecido depois; e clicar num Causal Episode
 * leva ao frame da sua Triggering Situation.
 */
class CausalDebugTest {

    @Test
    void cadaCausalEpisodeFechaUmaVezNoFrameEmQueSeSoube() {
        Recording rec = Recording.load(Path.of("src/test/resources/recordings/padrao"));
        CausalDebug debug = new CausalDebug();
        CausalHabit habit = new CausalHabit();
        Idea episode = Episode.create();
        Idea previousEntities = null;
        CausalDebug.FrameStat previous = null;
        Map<Integer, List<String>> closedAt = new TreeMap<>();
        List<String> all = new ArrayList<>();
        Idea last = null;
        for (int i = 0; i < rec.frames(); i++) {
            Idea frame = CameraSensorCodelet.frameIdea(rec, i);
            Idea entities = Perception.perceive(frame, previousEntities);
            Episode.append(episode, entities);
            previousEntities = entities;
            Idea root = new Idea("root", "");
            root.add(episode);
            last = habit.exec(root).get(CausalEpisodes.ROOT);
            CausalDebug.FrameStat row = debug.analyze(i, new DebugRun.Arrival(frame, last, i), previous);
            if (!row.closed().isEmpty()) {
                closedAt.put(row.index(), row.closed());
                all.addAll(row.closed());
            }
            previous = row;
        }
        System.out.println("fechou neste frame: " + closedAt);
        // cada um dos Causal Episodes fecha exatamente uma vez
        assertEquals(CausalEpisodes.episodes(last).size(), all.size(), "um fechamento por Causal Episode: " + all);
        // o Move de A, que termina no 37, aparece no 38, junto com o Collide de B
        assertTrue(closedAt.get(38).stream().anyMatch(x -> x.startsWith("3: A -> A.Move")), "" + closedAt.get(38));
        assertTrue(closedAt.get(38).stream().anyMatch(x -> x.startsWith("4: A -> B.Collide")), "" + closedAt.get(38));
        // o Move de B ate a tabela, que termina no 71, aparece no 73, junto com o Collide da borda
        assertTrue(closedAt.get(73).stream().anyMatch(x -> x.startsWith("5: B -> B.Move")), "" + closedAt.get(73));
        assertTrue(closedAt.get(73).stream().anyMatch(x -> x.startsWith("6: B -> borda.Collide")), "" + closedAt.get(73));

        // clicar num Causal Episode (ou num no dentro dele) leva ao frame da Triggering Situation
        List<Idea> ces = CausalEpisodes.episodes(last);
        assertEquals(38, debug.frameOfExtraSelection(List.of(last, ces.get(4))));
        Idea kind = ces.get(4).get(CausalEpisodes.TRIGGERING).get(CausalEpisodes.KIND);
        assertEquals(38, debug.frameOfExtraSelection(List.of(last, ces.get(4), ces.get(4).get(CausalEpisodes.TRIGGERING), kind)));
        assertEquals(null, debug.frameOfExtraSelection(List.of(last)));
    }
}
