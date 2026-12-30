package dev.darkfiber.core

import java.math.BigInteger

class Tup(val v: List<Any?>) { override fun equals(other: Any?) = other is Tup && other.v == v; override fun hashCode() = v.hashCode() }
class PyList(val v: ArrayList<Any?> = ArrayList()) { override fun equals(other: Any?) = other is PyList && other.v == v; override fun hashCode() = throw PyErr("TypeError", "unhashable type: 'list'") }
open class PyDict(val v: LinkedHashMap<Any?, Any?> = LinkedHashMap()) { override fun equals(other: Any?) = other is PyDict && other.v == v; override fun hashCode() = throw PyErr("TypeError", "unhashable type: 'dict'") }
class DefDict(val make: Any?) : PyDict()
class Counter : PyDict()
class PySet(val v: LinkedHashSet<Any?> = LinkedHashSet(), val frozen: Boolean = false) { override fun equals(other: Any?) = other is PySet && other.v == v; override fun hashCode() = if (frozen) v.hashCode() else throw PyErr("TypeError", "unhashable type: 'set'") }
class Deque(val v: ArrayDeque<Any?>, val max: Int?) { override fun equals(other: Any?) = other is Deque && other.v == v; override fun hashCode() = 0 }
class Rng(val a: Long, val b: Long, val s: Long) : Iterable<Any?> { val size get() = (if (s > 0) (b - a + s - 1) / s else (a - b - s - 1) / -s).coerceAtLeast(0); override fun iterator() = object : Iterator<Any?> { var i = a; override fun hasNext() = if (s > 0) i < b else i > b; override fun next(): Any? = i.also { i += s } } }
class Iter(val it: Iterator<Any?>)
class Fn(val name: String, val p: Params, val defaults: List<Any?>, val body: List<St>?, val expr: Ex?, val env: Env, val locals: Set<String>, val gen: Boolean, val kind: Char = 'f')
class Native(val name: String, val f: (List<Any?>, Map<String, Any?>) -> Any?)
class Bound(val self: Any?, val f: Any?)
class Module(val name: String, val m: Map<String, Any?>)
class Cls(val name: String, val bases: List<Cls>, val m: HashMap<String, Any?>) { val mro: List<Cls> by lazy { listOf(this) + bases.flatMap { it.mro }.distinct() }; fun find(n: String): Any? { for (c in mro) if (c.m.containsKey(n)) return c.m[n]; return Py.Missing }; fun isA(o: Cls) = mro.any { it === o } }
class Obj(val cls: Cls, private val py: Py) { val f = LinkedHashMap<String, Any?>()
    override fun equals(other: Any?): Boolean { if (this === other) return true; val e = cls.find("__eq__"); return e !== Py.Missing && py.truth(py.call(Bound(this, e), listOf(other))) }
    override fun hashCode(): Int { val h = cls.find("__hash__"); return if (h !== Py.Missing) (py.call(Bound(this, h), emptyList()) as Long).hashCode() else System.identityHashCode(this) } }
class Super(val self: Obj, val after: Cls)
class Env(val parent: Env?, val locals: Set<String>?) { val v = HashMap<String, Any?>(); var out: HashMap<String, Env>? = null; var cls: Cls? = null; var self: Any? = null; var yields: ArrayList<Any?>? = null }

/** A Python exception on its way up. The class is resolved by name for errors the interpreter raises itself. */
class PyErr(val type: String, val msg: String, val obj: Obj? = null) : RuntimeException(msg, null, false, false) { var line = 0; val trace = ArrayList<Pair<String, Int>>() }
class OutOfSteps(val why: String) : RuntimeException(why, null, false, false)
private class ReturnX(val v: Any?) : RuntimeException(null, null, false, false)
private class BreakX : RuntimeException(null, null, false, false)
private class ContinueX : RuntimeException(null, null, false, false)

data class Check(val name: String, val ok: Boolean, val got: String, val want: String)
data class RunResult(val out: String, val error: String?, val line: Int, val checks: List<Check>, val steps: Long) { val passed get() = error == null && checks.isNotEmpty() && checks.all { it.ok } }

class Py(private val maxSteps: Long = 6_000_000, private val maxOut: Int = 20_000) {
    object Missing
    private val out = StringBuilder(); private var steps = 0L; private var depth = 0; private var now = 0
    val checks = ArrayList<Check>(); private var rnd = java.util.Random(0)
    private val builtins = HashMap<String, Any?>(); private val excs = HashMap<String, Cls>()
    val globals = Env(null, null)
    private val brk = BreakX(); private val cont = ContinueX()

    companion object {
        /** Runs on its own thread with a deep stack; call from a background dispatcher. */
        fun run(code: String, tests: String = "", maxSteps: Long = 6_000_000): RunResult {
            var r: RunResult? = null
            val t = Thread(null, { r = Py(maxSteps).exec(code, tests) }, "python", 256L shl 20); t.start(); t.join(); return r!!
        }
        fun eval(expr: String, vars: Map<String, Double>): Double { val py = Py(); py.globals.v["math"] = py.modules("math"); vars.forEach { (k, v) -> py.globals.v[k] = v }; return py.num(py.ev(PyParser(expr).single(), py.globals)) }
    }

    fun exec(code: String, tests: String): RunResult {
        var where = 0; var stage = ""
        fun fail(m: String, l: Int) = RunResult(out.toString(), (if (stage.isNotEmpty()) "$stage: " else "") + m, if (stage.isEmpty()) l else 0, checks, steps)
        return try {
            block(PyParser(code).file(), globals)
            if (tests.isNotBlank()) { stage = "While testing"; block(PyParser(tests).file(), globals) }
            RunResult(out.toString(), null, 0, checks, steps)
        } catch (e: PySyntax) { fail("SyntaxError: ${e.message}", e.line) }
        catch (e: PyErr) { where = e.line; fail(describe(e) + e.trace.reversed().filter { it.first != "check" }.take(4).joinToString("") { "\n  in ${it.first}" }, where) }
        catch (e: OutOfSteps) { fail(e.why, now) }
        catch (e: StackOverflowError) { fail("RecursionError: the calls went too deep", now) }
        catch (e: ReturnX) { fail("SyntaxError: 'return' outside function", now) }
        catch (e: BreakX) { fail("SyntaxError: 'break' outside loop", now) } catch (e: ContinueX) { fail("SyntaxError: 'continue' outside loop", now) }
        catch (e: OutOfMemoryError) { fail("MemoryError: the program used too much memory", now) }
        catch (e: ClassCastException) { fail("TypeError: a value has the wrong type for this operation", now) }
    }
    private fun describe(e: PyErr): String { val n = e.obj?.cls?.name ?: e.type; val m = if (e.obj != null) excText(e.obj) else e.msg; return if (m.isEmpty()) n else "$n: $m" }
    private fun excText(o: Obj): String { val a = (o.f["args"] as? Tup)?.v.orEmpty(); return if (a.size == 1) (if (o.cls.isA(excs["KeyError"]!!)) repr(a[0]) else str(a[0])) else if (a.isEmpty()) "" else repr(Tup(a)) }
    private fun err(t: String, m: String): Nothing = throw PyErr(t, m)
    private fun step(n: Long = 1) { steps += n; if (steps > maxSteps) throw OutOfSteps("Stopped after ${maxSteps / 1_000_000} million steps. Is there a loop that never ends?") }

