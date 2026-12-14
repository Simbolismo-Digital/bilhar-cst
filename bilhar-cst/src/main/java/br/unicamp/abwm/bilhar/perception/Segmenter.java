package br.unicamp.abwm.bilhar.perception;

import java.util.ArrayList;
import java.util.List;

/**
 * Classifica os pixels de um frame por cor e separa cada classe em
 * componentes conectados (4-vizinhanca). Trabalho puro sobre a matriz; nao
 * conhece Ideas nem a verdade de campo. Aloca quatro vetores do tamanho do
 * frame por chamada e nada por componente.
 */
public final class Segmenter {

    private Segmenter() { }

    /** Resultado: componentes de cada classe, com pelo menos {@code minSize} pixels. */
    public static List<Component> components(int[][] frame, int minSize) {
        int h = frame.length;
        int w = frame[0].length;
        byte[] cls = new byte[w * h];
        for (int y = 0; y < h; y++) {
            int[] row = frame[y];
            int base = y * w;
            for (int x = 0; x < w; x++) {
                cls[base + x] = (byte) PixelClass.of(row[x]).ordinal();
            }
        }
        PixelClass[] classes = PixelClass.values();
        int[] label = new int[w * h];
        int[] queue = new int[w * h];
        int[] xs = new int[w * h];
        int[] ys = new int[w * h];
        List<Component> out = new ArrayList<>();
        int next = 1;
        for (int start = 0; start < w * h; start++) {
            if (label[start] != 0) {
                continue;
            }
            byte c = cls[start];
            int head = 0;
            int tail = 0;
            queue[tail++] = start;
            label[start] = next;
            int n = 0;
            int x0 = w;
            int y0 = h;
            int x1 = -1;
            int y1 = -1;
            double sx = 0;
            double sy = 0;
            double sxx = 0;
            double syy = 0;
            double sxy = 0;
            while (head < tail) {
                int p = queue[head++];
                int x = p % w;
                int y = p / w;
                xs[n] = x;
                ys[n] = y;
                n++;
                if (x < x0) {
                    x0 = x;
                }
                if (x > x1) {
                    x1 = x;
                }
                if (y < y0) {
                    y0 = y;
                }
                if (y > y1) {
                    y1 = y;
                }
                sx += x;
                sy += y;
                sxx += (double) x * x;
                syy += (double) y * y;
                sxy += (double) x * y;
                if (x > 0 && label[p - 1] == 0 && cls[p - 1] == c) {
                    label[p - 1] = next;
                    queue[tail++] = p - 1;
                }
                if (x < w - 1 && label[p + 1] == 0 && cls[p + 1] == c) {
                    label[p + 1] = next;
                    queue[tail++] = p + 1;
                }
                if (y > 0 && label[p - w] == 0 && cls[p - w] == c) {
                    label[p - w] = next;
                    queue[tail++] = p - w;
                }
                if (y < h - 1 && label[p + w] == 0 && cls[p + w] == c) {
                    label[p + w] = next;
                    queue[tail++] = p + w;
                }
            }
            next++;
            if (n >= minSize) {
                // Os buffers xs/ys sao reaproveitados entre componentes: o
                // Component le os n primeiros no construtor e nao os guarda.
                out.add(new Component(classes[c], n, x0, y0, x1, y1, sx, sy, sxx, syy, sxy, xs, ys));
            }
        }
        return out;
    }
}
