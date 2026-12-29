package com.github.trunone.nonime

import android.content.res.Configuration
import android.os.Process
import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import com.github.trunone.nonime.imecore.InputEngine
import com.github.trunone.nonime.imecore.InputEngineDelegate
import com.github.trunone.nonime.imecore.input.HardwareKeyHandler
import com.github.trunone.nonime.imecore.platform.Prefs
import com.github.trunone.nonime.common.Constants
import com.github.trunone.nonime.inputlogic.InputLogic

/// 核心輸入引擎與 LatinIME 之間的橋接層。
/// 中文／查碼模式由這裡吃下按鍵事件；英文模式交回 LatinIME 原有的 InputLogic。
class NoneImeController(private val latin: LatinIME) :
    InputEngineDelegate, HardwareKeyHandler.Host {

    override val engine: InputEngine = InputEngine()
    private val hwKeys = HardwareKeyHandler(this)

    override var showingSuggestions: Boolean = false
    private var forcedEnglishForField = false
    private var preeditActive = false
    private val infoToIndex = HashMap<com.github.trunone.nonime.SuggestedWords.SuggestedWordInfo, Int>()
    private var lastValidNextKeys: Set<Char>? = null
    private var lastHideImpossibleKeys = false
    private var keyVisibilityApplied = false

    init {
        engine.delegate = this
        engine.loadTable()
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            engine.cinTable.warmUpReverseCache()
        }, "noneime-warmup").start()
    }

    /// 中文模式（或注音／拼音／同音字等查碼模式）是否由本控制器處理。
    fun isActive(): Boolean =
        !engine.isEnglishMode || engine.isInSpecialMode || engine.composing.isNotEmpty()

    private fun isPasswordField(info: EditorInfo?): Boolean {
        val type = info?.inputType ?: return false
        if (type and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
        return when (type and InputType.TYPE_MASK_VARIATION) {
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD -> true
            else -> false
        }
    }

    private fun hardKeyboardPresent(): Boolean {
        val c = latin.resources.configuration
        return c.keyboard != Configuration.KEYBOARD_NOKEYS &&
            c.hardKeyboardHidden != Configuration.HARDKEYBOARDHIDDEN_YES
    }

    // MARK: - Lifecycle

    /// Prepare engine language before the keyboard layout is built for an editor.
    fun prepareForEditor(info: EditorInfo?) {
        forcedEnglishForField = isPasswordField(info)
        engine.setEnglishMode(forcedEnglishForField || latin.isCurrentSubtypeEnglish())
    }

    fun onStartInputView(info: EditorInfo?) {
        prepareForEditor(info)
        showingSuggestions = false
        if (isActive()) {
            refreshStrip()
        } else {
            preeditActive = false
            latin.setNeutralSuggestionStrip()
        }
        syncKeyVisibility()
    }

    /// Stock subtype switched (English <-> Chinese) — sync engine mode and clear any preedit.
    fun onSubtypeChanged() {
        showingSuggestions = false
        infoToIndex.clear()
        engine.setEnglishMode(forcedEnglishForField || latin.isCurrentSubtypeEnglish())
        val active = isActive()
        latin.onNoneImeModeChanged(active)
        if (active) {
            refreshStrip()
        } else {
            preeditActive = false
            latin.setNeutralSuggestionStrip()
        }
        syncKeyVisibility()
    }

    fun onFinishInput() {
        clearPreedit()
        hwKeys.reset()
        engine.resetSession()
        showingSuggestions = false
        infoToIndex.clear()
        preeditActive = false
        syncKeyVisibility()
    }

    // MARK: - Soft keyboard input

    fun handleSoftCodeInput(codePoint: Int, isKeyRepeat: Boolean): Boolean {
        val handled = handleSoftCodeInputInternal(codePoint)
        syncKeyVisibility()
        return handled
    }

    private fun handleSoftCodeInputInternal(codePoint: Int): Boolean {
        if (codePoint == Constants.CODE_LANGUAGE_SWITCH) {
            // Stock language-switch key: switch between the two stock subtypes so the stock
            // language indicator updates. No language chooser menu.
            latin.toggleNoneImeSubtype()
            return true
        }
        if (!isActive()) return false
        if (codePoint == Constants.CODE_DELETE) {
            handleBackspaceKey()
            return true
        }
        if (codePoint <= 0) return false
        val s = String(Character.toChars(codePoint))
        return handleCharacter(s)
    }

    fun handleSoftTextInput(rawText: String): Boolean {
        val handled = handleSoftTextInputInternal(rawText)
        syncKeyVisibility()
        return handled
    }

    private fun handleSoftTextInputInternal(rawText: String): Boolean {
        if (!isActive()) return false
        if (rawText.isEmpty()) return true
        if (rawText == " ") {
            handleSpaceKey()
            return true
        }
        if (rawText == "\n") {
            handleReturnKey()
            return true
        }
        if (rawText == "*" && engine.composing.isNotEmpty() &&
            !engine.isZhuyinMode && !engine.isPinyinMode
        ) {
            engine.handleWildcard()
            return true
        }
        if (rawText.length == 1) return handleCharacter(rawText)
        commitSymbol(rawText)
        return true
    }

    private fun handleCharacter(s: String): Boolean {
        if (s == " ") {
            handleSpaceKey()
            return true
        }
        if (s == "\n") {
            handleReturnKey()
            return true
        }
        if (engine.isZhuyinMode) {
            handleZhuyinChar(s)
            return true
        }
        if (engine.isPinyinMode) {
            handlePinyinChar(s)
            return true
        }
        if (engine.isEnglishMode) {
            commitRaw(s)
            return true
        }
        val ch = if (s.length == 1) s[0].lowercaseChar() else '\u0000'
        if (ch in 'a'..'z' || ch == ',' || ch == '.') {
            handleLetterKey(ch.toString())
            return true
        }
        if (ch in '0'..'9') {
            handleDigit(ch)
            return true
        }
        if (s == "*") {
            if (engine.composing.isNotEmpty()) engine.handleWildcard() else commitSymbol(s)
            return true
        }
        commitSymbol(s)
        return true
    }

    private fun handleLetterKey(ch: String) {
        if (engine.isPinyinMode) {
            handlePinyinChar(ch)
            return
        }
        if (engine.isEnglishMode) {
            commitRaw(ch)
            return
        }
        if (engine.handleVRSF(ch)) return
        engine.handleLetter(ch)
    }

    private fun handleDigit(ch: Char) {
        if (!showingSuggestions) {
            val idx = candidateIndex(ch)
            if (idx >= 0) {
                selectCandidateAt(idx)
                return
            }
        }
        if (engine.composing.isNotEmpty()) return
        commitSymbol(ch.toString())
    }

    private fun candidateIndex(ch: Char): Int {
        if (ch !in '0'..'9') return -1
        val idx = if (ch == '0') 9 else ch - '1'
        return if (idx < engine.currentCandidates.size) idx else -1
    }

    private fun handlePinyinChar(s: String) {
        val lower = s[0].lowercaseChar()
        if (engine.currentCandidates.isNotEmpty() && lower in '0'..'9') {
            val idx = candidateIndex(lower)
            if (idx >= 0) engine.selectPinyinCandidate(idx)
            return
        }
        if (lower in '1'..'5') {
            engine.handlePinyinTone(lower - '0')
            return
        }
        if (lower in 'a'..'z') {
            engine.handlePinyinLetter(lower.toString())
        }
    }

    private fun handleZhuyinChar(s: String) {
        val lower = s[0].lowercaseChar()
        if (engine.currentCandidates.isNotEmpty()) {
            val idx = candidateIndex(lower)
            if (idx >= 0) engine.selectCandidate(idx)
            return
        }
        HardwareKeyHandler.zhuyinTones[lower]?.let { engine.handleZhuyinTone(it); return }
        HardwareKeyHandler.zhuyinKeys[lower]?.let { engine.handleZhuyinSymbol(it); return }
    }

    private fun handleSpaceKey() {
        if (engine.isPinyinMode) {
            engine.handlePinyinSpace()
            return
        }
        if (engine.isZhuyinMode) {
            engine.handleZhuyinSpace()
            return
        }
        if (engine.isEnglishMode) {
            commitRaw(" ")
            return
        }
        if (engine.composing.isEmpty() && !showingSuggestions) {
            if (engine.consumeEatNextSpace()) return
            commitRaw(" ")
            return
        }
        if (engine.composing.isEmpty() && showingSuggestions) {
            clearSuggestions()
            commitRaw(" ")
            return
        }
        engine.handleSpace()
    }

    private fun handleBackspaceKey() {
        if (engine.isPinyinMode) {
            engine.handlePinyinBackspace()
            return
        }
        if (engine.isZhuyinMode) {
            engine.handleBackspace()
            return
        }
        if (engine.isEnglishMode) {
            deleteBackward()
            return
        }
        if (showingSuggestions) clearSuggestions()
        engine.handleBackspace()
    }

    private fun handleReturnKey() {
        if (engine.isPinyinMode) {
            engine.exitPinyinMode()
            return
        }
        if (engine.composing.isNotEmpty() || engine.isInSpecialMode) {
            engine.handleEnter()
            return
        }
        if (showingSuggestions) clearSuggestions()
        commitEnter()
    }

    private fun commitSymbol(s: String) {
        engine.handleEscape()
        val right = engine.pairedRight(s)
        if (right != null) commitPair(s, right) else commitRaw(s)
    }

    private fun selectCandidateAt(index: Int) {
        if (engine.isPinyinMode) engine.selectPinyinCandidate(index) else engine.selectCandidate(index)
    }

    fun pickSuggestionManually(info: com.github.trunone.nonime.SuggestedWords.SuggestedWordInfo): Boolean {
        if (!isActive()) return false
        val idx = infoToIndex[info] ?: return false
        selectCandidateAt(idx)
        return true
    }

    private fun deleteBackward() {
        val ic = latin.currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else if (InputLogic.isLikelyComposeTextField(latin.currentInputEditorInfo)) {
            // Compose fields can return stale text after deleteSurroundingText. Send a key event
            // like the stock path does so backspace does not swallow preceding spaces.
            latin.sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        } else {
            ic.deleteSurroundingTextInCodePoints(1, 0)
        }
    }

    private fun commitEnter() {
        val ic = latin.currentInputConnection ?: return
        val info = latin.currentInputEditorInfo
        val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noEnterAction = info != null &&
            (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (action != EditorInfo.IME_ACTION_NONE &&
            action != EditorInfo.IME_ACTION_UNSPECIFIED && !noEnterAction
        ) {
            ic.performEditorAction(action)
        } else {
            ic.commitText("\n", 1)
        }
    }

    private fun commitRaw(text: String) {
        latin.currentInputConnection?.commitText(text, 1)
        preeditActive = false
    }

    private fun commitPair(left: String, right: String) {
        val ic = latin.currentInputConnection ?: return
        ic.beginBatchEdit()
        ic.commitText(left, 1)
        ic.commitText(right, 0)
        ic.endBatchEdit()
        preeditActive = false
    }

    private fun clearPreedit() {
        if (!preeditActive) return
        latin.currentInputConnection?.setComposingText("", 1)
        preeditActive = false
    }

    // MARK: - Language toggle (physical Shift-tap)

    /// Hardware Shift-tap switches between the two stock subtypes (English / Chinese) so the
    /// stock language indicator and subtype-driven mode stay in sync.
    override fun toggleLanguage() {
        if (engine.composing.isNotEmpty()) engine.handleEscape()
        if (showingSuggestions) clearSuggestions()
        latin.toggleNoneImeSubtype()
        syncKeyVisibility()
    }

    // MARK: - Physical keyboard

    fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val handled = onKeyDownInternal(keyCode, event)
        syncKeyVisibility()
        return handled
    }

    private fun onKeyDownInternal(keyCode: Int, event: KeyEvent): Boolean {
        if (latin.currentInputConnection == null) return false
        if (hwKeys.onKeyDown(keyCode, event)) return true
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (engine.composing.isNotEmpty() || engine.isInSpecialMode) {
                engine.handleEscape()
                return true
            }
            if (showingSuggestions) {
                clearSuggestions()
                return true
            }
        }
        return false
    }

    fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val handled = hwKeys.onKeyUp(keyCode, event)
        syncKeyVisibility()
        return handled
    }

    // MARK: - HardwareKeyHandler.Host

    override fun clearSuggestions() {
        showingSuggestions = false
        engine.clearCandidates()
        infoToIndex.clear()
        if (isActive()) refreshStrip() else latin.setNeutralSuggestionStrip()
        syncKeyVisibility()
    }

    private fun syncKeyVisibility() {
        val hideEnabled = Prefs.hideImpossibleKeys
        val valid = if (hideEnabled) engine.validNextKeys() else null
        if (keyVisibilityApplied && lastHideImpossibleKeys == hideEnabled &&
            lastValidNextKeys == valid
        ) return
        keyVisibilityApplied = true
        lastHideImpossibleKeys = hideEnabled
        lastValidNextKeys = valid
        latin.setNoneImeValidNextKeys(valid?.toHashSet(), hideEnabled)
    }

    override fun commitText(text: String) {
        commitRaw(text)
    }

    override fun handleLetter(ch: String) {
        handleLetterKey(ch)
    }

    override fun ensureShown() {
        latin.requestShowSelf(0)
    }

    // MARK: - Candidate strip

    fun refreshStrip() {
        if (!isActive()) return
        val strip = latin.getSuggestionStripViewForController() ?: return
        strip.updateVisibility(true, latin.isFullscreenMode)
        val candidates = engine.currentCandidates
        if (candidates.isEmpty()) {
            infoToIndex.clear()
            strip.clear()
            return
        }
        val list = ArrayList<SuggestedWords.SuggestedWordInfo>()
        val dummy = SuggestedWords.SuggestedWordInfo(
            engine.composing, "", SuggestedWords.SuggestedWordInfo.MAX_SCORE,
            SuggestedWords.SuggestedWordInfo.KIND_TYPED, null,
            SuggestedWords.SuggestedWordInfo.NOT_AN_INDEX,
            SuggestedWords.SuggestedWordInfo.NOT_A_CONFIDENCE
        )
        list.add(dummy)
        infoToIndex.clear()
        val count = minOf(candidates.size, SuggestedWords.MAX_SUGGESTIONS)
        for (i in 0 until count) {
            val info = SuggestedWords.SuggestedWordInfo(
                candidates[i], "", SuggestedWords.SuggestedWordInfo.MAX_SCORE - i,
                SuggestedWords.SuggestedWordInfo.KIND_CORRECTION, null,
                SuggestedWords.SuggestedWordInfo.NOT_AN_INDEX,
                SuggestedWords.SuggestedWordInfo.NOT_A_CONFIDENCE
            )
            list.add(info)
            infoToIndex[info] = i
        }
        val words = SuggestedWords(
            list, null, dummy, false, false, false,
            SuggestedWords.INPUT_STYLE_TYPING, SuggestedWords.NOT_A_SEQUENCE_NUMBER
        )
        strip.setSuggestions(words, false)
    }

    // MARK: - InputEngineDelegate

    override fun engineDidUpdateComposing(text: String) {
        showingSuggestions = false
        if (text.isEmpty()) {
            clearPreedit()
        } else {
            latin.currentInputConnection?.setComposingText(text, 1)
            preeditActive = true
        }
        refreshStrip()
        syncKeyVisibility()
    }

    override fun engineDidUpdateCandidates(candidates: List<String>) {
        if (showingSuggestions) {
            if (candidates.isEmpty()) {
                showingSuggestions = false
                refreshStrip()
            }
            syncKeyVisibility()
            return
        }
        refreshStrip()
        syncKeyVisibility()
    }

    override fun engineDidCommit(text: String) {
        latin.currentInputConnection?.commitText(text, 1)
        preeditActive = false
    }

    override fun engineDidCommitPair(left: String, right: String) = commitPair(left, right)

    override fun engineDidClearComposing() {
        clearPreedit()
        refreshStrip()
        syncKeyVisibility()
    }

    override fun engineDidShowToast(text: String) {
        Toast.makeText(latin, text, Toast.LENGTH_SHORT).show()
    }

    override fun engineDidShowCodeHint(text: String, duration: Double) {
        val toastDuration = if (duration > 2.0) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
        Toast.makeText(latin, text, toastDuration).show()
    }

    override fun engineDidDeleteBack() = deleteBackward()

    override fun engineDidSuggest(suggestions: List<String>) {
        if (hardKeyboardPresent() && !Prefs.suggestWithHardKeyboard &&
            !latin.isCandidatesBarOnlyMode()
        ) return
        showingSuggestions = true
        engine.setCandidates(suggestions)
        refreshStrip()
        syncKeyVisibility()
    }

    override fun engineDidPasteText(text: String) = commitRaw(text)
}
