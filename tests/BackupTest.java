package com.sk.nexora;

import java.io.*;
import java.security.GeneralSecurityException;
import java.util.*;
import javax.crypto.SecretKey;

// Host-side round trip using the exact same primitives and framing as the Android backup writer.
public class BackupTest {
  static void check(String input, SecretKey key, byte[] archive, byte[] photo) throws Exception {
    try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(archive))) {
      if (!input.equals(Vault.utf(Vault.unblock(in, key, "manifest")))) throw new AssertionError();
      if (!Arrays.equals(photo, Vault.unblock(in, key, Vault.id(photo))) || in.read() != -1)
        throw new AssertionError();
    }
  }

  static void reject(String input, SecretKey key, byte[] archive, byte[] photo) throws Exception {
    try {
      check(input, key, archive, photo);
    } catch (IOException | GeneralSecurityException expected) {
      return;
    }
    throw new AssertionError("Expected a damaged archive to be rejected");
  }

  public static void main(String[] args) throws Exception {
    byte[] salt = Vault.rand(16);
    SecretKey key = Vault.derive("test password only", salt);
    byte[] photo = Vault.rand(256000);
    String input = "Hello, Srikanth. ನಮಸ್ಕಾರ";
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (DataOutputStream out = new DataOutputStream(bytes)) {
      Vault.block(out, key, Vault.bytes(input), "manifest");
      Vault.block(out, key, photo, Vault.id(photo));
    }
    byte[] data = bytes.toByteArray();
    check(input, key, data, photo);
    reject(input, Vault.derive("different password", salt), data, photo);
    reject(input, key, Arrays.copyOf(data, data.length - 1), photo);
    data[data.length / 2] ^= 1;
    reject(input, key, data, photo);
    System.out.println(
        "Unicode and attachment round trip passed. Incorrect password, truncation and modified data"
            + " were rejected.");
  }
}
