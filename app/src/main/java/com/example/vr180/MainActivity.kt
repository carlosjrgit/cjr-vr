package com.example.vr180

import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.vr180.data.ProfileStore
import com.example.vr180.input.InputLog
import com.example.vr180.source.FileSource
import com.example.vr180.ui.AboutScreen
import com.example.vr180.ui.BrowserScreen
import com.example.vr180.ui.GyroTestScreen
import com.example.vr180.ui.HomeScreen
import com.example.vr180.ui.KeyTestScreen
import com.example.vr180.ui.LensProfilesScreen
import com.example.vr180.ui.ScreenCalibScreen
import com.example.vr180.ui.SettingsScreen
import com.example.vr180.ui.SmbEditScreen
import com.example.vr180.ui.theme.CjrColors
import com.example.vr180.ui.theme.CjrDivider
import com.example.vr180.ui.theme.CjrIconButton
import com.example.vr180.ui.theme.CjrLogoMark
import com.example.vr180.ui.theme.CjrRadius
import com.example.vr180.ui.theme.CjrSpacing
import com.example.vr180.ui.theme.CjrVrTheme
import com.example.vr180.ui.theme.PhosphorIcons

enum class Screen(@StringRes val titleRes: Int) {
    HOME(R.string.app_name),
    BROWSER(R.string.ui_screen_browser),
    SMB_EDIT(R.string.ui_home_nas_title),
    SETTINGS(R.string.ui_screen_settings),
    ABOUT(R.string.ui_screen_about),
    SCREEN_CALIB(R.string.ui_screen_calib),
    GYRO(R.string.ui_screen_gyro),
    LENSES(R.string.ui_screen_lenses),
    KEY_TEST(R.string.ui_screen_key_test);

    /** 返回鍵回到哪一頁：設定裡的子頁回設定，其他回首頁。 */
    val parent: Screen get() = when (this) {
        SCREEN_CALIB, GYRO, LENSES, KEY_TEST -> SETTINGS
        else -> HOME
    }

    val isTopLevel: Boolean get() = this == HOME || this == SETTINGS || this == ABOUT
}

private data class NavTab(
    val screen: Screen,
    @StringRes val labelRes: Int,
    val iconRegular: ImageVector,
    val iconFill: ImageVector,
)

private val TopTabs = listOf(
    NavTab(Screen.HOME, R.string.ui_nav_sources, PhosphorIcons.FolderRegular, PhosphorIcons.FolderFill),
    NavTab(Screen.SETTINGS, R.string.ui_screen_settings, PhosphorIcons.GearSixRegular, PhosphorIcons.GearSixFill),
    NavTab(Screen.ABOUT, R.string.ui_screen_about, PhosphorIcons.InfoRegular, PhosphorIcons.InfoFill),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        val store = ProfileStore(this)
        setContent {
            CjrVrTheme {
                App(store)
            }
        }
    }

    // 按鍵測試頁開啟時：記錄所有控制器訊號並攔下來（系統返回鍵除外，否則手勢返回會失效）
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!InputLog.active) return super.dispatchKeyEvent(event)
        InputLog.onKey(event)
        return if (event.keyCode == KeyEvent.KEYCODE_BACK) super.dispatchKeyEvent(event) else true
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (!InputLog.active) return super.dispatchGenericMotionEvent(ev)
        InputLog.onMotion(ev)
        return true
    }
}

