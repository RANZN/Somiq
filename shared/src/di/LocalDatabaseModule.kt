package com.ranjan.somiq.di

import androidx.room.RoomDatabase
import com.ranjan.somiq.chat.data.local.ChatLocalDataSource
import com.ranjan.somiq.data.db.RoomChatLocalDataSource
import com.ranjan.somiq.data.db.dao.ChatDao
import com.ranjan.somiq.db.AppDatabase
import com.ranjan.somiq.db.getRoomDatabase
import com.ranjan.somiq.db.platformDatabaseModule
import org.koin.dsl.module

val localDatabaseModule = module {
    includes(platformDatabaseModule())
    single<AppDatabase> {
        getRoomDatabase(get<RoomDatabase.Builder<AppDatabase>>())
    }
    single<ChatDao> { get<AppDatabase>().chatDao() }
    single<ChatLocalDataSource> { RoomChatLocalDataSource(get()) }
}
