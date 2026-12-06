package ru.hits.ai.application.service.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.client.calendar.PersonalCalendarException;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

@Service
@RequiredArgsConstructor
public class PersonalCalendarTokenCipher {

    private static final SecureRandom RANDOM = new SecureRandom();
    private final PersonalCalendarSettings settings;

    public String encrypt(String subject, String purpose, String plaintext) {
        try {
            byte[] nonce = new byte[12];
            RANDOM.nextBytes(nonce);
            Cipher cipher = prepare(Cipher.ENCRYPT_MODE, subject, purpose, nonce);
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(ByteBuffer.allocate(nonce.length + encrypted.length)
                    .put(nonce).put(encrypted).array());
        } catch (GeneralSecurityException | IllegalArgumentException failure) {
            throw unavailable();
        }
    }

    public String decrypt(String subject, String purpose, String ciphertext) {
        try {
            byte[] data = Base64.getUrlDecoder().decode(ciphertext);
            if (data.length < 29) throw new IllegalArgumentException();
            byte[] nonce = java.util.Arrays.copyOfRange(data, 0, 12);
            Cipher cipher = prepare(Cipher.DECRYPT_MODE, subject, purpose, nonce);
            return new String(cipher.doFinal(data, 12, data.length - 12), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException failure) {
            throw unavailable();
        }
    }

    private Cipher prepare(int mode, String subject, String purpose, byte[] nonce) throws GeneralSecurityException {
        String encodedKey = settings.getEncryptionKey();
        if (encodedKey == null || encodedKey.isBlank()) throw new IllegalArgumentException();
        byte[] key = Base64.getUrlDecoder().decode(encodedKey);
        if (key.length != 32) throw new IllegalArgumentException();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        cipher.updateAAD((purpose + ":" + subject).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }

    private PersonalCalendarException unavailable() {
        return new PersonalCalendarException("Не удалось обработать ключи календаря. Проверь GOOGLE_CALENDAR_ENCRYPTION_KEY и подключи календарь заново.");
    }
}
