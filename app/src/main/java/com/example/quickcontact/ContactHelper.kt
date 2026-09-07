package com.example.quickcontact

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ContactItem(
    val name: String,
    val number: String
)

object ContactHelper {

    suspend fun searchContacts(context: Context, query: String): List<ContactItem> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2 || ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return@withContext emptyList()
        }

        val results = mutableListOf<ContactItem>()
        val seen = mutableSetOf<String>()

        try {
            // First try official CONTENT_FILTER_URI which handles both name and phone number indexing
            val filterUri = android.net.Uri.withAppendedPath(
                ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI,
                android.net.Uri.encode(trimmed)
            )

            val cursor = context.contentResolver.query(
                filterUri,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )

            cursor?.use {
                val nameCol = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberCol = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

                while (it.moveToNext() && results.size < 15) {
                    val name = if (nameCol != -1) it.getString(nameCol) ?: "" else ""
                    val rawNumber = if (numberCol != -1) it.getString(numberCol) ?: "" else ""
                    val cleanNumber = rawNumber.replace(" ", "").replace("-", "").replace("(", "").replace(")", "")

                    val uniqueKey = "$name:$cleanNumber"
                    if (!seen.contains(uniqueKey) && cleanNumber.isNotEmpty()) {
                        seen.add(uniqueKey)
                        results.add(ContactItem(name = name.ifEmpty { cleanNumber }, number = cleanNumber))
                    }
                }
            }

            // If empty (e.g. partial LIKE match), fallback to standard selection query
            if (results.isEmpty()) {
                val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ? OR ${ContactsContract.CommonDataKinds.Phone.NUMBER} LIKE ?"
                val selectionArgs = arrayOf("%$trimmed%", "%$trimmed%")

                val fallbackCursor = context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                    ),
                    selection,
                    selectionArgs,
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
                )

                fallbackCursor?.use {
                    val nameCol = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numberCol = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

                    while (it.moveToNext() && results.size < 15) {
                        val name = if (nameCol != -1) it.getString(nameCol) ?: "" else ""
                        val rawNumber = if (numberCol != -1) it.getString(numberCol) ?: "" else ""
                        val cleanNumber = rawNumber.replace(" ", "").replace("-", "").replace("(", "").replace(")", "")

                        val uniqueKey = "$name:$cleanNumber"
                        if (!seen.contains(uniqueKey) && cleanNumber.isNotEmpty()) {
                            seen.add(uniqueKey)
                            results.add(ContactItem(name = name.ifEmpty { cleanNumber }, number = cleanNumber))
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        return@withContext results
    }
}
