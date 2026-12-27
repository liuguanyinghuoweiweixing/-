package com.family.tutor

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        KnowledgeNode::class, MethodScope::class, MethodUnlock::class, MethodUsageLog::class,
        Question::class, Attempt::class, Evidence::class, MasteryState::class, ReviewPack::class,
        WordBatch::class, VocabWord::class, WordDimState::class, Setting::class,
        AiUploadLog::class, ReportSnapshot::class, WordResult::class, PaperRun::class, WordGroup::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): TutorDao

    companion object {
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""CREATE TABLE word_result (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    ts INTEGER NOT NULL, wordId INTEGER NOT NULL, mode TEXT NOT NULL, correct INTEGER NOT NULL,
                    session TEXT NOT NULL, via TEXT NOT NULL)""")
                db.execSQL("""CREATE TABLE paper_run (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    started INTEGER NOT NULL, wordIds TEXT NOT NULL, position INTEGER NOT NULL, status TEXT NOT NULL,
                    replacementFor INTEGER, errors TEXT NOT NULL, via TEXT NOT NULL)""")
                db.execSQL("""CREATE TABLE word_group (batchId INTEGER NOT NULL, wordId INTEGER NOT NULL,
                    sources TEXT NOT NULL, PRIMARY KEY(batchId,wordId))""")
                db.execSQL("INSERT INTO word_group SELECT firstBatchId, id, '' FROM vocab_word")
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE mastery_state ADD COLUMN seedGapBaseQuizCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """UPDATE mastery_state SET seedGapBaseQuizCount = COALESCE((
                        SELECT COUNT(*) FROM evidence_log q
                        WHERE q.nodeId = mastery_state.nodeId AND q.kind = 'quiz' AND q.ts < (
                            SELECT MAX(g.ts) FROM evidence_log g
                            WHERE g.nodeId = mastery_state.nodeId AND g.kind = 'seed_gap'
                        )
                    ), 0) WHERE EXISTS (
                        SELECT 1 FROM evidence_log g
                        WHERE g.nodeId = mastery_state.nodeId AND g.kind = 'seed_gap'
                    )"""
                )
            }
        }
    }
}
