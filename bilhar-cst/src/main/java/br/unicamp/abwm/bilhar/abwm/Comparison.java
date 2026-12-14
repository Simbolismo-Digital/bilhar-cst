package br.unicamp.abwm.bilhar.abwm;

import br.unicamp.abwm.bilhar.affordance.Move;
import br.unicamp.abwm.bilhar.causal.CausalEpisodes;
import br.unicamp.abwm.bilhar.episode.Episode;
import br.unicamp.abwm.bilhar.perception.Perception;
import br.unicamp.cst.representation.idea.Idea;
import java.util.ArrayList;
import java.util.List;

/**
 * Previsao contra realidade (F8). A realidade e o que a camera viu: o
 * Observational Episode percebido e a cadeia que a F7 le dele. A verdade de
 * campo do simulador nao entra.
 *
 * <ul>
 * <li>Cadeia: os Causal Episodes previstos e observados sao alinhados pela
 * maior subsequencia comum de (affordance, agente, paciente), na ordem; cada
 * linha diz se o par bate e a diferenca, em frames, das Triggering e
 * Terminal Situations. Um Causal Episode so de um lado fica sem par.</li>
 * <li>Posicoes: erro (px) de A e de B a cada frame que existe nos dois
 * Episodes, na posicao final (ultima Situation de cada um, com tudo parado) e
 * o frame em que cada bola para.</li>
 * </ul>
 *
 * @param rows        uma linha por Causal Episode, alinhada
 * @param matched     quantos Causal Episodes previstos tem par na realidade
 * @param predicted   quantos foram previstos
 * @param observed    quantos foram observados
 * @param meanA       erro medio de posicao de A nos frames comuns, px
 * @param meanB       erro medio de B, px
 * @param maxA        pior erro de A, px
 * @param maxB        pior erro de B, px
 * @param finalA      distancia entre a posicao final prevista e a observada de A, px
 * @param finalB      idem para B
 * @param stopA       frame em que A para: {previsto, observado}, -1 se nao para
 * @param stopB       idem para B
 */
