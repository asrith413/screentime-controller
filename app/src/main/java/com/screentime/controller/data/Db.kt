package com.screentime.controller.data

import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.screentime.controller.rules.Limits
import com.screentime.controller.rules.Plan
import com.screentime.controller.rules.Spec
import com.screentime.controller.rules.Week
import com.screentime.controller.rules.sitesOf
import com.screentime.controller.rules.webTarget
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

fun today(): Long = LocalDate.now().toEpochDay()

/** One limit: on an app, a website, a short-video section, or a group of them. */
@Entity
data class Rule(
    /** What it covers, or [GROUP] and a number for a group. */
    @PrimaryKey val id: String,
    val label: String,
    val message: String,
    val spec: Spec,
    val nextSpec: Spec?,
    val nextFromDay: Long,
) {
    val isGroup get() = id.startsWith(GROUP)

    fun plan(day: Long): Plan = Plan(spec, nextSpec, nextFromDay).on(day)

    companion object {
        const val GROUP = "group:"

        fun of(id: String, label: String, message: String, plan: Plan) =
            Rule(id, label, message, plan.active, plan.pending, plan.pendingFromDay)
    }
}

/** Today's use of one target. The column is called pkg because it once held only apps. */
@Entity(primaryKeys = ["day", "pkg"])
data class DailyUsage(val day: Long, val pkg: String, val usedMs: Long, val opens: Int)

@Entity
data class OpenRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val pkg: String,
    val minutes: Int,
    val reason: String,
)

/** Phone use on one day, with the goal at that time. Kept here because the phone forgets after about a week. */
@Entity
data class DayTotal(@PrimaryKey val day: Long, val hours: List<Long>, val opens: Int, val goalMinutes: Int) {
    val totalMs get() = hours.sum()
}

/** Writes a spec as "targets|minutes,opens|minutes,opens|days". Targets never contain spaces or bars. */
class Converters {
    @TypeConverter
    fun specToText(spec: Spec?): String? = spec?.run {
        listOf(targets.joinToString(" "), text(week.most), text(week.other), week.otherDays.joinToString("")).joinToString("|")
    }

    @TypeConverter
    fun textToSpec(text: String?): Spec? = text?.split("|")?.let { (targets, most, other, days) ->
        Spec(
            targets.split(" ").filterTo(LinkedHashSet()) { it.isNotEmpty() },
            Week(limits(most), limits(other), days.mapTo(LinkedHashSet()) { it.digitToInt() }),
        )
    }

    @TypeConverter
    fun hoursToText(hours: List<Long>): String = hours.joinToString(",")

    @TypeConverter
    fun textToHours(text: String): List<Long> = text.split(",").map { it.toLong() }

    private fun text(limits: Limits) = "${limits.minutes ?: ""},${limits.opens ?: ""}"
    private fun limits(text: String) = text.split(",").let { (m, o) -> Limits(m.toIntOrNull(), o.toIntOrNull()) }
}

@androidx.room.Dao
interface GuardDao {
    @Query("SELECT * FROM Rule ORDER BY label COLLATE NOCASE")
    fun rules(): Flow<List<Rule>>

    @Upsert suspend fun saveRule(rule: Rule)

    @Query("SELECT * FROM DailyUsage WHERE day = :day")
    suspend fun usageOn(day: Long): List<DailyUsage>

    @Query("SELECT * FROM DailyUsage WHERE day >= :day")
    fun usageSince(day: Long): Flow<List<DailyUsage>>

    @Upsert suspend fun saveUsage(usage: List<DailyUsage>)

    @Insert suspend fun addOpen(record: OpenRecord)

    @Query("SELECT * FROM OpenRecord WHERE day >= :day")
    fun opensSince(day: Long): Flow<List<OpenRecord>>

    @Query("SELECT * FROM DayTotal ORDER BY day")
    fun totals(): Flow<List<DayTotal>>

    @Upsert suspend fun saveTotals(totals: List<DayTotal>)
}

@Database(entities = [Rule::class, DailyUsage::class, OpenRecord::class, DayTotal::class], version = 2, exportSchema = false)
@TypeConverters(Converters::class)
abstract class GuardDb : RoomDatabase() {
    abstract fun dao(): GuardDao
}

/** Version 0.2 kept one row per app. Each becomes a rule that also covers that app's website. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `Rule` (`id` TEXT NOT NULL, `label` TEXT NOT NULL, `message` TEXT NOT NULL, " +
                "`spec` TEXT NOT NULL, `nextSpec` TEXT, `nextFromDay` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `DayTotal` (`day` INTEGER NOT NULL, `hours` TEXT NOT NULL, " +
                "`opens` INTEGER NOT NULL, `goalMinutes` INTEGER NOT NULL, PRIMARY KEY(`day`))",
        )
        val convert = Converters()
        db.query(
            "SELECT pkg, label, message, pendingFromDay, hasPending, minutes, opens, pendingMinutes, pendingOpens FROM AppRule",
        ).use { row ->
            fun limits(at: Int) = Limits(
                if (row.isNull(at)) null else row.getInt(at), if (row.isNull(at + 1)) null else row.getInt(at + 1),
            )
            while (row.moveToNext()) {
                val pkg = row.getString(0)
                val waiting = row.getInt(4) == 1
                if (limits(5).isEmpty && !waiting) continue // limits that were already removed
                val targets = setOf(pkg) + sitesOf(listOf(pkg)).map(::webTarget)
                db.execSQL(
                    "INSERT INTO Rule (id, label, message, spec, nextSpec, nextFromDay) VALUES (?, ?, ?, ?, ?, ?)",
                    arrayOf(
                        pkg, row.getString(1), row.getString(2), convert.specToText(Spec(targets, Week(limits(5)))),
                        if (waiting) convert.specToText(Spec(targets, Week(limits(7)))) else null, row.getLong(3),
                    ),
                )
            }
        }
        db.execSQL("DROP TABLE AppRule")
    }
}
