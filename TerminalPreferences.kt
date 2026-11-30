package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.terminal.CursorStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.terminalDataStore by preferencesDataStore(name = "android_terminal_prefs")

data class TerminalUserPrefs(
  val themeId: String = "obsidian",
  val fontSizeSp: Float = 13.5f,
  val cursorStyle: CursorStyle = CursorStyle.BLOCK,
  val wordWrap: Boolean = true,
  val showTimestamps: Boolean = false,
  val hapticFeedback: Boolean = true,
  val savedHistory: List<String> = emptyList(),
)

class TerminalPreferencesRepository(private val context: Context) {

  private object Keys {
    val THEME_ID = stringPreferencesKey("theme_id")
    val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
    val CURSOR_STYLE = stringPreferencesKey("cursor_style")
    val WORD_WRAP = booleanPreferencesKey("word_wrap")
    val SHOW_TIMESTAMPS = booleanPreferencesKey("show_timestamps")
    val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
    val COMMAND_HISTORY = stringPreferencesKey("command_history_encoded")
  }

  val prefsFlow: Flow<TerminalUserPrefs> =
    context.terminalDataStore.data.map { prefs ->
      val cursorName = prefs[Keys.CURSOR_STYLE] ?: CursorStyle.BLOCK.name
      val cursorStyle =
        CursorStyle.entries.firstOrNull { it.name == cursorName } ?: CursorStyle.BLOCK
      val rawHistory = prefs[Keys.COMMAND_HISTORY].orEmpty()
      val historyList =
        if (rawHistory.isBlank()) emptyList()
        else rawHistory.split("\u001E").filter { it.isNotBlank() }

      TerminalUserPrefs(
        themeId = prefs[Keys.THEME_ID] ?: "obsidian",
        fontSizeSp = (prefs[Keys.FONT_SIZE_SP] ?: 13.5f).coerceIn(10f, 20f),
        cursorStyle = cursorStyle,
        wordWrap = prefs[Keys.WORD_WRAP] ?: true,
        showTimestamps = prefs[Keys.SHOW_TIMESTAMPS] ?: false,
        hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
        savedHistory = historyList,
      )
    }

  suspend fun setThemeId(themeId: String) {
    context.terminalDataStore.edit { it[Keys.THEME_ID] = themeId }
  }

  suspend fun setFontSize(sizeSp: Float) {
    context.terminalDataStore.edit { it[Keys.FONT_SIZE_SP] = sizeSp.coerceIn(10f, 20f) }
  }

  suspend fun setCursorStyle(style: CursorStyle) {
    context.terminalDataStore.edit { it[Keys.CURSOR_STYLE] = style.name }
  }

  suspend fun setWordWrap(enabled: Boolean) {
    context.terminalDataStore.edit { it[Keys.WORD_WRAP] = enabled }
  }

  suspend fun setShowTimestamps(enabled: Boolean) {
    context.terminalDataStore.edit { it[Keys.SHOW_TIMESTAMPS] = enabled }
  }

  suspend fun setHapticFeedback(enabled: Boolean) {
    context.terminalDataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
  }

  suspend fun saveCommandHistory(history: List<String>) {
    val trimmed = history.takeLast(120)
    context.terminalDataStore.edit {
      it[Keys.COMMAND_HISTORY] = trimmed.joinToString("\u001E")
    }
  }
}
