# NOTAS_API.md: reconhecimento da API do CST (F1)

Base: CST em `d1b727fa3b1830bd85add417956fcd091f53ebdd` (tag 1.6.2, artefato 1.6.1). Caminhos são relativos a `src/main/java/br/unicamp/cst/` no clone (`/workspace/tools/cst`), e os testes a `src/test/java/br/unicamp/cst/`. Toda afirmação traz arquivo e linha. Onde o código não responde, está escrito "não sei".

## 1. `Idea` (`representation/idea/Idea.java`, 1671 linhas)

`Idea` implementa `Category` e `Habit` (linha 43). É a única estrutura de dados de conhecimento que vamos usar: Entities, Characteristics, Situations e Episodes serão todos `Idea`.

### 1.1 Campos

| Campo | Tipo | Linha | Observação |
|---|---|---|---|
| `id` | `long` | 44 | gerado por `genId()` (88-90), contador estático `lastId` (67) |
| `name` | `String` | 45 | nome completo; `getName()` devolve só o último segmento após `.` (ver 1.4) |
| `value` | `Object` | 46 | qualquer objeto; `int[][]` do frame cabe aqui direto (189) |
| `l` | `List<Idea>` | 47 | filhos, `CopyOnWriteArrayList`; ordenada por nome a cada `add` (ver 1.3) |
| `type` | `int` | 48 | tabela de tipos em 146-164 e 489-507 |
| `category` | `String` | 49 | "Property", "AbstractObject", "Episode", "Action", etc. |
| `belief`, `threshold` | `double` | 50-51 | definem o escopo (ver 1.5) |
| `repo` | `static ConcurrentHashMap` | 61 | cache global usado por `createIdea` (ver 1.2) |

### 1.2 Construtores e fábrica

| Assinatura | Linha | O que faz |
|---|---|---|
| `Idea()` | 94 | nome "", valor `null`, categoria "Property", belief 1.0 |
| `Idea(String name)` | 103 | idem, com nome |
| `Idea(String name, Object value)` | 112 | categoria "Property", belief 1.0. Se `value` é `String`, tenta converter para `int`, depois `double` (175-188): `new Idea("v","3").getValue()` é `Integer 3` (`TestIdea.java:129-135`, 419-424) |
| `Idea(String name, Object value, int type)` | 124 | fixa o tipo e deriva categoria e escopo por `correctCategoryAndScope()` (514-575) |
| `Idea(String name, Object value, String category, double belief)` | 137 | deriva o tipo por `guessType` (229-292) a partir de categoria e escopo |
| `Idea(String, Object, int type, String category, double belief, double threshold)` | 172 | construtor completo, sem correções |
| `static Idea createIdea(String name, Object value, int type)` | 210 | fábrica com reuso: chave `name.type` em `repo` (211). Se já existe, **substitui o valor e zera a lista de filhos** da Idea existente (217-218) |

Para o bilhar, usar `new Idea(...)`. `createIdea` reaproveita objetos por nome e apaga os filhos; uma Idea por frame com nome repetido perderia a estrutura. O `DemoCST-Habits` usa `createIdea` com nomes completos ("cis.position.x"), mas lá cada memória tem uma única Idea viva.

### 1.3 Associação e busca: `add`, `get`, `getL`

- `add(Idea)` (355-359): acrescenta e chama `sort()` (920-922), que ordena por `IdeaComparator`. Devolve o filho, para encadear (`TestIdea.java:49`).
- `IdeaComparator.compare` (`IdeaComparator.java:51-72`): nomes com índice entre colchetes (`x[0]`, `x[1]`) ordenam pelo índice (43-49, 56-61); nomes começando com "operator" vão para o fim (62-63); depois, tipo e nome alfabético (64-71). **A ordem dos filhos não é a ordem de inserção.** Para sequências (situações de um Episode), nomear com índice: `situation[0]`, `situation[1]`.
- `get(String path)` (447-467): caminho com pontos, resolvido segmento a segmento comparando com `getName()` dos filhos (452); devolve a primeira coincidência ou `null`. Exemplo: `n.get("child1.subchild1")` (`TestIdea.java:76-78`).
- `getL()` / `setL(List)` (330, 338). `isLeaf()` (1483).
- `getValue()` / `setValue(Object)` (473, 481). `getId()` (346).

