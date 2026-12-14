package br.unicamp.abwm.bilhar;

import br.unicamp.abwm.bilhar.sensor.CameraSensorCodelet;
import br.unicamp.abwm.bilhar.world.Recording;
import br.unicamp.cst.core.entities.MemoryObject;
import br.unicamp.cst.core.entities.Mind;
import br.unicamp.cst.representation.idea.Idea;
import java.util.List;

/**
 * Depuracao do sensor (F3): uma unica rodada da gravacao numa Mind do CST,
 * com o CameraSensorCodelet publicando na memoria CAMERA e um codelet
 * observador registrando o que chega. Para cada frame: cor media, pixels
 * que mudaram em relacao ao anterior e a regiao que mudou, chegada e
 * intervalo na memoria, e se a ordem esta certa. Janela, console e
 * {@code build/sensor-debug/resumo.txt} como em {@link DebugRun}.
 *
 * <pre>
 * uso: SensorDebug [--recording pasta] [--no-window]
 * </pre>
 */
public final class SensorDebug extends DebugRun<SensorDebug.FrameStat> {

    /** Soma das diferencas absolutas de R, G e B acima da qual um pixel conta como mudado (ruido do JPEG fica abaixo). */
    static final int CHANGE_THRESHOLD = 60;

    static final String[] COLUMNS = {
        "#", "index", "t (s)", "dt (s)", "chegada (ms)", "intervalo (ms)", "idea id",
        "tamanho", "RGB medio", "pixels mudados", "regiao mudada", "ordem"
    };

    /** O que o observador registrou de um frame recebido. */
    record FrameStat(
            int seq, int index, double t, long timestamp, long ideaId, String ideaTree,
            int width, int height, double meanR, double meanG, double meanB,
            int changed, int x0, int y0, int x1, int y1, Idea idea) implements Row {

        String region() {
            return changed == 0 ? "-" : String.format("(%d,%d)-(%d,%d)", x0, y0, x1, y1);
        }

        @Override
        public int[][] pixels() {
            return (int[][]) idea.getValue();
        }

        @Override
        public Idea shown() {
            return idea;
        }

        @Override
        public String caption() {
            return String.format("Idea publicada em CAMERA no frame %d (t=%.3f s, timestamp %d)", index, t, timestamp);
        }

        @Override
        public String status(int seq, int total) {
            return String.format("  frame %d de %d recebidos   index=%d   t=%.3f s   idea<%d>", seq + 1, total, index, t, ideaId);
        }
    }

    public static void main(String[] args) throws InterruptedException {
        new SensorDebug().run(args);
    }

    @Override
    String name() {
        return "sensor-debug";
    }

    @Override
    String windowTitle() {
        return "bilhar: sensor CAMERA";
    }

    @Override
    String[] columns() {
        return COLUMNS;
    }

    @Override
    String tableFormat() {
        return "%4s %5s %7s %6s %12s %14s %7s %8s %12s %14s %22s  %s%n";
    }

    @Override
    MemoryObject wire(Mind mind, MemoryObject camera) {
        return camera;
    }

    @Override
    String watched() {
        return CameraSensorCodelet.MEMORY;
    }

    @Override
    FrameStat analyze(int seq, Arrival arrival, FrameStat previous) {
        return measure(seq, arrival.payload(), arrival.timestamp(), previous == null ? null : previous.pixels());
    }

    @Override
    void print(FrameStat s) {
        System.out.printf("CAMERA  index=%3d  t=%6.3f s  timestamp=%d  idea<%d>%n", s.index(), s.t(), s.timestamp(), s.ideaId());
        if (s.seq() == 0) {
            System.out.print(s.ideaTree());
        }
    }

    @Override
    Object[] cells(List<FrameStat> rows, int i) {
        return row(rows, i);
    }

    @Override
    String summaryTitle() {
        return "resumo dos frames recebidos em CAMERA";
    }

