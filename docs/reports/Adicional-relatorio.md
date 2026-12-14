# Adicional: efeito sorteado e choque com giro. Entrega para o Gate 0

## Resultado

A bola A não para mais de forma brusca ao bater em B. A bola tem giro. O taco dá a ela um giro que depende do efeito da tacada. No choque entre bolas, B recebe a velocidade na linha dos centros e A fica com a componente de lado e com o giro, que o atrito converte em movimento: A para, segue, volta ou faz curva conforme o efeito, como no simulador. O giro que o taco dá por unidade de efeito é aprendido em curso, episódio a episódio. As jogadas sorteadas do `./run abwm` passam a ter efeito sorteado.

| Caso | F8 | Adicional |
|---|---|---|
| Jogada padrão (dentro da amostra) | cadeia igual; A final 0,4 px, B final 22,4 px | cadeia igual; A final 2,9 px, B final 20,9 px |
| Tacada mais forte | 7 de 7 previstos batem, 8 observados (falta A seguindo); B final 143,4 px | cadeia igual, 8 de 8; A final 10,9 px, B final 83,1 px |
| B em outra posição | 5 de 7 previstos batem, 6 observados (falta A seguindo, sobra B na tabela); A final 35,1 px, B final 155,4 px | cadeia igual, 6 de 6; A final 12,5 px, B final 47,3 px |
| Efeito para cima (`seguir`, nova) | | cadeia igual, 8 de 8; A segue depois de bater em B |
| Sessão de 12 jogadas sorteadas, efeito sorteado | | 10 de 12 com a cadeia prevista igual à observada; nas outras 2, uma diferença cada |

## O que o artigo diz

O `Collide` da F6 zerava a velocidade do agente num choque entre bolas porque o plano pedia isso, a partir da tacada "stun" da gravação padrão. O artigo descreve assim o episódio 4 do exemplo ("setting the velocity of Ball A to 0"), mas define affordance de modo geral: "actions that might be applied to them, causing some change in their other Characteristics". O exemplo é um caso; a regra geral permite que o agente mude de outro modo. O plano ganhou a seção "Adicional", e o texto do `Collide` da F6 ficou com a revisão anotada.

## O modelo

Cada bola tem velocidade V e giro W, guardado como a velocidade de rolamento que o giro daria (Characteristic de trabalho `spin`).

- **Move.** Enquanto V e W diferem, a bola desliza: o atrito muda V em `slideDeceleration` por segundo, na direção de V - W, e W em c vezes isso, no sentido oposto, até se igualarem. Daí a bola rola, freando `rollDeceleration`, e para em zero. c sai de `rollFraction`: uma bola sem giro passa a rolar com `rollFraction` da velocidade inicial, então c = `rollFraction` / (1 - `rollFraction`). Numa esfera maciça, c = 5/2 e a fração é 5/7.
- **Collide do taco.** A bola recebe a velocidade de antes (`stickGain` vezes a do taco) e o giro `stickSpin` vezes essa velocidade.
- **Collide entre bolas.** A paciente recebe `ballGain` vezes a componente da velocidade do agente na linha dos centros, sem giro. O agente fica com a componente de lado e com o giro que tinha.
- **Collide da borda.** Como na F6, com a bola saindo rolando.

O que A faz depois de bater em B sai disso, sem regra por caso. De frente e sem giro, A para (o episódio 4 do artigo). Com giro para a frente, segue e termina rolando a 1 / (1 + c) do giro. Com giro para trás, volta. Com componente de lado, o atrito puxa a velocidade para a direção do giro e A faz curva.

## O que é aprendido

| Parâmetro | Como sai do episódio | Jogada padrão | Simulador |
|---|---|---|---|
| `rollFraction` | só de B depois do choque (a única bola que começa sem giro), no encontro das retas de deslizamento e rolamento, sobre a primeira reta levada ao contato | 0,71 (antes 0,78) | 5/7 = 0,714 |
| `ballGain` | velocidades de A e de B levadas ao instante do choque pela reta das três amostras mais perto dele | 0,98 (antes 0,86) | 0,97 |
| `stickSpin` | se A passou a rolar antes de B, o giro que melhor reproduz as velocidades de A no caminho; se A desliza até B, a velocidade que A atinge depois do choque, voltando no tempo pelo deslizamento | -0,69 | 2,5 b = -0,75 |

