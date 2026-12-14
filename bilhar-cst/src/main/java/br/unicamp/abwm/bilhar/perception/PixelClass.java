package br.unicamp.abwm.bilhar.perception;

/**
 * Classe de cor de um pixel, pela regra escrita a mao da F4 (linha de base).
 * Os limiares vieram da medicao dos frames da gravacao padrao: pano azul
 * (31, 78, 145), bola vermelha (192, 23, 24), bola branca (202, 197, 180),
 * taco de madeira clara (181, 176, 157), tabelas e carpete escuros (70, 41, 24).
 * O taco e a bola branca caem na mesma classe LIGHT e sao separados pela
 * forma do componente (o taco e alongado).
 */
public enum PixelClass {
    CLOTH,
    RED,
    LIGHT,
    DARK;

    public static PixelClass of(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        if (b > r + 30 && b > g && b > 90) {
            return CLOTH;
        }
        if (r > 100 && r > g + 50 && r > b + 50) {
            return RED;
        }
        if (r > 140 && g > 130 && b > 110) {
            return LIGHT;
        }
        return DARK;
    }
}
