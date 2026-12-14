package br.unicamp.abwm.bilhar.episode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.unicamp.abwm.bilhar.perception.Perception;
import br.unicamp.abwm.bilhar.perception.PerceptionHabit;
import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.abwm.bilhar.world.GroundTruth;
import br.unicamp.abwm.bilhar.world.GroundTruth.BallState;
import br.unicamp.abwm.bilhar.world.GroundTruth.Frame;
import br.unicamp.abwm.bilhar.world.Recording;
import br.unicamp.cst.core.entities.Codelet;
import br.unicamp.cst.core.entities.MemoryObject;
import br.unicamp.cst.core.entities.Mind;
import br.unicamp.cst.representation.idea.HabitExecutionerCodelet;
import br.unicamp.cst.representation.idea.Idea;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * F5. O Episode cobre a gravacao inteira, A, B e a borda estao em todas as
 * Situations e o taco nas anteriores ao impacto, a velocidade de cada Entity
 * vem da diferenca de posicao entre Situations, e a estrutura impressa e
 * legivel.
 */
class EpisodeTest {

    static final Path DIR = Path.of("src/test/resources/recordings/padrao");
    /** Abaixo disto, em px/s, uma Entity conta como parada (ruido de ate 0,5 px por frame a 30 fps). */
    static final double STILL = 20.0;
    static Recording rec;
    static GroundTruth g;
    static Idea episode;

    @BeforeAll
    static void build() {
        rec = Recording.load(DIR);
        g = GroundTruth.load(DIR.resolve("truth.json"));
        episode = Episode.create();
        Idea previous = null;
        for (int i = 0; i < rec.frames(); i++) {
            Idea entities = Perception.perceive(CameraSensorCodelet.frameIdea(rec, i), previous);
            Episode.append(episode, entities);
            previous = entities;
        }
    }

    @Test
    void oEpisodeCobreAGravacaoInteiraComAsEntitiesCertasEmCadaSituation() {
        assertEquals(4, episode.getType(), "Episode e tipo 4");
        assertEquals("Episode", episode.getCategory());
        List<Idea> situations = Episode.situations(episode);
        assertEquals(rec.frames(), situations.size());
        assertEquals(rec.frames(), episode.get(Episode.COUNT).getValue());
        assertEquals(rec.time(0), (double) episode.get(Episode.START).getValue(), 1e-9);
        assertEquals(rec.time(rec.frames() - 1), (double) episode.get(Episode.END).getValue(), 1e-9);

        for (int i = 0; i < situations.size(); i++) {
            Idea s = situations.get(i);
            assertEquals(Episode.SITUATION + "[" + i + "]", s.getName(), "ordem das Situations");
            assertEquals("Situation", s.getCategory());
            assertEquals(i, Episode.index(s));
            assertEquals(rec.time(i), Episode.time(s), 1e-9);
            String role = i == 0 ? Episode.INITIAL : (i == situations.size() - 1 ? Episode.FINAL : Episode.INTERMEDIATE);
            assertEquals(role, Episode.role(s), "papel da Situation " + i);

            assertNotNull(Perception.byColor(s, Perception.RED), "A na Situation " + i);
            assertNotNull(Perception.byColor(s, Perception.WHITE), "B na Situation " + i);
            assertNotNull(Perception.byColor(s, Perception.BORDER), "borda na Situation " + i);
            if (g.frame(i).stickVisible()) {
                assertNotNull(Perception.byColor(s, Perception.STICK), "taco na Situation " + i);
            } else {
                assertNull(Perception.byColor(s, Perception.STICK), "taco fora da Situation " + i);
            }
            for (Idea e : Episode.entities(s)) {
                assertNotNull(e.get(Episode.VELOCITY), "velocidade de " + e.getName() + " na Situation " + i);
            }
        }
    }

