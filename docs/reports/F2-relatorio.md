# F2: Mundo do bilhar (simulador 3D). Entrega para o Gate 0

## Resultado

O mundo da F2 é o pooltool, um simulador de bilhar com física realista e renderização 3D, numa mesa de carambola filmada por uma câmera fixa acima da mesa. A versão anterior, em grade 2D, foi descartada por decisão do Rei. O critério de pronto é cumprido: um teste percorre a gravação inteira e confere, pela verdade de campo, os cinco eventos da descrição detalhada do artigo, na ordem.

| Item | Valor |
|---|---|
| Simulador | pooltool 1.0.1 (Python), Panda3D 1.11 dev, mesa "Carom Tournament" 2,84 x 1,42 m, bolas "billiard" (A vermelha, B branca) |
| Gravação padrão | 125 frames JPEG 960 x 600 a 30 fps, 7,5 MB, em `bilhar-cst/src/test/resources/recordings/padrao` |
| Linha do tempo | taco recua e avança de t = -0,99 s a 0; bate em A em t = 0; A bate em B em t = 0,26 s; B bate na tabela em t = 1,40 s; B para em t = 3,11 s |
| Lado Java | `Recording` (frames como `int[][]` RGB + instante) em `src/main`; `GroundTruth` só em `src/test` |
| Testes | 5 em `RecordingTest` mais o de fumaça da F0, todos passando |

Frames de exemplo estão em `F2-frames/` ao lado deste relatório (taco recuado, taco quase batendo, A rolando, B na tabela, fim).

## O que o teste principal confere

1. Antes do impacto (t < 0) o taco está visível e a ponta se aproxima de A frame a frame; as bolas ficam paradas. Depois do impacto o taco some.
2. Evento `stick_ball` com A em t = 0, único.
3. A em movimento em todos os frames entre o impacto e a colisão com B; B parada.
4. Uma única colisão `ball_ball` entre A e B; dois frames depois A está a menos de 0,1 m/s e B acima de 0,3 m/s; A se desloca menos de 1 cm do contato até o fim.
5. B rola até a tabela (`ball_linear_cushion`, uma só, sem A), no instante do evento está a um raio da borda, depois volta e para; no fim as duas bolas estão paradas.

Os outros testes conferem que os frames têm o tamanho e o instante declarados, que o pano azul domina a imagem, que o pixel central de A é vermelho e o de B é claro em todos os frames amostrados, e que `frame(i)` devolve cópia.

## A tacada

Para A parar ao bater em B, como no artigo, a tacada é "stun": A chega deslizando, com leve efeito para trás, e transfere toda a velocidade. B sai a 50 graus do eixo longo, bate numa única tabela, volta e para 17 cm dela. O atrito de rolamento foi subido de 0,01 para 0,02 para a sequência caber em 3 s. Os parâmetros estão em `sim/bilhar_sim/scenario.py` e podem ser trocados por linha de comando (`./run bilhar --speed 1.5`, `./run gravar --angle 40`).

## Verdade de campo

`truth.json` traz os eventos do simulador (com instante e ids), o estado real de cada bola em cada frame (posição e velocidade na mesa, estado deslizando, rolando ou parada), as dimensões da mesa e a projeção em pixels do centro das bolas e das duas pontas do taco, lida direto da cena 3D. Na F4 isso permite medir o erro da percepção em pixels sem calibrar câmera. A classe que lê o arquivo, `GroundTruth`, fica no conjunto de testes; o código de produção não a enxerga.

A gravação é reproduzível bit a bit: simulação determinística e semente fixa para a orientação inicial das bolas, que o pooltool sorteia.

## Como ver rodando

`./run bilhar` instala o que falta (asdf, Java, `uv`, Python e pooltool) e abre o visualizador 3D interativo do pooltool com a tacada simulada, na sua máquina. `./run gravar` regenera a gravação padrão sem tela. `./run test` roda os testes Java sobre a gravação.

## Decisões

Treze entradas `[F2]` em `DECISOES.md`: simulador, mesa e bolas, parâmetros da tacada, taco animado antes do impacto, câmera e formato dos frames, gravação versionada, verdade de campo, sexto episódio, idioma, `./run` e `.tool-versions`, contrato do lado Java. A seção F2 de `docs/plano-cst-percepcao.md` foi reescrita com a revisão do Rei.

## Para a F3

O sensor passa a publicar, a cada passo, uma `Idea` com o `int[][]` RGB de `Recording.frame(i)` e o instante `Recording.time(i)`. Na F4 a percepção terá de separar pano azul, bolas vermelha e branca, taco de madeira clara e tabelas de madeira escura numa imagem de câmera, não numa grade de códigos.
