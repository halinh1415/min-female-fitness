package mint.woman.female.workout.utils;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import java.util.regex.Pattern;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ScrollView;

import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import mint.woman.female.workout.R;

/**
 * Màn gập mở / máy tính bảng: layout thiết kế cho điện thoại bị kéo giãn hết chiều ngang.
 * Tìm các vùng cuộn dọc rộng toàn màn và đệm hai bên để nội dung là một cột giữa rộng tối đa
 * R.dimen.wide_content_max (toolbar, nền, thanh cuộn vẫn tràn màn). Màn hẹp hơn mức đó: không đổi gì.
 * View khác muốn gom cột (vd thanh nút dưới paywall): android:tag="wide_center" (đệm trong) hoặc
 * "wide_margin" (lề ngoài, giữ nền thẻ); "wide_skip" = vùng cuộn có ảnh tràn màn, chỉ gom các con được đánh dấu.
 * Chạy lại mỗi lần layout (fragment / xoay / gập-mở) nên không cần sửa từng màn.
 */
public final class WideScreenHelper {

    private static final int TAG_ORIG_PAD = R.id.tag_wide_orig_padding;

    private WideScreenHelper() { }

    /** Màn tập / video / toàn màn giữ nguyên (khớp theo tên activity). */
    private static final Pattern FULL_SCREEN = Pattern.compile(
            "Splash|Loading|LockScreen|Workout|Doing|Play|Video|Rest|Ready|Countdown|Camera|Lesson|Training|Exercise|Timer|Lucky");

    /** Gọi trong Application.onCreate(): áp cho mọi activity của app trừ màn toàn màn hình. */
    public static void register(Application app) {
        final String appPackage = app.getClass().getPackage().getName();
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle b) {
                String n = a.getClass().getName();
                if (n.startsWith(appPackage) && !FULL_SCREEN.matcher(a.getClass().getSimpleName()).find()) apply(a);
            }
            @Override public void onActivityStarted(Activity a) { }
            @Override public void onActivityResumed(Activity a) { }
            @Override public void onActivityPaused(Activity a) { }
            @Override public void onActivityStopped(Activity a) { }
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
            @Override public void onActivityDestroyed(Activity a) { }
        });
    }

    public static void apply(Activity activity) {
        final View root = activity.getWindow().getDecorView();
        final int maxPx = activity.getResources().getDimensionPixelSize(R.dimen.wide_content_max);
        root.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                View content = activity.findViewById(android.R.id.content);
                if (content == null) return;
                int full = content.getWidth();
                if (full <= 0) return;
                walk(content, full, maxPx);
            }
        });
    }

    private static void walk(View v, int full, int maxPx) {
        if (v.getVisibility() == View.GONE) return;
        Object tag = v.getTag();
        if ("wide_margin".equals(tag)) {
            margin(v, maxPx);
            return;
        }
        if (!"wide_skip".equals(tag) && (isVerticalScroller(v) || "wide_center".equals(tag))) {
            if (center(v, full, maxPx)) return; // con bên trong đã nằm trong cột giữa
        }
        // Không đi vào list dọc (con là item); list ngang / ViewPager2 thì vào (trang có thể chứa vùng cuộn).
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) walk(g.getChildAt(i), full, maxPx);
        }
    }

    private static boolean isVerticalScroller(View v) {
        if (v instanceof NestedScrollView || v instanceof ScrollView) return true;
        if (v instanceof RecyclerView) {
            RecyclerView.LayoutManager lm = ((RecyclerView) v).getLayoutManager();
            if (lm instanceof LinearLayoutManager) {
                return ((LinearLayoutManager) lm).getOrientation() == RecyclerView.VERTICAL;
            }
            return lm != null && lm.canScrollVertically() && !lm.canScrollHorizontally();
        }
        return false;
    }

    /** android:tag="wide_margin": thu hẹp bằng lề ngoài (giữ nền / thẻ của chính view). */
    private static void margin(View v, int maxPx) {
        if (!(v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) || !(v.getParent() instanceof View)) return;
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
        int[] orig = (int[]) v.getTag(TAG_ORIG_PAD);
        if (orig == null) {
            orig = new int[]{lp.leftMargin, lp.rightMargin};
            v.setTag(TAG_ORIG_PAD, orig);
        }
        int pw = ((View) v.getParent()).getWidth();
        int side = pw > maxPx ? (pw - maxPx) / 2 : 0;
        if (lp.leftMargin != orig[0] + side || lp.rightMargin != orig[1] + side) {
            lp.leftMargin = orig[0] + side;
            lp.rightMargin = orig[1] + side;
            lp.setMarginStart(lp.leftMargin);
            lp.setMarginEnd(lp.rightMargin);
            v.setLayoutParams(lp);
        }
    }

    /** @return true nếu view này là cột giữa (đã/được đệm). */
    private static boolean center(View v, int full, int maxPx) {
        int[] orig = (int[]) v.getTag(TAG_ORIG_PAD);
        int w = v.getWidth();
        // Chỉ vùng cuộn rộng gần toàn màn (không đụng vùng cuộn trong thẻ / dialog / cột phụ).
        boolean wide = w >= full * 0.9f && w > maxPx;
        if (!wide && orig == null) return false;
        if (orig == null) {
            orig = new int[]{v.getPaddingLeft(), v.getPaddingRight()};
            v.setTag(TAG_ORIG_PAD, orig);
        }
        int side = wide ? (w - maxPx) / 2 : 0;
        int left = orig[0] + side, right = orig[1] + side;
        if (v.getPaddingLeft() != left || v.getPaddingRight() != right) {
            if (v instanceof ViewGroup) ((ViewGroup) v).setClipToPadding(false);
            v.setScrollBarStyle(View.SCROLLBARS_OUTSIDE_OVERLAY);
            v.setPadding(left, v.getPaddingTop(), right, v.getPaddingBottom());
        }
        return true;
    }
}
