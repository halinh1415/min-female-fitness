package mint.woman.female.workout.season

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.preference.PreferenceManager
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import mint.woman.female.workout.R
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.sin
import kotlin.math.PI
import kotlin.math.cos
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.random.Random

/*
 * Bộ "theo mùa" dùng chung cho các app tập (như Tai Chi Qigong): sale theo mùa, thử thách theo sự kiện, giao diện lễ.
 * Cả 3 cấu hình bằng Remote Config (JSON), khoá rỗng = đợt Giáng sinh & Năm mới 2026/27 mặc định:
 *  - season_promo:    {"enabled", "start", "end", "image", "text": {lang: {badge, title, card_title, subtitle, card_cta}}}
 *  - event_challenge: {"enabled", "id", "start", "end", "days", "programs": [id…], "text": {lang: {badge, title, subtitle}}}
 *  - season_theme:    {"enabled", "start", "end", "image", "snow", "greetings": [{"until", "text": {lang: "…"}}]}
 * Ngày dạng yyyy-MM-dd theo giờ máy, ngày "end" không tính. Hướng dẫn: FIREBASE_SU_KIEN.md ở thư mục gốc repo.
 * Chỗ nối với app: SeasonApp (Premium, ngày đã tập, danh sách bài).
 */

private fun rcJson(key: String): JSONObject? {
    val raw = runCatching { FirebaseRemoteConfig.getInstance().getString(key) }.getOrNull()?.trim().orEmpty()
    if (raw.isEmpty()) return null
    return runCatching { JSONObject(raw) }.getOrNull()
}

private fun parseDay(day: String?, fallback: String): Long {
    val format = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return runCatching { format.parse(day?.trim().orEmpty())!!.time }.getOrElse { format.parse(fallback)!!.time }
}

private fun localeKeys(): List<String> {
    val locale = Locale.getDefault()
    return listOf(
        "${locale.language}-${locale.country}", locale.language,
        if (locale.language == "zh") (if (locale.country in setOf("TW", "HK", "MO") || locale.script == "Hant") "zh-TW" else "zh-CN") else "",
        "en",
    ).filter { it.isNotEmpty() }
}

/** Chữ theo ngôn ngữ máy trong {"text": {lang: {field: "…"}}}; null = dùng chuỗi có sẵn. */
private fun JSONObject?.localizedField(field: String): String? {
    val texts = this?.optJSONObject("text") ?: return null
    for (key in localeKeys()) texts.optJSONObject(key)?.optString(field)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    return null
}

private fun prefs(context: Context) = PreferenceManager.getDefaultSharedPreferences(context)

private fun today(): String = SimpleDateFormat("yyyyMMdd", Locale.US).format(System.currentTimeMillis())

// ================================================================ Sale theo mùa

/**
 * Đợt giảm 50% theo mùa. Trong đợt và chưa Premium: kéo PROMO_END_TIME (PaywallPromo, thẻ Flash Sale, vé ưu đãi,
 * paywall B) tới hết đợt, nên mọi chỗ bán đều chào base plan yearly-special-50-off tới hết đợt.
 */
object SeasonPromo {
    const val KEY = "season_promo"
    private const val DEFAULT_START = "2026-12-24"
    private const val DEFAULT_END = "2027-01-07"
    private const val PREF_DIALOG_DAY = "SEASON_PROMO_DIALOG_DAY"
    private const val PREF_PROMO_END = "PROMO_END_TIME"

    private fun config() = rcJson(KEY)

    @JvmStatic
    @JvmOverloads
    fun activeEnd(now: Long = System.currentTimeMillis()): Long? {
        val c = config()
        if (c != null && !c.optBoolean("enabled", true)) return null
        val start = parseDay(c?.optString("start"), DEFAULT_START)
        val end = parseDay(c?.optString("end"), DEFAULT_END)
        return if (now in start until end) end else null
    }

    @JvmStatic
    fun isOn(): Boolean = activeEnd() != null

    fun imageUrl(): String? = config()?.optString("image")?.trim()?.takeIf { it.startsWith("https://") }

