package tv.own.owntv.features.live

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import org.koin.compose.koinInject
import tv.own.owntv.R
import tv.own.owntv.core.database.entity.ChannelEntity
import tv.own.owntv.core.live.ChannelVersion
import tv.own.owntv.core.live.ChannelVersions
import tv.own.owntv.core.live.ProviderTags
import tv.own.owntv.ui.stage.StageButton
import tv.own.owntv.ui.stage.StagePopup
import tv.own.owntv.ui.stage.StagePopupOption
import tv.own.owntv.ui.stage.StageTag
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.stageText

/**
 * Every version of [channel] — other qualities, categories and playlists — best first, to pick one to
 * watch; and, under them, how Live TV lists show versions ([ChannelMergeSetting]).
 */
@Composable
internal fun ChannelVersionsDialog(
    channel: ChannelEntity,
    playingId: Long?,
    onPick: (ChannelEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    val channelVersions = koinInject<ChannelVersions>()
    val versions by produceState<List<ChannelVersion>?>(null, channel.id) {
        value = try {
            channelVersions.of(channel)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }
    val mode by ChannelMergeSetting.mode.collectAsStateWithLifecycle()
    val firstFocus = remember { FocusRequester() }
    val list = versions
    val hasChoices = list != null && list.size > 1
    LaunchedEffect(list != null) {
        kotlinx.coroutines.delay(80)
        runCatching { firstFocus.requestFocus() }
    }
    val separator = stringResource(R.string.settings_sources_details_separator)
    val playing = stringResource(R.string.live_versions_playing)

    StagePopup(
        onDismiss = onDismiss,
        title = stringResource(R.string.live_versions_title, ProviderTags.parse(channel.name).name),
        body = stringResource(R.string.live_versions_body),
        buttons = {
            StageButton(stringResource(R.string.common_done), onClick = onDismiss, height = 56.mpx, textSize = 19, tinted = true)
        },
    ) {
        when {
            list == null -> Text(stringResource(R.string.live_versions_loading), style = stageText(19, 500), color = StageColors.Muted)
            !hasChoices -> Text(stringResource(R.string.live_versions_none), style = stageText(19, 500), color = StageColors.Muted)
            else -> list.orEmpty().forEachIndexed { index, v ->
                StagePopupOption(
                    title = v.name,
                    subtitle = listOfNotNull(v.categoryName, v.playlistName).joinToString(separator).ifBlank { null },
                    onClick = { onPick(v.channel) },
                    modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                    chosen = v.channel.id == playingId,
                    trailing = {
                        v.tags.forEach { StageTag(it) }
                        if (v.channel.id == playingId) StageTag(playing)
                    },
                )
            }
        }
        StagePopupOption(
            title = stringResource(R.string.live_versions_merge),
            value = mergeModeLabel(mode),
            onClick = { ChannelMergeSetting.set(ChannelMergeSetting.next(mode)) },
            modifier = if (hasChoices) Modifier else Modifier.focusRequester(firstFocus),
        )
    }
}

@Composable
internal fun mergeModeLabel(mode: MergeMode): String = stringResource(
    when (mode) {
        MergeMode.OFF -> R.string.live_merge_off
        MergeMode.BEST -> R.string.live_merge_best
        MergeMode.ASK -> R.string.live_merge_ask
    },
)
