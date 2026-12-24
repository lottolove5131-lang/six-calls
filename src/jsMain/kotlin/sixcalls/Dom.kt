package sixcalls

import kotlinx.browser.document
import org.w3c.dom.Element
import org.w3c.dom.HTMLElement

fun el(id: String) = document.getElementById(id) as HTMLElement

fun make(tag: String, value: String = "", style: String = ""): HTMLElement =
    (document.createElement(tag) as HTMLElement).also {
        it.textContent = value
        if (style.isNotEmpty()) it.className = style
    }

/** Touches the page only when the words change, so it can be called on every frame. */
fun say(id: String, value: String) {
    val element = el(id)
    if (element.textContent != value) element.textContent = value
}

fun fillPips(list: Element, session: Session) {
    list.textContent = ""
    repeat(ROUNDS) { round ->
        val record = session.records.getOrNull(round)
        list.appendChild(
            when {
                record == null -> make("li", "${round + 1}", if (round == session.state.round) "now" else "")
                record.outcome.taken -> make("li", "✓", "won")
                else -> make("li", "✕", "lost")
            },
        )
    }
}

private fun counted(times: Int, what: String) = if (times == 0) "" else if (times == 1) "1 $what" else "$times ${what}s"

fun fillTop(list: Element, fresh: Entry? = null) {
    list.textContent = ""
    val entries = Store.today()
    if (entries.isEmpty()) list.appendChild(make("li", "No scores yet today. Set the first one.", "none"))
    entries.forEachIndexed { index, entry ->
        val row = make("li", style = if (entry == fresh) "fresh" else "")
        row.append(
            make("span", "${index + 1}"),
            make("span", entry.name),
            make("span", "${entry.rating}"),
            make(
                "small",
                listOf(counted(entry.stops, "stop"), counted(entry.detours, "detour")).filter { it.isNotEmpty() }
                    .joinToString()
            )
        )
        list.appendChild(row)
    }
}
