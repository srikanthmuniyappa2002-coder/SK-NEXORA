package com.sk.nexora;

import android.app.ActivityManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

final class Engine {
  static volatile boolean downloading;
  static boolean nativeOK;
  static volatile boolean paused;
  final Main app;
  final boolean bundled;
  final File dir;
  final JSONArray models;
  ByteArrayOutputStream out;
  int request;
  long stamp;
  static final ExecutorService ai = Executors.newSingleThreadExecutor();
  static final ExecutorService downloads = Executors.newSingleThreadExecutor();
  static volatile String progress = "";
  static volatile long loaded = 0;
  static volatile long total = 0;

  static native void cancel();

  native int infer(byte[] bArr, byte[] bArr2, byte[] bArr3, byte[] bArr4, int i, float f, int i2);

  static {
    try {
      System.loadLibrary("nexora");
      nativeOK = true;
    } catch (UnsatisfiedLinkError unused) {
      nativeOK = false;
    }
  }

  Engine(Main main) throws Exception {
    this.app = main;
    File file = new File(main.getFilesDir(), "models");
    this.dir = file;
    file.mkdirs();
    this.bundled = Arrays.asList(main.getAssets().list("")).contains("lite.gguf");
    this.models =
        new JSONArray(Vault.utf(Vault.read(main.getAssets().open("models.json"), 100000)));
  }

  void piece(byte[] bArr) {
    this.out.write(bArr, 0, bArr.length);
    long elapsedRealtime = SystemClock.elapsedRealtime();
    if (elapsedRealtime - this.stamp > 95) {
      String utf = Vault.utf(this.out.toByteArray());
      if (utf.endsWith("�")) {
        return;
      }
      this.app.event("token", this.request, utf);
      this.stamp = elapsedRealtime;
    }
  }

  File path(int i, boolean z) throws Exception {
    File file = this.dir;
    StringBuilder sb = new StringBuilder();
    sb.append(this.models.getJSONObject(i).getString("name"));
    sb.append(z ? ".part" : "");
    return new File(file, sb.toString());
  }

  boolean ready(int i) throws Exception {
    return path(i, false).length() == this.models.getJSONObject(i).getLong("size");
  }

  JSONObject status() throws Exception {
    ActivityManager.MemoryInfo memoryInfo = new ActivityManager.MemoryInfo();
    ((ActivityManager) this.app.getSystemService(ActivityManager.class)).getMemoryInfo(memoryInfo);
    JSONArray jSONArray = new JSONArray();
    int i = 0;
    while (i < this.models.length()) {
      jSONArray.put((ready(i) || (i == 0 && this.bundled)) ? -1L : path(i, true).length());
      i++;
    }
    return new JSONObject()
        .put("bundled", this.bundled)
        .put("unpacked", ready(0))
        .put("items", this.models)
        .put("sizes", jSONArray)
        .put("disk", this.dir.getUsableSpace())
        .put("ram", memoryInfo.availMem)
        .put("total", memoryInfo.totalMem)
        .put(
            "battery",
            ((BatteryManager) this.app.getSystemService(BatteryManager.class)).getIntProperty(4))
        .put(
            "heat",
            Build.VERSION.SDK_INT >= 29
                ? ((PowerManager) this.app.getSystemService(PowerManager.class))
                    .getCurrentThermalStatus()
                : 0)
        .put("busy", downloading)
        .put("progress", progress)
        .put("loaded", loaded)
        .put("size", total)
        .put("native", nativeOK);
  }

  static HttpURLConnection connect(String str, long j) throws Exception {
    for (int i = 0; i < 9; i++) {
      URL url = new URL(str);
      if (!"https".equals(url.getProtocol())) {
        throw new IOException("HTTPS is required");
      }
      HttpURLConnection httpURLConnection = (HttpURLConnection) url.openConnection();
      httpURLConnection.setInstanceFollowRedirects(false);
      httpURLConnection.setConnectTimeout(20000);
      httpURLConnection.setReadTimeout(35000);
      httpURLConnection.setRequestProperty(
          "User-Agent", "SK-NEXORA/1.1 (Android; personal assistant)");
      httpURLConnection.setRequestProperty("Accept-Encoding", "identity");
      if (j > 0) {
        httpURLConnection.setRequestProperty("Range", "bytes=" + j + "-");
      }
      int responseCode = httpURLConnection.getResponseCode();
      if (responseCode == 200 || responseCode == 206) {
        return httpURLConnection;
      }
      String headerField = httpURLConnection.getHeaderField("Location");
      httpURLConnection.disconnect();
      if (responseCode >= 300 && responseCode < 400 && headerField != null) {
        str = new URL(url, headerField).toString();
      } else {
        throw new IOException(
            "Provider returned HTTP " + responseCode + ". Try later or import the verified file.");
      }
    }
    throw new IOException("Too many redirects");
  }

