package com.polka.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class VoiceCommandParserTest {
    @Test
    fun milkSpeechVariantsBecomeOneItem() {
        listOf("молоко", "молока", "молоки", "молокоф", "мылоко").forEach { spoken ->
            val parsed = VoiceCommandParser.parseAddCommand("добавь один литр $spoken в холодильник")
            assertNotNull("Не распознано: $spoken", parsed)
            assertEquals("молоко", parsed!!.itemName)
            assertEquals("литр", parsed.unit)
        }
    }

    @Test
    fun potatoSynonymsBecomeOneItem() {
        listOf("картошка", "картофель", "картофан").forEach { spoken ->
            val parsed = VoiceCommandParser.parseAddCommand("добавь два килограмма $spoken в гараж")
            assertNotNull("Не распознано: $spoken", parsed)
            assertEquals("картофель", parsed!!.itemName)
        }
    }

    @Test
    fun breadInflectionsBecomeOneItem() {
        listOf("хлеб", "хлеба", "хлебушек").forEach { spoken ->
            val parsed = VoiceCommandParser.parseAddCommand("добавь $spoken в холодильник")
            assertNotNull(parsed)
            assertEquals("хлеб", parsed!!.itemName)
        }
    }

    @Test
    fun queryUsesSameCanonicalNameAsAdd() {
        val added = VoiceCommandParser.parseAddCommand("добавь один литр молокоф в холодильник")
        val queried = VoiceCommandParser.parseAddCommand("сколько мылоко осталось")
        assertNotNull(added)
        assertNotNull(queried)
        assertEquals(added!!.itemName, queried!!.itemName)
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
    fun shoppingListCommandKeepsCanonicalName() {
        val parsed = VoiceCommandParser.parseAddCommand("добавь две упаковки батареек в список покупок")
        assertNotNull(parsed)
        assertEquals("SHOPPING", parsed!!.action)
        assertEquals("батарейки", parsed.itemName)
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
        assertEquals("картофель", parsed.itemName)
    }

    @Test
    fun unrelatedWordsAreNotForcedIntoKnownItems() {
        assertEquals("молоток", VoiceCommandParser.normalizeItemName("молоток"))
    }
}
