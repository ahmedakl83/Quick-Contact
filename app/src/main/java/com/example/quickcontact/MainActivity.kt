package com.example.quickcontact

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.quickcontact.ui.theme.QuickContactTheme
import com.example.quickcontact.ui.theme.TelegramBlue
import com.example.quickcontact.ui.theme.WhatsAppGreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            QuickContactTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    QuickContactScreen(modifier = Modifier.padding(innerPadding))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickContactScreen(modifier: Modifier = Modifier) {
    var selectedCountry by remember { mutableStateOf(countries.find { it.name == "Egypt" } ?: countries[0]) }
    var phoneNumber by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var showWhatsAppOptions by remember { mutableStateOf(false) }
    val context = LocalContext.current

    if (showWhatsAppOptions) {
        AlertDialog(
            onDismissRequest = { showWhatsAppOptions = false },
            title = { Text("Choose WhatsApp Version") },
            text = { Text("Which WhatsApp version would you like to use?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        openWhatsApp(context, selectedCountry.dialCode, phoneNumber, "com.whatsapp")
                        showWhatsAppOptions = false
                    }
                ) {
                    Text("WhatsApp")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        openWhatsApp(context, selectedCountry.dialCode, phoneNumber, "com.whatsapp.w4b")
                        showWhatsAppOptions = false
                    }
                ) {
                    Text("WhatsApp Business")
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Quick Contact",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(32.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = !expanded },
                modifier = Modifier.weight(1.3f)
            ) {
                OutlinedTextField(
                    value = "${selectedCountry.flag} ${selectedCountry.dialCode}",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Country") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                    colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors()
                )

                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    countries.forEach { country ->
                        DropdownMenuItem(
                            text = { Text("${country.flag} ${country.name} (${country.dialCode})") },
                            onClick = {
                                selectedCountry = country
                                expanded = false
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            OutlinedTextField(
                value = phoneNumber,
                onValueChange = { if (it.all { char -> char.isDigit() }) phoneNumber = it },
                label = { Text("Phone Number") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.weight(1.7f)
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Button(
                onClick = {
                    if (phoneNumber.isNotBlank()) {
                        showWhatsAppOptions = true
                    } else {
                        Toast.makeText(context, "Please enter a phone number", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen)
            ) {
                Text("WhatsApp")
            }

            Button(
                onClick = {
                    openTelegram(context, selectedCountry.dialCode, phoneNumber)
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = TelegramBlue)
            ) {
                Text("Telegram")
            }
        }
    }
}

fun openWhatsApp(context: Context, dialCode: String, phoneNumber: String, packageName: String? = null) {
    if (phoneNumber.isBlank()) {
        Toast.makeText(context, "Please enter a phone number", Toast.LENGTH_SHORT).show()
        return
    }

    val cleanNumber = phoneNumber.trim().removePrefix("0")
    val fullNumber = "${dialCode.removePrefix("+")}$cleanNumber"
    val url = "https://wa.me/$fullNumber"
    val intent = Intent(Intent.ACTION_VIEW, url.toUri())
    
    if (packageName != null) {
        intent.setPackage(packageName)
    }

    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        if (packageName != null) {
            // If failed to open specific package, fall back to general intent (browser/chooser)
            val fallbackIntent = Intent(Intent.ACTION_VIEW, url.toUri())
            context.startActivity(fallbackIntent)
        } else {
            Toast.makeText(context, "App not found", Toast.LENGTH_SHORT).show()
        }
    }
}

fun openTelegram(context: Context, dialCode: String, phoneNumber: String) {
    if (phoneNumber.isBlank()) {
        Toast.makeText(context, "Please enter a phone number", Toast.LENGTH_SHORT).show()
        return
    }

    val cleanNumber = phoneNumber.trim().removePrefix("0")
    val fullNumber = "${dialCode}$cleanNumber"
    val url = "https://t.me/$fullNumber" // Note: Telegram usually uses usernames or specific phone links. t.me/+123456789 works for phone numbers.
    val intent = Intent(Intent.ACTION_VIEW, url.toUri())
    context.startActivity(intent)
}

@Preview(showBackground = true)
@Composable
fun QuickContactPreview() {
    QuickContactTheme {
        QuickContactScreen()
    }
}