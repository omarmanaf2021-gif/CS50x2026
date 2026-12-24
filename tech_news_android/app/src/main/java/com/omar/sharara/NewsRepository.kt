package com.omar.sharara

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.SystemClock
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class NewsState(
    val top: List<Story> = emptyList(),
    val today: List<Story> = emptyList(),
    /** The last seven days, oldest first. */
    val week: List<Pair<LocalDate, List<Story>>> = emptyList(),
    val now: Long = System.currentTimeMillis(),
    /** When a source last answered, or null before the first answer. */
    val updated: Long? = null,
    val offline: Boolean = false,
)

class NewsRepository(context: Context) {
    private val db = Database(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val articles = ConcurrentHashMap<String, Article>()
    private val validators = ConcurrentHashMap<String, Map<String, String>>()
    private val busy = ConcurrentHashMap.newKeySet<String>()
    private val publishing = Mutex()
    private val nextCheck = ConcurrentHashMap<String, Long>()
    private val unreachable = ConcurrentHashMap.newKeySet<String>()
    private val model by lazy {
        ImportanceModel(ImportanceModel.parse(
            context.assets.open("training_data.csv").bufferedReader().use { it.readText() }))
    }
    private val _state = MutableStateFlow(NewsState())
    val state = _state.asStateFlow()

    private val ready = scope.async {
        db.load(weekStart()).forEach { articles[it.link] = it }
        publish()
    }

    /** Every [TICK]: ask each source that is due, and rank everything on screen again. */
    suspend fun live(): Unit = coroutineScope {
        while (true) {
            val due = SOURCES.filter { SystemClock.elapsedRealtime() >= (nextCheck[it.name] ?: 0) }
            val (google, direct) = due.partition { it.isGoogle }
            for (source in direct + google.take(1)) launch { check(source) }
            launch { publish() }
            delay(TICK)
        }
    }

    suspend fun refreshAll() = coroutineScope {
        val (google, direct) = SOURCES.partition { it.isGoogle }
        for (source in direct) launch { check(source) }
        for (source in google) { check(source); delay(TICK) }
    }

    private suspend fun check(source: Source) = withContext(Dispatchers.IO) {
        if (!busy.add(source.name)) return@withContext // still waiting for a slow site
        try {
            ready.await()
            val asked = SystemClock.elapsedRealtime()
            val new = try {
                val found = download(source)
                nextCheck[source.name] = asked + source.every - TICK / 2
                unreachable -= source.name
                _state.update { it.copy(updated = System.currentTimeMillis(), offline = false) }
                found.filter { it.time >= weekStart() && articles.putIfAbsent(it.link, it) == null }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // one broken site must not stop the others
                // A site that refuses gets a rest. Without a connection, try again on the next tick.
                if (e is RefusedException) nextCheck[source.name] = asked + 5 * 60_000L
                unreachable += source.name
                val offline = SOURCES.filter { it.every == TICK }.all { it.name in unreachable }
                _state.update { it.copy(offline = offline) }
                emptyList()
            }
            if (new.isNotEmpty()) db.save(new, weekStart())
            publish()
        } finally {
            busy.remove(source.name)
        }
    }

    private fun download(source: Source): List<Article> {
        val connection = URL(source.url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("User-Agent", "Sharara/1.0")
            validators[source.name]?.forEach(connection::setRequestProperty)
            if (connection.responseCode == HttpURLConnection.HTTP_NOT_MODIFIED) return emptyList()
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw RefusedException()
            val found = connection.inputStream.use { parseFeed(it, source.name, System.currentTimeMillis()) }
            validators[source.name] = buildMap {
                connection.getHeaderField("ETag")?.let { put("If-None-Match", it) }
                connection.getHeaderField("Last-Modified")?.let { put("If-Modified-Since", it) }
            }
            return found
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun publish() = publishing.withLock {
        withContext(Dispatchers.Default) {
            val now = System.currentTimeMillis()
            val start = weekStart()
            articles.values.removeAll { it.time < start }
            val all = articles.values.toList()
            // Grouping is the costly part, so repeat it only when a list has changed.
            val recent = stories("recent", all.filter { now - it.time <= DAY })
                .filter { now - it.article.time <= DAY }
            val days = all.groupBy { it.time.toDate() }
            val today = LocalDate.now()
            val week = (6L downTo 0L).map { back ->
                val day = today.minusDays(back)
                day to stories(day.toString(), days[day].orEmpty()).top(10)
            }
            _state.update { old ->
                old.copy(
                    top = recent.top(20, now),
                    today = recent.filter { it.isImportant }.sortedByDescending { it.article.time },
                    week = week, now = now,
                )
            }
        }
    }

    private val grouped = HashMap<String, Pair<Set<Article>, List<Story>>>()

    private fun stories(key: String, articles: List<Article>): List<Story> {
        val input = articles.toSet()
        grouped[key]?.let { (before, stories) -> if (before == input) return stories }
        return toStories(articles, model).also { grouped[key] = input to it }
    }

    private fun weekStart() =
        LocalDate.now().minusDays(6).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

private class RefusedException : Exception()

fun Long.toDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

private class Database(context: Context) : SQLiteOpenHelper(context, "news.db", null, 3) {
    override fun onCreate(db: SQLiteDatabase) = db.execSQL(
        "CREATE TABLE articles (link TEXT PRIMARY KEY, title TEXT NOT NULL, source TEXT NOT NULL, time INTEGER NOT NULL)")

    /** Old versions held articles from sources that are no longer used. */
    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
        db.execSQL("DROP TABLE articles")
        onCreate(db)
    }

    fun load(since: Long): List<Article> = readableDatabase.rawQuery(
        "SELECT title, link, source, time FROM articles WHERE time >= $since", null).use { row ->
        buildList {
            while (row.moveToNext())
                add(Article(row.getString(0), row.getString(1), row.getString(2), row.getLong(3)))
        }
    }

    fun save(articles: List<Article>, since: Long) = with(writableDatabase) {
        beginTransaction()
        try {
            for (a in articles) insertWithOnConflict("articles", null, ContentValues().apply {
                put("link", a.link); put("title", a.title); put("source", a.source); put("time", a.time)
            }, SQLiteDatabase.CONFLICT_IGNORE)
            delete("articles", "time < $since", null)
            setTransactionSuccessful()
        } finally {
            endTransaction()
        }
    }
}

class App : Application(), Configuration.Provider {
    override val workManagerConfiguration get() = Configuration.Builder().build()
    val repository by lazy { NewsRepository(this) }
}

/** Collects news while the app is closed, so the week has no gaps. */
class CollectWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        (applicationContext as App).repository.refreshAll()
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<CollectWorker>(3, TimeUnit.HOURS)
                .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED)).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork("collect", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
