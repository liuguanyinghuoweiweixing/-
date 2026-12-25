package com.family.tutor

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        KnowledgeNode::class, MethodScope::class, MethodUnlock::class, MethodUsageLog::class,
        Question::class, Attempt::class, Evidence::class, MasteryState::class, ReviewPack::class,
        WordBatch::class, VocabWord::class, WordDimState::class, Setting::class,
        AiUploadLog::class, ReportSnapshot::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): TutorDao
}
