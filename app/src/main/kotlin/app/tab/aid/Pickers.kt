package app.tab.aid

import android.app.Activity
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.DatePicker
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Calendar

/** Custom pickers that replace native selects and date dialogs, like the web. */
object Pickers {
    fun choose(
        activity: Activity,
        title: String,
        options: List<String>,
        selected: Int,
        onPick: (Int) -> Unit
    ) {
        val sheet = AceSheet(activity, title)
        val inflater = LayoutInflater.from(activity)
        val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val rows = mutableListOf<View>()
        var current = selected
        val gap = (8 * activity.resources.displayMetrics.density).toInt()
        val shadow = (2 * activity.resources.displayMetrics.density).toInt()

        fun paint() {
            rows.forEachIndexed { i, row ->
                val on = i == current
                row.setBackgroundResource(if (on) R.drawable.bg_ace_input_selected else R.drawable.bg_ace_input)
                row.findViewById<TextView>(R.id.label).setTextColor(
                    activity.getColor(if (on) R.color.ace_surface else R.color.ace_fg)
                )
                row.findViewById<ImageView>(R.id.check).visibility = if (on) View.VISIBLE else View.INVISIBLE
            }
        }

        options.chunked(2).forEachIndexed { rowIndex, pair ->
            val line = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEachIndexed { col, text ->
                val index = rowIndex * 2 + col
                val row = inflater.inflate(R.layout.item_option, line, false)
                row.findViewById<TextView>(R.id.label).text = text
                row.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    .apply {
                        rightMargin = if (col == 0) gap else shadow
                        bottomMargin = gap
                    }
                row.setOnClickListener {
                    current = index
                    paint()
                    onPick(index)
                    row.postDelayed({ sheet.dismiss() }, 170)
                }
                Motion.pressable(row, 0.98f)
                rows.add(row)
                line.addView(row)
            }
            if (pair.size == 1) {
                line.addView(View(activity), LinearLayout.LayoutParams(0, 1, 1f))
            }
            list.addView(line)
        }
        paint()
        sheet.setContent(list)
        sheet.show()
    }

    fun date(
        activity: Activity,
        title: String,
        initial: Calendar,
        onPick: (year: Int, month: Int, day: Int) -> Unit
    ) {
        val sheet = AceSheet(activity, title)
        val view = LayoutInflater.from(activity).inflate(R.layout.sheet_date, null)
        val picker = view.findViewById<DatePicker>(R.id.picker)
        picker.maxDate = System.currentTimeMillis()
        picker.init(
            initial.get(Calendar.YEAR),
            initial.get(Calendar.MONTH),
            initial.get(Calendar.DAY_OF_MONTH),
            null
        )
        view.findViewById<Button>(R.id.done).setOnClickListener {
            onPick(picker.year, picker.month, picker.dayOfMonth)
            sheet.dismiss()
        }
        sheet.setContent(view)
        sheet.show()
    }
}
