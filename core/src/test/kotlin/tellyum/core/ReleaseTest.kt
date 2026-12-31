package tellyum.core

import org.junit.Assert.*
import org.junit.Test

class ReleaseTest {
    private val from = "https://github.com/vikramma27/tellyum/releases/"; private val sum = "a".repeat(64)
    private fun text(code: Any = 4, name: String = "1.3.0", size: Any = 1000, sha: String = sum, url: String = from + "download/v1.3.0/tellyum.apk", more: String = "") = """{"code":$code,"name":"$name","size":$size,"sha256":"$sha","url":"$url"$more}"""
    @Test fun aGoodOneIsRead() { val r = Releases.read(text(more = ""","minSdk":29,"later":{"x":1},"news":{"en":["One"],"ta":["ஒன்று"]}"""), from)!!; assertEquals(4, r.code); assertEquals(listOf("One"), r.news(false)); assertEquals(listOf("ஒன்று"), r.news(true)); assertEquals(listOf("One"), r.copy(news = mapOf("en" to listOf("One"))).news(true)); assertTrue(Releases.read(text(), from)!!.news(true).isEmpty()) }
    @Test fun nothingOddIsLetIn() { for (t in listOf("", "<html>", "[]", text(code = 0), text(code = -3), text(name = "../x"), text(name = ""), text(size = 0), text(size = 900_000_000), text(sha = "xyz"), text(sha = sum.uppercase()), text(url = "http://github.com/vikramma27/tellyum/releases/x.apk"), text(url = "https://example.org/x.apk"), text(url = "https://github.com/vikramma27/tellyum/releases/../../other/x.apk"), text(url = "https://github.com/vikramma27/tellyum/releases.evil.org/x"))) assertNull(t, Releases.read(t, from)); assertNull("a build without updates", Releases.read(text(), "")) }
    @Test fun whatFits() { val r = Releases.read(text(more = ""","minSdk":30"""), from)!!; assertEquals(Releases.Fit.NEW, Releases.fit(r, 3, 34)); assertEquals(Releases.Fit.SAME, Releases.fit(r, 4, 34)); assertEquals(Releases.Fit.OLD, Releases.fit(r, 5, 34)); assertEquals(Releases.Fit.PHONE_TOO_OLD, Releases.fit(r, 3, 29)) }
    @Test fun longNewsAreCut() { val r = Releases.read(text(more = ""","news":{"en":[${List(40) { "\"" + "x".repeat(900) + "\"" }.joinToString()}]}"""), from)!!; assertEquals(12, r.news(false).size); assertEquals(300, r.news(false)[0].length) }
}
