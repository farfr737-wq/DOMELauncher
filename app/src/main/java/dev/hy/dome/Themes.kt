package dev.hy.dome

import android.content.Context
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import java.time.LocalDate

enum class Particle { SNOW, LEAF, PETAL, BAT, CONFETTI, HEART }
enum class Decor { SNOWCAP, COBWEB, EGG, LEAF, FLOWER, HAT, HEART }

data class Theme(
    val id: String,
    val name: String,
    val blurb: String,
    val particles: List<Particle>,
    val decor: Decor?,
    val accent: Long,
    /** Лёгкая цветная вуаль поверх обоев (ARGB). */
    val wash: Long,
    /** Автоматическое включение по дате; null — только вручную. */
    val window: ((LocalDate) -> Boolean)?,
    val windowText: String,
)

private fun between(d: LocalDate, m1: Int, d1: Int, m2: Int, d2: Int): Boolean {
    val a = d.withMonth(m1).withDayOfMonth(d1)
    val b = d.withMonth(m2).withDayOfMonth(d2)
    return if (!b.isBefore(a)) !d.isBefore(a) && !d.isAfter(b) else !d.isBefore(a) || !d.isAfter(b)
}

/** Православная Пасха (юлианский календарь + 13 дней, верно для 1900–2099). */
fun orthodoxEaster(year: Int): LocalDate {
    val a = year % 4
    val b = year % 7
    val c = year % 19
    val d = (19 * c + 15) % 30
    val e = (2 * a + 4 * b - d + 34) % 7
    val month = (d + e + 114) / 31
    val day = (d + e + 114) % 31 + 1
    return LocalDate.of(year, month, day).plusDays(13)
}

val DEFAULT_ACCENT = 0xFF7CC4FFL

val ALL_THEMES: List<Theme> = listOf(
    Theme(
        "newyear", "Новый год", "Лёгкий снег и сугробы на иконках и виджетах",
        listOf(Particle.SNOW), Decor.SNOWCAP, 0xFF7CC4FF, 0x1A3A6EA5,
        { between(it, 12, 15, 1, 14) }, "15 декабря – 14 января"
    ),
    Theme(
        "halloween", "Хэллоуин", "Летучие мыши и паутина в углах иконок",
        listOf(Particle.BAT), Decor.COBWEB, 0xFFFF8A1F, 0x33200A30,
        { between(it, 10, 20, 11, 2) }, "20 октября – 2 ноября"
    ),
    Theme(
        "easter", "Пасха", "Пастельные цветы и расписные яйца",
        listOf(Particle.PETAL), Decor.EGG, 0xFFB9E3A3, 0x14FFE3F1,
        { d -> val e = orthodoxEaster(d.year); !d.isBefore(e.minusDays(7)) && !d.isAfter(e) }, "неделя до православной Пасхи"
    ),
    Theme(
        "autumn", "Осень", "Падающие листья и тёплые тона",
        listOf(Particle.LEAF), Decor.LEAF, 0xFFFFB347, 0x1AA85A10,
        { between(it, 9, 15, 11, 15) }, "15 сентября – 15 ноября"
    ),
    Theme(
        "spring", "Весна", "Лепестки и цветы на иконках",
        listOf(Particle.PETAL), Decor.FLOWER, 0xFFFF9EC4, 0x12FFB6D4,
        { between(it, 3, 1, 5, 20) }, "1 марта – 20 мая"
    ),
    Theme(
        "birthday", "День рождения", "Конфетти и праздничные колпаки",
        listOf(Particle.CONFETTI), Decor.HAT, 0xFFFFD166, 0x10FF66AA,
        null, "только вручную"
    ),
    Theme(
        "valentine", "День влюблённых", "Лёгкие сердечки",
        listOf(Particle.HEART), Decor.HEART, 0xFFFF6B8B, 0x14FF4D6D,
        { between(it, 2, 7, 2, 14) }, "7 – 14 февраля"
    ),
)

fun themeById(id: String): Theme? = ALL_THEMES.firstOrNull { it.id == id }

/** Включённые вручную + подошедшие по дате (если включено автоподключение). */
fun activeThemes(s: Settings, today: LocalDate = LocalDate.now()): List<Theme> =
    ALL_THEMES.filter { t ->
        t.id in s.themes || (s.autoByDate && t.window?.invoke(today) == true)
    }

/** Нужно ли сейчас подавить анимации (экономия заряда или «убрать анимации» в системе). */
fun reduceMotion(ctx: Context, s: Settings): Boolean {
    val systemOff = runCatching {
        AndroidSettings.Global.getFloat(ctx.contentResolver, AndroidSettings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
    val saver = s.offOnSaver && (ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
    return systemOff || saver
}
