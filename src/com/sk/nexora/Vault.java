package com.sk.nexora;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.security.keystore.KeyGenParameterSpec;
import android.util.AtomicFile;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class Vault {
  static final int FORMAT = 1314411265;
  static final String alias = "nexora.key.1";
  private static SecretKey local;
  final Context c;
  final SharedPreferences pref;
  final File root;
  static final SecureRandom random = new SecureRandom();
  static final Object mutex = new Object();

  Vault(Context context) {
    Context applicationContext = context.getApplicationContext();
    this.c = applicationContext;
    File file = new File(applicationContext.getFilesDir(), "vault");
    this.root = file;
    file.mkdirs();
    this.pref = applicationContext.getSharedPreferences("system", 0);
  }

  static String utf(byte[] bArr) {
    return new String(bArr, StandardCharsets.UTF_8);
  }

  static byte[] bytes(String str) {
    return str.getBytes(StandardCharsets.UTF_8);
  }

  static String hex(byte[] bArr) {
    StringBuilder sb = new StringBuilder();
    for (byte b : bArr) {
      sb.append(Integer.toHexString((b & 255) + 256).substring(1));
    }
    return sb.toString();
  }

  static byte[] rand(int i) {
    byte[] bArr = new byte[i];
    random.nextBytes(bArr);
    return bArr;
  }

  static String id(byte[] bArr) throws Exception {
    return hex(MessageDigest.getInstance("SHA-256").digest(bArr));
  }

  static byte[] read(InputStream inputStream, int i) throws IOException {
    if (inputStream == null) {
      throw new IOException("Cannot read this file");
    }
    try {
      ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
      try {
        byte[] bArr = new byte[32768];
        while (true) {
          int read = inputStream.read(bArr);
          if (read == -1) {
            byte[] byteArray = byteArrayOutputStream.toByteArray();
            byteArrayOutputStream.close();
            if (inputStream != null) {
              inputStream.close();
            }
            return byteArray;
          }
          if (byteArrayOutputStream.size() + read > i) {
            throw new IOException("File is too large. Limit " + (i / 1048576) + " MB");
          }
          byteArrayOutputStream.write(bArr, 0, read);
        }
      } finally {
      }
    } catch (Throwable th) {
      if (inputStream != null) {
        try {
          inputStream.close();
        } catch (Throwable th2) {
          th.addSuppressed(th2);
        }
      }
      throw th;
    }
  }

  static SecretKey derive(String str, byte[] bArr) throws Exception {
    PBEKeySpec pBEKeySpec = new PBEKeySpec(str.toCharArray(), bArr, 310000, 256);
    try {
      return new SecretKeySpec(
          SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
              .generateSecret(pBEKeySpec)
              .getEncoded(),
          "AES");
    } finally {
      pBEKeySpec.clearPassword();
    }
  }

  static byte[] seal(SecretKey secretKey, byte[] bArr, String str) throws Exception {
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(1, secretKey);
    cipher.updateAAD(bytes(str));
    byte[] iv = cipher.getIV();
    if (iv.length != 12) {
      throw new IOException("Unsupported system encryption");
    }
    byte[] copyOf = Arrays.copyOf(iv, cipher.getOutputSize(bArr.length) + 12);
    cipher.doFinal(bArr, 0, bArr.length, copyOf, 12);
    return copyOf;
  }

  static byte[] open(SecretKey secretKey, byte[] bArr, String str) throws Exception {
    if (bArr.length < 28) {
      throw new IOException("Incomplete encrypted file");
    }
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(2, secretKey, new GCMParameterSpec(128, bArr, 0, 12));
    cipher.updateAAD(bytes(str));
    return cipher.doFinal(bArr, 12, bArr.length - 12);
  }

  static void atomic(AtomicFile atomicFile, byte[] bArr) throws IOException {
    FileOutputStream startWrite = atomicFile.startWrite();
    try {
      startWrite.write(bArr);
      atomicFile.finishWrite(startWrite);
    } catch (Exception e) {
      atomicFile.failWrite(startWrite);
      throw e;
    }
  }

  private SecretKey key() throws Exception {
    synchronized (mutex) {
      SecretKey secretKey = local;
      if (secretKey != null) {
        return secretKey;
      }
      KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
      keyStore.load(null);
      AtomicFile file = file("key");
      if (!keyStore.containsAlias(alias)) {
        if (file.getBaseFile().exists()) {
          throw new IOException("Device key unavailable. Restore an external backup.");
        }
        KeyGenerator keyGenerator = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        keyGenerator.init(
            new KeyGenParameterSpec.Builder(alias, 3)
                .setKeySize(256)
                .setBlockModes("GCM")
                .setEncryptionPaddings("NoPadding")
                .build());
        keyGenerator.generateKey();
      }
      SecretKey secretKey2 = (SecretKey) keyStore.getKey(alias, null);
      if (!file.getBaseFile().exists()) {
        atomic(file, seal(secretKey2, rand(32), "local-key"));
      }
      SecretKeySpec secretKeySpec =
          new SecretKeySpec(open(secretKey2, file.readFully(), "local-key"), "AES");
      local = secretKeySpec;
      return secretKeySpec;
    }
  }

  private AtomicFile file(String str) {
    if (str.matches("[a-z0-9]{1,64}")) {
      return new AtomicFile(new File(this.root, str));
    }
    throw new IllegalArgumentException();
  }

  byte[] get(String str) throws Exception {
    byte[] open;
    synchronized (mutex) {
      open = open(key(), file(str).readFully(), str);
    }
    return open;
  }

  void put(String str, byte[] bArr) throws Exception {
    synchronized (mutex) {
      atomic(file(str), seal(key(), bArr, str));
    }
  }

  String media(byte[] bArr) throws Exception {
    String id = id(bArr);
    put(id, bArr);
    return id;
  }

  byte[] media(String str) throws Exception {
    if (str.matches("[0-9a-f]{64}")) {
      return get(str);
    }
    throw new IOException("Invalid attachment");
  }

  JSONObject state() throws Exception {
    synchronized (mutex) {
      if (file("state").getBaseFile().exists()) {
        return new JSONObject(utf(get("state")));
      }
      return new JSONObject();
    }
  }

  boolean locked() {
    return file("pin").getBaseFile().exists();
  }

  void newPin(String str) throws Exception {
    if (str.isEmpty()) {
      file("pin").delete();
      this.pref.edit().putBoolean("bio", false).apply();
    } else {
      if (!str.matches("[0-9]{6,12}")) {
        throw new IOException("Choose 6–12 digits");
      }
      byte[] rand = rand(16);
      byte[] copyOf = Arrays.copyOf(rand, 48);
      System.arraycopy(derive(str, rand).getEncoded(), 0, copyOf, 16, 32);
      put("pin", copyOf);
    }
  }

  void checkPin(String str) throws Exception {
    if (!locked()) {
      throw new IOException("Turn on app lock first");
    }
    long j = this.pref.getLong("delay", 0L) - System.currentTimeMillis();
    if (j > 0) {
      throw new IOException("Try again in " + ((j / 1000) + 1) + " seconds");
    }
    byte[] bArr = get("pin");
    if (!MessageDigest.isEqual(
        Arrays.copyOfRange(bArr, 16, 48), derive(str, Arrays.copyOf(bArr, 16)).getEncoded())) {
      int i = this.pref.getInt("fails", 0) + 1;
      this.pref
          .edit()
          .putInt("fails", i)
          .putLong(
              "delay",
              i >= 5 ? System.currentTimeMillis() + Math.min(300000L, (i - 3) * 30000) : 0L)
          .commit();
      throw new IOException("Incorrect PIN");
    }
    this.pref.edit().remove("fails").remove("delay").apply();
  }

  static Set<String> refs(JSONObject jSONObject) throws JSONException {
    TreeSet<String> treeSet = new TreeSet<>();
    JSONArray optJSONArray = jSONObject.optJSONArray("docs");
    if (optJSONArray != null) {
      for (int i = 0; i < optJSONArray.length(); i++) {
        String optString = optJSONArray.getJSONObject(i).optString("id");
        if (optString.matches("[0-9a-f]{64}")) {
          treeSet.add(optString);
        }
      }
    }
    return treeSet;
  }

  void clean(JSONObject jSONObject) throws Exception {
    synchronized (mutex) {
      Set<String> refs = refs(jSONObject);
      File[] listFiles = this.root.listFiles();
      if (listFiles != null) {
        for (File file : listFiles) {
          if (file.getName().matches("[0-9a-f]{64}") && !refs.contains(file.getName())) {
            file.delete();
          }
        }
      }
    }
  }

  JSONObject select(JSONObject jSONObject, JSONObject jSONObject2) throws Exception {
    JSONObject jSONObject3 = new JSONObject(jSONObject.toString());
    JSONArray jSONArray = new JSONArray();
    JSONArray optJSONArray = jSONObject3.optJSONArray("chats");
    if (optJSONArray != null) {
      for (int i = 0; i < optJSONArray.length(); i++) {
        JSONObject jSONObject4 = optJSONArray.getJSONObject(i);
        String str = "star";
        if (!jSONObject4.optBoolean("pin") && !jSONObject4.optBoolean("star")) {
          str = "chats";
        }
        if (jSONObject2.optBoolean(str, true)) {
          jSONArray.put(jSONObject4);
        }
      }
    }
    jSONObject3.put("chats", jSONArray);
    if (!jSONObject2.optBoolean("media", true)) {
      jSONObject3.put("docs", new JSONArray());
      for (int i2 = 0; i2 < jSONArray.length(); i2++) {
        JSONArray jSONArray2 = jSONArray.getJSONObject(i2).getJSONArray("msgs");
        for (int i3 = 0; i3 < jSONArray2.length(); i3++) {
          jSONArray2.getJSONObject(i3).remove("files");
        }
      }
    }
    if (jSONObject2.optBoolean("media", true)) {
      HashSet<String> hashSet = new HashSet<>();
      for (int i4 = 0; i4 < jSONArray.length(); i4++) {
        JSONArray jSONArray3 = jSONArray.getJSONObject(i4).getJSONArray("msgs");
        for (int i5 = 0; i5 < jSONArray3.length(); i5++) {
          JSONArray optJSONArray2 = jSONArray3.getJSONObject(i5).optJSONArray("files");
          if (optJSONArray2 != null) {
            for (int i6 = 0; i6 < optJSONArray2.length(); i6++) {
              hashSet.add(optJSONArray2.getString(i6));
            }
          }
        }
      }
      JSONArray optJSONArray3 = jSONObject3.optJSONArray("docs");
      JSONArray jSONArray4 = new JSONArray();
      if (optJSONArray3 != null) {
        for (int i7 = 0; i7 < optJSONArray3.length(); i7++) {
          JSONObject jSONObject5 = optJSONArray3.getJSONObject(i7);
          if (jSONObject5.optBoolean("library") || hashSet.contains(jSONObject5.getString("id"))) {
            jSONArray4.put(jSONObject5);
          }
        }
      }
      jSONObject3.put("docs", jSONArray4);
    }
    if (!jSONObject2.optBoolean("memory", true)) {
      jSONObject3.remove("memory");
    }
    if (!jSONObject2.optBoolean("settings", true)) {
      jSONObject3.remove("prefs");
      jSONObject3.remove("prompts");
    }
    if (!jSONObject2.optBoolean("instructions", true)) {
      jSONObject3.remove("instructions");
    }
    return jSONObject3;
  }

  static void block(DataOutputStream dataOutputStream, SecretKey secretKey, byte[] bArr, String str)
      throws Exception {
    byte[] seal = seal(secretKey, bArr, str);
    dataOutputStream.writeInt(seal.length);
    dataOutputStream.write(seal);
  }

  static byte[] unblock(DataInputStream dataInputStream, SecretKey secretKey, String str)
      throws Exception {
    int readInt = dataInputStream.readInt();
    if (readInt < 28 || readInt > 67108864) {
      throw new IOException("Invalid backup record");
    }
    byte[] bArr = new byte[readInt];
    dataInputStream.readFully(bArr);
    return open(secretKey, bArr, str);
  }

  void writeBackup(Uri uri, String str, JSONObject jSONObject) throws Exception {
    if (str.length() < 8) {
      throw new IOException("Choose a password with at least 8 characters");
    }
    byte[] rand = rand(16);
    SecretKey derive = derive(str, rand);
    JSONObject select = select(state(), jSONObject);
    DataOutputStream dataOutputStream =
        new DataOutputStream(
            new BufferedOutputStream(this.c.getContentResolver().openOutputStream(uri, "wt")));
    try {
      dataOutputStream.writeInt(FORMAT);
      dataOutputStream.write(rand);
      block(dataOutputStream, derive, bytes(select.toString()), "manifest");
      for (String str2 : refs(select)) {
        block(dataOutputStream, derive, media(str2), str2);
      }
      dataOutputStream.flush();
      dataOutputStream.close();
      this.pref
          .edit()
          .putLong("lastBackup", System.currentTimeMillis())
          .remove("backupError")
          .apply();
    } catch (Throwable th) {
      try {
        dataOutputStream.close();
      } catch (Throwable th2) {
        th.addSuppressed(th2);
      }
      throw th;
    }
  }

  JSONObject restore(Uri uri, String str) throws Exception {
    try {
      DataInputStream dataInputStream =
          new DataInputStream(
              new BufferedInputStream(this.c.getContentResolver().openInputStream(uri)));
      try {
        if (dataInputStream.readInt() != FORMAT) {
          throw new IOException("Choose a version 1 NEXORA backup");
        }
        byte[] bArr = new byte[16];
        dataInputStream.readFully(bArr);
        SecretKey derive = derive(str, bArr);
        JSONObject jSONObject = new JSONObject(utf(unblock(dataInputStream, derive, "manifest")));
        if (jSONObject.optInt("version") != 1 || jSONObject.optJSONArray("chats") == null) {
          throw new IOException("Incompatible backup");
        }
        for (String str2 : refs(jSONObject)) {
          byte[] unblock = unblock(dataInputStream, derive, str2);
          if (!str2.equals(id(unblock))) {
            throw new IOException("Attachment integrity check failed");
          }
          put(str2, unblock);
        }
        if (dataInputStream.read() != -1) {
          throw new IOException("Unexpected backup data");
        }
        dataInputStream.close();
        return jSONObject;
      } catch (Throwable th) {
        try {
          dataInputStream.close();
        } catch (Throwable th2) {
          th.addSuppressed(th2);
        }
        throw th;
      }
    } catch (EOFException | GeneralSecurityException unused) {
      throw new IOException("Wrong password or damaged backup");
    }
  }

  void schedule(Uri uri, JSONObject jSONObject) throws Exception {
    JobScheduler jobScheduler = (JobScheduler) this.c.getSystemService(JobScheduler.class);
    jobScheduler.cancel(190);
    if (uri == null) {
      file("schedule").delete();
      this.pref.edit().remove("weekly").apply();
      return;
    }
    this.c.getContentResolver().takePersistableUriPermission(uri, 3);
    int i = jSONObject.getInt("days");
    jSONObject.put("folder", uri.toString());
    put("schedule", bytes(jSONObject.toString()));
    if (jobScheduler.schedule(
            new JobInfo.Builder(190, new ComponentName(this.c, (Class<?>) BackupJob.class))
                .setPeriodic(i * 86400000L)
                .setPersisted(true)
                .setRequiresStorageNotLow(true)
                .build())
        == 1) {
      this.pref.edit().putInt("weekly", i).apply();
      return;
    }
    throw new IOException("Android could not schedule the backup");
  }

  void runScheduled() throws Exception {
    JSONObject jSONObject = new JSONObject(utf(get("schedule")));
    Uri parse = Uri.parse(jSONObject.getString("folder"));
    Uri createDocument =
        DocumentsContract.createDocument(
            this.c.getContentResolver(),
            DocumentsContract.buildDocumentUriUsingTree(
                parse, DocumentsContract.getTreeDocumentId(parse)),
            "application/octet-stream",
            "SK-NEXORA-"
                + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date())
                + ".nexora");
    if (createDocument == null) {
      throw new IOException("Backup folder is not writable");
    }
    writeBackup(
        createDocument, jSONObject.getString("password"), jSONObject.getJSONObject("include"));
  }
}
