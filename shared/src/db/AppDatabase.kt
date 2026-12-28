package com.ranjan.somiq.db

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.RoomDatabase.Builder
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.ranjan.somiq.data.db.dao.ChatDao
import com.ranjan.somiq.data.db.dao.UserDao
import com.ranjan.somiq.data.db.entity.ChatConversationEntity
import com.ranjan.somiq.data.db.entity.ChatMessageEntity
import com.ranjan.somiq.data.db.entity.ChatParticipantEntity
import com.ranjan.somiq.data.db.entity.User
import kotlinx.coroutines.Dispatchers
import org.koin.core.module.Module

@Database(
    entities = [
        User::class,
        ChatConversationEntity::class,
        ChatMessageEntity::class,
        ChatParticipantEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
@ConstructedBy(AppDatabaseConstructor::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun chatDao(): ChatDao
}

expect object AppDatabaseConstructor : RoomDatabaseConstructor<AppDatabase> {
    override fun initialize(): AppDatabase
}

fun getRoomDatabase(builder: Builder<AppDatabase>): AppDatabase {
    return builder
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.Default)
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()
}

expect fun platformDatabaseModule(): Module
