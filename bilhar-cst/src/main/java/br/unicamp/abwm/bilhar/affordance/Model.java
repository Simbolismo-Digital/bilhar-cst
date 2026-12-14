package br.unicamp.abwm.bilhar.affordance;

import br.unicamp.abwm.bilhar.episode.Episode;
import br.unicamp.abwm.bilhar.perception.Perception;
import br.unicamp.cst.representation.idea.Idea;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;

/**
 * Parametros dos Habits Move e Collide, estimados do proprio Observational
 * Episode (em pixels e segundos), nunca copiados do simulador nem da verdade
 * de campo.
 *
 * <ul>
 * <li>{@code slideDeceleration}: queda de velocidade logo depois de uma
 * colisao (bola deslizando), ajuste linear de v(t) nos trechos em que a
 * velocidade cai rapido;</li>
 * <li>{@code rollDeceleration}: queda de velocidade no rolamento, ajuste nos
 * trechos longos de queda lenta;</li>
 * <li>{@code rollFraction}: fracao da velocidade pos-colisao em que a bola
 * passa de deslizar a rolar;</li>
 * <li>{@code ballGain}: velocidade da bola atingida logo apos a colisao sobre
 * a da bola que bateu logo antes;</li>
 * <li>{@code stickGain}: idem para o taco e a primeira bola;</li>
 * <li>{@code stickAcceleration}: aceleracao da ponta do taco na tacada;</li>
 * <li>{@code restitutionNormal} e {@code restitutionTangent}: fatores da
 * velocidade normal e tangencial na tabela;</li>
 * <li>{@code cushionInset}: distancia da borda do pano a linha onde o centro
 * da bola inverte o movimento, menos o raio.</li>
 * </ul>
 */
