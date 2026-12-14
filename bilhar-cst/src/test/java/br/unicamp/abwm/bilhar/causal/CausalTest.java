package br.unicamp.abwm.bilhar.causal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.unicamp.abwm.bilhar.affordance.Collide;
import br.unicamp.abwm.bilhar.affordance.Model;
import br.unicamp.abwm.bilhar.affordance.Move;
import br.unicamp.abwm.bilhar.episode.Episode;
import br.unicamp.abwm.bilhar.episode.EpisodeHabit;
import br.unicamp.abwm.bilhar.perception.Perception;
import br.unicamp.abwm.bilhar.perception.PerceptionHabit;
import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.abwm.bilhar.world.GroundTruth;
import br.unicamp.abwm.bilhar.world.Recording;
import br.unicamp.cst.core.entities.Codelet;
import br.unicamp.cst.core.entities.MemoryObject;
import br.unicamp.cst.core.entities.Mind;
import br.unicamp.cst.representation.idea.HabitExecutionerCodelet;
import br.unicamp.cst.representation.idea.Idea;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * F7. A partir so dos frames, sem roteiro, a cadeia de Causal Episodes traz os
 * cinco da descricao detalhada do artigo, com agente e paciente corretos, e o
 * que vem depois da tabela (DECISOES.md, F7). A verdade de campo so entra na
 * conferencia dos instantes dos contatos.
 */
class CausalTest {

    static final Path DIR = Path.of("src/test/resources/recordings/padrao");
    static final int CONTACT_TOLERANCE_FRAMES = 2;
    static Recording rec;
    static GroundTruth g;
    static Idea observed;
    static List<Idea> situations;

    @BeforeAll
    static void build() {
        rec = Recording.load(DIR);
        g = GroundTruth.load(DIR.resolve("truth.json"));
        observed = Episode.create();
        Idea previous = null;
        for (int i = 0; i < rec.frames(); i++) {
            Idea entities = Perception.perceive(CameraSensorCodelet.frameIdea(rec, i), previous);
            Episode.append(observed, entities);
            previous = entities;
        }
        situations = Episode.situations(observed);
    }

    static List<CausalEpisodes.Step> chain(List<Idea> sits) {
        List<Model.Contact> contacts = new ArrayList<>();
        Model.estimateSoFar(sits, null, contacts, new LinkedHashMap<>());
        return CausalEpisodes.segment(sits, contacts);
    }

