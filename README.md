# ABWM: o caso do bilhar no CST

Implementação em Java, sobre o CST (Cognitive Systems Toolkit), do exemplo do bilhar da seção 6.3 do artigo "Pursuing Human-level Machine Understanding" (Camargo, Sakabe, Costa, Colombini, Simões, Gudwin): dos frames de um sensor até os Causal Episodes e, depois, simulação e previsão com o Agent Based World Model (ABWM).

## Documentos

| Arquivo | Conteúdo |
|---|---|
| `docs/plano-cst-percepcao.md` | Plano de ação, fases F0 a F8 e critério de pronto de cada uma. Fonte da verdade. |
| `docs/squad-abwm.md` | Papéis, regras e gates da squad. |
| `docs/artigo-pursuing-human-level-machine-understanding.pdf` | O artigo. Seções 5.2, 5.3, 6 e 6.3 (Figuras 26 a 32). |
| `docs/reports/` | Relatório de entrega de cada fase para o Gate 0 (`F0-relatorio.md`, `F1-relatorio.md`, ...). |
| `F0_AMBIENTE.md` | Registro da F0: commit do CST, versões, resultado do build. |
| `NOTAS_API.md` | F1: a API do CST que será usada (Idea, Category, Habit, EntityCategory, HabitExecutionerCodelet, codelets e memórias), com arquivo e linha. |
| `DECISOES.md` | Decisões que o artigo e o plano não cobrem. |
| `BUGS_CST.md` | Bugs encontrados no núcleo do CST (não corrigidos, por regra). |

## Código

| Pasta | Conteúdo |
|---|---|
| `bilhar-cst/` | Projeto Gradle separado do CST. Depende de `com.github.CST-Group:cst` via `mavenLocal()`. |

## Ambiente

```
source /workspace/tools/env.sh
cd bilhar-cst && ./gradlew --no-daemon test
```

Detalhes de versões e de como publicar o CST no Maven local em `F0_AMBIENTE.md`.

## Fases

- [x] F0: ambiente (aprovada no Gate 0)
- [x] F1: reconhecimento da API, sem código (aguarda Gate 0)
- [ ] F2: mundo do bilhar
- [ ] F3: sensor → Characteristics
- [ ] F4: Characteristics → Entities
- [ ] F5: Observational Episode
- [ ] F6: affordances Move e Collide como Habits
- [ ] F7: do observado ao causal
- [ ] F8: simular e prever
