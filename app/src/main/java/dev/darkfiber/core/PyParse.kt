package dev.darkfiber.core

/** A small Python: enough of the language to implement the algorithms this app teaches, with a step budget and no I/O. */
class PySyntax(msg: String, val line: Int) : Exception(msg)

enum class T { Name, Num, Str, FStr, Op, Newline, Indent, Dedent, End }
class Tok(val t: T, val s: String, val line: Int, val v: Any? = null)

class Lexer(private val src: String) {
    private val out = ArrayList<Tok>(); private var i = 0; private var line = 1; private var depth = 0; private val indents = ArrayDeque(listOf(0))
    private val ops3 = listOf("**=", "//=", ">>=", "<<=", "..."); private val ops2 = listOf("**", "//", "==", "!=", "<=", ">=", "->", "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=", "<<", ">>", ":=")
    private fun add(t: T, s: String, v: Any? = null) { out.add(Tok(t, s, line, v)) }
    fun run(): List<Tok> {
        var bol = true
        while (true) {
            if (bol && depth == 0) {
                var n = 0; while (i < src.length && (src[i] == ' ' || src[i] == '\t')) { n += if (src[i] == '\t') 4 else 1; i++ }
                if (i >= src.length) break
                if (src[i] == '\n') { i++; line++; continue }
                if (src[i] == '#') { while (i < src.length && src[i] != '\n') i++; continue }
                if (n > indents.last()) { indents.addLast(n); add(T.Indent, "") }
                while (n < indents.last()) { indents.removeAt(indents.size - 1); add(T.Dedent, "") }
                if (n != indents.last()) throw PySyntax("unindent does not match any outer indentation level", line)
                bol = false
            }
            if (i >= src.length) break
            val c = src[i]
            when {
                c == '\n' -> { if (depth == 0) { add(T.Newline, "\n"); bol = true }; i++; line++ }
                c == ' ' || c == '\t' || c == '\r' -> i++
                c == '#' -> while (i < src.length && src[i] != '\n') i++
                c == '\\' && i + 1 < src.length && src[i + 1] == '\n' -> { i += 2; line++ }
                c.isDigit() || (c == '.' && i + 1 < src.length && src[i + 1].isDigit()) -> number()
                c.isLetter() || c == '_' -> {
                    val s = i; while (i < src.length && (src[i].isLetterOrDigit() || src[i] == '_')) i++; val w = src.substring(s, i)
                    if (i < src.length && (src[i] == '"' || src[i] == '\'') && w.lowercase() in setOf("f", "r", "b", "rf", "fr", "br")) string('f' in w.lowercase(), 'r' in w.lowercase()) else add(T.Name, w)
                }
                c == '"' || c == '\'' -> string(false, false)
                else -> {
                    val op = ops3.firstOrNull { src.startsWith(it, i) } ?: ops2.firstOrNull { src.startsWith(it, i) } ?: c.toString()
                    if (op.length == 1 && c !in "+-*/%()[]{}<>=.,:;@&|^~") throw PySyntax("invalid character '$c'", line)
                    if (c in "([{") depth++; if (c in ")]}") depth--; if (depth < 0) throw PySyntax("unmatched '$c'", line)
                    add(T.Op, op); i += op.length
                }
            }
        }
        if (depth > 0) throw PySyntax("a bracket was never closed", line)
        if (out.isNotEmpty() && out.last().t != T.Newline) add(T.Newline, "\n")
        while (indents.size > 1) { indents.removeAt(indents.size - 1); add(T.Dedent, "") }
        add(T.End, ""); return out
    }
    private fun number() {
        val s = i
        if (src[i] == '0' && i + 1 < src.length && src[i + 1] in "xXbB") { val hex = src[i + 1] in "xX"; i += 2; val b = i; while (i < src.length && (src[i].isLetterOrDigit() || src[i] == '_')) i++
            add(T.Num, src.substring(s, i), norm(java.math.BigInteger(src.substring(b, i).replace("_", ""), if (hex) 16 else 2))); return }
        var fl = false
        while (i < src.length) { val c = src[i]; if (c.isDigit() || c == '_') i++ else if (c == '.' && !fl) { fl = true; i++ } else if (c in "eE" && i + 1 < src.length && (src[i + 1].isDigit() || (src[i + 1] in "+-" && i + 2 < src.length && src[i + 2].isDigit()))) { fl = true; i += 2 } else break }
        val t = src.substring(s, i).replace("_", ""); add(T.Num, t, if (fl) t.toDouble() else norm(java.math.BigInteger(t)))
    }
    private fun string(f: Boolean, raw: Boolean) {
        val q = src[i]; val triple = src.startsWith("$q$q$q", i); val start = line; i += if (triple) 3 else 1; val sb = StringBuilder(); val parts = ArrayList<Any>()
        while (true) {
            if (i >= src.length) throw PySyntax("unterminated string", start)
            val c = src[i]
            if (triple && src.startsWith("$q$q$q", i)) { i += 3; break }
            if (!triple && c == q) { i++; break }
            if (c == '\n') { if (!triple) throw PySyntax("unterminated string", start); line++ }
            if (c == '\\' && !raw) { i++; val e = src[i++]; when (e) { 'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r'); '0' -> sb.append('\u0000'); '\n' -> line++; 'x' -> { sb.append(src.substring(i, i + 2).toInt(16).toChar()); i += 2 }; '\\', '\'', '"' -> sb.append(e); else -> { sb.append('\\'); sb.append(e) } }; continue }
            if (f && (c == '{' || c == '}')) {
                if (i + 1 < src.length && src[i + 1] == c) { sb.append(c); i += 2; continue }
                if (c == '}') throw PySyntax("f-string: single '}' is not allowed", line)
                parts.add(sb.toString()); sb.clear(); i++; val s = i; var d = 0; var colon = -1; var str: Char? = null
                while (i < src.length) { val k = src[i]; if (str != null) { if (k == str) str = null } else if (k == '\'' || k == '"') { if (k == q && !triple) break; str = k } else if (k in "([{") d++ else if (k in ")]") d-- else if (k == '}') { if (d == 0) break; d-- } else if (k == ':' && d == 0 && colon < 0) colon = i; i++ }
                if (i >= src.length || src[i] != '}') throw PySyntax("f-string: expecting '}'", line)
                var ex = src.substring(s, if (colon >= 0) colon else i); val spec = if (colon >= 0) src.substring(colon + 1, i) else ""; var conv = ""
                if (ex.endsWith("!r")) { ex = ex.dropLast(2); conv = "r" }
                if (ex.endsWith("=") && !ex.endsWith("==")) { parts.add(ex); ex = ex.dropLast(1); if (spec.isEmpty()) conv = "r" }
                parts.add(Triple(ex, spec, conv)); i++; continue
            }
            sb.append(c); i++
        }
        if (f) { parts.add(sb.toString()); add(T.FStr, "", parts) } else add(T.Str, sb.toString())
    }
}
private val MIN = java.math.BigInteger.valueOf(Long.MIN_VALUE); private val MAX = java.math.BigInteger.valueOf(Long.MAX_VALUE)
fun norm(b: java.math.BigInteger): Any = if (b >= MIN && b <= MAX) b.toLong() else b