    fun text(field: String): String? = config().localizedField(field)

    /** Gọi ở Home onResume: trong đợt và chưa Premium thì kéo hạn ưu đãi tới hết đợt. Trả về hạn đợt. */
    @JvmStatic
    fun sync(context: Context): Long? {
        val end = activeEnd() ?: return null
        if (SeasonApp.isPremium(context)) return null
        val p = prefs(context)
        if (p.getLong(PREF_PROMO_END, 0L) < end) p.edit().putLong(PREF_PROMO_END, end).apply()
        imageUrl()?.let { url -> runCatching { Glide.with(context.applicationContext).load(url).preload() } }
        return end
    }

    /** Hộp ưu đãi lễ tự hiện tối đa 1 lần / ngày. */
    fun shouldShowDialog(context: Context): Boolean =
        isOn() && !SeasonApp.isPremium(context) && prefs(context).getString(PREF_DIALOG_DAY, "") != today()

    fun markDialogShown(context: Context) {
        prefs(context).edit().putString(PREF_DIALOG_DAY, today()).apply()
        FirebaseAnalytics.getInstance(context).logEvent("season_promo_dialog_show", Bundle())
    }
}

/** Ảnh từ link Remote Config (Glide, có cache); chưa tải xong / lỗi thì ảnh trong app. */
@Composable
fun RemoteOrLocalImage(
    url: String?,
    @DrawableRes fallback: Int,
    modifier: Modifier = Modifier,
    scale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
) {
    val context = LocalContext.current
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        if (url == null) return@LaunchedEffect
        Glide.with(context).asBitmap().load(url).into(object : CustomTarget<Bitmap>() {
            override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                bitmap = resource.asImageBitmap()
            }

            override fun onLoadCleared(placeholder: Drawable?) {}
        })
    }
    val image = bitmap
    if (image != null) Image(image, null, modifier, contentScale = scale, alignment = alignment)
    else Image(painterResource(fallback), null, modifier, contentScale = scale, alignment = alignment)
}

private val SeasonGold = Color(0xFFF2D27A)
private val SeasonInk = Color(0xFF2A1030)
internal val SeasonGoldColor get() = SeasonGold
internal val SeasonInkColor get() = SeasonInk

/** Thẻ sale lễ ở Home (thay thẻ Flash Sale trong đợt): ảnh lễ, -50%, đếm ngược, "Xem ưu đãi". */
@Composable
fun SeasonSaleCard(endsAt: Long, onClick: () -> Unit, onExpired: () -> Unit, modifier: Modifier = Modifier) {
    var remaining by remember(endsAt) { mutableLongStateOf(endsAt - System.currentTimeMillis()) }
    LaunchedEffect(endsAt) {
        while (remaining > 0) {
            delay(1000L - System.currentTimeMillis() % 1000L)
            remaining = endsAt - System.currentTimeMillis()
        }
        onExpired()
    }
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 190.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(SeasonInk)
            .clickable(onClick = onClick),
    ) {
        RemoteOrLocalImage(SeasonPromo.imageUrl(), R.drawable.season_sale, Modifier.matchParentSize(), alignment = Alignment.CenterEnd)
        Box(
            Modifier.matchParentSize().background(
                Brush.horizontalGradient(0f to Color(0xF22A1030), 0.55f to Color(0x992A1030), 1f to Color(0x002A1030)),
            ),
        )
        Column(Modifier.align(Alignment.CenterStart).padding(18.dp).fillMaxWidth(0.62f)) {
            Text(
                SeasonPromo.text("badge") ?: stringResource(R.string.season_badge),
                color = SeasonInk, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(SeasonGold).padding(horizontal = 10.dp, vertical = 4.dp),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                SeasonPromo.text("card_title") ?: stringResource(R.string.season_card_title),
                color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 26.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                SeasonPromo.text("subtitle") ?: stringResource(R.string.season_subtitle),
                color = Color.White.copy(alpha = 0.82f), fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.season_ends_in, countdown(remaining)),
                color = SeasonGold, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                SeasonPromo.text("card_cta") ?: stringResource(R.string.season_card_cta),
                color = SeasonInk, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(SeasonGold).padding(horizontal = 16.dp, vertical = 7.dp),
            )
        }
    }
}

