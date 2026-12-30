package dev.goodwy.rphone.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CallLog
import android.text.format.DateUtils
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import dev.goodwy.rphone.R
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import androidx.core.content.edit

class RecentCallsWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return RecentCallsFactory(applicationContext, intent)
    }
}

data class WidgetCallEntry(
    val number: String,
    val name: String,
    val type: Int,
    val date: Long
)

class RecentCallsFactory(
    private val context: Context,
    intent: Intent
) : RemoteViewsService.RemoteViewsFactory {

    private val widgetId = intent.getIntExtra(
        AppWidgetManager.EXTRA_APPWIDGET_ID,
        AppWidgetManager.INVALID_APPWIDGET_ID
    )
    private val items = mutableListOf<WidgetCallEntry>()

    companion object {
        private const val PREFS_NAME = "rill_dialer_widget_cache"
        private const val KEY_CACHED_CALLS = "cached_calls"
        private const val MAX_ITEMS = 30

        fun saveCache(context: Context, entries: List<WidgetCallEntry>) {
            val arr = JSONArray()
            entries.forEach { e ->
                arr.put(JSONObject().apply {
                    put("number", e.number)
                    put("name", e.name)
                    put("type", e.type)
                    put("date", e.date)
                })
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit { putString(KEY_CACHED_CALLS, arr.toString()) }
        }

        fun loadCache(context: Context): List<WidgetCallEntry> {
            val json = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_CACHED_CALLS, null) ?: return emptyList()
            return try {
                val arr = JSONArray(json)
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    WidgetCallEntry(
                        number = o.getString("number"),
                        name = o.getString("name"),
                        type = o.getInt("type"),
                        date = o.getLong("date")
                    )
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    override fun onCreate() { loadData() }
    override fun onDataSetChanged() { loadData() }
    override fun onDestroy() { items.clear() }
    override fun getCount(): Int = items.size
    // Use a stable ID derived from the number string, not position
    override fun getItemId(position: Int): Long =
        if (position in items.indices) items[position].number.hashCode().toLong() else position.toLong()
    override fun hasStableIds(): Boolean = true
    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1

    private fun loadData() {
        items.clear()
        val live = fetchFromContentResolver()
        if (live != null) {
            items.addAll(live)
            saveCache(context, live)
        } else {
            items.addAll(loadCache(context))
        }
    }

    private fun fetchFromContentResolver(): List<WidgetCallEntry>? {
        val result = mutableListOf<WidgetCallEntry>()
        return try {
            val projection = arrayOf(
                CallLog.Calls.NUMBER,
                CallLog.Calls.CACHED_NAME,
                CallLog.Calls.TYPE,
                CallLog.Calls.DATE
            )
            val cursor = context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            ) ?: return null
            cursor.use { c ->
                val numIdx = c.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                val nameIdx = c.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
                val typeIdx = c.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                val dateIdx = c.getColumnIndexOrThrow(CallLog.Calls.DATE)

                val seen = mutableSetOf<String>()
                var scanned = 0
                while (c.moveToNext() && result.size < MAX_ITEMS) {
                    if (++scanned > 300) break
                    val number = c.getString(numIdx)?.trim() ?: continue
                    if (number.isBlank()) continue
                    if (!seen.add(number)) continue
                    val rawName = c.getString(nameIdx)
                    val name = if (!rawName.isNullOrBlank()) rawName else number
                    result.add(WidgetCallEntry(number, name, c.getInt(typeIdx), c.getLong(dateIdx)))
                }
            }
            result
        } catch (_: Exception) {
            null
        }
    }

    override fun getViewAt(position: Int): RemoteViews {
        if (position < 0 || position >= items.size) {
            return RemoteViews(context.packageName, R.layout.widget_call_item)
        }
        val entry = items[position]
        val views = RemoteViews(context.packageName, R.layout.widget_call_item)

        views.setTextViewText(R.id.tv_initials, getInitials(entry.name, entry.number))
        views.setTextViewText(R.id.tv_name, entry.name)
        views.setTextViewText(R.id.tv_time, formatRelativeTime(entry.date))

        val iconRes = when (entry.type) {
            CallLog.Calls.INCOMING_TYPE -> dev.goodwy.core.R.drawable.ic_widget_incoming
            CallLog.Calls.OUTGOING_TYPE -> dev.goodwy.core.R.drawable.ic_widget_outgoing
            CallLog.Calls.MISSED_TYPE   -> dev.goodwy.core.R.drawable.ic_widget_missed
            CallLog.Calls.REJECTED_TYPE   -> dev.goodwy.core.R.drawable.ic_widget_missed
            CallLog.Calls.BLOCKED_TYPE   -> dev.goodwy.core.R.drawable.ic_widget_missed
            else                        -> dev.goodwy.core.R.drawable.ic_widget_incoming
        }
        views.setImageViewResource(R.id.iv_call_type, iconRes)

        // Fill-in intent carries the tel: URI into the activity template PendingIntent.
        // Must set on the btn_dial view - the root view of a list item cannot
        // receive setOnClickFillInIntent reliably on all launchers.
        val fillIn = Intent().apply {
            data = Uri.fromParts("tel", entry.number, null)
        }
        views.setOnClickFillInIntent(R.id.btn_dial, fillIn)

        return views
    }

    private fun getInitials(name: String, number: String): String {
        if (name == number || name.isBlank()) return "#"
        val words = name.trim().split("\\s+".toRegex())
        return when {
            words.size >= 2       -> "${words[0].first().uppercaseChar()}${words[1].first().uppercaseChar()}"
            words[0].length >= 2  -> words[0].substring(0, 2).uppercase()
            else                  -> words[0].first().uppercaseChar().toString()
        }
    }

    private fun formatRelativeTime(timestamp: Long): String {
        val now = System.currentTimeMillis()
        val diff = now - timestamp
        return when {
            diff < DateUtils.MINUTE_IN_MILLIS -> context.getString(dev.goodwy.core.R.string.just_now)
            diff < DateUtils.HOUR_IN_MILLIS   -> "${diff / DateUtils.MINUTE_IN_MILLIS}m ago"
            diff < DateUtils.DAY_IN_MILLIS    -> "${diff / DateUtils.HOUR_IN_MILLIS}h ago"
            DateUtils.isToday(timestamp)      -> context.getString(dev.goodwy.core.R.string.today)
            DateUtils.isToday(timestamp + DateUtils.DAY_IN_MILLIS) -> context.getString(dev.goodwy.core.R.string.yesterday)
            else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestamp))
        }
    }
}
