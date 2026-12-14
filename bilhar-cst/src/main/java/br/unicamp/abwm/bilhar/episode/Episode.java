package br.unicamp.abwm.bilhar.episode;

import br.unicamp.abwm.bilhar.perception.Perception;
import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.cst.representation.idea.Idea;
import java.util.ArrayList;
import java.util.List;

/**
 * Observational Episode (F5, Figuras 27 e 28 do artigo): a sequencia de
 * Situations observadas, da inicial a final, com as Entities de cada uma e
 * a velocidade derivada da diferenca de posicao entre Situations (para o
 * taco, da ponta; para o resto, do centro).
 *
 * <pre>
 * * episode                      tipo 4 (Episode), categoria Episode
 *    * situation[0]              tipo 0, categoria Situation
 *       * e1                     Entity clonada de ENTITIES (ids novos)
 *          - color, position, size, box (da F4)
 *          - velocity             tipo 1, px/s
 *             * vx, vy            tipo 3 (QualityDimension)
 *             - speed
 *       - index, t
 *       - role: initial | intermediate | final
 *    * situation[1] ...
 *    - count, start, end         tipo 1
 * </pre>
 *
 * Os nomes {@code situation[i]} levam indice entre colchetes de proposito:
 * e por ele que o comparador do CST ordena os filhos (NOTAS_API, 1.3); os
 * indices nunca se repetem (bug C em BUGS_CST.md). Velocidades em pixels por
 * segundo, porque a percepcao trabalha em pixels (limitacao da F3). Metodos
 * puros, sem estado; nada aqui le a verdade de campo.
 */
public final class Episode {

    public static final String EPISODE = "episode";
    public static final String SITUATION = "situation";
    public static final String ROLE = "role";
    public static final String INITIAL = "initial";
    public static final String INTERMEDIATE = "intermediate";
    public static final String FINAL = "final";
    public static final String COUNT = "count";
    public static final String START = "start";
    public static final String END = "end";
    public static final String VELOCITY = "velocity";
    public static final String VX = "vx";
    public static final String VY = "vy";
    public static final String SPEED = "speed";

    private Episode() { }

    /** Um Episode vazio: categoria Episode (tipo 4), sem Situations. */
    public static Idea create() {
        Idea episode = new Idea(EPISODE, "", "Episode", 1.0);
        episode.add(new Idea(COUNT, 0, 1));
        return episode;
    }

    /**
     * Acrescenta ao Episode a Situation observada na Idea {@code entities} de
     * um frame (clonando as Entities) e devolve a Situation criada. A
     * Situation anterior passa de final a intermediaria; a nova e final (ou
     * inicial, se for a primeira). A velocidade de cada Entity vem da
     * diferenca de posicao para a Entity de mesmo nome na Situation anterior.
     */
    public static Idea append(Idea episode, Idea entities) {
        List<Idea> situations = situations(episode);
        Idea previous = situations.isEmpty() ? null : situations.get(situations.size() - 1);
        int i = situations.size();

        Idea situation = new Idea(SITUATION + "[" + i + "]", "", "Situation", 1.0);
        Idea index = entities.get(CameraSensorCodelet.INDEX);
        Idea t = entities.get(CameraSensorCodelet.TIME);
        double time = (Double) t.getValue();
        situation.add(new Idea(CameraSensorCodelet.INDEX, index.getValue(), 1));
        situation.add(new Idea(CameraSensorCodelet.TIME, time, 1));
        situation.add(new Idea(ROLE, previous == null ? INITIAL : FINAL, 1));
        double previousTime = previous == null ? time : time(previous);
        for (Idea source : Perception.entitiesOf(entities)) {
            Idea entity = source.clone();
            double vx = 0;
            double vy = 0;
            Idea before = previous == null ? null : previous.get(entity.getName());
            if (before != null && time > previousTime) {
                // Ponto de referencia: a ponta, quando a Entity tem uma (o taco entra no
                // quadro aos poucos e o centroide da parte visivel anda menos que ele).
                double[] now = reference(entity);
                double[] then = reference(before);
                vx = (now[0] - then[0]) / (time - previousTime);
                vy = (now[1] - then[1]) / (time - previousTime);
            }
            Idea velocity = new Idea(VELOCITY, "", 1);
            velocity.add(new Idea(VX, vx, 3));
            velocity.add(new Idea(VY, vy, 3));
            velocity.add(new Idea(SPEED, Math.hypot(vx, vy), 1));
            entity.add(velocity);
            situation.add(entity);
        }
        if (previous != null && situations.size() > 1) {
            // Unica alteracao numa Situation depois de publicada: a final vira intermediaria.
            previous.get(ROLE).setValue(INTERMEDIATE);
        }
        // Direto na lista, sem Idea.add: as Situations ja chegam em ordem e o add
        // reordenaria todos os filhos a cada frame (custo quadratico no total).
        episode.getL().add(situation);
        episode.get(COUNT).setValue(i + 1);
        if (previous == null) {
            episode.add(new Idea(START, time, 1));
            episode.add(new Idea(END, time, 1));
        } else {
            episode.get(END).setValue(time);
        }
        return situation;
    }

    /** Ponto que define a posicao da Entity para a velocidade: a ponta, se houver, senao o centro. */
    static double[] reference(Idea entity) {
        Idea tip = entity.get(Perception.TIP);
        if (tip != null) {
            return new double[] {(Double) tip.get(Perception.X).getValue(), (Double) tip.get(Perception.Y).getValue()};
        }
        return new double[] {Perception.x(entity), Perception.y(entity)};
    }

    /** As Situations do Episode, na ordem. */
    public static List<Idea> situations(Idea episode) {
        List<Idea> out = new ArrayList<>();
        for (Idea child : episode.getL()) {
            if ("Situation".equals(child.getCategory())) {
                out.add(child);
            }
        }
        return out;
    }

    public static Idea initial(Idea episode) {
        List<Idea> s = situations(episode);
        return s.isEmpty() ? null : s.get(0);
    }

    public static Idea last(Idea episode) {
        List<Idea> s = situations(episode);
        return s.isEmpty() ? null : s.get(s.size() - 1);
    }

    public static double time(Idea situation) {
        return (Double) situation.get(CameraSensorCodelet.TIME).getValue();
    }

    public static int index(Idea situation) {
        return (Integer) situation.get(CameraSensorCodelet.INDEX).getValue();
    }

    public static String role(Idea situation) {
        return (String) situation.get(ROLE).getValue();
    }

    /** As Entities de uma Situation (filhos tipo 0 com cor). */
    public static List<Idea> entities(Idea situation) {
        return Perception.entitiesOf(situation);
    }

    public static double vx(Idea entity) {
        return (Double) entity.get(VELOCITY).get(VX).getValue();
    }

    public static double vy(Idea entity) {
        return (Double) entity.get(VELOCITY).get(VY).getValue();
    }

    public static double speed(Idea entity) {
        return (Double) entity.get(VELOCITY).get(SPEED).getValue();
    }
}
