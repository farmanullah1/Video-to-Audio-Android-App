package com.example.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.LibraryViewMode
import com.example.search.SearchScope
import com.example.ui.components.StudioScreenHeader
import com.example.ui.components.TextAction
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
internal fun LibraryHeaderControls(
    recordCount: Int,
    sortOrder: LibrarySortOrder,
    showSortMenu: Boolean,
    isSelectionMode: Boolean,
    searchQuery: String,
    searchScope: SearchScope,
    searchFocusRequester: FocusRequester,
    onToggleSortMenu: (Boolean) -> Unit,
    onSelectSortOrder: (LibrarySortOrder) -> Unit,
    onToggleSelectionMode: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectSearchScope: (SearchScope) -> Unit,
    viewMode: LibraryViewMode = LibraryViewMode.LIST,
    onToggleViewMode: () -> Unit = {}
) {
    val c = Studio.colors
    val custom = com.example.ui.theme.LocalStudioCustomization.current
    val headerTitle = com.example.domain.CustomizationTabMeta.effectiveHeaderTitle(
        screenKey = "LIBRARY",
        defaultTitle = "Library",
        overrides = custom.customHeaderTitles
    )
    val headerSubtitle = if (custom.showLibraryHeaderSubtitle) {
        "$recordCount audio track${if (recordCount == 1) "" else "s"} • ${sortOrder.label}"
    } else null

    StudioScreenHeader(
        title = headerTitle,
        subtitle = headerSubtitle,
        actions = {
            if (recordCount > 0) {
                IconButton(
                    onClick = onToggleViewMode,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("library_view_mode_toggle")
                ) {
                    Icon(
                        imageVector = if (viewMode == LibraryViewMode.GRID) {
                            Icons.AutoMirrored.Filled.ViewList
                        } else {
                            Icons.Default.GridView
                        },
                        contentDescription = if (viewMode == LibraryViewMode.GRID) {
                            "Switch to list view"
                        } else {
                            "Switch to cover grid view"
                        },
                        tint = if (viewMode == LibraryViewMode.GRID) c.accent else c.label
                    )
                }
                Box {
                    IconButton(
                        onClick = { onToggleSortMenu(true) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("library_sort_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = "Sort tracks",
                            tint = c.label
                        )
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { onToggleSortMenu(false) },
                        containerColor = c.surfaceElevated
                    ) {
                        LibrarySortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = order.label,
                                        style = StudioType.subhead,
                                        color = if (order == sortOrder) c.accent else c.label
                                    )
                                },
                                trailingIcon = {
                                    if (order == sortOrder) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = c.accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                },
                                onClick = {
                                    onSelectSortOrder(order)
                                    onToggleSortMenu(false)
                                }
                            )
                        }
                    }
                }

                TextAction(
                    text = if (isSelectionMode) "Done" else "Select",
                    onClick = onToggleSelectionMode,
                    modifier = Modifier.testTag("library_select_toggle")
                )
            }
        }
    )

    Spacer(modifier = Modifier.height(8.dp))

    OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchQueryChange,
        placeholder = {
            Text(
                text = if (searchScope == SearchScope.ALL_TEXT) {
                    "Search transcripts, lyrics, notes & titles"
                } else {
                    "Search title, artist, or file"
                },
                style = StudioType.subhead,
                color = c.labelSecondary
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search",
                tint = c.labelSecondary
            )
        },
        trailingIcon = {
            if (searchQuery.isNotEmpty()) {
                IconButton(
                    onClick = { onSearchQueryChange("") },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = "Clear search",
                        tint = c.labelSecondary
                    )
                }
            }
        },
        singleLine = true,
        shape = Studio.pill,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(searchFocusRequester)
            .testTag("library_search_input"),
        colors = studioTextFieldColors()
    )

    if (recordCount > 0) {
        Spacer(modifier = Modifier.height(8.dp))
        SearchScopePillsRow(
            scope = searchScope,
            onSelectScope = onSelectSearchScope
        )
    }
}