@Composable
private fun App(store: ProfileStore) {
    var screen by remember { mutableStateOf(Screen.HOME) }
    var source by remember { mutableStateOf<FileSource?>(null) }
    var editingNas by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = screen != Screen.HOME) { screen = screen.parent }

    val title = if (screen == Screen.BROWSER) source?.label.orEmpty() else stringResource(screen.titleRes)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CjrColors.Background),
    ) {
        val useSidebar = maxWidth >= 600.dp
        val expandedSidebar = maxWidth >= 760.dp

        if (useSidebar) {
            Row(modifier = Modifier.fillMaxSize()) {
                CjrSidebar(
                    current = screen,
                    expanded = expandedSidebar,
                    onSelect = { screen = it },
                )
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(1.dp)
                        .background(CjrColors.BorderSubtle),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .imePadding(),
                ) {
                    CjrTopToolbar(
                        title = title,
                        showBack = !screen.isTopLevel,
                        showLogo = false,
                        onBack = { screen = screen.parent },
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(max = 880.dp)
                                .fillMaxSize(),
                        ) {
                            ScreenContent(
                                screen = screen,
                                store = store,
                                source = source,
                                editingNas = editingNas,
                                onEditNas = { editingNas = it; screen = Screen.SMB_EDIT },
                                onOpenSource = { source = it; screen = Screen.BROWSER },
                                onNavigate = { screen = it },
                            )
                        }
                    }
                }
            }
        } else {
            Scaffold(
                containerColor = CjrColors.Background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    CjrTopToolbar(
                        title = title,
                        showBack = !screen.isTopLevel,
                        showLogo = screen.isTopLevel,
                        onBack = { screen = screen.parent },
                    )
                },
                bottomBar = {
                    if (screen.isTopLevel) {
                        CjrBottomNavBar(
                            current = screen,
                            onSelect = { screen = it },
                        )
                    }
                },
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .imePadding()
                        .let { if (!screen.isTopLevel) it.navigationBarsPadding() else it },
                ) {
                    ScreenContent(
                        screen = screen,
                        store = store,
                        source = source,
                        editingNas = editingNas,
                        onEditNas = { editingNas = it; screen = Screen.SMB_EDIT },
                        onOpenSource = { source = it; screen = Screen.BROWSER },
                        onNavigate = { screen = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun ScreenContent(
    screen: Screen,
    store: ProfileStore,
    source: FileSource?,
    editingNas: String?,
    onEditNas: (String?) -> Unit,
    onOpenSource: (FileSource) -> Unit,
    onNavigate: (Screen) -> Unit,
) {
    when (screen) {
        Screen.HOME -> HomeScreen(store, editNas = onEditNas, openSource = onOpenSource)
        Screen.BROWSER -> source?.let { BrowserScreen(it, store) }
        Screen.SMB_EDIT -> SmbEditScreen(store, editingNas) { onNavigate(Screen.HOME) }
        Screen.SETTINGS -> SettingsScreen(store, navigate = onNavigate)
        Screen.ABOUT -> AboutScreen()
        Screen.SCREEN_CALIB -> ScreenCalibScreen(store)
        Screen.GYRO -> GyroTestScreen(store)
        Screen.LENSES -> LensProfilesScreen(store) { onNavigate(Screen.SETTINGS) }
        Screen.KEY_TEST -> KeyTestScreen(store)
    }
}

/** Toolbar horizontal flat e compacta em Surface #363535 com divisor de 1dp. */
@Composable
private fun CjrTopToolbar(
    title: String,
    showBack: Boolean,
    showLogo: Boolean,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CjrColors.Surface)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = if (showBack) CjrSpacing.Sm else CjrSpacing.Lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Md),
        ) {
            if (showBack) {
                CjrIconButton(
                    icon = PhosphorIcons.ArrowLeft,
                    contentDescription = stringResource(R.string.ui_nav_back),
                    onClick = onBack,
                    tint = CjrColors.TextPrimary,
                    iconSize = 20.dp,
                )
            } else if (showLogo) {
                CjrLogoMark(size = 32.dp, padding = 3.dp)
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = CjrColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        CjrDivider()
    }
}

/** Sidebar lateral em Surface #363535 para telas largas / paisagem / multi-janela. */
@Composable
private fun CjrSidebar(
    current: Screen,
    expanded: Boolean,
    onSelect: (Screen) -> Unit,
) {
    val activeTab = when (current) {
        Screen.SETTINGS, Screen.SCREEN_CALIB, Screen.GYRO, Screen.LENSES, Screen.KEY_TEST -> Screen.SETTINGS
        Screen.ABOUT -> Screen.ABOUT
        else -> Screen.HOME
    }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(if (expanded) 216.dp else 72.dp)
            .background(CjrColors.Surface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = CjrSpacing.Md),
        verticalArrangement = Arrangement.spacedBy(CjrSpacing.Xs),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (expanded) CjrSpacing.Lg else CjrSpacing.Md, vertical = CjrSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.spacedBy(CjrSpacing.Md) else Arrangement.Center,
        ) {
            CjrLogoMark(size = 36.dp, padding = 3.dp)
            if (expanded) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = CjrColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(CjrSpacing.Sm))
        CjrDivider(Modifier.padding(horizontal = CjrSpacing.Md))
        Spacer(Modifier.height(CjrSpacing.Sm))

        TopTabs.forEach { tab ->
            val selected = tab.screen == activeTab
            val shape = RoundedCornerShape(CjrRadius.Default)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = CjrSpacing.Sm)
                    .height(44.dp)
                    .clip(shape)
                    .background(if (selected) CjrColors.SurfaceActive else CjrColors.Surface)
                    .clickable { onSelect(tab.screen) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center,
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .background(CjrColors.Accent),
                    )
                } else if (expanded) {
                    Spacer(Modifier.width(3.dp))
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = if (expanded) CjrSpacing.Md else 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (expanded) Arrangement.spacedBy(CjrSpacing.Md) else Arrangement.Center,
                ) {
                    Icon(
                        imageVector = if (selected) tab.iconFill else tab.iconRegular,
                        contentDescription = stringResource(tab.labelRes),
                        tint = if (selected) CjrColors.Accent else CjrColors.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    if (expanded) {
                        Text(
                            text = stringResource(tab.labelRes),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) CjrColors.Accent else CjrColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** Navegação inferior flat (adaptação da Sidebar para telas compactas em retrato). */
@Composable
private fun CjrBottomNavBar(
    current: Screen,
    onSelect: (Screen) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CjrColors.Surface)
            .navigationBarsPadding(),
    ) {
        CjrDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopTabs.forEach { tab ->
                val selected = tab.screen == current
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (selected) CjrColors.SurfaceActive else CjrColors.Surface)
                        .clickable { onSelect(tab.screen) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(if (selected) CjrColors.Accent else CjrColors.Surface),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (selected) tab.iconFill else tab.iconRegular,
                            contentDescription = stringResource(tab.labelRes),
                            tint = if (selected) CjrColors.Accent else CjrColors.TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(tab.labelRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) CjrColors.Accent else CjrColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
