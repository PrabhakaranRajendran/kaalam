package com.prabhu.kaalam.data

import android.content.Context
import java.io.File
import java.time.LocalDate

/**
 * Copies of the data kept on the phone (besides Google Drive):
 * - one per day for the last 14 days
 * - one taken just before every restore (last 5)
 * They make sure an update, a crash or a bad restore can never wipe your list.
 */
object Snapshots {
    private const val KEEP_DAILY = 14
    private const val KEEP_RESTORE = 5

    data class Snap(val file: File, val label: String, val people: Int)

    private fun dir(ctx: Context) = File(ctx.filesDir, "snapshots").apply { mkdirs() }

    /** Once a day: copy the current data file (only if it reads correctly). */
    fun daily(ctx: Context, current: File) {
        if (!current.exists()) return
        val target = File(dir(ctx), "daily_${LocalDate.now()}.json")
        if (target.exists()) return
        val text = current.readText()
        if (runCatching { Store.fromJson(text) }.isFailure) return
        target.writeText(text)
        dir(ctx).listFiles { f -> f.name.startsWith("daily_") }?.sortedByDescending { it.name }?.drop(KEEP_DAILY)?.forEach { it.delete() }
    }

    fun keepBeforeRestore(ctx: Context, current: File) {
        if (!current.exists()) return
        current.copyTo(File(dir(ctx), "before-restore_${System.currentTimeMillis()}.json"), overwrite = true)
        dir(ctx).listFiles { f -> f.name.startsWith("before-restore_") }?.sortedByDescending { it.name }?.drop(KEEP_RESTORE)?.forEach { it.delete() }
    }

    fun list(ctx: Context): List<Snap> =
        (dir(ctx).listFiles()?.toList() ?: emptyList()).sortedByDescending { it.lastModified() }.mapNotNull { f ->
            val d = runCatching { Store.fromJson(f.readText()) }.getOrNull() ?: return@mapNotNull null
            val label = when {
                f.name.startsWith("daily_") -> "Daily copy · " + runCatching {
                    LocalDate.parse(f.name.removePrefix("daily_").removeSuffix(".json")).format(Texts.eeeeDMMMMyyyy)
                }.getOrDefault(f.name)
                else -> "Before a restore · " + java.time.Instant.ofEpochMilli(f.lastModified())
                    .atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(Texts.dMMMyyyy)
            }
            Snap(f, label, d.people.size)
        }

    fun newestGood(ctx: Context): AppData? =
        (dir(ctx).listFiles()?.toList() ?: emptyList()).sortedByDescending { it.lastModified() }
            .firstNotNullOfOrNull { runCatching { Store.fromJson(it.readText()) }.getOrNull() }
}
