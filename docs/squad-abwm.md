# Squad ABWM

## Missão

Implementar em Java, sobre a versão mais recente do CST, o exemplo do bilhar do artigo "Pursuing Human-level Machine Understanding" (Camargo, Sakabe, Costa, Colombini, Simões, Gudwin): sair dos frames de um sensor até os Causal Episodes e, depois, usar o modelo para simular e prever (ABWM).

O plano completo, com as fases F0 a F8 e o critério de pronto de cada uma, está em `plano-cst-percepcao.md`. Ele é a fonte da verdade da squad.

## Contexto que todo agente precisa ter

- **O artigo** (PDF no projeto). As partes que importam:
  - seções 5.2 e 5.3 (sensor → Characteristic → Entity);
  - seção 6 (a classe Idea, Category, Habit);
  - seção 6.3 (ABWM, Figuras 26 a 32).
- **O repositório `CST-Group/cst`**, pacote `br.unicamp.cst.representation.idea`.
- **Divergência conhecida no artigo:** a lista de episódios da seção 6.3 contradiz a descrição detalhada. A squad segue a descrição detalhada (Stick → A → B → borda).

## Papéis

**Implementador**
- Pega uma fase por vez, na ordem do plano.
- Escreve código e testes só daquela fase.
- Ao terminar, entrega um resumo curto: o que fez, o que decidiu, e o que não sabe.

**Revisor**
- Confere a entrega contra três coisas: o critério de pronto da fase, as regras abaixo e o artigo (nomes, estrutura e figura correspondente).
- Aponta o que diverge, com arquivo e linha. Não reescreve o código.

## Regras (valem para todos os papéis)

1. **Uma fase por commit.** Nada de adiantar a fase seguinte.
2. **Não alterar o núcleo do CST** (`br.unicamp.cst.*`). Se achar um bug nele, registrar em `BUGS_CST.md` e parar.
3. **Código novo em projeto separado**, dependendo do CST via `publishToMavenLocal`.
4. **Usar o que existe:** `Idea`, `Habit`, `Category`, `HabitExecutionerCodelet`. Nenhuma interface, fábrica ou camada nova sem necessidade comprovada.
5. **Verdade de campo isolada:** o estado real do mundo só aparece nos testes, nunca na percepção ou na interpretação.
6. **Nomes do artigo:** Entity, Situation, Observational Episode, Causal Episode, Intervention, Agent, Patient, Triggering Situation, Terminal Situation.
7. **Toda decisão que o artigo não cobre vai para `DECISOES.md`**: uma linha com a decisão e o motivo.
8. **Não inventar.** Se o artigo ou o código do CST não responde algo, escrever "não sei" e perguntar, em vez de supor.

## Gates

- **Gate 1 (Revisor):** a fase cumpre o critério de pronto, os testes passam e nenhuma regra foi quebrada.
- **Gate 0 (Rei):** aprova a fase antes de a squad começar a seguinte.

## Objetivos, em ordem

- [ ] F0: ambiente (build do CST, commit registrado)
- [ ] F1: reconhecimento da API, sem código
- [ ] F2: mundo do bilhar
- [ ] F3: sensor → Characteristics
- [ ] F4: Characteristics → Entities
- [ ] F5: Observational Episode
- [ ] F6: affordances `Move` e `Collide` como Habits
- [ ] F7: do observado ao causal (os cinco Causal Episodes)
- [ ] F8: simular e prever

## Fora do escopo da squad

- Definição formal do ABWM.
- Aprender a percepção e as affordances em vez de escrevê-las.
- Versão em Elixir.
