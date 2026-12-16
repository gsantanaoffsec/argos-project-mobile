# Argos

**Auditor local de permissões Android · Local Android permission auditor**

![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-1565C0) ![Kotlin](https://img.shields.io/badge/Kotlin-2.1.20-1565C0) ![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-1565C0) ![Gradle](https://img.shields.io/badge/Gradle-8.11.1-1565C0) ![JUnit](https://img.shields.io/badge/Tests-JUnit%204-1565C0)

[Português (Brasil)](#pt-br) · [English](#en)

<a name="pt-br"></a>

## Português (Brasil)

[Motivação e objetivo](#pt-motivacao) · [Telas e fluxo](#pt-telas) · [Coleta](#pt-coleta) · [Pontuação](#pt-score) · [Histórico e privacidade](#pt-privacidade) · [Arquitetura](#pt-arquitetura) · [Build e testes](#pt-build) · [Limites e distribuição](#pt-limites)

<a name="pt-motivacao"></a>

### Motivação e objetivo

O Argos surgiu de uma tentativa de golpe: após uma compra legítima, uma pessoa por telefone pediu a instalação de um APK para supostamente liberar a entrega. O arquivo se apresentava como um aplicativo comum, mas a análise do caso mostrou por que vale examinar a origem da instalação junto com os acessos que o app pede ou já tem.

Em uma ligação suspeita, não é razoável esperar que alguém saiba de cabeça onde ficam todas as telas de segurança do Android. O Argos reúne os sinais que o sistema expõe, explica por que cada um merece atenção e abre as Configurações para que a própria pessoa possa revisar os acessos. O app ajuda a **decidir o que verificar primeiro**. Não é antivírus, não analisa o conteúdo de APKs e não declara que um app é malicioso ou seguro.

<a name="pt-telas"></a>

### Telas e fluxo de uso

| Tela | O que mostra |
| --- | --- |
| **Apps** | Prioridade alta ou crítica no topo, seguida de seções recolhíveis para apps instalados e componentes do sistema. Cada cartão mostra nome e risco. Toque para ver pacote, origem, datas e ações. |
| **Detalhes do app** | Pontos por sinal e por combinação, lista de permissões solicitadas com o estado de concessão reportado, acessos especiais e atalhos para revisão nas Configurações. |
| **Ligação** | Aviso para encerrar a chamada e confirmar pelo canal oficial, atalhos de Acessibilidade e administração do dispositivo, comparação de acessos com uma leitura feita ao entrar e apps instalados nas últimas 24 horas. |
| **Ajuda** | Como interpretar os níveis, por que um acesso pode ser legítimo e o que o Argos não consegue confirmar. |

A interface usa Material 3, acompanha o tema do aparelho e combina cor com texto e símbolos para indicar prioridade. Ao voltar das Configurações, o Argos atualiza a leitura. O botão **Atualizar** permite repetir a auditoria manualmente. Se a leitura falhar, os dados anteriores são marcados como desatualizados.

<a name="pt-coleta"></a>

### Como a coleta funciona

| Dado | API ou sinal usado | O que isso permite afirmar |
| --- | --- | --- |
| Inventário e datas | `PackageManager.getInstalledPackages`, `firstInstallTime`, `lastUpdateTime` | O pacote é visível no perfil atual e o Android reporta essas datas. O Argos não inclui a si próprio. |
| Origem | `getInstallSourceInfo()` a partir da API 30; instalador registrado em versões anteriores; `packageSource` a partir da API 33 | Pode haver indicação de arquivo, loja, outro instalador ou origem não informada. Uma loja declarada sem instalador de sistema reconhecido não reduz a prioridade de revisão. A origem não autentica o APK. |
| Permissões | `GET_PERMISSIONS` e `REQUESTED_PERMISSION_GRANTED` | O app solicitou a permissão e o Android reporta se está concedida, não concedida ou sem informação suficiente. Isso não mostra uso nem substitui o estado de um acesso especial. |
| Acessibilidade | `AccessibilityManager.getEnabledAccessibilityServiceList()` | O Android listou um serviço do pacote como habilitado. Isso não significa que ele leu a tela. |
| Administração | `DevicePolicyManager.getActiveAdmins()` | O Android listou um componente administrativo do pacote como ativo no perfil. Isso não prova que uma política foi aplicada. |
| Sobreposição e instalação de fontes desconhecidas | Declarações e leitura de `AppOpsManager` quando disponível | O modo observado pode ser permitido, bloqueado ou inconclusivo. Modo permitido não garante que a operação possa ocorrer: outras regras do Android podem restringi-la. |
| Inicialização | Declaração de `RECEIVE_BOOT_COMPLETED` | O pacote declara a permissão para receber o aviso de boot. O Argos não confirma que um componente executou ao ligar. |
| Nome exibido | Normalização Unicode NFKC e heurística para letras latinas, gregas e cirílicas | Algumas misturas ou semelhanças visuais são sinalizadas. Idiomas legítimos também podem gerar alertas; a regra não cobre todos os homoglifos. |

<a name="pt-score"></a>

### Pontuação e interpretação

O [motor de risco](app/src/main/java/br/com/argos/audit/domain/Audit.kt) soma pontos dos sinais e das combinações. A tela de detalhes mostra de onde vieram os pontos. O resultado é uma prioridade de revisão, não uma probabilidade calibrada de fraude.

| Pontos | Sinais independentes |
| --- | --- |
| **+1** | Origem ausente, outro instalador ou loja apenas declarada; sobreposição ou instalação de apps declarada sem autorização confirmada; permissão de boot declarada; câmera ou microfone concedido; mistura de alfabetos. |
| **+2** | Origem indicada como arquivo; Acessibilidade ou administração ativa; modo permitido para sobreposição ou instalação de apps; semelhança visual entre letras. |

Cada sinal aplicável soma seus pontos. Para câmera e microfone há um único sinal, mesmo quando os dois acessos estão concedidos. Acessibilidade e administração ativas juntas acrescentam **+3**. Origem sem loja corroborada combinada com Acessibilidade acrescenta **+1**; com sobreposição em modo permitido, esse bônus passa a **+4**, sem acumular os dois bônus de origem.

| Nível | Quando se aplica, na ordem de precedência |
| --- | --- |
| **Crítico** | Origem não corroborada + Acessibilidade ativa + sobreposição em modo permitido; ou origem indicada como arquivo + Acessibilidade e administração ativas. |
| **Alto** | Acessibilidade e administração ativas juntas; ou pelo menos 7 pontos com um desses dois acessos ativo. |
| **Médio** | Pelo menos 3 pontos, sem cair em uma regra de nível mais alto. |
| **Baixo** | Menos de 3 pontos, sem combinação prioritária. |

Acessibilidade isolada, por exemplo, soma 2 pontos e permanece em nível baixo: leitores de tela também usam esse recurso. Instalar um app recentemente não soma pontos. A data só determina se ele aparece na lista de 24 horas do modo Ligação.

<a name="pt-privacidade"></a>

### Histórico de permissões e privacidade

1. O Argos registra o estado conhecido das permissões de runtime, da Acessibilidade e da administração do dispositivo dos apps visíveis durante uma leitura em primeiro plano.
2. Na leitura seguinte, compara a mesma instalação do pacote, identificada pelo nome do pacote e pela data de instalação. Só registra uma transição de **não concedida** para **concedida**, ou de **inativo** para **ativo**, quando os dois estados são conhecidos e o intervalo observado cabe em 24 horas.
3. A tela exibe uma janela entre o início da leitura anterior e o fim da atual. Não há evento retroativo na primeira leitura, ao descobrir um app novo ou ao encontrar uma reinstalação. O relógio mostrado não é a hora exata da concessão.
4. A última leitura e as transições ainda relevantes ficam em preferências privadas no aparelho. Sair da tela durante a coleta cancela a leitura e impede gravar o resultado incompleto. Para remover o histórico, limpe os dados do Argos nas Configurações.

O modo Ligação usa uma leitura inicial nova para mostrar ativações de Acessibilidade e administração observadas enquanto a sessão está aberta. Ao voltar das Configurações, ele compara os estados com essa primeira leitura, separadamente do histórico recente. A referência fica em memória e sobrevive à rotação, mas é descartada ao sair do modo ou encerrar o processo do app. Se a primeira leitura ainda não terminou, o Argos não afirma que houve mudança.

O app não pede `INTERNET`, não usa root e não tem conta, telemetria, backend, upload ou serviço de monitoramento em segundo plano. Os dados do histórico ficam fora do backup e da transferência de dispositivo. Os atalhos só abrem componentes de sistema; se uma tela específica não estiver disponível, o Argos usa uma tela de Configurações mais geral ou orienta a abertura manual.

<a name="pt-arquitetura"></a>

### Como o projeto foi feito

O projeto tem um módulo Android (`app`). A coleta depende da plataforma; a pontuação e a comparação de leituras são Kotlin puro e podem ser testadas na JVM. A interface recebe o resultado dessas camadas em vez de consultar permissões diretamente.

| Camada | Arquivos | Responsabilidade |
| --- | --- | --- |
| Dados Android | [`AndroidAudit.kt`](app/src/main/java/br/com/argos/audit/data/AndroidAudit.kt) | Consulta o sistema, classifica as evidências e monta o inventário. |
| Histórico local | [`LocalHistory.kt`](app/src/main/java/br/com/argos/audit/data/LocalHistory.kt) | Lê e grava as observações privadas, sem banco remoto. |
| Domínio | [`Audit.kt`](app/src/main/java/br/com/argos/audit/domain/Audit.kt) e [`GrantHistory.kt`](app/src/main/java/br/com/argos/audit/domain/GrantHistory.kt) | Modelos, sinais, combinações, janela de 24 horas e regras de comparação. |
| Interface | [`MainActivity.kt`](app/src/main/java/br/com/argos/audit/MainActivity.kt) | Jetpack Compose, Material 3, navegação, ciclo de vida da leitura e atalhos. |
| Testes | [`app/src/test`](app/src/test/java/br/com/argos/audit/domain) | Testes JUnit 4 do motor de risco, nomes e histórico. |

**Stack:** Kotlin 2.1.20, Jetpack Compose e Material 3, Android Gradle Plugin 8.9.2, Gradle Wrapper 8.11.1, JDK 17 e JUnit 4. O [arquivo de build](app/build.gradle.kts) define `minSdk = 26` (Android 8.0), `compileSdk = 35` e `targetSdk = 35`. O identificador do app é `br.com.argos.audit`.

<a name="pt-build"></a>

### Build, execução e testes

Instale o Android Studio com **JDK 17** selecionado para o Gradle e o **Android SDK 35**. Se for instalar pelo terminal, instale também Android SDK Platform-Tools. O primeiro build precisa de acesso à rede para baixar o Gradle e as dependências; o aplicativo instalado não precisa.

```bash
git clone https://github.com/gsantanaoffsec/argos-project-mobile.git
cd argos-project-mobile
```

Abra a pasta no Android Studio e execute a configuração `app` em um emulador ou aparelho com API 26 ou superior. Para executar as verificações e gerar o APK pelo terminal, na raiz do projeto:

```powershell
# Windows / PowerShell
.\gradlew.bat testDebugUnitTest assembleDebug lintDebug
```

```bash
# Linux / macOS / Git Bash
bash ./gradlew testDebugUnitTest assembleDebug lintDebug
```

O APK de debug fica em `app/build/outputs/apk/debug/app-debug.apk`. Com um único dispositivo de teste conectado e visível em `adb devices`:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Se o Gradle não encontrar o SDK, abra o SDK Manager no Android Studio e configure o caminho local do SDK; não versione `local.properties`. Para investigar falhas, consulte `app/build/reports/tests/testDebugUnitTest/index.html` e `app/build/reports/lint-results-debug.html`.

A suíte JVM verifica regras de combinação, estados declarados, a janela de 24 horas, nomes parecidos e transições de concessão. Uma rodada de smoke test no emulador Android 15 também verificou inventário, detalhes, leitura de sobreposição, atalhos, tema e a observação de uma mudança de câmera. Isso não substitui testes em aparelhos de fabricantes diferentes.

<a name="pt-limites"></a>

### Limites e distribuição

- O inventário não atravessa perfis de trabalho, usuários ou espaços isolados. A disponibilidade das APIs e os atalhos variam por versão do Android e fabricante.
- A versão atual não faz análise estática, consulta a serviços externos, remoção automática, inferência da função de um app ou monitoramento contínuo.
- Revalidar os fluxos em aparelhos Samsung e Xiaomi é uma próxima etapa. Mesmo quando um acesso aparece habilitado, confirme o contexto antes de removê-lo: leitores de tela e apps corporativos podem depender dele.
- `QUERY_ALL_PACKAGES` é usado porque o inventário não se limita a apps que tenham ícone no launcher ou integrem um conjunto conhecido de serviços. A Google Play restringe essa permissão. O build de debug não implica aprovação para distribuição pela loja.

---

<a name="en"></a>

## English

[Motivation and purpose](#en-motivation) · [Screens and workflow](#en-screens) · [Data collection](#en-collection) · [Scoring](#en-scoring) · [History and privacy](#en-privacy) · [Architecture](#en-architecture) · [Build and tests](#en-build) · [Limits and distribution](#en-limits)

<a name="en-motivation"></a>

### Motivation and purpose

Argos grew out of an attempted phone scam. After a real purchase, a caller asked the recipient to install an APK to supposedly release a delivery. The file looked like an ordinary app. Reviewing the incident showed why installation origin matters alongside the access an app requests or already holds.

During a suspicious call, people should not need to remember where every Android security setting lives. Argos gathers the signals Android exposes, explains why each one is worth reviewing, and opens the relevant Settings screens so that users stay in control. It helps people **decide what to check first**. It is not antivirus software, does not analyze APK contents, and does not declare an app malicious or safe.

<a name="en-screens"></a>

### Screens and workflow

| Screen | What it shows |
| --- | --- |
| **Apps** | High and critical priorities appear first, followed by collapsible sections for installed apps and system components. Each card shows the name and risk level. Tap for package name, source, dates and actions. |
| **App details** | Points from individual signals and combinations, requested permissions and reported grants, special-access states, and shortcuts to review them in Settings. |
| **Suspicious call** | Advice to end the call and verify the request through an official channel, Accessibility and device-admin shortcuts, access changes compared with a fresh entry scan, and apps installed within the past 24 hours. |
| **Help** | How to read the priority levels, why an access can be legitimate, and what Argos cannot confirm. |

The UI uses Material 3, follows the device theme, and combines color with text and symbols to communicate priority. Argos refreshes after returning from Settings; the **Refresh** action runs another audit on demand. A failed refresh marks earlier results as stale. The current app interface is in Brazilian Portuguese.

<a name="en-collection"></a>

### How data collection works

| Data | Android API or signal | What it tells us |
| --- | --- | --- |
| Package inventory and dates | `PackageManager.getInstalledPackages`, `firstInstallTime`, `lastUpdateTime` | The package is visible to Argos in the current profile and Android reports these dates. Argos excludes itself. |
| Installation source | `getInstallSourceInfo()` on API 30 and above, recorded installer on earlier versions, and `packageSource` on API 33 and above | Android may report a file, a store, another installer, or no source. A store claim alone does not lower the review priority unless it is supported by a recognized system installer. Source data does not authenticate an APK. |
| Permissions | `GET_PERMISSIONS` and `REQUESTED_PERMISSION_GRANTED` | The app requested a permission, and Android reports it as granted, not granted, or unavailable. This does not show use and is not a substitute for special-access state. |
| Accessibility | `AccessibilityManager.getEnabledAccessibilityServiceList()` | Android lists a service from the package as enabled. This does not show that it read the screen. |
| Device admin | `DevicePolicyManager.getActiveAdmins()` | Android lists an admin component from the package as active in the profile. This does not show that it enforced a policy. |
| Overlay and installation from unknown sources | Permission declarations and `AppOpsManager` when available | The system may report an allowed or blocked mode, or Argos may be unable to determine it. An allowed mode does not guarantee the action will succeed; other Android restrictions can still apply. |
| Boot | Declaration of `RECEIVE_BOOT_COMPLETED` | The package declares permission to receive the boot broadcast. Argos does not confirm that it ran at startup. |
| Display name | Unicode NFKC normalization and a heuristic for Latin, Greek and Cyrillic characters | Some mixed scripts and lookalikes are flagged. Legitimate names can still match, and the rule does not cover every Unicode confusable. |

<a name="en-scoring"></a>

### Scoring and interpretation

The [risk engine](app/src/main/java/br/com/argos/audit/domain/Audit.kt) adds points for observations and combinations. App details show each contribution. The result is a review priority, not a calibrated probability of fraud.

| Points | Individual signals |
| --- | --- |
| **+1** | Unknown source, another installer or an unverified store claim; declared overlay or app-install access without a confirmed mode; declared boot permission; granted camera or microphone access; mixed scripts. |
| **+2** | File-based installation source; active Accessibility or device admin; allowed overlay or app-install mode; visually confusable characters. |

Each applicable signal contributes its points. Camera and microphone count as one signal even when both are granted. Active Accessibility and device admin together add **+3**. A source without a corroborated store combined with active Accessibility adds **+1**; if the overlay mode is also allowed, that source-combination bonus rises to **+4** instead of stacking both bonuses.

| Level | Rule, in order of precedence |
| --- | --- |
| **Critical** | No corroborated store + active Accessibility + allowed overlay mode; or file-based installation + active Accessibility and device admin. |
| **High** | Active Accessibility and device admin together; or at least 7 points with either active. |
| **Medium** | At least 3 points without a higher-priority rule. |
| **Low** | Fewer than 3 points without a priority combination. |

Accessibility alone, for example, scores 2 points and remains low priority: screen readers legitimately use it. A recent installation adds no points; the date only affects whether the app appears in the 24-hour suspicious-call list.

<a name="en-privacy"></a>

### Permission history and privacy

1. Argos records known runtime-permission, Accessibility, and device-admin states for visible apps during a foreground scan.
2. On the next scan, Argos compares the same installation, using the package name and installation date. It records a **not granted → granted** or **inactive → active** transition only when both states are known and the observation window fits within 24 hours.
3. The UI displays a window from the start of the earlier scan to the end of the later one. The first scan, a newly visible app, or a reinstalled package produces no retroactive event. The timestamps do not represent the exact grant time.
4. Argos keeps the latest reading and relevant observed changes in private preferences on the device. Leaving the app during collection cancels the scan and prevents incomplete results from being saved. Clear Argos app data in Settings to remove the observations.

Suspicious-call mode starts with a fresh scan and uses it to show Accessibility and device-admin activations observed during that session. After returning from Settings, it compares the new states with the first reading, separately from recent history. The baseline stays in memory through rotation and is discarded when the user leaves the mode or the app process stops. Argos reports no session change before the initial reading finishes.

The app does not request `INTERNET` and has no root requirement, accounts, telemetry, backend, uploads, or background monitoring service. Its permission history is excluded from backup and device transfer. Shortcuts open system components only. When a specific screen is unavailable, Argos falls back to a general Settings screen or directs the user to open Settings manually.

<a name="en-architecture"></a>

### How the project was built

The project has one Android module (`app`). Collection depends on the Android platform; scoring and snapshot comparison use plain Kotlin and can be tested on the JVM. The UI consumes those results instead of querying system permissions directly.

| Layer | Files | Responsibility |
| --- | --- | --- |
| Android data | [`AndroidAudit.kt`](app/src/main/java/br/com/argos/audit/data/AndroidAudit.kt) | Reads system APIs, classifies evidence, and builds the package inventory. |
| Local history | [`LocalHistory.kt`](app/src/main/java/br/com/argos/audit/data/LocalHistory.kt) | Reads and writes private observations without a remote database. |
| Domain | [`Audit.kt`](app/src/main/java/br/com/argos/audit/domain/Audit.kt) and [`GrantHistory.kt`](app/src/main/java/br/com/argos/audit/domain/GrantHistory.kt) | Models, scoring, the 24-hour window, and snapshot comparison rules. |
| UI | [`MainActivity.kt`](app/src/main/java/br/com/argos/audit/MainActivity.kt) | Jetpack Compose, Material 3, navigation, foreground scan lifecycle, and Settings shortcuts. |
| Tests | [`app/src/test`](app/src/test/java/br/com/argos/audit/domain) | JUnit 4 tests for scoring, display names, and permission history. |

**Stack:** Kotlin 2.1.20, Jetpack Compose and Material 3, Android Gradle Plugin 8.9.2, Gradle Wrapper 8.11.1, JDK 17, and JUnit 4. The [build file](app/build.gradle.kts) sets `minSdk = 26` (Android 8.0), `compileSdk = 35` and `targetSdk = 35`. The application ID is `br.com.argos.audit`.

<a name="en-build"></a>

### Build, run, and test

Install Android Studio, select **JDK 17** for Gradle, and install **Android SDK 35**. Install Android SDK Platform-Tools if you plan to use `adb`. The first build needs network access to download Gradle and dependencies; the installed app does not.

```bash
git clone https://github.com/gsantanaoffsec/argos-project-mobile.git
cd argos-project-mobile
```

Open the folder in Android Studio and run the `app` configuration on an emulator or device running API 26 or above. To run the checks and build the APK from the project root:

```powershell
# Windows / PowerShell
.\gradlew.bat testDebugUnitTest assembleDebug lintDebug
```

```bash
# Linux / macOS / Git Bash
bash ./gradlew testDebugUnitTest assembleDebug lintDebug
```

The debug APK is `app/build/outputs/apk/debug/app-debug.apk`. With one test device connected and listed by `adb devices`:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

If Gradle cannot find the SDK, use Android Studio's SDK Manager and set the machine's local SDK path. Do not commit `local.properties`. Test and lint reports are available at `app/build/reports/tests/testDebugUnitTest/index.html` and `app/build/reports/lint-results-debug.html`.

The JVM suite covers combination rules, declared versus observed states, the 24-hour boundary, lookalike names, and permission transitions. An Android 15 emulator smoke test also covered the inventory, details, overlay state, Settings shortcuts, theme switching, and an observed camera grant. This does not replace validation on devices from different manufacturers.

<a name="en-limits"></a>

### Limits and distribution

- The inventory does not cross work profiles, other users, or isolated spaces. Available data and Settings screens vary by Android version and device manufacturer.
- The current version does not perform static analysis, query online services, remove apps, infer an app's purpose, or continuously monitor the device.
- Samsung and Xiaomi device checks are still pending. Even when a capability appears enabled, check the context before revoking it: screen readers and workplace apps may depend on it.
- `QUERY_ALL_PACKAGES` is used because the audit is not restricted to launcher apps or a fixed list of integrations. Google Play limits this permission. A working debug APK does not imply store approval.

---

### Referências / References

- Android Developers: [Package visibility](https://developer.android.com/training/package-visibility), [PackageManager](https://developer.android.com/reference/android/content/pm/PackageManager), [InstallSourceInfo](https://developer.android.com/reference/android/content/pm/InstallSourceInfo) and [AppOpsManager](https://developer.android.com/reference/android/app/AppOpsManager).
- Android Developers: [AccessibilityManager](https://developer.android.com/reference/android/view/accessibility/AccessibilityManager), [DevicePolicyManager](https://developer.android.com/reference/android/app/admin/DevicePolicyManager) and [Jetpack Compose](https://developer.android.com/compose).
- Google Play: [Use of the broad package visibility permission](https://support.google.com/googleplay/android-developer/answer/10158779).