    // ---------- statements
    private fun block(b: List<St>, e: Env) { for (s in b) st(s, e) }
    private fun st(s: St, e: Env) {
        step(); now = s.line
        try { when (s) {
            is ExprSt -> ev(s.e, e)
            is Assign -> { val v = ev(s.v, e); for (t in s.targets) set(t, v, e) }
            is Aug -> when (val t = s.t) {
                is Nm -> set(t, aug(s.op, name(t.id, e), ev(s.v, e)), e)
                is Attr -> { val o = ev(t.o, e); setAttr(o, t.n, aug(s.op, attr(o, t.n), ev(s.v, e))) }
                is Sub -> { val o = ev(t.o, e); val i = ev(t.i, e); setItem(o, i, aug(s.op, item(o, i), ev(s.v, e))) }
                else -> err("SyntaxError", "illegal target for augmented assignment") }
            is IfSt -> if (truth(ev(s.c, e))) block(s.a, e) else block(s.b, e)
            is WhileSt -> { var broke = false; while (truth(ev(s.c, e))) { try { block(s.b, e) } catch (x: BreakX) { broke = true; break } catch (x: ContinueX) {}; step() }; if (!broke) block(s.els, e) }
            is ForSt -> { var broke = false; for (x in iter(ev(s.it, e))) { step(); set(s.t, x, e); try { block(s.b, e) } catch (x: BreakX) { broke = true; break } catch (x: ContinueX) {} }; if (!broke) block(s.els, e) }
            is Def -> { var f: Any? = Fn(s.name, s.p, s.p.defaults.map { if (it == null) Missing else ev(it, e) }, s.b, null, if (e.cls != null && e.locals == null && e.parent != null) e.parent else e, s.locals, s.gen).let { fn -> fn }
                for (d in s.decos.reversed()) f = if (d is Nm && d.id in setOf("staticmethod", "classmethod", "property")) (f as Fn).let { Fn(it.name, it.p, it.defaults, it.body, it.expr, it.env, it.locals, it.gen, d.id[0]) } else call(ev(d, e), listOf(f))
                put(s.name, f, e) }
            is ClassSt -> { val c = Cls(s.name, s.bases.map { ev(it, e) as? Cls ?: err("TypeError", "bases must be classes") }, HashMap()); val ce = Env(e, null).also { it.cls = c }; block(s.b, ce); c.m.putAll(ce.v); c.m.values.forEach { if (it is Fn) owner[it] = c }
                var r: Any? = c; for (d in s.decos.reversed()) r = if (d is Nm && d.id == "dataclass" || d is CallEx && (d.f as? Nm)?.id == "dataclass") dataclass(c, s.b, e) else call(ev(d, e), listOf(r)); put(s.name, r, e) }
            is Ret -> throw ReturnX(s.e?.let { ev(it, e) })
            is Raise -> { if (s.e == null) throw (caught ?: PyErr("RuntimeError", "No active exception to re-raise")); val v = ev(s.e, e); val o = if (v is Cls) call(v, emptyList()) as Obj else v as? Obj ?: err("TypeError", "exceptions must derive from BaseException"); throw PyErr(o.cls.name, "", o) }
            is TrySt -> tryIt(s, e)
            is Scoped -> { val m = e.out ?: HashMap<String, Env>().also { e.out = it }; for (n in s.names) if (s.global) m[n] = globals else { var p = e.parent; while (p != null && !p.v.containsKey(n)) p = p.parent; m[n] = p ?: err("SyntaxError", "no binding for nonlocal '$n' found") } }
            is Assert -> if (!truth(ev(s.c, e))) err("AssertionError", s.m?.let { str(ev(it, e)) }.orEmpty())
            is DelSt -> for (t in s.t) when (t) { is Nm -> e.v.remove(t.id); is Sub -> { val o = ev(t.o, e); val i = ev(t.i, e); when (o) { is PyDict -> if (!o.v.containsKey(i)) throw keyErr(i) else o.v.remove(i); is PyList -> if (i is Slice) { val r = slice(i, o.v.size).toSet(); val keep = o.v.filterIndexed { k, _ -> k !in r }; o.v.clear(); o.v.addAll(keep) } else o.v.removeAt(idx(i, o.v.size, "list")); else -> err("TypeError", "object doesn't support item deletion") } }; is Attr -> (ev(t.o, e) as Obj).f.remove(t.n); else -> {} }
            is Import -> { val m = modules(s.mod) ?: err("ModuleNotFoundError", "No module named '${s.mod}' (on-device Python has math, random, heapq, bisect, collections, itertools, functools)"); if (s.names == null) put(s.alias, m, e) else for ((a, b) in s.names) put(b, m.m[a] ?: if (m.m.containsKey(a)) null else err("ImportError", "cannot import name '$a' from '${s.mod}'"), e) }
            is Flow -> when (s.k) { 'b' -> throw brk; 'c' -> throw cont; else -> {} }
        } } catch (x: PyErr) { if (x.line == 0) x.line = s.line; throw x }
        catch (x: ArithmeticException) { throw PyErr("ZeroDivisionError", "division by zero").also { it.line = s.line } }
    }
    private val owner = java.util.IdentityHashMap<Any, Cls>()
    private var caught: PyErr? = null
    private fun tryIt(s: TrySt, e: Env) {
        try {
            try { block(s.b, e) } catch (x0: RuntimeException) {
                val x = when (x0) { is PyErr -> x0; is ArithmeticException -> PyErr("ZeroDivisionError", "division by zero"); else -> throw x0 }
                val o = x.obj ?: (call(excs[x.type] ?: excs["Exception"]!!, listOf(x.msg)) as Obj)
                val h = s.h.firstOrNull { h -> h.type == null || (when (val t = ev(h.type, e)) { is Cls -> listOf(t); is Tup -> t.v.map { it as Cls }; else -> emptyList() }).any { o.cls.isA(it) } } ?: throw x
                h.name?.let { put(it, o, e) }; val old = caught; caught = PyErr(o.cls.name, x.msg, o); try { block(h.b, e) } finally { caught = old }; return
            }
            block(s.els, e)
        } finally { block(s.fin, e) }
    }
    private fun dataclass(c: Cls, body: List<St>, e: Env): Cls { // fields come from annotated assignments, which the parser keeps as plain assigns
        err("NotImplementedError", "dataclass is not supported by the on-device Python") }
    private fun put(n: String, v: Any?, e: Env) { (e.out?.get(n) ?: e).v[n] = v }
    private fun set(t: Ex, v: Any?, e: Env) { when (t) {
        is Nm -> put(t.id, v, e); is Attr -> setAttr(ev(t.o, e), t.n, v); is Sub -> setItem(ev(t.o, e), ev(t.i, e), v)
        is TupEx, is ListEx -> { val ts = if (t is TupEx) t.v else (t as ListEx).v; val xs = iter(v).toList(); val st = ts.indexOfFirst { it is Star }
            if (st < 0) { if (xs.size < ts.size) err("ValueError", "not enough values to unpack (expected ${ts.size}, got ${xs.size})"); if (xs.size > ts.size) err("ValueError", "too many values to unpack (expected ${ts.size})"); ts.forEachIndexed { i, x -> set(x, xs[i], e) } }
            else { val tail = ts.size - st - 1; if (xs.size < ts.size - 1) err("ValueError", "not enough values to unpack"); for (i in 0 until st) set(ts[i], xs[i], e); set((ts[st] as Star).e, PyList(ArrayList(xs.subList(st, xs.size - tail))), e); for (i in 0 until tail) set(ts[st + 1 + i], xs[xs.size - tail + i], e) } }
        else -> err("SyntaxError", "cannot assign here") } }
    private fun setAttr(o: Any?, n: String, v: Any?) { when (o) { is Obj -> o.f[n] = v; is Cls -> o.m[n] = v; else -> err("AttributeError", "'${type(o)}' object has no attribute '$n'") } }
    private fun setItem(o: Any?, i: Any?, v: Any?) { when (o) { is PyList -> if (i is Slice) { val r = slice(i, o.v.size); if (i.c != null && i.c != 1L) err("ValueError", "extended slice assignment is not supported"); val a = lo(i.a, o.v.size, 0); repeat(r.size) { o.v.removeAt(a) }; o.v.addAll(a.coerceAtMost(o.v.size), iter(v).toList()) } else o.v[idx(i, o.v.size, "list assignment")] = v; is PyDict -> o.v[i] = v; is Deque -> o.v[idx(i, o.v.size, "deque")] = v
        is Obj -> { val m = o.cls.find("__setitem__"); if (m === Missing) err("TypeError", "'${o.cls.name}' object does not support item assignment"); call(Bound(o, m), listOf(i, v)) }; else -> err("TypeError", "'${type(o)}' object does not support item assignment") } }

    // ---------- expressions
    private fun name(n: String, e: Env): Any? { var c: Env? = e; e.out?.get(n)?.let { return it.v[n] }
        while (c != null) { if (c.v.containsKey(n)) return c.v[n]; if (c === e && c.locals != null && n in c.locals!!) err("UnboundLocalError", "cannot access local variable '$n' where it is not associated with a value"); c = c.parent }
        if (builtins.containsKey(n)) return builtins[n]; excs[n]?.let { return it }; err("NameError", "name '$n' is not defined") }
    fun ev(x: Ex, e: Env): Any? { step(); return when (x) {
        is Lit -> x.v; is Nm -> name(x.id, e)
        is FStr -> { val sb = StringBuilder(); for (p in x.parts) if (p is FPart) { val v = ev(p.e, e); val s = p.spec?.let { ev(it, e) as String }.orEmpty(); sb.append(if (p.conv == "r") repr(v) else fmt(v, s)) } else sb.append(p); sb.toString() }
        is Bin -> bin(x.op, ev(x.a, e), ev(x.b, e))
        is Un -> { val v = ev(x.a, e); when (x.op) { "not" -> !truth(v); "-" -> when (v) { is Long -> if (v == Long.MIN_VALUE) norm(BigInteger.valueOf(v).negate()) else -v; is Double -> -v; is BigInteger -> norm(v.negate()); is Boolean -> if (v) -1L else 0L; else -> err("TypeError", "bad operand type for unary -: '${type(v)}'") }; else -> norm(big(v).not()) } }
        is BoolOp -> { val a = ev(x.a, e); if (x.and) { if (truth(a)) ev(x.b, e) else a } else if (truth(a)) a else ev(x.b, e) }
        is Cmp -> { var a = ev(x.first, e); for ((o, r) in x.rest) { val b = ev(r, e); if (!cmpOp(o, a, b)) return false; a = b }; true }
        is IfEx -> if (truth(ev(x.c, e))) ev(x.a, e) else ev(x.b, e)
        is CallEx -> callEx(x, e)
        is Attr -> attr(ev(x.o, e), x.n)
        is Sub -> item(ev(x.o, e), ev(x.i, e))
        is SliceEx -> Slice(x.a?.let { ev(it, e) }, x.b?.let { ev(it, e) }, x.c?.let { ev(it, e) })
        is ListEx -> PyList(spread(x.v, e)); is TupEx -> Tup(spread(x.v, e)); is SetEx -> PySet(LinkedHashSet(spread(x.v, e)))
        is DictEx -> PyDict().also { d -> for ((k, v) in x.v) if (k == null) d.v.putAll((ev(v, e) as PyDict).v) else d.v[ev(k, e)] = ev(v, e) }
        is Lam -> Fn("<lambda>", x.p, x.p.defaults.map { if (it == null) Missing else ev(it, e) }, null, x.b, e, (x.p.names + listOfNotNull(x.p.star, x.p.kwstar)).toSet(), false)
        is Walrus -> ev(x.e, e).also { put(x.n, it, e) }
        is Yield -> { val v = x.e?.let { ev(it, e) }; (e.yields ?: err("SyntaxError", "'yield' outside function")).add(v); null }
        is Comp -> comp(x, e)
        is Star -> err("SyntaxError", "can't use starred expression here")
    } }
    private fun spread(v: List<Ex>, e: Env): ArrayList<Any?> { val o = ArrayList<Any?>(v.size); for (x in v) if (x is Star) iter(ev(x.e, e)).forEach { o.add(it) } else o.add(ev(x, e)); return o }
    private fun comp(x: Comp, e: Env): Any? { val ce = Env(e, null); val l = ArrayList<Any?>(); val s = LinkedHashSet<Any?>(); val d = LinkedHashMap<Any?, Any?>()
        fun go(i: Int) { if (i == x.fors.size) { when (x.kind) { 's' -> s.add(ev(x.key, ce)); 'd' -> d[ev(x.key, ce)] = ev(x.v!!, ce); else -> l.add(ev(x.key, ce)) }; return }
            val f = x.fors[i]; for (v in iter(ev(f.iter, ce))) { step(); set(f.target, v, ce); if (f.conds.all { truth(ev(it, ce)) }) go(i + 1) } }
        go(0); return when (x.kind) { 's' -> PySet(s); 'd' -> PyDict(d); 'g' -> Iter(l.iterator()); else -> PyList(l) } }
    private fun callEx(x: CallEx, e: Env): Any? {
        if (x.f is Nm && x.f.id == "super" && x.args.isEmpty()) { var c: Env? = e; while (c != null && c.self == null) c = c.parent; if (c == null) err("RuntimeError", "super(): no arguments"); return Super(c.self as Obj, c.cls!!) }
        val f = ev(x.f, e); val a = spread(x.args, e); val kw = if (x.kw.isEmpty()) emptyMap() else LinkedHashMap<String, Any?>().also { m -> for ((k, v) in x.kw) if (k == null) (ev(v, e) as PyDict).v.forEach { (a, b) -> m[a as String] = b } else m[k] = ev(v, e) }
        return try { call(f, a, kw) } catch (z: PyErr) { if (z.line == 0) z.line = x.line; throw z } }

