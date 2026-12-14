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
 * <li>{@code stickSpin}: o giro que o taco deu a bola, como fracao da
 * velocidade (a velocidade de rolamento que o giro daria, sobre a velocidade):
 * negativo com efeito para baixo, positivo para cima (Adicional). Depende do
 * efeito da jogada; o modelo de um episodio traz o daquele episodio.</li>
 * <li>{@code cushionInset}: distancia da borda do pano a linha onde o centro
 * da bola inverte o movimento, menos o raio.</li>
 * </ul>
 */
public record Model(
        double slideDeceleration, double rollDeceleration, double rollFraction,
        double ballGain, double stickGain, double stickAcceleration,
        double restitutionNormal, double restitutionTangent, double cushionInset, double stickSpin) {

    /** Velocidade (px/s) que uma Entity precisa passar para contar como andando. */
    public static final double STILL = 20.0;
    /**
     * Velocidade (px/s) a partir da qual uma Entity que ja andava conta como
     * parada: acima do ruido de uma Entity parada (ate 1,2 px/s na gravacao
     * padrao), abaixo do arrasto final de uma bola.
     */
    public static final double REST = 2.0;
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
        // o giro do taco e opcional: so sai quando a bola chega deslizando a um choque
        missing.remove("stickSpin");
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
                Double.NaN, Double.NaN, Double.NaN, Double.NaN);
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
                    mark(src, color, coreIdx.subList(0, k), "slideDeceleration");
                    mark(src, color, coreIdx.subList(k, coreIdx.size()), "rollDeceleration");
                    // a fracao so vale de uma bola que comecou sem giro: B depois do choque com A. A sai
                    // do taco com o giro do efeito e chega a fracoes que dependem dele (Adicional)
                    if (Perception.WHITE.equals(color)) {
                        fractions.add(transition(core, k, dt)[1]);
                        mark(src, color, List.of(coreIdx.get(0), coreIdx.get(k)), "rollFraction");
                    }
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
        // contatos: todos os reconhecidos; os parametros saem do primeiro de cada tipo
        List<Start> starts = starts(situations);
        List<Flip> flips = flips(situations);
        found.addAll(contacts(situations));
        double stickGain = attempt("stickGain", miss, () -> gain(situations, starts, true, src, "stickGain"));
        double ballGain = attempt("ballGain", miss, () -> gain(situations, starts, false, src, "ballGain"));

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
            cushion = cushion(situations, flips, src);
        } catch (NotEstimated e) {
            for (String p : new String[] {"restitutionNormal", "restitutionTangent", "cushionInset"}) {
                miss.put(p, e.why);
            }
            cushion = new double[] {Double.NaN, Double.NaN, Double.NaN};
        }

        double slide = attempt("slideDeceleration", miss, () -> -mean(slideSlopes, "slideDeceleration"));
        double roll = attempt("rollDeceleration", miss, () -> -mean(rollSlopes, "rollDeceleration"));
        double fraction = attempt("rollFraction", miss, () -> mean(fractions, "rollFraction"));
        // o giro que o taco deu a bola, pelo que ela fez depois de bater em outra
        double spin = attempt("stickSpin", miss, () -> stickSpin(situations, starts, src, slide, roll, fraction));
        return new Model(slide, roll, fraction, ballGain, stickGain, stickAcceleration, cushion[0], cushion[1], cushion[2], spin);
    }

    /** Nomes dos parametros, na ordem do record. */
    public static final List<String> PARAMETERS = List.of("slideDeceleration", "rollDeceleration", "rollFraction",
        "ballGain", "stickGain", "stickAcceleration", "restitutionNormal", "restitutionTangent", "cushionInset", "stickSpin");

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

    /**
     * Onde um trecho com duas fases passa de uma a outra: {t, v(t) / v0}, com
     * t (s, contado do primeiro ponto de {@code core}) no encontro das duas
     * retas e v0 a primeira reta levada ao contato. A velocidade de um frame e
     * a media do passo que termina nele, e o contato cai no passo parcial que
     * abre o trecho: em media, um passo antes do primeiro ponto de
     * {@code core}. Ler os pontos medidos (o primeiro ja um passo depois do
     * contato, o de troca no meio da curva) da fracoes maiores que a verdadeira.
     */
    static double[] transition(List<Double> core, int k, double dt) {
        double[] a = line(core.subList(0, k), dt, 0);
        double[] b = line(core.subList(k, core.size()), dt, k * dt);
        double t = a[1] == b[1] ? k * dt : (b[0] - a[0]) / (a[1] - b[1]);
        double v0 = a[0] - a[1] * dt;
        return new double[] {t, (b[0] + b[1] * t) / v0};
    }

    /** Ajuste linear {v(0), inclinacao}, com o primeiro ponto em t = {@code t0}. */
    static double[] line(List<Double> y, double dt, double t0) {
        int n = y.size();
        double a = slope(y, dt);
        double mean = 0;
        for (double v : y) {
            mean += v;
        }
        mean /= n;
        double meanT = t0 + (n - 1) * dt / 2;
        return new double[] {mean - a * meanT, a};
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

    /** Bolas: as Entities que sao atingidas e andam (podem ser pacientes de um contato entre Entities). */
    static final String[] BALLS = {Perception.RED, Perception.WHITE};
    /** Quem pode ser agente de um contato que poe uma bola em movimento. */
    static final String[] MOVERS = {Perception.STICK, Perception.RED, Perception.WHITE};
    /** Distancia maxima (px) do centro da bola a linha da borda, alem do raio, para uma inversao contar como tabela. */
    static final double NEAR_RAIL = 40.0;

    /** Uma bola que comeca a andar: o contato e a posicao da ultima amostra em que o agente ainda andava. */
    record Start(Contact contact, int agentSample) { }

    /** Uma inversao da velocidade de uma bola junto a borda: o contato e o eixo normal (0 = x, 1 = y). */
    record Flip(Contact contact, int axis) { }

    /** Todos os contatos reconhecidos nas Situations, em ordem: bolas que comecam a andar e inversoes na tabela. */
    public static List<Contact> contacts(List<Idea> situations) {
        List<Contact> out = new ArrayList<>();
        starts(situations).forEach(s -> out.add(s.contact()));
        flips(situations).forEach(f -> out.add(f.contact()));
        out.sort(java.util.Comparator.comparingInt(Contact::situation).thenComparingInt(Contact::recognized));
        return out;
    }

    /**
     * Cada vez que uma bola comeca a andar (parada ou ausente na Situation
     * anterior, acima de STILL nesta): o agente e quem andava nas tres
     * Situations antes (o taco some no impacto) e estava mais perto dela.
     */
    static List<Start> starts(List<Idea> situations) {
        List<Start> out = new ArrayList<>();
        for (String patient : BALLS) {
            List<double[]> v = series(situations, patient);
            for (int i = 1; i < v.size(); i++) {
                double[] before = v.get(i - 1);
                double[] now = v.get(i);
                if (now == null || now[2] <= STILL || (before != null && before[2] > STILL)) {
                    continue;
                }
                Idea p = Perception.byColor(situations.get(i), patient);
                String agent = null;
                int sample = -1;
                double best = Double.MAX_VALUE;
                for (String color : MOVERS) {
                    if (color.equals(patient)) {
                        continue;
                    }
                    for (int back = 1; back <= 3 && i - back >= 0; back++) {
                        Idea a = Perception.byColor(situations.get(i - back), color);
                        if (a != null && Episode.speed(a) > STILL) {
                            // contato e encostar: o agente (a ponta, no taco) tem que estar perto de onde o
                            // paciente estava parado, descontado o que ele andou ate a Situation do agente
                            Idea rest = Perception.byColor(situations.get(i - 1), patient);
                            Idea at = rest != null ? rest : p;
                            double d = Math.hypot(Perception.x(a) - Perception.x(at), Perception.y(a) - Perception.y(at));
                            double reach = radius(a) + radius(at);
                            Idea tip = a.get(Perception.TIP);
                            if (tip != null) {
                                d = Math.hypot((Double) tip.get(Perception.X).getValue() - Perception.x(at),
                                    (Double) tip.get(Perception.Y).getValue() - Perception.y(at));
                                reach = radius(at);
                            }
                            double dt = Episode.time(situations.get(i)) - Episode.time(situations.get(i - back));
                            if (d > reach + Episode.speed(a) * dt + CONTACT_SLACK) {
                                break;
                            }
                            if (d < best) {
                                best = d;
                                agent = color;
                                sample = i - back;
                            }
                            break;
                        }
                    }
                }
                if (agent != null) {
                    // o Collide do paciente agiu na primeira Situation em que ele aparece andando
                    out.add(new Start(new Contact(agent, patient, i, i), sample));
                }
            }
        }
        out.sort(java.util.Comparator.comparingInt(s -> s.contact().situation()));
        // Uma bola que volta a passar de STILL depois de um contato em que estava (agente ou paciente),
        // sem ter parado (acima de REST) desde ele, continua o proprio movimento (o efeito da
        // tacada a faz acelerar de novo), nao foi atingida outra vez.
        List<Start> kept = new ArrayList<>();
        for (Start s : out) {
            Contact c = s.contact();
            boolean continuation = false;
            for (Start k : kept) {
                Contact p = k.contact();
                boolean involved = c.patient().equals(p.agent()) || c.patient().equals(p.patient());
                if (involved && p.recognized() < c.situation() && movingBetween(situations, c.patient(), p.recognized(), c.situation())) {
                    continuation = true;
                }
            }
            if (!continuation) {
                kept.add(s);
            }
        }
        return kept;
    }

    /** Folga (px) na distancia de contato: o centroide percebido e a ponta quantizada. */
    static final double CONTACT_SLACK = 10.0;

    /** A Entity anda acima de REST em todas as Situations estritamente entre {@code from} e {@code to}? */
    static boolean movingBetween(List<Idea> situations, String color, int from, int to) {
        for (int i = from + 1; i < to; i++) {
            Idea e = Perception.byColor(situations.get(i), color);
            if (e == null || Episode.speed(e) <= REST) {
                return false;
            }
        }
        return true;
    }

    /**
     * Cada inversao da componente normal da velocidade de uma bola entre a
     * Situation anterior e a seguinte, com a bola junto da borda daquele lado
     * (a linha interna da borda a no maximo o raio mais NEAR_RAIL): uma
     * tabela. Reconhecida na Situation seguinte, porque so ali a inversao
     * aparece. Longe da borda, a mesma inversao seria uma colisao entre bolas.
     */
    static List<Flip> flips(List<Idea> situations) {
        List<Flip> out = new ArrayList<>();
        for (String ball : BALLS) {
            List<double[]> v = series(situations, ball);
            for (int i = 2; i < v.size() - 1; i++) {
                double[] b = v.get(i - 1);
                double[] a = v.get(i + 1);
                if (b == null || a == null || b[2] <= STILL || a[2] <= STILL) {
                    continue;
                }
                boolean flipY = b[1] * a[1] < 0 && Math.abs(b[1]) > Math.abs(b[0]) * 0.3;
                boolean flipX = b[0] * a[0] < 0 && Math.abs(b[0]) > Math.abs(b[1]) * 0.3;
                if (!flipY && !flipX) {
                    continue;
                }
                int n = flipY ? 1 : 0;
                Idea e = Perception.byColor(situations.get(i), ball);
                Idea border = Perception.byColor(situations.get(i), Perception.BORDER);
                if (e == null || border == null || border.get(Perception.INNER) == null) {
                    continue;
                }
                double pos = n == 1 ? Perception.y(e) : Perception.x(e);
                double edge = edge(border.get(Perception.INNER), n, b[n]);
                if (Math.abs(edge - pos) > radius(e) + NEAR_RAIL) {
                    continue;
                }
                out.add(new Flip(new Contact(ball, Perception.BORDER, i, i + 1), n));
                i += 2;
            }
        }
        out.sort(java.util.Comparator.comparingInt(f -> f.contact().situation()));
        return out;
    }

    /** Linha interna da borda no eixo {@code axis}, do lado para onde a bola ia (sinal da velocidade). */
    private static double edge(Idea inner, int axis, double velocity) {
        if (axis == 1) {
            return velocity > 0 ? (Integer) inner.get("y1").getValue() : (Integer) inner.get("y0").getValue();
        }
        return velocity > 0 ? (Integer) inner.get("x1").getValue() : (Integer) inner.get("x0").getValue();
    }

    private static double radius(Idea ball) {
        return Math.sqrt((Integer) ball.get(Perception.SIZE).getValue() / Math.PI);
    }

    /**
     * Ganho no primeiro contato do tipo (taco em bola, ou bola em bola):
     * velocidade do paciente no primeiro passo cheio depois de comecar a andar
     * sobre a do agente no ultimo passo em que ainda andava.
     */
    static double gain(List<Idea> situations, List<Start> starts, boolean byStick, Map<String, String[]> src, String parameter) {
        for (Start s : starts) {
            Contact c = s.contact();
            if (Perception.STICK.equals(c.agent()) != byStick) {
                continue;
            }
            int i = c.situation();
            // o primeiro passo do paciente e parcial; o ganho usa o seguinte, o primeiro cheio
            Idea next = i + 1 < situations.size() ? Perception.byColor(situations.get(i + 1), c.patient()) : null;
            if (next == null) {
                throw notEstimated(parameter, c.patient() + " ainda nao tem um passo cheio depois do contato");
            }
            Idea agent = Perception.byColor(situations.get(s.agentSample()), c.agent());
            mark(src, c.agent(), List.of(s.agentSample()), parameter);
            mark(src, c.patient(), List.of(i + 1), parameter);
            if (byStick) {
                // o taco: a ponta perto da bola se confunde com ela, e as amostras cruas reproduzem a saida de A
                return Episode.speed(next) / Episode.speed(agent);
            }
            // Entre bolas, as duas amostras estao longe do choque (a do agente antes, a do paciente um passo
            // depois) e as duas bolas ja freiam: cada velocidade e levada ao choque pela reta das suas tres
            // amostras mais perto dele, quando existem. Lidas cruas, davam um ganho baixo (0,86 na jogada
            // padrao para 0,97 no simulador) (Adicional).
            double contact = Episode.time(situations.get(i)) - (Episode.time(situations.get(i)) - Episode.time(situations.get(i - 1))) / 2;
            double vAgent = atContact(situations, c.agent(), s.agentSample() - 2, s.agentSample(), contact, Episode.speed(agent));
            double vPatient = atContact(situations, c.patient(), i + 1, i + 3, contact, Episode.speed(next));
            return vPatient / vAgent;
        }
        throw notEstimated(parameter, byStick ? "nenhuma bola comeca a andar pelo taco" : "nenhuma bola comeca a andar por outra bola");
    }

    /**
     * A velocidade da Entity no instante {@code t}, pela reta das amostras de
     * {@code from} a {@code to} (cada uma no meio do passo que termina nela);
     * se alguma falta ou esta parada, {@code fallback}.
     */
    static double atContact(List<Idea> situations, String color, int from, int to, double t, double fallback) {
        if (from < 1 || to >= situations.size()) {
            return fallback;
        }
        List<Double> v = new ArrayList<>();
        for (int j = from; j <= to; j++) {
            Idea e = Perception.byColor(situations.get(j), color);
            if (e == null || Episode.speed(e) <= STILL) {
                return fallback;
            }
            v.add(Episode.speed(e));
        }
        double dt = Episode.time(situations.get(from)) - Episode.time(situations.get(from - 1));
        double t0 = Episode.time(situations.get(from)) - dt / 2;
        double[] l = line(v, dt, 0);
        return l[0] + l[1] * (t - t0);
    }

    /**
     * O giro que o taco deu (sobre a velocidade), lido no caminho de A do
     * taco (contato na Situation {@code hit}) ate o choque com B (na
     * Situation {@code contact}): a razao giro/velocidade que, a partir da
     * primeira amostra cheia (a velocidade que o Collide do taco da), melhor
     * reproduz as velocidades medidas pelo perfil do
     * Move (desliza com {@code slide} ate velocidade e giro se igualarem,
     * depois rola com {@code roll}). NaN se A nao chegou a rolar antes do
     * choque (todo giro abaixo do que faria rolar da o mesmo perfil) ou se ha
     * menos de tres amostras.
     */
    static double approachSpin(List<Idea> situations, String color, int hit, int contact,
                               double slide, double roll, double c) {
        if (Double.isNaN(roll) || hit < 1) {
            return Double.NaN;
        }
        double dt = Episode.time(situations.get(hit)) - Episode.time(situations.get(hit - 1));
        double t0 = Episode.time(situations.get(hit)) - dt / 2;
        List<double[]> samples = new ArrayList<>();
        // ate dois passos antes do passo parcial de B: o passo logo antes ja pode trazer parte do choque
        // (na semente 310, B anda 16 px nele e A cai de 214 para 171 px/s)
        for (int j = hit + 1; j < contact - 1; j++) {
            Idea a = Perception.byColor(situations.get(j), color);
            if (a != null) {
                samples.add(new double[] {Episode.time(situations.get(j)) - dt / 2 - t0, Episode.speed(a)});
            }
        }
        if (samples.size() < 3) {
            return Double.NaN;
        }
        // A sai do taco com a velocidade da primeira amostra cheia (stickGain sai dessa mesma amostra):
        // a Simulation comeca A no estado em que a realidade o mostra nessa amostra, e o giro e lido dali
        double v0 = samples.get(0)[1];
        double start = samples.get(0)[0];
        double end = samples.get(samples.size() - 1)[0] - start;
        double bestCost = Double.MAX_VALUE;
        double bestSpin = Double.NaN;
        double bestRoll = 0;
        for (int m = -300; m <= 300; m++) {
            double ratio = m / 100.0;
            double cost = 0;
            for (double[] sm : samples) {
                double d = speedAt(v0, ratio, sm[0] - start, slide, roll, c) - sm[1];
                cost += d * d;
            }
            if (cost < bestCost) {
                bestCost = cost;
                bestSpin = ratio;
                bestRoll = Math.abs(v0 - ratio * v0) / ((1 + c) * slide);
            }
        }
        // ainda deslizando no ultimo ponto: o giro nao se ve no caminho
        return bestRoll >= end ? Double.NaN : bestSpin;
    }

    /** Velocidade no instante t de uma bola que sai com v0 e giro ratio * v0, sem tabela nem choque. */
    static double speedAt(double v0, double ratio, double t, double slide, double roll, double c) {
        double u = v0 - ratio * v0;
        double tRoll = Math.abs(u) / ((1 + c) * slide);
        if (t <= tRoll) {
            return v0 - Math.signum(u) * slide * t;
        }
        double vRoll = v0 - Math.signum(u) * slide * tRoll;
        return Math.max(0.0, vRoll - roll * (t - tRoll));
    }

    /** Situations depois de um choque entre bolas em que se procura o que o agente fez (o efeito age em alguns frames). */
    static final int KEEP_WINDOW = 8;

    /**
     * O giro do taco ({@code stickSpin}) deste episodio lido com as
     * desaceleracoes e a fracao de rolamento de {@code reference} (a media da
     * experiencia), e nao com as do proprio episodio: numa jogada curta elas
     * saem ruidosas (na semente 307, 184 px/s2 de rolamento, para uns 60) e o
     * giro lido com elas erra. NaN se nao da para ler.
     */
    public static double stickSpinWith(List<Idea> situations, Model reference) {
        Map<String, String[]> src = new HashMap<>();
        for (String color : new String[] {Perception.RED, Perception.WHITE, Perception.STICK, Perception.BORDER}) {
            src.put(color, new String[situations.size()]);
        }
        try {
            return stickSpin(situations, starts(situations), src, reference.slideDeceleration(),
                reference.rollDeceleration(), reference.rollFraction());
        } catch (NotEstimated e) {
            return Double.NaN;
        }
    }

    /**
     * O giro que o taco deu a bola A ({@code stickSpin}), pelo que ela fez
     * depois de bater em B. No choque, A passa a B a velocidade frontal e fica
     * com o giro; o atrito entao converte o giro em velocidade, e A termina
     * rolando com 1 / (1 + c) da velocidade de rolamento que o giro dava (c e
     * {@link #spinConversion()}). A velocidade que A atinge na linha dos
     * centros nas KEEP_WINDOW Situations depois do choque da o giro no choque;
     * voltando no tempo pelo deslizamento desde o taco (com menos giro que o
     * de rolamento a velocidade cai {@code a t} e o giro sobe {@code c a t};
     * com mais, o contrario) sai o giro que o taco deu. Mas, se A passou a
     * rolar antes de chegar a B, o giro se le no caminho
     * ({@link #approachSpin}), e o choque nao diz mais nada dele.
     */
    static double stickSpin(List<Idea> situations, List<Start> starts, Map<String, String[]> src,
                            double slideDeceleration, double rollDeceleration, double rollFraction) {
        Start hit = null;
        for (Start s : starts) {
            if (Perception.STICK.equals(s.contact().agent())) {
                hit = s;
                break;
            }
        }
        if (hit == null || Double.isNaN(slideDeceleration) || Double.isNaN(rollFraction)) {
            throw notEstimated("stickSpin", "falta o toque do taco ou o deslizamento");
        }
        double c = rollFraction / (1 - rollFraction);
        for (Start s : starts) {
            Contact contact = s.contact();
            if (!contact.agent().equals(hit.contact().patient()) || Perception.STICK.equals(contact.agent())) {
                continue;
            }
            int i = contact.situation();
            Idea agentBefore = Perception.byColor(situations.get(s.agentSample()), contact.agent());
            Idea patientRest = Perception.byColor(situations.get(i - 1), contact.patient());
            Idea first = hit.contact().situation() + 1 < situations.size()
                ? Perception.byColor(situations.get(hit.contact().situation() + 1), contact.agent()) : null;
            if (agentBefore == null || patientRest == null || first == null) {
                break;
            }
            double nx = Perception.x(patientRest) - Perception.x(agentBefore);
            double ny = Perception.y(patientRest) - Perception.y(agentBefore);
            double len = Math.hypot(nx, ny);
            if (len < 1e-9) {
                break;
            }
            nx /= len;
            ny /= len;
            double before = Episode.vx(agentBefore) * nx + Episode.vy(agentBefore) * ny;
            if (before <= STILL || i + KEEP_WINDOW >= situations.size()) {
                break;
            }
            double best = 0;
            for (int j = i + 1; j <= i + KEEP_WINDOW; j++) {
                Idea a = Perception.byColor(situations.get(j), contact.agent());
                if (a == null) {
                    continue;
                }
                double along = Episode.vx(a) * nx + Episode.vy(a) * ny;
                if (Math.abs(along) > Math.abs(best)) {
                    best = along;
                }
            }
            // Se A passou a rolar antes de chegar a B, o giro que o taco deu se le no caminho: e o que
            // melhor reproduz as velocidades de A do taco ate B pelo Move (desliza ate V = W, depois rola)
            double fromApproach = approachSpin(situations, contact.agent(), hit.contact().situation(), i,
                slideDeceleration, rollDeceleration, c);
            if (!Double.isNaN(fromApproach)) {
                mark(src, contact.agent(), List.of(hit.contact().situation() + 1, i - 1), "stickSpin");
                return fromApproach;
            }
            double spinAtContact = best * (1 + c);
            if (Math.abs(spinAtContact - before) < 0.15 * before) {
                throw notEstimated("stickSpin", contact.agent() + " chegou rolando ao choque: o giro do taco nao se ve");
            }
            double travel = Episode.time(situations.get(i)) - Episode.time(situations.get(hit.contact().situation()));
            double v0 = Episode.speed(first);
            mark(src, contact.agent(), List.of(hit.contact().situation() + 1, i + 1), "stickSpin");
            // com menos giro que o de rolamento, o atrito freia a bola e aumenta o giro; com mais, o contrario
            double back = c * slideDeceleration * travel;
            return (spinAtContact < before ? spinAtContact - back : spinAtContact + back) / v0;
        }
        throw notEstimated("stickSpin", "a bola do taco nao bateu em outra");
    }

    /** {restituicao normal, fator tangencial, recuo da linha de contato} na primeira tabela. */
    static double[] cushion(List<Idea> situations, List<Flip> flips, Map<String, String[]> src) {
        if (flips.isEmpty()) {
            throw notEstimated("restitutionNormal", "nenhuma bola inverte a velocidade numa tabela");
        }
        Flip f = flips.get(0);
        String ball = f.contact().agent();
        int i = f.contact().situation();
        int n = f.axis();
        int t = 1 - n;
        List<double[]> v = series(situations, ball);
        double[] b = v.get(i - 1);
        double[] a = v.get(i + 1);
        double en = Math.abs(a[n]) / Math.abs(b[n]);
        double et = Math.abs(b[t]) < 1e-6 ? 1.0 : Math.abs(a[t]) / Math.abs(b[t]);
        // linha de contato: posicao extrema do centro da bola em torno da inversao, mais meio passo
        Idea e = Perception.byColor(situations.get(i), ball);
        Idea border = Perception.byColor(situations.get(i), Perception.BORDER);
        double pos = n == 1 ? Perception.y(e) : Perception.x(e);
        double dt = Episode.time(situations.get(i)) - Episode.time(situations.get(i - 1));
        double extreme = pos + Math.signum(b[n]) * Math.abs(b[n]) * dt / 2;
        double inset = Math.abs(edge(border.get(Perception.INNER), n, b[n]) - extreme) - radius(e);
        mark(src, ball, List.of(i - 1, i + 1), "restitutionNormal, restitutionTangent");
        mark(src, ball, List.of(i), "cushionInset");
        mark(src, Perception.BORDER, List.of(i), "cushionInset");
        return new double[] {en, et, Math.max(0, inset)};
    }

    private static NotEstimated notEstimated(String parameter, String why) {
        return new NotEstimated(parameter, why);
    }

    /** Os parametros na ordem de {@link #PARAMETERS}. */
    public double[] values() {
        return new double[] {slideDeceleration, rollDeceleration, rollFraction, ballGain, stickGain, stickAcceleration,
            restitutionNormal, restitutionTangent, cushionInset, stickSpin};
    }

    /**
     * Media de varios modelos, parametro a parametro, so entre os que o
     * estimaram (NaN fica de fora); NaN onde nenhum estimou. E como o modelo
     * aprende em curso (F8): cada episodio observado contribui com o que pode
     * estimar dele.
     */
    public static Model average(List<Model> models) {
        double[] sum = new double[PARAMETERS.size()];
        int[] count = new int[PARAMETERS.size()];
        for (Model m : models) {
            double[] v = m.values();
            for (int i = 0; i < v.length; i++) {
                if (!Double.isNaN(v[i])) {
                    sum[i] += v[i];
                    count[i]++;
                }
            }
        }
        double[] r = new double[sum.length];
        for (int i = 0; i < r.length; i++) {
            r[i] = count[i] == 0 ? Double.NaN : sum[i] / count[i];
        }
        return new Model(r[0], r[1], r[2], r[3], r[4], r[5], r[6], r[7], r[8], r[9]);
    }

    /** O mesmo modelo com outra aceleracao do taco: uma intervencao mais forte ou mais fraca (F8). */
    public Model withStickAcceleration(double a) {
        return new Model(slideDeceleration, rollDeceleration, rollFraction, ballGain, stickGain, a,
            restitutionNormal, restitutionTangent, cushionInset, stickSpin);
    }

    /** O mesmo modelo com outro giro dado pelo taco (depende do efeito da tacada, que e escolha do agente). */
    public Model withStickSpin(double spin) {
        return new Model(slideDeceleration, rollDeceleration, rollFraction, ballGain, stickGain, stickAcceleration,
            restitutionNormal, restitutionTangent, cushionInset, spin);
    }

    /**
     * Quanto o atrito muda o giro para cada unidade que muda a velocidade
     * enquanto a bola desliza, tirado da fracao deslizar/rolar de uma bola que
     * comeca sem giro: ela passa a rolar quando a velocidade cai a
     * {@code rollFraction} da inicial, e isso acontece com conversao
     * rollFraction / (1 - rollFraction) (numa esfera macica, 5/2, fracao 5/7).
     */
    public double spinConversion() {
        return rollFraction / (1 - rollFraction);
    }

    @Override
    public String toString() {
        return String.format("Model[slide %.0f, roll %.0f px/s2, rollFraction %.2f, ballGain %.2f, stickGain %.2f, "
            + "stickAccel %.0f px/s2, cushion en %.2f et %.2f inset %.1f px, stickSpin %.2f]",
            slideDeceleration, rollDeceleration, rollFraction, ballGain, stickGain, stickAcceleration,
            restitutionNormal, restitutionTangent, cushionInset, stickSpin);
    }
}
