package vn.jarvis.database

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.*
import vn.jarvis.security.Vault

@Entity data class Entry(@PrimaryKey(autoGenerate=true) val id:Long=0, val kind:String, val body:String,
                         val created:Long = System.currentTimeMillis())
@Dao interface Entries {
    @Query("SELECT * FROM Entry WHERE kind=:kind ORDER BY id DESC LIMIT 500") fun observe(kind:String): Flow<List<Entry>>
    @Query("SELECT * FROM Entry WHERE kind=:kind ORDER BY id") suspend fun all(kind:String):List<Entry>
    @Query("SELECT * FROM Entry WHERE id=:id") suspend fun find(id:Long): Entry?
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun put(entry: Entry):Long
    @Query("DELETE FROM Entry WHERE id=:id") suspend fun delete(id:Long)
    @Query("DELETE FROM Entry WHERE kind=:kind") suspend fun clear(kind:String)
}
@Database(entities=[Entry::class],version=1)
abstract class Store: RoomDatabase() {
    abstract fun dao():Entries
    companion object {
        @Volatile private var instance:Store? = null
        fun open(c:Context) = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(c.applicationContext,Store::class.java,"jarvis.db").build().also { instance=it }
        }
    }
}
class Journal(c:Context) {
    val dao = Store.open(c).dao()
    private val vault = Vault(c)
    fun decode(e:Entry) = e.copy(body=vault.open(e.kind,e.body))
    fun watch(kind:String) = dao.observe(kind).map { rows -> rows.map(::decode) }.flowOn(kotlinx.coroutines.Dispatchers.IO)
    suspend fun save(kind:String,body:String,id:Long=0) = dao.put(Entry(id,kind,vault.seal(kind,body)))
    suspend fun log(text:String) = save("log",text)
}