### 1.4 Nomes

- `getName()` (302-304) devolve `ToString.getSimpleName(name)`, isto é, o trecho após o último ponto (`support/ToString.java:109-113`). `getFullName()` (313) devolve o nome inteiro.
- Consequência: um nome como "Ball A.position" vira "position" em `getName()` e em `get()`. **Não usar ponto em nomes**, salvo para reproduzir a convenção de nome completo do `DemoCST-Habits`.
- `toString()` (373) devolve o nome.

### 1.5 Tipo, categoria e escopo

- Escopo: 0 possibilidade, 1 existente, 2 lei (634-669). `getScope()` (641) não lê um campo: calcula `guessScope(value, belief, threshold)` (223-227): **2 se `value` é `Category` ou `Habit`**, 1 se `belief >= threshold`, 0 caso contrário.
- `setScope(int)` (652-669): 0 zera belief; 1 põe belief 1; 2 cria um `EntityCategory` vazio se `value` é `null`, não faz nada se `value` já é `Category`/`Habit`, e **só loga um erro** (sem exceção) se `value` for outra coisa (664).
- `setType(int)` (581-584) chama `correctCategoryAndScope()`, que fixa categoria e escopo pela tabela (514-575). Testado em `TestIdea.java:597-654`.
- Tipos relevantes para o artigo: 0 AbstractObject (Entity), 1 Property (Characteristic), 3 QualityDimension, 4 Episode, 9/10/11 as versões "lei" (categorias), 16 Action, 17 ActionCategory. `TestIdea.testIdea2` (233-280) mostra a combinação categoria + belief que produz cada tipo.
- `isHabit()` (1472-1477) e `isCategory()` (1460-1465) olham `value`; se `value` for outra `Idea`, delegam a ela.

### 1.6 Idea como Habit e como Category

- `exec(Idea)` (1425-1431): se `isHabit()`, chama `((Habit) value).exec(idea)`; senão devolve `null`.
- `getInstance(Idea)` (1438-1444) e `membership(Idea)` (1447-1453): delegam ao `Category` em `value`; sem categoria devolvem `null` e `0.0`.
- Forma de embrulhar um Habit (usada nos testes do CST): `Idea h = new Idea("Summer"); h.setValue(habit); h.setScope(2);` (`HabitExecutionerCodeletTest.java:54-56`), ou `new Idea("evenIdea", habit, "Property", 2)` (`TestHabit.java:45`), que resulta em tipo 9.

### 1.7 Impressão: `toStringFull`

- `toStringFull()` (382) e `toStringFull(boolean withid)` (392): texto multilinha, três espaços de indentação por nível (428).
- Formato por tipo (`toStringPlus`, 397-416): tipo 0 imprime `* nome [valor]`; tipo 1 imprime `- nome: valor`; tipo 2 imprime `* nome [valor] #`; qualquer outro tipo cai no `default`, igual ao tipo 0 (401-402).
- Nós repetidos (laços) saem com sufixo ` #` em vez de serem expandidos (429-430).
- Um `value` que seja `int[][]` será impresso pelo `toString` do array (`[[I@...`), não pelo conteúdo. Se for preciso ver o frame, imprimir à parte.

### 1.8 Clonagem, igualdade e equivalência

- `clone()` (835-858): cópia profunda com ids novos; a lista de filhos do clone é `ArrayList`, não `CopyOnWriteArrayList` (852). Testado em `TestIdea.cloneTest` (355-405), inclusive com laço.
- `equals(Idea)` (1554-1668): compara nome completo, valor (números por valor, 1586-1608), tipo, categoria, belief, threshold e filhos na ordem. **Imprime em `System.out` a razão de cada diferença** (1567, 1578, 1605, 1611-1613, 1618, 1625, 1630, 1639, 1645, 1650, 1664). Não sobrescreve `Object.equals(Object)`.
- `equivalent(Idea other)` (1522-1552): só nomes e estrutura; exige que `this` tenha todos os filhos nomeados em `other`, aceitando extras em `this`. Assimétrica (`TestIdea.java:742-743`).

