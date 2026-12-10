package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Saisie du code PIN avec le MÊME clavier que l'écran d'entrée de l'application (CustomKeypad).
 * Le champ reste compact (une ligne) : le clavier n'apparaît, dans une feuille en bas d'écran,
 * que lorsque l'utilisateur touche le champ. Il ne rallonge donc jamais la page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PinKeypadField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Code PIN",
    maxLength: Int = 4,
    enabled: Boolean = true
) {
    var sheetOpen by remember { mutableStateOf(false) }

    // Champ compact
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled) { sheetOpen = true },
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF4A2A9E),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                text = label,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(maxLength) { i ->
                    Box(
                        Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (i < value.length) Color.White else Color.White.copy(alpha = 0.3f))
                    )
                }
            }
        }
    }

    if (sheetOpen) {
        // Ferme la feuille automatiquement quand le code est complet
        LaunchedEffect(value) {
            if (value.length >= maxLength) sheetOpen = false
        }
        ModalBottomSheet(
            onDismissRequest = { sheetOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF3F1F8A)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(maxLength) { i ->
                        Box(
                            Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(if (i < value.length) Color.White else Color.White.copy(alpha = 0.3f))
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                CustomKeypad(
                    isDark = true,
                    isBiometricEnabled = false,
                    isPinLocked = !enabled,
                    onDigitClick = { d -> if (value.length < maxLength) onValueChange(value + d) },
                    onBackspaceClick = { if (value.isNotEmpty()) onValueChange(value.dropLast(1)) },
                    onBiometricClick = null
                )
            }
        }
    }
}
