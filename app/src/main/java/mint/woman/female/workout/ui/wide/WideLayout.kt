package mint.woman.female.workout.ui.wide

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Màn gập mở / máy tính bảng: nội dung thiết kế cho điện thoại gom vào cột giữa rộng tối đa
 * [WideContentMax] (bằng R.dimen.wide_content_max của màn XML). Màn điện thoại: không đổi gì.
 */
val WideContentMax: Dp = 720.dp

/** Đặt ngay sau verticalScroll(...) của Column chính: cột giữa, vùng cuộn vẫn rộng hết màn. */
fun Modifier.wideColumn(): Modifier =
    this.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = WideContentMax).fillMaxWidth()

/** Cho LazyColumn: lề thêm mỗi bên để nội dung thành cột giữa (cộng vào contentPadding ngang). */
@Composable
fun wideSidePadding(): Dp {
    val w = LocalConfiguration.current.screenWidthDp.dp
    return if (w > WideContentMax) (w - WideContentMax) / 2 else 0.dp
}

/** Ảnh bìa trong cột giữa (wideColumn / LazyColumn có lề wideSidePadding) vẫn tràn hết màn. */
@Composable
fun Modifier.bleedWide(): Modifier {
    val side = wideSidePadding()
    if (side == 0.dp) return this
    return this.layout { m, c ->
        val e = side.roundToPx()
        val w = c.maxWidth + 2 * e
        val p = m.measure(c.copy(minWidth = w, maxWidth = w))
        layout(c.maxWidth, p.height) { p.place(-e, 0) }
    }
}

/** Tỉ lệ ảnh bìa: màn rộng dùng ảnh dẹt hơn để không chiếm gần hết màn. */
@Composable
fun heroAspect(phone: Float): Float = if (wideSidePadding() > 0.dp) 2.2f else phone
