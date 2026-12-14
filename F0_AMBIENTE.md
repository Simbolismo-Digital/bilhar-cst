# F0: Ambiente

Registro da fase F0 do plano (`docs/plano-cst-percepcao.md`): clone do CST na versão mais recente, build, publicação no Maven local e versões usadas.

## CST

| Item | Valor |
|---|---|
| Repositório | https://github.com/CST-Group/cst |
| Branch | `master` (default) |
| Commit | `d1b727fa3b1830bd85add417956fcd091f53ebdd` |
| Data do commit | 2026-01-29 16:48:22 -0300 |
| Mensagem | Merge pull request #79 from CST-Group/rgudwin-patch-1 |
| Tag nesse commit | `1.6.2` |
| `version` no `build.gradle` do CST | `1.6.1` (não acompanha a tag) |
| Artefato publicado em mavenLocal | `com.github.CST-Group:cst:1.6.1` |
| `sourceCompatibility` / `targetCompatibility` | Java 1.8 |

Localização do clone neste ambiente: `/workspace/tools/cst` (fora do repositório, ver `DECISOES.md`).

## Ferramentas

| Ferramenta | Versão | Origem |
|---|---|---|
| JDK | Temurin 17.0.21.1+2 (OpenJDK 17.0.21.1, 2026-11-17) | `/workspace/tools/jdk/jdk-17.0.21.1+2` |
| Gradle (wrapper do CST) | 8.14.3 | `gradle/wrapper/gradle-wrapper.properties` do CST |
| Gradle (wrapper do `bilhar-cst`) | 8.14.3 | copiado do CST |
| JUnit (testes do CST) | Jupiter 5.10.1 | `build.gradle` do CST |
| JUnit (testes do `bilhar-cst`) | Jupiter 5.10.1 | `bilhar-cst/build.gradle` |

## Resultado do build do CST

Comando: `./gradlew --no-daemon build` no clone. Log completo em `/workspace/tools/cst-build.log`.

| Métrica | Valor |
|---|---|
| Resultado | BUILD SUCCESSFUL (2m 16s) |
| Testes executados | 276 |
| Falhas | 0 |
| Pulados | 6 |

Nenhum teste falhou. Os seis pulados estão todos em `br.unicamp.cst.memorystorage.MemoryStorageTest`: `msTest`, `nodeEnterTest`, `redisArgsTest`, `testMindName`, `transferMemoryTest`, `unsubscribeTest`. A classe tenta conectar em `redis://localhost` no `@BeforeAll` e chama `assumeTrue(false)` quando a conexão falha (`MemoryStorageTest.java:45-50`); não há Redis neste ambiente. `ExternalTest` na mesma pasta não é teste JUnit, é um `main` para execução manual contra outro nó CST.

O compilador emite avisos de API deprecated e operações unchecked, sem erro.

## Publicação no Maven local

Comando: `./gradlew --no-daemon publishToMavenLocal` no clone. Artefatos gerados:

```
/workspace/tools/m2/repository/com/github/CST-Group/cst/1.6.1/cst-1.6.1.jar
/workspace/tools/m2/repository/com/github/CST-Group/cst/1.6.1/cst-1.6.1.pom
/workspace/tools/m2/repository/com/github/CST-Group/cst/1.6.1/cst-1.6.1.module
```

Pegadinha encontrada: o uid do container não tem entrada em `/etc/passwd`, e a JVM resolve `user.home` como `?`. Na primeira tentativa o Gradle publicou em `$GRADLE_USER_HOME/daemon/8.14.3/?/.m2/`. A correção foi fixar o repositório local em `/workspace/tools/gradle-home/gradle.properties`:

```
systemProp.maven.repo.local=/workspace/tools/m2/repository
```

Isso vale tanto para `publishToMavenLocal` (CST) quanto para `mavenLocal()` (projeto novo).

## Projeto novo: `bilhar-cst/`

Esqueleto Gradle que depende do CST via `mavenLocal()`. Contém um único teste de fumaça, `AmbienteTest`, que instancia `br.unicamp.cst.representation.idea.Idea` e lê nome e valor. Não há código de domínio nesta fase.

```
cd bilhar-cst && ./gradlew --no-daemon test
AmbienteTest > cstResolveEIdeaFunciona() PASSED
BUILD SUCCESSFUL
```

## Como reproduzir

```
source /workspace/tools/env.sh          # JAVA_HOME, PATH, GRADLE_USER_HOME
cd /workspace/tools/cst
git checkout d1b727fa3b1830bd85add417956fcd091f53ebdd
./gradlew --no-daemon build
./gradlew --no-daemon publishToMavenLocal
cd /work/bilhar-cst && ./gradlew --no-daemon test
```

## Pendências levantadas no Gate 0, já resolvidas

- Versão a consumir: o Rei decidiu manter o artefato `1.6.1`, que é o que o `build.gradle` do CST publica nesse commit; a tag `1.6.2` aponta para o mesmo hash. Nada a confirmar.
- O worktree em `/work` aponta para um `gitdir` do host que não está montado no container, então `git` não funciona aqui. Os commits são feitos pelo host, com a mensagem proposta no relatório de cada fase.
