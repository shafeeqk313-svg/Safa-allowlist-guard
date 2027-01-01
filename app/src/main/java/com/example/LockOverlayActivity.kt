package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ProtectedTargets.LockReason
import com.example.ui.components.NumericPinKeypad
import com.example.ui.components.PinDotsIndicator
import com.example.ui.components.SafaShieldEmblem
import com.example.ui.components.StatusPillBadge
import com.example.ui.stringsFor
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SafaGuardTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-screen PIN Lock Activity launched by AllowlistAccessibilityService when a locked app,
 * Play Store, APK installer, or protected Settings screen is detected.
 */
class LockOverlayActivity : ComponentActivity() {

    private var targetPackage by mutableStateOf("")
    private var targetLabel by mutableStateOf("")
    private var lockReason by mutableStateOf(LockReason.NOT_ALLOWLISTED)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        readIntentExtras(intent)

        val repository = AllowlistRepository.getInstance(applicationContext)

        setContent {
            val state by repository.state.collectAsStateWithLifecycle()
            SafaGuardTheme(language = state.language) {
                LockOverlayScreen(
                    targetPackage = targetPackage,
                    targetLabel = targetLabel,
                    lockReason = lockReason,
                    language = state.language,
                    lockoutUntilMillis = state.pinLockoutUntilMillis,
                    onVerifyPin = { pin -> repository.verifyAdminPin(pin) },
                    onUnlocked = {
                        // Grant a 3-minute pass so Admin can inspect or use the target safely
                        if (targetPackage.isNotBlank()) {
                            repository.grantTemporaryPackagePass(targetPackage)
                        }
                        finish()
                    },
                    onReturnHome = { navigateToHome() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntentExtras(intent)
    }

    private fun readIntentExtras(intent: Intent?) {
        targetPackage = intent?.getStringExtra(EXTRA_TARGET_PACKAGE).orEmpty()
        targetLabel = intent?.getStringExtra(EXTRA_TARGET_LABEL).orEmpty().ifBlank { targetPackage }
        val reasonName = intent?.getStringExtra(EXTRA_LOCK_REASON).orEmpty()
        lockReason = runCatching { LockReason.valueOf(reasonName) }
            .getOrDefault(LockReason.NOT_ALLOWLISTED)
    }

    private fun navigateToHome() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { startActivity(homeIntent) }
        finish()
    }

    companion object {
        const val EXTRA_TARGET_PACKAGE = "extra_target_package"
        const val EXTRA_TARGET_LABEL = "extra_target_label"
        const val EXTRA_LOCK_REASON = "extra_lock_reason"
    }
}

@Composable
private fun LockOverlayScreen(
    targetPackage: String,
    targetLabel: String,
    lockReason: LockReason,
    language: AppLanguage,
    lockoutUntilMillis: Long,
    onVerifyPin: suspend (String) -> Boolean,
    onUnlocked: () -> Unit,
    onReturnHome: () -> Unit
) {
    val s = stringsFor(language)
    val scope = rememberCoroutineScope()
    var enteredPin by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var isChecking by remember { mutableStateOf(false) }
    var remainingSeconds by remember { mutableIntStateOf(0) }

    BackHandler(enabled = true) {
        onReturnHome()
    }

    LaunchedEffect(lockoutUntilMillis) {
        while (true) {
            val diff = lockoutUntilMillis - System.currentTimeMillis()
            if (diff > 0L) {
                remainingSeconds = ((diff + 999L) / 1000L).toInt()
                delay(500L)
            } else {
                remainingSeconds = 0
                break
            }
        }
    }

    val isLockedOut = remainingSeconds > 0

    fun submitPin() {
        if (isChecking || isLockedOut || enteredPin.length < 4) return
        scope.launch {
            isChecking = true
            val ok = onVerifyPin(enteredPin)
            isChecking = false
            if (ok) {
                isError = false
                onUnlocked()
            } else {
                isError = true
                enteredPin = ""
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SafaShieldEmblem(
                size = 76.dp,
                shieldColor = MaterialTheme.colorScheme.error,
                accentColor = MaterialTheme.colorScheme.secondary,
                innerColor = MaterialTheme.colorScheme.surface
            )

            StatusPillBadge(
                text = s.lockScreenTitle,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer
            )

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(20.dp)
                    ),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Locked",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = targetLabel.ifBlank { s.lockScreenTitle },
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (targetPackage.isNotBlank()) {
                        Text(
                            text = targetPackage,
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = s.lockReasonText(lockReason),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Text(
                text = s.enterPinToAllowOnce,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            PinDotsIndicator(
                pinLength = enteredPin.length,
                isError = isError
            )

            if (isLockedOut) {
                Text(
                    text = s.lockoutMessage(remainingSeconds),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            } else if (isError) {
                Text(
                    text = s.wrongPinError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            } else {
                Spacer(modifier = Modifier.height(16.dp))
            }

            NumericPinKeypad(
                onDigit = { digit ->
                    if (enteredPin.length < 8) {
                        isError = false
                        enteredPin += digit
                    }
                },
                onBackspace = {
                    if (enteredPin.isNotEmpty()) {
                        enteredPin = enteredPin.dropLast(1)
                    }
                },
                onSubmit = { submitPin() },
                enabled = !isLockedOut && !isChecking,
                submitEnabled = enteredPin.length >= 4
            )

            Spacer(modifier = Modifier.height(4.dp))

            OutlinedButton(
                onClick = onReturnHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("lock_overlay_home_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Home,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(s.returnHome)
            }
        }
    }
}
