package com.example.quickcontact

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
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
import kotlinx.coroutines.delay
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
    var contactSuggestions by remember { mutableStateOf<List<ContactItem>>(emptyList()) }

    val recentNumbers by preferenceManager.recentNumbers.collectAsState(initial = emptyList())
    val savedCountryCode by preferenceManager.lastCountryCode.collectAsState(initial = null)
    val savedMessage by preferenceManager.defaultMessage.collectAsState(initial = "")

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    // Contact permission launcher
    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted && phoneNumber.trim().length >= 2) {
            scope.launch {
                contactSuggestions = ContactHelper.searchContacts(context, phoneNumber)
            }
        }
    }

    // Automatically focus phone number field, open keyboard and request contacts permission
    LaunchedEffect(Unit) {
        delay(300)
        focusRequester.requestFocus()
        keyboardController?.show()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    // Search contacts on phone number / name typing
    LaunchedEffect(phoneNumber) {
        val trimmed = phoneNumber.trim()
        if (trimmed.length >= 2) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
                contactSuggestions = ContactHelper.searchContacts(context, trimmed)
            } else {
                contactSuggestions = emptyList()
            }
        } else {
            contactSuggestions = emptyList()
        }
    }

    // Permission launcher for Direct Calling, Call State, and Notifications
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val callGranted = permissions[Manifest.permission.CALL_PHONE] ?: false
        if (callGranted) {
            val cleanNumber = phoneNumber.filter { it.isDigit() }.removePrefix("0")
            val fullNumber = "${selectedCountry.dialCode}$cleanNumber"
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
    val isDigitsOnly = phoneNumber.isNotEmpty() && phoneNumber.all { it.isDigit() || it == '+' || it == ' ' || it == '-' }
    val isPhoneValid = isDigitsOnly && phoneNumber.filter { it.isDigit() }.length >= 7

    val selectContact: (ContactItem) -> Unit = { item ->
        val clean = item.number.replace(" ", "").replace("-", "").replace("(", "").replace(")", "").removePrefix("+")
        val matchedCountry = countries.find { clean.startsWith(it.dialCode.removePrefix("+")) }
        if (matchedCountry != null) {
            selectedCountry = matchedCountry
            phoneNumber = clean.removePrefix(matchedCountry.dialCode.removePrefix("+"))
        } else {
            phoneNumber = clean
        }
        contactSuggestions = emptyList()
    }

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

    // Auto Redial Confirmation Dialog
    if (redialState.showConfirmationDialog) {
        AlertDialog(
            onDismissRequest = { autoRedialManager.dismissConfirmationDialog() },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Call,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = "إعادة الاتصال التلقائي",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Text(
                    text = "تعذر إتمام الاتصال بالرقم (الخط مغلق، مشغول، أو خارج التغطية).\n\nهل ترغب في بدء إعادة الاتصال التلقائي (Auto Redial) بمعدل محاولة كل 10 ثوانٍ؟",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = { autoRedialManager.confirmAndStartRedial() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("نعم، أعد الاتصال")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { autoRedialManager.dismissConfirmationDialog() }
                ) {
                    Text("إلغاء")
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
        Spacer(modifier = Modifier.height(16.dp))
        Image(
            painter = painterResource(id = R.drawable.app_logo),
            contentDescription = "Quick Contact Logo",
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(16.dp))
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Quick Contact",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(20.dp))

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
                    val digitsOnly = input.filter { it.isDigit() || it == '+' }
                    val matchedCountry = countries.find { digitsOnly.startsWith(it.dialCode) || (it.dialCode.removePrefix("+").isNotEmpty() && digitsOnly.startsWith(it.dialCode.removePrefix("+"))) }
                    if (matchedCountry != null && digitsOnly.length > matchedCountry.dialCode.removePrefix("+").length) {
                        selectedCountry = matchedCountry
                        phoneNumber = digitsOnly.removePrefix(matchedCountry.dialCode).removePrefix(matchedCountry.dialCode.removePrefix("+"))
                    } else {
                        phoneNumber = input
                    }
                },
                label = { Text("Phone or Name") },
                isError = phoneNumber.isNotEmpty() && !isPhoneValid && isDigitsOnly,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                modifier = Modifier
                    .weight(1.7f)
                    .fillMaxHeight()
                    .focusRequester(focusRequester)
            )
        }

        // Suggestions Dropdown/Card for Contacts matching query
        if (contactSuggestions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().padding(4.dp)
                ) {
                    items(contactSuggestions) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectContact(item) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    text = item.number,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                        if (item != contactSuggestions.last()) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }
        }

        // Validation message below the fields (only when not showing contact suggestions)
        if (phoneNumber.isNotEmpty() && !isPhoneValid && isDigitsOnly && contactSuggestions.isEmpty() && phoneNumber.length >= 4) {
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
                    val cleanNumber = phoneNumber.filter { it.isDigit() }.removePrefix("0")
                    val fullNumber = "${selectedCountry.dialCode}$cleanNumber"
                    val hasCallPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
                    val hasStatePermission = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
                    val hasCallLogPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED
                    val hasContactsPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

                    if (hasCallPermission && hasStatePermission && hasCallLogPermission) {
                        scope.launch { preferenceManager.addRecentNumber(phoneNumber) }
                        autoRedialManager.startDialSession(fullNumber)
                    } else {
                        val perms = mutableListOf(
                            Manifest.permission.CALL_PHONE,
                            Manifest.permission.READ_PHONE_STATE,
                            Manifest.permission.READ_CALL_LOG,
                            Manifest.permission.READ_CONTACTS
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            perms.add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        permissionLauncher.launch(perms.toTypedArray())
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

        // Auto Redial Status Card (Shown only when Auto Redial is active or a completion message is present)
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
                            text = if (redialState.isActive) "Auto Redial Active" else "Call Status",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = redialState.statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )

                    if (redialState.isCountingDown) {
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { ((10 - redialState.remainingSeconds) / 10f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth(0.8f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }

                    if (redialState.isActive) {
                        Spacer(modifier = Modifier.height(12.dp))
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