### 1.9 Conversão Java e JSON

- `addObject(Object, String)` (1258-1416) converte um objeto Java em sub-Ideas por reflexão. Arrays de primitivos viram um nó com filhos `nome[i]` (1300-1311); `getObject(name, classname)` (1132-1220) faz o caminho inverso. Não é necessário para o bilhar: o frame fica como `value` cru.
- `toJSON()` / `fromJSON()` (1487-1515) via Gson. Um `value` que seja `Habit` ou `Category` anônimo não é serializável de forma útil. Não vamos depender disso.

### 1.10 Estado estático e threads

`repo` (61), `lastId` (67) e `listtoavoidloops` (63) são estáticos. `reset()` (364-366) limpa `listtoavoidloops`, e é chamado por `toStringFull` (393), `addObject` (1271), `equivalent` (1528) e `equals` (1560). Com vários codelets em threads diferentes chamando esses métodos ao mesmo tempo, um pode limpar a lista do outro. Não sei se isso produz erro na prática; nas fases seguintes, chamar `toStringFull`, `equals` e `equivalent` só nos testes ou numa única thread.

## 2. `Category` (`representation/idea/Category.java`)

Interface com dois métodos: `Idea getInstance(Idea constraints)` (26) e `double membership(Idea idea)` (32). Exemplos de implementação anônima em `TestCategory.java:26-69` (pares e ímpares) e `129-166` (intervalo com restrições lidas de `constraints.getL()`).

## 3. `EntityCategory` (`representation/idea/EntityCategory.java`)

- Categoria por molde: `EntityCategory(Idea template)` (24-26); `EntityCategory()` sem molde (20-22).
- `membership(idea)` (29-35): 1.0 se `idea.equivalent(template)`, senão 0.0; **com `template == null` devolve sempre 1.0** (34). Testado em `TestEntityCategory.java:30-48` (uma Idea com um filho extra ainda pertence, 39; um sub-ramo não pertence, 40) e `50-69` (molde nulo, 59-61).
- `getInstance()` (37-39) e `getInstance(Idea)` (42-46): devolvem `template.clone()`; `null` se não há molde.
- Uso previsto: uma `EntityCategory` com o molde de Entity (position, color, size) para checar se uma Idea produzida pela percepção é uma Entity bem formada (F4).

## 4. `Habit` (`representation/idea/Habit.java`)

Interface com um método: `Idea exec(Idea idea)` (26). Recebe uma Idea (pode ser `null`) e devolve uma Idea (pode ser `null`). Implementações anônimas em `TestHabit.java:32-43` e `HabitExecutionerCodeletTest.java:633-757`.

## 5. `HabitExecutionerCodelet` (`representation/idea/HabitExecutionerCodelet.java`, 155 linhas)

Codelet que executa um Habit achado nas memórias de entrada.

