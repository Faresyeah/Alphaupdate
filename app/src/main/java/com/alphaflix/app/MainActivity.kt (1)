package com.alphaflix.app

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.google.android.material.button.MaterialButton
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors

/** Native Android catalog and navigation UI. */
class MainActivity : AppCompatActivity() {
    private val io = Executors.newFixedThreadPool(8)
    private lateinit var root: LinearLayout
    private lateinit var content: LinearLayout
    private var currentMode = "home"
    private var renderVersion = 0
    private var appUnlocked = false
    private var shouldLockOnResume = false
    private var lockDialogShowing = false
    private var pendingJoinIntent: Intent? = null
    private var pendingNotificationContentId = ""
    private var pendingNotificationContentType = ""
    private val favorites = LinkedHashMap<String, JSONObject>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        captureNotificationIntent(intent)
        if (!Session.isLoggedIn(this)) {
            val login = Intent(this, LoginActivity::class.java)
                .putExtra("notification_content_id", pendingNotificationContentId)
                .putExtra("notification_content_type", pendingNotificationContentType)
            intent.data?.let(login::setData)
            startActivity(login)
            finish()
            return
        }
        if (ProfileStore.all(this).isEmpty()) {
            ProfileStore.create(this, Session.username(this).ifBlank { "المستخدم" }, "🎬", false)
        }
        NotificationChannels.create(this)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1601)
        }
        buildNativeUi()
        loadLocalFavorites()
        if (ProfileStore.hasAppPin(this)) {
            pendingJoinIntent = intent
            root.visibility = View.INVISIBLE
            root.post { showAppLock() }
        } else {
            showAppContent()
            handleJoin(intent)
        }
    }

    private fun buildNativeUi() {
        setContentView(R.layout.activity_main)
        root = findViewById(R.id.nativeMainRoot)
        root.removeAllViews()
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.rgb(7, 11, 16))
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(12), dp(8))
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_logo_a)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        toolbar.addView(logo, LinearLayout.LayoutParams(dp(36), dp(36)))
        val title = text("AlphaFlix", 22f, Color.WHITE, true).apply {
            setPadding(dp(10), 0, 0, 0)
        }
        toolbar.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        toolbar.addView(iconButton("⌕", "بحث") { openSearch() })
        toolbar.addView(iconButton("☻", "الملفات الشخصية") { showProfiles() })
        toolbar.addView(iconButton("⚙", "الإعدادات") { startActivity(Intent(this, SettingsActivity::class.java)) })
        root.addView(toolbar)

        val navScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(dp(8), 0, dp(8), dp(8))
        }
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("الرئيسية" to "home", "أفلام" to "movies", "مسلسلات" to "series", "Top 10" to "top", "قائمتي" to "favorites").forEach { (label, mode) ->
            nav.addView(button(label) { showMode(mode) }, LinearLayout.LayoutParams(-2, dp(42)).apply { marginEnd = dp(6) })
        }
        navScroll.addView(nav)
        root.addView(navScroll)

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(6), dp(8), dp(8))
        }
        bottom.addView(button("غرفة مشاهدة") { showRoomDialog() }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(6) })
        bottom.addView(button("تحديث") { showMode(currentMode) }, LinearLayout.LayoutParams(0, dp(44), 1f))

        val scroller = ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(20))
        }
        scroller.addView(content)
        root.addView(scroller, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(bottom)
    }

    private fun showAppContent() {
        if (isFinishing) return
        appUnlocked = true
        root.visibility = View.VISIBLE
        showMode("home")
        dispatchPendingNotification()
    }

    private fun showMode(mode: String) {
        currentMode = mode
        val version = ++renderVersion
        content.removeAllViews()
        val heading = when (mode) {
            "movies" -> "الأفلام"
            "series" -> "المسلسلات"
            "top" -> "أفضل المحتوى"
            "favorites" -> "قائمتي"
            else -> "اكتشف المحتوى"
        }
        content.addView(text(heading, 24f, Color.WHITE, true).apply { setPadding(dp(16), dp(12), dp(16), dp(10)) })
        if (mode == "favorites") {
            loadCloudFavorites(version)
            showFavoriteItems(version)
            return
        }
        content.addView(text("جاري تحميل المحتوى…", 15f, Color.LTGRAY).apply { setPadding(dp(16), dp(12), dp(16), dp(12)) })
        io.execute {
            try {
                val sections = when (mode) {
                    "top" -> listOf("Top 10" to runCatching { fetchPosts(mapOf("action" to "top", "per_page" to "20")) }.getOrDefault(emptyList()))
                    "movies" -> listOf("أفلام" to runCatching { fetchPosts(mapOf("action" to "posts", "type" to "movie", "page" to "1", "per_page" to "48")) }.getOrDefault(emptyList()))
                    "series" -> listOf("مسلسلات" to runCatching { fetchPosts(mapOf("action" to "posts", "type" to "series", "page" to "1", "per_page" to "48")) }.getOrDefault(emptyList()))
                    else -> listOf(
                        "استمر في المشاهدة" to CompletableFuture.supplyAsync({ fetchContinueItems() }, io),
                        "اختيارات المحتوى" to CompletableFuture.supplyAsync({ fetchPosts(mapOf("action" to "posts", "type" to "all", "page" to "1", "per_page" to "24")) }, io),
                        "أحدث الأفلام" to CompletableFuture.supplyAsync({ fetchPosts(mapOf("action" to "posts", "type" to "movie", "page" to "1", "per_page" to "24")) }, io),
                        "المسلسلات" to CompletableFuture.supplyAsync({ fetchPosts(mapOf("action" to "posts", "type" to "series", "page" to "1", "per_page" to "24")) }, io),
                        "أنيمي" to CompletableFuture.supplyAsync({ fetchPosts(mapOf("action" to "posts", "search" to "انمي", "page" to "1", "per_page" to "16")) }, io),
                        "Top 10" to CompletableFuture.supplyAsync({ fetchPosts(mapOf("action" to "top", "per_page" to "10")) }, io)
                    ).map { (title, future) -> title to runCatching { future.get() }.getOrDefault(emptyList()) }
                }
                runOnUiThread {
                    if (!isFinishing && version == renderVersion) {
                        content.removeAllViews()
                        content.addView(text(heading, 24f, Color.WHITE, true).apply { setPadding(dp(16), dp(12), dp(16), dp(10)) })
                        val featured = sections.firstOrNull { it.first == "اختيارات المحتوى" }?.second.orEmpty()
                        if (mode == "home") featured.firstOrNull()?.let(::addHero)
                        sections.forEach { (sectionTitle, items) ->
                            val visibleItems = if (sectionTitle == "اختيارات المحتوى") recommend(items) else items
                            addSection(if (sectionTitle == "اختيارات المحتوى") "اختيارات لك" else sectionTitle, visibleItems)
                        }
                        if (mode == "movies" || mode == "series") addMoreButton(mode, 2)
                        if (sections.none { it.second.isNotEmpty() }) content.addView(text("ما قدرناش نحمّل المحتوى. تحقق من الاتصال وحاول ثانية.", 15f, Color.LTGRAY).apply { setPadding(dp(16), dp(20), dp(16), dp(20)) })
                        dispatchPendingNotification()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (!isFinishing && version == renderVersion) {
                        content.removeAllViews()
                        content.addView(text("تعذر تحميل المحتوى. تحقق من اتصال الإنترنت ثم اضغط تحديث.", 16f, Color.LTGRAY).apply { setPadding(dp(16), dp(24), dp(16), dp(24)) })
                    }
                }
            }
        }
    }

    private fun fetchPosts(params: Map<String, String>): List<JSONObject> {
        val response = ApiClient.get(params)
        val raw = response.optJSONArray("posts") ?: response.optJSONArray("_array") ?: JSONArray()
        val items = ArrayList<JSONObject>(raw.length())
        for (i in 0 until raw.length()) {
            val source = raw.optJSONObject(i) ?: continue
            val item = normalize(source)
            if (!KidsContentPolicy.isAllowed(this, item)) continue
            val id = item.optString("id")
            if (id.isNotBlank()) {
                items.add(item)
            }
        }
        return items
    }

    private fun fetchContinueItems(): List<JSONObject> {
        if (!Session.isLoggedIn(this)) return emptyList()
        return runCatching {
            val token = SupabaseClient.ensureSession(this)
            val userId = CloudDataSync.currentUserId(token)
            val rows = CloudDataSync.fetchWatchHistory(userId, ProfileStore.activeId(this), token)
            val items = ArrayList<JSONObject>()
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                val compositeId = row.optString("content_id")
                val realId = compositeId.substringBefore(':').ifBlank { compositeId }
                if (realId.isBlank() || row.optLong("position_ms") <= 0L) continue
                val item = JSONObject()
                    .put("id", realId)
                    .put("realid", realId)
                    .put("title", row.optString("title").ifBlank { realId })
                    .put("thumb", row.optString("poster"))
                    .put("is_series", row.optString("content_type") == "episode" || row.optString("content_type") == "series")
                    .put("meta", JSONObject())
                if (KidsContentPolicy.isAllowed(this, item)) items.add(item)
            }
            items.toList()
        }.getOrDefault(emptyList())
    }

    private fun normalize(source: JSONObject): JSONObject {
        val meta = source.optJSONObject("meta") ?: JSONObject()
        val title = source.optString("title")
        val series = source.optString("series_slug").isNotBlank() || source.optString("season_slug").isNotBlank() ||
            title.contains("مسلسل") || title.contains("الحلقة")
        val genres = meta.optJSONArray("genres") ?: source.optJSONArray("genres") ?: JSONArray()
        return JSONObject()
            .put("id", source.optString("id"))
            .put("realid", source.optString("realid").ifBlank { source.optString("id") })
            .put("title", title)
            .put("thumb", source.optString("thumbnail").ifBlank { source.optString("thumb") })
            .put("year", source.optString("release-year").ifBlank { meta.optString("year") })
            .put("rating", meta.optString("rating").ifBlank { source.optString("rating") })
            .put("story", meta.optString("story").ifBlank { source.optString("story") })
            .put("content_rating", firstValue(source, meta, "content_rating", "age_rating", "certification", "mpaa"))
            .put("age_rating", firstValue(source, meta, "age_rating", "content_rating", "certification", "mpaa"))
            .put("is_series", series)
            .put("series_slug", source.optString("series_slug"))
            .put("season_slug", source.optString("season_slug"))
            .put("genres", genres)
            .put("meta", meta)
    }

    private fun firstValue(post: JSONObject, meta: JSONObject, vararg keys: String): String {
        for (key in keys) {
            val value = post.optString(key).takeIf { it.isNotBlank() && it != "null" }
                ?: meta.optString(key).takeIf { it.isNotBlank() && it != "null" }
            if (!value.isNullOrBlank()) return value
        }
        return ""
    }

    private fun addSection(title: String, items: List<JSONObject>) {
        if (items.isEmpty()) return
        content.addView(text(title, 18f, Color.WHITE, true).apply { setPadding(dp(16), dp(16), dp(16), dp(8)) })
        val row = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity, RecyclerView.HORIZONTAL, false)
            adapter = PosterAdapter(items)
            isNestedScrollingEnabled = false
            setHasFixedSize(true)
            overScrollMode = View.OVER_SCROLL_NEVER
            setPadding(dp(12), dp(2), dp(12), dp(8))
            clipToPadding = false
        }
        content.addView(row, LinearLayout.LayoutParams(-1, dp(270)))
    }

    private fun addHero(item: JSONObject) {
        val hero = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(20, 27, 36))
            isClickable = true
            isFocusable = true
            setOnClickListener { showDetails(item) }
        }
        val image = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        hero.addView(image, FrameLayout.LayoutParams(-1, -1))
        loadPoster(item.optString("thumb"), image)
        val overlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM
            setPadding(dp(18), dp(18), dp(18), dp(16))
            setBackgroundColor(0xB9000000.toInt())
        }
        overlay.addView(text("اختيار اليوم", 12f, Color.LTGRAY, true))
        overlay.addView(text(item.optString("title"), 24f, Color.WHITE, true).apply {
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(4), 0, dp(4))
        })
        val descriptor = listOf(item.optString("year"), item.optString("rating").takeIf { it.isNotBlank() }?.let { "★ $it" }.orEmpty())
            .filter { it.isNotBlank() }.joinToString("  ·  ")
        if (descriptor.isNotBlank()) overlay.addView(text(descriptor, 13f, Color.LTGRAY))
        overlay.addView(button("التفاصيل والتشغيل") { showDetails(item) }.apply {
            setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(220, 24, 39)))
        }, LinearLayout.LayoutParams(-2, dp(44)).apply { topMargin = dp(10) })
        hero.addView(overlay, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        content.addView(hero, LinearLayout.LayoutParams(-1, dp(285)).apply {
            setMargins(dp(12), dp(8), dp(12), dp(8))
        })
    }

    private fun addMoreButton(mode: String, page: Int) {
        val more = button("عرض المزيد") { }
        more.setOnClickListener {
            more.isEnabled = false
            more.text = "جاري التحميل…"
            io.execute {
                val type = if (mode == "movies") "movie" else "series"
                val results = runCatching {
                    fetchPosts(mapOf("action" to "posts", "type" to type, "page" to page.toString(), "per_page" to "48"))
                }.getOrDefault(emptyList())
                runOnUiThread {
                    if (!isFinishing && currentMode == mode) {
                        content.removeView(more)
                        if (results.isEmpty()) content.addView(text("ما كاينش محتوى آخر حالياً.", 14f, Color.LTGRAY).apply { setPadding(dp(16), dp(8), dp(16), dp(8)) })
                        else {
                            addSection(if (mode == "movies") "أفلام إضافية" else "مسلسلات إضافية", results)
                            if (results.size >= 48) addMoreButton(mode, page + 1)
                        }
                    }
                }
            }
        }
        content.addView(more, LinearLayout.LayoutParams(-1, dp(48)).apply { setMargins(dp(16), dp(6), dp(16), dp(12)) })
    }

    private fun recommend(items: List<JSONObject>): List<JSONObject> {
        if (favorites.isEmpty()) return items
        val likedGenres = favorites.values.flatMap(::genresFor).map { it.lowercase() }.toSet()
        if (likedGenres.isEmpty()) return items
        return items.sortedByDescending { candidate -> genresFor(candidate).count { it.lowercase() in likedGenres } }
    }

    private fun genresFor(item: JSONObject): List<String> {
        val meta = item.optJSONObject("meta") ?: JSONObject()
        val genres = item.optJSONArray("genres") ?: meta.optJSONArray("genres") ?: return emptyList()
        return (0 until genres.length()).mapNotNull { index ->
            val value = genres.optString(index).trim()
            value.takeIf { it.isNotBlank() && it != "null" }
        }
    }

    private fun makeCard(item: JSONObject): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
            setBackgroundColor(Color.rgb(17, 23, 31))
            setPadding(dp(5), dp(5), dp(5), dp(7))
            setOnClickListener { showDetails(item) }
            setOnLongClickListener { toggleFavorite(item); true }
            contentDescription = item.optString("title")
        }
        val poster = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.rgb(28, 36, 46))
            contentDescription = item.optString("title")
        }
        card.addView(poster, LinearLayout.LayoutParams(-1, dp(178)))
        loadPoster(item.optString("thumb"), poster)
        val name = text(item.optString("title", "بدون عنوان"), 14f, Color.WHITE, true).apply {
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(4), dp(7), dp(4), dp(2))
        }
        card.addView(name)
        val info = listOf(item.optString("year"), item.optString("rating").let { if (it.isBlank()) "" else "★ $it" })
            .filter { it.isNotBlank() }.joinToString("  ·  ")
        if (info.isNotBlank()) card.addView(text(info, 12f, Color.LTGRAY).apply { setPadding(dp(4), 0, dp(4), 0) })
        return card
    }

    private fun loadPoster(url: String, image: ImageView) {
        if (!url.startsWith("https://") && !url.startsWith("http://")) return
        val size = when (getSharedPreferences("alphaflix_app_settings", MODE_PRIVATE).getString("image_quality", "standard")) {
            "low" -> 256
            "high" -> 640
            else -> 420
        }
        runCatching {
            Glide.with(image).load(url).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                .centerCrop().override(size, (size * 1.45f).toInt())
                .placeholder(android.graphics.drawable.ColorDrawable(Color.rgb(28, 36, 46)))
                .error(android.graphics.drawable.ColorDrawable(Color.rgb(28, 36, 46)))
                .into(image)
        }
    }

    private class PosterHolder(val container: FrameLayout) : RecyclerView.ViewHolder(container)

    private inner class PosterAdapter(private val items: List<JSONObject>) : RecyclerView.Adapter<PosterHolder>() {

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): PosterHolder {
            val frame = FrameLayout(this@MainActivity)
            frame.layoutParams = RecyclerView.LayoutParams(dp(138), dp(260)).apply { marginEnd = dp(10) }
            return PosterHolder(frame)
        }

        override fun onBindViewHolder(holder: PosterHolder, position: Int) {
            holder.container.removeAllViews()
            holder.container.addView(makeCard(items[position]), FrameLayout.LayoutParams(-1, -1))
        }

        override fun getItemCount(): Int = items.size
    }

    private fun showDetails(item: JSONObject) {
        if (!KidsContentPolicy.isAllowed(this, item)) {
            toast("هذا المحتوى غير مسموح به في ملف الأطفال")
            return
        }
        val id = item.optString("id")
        io.execute {
            val detail = runCatching { ApiClient.get(mapOf("action" to "posts", "id" to id)) }.getOrNull()
            val raw = detail?.optJSONArray("posts")?.optJSONObject(0)
            val full = if (raw != null) normalize(raw) else item
            val seasonData = if (full.optString("series_slug").isNotBlank()) runCatching {
                val result = ApiClient.get(mapOf("action" to "seasons", "series_slug" to full.optString("series_slug")))
                result.optJSONArray("seasons") ?: result.optJSONArray("_array") ?: JSONArray()
            }.getOrDefault(JSONArray()) else JSONArray()
            runOnUiThread { if (!isFinishing) showDetailsDialog(full, seasonData) }
        }
    }

    private fun showDetailsDialog(item: JSONObject, seasons: JSONArray) {
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(12)) }
        val poster = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setBackgroundColor(Color.rgb(28, 36, 46)) }
        panel.addView(poster, LinearLayout.LayoutParams(-1, dp(210)))
        loadPoster(item.optString("thumb"), poster)
        panel.addView(text(item.optString("title"), 22f, Color.WHITE, true).apply { setPadding(0, dp(12), 0, dp(5)) })
        val meta = listOf(item.optString("year"), item.optString("rating").let { if (it.isBlank()) "" else "★ $it" }, if (item.optBoolean("is_series")) "مسلسل" else "فيلم")
            .filter { it.isNotBlank() }.joinToString("   ·   ")
        panel.addView(text(meta, 13f, Color.LTGRAY))
        val story = item.optString("story").ifBlank { "لا يوجد وصف متاح لهذا المحتوى." }
        panel.addView(text(story, 15f, Color.WHITE).apply { setPadding(0, dp(10), 0, dp(12)) })
        if (seasons.length() > 0) {
            panel.addView(text("المواسم والحلقات", 17f, Color.WHITE, true).apply { setPadding(0, dp(8), 0, dp(6)) })
            for (i in 0 until seasons.length()) {
                val season = seasons.optJSONObject(i) ?: continue
                val slug = season.optString("slug")
                val seasonTitle = season.optString("name").ifBlank { "الموسم ${i + 1}" }
                panel.addView(button(seasonTitle) { loadEpisodes(slug, item) }, LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(5) })
            }
        }
        val scroll = ScrollView(this).apply { addView(panel) }
        val dialog = AlertDialog.Builder(this).setView(scroll)
            .setPositiveButton("تشغيل", null)
            .setNeutralButton(if (isFavorite(item.optString("id"))) "إزالة من قائمتي" else "إضافة لقائمتي", null)
            .setNegativeButton("غرفة مشاهدة", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { dialog.dismiss(); playItem(item) }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { toggleFavorite(item); dialog.getButton(AlertDialog.BUTTON_NEUTRAL).text = if (isFavorite(item.optString("id"))) "إزالة من قائمتي" else "إضافة لقائمتي" }
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                startActivity(Intent(this, RoomActivity::class.java).putExtra("mode", "create")
                    .putExtra("name", Session.username(this)).putExtra("realid", item.optString("realid"))
                    .putExtra("title", item.optString("title")))
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun loadEpisodes(seasonSlug: String, series: JSONObject) {
        if (seasonSlug.isBlank()) { toast("لا توجد حلقات لهذا الموسم"); return }
        io.execute {
            val episodes = runCatching {
                val raw = ApiClient.get(mapOf("action" to "posts", "season_slug" to seasonSlug, "page" to "1", "per_page" to "300"))
                    .optJSONArray("posts") ?: JSONArray()
                val list = ArrayList<JSONObject>()
                for (i in 0 until raw.length()) {
                    val item = normalize(raw.optJSONObject(i) ?: continue)
                    if (KidsContentPolicy.isAllowed(this, item)) list.add(item)
                }
                list.sortedBy { it.optJSONObject("meta")?.optString("number")?.toIntOrNull() ?: Int.MAX_VALUE }
            }.getOrDefault(emptyList())
            runOnUiThread {
                if (episodes.isEmpty()) { toast("ما لقيناش حلقات لهذا الموسم"); return@runOnUiThread }
                val labels = episodes.mapIndexed { index, ep -> ep.optString("title").ifBlank { "الحلقة ${index + 1}" } }.toTypedArray()
                AlertDialog.Builder(this).setTitle("اختر حلقة").setItems(labels) { _, which ->
                    val queue = JSONArray()
                    for (i in which + 1 until episodes.size) {
                        val next = episodes[i]
                        queue.put(JSONObject().put("realid", next.optString("realid")).put("title", series.optString("title"))
                            .put("ep", next.optString("title")).put("thumb", next.optString("thumb")))
                    }
                    playItem(episodes[which], series.optString("title"), labels[which], queue)
                }.setNegativeButton("إلغاء", null).show()
            }
        }
    }

    private fun playItem(item: JSONObject, seriesTitle: String = "", episodeTitle: String = "", queue: JSONArray = JSONArray()) {
        if (!KidsContentPolicy.isAllowed(this, item)) { toast("هذا المحتوى غير مسموح به في ملف الأطفال"); return }
        val realid = item.optString("realid").ifBlank { item.optString("id") }
        if (realid.isBlank()) { toast("معرّف المحتوى غير متاح"); return }
        startActivity(Intent(this, PlayerActivity::class.java)
            .putExtra("realid", realid)
            .putExtra("title", seriesTitle.ifBlank { item.optString("title") })
            .putExtra("ep", episodeTitle)
            .putExtra("thumb", item.optString("thumb"))
            .putExtra("content_type", if (episodeTitle.isBlank()) if (item.optBoolean("is_series")) "series" else "movie" else "episode")
            .putExtra("auto_next_enabled", getSharedPreferences("alphaflix_app_settings", MODE_PRIVATE).getBoolean("auto_next", true))
            .putExtra("episode_queue", queue.toString()))
    }

    private fun openSearch() {
        if (ProfileStore.isActiveKids(this)) { toast("البحث العام غير متاح في ملف الأطفال"); return }
        val historyPrefs = getSharedPreferences("alphaflix_search_history", MODE_PRIVATE)
        val history = historyPrefs.getString("items", "").orEmpty().split("\n").filter { it.isNotBlank() }
        val input = AutoCompleteTextView(this).apply {
            hint = "اسم الفيلم أو المسلسل"
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine(true)
            threshold = 1
            setAdapter(ArrayAdapter(this@MainActivity, android.R.layout.simple_dropdown_item_1line, history))
        }
        val dialog = AlertDialog.Builder(this).setTitle("بحث").setView(input)
            .setPositiveButton("بحث", null).setNegativeButton("إلغاء", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val query = input.text?.toString()?.trim().orEmpty()
                if (query.length < 2) { input.error = "اكتب حرفين على الأقل"; return@setOnClickListener }
                historyPrefs.edit().putString("items", (listOf(query) + history).distinct().take(12).joinToString("\n")).apply()
                dialog.dismiss()
                search(query)
            }
        }
        dialog.show()
    }

    private fun search(query: String) {
        currentMode = "search"
        val version = ++renderVersion
        content.removeAllViews()
        content.addView(text("نتائج البحث: $query", 21f, Color.WHITE, true).apply { setPadding(dp(16), dp(12), dp(16), dp(10)) })
        content.addView(text("جاري البحث…", 14f, Color.LTGRAY).apply { setPadding(dp(16), dp(12), dp(16), dp(12)) })
        io.execute {
            val results = runCatching { fetchPosts(mapOf("action" to "posts", "search" to query, "page" to "1", "per_page" to "60")) }.getOrDefault(emptyList())
            runOnUiThread {
                if (version != renderVersion || isFinishing) return@runOnUiThread
                content.removeAllViews()
                content.addView(text("نتائج البحث: $query", 21f, Color.WHITE, true).apply { setPadding(dp(16), dp(12), dp(16), dp(10)) })
                if (results.isEmpty()) content.addView(text("ما لقيناش نتائج.", 15f, Color.LTGRAY).apply { setPadding(dp(16), dp(15), dp(16), dp(15)) })
                else addSection("النتائج", results)
            }
        }
    }

    private fun favoritePrefs() = getSharedPreferences("alphaflix_native_favorites_${ProfileStore.activeId(this)}", MODE_PRIVATE)

    private fun loadLocalFavorites() {
        favorites.clear()
        runCatching {
            val array = JSONArray(favoritePrefs().getString("items", "[]") ?: "[]")
            for (i in 0 until array.length()) array.optJSONObject(i)?.let { favorites[it.optString("id")] = it }
        }
    }

    private fun isFavorite(id: String) = id.isNotBlank() && favorites.containsKey(id)

    private fun toggleFavorite(item: JSONObject) {
        val id = item.optString("id")
        if (id.isBlank()) return
        val removed = favorites.remove(id) != null
        if (!removed) favorites[id] = item
        val array = JSONArray()
        favorites.values.forEach { array.put(it) }
        favoritePrefs().edit().putString("items", array.toString()).apply()
        if (Session.isLoggedIn(this)) {
            io.execute {
                runCatching {
                    val token = SupabaseClient.ensureSession(this)
                    val userId = CloudDataSync.currentUserId(token)
                    val profileId = ProfileStore.activeId(this)
                    if (removed) CloudDataSync.deleteFavorite(userId, profileId, id, token)
                    else CloudDataSync.saveFavorite(userId, profileId, id, if (item.optBoolean("is_series")) "series" else "movie", item.optString("title"), item.optString("thumb"), token)
                }
            }
        }
        toast(if (removed) "تحذف من قائمتك" else "تضافت لقائمتك")
        if (currentMode == "favorites") showMode("favorites")
    }

    private fun loadCloudFavorites(version: Int) {
        if (!Session.isLoggedIn(this)) return
        io.execute {
            val rows = runCatching {
                val token = SupabaseClient.ensureSession(this)
                val userId = CloudDataSync.currentUserId(token)
                CloudDataSync.fetchFavorites(userId, ProfileStore.activeId(this), token)
            }.getOrNull()
            runOnUiThread {
                if (rows != null && !isFinishing) {
                    for (i in 0 until rows.length()) {
                        val row = rows.optJSONObject(i) ?: continue
                        val id = row.optString("content_id")
                        if (id.isBlank() || favorites.containsKey(id)) continue
                        favorites[id] = JSONObject().put("id", id).put("realid", id)
                            .put("title", row.optString("title").ifBlank { id }).put("thumb", row.optString("poster"))
                            .put("is_series", row.optString("content_type") == "series")
                    }
                    persistFavorites()
                }
                if (currentMode == "favorites" && version == renderVersion) showFavoriteItems(version)
            }
        }
    }

    private fun persistFavorites() {
        val array = JSONArray()
        favorites.values.forEach { array.put(it) }
        favoritePrefs().edit().putString("items", array.toString()).apply()
    }

    private fun showFavoriteItems(version: Int) {
        if (version != renderVersion) return
        content.removeAllViews()
        content.addView(text("قائمتي", 24f, Color.WHITE, true).apply { setPadding(dp(16), dp(12), dp(16), dp(10)) })
        val items = favorites.values.filter { KidsContentPolicy.isAllowed(this, it) }.toList()
        if (items.isEmpty()) content.addView(text("قائمتك فارغة حالياً. افتح تفاصيل أي فيلم أو مسلسل واضغط إضافة لقائمتي.", 15f, Color.LTGRAY).apply { setPadding(dp(16), dp(20), dp(16), dp(20)) })
        else addSection("المفضلة", items)
    }

    private fun showRoomDialog() {
        val options = arrayOf("إنشاء غرفة", "دخول بكود")
        AlertDialog.Builder(this).setTitle("غرفة مشاهدة جماعية").setItems(options) { _, which ->
            if (which == 0) {
                startActivity(Intent(this, RoomActivity::class.java).putExtra("mode", "create").putExtra("name", Session.username(this)))
            } else {
                val input = EditText(this).apply { hint = "كود الغرفة"; setSingleLine(true) }
                AlertDialog.Builder(this).setTitle("دخول غرفة").setView(input).setPositiveButton("دخول") { _, _ ->
                    val code = input.text.toString().trim().uppercase()
                    if (code.length < 4) toast("كود غير صالح")
                    else startActivity(Intent(this, RoomActivity::class.java).putExtra("mode", "join").putExtra("code", code).putExtra("name", Session.username(this)))
                }.setNegativeButton("إلغاء", null).show()
            }
        }.show()
    }

    private fun showProfiles() {
        val profiles = ProfileStore.all(this)
        val options = profiles.map { "${it.avatar}  ${it.name}${if (it.kids) " · أطفال" else ""}" } + listOf("＋ إضافة ملف شخصي", "حذف ملف شخصي", "⚙ إعداد PIN الأهل")
        AlertDialog.Builder(this).setTitle("من يشاهد الآن؟").setItems(options.toTypedArray()) { _, which ->
            when {
                which < profiles.size -> verifyAndSelectProfile(profiles[which])
                which == profiles.size -> createProfileDialog()
                which == profiles.size + 1 -> deleteProfileDialog()
                else -> setAppPinDialog()
            }
        }.setNegativeButton("إغلاق", null).show()
    }

    private fun verifyAndSelectProfile(profile: ProfileStore.Profile) {
        if (ProfileStore.isActiveKids(this) && !profile.kids) {
            if (!ProfileStore.hasAppPin(this)) {
                AlertDialog.Builder(this).setTitle("حماية وضع الأطفال").setMessage("اضبط PIN للأهل قبل الخروج من ملف الأطفال.")
                    .setPositiveButton("إعداد PIN") { _, _ -> setAppPinDialog() }.setNegativeButton("إلغاء", null).show()
                return
            }
            val parentPin = pinInput("PIN الأهل")
            AlertDialog.Builder(this).setTitle("الخروج من وضع الأطفال").setView(parentPin)
                .setPositiveButton("متابعة") { _, _ ->
                    if (ProfileStore.verifyAppPin(this, parentPin.text.toString())) selectProfile(profile)
                    else toast("PIN الأهل غير صحيح")
                }.setNegativeButton("إلغاء", null).show()
            return
        }
        if (profile.pinHash.isBlank()) { selectProfile(profile); return }
        val pin = pinInput("PIN الملف الشخصي")
        AlertDialog.Builder(this).setTitle(profile.name).setView(pin).setPositiveButton("دخول") { _, _ ->
            if (ProfileStore.verifyProfilePin(profile, pin.text.toString())) selectProfile(profile) else toast("PIN غير صحيح")
        }.setNegativeButton("إلغاء", null).show()
    }

    private fun selectProfile(profile: ProfileStore.Profile) {
        ProfileStore.select(this, profile.id)
        loadLocalFavorites()
        showMode("home")
    }

    private fun createProfileDialog() {
        val name = EditText(this).apply { hint = "اسم الملف الشخصي" }
        val pin = pinInput("PIN اختياري (4 أرقام أو أكثر)")
        val kids = CheckBox(this).apply { text = "ملف أطفال" }
        val avatar = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("🎬", "🍿", "🚀", "🐼", "🦊", "🐯", "🧸", "🐸")) }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(10), dp(20), dp(6)); addView(name); addView(avatar); addView(pin); addView(kids) }
        AlertDialog.Builder(this).setTitle("إضافة ملف شخصي").setView(box).setPositiveButton("إنشاء") { _, _ ->
            val n = name.text.toString().trim(); val code = pin.text.toString()
            if (kids.isChecked && !ProfileStore.hasAppPin(this)) toast("اضبط PIN الأهل أولاً")
            else if (n.length < 2 || (code.isNotBlank() && code.length < 4)) toast("تحقق من الاسم أو PIN")
            else { ProfileStore.create(this, n, avatar.selectedItem?.toString() ?: "🎬", kids.isChecked, code); loadLocalFavorites(); showMode("home") }
        }.setNegativeButton("إلغاء", null).show()
    }

    private fun deleteProfileDialog() {
        val profiles = ProfileStore.all(this)
        if (profiles.isEmpty()) return
        AlertDialog.Builder(this).setTitle("اختر الملف المراد حذفه").setItems(profiles.map { "${it.avatar} ${it.name}" }.toTypedArray()) { _, which ->
            val selected = profiles[which]
            AlertDialog.Builder(this).setTitle("حذف ${selected.name}؟").setMessage("سيتم حذف الملف وبياناته المحلية.")
                .setPositiveButton("حذف") { _, _ ->
                    ProfileStore.delete(this, selected.id)
                    val remaining = ProfileStore.all(this)
                    if (ProfileStore.active(this) == null && remaining.isNotEmpty()) ProfileStore.select(this, remaining.first().id)
                    if (remaining.isEmpty()) ProfileStore.create(this, Session.username(this).ifBlank { "المستخدم" }, "🎬", false)
                    loadLocalFavorites(); showMode("home")
                }.setNegativeButton("إلغاء", null).show()
        }.setNegativeButton("إلغاء", null).show()
    }

    private fun pinInput(hintText: String) = EditText(this).apply {
        hint = hintText
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        setPadding(dp(14), dp(12), dp(14), dp(12))
    }

    private fun setAppPinDialog() {
        val pin = pinInput("رمز PIN جديد")
        AlertDialog.Builder(this).setTitle("قفل التطبيق").setMessage("ضع رمزاً من 4 أرقام أو أكثر").setView(pin)
            .setPositiveButton("حفظ") { _, _ ->
                val value = pin.text.toString()
                if (value.length >= 4) { ProfileStore.setAppPin(this, value); toast("تم حفظ PIN") }
                else toast("الرمز قصير")
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun showAppLock() {
        if (lockDialogShowing || isFinishing) return
        lockDialogShowing = true
        val input = pinInput("رمز قفل التطبيق")
        val dialog = AlertDialog.Builder(this).setTitle("AlphaFlix مقفل").setMessage("أدخل رمز PIN للمتابعة")
            .setView(input).setCancelable(false).setPositiveButton("فتح", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (ProfileStore.verifyAppPin(this, input.text.toString())) {
                    lockDialogShowing = false
                    dialog.dismiss()
                    showAppContent()
                    consumePendingJoin()
                } else { input.error = "رمز غير صحيح"; input.text?.clear() }
            }
        }
        dialog.setOnCancelListener { lockDialogShowing = false }
        dialog.show()
    }

    private fun handleJoin(value: Intent?) {
        val data = value?.data ?: return
        if (data.scheme == "alphaflix" && data.host == "join") {
            val code = data.pathSegments.firstOrNull().orEmpty().uppercase()
            if (code.isNotBlank()) startActivity(Intent(this, RoomActivity::class.java).putExtra("mode", "join").putExtra("code", code).putExtra("name", Session.username(this)))
        }
    }

    private fun captureNotificationIntent(value: Intent?) {
        val link = value?.data
        val linkedId = if (link?.scheme == "alphaflix" && link.host == "content") link.pathSegments.firstOrNull().orEmpty() else ""
        pendingNotificationContentId = (value?.getStringExtra("notification_content_id")?.takeIf { it.isNotBlank() }
            ?: value?.getStringExtra("content_id")?.takeIf { it.isNotBlank() } ?: linkedId).take(200)
        pendingNotificationContentType = (value?.getStringExtra("notification_content_type")?.takeIf { it.isNotBlank() }
            ?: value?.getStringExtra("content_type").orEmpty()).take(40)
    }

    private fun dispatchPendingNotification() {
        val id = pendingNotificationContentId
        if (id.isBlank() || !appUnlocked) return
        pendingNotificationContentId = ""
        io.execute {
            val item = runCatching {
                val response = ApiClient.get(mapOf("action" to "posts", "id" to id))
                val raw = response.optJSONArray("posts")?.optJSONObject(0) ?: return@runCatching null
                normalize(raw)
            }.getOrNull()
            runOnUiThread {
                if (!isFinishing) {
                    if (item != null && KidsContentPolicy.isAllowed(this, item)) showDetails(item)
                    else toast("تعذر فتح المحتوى من الإشعار")
                }
            }
        }
    }

    private fun consumePendingJoin() {
        val pending = pendingJoinIntent ?: return
        pendingJoinIntent = null
        handleJoin(pending)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureNotificationIntent(intent)
        if (appUnlocked) dispatchPendingNotification() else pendingJoinIntent = intent
        if (appUnlocked) handleJoin(intent)
    }

    override fun onStop() {
        super.onStop()
        shouldLockOnResume = ProfileStore.hasAppPin(this)
        if (shouldLockOnResume && ::root.isInitialized) {
            appUnlocked = false
            root.visibility = View.INVISIBLE
        }
    }

    override fun onResume() {
        super.onResume()
        if (shouldLockOnResume) {
            shouldLockOnResume = false
            if (ProfileStore.hasAppPin(this)) showAppLock() else {
                showAppContent()
                consumePendingJoin()
            }
        }
    }

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }

    private fun iconButton(label: String, description: String, action: () -> Unit) = TextView(this).apply {
        text = label
        contentDescription = description
        textSize = 23f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
    }

    private fun button(label: String, action: () -> Unit) = MaterialButton(this).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.rgb(31, 42, 55))
        setOnClickListener { action() }
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
