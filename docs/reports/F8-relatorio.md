# F8: Rumo ao ABWM, simular e prever. Entrega para o Gate 0

## Resultado

Dada só a Situation inicial percebida, o modelo aprendido da jogada padrão (as Entities e as affordances da F6) e a intervenção escolhida (quando e com que força o taco é empurrado), o sistema roda os Habits para a frente, prevê a cadeia de Causal Episodes e a situação final, e compara com o que a câmera vê. O `./run abwm` faz isso episódio a episódio, com jogadas sorteadas: o primeiro episódio é sempre a jogada padrão, cada clique em "novo episódio" sorteia uma jogada nova, e os episódios se acumulam para revisão. O critério de pronto, um relatório com o erro de previsão nos dois casos do plano, é este.

| Item | Valor |
|---|---|
| Classes | `abwm/Simulation`, `abwm/Intervention`, `abwm/Prediction`, `abwm/Comparison`, `abwm/Shot`; `AbwmDebug` (`./run abwm`); no simulador, `bilhar-sim random` |
| Entrada da previsão | a Situation inicial (primeiro frame percebido), o modelo da jogada padrão e a intervenção (início do impulso e força relativa à jogada padrão) |
| Tacada mais forte (1,6 m/s) | os 7 Causal Episodes previstos acontecem, na ordem, com até 3 frames de diferença; falta prever A seguindo depois de bater em B; B termina a 143 px (cerca de 47 cm) do previsto |
| B em outra posição | os 4 primeiros Causal Episodes saem exatos (0 ou 1 frame); a previsão leva B até a tabela, mas B para antes; erro final de B 155 px (cerca de 51 cm) |
| Dez jogadas sorteadas | 3 com a cadeia prevista igual à observada; em 3 outras, cada Causal Episode previsto acontece e só falta A seguindo; erro final de A de 0 a 50 px |
| Testes | 6 em `PredictionTest`, passando; suíte inteira com 43 testes |

## `./run abwm`

A janela é a mesma dos depuradores da F3 à F7: linha de estado com os botões, o frame e, embaixo, a tabela de frames e as abas "Idea", "Idea (texto)", "Causal Episodes", "Causal Episodes previstos" e "Resumo". Mudam duas coisas: à esquerda da linha de estado há um seletor dos episódios já rodados, e ao lado de "repetir a rodada", que roda de novo a jogada do episódio selecionado, há o botão "novo episódio".

O episódio 1 é a jogada padrão. Ela roda ao vivo numa Mind do CST (sensor, percepção, Observational Episode, Causal Episodes), sem previsão, e no fim o modelo dos Habits é estimado dela. A previsão começa no episódio 2. O modelo aprende em curso: ao fim de cada episódio, o que der para estimar dele entra na experiência, e o modelo passa a ser a média dela, parâmetro a parâmetro (a aceleração do taco normalizada pela força da tacada). Cada episódio é previsto com o modelo de todos os anteriores, e o Resumo mostra o modelo usado e o modelo depois do episódio. Cada clique em "novo episódio":

1. sorteia uma jogada e o simulador a grava (cerca de 1,5 s);
2. prevê, antes de rodar, a partir só do primeiro frame percebido, do modelo e da intervenção;
3. roda a jogada ao vivo, com a previsão sobreposta;
4. compara e dá o veredito.

Para conferir a previsão:

- a linha de estado dá o veredito do episódio (cadeia prevista igual ou diferente da observada, erro final de A e B) e o erro de A e B no frame mostrado;
- a tabela traz, por frame, o que a previsão diz para aquele frame, o que a observação viu até ali e o erro de A e B; a coluna observada é calculada na chegada do frame e não é reescrita depois: mostra o que está em curso e o que a observação acabou de reconhecer (um `Collide` no frame em que é visto, um `Move` que terminou marcado "(fim)"), com o atraso de reconhecimento que ela tem;
- sobre o frame, as Entities percebidas, em laranja a posição prevista naquele frame e o rastro previsto, em azul o rastro observado;
- o "Resumo" traz a comparação com a cadeia prevista e a observada alinhadas;
- a aba "Causal Episodes" mostra a cadeia observada, como no `./run causal`, e a aba "Causal Episodes previstos", a cadeia prevista antes de rodar.

O seletor volta a qualquer episódio já rodado, com a tabela, o frame e o resumo dele; "ao vivo / último frame" volta ao último frame do episódio mostrado.

Capturas ao lado deste relatório (a janela montada sem tela, com `--snapshot`): `F8-abwm-padrao.png`, `F8-abwm-diferente.png` (semente 108, A seguindo depois de bater em B) e `F8-abwm-igual.png` (semente 107, cadeia igual).

Sem tela, `./run abwm --no-window --novos N` roda a jogada padrão e mais N sorteadas e acumula as comparações em `bilhar-cst/build/abwm/episodios.txt`.

## Jogadas sorteadas

