package br.unicamp.abwm.bilhar.abwm;

import br.unicamp.abwm.bilhar.affordance.Model;
import br.unicamp.cst.representation.idea.Idea;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A experiencia do agente (F8 e Adicional): o que cada episodio observado deu
 * para estimar. O modelo e a media dela, parametro a parametro
 * ({@link Model#average}). O giro que o taco da a bola ({@code stickSpin},
 * como fracao da velocidade) depende do efeito da tacada, que e escolha do
 * agente: e proporcional a ele (sem efeito, a bola sai sem giro), com a
 * constante ajustada pelos pares (efeito, giro) observados por minimos
 * quadrados pela origem. Sem efeitos diferentes de zero entre os pares, vale
 * a media dos giros. O giro de cada episodio e lido com as desaceleracoes da
 * experiencia, que numa jogada so saem ruidosas.
 */
public final class Experience {

    /** Efeito minimo (em raios) para um par entrar no ajuste da constante. */
    static final double SPIN_SPREAD = 0.1;

    private final List<Model> models = new ArrayList<>();
    /** Pares {efeito, giro do taco} dos episodios que estimaram o giro. */
    private final List<double[]> spins = new ArrayList<>();
    private final Set<Path> seen = new HashSet<>();

    /**
     * Acrescenta o que um episodio estimou (com a aceleracao do taco ja
     * normalizada pela forca) e o efeito da tacada dele. Devolve falso, sem
     * mudar nada, se a jogada ja foi aprendida.
     */
    public synchronized boolean add(Path recording, Model estimated, double spin) {
        if (!seen.add(recording.toAbsolutePath().normalize())) {
            return false;
        }
        models.add(estimated);
        if (!Double.isNaN(estimated.stickSpin())) {
            spins.add(new double[] {spin, estimated.stickSpin()});
        }
        return true;
    }

    /**
     * Como {@link #add(Path, Model, double)}, mas o giro do taco deste
     * episodio e lido nas Situations dele com as desaceleracoes e a fracao de
     * rolamento da experiencia, este episodio incluido ({@link Model#stickSpinWith}),
     * e nao com as estimadas so dele.
     */
    public synchronized boolean add(Path recording, Model estimated, double spin, List<Idea> situations) {
        if (seen.contains(recording.toAbsolutePath().normalize())) {
            return false;
        }
        List<Model> all = new ArrayList<>(models);
        all.add(estimated);
        double s = Model.stickSpinWith(situations, Model.average(all));
        return add(recording, estimated.withStickSpin(s), spin);
    }

    public synchronized int size() {
        return models.size();
    }

    /** A media da experiencia, parametro a parametro. */
    public synchronized Model model() {
        return Model.average(models);
    }

    /** O modelo para prever uma jogada com este efeito: a media, com o giro do taco lido no ajuste. */
    public synchronized Model modelFor(double spin) {
        Model m = model();
        double s = stickSpinFor(spin);
        return Double.isNaN(s) ? m : m.withStickSpin(s);
    }

    /**
     * Giro do taco para o efeito dado: a constante ajustada vezes o efeito; a
     * media dos giros se nenhum par tem efeito; NaN sem pares.
     */
    public synchronized double stickSpinFor(double spin) {
        if (spins.isEmpty()) {
            return Double.NaN;
        }
        double k = perEffect();
        if (Double.isNaN(k)) {
            double sum = 0;
            for (double[] p : spins) {
                sum += p[1];
            }
            return sum / spins.size();
        }
        return k * spin;
    }

    /** A constante giro/efeito ajustada pela origem, ou NaN se nenhum par tem efeito. */
    public synchronized double perEffect() {
        double sbb = 0;
        double sbs = 0;
        for (double[] p : spins) {
            if (Math.abs(p[0]) >= SPIN_SPREAD) {
                sbb += p[0] * p[0];
                sbs += p[0] * p[1];
            }
        }
        return sbb == 0 ? Double.NaN : sbs / sbb;
    }

    /** Os pares (efeito, giro do taco) observados, em texto. */
    public synchronized String spinPairs() {
        List<String> out = new ArrayList<>();
        for (double[] p : spins) {
            out.add(String.format("(%.2f, %.2f)", p[0], p[1]));
        }
        return String.join(" ", out);
    }
}
