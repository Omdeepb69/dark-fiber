package dev.darkfiber.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.*
import dev.darkfiber.core.*
import java.io.File

sealed interface Route { val key: String
    /** The handbook, which is the first page. */
    data object Book : Route { override val key = "book" }; data object Canvas : Route { override val key = "canvas" }; data class Node(val type: String) : Route { override val key = "node:$type" }; data class Joined(val from: String, val to: String) : Route { override val key = "joined:$from>$to" }
    data object Now : Route { override val key = "now" }; data object Map : Route { override val key = "map" }; data object Lab : Route { override val key = "lab" }; data object Papers : Route { override val key = "papers" }; data object Defend : Route { override val key = "defend" }
    data class Read(val id: String) : Route { override val key = "read:$id" }; data class Mission(val id: String) : Route { override val key = "mission:$id" }; data class Task(val id: String) : Route { override val key = "task:$id" }; data class Sim(val id: String) : Route { override val key = "sim:$id" }
    data class Index(val what: String) : Route { override val key = "index:$what" }; data object Bench : Route { override val key = "bench" }; data object Review : Route { override val key = "review" }; data object You : Route { override val key = "you" }; data object Welcome : Route { override val key = "welcome" }; data object Place : Route { override val key = "place" }; data object Search : Route { override val key = "search" }; data object Pad : Route { override val key = "pad" }; data class Estimate(val id: String) : Route { override val key = "est:$id" }
    companion object { val tabs = listOf(Book to "Handbook", Canvas to "Canvas", Now to "Today", Map to "Theory", Lab to "Lab")
        fun of(k: String): Route? { val a = k.substringAfter(':', ""); return when (k.substringBefore(':')) { "book" -> Book; "canvas" -> Canvas; "node" -> Node(a); "joined" -> Joined(a.substringBefore('>'), a.substringAfter('>')); "now" -> Now; "map" -> Map; "lab" -> Lab; "papers" -> Papers; "defend" -> Defend; "read" -> Read(a); "mission" -> Mission(a); "task" -> Task(a); "sim" -> Sim(a); "index" -> Index(a); "bench" -> Bench; "review" -> Review; "you" -> You; "welcome" -> Welcome; "place" -> Place; "search" -> Search; "pad" -> Pad; "est" -> Estimate(a); else -> null } } } }

class Nav { val stack = mutableStateListOf<Route>(Route.Book); var forward by mutableStateOf(true); private set
    val top get() = stack.last(); val tab get() = Route.tabs.map { it.first }.lastOrNull { it in stack } ?: Route.Book
    fun go(r: Route) { if (top == r) return; forward = true; stack += r }
    fun swap(r: Route) { forward = true; stack[stack.size - 1] = r }
    fun tab(r: Route) { forward = true; stack.clear(); if (r != Route.Book) stack += Route.Book; stack += r }
    fun back(): Boolean { if (stack.size <= 1) return false; forward = false; stack.removeAt(stack.size - 1); return true }
    fun home() { forward = false; stack.clear(); stack += Route.Book }
    fun save() = stack.map { it.key }
    fun restore(l: List<String>) { val r = l.mapNotNull { Route.of(it) }; if (r.isNotEmpty()) { stack.clear(); stack += r } } }

/** Files that belong to the learner: one append-only log, and the text they write. */
class Store(private val dir: File) { private val log = File(dir, "log.tsv")
    fun lines(): List<String> = if (log.exists()) log.readLines() else emptyList()
    private val exec = java.util.concurrent.Executors.newSingleThreadExecutor()
    fun append(s: String) { exec.execute { log.appendText(s + "\n") } }
    private fun f(k: String) = File(dir, "text").apply { mkdirs() }.resolve(k.replace(Regex("[^A-Za-z0-9._-]"), "_"))
    fun text(k: String): String? = f(k).takeIf { it.exists() }?.readText()
    fun text(k: String, v: String?) { exec.execute { if (v == null) f(k).delete() else { val t = File(dir, "text/.tmp"); t.writeText(v); t.renameTo(f(k)) } } }
    fun export() = log.takeIf { it.exists() }?.readText().orEmpty()
    /** Returns how many entries were new. Two logs merge without conflict, because entries are only ever added. */
    fun merge(t: String): Int { val old = lines().toHashSet(); val add = t.lines().filter { Regex("""^\d{12,}\t\w+\t.*\t.*""").matches(it) && it !in old }; if (add.isNotEmpty()) { val all = (old + add).sortedBy { it.substringBefore('\t').toLong() }; val n = File(dir, "log.new"); n.writeText(all.joinToString("\n", postfix = "\n")); n.renameTo(log) }; return add.size }
    fun wipe() { log.delete(); File(dir, "text").deleteRecursively() } }

class AppState(val lib: Library, val cat: Catalog, val store: Store, private val clock: () -> Long = System::currentTimeMillis, val motionOff: Boolean = false) {
    val joins by lazy { Joins(lib.links, cat) }
    val nav = Nav(); var tick by mutableIntStateOf(0); private set
    private var learner by mutableStateOf(fresh())
    /** Whoever reads this while drawing is drawn again when something is learned. */
    val me: Learner get() { tick; return learner }
    /** Every text in lower case, for searching inside it. Built when search is first used. */
    val bodies by lazy { lib.docs.associate { d -> d.id to (d.blocks.flatMap { it.texts() } + d.cards.map { it.q }).joinToString(" ").lowercase() } }
    private fun fresh() = Learner(lib, store::append, clock).also { it.load(store.lines().asSequence()) }
    fun reload() { learner = fresh(); tick++ }
    fun log(kind: String, id: String, value: String = "", extra: String = "") { me.log(kind, id, value, extra); tick++ }
    val theme get() = tick.let { me.settings["theme"] ?: "system" }
    var sheet by mutableStateOf<Peek?>(null)
    /** The design open on the free bench, so that leaving the screen does not lose it. */
    var design by mutableStateOf<Design?>(null)
    fun open(d: Doc) = nav.go(if (d.kind == "node") Route.Node(d.id.drop(2)) else Route.Read(d.id))
    fun step(s: Learner.Step) = nav.go(when (s.kind) { "review" -> Route.Review; "mission" -> Route.Mission(s.id); "task" -> Route.Task(s.id); else -> Route.Read(s.id) })
}
sealed interface Peek { data class OfConcept(val id: String) : Peek; data class OfSource(val key: String) : Peek }

fun open(c: Context): AppState { fun asset(n: String) = try { c.assets.open("content/$n").bufferedReader().use { it.readText() } } catch (_: java.io.FileNotFoundException) { null }
    val off = Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    return AppState(Library(::asset), Catalog(asset("covise.tsv")!!), Store(c.filesDir), motionOff = off).also { if (it.me.settings["welcomed"] == null) it.nav.swap(Route.Welcome) } }

fun share(c: Context, text: String, name: String) { val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text).putExtra(android.content.Intent.EXTRA_SUBJECT, name); c.startActivity(android.content.Intent.createChooser(i, name).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
fun browse(c: Context, url: String) { try { c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: android.content.ActivityNotFoundException) { copy(c, url); android.widget.Toast.makeText(c, "No browser here. The link is copied.", android.widget.Toast.LENGTH_SHORT).show() } }
fun copy(c: Context, t: String) { (c.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("Dark Fiber", t)) }
fun paste(c: Context): String? = (c.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(c)?.toString()
