package id.struku.app.domain

import id.struku.app.data.BackupCodec.toDto
import id.struku.app.data.BackupCodec.toEntity
import id.struku.app.data.Source
import id.struku.app.data.TransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fitur yang tampil di video promo: langganan (Netflix/Spotify/Paylater) dan rincian item yang ikut backup. */
class VideoFeaturesTest {
    private val day = 24 * 60 * 60 * 1000L
    private val now = 1_795_800_000_000L
    private fun tx(m: String, a: Long, daysAgo: Int) =
        TransactionEntity(amount = a, merchant = m, category = "tagihan", timestamp = now - daysAgo * day, source = Source.NOTIF)

    @Test fun kindsFromMerchantName() {
        assertEquals(SubscriptionDetector.Kind.STREAMING, SubscriptionDetector.kind("NETFLIX.COM"))
        assertEquals(SubscriptionDetector.Kind.MUSIC, SubscriptionDetector.kind("Spotify"))
        assertEquals(SubscriptionDetector.Kind.PAYLATER, SubscriptionDetector.kind("Kredivo Paylater"))
        assertEquals(SubscriptionDetector.Kind.PAYLATER, SubscriptionDetector.kind("SPayLater"))
        assertEquals(SubscriptionDetector.Kind.PAYLATER, SubscriptionDetector.kind("GoPayLater cicilan"))
        assertEquals(SubscriptionDetector.Kind.OTHER, SubscriptionDetector.kind("Indomaret"))
    }

    @Test fun netflixSpotifyPaylaterDetected() {
        val l = listOf(
            tx("Netflix", 65_000, 62), tx("Netflix", 65_000, 32), tx("Netflix", 65_000, 2),
            tx("Spotify", 54_990, 31), tx("Spotify", 54_990, 1),
            tx("Kredivo Paylater", 412_500, 3),
            tx("Indomaret", 30_000, 2),
        )
        val s = SubscriptionDetector.detect(l, now)
        assertEquals(setOf("Netflix", "Spotify", "Kredivo Paylater"), s.map { it.merchant }.toSet())
        val pay = s.first { it.merchant == "Kredivo Paylater" }
        assertTrue(pay.estimated)
        assertEquals(SubscriptionDetector.Kind.PAYLATER, pay.kind)
        assertEquals(SubscriptionDetector.Kind.STREAMING, s.first { it.merchant == "Netflix" }.kind)
    }

    @Test fun oldSingleKnownPaymentIgnored() {
        assertTrue(SubscriptionDetector.detect(listOf(tx("Netflix", 65_000, 50)), now).isEmpty())
    }

    @Test fun backupKeepsItems() {
        val bill = Bill(listOf(BillItem("Es Teh", 6_000)), people = listOf("Kamu", "Dimas"))
        val t = tx("Bakso Pak Man", 6_000, 0).copy(items = ItemSplit.encode(bill))
        assertEquals(bill, ItemSplit.decode(t.toDto().toEntity().items))
    }
}
