# ABWM: o caso do bilhar no CST

Implementação em Java, sobre o CST (Cognitive Systems Toolkit), do exemplo do bilhar da seção 6.3 do artigo "Pursuing Human-level Machine Understanding" (Camargo, Sakabe, Costa, Colombini, Simões, Gudwin): dos frames de uma câmera até os Causal Episodes e, depois, simulação e previsão com o Agent Based World Model (ABWM).

O mundo é um simulador de bilhar real, o [pooltool](https://pooltool.readthedocs.io), numa mesa de carambola, renderizado em 3D e filmado por uma câmera fixa acima da mesa.

## Vídeo de apresentação

Três episódios no `./run`: a jogada padrão, com uma aba por fase, e duas jogadas sorteadas, com a previsão, a comparação e o modelo se adaptando a cada episódio (narração em português). Clique na imagem para abrir no YouTube.

[![ABWM: o caso do bilhar no CST, apresentação em vídeo](https://img.youtube.com/vi/aIp-L1ZBVtk/hqdefault.jpg)](https://youtu.be/aIp-L1ZBVtk)

## Documentos

| Arquivo | Conteúdo |
|---|---|
| `docs/plano-cst-percepcao.md` | Plano de ação, fases F0 a F8 e critério de pronto de cada uma. Fonte da verdade (F2 revisada pelo Rei). |
| `docs/squad-abwm.md` | Papéis, regras e gates da squad. |
| `docs/artigo-pursuing-human-level-machine-understanding.pdf` | O artigo. Seções 5.2, 5.3, 6 e 6.3 (Figuras 26 a 32). |
| `docs/reports/` | Relatório de entrega de cada fase para o Gate 0 (`F0-relatorio.md`, `F1-relatorio.md`, ...). |
| `F0_AMBIENTE.md` | Registro da F0: commit do CST, versões, resultado do build. |
| `NOTAS_API.md` | F1: a API do CST que será usada (Idea, Category, Habit, EntityCategory, HabitExecutionerCodelet, codelets e memórias), com arquivo e linha. |
| `DECISOES.md` | Decisões que o artigo e o plano não cobrem. |
| `BUGS_CST.md` | Bugs encontrados no núcleo do CST (não corrigidos, por regra), com as reproduções em `docs/bugs-cst/`. |

## Código

| Pasta | Conteúdo |
|---|---|
| `sim/` | O mundo (Python, pooltool): `bilhar_sim.scenario` monta e simula a tacada, `render` filma com o taco animado, `truth` extrai a verdade de campo, `record` grava frames + JSON, `cli` expõe `bilhar-sim view`, `bilhar-sim record` e `bilhar-sim random` (jogada sorteada pela semente, F8). |
| `bilhar-cst/` | Projeto Gradle separado do CST. Depende de `com.github.CST-Group:cst` via `mavenLocal()`. |
| `bilhar-cst/.../bilhar/world/` | F2, lado Java: `Recording` (em `src/main`) entrega cada frame como `int[][]` RGB com o instante; `GroundTruth` (em `src/test`) lê a verdade de campo, fora do alcance do código de produção. |
| `bilhar-cst/src/test/resources/recordings/` | A gravação padrão: 125 frames JPEG 960 x 600 a 30 fps, `meta.json` e `truth.json`. Ao lado, `forte` e `posicao`, os dois casos da F8, e `seguir` (efeito para cima, Adicional). |
| `bilhar-cst/.../bilhar/sensor/` | F3: `CameraSensorCodelet`, codelet do CST que publica cada frame da gravação na memória `CAMERA` como uma `Idea` (imagem como valor, `index` e `t` como filhos), na cadência da câmera. |
| `bilhar-cst/.../bilhar/` (raiz) | Depuradores: `DebugRun` (base: rodada na Mind, janela, tabela, resumo), `SensorDebug` (`./run sensor`), `PerceiveDebug` (`./run perceive`), `EpisodeDebug` (`./run episode`), `AffordancesDebug` (`./run affordances`), `CausalDebug` (`./run causal`), `AbwmDebug` (`./run abwm`, F8), `CompleteDebug` (`./run` ou `./run complete`: a sessão do ABWM com as abas de todas as fases) e `IdeaView`, a árvore Swing que mostra uma `Idea` com os campos do nó selecionado. |
| `bilhar-cst/.../bilhar/episode/` | F5: `EpisodeHabit` (Habit executado por `HabitExecutionerCodelet`) e `Episode` (Situations `situation[i]` com as Entities clonadas e a velocidade de cada uma) publicando o Observational Episode na memória `EPISODE`. |
| `bilhar-cst/.../bilhar/affordance/` | F6: `Move` e `Collide` (Habits das Entities que os sofrem), `Model` (parâmetros dos Habits estimados do próprio Observational Episode, com a procedência de cada um, inteiros ou só com o que já foi visto), `Affordances` (pendura numa Entity, como Ideas de categoria Action, os Habits que lhe cabem) e `AffordanceHabit` (Habit executado por `HabitExecutionerCodelet` que publica na memória `AFFORDANCES`, a cada Situation, as affordances que agiram nela). |
| `bilhar-cst/.../bilhar/causal/` | F7: `CausalEpisodes` (recorta o Observational Episode numa cadeia de Causal Episodes, cada um com agente, paciente, affordance, Triggering Situation, que é a Intervention, e Terminal Situation) e `CausalHabit` (Habit executado por `HabitExecutionerCodelet` que refaz a cadeia a cada Situation e a publica na memória `CAUSAL`). |
| `bilhar-cst/.../bilhar/abwm/` | F8: `Simulation` (roda os Habits para a frente), `Intervention` (quando e com que força o taco é empurrado), `Prediction` (da Situation inicial à cadeia prevista), `Comparison` (previsão contra a realidade percebida), `Shot` (uma jogada gravada e a intervenção do seu `meta.json`) e `Experience` (o modelo aprendido em curso e o giro do taco por efeito, Adicional). |
| `bilhar-cst/.../bilhar/perception/` | F4: `PerceptionHabit` (Habit executado por `HabitExecutionerCodelet`) e `Perception` (classes de cor, componentes conectados, Entities com posição, cor, tamanho e identidade estável) publicando a Idea `entities` na memória `ENTITIES`. |

## Como rodar

```
./run                     # o mesmo que ./run complete: a sessao do abwm com as abas de todas as fases (Sensor, Idea, Episode, Affordances, Causal Episodes observados e previstos, Resumo)
./run bilhar              # simula a tacada e abre o visualizador 3D do pooltool
./run bilhar --speed 1.5 --angle 40
./run gravar              # regenera a gravação padrão (frames + verdade de campo)
./run sensor              # uma rodada na Mind do CST: o sensor publica cada frame em CAMERA; janela com o frame e, ao final, resumo de todos os frames
./run perceive            # uma rodada com sensor e percepcao (F4): Entities desenhadas sobre o frame e a Idea de ENTITIES
./run episode             # uma rodada com sensor, percepcao e Episode (F5): Situation de cada frame com as velocidades
./run affordances         # uma rodada com sensor, percepcao, Episode e affordances (F6): Move e Collide que agiram em cada frame, ao vivo
./run causal              # uma rodada com sensor, percepcao, Episode e Causal Episodes (F7): a cadeia refeita a cada frame, ao vivo
./run abwm                # previsao x realidade (F8): jogada padrao e, a cada clique, uma jogada sorteada prevista e comparada
./run test                # testes do bilhar-cst sobre a gravação
./run setup               # so prepara o ambiente
```

O venv do simulador é por máquina, em `sim/.venv-<host>` (`UV_PROJECT_ENVIRONMENT`, definido pelo `./run`): o worktree pode estar montado em mais de uma máquina, e um venv só, compartilhado, era recriado por cada lado, apagando o cache do numba e fazendo cada jogada nova recompilar o pooltool. A primeira jogada de uma máquina recém-instalada compila uma vez (uns 20 s); as seguintes levam 1 a 2 s.

Sem tela, `--snapshot pasta` grava a janela de cada rodada em PNG e `--video pasta` grava a janela frame a frame (1920 x 1080), com `--tabs` dizendo a aba selecionada a partir de cada frame; é o que o vídeo de apresentação usa.

Nos depuradores (`sensor`, `perceive`, `episode`, `affordances`, `causal`, `abwm`, `complete`), clicar numa linha da tabela mostra aquele frame, "ao vivo / ultimo frame" volta a acompanhar a rodada e, no fim, "repetir a rodada" roda tudo de novo na mesma janela.

O script `run` instala o asdf se não houver, instala o Java e o `uv` de `.tool-versions`, prepara o ambiente Python do simulador com `uv sync` (o Python vem pelo `uv`), clona o CST em `.cache/cst` no commit fixado e publica no Maven local se ainda não estiver lá. Precisa de `bash`, `curl` e `git`, em Linux ou macOS (o `uv.lock` do simulador não cobre Windows). O visualizador 3D precisa de placa gráfica e tela; a gravação roda sem tela (offscreen).

No container do agente, `source /workspace/tools/env.sh` substitui o `setup` para o Java, e o simulador roda com `/workspace/tools/venv/bin/python -m bilhar_sim.cli` a partir de `sim/`. Detalhes de versões em `F0_AMBIENTE.md`.

## Fases

- [x] F0: ambiente (aprovada no Gate 0)
- [x] F1: reconhecimento da API, sem código (aprovada no Gate 0)
- [x] F2: mundo do bilhar, simulador 3D (aprovada no Gate 0)
- [x] F3: sensor → Characteristics (aprovada no Gate 0)
- [x] F4: Characteristics → Entities (aprovada no Gate 0)
- [x] F5: Observational Episode (aprovada no Gate 0)
- [x] F6: affordances Move e Collide como Habits (aprovada no Gate 0)
- [x] F7: do observado ao causal (aprovada no Gate 0)
- [x] F8: simular e prever (aprovada no Gate 0)
- [x] Adicional: efeito sorteado e choque com giro (aprovada no Gate 0)

## Conclusão

O exemplo do bilhar da seção 6.3 do artigo foi implementado de ponta a ponta no CST, só com Idea, Habit e Category, sem tocar no núcleo: a câmera de um simulador 3D (pooltool) vira Characteristics (F3), Entities (F4), um Observational Episode com Situations (F5), affordances `Move` e `Collide` como Habits das Entities pacientes, com parâmetros estimados da própria observação (F6), Causal Episodes com agente, paciente, affordance, Triggering e Terminal Situation (F7) e, por fim, previsão: dada só a Situation inicial, o modelo aprendido e a intervenção, os Habits rodam para a frente e a cadeia prevista é comparada com a observada (F8), com o modelo aprendendo em curso a cada episódio. O Adicional deu giro à bola e efeito sorteado às tacadas.

O que os números dizem (relatórios em `docs/reports/`): na jogada padrão, a cadeia prevista é a observada e B termina a 21 px do observado; na tacada mais forte e com B em outra posição, a cadeia também é a observada (na F8 faltava A seguindo depois do choque, que o giro explicou); numa sessão de 12 jogadas sorteadas com efeito, 10 têm a cadeia prevista igual à observada, e os parâmetros aprendidos chegam perto dos do simulador sem nunca lê-lo (fração de rolamento 0,71 para 5/7; giro do taco por unidade de efeito 2,25 para 2,5). O que mais erra é a distância rolada depois do último contato e o instante do choque com muito efeito para baixo.

O que ficou de fora, por escolha do plano: a definição formal do ABWM (o artigo a deixa para uma publicação futura), aprender a regra de percepção e as affordances em vez de escrevê-las, e os efeitos que o modelo não tem (efeito lateral, atrito entre as bolas no choque). Sete comportamentos do CST que atrapalharam estão em `BUGS_CST.md`.

## Problemas encontrados no artigo original

Registrados conforme apareceram, com a decisão tomada em `DECISOES.md`:

1. **A lista dos seis episódios contradiz a descrição detalhada (seção 6.3).** A lista diz que a bola branca atinge a vermelha e que a vermelha vai até a borda; a descrição detalhada diz o contrário (Ball A, vermelha, atinge Ball B, branca, e B vai até a borda) e cobre só cinco episódios. O plano seguiu a descrição detalhada (plano, "Divergência no artigo").
2. **O exemplo não tem Causal Episode para o fim do movimento.** Pela própria regra do artigo (um Causal Episode novo quando a velocidade de uma Entity muda), B parar depois da tabela é um episódio; o exemplo para na tabela. A implementação produz o sétimo episódio, até B parar (F7).
3. **O episódio 4 descreve o choque como "setting the velocity of Ball A to 0".** Isso é o caso da tacada "stun", não a regra do `Collide`: a definição geral de affordance ("causing some change in their other Characteristics") permite outra mudança, e no bilhar real A segue, volta ou curva conforme o giro. Implementado no Adicional, com o giro aprendido da observação.
4. **O artigo não diz como representar um agente fora da imagem.** O primeiro episódio tem um "Human Agent" que a câmera não vê; a implementação usa uma Idea `external` sem Characteristics, em vez de inventar uma Entity (F7).
5. **Situation, Causal Episode e Intervention não existem como tipos no CST.** O artigo os apresenta como se fossem da representação; a implementação os guarda na categoria da Idea (F5, F7).
6. **Os limites de um Causal Episode instantâneo não estão definidos.** Para um `Collide`, o artigo não fixa onde começa e termina o episódio; a implementação adota a Situation anterior ao contato como Triggering e a primeira em que a mudança aparece como Terminal (F7).
7. **A origem sensorial da seção 5.2 (dispositivo, pose, canais) não tem lugar definido na Idea do frame.** Ficou como limitação aceita (F3).
8. **A definição formal do ABWM não está no artigo** (deixada para uma publicação futura), então a F8 implementou o que o exemplo pede: simular com os Habits aprendidos e comparar com o que acontece.
