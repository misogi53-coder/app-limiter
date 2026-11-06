package dev.applimiter

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.applimiter.ui.AppIcon
import dev.applimiter.ui.AppTheme
import dev.applimiter.ui.PasscodeDialog

/** 制限時間中に対象アプリが開かれたときに表示する画面 */
class BlockActivity : ComponentActivity() {

    private var targetPackage by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        targetPackage = intent.getStringExtra(EXTRA_PACKAGE)
        onBackPressedDispatcher.addCallback(this) { goHome() }

        val store = LimiterStore(this)
        setContent {
            AppTheme {
                val pkg = targetPackage
                val rule = pkg?.let { store.ruleFor(it) }
                var askPasscode by remember { mutableStateOf(false) }

                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .safeDrawingPadding()
                            .padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (pkg != null) AppIcon(pkg, size = 72.dp)
                        Spacer(Modifier.height(24.dp))
                        Text(
                            "使用できません",
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            if (rule != null) {
                                "「${rule.label}」は ${Schedule.format(rule.startMinutes)} 以降、" +
                                    "翌 ${Schedule.format(store.dayEndMinutes)} まで使用できません。"
                            } else {
                                "このアプリは現在制限されています。"
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(40.dp))
                        Button(onClick = { goHome() }, modifier = Modifier.fillMaxWidth()) {
                            Text("ホームに戻る")
                        }
                        if (store.unlockMode == UnlockMode.PASSCODE && store.hasPasscode() && pkg != null) {
                            Spacer(Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = { askPasscode = true },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("パスコードで${store.unlockDurationMinutes}分だけ解除")
                            }
                        }
                    }
                }

                if (askPasscode && pkg != null) {
                    PasscodeDialog(
                        title = "一時解除",
                        message = "${store.unlockDurationMinutes}分間だけ使えるようにします。",
                        onDismiss = { askPasscode = false },
                        onSubmit = { code ->
                            if (store.checkPasscode(code)) {
                                askPasscode = false
                                store.grantTempUnlock(pkg)
                                openTarget(pkg)
                                true
                            } else false
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        targetPackage = intent.getStringExtra(EXTRA_PACKAGE)
    }

    private fun goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        finish()
    }

    private fun openTarget(pkg: String) {
        packageManager.getLaunchIntentForPackage(pkg)?.let {
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(it)
        }
        finish()
    }

    companion object {
        private const val EXTRA_PACKAGE = "package"

        fun intent(context: Context, pkg: String): Intent =
            Intent(context, BlockActivity::class.java)
                .putExtra(EXTRA_PACKAGE, pkg)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION,
                )
    }
}
