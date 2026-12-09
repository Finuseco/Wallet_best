package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Saisie du code PIN avec le MÊME clavier que l'écran d'entrée de l'application
 * (CustomKeypad). À utiliser pour valider toute transaction / facturation.
 */
@Composable
fun PinKeypadField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Code PIN",
    maxLength: Int = 4,
    enabled: Boolean = true
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF4A2A9E))
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(maxLength) { i ->
                Box(
                    Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(if (i < value.length) Color.White else Color.White.copy(alpha = 0.3f))
                )
            }
        }
        Spacer(Modifier.height(10.dp))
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
