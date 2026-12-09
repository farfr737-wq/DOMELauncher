package dev.hy.dome

/** Чистые функции над состоянием: размещение, перенос, удаление. Ничего не знают про UI. */

data class Spot(val page: Int, val x: Int, val y: Int)

private fun overlap(ax: Int, ay: Int, aw: Int, ah: Int, bx: Int, by: Int, bw: Int, bh: Int) =
    ax < bx + bw && bx < ax + aw && ay < by + bh && by < ay + ah

fun State.kindOf(containerId: Long): Kind =
    if (containerId == 0L) Kind.DESK else byId(containerId)?.kind ?: Kind.DESK

fun State.isFree(parent: Long, page: Int, x: Int, y: Int, w: Int, h: Int, ignore: Long = -1L): Boolean {
    if (x < 0 || y < 0 || x + w > s.cols || y + h > s.rows) return false
    return nodes.none {
        it.parent == parent && it.id != ignore && it.page == page && overlap(x, y, w, h, it.x, it.y, it.w, it.h)
    }
}

fun State.findFree(parent: Long, w: Int, h: Int): Spot? {
    for (p in 0 until pagesOf(parent)) {
        for (y in 0..(s.rows - h)) for (x in 0..(s.cols - w)) {
            if (isFree(parent, p, x, y, w, h)) return Spot(p, x, y)
        }
    }
    return null
}

const val MAX_PAGES = 10

fun State.withExtraPage(parent: Long): State? {
    val cur = pagesOf(parent)
    if (cur >= MAX_PAGES) return null
    return if (parent == 0L) copy(s = s.copy(rootPages = cur + 1))
    else copy(nodes = nodes.map { if (it.id == parent) it.copy(pages = cur + 1) else it })
}

/** Кладёт узел в первое свободное место контейнера; null, если места нет совсем. */
fun State.placed(n: Node): State? {
    if (kindOf(n.parent) == Kind.FOLDER) {
        val order = (children(n.parent).maxOfOrNull { it.order } ?: -1) + 1
        return copy(nodes = nodes + n.copy(order = order, page = 0, x = 0, y = 0))
    }
    val spot = findFree(n.parent, n.w, n.h)
    if (spot != null) return copy(nodes = nodes + n.copy(page = spot.page, x = spot.x, y = spot.y))
    val withPage = withExtraPage(n.parent) ?: return null
    val np = pagesOf(n.parent)
    return withPage.copy(nodes = withPage.nodes + n.copy(page = np, x = 0, y = 0))
}

fun State.remove(id: Long): State {
    val doomed = descendants(id).map { it.id }.toSet() + id
    return copy(nodes = nodes.filter { it.id !in doomed })
}

fun State.update(id: Long, f: (Node) -> Node): State =
    copy(nodes = nodes.map { if (it.id == id) f(it) else it })

/** Перенос внутри того же рабочего стола на свободную ячейку. */
fun State.moveToCell(id: Long, page: Int, x: Int, y: Int): State? {
    val n = byId(id) ?: return null
    if (!isFree(n.parent, page, x, y, n.w, n.h, ignore = id)) return null
    return update(id) { it.copy(page = page, x = x, y = y) }
}

/** Перенос в другой контейнер (в первое свободное место). */
fun State.moveInto(id: Long, target: Long): State? {
    val n = byId(id) ?: return null
    if (!canMoveInto(id, target)) return null
    if (n.kind == Kind.WIDGET && kindOf(target) == Kind.FOLDER) return null
    val without = copy(nodes = nodes.filter { it.id != id })
    return without.placed(n.copy(parent = target))
}

/** Перестановка в папке: узел [id] встаёт перед [beforeId] (null — в конец). */
fun State.reorder(id: Long, beforeId: Long?): State {
    val n = byId(id) ?: return this
    val siblings = children(n.parent).sortedBy { it.order }.filter { it.id != id }.toMutableList()
    val idx = if (beforeId == null) siblings.size else siblings.indexOfFirst { it.id == beforeId }.let { if (it < 0) siblings.size else it }
    siblings.add(idx, n)
    val orders = siblings.mapIndexed { i, s -> s.id to i }.toMap()
    return copy(nodes = nodes.map { if (it.parent == n.parent && it.id in orders) it.copy(order = orders.getValue(it.id)) else it })
}

/** Бросили приложение [a] на приложение [b]: на месте b появляется папка с обоими. */
fun State.makeFolder(a: Long, b: Long): State? {
    val na = byId(a) ?: return null
    val nb = byId(b) ?: return null
    if (na.kind != Kind.APP || nb.kind != Kind.APP || na.id == nb.id) return null
    val fid = nextId
    val folder = Node(
        id = fid, parent = nb.parent, kind = Kind.FOLDER, name = "Папка",
        page = nb.page, x = nb.x, y = nb.y, order = nb.order,
    )
    val moved = nodes.map {
        when (it.id) {
            nb.id -> it.copy(parent = fid, order = 0, page = 0, x = 0, y = 0)
            na.id -> it.copy(parent = fid, order = 1, page = 0, x = 0, y = 0)
            else -> it
        }
    }
    return copy(nodes = moved + folder, nextId = nextId + 1)
}

/** После смены размера сетки возвращает вылезшие за границы элементы в видимую область. */
fun State.relayout(): State {
    var st = this
    val deskIds = listOf(0L) + nodes.filter { it.kind == Kind.DESK }.map { it.id }
    for (d in deskIds) {
        val bad = st.nodes.filter { it.parent == d && (it.x + it.w > st.s.cols || it.y + it.h > st.s.rows) }
        for (b in bad) {
            val shrunk = b.copy(w = minOf(b.w, st.s.cols), h = minOf(b.h, st.s.rows))
            st = st.copy(nodes = st.nodes.filter { it.id != b.id })
            st = st.placed(shrunk) ?: st.copy(nodes = st.nodes + shrunk.copy(page = 0, x = 0, y = 0))
        }
    }
    return st
}

/** Уменьшает число страниц, если последняя пуста (и страниц больше одной). */
fun State.dropLastPageIfEmpty(parent: Long): State {
    val pages = pagesOf(parent)
    if (pages <= 1) return this
    if (nodes.any { it.parent == parent && it.page == pages - 1 }) return this
    return if (parent == 0L) copy(s = s.copy(rootPages = pages - 1))
    else update(parent) { it.copy(pages = pages - 1) }
}

fun State.newId(): Pair<Long, State> = nextId to copy(nextId = nextId + 1)
