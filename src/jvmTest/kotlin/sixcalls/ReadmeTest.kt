package sixcalls

import java.io.File
import kotlin.test.*

/** The README points judges at exact lines. When code moves, this fails until the README follows. */
class ReadmeTest {
    private val text = File("README.md").readText()

    @Test
    fun everyLinkedLineHoldsWhatTheReadmeSays() {
        val links = Regex("""\[`([^`]+)`]\(([^)#]+)#L(\d+)\)""").findAll(text).toList()
        assertTrue(links.size >= 15, "only ${links.size} line links found")
        for (link in links) {
            val (words, path, number) = link.destructured
            val line = File(path).readLines().getOrNull(number.toInt() - 1)
            assertTrue(line != null && words in line, "$path line $number should contain \"$words\", but is: $line")
        }
    }

    @Test
    fun everyLinkedFileExists() {
        for (link in Regex("""]\(([^)#:]+)\)""").findAll(text)) assertTrue(
            File(link.groupValues[1]).exists(),
            link.groupValues[1]
        )
    }
}
