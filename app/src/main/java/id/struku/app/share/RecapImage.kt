package id.struku.app.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import id.struku.app.R
import id.struku.app.domain.Categories
import id.struku.app.domain.Dates
import id.struku.app.domain.Rupiah
import id.struku.app.domain.Wrapped
import java.io.File

/**
 * Kartu "Rekap <bulan>" ukuran story (1080×1920) bergaya Kawung, digambar langsung ke Bitmap
 * supaya hasilnya sama di semua HP. Hanya angka ringkasan yang ikut, tanpa daftar transaksi.
 */
object RecapImage {
    const val W = 1080
    const val H = 1920

    private const val INK = 0xFF1D2A5C.toInt()
    private const val MOTIF = 0xFF34437A.toInt()
    private const val SURFACE = 0xFFFFFAF0.toInt()
    private const val ON_INK2 = 0xFFC9CCE0.toInt()
    private const val PEN = 0xFF9A4F24.toInt()
    private const val PEN_BG = 0xFFF2E0CE.toInt()
    private const val STABILO = 0xFFF3CD5A.toInt()
    private const val INK2 = 0xFF5A5C70.toInt()
    private const val RULE = 0xFFE6D9BF.toInt()
    private const val FILL = 0xFFECDFC6.toInt()

    fun render(context: Context, r: Wrapped.Recap): Bitmap {
        val serif = font(context, R.font.fraunces_extrabold)
        val serifSemi = font(context, R.font.fraunces_semibold)
        val sans = font(context, R.font.plus_jakarta_sans)
        val sansBold = weight(sans, 700)
        val sansMed = weight(sans, 500)

        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(INK)
        kawung(c, MOTIF, 96f, 3f)

        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Kepala: merek dan judul bulan.
        p.color = STABILO; p.typeface = sansBold; p.textSize = 34f; p.letterSpacing = .04f
        c.drawText("StruKu", 90f, 170f, p)
        p.letterSpacing = 0f
        p.color = ON_INK2; p.typeface = sansMed; p.textSize = 40f
        c.drawText("Rekap bulanan", 90f, 262f, p)
        p.color = SURFACE; p.typeface = serif; p.textSize = 128f
        c.drawText(fit("Rekap ${Dates.month(r.monthTs)}", p, W - 180f), 84f, 400f, p)

        // Kartu gading.
        val card = RectF(70f, 480f, W - 70f, 1620f)
        p.color = SURFACE
        c.drawRoundRect(card, 56f, 56f, p)
        val left = card.left + 70f
        val right = card.right - 70f
        var y = card.top + 120f

        label(c, p, sansBold, "Bulan ini kamu adalah", left, y)
        y += 100f
        p.color = INK; p.typeface = serif; p.textSize = 92f
        c.drawText(fit(Wrapped.persona(r), p, right - left), left, y, p)

        y += 70f
        rule(c, p, left, right, y)
        y += 100f
        label(c, p, sansBold, "Total pengeluaran", left, y)
        y += 110f
        p.color = INK; p.typeface = serif; p.textSize = 112f
        c.drawText(fit(Rupiah.format(r.total), p, right - left), left, y, p)
        y += 64f
        p.color = INK2; p.typeface = sansMed; p.textSize = 38f
        val trend = r.vsLastMonthPct?.let { if (it >= 0) "Naik $it% dari bulan lalu" else "Turun ${-it}% dari bulan lalu" }
        c.drawText(fit("${r.count} transaksi · ${r.activeDays} hari aktif" + (trend?.let { " · $it" } ?: ""), p, right - left), left, y, p)

        y += 70f
        rule(c, p, left, right, y)
        y += 100f
        label(c, p, sansBold, "Paling sering ke", left, y)
        y += 112f
        val fav = r.topMerchant ?: "-"
        val times = if (r.topMerchant != null) " ${r.topMerchantCount}×" else ""
        p.typeface = serif; p.textSize = 96f
        val timesW = if (times.isEmpty()) 0f else p.measureText(times)
        p.color = INK
        val favText = fit(fav, p, right - left - timesW - 20f)
        c.drawText(favText, left, y, p)
        if (times.isNotEmpty()) {
            val x = left + p.measureText(favText) + 20f
            // Sorotan kunyit di belakang angka, seperti stabilo di struk.
            p.color = STABILO
            c.drawRoundRect(RectF(x - 8f, y - 82f, x + timesW + 8f, y + 18f), 18f, 18f, p)
            p.color = INK
            c.drawText(times.trim(), x + p.measureText(" ") / 2, y, p)
        }
        y += 60f
        p.color = INK2; p.typeface = sansMed; p.textSize = 38f
        c.drawText(fit("Total ${Rupiah.format(r.topMerchantAmount)}", p, right - left), left, y, p)

        y += 70f
        rule(c, p, left, right, y)
        y += 96f
        label(c, p, sansBold, "Uangnya ke mana", left, y)
        y += 50f
        val total = r.total.coerceAtLeast(1)
        r.byCategory.take(3).forEach { (cat, sum) ->
            val cc = Categories.byId(cat)
            y += 66f
            p.color = INK; p.typeface = sansBold; p.textSize = 36f
            c.drawText(fit(cc.label, p, 300f), left, y, p)
            val barL = left + 320f
            val barR = right - 110f
            p.color = FILL
            c.drawRoundRect(RectF(barL, y - 28f, barR, y), 14f, 14f, p)
            p.color = cc.color.toArgbInt()
            val f = (sum.toFloat() / total).coerceIn(0.02f, 1f)
            c.drawRoundRect(RectF(barL, y - 28f, barL + (barR - barL) * f, y), 14f, 14f, p)
            p.color = INK; p.typeface = sansBold
            val pct = "${sum * 100 / total}%"
            c.drawText(pct, right - p.measureText(pct), y, p)
        }

        // Kaki kartu: motif kecil dan janji privasi.
        p.color = PEN_BG
        c.drawRoundRect(RectF(card.left, card.bottom - 120f, card.right, card.bottom), 56f, 56f, p)
        c.drawRect(RectF(card.left, card.bottom - 120f, card.right, card.bottom - 60f), p)
        mark(c, PEN, left + 22f, card.bottom - 60f, 44f)
        p.color = PEN; p.typeface = sansBold; p.textSize = 34f
        c.drawText("Dihitung di HP, tanpa login bank", left + 70f, card.bottom - 48f, p)

        // Penutup.
        p.color = SURFACE; p.typeface = serifSemi; p.textSize = 56f
        val tag = "Belanja santai, catatan beres."
        c.drawText(tag, (W - p.measureText(tag)) / 2, 1760f, p)
        p.color = ON_INK2; p.typeface = sansMed; p.textSize = 32f
        val app = "Dicatat dengan StruKu"
        c.drawText(app, (W - p.measureText(app)) / 2, 1830f, p)
        return bmp
    }

