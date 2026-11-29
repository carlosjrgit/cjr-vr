package com.example.vr180.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.vr180.R
import com.example.vr180.data.ProfileStore
import com.example.vr180.model.SmbProfile
import com.example.vr180.smb.LocalNetworkPermission
import com.example.vr180.smb.SmbRepository
import com.example.vr180.source.FileSource
import com.example.vr180.source.LocalFileSource
import com.example.vr180.source.SmbFileSource
import com.example.vr180.ui.theme.CjrColors
import com.example.vr180.ui.theme.CjrFonts
import com.example.vr180.ui.theme.CjrIconButton
import com.example.vr180.ui.theme.CjrPrimaryButton
import com.example.vr180.ui.theme.CjrRadius
import com.example.vr180.ui.theme.CjrSecondaryButton
import com.example.vr180.ui.theme.CjrSectionHeader
import com.example.vr180.ui.theme.CjrSpacing
import com.example.vr180.ui.theme.CjrStatusBanner
import com.example.vr180.ui.theme.CjrSurfaceCard
import com.example.vr180.ui.theme.PhosphorIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 首頁：影片來源清單（NAS 連線與本機資料夾），點一下就開。editNas(null) 是新增。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(store: ProfileStore, editNas: (String?) -> Unit, openSource: (FileSource) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var profiles by remember { mutableStateOf(store.loadSmbProfiles()) }
    var folders by remember { mutableStateOf(store.loadFolders()) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<Pair<String, String>?>(null) }   // (來源 id, 訊息)
    var pending by remember { mutableStateOf<SmbProfile?>(null) }            // 等權限回來再連線的那一組

    fun connect(p: SmbProfile) {
        busyId = p.id; error = null
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    SmbRepository.configure(p.conn)
                    SmbRepository.list(p.conn.host, p.conn.share, "")
                }
            }
            busyId = null
            r.onSuccess { openSource(SmbFileSource(p.conn)) }
                .onFailure { error = p.id to context.getString(R.string.ui_home_connect_failed, friendlyError(context, it)) }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val p = pending
        pending = null
        if (p == null) return@rememberLauncherForActivityResult
        if (ok) connect(p) else error = p.id to context.getString(R.string.ui_home_permission_needed)
    }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val cr = context.contentResolver
            // 盡量取得讀寫權限（寫入場景校正檔用）；唯讀的位置就只拿讀取權限
            runCatching {
                cr.takePersistableUriPermission(uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }.recoverCatching { cr.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val f = ProfileStore.LocalFolder(uri.toString(), LocalFileSource.displayName(context, uri))
            store.saveFolders(folders.filter { it.uri != f.uri } + f)
            folders = store.loadFolders()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(CjrSpacing.Lg),
        verticalArrangement = Arrangement.spacedBy(CjrSpacing.Md),
    ) {
        CjrSectionHeader(title = stringResource(R.string.ui_home_sources_title))

        if (profiles.isEmpty() && folders.isEmpty()) {
            CjrSurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = CjrColors.Surface,
                contentPadding = PaddingValues(CjrSpacing.Xxl),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
                ) {
                    Icon(
                        imageVector = PhosphorIcons.FolderRegular,
                        contentDescription = null,
                        tint = CjrColors.TextDisabled,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(
                        text = stringResource(R.string.ui_home_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = CjrColors.TextSecondary,
                    )
                }
            }
        }

        profiles.forEach { p ->
            SourceRow(
                icon = PhosphorIcons.HardDrivesRegular,
                title = p.label,
                detail = when {
                    busyId == p.id -> stringResource(R.string.ui_home_connecting)
                    p.name.isBlank() -> p.conn.user.ifBlank { stringResource(R.string.ui_home_guest) }
                    else -> "\\\\${p.conn.host}\\${p.conn.share} · " +
                        p.conn.user.ifBlank { stringResource(R.string.ui_home_guest) }
                },
                detailMono = busyId != p.id && p.name.isNotBlank(),
                busy = busyId == p.id,
                error = error?.takeIf { it.first == p.id }?.second,
                enabled = busyId == null,
                onClick = {
                    if (LocalNetworkPermission.granted(context)) connect(p)
                    else { pending = p; permissionLauncher.launch(LocalNetworkPermission.NAME) }
                },
                menu = listOf(
                    Triple(PhosphorIcons.PencilSimple, stringResource(R.string.ui_edit)) { editNas(p.id) },
                    Triple(PhosphorIcons.Trash, stringResource(R.string.ui_delete)) {
                        store.saveSmbProfiles(profiles.filter { it.id != p.id })
                        profiles = store.loadSmbProfiles()
                    },
                ),
            )
        }

        folders.forEach { f ->
            SourceRow(
                icon = PhosphorIcons.FolderRegular,
                title = f.name,
                detail = stringResource(R.string.ui_home_local),
                detailMono = false,
                busy = false,
                error = null,
                enabled = busyId == null,
                onClick = { openSource(LocalFileSource(context, Uri.parse(f.uri), f.name)) },
                menu = listOf(
                    Triple(PhosphorIcons.Trash, stringResource(R.string.ui_remove)) {
                        runCatching {
                            context.contentResolver.releasePersistableUriPermission(
                                Uri.parse(f.uri),
                                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                            )
                        }
                        store.saveFolders(folders.filter { it.uri != f.uri })
                        folders = store.loadFolders()
                    },
                ),
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = CjrSpacing.Xs),
            horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
            verticalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
        ) {
            CjrPrimaryButton(
                text = stringResource(R.string.ui_home_add_folder),
                icon = PhosphorIcons.Plus,
                onClick = { pickFolder.launch(null) },
            )
            CjrSecondaryButton(
                text = stringResource(R.string.ui_home_add_nas),
                icon = PhosphorIcons.Plus,
                onClick = { editNas(null) },
            )
        }

        Text(
            text = stringResource(R.string.ui_home_local_hint),
            style = MaterialTheme.typography.bodySmall,
            color = CjrColors.TextSecondary,
        )
    }
}