    @Test
    void aVelocidadeVemDaDiferencaDePosicaoEBateComAVerdadeDeCampo() {
        List<Idea> situations = Episode.situations(episode);
        // escala px por metro, medida da propria gravacao: deslocamento de A em pixels sobre o em metros
        double scale = pixelsPerMeter(situations);
        assertTrue(scale > 200 && scale < 400, "escala px/m plausivel: " + scale);

        int checked = 0;
        int stickChecked = 0;
        double stickVx = 0;
        double stickVy = 0;
        double stickTruthVx = 0;
        double stickTruthVy = 0;
        List<Double> ratios = new java.util.ArrayList<>();
        for (int i = 1; i < situations.size(); i++) {
            Idea s = situations.get(i);
            Idea p = situations.get(i - 1);
            double dt = Episode.time(s) - Episode.time(p);
            for (Idea e : Episode.entities(s)) {
                Idea before = p.get(e.getName());
                if (before == null) {
                    continue;
                }
                // definicao: diferenca de posicao (ponta, se houver; senao centro) sobre o intervalo
                double[] now = Episode.reference(e);
                double[] then = Episode.reference(before);
                assertEquals((now[0] - then[0]) / dt, Episode.vx(e), 1e-9);
                assertEquals((now[1] - then[1]) / dt, Episode.vy(e), 1e-9);
            }
            // taco: a ponta anda com o taco, e a verdade de campo registra a origem do seu no;
            // os dois se deslocam igual, entao a velocidade e comparavel em modulo e direcao
            Idea stick = Perception.byColor(s, Perception.STICK);
            Frame frameNow = g.frame(i);
            Frame framePrev = g.frame(i - 1);
            if (stick != null && p.get(stick.getName()) != null && frameNow.stickVisible() && framePrev.stickVisible() && i >= 2) {
                double[] tipNow = frameNow.stickTipPx();
                double[] tipBefore = framePrev.stickTipPx();
                double tvx = (tipNow[0] - tipBefore[0]) / dt;
                double tvy = (tipNow[1] - tipBefore[1]) / dt;
                double truthSpeed = Math.hypot(tvx, tvy);
                if (truthSpeed > 30) {
                    // A ponta percebida e um pixel inteiro: a 3 px por frame, cada diferenca de
                    // um frame erra ate 1 px (uns 30 px/s). Por frame, so um limite largo; a
                    // media da tacada inteira e comparada no fim.
                    assertEquals(truthSpeed, Episode.speed(stick), truthSpeed * 0.6, "modulo da velocidade do taco na Situation " + i);
                    stickVx += Episode.vx(stick);
                    stickVy += Episode.vy(stick);
                    stickTruthVx += tvx;
                    stickTruthVy += tvy;
                    stickChecked++;
                }
            }
            // contra a verdade de campo: direcao e modulo da velocidade das bolas
            for (String[] pair : new String[][] {{Perception.RED, GroundTruth.BALL_A}, {Perception.WHITE, GroundTruth.BALL_B}}) {
                Idea e = Perception.byColor(s, pair[0]);
                BallState truth = g.frame(i).ball(pair[1]);
                BallState truthBefore = g.frame(i - 1).ball(pair[1]);
                double turn = Math.abs(Math.atan2(Math.sin(Math.atan2(truth.vx, truth.vy) - Math.atan2(truthBefore.vx, truthBefore.vy)),
                    Math.cos(Math.atan2(truth.vx, truth.vy) - Math.atan2(truthBefore.vx, truthBefore.vy))));
                // movimento continuo: tres frames em movimento e sem mudar de direcao (tabela) no intervalo
                boolean steady = i >= 2 && truth.speed > 0.3 && truthBefore.speed > 0.3 && g.frame(i - 2).ball(pair[1]).speed > 0.3
                    && turn < Math.toRadians(10);
                double speedPx = Episode.speed(e);
                // A diferenca de posicao e a velocidade media do intervalo entre dois frames; a verdade
                // de campo amostra instantes. So compara em movimento continuo (tres frames seguidos):
                // no impacto e na colisao a renderizacao fica uns 10 ms atras da fisica e o primeiro
                // intervalo sai curto e o seguinte, longo.
                if (steady) {
                    double expected = scale * (truth.speed + truthBefore.speed) / 2;
                    ratios.add(speedPx / expected);
                    assertEquals(expected, speedPx, expected * 0.25,
                        String.format("modulo da velocidade de %s na Situation %d", pair[0], i));
                    // direcao em pixels: a camera olha de cima com o eixo x da mesa apontando para baixo na imagem
                    double angleTruth = Math.atan2(truth.vx, truth.vy);
                    double anglePx = Math.atan2(Episode.vy(e), Episode.vx(e));
                    double diff = Math.abs(Math.atan2(Math.sin(anglePx - angleTruth), Math.cos(anglePx - angleTruth)));
                    assertTrue(diff < Math.toRadians(15), String.format("direcao de %s na Situation %d: %.1f graus", pair[0], i, Math.toDegrees(diff)));
                    checked++;
                } else if (truth.stationary()) {
                    assertTrue(speedPx < STILL, String.format("%s parada na Situation %d: %.1f px/s", pair[0], i, speedPx));
                }
            }
            // A borda e o maior componente escuro: quando o taco some (impacto) ou entra no quadro,
            // os pixels que ele cobria voltam e o centroide da borda da um salto de uns pixels.
            boolean stickChanged = (Perception.byColor(s, Perception.STICK) == null) != (Perception.byColor(p, Perception.STICK) == null);
            if (!stickChanged) {
                assertTrue(Episode.speed(Perception.byColor(s, Perception.BORDER)) < STILL, "borda parada na Situation " + i);
            }
        }
        assertTrue(checked > 40, "velocidades comparadas: " + checked);
        assertTrue(stickChecked > 20, "velocidades do taco comparadas: " + stickChecked);
        double stickSpeed = Math.hypot(stickVx, stickVy) / stickChecked;
        double stickTruthSpeed = Math.hypot(stickTruthVx, stickTruthVy) / stickChecked;
        assertEquals(stickTruthSpeed, stickSpeed, stickTruthSpeed * 0.1,
            String.format("velocidade media do taco na tacada: %.1f px/s percebida, %.1f na verdade", stickSpeed, stickTruthSpeed));
        double stickAngle = Math.abs(Math.atan2(Math.sin(Math.atan2(stickVy, stickVx) - Math.atan2(stickTruthVy, stickTruthVx)),
            Math.cos(Math.atan2(stickVy, stickVx) - Math.atan2(stickTruthVy, stickTruthVx))));
        assertTrue(stickAngle < Math.toRadians(5), String.format("direcao media do taco: %.1f graus de desvio", Math.toDegrees(stickAngle)));
        System.out.printf("taco: %d intervalos, velocidade media %.1f px/s percebida e %.1f na verdade, desvio de direcao %.1f graus%n",
            stickChecked, stickSpeed, stickTruthSpeed, Math.toDegrees(stickAngle));
        double mean = ratios.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        double worst = ratios.stream().mapToDouble(r -> Math.abs(r - 1)).max().orElse(0);
        System.out.printf("velocidade: %d comparacoes, razao media percebida/verdade %.3f, pior desvio %.1f%%, escala %.0f px/m%n",
            checked, mean, worst * 100, scale);
        // na primeira Situation tudo tem velocidade zero
        for (Idea e : Episode.entities(situations.get(0))) {
            assertEquals(0.0, Episode.speed(e), 1e-9);
        }
    }

