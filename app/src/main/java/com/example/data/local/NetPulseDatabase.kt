package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ScanSessionEntity::class,
        DiscoveredDeviceEntity::class,
        PortScanResultEntity::class,
        SecurityFindingEntity::class,
        AlertEventEntity::class,
        TrafficSampleEntity::class,
        DnsLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class NetPulseDatabase : RoomDatabase() {
    abstract fun scanSessionDao(): ScanSessionDao
    abstract fun discoveredDeviceDao(): DiscoveredDeviceDao
    abstract fun portScanDao(): PortScanDao
    abstract fun securityFindingDao(): SecurityFindingDao
    abstract fun alertEventDao(): AlertEventDao
    abstract fun trafficSampleDao(): TrafficSampleDao
    abstract fun dnsLogDao(): DnsLogDao

    companion object {
        @Volatile
        private var INSTANCE: NetPulseDatabase? = null

        fun getInstance(context: Context): NetPulseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NetPulseDatabase::class.java,
                    "netpulse_monitor.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
