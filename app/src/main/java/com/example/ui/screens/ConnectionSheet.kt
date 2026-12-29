package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ble.BleViewModel
import com.example.model.BleState
import com.example.model.LogType
import com.example.ui.components.WristbandVectorIcon
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.EmeraldConnected
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.SlateInfo
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionSheet(
    viewModel: BleViewModel,
    onDismiss: () -> Unit
) {
    var showLogs by remember { mutableStateOf(false) }
    val isConnected = viewModel.connectionState == BleState.CONNECTED
    val isBusy = viewModel.connectionState == BleState.SCANNING || viewModel.connectionState == BleState.CONNECTING

    val statusColor = when (viewModel.connectionState) {
        BleState.CONNECTED -> EmeraldConnected
        BleState.SCANNING, BleState.CONNECTING -> AmberAccent
        BleState.ERROR -> CrimsonAlert
        BleState.DISCONNECTED -> TextTertiary
    }

    val statusText = when (viewModel.connectionState) {
        BleState.CONNECTED -> "متصل ومستعد"
        BleState.SCANNING -> "جاري البحث عن السوار..."
        BleState.CONNECTING -> "جاري إنشاء الاتصال..."
        BleState.ERROR -> "تعذّر الاتصال بالسوار"
        BleState.DISCONNECTED -> "غير متصل"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = ObsidianBorder) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(AmberContainer)
                        .border(1.dp, AmberBorder, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    WristbandVectorIcon(size = 24.dp, tint = AmberAccent)
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = viewModel.connectedDeviceName ?: "سوار PulseBand",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = statusText,
                            fontSize = 12.sp,
                            color = TextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Device telemetry card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianSurfaceElevated)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DeviceInfoRow(
                    label = "عنوان البلوتوث",
                    value = viewModel.connectedDeviceAddress ?: "—"
                )
                DeviceInfoRow(
                    label = "المنبهات المخزّنة على السوار",
                    value = if (isConnected && viewModel.syncedWristbandCount >= 0) {
                        "${viewModel.syncedWristbandCount} منبهات نشطة"
                    } else {
                        "—"
                    }
                )
                DeviceInfoRow(
                    label = "التحكم بزر السوار",
                    value = "ضغطة قصيرة: غفوة  ·  مطوّلة: إيقاف"
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Primary Connect / Disconnect CTA
            Button(
                onClick = { viewModel.toggleConnection() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isConnected) CrimsonContainer else AmberAccent,
                    contentColor = if (isConnected) CrimsonAlert else ObsidianBg
                ),
                border = if (isConnected) BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.4f)) else null
            ) {
                Text(
                    text = when {
                        isConnected -> "قطع الاتصال"
                        isBusy -> "إلغاء المحاولة"
                        else -> "البحث والاتصال بالسوار"
                    },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Quick Actions when connected
            if (isConnected) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.syncAllAlarms() },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ObsidianBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary)
                    ) {
                        Text(
                            text = if (viewModel.isSyncing) "جاري المزامنة..." else "مزامنة الكل",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    OutlinedButton(
                        onClick = { viewModel.testPatternOnWristband(1, 3) },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, AmberBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberAccent)
                    ) {
                        Text(
                            text = "اختبار الاهتزاز",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = { viewModel.remoteStopAlarm() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.35f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAlert)
                ) {
                    Text(
                        text = "إيقاف الاهتزاز فوراً",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Collapsible Diagnostic Logs (hidden by default for clean consumer UX)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showLogs = !showLogs }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "سجل التشخيص (${viewModel.logsList.size})",
                    fontSize = 12.sp,
                    color = TextSecondary,
                    fontWeight = FontWeight.Medium
                )
                Icon(
                    imageVector = if (showLogs) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = TextTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(visible = showLogs) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(136.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianBg)
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        if (viewModel.logsList.isEmpty()) {
                            Text(
                                text = "لا توجد سجلات بعد.",
                                fontSize = 11.sp,
                                color = TextTertiary,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(viewModel.logsList) { log ->
                                    Text(
                                        text = "[${log.timestamp}] ${log.message}",
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = when (log.type) {
                                            LogType.SUCCESS -> EmeraldConnected
                                            LogType.ERROR -> CrimsonAlert
                                            LogType.COMMAND -> AmberAccent
                                            LogType.INFO -> SlateInfo
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (viewModel.logsList.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Text(
                                text = "مسح السجل",
                                fontSize = 11.sp,
                                color = TextTertiary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { viewModel.clearLogs() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 12.sp, color = TextSecondary)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            fontSize = 12.sp,
            color = TextPrimary,
            fontWeight = FontWeight.Medium
        )
    }
}