  // Resume a partial HTTPS transfer, validate the exact file, then promote it atomically.
  void install(int i, Uri uri) throws Exception {
    if (ready(i) || (i == 0 && bundled)) return;
    File part = path(i, true), target = path(i, false);
    JSONObject model = models.getJSONObject(i);
    total = model.getLong("size");
    loaded = uri == null ? part.length() : 0;
    progress = model.getString("id");
    if (loaded > total) {
      part.delete();
      loaded = 0;
    }
    if (dir.getUsableSpace() < (total - loaded) + 100000000L)
      throw new IOException("Free up storage before installing this model.");
    if (loaded < total) {
      HttpURLConnection network = uri == null ? connect(model.getString("url"), loaded) : null;
      try {
        if (network != null && network.getResponseCode() == 200) loaded = 0;
        try (InputStream in =
                network == null
                    ? app.getContentResolver().openInputStream(uri)
                    : network.getInputStream();
            FileOutputStream stream = new FileOutputStream(part, loaded > 0)) {
          byte[] buf = new byte[131072];
          int count;
          while ((count = in.read(buf)) != -1) {
            if (paused) throw new IOException("Paused. Tap resume when ready.");
            if (loaded + count > total) throw new IOException("Choose " + target.getName());
            stream.write(buf, 0, count);
            loaded += count;
          }
        }
      } catch (Exception e) {
        if (uri != null) part.delete();
        throw e;
      } finally {
        if (network != null) network.disconnect();
      }
    }
    if (part.length() != total) {
      if (uri != null) part.delete();
      throw new IOException("Incomplete file. Resume the download or reimport.");
    }
    progress = "Verifying " + model.getString("id");
    MessageDigest hash = MessageDigest.getInstance("SHA-256");
    try (FileInputStream in = new FileInputStream(part)) {
      byte[] buf = new byte[131072];
      int count;
      while ((count = in.read(buf)) != -1) {
        if (paused) throw new IOException("Verification paused. Resume to finish.");
        hash.update(buf, 0, count);
      }
    }
    if (!Vault.hex(hash.digest()).equals(model.getString("hash"))) {
      part.delete();
      throw new IOException("File check failed. Choose the exact catalog version.");
    }
    if (!part.renameTo(target)) throw new IOException("Could not save the model");
  }

  void download(final int i, final int i2, final Uri uri) {
    if (downloading) {
      this.app.fail(i, "Another download is running");
      return;
    }
    downloading = true;
    paused = false;
    loaded = 0L;
    total = 1L;
    progress = "Connecting";
    downloads.execute(
        new Runnable() {
          @Override
          public final void run() {
            Engine.this.installAsync(i2, uri, i);
          }
        });
  }

  void installAsync(int i, Uri uri, int i2) {
    String message;
    try {
      try {
        install(i, uri);
        message = null;
        if (i == 3 && uri == null) {
          install(4, null);
        }
      } catch (Exception e) {
        message = e.getMessage() == null ? "Transfer interrupted. Tap resume." : e.getMessage();
      }
      Main main = this.app;
      if (message == null) {
        main.reply(i2, true);
      } else {
        main.fail(i2, message);
      }
    } finally {
      progress = "";
      downloading = false;
    }
  }

  void remove(int i) throws Exception {
    if (downloading) {
      throw new IOException("Pause the current transfer first");
    }
    int i2 = i;
    while (true) {
      if (i2 > (i == 3 ? 4 : i)) {
        return;
      }
      path(i2, false).delete();
      path(i2, true).delete();
      i2++;
    }
  }

  void unpack() throws Exception {
    File part = path(0, true);
    if (dir.getUsableSpace() < models.getJSONObject(0).getLong("size") + 75000000L)
      throw new IOException("Free 475 MB for the included Lite model.");
    MessageDigest hash = MessageDigest.getInstance("SHA-256");
    try (InputStream in = app.getAssets().open("lite.gguf");
        FileOutputStream stream = new FileOutputStream(part)) {
      byte[] buf = new byte[262144];
      int count;
      while ((count = in.read(buf)) != -1) {
        hash.update(buf, 0, count);
        stream.write(buf, 0, count);
      }
    }
    if (!Vault.hex(hash.digest()).equals(models.getJSONObject(0).getString("hash"))
        || !part.renameTo(path(0, false))) {
      part.delete();
      throw new IOException("Could not prepare the included model.");
    }
  }

  void generate(final int i, final JSONObject jSONObject) {
    ai.execute(
        new Runnable() {
          @Override
          public final void run() {
            Engine.this.generateAsync(jSONObject, i);
          }
        });
  }

  void generateAsync(JSONObject jSONObject, int i) {
    try {
      int i2 = jSONObject.getInt("i");
      if (!nativeOK) {
        throw new IOException("AI engine unavailable on this device");
      }
      if (i2 == 0 && this.bundled && !ready(0)) {
        unpack();
      }
      if (i2 >= 0 && i2 <= 3 && ready(i2)) {
        if (i2 != 3 || ready(4)) {
          byte[] decode = i2 == 3 ? Base64.decode(jSONObject.getString("jpeg"), 0) : null;
          this.request = i;
          this.stamp = 0L;
          this.out = new ByteArrayOutputStream();
          int infer =
              infer(
                  Vault.bytes(path(i2, false).getPath()),
                  i2 == 3 ? Vault.bytes(path(4, false).getPath()) : null,
                  Vault.bytes(jSONObject.getString("prompt")),
                  decode,
                  Math.min(1800, jSONObject.optInt("max", 700)),
                  (float) jSONObject.optDouble("temp", 0.5d),
                  jSONObject.optBoolean("eco") ? 2 : 4);
          String utf = Vault.utf(this.out.toByteArray());
          this.out = null;
          if (infer > 0 && infer < 6) {
            throw new IOException(
                new String[] {
                      "",
                      "Unable to load weights. Try Lite or free more RAM.",
                      "Not enough working memory. Try Lite.",
                      "Could not read the image. Try a smaller picture.",
                      "Context full. Try a shorter question or fewer attachments.",
                      "Generation failed. Close unused apps and try again."
                    }
                    [infer]);
          }
          this.app.reply(i, new JSONObject().put("text", utf).put("reason", infer));
          return;
        }
      }
      throw new IOException("Install the selected model first");
    } catch (Throwable th) {
      this.app.fail(i, th.getMessage());
    }
  }
}
