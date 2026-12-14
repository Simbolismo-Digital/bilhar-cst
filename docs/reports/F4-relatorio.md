# F4: Characteristics → Entities. Entrega para o Gate 0

## Resultado

Um `Habit` de percepção (`PerceptionHabit`), executado por um `HabitExecutionerCodelet` do CST, lê o frame da memória `CAMERA` e publica na memória `ENTITIES` uma `Idea` com uma Entity por componente visível: bola A (vermelha), bola B (branca), borda e, antes do impacto, o taco. O critério de pronto é cumprido: em todos os 125 frames aparecem exatamente as Entities visíveis, com identidade estável e erro de posição abaixo de 1 pixel em relação à projeção da verdade de campo.

| Item | Valor |
|---|---|
| Classes | `perception/PixelClass`, `Segmenter`, `Component`, `Perception`, `PerceptionHabit` |
| Memórias | entrada `CAMERA` e `ENTITIES` (realimentada), habits em `PerceptionHabits`, saída `ENTITIES` |
| Erro de posição das bolas | pior caso 0,32 px nos 125 frames (limite do plano: 1 px) |
| Taco | ponta visível a no máximo 1,53 px do eixo registrado; ângulo com erro abaixo de 1 grau; presente só nos 30 frames antes do impacto |
| Identidade | A, B e borda com o mesmo nome do primeiro ao último frame, inclusive no contato A e B; taco com um nome só |
| Custo | 5,8 ms por frame; na Mind, a cadência do sensor fica em 33,5 ms |
| Testes | 4 em `PerceptionTest` e 3 em `PerceptionSyntheticTest`, todos passando; suíte inteira com 17 testes |

## A regra de percepção (escrita à mão, linha de base)

1. Cada pixel vira uma de quatro classes de cor, com limiares medidos nos frames da gravação: pano (azul), vermelho, claro (branco e madeira clara) e escuro (tabelas e carpete).
2. Cada classe é separada em componentes conectados (4-vizinhança); componentes com menos de 20 pixels são ruído (as marcas das bolas, bordas do JPEG).
3. O pano é o maior componente azul. Bolas e taco só são procurados em componentes que cruzam a área do pano, porque o carpete em volta tem vermelhos e brancos.
4. Vermelho dentro do pano é a bola A. Claro dentro do pano é o taco se o lado maior passa de 40 px, senão é a bola B. O maior componente escuro é a borda (tabelas e carpete juntos).
5. Posição é o centroide do componente na convenção de centro de pixel (índice mais meio pixel). Para o taco, a ponta visível é o extremo do eixo principal mais afastado da borda da imagem (o cabo sai do quadro), e o ângulo vem do eixo principal.
6. Identidade: cada Entity é pareada com a do frame anterior de mesma cor e centro mais próximo, até 60 px; sem par, ganha nome novo. As Entities anteriores chegam pela própria memória `ENTITIES`, ligada como entrada do codelet; o Habit não guarda estado.

## A Idea publicada

```
* entities <id>
   * e0 <..>                     Entity, tipo 0 (AbstractObject)
      - color: stick
      - position:                 tipo 1, com QualityDimensions tipo 3
         * x [173.53]
         * y [130.32]
      - size: 574
      - box: x0 x1 y0 y1
      - tip: x y                  so o taco
      - angle: 49.98              so o taco
   * e1 ... color: red
   * e2 ... color: white
   * e3 ... color: border
   - index: 10
   - nextId: 4
   - t: -0.657
```

Nomes sem ponto e sem índice entre colchetes, Idea nova a cada frame.

## O que os testes conferem

