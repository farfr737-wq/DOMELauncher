package dev.hy.dome

import android.app.Application
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.ceil

const val HOST_ID = 1024

class Undo(val label: String, val prev: State, val widgetIds: List<Int>)
class Auth(val title: String, val unlockIds: List<Long>, val then: () -> Unit)
class PinSetup(val onDone: () -> Unit)
class PendingWidget(val id: Int, val info: AppWidgetProviderInfo, val parent: Long)
data class Hit(val label: String, val pkg: String?, val cls: String?, val container: Long?, val path: String)

class LauncherVM(private val app: Application) : AndroidViewModel(app) {
    var st by mutableStateOf(Store.load(app)); private set
    var apps by mutableStateOf<List<AppInfo>>(emptyList()); private set

    /** Путь открытых контейнеров от корня; пусто — виден главный экран. */
    val stack = mutableStateListOf<Long>()
    var undo by mutableStateOf<Undo?>(null); private set
    var auth by mutableStateOf<Auth?>(null)
    var pinSetup by mutableStateOf<PinSetup?>(null)
    var toast by mutableStateOf<String?>(null)
    var cell by mutableStateOf(IntSize(270, 300))

    var pending: PendingWidget? = null
    val host = AppWidgetHost(app, HOST_ID)
    val awm: AppWidgetManager = AppWidgetManager.getInstance(app)

    /** Устанавливается Activity: показать системный запрос отпечатка. */
    var bio: ((() -> Unit) -> Unit)? = null
    var bioAvailable by mutableStateOf(false)

    /** Увеличивается при нажатии «Домой», пока лаунчер уже открыт. */
    var homeTick by mutableIntStateOf(0)

    private var saveJob: Job? = null
    private var undoJob: Job? = null
    private val autoMin get() = st.s.autoLockMin

    init {
        refreshApps()
        viewModelScope.launch(Dispatchers.IO) { gc() }
    }

    // ------------------------------------------------------------ состояние