    fun call(f: Any?, a: List<Any?>, kw: Map<String, Any?> = emptyMap()): Any? { step(); return when (f) {
        is Fn -> invoke(f, a, kw, null)
        is Bound -> if (f.f is Fn) invoke(f.f, listOf(f.self) + a, kw, f.self) else call(f.f, listOf(f.self) + a, kw)
        is Native -> f.f(a, kw)
        is Cls -> { val o = Obj(f, this); if (f.isA(excs["BaseException"]!!)) o.f["args"] = Tup(a); val i = f.find("__init__"); if (i !== Missing) call(Bound(o, i), a, kw) else if ((a.isNotEmpty() || kw.isNotEmpty()) && !f.isA(excs["BaseException"]!!)) err("TypeError", "${f.name}() takes no arguments"); o }
        is Obj -> { val m = f.cls.find("__call__"); if (m === Missing) err("TypeError", "'${f.cls.name}' object is not callable"); call(Bound(f, m), a, kw) }
        else -> err("TypeError", "'${type(f)}' object is not callable") } }
    private fun invoke(f: Fn, a: List<Any?>, kw: Map<String, Any?>, self: Any?): Any? {
        val e = Env(f.env, f.locals); val p = f.p; val n = p.names.size
        if (self != null) { e.self = self; e.cls = owner[f] }
        val pos = minOf(a.size, p.kwOnly); for (i in 0 until pos) e.v[p.names[i]] = a[i]
        if (p.star != null) e.v[p.star] = Tup(a.drop(pos).toList()) else if (a.size > p.kwOnly) err("TypeError", "${f.name}() takes ${p.kwOnly} positional argument${if (p.kwOnly == 1) "" else "s"} but ${a.size} ${if (a.size == 1) "was" else "were"} given")
        val extra = LinkedHashMap<Any?, Any?>()
        for ((k, v) in kw) { if (k in p.names) { if (e.v.containsKey(k)) err("TypeError", "${f.name}() got multiple values for argument '$k'"); e.v[k] = v } else if (p.kwstar != null) extra[k] = v else err("TypeError", "${f.name}() got an unexpected keyword argument '$k'") }
        if (p.kwstar != null) e.v[p.kwstar] = PyDict(extra)
        for (i in 0 until n) if (!e.v.containsKey(p.names[i])) { val d = f.defaults[i]; if (d === Missing) err("TypeError", "${f.name}() missing required argument: '${p.names[i]}'"); e.v[p.names[i]] = d }
        if (++depth > 900) { depth = 0; err("RecursionError", "maximum recursion depth exceeded in ${f.name}") }
        val at = now
        try { if (f.expr != null) return ev(f.expr, e); if (f.gen) { e.yields = ArrayList(); try { block(f.body!!, e) } catch (r: ReturnX) {}; return Iter(e.yields!!.iterator()) }
            try { block(f.body!!, e) } catch (r: ReturnX) { return r.v }; return null } catch (x: PyErr) { if (x.trace.size < 8) x.trace.add(f.name to at); throw x } finally { depth-- }
    }

    // ---------- operators
    fun num(v: Any?): Double = when (v) { is Double -> v; is Long -> v.toDouble(); is BigInteger -> v.toDouble(); is Boolean -> if (v) 1.0 else 0.0; else -> err("TypeError", "a number is required, not '${type(v)}'") }
    private fun big(v: Any?): BigInteger = when (v) { is Long -> BigInteger.valueOf(v); is BigInteger -> v; is Boolean -> if (v) BigInteger.ONE else BigInteger.ZERO; else -> err("TypeError", "'${type(v)}' object cannot be interpreted as an integer") }
    fun int(v: Any?): Int = big(v).toInt()
    private fun isInt(v: Any?) = v is Long || v is BigInteger || v is Boolean
    private fun isNum(v: Any?) = isInt(v) || v is Double
    private fun aug(op: String, a: Any?, b: Any?): Any? { if (op == "+" && a is PyList) { a.v.addAll(iter(b).toList()); return a }; if (op == "|" && a is PySet && b is PySet) { a.v.addAll(b.v); return a }; if (op == "|" && a is PyDict && b is PyDict) { a.v.putAll(b.v); return a }; if (op == "-" && a is PySet && b is PySet) { a.v.removeAll(b.v); return a }; return bin(op, a, b) }
    private fun bin(op: String, a: Any?, b: Any?): Any? {
        if (a is Long && b is Long) when (op) {
            "+" -> { val r = a + b; if (((a xor r) and (b xor r)) >= 0) return r }; "-" -> { val r = a - b; if (((a xor b) and (a xor r)) >= 0) return r }
            "*" -> { val h = mulHigh(a, b); val r = a * b; if (h == 0L && r >= 0 || h == -1L && r < 0) return r }
            "//" -> { if (b == 0L) err("ZeroDivisionError", "integer division or modulo by zero"); return Math.floorDiv(a, b) }; "%" -> { if (b == 0L) err("ZeroDivisionError", "integer modulo by zero"); return Math.floorMod(a, b) }
            "/" -> { if (b == 0L) err("ZeroDivisionError", "division by zero"); return a.toDouble() / b }; "&" -> return a and b; "|" -> return a or b; "^" -> return a xor b; ">>" -> return a shr minOf(b, 63).toInt() }
        if (isInt(a) && isInt(b)) { if (a is Boolean && b is Boolean) when (op) { "&" -> return a && b; "|" -> return a || b; "^" -> return a != b }
            val x = big(a); val y = big(b); return when (op) { "+" -> norm(x + y); "-" -> norm(x - y); "*" -> norm(x * y); "/" -> if (y.signum() == 0) err("ZeroDivisionError", "division by zero") else x.toDouble() / y.toDouble()
                "//" -> { if (y.signum() == 0) err("ZeroDivisionError", "integer division or modulo by zero"); val (q, r) = x.divideAndRemainder(y); norm(if (r.signum() != 0 && r.signum() != y.signum()) q - BigInteger.ONE else q) }
                "%" -> { if (y.signum() == 0) err("ZeroDivisionError", "integer modulo by zero"); val r = x.mod(y.abs()); norm(if (y.signum() < 0 && r.signum() != 0) r + y else r) }
                "**" -> if (y.signum() < 0) Math.pow(x.toDouble(), y.toDouble()) else { if (y.toInt() > 20000) err("OverflowError", "that power is too large for this device"); norm(x.pow(y.toInt())) }
                "<<" -> { if (y.toInt() > 100000) err("OverflowError", "shift too large"); norm(x.shiftLeft(y.toInt())) }; ">>" -> norm(x.shiftRight(y.toInt())); "&" -> norm(x.and(y)); "|" -> norm(x.or(y)); "^" -> norm(x.xor(y)); else -> err("TypeError", "unsupported operand $op") } }
        if (isNum(a) && isNum(b)) { val x = num(a); val y = num(b); return when (op) { "+" -> x + y; "-" -> x - y; "*" -> x * y; "/" -> if (y == 0.0) err("ZeroDivisionError", "float division by zero") else x / y; "//" -> if (y == 0.0) err("ZeroDivisionError", "float floor division by zero") else Math.floor(x / y); "%" -> { if (y == 0.0) err("ZeroDivisionError", "float modulo"); val r = x % y; if (r != 0.0 && (r < 0) != (y < 0)) r + y else r }; "**" -> Math.pow(x, y); else -> err("TypeError", "unsupported operand type(s) for $op: '${type(a)}' and '${type(b)}'") } }
        when (op) {
            "+" -> { if (a is String && b is String) return a + b; if (a is PyList && b is PyList) return PyList(ArrayList(a.v).also { it.addAll(b.v) }); if (a is Tup && b is Tup) return Tup(a.v + b.v) }
            "*" -> { if (isInt(b) && (a is String || a is PyList || a is Tup)) { val n = int(b).coerceAtLeast(0); step(n.toLong()); return when (a) { is String -> a.repeat(n); is PyList -> PyList(ArrayList<Any?>().also { o -> repeat(n) { o.addAll(a.v) } }); else -> Tup(List(n) { (a as Tup).v }.flatten()) } }; if (isInt(a) && !isInt(b) && b !is Double) return bin("*", b, a) }
            "%" -> if (a is String) return percent(a, b)
            "-" -> if (a is PySet && b is PySet) return PySet(LinkedHashSet(a.v).also { it.removeAll(b.v) }); "&" -> if (a is PySet && b is PySet) return PySet(LinkedHashSet(a.v).also { it.retainAll(b.v) }); "|" -> { if (a is PySet && b is PySet) return PySet(LinkedHashSet(a.v).also { it.addAll(b.v) }); if (a is PyDict && b is PyDict) return PyDict(LinkedHashMap(a.v).also { it.putAll(b.v) }) }; "^" -> if (a is PySet && b is PySet) return PySet(LinkedHashSet((a.v - b.v) + (b.v - a.v)))
        }
        val dn = mapOf("+" to "add", "-" to "sub", "*" to "mul", "/" to "truediv", "//" to "floordiv", "%" to "mod", "|" to "or", "&" to "and")[op]
        if (dn != null) { if (a is Obj) { val m = a.cls.find("__${dn}__"); if (m !== Missing) return call(Bound(a, m), listOf(b)) }; if (b is Obj) { val m = b.cls.find("__r${dn}__"); if (m !== Missing) return call(Bound(b, m), listOf(a)) } }
        err("TypeError", "unsupported operand type(s) for $op: '${type(a)}' and '${type(b)}'")
    }
    private fun percent(s: String, b: Any?): String { val a = if (b is Tup) b.v else listOf(b); var i = 0; return Regex("%([-0-9.]*)([sdfr%])").replace(s) { m -> if (m.groupValues[2] == "%") "%" else { val v = a[i++]; if (m.groupValues[2] == "s") str(v) else if (m.groupValues[2] == "r") repr(v) else fmt(v, m.groupValues[1] + m.groupValues[2]) }.replace("$", "\\$") } }
    fun eq(a: Any?, b: Any?): Boolean = when { a === b -> true; a == null || b == null -> if (a is Obj) a == b else if (b is Obj) b == a else false; isNum(a) && isNum(b) -> if (a is Long && b is Long) a == b else if (a is Double || b is Double) num(a) == num(b) else big(a) == big(b)
        a is PyList && b is PyList -> a.v.size == b.v.size && a.v.indices.all { eq(a.v[it], b.v[it]) }; a is Tup && b is Tup -> a.v.size == b.v.size && a.v.indices.all { eq(a.v[it], b.v[it]) }
        a is PyDict && b is PyDict -> a.v.size == b.v.size && a.v.all { (k, v) -> b.v.containsKey(k) && eq(v, b.v[k]) }; b is Obj && a !is Obj -> b == a; else -> a == b }
    fun compare(a: Any?, b: Any?, op: String = "<"): Int = when { a is Long && b is Long -> a.compareTo(b); isNum(a) && isNum(b) -> if (a is Double || b is Double) num(a).compareTo(num(b)) else big(a).compareTo(big(b)); a is String && b is String -> a.compareTo(b)
        a is Tup && b is Tup -> seqCmp(a.v, b.v, op); a is PyList && b is PyList -> seqCmp(a.v, b.v, op)
        a is Obj && a.cls.find("__lt__") !== Missing -> if (truth(call(Bound(a, a.cls.find("__lt__")), listOf(b)))) -1 else if (eq(a, b)) 0 else 1
        b is Obj && b.cls.find("__gt__") !== Missing -> if (truth(call(Bound(b, b.cls.find("__gt__")), listOf(a)))) -1 else 1
        else -> err("TypeError", "'$op' not supported between instances of '${type(a)}' and '${type(b)}'") }
    private fun seqCmp(a: List<Any?>, b: List<Any?>, op: String): Int { for (i in 0 until minOf(a.size, b.size)) if (!eq(a[i], b[i])) return compare(a[i], b[i], op); return a.size.compareTo(b.size) }
    private fun cmpOp(o: String, a: Any?, b: Any?): Boolean = when (o) { "==" -> eq(a, b); "!=" -> !eq(a, b); "is" -> a === b || (a is Boolean && a == b) || (a is Long && a == b) || (a is String && a == b); "is not" -> !cmpOp("is", a, b); "in" -> contains(b, a); "not in" -> !contains(b, a)
        else -> if (a is PySet && b is PySet) when (o) { "<=" -> b.v.containsAll(a.v); ">=" -> a.v.containsAll(b.v); "<" -> b.v.containsAll(a.v) && a.v.size < b.v.size; else -> a.v.containsAll(b.v) && a.v.size > b.v.size }
        else if (a is Double && a.isNaN() || b is Double && b.isNaN()) false
        else if (a is Obj && a.cls.find(mapOf("<" to "__lt__", "<=" to "__le__", ">" to "__gt__", ">=" to "__ge__")[o]!!) !== Missing) truth(call(Bound(a, a.cls.find(mapOf("<" to "__lt__", "<=" to "__le__", ">" to "__gt__", ">=" to "__ge__")[o]!!)), listOf(b)))
        else { val c = compare(a, b, o); when (o) { "<" -> c < 0; "<=" -> c <= 0; ">" -> c > 0; else -> c >= 0 } } }
    private fun contains(c: Any?, x: Any?): Boolean { return when (c) { is String -> c.contains(x as? String ?: err("TypeError", "'in <string>' requires string as left operand, not ${type(x)}")); is PyDict -> c.v.containsKey(x); is PySet -> c.v.contains(x); is Rng -> x is Long && (if (c.s > 0) x >= c.a && x < c.b else x <= c.a && x > c.b) && (x - c.a) % c.s == 0L
        is Obj -> { val m = c.cls.find("__contains__"); if (m !== Missing) truth(call(Bound(c, m), listOf(x))) else iter(c).any { eq(it, x) } }; else -> { val l = iter(c); var n = 0L; for (y in l) { n++; if (eq(y, x)) { step(n / 8); return true } }; step(n / 8); false } } }
    fun truth(v: Any?): Boolean = when (v) { null -> false; is Boolean -> v; is Long -> v != 0L; is Double -> v != 0.0; is String -> v.isNotEmpty(); is PyList -> v.v.isNotEmpty(); is Tup -> v.v.isNotEmpty(); is PyDict -> v.v.isNotEmpty(); is PySet -> v.v.isNotEmpty(); is Deque -> v.v.isNotEmpty(); is Rng -> v.size > 0
        is Obj -> { val b = v.cls.find("__bool__"); if (b !== Missing) truth(call(Bound(v, b), emptyList())) else { val l = v.cls.find("__len__"); if (l !== Missing) truth(call(Bound(v, l), emptyList())) else true } }; else -> true }

