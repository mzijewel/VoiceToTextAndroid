package dev.jewel.voicetotext.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.jewel.voicetotext.R
import dev.jewel.voicetotext.UiState
import dev.jewel.voicetotext.asr.Language
import dev.jewel.voicetotext.asr.ModelCatalog
import dev.jewel.voicetotext.asr.ModelFile

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageSheet(
    state: UiState,
    onSelect: (Language) -> Unit,
    onDownload: (ModelFile) -> Unit,
    onCancel: (ModelFile) -> Unit,
    onDelete: (ModelFile) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    // Downloaded languages first, in the order of when the sheet was opened so that rows do not jump.
    val languages = remember { ModelCatalog.languages.sortedByDescending { it.model in state.ready } }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text("Search languages") },
            singleLine = true,
        )
        LazyColumn(Modifier.weight(1f)) {
            items(languages.filter { it.name.contains(query.trim(), ignoreCase = true) }, key = { it.code }) { language ->
                val model = language.model
                val progress = state.downloads[model]
                val ready = model in state.ready
                ListItem(
                    headlineContent = { Text(language.name) },
                    supportingContent = {
                        val status = when {
                            ready -> "Downloaded"
                            progress != null -> "Downloading… ${(progress * 100).toInt()}%"
                            else -> model.megabytes
                        }
                        val others = ModelCatalog.languages.filter { it.model == model && it != language }
                        Text(if (others.isEmpty()) status else "$status · with ${others.joinToString { it.name }}")
                    },
                    leadingContent = { RadioButton(selected = language == state.language, onClick = null) },
                    trailingContent = {
                        when {
                            ready -> IconButton(onClick = { onDelete(model) }) {
                                Icon(painterResource(R.drawable.ic_delete), "Delete the ${language.name} model")
                            }
                            progress != null -> IconButton(onClick = { onCancel(model) }) {
                                CircularProgressIndicator(progress = { progress })
                                Icon(painterResource(R.drawable.ic_close), "Cancel the ${language.name} download")
                            }
                            else -> IconButton(onClick = { onDownload(model) }) {
                                Icon(painterResource(R.drawable.ic_download), "Download the ${language.name} model")
                            }
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onSelect(language) },
                )
            }
        }
    }
}
