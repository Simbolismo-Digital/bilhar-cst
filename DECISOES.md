# Decisões

Uma linha por decisão que o artigo ou o plano não cobrem: o que foi decidido e por quê. Fase entre colchetes.

- [F0] JDK: Temurin 17.0.21.1 (LTS). A imagem do agente não tem Java; o CST declara `sourceCompatibility 1.8` e usa o wrapper do Gradle 8.14.3, que suporta JDK 17 sem ajuste no build do CST.
- [F0] O clone do CST fica fora deste repositório (em `/workspace/tools/cst`), identificado só pelo hash do commit em `F0_AMBIENTE.md`. Motivo: o núcleo do CST não é código nosso e não pode ser alterado; versionar uma cópia convidaria a editá-la.
- [F0] Versão do artefato consumido: `com.github.CST-Group:cst:1.6.1`. O commit mais recente está marcado com a tag `1.6.2` e o README anuncia 1.6.2, mas o `build.gradle` do CST ainda diz `version = '1.6.1'`, e é esse número que `publishToMavenLocal` publica. Registrado para levar ao Gudwin junto com a divergência do artigo.
- [F0] Projeto novo: `bilhar-cst/`, Gradle, pacote raiz `br.unicamp.abwm.bilhar`, JUnit 5. Depende do CST via `mavenLocal()`, como pede o plano.
- [F0] O esqueleto do projeto novo entra na F0 com um único teste de fumaça (resolver o CST e instanciar `Idea`). Não há código de domínio; o esqueleto é parte do ambiente, não da F2.
- [F0] Cache do Gradle e repositório Maven local ficam em `/workspace/tools` (`gradle-home/`, `m2/`), com `env.sh` para exportar as variáveis. Motivo: sobreviver entre tasks sem baixar tudo de novo.
