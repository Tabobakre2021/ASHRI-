package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entity.AppPermission
import com.example.data.entity.CategoryEntity
import com.example.ui.components.GlassBadge
import com.example.ui.components.LiquidGlassCard
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.AshriChampagneGold
import com.example.ui.theme.LocalAshriGlass
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.viewmodel.AshriViewModel

@Composable
fun CategoriesScreen(
    viewModel: AshriViewModel,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val palette = LocalAshriGlass.current

    val canAdd = viewModel.hasPermission(AppPermission.ADD_PRODUCT)
    val canEdit = viewModel.hasPermission(AppPermission.EDIT_PRODUCT)

    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var creatingNew by remember { mutableStateOf(false) }

    val countByCategory = remember(products) {
        products.filter { !it.isArchived }.groupingBy { it.categoryId }.eachCount()
    }

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("${strings.navCategories} (${categories.size})", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
            if (canAdd) {
                Button(onClick = { creatingNew = true }, modifier = Modifier.testTag("categories_add_button")) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(strings.add)
                }
            }
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(categories, key = { it.id }) { cat ->
                val count = countByCategory[cat.id] ?: 0
                LiquidGlassCard(contentPadding = PaddingValues(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Category, contentDescription = null, tint = AshriChampagneGold)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(cat.nameAr, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                Text(cat.nameEn, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GlassBadge("$count", if (cat.isArchived) StatusCrimson else StatusEmerald)
                            if (canEdit) {
                                IconButton(onClick = { editingCategory = cat }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                    Icon(Icons.Default.Edit, contentDescription = strings.edit)
                                }
                                IconButton(onClick = { viewModel.toggleArchiveCategory(cat) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                    Icon(if (cat.isArchived) Icons.Default.Unarchive else Icons.Default.Archive, contentDescription = strings.archive)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (creatingNew || editingCategory != null) {
        val target = editingCategory ?: CategoryEntity(nameAr = "", nameEn = "")
        var nameAr by remember { mutableStateOf(target.nameAr) }
        var nameEn by remember { mutableStateOf(target.nameEn) }
        AlertDialog(
            onDismissRequest = { creatingNew = false; editingCategory = null },
            title = { Text(if (target.id == 0L) strings.add else strings.edit) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = nameAr, onValueChange = { nameAr = it }, label = { Text("الاسم بالعربية") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = nameEn, onValueChange = { nameEn = it }, label = { Text("English Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveCategory(target.copy(nameAr = nameAr.trim(), nameEn = nameEn.trim())) {
                        creatingNew = false; editingCategory = null
                    }
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { creatingNew = false; editingCategory = null }) { Text(strings.cancel) }
            }
        )
    }
}
