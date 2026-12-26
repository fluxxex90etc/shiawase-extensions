package eu.kanade.tachiyomi.extension.en.lezhinus

import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import keiyoushi.annotation.Source
import keiyoushi.network.Fetch
import keiyoushi.network.get
import keiyoushi.network.rateLimit
import keiyoushi.source.KeiSource
import keiyoushi.source.SMangaUpdate
import keiyoushi.utils.parseAs
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

// LezhinUS (English). Free episodes only: the server itself decides access.
// Permanently free episodes return permission code 0 and a signed image URL
// without login (verified 2026-12-26); coin-locked and promo-free episodes
// return LOGIN_REQUIRED / 403 and surface as a clear locked message. No
// login, no coin bypass, no token forgery.
@Source
abstract class LezhinUS : KeiSource() {

    private val apiUrl = "https://api.lezhin.com"

    override fun OkHttpClient.Builder.configureClient(): OkHttpClient.Builder = rateLimit(3)

    override fun Headers.Builder.configureHeaders(): Headers.Builder = apply {
        set("X-LZ-Locale", "en-US")
        set("X-LZ-Country", "us")
        set("X-LZ-Adult", "2")
        set("X-LZ-AllowAdult", "true")
    }

    // ============================== Popular ===============================
    override suspend fun getPopularManga(page: Int): MangasPage = ranking("realtime", page)

    // =============================== Latest ===============================
    override suspend fun getLatestUpdates(page: Int): MangasPage = ranking("daily", page)

    private suspend fun ranking(rankType: String, page: Int): MangasPage {
        if (page > 1) return MangasPage(emptyList(), false)
        val url = "$apiUrl/v2/content-list/ranking".toHttpUrl().newBuilder()
            .addQueryParameter("rankType", rankType)
            .addQueryParameter("limit", "60")
            .addQueryParameter("store", "web")
            .addQueryParameter("platform", "web")
            .build()
        val res = client.get(url, Fetch.XHR).parseAs<RankingResponse>()
        return MangasPage(res.data.map { it.toSManga() }, false)
    }

    // =============================== Search ===============================
    override suspend fun getSearchMangaList(page: Int, query: String, filters: FilterList): MangasPage {
        if (page > 1) return MangasPage(emptyList(), false)
        if (query.isBlank()) return getPopularManga(1)
        val url = "$apiUrl/v2/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("store", "web")
            .addQueryParameter("platform", "web")
            .build()
        val res = client.get(url, Fetch.XHR).parseAs<SearchResponse>()
        val mangas = res.data.sections
            .filter { it.type == "comic" }
            .flatMap { it.items }
            .map { it.toSManga() }
        return MangasPage(mangas, false)
    }

