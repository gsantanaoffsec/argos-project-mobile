package br.com.argos.audit

import android.content.Intent
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.repeatOnLifecycle
import br.com.argos.audit.data.AndroidAudit
import br.com.argos.audit.data.LocalHistory
import br.com.argos.audit.data.snapshotKey
import br.com.argos.audit.domain.*
import br.com.argos.audit.domain.State
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var refresh by mutableIntStateOf(0)
    private val scanLock = Mutex()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val audit = AndroidAudit(this)
        val history = LocalHistory(applicationContext)
        val callReview = ViewModelProvider(this)[CallReviewViewModel::class.java]
        setContent {
            ArgosTheme {
                Argos(lifecycle, callReview, refresh, { refresh++ }) {
                    val (apps, update) = withContext(Dispatchers.IO) {
                        scanLock.withLock {
                            val started = System.currentTimeMillis()
                            val apps = audit.scan { ensureActive() }
                            ensureActive()
                            apps to history.prepare(apps, started, System.currentTimeMillis())
                        }
                    }
                    if (lifecycle.currentState != Lifecycle.State.RESUMED) throw CancellationException()
                    history.save(update)
                    Scan(apps, update.changes, update.snapshot)
                }
            }
        }
    }

}

private data class Scan(val apps: List<AuditedApp>, val grants: List<GrantChange>, val snapshot: GrantSnapshot)
private enum class Screen(val title: String, val symbol: Int) {
    APPS("Apps", R.drawable.ic_grid), CALL("Ligação", R.drawable.ic_phone), HELP("Ajuda", R.drawable.ic_help)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Argos(
    lifecycle: Lifecycle,
    callReview: CallReviewViewModel,
    refresh: Int,
    refreshNow: () -> Unit,
    scan: suspend () -> Scan,
) {
    val context = LocalContext.current
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    var page by rememberSaveable { mutableStateOf(Screen.APPS) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Scan?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val open: (List<Intent>) -> Unit = { intents ->
        if (intents.none { openSystemSettings(context, it) }) {
            scope.launch { snackbar.showSnackbar("Atalho indisponível. Abra as Configurações do aparelho.") }
        }
    }
    val session = callReview.session
    val navigate: (Screen) -> Unit = { destination ->
        if (destination == Screen.CALL) callReview.start() else callReview.stop()
        page = destination
    }
    LaunchedEffect(Unit) {
        if (page == Screen.CALL) callReview.start()
    }
    LaunchedEffect(lifecycle, refresh, session?.id) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            loading = true
            failed = false
            try {
                val reading = scan()
                result = reading
                callReview.accept(session?.id, reading.snapshot)
                if (selected != null && reading.apps.none { it.id == selected }) selected = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            } finally {
                loading = false
            }
        }
    }
    BackHandler(enabled = selected != null || page != Screen.APPS) {
        if (selected != null) selected = null else navigate(Screen.APPS)
    }
    val data = result
    val app = data?.apps?.find { it.id == selected }
    Scaffold(
        snackbarHost = { if (app == null) SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        AuditLogo(active = lifecycleState == Lifecycle.State.RESUMED)
                        Text("Argos", style = MaterialTheme.typography.titleLarge)
                    }
                },
                actions = {
                    TextButton(onClick = refreshNow, enabled = !loading) {
                        Icon(painterResource(R.drawable.ic_refresh), null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Atualizar")
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                Screen.entries.forEach { screen ->
                    NavigationBarItem(selected = page == screen, onClick = { navigate(screen) },
                        icon = { Icon(painterResource(screen.symbol), null) }, label = { Text(screen.title) })
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            else HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
            if (failed) Text(if (data == null) "Não foi possível ler os apps. Toque em Atualizar para tentar novamente."
                else "Dados desatualizados. Toque em Atualizar para tentar novamente.",
                Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
            when {
                page == Screen.HELP -> Help()
                page == Screen.CALL -> CallMode(data, session?.review, failed, { selected = it }, open)
                data != null -> Dashboard(data, { selected = it })
                loading -> Text("Lendo os apps deste perfil…", Modifier.padding(20.dp))
            }
        }
    }
    if (app != null) {
        ModalBottomSheet(onDismissRequest = { selected = null }, containerColor = MaterialTheme.colorScheme.surface,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Heading("Detalhes do app")
                TextButton(onClick = { selected = null }) { Text("Voltar") }
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (failed) Text("Dados desatualizados. Volte e toque em Atualizar.", Modifier.padding(16.dp))
            SnackbarHost(snackbar)
            Detail(app, open)
        }
    }
}

@Suppress("DEPRECATION")
private fun openSystemSettings(context: Context, intent: Intent): Boolean = runCatching {
    val target = context.packageManager.resolveActivity(intent,
        PackageManager.MATCH_DEFAULT_ONLY or PackageManager.MATCH_SYSTEM_ONLY)?.activityInfo
        ?: return false
    if (!target.exported || target.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM == 0) return false
    context.startActivity(Intent(intent).setClassName(target.packageName, target.name))
}.isSuccess

@Composable
private fun Dashboard(scan: Scan, select: (String) -> Unit) {
    val (priority, others) = remember(scan) { scan.apps.partition { it.risk.level >= Level.HIGH } }
    val (system, installed) = remember(others) { others.partition { it.isSystem } }
    var showInstalled by rememberSaveable { mutableStateOf(true) }
    var showSystem by rememberSaveable { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Caption("Auditoria de permissões")
            Text(when {
                scan.apps.isEmpty() -> "Sem apps para exibir"
                priority.isEmpty() -> "Nenhum app com prioridade alta ou crítica"
                priority.size == 1 -> "1 app para revisar primeiro"
                else -> "${priority.size} apps para revisar primeiro"
            }, Modifier.padding(vertical = 8.dp).semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
            if (scan.apps.isNotEmpty()) {
                if (priority.isNotEmpty()) Text("Prioridade alta ou crítica. Isso não significa que há fraude.")
                Caption("${scan.apps.size} apps · Leitura local em ${date(scan.snapshot.completedAt)}")
            }
            Spacer(Modifier.height(16.dp))
        }
        if (scan.apps.isEmpty()) item { Text("Nenhum outro app visível neste perfil.") }
        if (priority.isNotEmpty()) {
            item { Heading("Revisar primeiro") }
            items(priority, key = { it.id }) { CompactAppCard(it, select) }
        }
        if (installed.isNotEmpty()) {
            item { SectionHeader("Apps instalados", installed.size, showInstalled) { showInstalled = !showInstalled } }
            if (showInstalled) items(installed, key = { it.id }) { CompactAppCard(it, select) }
        }
        if (system.isNotEmpty()) {
            item { SectionHeader("Apps e serviços do sistema", system.size, showSystem) { showSystem = !showSystem } }
            if (showSystem) items(system, key = { it.id }) { CompactAppCard(it, select) }
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: Int?, expanded: Boolean, toggle: () -> Unit) {
    Surface(onClick = toggle, modifier = Modifier.fillMaxWidth().semantics {
        stateDescription = if (expanded) "Expandido" else "Recolhido"
    }) {
        Row(Modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            if (count != null) Caption(count.toString())
            Text(if (expanded) "−" else "+", style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun CompactAppCard(app: AuditedApp, select: (String) -> Unit) {
    Surface(onClick = { select(app.id) }, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(app.name, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            RiskLabel(app.risk.level)
        }
    }
}

private enum class CallSection { SETTINGS, SESSION, HISTORY, RECENT }

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CallMode(scan: Scan?, review: CallReview?, failed: Boolean, select: (String) -> Unit, open: (List<Intent>) -> Unit) {
    val now = System.currentTimeMillis()
    val apps = scan?.apps.orEmpty()
    val recent = apps.filter { isRecent(it.installedAt, now) }
        .sortedWith(compareBy<AuditedApp> { it.evidence.source == Source.SYSTEM }.thenByDescending { it.installedAt })
    val byKey = apps.associateBy { it.snapshotKey }
    val sessionChanges = review?.changes.orEmpty()
    val shownInSession = sessionChanges.mapTo(hashSetOf()) { it.app to it.permission }
    val changes = scan?.let { reading -> reading.grants.filter {
        reading.snapshot.isActive(it) && isRecent(it.after, now) && (it.app to it.permission) !in shownInSession
    } }.orEmpty()
    val settingsReady = review?.baseline != null
    var expanded by rememberSaveable { mutableStateOf<CallSection?>(null) }
    fun toggle(section: CallSection) {
        expanded = if (expanded == section) null else section
    }
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Text("Encerre a ligação.", Modifier.padding(vertical = 6.dp).semantics { heading() },
                style = MaterialTheme.typography.headlineLarge)
            Caption("Confirme o pedido pelo canal oficial da empresa.")
        }
        stickyHeader {
            Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
                Text("Ninguém legítimo pede para instalar APK por telefone.", Modifier.padding(vertical = 6.dp),
                    fontWeight = FontWeight.Bold)
            }
        }
        item {
            Button(onClick = { toggle(CallSection.SETTINGS) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(if (expanded == CallSection.SETTINGS) "Ocultar atalhos" else "Revisar acessos")
            }
        }
        if (expanded == CallSection.SETTINGS) item {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (!settingsReady) Caption(if (failed) "Toque em Atualizar para tentar novamente."
                    else "Aguarde a primeira leitura…")
                OutlinedButton(modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp), enabled = settingsReady,
                    onClick = { open(listOf(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), Intent(Settings.ACTION_SETTINGS))) }) {
                    Text("Acessibilidade")
                }
                OutlinedButton(modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                    enabled = settingsReady, onClick = { open(listOf(
                    Intent("android.settings.DEVICE_ADMIN_SETTINGS"),
                    Intent(Intent.ACTION_MAIN).setClassName("com.android.settings", "com.android.settings.Settings\$DeviceAdminSettingsActivity"),
                    Intent(Settings.ACTION_SECURITY_SETTINGS), Intent(Settings.ACTION_SETTINGS),
                )) }) { Text("Administradores do dispositivo") }
                Caption("Em Segurança, procure “Apps de administração do dispositivo”.")
            }
        }
        item {
            SectionHeader("Nesta sessão", if (settingsReady) sessionChanges.size else null, expanded == CallSection.SESSION) {
                toggle(CallSection.SESSION)
            }
        }
        if (expanded == CallSection.SESSION) {
            item {
                Caption(when {
                    failed -> "Falha na leitura. Toque em Atualizar para tentar de novo."
                    !settingsReady -> "Fazendo a leitura inicial…"
                    sessionChanges.isEmpty() -> "Nenhuma ativação de Acessibilidade ou administração observada."
                    else -> "Acessos ativados desde a primeira leitura. O horário exato não é conhecido."
                })
            }
            items(sessionChanges, key = { "session:${it.app}:${it.permission}" }) { change ->
                byKey[change.app]?.let { GrantCard(it, change, select) }
            }
        }
        if (scan != null) {
            item {
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                SectionHeader("Outras mudanças recentes", changes.size, expanded == CallSection.HISTORY) {
                    toggle(CallSection.HISTORY)
                }
            }
            if (expanded == CallSection.HISTORY) {
                item {
                    Caption(if (changes.isEmpty()) "Nenhuma outra mudança recente foi confirmada."
                        else "Permissões e acessos ainda ativos, sem repetir os itens da sessão.")
                }
                items(changes, key = { "grant:${it.app}:${it.permission}" }) { change ->
                    byKey[change.app]?.let { GrantCard(it, change, select) }
                }
            }
            item {
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                SectionHeader("Instalados nas últimas 24 horas", recent.size, expanded == CallSection.RECENT) {
                    toggle(CallSection.RECENT)
                }
            }
            if (expanded == CallSection.RECENT) {
                if (recent.isEmpty()) item { Caption("Nenhuma instalação recente neste perfil.") }
                items(recent, key = { it.id }) { CompactAppCard(it, select) }
            }
        }
    }
}

@Composable
private fun GrantCard(app: AuditedApp, change: GrantChange, select: (String) -> Unit) {
    val special = when (SpecialAccess.fromKey(change.permission)) {
        SpecialAccess.ACCESSIBILITY -> "Acessibilidade"
        SpecialAccess.DEVICE_ADMIN -> "Administrador do dispositivo"
        null -> null
    }
    val from = date(change.after, DateFormat.MEDIUM)
    val to = date(change.observedAt, DateFormat.MEDIUM)
    Panel {
        Text("${app.name} · ${special ?: permissionName(change.permission)}", fontWeight = FontWeight.Bold)
        Text(if (special != null) "Passou a constar como ativo entre $from e $to."
            else "Passou a constar como concedida entre $from e $to.")
        TextButton(onClick = { select(app.id) }) { Text("Ver app") }
    }
}

@Composable
private fun Detail(app: AuditedApp, open: (List<Intent>) -> Unit) {
    val packageUri = Uri.fromParts("package", app.id, null)
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Panel {
                Text(app.name, style = MaterialTheme.typography.titleLarge)
                Caption(app.id)
                RiskLabel(app.risk.level)
                Text("${app.risk.score} pontos de atenção. Isso não é um diagnóstico.")
                Text("Origem: ${app.evidence.source.label}${app.installer?.let { " ($it)" }.orEmpty()}")
                Text("Instalado em: ${date(app.installedAt)}")
                Text("Última atualização: ${date(app.updatedAt)}")
                Button(modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                    onClick = { open(listOf(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri), Intent(Settings.ACTION_SETTINGS))) }) {
                    Text("Abrir configurações do app")
                }
            }
        }
        item {
            Panel {
                Heading("O que explica a nota")
                if (app.risk.signals.isEmpty()) Text("Nenhum dos sinais avaliados foi observado. Isso não garante segurança.")
                app.risk.signals.forEach { ScoreLine(it.points, it.description) }
                if (app.risk.combinations.isNotEmpty()) {
                    HorizontalDivider()
                    Heading("Pontos pela combinação")
                    app.risk.combinations.forEach { ScoreLine(it.points, it.description) }
                }
            }
        }
        item {
            Panel {
                Heading("Acessos especiais")
                Text("Acessibilidade: ${app.evidence.accessibility.label}")
                Text("Administrador do dispositivo: ${app.evidence.admin.label}")
                Text("Sobrepor outros apps: ${app.evidence.overlay.appOpLabel}")
                Text("Instalar apps desconhecidos: ${app.evidence.installApps.appOpLabel}")
                Text(if (app.evidence.bootRequested) "Inicialização: permissão para receber aviso de boot declarada. Não comprova execução."
                    else "Inicialização: permissão de aviso de boot não declarada.")
                OutlinedButton(onClick = { open(listOf(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri), Intent(Settings.ACTION_SETTINGS))) }) {
                    Text("Revisar sobreposição")
                }
                OutlinedButton(onClick = { open(listOf(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri), Intent(Settings.ACTION_SETTINGS))) }) {
                    Text("Revisar instalação de apps")
                }
            }
        }
        item {
            if (app.permissions.isEmpty()) Caption("Nenhuma permissão listada pelo Android.")
            Heading("Permissões solicitadas (${app.permissions.size})")
            Text("Concedida é a marca registrada pelo Android; ela não comprova uso e não substitui a checagem de acessos especiais.")
        }
        items(app.permissions, key = { it.name }) { permission ->
            ListItem(headlineContent = { Text(permissionName(permission.name)) },
                supportingContent = { Text(when (permission.granted) { true -> "Concedida"; false -> "Não concedida"; null -> "Não foi possível verificar" }) })
        }
    }
}

