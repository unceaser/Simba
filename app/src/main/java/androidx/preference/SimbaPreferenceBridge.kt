package androidx.preference

/**
 * Доступ до службових (package-private) API androidx.preference для екрана налаштувань розширень.
 */
object SimbaPreferenceBridge {
    fun onStateChange(preference: Preference, onChange: (Preference) -> Unit) {
        preference.setOnPreferenceChangeInternalListener(
            object : Preference.OnPreferenceChangeInternalListener {
                override fun onPreferenceChange(preference: Preference) = onChange(preference)
                override fun onPreferenceHierarchyChange(preference: Preference) = onChange(preference)
                override fun onPreferenceVisibilityChange(preference: Preference) = onChange(preference)
            },
        )
    }

    fun bindEditText(preference: EditTextPreference, editText: android.widget.EditText) {
        preference.onBindEditTextListener?.onBindEditText(editText)
    }
}