    // ======================= Details and Chapters ==========================
    // The detail page embeds the comic object and the full episode list as
    // escaped JSON in the Next.js flight data.
    override suspend fun fetchMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        val html = client.get(baseUrl + manga.url, Fetch.DOCUMENT).body.string()
        val alias = manga.url.substringAfterLast("/")
        return SMangaUpdate(
            manga = parseDetails(html, manga),
            chapters = parseChapters(html, alias),
        )
    }

    override suspend fun getMangaByUrl(url: HttpUrl): SManga? {
        if (url.host != baseUrl.toHttpUrl().host) return null
        val alias = url.pathSegments.getOrNull(2)?.takeIf { it.isNotEmpty() } ?: return null
        if (url.pathSegments.getOrNull(1) != "comic") return null
        val targetUrl = "$baseUrl/en/comic/$alias"
        val html = client.get(targetUrl, Fetch.DOCUMENT).body.string()
        val manga = SManga.create().apply { setUrlWithoutDomain(targetUrl) }
        return parseDetails(html, manga)
    }

    private fun parseDetails(html: String, manga: SManga): SManga {
        val unescaped = html.replace("\\\"", "\"")
        val alias = manga.url.substringAfterLast("/")
        val comicId = Regex("\"alias\":\"$alias\"").find(unescaped)?.let { match ->
            Regex("\"id\":(\\d+)").findAll(unescaped.substring(0, match.range.first)).lastOrNull()?.groupValues?.get(1)
        }
        return manga.apply {
            title = unescaped.stringField("title") ?: title
            thumbnail_url = comicId?.let { "https://ccdn.lezhin.com/v2/comics/$it/images/tall.jpg?width=420" }
            description = unescaped.stringField("synopsis")?.unescapeJson()
            author = Regex("\"artists\":\\[\\{\"id\":\"[^\"]*\",\"name\":\"([^\"]*)\"")
                .find(unescaped)?.groupValues?.get(1)
            genre = Regex("\"genres\":\\[\"([^\"]*)\"\\]").find(unescaped)?.groupValues?.get(1)
                ?.replaceFirstChar { it.uppercase() }
            status = when (unescaped.stringField("state")) {
                "completed" -> SManga.COMPLETED
                "scheduled", "ongoing" -> SManga.ONGOING
                else -> SManga.UNKNOWN
            }
        }
    }

    private fun parseChapters(html: String, alias: String): List<SChapter> {
        val unescaped = html.replace("\\\"", "\"")
        val start = unescaped.indexOf("\"episodes\":[")
        if (start < 0) return emptyList()
        val section = unescaped.substring(start)
        val now = System.currentTimeMillis()
        return episodeRegex.findAll(section).map { match ->
            val name = match.groupValues[2]
            val freedAt = match.groupValues[4].toLongOrNull()
            val free = freedAt != null && freedAt <= now
            SChapter.create().apply {
                setUrlWithoutDomain("/en/comic/$alias/$name")
                this.name = match.groupValues[6].ifEmpty { "Episode $name" } +
                    if (free) "" else " 🔒"
                chapter_number = match.groupValues[3].toFloatOrNull() ?: -1f
                date_upload = match.groupValues[5].toLongOrNull() ?: 0L
            }
        }.distinctBy { it.url }.toList()
    }

    // =============================== Pages ================================
    // Permission first: only episodes the server opens without login get
    // pages. Locked episodes fail cleanly instead of returning fake pages.
    override suspend fun getPageList(chapter: SChapter): List<Page> {
        val segments = chapter.url.split("/").filter { it.isNotEmpty() }
        val alias = segments.getOrNull(2) ?: throw Exception("URL episode tidak valid")
        val episodeName = segments.getOrNull(3) ?: throw Exception("URL episode tidak valid")

        val permissionUrl = "$baseUrl/lz-api/contents/v3/$alias/episodes/$episodeName".toHttpUrl().newBuilder()
            .addQueryParameter("referrerViewType", "DIRECT")
            .addQueryParameter("objectType", "comic")
            .build()
        val permission = client.get(permissionUrl, Fetch.XHR).parseAs<PermissionResponse>()
        val permissionData = permission.data
        if (permission.code != 0 || permissionData == null) {
            throw Exception("Episode terkunci koin / perlu login di LezhinUS")
        }

        val metadata = client.get(
            "$apiUrl/v2/viewer/comics/$alias/episodes/$episodeName/metadata",
            Fetch.XHR,
        ).parseAs<MetadataResponse>()
        val scrolls = metadata.data.media.scrollView.ifEmpty { metadata.data.media.pageView }
        if (scrolls.isEmpty()) throw Exception("Episode terkunci koin / perlu login di LezhinUS")

        val signatureUrl = "$baseUrl/lz-api/v2/cloudfront/signed-url/generate".toHttpUrl().newBuilder()
            .addQueryParameter("contentId", permissionData.id.toString())
            .addQueryParameter("episodeId", permissionData.episode.id.toString())
            .addQueryParameter("q", "40")
            .addQueryParameter("purchased", "false")
            .build()
        val signature = client.get(signatureUrl, Fetch.XHR).parseAs<SignatureResponse>()
        val sig = signature.data ?: throw Exception("Episode terkunci koin / perlu login di LezhinUS")

        return scrolls.mapIndexed { i, item ->
            val imageUrl = "https://rcdn.lezhin.com/v2${item.path}".toHttpUrl().newBuilder()
                .addQueryParameter("purchased", "false")
                .addQueryParameter("q", "40")
                .addQueryParameter("Policy", sig.policy)
                .addQueryParameter("Signature", sig.signature)
                .addQueryParameter("Key-Pair-Id", sig.keyPairId)
                .build()
                .toString()
            Page(i, baseUrl + chapter.url, imageUrl = imageUrl)
        }
    }

    // ============================= Utilities ==============================
    private fun String.stringField(key: String): String? =
        Regex("\"$key\":\"([^\"]*)\"").find(this)?.groupValues?.get(1)

    private fun String.unescapeJson(): String = replace("\\n", "\n").replace("\\\"", "\"").replace("\\\\", "\\")

    private fun RankingItem.toSManga(): SManga = SManga.create().apply {
        title = this@toSManga.title
        setUrlWithoutDomain("/en/comic/$alias")
        thumbnail_url = "https://ccdn.lezhin.com/v2/comics/$id/images/tall.jpg?width=420"
        author = artists.joinToString { it.name }.takeIf { it.isNotEmpty() }
        genre = genres.joinToString { it.replaceFirstChar { c -> c.uppercase() } }.takeIf { it.isNotEmpty() }
        status = when (contentsState) {
            "completed" -> SManga.COMPLETED
            "scheduled", "ongoing" -> SManga.ONGOING
            else -> SManga.UNKNOWN
        }
    }

    private fun SearchItem.toSManga(): SManga = SManga.create().apply {
        title = this@toSManga.title
        setUrlWithoutDomain("/en/comic/$alias")
        thumbnail_url = "https://ccdn.lezhin.com/v2/comics/$id/images/tall.jpg?width=420"
        author = authors.joinToString { it.name }.takeIf { it.isNotEmpty() }
    }

    private companion object {
        // Episode objects in the detail flight data, newest first:
        // {"id":...,"name":"01","seq":1,"coin":20,...,"freedAt":...,
        //  "publishedAt":...,"display":{"displayName":"01","title":"Episode 1",...}}
        val episodeRegex = Regex(
            "\\{\"id\":(\\d+),\"name\":\"([^\"]*)\",\"seq\":(\\d+),\"coin\":\\d+,\"badge\":\"[^\"]*\"[^{]*?" +
                "(?:\"freedAt\":(\\d+),)?(?:\"openedAt\":\\d+,)?\"publishedAt\":(\\d+)," +
                "\"display\":\\{\"displayName\":\"[^\"]*\"," +
                "\"title\":\"([^\"]*)\"",
        )
    }
}
