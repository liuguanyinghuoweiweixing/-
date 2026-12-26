package com.family.tutor

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

@Dao
interface TutorDao {

    // ---- knowledge nodes & methods ----
    @Query("SELECT * FROM knowledge_node ORDER BY id")
    suspend fun nodes(): List<KnowledgeNode>

    @Query("SELECT * FROM knowledge_node WHERE id = :id")
    suspend fun node(id: String): KnowledgeNode?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNodes(list: List<KnowledgeNode>)

    @Query("SELECT COUNT(*) FROM knowledge_node")
    suspend fun nodeCount(): Int

    @Query("SELECT * FROM method_scope")
    suspend fun methodScopes(): List<MethodScope>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMethodScopes(list: List<MethodScope>)

    @Query("SELECT * FROM method_unlock")
    suspend fun unlocks(): List<MethodUnlock>

    @Query("SELECT * FROM method_unlock WHERE method = :m")
    suspend fun unlock(m: String): MethodUnlock?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUnlock(u: MethodUnlock)

    @Insert
    suspend fun insertUsage(u: MethodUsageLog)

    @Query("SELECT * FROM method_usage_log WHERE method = :m ORDER BY ts DESC LIMIT 3")
    suspend fun last3Usage(m: String): List<MethodUsageLog>

    // ---- mastery & evidence ----
    @Query("SELECT * FROM mastery_state")
    suspend fun allMastery(): List<MasteryState>

    @Query("SELECT * FROM mastery_state WHERE nodeId = :id")
    suspend fun mastery(id: String): MasteryState?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMastery(m: MasteryState)

    @Insert
    suspend fun insertEvidence(e: Evidence): Long

    @Query("SELECT * FROM evidence_log WHERE nodeId = :id ORDER BY ts ASC")
    suspend fun evidenceByNode(id: String): List<Evidence>

    @Query("SELECT * FROM evidence_log ORDER BY ts DESC LIMIT :limit")
    suspend fun recentEvidence(limit: Int): List<Evidence>

    @Query("SELECT * FROM evidence_log WHERE (:beforeId IS NULL OR id < :beforeId) ORDER BY id DESC LIMIT :limit")
    suspend fun evidencePage(beforeId: Long?, limit: Int): List<Evidence>

    @Query("SELECT * FROM evidence_log WHERE ts >= :ts ORDER BY ts ASC")
    suspend fun evidenceSince(ts: Long): List<Evidence>

    @Query("SELECT * FROM evidence_log ORDER BY ts ASC")
    suspend fun allEvidence(): List<Evidence>

    // ---- questions & attempts ----
    @Insert
    suspend fun insertQuestion(q: Question): Long

    @Update
    suspend fun updateQuestion(q: Question)

    @Query("SELECT * FROM question WHERE id = :id")
    suspend fun question(id: Long): Question?

    @Query("SELECT * FROM question ORDER BY createdAt DESC")
    suspend fun allQuestions(): List<Question>

    @Insert
    suspend fun insertAttempt(a: Attempt): Long

    // ---- words ----
    @Insert
    suspend fun insertBatch(b: WordBatch): Long

    @Query("SELECT * FROM word_batch ORDER BY createdAt DESC")
    suspend fun batches(): List<WordBatch>

    @Query("SELECT * FROM vocab_word ORDER BY id ASC")
    suspend fun allWords(): List<VocabWord>

    @Query("SELECT * FROM vocab_word WHERE wordNorm = :norm")
    suspend fun wordByNorm(norm: String): VocabWord?

    @Query("SELECT COUNT(*) FROM vocab_word")
    suspend fun wordCount(): Int

    @Insert
    suspend fun insertWord(w: VocabWord): Long

    @Query("SELECT * FROM word_dim_state")
    suspend fun allWordDims(): List<WordDimState>

    @Query("SELECT * FROM word_dim_state WHERE wordId = :wid AND dim = :dim")
    suspend fun wordDim(wid: Long, dim: String): WordDimState?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWordDim(s: WordDimState)

    // ---- settings / logs / reports ----
    @Query("SELECT value FROM settings WHERE `key` = :k")
    suspend fun setting(k: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSetting(s: Setting)

    @Insert
    suspend fun insertReport(r: ReportSnapshot)

    @Query("SELECT * FROM report_snapshot ORDER BY id DESC LIMIT 1")
    suspend fun lastReport(): ReportSnapshot?

    @Insert
    suspend fun insertAiLog(l: AiUploadLog)

    @Query("SELECT * FROM ai_upload_log ORDER BY ts DESC LIMIT 50")
    suspend fun aiLogs(): List<AiUploadLog>

    // ---- review packs ----
    @Insert
    suspend fun insertPack(p: ReviewPack): Long

    @Query("SELECT * FROM review_pack WHERE nodeId = :nid AND weekKey = :wk ORDER BY id DESC LIMIT 1")
    suspend fun pack(nid: String, wk: String): ReviewPack?

    @Query("SELECT * FROM review_pack WHERE weekKey = :wk ORDER BY id DESC LIMIT 1")
    suspend fun weeklyPack(wk: String): ReviewPack?

    @Query("UPDATE review_pack SET consumedAt = :ts WHERE weekKey = :wk AND consumedAt IS NULL")
    suspend fun consumeWeeklyPack(wk: String, ts: Long)

    @Query("UPDATE review_pack SET questionIds = :ids WHERE weekKey = :wk AND consumedAt IS NULL")
    suspend fun updateWeeklyQuestions(wk: String, ids: String)
}
