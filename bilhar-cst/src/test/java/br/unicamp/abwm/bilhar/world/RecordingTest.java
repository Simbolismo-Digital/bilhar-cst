package br.unicamp.abwm.bilhar.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.unicamp.abwm.bilhar.world.GroundTruth.BallState;
import br.unicamp.abwm.bilhar.world.GroundTruth.Event;
import br.unicamp.abwm.bilhar.world.GroundTruth.Frame;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * F2. A sequencia gravada pelo simulador (pooltool, mesa de carambola,
 * camera acima da mesa) contem os cinco eventos da descricao detalhada do
 * artigo (secao 6.3), na ordem, conferidos pela verdade de campo:
 * 1. o taco se move (impulso externo) ate bater em A;
 * 2. o taco bate em A e A ganha velocidade;
 * 3. A rola;
 * 4. A bate em B, para, e B ganha velocidade;
 * 5. B rola ate a borda (tabela).
 * Depois da tabela B ainda rola de volta e para: e o sexto episodio da
 * Figura 29, que a descricao detalhada nao cobre.
 */
class RecordingTest {

    static final Path DIR = Path.of("src/test/resources/recordings/padrao");
    /** Abaixo disto a bola conta como parada: a tacada e "stun" e A ainda arrasta uns milimetros. */
    static final double STOPPED = 0.1; // m/s

    static Recording rec;
    static GroundTruth g;

    @BeforeAll
    static void load() {
        rec = Recording.load(DIR);
        g = GroundTruth.load(DIR.resolve("truth.json"));
    }

    @Test
    void sequenciaTemOsCincoEventosNaOrdem() {
        List<Event> stickBall = g.events(GroundTruth.STICK_BALL);
        List<Event> ballBall = g.events(GroundTruth.BALL_BALL);
        List<Event> cushion = g.events(GroundTruth.BALL_CUSHION);

        // 2. taco bate em A no instante zero
        assertEquals(1, stickBall.size());
        assertEquals(0.0, stickBall.get(0).t, 1e-9);
        assertTrue(stickBall.get(0).involves(GroundTruth.BALL_A));

        // 4. uma unica colisao A-B
        assertEquals(1, ballBall.size());
        Event ab = ballBall.get(0);
        assertTrue(ab.involves(GroundTruth.BALL_A) && ab.involves(GroundTruth.BALL_B));
        assertTrue(ab.t > 0);

        // 5. B bate numa unica tabela, depois de A; A nunca bate em tabela
        assertEquals(1, cushion.size());
        assertTrue(cushion.get(0).involves(GroundTruth.BALL_B));
        assertFalse(cushion.get(0).involves(GroundTruth.BALL_A));
        assertTrue(cushion.get(0).t > ab.t);

        // ordem global dos tres eventos de contato
        List<Event> contacts = g.events().stream()
            .filter(e -> e.type.equals(GroundTruth.STICK_BALL)
                || e.type.equals(GroundTruth.BALL_BALL)
                || e.type.equals(GroundTruth.BALL_CUSHION))
            .toList();
        assertEquals(List.of(GroundTruth.STICK_BALL, GroundTruth.BALL_BALL, GroundTruth.BALL_CUSHION),
            contacts.stream().map(e -> e.type).toList());
    }

    @Test
    void tacoSeMoveAntesDoImpactoEDesapareceDepois() {
        int impact = g.frameAt(0.0);
        assertTrue(impact > 5, "precisa de varios frames de taco em movimento");
        double previous = Double.MAX_VALUE;
        for (int i = 0; i < impact; i++) {
            Frame f = g.frame(i);
            assertTrue(f.t < 0);
            assertTrue(f.stickVisible(), "taco visivel no frame " + i);
            double[] tip = f.stickTipPx();
            double[] a = f.ballPx(GroundTruth.BALL_A);
            double dist = Math.hypot(tip[0] - a[0], tip[1] - a[1]);
            assertTrue(dist <= previous + 1e-6, "a ponta do taco se aproxima de A no frame " + i);
            previous = dist;
            // 1. so o taco se move: as bolas ficam paradas
            assertTrue(f.ball(GroundTruth.BALL_A).stationary());
            assertTrue(f.ball(GroundTruth.BALL_B).stationary());
        }
        for (int i = impact + 1; i < g.frames().size(); i++) {
            assertNull(g.frame(i).stick_px, "taco escondido depois do impacto, frame " + i);
        }
    }

