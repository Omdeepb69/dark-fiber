package dev.darkfiber.core

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Every program in tools/pytests must print the same on the phone's Python as on CPython. */
class PyTest {
    private val root = System.getProperty("root") ?: "."
    private fun cpython(code: String): String { val f = File.createTempFile("pytest", ".py"); f.writeText(code); val p = ProcessBuilder("python3", "-I", f.path).redirectErrorStream(true).start(); val o = p.inputStream.bufferedReader().readText(); p.waitFor(); f.delete(); return o }
    @Test fun sameAsCPython() { val fails = ArrayList<String>()
        for (f in File(root, "tools/pytests").listFiles()!!.sorted()) { val want = cpython(f.readText()); val r = Py.run(f.readText()); val got = r.out + (r.error?.let { "!! $it line ${r.line}" } ?: "")
            if (want.trim() != got.trim()) { val a = want.trim().lines(); val b = got.trim().lines(); a.indices.filter { b.getOrNull(it) != a[it] }.take(12).forEach { i -> fails += "${f.name}:${i + 1}\n  want ${a[i]}\n  got  ${b.getOrNull(i)}" }; if (b.size > a.size) fails += "extra: ${b.last()}" } }
        assertTrue(fails.joinToString("\n"), fails.isEmpty()) }
    @Test fun stopsRunaways() { assertTrue(Py.run("while True:\n    pass").error!!.startsWith("Stopped")); assertTrue(Py.run("def f(n):\n    return f(n+1)\nf(0)").error!!.contains("Recursion")) }
    @Test fun errorsNameTheLine() { val r = Py.run("a = 1\nb = {}\nprint(b['x'])"); assertEquals(3, r.line); assertEquals("KeyError: 'x'", r.error); assertTrue(Py.run("x = 0\ndef f():\n    x += 1\nf()").error!!.startsWith("UnboundLocalError")); assertTrue(Py.run("if x\n  pass").error!!.startsWith("SyntaxError")) }
}
