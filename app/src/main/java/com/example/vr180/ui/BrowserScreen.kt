package com.example.vr180.ui

import android.content.Intent
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.vr180.PlayerActivity
import com.example.vr180.R
import com.example.vr180.data.ProfileStore
import com.example.vr180.data.ProfileStore.BrowseOptions
import com.example.vr180.data.ProfileStore.BrowseSort
import com.example.vr180.player.Playlist
import com.example.vr180.source.FileSource
import com.example.vr180.source.FsEntry
import com.example.vr180.source.ORIGINAL_LABEL
import com.example.vr180.source.parseVariant
import com.example.vr180.source.variantRank
import com.example.vr180.ui.theme.CjrBadge
import com.example.vr180.ui.theme.CjrChip
import com.example.vr180.ui.theme.CjrColors
import com.example.vr180.ui.theme.CjrDivider
import com.example.vr180.ui.theme.CjrFonts
import com.example.vr180.ui.theme.CjrPrimaryButton
import com.example.vr180.ui.theme.CjrSecondaryButton
import com.example.vr180.ui.theme.CjrSpacing
import com.example.vr180.ui.theme.CjrStatusBanner
import com.example.vr180.ui.theme.PhosphorIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

private val VIDEO_EXT = setOf("mp4", "mkv", "mov", "m4v", "ts", "webm")

/** 「包含子資料夾」往下最多幾層：NAS 每層都要一次網路請求，太深會很慢。 */
private const val MAX_DEPTH = 3

/** 「隱藏小檔」的門檻：VR180 正片幾乎都大於這個大小，小檔多半是預覽或片段。 */
private const val SMALL_BYTES = 50L * 1024 * 1024

/** 掃到的一個影片檔，以及它所在的資料夾。dirPath 是相對於目前位置的路徑，空字串代表就在這一層。 */
private class Found(val entry: FsEntry, val dirId: String, val dirPath: String)

private sealed class ListRow {
    data class Dir(val entry: FsEntry) : ListRow()

    /** variants：(標籤, 檔案)，解析度高→低。 */
    data class Video(
        val base: String,
        val dirId: String,
        val dirPath: String,
        val variants: List<Pair<String, FsEntry>>,
    ) : ListRow() {
        val modifiedMs = variants.maxOf { it.second.modifiedMs }
        val size = variants.maxOf { it.second.size }
    }
}

/** 掃描結果（還沒排序、還沒過濾）：排序與「隱藏小檔」在記憶體裡套用，改選項不必重新掃 NAS。 */
private class Scan(val dirs: List<FsEntry>, val videos: List<Found>, val skippedDirs: Int)

private class Listing(val rows: List<ListRow>, val skippedDirs: Int)

private fun Scan.toListing(opt: BrowseOptions): Listing {
    val shown = if (opt.hideSmall) videos.filter { it.entry.size !in 0 until SMALL_BYTES } else videos
    val dirRows = dirs.sortedBy { it.name.lowercase() }.map { ListRow.Dir(it) }
    return Listing(dirRows + group(shown, opt.sort, opt.descending), skippedDirs)
}

private fun isVideo(e: FsEntry) = !e.isDir && e.name.substringAfterLast('.', "").lowercase() in VIDEO_EXT

