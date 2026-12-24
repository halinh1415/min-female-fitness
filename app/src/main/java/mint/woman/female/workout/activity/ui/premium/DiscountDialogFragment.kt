package mint.woman.female.workout.activity.ui.premium

import android.app.Dialog
import android.content.DialogInterface
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import com.android.billingclient.api.ProductDetails
import kotlinx.coroutines.delay
import mint.woman.female.workout.R
import mint.woman.female.workout.season.RemoteOrLocalImage
import mint.woman.female.workout.season.SeasonPromo
import mint.woman.female.workout.utils.MyPreference
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * Vé ưu đãi giảm 50% toàn màn hình (Jetpack Compose, cùng bố cục với Home Workout, màu hồng của Min):
 * đồng hồ đếm ngược tới hết đợt, giá năm giảm kèm giá gốc gạch ngang, giá quy ra tháng, điều khoản
 * gia hạn và nút mua thẳng base plan yearly-special-50-off. Đợt sale lễ ([SeasonPromo]) thêm ảnh lễ
 * và tên đợt ở đầu vé.
 *
 * Dùng khi: trúng LuckyDraw, bấm thẻ Flash Sale ở Home, bấm Premium trong lúc đang có đợt giảm giá
 * ([showIfPromoActive]).
 */
class DiscountDialogFragment : DialogFragment() {

    /** Host activity nào cần biết người dùng đã đóng ưu đãi thì implement interface này. */
    interface DismissListener {
        fun onDiscountDialogDismissed()
    }