sealed class Ex { var line = 0 }
class Lit(val v: Any?) : Ex()
class FStr(val parts: List<Any>) : Ex()
class FPart(val e: Ex, val spec: FStr?, val conv: String)
class Nm(val id: String) : Ex()
class Bin(val op: String, val a: Ex, val b: Ex) : Ex()
class Un(val op: String, val a: Ex) : Ex()
class BoolOp(val and: Boolean, val a: Ex, val b: Ex) : Ex()
class Cmp(val first: Ex, val rest: List<Pair<String, Ex>>) : Ex()
class IfEx(val c: Ex, val a: Ex, val b: Ex) : Ex()
class CallEx(val f: Ex, val args: List<Ex>, val kw: List<Pair<String?, Ex>>) : Ex()
class Star(val e: Ex) : Ex()
class Attr(val o: Ex, val n: String) : Ex()
class Sub(val o: Ex, val i: Ex) : Ex()
class SliceEx(val a: Ex?, val b: Ex?, val c: Ex?) : Ex()
class ListEx(val v: List<Ex>) : Ex()
class TupEx(val v: List<Ex>) : Ex()
class SetEx(val v: List<Ex>) : Ex()
class DictEx(val v: List<Pair<Ex?, Ex>>) : Ex()
class Lam(val p: Params, val b: Ex) : Ex()
class Walrus(val n: String, val e: Ex) : Ex()
class Yield(val e: Ex?) : Ex()
class CompFor(val target: Ex, val iter: Ex, val conds: List<Ex>)
class Comp(val kind: Char, val key: Ex, val v: Ex?, val fors: List<CompFor>) : Ex()
class Params(val names: List<String>, val defaults: List<Ex?>, val star: String?, val kwstar: String?, val kwOnly: Int)