`bilhar-sim random --seed S` sorteia a posição de A, a direção e a distância de B (0,25 a 0,70 m) e a velocidade da tacada (0,7 a 1,9 m/s). O efeito fica fixo na tacada "stun" do artigo. A jogada só vale se as bolas ficam a pelo menos 12 cm das tabelas, se o taco recuado aparece no pano, se A bate em B e se tudo para em até 6 s. A mesma semente dá a mesma jogada.

## A previsão

`Prediction` copia as Entities da Situation inicial, pendura nelas os Habits `Move` e `Collide` com os parâmetros aprendidos e roda passo a passo, a 1/30 s, até tudo parar (`Simulation`). A intervenção vem do `meta.json`, que diz o que o agente decidiu: o instante em que o impulso começa e a velocidade da tacada, que vira uma força relativa à jogada padrão. Com o recuo do taco fixo, a aceleração do taco é a aprendida vezes a força ao quadrado; com força 1,3, A sai 1,28 vezes mais rápido. O resultado da jogada (`truth.json`) não é lido. A cadeia prevista sai das mesmas regras com que a F7 lê a realidade, aplicadas ao Episode imaginado.

`Comparison` alinha a cadeia prevista e a observada pela maior subsequência comum de (affordance, agente, paciente): um Causal Episode só de um lado fica sem par, sem desalinhar os seguintes. As posições de A e B são comparadas frame a frame, na posição final e no frame em que cada uma para. A realidade é o que a câmera vê, não a verdade de campo.

## Os dois casos do plano

### Tacada mais forte

A jogada padrão a 1,6 m/s em vez de 1,2 (força 1,33).

| Causal Episode | Previsto (frames) | Observado (frames) | Diferença no início |
|---|---|---|---|
| externo -> Move do taco | 14 a 26 | 15 a 26 | -1 |
| taco -> Collide de A | 26 a 27 | 26 a 27 | 0 |
| A -> Move de A | 27 a 32 | 27 a 31 | 0 |
| A -> Collide de B | 32 a 33 | 31 a 32 | +1 |
| A -> Move de A (A seguindo) | não previsto | 32 a 48 | |
| B -> Move de B | 33 a 51 | 32 a 48 | +1 |
| B -> Collide da borda | 51 a 53 | 48 a 50 | +3 |
| B -> Move de B | 53 a 151 | 50 a 165 | +3 |

| Posição | Erro médio | Pior erro | Erro final |
|---|---|---|---|
| A | 7,1 px | 13,8 px | 8,9 px |
| B | 61,6 px | 139,9 px | 143,4 px |

Tudo o que foi previsto aconteceu, na ordem. O que a previsão não tem é A seguindo depois de bater em B: a tacada mais forte não é um stun perfeito, e o efeito leva A mais 16 frames. B para 14 frames depois do previsto e 143 px adiante: as desacelerações foram aprendidas de uma tacada mais fraca.

### B em outra posição

A jogada padrão com B a 0,55 m de A, na direção de 30 graus, em vez de 0,40 m e 50 graus.

| Causal Episode | Previsto (frames) | Observado (frames) | Diferença no início |
|---|---|---|---|
| externo -> Move do taco | 15 a 30 | 14 a 30 | +1 |
| taco -> Collide de A | 30 a 31 | 30 a 31 | 0 |
| A -> Move de A | 31 a 42 | 31 a 42 | 0 |
| A -> Collide de B | 42 a 43 | 42 a 43 | 0 |
| A -> Move de A (A seguindo) | não previsto | 43 a 77 | |
| B -> Move de B | 43 a 102 | 43 a 125 | 0 |
| B -> Collide da borda | 102 a 104 | não aconteceu | |
| B -> Move de B | 104 a 140 | não aconteceu | |

| Posição | Erro médio | Pior erro | Erro final |
|---|---|---|---|
| A | 20,1 px | 35,1 px | 35,1 px |
| B | 62,9 px | 150,9 px | 155,4 px |

A tacada, o contato em A, A até B e o contato em B saem exatos. Depois, a previsão leva B até a tabela, mas B para antes dela: com B mais longe da tabela, o erro na desaceleração decide se B chega ou não. A, de novo, segue depois do contato.

## Dez jogadas sorteadas

Sementes 102 a 111 (base 100), com o mesmo modelo, da jogada padrão.

| Semente | Tacada | Previstos que batem / previstos / observados | Erro final de A | Erro final de B |
|---|---|---|---|---|
| 102 | 1,29 m/s | 6 / 7 / 7 | 50,4 px | 114,2 px |
| 103 | 1,73 m/s | 7 / 7 / 10 | 37,8 px | 45,3 px |
| 104 | 1,69 m/s | 7 / 9 / 8 | 11,1 px | 45,8 px |
| 105 | 1,09 m/s | 7 / 7 / 7, igual | 0,4 px | 11,0 px |
| 106 | 1,53 m/s | 7 / 7 / 7, igual | 4,4 px | 161,6 px |
| 107 | 1,29 m/s | 7 / 7 / 7, igual | 3,3 px | 75,3 px |
| 108 | 1,44 m/s | 7 / 7 / 8 | 10,6 px | 141,8 px |
| 109 | 1,42 m/s | 7 / 7 / 8 | 4,3 px | 116,7 px |
| 110 | 0,99 m/s | 5 / 7 / 6 | 18,3 px | 111,7 px |
| 111 | 1,18 m/s | 5 / 5 / 7 | 2,9 px | 112,8 px |

