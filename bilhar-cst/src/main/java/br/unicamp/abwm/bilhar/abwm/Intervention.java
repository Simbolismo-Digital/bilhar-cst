package br.unicamp.abwm.bilhar.abwm;

import br.unicamp.abwm.bilhar.affordance.Model;

/**
 * A intervencao que o agente escolhe (F8): quando o impulso externo no taco
 * comeca e com que forca, relativa a tacada de que o modelo foi aprendido.
 * E a entrada da previsao alem da Situation inicial; o resultado da jogada
 * nao entra.
 *
 * <p>A forca {@code strength} e a razao entre a velocidade da tacada e a da
 * tacada aprendida. Com o recuo do taco fixo e aceleracao constante, a
 * velocidade no impacto e a raiz de 2 vezes a aceleracao vezes o recuo:
 * para chegar a {@code strength} vezes a velocidade, a aceleracao e
 * {@code strength} ao quadrado vezes a aprendida.
 *
 * @param start    instante (s) em que o impulso comeca
 * @param strength velocidade da tacada sobre a da tacada aprendida
 * @param spin     efeito vertical da tacada (ponto de contato do taco na bola,
 *                 em raios: negativo para baixo, positivo para cima); decide o
 *                 que a bola faz depois de bater em outra (Adicional)
 */
public record Intervention(double start, double strength, double spin) {

    /** O modelo com a aceleracao do taco desta intervencao. */
    public Model apply(Model learned) {
        return learned.withStickAcceleration(learned.stickAcceleration() * strength * strength);
    }
}