- Construtores: `HabitExecutionerCodelet()` com nome "Default" (49-51) e `HabitExecutionerCodelet(String name)` (53-55).
- `accessMemoryObjects()` (58-80): a cada ciclo cria `root = new Idea("root", "")` (59) e percorre `inputs`. Para cada memória cujo `getI()` é uma `Idea`: se o **nome da memória é igual (sem diferenciar maiúsculas) ao nome do codelet mais o sufixo "Habits"** e o `value` da Idea é um `Habit`, esse é o habit a executar (65-68); qualquer outra Idea é adicionada como filha de `root` (70). Testes: `testHabitsContainerNameMatching` (300-333) e `testHabitsContainerNameNotMatching` (336-377); duas memórias de habits, só a com nome certo executa, a outra vira entrada (`testDoubleHabitContainers`, 383-433).
- `calculateActivation()` (83-85) é vazio. O codelet base só chama `proc()` se `activation >= threshold` (`Codelet.java:944`); ambos começam em 0.0 (`Codelet.java:61, 68`), então `proc` roda sempre, salvo se um Habit anterior tiver subido a ativação.
- `proc()` (88-101): se não há habit, retorna (89). Chama `h.exec(root)` (91). Se o resultado é `null`, retorna (92). Depois lê três filhos opcionais do resultado: `activation` (`Double`, 103-110), `timeStep` (`Long`, 112-118) e `publishSubscribe` (`Boolean`, 120-126), e aplica ao próprio codelet.
- `setIdeasToOutputMemories` (139-155): para cada filho do resultado, procura uma memória de saída com o **mesmo nome** (sem diferenciar maiúsculas, 141-144) e faz `m.setI(filho)` (152). Se a saída é `MemoryContainer`, usa `mc.setI(filho, ativação, habitName)` (149). Filhos sem memória correspondente são ignorados (145).
- Contrato para quem escreve um Habit nesta arquitetura: a Idea recebida é `root`, cujos filhos são as Ideas de entrada, acessíveis por `idea.get("<nome da Idea>")` (o nome da Idea, não o da memória; `HabitExecutionerCodeletTest.java:639-645`). A Idea devolvida deve ter filhos **nomeados como as memórias de saída** (`HabitExecutionerCodeletTest.java:646, 725`).
- Memória de habits como `MemoryContainer`: `getI()` devolve o habit segundo a política do container (MAX, MIN, ITERATE, RANDOM; `MemoryContainer.java:311-322`). É assim que o teste alterna Summer e Decrementer ajustando `setEvaluation` (73-115, 118-147).
- Sem habit, loga `INFO "I found no habit to execute"` a cada ciclo (78). Aparece no log do build do CST.
- Histórico: a regra do sufixo "Habits" entrou no commit `2ed42fe` (2025-09-25) e existe desde a tag 1.6.0; na 1.5.0 não existia. O `DemoCST-Habits` (ver 6.4) foi escrito antes dela.

## 6. Como um codelet lê e escreve memórias

### 6.1 Ciclo do `Codelet` (`core/entities/Codelet.java`)

- Métodos abstratos: `accessMemoryObjects()` (120), `calculateActivation()` (127), `proc()` (132).
- Listas `inputs`, `outputs`, `broadcast` (72-80). `timeStep` padrão 300 ms (94). `threshold` 0.0 (68), `activation` 0.0 (61).
- `start()` (174-179) cria uma `Thread` só se o codelet **não** for memory observer; `run()` (155-169) agenda um `CodeletTimerTask`, cujo `run()` (927-984) chama `accessMemoryObjects()`, depois `calculateActivation()` e `proc()` se `activation >= threshold` (938-946), e reagenda após `timeStep` enquanto `shouldLoop()` (957-958).
- `Mind.start()` (`Mind.java:339-342`) chama `codeRack.start()`, que dispara todos os codelets inseridos; `Mind.insertCodelet(Codelet)` (254-258); `Mind.shutDown()` (347-350).

### 6.2 Registrar e localizar memórias

- `addInput(Memory)` (366-371): se o codelet já é memory observer, registra-se como observador da memória **neste momento** (367-369); `addOutput(Memory)` (394-396).
- `getInput(String name)` (635-643) e `getOutput(String name)` (686-694): busca por nome sem diferenciar maiúsculas, `null` se não achar. Exemplo em `sensory/SensorBufferCodelet.java:67-70`.
- `getInput(String type, int index)` (605-626) e `getOutput(String type, int index)` (656-677): se não achar, marcam `enabled = false` e incrementam `enable_count`; o ciclo então lança `MemoryObjectNotFoundException`, logada como SEVERE, e `proc` não roda (941-949, 868-871). Exemplo em `motivational/MoodCodelet.java:51-67`.

### 6.3 Memórias (`core/entities/Memory.java`, `MemoryObject.java`, `MemoryContainer.java`, `Mind.java`)