    @Test
    void osCincoCausalEpisodesDaDescricaoEOQueVemDepois() {
        List<CausalEpisodes.Step> steps = chain(situations);
        steps.forEach(st -> System.out.println(CausalEpisodes.describe(situations, st)));
        assertEquals(7, steps.size(), "cinco da descricao, a tabela (sexto da Figura 29) e B ate parar");
        // 1. impulso externo executa Move do taco
        assertStep(steps.get(0), Move.NAME, null, Perception.STICK, CausalEpisodes.INTERVAL);
        // 2. o taco executa Collide de A
        assertStep(steps.get(1), Collide.NAME, Perception.STICK, Perception.RED, CausalEpisodes.INSTANT);
        // 3. A executa o proprio Move
        assertStep(steps.get(2), Move.NAME, Perception.RED, Perception.RED, CausalEpisodes.AUTO);
        // 4. A executa Collide de B
        assertStep(steps.get(3), Collide.NAME, Perception.RED, Perception.WHITE, CausalEpisodes.INSTANT);
        // 5. B executa o proprio Move ate a borda
        assertStep(steps.get(4), Move.NAME, Perception.WHITE, Perception.WHITE, CausalEpisodes.AUTO);
        // depois dos cinco: B executa Collide da borda (sexto da Figura 29) e o proprio Move ate parar
        assertStep(steps.get(5), Collide.NAME, Perception.WHITE, Perception.BORDER, CausalEpisodes.INSTANT);
        assertStep(steps.get(6), Move.NAME, Perception.WHITE, Perception.WHITE, CausalEpisodes.AUTO);

        // cadeia sem buracos: cada um comeca onde o anterior termina
        for (int k = 1; k < steps.size(); k++) {
            assertEquals(steps.get(k - 1).terminal(), steps.get(k).triggering(), "encadeamento entre " + k + " e " + (k + 1));
        }
        // o ultimo termina quando B para, antes do fim da gravacao
        assertTrue(!steps.get(6).open());

        // os contatos caem nos instantes da verdade de campo: o evento fica entre a Triggering e a Terminal Situation
        int[] truth = {
            g.frameAt(0.0),
            g.frameAt(g.events(GroundTruth.BALL_BALL).get(0).t),
            g.frameAt(g.events(GroundTruth.BALL_CUSHION).get(0).t),
        };
        int[] collides = {1, 3, 5};
        for (int k = 0; k < 3; k++) {
            CausalEpisodes.Step st = steps.get(collides[k]);
            int from = Episode.index(situations.get(st.triggering()));
            int to = Episode.index(situations.get(st.terminal()));
            assertTrue(truth[k] >= from - CONTACT_TOLERANCE_FRAMES && truth[k] <= to + CONTACT_TOLERANCE_FRAMES,
                String.format("contato %s->%s em %d-%d, verdade %d", st.agent(), st.patient(), from, to, truth[k]));
        }
        // o ultimo termina quando B para de fato: abaixo de CausalEpisodes.REST, perto da parada da verdade de campo
        int terminal = Episode.index(situations.get(steps.get(6).terminal()));
        int stop = g.frameAt(g.events(GroundTruth.ROLLING_STATIONARY).stream().filter(e -> e.ids.contains(GroundTruth.BALL_B)).findFirst().get().t);
        int below = belowStill(GroundTruth.BALL_B, Episode.index(situations.get(steps.get(5).terminal())));
        System.out.printf("B para: Causal Episode no frame %d, verdade de campo no %d (abaixo de %.0f px/s no %d)%n",
            terminal, stop, Model.STILL, below);
        assertTrue(Math.abs(terminal - stop) <= CONTACT_TOLERANCE_FRAMES, "B para em " + terminal + ", verdade " + stop);

        // quem define a Terminal Situation de um Move que termina num contato
        // (artigo: A no 1, "a posicao a"; B no 3, "a posicao b"; a borda no 5, "a posicao c")
        assertEquals(Perception.RED, steps.get(0).participant());
        assertEquals(Perception.WHITE, steps.get(2).participant());
        assertEquals(Perception.BORDER, steps.get(4).participant());
        assertNull(steps.get(6).participant(), "B termina parando, sem contato");
    }

    /** Primeiro frame, a partir de {@code from}, em que a bola anda abaixo de Model.STILL na verdade de campo, em px/s. */
    private static int belowStill(String ball, int from) {
        // escala px/m da propria verdade de campo: deslocamento em px sobre deslocamento em m, ate o frame
        double px = 0;
        double m = 0;
        for (int i = from + 1; i < rec.frames(); i++) {
            double[] a = g.frame(i - 1).ballPx(ball);
            double[] b = g.frame(i).ballPx(ball);
            GroundTruth.BallState s0 = g.frame(i - 1).ball(ball);
            GroundTruth.BallState s1 = g.frame(i).ball(ball);
            px += Math.hypot(b[0] - a[0], b[1] - a[1]);
            m += Math.hypot(s1.x - s0.x, s1.y - s0.y);
        }
        double scale = px / m;
        for (int i = from; i < rec.frames(); i++) {
            if (g.frame(i).ball(ball).speed * scale < Model.STILL) {
                return i;
            }
        }
        return rec.frames();
    }

    private static void assertStep(CausalEpisodes.Step st, String affordance, String agent, String patient, String kind) {
        String what = st.toString();
        assertEquals(affordance, st.affordance(), what);
        assertEquals(agent, st.agent(), what);
        assertEquals(patient, st.patient(), what);
        assertEquals(kind, st.kind(), what);
    }

    // ---- casos que a gravacao nao exercita, com Situations sinteticas (so index e velocidade por cor) ----

    /** Situations sinteticas: speeds[i] = {taco, A, B}; NaN = Entity ausente. */
    static List<Idea> synthetic(double[]... speeds) {
        String[] colors = {Perception.STICK, Perception.RED, Perception.WHITE};
        List<Idea> out = new ArrayList<>();
        for (int i = 0; i < speeds.length; i++) {
            Idea s = new Idea("situation[" + i + "]", "", 0);
            s.add(new Idea(CameraSensorCodelet.INDEX, i, 1));
            for (int c = 0; c < colors.length; c++) {
                if (Double.isNaN(speeds[i][c])) {
                    continue;
                }
                Idea e = new Idea("e" + c, "", 0);
                e.add(new Idea(Perception.COLOR, colors[c], 1));
                Idea v = new Idea(Episode.VELOCITY, "", 1);
                v.add(new Idea(Episode.SPEED, speeds[i][c], 1));
                e.add(v);
                s.add(e);
            }
            out.add(s);
        }
        return out;
    }

