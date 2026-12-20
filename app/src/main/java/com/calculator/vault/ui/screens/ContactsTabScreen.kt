package com.calculator.vault.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculator.vault.core.PhoneUtils
import com.calculator.vault.data.SavedContact
import com.calculator.vault.ui.components.AvatarCircle
import com.calculator.vault.ui.components.EmptyStateView
import com.calculator.vault.ui.components.SearchBarField
import com.calculator.vault.ui.theme.LocalVaultPalette

@Composable
fun ContactsTabScreen(
    contacts: List<SavedContact>,
    onStartChatByPhone: (dial: String, local: String, alias: String, onError: (String) -> Unit, onDone: () -> Unit) -> Unit,
    onOpenContactChat: (SavedContact) -> Unit,
    onUpdateAlias: (phoneHash: String, alias: String) -> Unit,
    onToggleFavorite: (phoneHash: String) -> Unit,
    onRemoveContact: (phoneHash: String) -> Unit
) {
    val palette = LocalVaultPalette.current
    var search by remember { mutableStateOf("") }
    var onlyFavorites by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingContact by remember { mutableStateOf<SavedContact?>(null) }

    val filtered = remember(contacts, search, onlyFavorites) {
        val q = search.trim().lowercase()
        contacts.filter { c ->
            if (onlyFavorites && !c.isFavorite) return@filter false
            if (q.isNotEmpty() && !c.displayName.lowercase().contains(q) && !c.e164.contains(q)) return@filter false
            true
        }.sortedWith(compareByDescending<SavedContact> { it.isFavorite }.thenBy { it.displayName })
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SearchBarField(
                query = search,
                onQueryChange = { search = it },
                placeholder = "ابحث عن جهة اتصال...",
                modifier = Modifier.weight(1f),
                testTag = "contacts_search_input"
            )
            IconButton(
                onClick = { showAddDialog = true },
                modifier = Modifier.testTag("contacts_add_btn")
            ) {
                Icon(Icons.Filled.PersonAdd, contentDescription = "إضافة جهة اتصال", tint = palette.accentText)
            }
        }

        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !onlyFavorites,
                onClick = { onlyFavorites = false },
                label = { Text("الكل (${contacts.size})") },
                modifier = Modifier.heightIn(min = 48.dp)
            )
            FilterChip(
                selected = onlyFavorites,
                onClick = { onlyFavorites = true },
                label = { Text("المفضلة") },
                leadingIcon = { Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.heightIn(min = 48.dp)
            )
        }

        if (filtered.isEmpty()) {
            EmptyStateView(
                icon = Icons.Filled.Contacts,
                title = "لا توجد جهات اتصال محفوظة",
                subtitle = "أضف رقم هاتف مسجّل لبدء محادثة مشفّرة بسرعة.",
                actionLabel = "إضافة جهة اتصال",
                onAction = { showAddDialog = true },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(filtered, key = { it.phoneHash }) { c ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenContactChat(c) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AvatarCircle(name = c.displayName, size = 48.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                c.displayName,
                                color = palette.text,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                PhoneUtils.formatPhoneDisplay(c.e164),
                                color = palette.textSec,
                                fontSize = 12.sp
                            )
                        }
                        IconButton(onClick = { onToggleFavorite(c.phoneHash) }) {
                            Icon(
                                if (c.isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                                contentDescription = "مفضلة",
                                tint = if (c.isFavorite) Color(0xFFF59E0B) else palette.textMuted
                            )
                        }
                        IconButton(onClick = { editingContact = c }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "خيارات", tint = palette.textSec)
                        }
                    }
                    HorizontalDivider(color = palette.border, modifier = Modifier.padding(start = 74.dp))
                }
            }
        }
    }

    if (showAddDialog) {
        NewChatByPhoneDialog(
            onDismiss = { showAddDialog = false },
            onStart = { dial, local, alias, onErr ->
                onStartChatByPhone(dial, local, alias, onErr) { showAddDialog = false }
            }
        )
    }

    editingContact?.let { c ->
        var alias by remember(c.phoneHash) { mutableStateOf(c.localName ?: c.displayName) }
        AlertDialog(
            onDismissRequest = { editingContact = null },
            containerColor = palette.panel,
            title = { Text("تعديل جهة الاتصال", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(PhoneUtils.formatPhoneDisplay(c.e164), color = palette.textSec, fontSize = 13.sp)
                    OutlinedTextField(
                        value = alias,
                        onValueChange = { alias = it },
                        label = { Text("الاسم المحلي") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(
                        onClick = { onRemoveContact(c.phoneHash); editingContact = null },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = palette.danger)
                        Spacer(Modifier.width(6.dp))
                        Text("حذف جهة الاتصال", color = palette.danger)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { onUpdateAlias(c.phoneHash, alias); editingContact = null },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White)
                ) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = { editingContact = null }) { Text("إلغاء", color = palette.textSec) }
            }
        )
    }
}
