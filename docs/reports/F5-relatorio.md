# F5: Observational Episode. Entrega para o Gate 0

## Resultado

Um `Habit` (`EpisodeHabit`), executado por um `HabitExecutionerCodelet` do CST, lê a Idea `entities` de cada frame na memória `ENTITIES` e agrega, na memória `EPISODE`, o Observational Episode das Figuras 27 e 28 do artigo: uma Situation por frame, da inicial à final, com as Entities e a velocidade de cada uma derivada da diferença de posição entre Situations. O critério de pronto é cumprido: o Episode cobre a gravação inteira, A, B e a borda estão em todas as Situations e o taco nas anteriores ao impacto, e a estrutura impressa é legível.

| Item | Valor |
|---|---|
| Classes | `episode/Episode` (estrutura e cálculo), `episode/EpisodeHabit` (Habit e ligação na Mind) |
| Memórias | entrada `ENTITIES` e `EPISODE` (realimentada), habits em `EpisodeHabits`, saída `EPISODE` |
| Episode | Idea tipo 4 (categoria Episode), 125 Situations `situation[0]` a `situation[124]`, `start` -0,99 s, `end` 3,143 s |
| Situation | Idea tipo 0, categoria Situation, com `index`, `t`, `role` e as Entities clonadas, cada uma com `velocity` (`vx`, `vy`, `speed`, em px/s) |
| Velocidade contra a verdade de campo | bolas: 43 intervalos de movimento contínuo, razão média percebida/verdade 0,997, pior desvio 8,2%, escala medida 304 px/m; taco: média da tacada 188,2 px/s percebida contra 188,6 na verdade, direção com 0,5 grau de desvio |
| Testes | 5 em `EpisodeTest`, todos passando; suíte inteira com 22 testes |

## A estrutura

```
* episode <id>                       tipo 4, Episode
   * situation[0] <..>               tipo 0, categoria Situation
      * e0 <..>                      Entity (clone da percebida, ids novos)
         - angle, box, color: stick, position, size, tip   (da F4)
         - velocity:                 tipo 1, px/s
            * vx [0.0]               tipo 3
            * vy [0.0]
            - speed: 0.0
      * e1 ... color: red
      * e2 ... color: white
      * e3 ... color: border
      - index: 0
      - role: initial
      - t: -0.99
   * situation[1] ... role: intermediate
   ...
   * situation[124] ... role: final
   - count: 125
   - end: 3.143
   - start: -0.99
```

As Situations levam índice entre colchetes de propósito: é por ele que o comparador do CST as ordena, e os índices nunca se repetem (bug C). As Entities são clones das percebidas, com ids novos: a Situation é um registro do instante e não muda se a percepção mudar, e nada sai marcado como laço na impressão. O Episode é um único objeto que cresce a cada frame: o Habit o recebe de volta pela memória `EPISODE`, acrescenta a Situation direto na lista de filhos (sem a reordenação do `Idea.add`), rebaixa a final anterior a intermediária, única alteração numa Situation já publicada, e devolve o mesmo objeto.

## Velocidade

Para cada Entity de uma Situation, a velocidade é a diferença de posição para a Entity de mesmo nome na Situation anterior dividida pelo intervalo de tempo, em pixels por segundo (a percepção trabalha em pixels; a câmera não tem pose registrada, limitação da F3). O ponto de referência é a ponta quando a Entity tem uma (o taco entra no quadro aos poucos, e o centroide da parte visível anda menos que ele), senão o centro. Zero na Situation inicial e para quem não tinha par. O teste confere a definição em todos os pares de Situations e compara com a verdade de campo nos intervalos de movimento contínuo: direção dentro de 15 graus e módulo dentro de 25% da média das velocidades nos dois extremos do intervalo, com a escala pixels por metro medida da própria gravação. Medido: razão média 0,997 e pior desvio 8,2%. Para o taco, a ponta percebida é um pixel inteiro e a diferença de um frame tem ruído de uns 30 px/s; por frame o teste só exige um limite largo, e a média dos 13 intervalos da tacada bate com a verdade de campo: 188,2 px/s contra 188,6, direção com 0,5 grau de desvio.

Dois efeitos ficam registrados em `DECISOES.md` e fora da comparação:

- no impacto, na colisão e na tabela, a renderização fica uns 10 ms atrás da física; o primeiro intervalo sai curto e o seguinte, longo (em `situation[31]` A aparece com 599 px/s, 1,3 vezes a velocidade real, porque `situation[30]` ainda a mostra parada);
- a borda, maior componente escuro, muda de centroide quando o taco some ou entra no quadro, e ganha uma velocidade espúria nesses dois frames.

## O que os testes conferem

1. **Cobertura e conteúdo.** 125 Situations na ordem, `index` e `t` iguais aos da gravação, papéis initial, intermediate e final nos lugares certos, A, B e borda em todas, taco só nas anteriores ao impacto, `velocity` em toda Entity, `count`, `start` e `end`.
2. **Velocidade.** Definição conferida em todos os pares; comparação com a verdade de campo como acima, bolas por intervalo e taco pela média da tacada; Entities paradas abaixo de 20 px/s; tudo com velocidade zero na Situation inicial.
3. **Independência.** Alterar a Entity percebida não altera a Situation; os ids são novos.
4. **Legibilidade.** `toStringFull(true)` de um Episode de cinco Situations mostra `* episode`, as Situations na ordem, os papéis, `velocity` com `vx`, e nenhum nó marcado como laço.
5. **Na Mind, pelo `HabitExecutionerCodelet`.** Sensor, percepção e Episode numa `Mind` real, em publish/subscribe; um observador em `EPISODE` recebe 125 publicações com `count` de 1 a 125, sempre do mesmo objeto, que termina com 125 Situations, a primeira initial e a última final.

## Depuração: `./run episode`

`EpisodeDebug`, sobre a base `DebugRun`, acompanha `EPISODE`. Sobre o frame: as Entities da Situation do frame e, em cada uma, a seta da velocidade (o deslocamento esperado em 0,2 s). A aba "Idea" mostra a Situation do frame; a aba "Episode" mostra o Episode inteiro na `IdeaView`, começando recolhido (a raiz aberta, as 125 Situations fechadas e `count`, `start` e `end` à vista), com botões para expandir e recolher tudo, atualizado ao clicar numa linha e no fim da rodada, não a cada frame (são milhares de nós); a tabela traz, por frame, o número de Situations, o papel da última e a velocidade de A, B e do taco; o resumo diz o intervalo de tempo do Episode e as velocidades máximas. A linha de console de cada frame não traz o papel da Situation, porque na chegada toda Situation é final e vira intermediária no frame seguinte; o papel vivo está na tabela e na aba "Idea". O Episode inteiro, com 6.699 linhas, vai para `bilhar-cst/build/episode-debug/episode.txt`. Três frames com as setas estão em `F5-frames/` ao lado deste relatório (renderizados sem tela).

Rodada em console neste ambiente: 125 Situations, A a 599 px/s de pico logo após o impacto, B a 293 px/s.

## Decisões registradas em `DECISOES.md`

Oito entradas `[F5]`: estrutura do Episode e da Situation, clones em vez de referências, velocidade em px/s, Episode como objeto único que cresce, publish/subscribe só sobre `ENTITIES`, a regra de comparação com a verdade de campo, a velocidade espúria da borda e o `./run episode`.

## Para a F6

`Move` e `Collide` como Habits das Entities pacientes, a partir das Situations: a desaceleração de A e B e o que acontece na tabela são estimados das próprias Situations do Episode, e a reprodução frame a frame é conferida contra as posições da verdade de campo.
