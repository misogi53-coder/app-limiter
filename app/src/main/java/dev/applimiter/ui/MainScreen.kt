package dev.applimiter.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.applimiter.LimiterStore
import dev.applimiter.MonitorService
import dev.applimiter.Permissions
import dev.applimiter.Rule
import dev.applimiter.Schedule
import dev.applimiter.UnlockMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val DEFAULT_START = 22 * 60

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(store: LimiterStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    // 表示更新用。値を変えると設定を読み直す
    var version by remember { mutableIntStateOf(0) }
    fun refresh() { version++ }

    var hasUsage by remember { mutableStateOf(Permissions.hasUsageAccess(context)) }
    var hasOverlay by remember { mutableStateOf(Permissions.canDrawOverlays(context)) }
    LifecycleResumeEffect(Unit) {
        hasUsage = Permissions.hasUsageAccess(context)
        hasOverlay = Permissions.canDrawOverlays(context)
        MonitorService.startIfPossible(context)
        refresh()
        onPauseOrDispose { }
    }
    // 状態表示（制限中/利用可）を時刻に追従させる
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            refresh()
        }
    }

    var showPicker by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<Rule?>(null) }
    var editDayEnd by remember { mutableStateOf(false) }
    var chooseMode by remember { mutableStateOf(false) }
    var chooseDuration by remember { mutableStateOf(false) }
    var newPasscode by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingGuarded by remember { mutableStateOf<(() -> Unit)?>(null) }

    @Suppress("UNUSED_VARIABLE")
    val v = version
    val rules = store.rules()
    val locked = store.anyRestrictionActive()
    val mode = store.unlockMode

    fun message(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    /** 制限を緩める可能性のある操作。制限時間中はロックする */
    fun guarded(action: () -> Unit) {
        when {
            !store.anyRestrictionActive() -> action()
            store.unlockMode == UnlockMode.NONE ->
                message("制限時間中のため変更できません（解除なしモード）")
            else -> pendingGuarded = action
        }
    }

    if (showPicker) {
        AppPickerScreen(
            excluded = rules.map { it.packageName }.toSet(),
            onCancel = { showPicker = false },
            onConfirm = { apps ->
                apps.forEach { store.upsertRule(Rule(it.packageName, it.label, DEFAULT_START)) }
                showPicker = false
                refresh()
                message("${apps.size}件追加しました（${Schedule.format(DEFAULT_START)} 以降を制限）。タップで時刻を変更できます")
            },
        )
        return
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("App Limiter") }) },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showPicker = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("アプリを追加") },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            if (!hasUsage || !hasOverlay) {
                item {
                    Card(
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                        ),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Icon(Icons.Filled.Warning, contentDescription = null)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "次の許可をオンにしないとブロックされません。",
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "開いた画面で「App Limiter」を選び、許可をオンにして戻ってきてください。",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (!hasUsage) {
                                Spacer(Modifier.height(12.dp))
                                Button(onClick = {
                                    context.startActivity(Permissions.usageAccessSettings())
                                }) { Text("① 使用状況へのアクセスを許可") }
                            }
                            if (!hasOverlay) {
                                Spacer(Modifier.height(12.dp))
                                Button(onClick = {
                                    context.startActivity(Permissions.overlaySettings(context))
                                }) { Text("② 他のアプリの上に重ねて表示を許可") }
                            }
                        }
                    }
                }
            }

            item { SectionHeader("制限するアプリ") }

            if (rules.isEmpty()) {
                item {
                    Text(
                        "まだありません。右下の「アプリを追加」から選んでください。",
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            items(rules, key = { it.packageName }) { rule ->
                val active = store.isInRestriction(rule)
                val temp = active && store.isTempUnlocked(rule.packageName)
                val status = when {
                    temp -> "一時解除中（${formatClock(store.tempUnlockUntil(rule.packageName))} まで）"
                    active -> "制限中"
                    else -> "利用可"
                }
                ListItem(
                    modifier = Modifier.clickable { guarded { editingRule = rule } },
                    leadingContent = { AppIcon(rule.packageName) },
                    headlineContent = { Text(rule.label) },
                    supportingContent = {
                        Text("${Schedule.format(rule.startMinutes)} 以降は使用不可 ・ $status")
                    },
                    trailingContent = {
                        IconButton(onClick = {
                            guarded {
                                store.removeRule(rule.packageName)
                                refresh()
                            }
                        }) { Icon(Icons.Filled.Delete, contentDescription = "削除") }
                    },
                )
            }

            item {
                HorizontalDivider(Modifier.padding(top = 8.dp))
                SectionHeader("設定")
                if (locked) {
                    ListItem(
                        leadingContent = { Icon(Icons.Filled.Lock, contentDescription = null) },
                        headlineContent = { Text("制限時間中のため設定はロックされています") },
                        supportingContent = {
                            Text(
                                if (mode == UnlockMode.NONE) "アプリの追加のみできます"
                                else "変更にはパスコードが必要です",
                            )
                        },
                    )
                }
                ListItem(
                    modifier = Modifier.clickable { guarded { editDayEnd = true } },
                    headlineContent = { Text("制限の終了時刻（翌朝）") },
                    supportingContent = {
                        Text("${Schedule.format(store.dayEndMinutes)} になると使えるようになります（全アプリ共通）")
                    },
                )
                ListItem(
                    modifier = Modifier.clickable { guarded { chooseMode = true } },
                    headlineContent = { Text("制限中の解除") },
                    supportingContent = {
                        Text(
                            when (mode) {
                                UnlockMode.NONE -> "解除なし（制限時間中は解除も設定変更もできない）"
                                UnlockMode.PASSCODE -> "パスコードで一時解除できる"
                            },
                        )
                    },
                )
                if (mode == UnlockMode.PASSCODE) {
                    ListItem(
                        modifier = Modifier.clickable { guarded { chooseDuration = true } },
                        headlineContent = { Text("一時解除の長さ") },
                        supportingContent = { Text("${store.unlockDurationMinutes}分") },
                    )
                    ListItem(
                        modifier = Modifier.clickable {
                            guarded { newPasscode = { message("パスコードを変更しました") } }
                        },
                        headlineContent = { Text("パスコードを変更") },
                    )
                }
            }
        }
    }

    // ---- ダイアログ ----

    editingRule?.let { rule ->
        TimePickDialog(
            title = "「${rule.label}」を使用不可にする時刻",
            initialMinutes = rule.startMinutes,
            onDismiss = { editingRule = null },
            onConfirm = { minutes ->
                store.upsertRule(rule.copy(startMinutes = minutes))
                editingRule = null
                refresh()
            },
        )
    }

    if (editDayEnd) {
        TimePickDialog(
            title = "制限の終了時刻（翌朝）",
            initialMinutes = store.dayEndMinutes,
            onDismiss = { editDayEnd = false },
            onConfirm = { minutes ->
                store.dayEndMinutes = minutes
                editDayEnd = false
                refresh()
            },
        )
    }

    if (chooseMode) {
        ChoiceDialog(
            title = "制限中の解除",
            options = UnlockMode.entries.toList(),
            selected = mode,
            label = {
                when (it) {
                    UnlockMode.NONE -> "解除なし"
                    UnlockMode.PASSCODE -> "パスコードで一時解除"
                }
            },
            onDismiss = { chooseMode = false },
            onSelect = { selectedMode ->
                chooseMode = false
                if (selectedMode == UnlockMode.PASSCODE && !store.hasPasscode()) {
                    newPasscode = {
                        store.unlockMode = UnlockMode.PASSCODE
                        message("パスコードを設定しました")
                    }
                } else {
                    store.unlockMode = selectedMode
                }
                refresh()
            },
        )
    }

    if (chooseDuration) {
        ChoiceDialog(
            title = "一時解除の長さ",
            options = listOf(5, 10, 15, 30, 60),
            selected = store.unlockDurationMinutes,
            label = { "${it}分" },
            onDismiss = { chooseDuration = false },
            onSelect = {
                store.unlockDurationMinutes = it
                chooseDuration = false
                refresh()
            },
        )
    }

    newPasscode?.let { onDone ->
        NewPasscodeDialog(
            onDismiss = { newPasscode = null },
            onSet = { code ->
                store.setPasscode(code)
                newPasscode = null
                onDone()
                refresh()
            },
        )
    }

    pendingGuarded?.let { action ->
        PasscodeDialog(
            title = "パスコードを入力",
            message = "制限時間中のため、設定の変更にはパスコードが必要です。",
            onDismiss = { pendingGuarded = null },
            onSubmit = { code ->
                if (store.checkPasscode(code)) {
                    pendingGuarded = null
                    action()
                    true
                } else false
            },
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

private fun formatClock(epochMillis: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMillis))
