package com.ridewell.blr.di

import android.content.Context
import com.ridewell.blr.data.api.RideWellApiService
import com.ridewell.blr.data.local.UserPreferences
import com.ridewell.blr.data.repository.RideWellRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * Hilt dependency injection modules for RideWell BLR
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideHttpLoggingInterceptor(): HttpLoggingInterceptor {
        return HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        loggingInterceptor: HttpLoggingInterceptor
    ): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(loggingInterceptor)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .addHeader("User-Agent", RideWellApiService.HEADER_USER_AGENT)
                    .addHeader("Content-Type", "application/json")
                    .build()
                chain.proceed(request)
            }
            .connectTimeout(RideWellApiService.TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(RideWellApiService.TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(RideWellApiService.TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient): Retrofit {
        return Retrofit.Builder()
            .baseUrl(RideWellApiService.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    @Provides
    @Singleton
    fun provideRideWellApiService(retrofit: Retrofit): RideWellApiService {
        return retrofit.create(RideWellApiService::class.java)
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideUserPreferences(@ApplicationContext context: Context): UserPreferences {
        return UserPreferences(context)
    }

    @Provides
    @Singleton
    fun provideRideWellRepository(
        apiService: RideWellApiService,
        userPreferences: UserPreferences
    ): RideWellRepository {
        return RideWellRepository(apiService, userPreferences)
    }
}

@Module
@InstallIn(SingletonComponent::class)
object LocationModule {

    // TODO: Add location services when implementing location features
    // @Provides
    // @Singleton
    // fun provideFusedLocationProviderClient(@ApplicationContext context: Context): FusedLocationProviderClient {
    //     return LocationServices.getFusedLocationProviderClient(context)
    // }
}

@Module
@InstallIn(SingletonComponent::class)
object SensorModule {

    // TODO: Add sensor services when implementing motion recording
    // @Provides
    // @Singleton
    // fun provideSensorManager(@ApplicationContext context: Context): SensorManager {
    //     return context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    // }
}