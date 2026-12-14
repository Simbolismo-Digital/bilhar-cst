# F3: Sensor → Characteristics. Entrega para o Gate 0

## Resultado

`CameraSensorCodelet`, um `Codelet` do CST, lê a gravação da câmera (`Recording`) e publica, a cada ciclo, um frame na memória sensorial `CAMERA` como uma `Idea`. O critério de pronto é cumprido: a memória recebe uma Idea por frame, com imagem e instante iguais aos da gravação.

| Item | Valor |
|---|---|
| Classe | `bilhar-cst/src/main/java/br/unicamp/abwm/bilhar/sensor/CameraSensorCodelet.java` |
| Memória | `MemoryObject` chamado `CAMERA` |
| Idea publicada | `frame` (tipo 1, valor `int[linha][coluna]` RGB) com filhos `index` e `t` (tipo 1) |
| Cadência | o frame k sai em t0 + k / fps (33,3 ms a 30 fps), descontando o tempo de cada ciclo; para de iterar após o último frame |
| Testes | 3 em `CameraSensorCodeletTest` e 1 em `SensorDebugTest`, todos passando; suíte inteira com 10 testes |

## A Idea de um frame

```
- frame: [[I@...          (valor: a matriz RGB, o icone)
   - index: 36
   - t: 0.21
```

Cada frame é uma `Idea` nova; nada é reaproveitado entre ciclos (`createIdea` zeraria os filhos, pegadinha da F1). Os nomes não têm ponto. A imagem fica como valor cru, como diz o artigo: a matriz é o ícone.

## O que os testes conferem

1. **Um frame por ciclo, igual à gravação.** Chamando `proc()` 125 vezes, a memória contém a cada vez uma Idea nova com nome `frame`, tipo 1, a mesma matriz de `Recording.frame(i)`, `index = i` e `t = Recording.time(i)`, com timestamp da memória crescente. Depois do último frame, `proc()` não publica mais e o laço está desligado.
2. **Legibilidade.** `toStringFull` da Idea mostra `- frame: ...`, `- index: 36` e `- t: 0.21`.
3. **Rodando na Mind.** Sensor e um codelet observador (publish/subscribe) inseridos numa `Mind`; `mind.start()`; o observador coleta os 125 frames na ordem, sem repetir nem pular, com os instantes certos; do primeiro ao último frame passam 124 / 30 s com folga de 5%, e nenhum intervalo isolado passa de três períodos. O teste leva cerca de 4,2 s.

## Depuração: `./run sensor`

Roda a gravação uma única vez numa `Mind` do CST, com o sensor e um codelet observador ligado à memória `CAMERA`. Com tela, abre uma janela que mostra o frame que acabou de chegar à memória e, abaixo, a `Idea` impressa por `toStringFull` com os ids; o título traz o índice e o instante. Sem tela, ou com `--no-window`, imprime uma linha por frame no console. O observador só vê o que está na memória, nunca a verdade de campo.

```
gravacao src/test/resources/recordings/padrao: 125 frames 960x600 a 30 fps, t de -0.99 a 3.14 s
CAMERA  index=  0  t=-0.990 s  timestamp=1797212794600  idea<0>
- frame: [[I@7870085f <0>
   - index: 0 <1>
   - t: -0.99 <2>
CAMERA  index=  1  t=-0.957 s  timestamp=1797212794644  idea<3>
...
CAMERA  index=124  t= 3.143 s  timestamp=1797212799762  idea<372>
```

Ao final da rodada sai um resumo de todos os frames recebidos, com uma linha por frame: índice, instante, intervalo de tempo da gravação, chegada e intervalo entre chegadas na memória, id da Idea, tamanho, RGB médio, quantos pixels mudaram em relação ao frame anterior e a região que mudou, e se a ordem está certa (ok, REPETIDO, PULOU n). Na janela é uma tabela com rolagem, preenchida ao vivo; clicar numa linha mostra aquele frame e a visualização da sua Idea (aba "Idea", componente `IdeaView`): a árvore da Idea, um nó por Idea com nome, valor resumido, tipo e id, e ao lado todos os campos do nó selecionado (id, nome completo, tipo, categoria, escopo, crença, limiar, número de filhos, classe e valor; para a matriz, o pixel central). As abas "Idea (texto)" e "Resumo" trazem o `toStringFull` e os totais. O botão "ao vivo" volta ao último frame. No console a mesma tabela é impressa e gravada em `bilhar-cst/build/sensor-debug/resumo.txt`.