    class Slice(val a: Any?, val b: Any?, val c: Any?)
    private fun lo(v: Any?, n: Int, d: Int): Int { if (v == null) return d; val i = int(v); return (if (i < 0) i + n else i).coerceIn(0, n) }
    private fun slice(s: Slice, n: Int): List<Int> { val st = s.c?.let { int(it) } ?: 1; if (st == 0) err("ValueError", "slice step cannot be zero"); if (st > 0) return (lo(s.a, n, 0) until lo(s.b, n, n) step st).toList()
        fun c(v: Any?, d: Int): Int { if (v == null) return d; val i = int(v); return (if (i < 0) i + n else i).coerceIn(-1, n - 1) }; return (c(s.a, n - 1) downTo c(s.b, -1) + 1 step -st).toList() }
    private fun idx(i: Any?, n: Int, what: String): Int { if (!isInt(i)) err("TypeError", "$what indices must be integers or slices, not ${type(i)}"); val k = int(i).let { if (it < 0) it + n else it }; if (k < 0 || k >= n) err("IndexError", "$what index out of range"); return k }
    private fun keyErr(k: Any?) = PyErr("KeyError", repr(k), call(excs["KeyError"]!!, listOf(k)) as Obj)
    private fun item(o: Any?, i: Any?): Any? = when (o) {
        is PyList -> if (i is Slice) PyList(ArrayList(slice(i, o.v.size).map { o.v[it] })) else o.v[idx(i, o.v.size, "list")]; is Tup -> if (i is Slice) Tup(slice(i, o.v.size).map { o.v[it] }) else o.v[idx(i, o.v.size, "tuple")]
        is String -> if (i is Slice) slice(i, o.length).map { o[it] }.joinToString("") else o[idx(i, o.length, "string")].toString()
        is PyDict -> o.v[i] ?: if (o.v.containsKey(i)) null else if (o is DefDict) call(o.make, emptyList()).also { v -> o.v[i] = v } else if (o is Counter) 0L else throw keyErr(i)
        is Deque -> o.v[idx(i, o.v.size, "deque")]; is Rng -> if (i is Slice) PyList(ArrayList(o.toList().let { l -> slice(i, l.size).map { l[it] } })) else o.a + o.s * idx(i, o.size.toInt(), "range object")
        is Obj -> { val m = o.cls.find("__getitem__"); if (m === Missing) err("TypeError", "'${o.cls.name}' object is not subscriptable"); call(Bound(o, m), listOf(i)) }
        is Cls, is Native -> o; else -> err("TypeError", "'${type(o)}' object is not subscriptable") }
    fun iter(v: Any?): Iterable<Any?> = when (v) { is PyList -> object : Iterable<Any?> { override fun iterator() = object : Iterator<Any?> { var i = 0; override fun hasNext() = i < v.v.size; override fun next() = v.v[i++] } }; is Tup -> v.v; is String -> v.map { it.toString() }
        is PyDict -> guarded(v.v.keys); is PySet -> guarded(v.v); is Rng -> v; is Deque -> guarded(v.v); is Iter -> Iterable { v.it }
        is Obj -> { val m = v.cls.find("__iter__"); if (m !== Missing) { val r = call(Bound(v, m), emptyList()); if (r is Obj && r.cls.find("__next__") !== Missing) { val o = ArrayList<Any?>(); try { while (true) { step(); o.add(call(Bound(r, r.cls.find("__next__")), emptyList())) } } catch (e: PyErr) { if ((e.obj?.cls?.name ?: e.type) != "StopIteration") throw e }; o } else iter(r) } else err("TypeError", "'${v.cls.name}' object is not iterable") }
        else -> err("TypeError", "'${type(v)}' object is not iterable") }
    private fun guarded(c: Collection<Any?>) = Iterable { val i = c.iterator(); object : Iterator<Any?> { override fun hasNext() = i.hasNext(); override fun next(): Any? = try { i.next() } catch (e: ConcurrentModificationException) { err("RuntimeError", "collection changed size during iteration") } } }

