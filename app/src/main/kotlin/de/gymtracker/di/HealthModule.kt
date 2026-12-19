package de.gymtracker.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.gymtracker.data.health.HealthConnectClientGateway
import de.gymtracker.data.health.HealthConnectGateway
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class HealthModule {
    @Binds
    @Singleton
    abstract fun gateway(impl: HealthConnectClientGateway): HealthConnectGateway
}
