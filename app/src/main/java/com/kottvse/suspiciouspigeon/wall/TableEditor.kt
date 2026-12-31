package com.kottvse.suspiciouspigeon.wall

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.DragEvent
import android.view.Gravity
import android.view.Menu
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import com.kottvse.suspiciouspigeon.R

internal fun TextView.applyTableStyle(table: ArticleTable, row: Int, column: Int, selected: Boolean = false) {
    val cell = table.rows[row][column]
    val density = resources.displayMetrics.density
    val space = ((if (table.compact) 4 else 9) * density).toInt()
    setPadding(space, space, space, space)
    minHeight = ((if (table.compact) 32 else 46) * density).toInt()
    textSize = if (table.compact) 13f else 15f
    gravity = Gravity.CENTER_VERTICAL or when (cell.alignment) {
        CellAlignment.START -> Gravity.START
        CellAlignment.CENTER -> Gravity.CENTER_HORIZONTAL
        CellAlignment.END -> Gravity.END
    }
    typeface = if (cell.heading) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    background = GradientDrawable().apply {
        val color = when {
            cell.heading -> R.color.surface_disabled
            table.striped && row % 2 == 1 -> R.color.block
            else -> R.color.surface_secondary
        }
        setColor(context.getColor(color))
        if (selected) setStroke((2 * density).toInt(), context.getColor(R.color.navigation_active))
        else if (table.borders) setStroke((density / 2).toInt().coerceAtLeast(1), context.getColor(R.color.outline))
    }
}

