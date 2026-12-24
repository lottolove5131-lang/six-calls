package sixcalls

import kotlinx.browser.document
import org.w3c.dom.CanvasRenderingContext2D
import org.w3c.dom.HTMLAnchorElement
import org.w3c.dom.HTMLCanvasElement

fun saveShareCard(report: Report, records: List<RoundRecord>) {
    val canvas = document.createElement("canvas") as HTMLCanvasElement
    canvas.width = 1200
    canvas.height = 630
    val pen = canvas.getContext("2d") as CanvasRenderingContext2D
    fun write(value: String, size: Int, x: Double, y: Double, color: String) {
        pen.font = "700 ${size}px 'Barlow Condensed', 'Arial Narrow', sans-serif"
        pen.fillStyle = color
        pen.fillText(value, x, y)
    }
    pen.fillStyle = "#14263D"
    pen.fillRect(0.0, 0.0, 1200.0, 630.0)
    write("Six Calls", 44, 60.0, 84.0, "#FFFFFF")
    write("${report.rating}", 260, 52.0, 320.0, "#FFC629")
    write(report.style.name, 76, 60.0, 410.0, "#FFFFFF")
    write(report.style.evidence, 36, 60.0, 460.0, "#D5E0E7")
    records.forEachIndexed { round, record ->
        val x = 60.0 + round * 182
        pen.fillStyle = if (record.outcome.taken) "#1551C4" else "#C8321F"
        pen.fillRect(x, 500.0, 170.0, 76.0)
        write(if (record.outcome.taken) "+${record.outcome.points}" else "Held", 44, x + 18, 553.0, "#FFFFFF")
    }
    val link = document.createElement("a") as HTMLAnchorElement
    link.download = "six-calls-${report.rating}.png"
    link.href = canvas.toDataURL("image/png")
    link.click()
}
