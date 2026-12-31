package tellyum.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

/** One record of a person. The typed contents live in [body] as text; the columns beside it are what the app searches by. */
@Entity(tableName = "records", indices = [Index("type", "day"), Index("dirty")])
class Row(@PrimaryKey val id: String, val type: String, val day: Int?, val deleted: Boolean, val updated: Long, val version: Long, val dirty: Boolean, val body: String)
/** The version that lost when two phones changed the same thing. Kept for 30 days. */
@Entity(tableName = "lost") class Lost(@PrimaryKey(autoGenerate = true) val n: Long = 0, val recordId: String, val at: Long, val body: String)
/** Small things of this phone only. */
@Entity(tableName = "kv") class Kv(@PrimaryKey val k: String, val v: String)

@Dao interface Records {
    @Query("SELECT * FROM records WHERE type = :type AND deleted = 0 ORDER BY updated") fun flow(type: String): Flow<List<Row>>
    @Query("SELECT * FROM records WHERE type IN (:types) AND deleted = 0 AND day BETWEEN :from AND :to ORDER BY day, updated") fun flow(types: List<String>, from: Int, to: Int): Flow<List<Row>>
    @Query("SELECT * FROM records WHERE type IN (:types) AND deleted = 0 AND day BETWEEN :from AND :to ORDER BY day, updated") suspend fun between(types: List<String>, from: Int, to: Int): List<Row>
    @Query("SELECT * FROM records WHERE type = 'message' AND deleted = 0 ORDER BY updated DESC LIMIT :n") fun messages(n: Int): Flow<List<Row>>
    @Query("SELECT * FROM records WHERE id = :id") fun find(id: String): Row?
    @Query("SELECT * FROM records WHERE dirty = 1 AND (type != 'message' OR :chats OR (deleted = 1 AND version > 0)) ORDER BY updated LIMIT :n") fun waiting(n: Int, chats: Boolean): List<Row>
    @Query("SELECT COUNT(*) FROM records WHERE dirty = 1 AND (type != 'message' OR :chats OR (deleted = 1 AND version > 0))") fun waitingCount(chats: Boolean): Flow<Int>
    @Query("SELECT * FROM records ORDER BY updated") fun everything(): List<Row>
    @Query("SELECT COUNT(*) FROM records WHERE deleted = 0 AND type NOT IN ('prefs', 'message')") suspend fun count(): Int
    @Query("SELECT COUNT(DISTINCT day) FROM records WHERE deleted = 0 AND type = 'meal'") fun daysWritten(): Flow<Int>
    @Query("SELECT MIN(day) FROM records WHERE deleted = 0 AND type = 'meal'") suspend fun firstDay(): Int?
    @Query("SELECT body FROM records WHERE type IN ('meal', 'food') AND (deleted = 0 OR updated > :since) UNION ALL SELECT body FROM lost") fun photos(since: Long): List<String>
    @Query("SELECT * FROM records WHERE deleted = 1 AND updated < :before") fun removed(before: Long): List<Row>
    @Query("DELETE FROM lost WHERE recordId = :id") fun dropLost(id: String)
    @Upsert fun put(r: Row); @Upsert fun put(l: List<Row>)
    @Query("UPDATE records SET version = 0, dirty = 1") fun startOver()
    @Query("DELETE FROM records") fun clear()
    @Insert fun lose(l: Lost); @Query("SELECT * FROM lost ORDER BY at DESC LIMIT 100") fun lost(): Flow<List<Lost>>; @Query("DELETE FROM lost WHERE at < :before") fun forget(before: Long); @Query("DELETE FROM lost WHERE n = :n") fun drop(n: Long); @Query("DELETE FROM lost") fun clearLost()
    @Query("SELECT v FROM kv WHERE k = :k") fun get(k: String): String?; @Upsert fun set(kv: Kv); @Query("DELETE FROM kv WHERE k = :k") fun unset(k: String); @Query("SELECT v FROM kv WHERE k = :k") fun watch(k: String): Flow<String?>
}
@Database(entities = [Row::class, Lost::class, Kv::class], version = 1, exportSchema = true)
abstract class Db : RoomDatabase() { abstract fun records(): Records }