/** 列出目前資料夾；包含子資料夾時往下掃 MAX_DEPTH 層，讀不到的子資料夾略過並計數。 */
private fun CoroutineScope.scan(
    source: FileSource, dirId: String, includeSubfolders: Boolean, onProgress: (Int) -> Unit,
): Scan {
    val found = ArrayList<Found>()
    val dirs = ArrayList<FsEntry>()
    var skipped = 0
    var scanned = 0
    val queue = ArrayDeque<Triple<String, String, Int>>()   // (資料夾 id, 相對路徑, 深度)
    queue.add(Triple(dirId, "", 0))
    while (queue.isNotEmpty()) {
        ensureActive()
        val (id, path, depth) = queue.removeFirst()
        // 目前這一層讀不到要報錯；子資料夾讀不到（權限、斷線）就略過，不讓整份清單失敗
        val entries = if (depth == 0) source.list(id) else runCatching { source.list(id) }.getOrNull()
        if (entries == null) { skipped++; continue }
        ensureActive()
        onProgress(++scanned)
        for (e in entries) {
            when {
                e.isDir && !includeSubfolders -> dirs += e
                e.isDir -> if (depth < MAX_DEPTH) {
                    queue.add(Triple(e.id, if (path.isEmpty()) e.name else "$path/${e.name}", depth + 1))
                }
                isVideo(e) -> found += Found(e, id, path)
            }
        }
    }
    return Scan(dirs, found, skipped)
}

private fun group(found: List<Found>, sort: BrowseSort, descending: Boolean): List<ListRow.Video> {
    val videos = found
        .map { f ->
            val (base, label) = parseVariant(f.entry.name.substringBeforeLast('.'))
            Triple(base, label, f)
        }
        // 不同資料夾的同名影片是不同影片
        .groupBy { (base, _, f) -> f.dirId to base }
        .map { (key, list) ->
            val f = list.first().third
            ListRow.Video(
                base = key.second, dirId = f.dirId, dirPath = f.dirPath,
                variants = list.sortedByDescending { variantRank(it.second) }.map { it.second to it.third.entry },
            )
        }
    val ascending = when (sort) {
        BrowseSort.NAME -> videos.sortedWith(compareBy({ it.base.lowercase() }, { it.dirPath.lowercase() }))
        BrowseSort.DATE -> videos.sortedBy { it.modifiedMs }
        BrowseSort.SIZE -> videos.sortedBy { it.size }
    }
    return if (descending) ascending.reversed() else ascending
}

private fun ListRow.Video.toPlaylistItem(source: FileSource) = Playlist.Item(
    uris = variants.map { source.playUri(it.second) },
    labels = variants.map { it.first },
    sidecar = source.sidecar(dirId, base).encode(),
    title = base,
)

private fun formatDate(ms: Long): String? =
    if (ms <= 0) null else Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toString()

private fun formatSize(bytes: Long): String? = when {
    bytes < 0 -> null
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    else -> "%.0f MB".format(bytes / (1L shl 20).toDouble())
}

