package id.struku.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.sp
import id.struku.app.R

/**
 * Bahasa desain "Kawung": hangat dan khas Indonesia, diambil dari batik kawung dan pewarna soga.
 * - Latar gading, kartu krem terang bersudut lembut, kepala layar berwarna nila dengan pola kawung samar.
 * - Nila untuk teks dan tombol utama; cokelat soga untuk hal yang bisa diketuk dan pilihan aktif.
 * - Kunyit untuk menyorot kolom yang perlu dicek; hijau daun untuk yang beres; merah bata untuk lewat batas.
 * - Judul dan nominal besar memakai huruf serif Fraunces; teks antarmuka Plus Jakarta Sans.
 * Nama token tetap (Ink, Pen, Stabilo, ...) supaya semua layar memakai satu sumber warna.
 */
object Sk {
    /** Latar layar: gading. */
    val Paper = Color(0xFFF6EFE0)
    /** Kartu dan lembar: krem terang. */
    val Surface = Color(0xFFFFFAF0)
    /** Isian halus: trek meter, latar ikon, tombol nonaktif. */
    val Fill = Color(0xFFECDFC6)
    /** Nila: teks utama, tombol utama, kepala layar (kontras 11,9:1 di atas gading). */
    val Ink = Color(0xFF1D2A5C)
    /** Teks sekunder (5,7:1 di atas gading). */
    val Ink2 = Color(0xFF5A5C70)
    /** Placeholder, hanya di atas Surface (4,7:1). */
    val Ink3 = Color(0xFF6F7082)
    /** Garis rambut kartu. */
    val Rule = Color(0xFFE6D9BF)
    /** Garis tegas: input, tombol sekunder. */
    val RuleStrong = Color(0xFFC9B892)
    /** Cokelat soga: tautan, tab aktif, tombol Scan (5,2:1 di atas gading). */
    val Pen = Color(0xFF9A4F24)
    val PenBg = Color(0xFFF2E0CE)
    /** Hijau daun: terkonfirmasi, pemasukan, aman. */
    val Paid = Color(0xFF2F6B47)
    val PaidBg = Color(0xFFDDEBDD)
    /** Kunyit: sorotan kolom yang perlu dicek. Teks di atasnya tetap nila. */
    val Stabilo = Color(0xFFF3CD5A)
    val Amber = Color(0xFF8A5A00)
    val AmberBg = Color(0xFFF8E9C4)
    /** Merah bata: lewat anggaran, hapus. */
    val Red = Color(0xFFA8322A)
    val RedBg = Color(0xFFF5DDD6)
    /** Teks sekunder di atas nila (8,6:1). */
    val OnInk2 = Color(0xFFC9CCE0)
    /** Pola kawung di atas nila. */
    val Motif = Color(0xFF34437A)
    /** Layar kamera: nila sangat gelap agar pratinjau jelas. */
    val Camera = Color(0xFF141D44)
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun jakarta(weight: Int) = Font(
    R.font.plus_jakarta_sans,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** Plus Jakarta Sans: huruf buatan Tokotype, Jakarta. Untuk teks antarmuka. */
val PlusJakarta = FontFamily(jakarta(400), jakarta(500), jakarta(600), jakarta(700), jakarta(800))

/** Fraunces: serif lembut bertenaga untuk judul dan nominal besar. */
val Serif = FontFamily(
    Font(R.font.fraunces_semibold, FontWeight.SemiBold),
    Font(R.font.fraunces_extrabold, FontWeight.ExtraBold),
)

/** IBM Plex Mono: hanya untuk isi struk hasil OCR, supaya baris struk tetap sejajar seperti aslinya. */
val Mono = FontFamily(
    Font(R.font.plex_mono_regular, FontWeight.Normal),
    Font(R.font.plex_mono_medium, FontWeight.Medium),
    Font(R.font.plex_mono_semibold, FontWeight.SemiBold),
    Font(R.font.plex_mono_bold, FontWeight.Bold),
)

private val base = TextStyle(fontFamily = PlusJakarta, color = Sk.Ink, textDirection = TextDirection.Content)
private val serif = base.copy(fontFamily = Serif)
private val tnum = "tnum"

/** Gaya tambahan di luar skala Material. */
object SkType {
    /** Nominal besar di kartu ringkasan. */
    val Amount = serif.copy(fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp, lineHeight = 38.sp, fontFeatureSettings = tnum)
    /** Nominal di baris daftar. */
    val AmountSmall = base.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = tnum)
    /** Label kecil di atas angka atau bagian ("Keluar bulan ini"). */
    val Label = base.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Sk.Ink2)
    /** Isi struk hasil OCR. */
    val Receipt = base.copy(fontFamily = Mono, fontSize = 12.sp, lineHeight = 17.sp)
    /** Angka kecil di meta baris (jam, persen). */
    val Meta = base.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Sk.Ink2, fontFeatureSettings = tnum)
}

val StruKuTypography = Typography(
    displayLarge = serif.copy(fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp, lineHeight = 38.sp),
    headlineLarge = serif.copy(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp, lineHeight = 34.sp),
    headlineMedium = serif.copy(fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp, lineHeight = 29.sp),
    headlineSmall = serif.copy(fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 26.sp),
    titleLarge = base.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold),
    titleMedium = base.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
    titleSmall = base.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
    bodyLarge = base.copy(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = base.copy(fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = base.copy(fontSize = 13.sp, lineHeight = 19.sp, color = Sk.Ink2),
    labelLarge = base.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
    labelMedium = base.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Sk.Ink2),
    labelSmall = base.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
)

private val scheme = lightColorScheme(
    primary = Sk.Ink,
    onPrimary = Sk.Surface,
    primaryContainer = Sk.Fill,
    onPrimaryContainer = Sk.Ink,
    secondary = Sk.Pen,
    onSecondary = Color.White,
    tertiary = Sk.Paid,
    background = Sk.Paper,
    onBackground = Sk.Ink,
    surface = Sk.Surface,
    onSurface = Sk.Ink,
    surfaceVariant = Sk.Fill,
    onSurfaceVariant = Sk.Ink2,
    surfaceContainer = Sk.Surface,
    surfaceContainerHigh = Sk.Surface,
    surfaceContainerHighest = Sk.Fill,
    surfaceContainerLow = Sk.Paper,
    outline = Sk.RuleStrong,
    outlineVariant = Sk.Rule,
    error = Sk.Red,
)

@Composable
fun StruKuTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = StruKuTypography, content = content)
}