sealed class St { var line = 0 }
class ExprSt(val e: Ex) : St()
class Assign(val targets: List<Ex>, val v: Ex) : St()
class Aug(val t: Ex, val op: String, val v: Ex) : St()
class IfSt(val c: Ex, val a: List<St>, val b: List<St>) : St()
class WhileSt(val c: Ex, val b: List<St>, val els: List<St>) : St()
class ForSt(val t: Ex, val it: Ex, val b: List<St>, val els: List<St>) : St()
class Def(val name: String, val p: Params, val b: List<St>, val decos: List<Ex>) : St() { val locals: Set<String> by lazy { assigned(b) + p.names + listOfNotNull(p.star, p.kwstar) }; val gen: Boolean by lazy { yields(b) } }
class ClassSt(val name: String, val bases: List<Ex>, val b: List<St>, val decos: List<Ex>) : St()
class Ret(val e: Ex?) : St()
class Raise(val e: Ex?) : St()
class Handler(val type: Ex?, val name: String?, val b: List<St>)
class TrySt(val b: List<St>, val h: List<Handler>, val els: List<St>, val fin: List<St>) : St()
class Scoped(val names: List<String>, val global: Boolean) : St()
class Assert(val c: Ex, val m: Ex?) : St()
class DelSt(val t: List<Ex>) : St()
class Import(val mod: String, val names: List<Pair<String, String>>?, val alias: String) : St()
class Flow(val k: Char) : St()

fun names(e: Ex, out: MutableSet<String>) { when (e) { is Nm -> out.add(e.id); is TupEx -> e.v.forEach { names(it, out) }; is ListEx -> e.v.forEach { names(it, out) }; is Star -> names(e.e, out); else -> {} } }
fun assigned(b: List<St>): Set<String> { val o = HashSet<String>(); val free = HashSet<String>()
    fun ex(e: Ex?) { when (e) { is Walrus -> { o.add(e.n); ex(e.e) }; is BoolOp -> { ex(e.a); ex(e.b) }; is Cmp -> { ex(e.first); e.rest.forEach { ex(it.second) } }; is Un -> ex(e.a); is Bin -> { ex(e.a); ex(e.b) }; is CallEx -> e.args.forEach { ex(it) }; else -> {} } }
    fun go(l: List<St>) { for (s in l) when (s) {
        is Assign -> s.targets.forEach { names(it, o) }; is Aug -> names(s.t, o); is ForSt -> { names(s.t, o); go(s.b); go(s.els) }; is WhileSt -> { ex(s.c); go(s.b); go(s.els) }; is IfSt -> { ex(s.c); go(s.a); go(s.b) }
        is Def -> o.add(s.name); is ClassSt -> o.add(s.name); is TrySt -> { go(s.b); s.h.forEach { h -> h.name?.let { o.add(it) }; go(h.b) }; go(s.els); go(s.fin) }
        is Scoped -> free.addAll(s.names); is Import -> if (s.names != null) s.names.forEach { o.add(it.second) } else o.add(s.alias); else -> {} } }
    go(b); return o - free }
