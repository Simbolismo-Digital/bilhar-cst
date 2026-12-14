package br.unicamp.abwm.bilhar.perception;

/**
 * Componente conectado (4-vizinhanca) de pixels de uma mesma classe.
 * Guarda contagem, caixa envolvente, momentos de primeira e segunda ordem e
 * os dois extremos do componente ao longo do eixo principal. Posicoes em
 * pixels seguem a convencao de centro de pixel: o pixel de indice i cobre
 * [i, i + 1) e tem centro em i + 0,5.
 */
public final class Component {

    public final PixelClass pixelClass;
    public final int size;
    public final int x0;
    public final int y0;
    public final int x1;
    public final int y1;
    public final double centerX;
    public final double centerY;
    /** Direcao do eixo principal, unitaria (dx, dy); (1, 0) para componentes redondos. */
    public final double axisX;
    public final double axisY;
    /** Extremo do componente no sentido de -eixo, centro de pixel (x, y). */
    public final double[] endA;
    /** Extremo do componente no sentido de +eixo, centro de pixel (x, y). */
    public final double[] endB;

    /**
     * @param pixelXs coordenadas x dos pixels do componente (so os {@code size} primeiros sao lidos)
     * @param pixelYs coordenadas y dos pixels do componente
     */
    Component(PixelClass pixelClass, int size, int x0, int y0, int x1, int y1,
              double sumX, double sumY, double sumXX, double sumYY, double sumXY,
              int[] pixelXs, int[] pixelYs) {
        this.pixelClass = pixelClass;
        this.size = size;
        this.x0 = x0;
        this.y0 = y0;
        this.x1 = x1;
        this.y1 = y1;
        // momentos sobre centros de pixel
        double mx = sumX / size + 0.5;
        double my = sumY / size + 0.5;
        this.centerX = mx;
        this.centerY = my;
        double cxx = sumXX / size - (sumX / size) * (sumX / size);
        double cyy = sumYY / size - (sumY / size) * (sumY / size);
        double cxy = sumXY / size - (sumX / size) * (sumY / size);
        // autovetor da maior variancia da matriz [cxx cxy; cxy cyy]
        double tr = cxx + cyy;
        double det = cxx * cyy - cxy * cxy;
        double disc = Math.sqrt(Math.max(0, tr * tr / 4 - det));
        double l1 = tr / 2 + disc;
        double ax;
        double ay;
        if (Math.abs(cxy) > 1e-9) {
            ax = l1 - cyy;
            ay = cxy;
        } else if (cxx >= cyy) {
            ax = 1;
            ay = 0;
        } else {
            ax = 0;
            ay = 1;
        }
        double norm = Math.hypot(ax, ay);
        this.axisX = ax / norm;
        this.axisY = ay / norm;
        double minProj = Double.POSITIVE_INFINITY;
        double maxProj = Double.NEGATIVE_INFINITY;
        int iMin = 0;
        int iMax = 0;
        for (int i = 0; i < size; i++) {
            double p = (pixelXs[i] + 0.5 - mx) * axisX + (pixelYs[i] + 0.5 - my) * axisY;
            if (p < minProj) {
                minProj = p;
                iMin = i;
            }
            if (p > maxProj) {
                maxProj = p;
                iMax = i;
            }
        }
        this.endA = new double[] {pixelXs[iMin] + 0.5, pixelYs[iMin] + 0.5};
        this.endB = new double[] {pixelXs[iMax] + 0.5, pixelYs[iMax] + 0.5};
    }

    public int width() {
        return x1 - x0 + 1;
    }

    public int height() {
        return y1 - y0 + 1;
    }

    /** Maior lado da caixa envolvente. */
    public int extent() {
        return Math.max(width(), height());
    }

    /** Verdadeiro se a caixa envolvente cruza o retangulo dado (inclusivo). */
    public boolean overlaps(int bx0, int by0, int bx1, int by1) {
        return !(x1 < bx0 || x0 > bx1 || y1 < by0 || y0 > by1);
    }

    @Override
    public String toString() {
        return String.format("%s n=%d centro=(%.1f, %.1f) caixa=(%d,%d)-(%d,%d)", pixelClass, size, centerX, centerY, x0, y0, x1, y1);
    }
}
