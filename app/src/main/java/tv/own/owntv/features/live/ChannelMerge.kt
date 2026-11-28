package tv.own.owntv.features.live

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tv.own.owntv.core.database.entity.ChannelEntity
import tv.own.owntv.core.database.entity.matchName
import tv.own.owntv.core.sports.ChannelFacets

/**
 * How Live TV lists show the versions of one channel (the same channel in FHD, HD and SD, or in two
 * playlists of the same category):
 * - [OFF]: every version is its own row, as the provider lists them;
 * - [BEST]: one row per channel, which plays the best picture; the others are in its Versions list;
 * - [ASK]: one row per channel, and OK asks which version to play.
 */
enum class MergeMode { OFF, BEST, ASK }

/** The merge setting, kept on the device. Read once at start-up by [init]. */
object ChannelMergeSetting {
    private var prefs: android.content.SharedPreferences? = null
    private val _mode = MutableStateFlow(MergeMode.BEST)
    val mode: StateFlow<MergeMode> = _mode.asStateFlow()

    fun init(context: Context) {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = p
        _mode.value = p.getString(KEY_MODE, null)
            ?.let { runCatching { MergeMode.valueOf(it) }.getOrNull() } ?: MergeMode.BEST
    }

    fun set(mode: MergeMode) {
        _mode.value = mode
        prefs?.edit()?.putString(KEY_MODE, mode.name)?.apply()
    }

    /** The next mode, for a row that steps through them with OK. */
    fun next(mode: MergeMode): MergeMode = MergeMode.entries[(mode.ordinal + 1) % MergeMode.entries.size]

    private const val PREFS_NAME = "live_channel_merge"
    private const val KEY_MODE = "mode"
}

/**
 * The merged view of one list. [versions] maps the row that stays to every version of it, the row
 * itself first, best picture first; [hidden] holds the versions folded into another row.
 */
data class MergedChannels(val versions: Map<Long, List<ChannelEntity>>, val hidden: Set<Long>) {
    /** How many versions the row [channelId] stands for; 1 when it has none. */
    fun countOf(channelId: Long): Int = versions[channelId]?.size ?: 1

    companion object {
        val EMPTY = MergedChannels(emptyMap(), emptySet())
    }
}

object ChannelMerger {
    /** Shorter keys match too much ("TV", "24"), as in core's ChannelVersionRules. */
    private const val MIN_KEY_LENGTH = 3

    /**
     * Folds the versions of each channel in [channels] into one row. Two channels are versions of one
     * another when their names agree once the country prefix and quality marks are gone, and they
     * name the same country (or none). The row that stays is the best picture, then the playlist that
     * comes first in [sourceOrder], then the provider's own order.
     */
    fun merge(channels: List<ChannelEntity>, sourceOrder: List<Long>): MergedChannels {
        val buckets = LinkedHashMap<Pair<String?, String>, MutableList<Pair<ChannelEntity, Int>>>()
        for (ch in channels) {
            val facets = ChannelFacets.of(ch.matchName)
            val key = facets.portableKey
            if (key.length < MIN_KEY_LENGTH) continue
            buckets.getOrPut(facets.country to key) { mutableListOf() } += ch to facets.qualityRank
        }
        val versions = HashMap<Long, List<ChannelEntity>>()
        val hidden = HashSet<Long>()
        for (bucket in buckets.values) {
            if (bucket.size < 2) continue
            val ordered = bucket.sortedWith(
                compareByDescending<Pair<ChannelEntity, Int>> { it.second }
                    .thenBy { sourceOrder.indexOf(it.first.sourceId).let { i -> if (i < 0) Int.MAX_VALUE else i } }
                    .thenBy { it.first.sortOrder },
            ).map { it.first }
            versions[ordered.first().id] = ordered
            ordered.drop(1).forEach { hidden += it.id }
        }
        return if (versions.isEmpty()) MergedChannels.EMPTY else MergedChannels(versions, hidden)
    }
}
