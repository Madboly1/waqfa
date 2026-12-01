package com.madboly.waqfa

import org.json.JSONArray
import org.json.JSONObject

/** Saved spots in the Mushaf: a page mark ("وقفت هنا" in image mode) or an ayah mark (text mode). */
object Marks {
    class M(val kind: String, val page: Int, val idx: Int, val ts: Long)

    fun list(st: Store): MutableList<M> = try {
        val a = JSONArray(st.marksJson)
        (0 until a.length()).map { val o = a.getJSONObject(it); M(o.optString("kind", "page"), o.optInt("page", 1), o.optInt("idx", -1), o.optLong("ts", 0L)) }.toMutableList()
    } catch (_: Throwable) { mutableListOf() }

    fun save(st: Store, l: List<M>) {
        val a = JSONArray()
        for (m in l) a.put(JSONObject().put("kind", m.kind).put("page", m.page).put("idx", m.idx).put("ts", m.ts))
        st.marksJson = a.toString()
    }

    fun hasPage(st: Store, page: Int): Boolean = list(st).any { it.kind == "page" && it.page == page }
    fun hasAya(st: Store, idx: Int): Boolean = list(st).any { it.kind == "aya" && it.idx == idx }
    fun ayaSet(st: Store): Set<Int> = list(st).filter { it.kind == "aya" }.map { it.idx }.toSet()

    /** adds or removes the page mark; true when it was added */
    fun togglePage(st: Store, page: Int): Boolean {
        val l = list(st); val e = l.firstOrNull { it.kind == "page" && it.page == page }
        return if (e != null) { l.remove(e); save(st, l); false }
        else { l.add(0, M("page", page, -1, System.currentTimeMillis())); save(st, l); true }
    }

    /** adds or removes the ayah mark; true when it was added */
    fun toggleAya(st: Store, idx: Int, page: Int): Boolean {
        val l = list(st); val e = l.firstOrNull { it.kind == "aya" && it.idx == idx }
        return if (e != null) { l.remove(e); save(st, l); false }
        else { l.add(0, M("aya", page, idx, System.currentTimeMillis())); save(st, l); true }
    }

    fun remove(st: Store, m: M) { val l = list(st); l.removeAll { it.kind == m.kind && it.page == m.page && it.idx == m.idx }; save(st, l) }
    fun latest(st: Store): M? = list(st).maxByOrNull { it.ts }
    fun newestPage(st: Store): M? = list(st).filter { it.kind == "page" }.maxByOrNull { it.ts }
}

/** Collections he creates for his books: a name, a colour and an icon. */
object Colls {
    class C(val id: String, val name: String, val color: String, val icon: String)

    val COLORS = listOf("#0F5C4A", "#B07A2A", "#8B2E2E", "#3A6EA5", "#5A5A5A")
    val ICONS = listOf("book", "books", "mark")

    fun list(st: Store): MutableList<C> = try {
        val a = JSONArray(st.collsJson)
        (0 until a.length()).map { val o = a.getJSONObject(it); C(o.getString("id"), o.getString("name"), o.optString("color", COLORS[0]), o.optString("icon", ICONS[0])) }.toMutableList()
    } catch (_: Throwable) { mutableListOf() }

    fun save(st: Store, l: List<C>) {
        val a = JSONArray()
        for (c in l) a.put(JSONObject().put("id", c.id).put("name", c.name).put("color", c.color).put("icon", c.icon))
        st.collsJson = a.toString()
    }

    fun add(st: Store, name: String, color: String, icon: String): C {
        val c = C(System.currentTimeMillis().toString(36), name.trim().take(30), color, icon)
        val l = list(st); l.add(c); save(st, l); return c
    }

    fun byId(st: Store, id: String): C? = list(st).firstOrNull { it.id == id }
    fun remove(st: Store, id: String) {
        save(st, list(st).filter { it.id != id })
        val books = Library.list(st)
        for (b in books) if (b.coll == id) Library.setColl(st, b.id, "")
    }
}