    private lateinit var premiumViewModel: PremiumViewModel
    private var offer by mutableStateOf<DiscountOffer?>(null)
    private var endTime = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NORMAL, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val duration = arguments?.getLong(ARG_DURATION, DEFAULT_DURATION) ?: DEFAULT_DURATION
        val preference = MyPreference(requireContext())
        val now = System.currentTimeMillis()
        val saved = preference.promoEndTime
        // Mở lại vé (hoặc xoay màn hình) không được bắt đầu lại đồng hồ ưu đãi.
        endTime = if (saved > 0L) saved else (now + duration).also { if (duration > 0L) preference.promoEndTime = it }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        super.onCreateDialog(savedInstanceState).apply {
            window?.requestFeature(Window.FEATURE_NO_TITLE)
            window?.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
        }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        premiumViewModel = ViewModelProvider(requireActivity())[PremiumViewModel::class.java]
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                DiscountTicket(
                    endTime = endTime,
                    offer = offer,
                    onClaim = ::claim,
                    onClose = ::dismissAllowingStateLoss,
                )
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        premiumViewModel.productSkuDetailsMap.observe(viewLifecycleOwner) { offer = buildOffer(it) }
        // Mua xong (kể cả khi mở từ Settings) thì đóng vé.
        val premiumAtOpen = premiumViewModel.isPremium.value == true
        premiumViewModel.isPremium.observe(viewLifecycleOwner) {
            if (it == true && !premiumAtOpen) dismissAllowingStateLoss()
        }
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
            // Vẽ tràn cả dưới thanh trạng thái/điều hướng (Compose tự chừa khoảng), tránh hai dải trắng.
            WindowCompat.setDecorFitsSystemWindows(this, false)
            statusBarColor = AndroidColor.TRANSPARENT
            navigationBarColor = AndroidColor.TRANSPARENT
            // Nền mờ như Women Workout: lớp phủ trong suốt ~80%, làm nhoè màn phía sau (Android 12+).
            setDimAmount(0f)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                attributes = attributes.apply { blurBehindRadius = 48 }
            }
        }
    }

    /** Giá base plan giảm 50% và giá gốc; null nếu Play chưa trả về (nút nhận sẽ tắt). */
    private fun buildOffer(products: Map<String, ProductDetails>?): DiscountOffer? {
        val yearly = products?.get(InAppKey.PREMIUM_YEARLY) ?: return null
        val special = PaywallOffers.offerByBasePlanId(yearly, InAppKey.YEARLY_SPECIAL_50)
        val sale = PaywallOffers.recurringPhase(special)
        if (special == null || sale == null) {
            Log.w(TAG, "No discounted yearly offer configured for the discount dialog")
            return null
        }
        val original = PaywallOffers.recurringPhase(PaywallOffers.offerByBasePlanId(yearly, InAppKey.YEARLY_BASE))
        return DiscountOffer(
            details = special,
            salePrice = sale.formattedPrice,
            originalPrice = original?.formattedPrice,
            monthlyPrice = monthly(sale),
        )
    }

    /** Giá năm chia 12, định dạng theo đúng tiền tệ (VND không có phần lẻ, ký hiệu đúng vị trí). */
    private fun monthly(phase: ProductDetails.PricingPhase): String = runCatching {
        val currency = Currency.getInstance(phase.priceCurrencyCode)
        NumberFormat.getCurrencyInstance().apply {
            this.currency = currency
            maximumFractionDigits = currency.defaultFractionDigits
            minimumFractionDigits = currency.defaultFractionDigits
        }.format(phase.priceAmountMicros / 12.0 / 1_000_000.0)
    }.getOrDefault(phase.formattedPrice)

    private fun claim() {
        val current = offer ?: return
        if (endTime <= System.currentTimeMillis() || !isAdded) return
        if (!premiumViewModel.isReady) {
            Toast.makeText(requireContext(), R.string.oops_network_error, Toast.LENGTH_SHORT).show()
            premiumViewModel.reloadProducts()
            return
        }
        premiumViewModel.launchSubscription(requireActivity(), InAppKey.PREMIUM_YEARLY, current.details)
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        // onDismiss cũng chạy khi xoay màn hình (view bị huỷ): khi đó không phải người dùng đóng.
        val activity = activity ?: return
        if (activity.isChangingConfigurations || activity.isFinishing) return
        (activity as? DismissListener)?.onDiscountDialogDismissed()
    }

    companion object {
        private const val TAG = "DiscountDialogFragment"
        private const val ARG_DURATION = "duration_millis"
        private const val DEFAULT_DURATION = 60 * 60 * 1000L

        @JvmStatic
        fun newInstance(): DiscountDialogFragment = DiscountDialogFragment()

        @JvmStatic
        fun newInstance(durationMillis: Long): DiscountDialogFragment = DiscountDialogFragment().apply {
            arguments = Bundle().apply { putLong(ARG_DURATION, durationMillis.coerceAtLeast(0L)) }
        }

        /**
         * Đang có đợt giảm 50% và người dùng chưa Premium thì hiện vé ưu đãi (thay cho paywall).
         * @return true nếu đã hiện, nơi gọi không cần mở paywall nữa.
         */
        @JvmStatic
        fun showIfPromoActive(activity: FragmentActivity): Boolean {
            val end = PaywallPromo.activeEndTime(activity, System.currentTimeMillis()) ?: return false
            if (MyPreference(activity).isPremiumMember) return false
            val manager = activity.supportFragmentManager
            if (manager.isStateSaved) return false
            if (manager.findFragmentByTag("discount") == null) {
                newInstance(end - System.currentTimeMillis()).show(manager, "discount")
            }
            return true
        }
    }
}

private class DiscountOffer(
    val details: ProductDetails.SubscriptionOfferDetails,
    val salePrice: String,
    val originalPrice: String?,
    val monthlyPrice: String,
)

// Bảng màu vé của Min (res/values/colors.xml: offer_*).
private val Scrim = listOf(Color(0xE63A0F22), Color(0xE65A1533))
private val TicketTop = listOf(Color(0xFFC2185B), Color(0xFFE91E63), Color(0xFFFF5C8A))
private val Paper = Color(0xFFFFF7FA)
private val Gold = Color(0xFFF4C561)
private val Ink = Color(0xFF1F1A1D)
private val InkMuted = Color(0xFF6B5E66)
private val Cta = listOf(Color(0xFFF9E1A3), Color(0xFFDFA93C))

