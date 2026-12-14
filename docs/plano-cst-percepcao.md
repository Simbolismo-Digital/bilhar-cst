# Plano de ação: o caso do bilhar no CST, rumo ao ABWM

## Objetivo

Implementar, sobre a versão mais recente do CST, o exemplo do bilhar do artigo "Pursuing Human-level Machine Understanding" (seções 6.3, Figuras 26 a 31), saindo dos frames de um "sensor" até os Causal Episodes. Depois disso, chegar ao ABWM: usar o modelo para simular e prever.

Combinado com o Gudwin: começar pelo exemplo do bilhar sobre as últimas atualizações do CST e, na sequência, tentar chegar ao ABWM.

## Regras para todas as tasks

- **Não alterar o núcleo do CST** (`br.unicamp.cst.*`). Se achar um bug nele, registrar e parar; não corrigir.
- **Código novo fora do CST**, num projeto separado que depende dele via `publishToMavenLocal`.
- **Usar o que já existe:** `Idea`, `Habit`, `Category` e `HabitExecutionerCodelet`. Nenhuma abstração nova além do necessário.
- **Cada fase é um commit**, com testes próprios, e passa pelo gate 0 (aprovação do Rei) antes da seguinte.
- **A verdade de campo fica separada da percepção:** o estado real do mundo (posições, velocidades, quem bateu em quem) é usado só nos testes, nunca no código de percepção ou de interpretação.
- **Nomes e estruturas seguem o artigo** (Entity, Situation, Observational Episode, Causal Episode, Intervention, Agent, Patient, Triggering/Terminal Situation). Quando o artigo não define algo, registrar a decisão tomada em `DECISOES.md`.

## Divergência no artigo (levar ao Gudwin)

A lista dos seis episódios na seção 6.3 diz que "a bola branca atinge a vermelha" e que "a vermelha vai até a borda". A descrição detalhada logo depois diz o contrário: Ball A (vermelha) atinge Ball B (branca), e B vai até a borda. Além disso, a descrição detalhada cobre só cinco episódios. **Este plano segue a descrição detalhada** (Stick → A → B → borda) e registra a dúvida sobre o sexto episódio.

---

## F0: Ambiente

- Clonar `CST-Group/cst` na versão mais recente e registrar o hash do commit usado.
- Rodar `./gradlew build` e `./gradlew publishToMavenLocal`.
- Registrar as versões de JDK e Gradle.

**Pronto quando:** o build e os testes passam, ou existe uma lista exata dos que falham, sem corrigi-los.

## F1: Reconhecimento (sem código)

- Ler `representation/idea/` (`Idea`, `Category`, `Habit`, `EntityCategory`, `HabitExecutionerCodelet`) e os testes correspondentes.
- Escrever `NOTAS_API.md` com o que será usado de fato (construtores, `add`, `get`, escopo, tipo, `toStringFull`), citando arquivo e linha.
- Responder: como um codelet lê e escreve memórias no CST? Existe exemplo pronto? O Idea Editor está disponível e funciona com a versão atual?

**Pronto quando:** as notas existem e cada afirmação tem referência no código.

## F2: Mundo do bilhar

Revisado pelo Rei em 2026-12-14: em vez de uma mesa 2D em grade de pixels, um simulador de bilhar real com imagem 3D e câmera.

- Simulador pooltool (física de bilhar realista) numa mesa de carambola, com quatro elementos: taco, bola A (vermelha), bola B (branca) e borda da mesa. Renderização 3D pelo Panda3D e uma câmera fixa acima da mesa.
- A tacada: o taco avança e bate em A; A rola e bate em B, parando (tacada "stun"); B rola até a tabela, volta e para. A física é a do simulador, não uma regra escrita à mão.
- O jogador humano fica fora da imagem. O movimento do taco antes do impacto é um impulso externo (decisão registrada em `DECISOES.md`).
- Cada frame da câmera é uma imagem RGB, entregue ao lado Java como `int[][]`. O estado real (posições, velocidades, eventos do simulador, projeção em pixels) fica à parte, como verdade de campo, num JSON que só os testes leem.
- A gravação padrão é versionada; `./run gravar` a regenera e `./run bilhar` abre o visualizador 3D.

**Pronto quando:** um teste percorre a gravação inteira e confere, pela verdade de campo, os cinco eventos da descrição detalhada, na ordem.

## F3: Sensor → Characteristics

- Um codelet "sensor" lê a gravação da câmera (`Recording`) e publica, a cada frame, uma `Idea` com a imagem RGB como valor (a matriz é o ícone, como diz o artigo) e o instante `t` do frame.

**Pronto quando:** a memória sensorial tem uma Idea por frame, com imagem e instante iguais aos da gravação.

## F4: Characteristics → Entities

- Um `Habit` de percepção, executado por `HabitExecutionerCodelet`:
  - classifica os pixels da imagem por cor (pano azul, bola vermelha, bola branca, madeira clara do taco, madeira escura das tabelas) e separa os que não são pano em componentes conectados;
  - cria uma Entity por componente, com as Characteristics posição (centroide em pixels), cor e tamanho;
  - mantém a identidade entre frames pelo vizinho mais próximo e pela cor, para que A continue sendo A mesmo depois de encostar em B. O taco só existe nos frames antes do impacto.

