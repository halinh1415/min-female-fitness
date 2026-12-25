package mint.woman.female.workout.season

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.preference.PreferenceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mint.woman.female.workout.R
import mint.woman.female.workout.notification.NotificationContent
import mint.woman.female.workout.notification.NotificationType
import java.io.File
import java.io.FileOutputStream
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ================================================================ Nhắc thử thách + phần thưởng hoàn thành
//
// Nhắc: gắn vào luật nhắc thông minh sẵn có (SmartNotificationEngine) nên vẫn theo giờ người dùng
// chọn, tối đa 1 thông báo/ngày, tắt khi người dùng tắt nhắc. Trong thời gian tham gia thử thách và
// hôm nay chưa tập, nội dung nhắc đổi thành "Ngày 5/21 · bài hôm nay".
// Hoàn thành: pháo hoa + chứng nhận (ảnh vẽ bằng Canvas) để chia sẻ; tự mở 1 lần, mở lại bằng nút
// trên thẻ thử thách.

object ChallengeReward {
    private const val SHARE_AUTHORITY_SUFFIX = ".fileprovider"
    private const val SHARE_DIR = "share"

    private fun prefs(context: Context) = PreferenceManager.getDefaultSharedPreferences(context)
    private fun celebratedKey() = "CHALLENGE_CELEBRATED_${EventChallenge.id}"

    /**
     * Nội dung nhắc thử thách, null nếu không trong thử thách / đã xong / hôm nay đã tập.
     * Gọi trên luồng phụ (đọc lịch sử tập).
     */
    @JvmStatic
    fun reminder(context: Context): NotificationContent? = runCatching {
        if (EventChallenge.joinedDay(context) < 0) return null
        val state = EventChallenge.state(context) ?: return null
        if (!state.joined || state.finished || state.todayDone) return null
        // Bỏ thử thách giữa chừng quá lâu (sau hạn + 7 ngày) thì thôi nhắc.
        val today = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis())
        if (today - EventChallenge.joinedDay(context) > state.total + 7) return null
        val day = state.done + 1
        val title = context.getString(R.string.crw_noti_title, day, state.total)
        val message = state.program?.let { context.getString(R.string.crw_noti_msg, it.name) }
            ?: context.getString(R.string.crw_noti_msg_generic)
        NotificationContent(NotificationType.CHALLENGE_DAY, title, message, null)
    }.getOrNull()

    fun shouldCelebrate(context: Context, state: ChallengeState): Boolean =
        state.finished && !prefs(context).getBoolean(celebratedKey(), false)

    fun markCelebrated(context: Context) {
        prefs(context).edit().putBoolean(celebratedKey(), true).apply()
    }

    /** Ảnh chứng nhận 1080×1350 (tỉ lệ 4:5 hợp Instagram/Facebook). */
    fun certificate(context: Context, state: ChallengeState): Bitmap {
        val w = 1080; val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), ChallengeColors[0].toArgb(), ChallengeColors[1].toArgb(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null
        val gold = SeasonGoldColor.toArgb()
        // Lấp lánh nền.
        val rnd = Random(2027)
        repeat(90) {
            p.color = android.graphics.Color.argb(40 + rnd.nextInt(110), 255, 236, 180)
            c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h, 1.5f + rnd.nextFloat() * 3.5f, p)
        }
        // Khung viền vàng.
        p.style = Paint.Style.STROKE; p.strokeWidth = 5f; p.color = gold
        c.drawRoundRect(RectF(44f, 44f, w - 44f, h - 44f), 36f, 36f, p)
        p.strokeWidth = 2f; p.alpha = 120
        c.drawRoundRect(RectF(62f, 62f, w - 62f, h - 62f), 28f, 28f, p)
        p.style = Paint.Style.FILL; p.alpha = 255
        // Huy chương.
        val cx = w / 2f; val cy = 440f; val r = 190f
        p.color = gold; p.alpha = 70
        for (i in 0 until 16) {
            val a = i * PI.toFloat() / 8f
            c.drawLine(cx, cy, cx + cos(a) * (r + 70f), cy + sin(a) * (r + 70f), p.apply { strokeWidth = 6f })
        }
        p.alpha = 255
        p.shader = RadialGradient(cx - 50f, cy - 60f, r * 1.4f, intArrayOf(0xFFFFF1C2.toInt(), gold, 0xFFC9A040.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r, p)
        p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = 6f; p.color = 0x66000000
        c.drawCircle(cx, cy, r - 22f, p)
        p.style = Paint.Style.FILL
        val ink = SeasonInkColor.toArgb()
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; color = ink; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        text.textSize = 170f
        c.drawText(state.total.toString(), cx, cy + 50f, text)
        text.textSize = 40f; text.letterSpacing = 0.2f
        c.drawText(context.getString(R.string.crw_days).uppercase(), cx, cy + 112f, text)
        text.letterSpacing = 0f
        // Chữ.
        fun line(s: String, y: Float, size: Float, color: Int, bold: Boolean) {
            text.textSize = size; text.color = color
            text.typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
            var t = s
            while (text.measureText(t) > w - 160f && t.length > 4) t = t.dropLast(2) + "…"
            c.drawText(t, cx, y, text)
        }
        line(state.badge, 760f, 46f, gold, true)
        line(context.getString(R.string.crw_cert_title), 860f, 74f, android.graphics.Color.WHITE, true)
        line(state.title, 950f, 46f, android.graphics.Color.WHITE, false)
        line(context.getString(R.string.crw_days_workouts, state.total), 1030f, 40f, 0xCCFFFFFF.toInt(), false)
        line(context.getString(R.string.crw_awarded, DateFormat.getDateInstance(DateFormat.LONG).format(Date())), 1130f, 34f, 0x99FFFFFF.toInt(), false)
        line(context.getString(R.string.app_name), 1250f, 40f, gold, true)
        return bmp
    }

    fun share(context: Context, bitmap: Bitmap, state: ChallengeState) {
        runCatching {
            val dir = File(context.cacheDir, SHARE_DIR).apply { mkdirs() }
            val file = File(dir, "challenge_${EventChallenge.id}.png")
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = FileProvider.getUriForFile(context, context.packageName + SHARE_AUTHORITY_SUFFIX, file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                // ClipData để màn chọn app (chooser) cũng được quyền đọc ảnh xem trước.
                clipData = ClipData.newRawUri("", uri)
                putExtra(Intent.EXTRA_TEXT, context.getString(R.string.crw_share_text, state.total, context.getString(R.string.app_name)))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, context.getString(R.string.crw_share)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            EventChallenge.log(context, "challenge_share")
        }
    }
}

