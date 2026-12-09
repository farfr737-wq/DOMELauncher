package dev.hy.dome

import org.json.JSONArray
import org.json.JSONObject

enum class Kind { APP, WIDGET, FOLDER, DESK }

/** Форма иконки контейнера: 0 — скруглённый квадрат, 1 — круг, 2 — «капля». */
const val SHAPE_ROUND = 0
const val SHAPE_CIRCLE = 1
const val SHAPE_DROP = 2

/**
 * Один элемент дерева. Корень (рабочий стол) — виртуальный контейнер с id = 0.
 * FOLDER — сетка иконок с автораскладкой (поле order).
 * DESK   — свободный «рабочий стол» со страницами, ячейками (x, y, page) и виджетами.
 */
data class Node(
    val id: Long,
    val parent: Long,
    val kind: Kind,
    val name: String = "",
    val pkg: String = "",
    val cls: String = "",
    val widgetId: Int = -1,
    val page: Int = 0,
    val x: Int = 0,
    val y: Int = 0,
    val w: Int = 1,
    val h: Int = 1,
    val order: Int = 0,
    val locked: Boolean = false,
    val pages: Int = 1,
    val shape: Int = SHAPE_ROUND,
    /** Путь относительно filesDir, например icons/12-1700000000.webp */
    val iconPath: String? = null,
    val bgPath: String? = null,
) {
    val isContainer get() = kind == Kind.FOLDER || kind == Kind.DESK
}

data class Settings(
    val themes: Set<String> = emptySet(),
    val intensity: Float = 0.5f,
    val autoByDate: Boolean = false,
    val offOnSaver: Boolean = true,
    val lockedPkgs: Set<String> = emptySet(),
    val hiddenPkgs: Set<String> = emptySet(),
    val onboarded: Boolean = false,
    val cols: Int = 4,
    val rows: Int = 6,
    val rootPages: Int = 2,
    val rootBg: String? = null,
    val autoLockMin: Int = 0,
    val tipsSeen: Set<String> = emptySet(),
)

data class State(
    val nodes: List<Node> = emptyList(),
    val s: Settings = Settings(),
    val nextId: Long = 1L,
)

// ---------- запросы к дереву ----------

fun State.byId(id: Long): Node? = nodes.firstOrNull { it.id == id }

fun State.children(parent: Long): List<Node> = nodes.filter { it.parent == parent }

fun State.descendants(id: Long): List<Node> {
    val out = ArrayList<Node>()
    val queue = ArrayDeque<Long>()
    queue.add(id)
    while (queue.isNotEmpty()) {
        val cur = queue.removeFirst()
        for (n in nodes) if (n.parent == cur) {
            out.add(n)
            queue.add(n.id)
        }
    }
    return out
}

/** Цепочка предков от самого верхнего до прямого родителя (корень 0 не включается). */
fun State.ancestors(id: Long): List<Node> {
    val out = ArrayList<Node>()
    var cur = byId(id)?.parent ?: 0L
    var guard = 0
    while (cur != 0L && guard++ < 1000) {
        val n = byId(cur) ?: break
        out.add(0, n)
        cur = n.parent
    }
    return out
}

/** Закрытые контейнеры, через которые надо пройти, чтобы дойти до узла (включая сам узел, если он контейнер). */
fun State.lockChain(id: Long): List<Node> {
    val self = byId(id)
    val chain = ancestors(id) + listOfNotNull(self)
    return chain.filter { it.isContainer && it.locked }
}

fun State.hasLockedAncestor(id: Long): Boolean = ancestors(id).any { it.isContainer && it.locked }

/** Пакеты, которые нельзя показывать в поиске и в общем списке приложений. */
fun State.protectedPkgs(): Set<String> {
    val out = HashSet<String>()
    out.addAll(s.lockedPkgs)
    out.addAll(s.hiddenPkgs)
    for (n in nodes) if (n.kind == Kind.APP && hasLockedAncestor(n.id)) out.add(n.pkg)
    return out
}

/** Можно ли поместить узел [id] в контейнер [target] (нельзя в себя и в своего потомка). */
fun State.canMoveInto(id: Long, target: Long): Boolean {
    if (id == target) return false
    if (target == 0L) return true
    val t = byId(target) ?: return false
    if (!t.isContainer) return false
    return ancestors(target).none { it.id == id }
}

fun State.pagesOf(containerId: Long): Int =
    if (containerId == 0L) s.rootPages else (byId(containerId)?.pages ?: 1)

// ---------- JSON ----------

