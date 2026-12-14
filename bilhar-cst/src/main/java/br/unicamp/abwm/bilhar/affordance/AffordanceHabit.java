package br.unicamp.abwm.bilhar.affordance;

import br.unicamp.abwm.bilhar.episode.Episode;
import br.unicamp.abwm.bilhar.perception.Perception;
import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.cst.core.entities.Memory;
import br.unicamp.cst.core.entities.MemoryObject;
import br.unicamp.cst.core.entities.Mind;
import br.unicamp.cst.representation.idea.Habit;
import br.unicamp.cst.representation.idea.HabitExecutionerCodelet;
import br.unicamp.cst.representation.idea.Idea;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Habit das affordances (F6), executado por um {@link HabitExecutionerCodelet}
 * a cada Situation nova do Observational Episode: diz que affordances
 * agiram nela, ao vivo, com os parametros estimados das Situations vistas
 * ate ali ({@link Model#estimateSoFar}).
 *
 * <p>Recebe a raiz com o {@code episode} (memoria EPISODE) e devolve uma raiz
 * com {@code affordances}, que o codelet grava na memoria {@value #MEMORY}:
 * <ul>
 * <li>{@code index} e o Link {@code situation} para a Situation do frame;</li>
 * <li>para cada Entity em que alguma affordance agiu, um Link com o nome da
 * Entity, apontando para ela, com os Habits pendurados: {@code Move} se ela
 * anda acima de {@link Model#STILL}; {@code Collide} se um contato com ela
 * como paciente foi reconhecido nesta Situation, com o Link {@code agent} e o
 * {@code index} da Situation do contato (a tabela so e reconhecida uma
 * Situation depois).</li>
 * </ul>
 * Sem affordance nenhuma, so {@code index} e {@code situation}. Sem estado
 * proprio no Habit; as Ideas nascem na thread de quem escreveu em EPISODE, a
 * do sensor (bug F).
 */
public final class AffordanceHabit implements Habit {

    public static final String CODELET = "Affordance";
    public static final String HABITS_MEMORY = CODELET + "Habits";
    public static final String MEMORY = "AFFORDANCES";
    public static final String ROOT = "affordances";
    public static final String SITUATION = "situation";

    @Override
    public Idea exec(Idea root) {
        Idea episode = root.get(Episode.EPISODE);
        if (episode == null) {
            return null;
        }
        List<Idea> situations = Episode.situations(episode);
        int k = situations.size() - 1;
        Idea situation = situations.get(k);
        List<Model.Contact> contacts = new ArrayList<>();
        Model model = Model.estimateSoFar(situations, null, contacts, new LinkedHashMap<>());

        Idea out = new Idea(ROOT, "", 0);
        out.add(new Idea(CameraSensorCodelet.INDEX, Episode.index(situation), 1));
        out.add(new Idea(SITUATION, situation, 2));
        for (Idea e : Episode.entities(situation)) {
            String color = (String) e.get(Perception.COLOR).getValue();
            List<Idea> habits = new ArrayList<>();
            if (Affordances.moves(color) && Episode.speed(e) > Model.STILL) {
                habits.add(Affordances.move(e, model));
            }
            for (Model.Contact c : contacts) {
                if (c.recognized() != k || !c.patient().equals(color)) {
                    continue;
                }
                // o taco some no impacto: o agente e a ultima Entity daquela cor, ate tres Situations antes do contato
                Idea agent = null;
                for (int back = 0; agent == null && back <= 3 && c.situation() - back >= 0; back++) {
                    agent = Perception.byColor(situations.get(c.situation() - back), c.agent());
                }
                Idea collide = Affordances.collide(e, model, agent);
                collide.add(new Idea(CameraSensorCodelet.INDEX, Episode.index(situations.get(c.situation())), 1));
                habits.add(collide);
            }
            if (!habits.isEmpty()) {
                Idea owner = new Idea(e.getName(), e, 2);
                habits.forEach(owner::add);
                out.add(owner);
            }
        }
        Idea result = new Idea("root", "");
        result.add(out);
        return result;
    }

    /** Situation do frame a que um {@code affordances} se refere. */
    public static Idea situation(Idea affordances) {
        return (Idea) affordances.get(SITUATION).getValue();
    }

    /** Os Links para as Entities em que alguma affordance agiu (vazio se nenhuma). */
    public static List<Idea> owners(Idea affordances) {
        List<Idea> out = new ArrayList<>();
        for (Idea c : affordances.getL()) {
            if (c.getType() == 2 && !SITUATION.equals(c.getName())) {
                out.add(c);
            }
        }
        return out;
    }

    /**
     * Liga as affordances numa Mind: memorias {@value #HABITS_MEMORY} (com este
     * habit) e {@value #MEMORY}, e um HabitExecutionerCodelet chamado
     * {@value #CODELET} com entrada EPISODE e saida {@value #MEMORY}, em
     * publish/subscribe sobre EPISODE: roda a cada Situation nova.
     */
    public static HabitExecutionerCodelet install(Mind mind, Memory episode) {
        MemoryObject habits = mind.createMemoryObject(HABITS_MEMORY);
        Idea habit = new Idea("AffordanceHabit");
        habit.setValue(new AffordanceHabit());
        habit.setScope(2);
        habits.setI(habit);
        MemoryObject affordances = mind.createMemoryObject(MEMORY);
        HabitExecutionerCodelet codelet = new HabitExecutionerCodelet(CODELET);
        codelet.addInput(habits);
        codelet.addInput(episode);
        codelet.addOutput(affordances);
        codelet.setIsMemoryObserver(true);
        episode.addMemoryObserver(codelet);
        mind.insertCodelet(codelet);
        return codelet;
    }
}
