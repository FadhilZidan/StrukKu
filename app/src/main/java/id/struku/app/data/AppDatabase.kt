package id.struku.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import id.struku.app.security.DbKey
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

class Converters {
    @TypeConverter fun sourceToString(s: Source): String = s.name
    @TypeConverter fun stringToSource(s: String): Source = Source.valueOf(s)
    @TypeConverter fun statusToString(s: Status): String = s.name
    @TypeConverter fun stringToStatus(s: String): Status = Status.valueOf(s)
}

/**
 * Database lokal StruKu, terenkripsi dengan SQLCipher (F-09).
 * Passphrase-nya dibuat acak dan dibungkus kunci Android Keystore, lihat [DbKey].
 */
@Database(
    entities = [TransactionEntity::class, BudgetEntity::class, MerchantRuleEntity::class],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactions(): TransactionDao
    abstract fun budgets(): BudgetDao
    abstract fun rules(): MerchantRuleDao

    companion object {
        private const val NAME = "struku_secure.db"

        /** v2: kolom rincian item untuk split bill per item. Data lama tetap utuh. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN items TEXT NOT NULL DEFAULT ''")
            }
        }

        fun create(context: Context): AppDatabase {
            System.loadLibrary("sqlcipher")
            // Versi awal MVP memakai database tanpa enkripsi bernama struku.db; hapus bila masih ada.
            context.deleteDatabase("struku.db")
            return Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                .openHelperFactory(SupportOpenHelperFactory(DbKey.passphrase(context)))
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
        }
    }
}
