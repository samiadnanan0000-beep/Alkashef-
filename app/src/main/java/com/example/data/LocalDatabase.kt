package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "design_reviews")
data class DesignReviewEntity(
    @PrimaryKey val id: String,
    val title: String,
    val preset: String,
    val strictness: String,
    val detectedLanguage: String,
    val overallScore: Int,
    val spellingScore: Int,
    val logicScore: Int,
    val resolutionScore: Int,
    val dimensionsScore: Int,
    val visualDesignScore: Int,
    val summary: String,
    val readinessVerdict: String,
    val specsJson: String,
    val recommendationsJson: String,
    val issuesJson: String,
    val unresolvedCount: Int,
    val criticalCount: Int,
    val localImageUri: String,
    val contextNote: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "review_messages",
    foreignKeys = [
        ForeignKey(
            entity = DesignReviewEntity::class,
            parentColumns = ["id"],
            childColumns = ["reviewId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["reviewId"])]
)
data class ReviewMessageEntity(
    @PrimaryKey val id: String,
    val reviewId: String,
    val role: String,
    val text: String,
    val createdAt: Long
)

@Dao
interface DesignReviewDao {
    @Query("SELECT * FROM design_reviews ORDER BY createdAt DESC")
    fun observeReviews(): Flow<List<DesignReviewEntity>>

    @Query("SELECT * FROM review_messages WHERE reviewId = :reviewId ORDER BY createdAt ASC")
    fun observeMessages(reviewId: String): Flow<List<ReviewMessageEntity>>

    @Query("SELECT * FROM design_reviews WHERE id = :reviewId LIMIT 1")
    suspend fun getReview(reviewId: String): DesignReviewEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReview(entity: DesignReviewEntity)

    @Query(
        """
        UPDATE design_reviews
        SET issuesJson = :issuesJson,
            unresolvedCount = :unresolvedCount,
            readinessVerdict = :readinessVerdict,
            updatedAt = :updatedAt
        WHERE id = :reviewId
        """
    )
    suspend fun updateIssuesAndVerdict(
        reviewId: String,
        issuesJson: String,
        unresolvedCount: Int,
        readinessVerdict: String,
        updatedAt: Long
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(entity: ReviewMessageEntity)

    @Query("DELETE FROM design_reviews WHERE id = :reviewId")
    suspend fun deleteReview(reviewId: String)
}

@Database(
    entities = [DesignReviewEntity::class, ReviewMessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SmartDetectorDatabase : RoomDatabase() {
    abstract fun designReviewDao(): DesignReviewDao

    companion object {
        @Volatile
        private var INSTANCE: SmartDetectorDatabase? = null

        fun getInstance(context: Context): SmartDetectorDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SmartDetectorDatabase::class.java,
                    "smart_detector.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
