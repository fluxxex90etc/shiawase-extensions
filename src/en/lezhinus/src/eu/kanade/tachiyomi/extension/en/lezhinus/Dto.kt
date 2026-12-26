package eu.kanade.tachiyomi.extension.en.lezhinus

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// DTOs for api.lezhin.com / lezhinus.com/lz-api, verified live 2026-12-26.
// Every field has a default; key sets cover the full responses seen so the
// shared jsonInstance never meets an unknown key.

@Serializable
class RankingResponse(
    val code: Int = 0,
    val description: String = "",
    val data: List<RankingItem> = emptyList(),
    val hasNext: Boolean = false,
    val count: Int = 0,
)

@Serializable
class RankingItem(
    val id: Long = 0,
    val alias: String = "",
    val title: String = "",
    val artists: List<Artist> = emptyList(),
    val schedule: Schedule = Schedule(),
    val genres: List<String> = emptyList(),
    val updatedAt: Long = 0,
    val publishedAt: Long = 0,
    val newPublishedAt: Long = 0,
    val lastEpisodePublishedAt: Long = 0,
    val badges: String = "",
    val freedEpisodeSize: Int = 0,
    val contentsState: String = "",
    val currentRank: Int = 0,
    val viewCount: Long = 0,
    val viewCountIcon: String = "",
    val subscriptions: Long = 0,
    val print: Boolean = false,
    val isPrint: Boolean = false,
)

@Serializable
class Artist(
    val id: String = "",
    val name: String = "",
    val role: String = "",
    val email: String? = null,
)

@Serializable
class Schedule(
    val periods: List<String> = emptyList(),
    val anchor: Int = 0,
)

@Serializable
class SearchResponse(
    val code: Int = 0,
    val description: String = "",
    val data: SearchData = SearchData(),
)

@Serializable
class SearchData(
    val sections: List<SearchSection> = emptyList(),
)

@Serializable
class SearchSection(
    val title: String = "",
    val type: String = "",
    val items: List<SearchItem> = emptyList(),
)

@Serializable
class SearchItem(
    val publishedAt: Long = 0,
    val book: Boolean = false,
    val alias: String = "",
    val id: Long = 0,
    val type: String = "",
    val title: String = "",
    val adult: Boolean = false,
    val updatedAt: Long = 0,
    val authors: List<Author> = emptyList(),
)

@Serializable
class Author(
    val id: String = "",
    val name: String = "",
)

@Serializable
class PermissionResponse(
    val data: PermissionData? = null,
    val code: Int = 0,
    val description: String = "",
)

@Serializable
class PermissionData(
    val id: Long = 0,
    val alias: String = "",
    val updateAt: Long = 0,
    val episode: PermissionEpisode = PermissionEpisode(),
)

@Serializable
class PermissionEpisode(
    val id: Long = 0,
    val name: String = "",
    val coin: Int = 0,
    val type: String = "",
    val displayName: String = "",
    val freedAt: Long? = null,
    val openedAt: Long? = null,
    val isCollected: Boolean = false,
    val remainingTime: Long = 0,
    val firstCheckType: String? = null,
)

@Serializable
class MetadataResponse(
    val code: Int = 0,
    val description: String = "",
    val data: MetadataData = MetadataData(),
)

@Serializable
class MetadataData(
    val comic: ComicInfo = ComicInfo(),
    val episode: EpisodeInfo = EpisodeInfo(),
    val media: MediaInfo = MediaInfo(),
    val navigation: Navigation = Navigation(),
)

@Serializable
class ComicInfo(
    val id: Long = 0,
    val title: String = "",
    val alias: String = "",
    val tags: List<String> = emptyList(),
    val genres: List<GenreInfo> = emptyList(),
    val rating: String = "",
    val artists: List<Artist> = emptyList(),
    val updatedAt: Long = 0,
    val isAdult: Boolean = false,
    val isRevised: Boolean = false,
    val isCommentAllowed: Boolean = false,
)

@Serializable
class GenreInfo(
    val id: String = "",
    val name: String = "",
)

@Serializable
class EpisodeInfo(
    val id: Long = 0,
    val name: String = "",
    val seq: Int = 0,
    val displayName: String = "",
    val title: String = "",
    val type: String = "",
    val coin: Int = 0,
    val updatedAt: Long = 0,
    val freedAt: Long? = null,
    val openedAt: Long? = null,
)

@Serializable
class MediaInfo(
    val imageShuffle: Boolean = false,
    val isCuttoon: Boolean = false,
    val scrollView: List<MediaItem> = emptyList(),
    val pageView: List<MediaItem> = emptyList(),
    val top: MediaItem? = null,
    val bottom: MediaItem? = null,
)

@Serializable
class MediaItem(
    val width: Int = 0,
    val height: Int = 0,
    val mediaType: String = "",
    val path: String = "",
)

@Serializable
class Navigation(
    val nextEpisode: EpisodeInfo? = null,
    val prevEpisode: EpisodeInfo? = null,
)

@Serializable
class SignatureResponse(
    val code: Int = 0,
    val description: String = "",
    val data: SignatureData? = null,
)

@Serializable
class SignatureData(
    @SerialName("Policy") val policy: String = "",
    @SerialName("Signature") val signature: String = "",
    @SerialName("Key-Pair-Id") val keyPairId: String = "",
    val expiredAt: Long = 0,
    val now: Long = 0,
)