    private fun commit(new: State) {
        st = new
        if (stack.any { new.byId(it) == null }) {
            val keep = stack.takeWhile { new.byId(it) != null }
            stack.clear(); stack.addAll(keep)
        }
        saveJob?.cancel()
        saveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(300)
            Store.save(app, new)
            Backups.auto(app, new)
        }
    }

    private fun mutate(f: (State) -> State?) {
        val n = f(st)
        if (n == null) toast = "Не хватает места" else commit(n)
    }

    fun setSettings(f: (Settings) -> Settings) {
        val old = st.s
        var n = st.copy(s = f(old))
        if (n.s.cols != old.cols || n.s.rows != old.rows) n = n.relayout()
        commit(n)
    }

    fun markSeen(key: String) {
        if (key !in st.s.tipsSeen) setSettings { it.copy(tipsSeen = it.tipsSeen + key) }
    }

    fun seen(key: String) = key in st.s.tipsSeen

    // ------------------------------------------------------------ приложения

    fun refreshApps() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { Apps.load(app) }
            apps = list
            if (list.isEmpty()) return@launch
            val installed = list.map { it.pkg }.toSet()
            var n = st
            val deadApps = n.nodes.filter { it.kind == Kind.APP && it.pkg !in installed }
            for (d in deadApps) n = n.remove(d.id)
            val deadWidgets = n.nodes.filter { it.kind == Kind.WIDGET && awm.getAppWidgetInfo(it.widgetId) == null }
            for (d in deadWidgets) {
                runCatching { host.deleteAppWidgetId(d.widgetId) }
                n = n.remove(d.id)
            }
            if (n !== st) commit(n)
            if ("defaults" !in st.s.tipsSeen && st.nodes.isEmpty()) placeDefaults(list)
        }
    }

    private fun placeDefaults(list: List<AppInfo>) {
        val pm = app.packageManager
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE),
        )
        val picked = LinkedHashSet<String>()
        for (i in intents) {
            val pkg = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            if (pkg != null && pkg != "android") picked.add(pkg)
        }
        var cur = st
        var x = 0
        for (pkg in picked) {
            val a = list.firstOrNull { it.pkg == pkg } ?: continue
            val (id, s1) = cur.newId()
            cur = s1.copy(nodes = s1.nodes + Node(id, 0L, Kind.APP, a.label, a.pkg, a.cls, page = 0, x = x, y = s1.s.rows - 1))
            x++
        }
        commit(cur.copy(s = cur.s.copy(tipsSeen = cur.s.tipsSeen + "defaults")))
    }

    fun onPackageRemoved(pkg: String) {
        Apps.dropIcon(pkg)
        refreshApps()
    }

    fun addApp(a: AppInfo, parent: Long) {
        val (id, s1) = st.newId()
        mutate { s1.placed(Node(id, parent, Kind.APP, a.label, a.pkg, a.cls)) }
    }

    fun launch(pkg: String, cls: String) {
        val go = { if (!Apps.launch(app, pkg, cls)) toast = "Не удалось открыть приложение" }
        if (pkg in st.s.lockedPkgs) requireAuth("PIN для открытия приложения", emptyList(), go) else go()
    }

    // ------------------------------------------------------------ замки

    fun requireAuth(title: String, unlockIds: List<Long>, then: () -> Unit) {
        if (!PinStore.isSet(app)) {
            pinSetup = PinSetup { requireAuth(title, unlockIds, then) }
            return
        }
        auth = Auth(title, unlockIds, then)
    }

    fun checkPin(pin: String): PinResult {
        val r = PinStore.verify(app, pin)
        if (r is PinResult.Ok) authSuccess()
        return r
    }

    fun authSuccess() {
        val a = auth ?: return
        auth = null
        a.unlockIds.forEach { LockSession.unlock(it) }
        a.then()
    }

    fun authRecovered() {
        val a = auth
        auth = null
        PinStore.clear(app)
        pinSetup = PinSetup {
            a?.unlockIds?.forEach { LockSession.unlock(it) }
            a?.then?.invoke()
        }
    }

    fun requestPinSetup(onDone: () -> Unit = {}) { pinSetup = PinSetup(onDone) }

    /** Меняет PIN: сначала запрашивает текущий. */
    fun changePin() {
        if (!PinStore.isSet(app)) requestPinSetup() else requireAuth("Введите текущий PIN", emptyList()) { requestPinSetup() }
    }

    /** Полностью выключает защиту: снимает все замки и удаляет PIN. */
    fun disablePin() {
        requireAuth("PIN, чтобы выключить защиту", emptyList()) {
            PinStore.clear(app)
            PinStore.setBio(app, false)
            LockSession.clear()
            commit(st.copy(nodes = st.nodes.map { it.copy(locked = false) }, s = st.s.copy(lockedPkgs = emptySet())))
            toast = "Защита выключена, все замки сняты"
        }
    }

    fun lockAll() {
        LockSession.clear()
        val keep = stack.takeWhile { st.byId(it)?.locked != true }
        if (keep.size != stack.size) { stack.clear(); stack.addAll(keep) }
    }

    /** Закрытая папка, в которой мы сейчас находимся, но сессия истекла. */
    fun enforceAutoLock() {
        val bad = stack.indexOfFirst { id -> st.byId(id)?.let { it.locked && !LockSession.isOpen(id, autoMin) } == true }
        if (bad >= 0) {
            val keep = stack.take(bad)
            stack.clear(); stack.addAll(keep)
        }
    }

    fun setContainerLock(id: Long, on: Boolean) {
        val apply = { commit(st.update(id) { it.copy(locked = on) }) }
        if (on) {
            if (!PinStore.isSet(app)) requestPinSetup { apply() } else apply()
        } else {
            requireAuth("PIN, чтобы снять защиту", listOf(id)) { apply() }
        }
    }

    fun toggleAppLock(pkg: String) {
        val locked = pkg in st.s.lockedPkgs
        val apply = {
            setSettings { it.copy(lockedPkgs = if (locked) it.lockedPkgs - pkg else it.lockedPkgs + pkg) }
        }
        if (locked) requireAuth("PIN, чтобы снять защиту", emptyList()) { apply() }
        else if (!PinStore.isSet(app)) requestPinSetup { apply() } else apply()
    }

    fun toggleHidden(pkg: String) =
        setSettings { it.copy(hiddenPkgs = if (pkg in it.hiddenPkgs) it.hiddenPkgs - pkg else it.hiddenPkgs + pkg) }

    // ------------------------------------------------------------ навигация

    fun open(id: Long) {
        val chain = st.lockChain(id).filter { !LockSession.isOpen(it.id, autoMin) }
        val go = {
            val path = st.ancestors(id).map { it.id } + id
            stack.clear(); stack.addAll(path)
        }
        if (chain.isEmpty()) go() else requireAuth("Введите PIN", chain.map { it.id }) { go() }
    }

    fun back(): Boolean {
        if (stack.isEmpty()) return false
        stack.removeAt(stack.size - 1)
        return true
    }

    fun goTo(depth: Int) {
        while (stack.size > depth) stack.removeAt(stack.size - 1)
    }

    // ------------------------------------------------------------ правки дерева

    fun createContainer(kind: Kind, name: String, parent: Long) {
        val (id, s1) = st.newId()
        val title = name.trim().ifEmpty { if (kind == Kind.FOLDER) "Папка" else "Рабочий стол" }
        mutate { s1.placed(Node(id, parent, kind, name = title)) }
    }

    fun rename(id: Long, name: String) {
        val t = name.trim()
        if (t.isNotEmpty()) commit(st.update(id) { it.copy(name = t) })
    }

    fun setShape(id: Long, shape: Int) = commit(st.update(id) { it.copy(shape = shape) })

    fun removeWithUndo(id: Long) {
        val n = st.byId(id) ?: return
        val doIt = {
            finalizeUndo()
            val widgets = (st.descendants(id) + n).filter { it.kind == Kind.WIDGET }.map { it.widgetId }
            val prev = st
            commit(st.remove(id).dropLastPageIfEmpty(n.parent))
            undo = Undo(if (n.name.isNotEmpty()) "«${n.name}» удалено" else "Удалено", prev, widgets)
            undoJob = viewModelScope.launch { delay(6000); finalizeUndo() }
        }
        if (n.isContainer && n.locked && !LockSession.isOpen(n.id, autoMin)) {
            requireAuth("PIN для удаления закрытой папки", listOf(n.id)) { doIt() }
        } else doIt()
    }

    fun undoNow() {
        val u = undo ?: return
        undoJob?.cancel()
        undo = null
        commit(u.prev)
    }

    private fun finalizeUndo() {
        undoJob?.cancel()
        undo?.widgetIds?.forEach { runCatching { host.deleteAppWidgetId(it) } }
        if (undo != null) viewModelScope.launch(Dispatchers.IO) { delay(500); gc() }
        undo = null
    }

    fun dropToCell(id: Long, page: Int, x: Int, y: Int) {
        val n = st.moveToCell(id, page, x, y)
        if (n == null) toast = "Здесь занято" else commit(n)
    }

    fun dropInto(id: Long, target: Long) {
        val src = st.byId(id) ?: return
        val old = src.parent
        val n = st.moveInto(id, target)
        if (n == null) {
            toast = if (src.kind == Kind.WIDGET) "Виджеты можно класть только на рабочие столы" else "Сюда нельзя"
        } else commit(n.dropLastPageIfEmpty(old))
    }

    fun dropUp(id: Long) {
        val n = st.byId(id) ?: return
        if (n.parent == 0L) return
        val up = st.byId(n.parent)?.parent ?: 0L
        dropInto(id, up)
    }

    fun dropMakeFolder(a: Long, b: Long) {
        val n = st.makeFolder(a, b)
        if (n == null) toast = "Не получилось" else commit(n)
    }

    fun dropReorder(id: Long, before: Long?) = commit(st.reorder(id, before))

    fun addPage(parent: Long) {
        val n = st.withExtraPage(parent)
        if (n == null) toast = "Достаточно страниц" else commit(n)
    }

    fun removeEmptyPage(parent: Long) {
        val n = st.dropLastPageIfEmpty(parent)
        if (n === st) toast = "Последняя страница не пуста" else commit(n)
    }

    // ------------------------------------------------------------ картинки

    fun setIcon(id: Long, bmp: Bitmap) {
        viewModelScope.launch(Dispatchers.IO) {
            val rel = Pics.save(app, bmp, "icons", id) ?: return@launch
            withContext(Dispatchers.Main) { commit(st.update(id) { it.copy(iconPath = rel) }) }
        }
    }

    fun resetIcon(id: Long) = commit(st.update(id) { it.copy(iconPath = null) })

    /** [id] == 0 — фон главного экрана. */
    fun setBackground(id: Long, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val bmp = Pics.decode(app, uri, 1600) ?: return@launch
            val rel = Pics.save(app, bmp, "bg", id) ?: return@launch
            withContext(Dispatchers.Main) {
                if (id == 0L) setSettings { it.copy(rootBg = rel) } else commit(st.update(id) { it.copy(bgPath = rel) })
            }
        }
    }

    fun resetBackground(id: Long) {
        if (id == 0L) setSettings { it.copy(rootBg = null) } else commit(st.update(id) { it.copy(bgPath = null) })
    }

    private fun gc() {
        val keep = HashSet<String>()
        fun scan(s: State) {
            s.nodes.forEach { n -> n.iconPath?.let(keep::add); n.bgPath?.let(keep::add) }
            s.s.rootBg?.let(keep::add)
        }
        scan(st)
        undo?.let { scan(it.prev) }
        Backups.list(app).forEach { f -> Backups.read(f)?.let(::scan) }
        val now = System.currentTimeMillis()
        for (folder in listOf("icons", "bg")) {
            File(app.filesDir, folder).listFiles()?.forEach { f ->
                if ("$folder/${f.name}" !in keep && now - f.lastModified() > 120_000L) f.delete()
            }
        }
    }

    // ------------------------------------------------------------ виджеты

    fun spanFor(info: AppWidgetProviderInfo): Pair<Int, Int> {
        var w = ceil(info.minWidth / cell.width.coerceAtLeast(1).toFloat()).toInt()
        var h = ceil(info.minHeight / cell.height.coerceAtLeast(1).toFloat()).toInt()
        if (Build.VERSION.SDK_INT >= 31 && info.targetCellWidth > 0 && info.targetCellHeight > 0) {
            w = info.targetCellWidth; h = info.targetCellHeight
        }
        return w.coerceIn(1, st.s.cols) to h.coerceIn(1, st.s.rows)
    }

    /** Возвращает true, если виджет уже привязан без вопросов к пользователю. */
    fun beginWidget(info: AppWidgetProviderInfo, parent: Long): Boolean {
        val id = host.allocateAppWidgetId()
        pending = PendingWidget(id, info, parent)
        return awm.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)
    }

    fun finishWidget() {
        val p = pending ?: return
        pending = null
        val (w, h) = spanFor(p.info)
        val (nid, s1) = st.newId()
        val label = runCatching { p.info.loadLabel(app.packageManager) }.getOrDefault("Виджет")
        val n = s1.placed(Node(nid, p.parent, Kind.WIDGET, name = label, widgetId = p.id, w = w, h = h))
        if (n == null) {
            runCatching { host.deleteAppWidgetId(p.id) }
            toast = "Не хватает места"
        } else commit(n)
    }

    fun cancelWidget() {
        pending?.let { runCatching { host.deleteAppWidgetId(it.id) } }
        pending = null
    }

    fun resizeWidget(id: Long, dw: Int, dh: Int) {
        val n = st.byId(id) ?: return
        val w = (n.w + dw).coerceIn(1, st.s.cols)
        val h = (n.h + dh).coerceIn(1, st.s.rows)
        if (w == n.w && h == n.h) return
        if (!st.isFree(n.parent, n.page, n.x, n.y, w, h, ignore = id)) {
            toast = "Не хватает места для такого размера"
            return
        }
        commit(st.update(id) { it.copy(w = w, h = h) })
    }

    // ------------------------------------------------------------ поиск

    fun visibleApps(): List<AppInfo> {
        val hidden = st.protectedPkgs()
        return apps.filter { it.pkg !in hidden }
    }

    /** Поиск не заглядывает в закрытые папки и не показывает защищённые приложения. */
    fun search(query: String): List<Hit> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val where = HashMap<String, String>()
        for (n in st.nodes) {
            if (n.kind != Kind.APP || st.hasLockedAncestor(n.id)) continue
            if (n.pkg !in where) {
                val names = st.ancestors(n.id).map { it.name }
                where[n.pkg] = if (names.isEmpty()) "Главный экран" else names.joinToString(" › ")
            }
        }
        val out = ArrayList<Hit>()
        for (a in visibleApps()) if (a.label.lowercase().contains(q)) {
            out.add(Hit(a.label, a.pkg, a.cls, null, where[a.pkg] ?: "Все приложения"))
        }
        for (n in st.nodes) if (n.isContainer && !n.locked && !st.hasLockedAncestor(n.id) && n.name.lowercase().contains(q)) {
            val names = st.ancestors(n.id).map { it.name }
            out.add(Hit(n.name, null, null, n.id, if (names.isEmpty()) "Главный экран" else names.joinToString(" › ")))
        }
        return out.sortedBy { if (it.label.lowercase().startsWith(q)) 0 else 1 }
    }

    // ------------------------------------------------------------ копии

    fun backupNow() {
        viewModelScope.launch(Dispatchers.IO) { Backups.force(app, st) }
        toast = "Копия сохранена"
    }

    fun restore(f: File) {
        val s = Backups.read(f) ?: run { toast = "Файл копии повреждён"; return }
        viewModelScope.launch(Dispatchers.IO) { Backups.force(app, st) }
        stack.clear()
        commit(s)
        toast = "Раскладка восстановлена"
    }

    fun exportTo(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = runCatching { app.contentResolver.openOutputStream(uri)?.use { Archive.export(app, st, it) } }.isSuccess
            withContext(Dispatchers.Main) { toast = if (ok) "Раскладка сохранена в файл" else "Не удалось сохранить файл" }
        }
    }

    fun importFrom(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            Backups.force(app, st)
            val ns = runCatching { app.contentResolver.openInputStream(uri)?.use { Archive.import(app, it) } }.getOrNull()
            withContext(Dispatchers.Main) {
                if (ns == null) toast = "Файл не похож на раскладку Dome"
                else {
                    st.nodes.filter { it.kind == Kind.WIDGET }.forEach { runCatching { host.deleteAppWidgetId(it.widgetId) } }
                    stack.clear()
                    commit(ns)
                    toast = "Раскладка загружена. Виджеты нужно добавить заново, замки сброшены"
                }
            }
        }
    }

    fun resetLayout() {
        viewModelScope.launch(Dispatchers.IO) { Backups.force(app, st) }
        st.nodes.filter { it.kind == Kind.WIDGET }.forEach { runCatching { host.deleteAppWidgetId(it.widgetId) } }
        stack.clear()
        commit(State(s = st.s.copy(lockedPkgs = emptySet(), hiddenPkgs = emptySet(), rootBg = null, rootPages = 2), nextId = st.nextId))
        toast = "Раскладка сброшена. Её можно вернуть из копий"
    }
}
