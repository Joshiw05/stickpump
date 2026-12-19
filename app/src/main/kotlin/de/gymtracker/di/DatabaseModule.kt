package de.gymtracker.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import de.gymtracker.data.db.GymDatabase
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): GymDatabase =
        Room.databaseBuilder(context, GymDatabase::class.java, GymDatabase.NAME).build()

    @Provides fun exerciseDao(db: GymDatabase) = db.exerciseDao()
    @Provides fun gymProfileDao(db: GymDatabase) = db.gymProfileDao()
    @Provides fun programDao(db: GymDatabase) = db.programDao()
    @Provides fun sessionDao(db: GymDatabase) = db.sessionDao()
}
