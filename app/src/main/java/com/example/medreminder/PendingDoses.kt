package com.example.medreminder

import android.content.Context

/**
 * Напоминания, которые сработали, но «Принял» ещё не нажато.
 * Если сработало несколько сразу, они показываются и повторяются одним общим сообщением.
 */
object PendingDoses {
    private const val PREFS = "pending_doses"
    private const val KEY = "ids"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun ids(context: Context): Set<Long> =
        prefs(context).getStringSet(KEY, emptySet())
            ?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()

    @Synchronized
    fun add(context: Context, id: Long) = save(context, ids(context) + id)

    @Synchronized
    fun remove(context: Context, removed: Collection<Long>) = save(context, ids(context) - removed.toSet())

    @Synchronized
    fun retain(context: Context, keep: Set<Long>) = save(context, ids(context).intersect(keep))

    private fun save(context: Context, ids: Set<Long>) {
        prefs(context).edit().putStringSet(KEY, ids.map { it.toString() }.toSet()).commit()
    }
}
