package id.struku.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class RupiahTest {
    @Test fun format() {
        assertEquals("Rp87.400", Rupiah.format(87_400))
        assertEquals("Rp1,52 jt", Rupiah.short(1_520_000))
        assertEquals("Rp378 rb", Rupiah.short(378_000))
    }
}
