# Bugs encontrados no núcleo do CST

Regra da squad: o núcleo do CST (`br.unicamp.cst.*`) não é alterado. Um bug encontrado é registrado aqui, com arquivo, linha e como reproduzir, e o trabalho para até decisão do Rei.

Formato: `[fase] arquivo:linha. Sintoma. Como reproduzir. Impacto.`

Referência: CST no commit `d1b727fa3b1830bd85add417956fcd091f53ebdd`. Caminhos relativos a `src/main/java/br/unicamp/cst/`. As reproduções estão em `docs/bugs-cst/`, cada uma um `main` que só depende do jar do CST:

```
javac -d /tmp/repro -cp cst-1.6.1.jar docs/bugs-cst/*.java
java -cp /tmp/repro:cst-1.6.1.jar:<logback e slf4j> ReproTimer   # idem ReproHabit, ReproComparator, ReproStatic, ReproPrint, ReproIds, ReproScope
```

Todas foram executadas com o jar publicado na F0 e o resultado está transcrito em cada registro.

## Registros

### A. [F3] A JVM não termina depois de `Mind.shutDown()`

- **Onde:** `core/entities/Codelet.java:134` cria um `java.util.Timer` no construtor de cada `Codelet`; o `Timer` sobe na hora uma thread que não é daemon. `Codelet.stop()` (`Codelet.java:184-189`) só faz `setLoop(false)` e nunca chama `timer.cancel()`. `CodeRack.shutDown()` (`core/entities/CodeRack.java:135-141`) chama `stop()` de cada codelet e esvazia a lista.
- **Sintoma:** depois de `mind.shutDown()` as threads `Timer-N` continuam vivas e a JVM não sai. Isso vale até para um codelet que nunca foi inserido nem iniciado, e para codelets publish/subscribe, que não usam o `Timer`.
- **Reprodução:** `ReproTimer`. Saída: `threads Timer nao-daemon vivas apos shutDown: 2 (2 codelets criados, 1 nunca iniciado)`; o `main` termina e a JVM só sai morta pelo `timeout` (código 124).
- **Impacto:** em F3, o `./run sensor` em modo console precisava de `System.exit(0)` no fim (`SensorDebug.java`, comentário no final do `main`); a primeira versão ficou parada depois de imprimir tudo. Os testes JUnit não são afetados porque o Gradle encerra a JVM de teste. Qualquer aplicação que crie e desligue uma `Mind` sem `System.exit` fica presa.

### B. [F3] `HabitExecutionerCodelet` continua executando um Habit que já saiu da memória

- **Onde:** `representation/idea/HabitExecutionerCodelet.java:45` (campo `h`) e `accessMemoryObjects()` (linhas 58-80): `h` só é atribuído quando um Habit é encontrado (linha 66) e nunca é zerado. `proc()` executa `h` se não for nulo (linhas 89-91).
- **Sintoma:** se a memória `<nome>Habits` deixa de conter um Habit (passa a conter outra Idea, ou um container sem o habit), o codelet segue executando o último Habit que viu.
- **Reprodução:** `ReproHabit`. Saída: `com o habit na memoria: execucoes=1` e, depois de trocar o conteúdo da memória por uma Idea sem Habit e rodar dois ciclos, `execucoes=3 (esperado 1)`.
- **Impacto:** nenhum até a F3 (o sensor não usa `HabitExecutionerCodelet`). A partir da F4, um Habit de percepção retirado ou trocado na memória continuaria ativo.

### C. [F3] `IdeaComparator` viola o contrato de `Comparator` para nomes com índice

- **Onde:** `representation/idea/IdeaComparator.java:58-61`: quando os dois nomes têm índice entre colchetes, devolve `1` se o primeiro índice é maior e `-1` em qualquer outro caso, inclusive índices iguais. `Idea.add` ordena os filhos com esse comparador a cada inserção (`representation/idea/Idea.java:355-357`, `sort()` em 920-921).
- **Sintoma:** `compare(x[0], y[0]) = -1` e `compare(y[0], x[0]) = -1`; até `compare(x[0], x[0]) = -1`. Com índices repetidos, `Collections.sort` pode lançar `IllegalArgumentException: Comparison method violates its general contract!`, e a ordem entre filhos de mesmo índice depende da ordem de inserção.
- **Reprodução:** `ReproComparator`. Saída: as três comparações acima; `Collections.sort` de 64 Ideas com índices de 0 a 7 falhou em 504 de 2000 listas. Pelo caminho normal (`Idea.add` um filho por vez) não houve falha em 300 tentativas: a lista já está quase ordenada a cada inserção. O risco aparece em `Idea.sort()` sobre uma lista montada com `setL`.
- **Impacto:** nenhum até a F3. Na F5, as Situations nomeadas `situation[i]` têm índices distintos e não são afetadas; nomes com índice repetido (por exemplo `position[0]` em Entities diferentes sob o mesmo pai) devem ser evitados. Na F8, a cadeia de Causal Episodes da F7, montada com `Idea.add`, aparecia fora da ordem cronológica (1, 3, 5, ..., 2, 4); foi corrigida acrescentando os filhos direto na lista, como as Situations do Episode na F5.

### D. [F1, confirmado na F3] `toStringFull` de Ideas diferentes em threads paralelas sai errado