/** Nút khi đã xong thử thách: xem/chia sẻ chứng nhận + ẩn thẻ; tự mở màn chúc mừng lần đầu. */
@Composable
internal fun ChallengeFinishedActions(state: ChallengeState, onClose: () -> Unit) {
    val context = LocalContext.current
    var show by rememberSaveable { mutableStateOf(ChallengeReward.shouldCelebrate(context, state)) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        GoldButton(stringResource(R.string.crw_view)) { show = true }
        Text(
            stringResource(R.string.challenge_close), color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp,
            modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClose).padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
    if (show) {
        ChallengeCelebration(state) {
            show = false
            ChallengeReward.markCelebrated(context)
        }
    }
}

@Composable
private fun ChallengeCelebration(state: ChallengeState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(state.total, state.title) {
        bitmap = withContext(Dispatchers.Default) { runCatching { ChallengeReward.certificate(context, state) }.getOrNull() }
        EventChallenge.log(context, "challenge_celebrate")
    }
    val image: ImageBitmap? = remember(bitmap) { bitmap?.asImageBitmap() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xE6000000))) {
            Fireworks(Modifier.fillMaxSize())
            Column(
                Modifier.align(Alignment.Center).padding(horizontal = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(R.string.challenge_finished_title), color = Color.White, fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Box(
                    Modifier.fillMaxWidth().aspectRatio(0.8f).clip(RoundedCornerShape(18.dp)).background(ChallengeColors[1]),
                    contentAlignment = Alignment.Center,
                ) {
                    image?.let { Image(it, contentDescription = stringResource(R.string.crw_cert_title), modifier = Modifier.fillMaxSize()) }
                }
                Spacer(Modifier.height(20.dp))
                GoldButton(stringResource(R.string.crw_share)) { bitmap?.let { ChallengeReward.share(context, it, state) } }
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.crw_close), color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onDismiss).padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
        }
    }
}

private class Burst(val x: Float, val y: Float, val color: Color, val start: Float, val size: Float)

private val FireworkColors = listOf(Color(0xFFF2D27A), Color(0xFFFF8A80), Color(0xFF80D8FF), Color(0xFFB9F6CA), Color(0xFFFFFFFF), Color(0xFFEA80FC))

/** Pháo hoa lặp nhẹ nhàng sau lưng chứng nhận; tắt khi máy bỏ hiệu ứng động. */
@Composable
private fun Fireworks(modifier: Modifier) {
    val context = LocalContext.current
    if (remember { animationsOff(context) }) return
    val bursts = remember {
        val rnd = Random(21)
        List(7) { i -> Burst(0.12f + rnd.nextFloat() * 0.76f, 0.08f + rnd.nextFloat() * 0.4f, FireworkColors[i % FireworkColors.size], i / 7f, 0.16f + rnd.nextFloat() * 0.1f) }
    }
    val t by rememberInfiniteTransition(label = "fireworks").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing)), label = "fireworksT",
    )
    Canvas(modifier) {
        for (b in bursts) {
            val local = (((t - b.start) % 1f + 1f) % 1f) / 0.45f
            if (local > 1f) continue
            val ease = 1f - (1f - local) * (1f - local)
            val radius = ease * size.minDimension * b.size
            val alpha = (1f - local).coerceIn(0f, 1f)
            val center = Offset(b.x * size.width, b.y * size.height)
            val drop = local * local * 26.dp.toPx()
            for (k in 0 until 20) {
                val a = k * (2f * PI.toFloat() / 20f)
                val pos = Offset(center.x + cos(a) * radius, center.y + sin(a) * radius + drop)
                drawCircle(b.color.copy(alpha = alpha), radius = (2.6f - local * 1.2f).dp.toPx(), center = pos)
                // Vệt sáng mờ phía sau mỗi tia.
                val tail = Offset(center.x + cos(a) * radius * 0.78f, center.y + sin(a) * radius * 0.78f + drop * 0.8f)
                drawCircle(b.color.copy(alpha = alpha * 0.35f), radius = (1.6f - local * 0.8f).dp.toPx(), center = tail)
            }
        }
    }
}
