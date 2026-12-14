package br.unicamp.abwm.bilhar.perception;

import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.cst.representation.idea.Idea;
import java.util.ArrayList;
import java.util.List;

/**
 * Characteristics -> Entities (F4), regra escrita a mao, linha de base.
 *
 * <p>Do frame RGB publicado pelo sensor sai uma Idea {@code entities} com uma
 * Entity por componente visivel. A busca por bolas e taco fica dentro da
 * area do pano (o maior componente azul); tudo o que e escuro em volta do
 * pano e a borda. Cada Entity e um AbstractObject (tipo 0) com as
 * Characteristics (tipo 1): {@code color} (red, white, stick, border),
 * {@code position} com as QualityDimensions {@code x} e {@code y} em pixels
 * (centro de pixel), {@code size} em pixels e {@code box} (x0, y0, x1, y1).
 * O taco traz ainda {@code tip} (ponta visivel, o extremo mais afastado da
 * borda da imagem) e {@code angle} (graus, eixo principal); a borda traz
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
    /** Componente claro com lado maior que isto e o taco; abaixo, a bola branca (raio de uns 9 px). */
    public static final int STICK_EXTENT = 40;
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
            for (Component c : comps) {
                if (!c.overlaps(cloth.x0, cloth.y0, cloth.x1, cloth.y1)) {
                    continue;
                }
                if (c.pixelClass == PixelClass.RED) {
                    found.add(new Entity(RED, c, null, null, null));
                } else if (c.pixelClass == PixelClass.LIGHT) {
                    if (c.extent() > STICK_EXTENT) {
                        found.add(new Entity(STICK, c, visibleTip(c, w, h), angleDegrees(c), null));
                    } else {
                        found.add(new Entity(WHITE, c, null, null, null));
                    }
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

    /** Ponta visivel do taco: o extremo do eixo principal mais afastado da borda da imagem (o cabo sai do quadro). */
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
