package com.example.blockingsubtitles

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

private val Page = Color(0xfffbf7ef)
private val Ink = Color(0xff172440)
private val Violet = Color(0xff594698)
private val Rule = Color(0xffded4eb)
private val Muted = Color(0xff5f6172)
private val Palette = lightColorScheme(
    primary = Violet,
    background = Page,
    onBackground = Ink,
    surface = Page,
    onSurface = Ink,
    onSurfaceVariant = Muted,
)

private val coverColors = listOf(
    "黑色" to Color(OverlayService.DEFAULT_COLOR),
    "深灰" to Color(0xff42464f),
    "米白" to Color(0xfff5efe2),
    "深蓝" to Color(0xff19355d),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = Palette) {
                Surface(Modifier.fillMaxSize()) { HomePage() }
            }
        }
    }
}

@Composable
private fun HomePage() {
    val context = LocalContext.current
    val overlay by OverlayService.state.collectAsState()
    val appName = stringResource(R.string.app_name)
    // 使用 Compose 的资源入口，避免通过 LocalContext 读取资源触发静态检查错误。
    val resources = LocalResources.current
    var askingPermission by rememberSaveable { mutableStateOf(false) }
    var choosingColor by rememberSaveable { mutableStateOf(false) }
    var fallbackColor by rememberSaveable { mutableIntStateOf(OverlayService.DEFAULT_COLOR) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }

    fun startCommand(intent: Intent) {
        message = null
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (_: SecurityException) {
            message = "无法显示悬浮窗，请检查系统权限后重试。"
        } catch (_: IllegalStateException) {
            message = "暂时无法打开悬浮窗，请在此页面重试。"
        }
    }

    fun openCover() = startCommand(OverlayService.showIntent(context, fallbackColor))

    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (Settings.canDrawOverlays(context)) {
            openCover()
        } else {
            message = "开启悬浮窗权限后，就可以打开遮挡条。"
        }
    }

    if (askingPermission) {
        OverlayPermissionDialog(
            appName = appName,
            onDismiss = { askingPermission = false },
            onConfirm = {
                askingPermission = false
                try {
                    settingsLauncher.launch(Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}"),
                    ))
                } catch (_: ActivityNotFoundException) {
                    message = resources.getString(R.string.overlay_permission_settings_missing, appName)
                }
            },
        )
    }

    if (choosingColor) {
        CoverColorDialog(
            onDismiss = { choosingColor = false },
            onSelect = { color ->
                fallbackColor = color
                choosingColor = false
                if (overlay.isOpen) {
                    startCommand(OverlayService.recolorIntent(context, fallbackColor))
                }
            },
        )
    }

    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                UsageGuide(appName)
            }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(top = 6.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                (message ?: overlay.error)?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                if (overlay.isOpen && overlay.usingFallback) {
                    TextButton(onClick = { choosingColor = true }) { Text("当前为纯色遮挡 · 更换颜色") }
                }
                OverlayButton(overlay.isOpen) {
                    message = null
                    when {
                        overlay.isOpen -> context.stopService(Intent(context, OverlayService::class.java))
                        Settings.canDrawOverlays(context) -> openCover()
                        else -> askingPermission = true
                    }
                }
            }
        }
    }
}

// 弹窗只负责展示，状态和服务操作留在首页，避免出现两套状态来源。
@Composable
private fun OverlayPermissionDialog(appName: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("开启悬浮窗权限") },
        text = { Text(stringResource(R.string.overlay_permission_instructions, appName)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("去设置") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun CoverColorDialog(onDismiss: () -> Unit, onSelect: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择遮挡颜色") },
        text = {
            Column {
                coverColors.forEach { (name, color) ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button) {
                                onSelect(color.toArgb())
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.size(24.dp).background(color, CircleShape).border(1.dp, Rule, CircleShape))
                        Text(name)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun UsageGuide(appName: String) {
    Text(appName, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
    Text("在视频画面上直接调整字幕遮挡条。", color = Muted, style = MaterialTheme.typography.bodyLarge)
    Spacer(Modifier.height(2.dp))
    GuideCard(
        GuideStep.PERMISSION, "首次使用，开启权限",
        "点页底的「打开悬浮窗」。如果系统提示授权，点「去设置」，找到「隐幕」，开启「允许在其他应用上层显示」，然后返回。",
    )
    GuideCard(
        GuideStep.TAP, "切回视频，轻点遮挡条",
        "遮挡条出现后，打开你平时用的视频 App，进入播放画面。轻点遮挡条一次，四角会出现小圆点，右上方会出现「×」。",
    )
    GuideCard(
        GuideStep.DRAG, "拖到字幕上，再调整大小",
        "按住遮挡条中间拖动位置，靠近屏幕中线会自动居中。拖动任一个角的小圆点，直到刚好盖住字幕。",
    )
    GuideCard(
        GuideStep.CLOSE, "完成调整或关闭",
        "再点一次遮挡条中间，就能收起编辑控件。点右上方的「×」，或回到隐幕点「关闭悬浮窗」。横屏和竖屏会分别记住位置和大小，下次打开时自动恢复。",
    )
}

@Composable
private fun GuideCard(step: GuideStep, title: String, body: String) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Color(0xfffffcf6)).border(1.dp, Rule, shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        GuideIllustration(step)
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = Muted)
    }
}

@Composable
private fun OverlayButton(open: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "悬浮窗按钮按压",
    )
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier.fillMaxWidth().height(58.dp).scale(scale).clip(shape)
            .background(if (open) Page else Violet)
            .border(1.dp, Violet, shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (open) "关闭悬浮窗" else "打开悬浮窗",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (open) Violet else Color.White,
        )
    }
}