    static List<CausalEpisodes.Step> movesOf(List<CausalEpisodes.Step> steps, String color) {
        return steps.stream().filter(st -> Move.NAME.equals(st.affordance()) && color.equals(st.patient())).toList();
    }

    @Test
    void autointervencaoAceitaFolgaDeAteTresSituations() {
        // A atingida no 2 (contato reconhecido no 2), anda devagar (abaixo de 20 px/s) no 3 e so passa de 20 no 4
        double[][] v = {{0, 0, 0}, {0, 0, 0}, {0, 10, 0}, {0, 10, 0}, {0, 60, 0}, {0, 50, 0}, {0, 0, 0}};
        List<CausalEpisodes.Step> steps = CausalEpisodes.segment(synthetic(v),
            List.of(new Model.Contact(Perception.STICK, Perception.RED, 2, 2)));
        List<CausalEpisodes.Step> moves = movesOf(steps, Perception.RED);
        assertEquals(1, moves.size());
        assertEquals(CausalEpisodes.AUTO, moves.get(0).kind(), "o Move de A e causado pelo contato, mesmo com folga");
        assertEquals(Perception.RED, moves.get(0).agent());
        assertEquals(2, moves.get(0).triggering(), "comeca onde o contato termina: sem buraco na cadeia");

        // folga maior que tres Situations: o Move nao e atribuido ao contato
        double[][] far = {{0, 0, 0}, {0, 0, 0}, {0, 0, 0}, {0, 0, 0}, {0, 0, 0}, {0, 0, 0}, {0, 0, 0}, {0, 60, 0}, {0, 50, 0}, {0, 0, 0}};
        List<CausalEpisodes.Step> farSteps = CausalEpisodes.segment(synthetic(far),
            List.of(new Model.Contact(Perception.STICK, Perception.RED, 2, 2)));
        assertEquals(CausalEpisodes.INTERVAL, movesOf(farSteps, Perception.RED).get(0).kind());
        assertNull(movesOf(farSteps, Perception.RED).get(0).agent(), "sem contato perto, agente externo");
    }

    @Test
    void umFrameSoDeMovimentoERuido() {
        double[][] one = {{0, 0, 0}, {0, 0, 30}, {0, 0, 0}, {0, 0, 0}};
        assertTrue(CausalEpisodes.segment(synthetic(one), List.of()).isEmpty(), "um frame acima de 20 px/s nao e um Move");
        double[][] two = {{0, 0, 0}, {0, 0, 30}, {0, 0, 30}, {0, 0, 0}};
        assertEquals(1, CausalEpisodes.segment(synthetic(two), List.of()).size(), "dois frames sao");
    }

    @Test
    void oMoveSoTerminaQuandoAEntityParaDeFato() {
        // comeca acima de 20 px/s; segue abaixo de 20 enquanto estiver acima de REST; termina no primeiro <= REST
        double[][] v = {{0, 0, 0}, {0, 0, 60}, {0, 0, 30}, {0, 0, 15}, {0, 0, 5}, {0, 0, 1}, {0, 0, 0}};
        List<CausalEpisodes.Step> moves = movesOf(CausalEpisodes.segment(synthetic(v), List.of()), Perception.WHITE);
        assertEquals(1, moves.size());
        assertEquals(5, moves.get(0).terminal(), "termina na Situation em que cai a " + CausalEpisodes.REST + " px/s ou menos");
        // abaixo de 20 px/s desde o comeco nao vira Move (o residuo de A depois do stun)
        double[][] crawl = {{0, 0, 0}, {0, 9, 0}, {0, 7, 0}, {0, 3, 0}, {0, 0, 0}};
        assertTrue(CausalEpisodes.segment(synthetic(crawl), List.of()).isEmpty());
        // ainda andando na ultima Situation: em curso
        double[][] still = {{0, 0, 0}, {0, 0, 60}, {0, 0, 30}};
        assertTrue(movesOf(CausalEpisodes.segment(synthetic(still), List.of()), Perception.WHITE).get(0).open());
    }

