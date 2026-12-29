package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.example.ble.BleViewModel
import com.example.model.AlarmConfig
import com.example.model.BleState
import com.example.ui.components.BluetoothVectorIcon
import com.example.ui.screens.AlarmEditScreen
import com.example.ui.screens.AlarmListScreen
import com.example.ui.screens.ConnectionSheet
import com.example.ui.screens.HapticSimulatorDialog
import com.example.ui.screens.RingingOverlay
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PulseBandTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        val viewModel = ViewModelProvider(this)[BleViewModel::class.java]

        setContent {
            PulseBandTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = ObsidianBg
                    ) {
                        PulseBandRoot(viewModel = viewModel)
                    }
                }
            }
        }
    }
}

@Composable
private fun PulseBandRoot(viewModel: BleViewModel) {
    val context = LocalContext.current
    var hasPermissions by remember { mutableStateOf(false) }

    val requiredPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            listOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        }
    }

    LaunchedEffect(Unit) {
        hasPermissions = requiredPermissions.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasPermissions = results.values.all { it }
    }

    if (!hasPermissions) {
        PermissionGateScreen(
            onRequest = { permissionLauncher.launch(requiredPermissions.toTypedArray()) }
        )
    } else {
        PulseBandAppContent(viewModel = viewModel)
    }
}

@Composable
private fun PermissionGateScreen(onRequest: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(ObsidianSurface)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(24.dp))
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(AmberContainer)
                    .border(1.dp, AmberBorder, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                BluetoothVectorIcon(size = 28.dp, tint = AmberAccent)
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "صلاحية البلوتوث مطلوبة",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "يحتاج التطبيق إلى صلاحية البلوتوث للعثور على سوار PulseBand ومزامنة منبهاتك تلقائياً.",
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = onRequest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("grant_permissions_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmberAccent,
                    contentColor = ObsidianBg
                )
            ) {
                Text(
                    text = "منح الصلاحية",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun PulseBandAppContent(viewModel: BleViewModel) {
    var editingDraft by remember { mutableStateOf<AlarmConfig?>(null) }
    var showConnectionSheet by remember { mutableStateOf(false) }
    var simulatorAlarm by remember { mutableStateOf<AlarmConfig?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        val currentDraft = editingDraft
        if (currentDraft != null) {
            AlarmEditScreen(
                draftAlarm = currentDraft,
                isWristbandConnected = viewModel.connectionState == BleState.CONNECTED,
                onTestPatternOnWristband = { patternId ->
                    viewModel.testPatternOnWristband(patternId, 3)
                },
                onSave = { savedDraft ->
                    viewModel.saveAlarm(savedDraft)
                    editingDraft = null
                },
                onDelete = { toDelete ->
                    viewModel.deleteAlarm(toDelete)
                    editingDraft = null
                },
                onDismiss = { editingDraft = null }
            )
        } else {
            AlarmListScreen(
                viewModel = viewModel,
                onEditAlarm = { editingDraft = it },
                onOpenConnection = { showConnectionSheet = true },
                onLaunchSimulator = { simulatorAlarm = it }
            )
        }

        if (showConnectionSheet) {
            ConnectionSheet(
                viewModel = viewModel,
                onDismiss = { showConnectionSheet = false }
            )
        }

        simulatorAlarm?.let { alarm ->
            HapticSimulatorDialog(
                alarm = alarm,
                isWristbandConnected = viewModel.connectionState == BleState.CONNECTED,
                onTestOnWristband = {
                    viewModel.testPatternOnWristband(alarm.vibrationPattern, 3)
                },
                onDismiss = { simulatorAlarm = null }
            )
        }

        viewModel.activeRingingAlarm?.let { ringing ->
            RingingOverlay(
                alarm = ringing,
                connectionState = viewModel.connectionState,
                onReconnect = { viewModel.toggleConnection() },
                onSnooze = { viewModel.remoteSnoozeAlarm() },
                onStop = { viewModel.remoteStopAlarm() }
            )
        }
    }
}