Na gravação `seguir` (a jogada padrão com efeito b = +0,4), `stickSpin` sai 0,85, e o simulador dá 1,00.

As duas leituras do giro usam as desacelerações e a fração de rolamento. Numa jogada curta, as estimadas só dela saem ruidosas (na semente 307, 184 px/s² de rolamento, para uns 60, e o giro saía -0,31 para uns -0,9). Por isso, no aprendizado em curso, o giro de cada episódio é lido com as da experiência, este episódio incluído.

O giro depende do efeito, que é escolha do agente. A experiência guarda os pares (efeito, `stickSpin`) e ajusta a constante giro/efeito por mínimos quadrados pela origem: sem efeito, a bola sai sem giro. Cada episódio é previsto com a média da experiência e o giro lido na constante vezes o efeito da jogada. Com a jogada padrão e a `seguir`, a constante sai 2,22; na sessão abaixo, depois de 13 episódios, 2,25. O simulador usa 2,5.

## Sessão de jogadas sorteadas

`./run abwm --no-window --seed 300 --novos 12`: a jogada padrão e mais 12 sorteadas (sementes 302 a 313), cada uma prevista com a experiência de todas as anteriores. "Giro lido" é o `stickSpin` que o episódio pôs na experiência.

| Semente | Tacada | Efeito | Giro lido | Previstos que batem / previstos / observados | Erro final de A | Erro final de B |
|---|---|---|---|---|---|---|
| 302 | 0,93 m/s | -0,25 | -0,47 | 6 / 6 / 6, igual | 9 px | 18 px |
| 303 | 1,11 m/s | -0,29 | -0,57 | 7 / 7 / 7, igual | 2 px | 54 px |
| 304 | 0,95 m/s | 0,29 | 0,84 | 8 / 8 / 8, igual | 25 px | 61 px |
| 305 | 0,79 m/s | 0,12 | 0,55 | 6 / 6 / 6, igual | 21 px | 124 px |
| 306 | 1,12 m/s | -0,14 | não lido | 8 / 8 / 8, igual | 11 px | 38 px |
| 307 | 0,98 m/s | -0,38 | -0,77 | 6 / 6 / 6, igual | 8 px | 46 px |
| 308 | 1,00 m/s | -0,43 | -0,82 | 6 / 6 / 6, igual | 9 px | 40 px |
| 309 | 1,38 m/s | -0,30 | -0,59 | 8 / 8 / 8, igual | 4 px | 155 px |
| 310 | 1,00 m/s | -0,25 | -0,53 | 8 / 8 / 8, igual | 2 px | 17 px |
| 311 | 1,83 m/s | 0,30 | 0,92 | 10 / 10 / 12 | 53 px | 203 px |
| 312 | 1,36 m/s | -0,25 | -0,59 | 7 / 8 / 7 | 4 px | 63 px |
| 313 | 1,43 m/s | -0,18 | -0,39 | 10 / 10 / 10, igual | 19 px | 52 px |

O contato do taco em A sai com no máximo 1 frame de diferença em todas; o de A em B, com até 3 frames, menos nas duas jogadas de mais efeito para baixo: 5 frames antes na 307 (b = -0,38) e 11 na 308 (b = -0,43). Com efeito para baixo, A desliza mais tempo, freando mais, e a constante aprendida (2,25, para 2,5 no simulador) dá a A um pouco menos de giro que o real: na previsão, A chega antes. A segue, volta ou para como na realidade em 11 das 12. O giro lido tem o sinal do efeito em todas as jogadas em que se lê, e a constante giro/efeito vai de 2,30 depois da jogada padrão a 2,25 no fim, sem saltos.