**Pronto quando:** em todos os frames aparecem exatamente as Entities visíveis (A, B, borda, e o taco enquanto está na imagem), com identidade estável e erro de posição de no máximo 1 pixel em relação à projeção registrada na verdade de campo.

**Para ficar claro:** nesta versão a regra de percepção é escrita à mão. É a linha de base; trocá-la por algo aprendido fica para depois.

## F5: Observational Episode (Figuras 27 e 28)

- Agregar as Situations num Observational Episode: situação inicial, situações intermediárias e situação final.
- Derivar a velocidade de cada Entity pela diferença de posição entre situações.

**Pronto quando:** o Episode cobre a gravação inteira, A, B e a borda estão referenciadas em todas as situações e o taco nas situações anteriores ao impacto, e a estrutura impressa por `toStringFull` (ou pelo Idea Editor, se a F1 confirmar que funciona) é legível.

## F6: Affordances como Habits

- Implementar `Move` (muda a posição conforme a velocidade, enquanto ela for maior que zero; a física do simulador tem atrito, então a velocidade cai ao longo do movimento) e `Collide` (transfere a velocidade do agente para o paciente e zera a do agente, que é o que a tacada "stun" da gravação faz; revisto no Adicional: o agente fica com a componente de lado e com o giro), como Habits que pertencem à Entity paciente, como define o artigo.
- Os parâmetros dos Habits (desaceleração, o que acontece na tabela) são estimados da própria gravação, não copiados do simulador.

**Pronto quando:** aplicar os Habits a partir da situação inicial reproduz, frame a frame, as posições da verdade de campo da F2 dentro de uma tolerância registrada em `DECISOES.md`, e os instantes dos contatos com erro de no máximo dois frames.

## F7: Do observado ao causal (Figuras 29 a 31)

- Um `Habit` que lê o Observational Episode e o reescreve como cadeia de Causal Episodes, cada um com agente, intervenção, affordance, paciente, situação de disparo e situação terminal.
- Recorte: um novo Causal Episode começa quando a velocidade de uma Entity muda (início ou fim de movimento, ou contato entre duas Entities).

**Pronto quando:** a partir só dos frames, sem roteiro, o sistema produz os cinco Causal Episodes da descrição detalhada, com agente e paciente corretos:

1. impulso externo executa `Move` do taco;
2. o taco executa `Collide` de A;
3. A executa o próprio `Move` (autointervenção);
4. A executa `Collide` de B;
5. B executa o próprio `Move` até a borda.

A gravação continua depois da borda: B volta e para. Esse trecho é o sexto episódio da Figura 29 e pode aparecer como um Causal Episode a mais, depois dos cinco; registrar como ele foi tratado em `DECISOES.md`.

## F8: Rumo ao ABWM: simular e prever

- Dada só a situação inicial, mais as Entities e affordances descobertas, rodar o modelo para frente e prever a sequência de Causal Episodes e a situação final.
- Testar uma intervenção diferente (tacada mais fraca ou mais forte, ou B em outra posição: `./run gravar --speed`, `--distance`, `--angle`) e comparar a previsão com o que o simulador realmente produz.

- Revisão do Rei: jogadas aleatórias e um jeito fácil de conferir previsão contra realidade. `./run abwm` roda os episódios: o primeiro é sempre a jogada padrão; cada clique em "novo episódio" sorteia uma jogada, prevê e compara; os episódios se acumulam e qualquer um pode ser selecionado para revisão.

**Pronto quando:** existe um relatório com o erro de previsão nos dois casos.

## Adicional: efeito sorteado e choque com giro

Pedido do Rei depois da F8: a bola A parava de forma brusca depois de bater em B, e queremos algo mais verossímil.

- O "zera a do agente" do `Collide` da F6 veio deste plano e da tacada "stun" escolhida na F2, não de uma regra geral do artigo: o artigo descreve assim o episódio 4 do exemplo ("setting the velocity of Ball A to 0"), mas define affordance de modo geral ("actions that might be applied to them, causing some change in their other Characteristics").
- As jogadas sorteadas passam a ter efeito vertical sorteado (b entre -0,5 e 0,5).
- A bola ganha giro. O taco dá um giro proporcional ao efeito. No choque entre bolas, a atingida recebe a velocidade na linha dos centros, sem giro, e o agente fica com a componente de lado e com o giro, que o atrito converte em movimento depois (para, segue ou volta).
- O giro que o taco dá por unidade de efeito é aprendido em curso, como os outros parâmetros.

**Pronto quando:** a previsão de uma jogada com efeito para cima tem A seguindo depois de bater em B, a jogada padrão continua prevista como antes, e um relatório compara uma sessão de jogadas sorteadas com a da F8.

---

## Fora deste plano (próximas rodadas)

- Definição formal do ABWM (o artigo deixa para uma publicação futura).
- Aprender a regra de percepção e as affordances em vez de escrevê-las (caminho do Drescher e do MDL).
- Versão em Elixir e comparação com esta.
