package com.kottvse.suspiciouspigeon.wall

internal enum class CellAlignment { START, CENTER, END }

internal data class ArticleCell(
    val text: String = "",
    val heading: Boolean = false,
    val alignment: CellAlignment = CellAlignment.START
)

internal enum class TableAxis { ROW, COLUMN }

internal data class ArticleTable(
    val rows: List<List<ArticleCell>> = List(2) { row -> List(2) { ArticleCell(heading = row == 0) } },
    val borders: Boolean = true,
    val striped: Boolean = false,
    val compact: Boolean = false
) : ThreadBlock {
    init {
        require(rows.isNotEmpty() && rows.first().isNotEmpty() && rows.all { it.size == rows.first().size })
    }

    val width get() = rows.first().size
    val height get() = rows.size

    fun replace(row: Int, column: Int, cell: ArticleCell): ArticleTable {
        val updated = rows.toMutableList()
        updated[row] = rows[row].toMutableList().apply { set(column, cell) }
        return copy(rows = updated)
    }

    private fun transpose(data: List<List<ArticleCell>>) =
        List(data.first().size) { column -> data.map { it[column] } }

    private fun change(axis: TableAxis, edit: MutableList<List<ArticleCell>>.() -> Unit): ArticleTable {
        val lines = if (axis == TableAxis.ROW) rows else transpose(rows)
        val changed = lines.toMutableList().apply(edit)
        return copy(rows = if (axis == TableAxis.ROW) changed else transpose(changed))
    }

    fun move(axis: TableAxis, from: Int, to: Int) = change(axis) {
        add(to, removeAt(from))
    }

    fun insert(axis: TableAxis, index: Int, duplicate: Boolean = false) = change(axis) {
        val source = get(index.coerceAtMost(lastIndex))
        val cells = if (duplicate) source else source.mapIndexed { position, cell ->
            val heading = all { it[position].heading }
            cell.copy(text = "", heading = heading)
        }
        add(if (duplicate) index + 1 else index, cells)
    }

    fun delete(axis: TableAxis, index: Int) = change(axis) {
        if (size > 1) removeAt(index)
    }

    fun clear(axis: TableAxis, index: Int) = change(axis) {
        this[index] = this[index].map { it.copy(text = "") }
    }
}
