package dev.flowtap.engine

/** Kleine Textwerkzeuge fuer OCR-Ergebnisse */
object Txt {
    /** Klein, nur Buchstaben und Ziffern: macht OCR-Zeilen vergleichbar */
    fun norm(t: String) = t.lowercase().filter { it.isLetterOrDigit() }

    fun lev(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length)
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        return d[a.length][b.length]
    }

    /** Text enthaelt den Namen - auch mit 1-2 OCR-Tippfehlern (z.B. "Kupferohringe") */
    fun fuzzyHas(t: String, key: String): Boolean {
        if (t.contains(key)) return true
        if (key.length < 6) return false
        val tol = if (key.length >= 10) 2 else 1
        for (len in key.length - tol..key.length + tol) {
            if (len <= 0 || len > t.length) continue
            for (i in 0..t.length - len) if (lev(t.substring(i, i + len), key) <= tol) return true
        }
        return false
    }

}
