package id.struku.app.ui.screens

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import id.struku.app.ui.MainViewModel
import id.struku.app.ui.Routes
import id.struku.app.ui.components.AppBar
import id.struku.app.ui.components.Chip
import id.struku.app.ui.components.ChipTone
import id.struku.app.ui.components.IconBtn
import id.struku.app.ui.goTab

/** Ketik bebas (F-04): jalur cadangan untuk tunai, warung, parkir. */
@Composable
fun TypeScreen(vm: MainViewModel, nav: NavController) {
    val msgs by vm.typeChat.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        AppBar(
            "Catat cepat", subtitle = "Tunai, warung, parkir",
            leading = { IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", onClick = { nav.popBackStack() }) },
            actions = {
                IconBtn(Icons.Rounded.Inbox, "Buka kotak masuk", onClick = {
                    nav.goTab(Routes.INBOX)
                })
            },
        )
        ChatPane(
            messages = msgs,
            suggestions = listOf("bakso 15rb, es teh 5rb", "bensin dua puluh lima ribu", "parkir 5rb", "+gaji 7jt"),
            placeholder = "mis. kopi 25k, parkir 5rb",
            inputLabel = "Ketik transaksi",
            footer = null,
            onSend = vm::submitFreeText,
            voice = true,
            onVoiceError = { vm.showToast(it) },
        )
    }
}

/** Tanya StruKu: pertanyaan dipahami Gemini (bila mode cloud) atau secara offline; angka dari database lokal. */
@Composable
fun AssistantScreen(vm: MainViewModel, nav: NavController) {
    val msgs by vm.assistantChat.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val aiNote by vm.aiNote.collectAsStateWithLifecycle()
    val offline = settings?.offlineMode != false
    val ai = !offline && vm.cloudReady
    Column(Modifier.fillMaxSize()) {
        AppBar(
            "Tanya StruKu", subtitle = if (ai) "Dibantu AI · angka dari HP-mu" else "Angka dari HP-mu",
            leading = { IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", onClick = { nav.popBackStack() }) },
            actions = {
                when {
                    ai && aiNote == null -> Chip("AI aktif", ChipTone.OK)
                    ai -> Chip("AI gagal", ChipTone.LOW)
                    vm.cloudReady -> Chip(
                        "Nyalakan AI", ChipTone.INFO,
                        Modifier.clickable(role = Role.Button) {
                            vm.setOffline(false)
                            vm.showToast("AI cloud aktif. Teks disamarkan dulu sebelum dikirim. Matikan lagi di Privasi.")
                        },
                    )
                    else -> Chip("Offline", ChipTone.MID)
                }
            },
        )
        ChatPane(
            messages = msgs,
            suggestions = listOf(
                "Bulan ini paling boros di mana, ya?", "Kmrn abis brp?", "Dibanding bulan lalu?", "Anggaran makan masih aman?",
                "Berapa kali ngopi minggu ini?", "Langganan apa saja?", "Gimana biar hemat?",
            ),
            placeholder = "Tanya soal pengeluaranmu",
            inputLabel = "Pertanyaan",
            footer = when {
                ai && aiNote != null -> "AI cloud gagal: $aiNote Sementara pertanyaan dipahami offline."
                ai -> "Pertanyaan disamarkan lalu dipahami Gemini. Semua angka dihitung dari transaksi di HP-mu."
                !vm.cloudReady -> "Pertanyaan dipahami offline (bahasa sehari-hari, singkatan, salah ketik). AI cloud aktif setelah Firebase dipasang."
                else -> "Mode offline: pertanyaan dipahami di HP. Ketuk \"Nyalakan AI\" supaya pertanyaan bebas dipahami Gemini."
            },
            onSend = vm::ask,
            voice = true,
            onVoiceError = { vm.showToast(it) },
        )
    }
}