private fun Node.toJson() = JSONObject().apply {
    put("id", id); put("parent", parent); put("kind", kind.name); put("name", name)
    put("pkg", pkg); put("cls", cls); put("widgetId", widgetId); put("page", page)
    put("x", x); put("y", y); put("w", w); put("h", h); put("order", order)
    put("locked", locked); put("pages", pages); put("shape", shape)
    iconPath?.let { put("iconPath", it) }
    bgPath?.let { put("bgPath", it) }
}

private fun nodeFrom(o: JSONObject) = Node(
    id = o.getLong("id"),
    parent = o.getLong("parent"),
    kind = Kind.valueOf(o.getString("kind")),
    name = o.optString("name"),
    pkg = o.optString("pkg"),
    cls = o.optString("cls"),
    widgetId = o.optInt("widgetId", -1),
    page = o.optInt("page", 0),
    x = o.optInt("x", 0),
    y = o.optInt("y", 0),
    w = o.optInt("w", 1),
    h = o.optInt("h", 1),
    order = o.optInt("order", 0),
    locked = o.optBoolean("locked", false),
    pages = o.optInt("pages", 1),
    shape = o.optInt("shape", 0),
    iconPath = o.optString("iconPath").ifEmpty { null },
    bgPath = o.optString("bgPath").ifEmpty { null },
)

private fun Set<String>.toJsonArray() = JSONArray().also { a -> forEach { a.put(it) } }

private fun JSONObject.stringSet(key: String): Set<String> {
    val a = optJSONArray(key) ?: return emptySet()
    return (0 until a.length()).map { a.getString(it) }.toSet()
}

private fun Settings.toJson() = JSONObject().apply {
    put("themes", themes.toJsonArray())
    put("intensity", intensity.toDouble())
    put("autoByDate", autoByDate)
    put("offOnSaver", offOnSaver)
    put("lockedPkgs", lockedPkgs.toJsonArray())
    put("hiddenPkgs", hiddenPkgs.toJsonArray())
    put("onboarded", onboarded)
    put("cols", cols); put("rows", rows); put("rootPages", rootPages)
    rootBg?.let { put("rootBg", it) }
    put("autoLockMin", autoLockMin)
    put("tipsSeen", tipsSeen.toJsonArray())
}

private fun settingsFrom(o: JSONObject) = Settings(
    themes = o.stringSet("themes"),
    intensity = o.optDouble("intensity", 0.5).toFloat(),
    autoByDate = o.optBoolean("autoByDate", false),
    offOnSaver = o.optBoolean("offOnSaver", true),
    lockedPkgs = o.stringSet("lockedPkgs"),
    hiddenPkgs = o.stringSet("hiddenPkgs"),
    onboarded = o.optBoolean("onboarded", false),
    cols = o.optInt("cols", 4).coerceIn(3, 6),
    rows = o.optInt("rows", 6).coerceIn(4, 8),
    rootPages = o.optInt("rootPages", 2).coerceIn(1, 10),
    rootBg = o.optString("rootBg").ifEmpty { null },
    autoLockMin = o.optInt("autoLockMin", 0),
    tipsSeen = o.stringSet("tipsSeen"),
)

fun State.toJson(): JSONObject = JSONObject().apply {
    put("v", 1)
    put("next", nextId)
    put("settings", s.toJson())
    put("nodes", JSONArray().also { a -> nodes.forEach { a.put(it.toJson()) } })
}

fun stateFromJson(text: String): State {
    val o = JSONObject(text)
    val arr = o.getJSONArray("nodes")
    val nodes = (0 until arr.length()).map { nodeFrom(arr.getJSONObject(it)) }
    val maxId = nodes.maxOfOrNull { it.id } ?: 0L
    return State(
        nodes = nodes,
        s = settingsFrom(o.optJSONObject("settings") ?: JSONObject()),
        nextId = maxOf(o.optLong("next", 1L), maxId + 1),
    )
}

/** Копия для экспорта в файл: без закрытых папок/приложений и без настроек замков. */
fun State.withoutSecrets(): State {
    val doomed = HashSet<Long>()
    for (n in nodes) {
        val locked = (n.isContainer && n.locked) ||
            (n.kind == Kind.APP && (n.pkg in s.lockedPkgs || n.pkg in s.hiddenPkgs))
        if (locked) {
            doomed.add(n.id)
            descendants(n.id).forEach { doomed.add(it.id) }
        }
    }
    return copy(
        nodes = nodes.filter { it.id !in doomed },
        s = s.copy(lockedPkgs = emptySet(), hiddenPkgs = emptySet()),
    )
}

/** Состояние после импорта: виджеты привязаны к конкретному телефону, замки сброшены. */
fun State.sanitizedForImport(): State = copy(
    nodes = nodes.filter { it.kind != Kind.WIDGET }.map { it.copy(locked = false) },
    s = s.copy(lockedPkgs = emptySet(), hiddenPkgs = emptySet(), onboarded = true),
)
