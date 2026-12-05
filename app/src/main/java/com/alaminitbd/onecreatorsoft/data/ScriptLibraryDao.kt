package com.alaminitbd.onecreatorsoft.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ScriptLibraryDao {
    @Query("SELECT * FROM script_library_entries ORDER BY updatedAt DESC")
    fun getAllScripts(): Flow<List<ScriptLibraryEntity>>

    @Query("SELECT * FROM script_library_entries WHERE id = :id LIMIT 1")
    suspend fun getScriptById(id: String): ScriptLibraryEntity?

    @Query("SELECT * FROM script_library_entries WHERE category = :category ORDER BY updatedAt DESC")
    fun getScriptsByCategory(category: String): Flow<List<ScriptLibraryEntity>>

    @Query("SELECT * FROM script_library_entries WHERE isFavorite = 1 ORDER BY updatedAt DESC")
    fun getFavoriteScripts(): Flow<List<ScriptLibraryEntity>>

    @Query("""
        SELECT * FROM script_library_entries 
        WHERE title LIKE '%' || :query || '%' 
           OR content LIKE '%' || :query || '%' 
           OR tags LIKE '%' || :query || '%'
        ORDER BY updatedAt DESC
    """)
    fun searchScripts(query: String): Flow<List<ScriptLibraryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScript(script: ScriptLibraryEntity)

    @Update
    suspend fun updateScript(script: ScriptLibraryEntity)

    @Query("UPDATE script_library_entries SET isFavorite = :isFavorite, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setFavorite(id: String, isFavorite: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE script_library_entries SET lastReadPosition = :position, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateLastReadPosition(id: String, position: Float, updatedAt: Long = System.currentTimeMillis())

    @Delete
    suspend fun deleteScript(script: ScriptLibraryEntity)

    @Query("DELETE FROM script_library_entries WHERE id = :id")
    suspend fun deleteScriptById(id: String)
}
