# F0: Ambiente. Entrega para o Gate 0

## Resultado

A fase F0 está pronta pelo critério do plano: o CST mais recente compila, os testes passam (nenhum falha) e o CST está publicado no Maven local. Um projeto Gradle separado, `bilhar-cst/`, resolve o CST a partir do Maven local e passa num teste de fumaça com `Idea`.

| Item | Valor |
|---|---|
| CST, commit | `d1b727fa3b1830bd85add417956fcd091f53ebdd` (master, 2026-01-29, tag `1.6.2`) |
| Artefato publicado | `com.github.CST-Group:cst:1.6.1` |
| JDK | Temurin 17.0.21.1+2 |
| Gradle | 8.14.3 (wrapper do CST) |
| Testes do CST | 276 executados, 0 falhas, 6 pulados |
| Teste do projeto novo | 1 executado, 1 passou |

Os seis testes pulados estão todos em `MemoryStorageTest` e exigem um Redis em `localhost`, que não existe no ambiente. A própria classe se desabilita com `assumeTrue(false)` quando a conexão falha.

## O que foi entregue no repositório

- `README.md`: visão geral, documentos e estado das fases.
- `F0_AMBIENTE.md`: commit, versões, resultado do build, como reproduzir.
- `DECISOES.md`: seis decisões da F0 (JDK, local do clone, versão do artefato, nome do projeto, esqueleto na F0, caches persistentes).
- `BUGS_CST.md`: criado vazio, com o formato de registro.
- `docs/`: cópia do plano, do documento da squad e do artigo em PDF.
- `bilhar-cst/`: projeto Gradle com wrapper, `build.gradle` apontando para `mavenLocal()` e o teste de fumaça `AmbienteTest`.

Nada foi alterado no núcleo do CST.

## Dois pontos para decisão

1. **Versão do CST a consumir.** O commit mais recente tem a tag `1.6.2` e o README do CST anuncia 1.6.2, mas o `build.gradle` do CST ainda declara `version = '1.6.1'`. É esse 1.6.1 que `publishToMavenLocal` gera, e é o que o `bilhar-cst` consome. Cabe confirmar com o Gudwin se esse é o estado esperado da release.

2. **Commit da F0.** O worktree em `/work` aponta para um `gitdir` do host que não está montado no container, e qualquer comando `git` falha com "not a git repository". Os arquivos estão prontos no worktree, mas o commit "F0: ambiente" precisa ser feito do lado do host.

## Pegadinha do ambiente, já resolvida

O uid do container não tem entrada em `/etc/passwd`, e a JVM resolve `user.home` como `?`. Na primeira publicação o Gradle gravou os artefatos em `gradle-home/daemon/8.14.3/?/.m2/`. A solução foi fixar `systemProp.maven.repo.local=/workspace/tools/m2/repository` no `gradle.properties` do `GRADLE_USER_HOME`. Está documentado em `F0_AMBIENTE.md` e no `manifest.md` de `/workspace/tools`.

## Próximo passo

F1 (reconhecimento da API, sem código): ler `Idea`, `Category`, `Habit`, `EntityCategory` e `HabitExecutionerCodelet` e escrever `NOTAS_API.md` com referência a arquivo e linha. Aguarda a aprovação desta fase no Gate 0.