fun yields(b: List<St>): Boolean = b.any { s -> when (s) { is ExprSt -> s.e is Yield; is Assign -> s.v is Yield; is IfSt -> yields(s.a) || yields(s.b); is WhileSt -> yields(s.b); is ForSt -> yields(s.b); is TrySt -> yields(s.b) || s.h.any { yields(it.b) } || yields(s.fin); else -> false } }

class PyParser(src: String, private val base: Int = 0) {
    private val k = Lexer(src).run(); private var p = 0
    private val t get() = k[p]
    private val line get() = t.line + base
    private fun isOp(s: String) = t.t == T.Op && t.s == s
    private fun isKw(s: String) = t.t == T.Name && t.s == s
    private fun op(s: String): Boolean = if (isOp(s)) { p++; true } else false
    private fun kw(s: String): Boolean = if (isKw(s)) { p++; true } else false
    private fun fail(m: String): Nothing = throw PySyntax(m, line)
    private fun show() = when (t.t) { T.Newline, T.End -> "the end of the line"; T.Indent -> "an unexpected indent"; T.Dedent -> "a missing indented block"; else -> "'${t.s}'" }
    private fun need(s: String) { if (!op(s)) fail("expected '$s' but found ${show()}") }
    private val reserved = setOf("if", "else", "elif", "for", "while", "def", "class", "return", "in", "is", "not", "and", "or", "lambda", "try", "except", "finally", "raise", "import", "from", "as", "with", "pass", "break", "continue", "global", "nonlocal", "assert", "del", "yield")
    private fun name(): String { if (t.t != T.Name || t.s in reserved) fail("expected a name but found ${show()}"); return k[p++].s }

    fun file(): List<St> { val o = ArrayList<St>(); while (t.t != T.End) { if (t.t == T.Newline) { p++; continue }; if (t.t == T.Indent) fail("unexpected indent"); stmt(o) }; return o }
    fun single(): Ex { val e = tuple(); while (t.t == T.Newline) p++; if (t.t != T.End) fail("unexpected ${show()}"); return e }
    private fun block(): List<St> { need(":"); val o = ArrayList<St>(); if (t.t != T.Newline) { simple(o); return o }; p++; if (t.t != T.Indent) fail("expected an indented block"); p++; while (t.t != T.Dedent && t.t != T.End) { if (t.t == T.Newline) { p++; continue }; stmt(o) }; if (t.t == T.Dedent) p++; return o }

