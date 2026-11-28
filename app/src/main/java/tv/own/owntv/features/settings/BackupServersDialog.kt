package tv.own.owntv.features.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.koinInject
import tv.own.owntv.R
import tv.own.owntv.core.database.entity.SourceEntity
import tv.own.owntv.core.network.BackupServerStore
import tv.own.owntv.core.network.ServerFailover
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.components.TextInputDialog
import tv.own.owntv.ui.stage.StageButton
import tv.own.owntv.ui.stage.StagePopup
import tv.own.owntv.ui.stage.StagePopupIcon
import tv.own.owntv.ui.stage.StagePopupOption
import tv.own.owntv.ui.stage.StageTag
import tv.own.owntv.ui.theme.mpx

/**
 * The backup servers of one Xtream playlist: its own server first, then the backups in the order they
 * are tried. Selecting a backup edits it (saved empty = removed); the last row adds one. The server the
 * app is on now carries an "In use" tag.
 */
@Composable
internal fun BackupServersDialog(source: SourceEntity, onDismiss: () -> Unit) {
    val store = koinInject<BackupServerStore>()
    val all by store.all.collectAsStateWithLifecycle()
    val backups = all[source.id].orEmpty()
    // null = no editor open; -1 = adding a new server; otherwise the index of the backup being edited.
    var editing by remember { mutableStateOf<Int?>(null) }
    val active = remember(all, editing) { ServerFailover.activeServer(source.id) }
    val main = ServerFailover.normalize(source.url)
    val inUse = stringResource(R.string.settings_backup_servers_in_use)
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(80)
        runCatching { firstFocus.requestFocus() }
    }

    StagePopup(
        onDismiss = onDismiss,
        title = stringResource(R.string.settings_backup_servers_title, source.name),
        body = stringResource(R.string.settings_backup_servers_body),
        buttons = {
            StageButton(stringResource(R.string.common_done), onClick = onDismiss, height = 56.mpx, textSize = 19, tinted = true)
        },
    ) {
        StagePopupOption(
            title = stringResource(R.string.settings_backup_servers_main),
            subtitle = source.url,
            onClick = {},
            modifier = Modifier.focusRequester(firstFocus),
            trailing = { if (backups.isNotEmpty() && (active == null || active == main)) StageTag(inUse) },
        )
        backups.forEachIndexed { index, url ->
            StagePopupOption(
                title = stringResource(R.string.settings_backup_servers_backup, index + 1),
                subtitle = url,
                onClick = { editing = index },
                trailing = { if (active == url) StageTag(inUse) },
            )
        }
        StagePopupOption(
            title = stringResource(R.string.settings_backup_servers_add),
            onClick = { editing = -1 },
            leading = { StagePopupIcon(OwnTVIcon.ADD) },
        )
    }

    editing?.let { index ->
        TextInputDialog(
            title = stringResource(R.string.settings_backup_servers_edit_title),
            initial = backups.getOrNull(index).orEmpty(),
            label = stringResource(R.string.settings_backup_servers_address),
            hint = stringResource(R.string.settings_backup_servers_hint),
            onConfirm = { text ->
                val list = backups.toMutableList()
                when {
                    index < 0 -> if (text.isNotBlank()) list += text
                    text.isBlank() -> list.removeAt(index)
                    else -> list[index] = text
                }
                store.set(source.id, list)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
}
