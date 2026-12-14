package br.unicamp.abwm.bilhar.world;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * Uma sequencia gravada pelo simulador (pasta com {@code meta.json},
 * {@code truth.json} e {@code frames/NNNN.jpg}).
 *
 * <p>O que o sensor ve: {@link #frame(int)} devolve a imagem como matriz
 * {@code int[linha][coluna]} com o RGB empacotado ({@code 0xRRGGBB}), e
 * {@link #time(int)} o instante do frame em segundos (negativo durante o
 * movimento do taco, zero no impacto). A verdade de campo ({@code truth.json}
 * na mesma pasta) nao e exposta por esta classe: so os testes a leem, pela
 * classe {@code GroundTruth} do conjunto de testes.
 */
public final class Recording {

    private final Path dir;
    private final int frames;
    private final double fps;
    private final int width;
    private final int height;
    private final double tFirst;

    private Recording(Path dir, JsonObject meta) {
        this.dir = dir;
        this.frames = meta.get("frames").getAsInt();
        this.fps = meta.get("fps").getAsDouble();
        this.width = meta.get("width").getAsInt();
        this.height = meta.get("height").getAsInt();
        this.tFirst = meta.get("t_first").getAsDouble();
    }

    public static Recording load(Path dir) {
        try {
            JsonObject meta = new Gson().fromJson(Files.readString(dir.resolve("meta.json")), JsonObject.class);
            return new Recording(dir, meta);
        } catch (IOException e) {
            throw new UncheckedIOException("nao consegui ler " + dir.resolve("meta.json"), e);
        }
    }

    public Path dir() {
        return dir;
    }

    public int frames() {
        return frames;
    }

    public double fps() {
        return fps;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    /** Instante do frame {@code i}, em segundos. */
    public double time(int i) {
        return tFirst + i / fps;
    }

    /** Frame {@code i} como {@code int[altura][largura]} com RGB empacotado. Sempre uma copia nova. */
    public int[][] frame(int i) {
        Path file = dir.resolve("frames").resolve(String.format("%04d.jpg", i));
        BufferedImage img;
        try {
            img = ImageIO.read(file.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException("nao consegui ler " + file, e);
        }
        if (img == null) {
            throw new IllegalStateException("formato de imagem nao reconhecido: " + file);
        }
        int[][] out = new int[img.getHeight()][img.getWidth()];
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                out[y][x] = img.getRGB(x, y) & 0xFFFFFF;
            }
        }
        return out;
    }
}
