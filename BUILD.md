# Compilar e testar a Beta 1

Este projeto foi escrito e revisto estaticamente, mas **nunca foi
compilado**, porque o ambiente onde foi gerado não tem acesso à internet
necessário (Gradle, repositório Maven do Google/Android). Segue aqui como
compilar e testar do teu lado.

## Opção recomendada: Android Studio

1. Instala o **Android Studio** (versão Ladybug/2024.2 ou mais recente,
   para suportar AGP 8.7.2 e compileSdk 36).
2. `File > Open` e seleciona a pasta `JellyfinMusic/`.
3. O `gradlew`/`gradlew.bat`/`gradle-wrapper.jar` já vêm incluídos e
   verificados (ver nota abaixo) — o Android Studio deteta-os automaticamente
   e propõe sincronizar (`Sync Now`). Aceita.
4. Isto vai descarregar o Compose BOM, Media3, Retrofit, etc. — todas as
   dependências já estão listadas em `app/build.gradle.kts`.
5. `Build > Make Project` para compilar sem instalar.
6. Liga um dispositivo/emulador com **Android 14 (API 34) ou superior** e
   corre normalmente (▶ Run).

## Alternativa: linha de comandos

Com o Android SDK e uma JDK 17+ instalados e as variáveis `ANDROID_HOME`/
`ANDROID_SDK_ROOT` definidas:

```bash
cd JellyfinMusic
./gradlew assembleDebug
```

O `.apk` de debug fica em `app/build/outputs/apk/debug/app-debug.apk`.

### Nota sobre o gradle-wrapper.jar incluído

O `gradle-wrapper.jar` deste projeto foi obtido diretamente do repositório
oficial `gradle/gradle` no GitHub (não é uma cópia de terceiros) e foi
testado neste ambiente: `./gradlew --version` arranca corretamente, localiza
o Java, lê `gradle-wrapper.properties` e tenta descarregar exatamente
`https://services.gradle.org/distributions/gradle-8.9-bin.zip` — só falha
aqui porque este ambiente de desenvolvimento não tem acesso a esse domínio.
No teu computador, com internet normal, este passo deve simplesmente
funcionar.

## O que testar nesta beta

- **Login**: só deve aceitar `https://`; testar com URL inválido, sem
  `https://`, e com credenciais erradas (deve mostrar mensagem, não crashar).
- **Multi-servidor**: em Definições, adicionar um segundo servidor e trocar
  entre eles sem re-inserir a palavra-passe.
- **Reprodução em fundo**: iniciar uma faixa, sair da app (Home), confirmar
  que continua a tocar e que a notificação/controlos aparecem.
- **Favoritos**: marcar um álbum/faixa como favorito, confirmar que aparece
  em "As tuas listas" no Início, e que fechar e reabrir a app mantém o
  estado (porque está guardado no servidor).
- **Qualidade**: mudar entre os 4 níveis em Definições e confirmar (nos logs
  do servidor Jellyfin) que o `MaxStreamingBitrate` pedido muda.
- **Tablet Android 14**: correr num emulador de tablet API 34 para validar
  que o layout não fica cortado (ainda não foi otimizado para ecrãs grandes
  para além do necessário para correr).

## Erros de compilação esperáveis a corrigir

Fiz uma revisão manual (sem compilador real) e não encontrei
inconsistências entre assinaturas de funções nem chavetas/parênteses por
fechar, mas isto **não substitui um `assembleDebug` real**. Se o Gradle
apontar algo, cola-me o erro exato que eu corrijo.
