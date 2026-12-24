package ua.syt0r.kanji.presentation.screen.main.screen.home.screen.settings.items

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import ua.syt0r.kanji.core.theme_manager.ThemeManager
import ua.syt0r.kanji.core.user_data.preferences.PreferencesUiLanguage
import ua.syt0r.kanji.presentation.common.resources.string.StringResolveScope
import ua.syt0r.kanji.presentation.common.resources.string.resolveString
import ua.syt0r.kanji.presentation.screen.main.MainNavigationState
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.settings.SettingsPreferencePickerDialog
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.settings.SettingsScreenContract
import ua.syt0r.kanji.presentation.screen.main.screen.home.screen.settings.SettingsTextButton
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.DisplayableEnum

enum class DisplayableUiLanguage(
    val prefType: PreferencesUiLanguage,
    override val titleResolver: StringResolveScope<String>
) : DisplayableEnum {

    System(PreferencesUiLanguage.System, { settings.uiLanguageSystem }),
    English(PreferencesUiLanguage.English, { settings.uiLanguageEnglish }),
    Indonesian(PreferencesUiLanguage.Indonesian, { settings.uiLanguageIndonesian });

    companion object {
        fun from(prefType: PreferencesUiLanguage): DisplayableUiLanguage =
            entries.firstOrNull { it.prefType == prefType } ?: System
    }

}

class UiLanguageSettingItem(
    private val themeManager: ThemeManager
) : SettingsScreenContract.ConfigurableListItem {

    private lateinit var configuration: MutableState<DisplayableUiLanguage>

    override suspend fun prepare(coroutineScope: CoroutineScope) {
        configuration = mutableStateOf(
            DisplayableUiLanguage.from(themeManager.currentUiLanguage.value)
        )

        snapshotFlow { configuration.value }
            .drop(1)
            .map { it.prefType }
            .onEach { themeManager.changeUiLanguage(it) }
            .launchIn(coroutineScope)
    }

    @Composable
    override fun content(mainNavigationState: MainNavigationState) {
        val label = resolveString { settings.uiLanguageTitle }
        var showPicker by rememberSaveable { mutableStateOf(false) }

        SettingsTextButton(
            title = label,
            subtitle = resolveString(configuration.value.titleResolver),
            onClick = { showPicker = true }
        )

        if (showPicker) {
            SettingsPreferencePickerDialog(
                onDismissRequest = { showPicker = false },
                title = label,
                options = DisplayableUiLanguage.entries,
                defaultSelected = configuration.value,
                onSelected = { configuration.value = it }
            )
        }
    }

}
