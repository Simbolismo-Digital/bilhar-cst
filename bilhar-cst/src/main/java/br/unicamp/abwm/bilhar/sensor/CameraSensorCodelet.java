package br.unicamp.abwm.bilhar.sensor;

import br.unicamp.abwm.bilhar.world.Recording;
import br.unicamp.cst.core.entities.Codelet;
import br.unicamp.cst.core.entities.MemoryObject;
import br.unicamp.cst.representation.idea.Idea;

/**
 * Sensor da camera (F3). Le uma {@link Recording} e publica, a cada ciclo,
 * um frame na memoria sensorial {@value #MEMORY} como uma {@link Idea}:
 *
 * <pre>
 * - frame: int[linha][coluna] (RGB empacotado)   tipo 1, Property: a matriz e o icone
 *    - index: i                                   tipo 1
 *    - t: instante do frame em segundos           tipo 1
 * </pre>
 *
 * A publicacao segue a cadencia da gravacao: o frame k sai no instante
 * {@code t0 + k / fps}, com t0 o instante em que o frame 0 foi publicado. O Timer do CST agenda o proximo ciclo
 * {@code timeStep} ms depois do FIM do anterior, entao o sensor recalcula o
 * {@code timeStep} a cada ciclo descontando o tempo gasto (ler o JPEG,
 * notificar observadores). Cada frame vira uma Idea nova; nada e
 * reaproveitado entre ciclos. Depois do ultimo frame o codelet para de
 * iterar ({@link #setLoop(boolean)}).
 *
 * <p>Limite conhecido: a Idea traz so a imagem e o instante, nao a origem
 * sensorial (dispositivo, pose da camera, resolucao, canais) que a secao 5.2
 * do artigo atribui a uma Characteristic de sensor. Ver DECISOES.md.
 */
public final class CameraSensorCodelet extends Codelet {

    /** Nome da memoria sensorial de saida. */
    public static final String MEMORY = "CAMERA";

    public static final String FRAME = "frame";
    public static final String INDEX = "index";
    public static final String TIME = "t";

    private final Recording recording;
    private final long periodNanos;
    private MemoryObject output;
    /** Escrito pela thread do Timer do CST, lido por quem espera o fim. */
    private volatile int next = 0;
    private long startNanos = -1;

    public CameraSensorCodelet(Recording recording) {
        this.recording = recording;
        this.periodNanos = Math.round(1e9 / recording.fps());
        setName("CameraSensor");
        setTimeStep(periodMillis());
    }

    /** Periodo nominal entre frames, em ms (arredondado; o exato e {@code 1000 / fps}). */
    public long periodMillis() {
        return Math.max(1L, Math.round(periodNanos / 1e6));
    }

    @Override
    public void accessMemoryObjects() {
        output = (MemoryObject) getOutput(MEMORY, 0);
    }

    @Override
    public void calculateActivation() {
        // nao usa ativacao
    }

    @Override
    public void proc() {
        if (next >= recording.frames()) {
            setLoop(false);
            return;
        }
        output.setI(frameIdea(recording, next));
        if (startNanos < 0) {
            // O relogio comeca quando o frame 0 sai, para o aquecimento do
            // primeiro ciclo (decodificador de JPEG) nao adiantar os seguintes.
            startNanos = System.nanoTime();
        }
        next++;
        if (next >= recording.frames()) {
            setLoop(false);
            return;
        }
        long due = startNanos + next * periodNanos;
        setTimeStep(Math.max(0L, (due - System.nanoTime()) / 1_000_000L));
    }

    /** Monta a Idea de um frame: imagem como valor, instante e indice como filhos. */
    public static Idea frameIdea(Recording recording, int index) {
        Idea frame = new Idea(FRAME, recording.frame(index), 1);
        frame.add(new Idea(INDEX, index, 1));
        frame.add(new Idea(TIME, recording.time(index), 1));
        return frame;
    }

    /** Quantos frames ja foram publicados. */
    public int published() {
        return next;
    }

    /** Verdadeiro depois que o ultimo frame foi publicado. */
    public boolean finished() {
        return next >= recording.frames();
    }
}
