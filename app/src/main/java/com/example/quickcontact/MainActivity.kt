package com.example.quickcontact

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import com.example.quickcontact.ui.theme.DialColor
import com.example.quickcontact.ui.theme.QuickContactTheme
import com.example.quickcontact.ui.theme.TelegramBlue
import com.example.quickcontact.ui.theme.WhatsAppGreen
import kotlinx.coroutines.launch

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
    val context = LocalContext.current
    val preferenceManager = remember { PreferenceManager(context) }
    val autoRedialManager = remember { AutoRedialManager(context) }
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        onDispose {
            autoRedialManager.cleanup()
        }
    }

    val redialState by autoRedialManager.state.collectAsState()

    var selectedCountry by remember { mutableStateOf(countries.find { it.name == "Egypt" } ?: countries[0]) }
    var phoneNumber by remember { mutableStateOf("") }
    var defaultMessage by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var showWhatsAppOptions by remember { mutableStateOf(false) }

    val recentNumbers by preferenceManager.recentNumbers.collectAsState(initial = emptyList())
    val savedCountryCode by preferenceManager.lastCountryCode.collectAsState(initial = null)
    val savedMessage by preferenceManager.defaultMessage.collectAsState(initial = "")

    // Permission launcher for Direct Calling and Call State listening
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val callGranted = permissions[Manifest.permission.CALL_PHONE] ?: false
        val stateGranted = permissions[Manifest.permission.READ_PHONE_STATE] ?: false
        if (callGranted) {
            val fullNumber = "${selectedCountry.dialCode}${phoneNumber.removePrefix("0")}"
            scope.launch { preferenceManager.addRecentNumber(phoneNumber) }
            autoRedialManager.startDialSession(fullNumber)
        } else {
            Toast.makeText(context, "Call permission is required to dial directly.", Toast.LENGTH_SHORT).show()
        }
    }

    // Load saved preferences
    LaunchedEffect(savedCountryCode) {
        savedCountryCode?.let { code ->
            countries.find { it.dialCode == code }?.let { selectedCountry = it }
        }
    }
    LaunchedEffect(savedMessage) {
        if (defaultMessage.isEmpty()) defaultMessage = savedMessage
    }

    // Input Validation
    val isPhoneValid = phoneNumber.length >= 7 && phoneNumber.all { it.isDigit() }

    if (showWhatsAppOptions) {
        AlertDialog(
            onDismissRequest = { showWhatsAppOptions = false },
            title = { Text("Choose WhatsApp Version") },
            text = { Text("Which WhatsApp version would you like to use?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        handleContactAction(context, preferenceManager, selectedCountry, phoneNumber, defaultMessage, "com.whatsapp")
                        showWhatsAppOptions = false
                    }
                ) {
                    Text("WhatsApp")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        handleContactAction(context, preferenceManager, selectedCountry, phoneNumber, defaultMessage, "com.whatsapp.w4b")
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
        verticalArrangement = Arrangement.Top
    ) {
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "Quick Contact",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Input Fields Row - Equalized Heights
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = !expanded },
                modifier = Modifier.weight(1.3f).fillMaxHeight()
            ) {
                OutlinedTextField(
                    value = "${selectedCountry.flag} ${selectedCountry.dialCode}",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Country") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxHeight(),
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
                                scope.launch { preferenceManager.saveLastCountryCode(country.dialCode) }
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            OutlinedTextField(
                value = phoneNumber,
                onValueChange = { input ->
                    val cleaned = input.filter { it.isDigit() || it == '+' || it == ' ' || it == '-' }
                    phoneNumber = cleaned.replace(" ", "").replace("-", "").removePrefix("+")
                    countries.find { phoneNumber.startsWith(it.dialCode.removePrefix("+")) }?.let { matched ->
                        selectedCountry = matched
                        phoneNumber = phoneNumber.removePrefix(matched.dialCode.removePrefix("+"))
                    }
                },
                label = { Text("Phone Number") },
                isError = phoneNumber.isNotEmpty() && !isPhoneValid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.weight(1.7f).fillMaxHeight()
            )
        }

        // Validation message below the fields
        if (phoneNumber.isNotEmpty() && !isPhoneValid) {
            Text(
                text = "Enter a valid phone number",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = defaultMessage,
            onValueChange = { 
                defaultMessage = it
                scope.launch { preferenceManager.saveDefaultMessage(it) }
            },
            label = { Text("Default Message (Optional)") },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 3
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Three Action Buttons: WhatsApp, Telegram, DIAL
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { 
                    val hasWA = isPackageInstalled(context, "com.whatsapp")
                    val hasW4B = isPackageInstalled(context, "com.whatsapp.w4b")
                    
                    when {
                        hasWA && hasW4B -> showWhatsAppOptions = true
                        hasWA -> handleContactAction(context, preferenceManager, selectedCountry, phoneNumber, defaultMessage, "com.whatsapp")
                        hasW4B -> handleContactAction(context, preferenceManager, selectedCountry, phoneNumber, defaultMessage, "com.whatsapp.w4b")
                        else -> handleContactAction(context, preferenceManager, selectedCountry, phoneNumber, defaultMessage, null)
                    }
                },
                enabled = isPhoneValid,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp)
            ) {
                Text("WhatsApp", maxLines = 1)
            }

            Button(
                onClick = { 
                    handleContactAction(context, preferenceManager, selectedCountry, phoneNumber, defaultMessage, null, isTelegram = true) 
                },
                enabled = isPhoneValid,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = TelegramBlue),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp)
            ) {
                Text("Telegram", maxLines = 1)
            }

            Button(
                onClick = {
                    val fullNumber = "${selectedCountry.dialCode}${phoneNumber.removePrefix("0")}"
                    val hasCallPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
                    val hasStatePermission = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

                    if (hasCallPermission && hasStatePermission) {
                        scope.launch { preferenceManager.addRecentNumber(phoneNumber) }
                        autoRedialManager.startDialSession(fullNumber)
                    } else {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.CALL_PHONE,
                                Manifest.permission.READ_PHONE_STATE
                            )
                        )
                    }
                },
                enabled = isPhoneValid,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = DialColor),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("DIAL", maxLines = 1)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Copy Link Button
        OutlinedButton(
            onClick = {
                val fullNumber = "${selectedCountry.dialCode.removePrefix("+")}${phoneNumber.removePrefix("0")}"
                val link = "https://wa.me/$fullNumber"
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = android.content.ClipData.newPlainText("Chat Link", link)
                clipboard.setPrimaryClip(clip)
                Toast.makeText(context, "Link copied to clipboard", Toast.LENGTH_SHORT).show()
            },
            enabled = isPhoneValid,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.ContentCopy, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Copy WhatsApp Link")
        }

        // Auto Redial Status Card
        if (redialState.isActive || redialState.statusMessage.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (redialState.isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (redialState.isActive) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = if (redialState.isActive) "Auto Redial Active" else "Auto Redial Status",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = redialState.statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )

                    if (redialState.isActive) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { autoRedialManager.cancelRedial() },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Icon(Icons.Default.CallEnd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cancel Auto Redial")
                        }
                    }
                }
            }
        }

        // Pushes Recent Numbers to the bottom
        Spacer(modifier = Modifier.weight(1f))

        // Recent Numbers Section at Bottom
        if (recentNumbers.isNotEmpty()) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.History, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Recent:", style = MaterialTheme.typography.bodyMedium)
            }
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(recentNumbers) { number ->
                    SuggestionChip(
                        onClick = { phoneNumber = number },
                        label = { Text(number) }
                    )
                }
            }
        }
    }
}