    @Test
    void asSituationsSaoIndependentesDasEntitiesPercebidas() {
        Idea entities = Perception.perceive(CameraSensorCodelet.frameIdea(rec, 50), null);
        Idea ep = Episode.create();
        Idea situation = Episode.append(ep, entities);
        Idea red = Perception.byColor(situation, Perception.RED);
        Idea source = Perception.byColor(entities, Perception.RED);
        assertNotSame(source, red);
        assertFalse(red.getId() == source.getId(), "clone com id novo");
        assertEquals(Perception.x(source), Perception.x(red), 1e-9);
        source.get(Perception.POSITION).get(Perception.X).setValue(0.0);
        assertTrue(Perception.x(red) > 0, "alterar a Entity percebida nao muda a Situation");
    }

    @Test
    void aEstruturaImpressaEhLegivel() {
        Idea ep = Episode.create();
        Idea previous = null;
        for (int i = 28; i <= 32; i++) {
            Idea entities = Perception.perceive(CameraSensorCodelet.frameIdea(rec, i), previous);
            Episode.append(ep, entities);
            previous = entities;
        }
        String s = ep.toStringFull(true);
        assertTrue(s.startsWith("* episode"), s);
        assertTrue(s.contains("* situation[0]"), s);
        assertTrue(s.contains("* situation[4]"), s);
        assertTrue(s.indexOf("* situation[1]") < s.indexOf("* situation[2]"), "ordem no texto");
        assertTrue(s.contains("- role: initial"), s);
        assertTrue(s.contains("- role: final"), s);
        assertEquals(3, count(s, "- role: intermediate"));
        assertTrue(s.contains("- velocity:"), s);
        assertTrue(s.contains("* vx ["), s);
        assertTrue(s.contains("- count: 5"), s);
        assertFalse(s.contains(" #"), "nenhum no marcado como laco");
        System.out.print(s);
    }