    private fun stmt(o: MutableList<St>) {
        val l = line; fun add(s: St) { s.line = l; o.add(s) }
        when {
            kw("if") -> add(ifRest())
            kw("while") -> { val c = named(); val b = block(); add(WhileSt(c, b, if (kw("else")) block() else emptyList())) }
            kw("for") -> { val tg = targets(); if (!kw("in")) fail("expected 'in'"); val it = tuple(); val b = block(); add(ForSt(tg, it, b, if (kw("else")) block() else emptyList())) }
            isKw("def") || isKw("class") || isOp("@") -> { val d = ArrayList<Ex>(); while (op("@")) { d.add(expr()); if (t.t == T.Newline) p++ }
                if (kw("def")) { val n = name(); need("("); val ps = params(")"); need(")"); if (op("->")) expr(); add(Def(n, ps, block(), d)) }
                else if (kw("class")) { val n = name(); val bs = ArrayList<Ex>(); if (op("(")) { while (!isOp(")")) { bs.add(expr()); if (!op(",")) break }; need(")") }; add(ClassSt(n, bs, block(), d)) } else fail("expected def or class after a decorator") }
            kw("try") -> { val b = block(); val hs = ArrayList<Handler>(); while (kw("except")) { var ty: Ex? = null; var n: String? = null; if (!isOp(":")) { ty = expr(); if (kw("as")) n = name() }; hs.add(Handler(ty, n, block())) }; val e = if (kw("else")) block() else emptyList(); val f = if (kw("finally")) block() else emptyList(); add(TrySt(b, hs, e, f)) }
            isKw("with") || isKw("async") || isKw("match") && k[p + 1].t == T.Name -> fail("'${t.s}' is not supported by the on-device Python")
            else -> simple(o)
        }
    }
    private fun ifRest(): St { val l = line; val c = named(); val a = block(); val b = if (kw("elif")) listOf(ifRest()) else if (kw("else")) block() else emptyList(); return IfSt(c, a, b).also { it.line = l } }
    private fun simple(o: MutableList<St>) {
        do { if (t.t == T.Newline) break; val l = line; val s = small(); s.line = l; o.add(s)
            if (s is Import && s.names == null) while (op(",")) { val n = name(); o.add(Import(n, null, if (kw("as")) name() else n).also { it.line = l }) } } while (op(";"))
        if (t.t == T.Newline) p++ else if (t.t != T.End) fail("unexpected ${show()}")
    }
    private fun small(): St = when {
        kw("pass") -> Flow('p'); kw("break") -> Flow('b'); kw("continue") -> Flow('c')
        kw("return") -> Ret(if (t.t == T.Newline || isOp(";")) null else tuple())
        kw("raise") -> { val e = if (t.t == T.Newline) null else expr(); if (kw("from")) expr(); Raise(e) }
        kw("global") -> Scoped(nameList(), true); kw("nonlocal") -> Scoped(nameList(), false)
        kw("assert") -> { val c = expr(); Assert(c, if (op(",")) expr() else null) }
        kw("del") -> { val v = ArrayList<Ex>(); do v.add(postfix()) while (op(",")); DelSt(v) }
        kw("import") -> { var n = name(); while (op(".")) n += "." + name(); Import(n, null, if (kw("as")) name() else n) }
        kw("from") -> { val m = name(); if (!kw("import")) fail("expected 'import'"); val par = op("("); val ns = ArrayList<Pair<String, String>>(); do { val a = name(); ns.add(a to (if (kw("as")) name() else a)) } while (op(",")); if (par) need(")"); Import(m, ns, m) }
        else -> { val e = tuple()
            if (op(":")) { expr(); if (op("=")) Assign(listOf(check(e)), tuple()) else Flow('p') }
            else if (isOp("=")) { val ts = arrayListOf(e); var v: Ex = e; while (op("=")) { v = if (isKw("yield")) expr() else tuple(); ts.add(v) }; ts.removeAt(ts.size - 1); ts.forEach { check(it) }; Assign(ts, v) }
            else if (t.t == T.Op && t.s.length >= 2 && t.s.endsWith("=") && t.s !in setOf("==", "!=", "<=", ">=", ":=")) { val op = k[p++].s.dropLast(1); Aug(check(e), op, tuple()) }
            else ExprSt(e) }
    }
    private fun check(e: Ex): Ex { when (e) { is Nm, is Attr, is Sub -> {}; is TupEx -> e.v.forEach { check(it) }; is ListEx -> e.v.forEach { check(it) }; is Star -> check(e.e); else -> fail("cannot assign to this expression. Did you mean '=='?") }; return e }
    private fun nameList(): List<String> { val o = ArrayList<String>(); do o.add(name()) while (op(",")); return o }
    private fun params(end: String): Params { val n = ArrayList<String>(); val d = ArrayList<Ex?>(); var star: String? = null; var ks: String? = null; var only = -1
        while (!isOp(end)) { if (op("**")) ks = name() else if (op("*")) { if (isOp(",")) only = n.size else { star = name(); only = n.size } } else if (op("/")) {} else { n.add(name()); if (end == ")" && op(":")) expr(); d.add(if (op("=")) expr() else null) }; if (!op(",")) break }
        return Params(n, d, star, ks, if (only < 0) n.size else only) }

