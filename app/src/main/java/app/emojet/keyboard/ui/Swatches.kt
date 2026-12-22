package app.emojet.keyboard.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import app.emojet.keyboard.R
import app.emojet.keyboard.custom.EmojiRecipe
import app.emojet.keyboard.style.ColorTools
import com.google.android.material.dialog.MaterialAlertDialogBuilder

internal fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

/** Pastille de couleur, entourée si elle est choisie. */
internal fun colorSwatch(context: Context, color: Int, selected: Boolean = false): Drawable = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(color)
    setSize(context.dp(36), context.dp(36))
    setStroke(context.dp(if (selected) 4 else 1), if (selected) 0xFFFF8F00.toInt() else 0x55888888)
}

/** Liste à choix unique dont chaque ligne montre un aperçu (pastille à gauche, police du texte). */
internal object ChoiceDialog {

    class Item(val label: CharSequence, val icon: Drawable? = null, val typeface: Typeface? = null)

    fun show(context: Context, title: Int, items: List<Item>, selected: Int, onPick: (Int) -> Unit) {
        val adapter = object : ArrayAdapter<Item>(context, android.R.layout.simple_list_item_single_choice, items) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent) as TextView
                val item = items[position]
                view.text = item.label
                view.typeface = item.typeface ?: Typeface.DEFAULT
                view.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (item.typeface != null) 20f else 16f)
                item.icon?.setBounds(0, 0, context.dp(40), context.dp(28))
                view.setCompoundDrawablesRelative(item.icon, null, null, null)
                view.compoundDrawablePadding = context.dp(14)
                return view
            }
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setSingleChoiceItems(adapter, selected) { dialog, which -> dialog.dismiss(); onPick(which) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}

/** Choix d'une couleur : palette toute prête, puis réglage libre teinte / vivacité / luminosité. */
internal object ColorPickerDialog {

    /** [onPick] reçoit 0 pour « Automatique » (proposé si [allowAuto]). */
    @SuppressLint("SetTextI18n") // code hexadécimal
    fun show(context: Context, title: Int, initial: Int, allowAuto: Boolean, onPick: (Int) -> Unit): AlertDialog {
        var color = if (initial != 0) initial else EmojiRecipe.DEFAULT_COLOR
        val hsv = FloatArray(3)
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(20), context.dp(12), context.dp(20), 0)
        }
        val preview = TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        }
        column.addView(preview, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, context.dp(48)))

        val bars = ArrayList<SeekBar>()
        fun refresh(updateBars: Boolean) {
            preview.background = GradientDrawable().apply { cornerRadius = context.dp(12).toFloat(); setColor(color) }
            preview.setTextColor(ColorTools.readableOn(color))
            preview.text = "#%06X".format(color and 0xFFFFFF)
            if (updateBars) {
                Color.colorToHSV(color, hsv)
                bars[0].progress = hsv[0].toInt()
                bars[1].progress = (hsv[1] * 100).toInt()
                bars[2].progress = (hsv[2] * 100).toInt()
            }
        }

        val grid = GridLayout(context).apply { columnCount = 6; setPadding(0, context.dp(12), 0, context.dp(4)) }
        EmojiRecipe.PALETTE.forEach { c ->
            grid.addView(View(context).apply {
                background = colorSwatch(context, c)
                contentDescription = "#%06X".format(c and 0xFFFFFF)
                setOnClickListener { color = c; refresh(updateBars = true) }
            }, GridLayout.LayoutParams().apply {
                width = context.dp(38); height = context.dp(38)
                setMargins(context.dp(4), context.dp(4), context.dp(4), context.dp(4))
            })
        }
        column.addView(grid)

        for ((label, max) in listOf(R.string.color_hue to 360, R.string.color_saturation to 100, R.string.color_brightness to 100)) {
            column.addView(TextView(context).apply { setText(label) })
            val bar = SeekBar(context).apply {
                this.max = max
                contentDescription = context.getString(label)
                setPadding(context.dp(12), context.dp(8), context.dp(12), context.dp(12))
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                        if (!fromUser) return
                        color = Color.HSVToColor(floatArrayOf(bars[0].progress.toFloat(), bars[1].progress / 100f, bars[2].progress / 100f))
                        refresh(updateBars = false)
                    }
                    override fun onStartTrackingTouch(bar: SeekBar) = Unit
                    override fun onStopTrackingTouch(bar: SeekBar) = Unit
                })
            }
            bars += bar
            column.addView(bar)
        }
        refresh(updateBars = true)

        return MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setView(ScrollView(context).apply { addView(column) })
            .setPositiveButton(android.R.string.ok) { _, _ -> onPick(color) }
            .setNegativeButton(android.R.string.cancel, null)
            .apply { if (allowAuto) setNeutralButton(R.string.color_auto) { _, _ -> onPick(0) } }
            .show()
    }
}
