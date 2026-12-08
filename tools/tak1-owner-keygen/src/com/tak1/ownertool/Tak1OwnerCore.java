package com.tak1.ownertool;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

/**
 * Pure Java 11+ offline cryptographic core for the TAK1 Owner Code Generator (Windows/Desktop).
 * Produces canonical TAK1-ACT-V1 tokens signed with ECDSA P-256 (secp256r1 / SHA256withECDSA),
 * byte-for-byte compatible with Android Tak1ActivationTokenCodec and Tak1ActivationVerifier.
 */
public final class Tak1OwnerCore {

    public static final String CURVE_NAME = "secp256r1";
    public static final String SIGNATURE_ALG = "SHA256withECDSA";
    public static final String PREFIX = "TAK1-";
    public static final String MAGIC_TEXT = "TAK1";
    public static final int FORMAT_VERSION_V1 = 1;
    public static final String PRODUCT_ID = "TAK1";
    public static final String ACCESS_PERMANENT_AI = "PERMANENT_AI";

    private static final String BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final int PBKDF2_ITERATIONS = 210_000;
    private static final int AES_KEY_BITS = 256;
    private static final int GCM_TAG_BITS = 128;

    private Tak1OwnerCore() {}

    public static final class OwnerKeyBundle {
        public final int keyVersion;
        public final ECPrivateKey privateKey;
        public final ECPublicKey publicKey;

        public OwnerKeyBundle(int keyVersion, ECPrivateKey privateKey, ECPublicKey publicKey) {
            this.keyVersion = keyVersion;
            this.privateKey = privateKey;
            this.publicKey = publicKey;
        }

        public String publicKeyX509Base64() {
            return Base64.getEncoder().encodeToString(publicKey.getEncoded());
        }
    }

    public static final class VerificationOutcome {
        public final boolean valid;
        public final String normalizedPhone;
        public final int keyVersion;
        public final long issuedAtEpochSeconds;
        public final String tokenId;
        public final String message;

        public VerificationOutcome(
                boolean valid,
                String normalizedPhone,
                int keyVersion,
                long issuedAtEpochSeconds,
                String tokenId,
                String message
        ) {
            this.valid = valid;
            this.normalizedPhone = normalizedPhone;
            this.keyVersion = keyVersion;
            this.issuedAtEpochSeconds = issuedAtEpochSeconds;
            this.tokenId = tokenId;
            this.message = message;
        }
    }

    public static OwnerKeyBundle generateOwnerKeyPair(int keyVersion) throws Exception {
        if (keyVersion < 1 || keyVersion > 127) {
            throw new IllegalArgumentException("keyVersion must be between 1 and 127");
        }
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
        kpg.initialize(new ECGenParameterSpec(CURVE_NAME), new SecureRandom());
        KeyPair kp = kpg.generateKeyPair();
        return new OwnerKeyBundle(keyVersion, (ECPrivateKey) kp.getPrivate(), (ECPublicKey) kp.getPublic());
    }