    fun type(v: Any?): String = when (v) { null -> "NoneType"; is Boolean -> "bool"; is Long, is BigInteger -> "int"; is Double -> "float"; is String -> "str"; is PyList -> "list"; is Tup -> "tuple"; is DefDict -> "defaultdict"; is Counter -> "Counter"; is PyDict -> "dict"; is PySet -> if (v.frozen) "frozenset" else "set"; is Deque -> "deque"; is Rng -> "range"; is Fn -> "function"; is Bound -> "method"; is Native -> "builtin_function_or_method"; is Cls -> "type"; is Obj -> v.cls.name; is Module -> "module"; is Iter -> "generator"; else -> "object" }
    private fun flt(d: Double): String = when { d.isNaN() -> "nan"; d.isInfinite() -> if (d > 0) "inf" else "-inf"; d == Math.rint(d) && Math.abs(d) < 1e16 -> java.math.BigDecimal(d).toPlainString().let { if (d == 0.0 && 1 / d < 0) "-0" else it } + ".0"
        else -> { val s = d.toString(); val m = if ('E' in s) s.substringBefore('E') else s; val ex = if ('E' in s) s.substringAfter('E').toInt() else 0; if (ex == 0) s else if (ex in -4..15) java.math.BigDecimal(s).toPlainString() else "${m.removeSuffix(".0")}e${if (ex < 0) "-" else "+"}${Math.abs(ex).toString().padStart(2, '0')}" } }
    fun str(v: Any?): String = when (v) { is String -> v; is Obj -> { val s = v.cls.find("__str__"); if (s !== Missing) call(Bound(v, s), emptyList()) as String else if (v.cls.isA(excs["BaseException"]!!)) excText(v) else repr(v) }; else -> repr(v) }
    fun repr(v: Any?): String = when (v) { null -> "None"; is Boolean -> if (v) "True" else "False"; is Double -> flt(v); is String -> { val q = if ('\'' in v && '"' !in v) '"' else '\''; q + v.replace("\\", "\\\\").replace("\n", "\\n").replace("\t", "\\t").let { if (q == '\'') it.replace("'", "\\'") else it } + q }
        is PyList -> v.v.joinToString(", ", "[", "]") { repr(it) }; is Tup -> if (v.v.size == 1) "(${repr(v.v[0])},)" else v.v.joinToString(", ", "(", ")") { repr(it) }
        is DefDict -> "defaultdict(${repr(v.make)}, ${dict(v)})"; is Counter -> "Counter(${dict(v)})"; is PyDict -> dict(v); is PySet -> if (v.v.isEmpty()) "set()" else (if (v.v.all { it is Long }) v.v.sortedBy { it as Long } else v.v).joinToString(", ", if (v.frozen) "frozenset({" else "{", if (v.frozen) "})" else "}") { repr(it) }; is Deque -> "deque(${v.v.joinToString(", ", "[", "]") { repr(it) }}${if (v.max != null) ", maxlen=${v.max}" else ""})"
        is Rng -> "range(${v.a}, ${v.b}${if (v.s != 1L) ", ${v.s}" else ""})"; is Fn -> "<function ${v.name}>"; is Native -> "<class '${v.name}'>"; is Cls -> "<class '${v.name}'>"; is Bound -> "<bound method>"
        is Obj -> { val s = v.cls.find("__repr__"); if (s !== Missing) call(Bound(v, s), emptyList()) as String else if (v.cls.isA(excs["BaseException"]!!)) "${v.cls.name}(${(v.f["args"] as Tup).v.joinToString(", ") { repr(it) }})" else "<${v.cls.name} object>" }; is Module -> "<module '${v.name}'>"; is Iter -> "<generator object>"; else -> v.toString() }
    private fun dict(d: PyDict) = d.v.entries.joinToString(", ", "{", "}") { "${repr(it.key)}: ${repr(it.value)}" }
    fun fmt(v: Any?, spec: String): String { if (spec.isEmpty()) return str(v)
        val m = Regex("""(?:(.)?([<>^=]))?([+ ])?(#)?(0)?(\d+)?([,_])?(?:\.(\d+))?([a-zA-Z%])?""").matchEntire(spec) ?: err("ValueError", "Invalid format specifier '$spec'")
        val (fill0, al0, sign, _, zero, width, comma, prec, ty) = m.destructured; var s: String
        if (v is String || !isNum(v)) s = str(v).let { if (prec.isNotEmpty()) it.take(prec.toInt()) else it } else {
            s = when { ty == "d" || ty.isEmpty() && isInt(v) && prec.isEmpty() -> { if (v is Double) err("ValueError", "Unknown format code 'd' for object of type 'float'"); big(v).toString() }; ty == "x" -> big(v).toString(16); ty == "X" -> big(v).toString(16).uppercase(); ty == "b" -> big(v).toString(2); ty == "o" -> big(v).toString(8)
                ty == "%" -> java.math.BigDecimal(num(v) * 100).setScale(prec.ifEmpty { "6" }.toInt(), java.math.RoundingMode.HALF_EVEN).toPlainString() + "%"
                ty == "e" -> String.format(java.util.Locale.ROOT, "%.${prec.ifEmpty { "6" }}e", num(v)); ty == "f" || ty == "F" -> if (num(v).isInfinite()) flt(num(v)) else java.math.BigDecimal(num(v)).setScale(prec.ifEmpty { "6" }.toInt(), java.math.RoundingMode.HALF_EVEN).toPlainString()
                prec.isNotEmpty() -> java.math.BigDecimal(num(v)).round(java.math.MathContext(prec.toInt().coerceAtLeast(1))).let { b -> val e = b.precision() - b.scale() - 1; if (b.signum() != 0 && (e < -4 || e >= prec.toInt().coerceAtLeast(1))) { val t = String.format(java.util.Locale.ROOT, "%.${prec.toInt() - 1}e", num(v)); val (mm, ee) = t.split("e"); (if ('.' in mm) mm.trimEnd('0').trimEnd('.') else mm) + "e" + ee } else b.stripTrailingZeros().toPlainString() }
                else -> flt(num(v)) }
            if (comma.isNotEmpty()) { val neg = s.startsWith("-"); val b = s.removePrefix("-"); val ip = b.takeWhile { it.isDigit() }; s = (if (neg) "-" else "") + ip.reversed().chunked(3).joinToString(comma).reversed() + b.drop(ip.length) }
            if (sign == "+" && !s.startsWith("-")) s = "+$s" }
        val w = width.ifEmpty { "0" }.toInt(); if (s.length >= w) return s; val fill = (if (fill0.isNotEmpty()) fill0 else if (zero.isNotEmpty() && al0.isEmpty()) "0" else " ")[0]
        return when (al0.ifEmpty { if (zero.isNotEmpty() && isNum(v)) "=" else if (isNum(v)) ">" else "<" }) { "<" -> s.padEnd(w, fill); ">" -> s.padStart(w, fill); "^" -> { val l = (w - s.length) / 2; fill.toString().repeat(l) + s + fill.toString().repeat(w - s.length - l) }; else -> { val sg = if (s[0] in "+-") s.take(1) else ""; sg + s.drop(sg.length).padStart(w - sg.length, fill) } } }