@Composable
private fun countdown(millis: Long): String {
    val s = (millis.coerceAtLeast(0) + 999) / 1000
    val clock = String.format(Locale.US, "%02d:%02d:%02d", s / 3600 % 24, s % 3600 / 60, s % 60)
    val days = (s / 86_400).toInt()
    return if (days > 0) stringResource(R.string.season_days_left, days, clock) else clock
}

// ================================================================ Thử thách theo sự kiện

/**
 * Thử thách (Năm mới 21 ngày, Tết…). Ngày đã tập = ngày đủ điều kiện streak (SeasonApp.trainedDayIds) tính từ ngày
 * tham gia; bỏ ngày không mất tiến độ. Không có "programs": tự chọn bài đơn miễn phí, dễ trước khó sau.
 * Đổi "id" là thử thách mới (tiến độ cũ không chuyển sang).
 */
object EventChallenge {
    const val KEY = "event_challenge"
    private const val DEFAULT_ID = "newyear2027"
    private const val DEFAULT_START = "2026-12-26"
    private const val DEFAULT_END = "2027-02-01"
    private const val DEFAULT_DAYS = 21

    private fun json() = rcJson(KEY)
    private val disabled get() = json()?.optBoolean("enabled", true) == false
    private val config get() = json()?.takeIf { it.optBoolean("enabled", true) }

    val id: String get() = json()?.optString("id")?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_ID
    val days: Int get() = (config?.optInt("days", DEFAULT_DAYS) ?: DEFAULT_DAYS).coerceIn(3, 60)

    private fun joinKey() = "CHALLENGE_JOIN_$id"
    private fun closedKey() = "CHALLENGE_CLOSED_$id"
    private fun finishedKey() = "CHALLENGE_FINISHED_$id"

    /** Ngày tham gia (dateId = số ngày từ epoch, như HistoryItem.dateId), -1 = chưa. */
    fun joinedDay(context: Context): Long = prefs(context).getLong(joinKey(), -1L)

    fun canJoin(now: Long = System.currentTimeMillis()): Boolean {
        if (disabled) return false
        val c = config
        return now in parseDay(c?.optString("start"), DEFAULT_START) until parseDay(c?.optString("end"), DEFAULT_END)
    }

    fun isVisible(context: Context): Boolean {
        if (disabled || prefs(context).getBoolean(closedKey(), false)) return false
        return joinedDay(context) >= 0 || canJoin()
    }

    fun join(context: Context) {
        prefs(context).edit().putLong(joinKey(), TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis())).apply()
        log(context, "challenge_join")
    }

    fun close(context: Context) {
        prefs(context).edit().putBoolean(closedKey(), true).apply()
        log(context, "challenge_close")
    }

    fun log(context: Context, event: String, day: Int? = null) {
        FirebaseAnalytics.getInstance(context).logEvent(event, Bundle().apply {
            putString("challenge", id)
            day?.let { putInt("day", it) }
        })
    }

    fun text(field: String): String? = config.localizedField(field)

    fun programFor(dayIndex: Int, all: List<SeasonProgram>): SeasonProgram? {
        val byId = all.associateBy { it.id }
        val fixed = config?.optJSONArray("programs")?.let { arr -> (0 until arr.length()).mapNotNull { byId[arr.optInt(it)] } }
        if (!fixed.isNullOrEmpty()) return fixed[dayIndex % fixed.size]
        val pool = all.filter { it.single && !it.premium }.sortedWith(compareBy({ it.level }, { it.id }))
        if (pool.isEmpty()) return null
        val n = days
        return pool[if (n <= 1) 0 else (dayIndex * (pool.size - 1)) / (n - 1)]
    }

    /** Chạy trên luồng phụ (đọc lịch sử). */
    fun state(context: Context): ChallengeState? {
        if (!isVisible(context)) return null
        val total = days
        val joined = joinedDay(context)
        val todayId = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis())
        val doneDays = if (joined < 0) emptySet() else SeasonApp.trainedDayIds(context).filter { it >= joined }.toSet()
        val done = doneDays.size.coerceAtMost(total)
        val todayDone = todayId in doneDays
        val finished = done >= total
        if (finished && !prefs(context).getBoolean(finishedKey(), false)) {
            prefs(context).edit().putBoolean(finishedKey(), true).apply()
            log(context, "challenge_finished")
        }
        val nextIndex = (if (todayDone) done - 1 else done).coerceIn(0, total - 1)
        return ChallengeState(
            badge = text("badge") ?: context.getString(R.string.challenge_badge),
            title = text("title") ?: context.getString(R.string.challenge_title),
            subtitle = text("subtitle") ?: context.getString(R.string.challenge_subtitle),
            joined = joined >= 0, done = done, total = total, todayDone = todayDone, finished = finished,
            program = if (finished) null else programFor(nextIndex, SeasonApp.programs(context)),
        )
    }
}