    @Test
    void entitySumidaNaoQuebraACadeia() {
        // A some por mais de tres Situations antes do contato: o Causal Episode sai sem o Link de agente
        double[][] v = {{0, 0, 0}, {0, Double.NaN, 0}, {0, Double.NaN, 0}, {0, Double.NaN, 0}, {0, Double.NaN, 0}, {0, Double.NaN, 0}, {0, Double.NaN, 40}, {0, Double.NaN, 40}, {0, Double.NaN, 0}};
        List<Idea> sits = synthetic(v);
        List<CausalEpisodes.Step> steps = CausalEpisodes.segment(sits, List.of(new Model.Contact(Perception.RED, Perception.WHITE, 6, 6)));
        Model model = new Model(500, 60, 0.7, 0.9, 1.3, 600, 0.6, 0.7, 15, 0.0);
        Idea root = CausalEpisodes.build(sits, model, steps);
        Idea collide = CausalEpisodes.episodes(root).get(0);
        assertNull(collide.get(CausalEpisodes.AGENT), "agente sumido: sem Link");
        assertNotNull(collide.get(CausalEpisodes.PATIENT));
        assertNotNull(collide.get(CausalEpisodes.TRIGGERING));
    }

    @Test
    void aIdeaDeCadaCausalEpisodeTemAsPartesDaFigura30() {
        List<Model.Contact> contacts = new ArrayList<>();
        Model model = Model.estimateSoFar(situations, null, contacts, new LinkedHashMap<>());
        Idea root = CausalEpisodes.build(situations, model, CausalEpisodes.segment(situations, contacts));
        System.out.println(root.toStringFull(true));
        List<Idea> ces = CausalEpisodes.episodes(root);
        assertEquals(7, ces.size());
        // na Idea, os Causal Episodes estao na ordem cronologica, sem depender de reordenar (bug C do CST)
        List<String> inOrder = new ArrayList<>();
        for (Idea c : root.getL()) {
            if (CausalEpisodes.CATEGORY.equals(c.getCategory())) {
                inOrder.add(c.getName());
            }
        }
        assertEquals(List.of("causalEpisode[1]", "causalEpisode[2]", "causalEpisode[3]", "causalEpisode[4]",
            "causalEpisode[5]", "causalEpisode[6]", "causalEpisode[7]"), inOrder, "ordem dos filhos da cadeia");
        // e as partes de cada um na ordem da Figura 30: agente, paciente, affordance, Triggering, Terminal
        List<String> parts = new ArrayList<>();
        ces.get(1).getL().forEach(c -> parts.add(c.getName()));
        assertEquals(List.of(CausalEpisodes.AGENT, CausalEpisodes.PATIENT, Collide.NAME, CausalEpisodes.TRIGGERING,
            CausalEpisodes.TERMINAL), parts);
        assertEquals(7, (Integer) root.get(CausalEpisodes.COUNT).getValue());
        for (Idea ce : ces) {
            assertEquals(4, ce.getType(), "Causal Episode e um Episode");
            assertEquals(CausalEpisodes.CATEGORY, ce.getCategory());
            Idea agent = ce.get(CausalEpisodes.AGENT);
            Idea patient = ce.get(CausalEpisodes.PATIENT);
            assertEquals(2, agent.getType());
            assertEquals(2, patient.getType());
            Idea triggering = ce.get(CausalEpisodes.TRIGGERING);
            assertEquals(CausalEpisodes.INTERVENTION, triggering.getCategory(), "a Triggering Situation e uma Intervention");
            assertNotNull(triggering.get(CausalEpisodes.KIND));
            assertTrue(situations.contains((Idea) triggering.getValue()), "Triggering e uma Situation do Episode observado");
            Idea terminal = ce.get(CausalEpisodes.TERMINAL);
            assertTrue(situations.contains((Idea) terminal.getValue()));
            // a affordance e o Habit do paciente
            Idea habit = ce.get(Move.NAME) != null ? ce.get(Move.NAME) : ce.get(Collide.NAME);
            assertNotNull(habit);
            assertTrue(habit.isHabit());
            assertNull(habit.get(Collide.AGENT), "o agente fica so no Causal Episode");
        }
        // o primeiro e do agente externo, que nao esta na imagem
        Idea first = ces.get(0);
        assertEquals(CausalEpisodes.EXTERNAL, ((Idea) first.get(CausalEpisodes.AGENT).getValue()).getName());
        // na autointervencao, agente e paciente sao a mesma Entity
        Idea third = ces.get(2);
        assertSame(third.get(CausalEpisodes.AGENT).getValue(), third.get(CausalEpisodes.PATIENT).getValue());
        // e B, que so define a Terminal Situation do Move de A, entra como participante
        Idea participant = (Idea) third.get(CausalEpisodes.PARTICIPANT).getValue();
        assertEquals(Perception.WHITE, participant.get(Perception.COLOR).getValue());
    }

