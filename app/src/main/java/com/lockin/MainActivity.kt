package com.lockin

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.lockin.blocking.DomainVpnService
import com.lockin.blocking.LockInAccessibilityService
import com.lockin.data.FocusRepository
import com.lockin.focus.FocusViewModel
import com.lockin.ui.LockInApp
import com.lockin.ui.LockInTheme

class MainActivity : ComponentActivity() {
    private val viewModel by lazy { FocusViewModel(application) }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LockInTheme {
                val context = LocalContext.current
                val vpnLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult()
                ) {
                    if (VpnService.prepare(context) == null) startVpn(context)
                }
                LockInApp(
                    viewModel = viewModel,
                    accessibilityEnabled = isAccessibilityEnabled(context),
                    vpnRunning = isVpnRunning(context),
                    onEnableAccessibility = {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    onToggleVpn = { running ->
                        if (running) {
                            stopVpn(context)
                        } else {
                            val prepare = VpnService.prepare(context)
                            if (prepare == null) startVpn(context) else vpnLauncher.launch(prepare)
                        }
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshFromSystem()
    }
}

private fun startVpn(context: Context) {
    context.startService(Intent(context, DomainVpnService::class.java))
}

private fun stopVpn(context: Context) {
    context.startService(Intent(context, DomainVpnService::class.java).setAction(DomainVpnService.ACTION_STOP))
}

private fun isVpnRunning(context: Context): Boolean =
    (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager)
        .getRunningServices(Int.MAX_VALUE)
        .any { it.service.className == DomainVpnService::class.java.name }

private fun isAccessibilityEnabled(context: Context): Boolean {
    val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    val expected = ComponentName(context, LockInAccessibilityService::class.java)
    return manager.getEnabledAccessibilityServiceList(
        android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK
    ).any { it.resolveInfo.serviceInfo.let { info -> ComponentName(info.packageName, info.name) == expected } }
}
