package br.unicamp.abwm.bilhar.causal;

import br.unicamp.abwm.bilhar.affordance.Model;
import br.unicamp.abwm.bilhar.episode.Episode;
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
 * Habit dos Causal Episodes (F7), executado por um
 * {@link HabitExecutionerCodelet} a cada Situation nova: le o Observational
 * Episode (memoria EPISODE) e o reescreve como cadeia de Causal Episodes
 * ({@link CausalEpisodes}), publicada na memoria {@value #MEMORY}. Ao vivo:
 * a cadeia e refeita do Episode inteiro a cada frame, com o que ja foi visto;
 * o ultimo Causal Episode pode estar em curso, e um contato reconhecido
 * depois (a tabela) fecha o Move que vinha antes dele. Sem estado proprio no
 * Habit; as Ideas nascem na thread de quem escreveu em EPISODE, a do sensor
 * (bug F).
 */
public final class CausalHabit implements Habit {

    public static final String CODELET = "Causal";
    public static final String HABITS_MEMORY = CODELET + "Habits";
    public static final String MEMORY = "CAUSAL";

    @Override
    public Idea exec(Idea root) {
        Idea episode = root.get(Episode.EPISODE);
        if (episode == null) {
            return null;
        }
        List<Idea> situations = Episode.situations(episode);
        List<Model.Contact> contacts = new ArrayList<>();
        Model model = Model.estimateSoFar(situations, null, contacts, new LinkedHashMap<>());
        Idea out = CausalEpisodes.build(situations, model, CausalEpisodes.segment(situations, contacts));
        Idea result = new Idea("root", "");
        result.add(out);
        return result;
    }

    /**
     * Liga os Causal Episodes numa Mind: memorias {@value #HABITS_MEMORY} (com
     * este habit) e {@value #MEMORY}, e um HabitExecutionerCodelet chamado
     * {@value #CODELET} com entrada EPISODE e saida {@value #MEMORY}, em
     * publish/subscribe sobre EPISODE: roda a cada Situation nova.
     */
    public static HabitExecutionerCodelet install(Mind mind, Memory episode) {
        MemoryObject habits = mind.createMemoryObject(HABITS_MEMORY);
        Idea habit = new Idea("CausalHabit");
        habit.setValue(new CausalHabit());
        habit.setScope(2);
        habits.setI(habit);
        MemoryObject causal = mind.createMemoryObject(MEMORY);
        HabitExecutionerCodelet codelet = new HabitExecutionerCodelet(CODELET);
        codelet.addInput(habits);
        codelet.addInput(episode);
        codelet.addOutput(causal);
        codelet.setIsMemoryObserver(true);
        episode.addMemoryObserver(codelet);
        mind.insertCodelet(codelet);
        return codelet;
    }
}