- Interface `Memory`: `getI()` (33), `setI(Object)` (43), `getName()` (57), `getTimestamp()` (87), `getEvaluation()`/`setEvaluation` (50, 80), `addMemoryObserver` (93).
- `MemoryObject.setI(Object)` (115-121): grava, põe `timestamp = System.currentTimeMillis()` (117) e notifica observadores (118, 123-129). `getI()` (105), `getTimestamp()` (151). Os testes esperam a saída comparando timestamps (`HabitExecutionerCodeletTest.java:90-91`); a granularidade é de milissegundos.
- `MemoryContainer.setI(Object)` (431-433) **não substitui**: cria um `MemoryObject` novo e o acrescenta à lista (442-454). `getI()` (311-322) escolhe um deles pela política (padrão MAX por evaluation); `getLastI()` (328-330) devolve o último escolhido; `setI(info, evaluation, name)` (510-...) substitui por nome ou acrescenta; `setI(info, index)` (462-475) substitui por índice; `setPolicy` (767).
- Criação pelo `Mind`: `createMemoryObject(String name)` (242-244) e `createMemoryObject(String name, Object info)` (225-232); `createMemoryContainer(String name)` (128-137). Grupos para visualização: `createCodeletGroup`/`registerCodelet` (68, 279) e `createMemoryGroup`/`registerMemory` (79, 291).

### 6.4 Dois modos de execução

1. **Laço temporizado** (padrão): `proc` roda a cada `timeStep` ms, lendo o que estiver nas memórias. Um sensor publicando um frame por passo precisa de um relógio próprio ou de um `timeStep` combinado com o mundo.
2. **Publish/subscribe**: `setPublishSubscribe(true)` (822-839) ou `setIsMemoryObserver(true)` (802-804) tornam o codelet um `MemoryObserver`; `MemoryObject.setI` chama `notifyCodelet()` (877-922), que roda `accessMemoryObjects` e `proc` **na thread de quem escreveu**. É o modo usado em `TestHabit.testHabitExecutionerCodelet` (`TestHabit.java:184-188`): `setIsMemoryObserver(true)` e `addMemoryObserver(c)` nas entradas, antes de `mind.start()`. Como `addInput` só registra o observador se a flag já estava ligada (366-369), a ordem é ligar a flag antes de `addInput`, ou chamar `setPublishSubscribe(true)` depois dos `addInput`, como em `HabitExecutionerCodeletTest.java:65-68`.

Para o bilhar, o modo publish/subscribe dá uma cadeia determinística sensor → percepção → episódio, sem depender de temporização. Decisão fica para a F3.

### 6.5 Exemplos prontos

| Onde | O que mostra |
|---|---|
| `TestHabit.java:144-200` | `Codelet` anônimo com `accessMemoryObjects` lendo duas entradas por nome (163-167), `proc` executando um Habit e gravando a saída (176-179), publish/subscribe (184-188) |
| `HabitExecutionerCodeletTest.java:46-71` | Montagem completa: `Mind`, `MemoryContainer` de habits, `MemoryObject` de entrada e saída, `HabitExecutionerCodelet` com `setPublishSubscribe(true)`, `mind.start()` |
| `HabitExecutionerCodeletTest.java:633-653` | Habit que lê `idea.get("value")` e `idea.get("value.add")` e devolve `root` com filho `OutputIdeasMemory` |
| `sensory/SensorBufferCodelet.java:39-107` | Codelet de sensor com `getInput`/`getOutput` por nome e `setI` para renovar o timestamp (106) |
| Externo: `CST-Group/DemoCST-Habits`, `AgentMind.java` | Mente inteira só com `HabitExecutionerCodelet` (sensores, percepção, comportamento, motor). **Desatualizado**: depende de `cst-desktop:1.1.0` e nomeia os containers "VisionHabitsMemory" e os codelets "visionHEC"; com a regra atual (nome do codelet + "Habits") esses habits não seriam encontrados. Serve como referência de estrutura, não de API |

## 7. Idea Editor

