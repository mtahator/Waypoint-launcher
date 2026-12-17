package app.olauncher.core.ui

import android.content.Context
import android.content.res.ColorStateList
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import app.olauncher.R
import app.olauncher.core.waypoint
import app.olauncher.databinding.ItemWpRowBinding
import app.olauncher.features.appearance.ui.GlassStyler
import app.olauncher.helper.createDialog
import app.olauncher.helper.getColorFromAttr

/** Handle to a built row so pages can update it in place. */
class Row(val binding: ItemWpRowBinding) {
    var value: CharSequence?
        get() = binding.rowValue.text
        set(v) {
            binding.rowValue.text = v
            binding.rowValue.isVisible = !v.isNullOrEmpty()
        }
    var subtitle: CharSequence?
        get() = binding.rowSubtitle.text
        set(v) {
            binding.rowSubtitle.text = v
            binding.rowSubtitle.isVisible = !v.isNullOrEmpty()
        }
    var title: CharSequence?
        get() = binding.rowTitle.text
        set(v) {
            binding.rowTitle.text = v
        }

    fun setEnabled(enabled: Boolean) {
        binding.root.isEnabled = enabled
        binding.root.alpha = if (enabled) 1f else 0.45f
    }
}

/** Builds the sparse, text-first rows used by every Waypoint settings screen. */
class PageBuilder(private val container: LinearLayout) {
    val context: Context get() = container.context
    private val inflater = LayoutInflater.from(context)
    private val glass = context.waypoint.prefs.glassTheme

    fun clear() = container.removeAllViews()

    fun card(build: PageBuilder.() -> Unit): LinearLayout {
        val card = inflater.inflate(R.layout.item_wp_card, container, false) as LinearLayout
        if (glass) card.background = GlassStyler.card(context)
        container.addView(card)
        PageBuilder(card).build()
        return card
    }

    fun header(text: CharSequence): TextView = TextView(context, null, 0, if (glass) R.style.TextSmall else R.style.TextLarge).apply {
        this.text = text
        setShadowLayer(0f, 0f, 0f, 0)
        if (glass) {
            GlassStyler.styleCaption(this, accentDot = true)
            textSize = 12f
            alpha = 0.9f
            setPaddingRelative(dp(8), dp(12), dp(8), dp(10))
        } else {
            textSize = 20f
            setPaddingRelative(dp(8), dp(8), dp(8), dp(8))
        }
        markHeading()
        container.addView(this)
    }

    fun note(text: CharSequence): TextView = TextView(context, null, 0, R.style.TextSmallLight).apply {
        this.text = text
        textSize = 14f
        setShadowLayer(0f, 0f, 0f, 0)
        setLineSpacing(dp(2).toFloat(), 1f)
        setPaddingRelative(dp(8), dp(6), dp(8), dp(6))
        setTextIsSelectable(true)
        container.addView(this)
    }

    fun row(
        title: CharSequence,
        value: CharSequence? = null,
        subtitle: CharSequence? = null,
        onLongClick: ((Row) -> Unit)? = null,
        onClick: ((Row) -> Unit)? = null,
    ): Row {
        val b = ItemWpRowBinding.inflate(inflater, container, false)
        if (glass) {
            GlassStyler.styleCaption(b.rowValue)
            b.rowValue.textSize = 13f
        }
        val row = Row(b)
        row.title = title
        // a long value ("English (United States) · Not downloaded") would wrap into a narrow column on the
        // right: show it under the title instead
        val long = (value?.length ?: 0) > (if (glass) 14 else 22)
        row.value = if (long) null else value
        row.subtitle = if (long) listOfNotNull(value, subtitle).joinToString("\n") else subtitle
        if (onClick != null) b.root.setOnClickListener { onClick(row) } else {
            b.root.isClickable = false
            b.root.background = null
        }
        if (onLongClick != null) b.root.setOnLongClickListener { onLongClick(row); true }
        container.addView(b.root)
        return row
    }

    /** A row that opens another page: the chevron tells it apart from rows that change a value in place. */
    fun link(title: CharSequence, subtitle: CharSequence? = null, onClick: () -> Unit): Row =
        row(title, "\u203A", subtitle) { onClick() }

    /** On/Off row; the value text mirrors upstream's settings style. */
    fun toggle(title: CharSequence, checked: Boolean, subtitle: CharSequence? = null, onChange: (Boolean) -> Unit): Row {
        var state = checked
        val row = row(title, onOff(state), subtitle) { r ->
            state = !state
            r.value = onOff(state)
            onChange(state)
        }
        row.binding.root.contentDescription = "$title, ${onOff(state)}"
        return row
    }