1. **Frame a frame, direto no `Perception.perceive`.** Em cada um dos 125 frames: o conjunto de cores é exatamente {red, white, border} mais stick enquanto a verdade de campo tem taco; uma Entity por cor; os nomes de A, B e borda não mudam; o centro de A e de B fica a no máximo 1 px da projeção registrada; o tamanho das bolas entre 120 e 400 px; a borda presente, com tamanho estável (1%) e centro no meio da imagem; a ponta do taco sobre o eixo registrado (2 px), entre 5 e 20 px adiante da origem do nó, com o ângulo até 1 grau; nenhum taco depois do impacto.
2. **Identidade no contato.** Nos frames em torno da colisão A e B, A continua com o mesmo nome.
3. **Legibilidade.** `toStringFull(true)` mostra as quatro Entities com `position` expandida. Sem o id, o `toStringFull` do CST esconde os filhos das Entities seguintes (bug E, abaixo).
4. **Na Mind, pelo `HabitExecutionerCodelet`.** Sensor e percepção numa `Mind` real, em publish/subscribe; um observador em `ENTITIES` recebe 125 Ideas na ordem, com 4 Entities antes do impacto e 3 depois.
5. **Casos que a gravação não exercita, com frames sintéticos** (`PerceptionSyntheticTest`): frame sem pano produz só a borda; uma Entity que some e volta é uma Entity nova, enquanto a que ficou mantém o nome; um salto maior que 60 px vira outra Entity, e um menor mantém o nome. A gravação padrão tem uma Entity por cor, então a regra de identidade pela distância só é exercitada aqui.

## Achados: mais dois bugs do CST

- **E.** `toStringFull()` sem id trata como laço qualquer irmão que imprima igual: na Idea `entities`, só a primeira `position` sai expandida e as outras viram `- position:  #`. Reprodução em `docs/bugs-cst/ReproPrint.java`. Contorno: `toStringFull(true)`.
- **F.** `Idea.genId()` faz `lastId++` num campo estático sem sincronização: 800 mil Ideas criadas em 4 threads deram 248.974 ids repetidos. Reprodução em `docs/bugs-cst/ReproIds.java`. Hoje todas as Ideas nascem na thread do sensor, então não nos atinge; a partir da F5 é preciso manter a criação de Ideas numa única thread.

Ambos em `BUGS_CST.md`. Contornos dos bugs anteriores que alcançam a fase: o habit de percepção nunca sai da memória (bug B) e nenhum codelet chama `toStringFull`, `equals` ou `equivalent` (bug D).

## Depuração: `./run perceive`

Comando próprio, `PerceiveDebug`, separado do `./run sensor` da F3, cuja saída não mudou: o que os dois depuradores têm em comum (rodada na Mind, observador com fila, janela, tabela, abas e resumo) foi extraído para a base `DebugRun`, e a saída em console dos dois comandos foi comparada antes e depois, idêntica fora os timestamps. Uma rodada da gravação numa `Mind` com o sensor e o codelet de percepção; um observador em `ENTITIES` anota cada Idea `entities`, e uma thread de análise mostra depois, sem atrasar o sensor. Na janela: o frame com as Entities desenhadas (caixa e nome na cor da classe, cruz no centro, círculo na ponta e eixo do taco), a Idea de `entities` na `IdeaView`, e uma tabela com rolagem, uma linha por frame, com o número de Entities, as posições de A, B, da ponta do taco e da borda, e os nomes; clicar numa linha mostra aquele frame. No console sai uma linha por frame e, ao final, a tabela e o resumo (Entities por frame, frames com taco, identidades vistas, com aviso se houver mais nomes que Entities), gravados em `bilhar-cst/build/perceive-debug/resumo.txt`. Dois frames com a sobreposição estão em `F4-frames/` ao lado deste relatório (renderizados sem tela; a janela não pôde ser aberta neste ambiente).

Rodada em console neste ambiente: 125 de 125 frames, 4 Entities até o frame 29 e 3 a partir do 30, quatro identidades vistas (e0 taco, e1 A, e2 B, e3 borda).

## Decisões registradas em `DECISOES.md`

Nove entradas `[F4]`: as quatro classes de cor e a busca restrita ao pano, taco e bola branca separados pela forma, centro de pixel, a estrutura da Entity, a identidade pela memória realimentada, publish/subscribe só sobre `CAMERA`, a ponta do taco na verdade de campo, o `./run perceive` e os contornos dos bugs.

## Para a F5

As Situations do Observational Episode saem das Ideas `entities` de cada frame: uma Situation por frame com as Entities e suas posições, nomeadas `situation[i]` para o comparador do CST manter a ordem; a velocidade de cada Entity vem da diferença de posição entre Situations consecutivas.
