package com.alphaflix.app

import android.content.Intent
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.google.android.material.button.MaterialButton
import org.json.JSONArray
import java.util.concurrent.Executors

class SettingsActivity : AppCompatActivity() {
    private val prefs by lazy { getSharedPreferences("alphaflix_app_settings", MODE_PRIVATE) }
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(7, 11, 16))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(10))
        }
        top.addView(MaterialButton(this).apply {
            text = "رجوع"; isAllCaps = false
            setOnClickListener { finish() }
        })
        top.addView(text("الإعدادات", 23f, Color.WHITE, true).apply { setPadding(dp(12), 0, 0, 0) })
        root.addView(top)
        val scroll = ScrollView(this).apply { isFillViewport = true }
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), dp(24)) }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        buildSettings()
    }

    private fun buildSettings() {
        list.removeAllViews()
        section("التشغيل")
        addSwitch("الانتقال التلقائي للحلقة التالية", prefs.getBoolean("auto_next", true)) { checked ->
            prefs.edit().putBoolean("auto_next", checked).apply()
        }
        addAction("سرعة التشغيل الافتراضية", "${prefs.getFloat("playback_speed", 1f)}×") {
            choose("سرعة التشغيل الافتراضية", arrayOf("0.75×", "1×", "1.25×", "1.5×", "2×"), 1) { index ->
                val speed = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)[index]
                prefs.edit().putFloat("playback_speed", speed).apply()
                buildSettings()
            }
        }

        section("الصور والبيانات")
        val quality = prefs.getString("image_quality", "standard") ?: "standard"
        val qualityLabel = when (quality) { "low" -> "موفّر"; "high" -> "عالٍ"; else -> "قياسي" }
        addAction("جودة صور الملصقات", qualityLabel) {
            val selected = when (quality) { "low" -> 0; "high" -> 2; else -> 1 }
            choose("جودة الصور", arrayOf("موفّر للبيانات", "قياسي", "عالٍ"), selected) { index ->
                prefs.edit().putString("image_quality", listOf("low", "standard", "high")[index]).apply()
                buildSettings()
            }
        }
        addAction("مسح cache الصور والكتالوج", "") {
            AlertDialog.Builder(this).setTitle("مسح الملفات المؤقتة؟")
                .setMessage("سيُمسح cache الصور وبيانات الكتالوج المؤقتة فقط. لن تُحذف الحسابات أو الملفات المحملة.")
                .setPositiveButton("مسح") { _, _ ->
                    ApiClient.clearMemoryCache()
                    Glide.get(applicationContext).clearMemory()
                    io.execute {
                        runCatching { Glide.get(applicationContext).clearDiskCache() }
                        runOnUiThread { if (!isFinishing) Toast.makeText(this, "تم مسح cache المؤقت", Toast.LENGTH_SHORT).show() }
                    }
                }.setNegativeButton("إلغاء", null).show()
        }

        section("الإشعارات — الملف الحالي")
        listOf(
            "movies" to "أفلام جديدة",
            "episodes" to "حلقات جديدة",
            "favorites" to "محتوى من قائمتي",
            "admin" to "إشعارات إدارية"
        ).forEach { (key, label) ->
            addSwitch(label, ProfileStore.notificationEnabled(this, key)) { enabled ->
                ProfileStore.setNotificationEnabled(this, key, enabled)
            }
        }
        addAction("سجل الإشعارات", "عرض") { showNotificationHistory() }
        addAction("مسح سجل الإشعارات", "") {
            AlertDialog.Builder(this).setMessage("مسح سجل الإشعارات لهذا الملف الشخصي؟")
                .setPositiveButton("مسح") { _, _ ->
                    NotificationChannels.clearHistory(this)
                    Toast.makeText(this, "تم مسح السجل", Toast.LENGTH_SHORT).show()
                }.setNegativeButton("إلغاء", null).show()
        }

        if (ProfileStore.isActiveKids(this)) {
            section("ملف الأطفال الحالي")
            val profileId = ProfileStore.activeId(this)
            addAction("الحد اليومي للمشاهدة", "${ProfileStore.kidsDailyLimitMinutes(this, profileId)} دقيقة · 0 بلا حد") {
                numberDialog("الحد اليومي بالدقائق (0 بلا حد)", ProfileStore.kidsDailyLimitMinutes(this, profileId)) { value ->
                    ProfileStore.setKidsDailyLimitMinutes(this, value, profileId); buildSettings()
                }
            }
            addAction("أقصى تصنيف عمري", "${ProfileStore.kidsMaximumAge(this, profileId)}+") {
                numberDialog("العمر الأقصى المسموح (0–18)", ProfileStore.kidsMaximumAge(this, profileId)) { value ->
                    ProfileStore.setKidsMaximumAge(this, value.coerceIn(0, 18), profileId); buildSettings()
                }
            }
            addAction("وقت المشاهدة اليوم", "${ProfileStore.kidsUsageSecondsToday(this, profileId) / 60} دقيقة") { }
            addNote("فلترة الأطفال تعتمد على التصنيف الذي يرسله مزود المحتوى؛ المحتوى غير المصنف يُرفض، لكن هذا ليس نظام تصنيف عائلياً مستقلاً.")
        }

        section("الحساب والمساعدة")
        addAction("الحساب", if (Session.isLoggedIn(this)) Session.username(this) else "ضيف") { showAccountDialog() }
        if (Session.isLoggedIn(this)) addAction("تسجيل الخروج", "") { confirmSignOut() }
        addAction("الخصوصية", "عرض") {
            infoDialog("الخصوصية", "يحفظ التطبيق جلسة Supabase المشفرة محلياً، وبيانات الملف والمفضلة وسجل البحث على الجهاز. قد تُرسل بيانات الحساب والمفضلة وتقدم المشاهدة إلى Supabase عند إعداد الخدمة. مصدر الكتالوج والبث خارجي؛ لا نتحكم في سياساته أو توفره. لا تضع مفاتيح الخدمة السرية داخل التطبيق.")
        }
        addAction("المساعدة", "عرض") {
            infoDialog("المساعدة", "إذا لم تظهر الأفلام: افحص اتصال الإنترنت ثم اضغط تحديث في الرئيسية. إذا تعطل البث: جرّب إعادة المحاولة أو افحص توفر الرابط من مزود المحتوى. غرف المشاهدة تحتاج Worker منشوراً. الإشعارات تحتاج Firebase وإذن Android. استخدم البريد وكلمة المرور اللذين سجلت بهما.")
        }
        addAction("مشاركة AlphaFlix", "مشاركة") {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "جرّب AlphaFlix — تطبيق Android أصلي للأفلام والمسلسلات وغرف المشاهدة.")
            }
            startActivity(Intent.createChooser(send, "مشاركة AlphaFlix"))
        }
        val version = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty()
        addNote("AlphaFlix $version · Android Native · Media3. تتطلب خدمات Supabase وFirebase وCloudflare إعداداً ونشراً منفصلين.")
    }

    private fun section(title: String) {
        list.addView(text(title, 16f, Color.rgb(255, 80, 90), true).apply { setPadding(dp(2), dp(18), dp(2), dp(6)) })
    }

    private fun addSwitch(label: String, initial: Boolean, onChanged: (Boolean) -> Unit) {
        val row = Switch(this).apply {
            text = label
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = initial
            setPadding(dp(4), dp(7), dp(4), dp(7))
            setOnCheckedChangeListener { _, checked -> onChanged(checked) }
        }
        list.addView(row, LinearLayout.LayoutParams(-1, -2))
    }

    private fun addAction(label: String, value: String, action: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(13), dp(4), dp(13))
            isClickable = true
            isFocusable = true
            setBackgroundResource(android.R.drawable.list_selector_background)
            setOnClickListener { action() }
        }
        row.addView(text(label, 15f, Color.WHITE), LinearLayout.LayoutParams(0, -2, 1f))
        if (value.isNotBlank()) row.addView(text(value, 13f, Color.LTGRAY))
        list.addView(row, LinearLayout.LayoutParams(-1, -2))
        list.addView(View(this).apply { setBackgroundColor(0x332A3542) }, LinearLayout.LayoutParams(-1, dp(1)))
    }

    private fun addNote(value: String) {
        list.addView(text(value, 12f, Color.LTGRAY).apply { setPadding(dp(4), dp(8), dp(4), dp(8)) })
    }

    private fun choose(title: String, items: Array<String>, selected: Int, onSelected: (Int) -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setSingleChoiceItems(items, selected) { dialog, which ->
            dialog.dismiss(); onSelected(which)
        }.setNegativeButton("إلغاء", null).show()
    }

    private fun numberDialog(title: String, current: Int, onSave: (Int) -> Unit) {
        val input = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(current.toString())
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        AlertDialog.Builder(this).setTitle(title).setView(input).setPositiveButton("حفظ") { _, _ ->
            val value = input.text.toString().toIntOrNull()
            if (value == null) Toast.makeText(this, "أدخل رقماً صحيحاً", Toast.LENGTH_SHORT).show()
            else onSave(value.coerceIn(0, 600))
        }.setNegativeButton("إلغاء", null).show()
    }

    private fun showNotificationHistory() {
        val entries = runCatching { JSONArray(NotificationChannels.history(this)) }.getOrDefault(JSONArray())
        val lines = (0 until entries.length()).mapNotNull { index ->
            entries.optJSONObject(index)?.let { row ->
                val ts = row.optLong("ts")
                val date = if (ts > 0L) java.text.DateFormat.getDateTimeInstance().format(java.util.Date(ts)) else ""
                "${row.optString("text")}\n$date"
            }
        }
        AlertDialog.Builder(this).setTitle("سجل الإشعارات")
            .setMessage(if (lines.isEmpty()) "لا يوجد إشعارات محفوظة." else lines.joinToString("\n\n"))
            .setPositiveButton("تم", null).show()
    }

    private fun showAccountDialog() {
        val message = if (Session.isLoggedIn(this)) "مسجل الدخول باسم:\n${Session.username(this)}" else "لا توجد جلسة حساب حالياً."
        infoDialog("الحساب", message)
    }

    private fun confirmSignOut() {
        AlertDialog.Builder(this).setTitle("تسجيل الخروج؟")
            .setMessage("سيتم مسح جلسة الدخول من هذا الجهاز. تبقى البيانات المحلية منفصلة عن الحساب.")
            .setPositiveButton("تسجيل الخروج") { _, _ ->
                io.execute {
                    SupabaseClient.signOut(this)
                    runOnUiThread {
                        val login = Intent(this, LoginActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        }
                        startActivity(login)
                        finish()
                    }
                }
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun infoDialog(title: String, message: String) {
        AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("حسناً", null).show()
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }
}