    @Test
    void aRolaAteBEParaNoContato() {
        Event ab = g.events(GroundTruth.BALL_BALL).get(0);
        int impact = g.frameAt(0.0);
        int hit = g.frameAt(ab.t);
        assertTrue(hit - impact >= 5, "A precisa aparecer em movimento em varios frames");

        // 3. A em movimento entre o impacto e a colisao; B parada
        for (int i = impact + 1; i < hit; i++) {
            Frame f = g.frame(i);
            assertTrue(f.ball(GroundTruth.BALL_A).speed > 0.3, "A rolando no frame " + i);
            assertTrue(f.ball(GroundTruth.BALL_B).stationary(), "B parada no frame " + i);
        }

        // 4. logo depois da colisao A esta (quase) parada e B em movimento
        Frame after = g.frame(Math.min(hit + 2, g.frames().size() - 1));
        assertTrue(after.ball(GroundTruth.BALL_A).speed < STOPPED, "A para no contato: " + after.ball(GroundTruth.BALL_A).speed);
        assertTrue(after.ball(GroundTruth.BALL_B).speed > 0.3, "B ganha velocidade");

        // A se desloca menos de um centimetro do contato ate o fim
        BallState aHit = g.frame(hit).ball(GroundTruth.BALL_A);
        BallState aEnd = g.frame(g.frames().size() - 1).ball(GroundTruth.BALL_A);
        assertTrue(Math.hypot(aEnd.x - aHit.x, aEnd.y - aHit.y) < 0.01);
    }

    @Test
    void bRolaAteATabelaEDepoisPara() {
        Event ab = g.events(GroundTruth.BALL_BALL).get(0);
        Event cushion = g.events(GroundTruth.BALL_CUSHION).get(0);
        int hit = g.frameAt(ab.t);
        int border = g.frameAt(cushion.t);
        for (int i = hit + 1; i < border; i++) {
            assertTrue(g.frame(i).ball(GroundTruth.BALL_B).speed > 0.1, "B rolando no frame " + i);
        }
        // B encosta na tabela: a uma distancia de um raio de alguma borda
        BallState b = g.frame(border).ball(GroundTruth.BALL_B);
        GroundTruth.Table t = g.table();
        double toEdge = Math.min(Math.min(b.x, t.w - b.x), Math.min(b.y, t.l - b.y));
        assertTrue(toEdge < t.ball_radius + 0.03, "B na borda: " + toEdge);

        // Fim: tudo parado, B longe da tabela (voltou e parou)
        Frame last = g.frame(g.frames().size() - 1);
        assertTrue(last.ball(GroundTruth.BALL_A).stationary());
        assertTrue(last.ball(GroundTruth.BALL_B).stationary());
        assertEquals(1, g.events(GroundTruth.ROLLING_STATIONARY).stream().filter(e -> e.involves(GroundTruth.BALL_B)).count());
    }

    @Test
    void framesSaoImagensRgbComOTempoCerto() {
        assertEquals(g.frames().size(), rec.frames());
        assertTrue(rec.frames() > 60);
        int[][] f0 = rec.frame(0);
        assertEquals(rec.height(), f0.length);
        assertEquals(rec.width(), f0[0].length);
        for (int i = 0; i < rec.frames(); i += 17) {
            assertEquals(g.frame(i).t, rec.time(i), 1e-6);
            int[][] f = rec.frame(i);
            assertEquals(rec.height(), f.length);
            // ha pixels azuis (pano), vermelhos (A) e claros (B)
            assertTrue(countBluish(f) > f.length * f[0].length / 4, "pano azul no frame " + i);
            double[] a = g.frame(i).ballPx(GroundTruth.BALL_A);
            double[] b = g.frame(i).ballPx(GroundTruth.BALL_B);
            assertNotNull(a);
            assertNotNull(b);
            assertTrue(isReddish(f[(int) a[1]][(int) a[0]]), "centro de A e vermelho no frame " + i);
            assertTrue(isLight(f[(int) b[1]][(int) b[0]]), "centro de B e claro no frame " + i);
        }
        // frame(i) devolve sempre uma copia nova: alterar uma nao altera a proxima
        int[][] x = rec.frame(0);
        int original = x[0][0];
        x[0][0] = original ^ 0x123456;
        assertEquals(original, rec.frame(0)[0][0]);
        assertEquals(original, f0[0][0]);
    }

    /** Pixels em que o azul domina o vermelho: o pano da mesa. */
    private static int countBluish(int[][] f) {
        int n = 0;
        for (int[] row : f) {
            for (int v : row) {
                if ((v & 0xFF) > 0x50 && (v & 0xFF) > ((v >> 16) & 0xFF) + 0x20) {
                    n++;
                }
            }
        }
        return n;
    }

    private static boolean isReddish(int rgb) {
        int r = (rgb >> 16) & 0xFF, gr = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        return r > 0x80 && r > gr + 0x40 && r > b + 0x40;
    }

    private static boolean isLight(int rgb) {
        int r = (rgb >> 16) & 0xFF, gr = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        return r > 0xA0 && gr > 0xA0 && b > 0x80;
    }
}
