package com.example.vr180.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.vr180.R
import com.example.vr180.data.ProfileStore
import com.example.vr180.model.SmbConnection
import com.example.vr180.model.SmbProfile
import com.example.vr180.smb.LocalNetworkPermission
import com.example.vr180.smb.SmbDiscovery
import com.example.vr180.ui.theme.CjrColors
import com.example.vr180.ui.theme.CjrDivider
import com.example.vr180.ui.theme.CjrFonts
import com.example.vr180.ui.theme.CjrGhostButton
import com.example.vr180.ui.theme.CjrPrimaryButton
import com.example.vr180.ui.theme.CjrSecondaryButton
import com.example.vr180.ui.theme.CjrSpacing
import com.example.vr180.ui.theme.CjrStatusBanner
import com.example.vr180.ui.theme.CjrSurfaceCard
import com.example.vr180.ui.theme.CjrTextField
import com.example.vr180.ui.theme.PhosphorIcons
import kotlinx.coroutines.delay
import java.util.UUID

/** 搜尋區網最多等幾秒：mDNS 回應通常一兩秒內就到。 */
private const val SEARCH_MS = 8_000L

/** 新增或修改一組 NAS 連線。profileId 為 null 是新增。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmbEditScreen(store: ProfileStore, profileId: String?, onDone: () -> Unit) {
    val context = LocalContext.current
    val existing = remember(profileId) { store.loadSmbProfiles().firstOrNull { it.id == profileId } }
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var host by remember { mutableStateOf(existing?.conn?.host.orEmpty()) }
    var share by remember { mutableStateOf(existing?.conn?.share.orEmpty()) }
    var user by remember { mutableStateOf(existing?.conn?.user.orEmpty()) }
    var pass by remember { mutableStateOf(existing?.conn?.password.orEmpty()) }

    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val found = remember { mutableStateListOf<SmbDiscovery.Found>() }

    // 搜尋只在這段期間進行：時間到、離開畫面都會停止
    if (searching) {
        DisposableEffect(Unit) {
            val d = SmbDiscovery(context) { found += it }
            d.start()
            onDispose { d.stop() }
        }
        LaunchedEffect(Unit) {
            delay(SEARCH_MS)
            searching = false
            searched = true
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) { found.clear(); searching = true }
        else error = context.getString(R.string.ui_home_permission_needed)
    }

    fun save() {
        val list = store.loadSmbProfiles()
        val p = SmbProfile(
            id = existing?.id ?: UUID.randomUUID().toString(),
            name = name.trim(),
            // 網域沒有輸入欄：保留手動寫進檔案的值
            conn = SmbConnection(host.trim(), share.trim(), user, pass, existing?.conn?.domain.orEmpty()),
        )
        store.saveSmbProfiles(if (existing == null) list + p else list.map { if (it.id == p.id) p else it })
        onDone()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(CjrSpacing.Lg),
        verticalArrangement = Arrangement.spacedBy(CjrSpacing.Md),
    ) {
        CjrSecondaryButton(
            text = stringResource(if (searching) R.string.ui_smb_searching else R.string.ui_smb_search),
            icon = PhosphorIcons.MagnifyingGlass,
            enabled = !searching,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                error = null
                if (LocalNetworkPermission.granted(context)) { found.clear(); searching = true }
                else permissionLauncher.launch(LocalNetworkPermission.NAME)
            },
        )

        if (found.isNotEmpty()) {
            CjrSurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(0.dp),
            ) {
                found.forEachIndexed { idx, f ->
                    if (idx > 0) CjrDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { host = f.ip }
                            .padding(horizontal = CjrSpacing.Lg, vertical = CjrSpacing.Md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Md),
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.HardDrivesRegular,
                            contentDescription = null,
                            tint = CjrColors.Accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = f.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CjrColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = f.ip,
                            style = CjrFonts.MonoSmall,
                            color = CjrColors.Accent,
                        )
                    }
                }
            }
        }

        if (searched && !searching && found.isEmpty()) {
            Text(
                text = stringResource(R.string.ui_smb_found_none),
                style = MaterialTheme.typography.bodySmall,
                color = CjrColors.TextSecondary,
            )
        }
        error?.let { CjrStatusBanner(message = it, isError = true) }

        CjrTextField(
            value = host,
            onValueChange = { host = it.trim() },
            label = stringResource(R.string.ui_home_host),
            monospace = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        CjrTextField(
            value = share,
            onValueChange = { share = it.trim() },
            label = stringResource(R.string.ui_home_share),
            monospace = true,
        )
        CjrTextField(
            value = user,
            onValueChange = { user = it },
            label = stringResource(R.string.ui_home_user),
        )
        CjrTextField(
            value = pass,
            onValueChange = { pass = it },
            label = stringResource(R.string.ui_home_password),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        CjrTextField(
            value = name,
            onValueChange = { name = it },
            label = stringResource(R.string.ui_smb_name),
        )

        FlowRow(
            modifier = Modifier.padding(top = CjrSpacing.Xs),
            horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
            verticalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
        ) {
            CjrPrimaryButton(
                text = stringResource(R.string.ui_save),
                enabled = host.isNotBlank() && share.isNotBlank(),
                onClick = { save() },
            )
            if (existing != null) {
                CjrGhostButton(
                    text = stringResource(R.string.ui_delete),
                    icon = PhosphorIcons.Trash,
                    contentColor = CjrColors.Error,
                    onClick = {
                        store.saveSmbProfiles(store.loadSmbProfiles().filter { it.id != existing.id })
                        onDone()
                    },
                )
            }
        }
    }
}