internal class TableEditor(
    initial: ArticleTable,
    private val container: LinearLayout,
    private val input: (String) -> EditText,
    private val checkpoint: () -> Unit,
    private val update: (ArticleTable) -> Unit
) {
    private val context = container.context
    private val sheet = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val scroll = HorizontalScrollView(context).apply { addView(sheet) }
    private val address = control("Таблица")
    private val cells = mutableListOf<List<EditText>>()
    private var table = initial
    private var row = 0
    private var column = 0
    private val rowAxis = TableAxis.ROW
    private val columnAxis = TableAxis.COLUMN
    private val maxRows = 30
    private val maxColumns = 12

    init {
        val actions = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        address.setOnClickListener { menu(it) }
        actions.addView(address, LinearLayout.LayoutParams(0, dp(44), 1f))
        actions.addView(control("＋↓").apply {
            contentDescription = "Вставить строку ниже"
            setOnClickListener { insert(rowAxis, row + 1) }
        }, LinearLayout.LayoutParams(dp(48), dp(44)))
        actions.addView(control("＋→").apply {
            contentDescription = "Вставить столбец справа"
            setOnClickListener { insert(columnAxis, column + 1) }
        }, LinearLayout.LayoutParams(dp(48), dp(44)))
        container.addView(actions)
        container.addView(scroll)
        drawGrid()
    }

    private fun drawGrid() {
        sheet.removeAllViews()
        cells.clear()
        val width = dp(if (table.compact) 90 else 112)
        val top = LinearLayout(context)
        top.addView(control("⋯").apply {
            contentDescription = "Действия с таблицей"
            setOnClickListener { menu(it) }
        }, dp(40), dp(40))
        repeat(table.width) { c -> top.addView(handle(columnAxis, c), width, dp(40)) }
        sheet.addView(top)
        table.rows.forEachIndexed { r, values ->
            val line = LinearLayout(context)
            line.addView(handle(rowAxis, r), LinearLayout.LayoutParams(dp(40), -1))
            cells.add(values.mapIndexed { c, cell ->
                val field = input(cell.text)
                field.setSingleLine()
                field.contentDescription = "Ячейка ${name(r, c)}"
                field.applyTableStyle(table, r, c)
                val previousFocus = field.onFocusChangeListener
                field.setOnFocusChangeListener { view, active ->
                    previousFocus?.onFocusChange(view, active)
                    if (active) select(r, c)
                }
                field.setOnClickListener { select(r, c) }
                field.doAfterTextChanged { value ->
                    table = table.replace(r, c, table.rows[r][c].copy(text = value.toString()))
                    update(table)
                }
                dropTarget(field, r, c)
                line.addView(field, LinearLayout.LayoutParams(width, -2))
                field
            })
            sheet.addView(line)
        }
        select(row, column)
    }

    private fun name(r: Int, c: Int) = "${'A' + c}${r + 1}"

    private fun select(r: Int, c: Int) {
        cells.getOrNull(row)?.getOrNull(column)?.applyTableStyle(table, row, column)
        row = r
        column = c
        cells[r][c].applyTableStyle(table, r, c, true)
        address.text = "${name(r, c)}  ·  Таблица  ▾"
        address.contentDescription = "Действия с ячейкой ${name(r, c)}"
    }

    private inner class Drag(val axis: TableAxis, val index: Int) {
        val owner = this@TableEditor
    }

    private fun handle(axis: TableAxis, index: Int): TextView {
        val vertical = axis == rowAxis
        val title = if (vertical) (index + 1).toString() else ('A' + index).toString()
        return control(title).apply {
            contentDescription = (if (vertical) "Строка " else "Столбец ") + title + ". Удерживайте для перемещения"
            setBackgroundColor(context.getColor(R.color.surface_secondary))
            setOnClickListener {
                if (vertical) select(index, column) else select(row, index)
                menu(it)
            }
            setOnLongClickListener {
                it.startDragAndDrop(null, View.DragShadowBuilder(it), Drag(axis, index), 0)
            }
            dropTarget(this, if (vertical) index else -1, if (vertical) -1 else index)
        }
    }

    private fun dropTarget(view: View, r: Int, c: Int) {
        view.setOnDragListener { target, event ->
            val drag = event.localState as? Drag ?: return@setOnDragListener false
            val to = if (drag.axis == rowAxis) r else c
            if (drag.owner !== this || to < 0) return@setOnDragListener false
            when (event.action) {
                DragEvent.ACTION_DRAG_ENTERED -> target.alpha = 0.45f
                DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED -> target.alpha = 1f
                DragEvent.ACTION_DROP -> {
                    target.alpha = 1f
                    if (drag.index != to) target.post { move(drag.axis, drag.index, to) }
                }
            }
            true
        }
    }

    private fun change(next: ArticleTable, r: Int = row, c: Int = column) {
        if (table == next && row == r && column == c) return
        val restore = cells.any { line -> line.any { it.hasFocus() } }
        checkpoint()
        table = next
        update(table)
        row = r.coerceIn(table.rows.indices)
        column = c.coerceIn(0, table.width - 1)
        drawGrid()
        val cell = cells[row][column]
        if (restore) {
            cell.requestFocus()
            cell.setSelection(cell.length())
        }
        scroll.post { scroll.smoothScrollTo((cell.left - dp(40)).coerceAtLeast(0), 0) }
    }

    private fun insert(axis: TableAxis, index: Int, duplicate: Boolean = false) {
        if (if (axis == rowAxis) table.height >= maxRows else table.width >= maxColumns) {
            android.widget.Toast.makeText(context, "Максимум $maxRows строк и $maxColumns столбцов",
                android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val destination = if (duplicate) index + 1 else index
        axisChange(table.insert(axis, index, duplicate), axis, destination)
    }

    private fun move(axis: TableAxis, from: Int, to: Int) = axisChange(table.move(axis, from, to), axis, to)

    private fun axisChange(next: ArticleTable, axis: TableAxis, destination: Int) {
        if (axis == rowAxis) change(next, r = destination) else change(next, c = destination)
    }

    private fun menu(anchor: View) {
        val popup = PopupMenu(context, anchor)
        val menu = popup.menu
        fun Menu.action(title: String, run: () -> Unit) =
            add(title).setOnMenuItemClickListener { run(); true }
        fun toggle(title: String, checked: Boolean, run: () -> Unit) {
            menu.action(title, run).apply { isCheckable = true; isChecked = checked }
        }
        val current = table.rows[row][column]
        menu.addSubMenu("Вставить").apply {
            action("Строку выше") { insert(rowAxis, row) }
            action("Строку ниже") { insert(rowAxis, row + 1) }
            action("Столбец слева") { insert(columnAxis, column) }
            action("Столбец справа") { insert(columnAxis, column + 1) }
        }
        menu.addSubMenu("Переместить").apply {
            if (row > 0) action("Строку вверх") { move(rowAxis, row, row - 1) }
            if (row < table.height - 1) action("Строку вниз") { move(rowAxis, row, row + 1) }
            if (column > 0) action("Столбец влево") { move(columnAxis, column, column - 1) }
            if (column < table.width - 1) action("Столбец вправо") { move(columnAxis, column, column + 1) }
            item.isEnabled = size() > 0
        }
        menu.addSubMenu("Выровнять").apply {
            listOf("По левому краю", "По центру", "По правому краю").forEachIndexed { i, label ->
                val alignment = CellAlignment.entries[i]
                action(label) { change(table.replace(row, column, current.copy(alignment = alignment))) }
                    .apply { isCheckable = true; isChecked = alignment == current.alignment }
            }
        }
        menu.addSubMenu("Дублировать").apply {
            action("Строку") { insert(rowAxis, row, true) }
            action("Столбец") { insert(columnAxis, column, true) }
        }
        menu.addSubMenu("Очистить или удалить").apply {
            action("Очистить ячейку") { change(table.replace(row, column, current.copy(text = ""))) }
            action("Очистить строку") { change(table.clear(rowAxis, row)) }
            action("Очистить столбец") { change(table.clear(columnAxis, column)) }
            if (table.height > 1) action("Удалить строку") { change(table.delete(rowAxis, row)) }
            if (table.width > 1) action("Удалить столбец") { change(table.delete(columnAxis, column)) }
        }
        toggle("Ячейка-заголовок", current.heading) {
            change(table.replace(row, column, current.copy(heading = !current.heading)))
        }
        toggle("Прозрачные границы", !table.borders) { change(table.copy(borders = !table.borders)) }
        toggle("Чередование строк", table.striped) { change(table.copy(striped = !table.striped)) }
        toggle("Компактный вид", table.compact) { change(table.copy(compact = !table.compact)) }
        popup.show()
    }

    private fun control(value: String) = TextView(context).apply {
        text = value
        gravity = Gravity.CENTER
        textSize = 15f
        setTextColor(context.getColor(R.color.navigation_active))
        isFocusable = true
    }

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density + 0.5f).toInt()
}