    @Test
    void oEpisodeCresceNaMindPeloHabitExecutionerCodelet() throws InterruptedException {
        Mind mind = new Mind();
        MemoryObject camera = mind.createMemoryObject(CameraSensorCodelet.MEMORY);
        CameraSensorCodelet sensor = new CameraSensorCodelet(rec);
        sensor.addOutput(camera);
        HabitExecutionerCodelet perception = PerceptionHabit.install(mind, camera);
        MemoryObject entities = (MemoryObject) perception.getOutput(PerceptionHabit.MEMORY, 0);
        HabitExecutionerCodelet episodeCodelet = EpisodeHabit.install(mind, entities);
        MemoryObject episodeMemory = (MemoryObject) episodeCodelet.getOutput(EpisodeHabit.MEMORY, 0);

        List<Integer> counts = new CopyOnWriteArrayList<>();
        List<Idea> objects = new CopyOnWriteArrayList<>();
        Codelet observer = new Codelet() {
            MemoryObject in;

            @Override
            public void accessMemoryObjects() {
                in = (MemoryObject) getInput(EpisodeHabit.MEMORY, 0);
            }

            @Override
            public void calculateActivation() {
                // nao usa ativacao
            }

            @Override
            public void proc() {
                Idea ep = (Idea) in.getI();
                counts.add((Integer) ep.get(Episode.COUNT).getValue());
                objects.add(ep);
            }
        };
        observer.setName("Coletor");
        observer.setIsMemoryObserver(true);
        observer.addInput(episodeMemory);

        mind.insertCodelet(sensor);
        mind.insertCodelet(observer);
        long deadline = System.currentTimeMillis() + 60_000;
        mind.start();
        while (!sensor.finished() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        Thread.sleep(100);
        mind.shutDown();

        assertEquals(rec.frames(), counts.size(), "uma publicacao por frame");
        for (int i = 0; i < counts.size(); i++) {
            assertEquals(i + 1, counts.get(i), "count apos o frame " + i);
        }
        Idea ep = (Idea) episodeMemory.getI();
        for (Idea o : objects) {
            assertSame(ep, o, "o Episode e um unico objeto que cresce");
        }
        assertEquals(rec.frames(), Episode.situations(ep).size());
        assertEquals(Episode.FINAL, Episode.role(Episode.last(ep)));
        assertEquals(Episode.INITIAL, Episode.role(Episode.initial(ep)));
    }

    private static double pixelsPerMeter(List<Idea> situations) {
        // Entre o impacto e a colisao A rola em linha reta: razao entre o que andou em px e em m.
        int from = g.frameAt(0.0) + 1;
        int to = g.frameAt(g.events(GroundTruth.BALL_BALL).get(0).t) - 1;
        Idea a0 = Perception.byColor(situations.get(from), Perception.RED);
        Idea a1 = Perception.byColor(situations.get(to), Perception.RED);
        BallState t0 = g.frame(from).ball(GroundTruth.BALL_A);
        BallState t1 = g.frame(to).ball(GroundTruth.BALL_A);
        double px = Math.hypot(Perception.x(a1) - Perception.x(a0), Perception.y(a1) - Perception.y(a0));
        double m = Math.hypot(t1.x - t0.x, t1.y - t0.y);
        return px / m;
    }

    private static int count(String s, String needle) {
        int n = 0;
        for (int i = s.indexOf(needle); i >= 0; i = s.indexOf(needle, i + 1)) {
            n++;
        }
        return n;
    }
}
