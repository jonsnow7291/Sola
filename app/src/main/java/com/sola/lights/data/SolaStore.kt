package com.sola.lights.data

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataMigration
import androidx.datastore.core.Serializer
import androidx.datastore.dataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException

private object SolaSerializer : Serializer<SolaData> {
    override val defaultValue = SolaData()

    override suspend fun readFrom(input: InputStream): SolaData = try {
        SolaJson.decodeFromString(SolaData.serializer(), input.readBytes().decodeToString())
    } catch (e: SerializationException) {
        throw CorruptionException("No se pudo leer la configuración", e)
    }

    override suspend fun writeTo(t: SolaData, output: OutputStream) {
        output.write(SolaJson.encodeToString(SolaData.serializer(), t).encodeToByteArray())
    }
}

/** Trae los datos de la versión anterior. El archivo viejo se conserva por si acaso. */
private class LegacyMigration(private val context: Context) : DataMigration<SolaData> {
    override suspend fun shouldMigrate(currentData: SolaData) = currentData.schema == 0

    override suspend fun migrate(currentData: SolaData): SolaData {
        val file = context.preferencesDataStoreFile("bulbs")
        if (!file.exists()) return currentData.copy(schema = 1)
        val job = Job()
        try {
            val old = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
            val values = old.data.first().asMap()
            return fromLegacy(values.entries.associate { it.key.name to it.value.toString() })
        } finally {
            job.cancelAndJoin()
        }
    }

    override suspend fun cleanUp() = Unit
}

private object ModesMigration : DataMigration<SolaData> {
    override suspend fun shouldMigrate(currentData: SolaData) = currentData.schema < SolaData.SCHEMA

    override suspend fun migrate(currentData: SolaData) = currentData.toSchema2()

    override suspend fun cleanUp() = Unit
}

val Context.solaStore by dataStore(
    fileName = "sola.json",
    serializer = SolaSerializer,
    produceMigrations = { listOf(LegacyMigration(it), ModesMigration) },
)
