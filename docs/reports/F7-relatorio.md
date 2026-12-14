# F7: Do observado ao causal. Entrega para o Gate 0

## Resultado

Um `Habit` (`CausalHabit`), executado por um `HabitExecutionerCodelet` do CST, lê o Observational Episode da F5 a cada Situation nova e o reescreve como uma cadeia de Causal Episodes, na forma da Figura 30 do artigo: agente, paciente, affordance, Triggering Situation, que é a Intervention, e Terminal Situation. A cadeia sai ao vivo, na memória `CAUSAL`. A partir só dos frames, sem roteiro, o sistema produz os cinco Causal Episodes da descrição detalhada, com agente e paciente corretos. Depois deles vêm dois: B batendo na tabela, que é o sexto episódio da Figura 29, e B andando até parar. O critério de pronto é cumprido.

| Item | Valor |
|---|---|
| Classes | `causal/CausalEpisodes` (recorte e montagem das Ideas), `causal/CausalHabit` (Habit e ligação na Mind) |
| Memórias | entrada `EPISODE`, habits em `CausalHabits`, saída `CAUSAL`, em publish/subscribe sobre `EPISODE` |
| Causal Episode | Idea tipo 4, categoria CausalEpisode, `causalEpisode[k]`, com `agent`, `patient`, o Habit da affordance, `triggering` (categoria Intervention, com o tipo), `terminal` e, num `Move` que termina num contato, `participant` |
| Cadeia na gravação padrão | 7 Causal Episodes: os 5 da descrição, a tabela e B até parar, cobrindo do frame 15 ao 122 |
| Testes | 8 em `CausalTest` e 1 em `CausalDebugTest`, passando; suíte inteira com 37 testes |

## A cadeia

Na gravação padrão, com as Triggering e Terminal Situations em frames:

| # | Agente | Affordance do paciente | Intervenção | Frames |
|---|---|---|---|---|
| 1 | externo | Move do taco | por intervalo | 15 a 30 |
| 2 | taco | Collide de A | instantânea | 30 a 31 |
| 3 | A | Move de A | autointervenção | 31 a 37 |
| 4 | A | Collide de B | instantânea | 37 a 38 |
| 5 | B | Move de B | autointervenção | 38 a 71 |
| 6 | B | Collide da borda | instantânea | 71 a 73 |
| 7 | B | Move de B | autointervenção | 73 a 122 |

Os cinco primeiros são os da descrição detalhada do artigo e do plano, na ordem e com agente e paciente corretos. A cadeia não tem buracos: cada Causal Episode começa na Situation em que o anterior termina. Os contatos caem onde a verdade de campo diz: o impacto do taco no frame 30, A em B no 38 e B na tabela no 72, todos entre a Triggering e a Terminal Situation do Causal Episode de `Collide` correspondente. O último vai até B parar de fato, no frame 122; a verdade de campo dá a parada em t = 3,110 s, entre os frames 123 e 124.

Nos `Move` que terminam num contato, a outra Entity do contato entra como participante, a que define a Terminal Situation, como no texto do artigo: A no primeiro (o taco anda "até a posição a"), B no terceiro ("até a posição b") e a borda no quinto ("até a posição c").

## O recorte

A regra do plano é que um Causal Episode novo começa quando a velocidade de uma Entity muda. Ela vira duas regras, sobre o que a F5 e a F6 já dão:

- **Contato.** Cada contato que a estimativa da F6 reconhece é um Causal Episode de `Collide` do paciente, com intervenção instantânea. A Triggering Situation é a anterior ao contato. A Terminal Situation é a primeira em que a mudança aparece: a do contato, para uma bola que começa a andar; a seguinte, na tabela, porque a inversão da velocidade só aparece depois.
- **Movimento.** Cada trecho em que uma Entity com `Move` anda, fora dessas janelas de contato, é um Causal Episode de `Move` dela mesma. O trecho começa quando a velocidade passa de 20 px/s e só termina quando ela cai a 2 px/s ou menos, quando a Entity some ou quando entra num contato; um trecho de um frame só é ruído e não conta. A Triggering Situation é a anterior ao trecho; a Terminal Situation, a primeira depois dele. Se um contato com a Entity terminou até três Situations antes, é autointervenção: ela é agente e paciente, como A e B no artigo, e o episódio começa onde o contato termina. Se começa sem contato, o agente é externo e a intervenção dura o intervalo, como o taco empurrado pelo jogador.

