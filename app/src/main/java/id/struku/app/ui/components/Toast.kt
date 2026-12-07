package id.struku.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.struku.app.ui.MainViewModel
import id.struku.app.ui.theme.Sk
import kotlinx.coroutines.delay

/** Toast nila: lembar gelap kecil dengan tombol Urungkan berwarna kunyit. */
@Composable
fun ToastHost(vm: MainViewModel, modifier: Modifier = Modifier) {
    val toast by vm.toast.collectAsStateWithLifecycle()
    LaunchedEffect(toast?.id) {
        if (toast != null) {
            delay(if (toast?.undo != null) 5000L else 2800L)
            vm.dismissToast()
        }
    }
    AnimatedVisibility(toast != null, modifier = modifier, enter = fadeIn(), exit = fadeOut()) {
        val t = toast ?: return@AnimatedVisibility
        val shape = RoundedCornerShape(16.dp)
        Row(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(Sk.Ink)
                .padding(start = 14.dp, end = 6.dp)
                .heightIn(min = 52.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(t.message, Modifier.weight(1f).padding(vertical = 12.dp), color = Sk.Surface, fontWeight = FontWeight.Medium, fontSize = 14.sp)
            val undo = t.undo
            if (undo != null) {
                Text(
                    "Urungkan",
                    Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { undo(); vm.dismissToast() }
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    color = Sk.Stabilo, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                )
            }
        }
    }
}
