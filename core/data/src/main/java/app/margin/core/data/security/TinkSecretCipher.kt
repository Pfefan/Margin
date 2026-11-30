package app.margin.core.data.security

import android.content.Context
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class TinkSecretCipher
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : SecretCipher {
        private val aead: Aead by lazy {
            AeadConfig.register()
            AndroidKeysetManager
                .Builder()
                .withSharedPref(context, KEYSET_NAME, KEYSET_PREFS)
                .withKeyTemplate(KeyTemplates.get(AES256_GCM))
                .withMasterKeyUri(MASTER_KEY_URI)
                .build()
                .keysetHandle
                .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
        }

        override fun encrypt(
            plaintext: ByteArray,
            associatedData: ByteArray,
        ): ByteArray = aead.encrypt(plaintext, associatedData)

        override fun decrypt(
            ciphertext: ByteArray,
            associatedData: ByteArray,
        ): ByteArray = aead.decrypt(ciphertext, associatedData)

        companion object {
            private const val KEYSET_NAME = "baseline_keyset"
            private const val KEYSET_PREFS = "baseline_keystore_prefs"
            private const val MASTER_KEY_URI = "android-keystore:///_baseline_master_key"
            private const val AES256_GCM = "AES256_GCM"
        }
    }