/** Bài tập rút gọn cho thử thách (mỗi app tự đổi từ ProgramObject của mình trong SeasonApp). */
@Immutable
data class SeasonProgram(val id: Int, val name: String, val level: Int, val premium: Boolean, val single: Boolean, val payload: Any)

@Immutable
data class ChallengeState(
    val badge: String,
    val title: String,
    val subtitle: String,
    val joined: Boolean,
    val done: Int,
    val total: Int,
    val todayDone: Boolean,
    val finished: Boolean,
    val program: SeasonProgram?,
)

internal val ChallengeColors = listOf(Color(0xFF4A1F45), Color(0xFF2A1030))
private val ChallengeGradient = Brush.linearGradient(ChallengeColors)

@Composable
fun ChallengeCard(
    state: ChallengeState,
    onJoin: () -> Unit,
    onStart: (SeasonProgram) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(ChallengeGradient)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                state.badge, color = SeasonGold, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (state.joined) {
                Text("${state.done}/${state.total}", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (state.finished) stringResource(R.string.challenge_finished_title) else state.title,
            color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            if (state.finished) stringResource(R.string.challenge_finished_sub, state.total) else state.subtitle,
            color = Color.White.copy(alpha = 0.78f), fontSize = 13.sp, lineHeight = 18.sp,
        )
        if (state.joined) {
            Spacer(Modifier.height(12.dp))
            DayGrid(state.done, state.total, state.todayDone)
        }
        Spacer(Modifier.height(14.dp))
        when {
            state.finished -> ChallengeFinishedActions(state, onClose)
            !state.joined -> GoldButton(stringResource(R.string.challenge_join), onJoin)
            state.todayDone -> Text(
                "✓  " + stringResource(R.string.challenge_today_done),
                color = SeasonGold, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            )
            else -> state.program?.let { program ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable { onStart(program) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.challenge_start_day, state.done + 1),
                            color = SeasonGold, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        )
                        Text(
                            program.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(Modifier.size(36.dp).clip(CircleShape).background(SeasonGold), contentAlignment = Alignment.Center) {
                        Text("▶", color = SeasonInk, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayGrid(done: Int, total: Int, todayDone: Boolean) {
    val perRow = 7
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in 0 until (total + perRow - 1) / perRow) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (col in 0 until perRow) {
                    val i = row * perRow + col
                    if (i >= total) {
                        Spacer(Modifier.size(32.dp))
                        continue
                    }
                    val isDone = i < done
                    val isNext = !todayDone && i == done
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (isDone) SeasonGold else Color.White.copy(alpha = 0.08f))
                            .then(if (isNext) Modifier.border(1.5.dp, SeasonGold, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (isDone) "✓" else "${i + 1}",
                            color = if (isDone) SeasonInk else Color.White.copy(alpha = 0.7f),
                            fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun GoldButton(text: String, onClick: () -> Unit) {
    Text(
        text, color = SeasonInk, fontSize = 15.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(SeasonGold)
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 10.dp),
    )
}

// ================================================================ Giao diện lễ

object SeasonTheme {
    const val KEY = "season_theme"
    private const val DEFAULT_START = "2026-12-20"
    private const val DEFAULT_END = "2027-01-07"
    private const val DEFAULT_XMAS_UNTIL = "2026-12-26"

    /** Tuyết đã rơi trong lần chạy app này chưa. */
    var snowPlayed = false

    private fun json() = rcJson(KEY)

    fun isOn(now: Long = System.currentTimeMillis()): Boolean {
        val c = json()
        if (c != null && !c.optBoolean("enabled", true)) return false
        return now in parseDay(c?.optString("start"), DEFAULT_START) until parseDay(c?.optString("end"), DEFAULT_END)
    }

    fun imageUrl(): String? = json()?.optString("image")?.trim()?.takeIf { it.startsWith("https://") }

    fun snow(): Boolean = json()?.optBoolean("snow", true) ?: true

    fun greeting(context: Context, now: Long = System.currentTimeMillis()): String? {
        if (!isOn(now)) return null
        val list = json()?.optJSONArray("greetings")
        if (list != null) {
            for (i in 0 until list.length()) {
                val g = list.optJSONObject(i) ?: continue
                if (now < parseDay(g.optString("until"), DEFAULT_END)) {
                    val texts = g.optJSONObject("text") ?: return null
                    for (key in localeKeys()) texts.optString(key).trim().takeIf { it.isNotEmpty() }?.let { return it }
                    return null
                }
            }
            return null
        }
        return context.getString(
            if (now < parseDay(null, DEFAULT_XMAS_UNTIL)) R.string.theme_greeting_xmas else R.string.theme_greeting_new_year,
        )
    }

    /** Lấy số lần tuyết cho Home ở onResume: >0 lần đầu trong lần chạy app, rồi giữ nguyên. */
    fun nextSnowKey(current: Int): Int = if (isOn() && snow() && !snowPlayed) { snowPlayed = true; current + 1 } else current
}

/** Dải ảnh lễ + lời chào trên đầu Home. */
@Composable
fun SeasonStrip(greeting: String, modifier: Modifier = Modifier, textColor: Color = SeasonGold, scrim: Color = Color(0xFF2A1030)) {
    Box(
        modifier
            .fillMaxWidth()
            .height(104.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(scrim),
    ) {
        RemoteOrLocalImage(SeasonTheme.imageUrl(), R.drawable.season_banner, Modifier.matchParentSize(), alignment = Alignment.TopEnd)
        Box(
            Modifier.matchParentSize().background(
                Brush.horizontalGradient(0f to scrim.copy(alpha = 0.85f), 0.55f to scrim.copy(alpha = 0.4f), 1f to scrim.copy(alpha = 0f)),
            ),
        )
        StripSnow(Modifier.matchParentSize())
        Text(
            greeting, color = textColor, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 20.dp, end = 120.dp),
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

private class Flake(val x: Float, val y: Float, val r: Float, val speed: Float, val drift: Float, val phase: Float) {
    /** ~ một nửa số hạt vẽ thành bông 6 cánh, còn lại là hạt tròn nhỏ. */
    val shaped: Boolean = (x * 1000f).toInt() % 2 == 0
}

/** Bông tuyết 6 cánh, mỗi cánh có 2 nhánh nhỏ chữ V. */
private fun DrawScope.drawSnowflake(center: Offset, radius: Float, rotation: Float, color: Color, strokeScale: Float = 1f) {
    val w = (radius * 0.16f).coerceAtLeast(1f) * strokeScale
    for (i in 0 until 6) {
        val a = rotation + i * (PI.toFloat() / 3f)
        val dx = cos(a); val dy = sin(a)
        val tip = Offset(center.x + dx * radius, center.y + dy * radius)
        drawLine(color, center, tip, strokeWidth = w, cap = StrokeCap.Round)
        val bx = center.x + dx * radius * 0.55f; val by = center.y + dy * radius * 0.55f
        val br = radius * 0.32f
        for (s in floatArrayOf(-0.75f, 0.75f)) {
            drawLine(color, Offset(bx, by), Offset(bx + cos(a + s) * br, by + sin(a + s) * br), strokeWidth = w, cap = StrokeCap.Round)
        }
    }
}

/** Tuyết rơi ~14 giây khi mở Home lần đầu trong lần chạy app; không nhận chạm; tắt khi máy bỏ hiệu ứng động.
 *  Mỗi hạt có quầng xanh xám mờ để vẫn thấy trên nền sáng. Đặt trong Box(fillMaxSize). */
@Composable
fun SnowOverlay(modifier: Modifier = Modifier, durationMs: Int = 14000, color: Color = Color.White) {
    val context = LocalContext.current
    val animationsOff = remember { animationsOff(context) }
    var done by rememberSaveable { mutableStateOf(false) }
    if (done || animationsOff) return
    val flakes = remember {
        val rnd = Random(7)
        List(55) { Flake(rnd.nextFloat(), rnd.nextFloat() - 1f, 1.5f + rnd.nextFloat() * 2.5f, 0.45f + rnd.nextFloat() * 0.5f, 10f + rnd.nextFloat() * 18f, rnd.nextFloat() * 6.28f) }
    }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMs, easing = LinearEasing))
        done = true
    }
    Canvas(modifier.fillMaxSize()) {
        val t = progress.value
        val seconds = t * durationMs / 1000f
        val fade = if (t > 0.8f) (1f - t) / 0.2f else if (t < 0.04f) t / 0.04f else 1f
        for (f in flakes) {
            // Bắt đầu từ trên mép màn rồi rơi xuống, quay vòng lại từ trên.
            val y = (((f.y + seconds * f.speed / 5f) % 1f + 1f) % 1f) * size.height
            val x = f.x * size.width + sin(seconds * 1.1f + f.phase) * f.drift * density / 2f
            val c = Offset(x, y)
            if (f.shaped) {
                // Bông 6 cánh, xoay chậm khi rơi.
                val r = (2.6f + f.r * 0.9f) * density
                val rot = f.phase + seconds * 0.6f * (if (f.phase > 3.14f) 1f else -1f)
                drawSnowflake(c, r, rot, SnowHalo.copy(alpha = 0.3f * fade), strokeScale = 2.2f)
                drawSnowflake(c, r, rot, color.copy(alpha = color.alpha * 0.95f * fade))
            } else {
                val r = f.r * density * 0.7f
                drawCircle(SnowHalo.copy(alpha = 0.3f * fade), radius = r * 1.5f, center = c)
                drawCircle(color.copy(alpha = color.alpha * 0.95f * fade), radius = r, center = c)
            }
        }
    }
}

private val SnowHalo = Color(0xFF8FA6BE)

internal fun animationsOff(context: Context): Boolean =
    runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)

/** Tuyết rơi nhẹ liên tục trong dải lời chào (nền tối nên hạt trắng luôn thấy rõ). */
@Composable
private fun StripSnow(modifier: Modifier) {
    val context = LocalContext.current
    if (remember { animationsOff(context) }) return
    val flakes = remember {
        val rnd = Random(11)
        List(26) { Flake(rnd.nextFloat(), rnd.nextFloat(), 1.2f + rnd.nextFloat() * 1.8f, (1 + rnd.nextInt(2)).toFloat(), 6f + rnd.nextFloat() * 8f, rnd.nextFloat() * 6.28f) }
    }
    val t by rememberInfiniteTransition(label = "stripSnow").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "stripSnowT",
    )
    Canvas(modifier) {
        for (f in flakes) {
            // speed là số vòng nguyên trong một chu kỳ để vòng lặp liền mạch.
            val y = ((f.y + t * f.speed) % 1f) * size.height
            val x = f.x * size.width + sin(t * 6.2832f + f.phase) * f.drift * density / 2f
            val c = Offset(x, y)
            if (f.shaped) drawSnowflake(c, (2.4f + f.r) * density, f.phase + t * 6.2832f, Color.White.copy(alpha = 0.85f))
            else drawCircle(Color.White.copy(alpha = 0.8f), radius = f.r * density, center = c)
        }
    }
}
