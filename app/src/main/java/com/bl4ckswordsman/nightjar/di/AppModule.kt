package com.bl4ckswordsman.nightjar.di

import com.bl4ckswordsman.nightjar.security.AndroidDeviceCredentialAuthenticator
import com.bl4ckswordsman.nightjar.security.DeviceCredentialAuthenticator
import com.bl4ckswordsman.nightjar.service.AndroidAppPinningController
import com.bl4ckswordsman.nightjar.service.AndroidSunsetAudioPlayer
import com.bl4ckswordsman.nightjar.service.AppPinningController
import com.bl4ckswordsman.nightjar.service.SunsetAudioPlayer
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {

    @Binds
    @Singleton
    abstract fun bindSunsetAudioPlayer(
        impl: AndroidSunsetAudioPlayer
    ): SunsetAudioPlayer

    @Binds
    @Singleton
    abstract fun bindDeviceCredentialAuthenticator(
        impl: AndroidDeviceCredentialAuthenticator
    ): DeviceCredentialAuthenticator

    @Binds
    @Singleton
    abstract fun bindAppPinningController(
        impl: AndroidAppPinningController
    ): AppPinningController
}