Nada no recorte sabe de bola A, B ou taco pelo nome; usa só as cores e velocidades das Entities percebidas. O agente externo é uma Idea `external`, sem Characteristics: o sistema não vê o jogador, só deduz que a causa está fora da imagem porque o taco começa a andar sem que nada encoste nele.

## A Idea

```
causal
   causalEpisode[2] = stick -> red.Collide (instant), 30-31     tipo 4, categoria CausalEpisode
      Collide = Habit Collide                                    a affordance do paciente (F6)
         stickGain = 1.3175
      agent = -> e0                                              Link para o taco
      patient = -> e1                                            Link para A
      triggering = -> situation[30]                              categoria Intervention
         kind = instant
      terminal = -> situation[31]
   causalEpisode[3] = red -> red.Move (auto), 31-37
      ...
      participant = -> e2                                        B, que define a Terminal Situation
   ...
   situation = -> situation[124]
   count = 7
   index = 124
```

O resumo no valor de cada Causal Episode deixa a cadeia legível com a árvore recolhida. A Triggering Situation leva a categoria Intervention porque, no artigo, ela é um caso especial de Situation com agente e paciente. A affordance é a mesma Idea de Habit da F6, com os parâmetros estimados até aquele frame. As capturas estão em `F7-aba-causal.png` (a cadeia recolhida) e `F7-causal-episode-2.png` (o segundo Causal Episode aberto), ao lado deste relatório.

## Ao vivo

O `CausalHabit` refaz a cadeia do Episode inteiro a cada Situation nova. O último Causal Episode pode estar em curso, sem Terminal Situation: do frame 16 ao 29, a cadeia tem só o `Move` do taco em curso. Um contato só reconhecido depois fecha o `Move` que vinha antes dele com a Terminal Situation no passado: o `Move` de A, que termina no 37, só fica fechado no 38; o de B até a tabela, que termina no 71, só fica fechado no 73, quando a tabela é reconhecida. No fim da gravação, a cadeia publicada é igual à do recorte feito sobre o Episode inteiro.

## Parar

Começar a andar e parar usam limites diferentes. Começar exige passar de 20 px/s, o mesmo limite da F5 e da F6, que separa movimento de ruído. Parar é cair a 2 px/s ou menos, acima do ruído de uma Entity parada, que nesta gravação chega a 1,2 px/s. Com um limite só, o sétimo Causal Episode terminava no frame 113, e os últimos onze frames, com B ainda andando a até 19 px/s, ficavam sem episódio. Agora ele vai até B parar, no 122. O resíduo de A depois do stun, entre 2 e 9 px/s, continua sem virar episódio, porque nunca passa de 20 px/s.

| Frames | Velocidade percebida de B (px/s) |
|---|---|
| 113 a 116 | 18,6; 18,8; 15,3; 17,0 |
| 117 a 121 | 10,8; 17,7; 10,5; 7,6; 6,2 |
| 122 a 124 | 1,6; 1,8; 0 |

## O que os testes conferem

