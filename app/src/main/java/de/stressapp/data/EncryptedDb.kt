package de.stressapp.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.room.Room
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/** Verschlüsselte Datenbank. Der zufällige Schlüssel liegt nur verpackt auf dem Gerät. */
object EncryptedDb {
    const val FILE = "eintraege.db"
    private const val ALIAS = "datenbank"
    private const val IV_BYTES = 12

    fun open(context: Context, file: String = FILE): AppDatabase {
        System.loadLibrary("sqlcipher")
        return Room.databaseBuilder(context, AppDatabase::class.java, file)
            .openHelperFactory(SupportOpenHelperFactory(databaseKey(context)))
            .build()
    }

    internal fun databaseKey(context: Context): ByteArray {
        val file = File(context.noBackupFilesDir, "schluessel")
        if (file.exists()) {
            val data = file.readBytes()
            return cipher(Cipher.DECRYPT_MODE, GCMParameterSpec(128, data, 0, IV_BYTES)).doFinal(data, IV_BYTES, data.size - IV_BYTES)
        }
        // Eine Datenbank ohne Schlüssel wäre unlesbar. Lieber laut abbrechen als still neu anfangen.
        check(!context.getDatabasePath(FILE).exists()) { "Schlüssel der Datenbank fehlt" }
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val cipher = cipher(Cipher.ENCRYPT_MODE, null)
        val temp = File(context.noBackupFilesDir, "schluessel.neu")
        temp.writeBytes(cipher.iv + cipher.doFinal(key))
        check(temp.renameTo(file)) { "Schlüssel konnte nicht gespeichert werden" }
        return key
    }

    private fun cipher(mode: Int, spec: GCMParameterSpec?): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply { if (spec == null) init(mode, masterKey()) else init(mode, masterKey(), spec) }

    private fun masterKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
        }.generateKey()
    }
}