    @Test
    void aCadeiaCresceAoVivo() {
        CausalHabit habit = new CausalHabit();
        Idea episode = Episode.create();
        Idea previous = null;
        List<String> last = new ArrayList<>();
        for (int i = 0; i < rec.frames(); i++) {
            Idea entities = Perception.perceive(CameraSensorCodelet.frameIdea(rec, i), previous);
            Episode.append(episode, entities);
            previous = entities;
            Idea root = new Idea("root", "");
            root.add(episode);
            Idea out = habit.exec(root).get(CausalEpisodes.ROOT);
            List<Idea> ces = CausalEpisodes.episodes(out);
            if (i == 10) {
                assertTrue(ces.isEmpty(), "antes do taco andar, nenhum Causal Episode");
            }
            if (i == 20) {
                assertEquals(1, ces.size());
                assertNull(ces.get(0).get(CausalEpisodes.TERMINAL), "o Move do taco esta em curso");
            }
            if (i == 72) {
                // a tabela so e reconhecida no 73: ate la, o Move de B segue em curso
                assertEquals(5, ces.size());
                assertNull(ces.get(4).get(CausalEpisodes.TERMINAL));
            }
            if (i == 73) {
                assertEquals(6, ces.size(), "a tabela fecha o Move de B");
                assertNotNull(ces.get(4).get(CausalEpisodes.TERMINAL));
            }
            last.clear();
            ces.forEach(ce -> last.add((String) ce.getValue()));
        }
        // no fim, a mesma cadeia que o recorte do Episode inteiro
        List<String> batch = new ArrayList<>();
        chain(situations).forEach(st -> batch.add(CausalEpisodes.describe(situations, st)));
        assertEquals(batch, last);
    }

    @Test
    void aCadeiaSaiNaMindPeloHabitExecutionerCodelet() throws InterruptedException {
        Mind mind = new Mind();
        MemoryObject camera = mind.createMemoryObject(CameraSensorCodelet.MEMORY);
        CameraSensorCodelet sensor = new CameraSensorCodelet(rec);
        sensor.addOutput(camera);
        HabitExecutionerCodelet perception = PerceptionHabit.install(mind, camera);
        MemoryObject entities = (MemoryObject) perception.getOutput(PerceptionHabit.MEMORY, 0);
        HabitExecutionerCodelet episodeCodelet = EpisodeHabit.install(mind, entities);
        MemoryObject episodeMemory = (MemoryObject) episodeCodelet.getOutput(EpisodeHabit.MEMORY, 0);
        HabitExecutionerCodelet causalCodelet = CausalHabit.install(mind, episodeMemory);
        MemoryObject causalMemory = (MemoryObject) causalCodelet.getOutput(CausalHabit.MEMORY, 0);
        assertNotNull(causalMemory);

        List<Idea> published = new CopyOnWriteArrayList<>();
        Codelet observer = new Codelet() {
            MemoryObject in;

            @Override
            public void accessMemoryObjects() {
                in = (MemoryObject) getInput(CausalHabit.MEMORY, 0);
            }

            @Override
            public void calculateActivation() {
                // nao usa ativacao
            }

            @Override
            public void proc() {
                published.add((Idea) in.getI());
            }
        };
        observer.setName("Coletor");
        observer.setIsMemoryObserver(true);
        observer.addInput(causalMemory);

        mind.insertCodelet(sensor);
        mind.insertCodelet(observer);
        long deadline = System.currentTimeMillis() + 60_000;
        mind.start();
        while (!sensor.finished() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        Thread.sleep(100);
        mind.shutDown();

        assertEquals(rec.frames(), published.size(), "uma publicacao em CAUSAL por frame");
        for (int i = 0; i < published.size(); i++) {
            assertEquals(i, (Integer) published.get(i).get(CameraSensorCodelet.INDEX).getValue(), "ordem das publicacoes");
        }
        List<Idea> ces = CausalEpisodes.episodes(published.get(published.size() - 1));
        assertEquals(7, ces.size());
        assertTrue(((String) ces.get(1).getValue()).startsWith("stick -> red.Collide"), (String) ces.get(1).getValue());
    }
}
