package mint.woman.female.workout.season

import android.content.Context
import mint.woman.female.workout.model.ProgramObject
import mint.woman.female.workout.utils.HistoryDatabase
import mint.woman.female.workout.utils.JsonHelper
import mint.woman.female.workout.utils.MyPreference
import java.util.concurrent.TimeUnit

/** Chỗ nối bộ theo mùa (Season.kt) với app này: Premium, ngày đã tập, danh sách bài. */
object SeasonApp {
    fun isPremium(context: Context): Boolean = MyPreference(context).isPremiumMember

    /**
     * Ngày có bài tập xong, dạng số ngày từ epoch như Season.kt dùng (Min lưu dateId theo mili-giây nên đổi từ startTime).
     * Gọi ở luồng phụ.
     */
    fun trainedDayIds(context: Context): List<Long> =
        runCatching {
            HistoryDatabase.getDatabase(context).historyDao().getRecentPassedHistory(5000).orEmpty()
                .map { TimeUnit.MILLISECONDS.toDays(it.startTime) }.distinct()
        }.getOrDefault(emptyList())

    fun programs(context: Context): List<SeasonProgram> =
        runCatching { JsonHelper.newInstance(context).allCategoryHashMap.values.toList() }.getOrDefault(emptyList()).map { it.toSeason() }

    private fun ProgramObject.toSeason() =
        SeasonProgram(id, name.orEmpty(), level, premium == 1, type == 2, this)
}
