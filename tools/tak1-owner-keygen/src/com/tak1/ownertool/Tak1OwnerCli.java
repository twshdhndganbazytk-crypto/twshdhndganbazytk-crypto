package com.tak1.ownertool;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.interfaces.ECPublicKey;

/**
 * CLI interface for TAK1 Owner Key Generator, Android Public Key Sync & Token Issuer.
 */
public final class Tak1OwnerCli {

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            printUsage();
            return;
        }
        String cmd = args[0];
        switch (cmd) {
            case "keygen" -> {
                Path outPath = args.length > 1 ? Paths.get(args[1]) : Paths.get("keys/owner-key-v1.enc");
                String pass = args.length > 2 ? args[2] : "";
                int version = args.length > 3 ? Integer.parseInt(args[3]) : 1;
                if (pass.length() < 6) {
                    System.err.println("ERROR: رمز عبور باید حداقل ۶ کاراکتر باشد.");
                    System.exit(2);
                }
                Tak1OwnerCore.OwnerKeyBundle bundle = Tak1OwnerCore.generateOwnerKeyPair(version);
                Tak1OwnerCore.saveEncryptedKeyBundle(bundle, outPath, pass.toCharArray());
                System.out.println("ENCRYPTED_KEY_SAVED=" + outPath.toAbsolutePath());
                System.out.println("KEY_VERSION=" + bundle.keyVersion);
                System.out.println("PUBLIC_KEY_X509_BASE64=" + bundle.publicKeyX509Base64());
            }
            case "sync-android" -> {
                Path keyPath = args.length > 1 ? Paths.get(args[1]) : Paths.get("keys/owner-key-v1.enc");
                Path projectRoot = args.length > 2
                        ? Paths.get(args[2])
                        : Tak1OwnerCore.findAndroidProjectRoot(Paths.get("").toAbsolutePath());
                if (projectRoot == null) {
                    System.err.println("ERROR: پوشه پروژه اندروید یافت نشد.");
                    System.exit(4);
                }
                String pubB64 = Tak1OwnerCore.extractPublicKeyFromKeyFile(keyPath);
                Path registryFile = Tak1OwnerCore.resolveRegistryFile(projectRoot);
                Tak1OwnerCore.syncPublicKeyToRegistryFile(registryFile, pubB64);
                System.out.println("SYNC_OK=true");
                System.out.println("REGISTRY_FILE=" + registryFile.toAbsolutePath());
                System.out.println("PUBLIC_KEY_X509_BASE64=" + pubB64);
            }
            case "export-pub" -> {
                Path keyPath = Paths.get(args[1]);
                String pubB64 = Tak1OwnerCore.extractPublicKeyFromKeyFile(keyPath);
                System.out.println(pubB64);
            }
            case "issue" -> {
                Path keyPath = Paths.get(args[1]);
                String pass = args[2];
                String phone = args[3];
                Tak1OwnerCore.OwnerKeyBundle bundle = Tak1OwnerCore.loadEncryptedKeyBundle(keyPath, pass.toCharArray());
                String code = Tak1OwnerCore.signActivationToken(bundle, phone);
                System.out.println("NORMALIZED_PHONE=" + Tak1OwnerCore.normalizeIranMobile(phone));
                System.out.println("ACTIVATION_CODE=" + code);
            }
            case "verify" -> {
                String pubB64 = args[1];
                String phone = args[2];
                String code = args[3];
                ECPublicKey pubKey = Tak1OwnerCore.decodePublicKeyBase64(pubB64);
                Tak1OwnerCore.VerificationOutcome res = Tak1OwnerCore.verifyToken(pubKey, phone, code);
                System.out.println("VALID=" + res.valid);
                System.out.println("PHONE=" + res.normalizedPhone);
                System.out.println("KEY_VERSION=" + res.keyVersion);
                System.out.println("TOKEN_ID=" + res.tokenId);
                System.out.println("MESSAGE=" + res.message);
                if (!res.valid) System.exit(3);
            }
            default -> printUsage();
        }
    }

    private static void printUsage() {
        System.out.println("""
            TAK1 Owner Key Generator CLI (Offline ECDSA P-256)
            Commands:
              keygen <keyFile.enc> <passphrase> [keyVersion]
              sync-android [keyFile.enc] [projectRoot]
              export-pub <keyFile.enc>
              issue <keyFile.enc> <passphrase> <iranMobilePhone>
              verify <publicKeyX509Base64> <iranMobilePhone> <activationCode>
            """);
    }
}
