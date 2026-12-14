package br.unicamp.abwm.bilhar.perception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.cst.representation.idea.Idea;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * Casos que a gravacao padrao nao exercita, com frames sinteticos: frame sem
 * pano, Entity que some e volta, e salto maior que o permitido.
 */
class PerceptionSyntheticTest {

    static final int W = 200;
    static final int H = 120;
    static final int CLOTH = 0x1F4E91;
    static final int DARK = 0x463018;
    static final int RED = 0xC01818;
    static final int WHITE = 0xDCDCD2;

    static int[][] filled(int rgb) {
        int[][] f = new int[H][W];
        for (int[] row : f) {
            Arrays.fill(row, rgb);
        }
        return f;
    }

    static void disc(int[][] f, int cx, int cy, int r, int rgb) {
        for (int y = Math.max(0, cy - r); y <= Math.min(H - 1, cy + r); y++) {
            for (int x = Math.max(0, cx - r); x <= Math.min(W - 1, cx + r); x++) {
                if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r) {
                    f[y][x] = rgb;
                }
            }
        }
    }

    static Idea frame(int index, int[][] pixels) {
        Idea frame = new Idea(CameraSensorCodelet.FRAME, pixels, 1);
        frame.add(new Idea(CameraSensorCodelet.INDEX, index, 1));
        frame.add(new Idea(CameraSensorCodelet.TIME, index / 30.0, 1));
        return frame;
    }

    @Test
    void semPanoSoABordaAparece() {
        int[][] f = filled(DARK);
        disc(f, 50, 50, 9, RED);
        Idea entities = Perception.perceive(frame(0, f), null);
        assertEquals(1, Perception.entitiesOf(entities).size(), "sem pano nao ha onde procurar bolas");
        Idea border = Perception.byColor(entities, Perception.BORDER);
        assertNotNull(border);
        assertNull(Perception.byColor(entities, Perception.RED));
        assertEquals(0, entities.get(CameraSensorCodelet.INDEX).getValue());
    }

    @Test
    void entityQueSomeEVoltaGanhaNomeNovoEAOutraMantemONome() {
        int[][] f0 = filled(CLOTH);
        disc(f0, 40, 60, 9, RED);
        disc(f0, 150, 60, 9, WHITE);
        Idea e0 = Perception.perceive(frame(0, f0), null);
        String red = Perception.byColor(e0, Perception.RED).getName();
        String white = Perception.byColor(e0, Perception.WHITE).getName();
        assertNotEquals(red, white);
        assertNull(Perception.byColor(e0, Perception.BORDER), "sem pixels escuros nao ha borda");

        int[][] f1 = filled(CLOTH);
        disc(f1, 43, 61, 9, RED);
        Idea e1 = Perception.perceive(frame(1, f1), e0);
        assertEquals(red, Perception.byColor(e1, Perception.RED).getName(), "A se moveu 3 px e continua A");
        assertNull(Perception.byColor(e1, Perception.WHITE));

        int[][] f2 = filled(CLOTH);
        disc(f2, 46, 62, 9, RED);
        disc(f2, 150, 60, 9, WHITE);
        Idea e2 = Perception.perceive(frame(2, f2), e1);
        assertEquals(red, Perception.byColor(e2, Perception.RED).getName());
        String whiteAgain = Perception.byColor(e2, Perception.WHITE).getName();
        assertNotEquals(white, whiteAgain, "quem some e volta e uma Entity nova");
        assertNotEquals(red, whiteAgain);
    }

    @Test
    void saltoMaiorQueOPermitidoEhOutraEntity() {
        int[][] f0 = filled(CLOTH);
        disc(f0, 40, 60, 9, RED);
        Idea e0 = Perception.perceive(frame(0, f0), null);
        String red = Perception.byColor(e0, Perception.RED).getName();

        int[][] f1 = filled(CLOTH);
        disc(f1, 40 + (int) Perception.MAX_JUMP + 10, 60, 9, RED);
        Idea e1 = Perception.perceive(frame(1, f1), e0);
        assertNotEquals(red, Perception.byColor(e1, Perception.RED).getName(), "saltou mais que MAX_JUMP: nome novo");

        int[][] f2 = filled(CLOTH);
        disc(f2, 40 + (int) Perception.MAX_JUMP - 10, 60, 9, RED);
        Idea e2 = Perception.perceive(frame(2, f2), e0);
        assertEquals(red, Perception.byColor(e2, Perception.RED).getName(), "dentro de MAX_JUMP: mesmo nome");
    }
}
