package br.unicamp.abwm.bilhar.causal;

import br.unicamp.abwm.bilhar.affordance.Affordances;
import br.unicamp.abwm.bilhar.affordance.Collide;
import br.unicamp.abwm.bilhar.affordance.Model;
import br.unicamp.abwm.bilhar.affordance.Move;
import br.unicamp.abwm.bilhar.episode.Episode;
import br.unicamp.abwm.bilhar.perception.Perception;
import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.cst.representation.idea.Idea;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Do Observational Episode aos Causal Episodes (F7, Figuras 29 a 31 do
 * artigo): recorta as Situations numa cadeia de Causal Episodes e monta as
 * Ideas.
 *
 * <p>Recorte (regra do plano: um Causal Episode novo comeca quando a
 * velocidade de uma Entity muda):
 * <ul>
 * <li>cada contato que a estimativa da F6 reconhece ({@link Model.Contact})
 * e um Causal Episode de {@code Collide} do paciente, com intervencao
 * instantanea: Triggering Situation a anterior ao contato, Terminal Situation
 * a primeira em que a mudanca de velocidade aparece;</li>
 * <li>cada trecho em que uma Entity com Move ({@link Affordances#moves}) anda,
 * fora desses contatos, e um Causal Episode de {@code Move} dela mesma. O
 * trecho comeca quando a velocidade passa de {@link Model#STILL}, ou logo
 * depois de um contato com ela se ja estiver acima de {@link #REST}, e so
 * termina quando ela cai a {@link #REST} ou menos (a Entity parou de fato),
 * ou quando a Entity some ou entra num contato; precisa passar de
 * {@link Model#STILL} em algum momento; trechos separados por ate
 * {@link #GAP} Situations sem contato no meio sao um so; sem contato que o
 * cause, precisa de pelo menos {@link #MIN_FRAMES} Situations. Triggering Situation a anterior ao trecho,
 * Terminal Situation a primeira depois dele. Se ate {@link #GAP} Situations
 * antes do trecho terminou um contato com a Entity, e autointervencao (ela e
 * agente e paciente) e a Triggering Situation e o fim desse contato; senao, o
 * agente e externo, fora da imagem, e a intervencao dura o intervalo. Se o
 * trecho termina num contato, a outra Entity do contato e o
 * {@code participant}: a que define a Terminal Situation (no artigo, B no
 * terceiro episodio, a borda no quinto).</li>
 * </ul>
 * Um Causal Episode ainda em curso na ultima Situation nao tem Terminal
 * Situation. Nada aqui sabe de bola A, B ou taco pelo nome: so cores e
 * velocidades das Entities percebidas.
 */
public final class CausalEpisodes {

    public static final String ROOT = "causal";
    public static final String EPISODE = "causalEpisode";
    public static final String CATEGORY = "CausalEpisode";
    public static final String INTERVENTION = "Intervention";
    public static final String AGENT = "agent";
    public static final String PATIENT = "patient";
    public static final String TRIGGERING = "triggering";
    public static final String TERMINAL = "terminal";
    public static final String KIND = "kind";
    public static final String COUNT = "count";
    /** Link da raiz para a ultima Situation, a do frame em que a cadeia foi refeita. */
    public static final String SITUATION = "situation";
    /** Intervencao instantanea: um contato. */
    public static final String INSTANT = "instant";
    /** Intervencao que dura um intervalo: o agente externo empurrando. */
    public static final String INTERVAL = "interval";
    /** Autointervencao: a Entity executa o proprio Move. */
    public static final String AUTO = "auto";
    /** Agente que nao esta na imagem (o jogador). */
    public static final String EXTERNAL = "external";
    /** Entity que so define a Terminal Situation de um Move (artigo, episodio 3). */
    public static final String PARTICIPANT = "participant";

    /** Velocidade (px/s) a partir da qual uma Entity que andava conta como parada ({@link Model#REST}). */
    public static final double REST = Model.REST;
    /** Situations minimas de um trecho de movimento: um frame so e ruido. */
    public static final int MIN_FRAMES = 2;
    /** Situations de folga entre o fim de um contato e o comeco do Move que ele causou. */
    public static final int GAP = 3;
    /** Cores que a percepcao produz; as que andam sao as com Move na F6. */
    static final String[] COLORS = {Perception.STICK, Perception.RED, Perception.WHITE, Perception.BORDER};

    /**
     * Um Causal Episode recortado, em posicoes da lista de Situations.
     * {@code agent} e a cor do agente, ou nulo para o agente externo;
     * {@code participant} e a cor da Entity que define a Terminal Situation de
     * um Move que termina num contato, ou nulo; {@code terminal} e -1 enquanto
     * o episodio esta em curso.
     */
    public record Step(String affordance, String agent, String patient, String kind, int triggering, int terminal,
                       String participant) {
        public boolean open() {
            return terminal < 0;
        }
    }

    private CausalEpisodes() {
    }

    /** Recorta a cadeia, em ordem de Triggering Situation. */
    public static List<Step> segment(List<Idea> situations, List<Model.Contact> contacts) {
        int n = situations.size();
        List<Step> steps = new ArrayList<>();
        List<Step> collides = new ArrayList<>();
        for (Model.Contact c : contacts) {
            collides.add(new Step(Collide.NAME, c.agent(), c.patient(), INSTANT, Math.max(0, c.situation() - 1),
                c.recognized(), null));
        }
        steps.addAll(collides);

        for (String color : COLORS) {
            if (!Affordances.moves(color)) {
                continue;
            }
            boolean[] inContact = new boolean[n];
            for (Step c : collides) {
                if (involves(c, color)) {
                    for (int p = c.triggering(); p <= c.terminal() && p < n; p++) {
                        inContact[p] = true;
                    }
                }
            }
            // trechos: comeca acima de STILL, ou logo depois de um contato com ela ja acima de REST
            // (continua o movimento que o contato deu); segue enquanto estiver acima de REST
            List<int[]> runs = new ArrayList<>();
            int s = -1;
            double peak = 0;
            for (int p = 0; p <= n; p++) {
                // -1: fora da imagem, dentro de um contato ou depois da ultima Situation
                double v = p < n && !inContact[p] ? speed(situations.get(p), color) : -1;
                if (s < 0) {
                    boolean resume = p > 0 && v > REST && contactEndsAt(collides, color, p - 1);
                    if (v > Model.STILL || resume) {
                        s = p;
                        peak = v;
                    }
                } else if (v <= REST) {
                    runs.add(new int[] {s, p - 1, peak > Model.STILL ? 1 : 0});
                    s = -1;
                } else {
                    peak = Math.max(peak, v);
                }
            }
            // trechos da mesma Entity separados por ate GAP Situations, sem contato no meio, sao um so
            // (a ponta do taco, quantizada, anda 0 ou 1 px por frame no comeco de uma tacada fraca)
            List<int[]> merged = new ArrayList<>();
            for (int[] r : runs) {
                int[] last = merged.isEmpty() ? null : merged.get(merged.size() - 1);
                if (last != null && r[0] - last[1] - 1 <= GAP && !contactBetween(collides, color, last[1], r[0])) {
                    last[1] = r[1];
                    last[2] = Math.max(last[2], r[2]);
                } else {
                    merged.add(r);
                }
            }
            for (int[] r : merged) {
                // um Move passa de STILL em algum momento: o residuo lento depois de um contato nao conta
                if (r[2] == 0) {
                    continue;
                }
                Step move = move(color, r[0], r[1], n, collides);
                if (move != null) {
                    steps.add(move);
                }
            }
        }
        // Causal Episodes que comecam na mesma Situation sao simultaneos: entre eles a ordem nao diz nada
        // sobre causa, e a mesma regra para a cadeia observada e a prevista (o contato antes do movimento,
        // depois pela Entity paciente) evita que a duracao de cada um troque a ordem entre as duas (Adicional)
        steps.sort(Comparator.comparingInt(Step::triggering).thenComparing(Step::affordance)
            .thenComparing(Step::patient).thenComparingInt(st -> st.open() ? Integer.MAX_VALUE : st.terminal()));
        return steps;
    }

    /** Algum contato com a Entity termina na Situation {@code p}? */
    private static boolean contactEndsAt(List<Step> collides, String color, int p) {
        for (Step c : collides) {
            if (involves(c, color) && c.terminal() == p) {
                return true;
            }
        }
        return false;
    }

    /** Algum contato com a Entity entre as Situations {@code from} e {@code to}? */
    private static boolean contactBetween(List<Step> collides, String color, int from, int to) {
        for (Step c : collides) {
            if (involves(c, color) && c.terminal() >= from && c.triggering() <= to) {
                return true;
            }
        }
        return false;
    }

    /** O Move de um trecho [s, e] de movimento, ou nulo se for ruido (curto e sem contato que o cause). */
    private static Step move(String color, int s, int e, int n, List<Step> collides) {
        // causa: o contato com a Entity que terminou mais perto antes do trecho, dentro da folga
        Step cause = null;
        for (Step c : collides) {
            if (involves(c, color) && c.terminal() <= s - 1 && c.terminal() >= s - 1 - GAP
                && (cause == null || c.terminal() > cause.terminal())) {
                cause = c;
            }
        }
        if (cause == null && e - s + 1 < MIN_FRAMES) {
            return null;
        }
        int terminal = e + 1 < n ? e + 1 : -1;
        // participante: a outra Entity do contato em que o trecho termina
        String participant = null;
        for (Step c : collides) {
            if (terminal >= 0 && c.triggering() == terminal && involves(c, color)) {
                participant = color.equals(c.agent()) ? c.patient() : c.agent();
            }
        }
        return cause != null
            ? new Step(Move.NAME, color, color, AUTO, cause.terminal(), terminal, participant)
            : new Step(Move.NAME, null, color, INTERVAL, Math.max(0, s - 1), terminal, participant);
    }

    private static boolean involves(Step collide, String color) {
        return color.equals(collide.agent()) || color.equals(collide.patient());
    }

    private static double speed(Idea situation, String color) {
        Idea e = Perception.byColor(situation, color);
        return e == null ? -1 : Episode.speed(e);
    }

    /**
     * Monta a Idea da cadeia: raiz {@value #ROOT} com {@code index} (frame da
     * ultima Situation), o Link {@value #SITUATION} para ela, {@code count} e um {@value #EPISODE}{@code [k]} por
     * Causal Episode (tipo 4, categoria {@value #CATEGORY}, valor com o resumo
     * em texto), cada um com:
     * <ul>
     * <li>{@code agent}: Link para a Entity agente na Triggering Situation, ou
     * para a Idea {@value #EXTERNAL};</li>
     * <li>{@code patient}: Link para a Entity paciente;</li>
     * <li>a affordance: a Idea do Habit {@code Move} ou {@code Collide} do
     * paciente, com os parametros estimados ate aqui (F6);</li>
     * <li>{@code triggering}: Link para a Triggering Situation, categoria
     * {@value #INTERVENTION}, com o {@code kind} da intervencao;</li>
     * <li>{@code terminal}: Link para a Terminal Situation, ausente enquanto o
     * episodio esta em curso;</li>
     * <li>{@value #PARTICIPANT}: num Move que termina num contato, Link para a
     * outra Entity do contato, a que define a Terminal Situation.</li>
     * </ul>
     */
    public static Idea build(List<Idea> situations, Model model, List<Step> steps) {
        // Os filhos entram direto na lista, na ordem em que acontecem: o Idea.add reordena a cada
        // insercao com o IdeaComparator do CST, que se perde com indices entre colchetes (bug C) e
        // embaralhava a cadeia (1, 3, 5, ..., 2, 4). Como as Situations do Episode na F5.
        Idea root = new Idea(ROOT, "", 0);
        Idea external = null;
        for (int k = 0; k < steps.size(); k++) {
            Step st = steps.get(k);
            Idea trig = situations.get(st.triggering());
            Idea patient = entity(situations, st.triggering(), st.patient());
            Idea agent;
            if (st.agent() == null) {
                if (external == null) {
                    external = new Idea(EXTERNAL, "agente fora da imagem: a Entity comeca a andar sem contato", 0);
                }
                agent = external;
            } else {
                agent = entity(situations, st.triggering(), st.agent());
            }
            Idea ce = new Idea(EPISODE + "[" + (k + 1) + "]", describe(situations, st), 4, CATEGORY, 1.0, 0.5);
            // as partes na ordem da Figura 30: agente, paciente, affordance, Triggering e Terminal Situation
            // (Links so para Entities achadas: uma que sumiu por mais de tres Situations fica sem Link)
            if (agent != null) {
                ce.getL().add(new Idea(AGENT, agent, 2));
            }
            if (patient != null) {
                ce.getL().add(new Idea(PATIENT, patient, 2));
                Idea habit;
                if (Collide.NAME.equals(st.affordance())) {
                    habit = Affordances.collide(patient, model, agent == external ? null : agent);
                    // o agente ja esta no Causal Episode; o Habit fica so com os parametros
                    habit.getL().removeIf(c -> Collide.AGENT.equals(c.getName()));
                } else {
                    habit = Affordances.move(patient, model);
                }
                ce.getL().add(habit);
            }
            Idea triggering = new Idea(TRIGGERING, trig, 2, INTERVENTION, 1.0, 0.5);
            triggering.add(new Idea(KIND, st.kind(), 1));
            ce.getL().add(triggering);
            if (!st.open()) {
                ce.getL().add(new Idea(TERMINAL, situations.get(st.terminal()), 2));
                Idea participant = st.participant() == null ? null : entity(situations, st.terminal(), st.participant());
                if (participant != null) {
                    ce.getL().add(new Idea(PARTICIPANT, participant, 2));
                }
            }
            root.getL().add(ce);
        }
        root.getL().add(new Idea(COUNT, steps.size(), 1));
        root.getL().add(new Idea(CameraSensorCodelet.INDEX, Episode.index(situations.get(situations.size() - 1)), 1));
        root.getL().add(new Idea(SITUATION, situations.get(situations.size() - 1), 2));
        return root;
    }


    /** Resumo em texto: "external -> stick.Move (interval), 15-30"; em curso, "38-...". */
    public static String describe(List<Idea> situations, Step st) {
        return String.format("%s -> %s.%s (%s), %d-%s", st.agent() == null ? EXTERNAL : st.agent(), st.patient(),
            st.affordance(), st.kind(), Episode.index(situations.get(st.triggering())),
            st.open() ? "..." : String.valueOf(Episode.index(situations.get(st.terminal()))));
    }

    /** A Entity da cor na Situation dada ou, se ela sumiu (o taco no impacto), ate tres Situations antes. */
    static Idea entity(List<Idea> situations, int position, String color) {
        for (int back = 0; back <= 3 && position - back >= 0; back++) {
            Idea e = Perception.byColor(situations.get(position - back), color);
            if (e != null) {
                return e;
            }
        }
        return null;
    }

    /** Os Causal Episodes de uma raiz {@value #ROOT}, na ordem. */
    public static List<Idea> episodes(Idea root) {
        List<Idea> out = new ArrayList<>();
        for (Idea c : root.getL()) {
            if (CATEGORY.equals(c.getCategory())) {
                out.add(c);
            }
        }
        out.sort(Comparator.comparingInt(CausalEpisodes::number));
        return out;
    }

    /** O k de {@code causalEpisode[k]}. */
    public static int number(Idea causalEpisode) {
        String n = causalEpisode.getName();
        return Integer.parseInt(n.substring(n.indexOf('[') + 1, n.indexOf(']')));
    }
}
