package com.anmol.voyage.ui.settings

import android.content.ActivityNotFoundException
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.anmol.voyage.BuildConfig
import com.anmol.voyage.R
import com.anmol.voyage.account.OnlineServices
import com.anmol.voyage.account.RenameAccountDialog
import com.anmol.voyage.account.UserAccount
import com.anmol.voyage.state.GlobeStyle
import com.anmol.voyage.state.ThemeMode
import com.anmol.voyage.state.VoyageState
import com.anmol.voyage.ui.theme.VoyagePalette
import com.anmol.voyage.ui.theme.readableWidth
import com.anmol.voyage.ui.theme.voyageCardColors
import com.anmol.voyage.ui.theme.voyageCardElevation
import kotlinx.coroutines.launch

/**
 * The Settings tab — iOS's `SettingsView`, less its tip jar: Appearance, Data,
 * a link to rate the app, a link to the privacy policy and the version.
 *
 * Appearance starts with the theme, as on iOS; it is the only place the theme
 * is chosen.
 *
 * The texture pickers are exposed dropdown menus, Material's counterpart to
 * iOS's menu picker, so the list can grow as textures are added without the
 * screen changing shape. They are separate preferences, as on iOS, so the globe
 * and the map can differ. Terrain is one switch for both, since shading one and
 * not the other would break the globe/map consistency rule. Every choice goes
 * straight to [VoyageState], which saves it.
 */
@Composable
fun SettingsScreen(
    state: VoyageState,
    modifier: Modifier = Modifier,
    account: UserAccount = OnlineServices.instance.account,
    openNews: (() -> Unit)? = null,
) {
    var confirmingReset by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .readableWidth(),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        SettingsSection(
            title = R.string.settings_appearance,
            footer = R.string.settings_appearance_footer,
        ) {
            ThemeSetting(selected = state.themeMode, onSelect = state::setThemeMode)
            AppIconSetting()
            StyleSetting(
                icon = Icons.Rounded.Public,
                label = R.string.settings_globe_style,
                selected = state.globeStyle,
                onSelect = state::setGlobeStyle,
                tag = GLOBE_STYLE_TAG,
            )
            StyleSetting(
                icon = Icons.Rounded.Map,
                label = R.string.settings_map_style,
                selected = state.mapStyle,
                onSelect = state::setMapStyle,
                tag = MAP_STYLE_TAG,
            )
            TerrainSetting(checked = state.showsTerrain, onCheckedChange = state::setShowsTerrain)
        }

        OnlineAccountSection(account)

        SettingsSection(title = R.string.settings_data, footer = R.string.settings_reset_footer) {
            // Material's destructive action: error-colored, and behind a dialog
            // that says what it will take, as iOS's confirmation dialog does.
            OutlinedButton(
                onClick = { confirmingReset = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().testTag(RESET_TAG),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteForever,
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.settings_reset))
            }
        }

        SettingsSection(title = null, footer = R.string.settings_copyright) {
            RateAppLink()
            PrivacyPolicyLink()
            if (openNews != null) {
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = openNews),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.whats_new), style = MaterialTheme.typography.bodyLarge)
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(R.string.settings_version), style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (confirmingReset) {
        AlertDialog(
            onDismissRequest = { confirmingReset = false },
            icon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null) },
            title = { Text(stringResource(R.string.settings_reset_title)) },
            text = { Text(stringResource(R.string.settings_reset_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.resetAllData()
                        confirmingReset = false
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag(RESET_CONFIRM_TAG),
                ) {
                    Text(stringResource(R.string.settings_reset_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingReset = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }
}

/**
 * The online account — shown only while there is one, as on iOS. The daily games'
 * setup screen makes it; deleting it locks them again.
 */
@Composable
private fun OnlineAccountSection(account: UserAccount) {
    val hasAccount by account.hasAccount.collectAsState()
    val displayName by account.displayName.collectAsState()
    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    var deleteFailed by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    if (hasAccount) {
        SettingsSection(title = R.string.settings_online_account, footer = R.string.settings_online_account_footer) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.settings_online_change_name)) {
                        renaming = true
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = VoyagePalette.buttonColor)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.settings_online_name),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = displayName.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = { confirmingDelete = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.CloudOff, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.settings_online_delete))
            }
        }
    }

    if (renaming) RenameAccountDialog(account, onDismiss = { renaming = false })

    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            icon = { Icon(Icons.Rounded.CloudOff, contentDescription = null) },
            title = { Text(stringResource(R.string.settings_online_delete_title)) },
            text = { Text(stringResource(R.string.settings_online_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingDelete = false
                        scope.launch { deleteFailed = runCatching { account.deleteOnlineData() }.isFailure }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.settings_online_delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) {
                    Text(stringResource(R.string.settings_online_cancel))
                }
            },
        )
    }

    if (deleteFailed) {
        AlertDialog(
            onDismissRequest = { deleteFailed = false },
            text = { Text(stringResource(R.string.settings_online_delete_failed)) },
            confirmButton = { TextButton(onClick = { deleteFailed = false }) { Text(stringResource(android.R.string.ok)) } },
        )
    }
}

/**
 * One grouped card with an optional heading above it and a note below, the
 * shape of an iOS inset-grouped `Section` with its header and footer.
 */
