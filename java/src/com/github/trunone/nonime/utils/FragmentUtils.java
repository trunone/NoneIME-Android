/*
 * Copyright (C) 2013 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.github.trunone.nonime.utils;

import com.android.inputmethod.dictionarypack.DictionarySettingsFragment;
import com.github.trunone.nonime.about.AboutPreferences;
import com.github.trunone.nonime.settings.AccountsSettingsFragment;
import com.github.trunone.nonime.settings.AdvancedSettingsFragment;
import com.github.trunone.nonime.settings.AppearanceSettingsFragment;
import com.github.trunone.nonime.settings.CorrectionSettingsFragment;
import com.github.trunone.nonime.settings.CustomInputStyleSettingsFragment;
import com.github.trunone.nonime.settings.DebugSettingsFragment;
import com.github.trunone.nonime.settings.GestureSettingsFragment;
import com.github.trunone.nonime.settings.PreferencesSettingsFragment;
import com.github.trunone.nonime.settings.SettingsFragment;
import com.github.trunone.nonime.settings.ThemeSettingsFragment;
import com.github.trunone.nonime.spellcheck.SpellCheckerSettingsFragment;
import com.github.trunone.nonime.userdictionary.UserDictionaryAddWordFragment;
import com.github.trunone.nonime.userdictionary.UserDictionaryList;
import com.github.trunone.nonime.userdictionary.UserDictionaryLocalePicker;
import com.github.trunone.nonime.userdictionary.UserDictionarySettings;

import java.util.HashSet;

public class FragmentUtils {
    private static final HashSet<String> sLatinImeFragments = new HashSet<>();
    static {
        sLatinImeFragments.add(DictionarySettingsFragment.class.getName());
        sLatinImeFragments.add(AboutPreferences.class.getName());
        sLatinImeFragments.add(PreferencesSettingsFragment.class.getName());
        sLatinImeFragments.add(AccountsSettingsFragment.class.getName());
        sLatinImeFragments.add(AppearanceSettingsFragment.class.getName());
        sLatinImeFragments.add(ThemeSettingsFragment.class.getName());
        sLatinImeFragments.add(CustomInputStyleSettingsFragment.class.getName());
        sLatinImeFragments.add(GestureSettingsFragment.class.getName());
        sLatinImeFragments.add(CorrectionSettingsFragment.class.getName());
        sLatinImeFragments.add(AdvancedSettingsFragment.class.getName());
        sLatinImeFragments.add(DebugSettingsFragment.class.getName());
        sLatinImeFragments.add(SettingsFragment.class.getName());
        sLatinImeFragments.add(SpellCheckerSettingsFragment.class.getName());
        sLatinImeFragments.add(UserDictionaryAddWordFragment.class.getName());
        sLatinImeFragments.add(UserDictionaryList.class.getName());
        sLatinImeFragments.add(UserDictionaryLocalePicker.class.getName());
        sLatinImeFragments.add(UserDictionarySettings.class.getName());
    }

    public static boolean isValidFragment(String fragmentName) {
        return sLatinImeFragments.contains(fragmentName);
    }
}
