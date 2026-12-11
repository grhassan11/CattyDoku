package com.tm.meow.sudoku.puzzle.ui.screens.profile

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.domain.model.PlayerProfile
import com.tm.meow.sudoku.puzzle.domain.model.ProfileRules
import com.tm.meow.sudoku.puzzle.ui.components.IconImage
import com.tm.meow.sudoku.puzzle.ui.components.OverlayNames
import com.tm.meow.sudoku.puzzle.ui.components.TrackOverlay
import com.tm.meow.sudoku.puzzle.ui.components.UiScreenScope
import com.tm.meow.sudoku.puzzle.ui.components.rememberLoggedClick
import com.tm.meow.sudoku.puzzle.ui.components.rememberTapClick
import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors

/**
 * Profile bottom sheet: selected avatar large + name + pencil, then a 4-column grid of all OTHER avatars (the selected one is
 * left out; picking one swaps it into the header). Stateless: [onSelectAvatar] / [onEditName] / [onDismiss].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSheet(
    profile: PlayerProfile,
    onSelectAvatar: (Int) -> Unit,
    onEditName: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val title = stringResource(R.string.profile_title)
    val others = remember(profile.avatarId) { (1..ProfileRules.AVATAR_COUNT).filter { it != profile.avatarId } }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = sheetState,
        containerColor = GameColors.ScreenBackground,
    ) {
        UiScreenScope(OverlayNames.PROFILE_SHEET) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 16.dp)
                .semantics { paneTitle = title },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painterResource(avatarRes(profile.avatarId)),
                contentDescription = stringResource(R.string.profile_avatar_current),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(72.dp)
                    .border(3.dp, GameColors.Coral, CircleShape)
                    .padding(3.dp)
                    .clip(CircleShape),
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Text(
                    profile.username,
                    color = GameColors.Title,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FredokaFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                val editDescription = stringResource(R.string.profile_edit_name)
                Box(
                    Modifier
                        .padding(start = 4.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .semantics { contentDescription = editDescription }
                        .clickable(role = Role.Button, onClick = rememberTapClick(onEditName, "edit_name")),
                    contentAlignment = Alignment.Center,
                ) {
                    IconImage(R.drawable.ic_edit, size = 22.dp, tint = GameColors.Body)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                title,
                color = GameColors.Body,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FredokaFamily,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.weight(1f, fill = false),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(others, key = { it }) { id ->
                    val description = stringResource(R.string.profile_avatar_option, id)
                    Image(
                        painterResource(avatarRes(id)),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(CircleShape)
                            .semantics { contentDescription = description }
                            .clickable(role = Role.Button, onClick = rememberTapClick({ onSelectAvatar(id) }, "avatar_option")),
                    )
                }
            }
        }
        }
    }
}

/**
 * Rename dialog: single line, input capped at [ProfileRules.USERNAME_MAX], Save disabled while blank. The draft is local UI state
 * (survives rotation). Stateless otherwise: [onSave] gets the raw text (the use case trims / validates), [onDismiss] = Cancel.
 */
@Composable
fun EditNameDialog(
    currentName: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by rememberSaveable { mutableStateOf(currentName) }
    val canSave = draft.isNotBlank()
    TrackOverlay(OverlayNames.EDIT_NAME_DIALOG)
    val saveClick = rememberLoggedClick({ onSave(draft) }, "save", OverlayNames.EDIT_NAME_DIALOG)
    val cancelClick = rememberLoggedClick(onDismiss, "cancel", OverlayNames.EDIT_NAME_DIALOG)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GameColors.ScreenBackground,
        title = {
            Text(
                stringResource(R.string.profile_edit_name),
                color = GameColors.Title,
                fontFamily = FredokaFamily,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { v -> draft = v.filter { it != '\n' && it != '\r' }.take(ProfileRules.USERNAME_MAX) },
                label = { Text(stringResource(R.string.profile_username_label)) },
                singleLine = true,
                // Plain "n/10" counter (digits only, nothing to translate), aligned to the end.
                supportingText = {
                    Text(
                        "${draft.length}/${ProfileRules.USERNAME_MAX}",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.End,
                    )
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canSave) onSave(draft) }),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = saveClick, enabled = canSave) {
                Text(stringResource(R.string.profile_save), fontFamily = FredokaFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = cancelClick) {
                Text(stringResource(R.string.profile_cancel), fontFamily = FredokaFamily, fontWeight = FontWeight.Bold)
            }
        },
    )
}