    public static void saveEncryptedKeyBundle(OwnerKeyBundle bundle, Path targetFile, char[] passphrase) throws Exception {
        if (passphrase == null || passphrase.length < 6) {
            throw new IllegalArgumentException("رمز عبور کلید خصوصی باید حداقل ۶ کاراکتر باشد.");
        }
        SecureRandom rng = new SecureRandom();
        byte[] salt = new byte[16];
        byte[] iv = new byte[12];
        rng.nextBytes(salt);
        rng.nextBytes(iv);

        byte[] pkcs8 = bundle.privateKey.getEncoded();
        byte[] x509 = bundle.publicKey.getEncoded();
        byte[] keyBytes = null;
        try {
            SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            PBEKeySpec spec = new PBEKeySpec(passphrase, salt, PBKDF2_ITERATIONS, AES_KEY_BITS);
            keyBytes = skf.generateSecret(spec).getEncoded();
            spec.clearPassword();

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keyBytes, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] encryptedPriv = cipher.doFinal(pkcs8);

            String content = String.join("\n",
                    "TAK1_OWNER_KEY_FORMAT=1",
                    "KEY_VERSION=" + bundle.keyVersion,
                    "SALT_B64=" + Base64.getEncoder().encodeToString(salt),
                    "IV_B64=" + Base64.getEncoder().encodeToString(iv),
                    "CIPHER_PRIV_B64=" + Base64.getEncoder().encodeToString(encryptedPriv),
                    "PUBLIC_X509_B64=" + Base64.getEncoder().encodeToString(x509)
            ) + "\n";

            if (targetFile.getParent() != null) {
                Files.createDirectories(targetFile.getParent());
            }
            Files.writeString(targetFile, content, StandardCharsets.UTF_8);
        } finally {
            Arrays.fill(pkcs8, (byte) 0);
            if (keyBytes != null) Arrays.fill(keyBytes, (byte) 0);
        }
    }

    public static OwnerKeyBundle loadEncryptedKeyBundle(Path sourceFile, char[] passphrase) throws Exception {
        if (!Files.exists(sourceFile)) {
            throw new IllegalArgumentException("فایل کلید یافت نشد: " + sourceFile);
        }
        if (passphrase == null || passphrase.length == 0) {
            throw new IllegalArgumentException("رمز عبور فایل کلید الزامی است.");
        }
        String raw = Files.readString(sourceFile, StandardCharsets.UTF_8);
        int keyVersion = 1;
        String saltB64 = null;
        String ivB64 = null;
        String cipherB64 = null;
        String pubB64 = null;

        for (String line : raw.split("\\R")) {
            int idx = line.indexOf('=');
            if (idx <= 0) continue;
            String k = line.substring(0, idx).trim();
            String v = line.substring(idx + 1).trim();
            switch (k) {
                case "KEY_VERSION" -> keyVersion = Integer.parseInt(v);
                case "SALT_B64" -> saltB64 = v;
                case "IV_B64" -> ivB64 = v;
                case "CIPHER_PRIV_B64" -> cipherB64 = v;
                case "PUBLIC_X509_B64" -> pubB64 = v;
                default -> {}
            }
        }
        if (saltB64 == null || ivB64 == null || cipherB64 == null || pubB64 == null) {
            throw new IllegalArgumentException("ساختار فایل کلید معتبر نیست.");
        }

        byte[] salt = Base64.getDecoder().decode(saltB64);
        byte[] iv = Base64.getDecoder().decode(ivB64);
        byte[] cipherPriv = Base64.getDecoder().decode(cipherB64);
        byte[] pubBytes = Base64.getDecoder().decode(pubB64);

        byte[] keyBytes = null;
        byte[] pkcs8 = null;
        try {
            SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            PBEKeySpec spec = new PBEKeySpec(passphrase, salt, PBKDF2_ITERATIONS, AES_KEY_BITS);
            keyBytes = skf.generateSecret(spec).getEncoded();
            spec.clearPassword();

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyBytes, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
            pkcs8 = cipher.doFinal(cipherPriv);

            KeyFactory kf = KeyFactory.getInstance("EC");
            ECPrivateKey priv = (ECPrivateKey) kf.generatePrivate(new PKCS8EncodedKeySpec(pkcs8));
            ECPublicKey pub = (ECPublicKey) kf.generatePublic(new X509EncodedKeySpec(pubBytes));
            return new OwnerKeyBundle(keyVersion, priv, pub);
        } finally {
            if (keyBytes != null) Arrays.fill(keyBytes, (byte) 0);
            if (pkcs8 != null) Arrays.fill(pkcs8, (byte) 0);
        }
    }

    public static String normalizeIranMobile(String raw) {
        if (raw == null) return null;
        String cleaned = raw.trim();
        if (cleaned.isEmpty()) return null;

        StringBuilder digits = new StringBuilder(cleaned.length());
        for (int i = 0; i < cleaned.length(); i++) {
            char ch = cleaned.charAt(i);
            if (ch >= '0' && ch <= '9') {
                digits.append(ch);
            } else if (ch >= '\u06F0' && ch <= '\u06F9') {
                digits.append((char) ('0' + (ch - '\u06F0')));
            } else if (ch >= '\u0660' && ch <= '\u0669') {
                digits.append((char) ('0' + (ch - '\u0660')));
            } else if (ch == '+' || ch == '-' || ch == ' ' || ch == '(' || ch == ')'
                    || ch == '\u200C' || ch == '\u200F' || ch == '\u200E') {
                // Allowed separator
            } else {
                return null;
            }
        }

        String d = digits.toString();
        String canonical;
        if (d.length() == 14 && d.startsWith("00989")) {
            canonical = d.substring(2);
        } else if (d.length() == 12 && d.startsWith("989")) {
            canonical = d;
        } else if (d.length() == 11 && d.startsWith("09")) {
            canonical = "98" + d.substring(1);
        } else if (d.length() == 10 && d.startsWith("9")) {
            canonical = "98" + d;
        } else {
            return null;
        }
        return canonical.matches("^989\\d{9}$") ? canonical : null;
    }

    public static String signActivationToken(OwnerKeyBundle bundle, String rawPhone) throws Exception {
        String normalizedPhone = normalizeIranMobile(rawPhone);
        if (normalizedPhone == null) {
            throw new IllegalArgumentException("شماره موبایل ایران معتبر نیست (مثال: 09123456789).");
        }
        long issuedAt = Instant.now().getEpochSecond();
        String tokenId = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
        byte[] payloadBytes = serializePayloadCanonical(bundle.keyVersion, normalizedPhone, issuedAt, tokenId);

        Signature signer = Signature.getInstance(SIGNATURE_ALG);
        signer.initSign(bundle.privateKey, new SecureRandom());
        signer.update(payloadBytes);
        byte[] signatureBytes = signer.sign();

        ByteBuffer env = ByteBuffer.allocate(2 + payloadBytes.length + signatureBytes.length).order(ByteOrder.BIG_ENDIAN);
        env.putShort((short) payloadBytes.length);
        env.put(payloadBytes);
        env.put(signatureBytes);

        String base32 = base32EncodeNoPadding(env.array());
        return PREFIX + groupBy5(base32);
    }

    public static ECPublicKey decodePublicKeyBase64(String base64) throws Exception {
        byte[] bytes = Base64.getDecoder().decode(base64.trim());
        KeyFactory kf = KeyFactory.getInstance("EC");
        return (ECPublicKey) kf.generatePublic(new X509EncodedKeySpec(bytes));
    }

    public static VerificationOutcome verifyToken(ECPublicKey publicKey, String rawPhone, String rawCode) {
        try {
            String normalizedPhone = normalizeIranMobile(rawPhone);
            if (normalizedPhone == null) {
                return new VerificationOutcome(false, "", 0, 0L, "", "فرمت شماره موبایل معتبر نیست.");
            }
            String clean = rawCode == null ? "" : rawCode.trim()
                    .replace("\u200C", "")
                    .replace("\u200F", "")
                    .replace("\u200E", "")
                    .toUpperCase(Locale.ROOT);
            if (!clean.startsWith("TAK1")) {
                return new VerificationOutcome(false, normalizedPhone, 0, 0L, "", "کد باید با پیشوند TAK1- شروع شود.");
            }
            String body = clean.substring(4).replaceAll("[\\s-]+", "");
            byte[] envBytes = base32DecodeNoPadding(body);
            if (envBytes == null || envBytes.length < 82) {
                return new VerificationOutcome(false, normalizedPhone, 0, 0L, "", "کد Base32 معتبر نیست.");
            }

            ByteBuffer env = ByteBuffer.wrap(envBytes).order(ByteOrder.BIG_ENDIAN);
            int payloadLen = env.getShort() & 0xFFFF;
            if (payloadLen < 16 || 2 + payloadLen >= envBytes.length) {
                return new VerificationOutcome(false, normalizedPhone, 0, 0L, "", "طول داده توکن نامعتبر است.");
            }
            byte[] payloadBytes = new byte[payloadLen];
            env.get(payloadBytes);
            byte[] sigBytes = new byte[env.remaining()];
            env.get(sigBytes);

            ByteBuffer p = ByteBuffer.wrap(payloadBytes).order(ByteOrder.BIG_ENDIAN);
            byte[] magic = new byte[4];
            p.get(magic);
            if (!Arrays.equals(magic, MAGIC_TEXT.getBytes(StandardCharsets.US_ASCII))) {
                return new VerificationOutcome(false, normalizedPhone, 0, 0L, "", "سربرگ توکن TAK1 معتبر نیست.");
            }
            int fmt = p.get() & 0xFF;
            int keyVer = p.get() & 0xFF;
            if (fmt != FORMAT_VERSION_V1) {
                return new VerificationOutcome(false, normalizedPhone, keyVer, 0L, "", "نسخه توکن پشتیبانی نمی‌شود.");
            }
            String product = readStr(p);
            String phone = readStr(p);
            long issuedAt = p.getLong();
            String tokenId = readStr(p);
            String access = readStr(p);
            if (p.hasRemaining()) {
                return new VerificationOutcome(false, normalizedPhone, keyVer, issuedAt, tokenId, "ساختار داخلی توکن خراب است.");
            }

            Signature sig = Signature.getInstance(SIGNATURE_ALG);
            sig.initVerify(publicKey);
            sig.update(payloadBytes);
            boolean sigOk = sig.verify(sigBytes);
            if (!sigOk) {
                return new VerificationOutcome(false, phone, keyVer, issuedAt, tokenId, "امضای دیجیتال با این کلید عمومی تطابق ندارد.");
            }
            if (!PRODUCT_ID.equals(product) || !ACCESS_PERMANENT_AI.equals(access) || !normalizedPhone.equals(phone)) {
                return new VerificationOutcome(false, phone, keyVer, issuedAt, tokenId, "شماره تلفن با کد صادرشده مطابقت ندارد.");
            }
            return new VerificationOutcome(true, phone, keyVer, issuedAt, tokenId, "امضای دیجیتال معتبر است و شماره تلفن تطابق کامل دارد.");
        } catch (Exception e) {
            return new VerificationOutcome(false, "", 0, 0L, "", "خطا در بررسی کد: " + e.getMessage());
        }
    }

    public static Path findAndroidProjectRoot(Path startDir) {
        Path cur = startDir != null ? startDir.toAbsolutePath().normalize() : Paths.get("").toAbsolutePath().normalize();
        for (int i = 0; i < 8 && cur != null; i++) {
            Path candidate = cur.resolve("app/src/main/java/com/example/domain/activation/Tak1PublicKeyRegistry.kt");
            if (java.nio.file.Files.isRegularFile(candidate)) {
                return cur;
            }
            cur = cur.getParent();
        }
        return null;
    }

    public static Path resolveRegistryFile(Path projectRoot) {
        return projectRoot.resolve("app/src/main/java/com/example/domain/activation/Tak1PublicKeyRegistry.kt");
    }

    public static String extractPublicKeyFromKeyFile(Path sourceFile) throws Exception {
        if (!Files.exists(sourceFile)) {
            throw new IllegalArgumentException("فایل کلید یافت نشد: " + sourceFile);
        }
        String raw = Files.readString(sourceFile, StandardCharsets.UTF_8);
        for (String line : raw.split("\\R")) {
            int idx = line.indexOf('=');
            if (idx <= 0) continue;
            String k = line.substring(0, idx).trim();
            String v = line.substring(idx + 1).trim();
            if ("PUBLIC_X509_B64".equals(k) && !v.isEmpty()) {
                decodePublicKeyBase64(v); // verify valid EC public key
                return v;
            }
        }
        throw new IllegalArgumentException("کلید عمومی در فایل کلید یافت نشد.");
    }

    public static String readEmbeddedPublicKeyFromRegistry(Path registryFile) throws Exception {
        if (!Files.isRegularFile(registryFile)) {
            throw new IllegalArgumentException("فایل Tak1PublicKeyRegistry.kt پیدا نشد: " + registryFile);
        }
        String content = Files.readString(registryFile, StandardCharsets.UTF_8);
        int start = content.indexOf("// BEGIN_TAK1_PUBLIC_KEY_V1");
        int end = content.indexOf("// END_TAK1_PUBLIC_KEY_V1");
        if (start < 0 || end <= start) {
            throw new IllegalStateException("نشانگر کلید عمومی در فایل اندروید پیدا نشد.");
        }
        String block = content.substring(start, end);
        int q1 = block.indexOf('"');
        int q2 = block.lastIndexOf('"');
        if (q1 < 0 || q2 <= q1) {
            throw new IllegalStateException("مقدار کلید عمومی در فایل اندروید معتبر نیست.");
        }
        return block.substring(q1 + 1, q2).trim();
    }

    public static void syncPublicKeyToRegistryFile(Path registryFile, String publicKeyBase64) throws Exception {
        String cleanPub = publicKeyBase64 == null ? "" : publicKeyBase64.trim();
        if (cleanPub.isEmpty() || cleanPub.contains("\"") || cleanPub.contains("\\") || cleanPub.contains("PRIVATE")) {
            throw new IllegalArgumentException("فرمت کلید عمومی نامعتبر است.");
        }
        // Cryptographically validate it is genuinely an EC secp256r1 X.509 Public Key
        ECPublicKey expectedKey = decodePublicKeyBase64(cleanPub);

        if (!Files.isRegularFile(registryFile)) {
            throw new IllegalArgumentException("فایل مقصد اندروید پیدا نشد: " + registryFile);
        }
        String content = Files.readString(registryFile, StandardCharsets.UTF_8);
        String lineSep = content.contains("\r\n") ? "\r\n" : "\n";

        int beginIdx = content.indexOf("// BEGIN_TAK1_PUBLIC_KEY_V1");
        int endMarkerStart = content.indexOf("// END_TAK1_PUBLIC_KEY_V1");
        if (beginIdx < 0 || endMarkerStart <= beginIdx) {
            throw new IllegalStateException("نشانگر BEGIN_TAK1_PUBLIC_KEY_V1 در فایل اندروید پیدا نشد.");
        }
        int endMarkerEnd = endMarkerStart + "// END_TAK1_PUBLIC_KEY_V1".length();

        String replacement = "// BEGIN_TAK1_PUBLIC_KEY_V1" + lineSep +
                "    const val OWNER_PUBLIC_KEY_V1_BASE64: String =" + lineSep +
                "        \"" + cleanPub + "\"" + lineSep +
                "    // END_TAK1_PUBLIC_KEY_V1";

        String updated = content.substring(0, beginIdx) + replacement + content.substring(endMarkerEnd);
        Files.writeString(registryFile, updated, StandardCharsets.UTF_8);

        // Read back and verify integrity & zero private key leakage
        String verifiedWritten = readEmbeddedPublicKeyFromRegistry(registryFile);
        if (!cleanPub.equals(verifiedWritten)) {
            throw new IllegalStateException("بررسی پس از نوشتن کلید عمومی ناموفق بود.");
        }
        ECPublicKey reloadedKey = decodePublicKeyBase64(verifiedWritten);
        if (!Arrays.equals(expectedKey.getEncoded(), reloadedKey.getEncoded())) {
            throw new IllegalStateException("کلید ذخیره‌شده با کلید عمومی اصلی تطابق ندارد.");
        }
        String postCheck = Files.readString(registryFile, StandardCharsets.UTF_8);
        if (postCheck.contains("CIPHER_PRIV_B64") || postCheck.contains("BEGIN PRIVATE KEY")) {
            throw new SecurityException("هشدار امنیتی: داده غیرمجاز در فایل اندروید تشخیص داده شد.");
        }
    }

    private static byte[] serializePayloadCanonical(int keyVersion, String phone, long issuedAt, String tokenId) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream(96);
        out.write(MAGIC_TEXT.getBytes(StandardCharsets.US_ASCII));
        out.write(FORMAT_VERSION_V1);
        out.write(keyVersion);
        writeStr(out, PRODUCT_ID);
        writeStr(out, phone);
        out.write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(issuedAt).array());
        writeStr(out, tokenId);
        writeStr(out, ACCESS_PERMANENT_AI);
        return out.toByteArray();
    }

    private static void writeStr(ByteArrayOutputStream out, String text) throws Exception {
        byte[] b = text.getBytes(StandardCharsets.UTF_8);
        out.write((b.length >>> 8) & 0xFF);
        out.write(b.length & 0xFF);
        out.write(b);
    }

    private static String readStr(ByteBuffer buf) {
        if (buf.remaining() < 2) throw new IllegalArgumentException("truncated string len");
        int len = buf.getShort() & 0xFFFF;
        if (len < 1 || len > 128 || buf.remaining() < len) throw new IllegalArgumentException("invalid string len");
        byte[] b = new byte[len];
        buf.get(b);
        return new String(b, StandardCharsets.UTF_8);
    }

    private static String groupBy5(String s) {
        StringBuilder sb = new StringBuilder(s.length() + s.length() / 5);
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && i % 5 == 0) sb.append('-');
            sb.append(s.charAt(i));
        }
        return sb.toString();
    }

    private static String base32EncodeNoPadding(byte[] data) {
        StringBuilder sb = new StringBuilder((data.length * 8 + 4) / 5);
        int buffer = 0;
        int bitsLeft = 0;
        for (byte value : data) {
            buffer = (buffer << 8) | (value & 0xFF);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                int idx = (buffer >>> (bitsLeft - 5)) & 0x1F;
                sb.append(BASE32_ALPHABET.charAt(idx));
                bitsLeft -= 5;
            }
        }
        if (bitsLeft > 0) {
            int idx = (buffer << (5 - bitsLeft)) & 0x1F;
            sb.append(BASE32_ALPHABET.charAt(idx));
        }
        return sb.toString();
    }

    private static byte[] base32DecodeNoPadding(String encoded) {
        if (encoded == null || encoded.isEmpty()) return null;
        if ((encoded.length() * 5) % 8 >= 5) return null;
        ByteArrayOutputStream out = new ByteArrayOutputStream((encoded.length() * 5) / 8);
        int buffer = 0;
        int bitsLeft = 0;
        for (int i = 0; i < encoded.length(); i++) {
            int val = BASE32_ALPHABET.indexOf(encoded.charAt(i));
            if (val < 0) return null;
            buffer = (buffer << 5) | val;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                out.write((buffer >>> (bitsLeft - 8)) & 0xFF);
                bitsLeft -= 8;
            }
        }
        if (bitsLeft > 0) {
            int mask = (1 << bitsLeft) - 1;
            if ((buffer & mask) != 0) return null;
        }
        return out.toByteArray();
    }
}
