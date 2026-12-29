package org.independent.chat;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Encrypted blobs are device-bound, and excluded from automatic backups. */
final class PrivateStore {
    private static final String ALIAS = "chat.local.v1";
    private static final String KEYSTORE = "AndroidKeyStore";
    private static final int MAX = 16 * 1024 * 1024;
    private final File directory;

    PrivateStore(Context context) {
        directory = context.getNoBackupFilesDir();
    }

    private SecretKey secret(boolean create) throws Exception {
        KeyStore store = KeyStore.getInstance(KEYSTORE);
        store.load(null);
        SecretKey key = (SecretKey) store.getKey(ALIAS, null);
        if (key != null) return key;
        if (!create) throw new IOException();
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }

    private AtomicFile file(byte[] name) throws Exception {
        if (name.length < 1 || name.length > 512) throw new IllegalArgumentException();
        String id = android.util.Base64.encodeToString(
                MessageDigest.getInstance("SHA-256").digest(name),
                android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
        return new AtomicFile(new File(directory, "record-" + id));
    }

    String load(String key) throws Exception {
        byte[] name = key.getBytes(StandardCharsets.UTF_8);
        AtomicFile storage = file(name);
        if (!storage.getBaseFile().exists()) return null;
        byte[] blob = storage.readFully();
        if (blob.length < 28 || blob.length > MAX + 28) throw new IOException();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, secret(false),
                new GCMParameterSpec(128, Arrays.copyOfRange(blob, 0, 12)));
        cipher.updateAAD(name);
        return new String(cipher.doFinal(blob, 12, blob.length - 12), StandardCharsets.UTF_8);
    }

    boolean save(String key, String value) throws Exception {
        byte[] name = key.getBytes(StandardCharsets.UTF_8);
        AtomicFile storage = file(name);
        byte[] data = value.getBytes(StandardCharsets.UTF_8);
        if (data.length > MAX) throw new IOException();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, secret(true));
        cipher.updateAAD(name);
        byte[] encrypted = cipher.doFinal(data);
        byte[] nonce = cipher.getIV();
        if (nonce.length != 12) throw new IOException();
        FileOutputStream stream = storage.startWrite();
        try {
            stream.write(nonce);
            stream.write(encrypted);
            storage.finishWrite(stream);
        } catch (Exception failed) {
            storage.failWrite(stream);
            throw failed;
        }
        return true;
    }
}
