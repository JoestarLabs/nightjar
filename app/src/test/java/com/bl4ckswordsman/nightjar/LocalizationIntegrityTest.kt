package com.bl4ckswordsman.nightjar

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * Automated XML integrity checks across `values/strings.xml` and every localized
 * `strings.xml` catalog to catch missing/orphan keys, non-translatable leaks,
 * broken format placeholders, and incomplete plural blocks before shipping human
 * or AI translations.
 */
class LocalizationIntegrityTest {

    private data class Catalog(
        val translatableStrings: Map<String, String>,
        val nonTranslatableStrings: Set<String>,
        val plurals: Map<String, Map<String, String>>,
    )

    private val placeholderRegex = Regex("""%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[a-zA-Z]""")

    private val resDir: File by lazy {
        listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
    }

    private val expectedNonDefaultLocales = setOf(
        "b+zh+Hans",
        "de",
        "es",
        "fr",
        "pt",
        "ru",
        "sv",
    )

    @Test
    fun allExpectedLocalesExist() {
        val discovered = discoverTranslationFiles().keys
        assertTrue(
            "Missing expected locale directories: ${expectedNonDefaultLocales - discovered}",
            discovered.containsAll(expectedNonDefaultLocales),
        )
    }

    @Test
    fun allTranslationsMatchDefaultCatalogIntegrity() {
        val defaultCatalog = parseCatalog(File(resDir, "values/strings.xml"))
        val translations = discoverTranslationFiles()
        assertTrue("Expected at least one translation file", translations.isNotEmpty())

        val errors = mutableListOf<String>()

        for ((locale, file) in translations.toSortedMap()) {
            val catalog = parseCatalog(file)

            // 1. No non-translatable strings duplicated into translation files
            val leakedNonTranslatable =
                (catalog.translatableStrings.keys + catalog.nonTranslatableStrings)
                    .intersect(defaultCatalog.nonTranslatableStrings)
            if (leakedNonTranslatable.isNotEmpty()) {
                errors += "[$locale] contains translatable=\"false\" keys: $leakedNonTranslatable"
            }

            // 2. String key parity
            val missingStrings = defaultCatalog.translatableStrings.keys - catalog.translatableStrings.keys
            if (missingStrings.isNotEmpty()) {
                errors += "[$locale] missing <string> keys: $missingStrings"
            }
            val extraStrings = catalog.translatableStrings.keys - defaultCatalog.translatableStrings.keys
            if (extraStrings.isNotEmpty()) {
                errors += "[$locale] extra/orphan <string> keys: $extraStrings"
            }

            // 3. String format specifier parity
            for ((key, defaultValue) in defaultCatalog.translatableStrings) {
                val translatedValue = catalog.translatableStrings[key] ?: continue
                if (translatedValue.isBlank()) {
                    errors += "[$locale] blank <string name=\"$key\">"
                    continue
                }
                val expectedPlaceholders = extractPlaceholders(defaultValue)
                val actualPlaceholders = extractPlaceholders(translatedValue)
                if (expectedPlaceholders != actualPlaceholders) {
                    errors += "[$locale] <string name=\"$key\"> placeholder mismatch: expected $expectedPlaceholders, got $actualPlaceholders"
                }
            }

            // 4. Plurals key parity, quantity=other requirement, and placeholder parity
            val missingPlurals = defaultCatalog.plurals.keys - catalog.plurals.keys
            if (missingPlurals.isNotEmpty()) {
                errors += "[$locale] missing <plurals> keys: $missingPlurals"
            }
            val extraPlurals = catalog.plurals.keys - defaultCatalog.plurals.keys
            if (extraPlurals.isNotEmpty()) {
                errors += "[$locale] extra/orphan <plurals> keys: $extraPlurals"
            }

            for ((key, defaultItems) in defaultCatalog.plurals) {
                val actualItems = catalog.plurals[key] ?: continue
                if (!actualItems.containsKey("other")) {
                    errors += "[$locale] <plurals name=\"$key\"> missing required quantity=\"other\""
                }
                val expectedPlaceholders = extractPlaceholders(defaultItems.getValue("other"))
                for ((quantity, value) in actualItems) {
                    if (value.isBlank()) {
                        errors += "[$locale] blank <plurals name=\"$key\"> quantity=\"$quantity\""
                        continue
                    }
                    val actualPlaceholders = extractPlaceholders(value)
                    if (expectedPlaceholders != actualPlaceholders) {
                        errors += "[$locale] <plurals name=\"$key\" quantity=\"$quantity\"> placeholder mismatch: expected $expectedPlaceholders, got $actualPlaceholders"
                    }
                }
            }
        }

        assertEquals(
            "Localization integrity errors:\n${errors.joinToString("\n")}",
            emptyList<String>(),
            errors,
        )
    }

    private fun discoverTranslationFiles(): Map<String, File> =
        resDir.listFiles()
            ?.filter { it.isDirectory && it.name.startsWith("values-") }
            ?.mapNotNull { dir ->
                val stringsXml = File(dir, "strings.xml")
                if (stringsXml.isFile) dir.name.removePrefix("values-") to stringsXml else null
            }
            ?.toMap()
            .orEmpty()

    private fun parseCatalog(file: File): Catalog {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        doc.documentElement.normalize()

        val translatable = mutableMapOf<String, String>()
        val nonTranslatable = mutableSetOf<String>()
        val plurals = mutableMapOf<String, Map<String, String>>()

        val stringNodes = doc.getElementsByTagName("string")
        for (i in 0 until stringNodes.length) {
            val el = stringNodes.item(i) as Element
            val name = el.getAttribute("name")
            if (el.getAttribute("translatable") == "false") {
                nonTranslatable += name
            } else {
                translatable[name] = el.textContent.trim()
            }
        }

        val pluralNodes = doc.getElementsByTagName("plurals")
        for (i in 0 until pluralNodes.length) {
            val el = pluralNodes.item(i) as Element
            val name = el.getAttribute("name")
            val items = mutableMapOf<String, String>()
            val itemNodes = el.getElementsByTagName("item")
            for (j in 0 until itemNodes.length) {
                val itemEl = itemNodes.item(j) as Element
                items[itemEl.getAttribute("quantity")] = itemEl.textContent.trim()
            }
            plurals[name] = items
        }

        return Catalog(translatable, nonTranslatable, plurals)
    }

    private fun extractPlaceholders(value: String): List<String> =
        placeholderRegex.findAll(value).map { it.value }.sorted().toList()
}