    private fun <E : Ex> at(l: Int, e: E): E { e.line = l; return e }
    private fun targets(): Ex { val l = line; val v = arrayListOf(target()); if (!isOp(",")) return v[0]; while (op(",")) { if (isKw("in")) break; v.add(target()) }; return at(l, TupEx(v)) }
    private fun target(): Ex = if (op("(")) { val r = targets(); need(")"); r } else if (op("*")) Star(postfix()) else postfix()
    private fun tuple(): Ex { val l = line; val f = starred(); if (!isOp(",")) return f; val v = arrayListOf(f); while (op(",")) { if (t.t == T.Newline || t.t == T.End || t.t == T.Op && t.s in setOf("=", ")", "]", "}", ":")) break; v.add(starred()) }; return at(l, TupEx(v)) }
    private fun starred(): Ex = if (isOp("*")) { p++; Star(orEx()) } else named()
    private fun named(): Ex { if (t.t == T.Name && t.s !in reserved && k[p + 1].t == T.Op && k[p + 1].s == ":=") { val n = name(); p++; return Walrus(n, expr()) }; return expr() }
    fun expr(): Ex { val l = line
        if (kw("yield")) return at(l, Yield(if (t.t == T.Newline || isOp(")")) null else tuple()))
        if (kw("lambda")) { val ps = params(":"); need(":"); return at(l, Lam(ps, expr())) }
        val a = orEx(); if (kw("if")) { val c = orEx(); if (!kw("else")) fail("expected 'else' in a conditional expression"); return at(l, IfEx(c, a, expr())) }; return a }
    private fun orEx(): Ex { val l = line; var a = andEx(); while (kw("or")) a = at(l, BoolOp(false, a, andEx())); return a }
    private fun andEx(): Ex { val l = line; var a = notEx(); while (kw("and")) a = at(l, BoolOp(true, a, notEx())); return a }
    private fun notEx(): Ex { val l = line; return if (kw("not")) at(l, Un("not", notEx())) else cmp() }
    private fun cmp(): Ex { val l = line; val a = bin(0); val r = ArrayList<Pair<String, Ex>>()
        while (true) { val o = when { t.t == T.Op && t.s in setOf("==", "!=", "<", ">", "<=", ">=") -> k[p++].s; isKw("in") -> { p++; "in" }; isKw("is") -> { p++; if (kw("not")) "is not" else "is" }; isKw("not") && k[p + 1].s == "in" -> { p += 2; "not in" }; else -> break }; r.add(o to bin(0)) }
        return if (r.isEmpty()) a else at(l, Cmp(a, r)) }
    private val prec = listOf(setOf("|"), setOf("^"), setOf("&"), setOf("<<", ">>"), setOf("+", "-"), setOf("*", "/", "//", "%", "@"))
    private fun bin(n: Int): Ex { if (n == prec.size) return unary(); val l = line; var a = bin(n + 1); while (t.t == T.Op && t.s in prec[n]) { val o = k[p++].s; a = at(l, Bin(o, a, bin(n + 1))) }; return a }
    private fun unary(): Ex { val l = line; return if (op("-")) at(l, Un("-", unary())) else if (op("+")) unary() else if (op("~")) at(l, Un("~", unary())) else { val a = postfix(); if (op("**")) at(l, Bin("**", a, unary())) else a } }
    private fun postfix(): Ex { var a = atom()
        while (true) { val l = line; a = if (op("(")) at(l, call(a)) else if (op("[")) { val i = subscript(); need("]"); at(l, Sub(a, i)) } else if (op(".")) at(l, Attr(a, k[p++].s)) else return a } }
    private fun call(f: Ex): Ex { val a = ArrayList<Ex>(); val kws = ArrayList<Pair<String?, Ex>>()
        while (!isOp(")")) { if (op("**")) kws.add(null to expr()) else if (op("*")) a.add(Star(expr())) else if (t.t == T.Name && k[p + 1].t == T.Op && k[p + 1].s == "=") { val n = name(); p++; kws.add(n to expr()) } else { val e = named(); a.add(if (isKw("for")) comp('g', e, null) else e) }; if (!op(",")) break }
        need(")"); return CallEx(f, a, kws) }
    private fun subscript(): Ex { val l = line; val first = sliceOne(); if (!isOp(",")) return first; val v = arrayListOf(first); while (op(",")) { if (isOp("]")) break; v.add(sliceOne()) }; return at(l, TupEx(v)) }
    private fun sliceOne(): Ex { val l = line; val a = if (isOp(":")) null else expr(); if (!op(":")) return a!!; val b = if (isOp(":") || isOp("]") || isOp(",")) null else expr(); val c = if (op(":")) { if (isOp("]")) null else expr() } else null; return at(l, SliceEx(a, b, c)) }
    private fun comp(kind: Char, key: Ex, v: Ex?): Ex { val l = line; val fs = ArrayList<CompFor>(); while (kw("for")) { val tg = targets(); if (!kw("in")) fail("expected 'in'"); val it = orEx(); val cs = ArrayList<Ex>(); while (kw("if")) cs.add(orEx()); fs.add(CompFor(tg, it, cs)) }; return at(l, Comp(kind, key, v, fs)) }
    private fun atom(): Ex { val l = line; val c = t
        return at(l, when {
            c.t == T.Num -> { p++; Lit(c.v) }
            c.t == T.Str || c.t == T.FStr -> strings()
            op("(") -> { if (op(")")) TupEx(emptyList()) else { val e = if (isKw("yield")) expr() else tuple(); val r = if (isKw("for")) comp('g', e, null) else e; need(")"); return r } }
            op("[") -> { val v = ArrayList<Ex>(); if (!isOp("]")) { val f = starred(); if (isKw("for")) { val r = comp('l', f, null); need("]"); return r }; v.add(f); while (op(",")) { if (isOp("]")) break; v.add(starred()) } }; need("]"); ListEx(v) }
            op("{") -> braces()
            c.t == T.Name && c.s == "None" -> { p++; Lit(null) }; c.t == T.Name && c.s == "True" -> { p++; Lit(true) }; c.t == T.Name && c.s == "False" -> { p++; Lit(false) }
            c.t == T.Name && c.s !in reserved -> { p++; Nm(c.s) }
            op("...") -> Lit(null)
            else -> fail("invalid syntax: did not expect ${show()} here")
        }) }
    private fun strings(): Ex { val parts = ArrayList<Any>(); var f = false
        while (t.t == T.Str || t.t == T.FStr) { val c = k[p++]; if (c.t == T.Str) parts.add(c.s) else { f = true; @Suppress("UNCHECKED_CAST") parts.addAll(fparts(c.v as List<Any>, c.line)) } }
        return if (f) FStr(parts) else Lit(parts.joinToString("")) }
    private fun fparts(v: List<Any>, l: Int): List<Any> = v.map { x -> if (x is Triple<*, *, *>) { val spec = x.second as String
        val s = if (spec.isEmpty()) null else if ('{' in spec) FStr(Regex("""\{([^}]*)}|[^{]+""").findAll(spec).map { m -> if (m.value[0] == '{') FPart(PyParser(m.groupValues[1], l - 1).single(), null, "") else m.value }.toList()) else FStr(listOf(spec))
        FPart(PyParser((x.first as String).trim(), l - 1).single(), s, x.third as String) } else x }
    private fun braces(): Ex { if (op("}")) return DictEx(emptyList())
        if (op("**")) { val v = arrayListOf<Pair<Ex?, Ex>>(null to orEx()); while (op(",")) { if (isOp("}")) break; v.add(entry()) }; need("}"); return DictEx(v) }
        val a = starred()
        if (op(":")) { val b = expr(); if (isKw("for")) { val r = comp('d', a, b); need("}"); return r }; val v = arrayListOf<Pair<Ex?, Ex>>(a to b); while (op(",")) { if (isOp("}")) break; v.add(entry()) }; need("}"); return DictEx(v) }
        if (isKw("for")) { val r = comp('s', a, null); need("}"); return r }
        val v = arrayListOf(a); while (op(",")) { if (isOp("}")) break; v.add(starred()) }; need("}"); return SetEx(v) }
    private fun entry(): Pair<Ex?, Ex> { if (op("**")) return null to orEx(); val a = expr(); need(":"); return a to expr() }
}
