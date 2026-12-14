package br.unicamp.abwm.bilhar.perception;

import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.cst.representation.idea.Idea;
import java.util.ArrayList;
import java.util.List;

/**
 * Characteristics -> Entities (F4), regra escrita a mao, linha de base.
 *
 * <p>Do frame RGB publicado pelo sensor sai uma Idea {@code entities}. A busca
 * por bolas e taco fica dentro da area do pano (o maior componente azul); tudo
 * o que e escuro em volta do pano e a borda. A mesma regra vale para todo
 * componente em todo frame: na cena ha uma bola vermelha (A, o maior
 * componente vermelho), uma branca (B, o componente claro redondo e do tamanho
 * de A) e um taco (o resto do que e claro; com varios pedacos, o de ponta mais
 * perto de A). Cada Entity e um AbstractObject (tipo 0) com as
 * Characteristics (tipo 1): {@code color} (red, white, stick, border),
 * {@code position} com as QualityDimensions {@code x} e {@code y} em pixels
 * (centro de pixel), {@code size} em pixels e {@code box} (x0, y0, x1, y1).
 * O taco traz ainda {@code tip} (ponta visivel, o extremo mais perto de A) e
 * {@code angle} (graus, eixo principal); a borda traz
 * {@code inner}, a caixa do pano, seu contorno interno.
 *
 * <p>Identidade entre frames: cada Entity recebe um nome {@code e<k>} na
 * primeira vez que aparece e o mantem enquanto houver, no frame seguinte,
 * um componente da mesma cor a menos de {@link #MAX_JUMP} pixels do centro
 * anterior. Um componente sem par ganha um nome novo. Nada aqui le a verdade
 * de campo.
 */
public final class Perception {

    public static final String ENTITIES = "entities";
    public static final String COLOR = "color";
    public static final String POSITION = "position";
    public static final String X = "x";
    public static final String Y = "y";
    public static final String SIZE = "size";
    public static final String BOX = "box";
    public static final String TIP = "tip";
    public static final String ANGLE = "angle";
    public static final String INNER = "inner";
    public static final String NEXT_ID = "nextId";

    public static final String RED = "red";
    public static final String WHITE = "white";
    public static final String STICK = "stick";
    public static final String BORDER = "border";

    /** Componentes menores que isto sao ruido (marcas das bolas, bordas do JPEG). */
    public static final int MIN_SIZE = 20;
    /** Pano: o maior componente azul precisa ter pelo menos isto. */
    public static final int MIN_CLOTH = 1000;
    /** Distancia maxima, em pixels, entre o centro anterior e o atual para manter a identidade. */
    public static final double MAX_JUMP = 60.0;

    private Perception() { }

    /** Uma Entity percebida, antes de virar Idea. */
    record Entity(String color, Component c, double[] tip, Double angle, Component inner) { }

