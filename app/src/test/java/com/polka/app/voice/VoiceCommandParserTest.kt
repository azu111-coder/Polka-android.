package com.polka.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class VoiceCommandParserTest {
    @Test
    fun spokenItemWordingIsPreservedExactly() {
        val examples = listOf(
            Triple("добавь один литр молока в холодильник", "молока", "литр"),
            Triple("добавь один килограмм картохи в гараж", "картохи", "килограмм"),
            Triple("добавь десять килограмм картохи в гараж", "картохи", "килограмм"),
            Triple("добавь десяток яиц в холодильник", "яиц", "десяток")
        )
        examples.forEach { (phrase, expectedName, expectedUnit) ->
            val parsed = VoiceCommandParser.parseAddCommand(phrase)
            assertNotNull("Не распознано: $phrase", parsed)
            assertEquals(expectedName, parsed!!.itemName)
            assertEquals(expectedUnit, parsed.unit)
        }
        assertEquals(10.0, VoiceCommandParser.parseAddCommand("добавь десять килограмм картохи в гараж")!!.quantity, 0.001)
    }

    @Test
    fun spokenInflectionsAndColloquialismsAreNotCanonicalized() {
        listOf("картошка", "картофель", "картофан", "картохи", "молоки", "молокоф").forEach { spoken ->
            assertEquals(spoken, VoiceCommandParser.normalizeItemName(spoken))
        }
    }

    @Test
    fun priceIsParsedAsTotalPurchasePrice() {
        val parsed = VoiceCommandParser.parseAddCommand("добавь один литр молока за 100 рублей в холодильник")
        assertNotNull(parsed)
        assertEquals(100.0, parsed!!.totalPrice!!, 0.001)
        assertEquals("Холодильник", parsed.zone)
        assertEquals(1.0, parsed.quantity, 0.001)
    }

    @Test
    fun shoppingListCommandKeepsSpokenName() {
        val parsed = VoiceCommandParser.parseAddCommand("добавь две упаковки батареек в список покупок")
        assertNotNull(parsed)
        assertEquals("SHOPPING", parsed!!.action)
        assertEquals("батареек", parsed.itemName)
        assertEquals(2.0, parsed.quantity, 0.001)
    }

    @Test
    fun consumeCommandParsesZoneAndQuantity() {
        val parsed = VoiceCommandParser.parseAddCommand("спиши две упаковки батареек в гараже")
        assertNotNull(parsed)
        assertEquals("CONSUME", parsed!!.action)
        assertEquals("Гараж", parsed.sourceZone)
        assertEquals(2.0, parsed.quantity, 0.001)
    }

    @Test
    fun transferCommandParsesBothZones() {
        val parsed = VoiceCommandParser.parseAddCommand("перенеси два килограмма картофана из гаража в холодильник")
        assertNotNull(parsed)
        assertEquals("TRANSFER", parsed!!.action)
        assertEquals("Гараж", parsed.sourceZone)
        assertEquals("Холодильник", parsed.destinationZone)
        assertEquals("картофана", parsed.itemName)
    }

    @Test
    fun unrelatedWordsAreNotForcedIntoKnownItems() {
        assertEquals("молоток", VoiceCommandParser.normalizeItemName("молоток"))
    }
}
