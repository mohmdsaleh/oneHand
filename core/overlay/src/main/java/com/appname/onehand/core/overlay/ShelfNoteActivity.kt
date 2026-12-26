package com.appname.onehand.core.overlay

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout

/** Writing a new note for the shelf, or changing one. A normal activity, so the keyboard always works. */
class ShelfNoteActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.getStringExtra(EXTRA_ID)
        ShelfStore.load(this)
        val old = ShelfStore.items.value.firstOrNull { it.id == id }
        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()
        val field = EditText(this).apply {
            setText(old?.text.orEmpty())
            setSelection(text.length)
            setHint(R.string.shelf_note_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 3
            maxLines = 8
        }
        val save = Button(this).apply {
            setText(R.string.snip_done)
            setOnClickListener {
                val words = field.text.toString()
                if (old == null) ShelfStore.addText(this@ShelfNoteActivity, words) else ShelfStore.updateText(this@ShelfNoteActivity, old.id, words)
                finish()
            }
        }
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad, pad, pad, pad)
                addView(field)
                addView(save)
            },
        )
        window.setGravity(Gravity.TOP)
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        field.requestFocus()
    }

    override fun onStart() {
        super.onStart()
        // The shelf window is drawn above activities; it steps aside while this one is open.
        ShelfBridge.hide?.invoke(true)
    }

    override fun onStop() {
        ShelfBridge.hide?.invoke(false)
        super.onStop()
    }

    companion object {
        private const val EXTRA_ID = "id"

        fun open(context: Context, id: String? = null) {
            val intent = Intent(context, ShelfNoteActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (id != null) intent.putExtra(EXTRA_ID, id)
            runCatching { context.startActivity(intent, sameScreen(context)) }
        }
    }
}