@Composable
private fun Help() {
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("Por onde começar?", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
            Text("Em Apps, toque num cartão para ver o que revisar. O nível indica prioridade, não confirma fraude.",
                Modifier.padding(vertical = 12.dp))
        }
        items(helpTopics, key = { it.first }) { (title, answer) ->
            val open = expanded == title
            SectionHeader(title, null, open) { expanded = if (open) null else title }
            if (open) {
                Panel {
                    if (answer != null) Text(answer) else Level.entries.reversed().forEach { level ->
                        RiskLabel(level)
                        Text(when (level) {
                            Level.CRITICAL -> "Revise agora. Se alguém estiver orientando você por telefone, desligue."
                            Level.HIGH -> "Confira primeiro a origem do app e os acessos ativos."
                            Level.MEDIUM -> "Confira se as permissões fazem sentido para a função do app."
                            Level.LOW -> "Poucos sinais. Isso não garante que o app é seguro."
                        })
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
        }
    }
}

private val helpTopics = listOf(
    "Recebi uma ligação suspeita" to "Desligue e não instale nada. Confirme pelo canal oficial da empresa. Se já instalou algo, abra a aba Ligação.",
    "Como ler o risco" to null,
    "Por que um app pede acesso?" to "Leitores de tela usam Acessibilidade. Apps de trabalho podem precisar de administração. Antes de revogar, veja se reconhece o app e precisa da função.",
    "O que o Argos não vê?" to "Uma permissão concedida não prova uso. Alguns acessos só podem ser confirmados nas Configurações e variam conforme o aparelho.",
    "Como funciona a leitura?" to "O olho se move enquanto você usa o Argos. A barra no topo indica uma leitura em andamento. O Argos não usa internet nem monitora em segundo plano. Para apagar o histórico, limpe os dados do Argos nas Configurações.",
)

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

private fun date(time: Long, timeStyle: Int = DateFormat.SHORT): String = if (time <= 0) "indisponível"
    else DateFormat.getDateTimeInstance(DateFormat.SHORT, timeStyle).format(Date(time))
private fun permissionName(name: String) = when (name) {
    "android.permission.CAMERA" -> "Câmera"
    "android.permission.RECORD_AUDIO" -> "Microfone"
    "android.permission.ACCESS_FINE_LOCATION" -> "Localização precisa"
    "android.permission.ACCESS_COARSE_LOCATION" -> "Localização aproximada"
    "android.permission.READ_CONTACTS" -> "Ler contatos"
    "android.permission.POST_NOTIFICATIONS" -> "Notificações"
    else -> name
}

private val State.label get() = when (this) {
    State.ON -> "ativo ou permitido na leitura"
    State.OFF -> "não ativo ou bloqueado na leitura"
    State.DECLARED -> "declarado; autorização não confirmada"
    State.UNKNOWN -> "não foi possível confirmar"
}
private val Source.label get() = when (this) {
    Source.SYSTEM -> "App do sistema"
    Source.STORE -> "Loja identificada pelo instalador de sistema"
    Source.REPORTED_STORE -> "Loja informada, sem instalador de sistema reconhecido"
    Source.LOCAL_FILE -> "Arquivo local ou baixado"
    Source.OTHER -> "Outro instalador"
    Source.UNKNOWN -> "Não informada pelo Android"
}
private val Signal.description get() = when (this) {
    Signal.LOCAL_FILE -> "Instalado a partir de um arquivo; confira de onde ele veio."
    Signal.INSTALLER_OTHER -> "O instalador informado não foi identificado como loja."
    Signal.INSTALLER_UNKNOWN -> "O Android não informou a origem. Isso também ocorre com instalações legítimas."
    Signal.INSTALLER_UNVERIFIED_STORE -> "A origem foi informada como loja, mas não foi confirmada pelo instalador identificado."
    Signal.ACCESSIBILITY -> "Acessibilidade ativa: dependendo do serviço, ele pode ler elementos da tela ou interagir com outros apps."
    Signal.ADMIN -> "Administração ativa: o app pode ter controle sobre configurações de segurança."
    Signal.OVERLAY_ON -> "O Android indica modo permitido para sobreposição. Isso não prova que o app sobrepôs alguma tela."
    Signal.OVERLAY_DECLARED -> "Sobreposição declarada: não foi possível confirmar se está autorizada."
    Signal.INSTALL_APPS_ON -> "O Android indica modo permitido para instalação de apps. Restrições do aparelho ainda podem impedir a ação."
    Signal.INSTALL_APPS_DECLARED -> "Instalação de outros apps declarada, mas sem autorização confirmada."
    Signal.BOOT -> "Pede para receber aviso quando o aparelho liga."
    Signal.CAMERA_OR_MIC -> "Câmera ou microfone concedidos. Isso não indica que foram usados."
    Signal.MIXED_NAME -> "O nome mistura alfabetos. Um nome bilíngue também pode ter essa característica."
    Signal.LOOKALIKE_NAME -> "O nome contém letras que podem ser confundidas com as de outro alfabeto. Confira o pacote e a origem."
}
private val Combination.description get() = when (this) {
    Combination.ACCESSIBILITY_AND_ADMIN -> "Acessibilidade e administração estão ativas ao mesmo tempo."
    Combination.EXTERNAL_AND_ACCESSIBILITY -> "Acessibilidade ativa sem loja corroborada pelo instalador."
    Combination.EXTERNAL_AND_ACCESSIBILITY_AND_OVERLAY -> "Sem loja corroborada, com Acessibilidade ativa e modo de sobreposição permitido."
}

private val State.appOpLabel get() = when (this) {
    State.ON -> "modo permitido na leitura; confirme nas Configurações"
    State.OFF -> "modo bloqueado na leitura"
    else -> label
}