public record Comparison(List<Row> rows, int matched, int predicted, int observed,
                         double meanA, double meanB, double maxA, double maxB, double finalA, double finalB,
                         int[] stopA, int[] stopB) {

    /** Uma linha da comparacao da cadeia; {@code predicted} ou {@code observed} podem faltar. */
    public record Row(String predicted, String observed, boolean match, String triggeringDelta, String terminalDelta) { }

    public static Comparison of(List<Idea> predSits, List<CausalEpisodes.Step> pred,
                                List<Idea> obsSits, List<CausalEpisodes.Step> obs) {
        // maior subsequencia comum por (affordance, agente, paciente)
        int p = pred.size();
        int o = obs.size();
        int[][] lcs = new int[p + 1][o + 1];
        for (int i = p - 1; i >= 0; i--) {
            for (int j = o - 1; j >= 0; j--) {
                lcs[i][j] = key(pred.get(i)).equals(key(obs.get(j))) ? lcs[i + 1][j + 1] + 1 : Math.max(lcs[i + 1][j], lcs[i][j + 1]);
            }
        }
        List<Row> rows = new ArrayList<>();
        int i = 0;
        int j = 0;
        int matched = 0;
        while (i < p || j < o) {
            if (i < p && j < o && key(pred.get(i)).equals(key(obs.get(j)))) {
                CausalEpisodes.Step a = pred.get(i++);
                CausalEpisodes.Step b = obs.get(j++);
                matched++;
                rows.add(new Row(label(predSits, a), label(obsSits, b), true,
                    delta(predSits, a.triggering(), obsSits, b.triggering()),
                    a.open() || b.open() ? "-" : delta(predSits, a.terminal(), obsSits, b.terminal())));
            } else if (j < o && (i >= p || lcs[i][j + 1] >= lcs[i + 1][j])) {
                rows.add(new Row("", label(obsSits, obs.get(j++)), false, "-", "-"));
            } else {
                rows.add(new Row(label(predSits, pred.get(i++)), "", false, "-", "-"));
            }
        }

        // posicoes nos frames comuns (mesma posicao na lista: os dois comecam na Situation inicial)
        int n = Math.min(predSits.size(), obsSits.size());
        double sumA = 0;
        double sumB = 0;
        double maxA = 0;
        double maxB = 0;
        int countA = 0;
        int countB = 0;
        for (int k = 0; k < n; k++) {
            double ea = error(predSits.get(k), obsSits.get(k), Perception.RED);
            double eb = error(predSits.get(k), obsSits.get(k), Perception.WHITE);
            if (ea >= 0) {
                sumA += ea;
                maxA = Math.max(maxA, ea);
                countA++;
            }
            if (eb >= 0) {
                sumB += eb;
                maxB = Math.max(maxB, eb);
                countB++;
            }
        }
        Idea predLast = predSits.get(predSits.size() - 1);
        Idea obsLast = obsSits.get(obsSits.size() - 1);
        return new Comparison(rows, matched, p, o,
            countA == 0 ? 0 : sumA / countA, countB == 0 ? 0 : sumB / countB, maxA, maxB,
            error(predLast, obsLast, Perception.RED), error(predLast, obsLast, Perception.WHITE),
            new int[] {stop(predSits, pred, Perception.RED), stop(obsSits, obs, Perception.RED)},
            new int[] {stop(predSits, pred, Perception.WHITE), stop(obsSits, obs, Perception.WHITE)});
    }

    /** A cadeia prevista e a observada sao a mesma sequencia de (affordance, agente, paciente)? */
    public boolean sameChain() {
        return matched == predicted && matched == observed;
    }

    /** Resumo em linhas de texto. */
    public List<String> summary() {
        List<String> out = new ArrayList<>();
        out.add(String.format("cadeia: %d de %d Causal Episodes previstos batem com os %d observados%s",
            matched, predicted, observed, sameChain() ? " (a mesma sequencia)" : ""));
        out.add(String.format("posicao de A: erro medio %.1f px, pior %.1f px, final %.1f px", meanA, maxA, finalA));
        out.add(String.format("posicao de B: erro medio %.1f px, pior %.1f px, final %.1f px", meanB, maxB, finalB));
        out.add(String.format("A para no frame %s previsto, %s observado; B para no %s previsto, %s observado",
            frame(stopA[0]), frame(stopA[1]), frame(stopB[0]), frame(stopB[1])));
        return out;
    }

    private static String frame(int f) {
        return f < 0 ? "-" : String.valueOf(f);
    }

    static String key(CausalEpisodes.Step s) {
        return s.affordance() + "|" + s.agent() + "|" + s.patient();
    }

    static String label(List<Idea> sits, CausalEpisodes.Step s) {
        return CausalEpisodes.describe(sits, s);
    }

    private static String delta(List<Idea> a, int pa, List<Idea> b, int pb) {
        int d = Episode.index(a.get(pa)) - Episode.index(b.get(pb));
        return (d > 0 ? "+" : "") + d;
    }

    /** Distancia (px) entre a Entity da cor nas duas Situations, ou -1 se falta em alguma. */
    public static double error(Idea a, Idea b, String color) {
        Idea ea = Perception.byColor(a, color);
        Idea eb = Perception.byColor(b, color);
        return ea == null || eb == null ? -1 : Math.hypot(Perception.x(ea) - Perception.x(eb), Perception.y(ea) - Perception.y(eb));
    }

    /** Frame em que a bola para: a Terminal Situation do ultimo Move dela, -1 se ainda anda ou nunca andou. */
    static int stop(List<Idea> sits, List<CausalEpisodes.Step> chain, String color) {
        int at = -1;
        for (CausalEpisodes.Step s : chain) {
            if (Move.NAME.equals(s.affordance()) && color.equals(s.patient())) {
                at = s.open() ? -1 : Episode.index(sits.get(s.terminal()));
            }
        }
        return at;
    }
}
