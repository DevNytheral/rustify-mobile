package com.velkchor.rustify.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.velkchor.rustify.core.EqState
import com.velkchor.rustify.ui.theme.EmeraldAccent
import com.velkchor.rustify.ui.theme.GlassBorder
import com.velkchor.rustify.ui.theme.GlassSurface
import com.velkchor.rustify.ui.theme.GlassSurfaceElevated
import com.velkchor.rustify.ui.theme.TextPrimary
import com.velkchor.rustify.ui.theme.TextSecondary

private val BASIC_INDICES = listOf(1, 3, 5, 7, 8, 11)

private val DSP_EFFECTS = listOf(
    0 to "None",
    1 to "Underwater",
    2 to "Underwater Wave",
    3 to "Lo-Fi",
    4 to "Telephone",
    5 to "Echo",
    6 to "Chorus",
    7 to "Reverb",
)

private val EQ_PRESETS = listOf(
    "Plano" to List(12) { 0f },
    "Graves" to listOf(4.5f, 4.0f, 3.0f, 1.5f, 0.5f, 0f, 0f, 0f, 0.5f, 1.0f, 1.0f, 0.5f),
    "Vocal" to listOf(-2f, -1.5f, -0.5f, 0.5f, 1.5f, 3.0f, 3.5f, 3.0f, 2.0f, 0.5f, -0.5f, -1f),
    "Electrónica" to listOf(4.5f, 3.5f, 2.0f, 0.5f, -1f, -0.5f, 0f, 1.5f, 2.5f, 3.0f, 3.5f, 4.0f),
    "Acústico" to listOf(2.5f, 2.0f, 1.0f, 0.5f, 1.0f, 1.0f, 1.5f, 2.0f, 1.5f, 2.0f, 2.0f, 1.5f),
    "Noche" to listOf(2.0f, 2.5f, 1.5f, 0.5f, 0f, -0.5f, -1.0f, -0.5f, -1.0f, -1.5f, -2.0f, -2.5f),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualizerScreen(
    eqState: EqState,
    onUpdateEq: (
        enabled: Boolean,
        gains: List<Float>,
        preampAuto: Boolean,
        preampDb: Float,
        effectIndex: Int,
    ) -> Unit,
) {
    var proMode by remember { mutableStateOf(false) }
    val activeIndices = if (proMode) (0 until 12).toList() else BASIC_INDICES

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ecualizador y DSP",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Motor de audio nativo Rust (rustify-audio)",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                Switch(
                    checked = eqState.enabled,
                    onCheckedChange = {
                        onUpdateEq(it, eqState.gains, eqState.preampAuto, eqState.preampDb, eqState.effectIndex)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF06160B),
                        checkedTrackColor = EmeraldAccent,
                    ),
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !proMode,
                    onClick = { proMode = false },
                    label = { Text("Básico (6 bandas)") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldAccent,
                        selectedLabelColor = Color(0xFF06160B),
                        containerColor = GlassSurfaceElevated,
                        labelColor = TextPrimary,
                    ),
                )
                FilterChip(
                    selected = proMode,
                    onClick = { proMode = true },
                    label = { Text("Pro (12 bandas)") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldAccent,
                        selectedLabelColor = Color(0xFF06160B),
                        containerColor = GlassSurfaceElevated,
                        labelColor = TextPrimary,
                    ),
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(GlassSurface)
                    .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
                    .padding(14.dp),
            ) {
                Text(
                    text = "Preajustes",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    EQ_PRESETS.forEach { (name, presetGains) ->
                        FilterChip(
                            selected = eqState.gains == presetGains,
                            onClick = {
                                onUpdateEq(true, presetGains, eqState.preampAuto, eqState.preampDb, eqState.effectIndex)
                            },
                            label = { Text(name) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldAccent.copy(alpha = 0.25f),
                                selectedLabelColor = EmeraldAccent,
                                containerColor = GlassSurfaceElevated,
                                labelColor = TextPrimary,
                            ),
                        )
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(GlassSurface)
                    .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Bandas (${if (proMode) "12" else "6"})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "Preamp: %+.1f dB".format(eqState.preampDb),
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldAccent,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Auto preamp (anti-clipping)", style = MaterialTheme.typography.bodySmall, color = TextSecondary, modifier = Modifier.weight(1f))
                    Switch(
                        checked = eqState.preampAuto,
                        onCheckedChange = {
                            onUpdateEq(eqState.enabled, eqState.gains, it, eqState.preampDb, eqState.effectIndex)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF06160B),
                            checkedTrackColor = EmeraldAccent,
                        ),
                    )
                }
                if (!eqState.preampAuto) {
                    Slider(
                        value = eqState.preampDb.coerceIn(-18f, 6f),
                        onValueChange = {
                            onUpdateEq(eqState.enabled, eqState.gains, false, it, eqState.effectIndex)
                        },
                        valueRange = -18f..6f,
                        colors = SliderDefaults.colors(
                            thumbColor = TextPrimary,
                            activeTrackColor = EmeraldAccent,
                        ),
                    )
                }
                Spacer(Modifier.height(6.dp))
                activeIndices.forEach { idx ->
                    val freq = eqState.frequencies.getOrElse(idx) { 0f }
                    val gain = eqState.gains.getOrElse(idx) { 0f }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = formatFreq(freq),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            modifier = Modifier.weight(0.22f),
                        )
                        Slider(
                            value = gain.coerceIn(-6f, 6f),
                            onValueChange = { newVal ->
                                val next = eqState.gains.toMutableList()
                                next[idx] = newVal
                                onUpdateEq(eqState.enabled, next, eqState.preampAuto, eqState.preampDb, eqState.effectIndex)
                            },
                            valueRange = -6f..6f,
                            modifier = Modifier.weight(0.58f),
                            colors = SliderDefaults.colors(
                                thumbColor = if (eqState.enabled) EmeraldAccent else TextSecondary,
                                activeTrackColor = if (eqState.enabled) EmeraldAccent else TextSecondary,
                                inactiveTrackColor = Color.White.copy(alpha = 0.14f),
                            ),
                        )
                        Text(
                            text = "%+.1f".format(gain),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                            modifier = Modifier
                                .weight(0.20f)
                                .padding(start = 6.dp),
                        )
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(GlassSurface)
                    .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
                    .padding(14.dp),
            ) {
                Text(
                    text = "Efectos DSP",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DSP_EFFECTS.forEach { (idx, label) ->
                        FilterChip(
                            selected = eqState.effectIndex == idx,
                            onClick = {
                                onUpdateEq(eqState.enabled || idx != 0, eqState.gains, eqState.preampAuto, eqState.preampDb, idx)
                            },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldAccent,
                                selectedLabelColor = Color(0xFF06160B),
                                containerColor = GlassSurfaceElevated,
                                labelColor = TextPrimary,
                            ),
                        )
                    }
                }
            }
        }
    }
}

private fun formatFreq(hz: Float): String =
    if (hz >= 1000f) "${(hz / 1000f).let { if (it % 1f == 0f) it.toInt().toString() else "%.1f".format(it) }} kHz"
    else "${hz.toInt()} Hz"
