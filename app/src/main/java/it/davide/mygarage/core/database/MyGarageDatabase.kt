package it.davide.mygarage.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Instant
import java.time.LocalDate
import javax.inject.Singleton

class Converters {
    @TypeConverter
    fun dateToText(value: LocalDate?): String? = value?.toString()

    @TypeConverter
    fun textToDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    @TypeConverter
    fun instantToMillis(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun millisToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)
}

@Database(
    entities = [
        Vehicle::class, OdometerReading::class, InterventionType::class, MaintenanceEvent::class, EventItem::class,
        Attachment::class, VehicleComponent::class, ComponentPeriod::class, Reminder::class, NotificationLog::class,
        Refuel::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class MyGarageDatabase : RoomDatabase() {
    abstract fun vehicleDao(): VehicleDao
    abstract fun odometerDao(): OdometerDao
    abstract fun interventionTypeDao(): InterventionTypeDao
    abstract fun eventDao(): EventDao
    abstract fun componentDao(): ComponentDao
    abstract fun reminderDao(): ReminderDao
    abstract fun notificationLogDao(): NotificationLogDao
    abstract fun refuelDao(): RefuelDao
    abstract fun wipeDao(): WipeDao
    abstract fun backupDao(): BackupDao
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): MyGarageDatabase =
        Room.databaseBuilder(context, MyGarageDatabase::class.java, "mygarage.db").build()

    @Provides fun vehicleDao(db: MyGarageDatabase) = db.vehicleDao()

    @Provides fun odometerDao(db: MyGarageDatabase) = db.odometerDao()

    @Provides fun interventionTypeDao(db: MyGarageDatabase) = db.interventionTypeDao()

    @Provides fun eventDao(db: MyGarageDatabase) = db.eventDao()

    @Provides fun componentDao(db: MyGarageDatabase) = db.componentDao()

    @Provides fun reminderDao(db: MyGarageDatabase) = db.reminderDao()

    @Provides fun notificationLogDao(db: MyGarageDatabase) = db.notificationLogDao()

    @Provides fun refuelDao(db: MyGarageDatabase) = db.refuelDao()
}
