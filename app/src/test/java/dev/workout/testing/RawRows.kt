package dev.workout.testing

import android.database.Cursor
import dev.workout.data.local.AppDatabase

/** A stored row, read straight from SQLite with no soft-delete filtering. Tests only. */
data class RawRow(val values: Map<String, Any?>) {
    val createdAt: Long get() = values["createdAt"] as Long
    val updatedAt: Long get() = values["updatedAt"] as Long
    val deletedAt: Long? get() = values["deletedAt"] as Long?
    operator fun get(column: String): Any? = values[column]
}

fun AppDatabase.rawRow(table: String, id: String): RawRow =
    queryRows("SELECT * FROM $table WHERE id = ?", id).single()

fun AppDatabase.rawRows(table: String): List<RawRow> = queryRows("SELECT * FROM $table")

private fun AppDatabase.queryRows(sql: String, vararg args: Any): List<RawRow> =
    openHelper.readableDatabase.query(sql, args).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(
                    RawRow(
                        (0 until cursor.columnCount).associate { i ->
                            cursor.getColumnName(i) to when (cursor.getType(i)) {
                                Cursor.FIELD_TYPE_NULL -> null
                                Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(i)
                                Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(i)
                                else -> cursor.getString(i)
                            }
                        },
                    ),
                )
            }
        }
    }