    // ---------- attributes and methods
    private fun attr(o: Any?, n: String): Any? {
        when (o) {
            is Obj -> { if (o.f.containsKey(n)) return o.f[n]; val m = o.cls.find(n); if (m !== Missing) return bind(o, o.cls, m); if (n == "__class__") return o.cls; if (n == "__dict__") return PyDict(LinkedHashMap(o.f)); err("AttributeError", "'${o.cls.name}' object has no attribute '$n'") }
            is Cls -> { val m = o.find(n); if (m !== Missing) return if (m is Fn && m.kind == 'c') Bound(o, m) else m; if (n == "__name__") return o.name; err("AttributeError", "type object '${o.name}' has no attribute '$n'") }
            is Super -> { val mro = o.self.cls.mro; for (c in mro.drop(mro.indexOfFirst { it === o.after } + 1)) if (c.m.containsKey(n)) return Bound(o.self, c.m[n]); if (n == "__init__") return Native("__init__") { a, _ -> if (o.self.cls.isA(excs["BaseException"]!!)) o.self.f["args"] = Tup(a); null }; err("AttributeError", "'super' object has no attribute '$n'") }
            is Module -> return o.m[n] ?: if (o.m.containsKey(n)) null else err("AttributeError", "module '${o.name}' has no attribute '$n'")
            is Fn -> if (n == "__name__") return o.name
        }
        return Native(n) { a, kw -> method(o, n, a, kw) }.also { if (!has(o, n)) err("AttributeError", "'${type(o)}' object has no attribute '$n'") }
    }
    private fun bind(self: Any?, c: Cls, m: Any?): Any? = if (m is Fn) when (m.kind) { 's' -> m; 'c' -> Bound(c, m); 'p' -> call(Bound(self, m), emptyList()); else -> Bound(self, m) } else m
    private val strM = "upper lower strip lstrip rstrip split rsplit join replace startswith endswith find index count isdigit isalpha isalnum isupper islower title capitalize zfill ljust rjust center encode format splitlines partition".split(' ').toSet()
    private val listM = "append extend insert pop remove clear index count sort reverse copy".split(' ').toSet(); private val dictM = "get items keys values pop update setdefault clear copy popitem most_common move_to_end elements".split(' ').toSet()
    private val setM = "add remove discard union intersection difference update pop clear copy issubset issuperset symmetric_difference isdisjoint difference_update intersection_update".split(' ').toSet(); private val dqM = "append appendleft pop popleft extend extendleft clear rotate remove index count copy".split(' ').toSet()
    private fun has(o: Any?, n: String) = when (o) { is String -> n in strM; is PyList -> n in listM; is PyDict -> n in dictM; is PySet -> n in setM; is Deque -> n in dqM; is Tup -> n == "index" || n == "count"; is Long, is BigInteger, is Boolean -> n == "bit_length" || n == "bit_count"; is Double -> n == "is_integer"; else -> false }
    private fun method(o: Any?, n: String, a: List<Any?>, kw: Map<String, Any?>): Any? { fun s(i: Int) = a[i] as? String ?: err("TypeError", "must be str, not ${type(a[i])}")
        fun need(k: Int) { if (a.size < k) err("TypeError", "$n() takes at least $k argument${if (k == 1) "" else "s"} (${a.size} given)") }
        when (o) {
            is String -> return when (n) { "upper" -> o.uppercase(); "lower" -> o.lowercase(); "strip" -> if (a.isEmpty()) o.trim() else o.trim { it in s(0) }; "lstrip" -> if (a.isEmpty()) o.trimStart() else o.trimStart { it in s(0) }; "rstrip" -> if (a.isEmpty()) o.trimEnd() else o.trimEnd { it in s(0) }
                "split" -> { val mx = (a.getOrNull(1) ?: kw["maxsplit"])?.let { int(it) } ?: -1; PyList(ArrayList(if (a.isEmpty() || a[0] == null) o.trim().split(Regex("\\s+")).filter { it.isNotEmpty() } else o.split(s(0), limit = if (mx < 0) 0 else mx + 1))) }; "rsplit" -> { val k = int(a[1]); val p = o.split(s(0)); PyList(ArrayList(if (p.size <= k + 1) p else listOf(p.dropLast(k).joinToString(s(0))) + p.takeLast(k))) }
                "join" -> iter(a[0]).joinToString(o) { it as? String ?: err("TypeError", "sequence item: expected str instance, ${type(it)} found") }; "replace" -> o.replace(s(0), s(1)); "startswith" -> if (a[0] is Tup) (a[0] as Tup).v.any { o.startsWith(it as String) } else o.startsWith(s(0)); "endswith" -> o.endsWith(s(0)); "find" -> o.indexOf(s(0), a.getOrNull(1)?.let { int(it) } ?: 0).toLong(); "index" -> o.indexOf(s(0)).let { if (it < 0) err("ValueError", "substring not found") else it.toLong() }
                "count" -> o.windowed(s(0).length.coerceAtLeast(1)).count { it == s(0) }.toLong(); "isdigit" -> o.isNotEmpty() && o.all { it.isDigit() }; "isalpha" -> o.isNotEmpty() && o.all { it.isLetter() }; "isalnum" -> o.isNotEmpty() && o.all { it.isLetterOrDigit() }; "isupper" -> o.any { it.isLetter() } && o == o.uppercase(); "islower" -> o.any { it.isLetter() } && o == o.lowercase()
                "title" -> o.split(' ').joinToString(" ") { it.lowercase().replaceFirstChar { c -> c.uppercase() } }; "capitalize" -> o.lowercase().replaceFirstChar { it.uppercase() }; "zfill" -> o.padStart(int(a[0]), '0'); "ljust" -> o.padEnd(int(a[0]), (a.getOrNull(1) as? String ?: " ")[0]); "rjust" -> o.padStart(int(a[0]), (a.getOrNull(1) as? String ?: " ")[0]); "center" -> fmt(o, "^${int(a[0])}")
                "splitlines" -> PyList(ArrayList(o.lines())); "partition" -> { val i = o.indexOf(s(0)); if (i < 0) Tup(listOf(o, "", "")) else Tup(listOf(o.take(i), s(0), o.drop(i + s(0).length))) }; "encode" -> Tup(o.toByteArray().map { (it.toInt() and 255).toLong() }); "format" -> { var i = 0; Regex("""\{(\w*)(?::([^}]*))?}""").replace(o) { m -> val k = m.groupValues[1]; fmt(if (k.isEmpty()) a[i++] else if (k[0].isDigit()) a[k.toInt()] else kw[k], m.groupValues[2]).replace("$", "\\$") } }; else -> err("AttributeError", n) }
            is PyList -> { val v = o.v; return when (n) { "append" -> { need(1); v.add(a[0]); null }; "extend" -> { v.addAll(iter(a[0]).toList()); null }; "insert" -> { step(v.size / 16L); v.add(lo(a[0], v.size, 0), a[1]); null }; "pop" -> { if (v.isEmpty()) err("IndexError", "pop from empty list"); val i = if (a.isEmpty()) v.size - 1 else idx(a[0], v.size, "pop"); v.removeAt(i) }
                "remove" -> { val i = v.indexOfFirst { eq(it, a[0]) }; if (i < 0) err("ValueError", "list.remove(x): x not in list"); v.removeAt(i); null }; "clear" -> { v.clear(); null }; "index" -> v.indexOfFirst { eq(it, a[0]) }.let { if (it < 0) err("ValueError", "${repr(a[0])} is not in list") else it.toLong() }; "count" -> v.count { eq(it, a[0]) }.toLong(); "sort" -> { val r = sorted(v, kw); v.clear(); v.addAll(r); null }; "reverse" -> { v.reverse(); null }; else -> PyList(ArrayList(v)) } }
            is Tup -> return if (n == "count") o.v.count { eq(it, a[0]) }.toLong() else o.v.indexOfFirst { eq(it, a[0]) }.toLong().also { if (it < 0) err("ValueError", "tuple.index(x): x not in tuple") }
            is PyDict -> { val v = o.v; return when (n) { "get" -> if (v.containsKey(a[0])) v[a[0]] else a.getOrNull(1); "items" -> PyList(ArrayList(v.entries.map { Tup(listOf(it.key, it.value)) })); "keys" -> PyList(ArrayList(v.keys)); "values" -> PyList(ArrayList(v.values)); "pop" -> if (v.containsKey(a[0])) v.remove(a[0]) else if (a.size > 1) a[1] else throw keyErr(a[0])
                "update" -> { a.getOrNull(0)?.let { x -> if (o is Counter) { if (x is PyDict) x.v.forEach { (k, c) -> v[k] = bin("+", v[k] ?: 0L, c) } else iter(x).forEach { k -> v[k] = bin("+", v[k] ?: 0L, 1L) } } else if (x is PyDict) v.putAll(x.v) else iter(x).forEach { p -> val (k, y) = iter(p).toList(); v[k] = y } }; kw.forEach { (k, x) -> v[k] = x }; null }
                "setdefault" -> { if (!v.containsKey(a[0])) v[a[0]] = a.getOrNull(1); v[a[0]] }; "clear" -> { v.clear(); null }; "copy" -> PyDict(LinkedHashMap(v)); "popitem" -> { if (v.isEmpty()) err("KeyError", "popitem(): dictionary is empty"); val k = if (kw["last"] == false || a.getOrNull(0) == false) v.keys.first() else v.keys.last(); Tup(listOf(k, v.remove(k))) }
                "move_to_end" -> { if (!v.containsKey(a[0])) throw keyErr(a[0]); val x = v.remove(a[0]); if ((kw["last"] ?: a.getOrNull(1)) == false) { val c = LinkedHashMap(v); v.clear(); v[a[0]] = x; v.putAll(c) } else v[a[0]] = x; null }; "most_common" -> PyList(ArrayList(v.entries.sortedByDescending { num(it.value) }.let { l -> a.getOrNull(0)?.let { l.take(int(it)) } ?: l }.map { Tup(listOf(it.key, it.value)) })); else -> PyList(ArrayList(v.entries.flatMap { e -> List(int(e.value)) { e.key } })) } }
            is PySet -> { val v = o.v; fun x(i: Int) = iter(a[i]).toSet()
                return when (n) { "add" -> { v.add(a[0]); null }; "discard" -> { v.remove(a[0]); null }; "remove" -> { if (!v.remove(a[0])) throw keyErr(a[0]); null }; "union" -> PySet(LinkedHashSet(v).also { r -> a.indices.forEach { r.addAll(x(it)) } }); "intersection" -> PySet(LinkedHashSet(v).also { it.retainAll(x(0)) }); "difference" -> PySet(LinkedHashSet(v).also { it.removeAll(x(0)) }); "symmetric_difference" -> bin("^", o, PySet(LinkedHashSet(x(0))))
                "update" -> { a.indices.forEach { v.addAll(x(it)) }; null }; "difference_update" -> { v.removeAll(x(0)); null }; "intersection_update" -> { v.retainAll(x(0)); null }; "pop" -> { if (v.isEmpty()) err("KeyError", "pop from an empty set"); v.first().also { v.remove(it) } }; "clear" -> { v.clear(); null }; "issubset" -> x(0).containsAll(v); "issuperset" -> v.containsAll(x(0)); "isdisjoint" -> x(0).none { it in v }; else -> PySet(LinkedHashSet(v)) } }
            is Deque -> { val v = o.v; fun trim(front: Boolean) { while (o.max != null && v.size > o.max) if (front) v.removeAt(0) else v.removeAt(v.size - 1) }; return when (n) { "append" -> { v.addLast(a[0]); trim(true); null }; "appendleft" -> { v.addFirst(a[0]); trim(false); null }; "pop" -> { if (v.isEmpty()) err("IndexError", "pop from an empty deque"); v.removeAt(v.size - 1) }; "popleft" -> { if (v.isEmpty()) err("IndexError", "pop from an empty deque"); v.removeAt(0) }
                "extend" -> { iter(a[0]).forEach { v.addLast(it); trim(true) }; null }; "extendleft" -> { iter(a[0]).forEach { v.addFirst(it); trim(false) }; null }; "clear" -> { v.clear(); null }; "rotate" -> { val k = (a.getOrNull(0) ?: 1L) as Long; if (v.isNotEmpty()) repeat(Math.floorMod(k, v.size.toLong()).toInt()) { v.addFirst(v.removeAt(v.size - 1)) }; null }; "remove" -> { if (!v.remove(a[0])) err("ValueError", "deque.remove(x): x not in deque"); null }; "count" -> v.count { eq(it, a[0]) }.toLong(); "index" -> v.indexOf(a[0]).toLong(); else -> Deque(ArrayDeque(v), o.max) } }
            is Double -> return o == Math.rint(o); else -> return if (n == "bit_count") big(o).bitCount().toLong() else big(o).bitLength().toLong() } }
    private fun sorted(v: Collection<Any?>, kw: Map<String, Any?>): List<Any?> { step(v.size.toLong()); val k = kw["key"]; val l = v.map { (if (k == null) it else call(k, listOf(it))) to it }; val c = Comparator<Pair<Any?, Any?>> { x, y -> step(); compare(x.first, y.first) }; return l.sortedWith(if (truth(kw["reverse"])) c.reversed() else c).map { it.second } }

