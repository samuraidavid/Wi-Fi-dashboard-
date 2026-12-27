package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.ConfidenceLevel
import com.example.data.model.DeviceSource
import com.example.data.model.DiscoveryMethod
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@Database(
    entities = [
        DeviceEntity::class,
        ScanSessionEntity::class,
        DiscoveryEventEntity::class,
        DeviceAlertEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ShieldRadarDatabase : RoomDatabase() {
    abstract fun dao(): ShieldRadarDao

    companion object {
        private const val DB_NAME = "shield_radar.db"

        @Volatile
        private var INSTANCE: ShieldRadarDatabase? = null

        fun getInstance(context: Context): ShieldRadarDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): ShieldRadarDatabase {
            lateinit var db: ShieldRadarDatabase
            db = Room.databaseBuilder(context, ShieldRadarDatabase::class.java, DB_NAME)
                .addCallback(object : Callback() {
                    override fun onCreate(sqliteDb: SupportSQLiteDatabase) {
                        super.onCreate(sqliteDb)
                        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                            seedInitialHistoricalDevices(db.dao())
                        }
                    }
                })
                .build()
            return db
        }

        /**
         * Seeds the two user-provided historical records explicitly marked OFFLINE and UNVERIFIED.
         * These are NOT proof that the devices are currently online.
         */
        suspend fun seedInitialHistoricalDevices(dao: ShieldRadarDao) {
            val now = System.currentTimeMillis()
            val seeds = listOf(
                DeviceEntity(
                    displayName = "OPPO-A6s-Pro",
                    ipAddress = "192.168.0.101",
                    macAddress = null,
                    isTrusted = true,
                    isOnline = false,
                    isHistoricalSeed = true,
                    firstDiscoveredAt = now,
                    lastSeenAt = null,
                    lastDiscoveryMethod = DiscoveryMethod.SEED.name,
                    confidenceLevel = ConfidenceLevel.UNVERIFIED.name,
                    source = DeviceSource.SEED.name,
                    notes = "Initial user-provided trusted device record. Not yet verified by a live scan."
                ),
                DeviceEntity(
                    displayName = "Arfan",
                    ipAddress = "192.168.0.103",
                    macAddress = null,
                    isTrusted = true,
                    isOnline = false,
                    isHistoricalSeed = true,
                    firstDiscoveredAt = now,
                    lastSeenAt = null,
                    lastDiscoveryMethod = DiscoveryMethod.SEED.name,
                    confidenceLevel = ConfidenceLevel.UNVERIFIED.name,
                    source = DeviceSource.SEED.name,
                    notes = "Initial user-provided trusted device record. Not yet verified by a live scan."
                )
            )
            seeds.forEach { seed ->
                if (dao.getDeviceByIp(seed.ipAddress) == null) {
                    val id = dao.insertDevice(seed)
                    dao.insertDiscoveryEvent(
                        DiscoveryEventEntity(
                            deviceId = id,
                            scanSessionId = null,
                            timestamp = now,
                            ipAddress = seed.ipAddress,
                            method = DiscoveryMethod.SEED.name,
                            confidenceLevel = ConfidenceLevel.UNVERIFIED.name,
                            wasOnline = false,
                            details = "Initial historical record added during setup. Awaiting live scan verification."
                        )
                    )
                }
            }
        }
    }
}
