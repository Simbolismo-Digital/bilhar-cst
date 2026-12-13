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

- Mesa 2D vista de cima, em grade de pixels, com quatro elementos: taco, bola A (vermelha), bola B (branca) e borda da mesa.
- Física mínima e determinística: o taco avança e para ao tocar A; A recebe velocidade e rola; ao tocar B, A para e B recebe a velocidade; B rola até a borda e para.
- O jogador humano fica fora da imagem. O primeiro movimento do taco é um impulso externo (decisão registrada em `DECISOES.md`).
- Cada passo produz um frame (`int[][]`). O estado real fica à parte, como verdade de campo.

**Pronto quando:** um teste gera a sequência inteira e confere, pela verdade de campo, os cinco eventos da descrição detalhada, na ordem.

## F3: Sensor → Characteristics

- Um codelet "sensor" publica, a cada passo, uma `Idea` com o frame como valor (a matriz é o ícone, como diz o artigo) e o tempo `t`.

**Pronto quando:** a memória sensorial tem uma Idea por passo, com valor e tempo corretos.

## F4: Characteristics → Entities

- Um `Habit` de percepção, executado por `HabitExecutionerCodelet`:
  - separa os pixels que não são fundo em componentes conectados;
  - cria uma Entity por componente, com as Characteristics posição (centroide), cor e tamanho;
  - mantém a identidade entre frames pelo vizinho mais próximo e pela cor, para que A continue sendo A mesmo depois de encostar em B.

**Pronto quando:** em todos os frames aparecem exatamente quatro Entities (taco, A, B, borda), com identidade estável e erro de posição de no máximo 0,5 célula.

**Para ficar claro:** nesta versão a regra de percepção é escrita à mão. É a linha de base; trocá-la por algo aprendido fica para depois.

## F5: Observational Episode (Figuras 27 e 28)

- Agregar as Situations num Observational Episode: situação inicial, situações intermediárias e situação final.
- Derivar a velocidade de cada Entity pela diferença de posição entre situações.

**Pronto quando:** o Episode cobre a sequência inteira, as quatro Entities estão referenciadas em todas as situações e a estrutura impressa por `toStringFull` (ou pelo Idea Editor, se a F1 confirmar que funciona) é legível.

## F6: Affordances como Habits

- Implementar `Move` (muda a posição conforme a velocidade, enquanto ela for maior que zero) e `Collide` (transfere a velocidade do agente para o paciente e zera a do agente), como Habits que pertencem à Entity paciente, como define o artigo.

**Pronto quando:** aplicar os Habits a partir da situação inicial reproduz, passo a passo, os mesmos estados da verdade de campo da F2.

## F7: Do observado ao causal (Figuras 29 a 31)

- Um `Habit` que lê o Observational Episode e o reescreve como cadeia de Causal Episodes, cada um com agente, intervenção, affordance, paciente, situação de disparo e situação terminal.
- Recorte: um novo Causal Episode começa quando a velocidade de uma Entity muda (início ou fim de movimento, ou contato entre duas Entities).

**Pronto quando:** a partir só dos frames, sem roteiro, o sistema produz os cinco Causal Episodes da descrição detalhada, com agente e paciente corretos:

1. impulso externo executa `Move` do taco;
2. o taco executa `Collide` de A;
3. A executa o próprio `Move` (autointervenção);
4. A executa `Collide` de B;
5. B executa o próprio `Move` até a borda.

## F8: Rumo ao ABWM: simular e prever

- Dada só a situação inicial, mais as Entities e affordances descobertas, rodar o modelo para frente e prever a sequência de Causal Episodes e a situação final.
- Testar uma intervenção diferente (impulso mais fraco ou mais forte, ou B em outra posição) e comparar a previsão com o que o mundo da F2 realmente produz.

**Pronto quando:** existe um relatório com o erro de previsão nos dois casos.

---

## Fora deste plano (próximas rodadas)

- Definição formal do ABWM (o artigo deixa para uma publicação futura).
- Aprender a regra de percepção e as affordances em vez de escrevê-las (caminho do Drescher e do MDL).
- Versão em Elixir e comparação com esta.