    // ---------- builtins and modules
    private fun def(n: String, f: (List<Any?>, Map<String, Any?>) -> Any?) { builtins[n] = Native(n, f) }
    private fun conv(v: Any?): Any = when (v) { is String -> v.trim().replace("_", "").toBigIntegerOrNull()?.let { norm(it) } ?: err("ValueError", "invalid literal for int() with base 10: ${repr(v)}"); is Double -> if (v.isNaN() || v.isInfinite()) err("OverflowError", "cannot convert float ${flt(v)} to integer") else norm(java.math.BigDecimal(v).toBigInteger()); else -> norm(big(v)) }
    /** FNV-1a with a final mix, so that hash64 gives the same well-spread value everywhere. */
    private fun hash64(s: String): Any { var h = -3750763034362895579L; for (b in s.toByteArray()) { h = h xor (b.toLong() and 255); h *= 1099511628211L }; h = h xor (h ushr 33); h *= -49064778989728563L; h = h xor (h ushr 33); h *= -4265267296055464877L; h = h xor (h ushr 33); return norm(BigInteger(java.lang.Long.toUnsignedString(h))) }
    init {
        fun exc(n: String, b: String? = null) { excs[n] = Cls(n, listOfNotNull(b?.let { excs[it] }), HashMap()) }
        exc("BaseException"); exc("Exception", "BaseException"); for (n in listOf("ArithmeticError", "LookupError", "TypeError", "ValueError", "RuntimeError", "AttributeError", "NameError", "OSError", "AssertionError", "StopIteration", "ImportError", "MemoryError", "SyntaxError")) exc(n, "Exception"); exc("ZeroDivisionError", "ArithmeticError"); exc("OverflowError", "ArithmeticError"); exc("KeyError", "LookupError"); exc("IndexError", "LookupError"); exc("RecursionError", "RuntimeError"); exc("NotImplementedError", "RuntimeError"); exc("UnboundLocalError", "NameError"); exc("TimeoutError", "OSError"); exc("ConnectionError", "OSError"); exc("ModuleNotFoundError", "ImportError")
        builtins["object"] = Cls("object", emptyList(), HashMap())
        def("print") { a, kw -> if (out.length < maxOut) { out.append(a.joinToString(kw["sep"] as? String ?: " ") { str(it) }).append(kw["end"] as? String ?: "\n"); if (out.length >= maxOut) out.append("\n… output cut here") }; null }
        def("check") { a, _ -> val ok = eq(a[1], a[2]) || (a[1] is Double || a[2] is Double) && isNum(a[1]) && isNum(a[2]) && Math.abs(num(a[1]) - num(a[2])) <= 1e-6 * maxOf(1.0, Math.abs(num(a[2]))); checks.add(Check(str(a[0]), ok, repr(a[1]).take(300), repr(a[2]).take(300))); null }
        def("hash64") { a, _ -> hash64(str(a[0])) }
        def("len") { a, _ -> when (val v = a[0]) { is String -> v.length; is PyList -> v.v.size; is Tup -> v.v.size; is PyDict -> v.v.size; is PySet -> v.v.size; is Deque -> v.v.size; is Rng -> v.size.toInt(); is Obj -> { val m = v.cls.find("__len__"); if (m === Missing) err("TypeError", "object of type '${v.cls.name}' has no len()"); int(call(Bound(v, m), emptyList())) }; else -> err("TypeError", "object of type '${type(v)}' has no len()") }.toLong() }
        def("range") { a, _ -> val v = a.map { big(it).toLong() }; if (v.size == 1) Rng(0, v[0], 1) else Rng(v[0], v[1], v.getOrElse(2) { 1 }.also { if (it == 0L) err("ValueError", "range() arg 3 must not be zero") }) }
        def("int") { a, _ -> if (a.isEmpty()) 0L else if (a.size == 2) (a[0] as String).removePrefix("0x").toBigIntegerOrNull(int(a[1]))?.let { norm(it) } ?: err("ValueError", "invalid literal for int()") else conv(a[0]) }
        def("float") { a, _ -> when (val v = a.getOrNull(0)) { null -> 0.0; is String -> when (v.trim().lowercase()) { "inf", "infinity" -> Double.POSITIVE_INFINITY; "-inf" -> Double.NEGATIVE_INFINITY; "nan" -> Double.NaN; else -> v.trim().toDoubleOrNull() ?: err("ValueError", "could not convert string to float: ${repr(v)}") }; else -> num(v) } }
        def("str") { a, _ -> if (a.isEmpty()) "" else str(a[0]) }; def("repr") { a, _ -> repr(a[0]) }; def("bool") { a, _ -> a.isNotEmpty() && truth(a[0]) }
        def("list") { a, _ -> PyList(if (a.isEmpty()) ArrayList() else iter(a[0]).toCollection(ArrayList())) }; def("tuple") { a, _ -> if (a.isEmpty()) Tup(emptyList()) else Tup(iter(a[0]).toList()) }; def("set") { a, _ -> PySet(if (a.isEmpty()) LinkedHashSet() else iter(a[0]).toCollection(LinkedHashSet())) }; def("frozenset") { a, _ -> PySet(if (a.isEmpty()) LinkedHashSet() else iter(a[0]).toCollection(LinkedHashSet()), true) }
        def("dict") { a, kw -> PyDict().also { d -> if (a.isNotEmpty()) method(d, "update", a, emptyMap()); kw.forEach { (k, v) -> d.v[k] = v } } }
        def("abs") { a, _ -> when (val v = a[0]) { is Double -> Math.abs(v); else -> norm(big(v).abs()) } }
        def("round") { a, _ -> val v = a[0]; if (a.size < 2 || a[1] == null) (if (v is Double) norm(java.math.BigDecimal(v).setScale(0, java.math.RoundingMode.HALF_EVEN).toBigInteger()) else v) else if (v is Double) java.math.BigDecimal(v).setScale(int(a[1]), java.math.RoundingMode.HALF_EVEN).toDouble() else v }
        fun pick(n: String, sgn: Int) = def(n) { a, kw -> val l = if (a.size == 1) iter(a[0]).toList() else a; if (l.isEmpty()) { if (kw.containsKey("default")) return@def kw["default"]; err("ValueError", "$n() iterable argument is empty") }; val k = kw["key"]; var b = l[0]; var bk = if (k == null) b else call(k, listOf(b)); for (x in l.drop(1)) { step(); val xk = if (k == null) x else call(k, listOf(x)); if (compare(xk, bk) * sgn > 0) { b = x; bk = xk } }; b }
        pick("min", -1); pick("max", 1)
        def("sum") { a, _ -> var s: Any? = a.getOrNull(1) ?: 0L; for (x in iter(a[0])) { step(); s = bin("+", s, x) }; s }; def("sorted") { a, kw -> PyList(ArrayList(sorted(iter(a[0]).toList(), kw))) }; def("reversed") { a, _ -> Iter(iter(a[0]).toList().reversed().iterator()) }
        def("enumerate") { a, kw -> var i = big(a.getOrNull(1) ?: kw["start"] ?: 0L).toLong(); Iter(iter(a[0]).asSequence().map { Tup(listOf(i++, it)) }.iterator()) }; def("zip") { a, _ -> val its = a.map { iter(it).iterator() }; Iter(generateSequence { if (its.isNotEmpty() && its.all { it.hasNext() }) Tup(its.map { it.next() }) else null }.iterator()) }
        def("map") { a, _ -> Iter(iter(a[1]).asSequence().let { s -> if (a.size > 2) { val o = iter(a[2]).iterator(); s.takeWhile { o.hasNext() }.map { call(a[0], listOf(it, o.next())) } } else s.map { call(a[0], listOf(it)) } }.iterator()) }; def("filter") { a, _ -> Iter(iter(a[1]).asSequence().filter { if (a[0] == null) truth(it) else truth(call(a[0], listOf(it))) }.iterator()) }
        def("any") { a, _ -> iter(a[0]).any { truth(it) } }; def("all") { a, _ -> iter(a[0]).all { truth(it) } }; def("iter") { a, _ -> a[0] as? Iter ?: Iter(iter(a[0]).iterator()) }; def("next") { a, _ -> val i = a[0]; if (i is Obj) call(Bound(i, i.cls.find("__next__")), emptyList()) else { i as? Iter ?: err("TypeError", "'${type(i)}' object is not an iterator"); if (i.it.hasNext()) i.it.next() else if (a.size > 1) a[1] else err("StopIteration", "") } }
        fun kind(v: Any?, c: Any?): Boolean = when (c) { is Cls -> c.name == "object" || v is Obj && v.cls.isA(c); is Tup -> c.v.any { kind(v, it) }; is Native -> type(v) == c.name || c.name == "int" && v is Boolean || c.name == "dict" && v is PyDict; else -> false }
        def("isinstance") { a, _ -> kind(a[0], a[1]) }; def("type") { a, _ -> (a[0] as? Obj)?.cls ?: builtins[type(a[0])] ?: type(a[0]) }; def("callable") { a, _ -> a[0] is Fn || a[0] is Native || a[0] is Bound || a[0] is Cls }; def("hasattr") { a, _ -> try { attr(a[0], a[1] as String); true } catch (e: PyErr) { false } }; def("getattr") { a, _ -> try { attr(a[0], a[1] as String) } catch (e: PyErr) { if (a.size > 2) a[2] else throw e } }; def("setattr") { a, _ -> setAttr(a[0], a[1] as String, a[2]); null }
        def("ord") { a, _ -> (a[0] as String)[0].code.toLong() }; def("chr") { a, _ -> int(a[0]).toChar().toString() }; def("hex") { a, _ -> "0x" + big(a[0]).toString(16) }; def("bin") { a, _ -> "0b" + big(a[0]).toString(2) }; def("divmod") { a, _ -> Tup(listOf(bin("//", a[0], a[1]), bin("%", a[0], a[1]))) }; def("pow") { a, _ -> if (a.size == 3) norm(big(a[0]).modPow(big(a[1]), big(a[2]))) else bin("**", a[0], a[1]) }; def("id") { a, _ -> System.identityHashCode(a[0]).toLong() }; def("hash") { a, _ -> a[0].hashCode().toLong() }
        def("input") { _, _ -> err("RuntimeError", "input() is not available here") }; def("open") { _, _ -> err("RuntimeError", "files are not available here") }
    }
    private fun modules(n: String): Module? { fun f(k: String, g: (List<Any?>, Map<String, Any?>) -> Any?) = k to Native(k, g)
        fun m1(k: String, g: (Double) -> Double) = f(k) { a, _ -> g(num(a[0])) }
        fun dom(x: Double) = if (x.isNaN()) err("ValueError", "math domain error") else x
        return when (n) {
            "math" -> Module(n, mapOf(m1("sqrt") { dom(Math.sqrt(it)) }, m1("exp", Math::exp), m1("sin", Math::sin), m1("cos", Math::cos), m1("tan", Math::tan), m1("asin", Math::asin), m1("acos", Math::acos), m1("atan", Math::atan), m1("radians", Math::toRadians), m1("degrees", Math::toDegrees), f("atan2") { a, _ -> Math.atan2(num(a[0]), num(a[1])) }, f("hypot") { a, _ -> Math.sqrt(a.sumOf { num(it) * num(it) }) }, f("pow") { a, _ -> Math.pow(num(a[0]), num(a[1])) }, f("fabs") { a, _ -> Math.abs(num(a[0])) }, f("isqrt") { a, _ -> var r = big(a[0]); if (r.signum() < 0) err("ValueError", "isqrt() argument must be nonnegative"); if (r.signum() > 0) { val n0 = r; r = BigInteger.ONE.shiftLeft((n0.bitLength() + 1) / 2); while (true) { step(); val y = (r + n0 / r).shiftRight(1); if (y >= r) break; r = y } }; norm(r) }, f("isnan") { a, _ -> num(a[0]).isNaN() }, m1("log2") { if (it <= 0) err("ValueError", "math domain error") else Math.log(it) / Math.log(2.0) }, m1("log10") { if (it <= 0) err("ValueError", "math domain error") else Math.log10(it) }, f("log") { a, _ -> val x = num(a[0]); if (x <= 0) err("ValueError", "math domain error"); if (a.size > 1) Math.log(x) / Math.log(num(a[1])) else Math.log(x) }, f("floor") { a, _ -> conv(if (a[0] is Double) Math.floor(a[0] as Double) else a[0]) }, f("ceil") { a, _ -> conv(if (a[0] is Double) Math.ceil(a[0] as Double) else a[0]) }, f("factorial") { a, _ -> var r = BigInteger.ONE; for (i in 2..int(a[0])) { step(); r *= BigInteger.valueOf(i.toLong()) }; norm(r) }, f("gcd") { a, _ -> norm(big(a[0]).gcd(big(a[1]))) }, f("isinf") { a, _ -> num(a[0]).isInfinite() }, f("isclose") { a, kw -> Math.abs(num(a[0]) - num(a[1])) <= maxOf((kw["rel_tol"]?.let { num(it) } ?: 1e-9) * maxOf(Math.abs(num(a[0])), Math.abs(num(a[1]))), kw["abs_tol"]?.let { num(it) } ?: 0.0) }, f("comb") { a, _ -> var r = BigInteger.ONE; val k = int(a[1]); for (i in 0 until k) r = r * BigInteger.valueOf((int(a[0]) - i).toLong()) / BigInteger.valueOf(i + 1L); norm(r) }, "pi" to Math.PI, "e" to Math.E, "inf" to Double.POSITIVE_INFINITY))
            "random" -> { fun mod(r: () -> java.util.Random, seed: (Long) -> Unit): Map<String, Any?> = mapOf(f("seed") { a, _ -> seed((a.getOrNull(0) as? Long) ?: 0L); null }, f("random") { _, _ -> r().nextDouble() }, f("randint") { a, _ -> val x = a[0] as Long; val y = a[1] as Long; x + (r().nextDouble() * (y - x + 1)).toLong() }, f("randrange") { a, _ -> val x = if (a.size > 1) a[0] as Long else 0L; val y = a.last() as Long; x + (r().nextDouble() * (y - x)).toLong() }, f("uniform") { a, _ -> num(a[0]) + r().nextDouble() * (num(a[1]) - num(a[0])) }, f("choice") { a, _ -> val l = iter(a[0]).toList(); if (l.isEmpty()) err("IndexError", "Cannot choose from an empty sequence"); l[(r().nextDouble() * l.size).toInt()] }, f("shuffle") { a, _ -> java.util.Collections.shuffle((a[0] as PyList).v, r()); null }, f("sample") { a, _ -> PyList(ArrayList(iter(a[0]).toMutableList().also { java.util.Collections.shuffle(it, r()) }.take(int(a[1])))) }, f("gauss") { a, _ -> (if (a.isEmpty()) 0.0 else num(a[0])) + r().nextGaussian() * (if (a.size > 1) num(a[1]) else 1.0) }, f("choices") { a, kw -> val l = iter(a[0]).toList(); val w = kw["weights"]?.let { x -> iter(x).map { num(it) }.toList() } ?: a.getOrNull(1)?.let { x -> iter(x).map { num(it) }.toList() } ?: l.map { 1.0 }; val sum = w.sum(); PyList(ArrayList((0 until int(kw["k"] ?: 1L)).map { step(); var q = r().nextDouble() * sum; var i = 0; while (i < l.size - 1 && q >= w[i]) { q -= w[i]; i++ }; l[i] })) }, f("expovariate") { a, _ -> -Math.log(1 - r().nextDouble()) / num(a[0]) })
                Module(n, mod({ rnd }) { rnd = java.util.Random(it) } + f("Random") { a, _ -> var q = java.util.Random((a.getOrNull(0) as? Long) ?: 0L); Module("Random", mod({ q }) { q = java.util.Random(it) }) }) }
            "heapq" -> { fun up(h: ArrayList<Any?>, s: Int) { var i = s; while (i > 0) { val p = (i - 1) / 2; step(); if (compare(h[i], h[p]) < 0) { val t = h[i]; h[i] = h[p]; h[p] = t; i = p } else break } }; fun down(h: ArrayList<Any?>, s: Int) { var i = s; while (true) { var c = 2 * i + 1; if (c >= h.size) break; step(); if (c + 1 < h.size && compare(h[c + 1], h[c]) < 0) c++; if (compare(h[c], h[i]) < 0) { val t = h[i]; h[i] = h[c]; h[c] = t; i = c } else break } }
                fun pop(h: ArrayList<Any?>): Any? { if (h.isEmpty()) err("IndexError", "index out of range"); val r = h[0]; val l = h.removeAt(h.size - 1); if (h.isNotEmpty()) { h[0] = l; down(h, 0) }; return r }
                Module(n, mapOf(f("heappush") { a, _ -> val h = (a[0] as PyList).v; h.add(a[1]); up(h, h.size - 1); null }, f("heappop") { a, _ -> pop((a[0] as PyList).v) }, f("heapify") { a, _ -> val h = (a[0] as PyList).v; for (i in h.size / 2 downTo 0) down(h, i); null }, f("heappushpop") { a, _ -> val h = (a[0] as PyList).v; h.add(a[1]); up(h, h.size - 1); pop(h) }, f("nlargest") { a, kw -> PyList(ArrayList(sorted(iter(a[1]).toList(), kw + ("reverse" to true)).take(int(a[0])))) }, f("nsmallest") { a, kw -> PyList(ArrayList(sorted(iter(a[1]).toList(), kw).take(int(a[0])))) }, f("merge") { a, _ -> Iter(sorted(a.flatMap { iter(it) }, emptyMap()).iterator()) })) }
            "bisect" -> { fun b(v: PyList, x: Any?, right: Boolean): Int { var l = 0; var h = v.v.size; while (l < h) { step(); val m = (l + h) / 2; val c = compare(v.v[m], x); if (c < 0 || right && c == 0) l = m + 1 else h = m }; return l }
                Module(n, mapOf(f("bisect_left") { a, _ -> b(a[0] as PyList, a[1], false).toLong() }, f("bisect_right") { a, _ -> b(a[0] as PyList, a[1], true).toLong() }, f("bisect") { a, _ -> b(a[0] as PyList, a[1], true).toLong() }, f("insort") { a, _ -> val l = a[0] as PyList; l.v.add(b(l, a[1], true), a[1]); null })) }
            "collections" -> Module(n, mapOf(f("defaultdict") { a, _ -> DefDict(a.getOrNull(0)) }, f("deque") { a, kw -> val mx = (a.getOrNull(1) ?: kw["maxlen"])?.let { int(it) }; Deque(ArrayDeque(if (a.isEmpty()) emptyList() else iter(a[0]).toList().let { if (mx != null) it.takeLast(mx) else it }), mx) }, f("OrderedDict") { a, _ -> PyDict().also { d -> if (a.isNotEmpty()) method(d, "update", a, emptyMap()) } }, f("Counter") { a, _ -> Counter().also { c -> if (a.isNotEmpty()) method(c, "update", a, emptyMap()) } }))
            "itertools" -> Module(n, mapOf(f("chain") { a, _ -> Iter(a.asSequence().flatMap { iter(it).asSequence() }.iterator()) }, f("count") { a, _ -> var i = a.getOrNull(0) as? Long ?: 0L; Iter(generateSequence { step(); i++ }.iterator()) }, f("product") { a, _ -> var r = listOf(emptyList<Any?>()); a.forEach { x -> val l = iter(x).toList(); r = r.flatMap { p -> step(); l.map { p + it } } }; Iter(r.map { Tup(it) }.iterator()) }, f("combinations") { a, _ -> val l = iter(a[0]).toList(); val k = int(a[1]); val o = ArrayList<Any?>(); fun go(s: Int, c: List<Any?>) { step(); if (c.size == k) { o.add(Tup(c)); return }; for (i in s until l.size) go(i + 1, c + l[i]) }; go(0, emptyList()); Iter(o.iterator()) }, f("islice") { a, _ -> Iter(iter(a[0]).asSequence().take(int(a[1])).iterator()) }, f("accumulate") { a, _ -> var s: Any? = null; var first = true; Iter(iter(a[0]).map { x -> s = if (first) x else bin("+", s, x); first = false; s }.iterator()) }))
            "functools" -> Module(n, mapOf(f("reduce") { a, _ -> val l = iter(a[1]).toList(); var r = if (a.size > 2) a[2] else l.first(); for (x in if (a.size > 2) l else l.drop(1)) r = call(a[0], listOf(r, x)); r }, f("partial") { a, k -> Native("partial") { b, kk -> call(a[0], a.drop(1) + b, k + kk) } }))
            "dataclasses", "typing", "__future__" -> Module(n, mapOf("Any" to null, "Optional" to builtins["object"], "annotations" to null, "Callable" to builtins["object"], "List" to builtins["list"], "Dict" to builtins["dict"], "Set" to builtins["set"], "Tuple" to builtins["tuple"])); else -> null } }
}
/** The high 64 bits of a 128-bit product. Math.multiplyHigh needs Android 12. */
private fun mulHigh(x: Long, y: Long): Long { val x1 = x shr 32; val x2 = x and 0xffffffffL; val y1 = y shr 32; val y2 = y and 0xffffffffL; val z = x2 * y2; var t = x1 * y2 + (z ushr 32); var z1 = t and 0xffffffffL; val z2 = t shr 32; z1 += x2 * y1; return x1 * y1 + z2 + (z1 shr 32) }
