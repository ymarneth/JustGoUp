package org.clc.justgoup.di

import org.clc.justgoup.cache.Database
import org.clc.justgoup.climbingSession.BoulderSessionStorage
import org.clc.justgoup.climbingSession.ClimbingSessionRepository
import org.clc.justgoup.climbingSession.ClimbingSessionRepositoryImpl
import org.clc.justgoup.points.DatabaseScoringStateStore
import org.clc.justgoup.points.ScoringEngine
import org.clc.justgoup.points.ScoringStateStore
import org.koin.dsl.module

val databaseModule = module {
    single { Database(get()) }
    single<ClimbingSessionRepository> { ClimbingSessionRepositoryImpl(get()) }
    single<ScoringStateStore> { DatabaseScoringStateStore(get()) }
    single { ScoringEngine(get()) }
    single { BoulderSessionStorage(get(), get()) }
}
