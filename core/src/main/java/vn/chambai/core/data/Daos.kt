package vn.chambai.core.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AnswerKeyDao {

    @Query("SELECT * FROM answer_keys ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<AnswerKeyEntity>>

    @Query("SELECT * FROM answer_keys ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<AnswerKeyEntity>>

    @Query("SELECT * FROM answer_keys WHERE id = :id")
    suspend fun byId(id: Long): AnswerKeyEntity?

    @Query("SELECT * FROM answer_keys WHERE examCode = :code LIMIT 1")
    suspend fun byExamCode(code: String): AnswerKeyEntity?

    @Query("UPDATE answer_keys SET phieuTemplateId = :templateId WHERE id = :id")
    suspend fun setPhieuTemplate(id: Long, templateId: String?)

    @Query("SELECT * FROM answer_keys WHERE examPaperId = :examId ORDER BY createdAt ASC")
    fun observeByExamPaper(examId: Long): Flow<List<AnswerKeyEntity>>

    @Query("SELECT * FROM answer_keys WHERE examPaperId = :examId")
    suspend fun byExamPaper(examId: Long): List<AnswerKeyEntity>

    @Query("SELECT COUNT(*) FROM answer_keys WHERE examPaperId = :examId")
    suspend fun countByExamPaper(examId: Long): Int

    @Query("DELETE FROM answer_keys WHERE examPaperId = :examId")
    suspend fun deleteByExamPaper(examId: Long)

    @Query("UPDATE answer_keys SET phieuTemplateId = :templateId WHERE examPaperId = :examId")
    suspend fun setPhieuTemplateForExam(examId: Long, templateId: String?)

    @Query("SELECT * FROM answer_keys WHERE examPaperId IS NULL ORDER BY createdAt DESC")
    fun observeStandalone(): Flow<List<AnswerKeyEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(key: AnswerKeyEntity): Long

    @Update
    suspend fun update(key: AnswerKeyEntity)

    @Delete
    suspend fun delete(key: AnswerKeyEntity)
}

@Dao
interface ExamPaperDao {

    @Query("SELECT * FROM exam_papers ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ExamPaperEntity>>

    @Query("SELECT * FROM exam_papers WHERE id = :id")
    suspend fun byId(id: Long): ExamPaperEntity?

    @Query("SELECT * FROM exam_papers WHERE id = :id")
    fun observeById(id: Long): Flow<ExamPaperEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(paper: ExamPaperEntity): Long

    @Update
    suspend fun update(paper: ExamPaperEntity)

    @Query("UPDATE exam_papers SET phieuTemplateId = :templateId WHERE id = :id")
    suspend fun setPhieuTemplate(id: Long, templateId: String?)

    @Delete
    suspend fun delete(paper: ExamPaperEntity)
}

@Dao
interface GradingHistoryDao {

    @Query("SELECT * FROM grading_history ORDER BY gradedAt DESC")
    fun observeAll(): Flow<List<GradingHistoryEntity>>

    @Query("SELECT * FROM grading_history WHERE answerKeyId = :keyId ORDER BY gradedAt DESC")
    fun observeByKey(keyId: Long): Flow<List<GradingHistoryEntity>>

    @Query("SELECT * FROM grading_history WHERE id = :id")
    suspend fun byId(id: Long): GradingHistoryEntity?

    @Insert
    suspend fun insert(entry: GradingHistoryEntity): Long

    @Query("DELETE FROM grading_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM grading_history")
    suspend fun deleteAll()
}

@Dao
interface QuestionDao {

    @Query("SELECT * FROM questions ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM questions WHERE subject = :subject ORDER BY createdAt DESC")
    fun observeBySubject(subject: String): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM questions WHERE folderId = :folderId ORDER BY createdAt DESC")
    fun observeByFolder(folderId: Long): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM questions WHERE folderId IS NULL ORDER BY createdAt DESC")
    fun observeUncategorised(): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM questions WHERE folderId IN (:folderIds) ORDER BY createdAt DESC")
    suspend fun byFolders(folderIds: List<Long>): List<QuestionEntity>

    @Query("SELECT COUNT(*) FROM questions WHERE folderId = :folderId")
    fun countByFolder(folderId: Long): Flow<Int>

    @Query("SELECT folderId, COUNT(*) AS cnt FROM questions GROUP BY folderId")
    fun observeCountsByFolder(): Flow<List<FolderCount>>

    @Query("SELECT * FROM questions WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Long>): List<QuestionEntity>

    @Query("SELECT COUNT(*) FROM questions")
    fun observeCount(): Flow<Int>

    @Query("UPDATE questions SET folderId = :folderId WHERE id IN (:ids)")
    suspend fun moveToFolder(ids: List<Long>, folderId: Long?)

    @Query("UPDATE questions SET folderId = NULL WHERE folderId = :folderId")
    suspend fun clearFolder(folderId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(questions: List<QuestionEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(question: QuestionEntity): Long

    @Update
    suspend fun update(question: QuestionEntity)

    @Delete
    suspend fun delete(question: QuestionEntity)

    @Query("DELETE FROM questions WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM questions")
    suspend fun deleteAll()
}

/** Row shape for [QuestionDao.observeCountsByFolder]. `folderId == null` → uncategorised. */
data class FolderCount(val folderId: Long?, val cnt: Int)

@Dao
interface QuestionFolderDao {

    @Query("SELECT * FROM question_folders ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<QuestionFolderEntity>>

    @Query("SELECT * FROM question_folders WHERE id = :id")
    suspend fun byId(id: Long): QuestionFolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(folder: QuestionFolderEntity): Long

    @Update
    suspend fun update(folder: QuestionFolderEntity)

    @Delete
    suspend fun delete(folder: QuestionFolderEntity)
}