```
   # index   t (s) dt (s) chegada (ms) intervalo (ms) idea id  tamanho    RGB medio pixels mudados          regiao mudada  ordem
  36    36   0.210  0.033         1208             32     108  960x600   41  69 112            498    (301,284)-(327,312)  ok
frames recebidos: 125 de 125 na gravacao (repetidos 0, pulados 0)
intervalo entre chegadas: medio 33.4 ms, min 28 ms, max 41 ms (periodo da gravacao 33.3 ms)
frames com pixels mudados em relacao ao anterior: 123 de 124 (limiar 60 na soma |dR|+|dG|+|dB|)
```

A rodada tem prazo de duas vezes a duração da gravação mais 10 s: se o sensor não terminar (por exemplo, sem a memória de saída ligada), sai um aviso com quantos frames ele publicou e o resumo é impresso assim mesmo. Com zero frames recebidos, o resumo diz "0 de 125" e aponta as ligações da memória (coberto por `SensorDebugTest`).

O modo console foi executado neste ambiente. A janela inteira não pôde ser aberta aqui, porque o container não tem display; a `IdeaView` foi renderizada sem tela num PNG (`F3-ideaview.png` no output) para conferência.

**Cadência, achada e corrigida com o resumo.** A primeira versão do sensor publicava a cada 43 a 46 ms em vez de 33,3: o `Timer` do CST agenda o próximo ciclo `timeStep` ms depois do fim do anterior, e o ciclo gasta tempo lendo o JPEG e notificando observadores. Agora o sensor recalcula o `timeStep` a cada ciclo para que o frame k saia em t0 + k / fps, com t0 no frame 0 (assim o aquecimento do primeiro ciclo não adianta os seguintes).

**O depurador não atrasa o sensor.** O CST chama os observadores na thread de quem escreve na memória, então o trabalho do observador entrava no período do sensor. O observador do `./run sensor` agora só anota a chegada (Idea e timestamp) numa fila e devolve o controle; uma thread separada mede, imprime e desenha. Cada frame é uma matriz nova que ninguém altera, então medir depois dá o mesmo resultado.

| Versão | Intervalo médio | Mín | Máx | Rodada |
|---|---|---|---|---|
| Antes (agendamento fixo, observador na thread do sensor) | 46,2 ms | 44 ms | 66 ms | 5,8 s |
| Depois | 33,4 ms | 28 ms | 41 ms | 4,25 s |

A gravação tem 124 intervalos de 33,3 ms, 4,13 s.

## Decisões registradas em `DECISOES.md`

Sete entradas `[F3]`: codelet próprio em vez de `HabitExecutionerCodelet`, a forma da memória e da Idea, a cadência com parada no fim, a ferramenta de depuração `./run sensor`, a `IdeaView`, o observador do depurador fora da thread do sensor, e a limitação da Idea em relação ao artigo.

## Limitação conhecida

A `Idea` de um frame traz só a imagem, o índice e o instante. A seção 5.2 do artigo (Figura 9) atribui a uma Characteristic de sensor também a origem sensorial: o dispositivo, a posição e orientação do sensor no espaço-tempo, e o que os números significam (canais e faixa, resolução, campo de visão). Nada disso está na Idea, e a gravação também não guarda a pose nem a lente da câmera (o `meta.json` tem só a distância). O critério de pronto do plano pede apenas valor e tempo e está cumprido; a distância para o artigo fica registrada aqui e em `DECISOES.md`. Consequência para as fases seguintes: a percepção trabalha em pixels e não consegue, sozinha, levar posições para o referencial da mesa.

## Para a F4

A percepção lê a memória `CAMERA` e, a partir da matriz RGB, classifica os pixels por cor, separa componentes conectados e cria as Entities (A, B, borda, taco enquanto visível) com posição em pixels, cor e tamanho. A verdade de campo (`truth.json`, só nos testes) dá o centro das bolas e as pontas do taco em pixels para medir o erro.
