package br.unicamp.abwm.bilhar.abwm;

import br.unicamp.abwm.bilhar.affordance.Model;
import br.unicamp.abwm.bilhar.causal.CausalEpisodes;
import br.unicamp.abwm.bilhar.episode.Episode;
import br.unicamp.cst.representation.idea.Idea;
import java.util.List;

/**
 * Previsao do ABWM (F8): dada so a Situation inicial, o modelo aprendido (as
 * Entities e affordances descobertas na F6) e a intervencao escolhida, roda os
 * Habits para a frente ate tudo parar e reescreve o Episode imaginado como
 * cadeia de Causal Episodes, com as mesmas regras com que a F7 le a realidade.
 *
 * @param episode   o Observational Episode imaginado (uma Situation por passo de 1/fps)
 * @param chain     a cadeia de Causal Episodes prevista
 * @param model     o modelo com a intervencao aplicada
 */
public record Prediction(Idea episode, List<CausalEpisodes.Step> chain, Model model) {

    /** Passos parados no fim, para a cadeia ver que tudo parou. */
    static final int TAIL = 3;

    /** Preve a partir da Situation inicial, a {@code fps} Situations por segundo, ate {@code maxSeconds}. */
    public static Prediction of(Idea initial, Model learned, Intervention intervention, double fps, double maxSeconds) {
        Model model = intervention.apply(learned);
        Simulation sim = new Simulation(initial, model, intervention.start());
        sim.runUntilRest(1.0 / fps, TAIL, (int) Math.ceil(maxSeconds * fps));
        List<Idea> situations = Episode.situations(sim.episode());
        List<CausalEpisodes.Step> chain = CausalEpisodes.segment(situations, Model.contacts(situations));
        return new Prediction(sim.episode(), chain, model);
    }

    public List<Idea> situations() {
        return Episode.situations(episode);
    }
}
