# Aturan R8 tambahan untuk StruKu. Room dan ML Kit sudah membawa aturan sendiri.

# SQLCipher memakai JNI; kelasnya jangan diubah namanya oleh R8.
-keep,includedescriptorclasses class net.zetetic.database.** { *; }
-keep,includedescriptorclasses interface net.zetetic.database.** { *; }

# Firebase AI Logic memakai Ktor; kelas-kelas JVM berikut tidak ada di Android dan aman diabaikan.
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
-dontwarn io.ktor.util.debug.**
