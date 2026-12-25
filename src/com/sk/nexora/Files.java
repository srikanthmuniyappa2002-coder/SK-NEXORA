package com.sk.nexora;

import android.content.ContentResolver;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.Base64;
import android.util.Xml;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.util.Arrays;
import java.util.Iterator;
import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

final class Files {
  Files() {}

  static JSONObject incoming(Main main, Uri uri) throws Exception {
    if (uri == null || !"content".equals(uri.getScheme())) {
      throw new IOException("Choose a file from Android Files");
    }
    ContentResolver contentResolver = main.getContentResolver();
    String str = "Attachment";
    try (Cursor names =
        contentResolver.query(uri, new String[] {"_display_name"}, null, null, null)) {
      if (names != null && names.moveToFirst() && !names.isNull(0)) str = names.getString(0);
    } catch (Exception ignored) {
    }
    return new JSONObject()
        .put("name", str)
        .put("type", contentResolver.getType(uri))
        .put(
            "data",
            Base64.encodeToString(Vault.read(contentResolver.openInputStream(uri), 12582912), 2));
  }

  static void export(Main main, Uri uri, JSONObject jSONObject) throws Exception {
    OutputStream openOutputStream = main.getContentResolver().openOutputStream(uri, "wt");
    try {
      if (jSONObject.optString("mime").equals("application/pdf")) {
        pdf(openOutputStream, jSONObject.getString("text"));
      } else {
        openOutputStream.write(Base64.decode(jSONObject.getString("data"), 0));
      }
      if (openOutputStream != null) {
        openOutputStream.close();
      }
    } catch (Throwable th) {
      if (openOutputStream != null) {
        try {
          openOutputStream.close();
        } catch (Throwable th2) {
          th.addSuppressed(th2);
        }
      }
      throw th;
    }
  }

  static void pdf(OutputStream outputStream, String str) throws Exception {
    PdfDocument pdfDocument = new PdfDocument();
    TextPaint textPaint = new TextPaint(1);
    textPaint.setTextSize(12.0f);
    textPaint.setColor(-14671055);
    int i = 0;
    StaticLayout build =
        StaticLayout.Builder.obtain(str, 0, str.length(), textPaint, 505)
            .setLineSpacing(2.0f, 1.16f)
            .build();
    Paint paint = new Paint(1);
    paint.setTextSize(12.0f);
    paint.setTypeface(Typeface.DEFAULT_BOLD);
    paint.setColor(-11453287);
    Paint paint2 = new Paint(1);
    paint2.setTextSize(10.0f);
    paint2.setColor(-9870472);
    int i2 = 0;
    try {
      while (i < build.getLineCount()) {
        PdfDocument.Page page =
            pdfDocument.startPage(new PdfDocument.PageInfo.Builder(595, 842, ++i2).create());
        try {
          Canvas canvas = page.getCanvas();
          canvas.drawText("SK NEXORA", 45, 42, paint);
          canvas.drawText(Integer.toString(i2), 530, 804, paint2);
          canvas.drawLine(45, 54, 550, 54, paint2);
          int top = build.getLineTop(i++);
          while (i < build.getLineCount() && build.getLineBottom(i) - top <= 708) i++;
          canvas.save();
          canvas.clipRect(45, 70, 550, 70 + build.getLineTop(i) - top);
          canvas.translate(45, 70 - top);
          build.draw(canvas);
          canvas.restore();
        } finally {
          pdfDocument.finishPage(page);
        }
      }
      pdfDocument.writeTo(outputStream);
    } finally {
      pdfDocument.close();
    }
  }

  public static JSONArray news(String str, boolean z) throws Exception {
    String sb;
    String encode = URLEncoder.encode(str, "UTF-8");
    if (z) {
      sb =
          "https://en.wikipedia.org/w/api.php?action=query&format=json&generator=search&gsrsearch="
              + encode
              + "&gsrlimit=5&prop=extracts%7Cinfo&inprop=url&exintro=1&exsentences=3&explaintext=1";
    } else {
      StringBuilder sb2 = new StringBuilder();
      sb2.append(
          str.isEmpty()
              ? "https://news.google.com/rss?"
              : "https://news.google.com/rss/search?q=" + encode + "&");
      sb2.append("hl=en-IN&gl=IN&ceid=IN:en");
      sb = sb2.toString();
    }
    HttpURLConnection connect = Engine.connect(sb, 0L);
    try {
      byte[] read = Vault.read(connect.getInputStream(), 4194304);
      JSONArray jSONArray = new JSONArray();
      if (z) {
        JSONObject jSONObject =
            new JSONObject(Vault.utf(read)).getJSONObject("query").getJSONObject("pages");
        Iterator<String> keys = jSONObject.keys();
        while (keys.hasNext()) {
          JSONObject jSONObject2 = jSONObject.getJSONObject(keys.next());
          jSONArray.put(
              new JSONObject()
                  .put("title", jSONObject2.getString("title"))
                  .put("url", jSONObject2.getString("fullurl"))
                  .put("snippet", jSONObject2.optString("extract"))
                  .put("date", "Wikipedia"));
        }
      } else {
        XmlPullParser newPullParser = Xml.newPullParser();
        newPullParser.setFeature("http://xmlpull.org/v1/doc/features.html#process-docdecl", false);
        newPullParser.setInput(new ByteArrayInputStream(read), "UTF-8");
        JSONObject jSONObject3 = null;
        for (int next = newPullParser.next();
            next != 1 && jSONArray.length() < 8;
            next = newPullParser.next()) {
          String name = newPullParser.getName();
          if (next == 2) {
            if ("item".equals(name)) {
              jSONObject3 = new JSONObject();
            } else if (jSONObject3 != null
                && Arrays.asList("title", "link", "pubDate", "source").contains(name)) {
              if (name.equals("link")) {
                name = "url";
              } else if (name.equals("pubDate")) {
                name = "date";
              }
              jSONObject3.put(name, newPullParser.nextText());
            }
          } else if (next == 3 && "item".equals(name) && jSONObject3 != null) {
            if (jSONObject3.optString("url").startsWith("https://")) {
              jSONArray.put(jSONObject3);
            }
            jSONObject3 = null;
          }
        }
      }
      if (jSONArray.length() != 0) {
        return jSONArray;
      }
      throw new IOException("No matches. Try shorter search terms.");
    } finally {
      connect.disconnect();
    }
  }
}
