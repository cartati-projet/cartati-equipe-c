package com.bankati.issuer.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import com.bankati.issuer.config.IssuerProperties;

/**
 * Toute la cryptographie des cartes, au même endroit :
 * <ul>
 *   <li>empreinte du numéro (HMAC-SHA256) : retrouver une carte sans stocker son numéro en clair ;</li>
 *   <li>chiffrement AES-GCM du numéro : le restituer une seule fois à la création ;</li>
 *   <li>CVV calculé (HMAC du numéro et de l'expiration) : jamais stocké ;</li>
 *   <li>empreinte de l'OTP : jamais stocké en clair.</li>
 * </ul>
 * Les clés viennent de variables d'environnement (CARD_ENCRYPTION_KEY, CARD_HMAC_KEY), jamais du code.
 */
@Component
public class CardCrypto {

    private static final int GCM_TAG_BITS = 128;
    private static final int IV_BYTES = 12;

    private final SecretKeySpec encryptionKey;
    private final SecretKeySpec hmacKey;
    private final SecureRandom random = new SecureRandom();

    public CardCrypto(IssuerProperties properties) {
        byte[] enc = Base64.getDecoder().decode(properties.card().encryptionKey());
        if (enc.length != 32) {
            throw new IllegalStateException("CARD_ENCRYPTION_KEY doit être du base64 de 32 octets");
        }
        byte[] mac = Base64.getDecoder().decode(properties.card().hmacKey());
        if (mac.length < 16) {
            throw new IllegalStateException("CARD_HMAC_KEY doit faire au moins 16 octets (base64)");
        }
        this.encryptionKey = new SecretKeySpec(enc, "AES");
        this.hmacKey = new SecretKeySpec(mac, "HmacSHA256");
    }

    public String panHash(String pan) {
        return hmacHex("PAN|" + pan);
    }

    public String encryptPan(String pan) {
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(pan.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(encrypted, 0, out, iv.length, encrypted.length);
            return Base64.getEncoder().encodeToString(out);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Chiffrement impossible", e);
        }
    }

    public String decryptPan(String encrypted) {
        try {
            byte[] in = Base64.getDecoder().decode(encrypted);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey, new GCMParameterSpec(GCM_TAG_BITS, in, 0, IV_BYTES));
            return new String(cipher.doFinal(in, IV_BYTES, in.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Déchiffrement impossible", e);
        }
    }

    /** CVV à 3 chiffres, déterministe pour un numéro et une expiration donnés. */
    public String cvv(String pan, int expiryMonth, int expiryYear) {
        byte[] h = hmac("CVV|" + pan + "|" + String.format("%02d%04d", expiryMonth, expiryYear));
        long value = ((h[0] & 0xFFL) << 24) | ((h[1] & 0xFFL) << 16) | ((h[2] & 0xFFL) << 8) | (h[3] & 0xFFL);
        return String.format("%03d", value % 1000);
    }

    /** Comparaison en temps constant. */
    public boolean cvvMatches(String pan, int expiryMonth, int expiryYear, String candidate) {
        if (candidate == null) {
            return false;
        }
        return MessageDigest.isEqual(cvv(pan, expiryMonth, expiryYear).getBytes(StandardCharsets.UTF_8),
                candidate.getBytes(StandardCharsets.UTF_8));
    }

    /** Code OTP à 6 chiffres, tiré d'un générateur cryptographique. */
    public String newOtp() {
        return String.format("%06d", random.nextInt(1_000_000));
    }

    public String otpHash(UUID transactionId, String otp) {
        return hmacHex("OTP|" + transactionId + "|" + otp);
    }

    /** Code d'autorisation à 6 caractères A-Z0-9 (celui du contrat). */
    public String newAuthorizationCode() {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        StringBuilder sb = new StringBuilder(6);
        for (int i = 0; i < 6; i++) {
            sb.append(alphabet.charAt(random.nextInt(alphabet.length())));
        }
        return sb.toString();
    }

    public String sha256Hex(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private String hmacHex(String data) {
        return HexFormat.of().formatHex(hmac(data));
    }

    private byte[] hmac(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(hmacKey);
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC impossible", e);
        }
    }
}
