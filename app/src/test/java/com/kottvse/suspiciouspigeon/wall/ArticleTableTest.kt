package com.kottvse.suspiciouspigeon.wall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleTableTest {
    private val first = ArticleCell("A", heading = true, alignment = CellAlignment.END)
    private val table = ArticleTable(listOf(
        listOf(first, ArticleCell("B", heading = true)),
        listOf(ArticleCell("C"), ArticleCell("D")),
        listOf(ArticleCell("E"), ArticleCell("F"))
    ), borders = false, striped = true, compact = true)

    @Test fun movingAcrossBothAxesKeepsFormattingAndUndoSnapshot() {
        val moved = table.move(TableAxis.ROW, 0, 2).move(TableAxis.COLUMN, 0, 1)
        assertEquals(first, moved.rows[2][1])
        assertEquals("D", moved.rows[0][0].text)
        assertEquals(first, table.rows[0][0])
        assertEquals(table, moved.move(TableAxis.COLUMN, 1, 0).move(TableAxis.ROW, 2, 0))
    }

    @Test fun insertsAndDeletesAtSelectedPositionOnRectangularTable() {
        val expanded = table.insert(TableAxis.ROW, 1).insert(TableAxis.COLUMN, 1)
        assertEquals(4, expanded.height)
        assertEquals(3, expanded.width)
        assertTrue(expanded.rows[1].all { it.text.isEmpty() })
        assertTrue(expanded.rows[0][1].heading)
        assertEquals("D", expanded.rows[2][2].text)
        assertEquals(table, expanded.delete(TableAxis.ROW, 1).delete(TableAxis.COLUMN, 1))
    }

    @Test fun duplicatedColumnCanBeClearedIndependently() {
        val copied = table.insert(TableAxis.COLUMN, 0, duplicate = true)
        val cleared = copied.clear(TableAxis.COLUMN, 1)
        assertEquals(first, cleared.rows[0][0])
        assertEquals(first.copy(text = ""), cleared.rows[0][1])
        assertEquals(first, copied.rows[0][1])
    }

    @Test fun lastCellCannotBeRemoved() {
        val single = ArticleTable(listOf(listOf(first)))
        assertEquals(single, single.delete(TableAxis.ROW, 0).delete(TableAxis.COLUMN, 0))
    }
}
