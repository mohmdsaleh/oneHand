package com.appname.onehand.core.actions

import android.content.Context
import android.content.Intent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector

enum class ActionCategory(@StringRes val labelRes: Int) {
    NAVIGATION(R.string.cat_navigation),
    DEVICE(R.string.cat_device),
    MEDIA(R.string.cat_media),
    TEXT(R.string.cat_text),
    OPEN(R.string.cat_open),
    DEVELOPER(R.string.cat_developer),
}

/** Icon of an item shown in the pie: a vector or an app icon bitmap. */
sealed interface PieIcon {
    data class Vector(val image: ImageVector) : PieIcon
    data class Bitmap(val image: ImageBitmap) : PieIcon

    /** Short text used instead of an icon. */
    data class Text(val text: String) : PieIcon
}

/**
 * Capabilities of the running accessibility service that actions need.
 * Implemented by the overlay service; null while the service is not running.
 */
interface ActionHost {
    val foregroundPackage: String?

    /** Package of the window that is active right now, read live (not from remembered events). */
    fun activePackage(): String?
    fun performGlobal(action: Int): Boolean
    fun rootNode(): AccessibilityNodeInfo?
    fun scroll(forward: Boolean, toEnd: Boolean): Boolean
    fun switchToNextKeyboard(): Boolean
    fun showModule(moduleId: String)
    fun openRing(ringId: String)
    fun showAppDrawer()

    /** Opens the mouse pad (or closes it when it is open). */
    fun showMousePad()

    /** Opens the floating keyboard that sends real key events (or closes it when it is open). */
    fun showKeyboard()

    /** Opens the notes window on a new note; with [fromClipboard] the note starts with the last copied text. */
    fun newNote(fromClipboard: Boolean)

    /** Pastes the last copied item into the focused field. @return false when nothing could be pasted. */
    fun pasteClipboard(): Boolean

    /** Backspace, Enter, arrows … in the focused field through accessibility (no Shizuku needed). */
    fun editText(op: com.appname.onehand.core.model.TextEdit): Boolean

    /** A picture of what is on the screen right now, or null when the system refuses (Android 10 or older, a protected screen). */
    suspend fun captureScreen(displayId: Int = 0): android.graphics.Bitmap?

    /** Starts reading the text on the screen: take a picture, let the user pick the whole screen or a box, show the text. */
    fun startOcr()

    /** Like [startOcr], but the picked part of the screen is put on the shelf. */
    fun shelfScreenshot()

    /** Smart screenshot: pick a part of the screen, then decide what to do with it. */
    fun startSnip()

    /** Takes a photo and opens it in the drawing editor. */
    fun takePhoto()

    /** Opens the saved drawings, to keep editing one. */
    fun openDrawings()

    /** Starts or stops sending everything that is copied to the shelf. */
    fun toggleCollect()

    /** Opens the small floating browser, or folds and unfolds it. */
    fun toggleQuickBrowser()

    /** Freezes the screen so its text can be picked and searched. */
    fun startScreenSearch()

    /** The words on screen, as the apps themselves describe them, with their places. */
    suspend fun screenWords(displayId: Int = 0): List<com.appname.onehand.core.model.ScreenWord>

    /** Starts or stops turning what is touched into the steps of a guide. */
    fun toggleGuideRecording()

    /** The words of what is at that place on screen. */
    fun labelAt(x: Int, y: Int): String?

    /** Opens the text editor with its documents. */
    fun openTextEditor()

    /** Rewrites the text or moves the selection of the field being typed in; false when there is none. */
    fun transformField(change: (com.appname.onehand.core.model.EditState) -> com.appname.onehand.core.model.EditState?): Boolean

    /** Copy (c), cut (x), paste (v) or select all (a) in the field being typed in, without real key presses. */
    fun fieldCommand(letter: Char): Boolean

    /** Whether two apps are sharing the screen right now. */
    fun isSplitScreen(): Boolean

    /** A screenshot of a whole page: scrolls and joins the pictures. */
    fun startLongShot()

    /** Scrolls by dragging slowly from [fromY] to [toY], without a fling. @return false when a touch interrupted it. */
    suspend fun dragScroll(x: Float, fromY: Float, toY: Float): Boolean

    /** Boxes (in screen pixels) of what the apps on screen are made of: pictures, text, buttons, cards. */
    suspend fun screenElements(displayId: Int = 0): List<com.appname.onehand.core.model.SelBox>

    /** Opens the pie at the handle without a swipe (used by hardware-keyboard shortcuts). */
    fun showPie()

    /** Types [text] into the focused field (Arabic and any other script), like pasting it. @return false when no field has focus. */
    fun insertText(text: String): Boolean

    /** Opens (or closes, when already open) a floating window of user-defined buttons. */
    fun showButtonPanel(spec: com.appname.onehand.core.model.PanelSpec)

    /** The on-screen keyboard's Shift is armed (or let go): the next tap that moves the caret selects text up to it. */
    fun setShiftSelect(armed: Boolean)

    /** Swipes along the bottom edge, which is how gesture navigation switches to the previous app. */
    fun swipeAlongBottom(rightward: Boolean): Boolean
}

/** Everything an action may use while executing. */
class ActionContext(
    val context: Context,
    val host: ActionHost?,
    val shell: ShizukuShell,
    val controls: SystemControls,
    val recents: RecentApps,
) {
    fun start(intent: Intent): Boolean = runCatching {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun startFirst(vararg intents: Intent): Boolean = intents.any { start(it) }

    fun toast(@StringRes res: Int, vararg args: Any) {
        Toast.makeText(context, context.getString(res, *args), Toast.LENGTH_SHORT).show()
    }

    fun toast(text: String) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    fun requireHost(): ActionHost? {
        if (host == null) toast(R.string.toast_service_off)
        return host
    }
}

/** A built-in action. Every catalog entry is an instance of a class implementing this. */
interface Action {
    val id: String
    @get:StringRes val titleRes: Int
    @get:StringRes val subtitleRes: Int
    val category: ActionCategory
    val icon: ImageVector
    val requirements: List<Requirement>
    val minSdk: Int
    suspend fun execute(ctx: ActionContext): Boolean
}
