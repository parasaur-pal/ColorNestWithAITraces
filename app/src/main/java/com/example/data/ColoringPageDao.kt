package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ColoringPageDao {
    @Query("SELECT * FROM coloring_pages ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ColoringPage>>

    @Query("SELECT * FROM coloring_pages ORDER BY createdAt DESC")
    suspend fun getAll(): List<ColoringPage>

    @Query("SELECT * FROM coloring_pages WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ColoringPage?

    @Query("SELECT * FROM coloring_pages WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<ColoringPage>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(page: ColoringPage): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(pages: List<ColoringPage>): List<Long>

    @Update
    suspend fun update(page: ColoringPage)

    @Update
    suspend fun updateAll(pages: List<ColoringPage>)

    @Delete
    suspend fun delete(page: ColoringPage)

    @Query("DELETE FROM coloring_pages WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("UPDATE coloring_pages SET isFavorite = :favorite, updatedAt = :now WHERE id IN (:ids)")
    suspend fun setFavoriteForIds(ids: List<Long>, favorite: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE coloring_pages SET isCompleted = :completed, updatedAt = :now WHERE id = :id")
    suspend fun setCompleted(id: Long, completed: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE coloring_pages SET status = :status, isCompleted = :completed, updatedAt = :now WHERE id = :id")
    suspend fun setStatus(id: Long, status: String, completed: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE coloring_pages SET shareCount = shareCount + 1, lastSharedAt = :sharedAt, updatedAt = :sharedAt WHERE id = :id")
    suspend fun recordShare(id: Long, sharedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM coloring_pages")
    suspend fun deleteAll()
}
