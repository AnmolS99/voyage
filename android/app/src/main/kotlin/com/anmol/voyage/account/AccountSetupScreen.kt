package com.anmol.voyage.account

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.anmol.voyage.R
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.readableWidth
import com.anmol.voyage.ui.theme.rememberReduceMotion
import com.anmol.voyage.ui.theme.voyageCardColors
import com.anmol.voyage.ui.theme.voyageCardElevation
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SENT = listOf(
    R.string.account_sent_1 to Icons.Rounded.Person,
    R.string.account_sent_2 to Icons.Rounded.EmojiEvents,
    R.string.account_sent_3 to Icons.Rounded.Numbers,
)
private val NOT_SENT = listOf(
    R.string.account_not_sent_1 to Icons.Rounded.Email,
    R.string.account_not_sent_2 to Icons.Rounded.LocationOn,
    R.string.account_not_sent_3 to Icons.Rounded.Smartphone,
)

@StringRes
private fun DisplayNameProblem.message(): Int = when (this) {
    DisplayNameProblem.TooShort -> R.string.account_problem_too_short
    DisplayNameProblem.TooLong -> R.string.account_problem_too_long
    DisplayNameProblem.InvalidCharacters -> R.string.account_problem_invalid_characters
    DisplayNameProblem.NotAllowed -> R.string.account_problem_not_allowed
}

/** Whether the theme in force is the dark one (it follows the app's Daylight rule, not just the system). */
@Composable
private fun isDarkTheme(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/**
 * A name field that asks the server about the name shortly after typing stops —
 * iOS's `DisplayNameField`. [onAcceptableChange] says true only once the server
 * has said the current text is fine.
 */
@Composable
fun DisplayNameField(
    account: UserAccount,
    name: String,
    onNameChange: (String) -> Unit,
    onAcceptableChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var problem by remember { mutableStateOf<DisplayNameProblem?>(null) }
    var accepted by remember { mutableStateOf(false) }
    var cantCheck by remember { mutableStateOf(false) }
    val isDark = isDarkTheme()
    val acceptedColor = VoyagePalette.nameAccepted(isDark)
    val rejectedColor = VoyagePalette.nameRejected(isDark)

    LaunchedEffect(name) {
        accepted = false
        onAcceptableChange(false)
        problem = null
        cantCheck = false
        if (name.isBlank()) return@LaunchedEffect
        delay(400)
        try {
            problem = account.problem(name)
            accepted = problem == null
            onAcceptableChange(accepted)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            cantCheck = true
        }
    }

    val message = when {
        accepted -> R.string.account_name_accepted
        cantCheck -> R.string.account_cant_check
        else -> problem?.message()
    }
    val messageColor = when {
        accepted -> acceptedColor
        problem != null -> rejectedColor
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    OutlinedTextField(
        value = name,
        onValueChange = onNameChange,
        placeholder = { Text(stringResource(R.string.account_name_label)) },
        singleLine = true,
        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null, tint = VoyagePalette.buttonColor) },
        trailingIcon = {
            AnimatedVisibility(visible = accepted, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = acceptedColor)
            }
            AnimatedVisibility(visible = problem != null, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                Icon(Icons.Rounded.Cancel, contentDescription = null, tint = rejectedColor)
            }
        },
        supportingText = {
            Text(text = message?.let { stringResource(it) }.orEmpty(), color = messageColor)
        },
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = VoyagePalette.buttonColor,
            unfocusedBorderColor = VoyagePalette.buttonColor,
        ),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, autoCorrectEnabled = false),
        modifier = modifier.fillMaxWidth(),
    )
}

