package com.family.tutor

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.PrimaryKey

@Entity(tableName = "knowledge_node")
data class KnowledgeNode(
    @PrimaryKey val id: String,
    val subject: String,
    val module: String,
    val name: String,
    val gradeBand: String,
    val prereqIds: String = "[]",
    val bannedMethods: String = "[]",
    val aliases: String = "[]",
    val status: String = "active",
    val treeVersion: Int = 1,
    val variantEnabled: Boolean = false
)

@Entity(tableName = "method_scope")
data class MethodScope(
    @PrimaryKey val method: String,
    val gradeBand: String,
    val note: String = ""
)

@Entity(tableName = "method_unlock")
data class MethodUnlock(
    @PrimaryKey val method: String,
    val state: String = "locked",
    val unlockedAt: Long = 0,
    val cooldownUntil: Long = 0,
    val temporaryFlag: Boolean = false
)

@Entity(tableName = "method_usage_log")
data class MethodUsageLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val method: String,
    val nodeId: String,
    val questionId: Long,
    val ts: Long,
    val correct: Boolean
)

@Entity(tableName = "question")
data class Question(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subject: String,
    val stemText: String,
    val answerText: String = "",
    val solutionJson: String = "[]",
    val type: String = "",
    val difficultyD0: Int = 3,
    val nodeIds: String = "[]",
    val imagePath: String? = null,
    val draftImagePath: String? = null,
    val source: String = "photo",
    val qcStatus: String = "passed",
    val templateId: String? = null,
    val createdAt: Long = 0
)

@Entity(tableName = "attempt")
data class Attempt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val questionId: Long,
    val entryMode: String,
    val hintRounds: Int = 0,
    val usedFullSolution: Boolean = false,
    val selfReport: Float = 0f,
    val startedAt: Long = 0,
    val endedAt: Long = 0
)

@Entity(tableName = "evidence_log")
data class Evidence(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ts: Long,
    val kind: String = "quiz",
    val nodeId: String,
    val questionId: Long? = null,
    val attemptId: Long? = null,
    val aiVerdict: Float? = null,
    val selfReport: Float? = null,
    val hintTier: String? = null,
    val d0: Float? = null,
    val ds: Float? = null,
    val alpha: Float? = null,
    val mBefore: Float? = null,
    val mAfter: Float? = null,
    val source: String = "normal",
    val reviewFail: Boolean = false,
    val derivedFromId: Long? = null,
    val treeVersion: Int = 1,
    val tagJson: String = "{}"
)

@Entity(tableName = "mastery_state")
data class MasteryState(
    @PrimaryKey val nodeId: String,
    val m: Float = 0f,
    val nQuiz: Int = 0,
    val lastHintTier: String? = null,
    val lastQuizTs: Long? = null,
    val seedGapOpen: Boolean = false,
    val seedGapTs: Long? = null,
    @ColumnInfo(defaultValue = "0") val seedGapBaseQuizCount: Int = 0,
    val fsrsS: Float = 0f,
    val fsrsD: Float = 5f,
    val fsrsIntervalDays: Float = 0f,
    val dueDate: Long? = null,
    val lastReviewAt: Long? = null,
    val gradStreak: Int = 0,
    val gradSpanDays: Int = 0,
    val gradFirstIndepTs: Long? = null,
    val graduatedAt: Long? = null,
    val recomputedAt: Long? = null
)

@Entity(tableName = "review_pack")
data class ReviewPack(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nodeId: String,
    val weekKey: String,
    val questionIds: String,
    val generatedAt: Long,
    val consumedAt: Long? = null
)

@Entity(tableName = "word_batch")
data class WordBatch(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val source: String,
    val createdAt: Long
)

@Entity(tableName = "vocab_word")
data class VocabWord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val word: String,
    val wordNorm: String,
    val phonetic: String = "",
    val pos: String = "",
    val meanings: String = "[]",
    val firstBatchId: Long,
    val createdAt: Long
)

@Entity(tableName = "word_dim_state")
data class WordDimState(
    @PrimaryKey val key: String,
    val wordId: Long,
    val dim: String,
    val m: Float = 0f,
    val n: Int = 0,
    val fsrsS: Float = 0f,
    val fsrsD: Float = 5f,
    val dueDate: Long? = null,
    val replays: Int = 0,
    val gradStreak: Int = 0,
    val gradSpanDays: Int = 0,
    val gradFirstTs: Long? = null,
    val graduatedAt: Long? = null
)

@Entity(tableName = "settings")
data class Setting(
    @PrimaryKey val key: String,
    val value: String
)

@Entity(tableName = "ai_upload_log")
data class AiUploadLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ts: Long,
    val purpose: String,
    val imageCount: Int,
    val tokens: Int = 0,
    val model: String = "deepseek-flash"
)

@Entity(tableName = "report_snapshot")
data class ReportSnapshot(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val periodStart: Long,
    val periodEnd: Long,
    val payload: String,
    val generatedAt: Long
)

// The aggregate word_dim_state cannot tell us what happened in a given week.
@Entity(tableName = "word_result")
data class WordResult(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ts: Long, val wordId: Long, val mode: String, val correct: Boolean,
    val session: String, val via: String
)

@Entity(tableName = "paper_run")
data class PaperRun(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val started: Long, val wordIds: String, val position: Int = 0,
    val status: String = "running", val replacementFor: Long? = null,
    val errors: String = "[]", val via: String = ""
)

@Entity(tableName = "word_group", primaryKeys = ["batchId","wordId"])
data class WordGroup(val batchId: Long, val wordId: Long, val sources: String = "")
