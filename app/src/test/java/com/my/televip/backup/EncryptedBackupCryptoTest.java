package com.my.televip.backup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

public class EncryptedBackupCryptoTest {

    @Test
    public void roundTripEncryptDecryptSucceeds() throws Exception {
        String payload = "{\"format\":\"opentelevip.deleted_messages\",\"messages\":[{\"msg\":\"hello\"}]}";
        byte[] encrypted = EncryptedBackupCrypto.encrypt(payload, "correct-horse-battery-staple");
        assertTrue(EncryptedBackupCrypto.looksLikeEncryptedBackup(encrypted));
        String decrypted = EncryptedBackupCrypto.decrypt(encrypted, "correct-horse-battery-staple");
        assertEquals(payload, decrypted);
    }

    @Test
    public void wrongPasswordAndTamperingFail() throws Exception {
        byte[] encrypted = EncryptedBackupCrypto.encrypt("secret data", "pass1");
        try {
            EncryptedBackupCrypto.decrypt(encrypted, "pass2");
            fail("Expected decryption failure for wrong passphrase");
        } catch (Exception expected) {
            // ok
        }
        encrypted[encrypted.length - 1] ^= 0x55;
        try {
            EncryptedBackupCrypto.decrypt(encrypted, "pass1");
            fail("Expected decryption failure for tampered ciphertext");
        } catch (Exception expected) {
            // ok
        }
        assertFalse(EncryptedBackupCrypto.looksLikeEncryptedBackup(new byte[]{1, 2, 3}));
    }
}
