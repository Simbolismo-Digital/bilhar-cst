package br.unicamp.abwm.bilhar.abwm;

import br.unicamp.abwm.bilhar.world.Recording;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Uma jogada gravada (F8): a gravacao e o que o {@code meta.json} diz da
 * jogada que o agente escolheu (a intervencao e a posicao das bolas). Do
 * {@code meta.json} a previsao so le a intervencao: quando o impulso comeca e
 * a velocidade da tacada. O resultado da jogada ({@code truth.json}) nao e
 * lido.
 *
 * @param number numero do episodio na sessao (1 e a jogada padrao)
 * @param dir    pasta da gravacao
 * @param recording a gravacao
 * @param meta   o {@code meta.json}
 */
public record Shot(int number, Path dir, Recording recording, JsonObject meta) {

    public static Shot load(int number, Path dir) {
        try {
            JsonObject meta = JsonParser.parseString(Files.readString(dir.resolve("meta.json"))).getAsJsonObject();
            return new Shot(number, dir, Recording.load(dir), meta);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    JsonObject scenario() {
        return meta.getAsJsonObject("scenario");
    }

    /** Velocidade da tacada no impacto, m/s. */
    public double speed() {
        return scenario().get("speed").getAsDouble();
    }

    /** Efeito vertical da tacada (b do pooltool, em raios). */
    public double spin() {
        return scenario().get("backspin").getAsDouble();
    }

    /** Semente do sorteio da jogada, ou nula na jogada padrao. */
    public Long seed() {
        return meta.has("shot_seed") ? meta.get("shot_seed").getAsLong() : null;
    }

    /** Instante em que o impulso no taco comeca: o primeiro frame mais o repouso do taco. */
    public double interventionStart() {
        JsonObject sc = scenario();
        double rest = sc.has("stroke_rest_effective") ? sc.get("stroke_rest_effective").getAsDouble()
            : sc.get("stroke_rest_seconds").getAsDouble();
        return meta.get("t_first").getAsDouble() + rest;
    }

    /** A intervencao desta jogada, com a forca relativa a tacada aprendida. */
    public Intervention intervention(double learnedSpeed) {
        return new Intervention(interventionStart(), speed() / learnedSpeed, spin());
    }

    /** Titulo no seletor de episodios. */
    public String title() {
        Long seed = seed();
        return seed == null
            ? String.format("%d: jogada padrao (aprendizado), %.2f m/s, efeito %.2f", number, speed(), spin())
            : String.format("%d: jogada sorteada, semente %d, %.2f m/s, efeito %.2f", number, seed, speed(), spin());
    }

    /** Os parametros da jogada, em linhas. */
    public List<String> description() {
        JsonObject sc = scenario();
        List<String> out = new ArrayList<>();
        out.add(title());
        out.add(String.format("A em (%.2f, %.2f) m; B a %.2f m de A, na direcao de %.0f graus",
            sc.get("x0").getAsDouble(), sc.get("y0").getAsDouble(), sc.get("distance").getAsDouble(),
            sc.get("angle_deg").getAsDouble()));
        out.add(String.format("tacada: %.2f m/s no impacto, efeito b = %.2f; impulso no taco a partir de t = %.3f s",
            speed(), spin(), interventionStart()));
        out.add(String.format("gravacao: %d frames a %.0f fps, t de %.3f a %.3f s, em %s", recording.frames(),
            recording.fps(), recording.time(0), recording.time(recording.frames() - 1), dir));
        return out;
    }
}