@Composable
private fun SettingsSection(
    @StringRes title: Int?,
    @StringRes footer: Int,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) {
            Text(
                text = stringResource(title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp).semantics { heading() },
            )
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = voyageCardColors(),
            elevation = voyageCardElevation(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = content,
            )
        }
        Text(
            text = stringResource(footer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

/**
 * The Terrain switch. The whole row toggles, not just the thumb, and reads as
 * one switch to TalkBack.
 */
@Composable
private fun TerrainSetting(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .testTag(TERRAIN_TAG),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Terrain,
            contentDescription = null,
            tint = VoyagePalette.buttonColor,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.settings_terrain),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        // The row handles the toggle; the switch only shows it.
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * Opens voyage's Play Store page, where the rating is given, as iOS's "Rate
 * voyage" row opens the App Store's review sheet. A button can't use Play's
 * in-app review dialog: Google rations it, so a tap would often do nothing.
 * Without the Play Store app the page opens in the browser instead.
 */
@Composable
private fun RateAppLink() {
    val uriHandler = LocalUriHandler.current
    ExternalLinkRow(label = R.string.settings_rate_app, tag = RATE_APP_TAG) {
        try {
            uriHandler.openUri(PLAY_STORE_APP_URI)
        } catch (_: IllegalArgumentException) {
            // Compose's handler reports a missing app this way.
            uriHandler.openUri(PLAY_STORE_WEB_URL)
        } catch (_: ActivityNotFoundException) {
            uriHandler.openUri(PLAY_STORE_WEB_URL)
        }
    }
}

/** Opens the privacy policy in the browser, as iOS's `Link` row does. */
@Composable
private fun PrivacyPolicyLink() {
    val uriHandler = LocalUriHandler.current
    ExternalLinkRow(label = R.string.settings_privacy_policy, tag = PRIVACY_POLICY_TAG) {
        uriHandler.openUri(PRIVACY_POLICY_URL)
    }
}

/**
 * A row that leaves the app, with the open-in-new arrow iOS's link rows show.
 * The whole row is the target, and it reads as one button to TalkBack.
 */
@Composable
private fun ExternalLinkRow(@StringRes label: Int, tag: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * One texture preference: a read-only field showing the current style, which
 * opens a menu of every [GlobeStyle] with the current one ticked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StyleSetting(
    icon: ImageVector,
    @StringRes label: Int,
    selected: GlobeStyle,
    onSelect: (GlobeStyle) -> Unit,
    tag: String,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = stringResource(selected.labelRes),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(stringResource(label)) },
            // Tinted with the app's orange, as iOS tints its settings icons.
            leadingIcon = { Icon(icon, contentDescription = null, tint = VoyagePalette.buttonColor) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
                .testTag(tag),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            GlobeStyle.entries.forEach { style ->
                val isCurrent = style == selected
                DropdownMenuItem(
                    text = { Text(stringResource(style.labelRes)) },
                    onClick = {
                        onSelect(style)
                        expanded = false
                    },
                    trailingIcon = if (isCurrent) {
                        { Icon(Icons.Rounded.Check, contentDescription = null) }
                    } else {
                        null
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                    modifier = Modifier
                        .semantics { this.selected = isCurrent }
                        .testTag(styleOptionTag(tag, style)),
                )
            }
        }
    }
}

/** The style's name — iOS's `GlobeStyle.displayName`, as a translatable string. */
@get:StringRes
internal val GlobeStyle.labelRes: Int
    get() = when (this) {
        GlobeStyle.Stylized -> R.string.style_stylized
        GlobeStyle.Natural -> R.string.style_natural
        GlobeStyle.Realistic -> R.string.style_realistic
    }

/** The mode's name in the theme picker. */
@get:StringRes
internal val ThemeMode.labelRes: Int
    get() = when (this) {
        ThemeMode.System -> R.string.theme_system
        ThemeMode.Light -> R.string.theme_light
        ThemeMode.Dark -> R.string.theme_dark
        ThemeMode.Daylight -> R.string.theme_daylight
    }

/** Test tags for the two pickers' fields. */
internal const val GLOBE_STYLE_TAG = "settings_globe_style"
internal const val MAP_STYLE_TAG = "settings_map_style"

/** Test tag for the Terrain switch's row. */
internal const val TERRAIN_TAG = "settings_terrain"

/** Test tag for one style's item in a picker's menu. */
internal fun styleOptionTag(pickerTag: String, style: GlobeStyle) = "$pickerTag:${style.name}"

/** Test tag for one mode's segment in the theme picker. */
internal fun themeOptionTag(mode: ThemeMode) = "settings_theme:${mode.name}"

/** Test tags for the reset button and its dialog's confirmation. */
internal const val RESET_TAG = "settings_reset"
internal const val RESET_CONFIRM_TAG = "settings_reset_confirm"

/** The policy the marketing site renders from `PRIVACY.md` (see web/README.md). */
internal const val PRIVACY_POLICY_URL = "https://voyage.anmol-singh.workers.dev/privacy"

/** Test tag for the privacy policy row. */
internal const val PRIVACY_POLICY_TAG = "settings_privacy_policy"

/** voyage's page in the Play Store app. */
internal const val PLAY_STORE_APP_URI = "market://details?id=com.anmol.voyage"

/** The same page on the web, for devices without the Play Store app. */
internal const val PLAY_STORE_WEB_URL = "https://play.google.com/store/apps/details?id=com.anmol.voyage"

/** Test tag for the rate-the-app row. */
internal const val RATE_APP_TAG = "settings_rate_app"
