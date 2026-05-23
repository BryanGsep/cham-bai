package vn.chambai.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Single Room database for the entire app. Each feature module gets its
 * data through DAOs exposed here.
 *
 * Migration policy: during pre-1.0 we use `fallbackToDestructiveMigration()`
 * so schema iterations don't require writing migrations for every change.
 * Switch to proper migrations once the schema stabilises.
 */
@Database(
    entities = [
        AnswerKeyEntity::class,
        GradingHistoryEntity::class,
        QuestionEntity::class,
        QuestionFolderEntity::class,
        ExamPaperEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class ChamBaiDatabase : RoomDatabase() {

    abstract fun answerKeyDao(): AnswerKeyDao
    abstract fun gradingHistoryDao(): GradingHistoryDao
    abstract fun questionDao(): QuestionDao
    abstract fun questionFolderDao(): QuestionFolderDao
    abstract fun examPaperDao(): ExamPaperDao

    companion object {
        @Volatile private var instance: ChamBaiDatabase? = null

        fun get(context: Context): ChamBaiDatabase =
            instance ?: synchronized(this) {
                instance ?: build(context).also { instance = it }
            }

        private fun build(context: Context): ChamBaiDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                ChamBaiDatabase::class.java,
                "chambai.db"
            )
                .fallbackToDestructiveMigration()
                .build()
    }
}
