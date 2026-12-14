package br.unicamp.abwm.bilhar.perception;

import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.cst.core.entities.Memory;
import br.unicamp.cst.core.entities.MemoryObject;
import br.unicamp.cst.core.entities.Mind;
import br.unicamp.cst.representation.idea.Habit;
import br.unicamp.cst.representation.idea.HabitExecutionerCodelet;
import br.unicamp.cst.representation.idea.Idea;

/**
 * Habit de percepcao (F4), executado por um {@link HabitExecutionerCodelet}.
 *
 * <p>Recebe a Idea {@code root} montada pelo codelet com as entradas: o
 * {@code frame} da memoria CAMERA e, do ciclo anterior, as {@code entities}
 * da memoria ENTITIES (a saida realimentada como entrada, para manter a
 * identidade). Devolve uma raiz com um unico filho {@code entities}, que o
 * codelet grava na memoria de mesmo nome. Sem estado proprio.
 */
public final class PerceptionHabit implements Habit {

    /** Nome do codelet; a memoria de habits precisa se chamar {@code <nome>Habits}. */
    public static final String CODELET = "Perception";
    public static final String HABITS_MEMORY = CODELET + "Habits";
    public static final String MEMORY = "ENTITIES";

    @Override
    public Idea exec(Idea root) {
        Idea frame = root.get(CameraSensorCodelet.FRAME);
        if (frame == null || !(frame.getValue() instanceof int[][])) {
            return null;
        }
        Idea previous = root.get(Perception.ENTITIES);
        Idea out = new Idea("root", "");
        out.add(Perception.perceive(frame, previous));
        return out;
    }

    /**
     * Liga a percepcao numa Mind: cria as memorias {@value #HABITS_MEMORY}
     * (com este habit) e {@value #MEMORY}, e um HabitExecutionerCodelet
     * chamado {@value #CODELET} com entradas CAMERA e ENTITIES e saida
     * ENTITIES, em modo publish/subscribe: roda a cada frame publicado.
     */
    public static HabitExecutionerCodelet install(Mind mind, Memory camera) {
        MemoryObject habits = mind.createMemoryObject(HABITS_MEMORY);
        Idea habit = new Idea("PerceptionHabit");
        habit.setValue(new PerceptionHabit());
        habit.setScope(2);
        habits.setI(habit);
        MemoryObject entities = mind.createMemoryObject(MEMORY);
        HabitExecutionerCodelet codelet = new HabitExecutionerCodelet(CODELET);
        codelet.addInput(habits);
        codelet.addInput(camera);
        codelet.addInput(entities);
        codelet.addOutput(entities);
        codelet.setIsMemoryObserver(true);
        camera.addMemoryObserver(codelet);
        mind.insertCodelet(codelet);
        return codelet;
    }
}