/** 來源清單的一列：點一下開啟，長按或點擊右側選單鍵叫出操作選單。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SourceRow(
    icon: ImageVector,
    title: String,
    detail: String,
    detailMono: Boolean,
    busy: Boolean,
    error: String?,
    enabled: Boolean,
    onClick: () -> Unit,
    menu: List<Triple<ImageVector, String, () -> Unit>>,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(CjrRadius.Default)

    Box(modifier = Modifier.fillMaxWidth()) {
        CjrSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .combinedClickable(
                    enabled = enabled,
                    onClick = onClick,
                    onLongClick = { menuOpen = true },
                ),
            selected = busy,
            borderColor = when {
                error != null -> CjrColors.Error
                busy -> CjrColors.Accent
                else -> CjrColors.BorderSubtle
            },
            contentPadding = PaddingValues(CjrSpacing.Md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Md),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(shape)
                        .background(CjrColors.Surface)
                        .border(1.dp, CjrColors.BorderSubtle, shape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (busy) CjrColors.Accent else CjrColors.TextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (enabled || busy) CjrColors.TextPrimary else CjrColors.TextDisabled,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = detail,
                        style = if (detailMono) CjrFonts.MonoSmall else MaterialTheme.typography.bodySmall,
                        color = if (busy) CjrColors.Accent else CjrColors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Box {
                    CjrIconButton(
                        icon = PhosphorIcons.DotsThreeVertical,
                        contentDescription = stringResource(R.string.ui_edit),
                        enabled = enabled,
                        tint = CjrColors.TextSecondary,
                        iconSize = 18.dp,
                        onClick = { menuOpen = true },
                    )
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        containerColor = CjrColors.SurfaceElevated,
                        shape = RoundedCornerShape(CjrRadius.Default),
                    ) {
                        menu.forEach { (itemIcon, label, action) ->
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = itemIcon,
                                        contentDescription = null,
                                        tint = CjrColors.TextPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                text = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = CjrColors.TextPrimary,
                                    )
                                },
                                onClick = { menuOpen = false; action() },
                            )
                        }
                    }
                }
            }

            if (error != null) {
                CjrStatusBanner(
                    message = error,
                    isError = true,
                    modifier = Modifier.padding(top = CjrSpacing.Md),
                )
            }
        }
    }
}