public record Model(
        double slideDeceleration, double rollDeceleration, double rollFraction,
        double ballGain, double stickGain, double stickAcceleration,
        double restitutionNormal, double restitutionTangent, double cushionInset) {

    /** Velocidade (px/s) abaixo da qual a Entity conta como parada. */
    public static final double STILL = 20.0;
    /** Queda de velocidade (px/s por segundo) acima da qual uma fase conta como deslizamento. */
    static final double SLIDE_THRESHOLD = 250.0;
    /** Mudanca de direcao (graus) entre dois passos que encerra um trecho de movimento (tabela). */
    static final double TURN_DEGREES = 30.0;

    /**
     * Um contato que a estimativa usou: o agente encostou no paciente, cujo
     * Collide agiu na Situation de posicao {@code situation} no Episode. O
     * contato so e reconhecido na Situation de posicao {@code recognized}: na
     * propria, quando uma bola comeca a andar; na seguinte, na tabela, porque a
     * inversao da velocidade so aparece depois.
     */
    public record Contact(String agent, String patient, int situation, int recognized) {
        @Override
        public String toString() {
            return agent + "->" + patient + "@" + situation;
        }
    }

    /** Estima os parametros de um Episode observado (as Situations com as velocidades da F5). */
    public static Model estimate(Idea episode) {
        return estimate(episode, null, null);
    }

    /** O parametro que nao pode ser estimado e o motivo; serve de excecao e de registro. */
    static final class NotEstimated extends IllegalStateException {
        final String parameter;
        final String why;

        NotEstimated(String parameter, String why) {
            super("parametro " + parameter + " nao pode ser estimado do Episode: " + why);
            this.parameter = parameter;
            this.why = why;
        }
    }

    /**
     * Idem, e preenche, se nao forem nulos: {@code sources}, por cor de
     * Entity, um vetor com uma posicao por Situation dizendo que parametro
     * aquela Situation alimentou (nulo se nenhum); e {@code contacts}, os
     * contatos em que os ganhos e a tabela se apoiaram, na ordem em que foram
     * achados. Serve para ver de que trechos do Episode saiu cada parametro.
     *
     * @throws IllegalStateException se algum parametro nao puder ser estimado
     *         do Episode (por exemplo, B nunca bate na tabela); nenhum valor e
     *         inventado no lugar
     */
    public static Model estimate(Idea episode, Map<String, String[]> sources, List<Contact> contacts) {
        Map<String, String> missing = new LinkedHashMap<>();
        Model model = estimateSoFar(Episode.situations(episode), sources, contacts, missing);
        if (!missing.isEmpty()) {
            Map.Entry<String, String> first = missing.entrySet().iterator().next();
            throw new NotEstimated(first.getKey(), first.getValue());
        }
        return model;
    }

    /**
     * Estima o que der com as Situations vistas ate aqui, para acompanhar a
     * gravacao ao vivo: o parametro que ainda nao pode ser estimado sai NaN e
     * vai para {@code missing} com o motivo; nada e inventado no lugar.
     * {@code sources} e {@code contacts} como em {@link #estimate(Idea, Map, List)}.
     */
    public static Model estimateSoFar(List<Idea> situations, Map<String, String[]> sources, List<Contact> contacts,
                                      Map<String, String> missing) {
        List<double[]> redV = series(situations, Perception.RED);
        List<double[]> whiteV = series(situations, Perception.WHITE);
        List<double[]> stickV = series(situations, Perception.STICK);
        Map<String, String[]> src = sources == null ? new HashMap<>() : sources;
        List<Contact> found = contacts == null ? new ArrayList<>() : contacts;
        Map<String, String> miss = missing == null ? new LinkedHashMap<>() : missing;
        for (String color : new String[] {Perception.RED, Perception.WHITE, Perception.STICK, Perception.BORDER}) {
            src.put(color, new String[situations.size()]);
        }
        if (situations.size() < 2) {
            for (String p : PARAMETERS) {
                miss.put(p, "menos de duas Situations");
            }
            return new Model(Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN,
                Double.NaN, Double.NaN, Double.NaN);
        }
        double dt = Episode.time(situations.get(1)) - Episode.time(situations.get(0));

        List<Double> slideSlopes = new ArrayList<>();
        List<Double> rollSlopes = new ArrayList<>();
        List<Double> fractions = new ArrayList<>();
        for (String color : new String[] {Perception.RED, Perception.WHITE}) {
            List<double[]> v = color.equals(Perception.RED) ? redV : whiteV;
            // Trechos de movimento de cada bola: indices de Situations consecutivas com velocidade > STILL.
            for (List<Integer> run : runs(v)) {
                // O primeiro e o ultimo passo de um trecho sao parciais (o contato cai no meio
                // do intervalo, e a renderizacao atrasa um pouco a fisica): ficam de fora.
                if (run.size() < 4) {
                    continue;
                }
                List<Integer> coreIdx = run.subList(1, run.size() - 1);
                List<Double> core = speeds(v, coreIdx);
                // Duas fases: deslizando (queda rapida) e rolando (queda lenta). O ponto de
                // troca e o que melhor ajusta duas retas; sem troca, o trecho e so uma fase.
                int k = breakpoint(core, dt);
                if (k > 0) {
                    slideSlopes.add(slope(core.subList(0, k), dt));
                    rollSlopes.add(slope(core.subList(k, core.size()), dt));
                    fractions.add(core.get(k) / core.get(0));
                    mark(src, color, coreIdx.subList(0, k), "slideDeceleration");
                    mark(src, color, coreIdx.subList(k, coreIdx.size()), "rollDeceleration");
                    mark(src, color, List.of(coreIdx.get(0), coreIdx.get(k)), "rollFraction");
                } else if (core.size() >= 3) {
                    double whole = slope(core, dt);
                    if (-whole > SLIDE_THRESHOLD) {
                        slideSlopes.add(whole);
                        mark(src, color, coreIdx, "slideDeceleration");
                    } else if (core.size() >= 6) {
                        rollSlopes.add(whole);
                        mark(src, color, coreIdx, "rollDeceleration");
                    }
                }
            }
        }

        // ganhos: velocidade do atingido no primeiro passo cheio sobre a do agente no ultimo passo cheio antes
        double stickGain = attempt("stickGain", miss, () -> gain(stickV, redV, src, found, Perception.STICK, Perception.RED, "stickGain"));
        double ballGain = attempt("ballGain", miss, () -> gain(redV, whiteV, src, found, Perception.RED, Perception.WHITE, "ballGain"));

        // aceleracao do taco: ajuste linear da velocidade da ponta enquanto cresce
        List<Integer> stickRun = new ArrayList<>();
        for (int i = 0; i < stickV.size(); i++) {
            double[] v = stickV.get(i);
            if (v != null && v[2] > STILL) {
                stickRun.add(i);
            }
        }
        double stickAcceleration = Double.NaN;
        if (stickRun.size() < 3) {
            miss.put("stickAcceleration", "o taco anda em menos de tres Situations");
        } else {
            stickAcceleration = slope(speeds(stickV, stickRun), dt);
            mark(src, Perception.STICK, stickRun, "stickAcceleration");
        }

        // tabela: onde a componente normal da velocidade de B inverte o sinal
        double[] cushion;
        try {
            cushion = cushion(situations, whiteV, src, found);
        } catch (NotEstimated e) {
            for (String p : new String[] {"restitutionNormal", "restitutionTangent", "cushionInset"}) {
                miss.put(p, e.why);
            }
            cushion = new double[] {Double.NaN, Double.NaN, Double.NaN};
        }

        double slide = attempt("slideDeceleration", miss, () -> -mean(slideSlopes, "slideDeceleration"));
        double roll = attempt("rollDeceleration", miss, () -> -mean(rollSlopes, "rollDeceleration"));
        double fraction = attempt("rollFraction", miss, () -> mean(fractions, "rollFraction"));
        return new Model(slide, roll, fraction, ballGain, stickGain, stickAcceleration, cushion[0], cushion[1], cushion[2]);
    }

    /** Nomes dos parametros, na ordem do record. */
    public static final List<String> PARAMETERS = List.of("slideDeceleration", "rollDeceleration", "rollFraction",
        "ballGain", "stickGain", "stickAcceleration", "restitutionNormal", "restitutionTangent", "cushionInset");

    private static double attempt(String parameter, Map<String, String> missing, DoubleSupplier f) {
        try {
            return f.getAsDouble();
        } catch (NotEstimated e) {
            missing.put(parameter, e.why);
            return Double.NaN;
        }
    }

    private static void mark(Map<String, String[]> src, String color, List<Integer> indices, String parameter) {
        String[] row = src.get(color);
        for (int i : indices) {
            row[i] = row[i] == null ? parameter : row[i] + ", " + parameter;
        }
    }

    private static List<Double> speeds(List<double[]> v, List<Integer> indices) {
        List<Double> out = new ArrayList<>();
        for (int i : indices) {
            out.add(v.get(i)[2]);
        }
        return out;
    }

    /** Por Situation: {vx, vy, speed} da Entity da cor, ou null se ausente. */
    public static List<double[]> series(List<Idea> situations, String color) {
        List<double[]> out = new ArrayList<>();
        for (Idea s : situations) {
            Idea e = Perception.byColor(s, color);
            out.add(e == null ? null : new double[] {Episode.vx(e), Episode.vy(e), Episode.speed(e)});
        }
        return out;
    }

    /**
     * Trechos de movimento, como listas de indices: velocidades consecutivas
     * acima de STILL; uma mudanca brusca de direcao (tabela) fecha o trecho.
     */
    public static List<List<Integer>> runs(List<double[]> v) {
        List<List<Integer>> out = new ArrayList<>();
        List<Integer> current = null;
        double[] previous = null;
        for (int i = 0; i < v.size(); i++) {
            double[] x = v.get(i);
            if (x != null && x[2] > STILL) {
                // So parte um trecho ja com dois passos: o primeiro passo de um trecho e
                // parcial (o contato cai no meio do intervalo) e a direcao dele e ruidosa.
                if (current != null && current.size() >= 2 && previous != null && turn(previous, x) > Math.toRadians(TURN_DEGREES)) {
                    current = null;
                }
                if (current == null) {
                    current = new ArrayList<>();
                    out.add(current);
                }
                current.add(i);
            } else {
                current = null;
            }
            previous = x;
        }
        return out;
    }

    static double turn(double[] a, double[] b) {
        double d = Math.atan2(b[1], b[0]) - Math.atan2(a[1], a[0]);
        return Math.abs(Math.atan2(Math.sin(d), Math.cos(d)));
    }

    /** Inclinacao (por segundo) do ajuste linear de uma serie amostrada a cada dt. */
    static double slope(List<Double> y, double dt) {
        int n = y.size();
        double sx = 0;
        double sy = 0;
        double sxx = 0;
        double sxy = 0;
        for (int i = 0; i < n; i++) {
            double x = i * dt;
            sx += x;
            sy += y.get(i);
            sxx += x * x;
            sxy += x * y.get(i);
        }
        double d = n * sxx - sx * sx;
        return d == 0 ? 0 : (n * sxy - sx * sy) / d;
    }

    /**
     * Indice em que o trecho passa de deslizar a rolar: o corte que minimiza o
     * residuo de duas retas, com a primeira caindo mais que SLIDE_THRESHOLD e
     * pelo menos duas vezes mais que a segunda; -1 se nao ha duas fases.
     */
    static int breakpoint(List<Double> core, double dt) {
        int best = -1;
        double bestCost = Double.MAX_VALUE;
        for (int k = 3; k <= core.size() - 6; k++) {
            List<Double> first = core.subList(0, k);
            List<Double> second = core.subList(k, core.size());
            double s1 = slope(first, dt);
            double s2 = slope(second, dt);
            if (-s1 <= SLIDE_THRESHOLD || s1 > s2 / 2) {
                continue;
            }
            double cost = residual(first, dt) + residual(second, dt);
            if (cost < bestCost) {
                bestCost = cost;
                best = k;
            }
        }
        return best;
    }

    /** Soma dos quadrados dos residuos do ajuste linear. */
    static double residual(List<Double> y, double dt) {
        int n = y.size();
        double a = slope(y, dt);
        double meanX = (n - 1) * dt / 2;
        double meanY = 0;
        for (double v : y) {
            meanY += v;
        }
        meanY /= n;
        double sse = 0;
        for (int i = 0; i < n; i++) {
            double fit = meanY + a * (i * dt - meanX);
            sse += (y.get(i) - fit) * (y.get(i) - fit);
        }
        return sse;
    }

    static double mean(List<Double> v, String parameter) {
        if (v.isEmpty()) {
            throw notEstimated(parameter, "nenhum trecho de movimento das bolas serve para o ajuste");
        }
        double s = 0;
        for (double x : v) {
            s += x;
        }
        return s / v.size();
    }

    /**
     * Velocidade do paciente no primeiro passo cheio depois de comecar a mover
     * sobre a do agente no ultimo passo cheio em que ele ainda se movia antes
     * (ate tres passos para tras, porque o taco some no impacto).
     */
    static double gain(List<double[]> agent, List<double[]> patient, Map<String, String[]> src, List<Contact> contacts,
                       String agentColor, String patientColor, String parameter) {
        for (int i = 1; i < patient.size(); i++) {
            double[] before = patient.get(i - 1);
            double[] now = patient.get(i);
            if (now != null && now[2] > STILL && (before == null || before[2] <= STILL)) {
                for (int back = 1; back <= 3 && i - back >= 0; back++) {
                    double[] a = agent.get(i - back);
                    if (a != null && a[2] > STILL) {
                        // o Collide do paciente agiu na primeira Situation em que ele aparece andando
                        contacts.add(new Contact(agentColor, patientColor, i, i));
                        // o primeiro passo do paciente e parcial; o ganho usa o seguinte, o primeiro cheio
                        if (i + 1 >= patient.size() || patient.get(i + 1) == null) {
                            throw notEstimated(parameter, patientColor + " ainda nao tem um passo cheio depois do contato");
                        }
                        mark(src, agentColor, List.of(i - back), parameter);
                        mark(src, patientColor, List.of(i + 1), parameter);
                        return patient.get(i + 1)[2] / a[2];
                    }
                }
                throw notEstimated(parameter, patientColor + " comeca a andar sem " + agentColor + " andando nas tres Situations antes");
            }
        }
        throw notEstimated(parameter, patientColor + " nunca comeca a andar");
    }

    /** {restituicao normal, fator tangencial, recuo da linha de contato} na primeira inversao de B. */
    static double[] cushion(List<Idea> situations, List<double[]> whiteV, Map<String, String[]> src, List<Contact> contacts) {
        for (int i = 2; i < whiteV.size() - 1; i++) {
            double[] b = whiteV.get(i - 1);
            double[] a = whiteV.get(i + 1);
            if (b == null || a == null || b[2] <= STILL || a[2] <= STILL) {
                continue;
            }
            boolean flipY = b[1] * a[1] < 0 && Math.abs(b[1]) > Math.abs(b[0]) * 0.3;
            boolean flipX = b[0] * a[0] < 0 && Math.abs(b[0]) > Math.abs(b[1]) * 0.3;
            if (!flipY && !flipX) {
                continue;
            }
            int n = flipY ? 1 : 0;
            int t = 1 - n;
            double en = Math.abs(a[n]) / Math.abs(b[n]);
            double et = Math.abs(b[t]) < 1e-6 ? 1.0 : Math.abs(a[t]) / Math.abs(b[t]);
            // linha de contato: posicao extrema do centro de B em torno da inversao, mais meio passo
            Idea white = Perception.byColor(situations.get(i), Perception.WHITE);
            Idea border = Perception.byColor(situations.get(i), Perception.BORDER);
            if (white == null || border == null || border.get(Perception.INNER) == null) {
                throw notEstimated("cushionInset", "falta B ou o contorno interno da borda na Situation " + i);
            }
            double pos = n == 1 ? Perception.y(white) : Perception.x(white);
            double dt = Episode.time(situations.get(i)) - Episode.time(situations.get(i - 1));
            double extreme = pos + Math.signum(b[n]) * Math.abs(b[n]) * dt / 2;
            double radius = Math.sqrt((Integer) white.get(Perception.SIZE).getValue() / Math.PI);
            Idea inner = border.get(Perception.INNER);
            double edge;
            if (n == 1) {
                edge = b[1] > 0 ? (Integer) inner.get("y1").getValue() : (Integer) inner.get("y0").getValue();
            } else {
                edge = b[0] > 0 ? (Integer) inner.get("x1").getValue() : (Integer) inner.get("x0").getValue();
            }
            double inset = Math.abs(edge - extreme) - radius;
            mark(src, Perception.WHITE, List.of(i - 1, i + 1), "restitutionNormal, restitutionTangent");
            mark(src, Perception.WHITE, List.of(i), "cushionInset");
            mark(src, Perception.BORDER, List.of(i), "cushionInset");
            contacts.add(new Contact(Perception.WHITE, Perception.BORDER, i, i + 1));
            return new double[] {en, et, Math.max(0, inset)};
        }
        throw notEstimated("restitutionNormal", "B nunca inverte a velocidade numa tabela");
    }

    private static NotEstimated notEstimated(String parameter, String why) {
        return new NotEstimated(parameter, why);
    }

    @Override
    public String toString() {
        return String.format("Model[slide %.0f, roll %.0f px/s2, rollFraction %.2f, ballGain %.2f, stickGain %.2f, "
            + "stickAccel %.0f px/s2, cushion en %.2f et %.2f inset %.1f px]",
            slideDeceleration, rollDeceleration, rollFraction, ballGain, stickGain, stickAcceleration,
            restitutionNormal, restitutionTangent, cushionInset);
    }
}
