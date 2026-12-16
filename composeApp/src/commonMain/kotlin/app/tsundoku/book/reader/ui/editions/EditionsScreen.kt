package app.tsundoku.book.reader.ui.editions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tsundoku.book.reader.data.models.Edition
import app.tsundoku.book.reader.ui.components.BookCover
import app.tsundoku.book.reader.ui.components.EmptyState
import app.tsundoku.book.reader.ui.components.ErrorState
import app.tsundoku.book.reader.ui.theme.Spacing

/** Every edition Open Library has of a work, to pick the one the reader holds. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditionsScreen(
    viewModel: EditionsViewModel,
    onBackClick: () -> Unit
) {
    val state by viewModel.uiState

    LaunchedEffect(state.isDone) {
        if (state.isDone) onBackClick()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Choose your edition", style = MaterialTheme.typography.titleMedium)
                        if (state.bookTitle.isNotEmpty()) {
                            Text(
                                text = state.bookTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            val error = state.error
            when {
                state.isLoading -> Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
                    Text(
                        text = "Gathering editions",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Spacing.sm)
                    )
                }

                error != null -> ErrorState(error = error, onRetry = viewModel::retry, modifier = Modifier.align(Alignment.Center))

                state.editions.isEmpty() -> EmptyState(
                    title = "No editions listed",
                    message = "Open Library has no separate editions for this book yet."
                )

                else -> EditionList(
                    state = state,
                    onLanguageSelected = viewModel::onLanguageSelected,
                    onChoose = viewModel::choose
                )
            }
        }
    }
}

@Composable
private fun EditionList(
    state: EditionsViewModel.EditionsUiState,
    onLanguageSelected: (String?) -> Unit,
    onChoose: (Edition) -> Unit
) {
    val editions = state.visible
    LazyColumn(contentPadding = PaddingValues(bottom = Spacing.xxl)) {
        if (state.languages.size > 1) {
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = Spacing.screen),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    modifier = Modifier.padding(bottom = Spacing.xs)
                ) {
                    item {
                        LanguageChip(label = "All  ${state.editions.size}", selected = state.languageFilter == null) {
                            onLanguageSelected(null)
                        }
                    }
                    items(state.languages, key = { it }) { code ->
                        val name = Edition(key = "", languageCode = code).languageName ?: code
                        LanguageChip(
                            label = "$name  ${state.editions.count { it.languageCode == code }}",
                            selected = state.languageFilter == code
                        ) { onLanguageSelected(code) }
                    }
                }
            }
        }
        items(editions, key = { it.key }) { edition ->
            EditionRow(edition = edition, isChosen = edition.key == state.chosenKey, onClick = { onChoose(edition) })
        }
    }
}

@Composable
private fun LanguageChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    )
}

@Composable
private fun EditionRow(edition: Edition, isChosen: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Choose this edition", onClick = onClick)
            .padding(horizontal = Spacing.screen, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.Top
    ) {
        BookCover(
            title = edition.title ?: edition.summary,
            coverId = edition.coverId,
            isbn = edition.isbn,
            modifier = Modifier.width(56.dp),
            elevation = 1.dp
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = edition.summary.ifEmpty { "Unknown publisher" },
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            edition.title?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val facts = listOfNotNull(edition.pageCount?.let { "$it pages" }, edition.languageName, edition.isbn?.let { "ISBN $it" })
            if (facts.isNotEmpty()) {
                Text(
                    text = facts.joinToString("  ·  "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
        if (isChosen) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = "Your edition",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