1. **Os cinco Causal Episodes e o que vem depois.** A cadeia do Episode percebido tem sete Causal Episodes, com affordance, agente, paciente e tipo de intervenção conferidos um a um contra a descrição do plano; sem buracos; os três contatos entre a Triggering e a Terminal Situation, com no máximo dois frames de diferença da verdade de campo; o último termina a no máximo dois frames da parada de B na verdade de campo; os participantes são A, B e a borda.
2. **As partes da Figura 30.** Cada Causal Episode é tipo 4 com categoria CausalEpisode; `agent` e `patient` são Links; a Triggering Situation tem categoria Intervention e o tipo da intervenção; Triggering e Terminal são Situations do Episode observado; a affordance é um Habit, sem o Link de agente repetido; o primeiro tem o agente externo; na autointervenção, agente e paciente são a mesma Entity, e B entra como participante do terceiro.
3. **Ao vivo.** Com o Episode crescendo frame a frame: nenhum Causal Episode antes do taco andar; no frame 20, só o `Move` do taco, em curso; no 72, o `Move` de B ainda em curso; no 73, a tabela o fecha; no fim, a mesma cadeia do recorte do Episode inteiro.
4. **Na Mind, pelo `HabitExecutionerCodelet`.** Sensor, percepção, Episode e Causal Episodes numa `Mind` real, em publish/subscribe; um observador em `CAUSAL` recebe 125 publicações, uma por frame, na ordem; a última tem os sete Causal Episodes.
5. **Casos que a gravação não exercita, com Situations sintéticas.** Uma bola atingida que anda abaixo de 20 px/s no primeiro frame ainda tem o `Move` atribuído ao contato, começando onde ele termina; com mais de três Situations de folga, o agente passa a ser externo. Um frame só acima de 20 px/s não vira episódio; dois viram. O `Move` segue abaixo de 20 px/s enquanto passa de 2 px/s e termina na primeira Situation a 2 px/s ou menos; um movimento que nunca passa de 20 px/s não vira episódio; um ainda em curso na última Situation fica sem Terminal Situation. Uma Entity sumida por mais de três Situations deixa o Causal Episode sem aquele Link, sem quebrar a cadeia.
6. **O depurador.** Rodando a análise do `./run causal` sobre as publicações frame a frame, cada Causal Episode aparece uma vez como fechado: o `Move` de A no 38, com o `Collide` de B, e o `Move` de B até a tabela no 73, com o `Collide` da borda. Clicar num Causal Episode, ou num nó dentro dele, leva ao frame da Triggering Situation.

## Depuração: `./run causal`

`CausalDebug`, sobre a base `DebugRun`, acompanha `CAUSAL` ao vivo. A cada frame:

- a aba "Causal Episodes" mostra a cadeia publicada naquele frame, recolhida, com o resumo de cada episódio à vista;
- a tabela traz quantos Causal Episodes há, qual está em curso e qual fechou naquele frame, isto é, está fechado agora e não estava na publicação anterior; o `Move` de A, que termina no 37, aparece como fechado no 38, quando se soube, e cada episódio aparece uma vez;
- sobre o frame, o rótulo do Causal Episode em curso aparece ao lado do paciente.

Clicar num Causal Episode na aba, ou em qualquer nó dentro dele, seleciona na tabela o frame em que ele começa, o da sua Triggering Situation: o primeiro leva ao frame 15, o segundo ao 30, o quinto ao 38. A aba fica como está, para a cadeia não mudar debaixo do clique.

A aba "Idea" mostra a Situation do frame. O resumo lista a cadeia final. Como nos outros depuradores, "repetir a rodada" roda tudo de novo no fim.

Rodada em console neste ambiente: sete Causal Episodes, com a duração de rodada de sempre (4,25 s).

## Decisões registradas em `DECISOES.md`

Sete entradas `[F7]`: a estrutura do Causal Episode e da cadeia, com o participante; o recorte, com a folga de três Situations e a duração mínima; o agente externo; o tratamento do trecho depois da borda (sexto e sétimo Causal Episodes); os limites para começar a andar e para parar; a cadeia ao vivo na Mind; e o `./run causal`.

## Para a F8

Simular e prever: dada só a situação inicial, mais as Entities e as affordances descobertas, rodar o modelo para frente e prever a sequência de Causal Episodes e a situação final. A cadeia desta fase é o que a previsão terá de reproduzir, e uma intervenção diferente (`./run gravar --speed`, `--distance`, `--angle`) é o teste.