private fun isPackageInstalled(context: Context, packageName: String): Boolean {
    return try {
        context.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }
}

private fun handleContactAction(
    context: Context,
    preferenceManager: PreferenceManager,
    country: Country,
    phoneNumber: String,
    message: String,
    packageName: String?,
    isTelegram: Boolean = false
) {
    val scope = (context as MainActivity).lifecycleScope
    scope.launch {
        preferenceManager.addRecentNumber(phoneNumber)
    }

    if (isTelegram) {
        openTelegram(context, country.dialCode, phoneNumber, message)
    } else {
        openWhatsApp(context, country.dialCode, phoneNumber, packageName, message)
    }
}

fun openWhatsApp(context: Context, dialCode: String, phoneNumber: String, packageName: String? = null, message: String = "") {
    val cleanNumber = phoneNumber.trim().removePrefix("0")
    val fullNumber = "${dialCode.removePrefix("+")}$cleanNumber"
    var url = "https://wa.me/$fullNumber"
    if (message.isNotBlank()) {
        url += "?text=${Uri.encode(message)}"
    }
    
    val intent = Intent(Intent.ACTION_VIEW, url.toUri())
    if (packageName != null) intent.setPackage(packageName)

    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        val fallbackIntent = Intent(Intent.ACTION_VIEW, url.toUri())
        context.startActivity(fallbackIntent)
    }
}

fun openTelegram(context: Context, dialCode: String, phoneNumber: String, message: String = "") {
    val cleanNumber = phoneNumber.trim().removePrefix("0")
    val fullNumber = "${dialCode}$cleanNumber"
    val url = "https://t.me/$fullNumber"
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