    /** Labelled slider (SeekBar) with a live value; [onChange] fires for user moves only. */
    fun slider(title: CharSequence, value: Int, max: Int, step: Int = 1, label: (Int) -> String, onChange: (Int) -> Unit): SeekBar {
        val row = row(title, label(value))
        val primary = context.getColorFromAttr(R.attr.primaryColor)
        val bar = SeekBar(context).apply {
            this.max = max / step
            progress = value / step
            contentDescription = title
            minimumHeight = dp(48)
            progressTintList = ColorStateList.valueOf(primary)
            progressBackgroundTintList = ColorStateList.valueOf(primary)
            thumbTintList = ColorStateList.valueOf(if (glass) GlassStyler.ACCENT_RED else primary)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    val v = progress * step
                    row.value = label(v)
                    if (fromUser) onChange(v)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar) = Unit
            })
        }
        container.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return bar
    }

    fun onOff(on: Boolean): String = context.getString(if (on) R.string.on else R.string.off)

    fun add(view: View): View {
        container.addView(view)
        return view
    }

    fun space(heightDp: Int = 8) {
        container.addView(View(context), ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp)))
    }

    fun dp(v: Int) = (v * context.resources.displayMetrics.density).toInt()

    private fun TextView.markHeading() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) isAccessibilityHeading = true
    }
}

/** Single-line (or multi-line) text prompt in the app's dialog style. */
fun Context.promptText(
    @StringRes title: Int,
    initial: String = "",
    @StringRes hint: Int = 0,
    multiLine: Boolean = false,
    numeric: Boolean = false,
    /** Overrides the keyboard type (URLs, passwords…). */
    inputType: Int? = null,
    onDone: (String) -> Unit,
) {
    lateinit var field: EditText
    createDialog(title, R.string.okay, onAction = { onDone(field.text.toString()) }, content = { parent ->
        EditText(parent.context).apply {
            field = this
            setText(initial)
            setSelection(initial.length)
            if (hint != 0) setHint(hint)
            this.inputType = when {
                inputType != null -> inputType
                numeric -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                multiLine -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            }
            // long texts (a pasted profile) scroll inside the field instead of pushing the dialog off screen
            if (!multiLine) maxLines = 1 else { minLines = 3; maxLines = 10; isVerticalScrollBarEnabled = true }
            styleInput()
            layoutParams = ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = (16 * resources.displayMetrics.density).toInt() }
        }
    }).also {
        it.showRespectingStatusBar()
        field.focusAndShowKeyboard()
    }
}

/** Gives [this] field focus and opens the keyboard once the dialog window can take input. */
fun EditText.focusAndShowKeyboard() {
    post {
        if (!requestFocus()) return@post
        context.getSystemService(InputMethodManager::class.java)?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
    }
}

/** Simple choice list in the app's dialog style. */
fun Context.chooseOne(@StringRes title: Int, options: List<CharSequence>, onChoose: (Int) -> Unit) {
    lateinit var dialog: app.olauncher.helper.OlDialog
    dialog = createDialog(title, R.string.close, content = { parent ->
        // Long lists (languages, cities…) scroll inside the dialog, capped at 60% of the screen height
        val maxHeight = (parent.resources.displayMetrics.heightPixels * 0.6f).toInt()
        val column = LinearLayout(parent.context).apply {
            orientation = LinearLayout.VERTICAL
            val builder = PageBuilder(this)
            options.forEachIndexed { i, label ->
                builder.row(label) {
                    onChoose(i)
                    dialog.dismiss()
                }
            }
        }
        object : android.widget.ScrollView(parent.context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                super.onMeasure(widthMeasureSpec, android.view.View.MeasureSpec.makeMeasureSpec(maxHeight, android.view.View.MeasureSpec.AT_MOST))
            }
        }.apply {
            isVerticalScrollBarEnabled = true
            isFillViewport = false
            addView(column)
            layoutParams = ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = (12 * resources.displayMetrics.density).toInt() }
        }
    })
    dialog.showRespectingStatusBar()
}

/** Theme-aware text colors for EditTexts created in code (matches upstream's primaryColor tokens). */
fun EditText.styleInput() {
    setTextColor(context.getColorFromAttr(R.attr.primaryColor))
    setHintTextColor(context.getColorFromAttr(R.attr.primaryColorTrans50))
}