    /**
     * Percebe um frame. {@code previous} e a Idea {@code entities} do frame
     * anterior (ou null) e serve so para manter a identidade.
     */
    public static Idea perceive(Idea frame, Idea previous) {
        int[][] pixels = (int[][]) frame.getValue();
        int h = pixels.length;
        int w = pixels[0].length;
        List<Component> comps = Segmenter.components(pixels, MIN_SIZE);

        Component cloth = null;
        Component border = null;
        for (Component c : comps) {
            if (c.pixelClass == PixelClass.CLOTH && c.size >= MIN_CLOTH && (cloth == null || c.size > cloth.size)) {
                cloth = c;
            }
            if (c.pixelClass == PixelClass.DARK && (border == null || c.size > border.size)) {
                border = c;
            }
        }

        List<Entity> found = new ArrayList<>();
        if (cloth != null) {
            // Uma regra so, para todo componente em todo frame: na cena ha uma bola vermelha (A), uma
            // branca (B) e um taco. Bola e redonda e do tamanho de uma bola; o resto do que e claro e
            // taco. Varios pedacos de taco sao o mesmo taco: fica o de ponta mais perto de A.
            Component ballA = null;
            for (Component c : comps) {
                if (c.pixelClass == PixelClass.RED && c.overlaps(cloth.x0, cloth.y0, cloth.x1, cloth.y1)
                    && (ballA == null || c.size > ballA.size)) {
                    ballA = c;
                }
            }
            List<Entity> sticks = new ArrayList<>();
            List<Component> whites = new ArrayList<>();
            for (Component c : comps) {
                if (c.pixelClass != PixelClass.LIGHT || !c.overlaps(cloth.x0, cloth.y0, cloth.x1, cloth.y1)) {
                    continue;
                }
                if (isBall(c, ballA)) {
                    whites.add(c);
                } else {
                    sticks.add(new Entity(STICK, c, visibleTip(c, cloth, ballA, w, h), angleDegrees(c), null));
                }
            }
            Entity stick = null;
            if (!sticks.isEmpty()) {
                Component a = ballA;
                stick = a == null
                    ? sticks.stream().max(java.util.Comparator.comparingInt(e -> e.c().size)).get()
                    : sticks.stream().min(java.util.Comparator.comparingDouble(
                        e -> Math.hypot(e.tip()[0] - a.centerX, e.tip()[1] - a.centerY))).get();
            }
            // a bola branca: a mais parecida com uma bola (tamanho mais perto do de A), fora do eixo do taco atras do cabo
            Component ballB = null;
            for (Component c : whites) {
                if (stick != null && behindButt(c, List.of(stick))) {
                    continue;
                }
                if (ballB == null || ballLikeness(c, ballA) < ballLikeness(ballB, ballA)) {
                    ballB = c;
                }
            }
            // na ordem dos componentes, como antes: os nomes das Entities nao mudam
            for (Component c : comps) {
                if (c == ballA) {
                    found.add(new Entity(RED, c, null, null, null));
                } else if (stick != null && c == stick.c()) {
                    found.add(stick);
                } else if (c == ballB) {
                    found.add(new Entity(WHITE, c, null, null, null));
                }
            }
        }
        if (border != null) {
            // A borda leva a caixa do pano como seu contorno interno: e a linha de onde as bolas voltam.
            found.add(new Entity(BORDER, border, null, null, cloth));
        }

        // identidade: parear com as Entities do frame anterior, mesma cor, vizinho mais proximo
        List<String> names = new ArrayList<>();
        int nextId = 0;
        List<Idea> prevEntities = new ArrayList<>();
        if (previous != null) {
            Idea n = previous.get(NEXT_ID);
            if (n != null && n.getValue() instanceof Integer k) {
                nextId = k;
            }
            for (Idea p : previous.getL()) {
                if (p.getType() == 0 && p.get(COLOR) != null) {
                    prevEntities.add(p);
                }
            }
        }
        boolean[] used = new boolean[prevEntities.size()];
        for (Entity e : found) {
            int best = -1;
            double bestDist = MAX_JUMP;
            for (int i = 0; i < prevEntities.size(); i++) {
                Idea p = prevEntities.get(i);
                if (used[i] || !e.color().equals(p.get(COLOR).getValue())) {
                    continue;
                }
                double px = (Double) p.get(POSITION).get(X).getValue();
                double py = (Double) p.get(POSITION).get(Y).getValue();
                double d = Math.hypot(px - e.c().centerX, py - e.c().centerY);
                if (d < bestDist) {
                    bestDist = d;
                    best = i;
                }
            }
            if (best >= 0) {
                used[best] = true;
                names.add(prevEntities.get(best).getName());
            } else {
                names.add("e" + nextId++);
            }
        }

        Idea entities = new Idea(ENTITIES, "", 0);
        Idea index = frame.get(CameraSensorCodelet.INDEX);
        Idea t = frame.get(CameraSensorCodelet.TIME);
        if (index != null) {
            entities.add(new Idea(CameraSensorCodelet.INDEX, index.getValue(), 1));
        }
        if (t != null) {
            entities.add(new Idea(CameraSensorCodelet.TIME, t.getValue(), 1));
        }
        entities.add(new Idea(NEXT_ID, nextId, 1));
        for (int i = 0; i < found.size(); i++) {
            entities.add(toIdea(names.get(i), found.get(i)));
        }
        return entities;
    }