- **311.** A, com efeito para cima e tacada forte, segue depois de bater em B, bate na tabela e volta. Na previsão, A segue mas para antes da tabela.
- **312.** Quase um "stun": na realidade, A depois do choque não chega a 20 px/s, e na previsão passa disso por 11 frames, o que vira um `Move` a mais. A termina a 4 px do observado.
- **306.** O giro não se lê: A desliza até B e o que faz depois não o separa de chegar rolando. O episódio entra na experiência com os outros parâmetros.

## Limites

- A distância que as bolas rolam depois do último contato é o que mais erra (B final até 203 px). A desaceleração de rolamento é a média da experiência, e as jogadas curtas a estimam alta: no fim da sessão ela está em 82 px/s², para uns 60 na jogada padrão. É também por isso que, na 311, A para antes da tabela.
- Numa jogada curta, a tabela pode sair mal estimada (na 306, restituição normal 0,00), e a média da experiência a absorve. Os dois limites são da estimativa por episódio da F6, não do giro.
- O giro do taco é proporcional ao efeito. O efeito lateral e o atrito entre as bolas no choque, que o pooltool também simula, não estão no modelo.
- Com muito efeito para baixo, o instante em que A chega a B é o que mais erra (até 11 frames), porque depende de quanto tempo A desliza, e a constante giro/efeito aprendida fica abaixo da do simulador.
- Perto do "stun", a diferença entre A parar e seguir devagar decide se há um `Move` a mais, pelo limiar de 20 px/s da F7.

## O que o Adicional mudou nas fases anteriores

- **Simulador (F2 e F8).** `bilhar-sim random` sorteia também o efeito, b entre -0,5 e 0,5. A mesma semente dá a mesma jogada, mas não a jogada que dava na F8.
- **Affordances (F6).** `Move` e `Collide` como descritos acima; o modelo ganhou `stickSpin`; `rollFraction` e `ballGain` com as estimativas novas. O critério de pronto da F6 continua valendo na gravação padrão.
- **Causal Episodes (F7).** Causal Episodes que começam na mesma Situation são ordenados pela affordance (o `Collide` antes do `Move`) e depois pela Entity paciente, não mais pela duração, que trocava a ordem de "A segue" e "B anda" entre a cadeia prevista e a observada.
- **Previsão (F8).** A intervenção leva o efeito; a experiência ajusta o giro do taco; o Resumo do `./run abwm` mostra os pares (efeito, giro) e a constante.

## O que os testes conferem

1. **O giro sai do que A faz.** Na jogada padrão, `stickSpin` é negativo (giro para trás); na `seguir`, positivo.
2. **A experiência prevê A seguindo.** Com a jogada padrão e a `seguir` na experiência, a constante giro/efeito é positiva, sem efeito não há giro, e a previsão da `seguir` tem A andando depois de bater em B, com cada Causal Episode previsto acontecendo.
3. **O ajuste.** Pares sem efeito dão a média dos giros; o ajuste pela origem só usa pares com efeito; a mesma jogada não conta duas vezes.
4. **Giro para trás.** De frente, A passa toda a velocidade a B, e o giro para trás a faz voltar: deslizando, a velocidade e o giro mudam como o modelo diz; ao se igualarem, a bola rola.
5. **Choque oblíquo.** A linha dos centros a 45 graus: B leva a componente frontal, A fica com a de lado; de frente e sem giro, A para.
6. **Casos da F8.** Na jogada padrão, a cadeia igual, A final até 5 px e B até 30 px; na tacada mais forte, a cadeia igual, com A seguindo, e cada Causal Episode começando até 3 frames do observado.

A suíte inteira passa: 49 testes.

## Decisões registradas em `DECISOES.md`

As entradas `[Adicional]`: o que o artigo diz e a revisão do plano; o efeito sorteado; o giro no `Move`; o `Collide` pela linha dos centros; a estimativa de `stickSpin`; o ajuste giro/efeito na experiência; as estimativas novas de `rollFraction` e `ballGain`; a ordem de Causal Episodes simultâneos; a gravação `seguir`.