    /** Mede um frame recebido: cor media e pixels que mudaram em relacao ao frame anterior. */
    static FrameStat measure(int seq, Idea idea, long timestamp, int[][] previous) {
        int[][] px = (int[][]) idea.getValue();
        int h = px.length;
        int w = px[0].length;
        long sr = 0;
        long sg = 0;
        long sb = 0;
        int changed = 0;
        int x0 = Integer.MAX_VALUE;
        int y0 = Integer.MAX_VALUE;
        int x1 = -1;
        int y1 = -1;
        for (int y = 0; y < h; y++) {
            int[] row = px[y];
            for (int x = 0; x < w; x++) {
                int v = row[x];
                int r = (v >> 16) & 0xFF;
                int g = (v >> 8) & 0xFF;
                int b = v & 0xFF;
                sr += r;
                sg += g;
                sb += b;
                if (previous != null) {
                    int p = previous[y][x];
                    int d = Math.abs(r - ((p >> 16) & 0xFF)) + Math.abs(g - ((p >> 8) & 0xFF)) + Math.abs(b - (p & 0xFF));
                    if (d > CHANGE_THRESHOLD) {
                        changed++;
                        x0 = Math.min(x0, x);
                        y0 = Math.min(y0, y);
                        x1 = Math.max(x1, x);
                        y1 = Math.max(y1, y);
                    }
                }
            }
        }
        double n = (double) w * h;
        int index = (Integer) idea.get(CameraSensorCodelet.INDEX).getValue();
        double t = (Double) idea.get(CameraSensorCodelet.TIME).getValue();
        return new FrameStat(seq, index, t, timestamp, idea.getId(), idea.toStringFull(true),
            w, h, sr / n, sg / n, sb / n, changed, x0, y0, x1, y1, idea);
    }

    /** Valores de uma linha da tabela, na ordem de {@link #COLUMNS}. */
    static Object[] row(List<FrameStat> stats, int i) {
        FrameStat s = stats.get(i);
        FrameStat p = i > 0 ? stats.get(i - 1) : null;
        long first = stats.get(0).timestamp();
        String order;
        if (p == null) {
            order = s.index() == 0 ? "ok" : "comeca em " + s.index();
        } else if (s.index() == p.index() + 1) {
            order = "ok";
        } else if (s.index() == p.index()) {
            order = "REPETIDO";
        } else {
            order = "PULOU " + (s.index() - p.index() - 1);
        }
        return new Object[] {
            s.seq(),
            s.index(),
            String.format("%.3f", s.t()),
            p == null ? "-" : String.format("%.3f", s.t() - p.t()),
            s.timestamp() - first,
            p == null ? "-" : String.valueOf(s.timestamp() - p.timestamp()),
            s.ideaId(),
            s.width() + "x" + s.height(),
            String.format("%3.0f %3.0f %3.0f", s.meanR(), s.meanG(), s.meanB()),
            p == null ? "-" : String.valueOf(s.changed()),
            p == null ? "-" : s.region(),
            order,
        };
    }

    @Override
    List<String> summary(List<FrameStat> stats, Recording rec, CameraSensorCodelet sensor, long elapsed) {
        if (stats.isEmpty()) {
            return List.of(
                String.format("frames recebidos: 0 de %d na gravacao (o sensor publicou %d)", rec.frames(), sensor.published()),
                "nenhum frame chegou ao observador: confira o nome da memoria e as ligacoes de entrada/saida",
                String.format("duracao da rodada: %.2f s", elapsed / 1000.0));
        }
        int repeated = 0;
        int skipped = 0;
        long minGap = Long.MAX_VALUE;
        long maxGap = 0;
        long sumGap = 0;
        int moving = 0;
        for (int i = 1; i < stats.size(); i++) {
            FrameStat s = stats.get(i);
            FrameStat p = stats.get(i - 1);
            if (s.index() == p.index()) {
                repeated++;
            } else if (s.index() > p.index() + 1) {
                skipped += s.index() - p.index() - 1;
            }
            long gap = s.timestamp() - p.timestamp();
            minGap = Math.min(minGap, gap);
            maxGap = Math.max(maxGap, gap);
            sumGap += gap;
            if (s.changed() > 0) {
                moving++;
            }
        }
        int gaps = Math.max(1, stats.size() - 1);
        return List.of(
            String.format("frames recebidos: %d de %d na gravacao (repetidos %d, pulados %d)",
                stats.size(), rec.frames(), repeated, skipped),
            String.format("t: de %.3f a %.3f s", stats.get(0).t(), stats.get(stats.size() - 1).t()),
            String.format("intervalo entre chegadas: medio %.1f ms, min %d ms, max %d ms (periodo da gravacao %.1f ms)",
                (double) sumGap / gaps, minGap == Long.MAX_VALUE ? 0 : minGap, maxGap, 1000.0 / rec.fps()),
            String.format("frames com pixels mudados em relacao ao anterior: %d de %d (limiar %d na soma |dR|+|dG|+|dB|)",
                moving, stats.size() - 1, CHANGE_THRESHOLD),
            String.format("duracao da rodada: %.2f s", elapsed / 1000.0));
    }
}