    private static Idea toIdea(String name, Entity e) {
        Component c = e.c();
        Idea entity = new Idea(name, "", 0);
        entity.add(new Idea(COLOR, e.color(), 1));
        Idea position = new Idea(POSITION, "", 1);
        position.add(new Idea(X, c.centerX, 3));
        position.add(new Idea(Y, c.centerY, 3));
        entity.add(position);
        entity.add(new Idea(SIZE, c.size, 1));
        Idea box = new Idea(BOX, "", 1);
        box.add(new Idea("x0", c.x0, 3));
        box.add(new Idea("y0", c.y0, 3));
        box.add(new Idea("x1", c.x1, 3));
        box.add(new Idea("y1", c.y1, 3));
        entity.add(box);
        if (e.tip() != null) {
            Idea tip = new Idea(TIP, "", 1);
            tip.add(new Idea(X, e.tip()[0], 3));
            tip.add(new Idea(Y, e.tip()[1], 3));
            entity.add(tip);
        }
        if (e.angle() != null) {
            entity.add(new Idea(ANGLE, e.angle(), 1));
        }
        if (e.inner() != null) {
            Idea inner = new Idea(INNER, "", 1);
            inner.add(new Idea("x0", e.inner().x0, 3));
            inner.add(new Idea("y0", e.inner().y0, 3));
            inner.add(new Idea("x1", e.inner().x1, 3));
            inner.add(new Idea("y1", e.inner().y1, 3));
            entity.add(inner);
        }
        return entity;
    }

    /** Preenchimento minimo da caixa e razao maxima entre os lados para um componente ser redondo (um disco preenche 0,79). */
    static final double BALL_FILL = 0.6;
    static final double BALL_ASPECT = 1.4;

    /**
     * Um componente claro e bola se e redondo (caixa quase quadrada e
     * preenchida como um disco) e, com A no pano, do tamanho dela (metade a uma
     * vez e meia); senao e taco. (F8: a regra antiga, taco se o lado maior passa
     * de 40 px, tomava por bola o taco quando so um pedaco curto dele aparecia
     * no pano.)
     */
    static boolean isBall(Component c, Component ballA) {
        double fill = (double) c.size / (c.width() * c.height());
        double aspect = (double) Math.max(c.width(), c.height()) / Math.min(c.width(), c.height());
        if (fill < BALL_FILL || aspect > BALL_ASPECT) {
            return false;
        }
        return ballA == null || (c.size >= ballA.size / 2 && c.size <= ballA.size * 3 / 2);
    }

    /** Quanto o componente difere de uma bola: a diferenca de tamanho para A (ou para o tamanho tipico, sem A). */
    static double ballLikeness(Component c, Component ballA) {
        return Math.abs(c.size - (ballA == null ? 205 : ballA.size));
    }

    /** Distancia maxima (px) do eixo do taco para um componente claro contar como pedaco dele. */
    static final double STICK_AXIS_DISTANCE = 10.0;