- **Onde:** `representation/idea/Idea.java:63`: a lista usada para detectar laços, `listtoavoidloops`, é um campo estático. `toStringFull(boolean)` chama `reset()` (linha 393), que troca a lista para todo o processo (linhas 364-365), e depois consulta e preenche essa lista (linhas 426-430). `equals`, `equivalent` e `addObject` também chamam `reset()`.
- **Sintoma:** duas threads imprimindo Ideas diferentes se atrapalham: uma vê na lista as entradas da outra e marca como laço (` #`) um nó que não é laço, sem expandir os filhos.
- **Reprodução:** `ReproStatic`. Com uma thread a saída é `- frame: 1 / - entity: / - index: 0 / ...`. Com 4 threads e 80000 chamadas, 13163 saíram erradas, a mais comum `- entity:  #` sem o filho `- index: 0`.
- **Impacto:** a suspeita estava anotada em `NOTAS_API.md`, seção 1.10. Até a F3 só o depurador chama `toStringFull`, numa única thread de análise, e o sensor não usa esse estado; não há efeito. A partir da F4, codelets de percepção ou de episódio que chamem `toStringFull`, `equals` ou `equivalent` em paralelo terão saídas e comparações erradas.

### E. [F4] `toStringFull()` trata irmãos que imprimem igual como laço e esconde os filhos deles

- **Onde:** `representation/idea/Idea.java:426-430`. Para detectar laços, `toStringFull` guarda o texto impresso de cada nó (`toStringPlus`, nome e valor) numa lista e, ao encontrar um filho cujo texto já está na lista, imprime-o com ` #` e não desce nos filhos. A comparação é pelo texto, não pela Idea: dois nós diferentes com o mesmo nome e valor contam como o mesmo. Com `toStringFull(true)` o id entra no texto e a saída fica correta.
- **Sintoma:** numa Idea com várias Entities, cada uma com `position` (valor vazio) e filhos `x` e `y`, só a primeira `position` é expandida; as outras saem como `- position:  #`, sem `x` nem `y`.
- **Reprodução:** `ReproPrint`. Com `toStringFull()`: `e0` mostra `position` com `x` e `y`; `e1` mostra `- position:  #`. Com `toStringFull(true)`: as duas expandidas.
- **Impacto:** na F4 a Idea `entities` tem quatro Entities com `position` e `box`; o teste de legibilidade e o depurador usam `toStringFull(true)`. Vale para qualquer estrutura com irmãos de mesmo nome (Situations de um Episode na F5).

### F. [F4] Ids de `Idea` se repetem quando Ideas são criadas em threads paralelas

- **Onde:** `representation/idea/Idea.java:88-90`: `genId()` faz `lastId++` num campo estático, sem sincronização; todo construtor chama `genId()` (linha 174).
- **Sintoma:** Ideas criadas ao mesmo tempo por threads diferentes (codelets com `Timer` próprio, por exemplo) recebem o mesmo id.
- **Reprodução:** `ReproIds`. Saída: `800000 Ideas em 4 threads: 248974 ids repetidos`.
- **Impacto:** nenhum até a F4: todas as Ideas nascem na thread do sensor (sensor e percepção em publish/subscribe). A partir da F5, qualquer codelet em laço próprio criando Ideas em paralelo gera ids duplicados, e `toStringFull(true)` e a `IdeaView` passam a confundir nós. Contorno: criar Ideas numa única thread, ou sincronizar a criação no projeto.

### G. [F6] Todo Link (Idea cujo valor é outra Idea) sai com escopo 2, lei

- **Onde:** `representation/idea/Idea.java:43`: `Idea implements Category,Habit`; `Idea.java:224`: `guessScope` devolve 2 para todo valor que seja `Category` ou `Habit`; `getScope()` (linha 642) só chama `guessScope`.
- **Sintoma:** uma Idea tipo 2 (Link) cujo valor é outra Idea, como o `agent` do `Collide`, sai com escopo 2 (lei), embora `isHabit()` diga false. O escopo de lei devia ser de affordances e categorias, não de referências.
- **Reprodução:** `ReproScope`. Saída: `Link: tipo=2 escopo=2 isHabit=false`; `Property: tipo=1 escopo=1`; `Idea instanceof Habit: true, instanceof Category: true`.
- **Impacto:** na F6, o Link para o agente e o Link para a Entity, na aba "Affordances" do `./run affordances`, aparecem como lei. Nada no projeto decide pelo escopo; o teste da F6 confere o escopo 2 dos Habits, mas também cobra `isHabit()`, categoria Action e tipo 17, que distinguem um Habit de um Link. Contorno: não usar `getScope()` para separar affordances de referências.

## Comportamentos que não são bugs, mas pegam

- **`timeStep` é atraso a partir do fim do ciclo, não período.** `Codelet.java:957-958` agenda o próximo ciclo `timeStep` ms depois de terminar o atual; o tempo do `proc()` se soma ao período. O `CameraSensorCodelet` compensa recalculando o `timeStep` a cada ciclo (decisão `[F3]` da cadência).
- **Observadores rodam na thread de quem escreve.** `MemoryObject.setI` chama `notifyCodelet()` de cada observador de forma síncrona (`core/entities/MemoryObject.java:115-129`): o trabalho do observador atrasa quem escreveu. O `./run sensor` contorna com uma fila (decisão `[F3]` do depurador).
- **Rótulo de versão.** `build.gradle` do CST declara `version = '1.6.1'` no commit marcado com a tag `1.6.2`. Registrado em `F0_AMBIENTE.md` e `DECISOES.md`.

## Situação

Os bugs A a D foram registrados durante a F3, E e F durante a F4, e G durante a F6. O Rei mandou seguir para a F4 sem decisão sobre eles; a F4 contorna o que a alcança: o habit de percepção nunca sai da memória (B), nenhum codelet chama `toStringFull`, `equals` ou `equivalent` (D), a impressão usa `toStringFull(true)` (E) e todas as Ideas nascem na thread do sensor (F). As opções continuam: levar ao Gudwin com as reproduções, contornar onde for preciso, ou as duas coisas.
