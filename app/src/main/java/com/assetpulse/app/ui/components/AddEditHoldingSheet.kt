package com.assetpulse.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.assetpulse.app.data.local.HoldingEntity
import com.assetpulse.app.data.model.AssetType
import com.assetpulse.app.ui.theme.AssetPulseColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditHoldingSheet(
    editingHolding: HoldingEntity?,
    onDismiss: () -> Unit,
    onSave: (AssetType, Double, String) -> Unit,
    onDelete: (HoldingEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedType by remember(editingHolding) {
        mutableStateOf(
            editingHolding?.let { AssetType.fromName(it.assetType) } ?: AssetType.GOLD_18K
        )
    }
    var quantityText by remember(editingHolding) {
        mutableStateOf(editingHolding?.quantity?.toString() ?: "")
    }
    var noteText by remember(editingHolding) {
        mutableStateOf(editingHolding?.note ?: "")
    }

    val parsedQty = quantityText.replace(",", ".").toDoubleOrNull()
    val isValid = parsedQty != null && parsedQty > 0.0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AssetPulseColors.CardSurface,
        contentColor = AssetPulseColors.TextPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = if (editingHolding == null) "Add Holding to Private Vault" else "Edit Holding",
                style = MaterialTheme.typography.titleLarge
            )

            Text(
                text = "Stored 100% locally on this device.",
                style = MaterialTheme.typography.bodyMedium
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                AssetType.entries.forEach { type ->
                    val selected = selectedType == type
                    FilterChip(
                        selected = selected,
                        onClick = { selectedType = type },
                        label = {
                            Text(
                                text = "${type.displayName} (${type.unitLabel})",
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AssetPulseColors.GoldAccent.copy(alpha = 0.2f),
                            selectedLabelColor = AssetPulseColors.GoldAccent,
                            containerColor = AssetPulseColors.Background,
                            labelColor = AssetPulseColors.TextSecondary
                        ),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) AssetPulseColors.GoldAccent else AssetPulseColors.HairlineBorder
                        )
                    )
                }
            }

            OutlinedTextField(
                value = quantityText,
                onValueChange = { quantityText = it },
                label = { Text("Quantity (${selectedType.unitLabel})") },
                placeholder = { Text("e.g. 2.5") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AssetPulseColors.GoldAccent,
                    unfocusedBorderColor = AssetPulseColors.HairlineBorder,
                    focusedTextColor = AssetPulseColors.TextPrimary,
                    unfocusedTextColor = AssetPulseColors.TextPrimary
                )
            )

            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("Optional Label (e.g. Safe, Coin, Bar)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AssetPulseColors.GoldAccent,
                    unfocusedBorderColor = AssetPulseColors.HairlineBorder,
                    focusedTextColor = AssetPulseColors.TextPrimary,
                    unfocusedTextColor = AssetPulseColors.TextPrimary
                )
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (editingHolding != null) {
                    OutlinedButton(
                        onClick = { onDelete(editingHolding) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AssetPulseColors.DangerAccent.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = AssetPulseColors.DangerAccent
                        )
                    ) {
                        Text("Delete")
                    }
                }

                Button(
                    onClick = {
                        if (parsedQty != null && parsedQty > 0.0) {
                            onSave(selectedType, parsedQty, noteText)
                        }
                    },
                    enabled = isValid,
                    modifier = Modifier.weight(1.6f),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AssetPulseColors.GoldAccent,
                        contentColor = Color(0xFF0D0F12)
                    )
                ) {
                    Text(
                        text = if (editingHolding == null) "Save Holding" else "Update Holding",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