    /** Simpan ke cache lalu buka lembar bagikan (Instagram/WhatsApp story, dsb.). */
    fun share(context: Context, r: Wrapped.Recap) {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "rekap-${Dates.monthKey(r.monthTs)}.png")
        val bmp = render(context, r)
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "Rekap ${Dates.month(r.monthTs)}-ku di StruKu")
            clipData = ClipData.newRawUri("rekap", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(send, "Bagikan ke story").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    }

    private fun font(context: Context, id: Int): Typeface =
        runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.DEFAULT

    private fun weight(t: Typeface, w: Int): Typeface =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) Typeface.create(t, w, false)
        else Typeface.create(t, if (w >= 600) Typeface.BOLD else Typeface.NORMAL)

    private fun label(c: Canvas, p: Paint, tf: Typeface, text: String, x: Float, y: Float) {
        p.color = PEN; p.typeface = tf; p.textSize = 34f
        c.drawText(text, x, y, p)
    }

    private fun rule(c: Canvas, p: Paint, l: Float, r: Float, y: Float) {
        p.color = RULE
        c.drawRect(l, y, r, y + 3f, p)
    }

    private fun fit(text: String, p: Paint, width: Float): String =
        TextUtils.ellipsize(text, android.text.TextPaint(p), width, TextUtils.TruncateAt.END).toString()

    private fun androidx.compose.ui.graphics.Color.toArgbInt(): Int =
        android.graphics.Color.argb((alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt())

    /** Pola kawung yang sama dengan latar di aplikasi. */
    private fun kawung(c: Canvas, color: Int, cell: Float, stroke: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = stroke }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val rx = cell * .16f
        val ry = cell * .225f
        val cols = (W / cell).toInt() + 2
        val rows = (H / cell).toInt() + 2
        for (r in -1 until rows) for (col in -1 until cols) {
            val cx = col * cell + cell / 2
            val cy = r * cell + cell / 2
            c.drawOval(RectF(cx - rx, cy - cell / 2 + .02f * cell, cx + rx, cy - cell / 2 + .02f * cell + ry * 2), p)
            c.drawOval(RectF(cx - rx, cy + cell / 2 - ry * 2 - .02f * cell, cx + rx, cy + cell / 2 - .02f * cell), p)
            c.drawOval(RectF(cx - cell / 2 + .02f * cell, cy - rx, cx - cell / 2 + .02f * cell + ry * 2, cy + rx), p)
            c.drawOval(RectF(cx + cell / 2 - ry * 2 - .02f * cell, cy - rx, cx + cell / 2 - .02f * cell, cy + rx), p)
            c.drawCircle(cx, cy, stroke * 1.2f, dot)
        }
    }

    private fun mark(c: Canvas, color: Int, cx: Float, cy: Float, size: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = 4f }
        val rx = size * .17f; val ry = size * .24f
        val l = cx - size / 2; val t = cy - size / 2
        c.drawOval(RectF(cx - rx, t, cx + rx, t + ry * 2), p)
        c.drawOval(RectF(cx - rx, t + size - ry * 2, cx + rx, t + size), p)
        c.drawOval(RectF(l, cy - rx, l + ry * 2, cy + rx), p)
        c.drawOval(RectF(l + size - ry * 2, cy - rx, l + size, cy + rx), p)
    }
}
