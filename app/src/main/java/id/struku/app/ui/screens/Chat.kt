package id.struku.app.ui.screens

import androidx.compose.material.icons.rounded.Mic
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.speech.RecognizerIntent
import android.content.Intent
import android.content.ActivityNotFoundException
import android.app.Activity
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.struku.app.domain.Rupiah
import id.struku.app.ui.ChatMsg
import id.struku.app.ui.theme.Sk
import id.struku.app.ui.components.skFieldColors
import id.struku.app.ui.components.DashedRule
import id.struku.app.ui.components.LedgerRow
import androidx.compose.material3.HorizontalDivider

/** Daftar pesan + saran + kolom tulis, dipakai oleh Ketik bebas dan Asisten. */
@Composable
fun ChatPane(
    messages: List<ChatMsg>,
    suggestions: List<String>,
    placeholder: String,
    inputLabel: String,
    footer: String?,
    onSend: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Tampilkan tombol mikrofon (input suara, v1.1). */
    voice: Boolean = false,
    onVoiceError: (String) -> Unit = {},
) {
    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex) }

    fun send(text: String) {
        if (text.isBlank()) return
        onSend(text.trim()); input = ""
    }

    // Input suara: pengenal suara bawaan Android (bahasa Indonesia), hasilnya langsung dikirim.
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val text = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (r.resultCode == Activity.RESULT_OK && !text.isNullOrBlank()) send(text)
    }
    fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Ucapkan, mis. \"bakso lima belas ribu\"")
        try { speech.launch(intent) } catch (e: ActivityNotFoundException) {
            onVoiceError("Pengenal suara tidak tersedia di HP ini. Pasang aplikasi Google untuk input suara.")
        }
    }

    Column(modifier.fillMaxSize().imePadding()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(messages) { _, m -> Box(Modifier.animateItem()) { Bubble(m) } }
            if (footer != null) item {
                Text(footer, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            suggestions.forEach { s ->
                Text(
                    s,
                    Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Sk.Surface)
                        .border(1.dp, Sk.RuleStrong, RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button) { send(s) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    color = Sk.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = Sk.Rule)
        Row(
            Modifier.fillMaxWidth().background(Sk.Surface).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = input, onValueChange = { input = it },
                placeholder = { Text(placeholder) },
                modifier = Modifier.weight(1f).semantics { contentDescription = inputLabel },
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send(input) }),
                colors = skFieldColors(),
            )
            if (voice) {
                Spacer(Modifier.size(8.dp))
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, Sk.RuleStrong, RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClickLabel = "Bicara") { listen() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Mic, "Input suara", tint = Sk.Ink) }
            }
            Spacer(Modifier.size(8.dp))
            val canSend = input.isNotBlank()
            Box(
                Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (canSend) Sk.Ink else Sk.Fill)
                    .clickable(role = Role.Button, onClickLabel = "Kirim") { send(input) },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Rounded.Send, "Kirim", tint = if (canSend) Sk.Surface else Sk.Ink3) }
        }
    }
}

/**
 * Pesan pengguna: gelembung nila di kanan. Jawaban StruKu: lembar krem di kiri, rincian angka
 * ditulis seperti baris struk dengan titik penuntun.
 */
@Composable
private fun Bubble(m: ChatMsg) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start) {
        val shape = RoundedCornerShape(
            topStart = 18.dp, topEnd = 18.dp,
            bottomStart = if (m.fromUser) 18.dp else 4.dp, bottomEnd = if (m.fromUser) 4.dp else 18.dp,
        )
        Column(
            Modifier
                .widthIn(max = 300.dp)
                .clip(shape)
                .background(if (m.fromUser) Sk.Ink else Sk.Surface)
                .border(1.dp, if (m.fromUser) Sk.Ink else Sk.Rule, shape)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(m.text, style = MaterialTheme.typography.bodyMedium, color = if (m.fromUser) Sk.Surface else Sk.Ink)
            if (m.breakdown.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                DashedRule()
                Spacer(Modifier.height(6.dp))
                m.breakdown.forEach { (label, amount) -> LedgerRow(label, Rupiah.format(amount)) }
            }
        }
    }
}