/** NAS 與本機資料夾共用的瀏覽畫面。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrowserScreen(source: FileSource, store: ProfileStore) {
    val context = LocalContext.current
    // 目前位置的堆疊：(顯示名稱, 資料夾 id)
    var stack by remember(source) { mutableStateOf(listOf("" to source.rootId)) }
    var opt by remember { mutableStateOf(store.loadBrowseOptions()) }
    var scanResult by remember { mutableStateOf(Scan(emptyList(), emptyList(), 0)) }
    var loading by remember { mutableStateOf(true) }
    var scanned by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var lastOpen by remember { mutableLongStateOf(0L) }
    val dirId = stack.last().second
    val folder = remember(source, dirId) { source.folderKey(dirId) }
    val flat = opt.isFlat(folder)

    fun update(o: BrowseOptions) { opt = o; store.saveBrowseOptions(o) }

    // 系統返回鍵／手勢：先退回上一層資料夾，到最上層才回首頁
    BackHandler(enabled = stack.size > 1) { stack = stack.dropLast(1) }

    val listing = remember(scanResult, opt.sort, opt.descending, opt.hideSmall) { scanResult.toListing(opt) }

    // 只有「包含子資料夾」會改變要讀哪些資料夾；排序與隱藏小檔不重新掃描
    LaunchedEffect(source, dirId, reload, flat) {
        loading = true; error = null; scanned = 0
        // 掃描中換資料夾或改選項時，舊的掃描會被取消：取消要往外丟，不能當成讀取失敗顯示
        try {
            scanResult = withContext(Dispatchers.IO) { scan(source, dirId, flat) { scanned = it } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = friendlyError(context, e)
        }
        loading = false
    }

    Column(Modifier.fillMaxSize()) {
        // 路徑與過濾工具列（使用 Surface + FlowRow，任意螢幕寬度下都不重疊）
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(CjrColors.Surface)
                .padding(horizontal = CjrSpacing.Lg, vertical = CjrSpacing.Md),
            verticalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
        ) {
            Text(
                text = (listOf(source.label) + stack.drop(1).map { it.first }).joinToString(" / "),
                style = CjrFonts.MonoSmall,
                color = CjrColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.ui_browser_sort),
                    style = MaterialTheme.typography.bodySmall,
                    color = CjrColors.TextSecondary,
                )
                listOf(
                    BrowseSort.NAME to R.string.ui_sort_name,
                    BrowseSort.DATE to R.string.ui_sort_date,
                    BrowseSort.SIZE to R.string.ui_sort_size,
                ).forEach { (s, labelRes) ->
                    val label = stringResource(labelRes)
                    val selected = opt.sort == s
                    // 再點一次已選的排序就切換升降；換排序時用那種排序的預設方向
                    CjrChip(
                        label = label,
                        selected = selected,
                        trailingIcon = if (selected) {
                            if (opt.descending) PhosphorIcons.ArrowDown else PhosphorIcons.ArrowUp
                        } else null,
                        onClick = {
                            update(
                                if (selected) opt.copy(descending = !opt.descending)
                                else opt.copy(sort = s, descending = s.defaultDescending),
                            )
                        },
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
            ) {
                CjrChip(
                    label = stringResource(R.string.ui_browser_include_subfolders),
                    selected = flat,
                    onClick = { update(opt.withFlat(folder, !flat)) },
                )
                CjrChip(
                    label = stringResource(R.string.ui_browser_hide_small),
                    selected = opt.hideSmall,
                    onClick = { update(opt.copy(hideSmall = !opt.hideSmall)) },
                )
            }
        }
        CjrDivider()

        when {
            loading -> Column(
                modifier = Modifier.fillMaxWidth().padding(CjrSpacing.Xxl),
                verticalArrangement = Arrangement.spacedBy(CjrSpacing.Md),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator(
                    color = CjrColors.Accent,
                    trackColor = CjrColors.SurfaceElevated,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(28.dp),
                )
                if (flat && scanned > 0) {
                    Text(
                        text = stringResource(R.string.ui_browser_scanned, scanned),
                        style = CjrFonts.MonoSmall,
                        color = CjrColors.TextSecondary,
                    )
                }
            }

            error != null -> Column(
                modifier = Modifier.padding(CjrSpacing.Lg),
                verticalArrangement = Arrangement.spacedBy(CjrSpacing.Md),
            ) {
                CjrStatusBanner(
                    message = stringResource(R.string.ui_browser_load_failed, error.orEmpty()),
                    isError = true,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
                    verticalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
                ) {
                    CjrPrimaryButton(
                        text = stringResource(R.string.ui_retry),
                        icon = PhosphorIcons.ArrowsClockwise,
                        onClick = { reload++ },
                    )
                    if (stack.size > 1) {
                        CjrSecondaryButton(
                            text = stringResource(R.string.ui_browser_up),
                            icon = PhosphorIcons.ArrowBendLeftUp,
                            onClick = { stack = stack.dropLast(1) },
                        )
                    }
                }
            }

            else -> LazyColumn(Modifier.fillMaxSize()) {
                if (stack.size > 1) item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { stack = stack.dropLast(1) }
                            .padding(horizontal = CjrSpacing.Lg, vertical = CjrSpacing.Md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Md),
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.ArrowBendLeftUp,
                            contentDescription = null,
                            tint = CjrColors.Accent,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.ui_browser_up),
                            style = MaterialTheme.typography.titleSmall,
                            color = CjrColors.TextPrimary,
                        )
                    }
                    CjrDivider()
                }
                if (listing.skippedDirs > 0) item {
                    CjrStatusBanner(
                        message = stringResource(R.string.ui_browser_skipped, listing.skippedDirs),
                        isError = true,
                        modifier = Modifier.padding(CjrSpacing.Lg),
                    )
                }
                if (listing.rows.none { it is ListRow.Video }) item {
                    Text(
                        text = stringResource(if (opt.hideSmall) R.string.ui_browser_empty_hidden else R.string.ui_browser_empty),
                        modifier = Modifier.padding(CjrSpacing.Lg),
                        style = MaterialTheme.typography.bodyMedium,
                        color = CjrColors.TextSecondary,
                    )
                }
                items(listing.rows) { row ->
                    when (row) {
                        is ListRow.Dir -> Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { stack = stack + (row.entry.name to row.entry.id) }
                                .padding(horizontal = CjrSpacing.Lg, vertical = CjrSpacing.Md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Md),
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.FolderRegular,
                                contentDescription = null,
                                tint = CjrColors.Accent,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = row.entry.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CjrColors.TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = PhosphorIcons.CaretRight,
                                contentDescription = null,
                                tint = CjrColors.TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }

                        is ListRow.Video -> {
                            val original = stringResource(R.string.ui_variant_original)
                            val meta = listOfNotNull(
                                formatDate(row.modifiedMs),
                                formatSize(row.size),
                            ).joinToString(" · ")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        // 連點兩下只開一個播放器
                                        val now = SystemClock.uptimeMillis()
                                        if (now - lastOpen < 1500) return@clickable
                                        lastOpen = now
                                        // 整份清單照畫面上的順序交給播放器，搖桿上下可以切到上一支／下一支
                                        val videos = listing.rows.filterIsInstance<ListRow.Video>()
                                        Playlist.items = videos.map { it.toPlaylistItem(source) }
                                        val item = row.toPlaylistItem(source)
                                        context.startActivity(Intent(context, PlayerActivity::class.java).apply {
                                            putStringArrayListExtra(PlayerActivity.EXTRA_URIS, ArrayList(item.uris))
                                            putStringArrayListExtra(PlayerActivity.EXTRA_LABELS, ArrayList(item.labels))
                                            putExtra(PlayerActivity.EXTRA_SIDECAR, item.sidecar)
                                            putExtra(PlayerActivity.EXTRA_TITLE, item.title)
                                            putExtra(PlayerActivity.EXTRA_PLAYLIST_INDEX, videos.indexOf(row))
                                        })
                                    }
                                    .padding(horizontal = CjrSpacing.Lg, vertical = CjrSpacing.Md),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Md),
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.FilmStripRegular,
                                    contentDescription = null,
                                    tint = CjrColors.TextSecondary,
                                    modifier = Modifier.padding(top = 2.dp).size(20.dp),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(CjrSpacing.Xs),
                                ) {
                                    Text(
                                        text = row.base,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = CjrColors.TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Xs),
                                        verticalArrangement = Arrangement.spacedBy(CjrSpacing.Xs),
                                        itemVerticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        row.variants.forEach { (label, _) ->
                                            val display = if (label == ORIGINAL_LABEL) original else label
                                            CjrBadge(text = display, accent = label != ORIGINAL_LABEL)
                                        }
                                        if (meta.isNotEmpty()) {
                                            Text(
                                                text = meta,
                                                style = CjrFonts.MonoSmall,
                                                color = CjrColors.TextSecondary,
                                                modifier = Modifier.padding(start = CjrSpacing.Xs),
                                            )
                                        }
                                    }
                                    if (row.dirPath.isNotEmpty()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Xs),
                                        ) {
                                            Icon(
                                                imageVector = PhosphorIcons.FolderRegular,
                                                contentDescription = null,
                                                tint = CjrColors.TextDisabled,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Text(
                                                text = row.dirPath,
                                                style = CjrFonts.MonoCaption,
                                                color = CjrColors.TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    CjrDivider()
                }
            }
        }
    }
}
