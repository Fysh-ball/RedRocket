package site.fysh.redrocket.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** A reply arrives as +CC...; the contact is usually saved in domestic format. Both must match. */
class NormalizePhoneTest {

    private fun same(region: String, vararg spellings: String) = spellings.forEach {
        assertEquals("$region: $it", normalizePhone(spellings[0], region), normalizePhone(it, region))
    }

    @Test
    fun `domestic and international spellings match`() {
        same("US", "+1 555 123 4567", "(555) 123-4567", "15551234567")
        same("GB", "+44 7700 900123", "07700 900123")
        same("AU", "+61 412 345 678", "0412 345 678")
        same("FR", "+33 6 12 34 56 78", "06 12 34 56 78", "0033612345678", "+33 (0)6 12 34 56 78")
        same("DE", "+49 151 23456789", "0151 23456789")
        same("ES", "+34 612 345 678", "612 345 678")
        same("IT", "+39 333 1234567", "333 1234567")
        same("RU", "+7 912 345 67 89", "8 912 345 67 89", "912 345 67 89")
        same("UA", "+380 50 123 4567", "050 123 4567")
        same("HU", "+36 20 123 4567", "06 20 123 4567")
    }

    @Test
    fun `different numbers stay different`() {
        assertNotEquals(normalizePhone("0612345678", "FR"), normalizePhone("0612345679", "FR"))
        assertNotEquals(normalizePhone("+33612345678", "FR"), normalizePhone("+49612345678", "FR"))
    }
}