    /**
     * Componente claro pequeno no prolongamento do eixo de um taco, alem da
     * extremidade do lado do cabo: e um pedaco do taco que a linha escura da
     * borda do pano separou (F8: jogadas com o taco cruzando a borda), nao uma
     * bola. B fica no prolongamento tambem, mas do lado da ponta, porque a
     * tacada mira nela.
     */
    static boolean behindButt(Component c, List<Entity> sticks) {
        for (Entity s : sticks) {
            double[] tip = s.tip();
            double[] butt = tip == s.c().endA ? s.c().endB : s.c().endA;
            double dx = butt[0] - tip[0];
            double dy = butt[1] - tip[1];
            double len = Math.hypot(dx, dy);
            if (len < 1e-9) {
                continue;
            }
            dx /= len;
            dy /= len;
            double px = c.centerX - butt[0];
            double py = c.centerY - butt[1];
            double along = px * dx + py * dy;
            double across = Math.abs(px * dy - py * dx);
            if (along > -STICK_AXIS_DISTANCE && across < STICK_AXIS_DISTANCE) {
                return true;
            }
        }
        return false;
    }

    /**
     * Ponta visivel do taco. O taco sempre aponta para A: com A no pano, a
     * ponta e o extremo do eixo principal mais perto dela. Sem A (depois do
     * impacto o taco some, mas um frame pode ter os dois), o extremo mais para
     * dentro do pano (o cabo sai do pano); se os dois estao igualmente dentro,
     * o mais afastado da borda da imagem. (F8: com o taco perto de uma tabela, o
     * extremo mais afastado da borda da imagem podia ser o cabo; e com o taco
     * inteiro sobre o pano, o extremo mais para dentro do pano tambem.)
     */
    static double[] visibleTip(Component c, Component cloth, Component ballA, int w, int h) {
        if (ballA != null) {
            double da = Math.hypot(c.endA[0] - ballA.centerX, c.endA[1] - ballA.centerY);
            double db = Math.hypot(c.endB[0] - ballA.centerX, c.endB[1] - ballA.centerY);
            return da <= db ? c.endA : c.endB;
        }
        double a = inside(c.endA, cloth);
        double b = inside(c.endB, cloth);
        if (Math.abs(a - b) > 2.0) {
            return a > b ? c.endA : c.endB;
        }
        return visibleTip(c, w, h);
    }

    /** Distancia (px) do ponto a borda da caixa do pano, positiva dentro, negativa fora. */
    static double inside(double[] p, Component cloth) {
        return Math.min(Math.min(p[0] - cloth.x0, cloth.x1 - p[0]), Math.min(p[1] - cloth.y0, cloth.y1 - p[1]));
    }

    /** Ponta visivel do taco pela borda da imagem: o extremo do eixo principal mais afastado dela (o cabo sai do quadro). */
    static double[] visibleTip(Component c, int w, int h) {
        return edgeDistance(c.endA, w, h) >= edgeDistance(c.endB, w, h) ? c.endA : c.endB;
    }

    private static double edgeDistance(double[] p, int w, int h) {
        return Math.min(Math.min(p[0], w - p[0]), Math.min(p[1], h - p[1]));
    }

    /** Angulo do eixo principal em graus, de 0 (horizontal) a 180, sentido do eixo y para baixo. */
    static double angleDegrees(Component c) {
        double a = Math.toDegrees(Math.atan2(c.axisY, c.axisX));
        if (a < 0) {
            a += 180;
        }
        return a;
    }

    /** As Entities (filhos tipo 0 com cor) de uma Idea {@code entities}. */
    public static List<Idea> entitiesOf(Idea entities) {
        List<Idea> out = new ArrayList<>();
        for (Idea p : entities.getL()) {
            if (p.getType() == 0 && p.get(COLOR) != null) {
                out.add(p);
            }
        }
        return out;
    }

    /** A Entity de uma cor, ou null. */
    public static Idea byColor(Idea entities, String color) {
        for (Idea e : entitiesOf(entities)) {
            if (color.equals(e.get(COLOR).getValue())) {
                return e;
            }
        }
        return null;
    }

    public static double x(Idea entity) {
        return (Double) entity.get(POSITION).get(X).getValue();
    }

    public static double y(Idea entity) {
        return (Double) entity.get(POSITION).get(Y).getValue();
    }
}
