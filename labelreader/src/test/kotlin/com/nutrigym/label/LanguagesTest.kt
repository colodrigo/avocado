package com.nutrigym.label

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LanguagesTest {
    @AfterTest fun back() = Lexicon.useAll()

    private val order = listOf(Tag.ENERGY, Tag.FAT, Tag.SAT, Tag.CARB, Tag.SUGAR, Tag.FIBER, Tag.PROTEIN, Tag.SALT)
    /** Energy, fat, saturates, carbohydrate, sugars, fibre, protein and salt as printed. */
    private val printed = mapOf(
        "es" to "energético grasas saturadas hidratos azúcares fibra proteínas sal",
        "pt" to "energético gorduras saturadas carboidratos açúcares fibras proteínas sal",
        "no" to "energi fett mettede karbohydrater sukkerarter kostfiber protein salt",
        "sv" to "energi fett mättat kolhydrater sockerarter fibrer protein salt",
        "da" to "energi fedt mættede kulhydrat sukkerarter kostfibre protein salt",
        "fi" to "energia rasvaa tyydyttynyttä hiilihydraattia sokereita ravintokuitua proteiinia suolaa",
        "pl" to "energetyczna tłuszcz nasycone węglowodany cukry błonnik białko sól",
        "cs" to "energie tuky nasycené sacharidy cukry vláknina bílkoviny sůl",
        "ro" to "energetică grăsimi saturați glucide zaharuri fibre proteine sare",
        "hu" to "energia zsír telített szénhidrát cukrok rost fehérje só",
        "hr" to "energija masti zasićene ugljikohidrati šećeri vlakna bjelančevine sol",
        "tr" to "enerji yağ doymuş karbonhidrat şekerler lif protein tuz",
        "de" to "Brennwert Fett gesättigte Kohlenhydrate Zucker Ballaststoffe Eiweiß Salz",
        "fr" to "énergie graisses saturés glucides sucres fibres protéines sel",
        "it" to "energia grassi saturi carboidrati zuccheri fibre proteine sale",
        "nl" to "energie vetten verzadigde koolhydraten suikers vezels eiwitten zout",
        "en" to "energy fat saturates carbohydrate sugars fibre protein salt",
        "ca" to "energètic greixos saturats hidrats sucres fibra proteïnes sal",
    )

    @Test fun everyDictionaryIsRight() { for (id in Lexicon.IDS) assertNotNull(Lexicon.inside(id), id) }

    @Test fun wordsAlone() { for ((id, l) in printed) { Lexicon.use(listOf(Lexicon.inside(id)!!)); assertEquals(order, l.split(' ').map(Lexicon::tag), id) } }

    @Test fun wordsWithAllLanguagesTogether() { Lexicon.useAll(); for ((id, l) in printed) assertEquals(order, l.split(' ').map(Lexicon::tag), id) }

    @Test fun onlyTheLanguagesInUse() {
        Lexicon.use(listOf(Lexicon.inside("es")!!)); assertNull(Lexicon.tag("sukkerarter"))
        Lexicon.use(listOf(Lexicon.inside("es")!!, Lexicon.inside("no")!!)); assertEquals(Tag.SUGAR, Lexicon.tag("sukkerarter")); assertEquals(Tag.SUGAR, Lexicon.tag("azúcares"))
    }

    @Test fun filesOfOthers() {
        val good = "name: Íslenska\nenergy: orka\nfat: fita\nsaturated: mettuð\ncarbohydrate: kolvetni\nsugar: sykurtegundir\nprotein: prótein\nsalt: salt\n"
        assertEquals("Íslenska", Dictionary.parse("is", "\uFEFF# nota\r\n" + good.replace("\n", "\r\n")).name)
        assertTrue("sal" !in assertFailsWith<IllegalArgumentException> { Dictionary.parse("x", good.replace("fat: fita\n", "")) }.message!!)
        for (bad in listOf("", "hola", "{\"a\": 1}", good.replace("name: Íslenska\n", ""), good + "#".repeat(70_000))) assertFailsWith<IllegalArgumentException>(bad.take(20)) { Dictionary.parse("x", bad) }
    }
}
