package br.unicamp.abwm.bilhar.affordance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.unicamp.abwm.bilhar.abwm.Simulation;
import br.unicamp.abwm.bilhar.episode.Episode;
import br.unicamp.abwm.bilhar.episode.EpisodeHabit;
import br.unicamp.abwm.bilhar.perception.PerceptionHabit;
import br.unicamp.abwm.bilhar.perception.Perception;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * F6. Aplicar os Habits Move e Collide a partir da Situation inicial reproduz,
 * frame a frame, as posicoes da verdade de campo dentro da tolerancia
 * registrada em DECISOES.md, e os contatos com erro de no maximo dois frames.
 */
class AffordanceTest {

    static final Path DIR = Path.of("src/test/resources/recordings/padrao");
    /** Tolerancia de posicao, em pixels: menos de dois diametros de bola (DECISOES.md, F6). */
    static final double TOLERANCE_PX = 30.0;
    static final int CONTACT_TOLERANCE_FRAMES = 2;
    static Recording rec;
    static GroundTruth g;
    static Idea observed;
    static Model model;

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
        model = Model.estimate(observed);
        System.out.println("modelo estimado da gravacao: " + model);
    }

    static double interventionTime() {
        List<Idea> situations = Episode.situations(observed);
        for (int i = 1; i < situations.size(); i++) {
            Idea stick = Perception.byColor(situations.get(i), Perception.STICK);
            if (stick != null && Episode.speed(stick) > Model.STILL) {
                return Episode.time(situations.get(i - 1));
            }
        }
        return Episode.time(situations.get(0));
    }

    @Test
    void osHabitsSaoIdeasDeAcaoPenduradasNasEntities() {
        for (Idea observedEntity : Episode.entities(Episode.initial(observed))) {
            Idea e = Affordances.attach(observedEntity.clone(), model);
            String color = (String) e.get(Perception.COLOR).getValue();
            // bolas andam e sao atingidas; o taco so anda; a borda so e atingida
            boolean ball = Perception.RED.equals(color) || Perception.WHITE.equals(color);
            assertEquals(ball || Perception.STICK.equals(color), e.get(Move.NAME) != null, "Move de " + color);
            assertEquals(ball || Perception.BORDER.equals(color), e.get(Collide.NAME) != null, "Collide de " + color);
            for (String name : new String[] {Move.NAME, Collide.NAME}) {
                Idea h = e.get(name);
                if (h == null) {
                    continue;
                }
                assertTrue(h.isHabit(), name + " e um Habit");
                assertEquals(Affordances.CATEGORY, h.getCategory());
                assertEquals(2, h.getScope(), "affordance e lei");
                assertEquals(17, h.getType());
            }
            // cada Habit leva os parametros do Model que usa para aquela Entity
            if (Perception.STICK.equals(color)) {
                assertEquals(model.stickAcceleration(), (Double) e.get(Move.NAME + ".stickAcceleration").getValue());
            } else if (Perception.BORDER.equals(color)) {
                assertEquals(model.restitutionNormal(), (Double) e.get(Collide.NAME + ".restitutionNormal").getValue());
                assertEquals(model.cushionInset(), (Double) e.get(Collide.NAME + ".cushionInset").getValue());
            } else {
                assertEquals(model.slideDeceleration(), (Double) e.get(Move.NAME + ".slideDeceleration").getValue());
                assertEquals(model.ballGain(), (Double) e.get(Collide.NAME + ".ballGain").getValue());
            }
        }
        // o Episode observado nao ganha Habits
        assertEquals(null, Perception.byColor(Episode.initial(observed), Perception.RED).get(Move.NAME));
    }

    @Test
    void cadaParametroSaiDeTrechosDoEpisode() {
        Map<String, String[]> sources = new HashMap<>();
        List<Model.Contact> contacts = new ArrayList<>();
        assertEquals(model, Model.estimate(observed, sources, contacts));
        Set<String> found = new HashSet<>();
        for (String[] row : sources.values()) {
            for (String label : row) {
                if (label != null) {
                    found.addAll(List.of(label.split(", ")));
                }
            }
        }
        assertEquals(Set.of("slideDeceleration", "rollDeceleration", "rollFraction", "ballGain", "stickGain",
            "stickAcceleration", "restitutionNormal", "restitutionTangent", "cushionInset", "stickSpin"), found);

        // os contatos em que a estimativa se apoiou sao os tres da gravacao, na ordem, perto da verdade de campo
        System.out.println("contatos da estimativa: " + contacts);
        assertEquals(3, contacts.size());
        int[] truth = {
            g.frameAt(0.0),
            g.frameAt(g.events(GroundTruth.BALL_BALL).get(0).t),
            g.frameAt(g.events(GroundTruth.BALL_CUSHION).get(0).t),
        };
        String[][] pairs = {
            {Perception.STICK, Perception.RED}, {Perception.RED, Perception.WHITE}, {Perception.WHITE, Perception.BORDER},
        };
        List<Idea> situations = Episode.situations(observed);
        for (int k = 0; k < 3; k++) {
            Model.Contact c = contacts.get(k);
            assertEquals(pairs[k][0], c.agent());
            assertEquals(pairs[k][1], c.patient());
            int at = Episode.index(situations.get(c.situation()));
            assertTrue(Math.abs(at - truth[k]) <= CONTACT_TOLERANCE_FRAMES,
                String.format("contato %s no frame %d, verdade %d", c, at, truth[k]));
        }

        // Collide que agiu leva o Link para o agente e so o ganho daquele agente
        Idea red = Perception.byColor(situations.get(contacts.get(0).situation()), Perception.RED).clone();
        Idea stick = Perception.byColor(situations.get(0), Perception.STICK);
        Idea collide = Affordances.attachCollide(red, model, stick);
        assertEquals(2, collide.get(Collide.AGENT).getType());
        assertEquals(stick, collide.get(Collide.AGENT).getValue());
        assertNotNull(collide.get("stickGain"));
        assertEquals(null, collide.get("ballGain"));
    }

    @Test
    void asAffordancesQueAgiramSaemAoVivo() {
        // o Habit roda a cada Situation nova, so com o que ja foi visto
        AffordanceHabit habit = new AffordanceHabit();
        Idea episode = Episode.create();
        Idea previous = null;
        Map<Integer, List<String>> acted = new HashMap<>();
        Map<Integer, Idea> outputs = new HashMap<>();
        for (int i = 0; i < rec.frames(); i++) {
            Idea entities = Perception.perceive(CameraSensorCodelet.frameIdea(rec, i), previous);
            Episode.append(episode, entities);
            previous = entities;
            Idea root = new Idea("root", "");
            root.add(episode);
            Idea out = habit.exec(root).get(AffordanceHabit.ROOT);
            assertEquals(i, (Integer) out.get(CameraSensorCodelet.INDEX).getValue());
            List<String> names = new ArrayList<>();
            for (Idea owner : AffordanceHabit.owners(out)) {
                String color = (String) ((Idea) owner.getValue()).get(Perception.COLOR).getValue();
                for (Idea h : owner.getL()) {
                    assertTrue(h.isHabit());
                    names.add(color + "." + h.getName());
                }
            }
            acted.put(i, names);
            outputs.put(i, out);
        }
        System.out.println("affordances ao vivo, frames 29 a 32: " + acted.get(29) + acted.get(30) + acted.get(31) + acted.get(32));
        // antes da tacada nada age; o taco anda; A e atingida e anda; B e atingida; a borda, um frame depois do contato
        assertTrue(acted.get(5).isEmpty());
        assertEquals(List.of("stick.Move"), acted.get(20));
        assertTrue(acted.get(31).contains("red.Collide"), "" + acted.get(31));
        assertTrue(acted.get(38).contains("white.Collide"), "" + acted.get(38));
        assertTrue(acted.get(73).contains("border.Collide"), "" + acted.get(73));
        assertTrue(acted.get(124).isEmpty(), "no fim nada age: " + acted.get(124));
        long collides = acted.values().stream().flatMap(List::stream).filter(x -> x.endsWith("Collide")).count();
        assertEquals(3, collides, "tres Collides na gravacao");
        // o Collide da tabela, reconhecido no 73, aponta o contato no 72
        Idea border = null;
        for (Idea owner : AffordanceHabit.owners(outputs.get(73))) {
            if (owner.get(Collide.NAME) != null) {
                border = owner.get(Collide.NAME);
            }
        }
        assertEquals(72, (Integer) border.get(CameraSensorCodelet.INDEX).getValue());
        // no frame do impacto o ganho do taco ainda nao tem passo cheio de A: nao aparece
        Idea hit = null;
        for (Idea owner : AffordanceHabit.owners(outputs.get(31))) {
            if (owner.get(Collide.NAME) != null) {
                hit = owner.get(Collide.NAME);
            }
        }
        assertEquals(null, hit.get("stickGain"), "ganho ainda nao estimavel no frame do contato");
        assertNotNull(hit.get(Collide.AGENT));
    }

    @Test
    void asAffordancesSaemNaMindPeloHabitExecutionerCodelet() throws InterruptedException {
        Mind mind = new Mind();
        MemoryObject camera = mind.createMemoryObject(CameraSensorCodelet.MEMORY);
        CameraSensorCodelet sensor = new CameraSensorCodelet(rec);
        sensor.addOutput(camera);
        HabitExecutionerCodelet perception = PerceptionHabit.install(mind, camera);
        MemoryObject entities = (MemoryObject) perception.getOutput(PerceptionHabit.MEMORY, 0);
        HabitExecutionerCodelet episodeCodelet = EpisodeHabit.install(mind, entities);
        MemoryObject episodeMemory = (MemoryObject) episodeCodelet.getOutput(EpisodeHabit.MEMORY, 0);
        HabitExecutionerCodelet affordanceCodelet = AffordanceHabit.install(mind, episodeMemory);
        MemoryObject affordanceMemory = (MemoryObject) affordanceCodelet.getOutput(AffordanceHabit.MEMORY, 0);
        assertNotNull(affordanceMemory, "saida AFFORDANCES ligada ao codelet");

        List<Idea> published = new CopyOnWriteArrayList<>();
        Codelet observer = new Codelet() {
            MemoryObject in;

            @Override
            public void accessMemoryObjects() {
                in = (MemoryObject) getInput(AffordanceHabit.MEMORY, 0);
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
        observer.addInput(affordanceMemory);

        mind.insertCodelet(sensor);
        mind.insertCodelet(observer);
        long deadline = System.currentTimeMillis() + 60_000;
        mind.start();
        while (!sensor.finished() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        Thread.sleep(100);
        mind.shutDown();

        // uma publicacao por frame, na ordem, cada uma apontando a Situation do Episode daquele frame
        assertEquals(rec.frames(), published.size(), "uma publicacao em AFFORDANCES por frame");
        List<Idea> situations = Episode.situations((Idea) episodeMemory.getI());
        Set<Long> ids = new HashSet<>();
        List<String> collides = new ArrayList<>();
        for (int i = 0; i < published.size(); i++) {
            Idea out = published.get(i);
            assertEquals(AffordanceHabit.ROOT, out.getName());
            assertEquals(i, (Integer) out.get(CameraSensorCodelet.INDEX).getValue(), "ordem das publicacoes");
            assertSame(situations.get(i), AffordanceHabit.situation(out), "Link para a Situation do frame " + i);
            assertTrue(ids.add(out.getId()), "id repetido na publicacao " + i + " (bug F)");
            for (Idea owner : AffordanceHabit.owners(out)) {
                assertTrue(ids.add(owner.getId()), "id repetido no Link do frame " + i + " (bug F)");
                String patient = (String) ((Idea) owner.getValue()).get(Perception.COLOR).getValue();
                for (Idea h : owner.getL()) {
                    assertTrue(ids.add(h.getId()), "id repetido no Habit do frame " + i + " (bug F)");
                    assertTrue(h.isHabit());
                    if (Collide.NAME.equals(h.getName())) {
                        String agent = (String) ((Idea) h.get(Collide.AGENT).getValue()).get(Perception.COLOR).getValue();
                        collides.add(agent + "->" + patient + "@" + h.get(CameraSensorCodelet.INDEX).getValue() + "/" + i);
                    }
                }
            }
        }
        System.out.println("Collides publicados na Mind (contato/publicacao): " + collides);
        // contato no frame do contato; a tabela so e reconhecida e publicada um frame depois
        assertEquals(List.of("stick->red@31/31", "red->white@38/38", "white->border@72/73"), collides);
        assertTrue(AffordanceHabit.owners(published.get(published.size() - 1)).isEmpty(), "no fim nada age");
    }

    @Test
    void parametroSemDadosNaoEInventado() {
        // Episode cortado antes de B chegar na tabela: nao ha como estimar a tabela
        Idea partial = Episode.create();
        Idea previous = null;
        for (int i = 0; i < 60; i++) {
            Idea entities = Perception.perceive(CameraSensorCodelet.frameIdea(rec, i), previous);
            Episode.append(partial, entities);
            previous = entities;
        }
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> Model.estimate(partial));
        assertTrue(e.getMessage().contains("restitutionNormal"), e.getMessage());
    }

    @Test
    void aplicarOsHabitsReproduzAGravacao() {
        double dt = 1.0 / rec.fps();
        Simulation sim = new Simulation(Episode.initial(observed), model, interventionTime());
        sim.run(rec.frames() - 1, dt);
        List<Idea> simulated = Episode.situations(sim.episode());
        assertEquals(rec.frames(), simulated.size());

        double worstA = 0;
        double worstB = 0;
        double sumA = 0;
        double sumB = 0;
        int worstFrame = -1;
        for (int i = 0; i < rec.frames(); i++) {
            Idea s = simulated.get(i);
            double[] a = g.frame(i).ballPx(GroundTruth.BALL_A);
            double[] b = g.frame(i).ballPx(GroundTruth.BALL_B);
            Idea red = Perception.byColor(s, Perception.RED);
            Idea white = Perception.byColor(s, Perception.WHITE);
            double ea = Math.hypot(Perception.x(red) - a[0], Perception.y(red) - a[1]);
            double eb = Math.hypot(Perception.x(white) - b[0], Perception.y(white) - b[1]);
            sumA += ea;
            sumB += eb;
            if (Math.max(ea, eb) > Math.max(worstA, worstB)) {
                worstFrame = i;
            }
            worstA = Math.max(worstA, ea);
            worstB = Math.max(worstB, eb);
        }
        Idea last = simulated.get(simulated.size() - 1);
        double[] bEnd = g.frame(rec.frames() - 1).ballPx(GroundTruth.BALL_B);
        Idea whiteEnd = Perception.byColor(last, Perception.WHITE);
        System.out.printf("habits aplicados: erro medio A %.1f px, B %.1f px; pior A %.1f px, B %.1f px (frame %d); B final (%.0f, %.0f), verdade (%.0f, %.0f)%n",
            sumA / rec.frames(), sumB / rec.frames(), worstA, worstB, worstFrame, Perception.x(whiteEnd), Perception.y(whiteEnd), bEnd[0], bEnd[1]);
        System.out.println("contatos: " + sim.contacts().stream().map(c -> c.get(Collide.AGENT).getValue() + "->"
            + c.get("patient").getValue() + "@" + c.get("index").getValue()).toList());

        // contatos: taco em A, A em B, B na borda, na ordem, com erro de ate dois frames
        int hit = g.frameAt(0.0);
        int ab = g.frameAt(g.events(GroundTruth.BALL_BALL).get(0).t);
        int cushion = g.frameAt(g.events(GroundTruth.BALL_CUSHION).get(0).t);
        List<Idea> contacts = sim.contacts();
        assertTrue(contacts.size() >= 3, "tres contatos: " + contacts.size());
        assertContact(contacts.get(0), Perception.STICK, Perception.RED, hit);
        assertContact(contacts.get(1), Perception.RED, Perception.WHITE, ab);
        assertContact(contacts.get(2), Perception.WHITE, Perception.BORDER, cushion);
        for (int i = 3; i < contacts.size(); i++) {
            assertEquals(Perception.BORDER, contacts.get(i).get("patient").getValue(), "so a borda pode ter mais contatos");
        }

        assertTrue(worstA <= TOLERANCE_PX, String.format("A fora da tolerancia: %.1f px", worstA));
        assertTrue(worstB <= TOLERANCE_PX, String.format("B fora da tolerancia: %.1f px", worstB));
        // no fim, tudo parado
        assertTrue(Episode.speed(Perception.byColor(last, Perception.RED)) < Model.STILL);
        assertTrue(Episode.speed(whiteEnd) < Model.STILL);
    }

    private static void assertContact(Idea contact, String agent, String patient, int frame) {
        assertEquals(agent, contact.get(Collide.AGENT).getValue());
        assertEquals(patient, contact.get("patient").getValue());
        int at = (Integer) contact.get("index").getValue();
        assertTrue(Math.abs(at - frame) <= CONTACT_TOLERANCE_FRAMES,
            String.format("contato %s->%s no frame %d, esperado %d", agent, patient, at, frame));
    }
}