/** The three daily games, gently bobbing in turn (still when animations are off). */
@Composable
private fun GameBadges() {
    val reduceMotion = rememberReduceMotion()
    val transition = rememberInfiniteTransition(label = "game badges")
    val badges = listOf(
        Triple(Icons.Rounded.Route, VoyagePalette.shortestRouteBadge, VoyagePalette.shortestRouteSymbol),
        Triple(Icons.Rounded.Lightbulb, VoyagePalette.triviaBadge, VoyagePalette.triviaSymbol),
        Triple(Icons.Rounded.LocalFireDepartment, VoyagePalette.hotOrColdBadge, VoyagePalette.hotOrColdSymbol),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.clearAndSetSemantics {}) {
        badges.forEachIndexed { index, (icon, badge, ink) ->
            val lift by transition.animateFloat(
                initialValue = 0f,
                targetValue = if (reduceMotion) 0f else -6f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1200),
                    repeatMode = RepeatMode.Reverse,
                    initialStartOffset = StartOffset(index * 300),
                ),
                label = "badge $index",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset { IntOffset(0, lift.dp.roundToPx()) }
                    .size(58.dp)
                    .background(badge, CircleShape),
            ) {
                Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(28.dp))
            }
        }
    }
}

/** "Sent" or "Never sent": one column of chips. */
@Composable
private fun DisclosureChips(
    @StringRes title: Int,
    items: List<Pair<Int, ImageVector>>,
    colors: Pair<Color, Color>,
    modifier: Modifier = Modifier,
) {
    val (background, text) = colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        items.forEach { (label, icon) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .background(background, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Icon(icon, contentDescription = null, tint = text, modifier = Modifier.size(15.dp))
                Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = text)
            }
        }
    }
}

/**
 * The lock on the online daily games — iOS's `AccountSetupView`: a card of what an
 * account stores online and what it never does, a name, and an account made only
 * when the player taps "Set up account".
 */
@Composable
fun AccountSetupScreen(account: UserAccount, onNotNow: () -> Unit, modifier: Modifier = Modifier) {
    var name by rememberSaveable { mutableStateOf("") }
    var nameIsAcceptable by remember { mutableStateOf(false) }
    var isCreating by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val isDark = isDarkTheme()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
            .readableWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Box(Modifier.padding(top = 12.dp)) { GameBadges() }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.account_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.account_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.account_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = voyageCardColors(),
                elevation = voyageCardElevation(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = stringResource(R.string.account_stored_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DisclosureChips(
                            R.string.account_sent_title,
                            SENT,
                            VoyagePalette.sentChip(isDark),
                            Modifier.weight(1f),
                        )
                        DisclosureChips(
                            R.string.account_not_sent_title,
                            NOT_SENT,
                            VoyagePalette.notSentChip(isDark),
                            Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        DisplayNameField(account, name, { name = it }, { nameIsAcceptable = it })

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (failed) {
                Text(
                    text = stringResource(R.string.account_set_up_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                onClick = {
                    scope.launch {
                        isCreating = true
                        failed = false
                        try {
                            account.create(name)
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            failed = true
                        }
                        isCreating = false
                    }
                },
                enabled = nameIsAcceptable && !isCreating && account.isConfigured,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = VoyagePalette.buttonColor, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            ) {
                if (isCreating) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Text(stringResource(R.string.account_set_up), modifier = Modifier.padding(vertical = 6.dp))
                }
            }
            TextButton(onClick = onNotNow) {
                Text(stringResource(R.string.account_not_now), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Text(
            text = stringResource(R.string.account_sync),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** Settings' "Change name": the same live-checked field as the setup screen. */
@Composable
fun RenameAccountDialog(account: UserAccount, onDismiss: () -> Unit) {
    val current by account.displayName.collectAsState()
    var name by rememberSaveable { mutableStateOf(current.orEmpty()) }
    var nameIsAcceptable by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_online_change_name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DisplayNameField(account, name, { name = it }, { nameIsAcceptable = it })
                if (failed) {
                    Text(
                        text = stringResource(R.string.settings_online_rename_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = nameIsAcceptable && !isSaving,
                onClick = {
                    scope.launch {
                        isSaving = true
                        failed = false
                        try {
                            account.rename(name)
                            onDismiss()
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            failed = true
                        }
                        isSaving = false
                    }
                },
            ) { Text(stringResource(R.string.settings_online_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_online_cancel)) }
        },
    )
}
