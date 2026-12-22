package com.cosmicapex.ui.panels

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AboutTest {
    private val all = About.sections("1.2.3")
    private val text = all.joinToString("\n") { it.title + "\n" + it.paragraphs.joinToString("\n") }

    @Test fun everySectionHasText() {
        assertTrue(all.size >= 5)
        for (s in all) assertTrue(s.title, s.title.isNotBlank() && s.paragraphs.isNotEmpty() && s.paragraphs.all { it.isNotBlank() })
    }

    @Test fun showsTheVersion() = assertTrue(text.contains("Cosmic Apex v1.2.3"))

    @Test fun noEncyclopediaIsASource() {
        for (w in listOf("wikipedia", "encyclopedia", "britannica")) assertTrue(w, !text.lowercase().contains(w))
    }

    @Test fun everyPaperNamedHereIsDocumentedInSourcesMd() {
        // the working directory of a unit test is the module's (app/), the documentation is one level up
        val sources = File("../docs/SOURCES.md").readText()
        val ids = Regex("""arXiv:([a-z\-]+/\d{7}|\d{4}\.\d{4,5})""").findAll(text).map { it.groupValues[1] }.toSet()
        assertTrue(ids.size >= 10)
        for (id in ids) assertTrue("arXiv:$id is not in docs/SOURCES.md", sources.contains(id))
    }

    /** Andromeda and the heliosphere nose are not measured against the CMB, and HYG only checked the stars: it is not their source. */
    @Test fun namesEachReferenceFrameAndTheStarsCheck() {
        assertTrue(text.contains("Andromeda's approach to the Sun"))
        assertTrue(text.contains("the heliosphere nose to the gas between the stars"))
        assertTrue(text.contains("checked afterwards against the HYG database"))
        assertTrue(!text.contains("Stars: the HYG database"))
    }

    /** Review: the parts towards Virgo and away from the Local Void are not relative to the CMB, and the galaxies' sizes were checked against RC3. */
    @Test fun namesTheFramesOfTheLocalSheetsPartsAndWhereTheSizesComeFrom() {
        assertTrue(text.contains("relative to the galaxies within 3,000 km/s of recession"))
        assertTrue(text.contains("the motion relative to the CMB with those two taken out"))
        assertTrue(text.contains("RC3 catalogue's D25 diameters"))
        assertTrue(!text.contains("were not checked against their source"))
    }

    @Test fun saysWhatIsDerivedAndWhatIsSchematic() {
        for (w in listOf("derived", "schematic", "redshift space", "not measured", "has not been measured")) assertTrue(w, text.lowercase().contains(w))
    }
}
