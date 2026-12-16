package com.liro.di

import android.content.Context
import android.telephony.TelephonyManager
import com.liro.data.remote.youtube.YoutubeDataSource
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.Locale
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun okHttpClient(): OkHttpClient = OkHttpClient()

    @Provides
    @Singleton
    fun youtubeDataSource(@ApplicationContext context: Context, client: OkHttpClient): YoutubeDataSource =
        YoutubeDataSource(client, userCountry(context))

    /** País del usuario sin pedir permisos: la SIM, si no la red móvil y si no el idioma del sistema. */
    private fun userCountry(context: Context): String? {
        val telephony = context.getSystemService(TelephonyManager::class.java)
        return listOf(telephony?.simCountryIso, telephony?.networkCountryIso, Locale.getDefault().country)
            .firstOrNull { !it.isNullOrBlank() }
            ?.uppercase(Locale.ROOT)
    }
}
