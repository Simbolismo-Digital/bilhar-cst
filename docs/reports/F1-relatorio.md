# F1: Reconhecimento da API. Entrega para o Gate 0

## Resultado

`NOTAS_API.md` está no repositório, com arquivo e linha para cada afirmação sobre `Idea`, `Category`, `Habit`, `EntityCategory`, `HabitExecutionerCodelet`, o ciclo do `Codelet` e as memórias. Nenhum código foi escrito, como pede a fase.

## Respostas às três perguntas do plano

**Como um codelet lê e escreve memórias?** Implementando `accessMemoryObjects` (localiza entradas e saídas por nome com `getInput`/`getOutput`), `calculateActivation` e `proc` (lê com `getI`, escreve com `setI`). Há dois modos: laço com `timeStep` (padrão 300 ms) ou publish/subscribe, em que `setI` numa entrada dispara o codelet na mesma thread de quem escreveu. Detalhes em `NOTAS_API.md`, seção 6.

**Existe exemplo pronto?** Sim, dentro do próprio CST: `TestHabit.testHabitExecutionerCodelet` (codelet anônimo lendo duas memórias e gravando uma) e `HabitExecutionerCodeletTest.setUp` (montagem completa com `Mind`, `MemoryContainer` de habits e `HabitExecutionerCodelet`). O exemplo externo `DemoCST-Habits` mostra uma mente inteira só com habits, mas foi escrito antes da regra atual de nomes e não funcionaria como está (seção 6.5).

**O Idea Editor está disponível e funciona com a versão atual?** Não está no repositório `cst`; está em `cst-desktop` (tag 1.1.4). Sondagem feita neste ambiente: resolve via JitPack, puxa exatamente o commit do CST que usamos (publicado lá como 1.6.2), a classe `IdeaEditor` carrega e o construtor existe. Abrir a janela falha aqui com `HeadlessException`, porque o container não tem display. Funciona numa máquina com tela; aqui, a inspeção fica por `toStringFull` (seção 7).

## Achados que afetam as próximas fases

- **Ordem dos filhos de uma `Idea` é por nome, não por inserção.** `add` reordena com `IdeaComparator`. Sequências (situações de um Episode) precisam de nomes com índice, `situation[0]`, `situation[1]`, que o comparador ordena numericamente.
- **Ponto no nome é separador.** `getName()` devolve só o trecho após o último ponto, e `get()` compara com isso. Nomes de Entities não podem ter ponto.
- **`HabitExecutionerCodelet` exige que a memória de habits se chame `<nome do codelet>Habits`**, e o Habit recebe uma Idea `root` cujos filhos são as Ideas de entrada (acessadas pelo nome da Idea) e deve devolver uma Idea cujos filhos têm o nome das memórias de saída. A regra do sufixo entrou em 2025-09-25 e existe desde a tag 1.6.0.
- **`MemoryContainer.setI` acrescenta, não substitui.** Para substituir, usar `setI(info, evaluation, nome)` ou `setI(info, index)`.
- **`Idea.createIdea` reaproveita objetos por nome e zera os filhos.** Para Ideas por frame, usar `new Idea`.
- **`setScope(2)` com valor que não é Habit nem Category só loga erro**, sem exceção.
- **Estado estático em `Idea`** (`listtoavoidloops`, limpo por `toStringFull`, `equals`, `equivalent`, `addObject`). Com codelets em threads paralelas chamando esses métodos ao mesmo tempo, um pode interferir no outro. Não observei erro; é um risco a evitar chamando esses métodos só em testes ou numa única thread.

Nenhum bug do CST foi encontrado. `BUGS_CST.md` segue vazio.

## O que não sei

- Se a interferência do estado estático de `Idea` aparece na prática com dois codelets concorrentes. Só saberei na F4, quando houver mais de um codelet rodando.
- Se o Idea Editor abre corretamente uma Idea cujo `value` é um `int[][]`. Não dá para testar sem display.

## Pontos para as fases seguintes (registrados em `NOTAS_API.md`, seção 9)

Modo de execução (laço ou publish/subscribe), convenção de nomes das memórias, representação do frame (`int[][]` cru como valor da Idea, que é o que o artigo descreve, ou sub-Ideas) e se as Situations serão Ideas independentes ou clones. Cada escolha vai para `DECISOES.md` na fase em que for feita.

## Pendente

O commit "F1: reconhecimento da API" continua dependendo do host, porque o `git` do worktree não funciona no container.