@Composable
private fun DiscountTicket(endTime: Long, offer: DiscountOffer?, onClaim: () -> Unit, onClose: () -> Unit) {
    var remaining by remember { mutableLongStateOf(endTime - System.currentTimeMillis()) }
    LaunchedEffect(endTime) {
        while (remaining > 0) {
            delay(1000L - System.currentTimeMillis() % 1000L)
            remaining = endTime - System.currentTimeMillis()
        }
    }
    val expired = remaining <= 0
    val pulse by rememberInfiniteTransition(label = "claim").animateFloat(
        initialValue = 1f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "claimScale",
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(Scrim))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 32.dp, vertical = 56.dp),
        ) {
            // ---- Phần trên của vé: ảnh lễ, tiêu đề, đếm ngược, 50% OFF.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomStart = 8.dp, bottomEnd = 8.dp))
                    .background(Brush.verticalGradient(TicketTop))
                    .padding(top = 22.dp, bottom = 22.dp, start = 16.dp, end = 16.dp),
            ) {
                val seasonal = SeasonPromo.isOn()
                if (seasonal) {
                    RemoteOrLocalImage(
                        SeasonPromo.imageUrl(), R.drawable.season_sale,
                        Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp)),
                        alignment = Alignment.CenterEnd,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        SeasonPromo.text("badge") ?: stringResource(R.string.season_badge),
                        color = Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    if (seasonal) SeasonPromo.text("title") ?: stringResource(R.string.season_title)
                    else stringResource(R.string.discount_title),
                    color = if (seasonal) Color.White else Gold,
                    fontSize = if (seasonal) 22.sp else 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontStyle = FontStyle.Italic,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.rotate(-3f),
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val seconds = (remaining.coerceAtLeast(0) + 999) / 1000
                    // Đợt lễ dài nhiều ngày: thêm ô ngày, giờ chỉ 0–23.
                    if (seconds >= 86_400) {
                        Text(
                            stringResource(R.string.season_days_left, (seconds / 86_400).toInt(), "").trim(),
                            color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.18f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    TimeBox(seconds / 3600 % 24)
                    TimeSeparator()
                    TimeBox(seconds % 3600 / 60)
                    TimeSeparator()
                    TimeBox(seconds % 60)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.ld_seg_off, "50%").uppercase(),
                    color = Color.White,
                    fontSize = if (seasonal) 48.sp else 64.sp,
                    lineHeight = if (seasonal) 52.sp else 68.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
            }
            Perforation()
            // ---- Phần dưới (giấy): giá + điều khoản.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 26.dp, bottomEnd = 26.dp))
                    .background(Paper)
                    .padding(vertical = 18.dp, horizontal = 14.dp),
            ) {
                if (offer == null) {
                    Text(stringResource(R.string.discount_price_loading), color = InkMuted, fontSize = 16.sp)
                } else {
                    Text(
                        buildAnnotatedString {
                            append(stringResource(R.string.discount_total_price_format, offer.salePrice).trim())
                            offer.originalPrice?.let { original ->
                                append(" (")
                                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = InkMuted)) { append(original) }
                                append(")")
                            }
                        },
                        color = Ink,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    // Giá quy đổi /tháng nhỏ hơn tổng tiền bị trừ (chính sách Subscriptions).
                    Text(stringResource(R.string.discount_monthly_price_format, offer.monthlyPrice), color = InkMuted, fontSize = 15.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.sub_terms_yearly, offer.salePrice) + "\n" + stringResource(R.string.sub_terms_optional),
                        color = InkMuted, fontSize = 11.sp, lineHeight = 14.sp, textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            val enabled = offer != null && !expired
            Button(
                onClick = onClaim,
                enabled = enabled,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    contentColor = Ink,
                    disabledContentColor = Ink.copy(alpha = 0.6f),
                ),
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .scale(if (enabled) pulse else 1f)
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(Cta), alpha = if (enabled) 1f else 0.5f),
            ) {
                Text(stringResource(R.string.discount_claim), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        Text(
            "✕",
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 22.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f))
                .clickable(onClickLabel = stringResource(R.string.txt_close), onClick = onClose)
                .padding(top = 8.dp),
        )
    }
}

@Composable
private fun TimeBox(value: Long) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.18f)),
    ) {
        Text(String.format(Locale.US, "%02d", value), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TimeSeparator() {
    Text(":", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
}

/** Đường răng cưa giữa hai nửa vé (nét đứt trên nền trong suốt). */
@Composable
private fun Perforation() {
    Canvas(Modifier.fillMaxWidth().height(10.dp)) {
        drawLine(
            color = Color.White.copy(alpha = 0.7f),
            start = Offset(14.dp.toPx(), size.height / 2),
            end = Offset(size.width - 14.dp.toPx(), size.height / 2),
            strokeWidth = 3.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
        )
    }
}
