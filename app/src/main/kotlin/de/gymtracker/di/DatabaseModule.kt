package de.gymtracker.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.nutrition.FoodDatabase
import de.gymtracker.data.nutrition.open
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): GymDatabase =
        Room.databaseBuilder(context, GymDatabase::class.java, GymDatabase.NAME)
            .addMigrations(*de.gymtracker.data.db.ALL_MIGRATIONS)
            .build()

    @Provides fun exerciseDao(db: GymDatabase) = db.exerciseDao()
    @Provides fun gymProfileDao(db: GymDatabase) = db.gymProfileDao()
    @Provides fun programDao(db: GymDatabase) = db.programDao()
    @Provides fun sessionDao(db: GymDatabase) = db.sessionDao()
    @Provides fun bodyMetricDao(db: GymDatabase) = db.bodyMetricDao()
    @Provides fun nutritionDao(db: GymDatabase) = db.nutritionDao()

    @Provides
    @Singleton
    fun provideFoodDatabase(@ApplicationContext context: Context): FoodDatabase = FoodDatabase.open(context)
}
