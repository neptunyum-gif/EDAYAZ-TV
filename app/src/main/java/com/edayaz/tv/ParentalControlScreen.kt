package com.edayaz.tv

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp

@Composable
internal fun ParentalControlScreen(
    context: Context,
    channels: List<Pair<String, String>>,
    initialLocked: Set<String>,
    onSave: (Set<String>) -> Unit,
    onBack: () -> Unit
) {
    var authenticated by remember { mutableStateOf(!TvProtectionStore.hasPin(context)) }
    var recoveryMode by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var question by remember { mutableStateOf(TvProtectionStore.recoveryQuestion(context).orEmpty()) }
    var answer by remember { mutableStateOf("") }
    var recoveryAnswer by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var locked by remember { mutableStateOf(initialLocked.toSet()) }
    val hasPin = TvProtectionStore.hasPin(context)

    Column(Modifier.fillMaxSize().background(Color(0xFF080D18)).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("EBEVEYN KONTROLÜ", color = Color.White, style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onBack) { Text("Kapat") }
        }
        if (!authenticated) {
            if (recoveryMode) {
                Text("Güvenlik sorusu: ${TvProtectionStore.recoveryQuestion(context).orEmpty()}", color = Color.White)
                OutlinedTextField(recoveryAnswer, { recoveryAnswer = it }, label = { Text("Güvenlik yanıtı") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(newPin, { newPin = it.filter(Char::isDigit).take(4) }, label = { Text("Yeni 4 haneli PIN") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                Button(onClick = {
                    if (TvProtectionStore.verifyRecovery(context, recoveryAnswer) && newPin.matches(Regex("[0-9]{4}"))) {
                        TvProtectionStore.setPin(context, newPin)
                        authenticated = true; recoveryMode = false; message = "PIN yenilendi."
                    } else message = "Güvenlik yanıtı veya yeni PIN geçersiz."
                }, modifier = Modifier.fillMaxWidth()) { Text("PIN'i yenile") }
                TextButton(onClick = { recoveryMode = false }) { Text("PIN girişine dön") }
            } else {
                OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(4) }, label = { Text("Mevcut 4 haneli PIN") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                Button(onClick = {
                    if (TvProtectionStore.verifyPin(context, pin)) authenticated = true else message = "PIN yanlış."
                }, modifier = Modifier.fillMaxWidth()) { Text("Doğrula") }
                TextButton(onClick = { recoveryMode = true }) { Text("PIN'i unuttum") }
            }
        } else {
            if (!hasPin) {
                Text("Dört haneli PIN belirleyin ve kurtarma bilgilerini ekleyin.", color = Color.LightGray)
                OutlinedTextField(newPin, { newPin = it.filter(Char::isDigit).take(4) }, label = { Text("Yeni PIN") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(confirmPin, { confirmPin = it.filter(Char::isDigit).take(4) }, label = { Text("PIN'i tekrar girin") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(question, { question = it }, label = { Text("Güvenlik sorusu") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(answer, { answer = it }, label = { Text("Güvenlik yanıtı") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    if (newPin.matches(Regex("[0-9]{4}")) && newPin == confirmPin && question.trim().length >= 5 && answer.trim().length >= 2) {
                        TvProtectionStore.setPin(context, newPin)
                        TvProtectionStore.setRecovery(context, question, answer)
                        message = "PIN ve kurtarma bilgileri kaydedildi."
                    } else message = "PIN'ler eşleşmeli; soru ve yanıtı tamamlayın."
                }, modifier = Modifier.fillMaxWidth()) { Text("PIN'i kaydet") }
            } else {
                Text("Kilitlenecek kanalları seçin. Kilitli kanallar ana listede, aramada, kategorilerde ve çoklu ekranda gösterilmez.", color = Color.LightGray)
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(channels, key = { it.first }) { item ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(item.second, color = Color.White, modifier = Modifier.weight(1f))
                            Checkbox(checked = item.first in locked, onCheckedChange = {
                                locked = if (it) locked + item.first else locked - item.first
                            })
                        }
                    }
                }
                Button(onClick = { onSave(locked) }, modifier = Modifier.fillMaxWidth()) { Text("Kilitleri kaydet") }
            }
        }
        if (message.isNotBlank()) Text(message, color = Color(0xFFFFB45D), modifier = Modifier.padding(top = 8.dp))
    }
}