Na jogada padrão, dentro da amostra, a cadeia é a mesma e o erro final é de 0,4 px em A e 22,4 px em B. Nas sorteadas, o contato do taco em A sai com no máximo 1 frame de diferença e o de A em B com no máximo 3, em todas; os desvios aparecem depois. A previsão é determinística (as mesmas entradas dão a mesma previsão), mas é sensível à direção do taco percebida no primeiro frame: a ponta do taco é um pixel inteiro, e uma diferença de um pixel muda o ponto em que A encosta em B e, com ele, a direção de B. Em 111, isso basta para B, na previsão, não chegar à tabela que alcança na realidade. Em 106, A segue depois do contato a uns 20 px/s, no limite do que conta como andando, e a observação ora vê esse movimento, ora não.

## Limites

- O modelo dos Habits não tem efeito: nunca prevê A seguindo depois de bater em B, o que acontece na maioria das jogadas, com A andando até 1,2 s a mais.
- As desacelerações saem de uma única jogada: a distância que B percorre erra mais quanto mais a tacada se afasta da padrão, e decide se B chega ou não a uma tabela.
- No `./run abwm` o modelo aprende em curso, mas os casos fixos deste relatório (os dois do plano e a amostra de dez jogadas) foram previstos com o modelo só da jogada padrão, para medir quanto uma jogada aprendida prevê outras.

## O que a F8 mudou nas fases anteriores

As jogadas sorteadas expuseram casos que a gravação padrão não exercitava. As correções não mudam nada na gravação padrão, exceto onde dito:

- **Percepção (F4).** Uma regra só para todo componente em todo frame: na cena há uma bola vermelha, uma branca e um taco; um componente claro é bola se é redondo e do tamanho de A, senão é taco; vários pedaços de taco são o mesmo taco, o de ponta mais perto de A; a ponta do taco é o extremo mais perto de A. Ela substitui a regra da F4 (taco se o lado maior passa de 40 px), que tomava por bola um pedaço curto de taco, e deixava algumas jogadas sem previsão ou com dois tacos. Em 40 jogadas sorteadas (4.819 frames), A, B e o taco foram percebidos em todos os frames em que estão visíveis.
- **Contatos (F6).** `Model.contacts` reconhece todas as tabelas e todas as bolas que começam a andar, com o agente perto o bastante para encostar; uma bola que acelera de novo sem ter parado continua o próprio movimento.
- **Recorte (F7).** Um `Move` precisa passar de 20 px/s em algum momento, pode começar logo depois de um contato, e dois trechos da mesma Entity separados por até três Situations são um só.
- **Simulação (F6).** O contato é testado ao longo do passo inteiro, e as bolas voltam para o instante do toque antes do `Collide`. Na gravação padrão, o critério da F6 passou a dar erro médio de A 0,6 px e pior de B 22,0 px, com contatos nos frames 30, 38 e 71.
- **Simulador (F2).** O repouso do taco encolhe para caber no 1 s que o pooltool anima; na tacada padrão, nada muda. O buffer de renderização é criado já em 960 x 600: com uma placa de vídeo (pipe GLX) ele não pode ser redimensionado, e a gravação de jogadas falhava. A textura sai um pouco diferente; na percepção, as bolas mudam no máximo 0,28 px, e a cadeia causal é a mesma.

## O que os testes conferem

1. **Jogada padrão.** Dentro da amostra, a cadeia prevista é a observada, A termina a no máximo 5 px e B nunca passa de 30 px de erro.
2. **Tacada mais forte.** Cada Causal Episode previsto acontece, com no máximo 3 frames de diferença no começo, e o único observado sem par é A seguindo depois de bater em B.
3. **B em outra posição.** Os quatro primeiros Causal Episodes saem como na realidade, com no máximo 1 frame de diferença.
4. **A intervenção.** A força escala a aceleração do taco ao quadrado, e com força 1,3 A sai 1,3 vez mais rápido.
5. **Contato rápido.** Numa cena sintética com o taco e A andando mais de dois raios por passo, o taco bate em A e A bate em B, e B sai na direção do toque. Com o contato testado só no fim do passo, o teste falha.
6. **A comparação.** Com um Causal Episode a mais na realidade, a cadeia continua alinhada depois dele.

## Decisões registradas em `DECISOES.md`

Treze entradas `[F8]`: as jogadas aleatórias, o repouso do taco que cabe na animação, as correções da percepção, os contatos para qualquer jogada, os ajustes no recorte, a `Simulation` como produto e o contato ao longo do passo, a previsão e a intervenção, o modelo aprendido só da jogada padrão, a comparação contra a realidade percebida, o `./run abwm`, as gravações dos dois casos, os limites e o buffer de renderização criado no tamanho dos frames. A entrada do `./run abwm` registra também os ganchos que o `DebugRun` ganhou para isso. A entrada `[F6]` da tolerância ganhou os números depois da correção, e o relatório da F6, uma nota.
