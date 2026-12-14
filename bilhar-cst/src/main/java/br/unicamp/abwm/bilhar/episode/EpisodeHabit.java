package br.unicamp.abwm.bilhar.episode;

import br.unicamp.abwm.bilhar.perception.Perception;
import br.unicamp.cst.core.entities.Memory;
import br.unicamp.cst.core.entities.MemoryObject;
import br.unicamp.cst.core.entities.Mind;
import br.unicamp.cst.representation.idea.Habit;
import br.unicamp.cst.representation.idea.HabitExecutionerCodelet;
import br.unicamp.cst.representation.idea.Idea;

/**
 * Habit do Observational Episode (F5), executado por um
 * {@link HabitExecutionerCodelet}.
 *
 * <p>Recebe a raiz montada pelo codelet com as entradas: as {@code entities}
 * do frame (memoria ENTITIES) e o {@code episode} do ciclo anterior
 * (memoria EPISODE, realimentada). Acrescenta ao Episode a Situation do
 * frame e devolve uma raiz com o mesmo Episode em {@code episode}, que o
 * codelet grava de volta na memoria. O Episode e um unico objeto que cresce;
 * sem estado proprio no Habit.
 */
public final class EpisodeHabit implements Habit {

    public static final String CODELET = "Episode";
    public static final String HABITS_MEMORY = CODELET + "Habits";
    public static final String MEMORY = "EPISODE";

    @Override
    public Idea exec(Idea root) {
        Idea entities = root.get(Perception.ENTITIES);
        if (entities == null) {
            return null;
        }
        Idea episode = root.get(Episode.EPISODE);
        if (episode == null) {
            episode = Episode.create();
        }
        Episode.append(episode, entities);
        Idea out = new Idea("root", "");
        out.add(episode);
        return out;
    }

    /**
     * Liga o Episode numa Mind: memorias {@value #HABITS_MEMORY} (com este
     * habit) e {@value #MEMORY}, e um HabitExecutionerCodelet chamado
     * {@value #CODELET} com entradas ENTITIES e EPISODE e saida EPISODE, em
     * publish/subscribe sobre ENTITIES: roda a cada frame percebido.
     */
    public static HabitExecutionerCodelet install(Mind mind, Memory entities) {
        MemoryObject habits = mind.createMemoryObject(HABITS_MEMORY);
        Idea habit = new Idea("EpisodeHabit");
        habit.setValue(new EpisodeHabit());
        habit.setScope(2);
        habits.setI(habit);
        MemoryObject episode = mind.createMemoryObject(MEMORY);
        HabitExecutionerCodelet codelet = new HabitExecutionerCodelet(CODELET);
        codelet.addInput(habits);
        codelet.addInput(entities);
        codelet.addInput(episode);
        codelet.addOutput(episode);
        codelet.setIsMemoryObserver(true);
        entities.addMemoryObserver(codelet);
        mind.insertCodelet(codelet);
        return codelet;
    }
}