- **Não está no repositório `cst`.** Nenhuma classe com "IdeaEditor", "IdeaPanel" ou "IdeaViewer" em `src/` (busca em todo o clone).
- Está em `CST-Group/cst-desktop`, pacote `br.unicamp.cst.util.viewer.representation.idea`: `IdeaEditor` (um `javax.swing.JFrame`, construtor `IdeaEditor(Idea rootId, boolean editable)`, campo público `finished`), `IdeaPanel`, `IdeaTreeNode`, `IdeaDialogFactory`, `ExpandStateLibrary`. Demo de uso em `CST-Group/IdeaEditorDemo` (`App.java`: `new IdeaEditor(root, true); ie.setVisible(true);`).
- Versão: `cst-desktop` tag 1.1.4 (o `build.gradle` ainda diz `version = '1.1.3'`); depende de `cst-bindings:1.1.8`, que depende de `cst:1.6.2` (`api`), isto é, o mesmo commit que usamos. Exige JDK 17 e Swing, portanto um ambiente com tela. Este container não tem display.
- Funciona com a versão atual? Ver a sondagem em 7.1.

### 7.1 Sondagem

Feita num projeto Gradle descartável, fora do repositório, com `implementation 'com.github.CST-Group:cst-desktop:1.1.4'` e os repositórios JitPack, `cst-group.github.io/cst-dependencies` e `rosjava_mvn_repo`. Resultado:

| Verificação | Resultado |
|---|---|
| Resolução via JitPack | ok: `cst-desktop:1.1.4` → `cst-bindings:1.1.8` → `cst:1.6.2`, mais `jsoar-core/jsoar-debugger 4.1.3`, `jfreechart 1.0.19` e `jung 2.0.1` |
| `Class.forName("...IdeaEditor")` com JDK 17 | carregou, a partir do jar `cst-desktop-1.1.4.jar` |
| Construtor `IdeaEditor(Idea, boolean)` | existe |
| `new IdeaEditor(root, true)` neste container | `java.awt.HeadlessException`: não há display |

Conclusão: o Idea Editor existe, é compatível com o commit do CST que usamos (o JitPack publica esse mesmo commit como `cst:1.6.2`) e abre uma janela Swing. **Aqui não dá para rodá-lo**, só numa máquina com tela. Para o critério de pronto da F5, a verificação de legibilidade fica por `toStringFull`; o editor é opcional para quem rodar com display.

Dois cuidados se um dia `cst-desktop` entrar no `bilhar-cst`: ele arrasta JSoar, JFreeChart e JUNG, e faz o Gradle resolver `cst` para `1.6.2` (JitPack) em vez do `1.6.1` do Maven local, por ser a versão maior. É o mesmo código, mas deixa de ser o jar que publicamos localmente.

## 8. O que será usado de fato, por fase

| Fase | API |
|---|---|
| F3 sensor | `Idea(String, Object)` com `value = int[][]` e filho `t`; `Mind.createMemoryObject`; `MemoryObject.setI`; `Codelet` próprio ou `HabitExecutionerCodelet` com Habit de sensor |
| F4 percepção | `HabitExecutionerCodelet` + `Habit`; `Idea.add`/`get`; tipos 0 (Entity) e 1 (Characteristic); `EntityCategory` como molde de Entity |
| F5 episódio | Idea tipo 4 (Episode) com filhos `situation[i]` (ordem garantida pelo índice); `toStringFull` para o critério de legibilidade |
| F6 affordances | `Habit` embrulhado em Idea com `setScope(2)`, pendurado na Entity paciente; `Idea.exec` |
| F7 causal | `Habit` que lê o Episode e devolve a cadeia de Causal Episodes; `MemoryContainer` se houver mais de um habit candidato |
| F8 simulação | `Idea.clone` para rodar o modelo sem alterar o observado |

## 9. Pontos a decidir nas próximas fases (não decididos aqui)

- Modo de execução dos codelets: laço temporizado ou publish/subscribe (F3).
- Nome das memórias e o sufixo obrigatório "Habits" para o container de cada `HabitExecutionerCodelet` (F3/F4).
- Como representar o frame: `int[][]` como `value` cru da Idea (como diz o artigo, a matriz é o ícone) ou convertido em sub-Ideas via `addObject` (F3). A primeira é mais simples; a segunda é inspecionável por `toStringFull` e pelo Idea Editor.
- Se as Situations serão Ideas independentes ou clones (`clone()` dá ids novos; referências compartilhadas aparecem como ` #` no `toStringFull`).
