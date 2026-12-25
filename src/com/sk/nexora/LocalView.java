package com.sk.nexora;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;

final class LocalView extends LinearLayout {
  final Main app;
  boolean busy;
  JSONObject chat;
  final EditText field;
  final LinearLayout log;
  TextView reply;
  int req;
  final ScrollView scroll;
  final TextView send;

  int dp(int i) {
    return Math.round(i * getResources().getDisplayMetrics().density);
  }

  TextView text(String str, int i, boolean z) {
    TextView textView = new TextView(this.app);
    textView.setText(str);
    textView.setTextColor(-1053958);
    textView.setTextSize(i);
    textView.setGravity(17);
    if (z) {
      textView.setTypeface(Typeface.DEFAULT_BOLD);
    }
    textView.setPadding(dp(10), dp(11), dp(10), dp(11));
    textView.setLineSpacing(dp(3), 1.12f);
    return textView;
  }

  void bottom() {
    this.scroll.post(
        new Runnable() {
          @Override
          public final void run() {
            LocalView.this.scrollDown();
          }
        });
  }

  void scrollDown() {
    this.scroll.fullScroll(130);
  }

  LocalView(final Main main) {
    super(main);
    this.req = -1;
    this.app = main;
    setOrientation(1);
    setPadding(dp(12), dp(12), dp(12), dp(16));
    setWillNotDraw(false);
    LinearLayout linearLayout = new LinearLayout(main);
    linearLayout.setGravity(17);
    TextView text = text("Chats", 15, false);
    TextView text2 = text("New", 15, false);
    linearLayout.addView(text);
    linearLayout.addView(text("SK NEXORA", 17, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
    linearLayout.addView(text2);
    addView(linearLayout);
    text2.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public final void onClick(View view) {
            LocalView.this.onNew(view);
          }
        });
    text.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public final void onClick(View view) {
            LocalView.this.onBrowse(view);
          }
        });
    ScrollView scrollView = new ScrollView(main);
    this.scroll = scrollView;
    scrollView.setFillViewport(true);
    LinearLayout linearLayout2 = new LinearLayout(main);
    this.log = linearLayout2;
    linearLayout2.setOrientation(1);
    scrollView.addView(linearLayout2);
    addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
    TextView text3 = text("Basic offline chat  ·  Retry full interface", 13, false);
    text3.setTextColor(-3427841);
    text3.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public final void onClick(View view) {
            LocalView.this.onRetry(main, view);
          }
        });
    addView(text3);
    LinearLayout linearLayout3 = new LinearLayout(main);
    linearLayout3.setGravity(16);
    GradientDrawable gradientDrawable = new GradientDrawable();
    gradientDrawable.setColor(-15199714);
    gradientDrawable.setCornerRadius(dp(25));
    gradientDrawable.setStroke(dp(1), -11389325);
    linearLayout3.setBackground(gradientDrawable);
    EditText editText = new EditText(main);
    this.field = editText;
    editText.setBackgroundColor(0);
    editText.setHint("Ask anything…");
    editText.setTextSize(16.0f);
    editText.setMaxLines(5);
    editText.setPadding(dp(16), dp(13), dp(10), dp(13));
    editText.setInputType(147457);
    linearLayout3.addView(editText, new LinearLayout.LayoutParams(0, -2, 1.0f));
    TextView text4 = text("Send", 15, true);
    this.send = text4;
    text4.setTextColor(-2769153);
    text4.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public final void onClick(View view) {
            LocalView.this.onSend(view);
          }
        });
    linearLayout3.addView(text4);
    addView(linearLayout3);
    reset();
  }

  void onNew(View view) {
    if (this.busy) {
      return;
    }
    reset();
  }

  void onBrowse(View view) {
    if (this.busy) {
      return;
    }
    history();
  }

  void onRetry(Main main, View view) {
    if (this.busy) {
      return;
    }
    main.recreate();
  }

  void onSend(View view) {
    submit();
  }

  @Override
  protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    int width = getWidth();
    int height = getHeight();
    if (width == 0 || height == 0) {
      return;
    }
    Paint paint = new Paint();
    int[] iArr = {-1870781746, -1790756662, -2135025571};
    int i = 0;
    while (i < 3) {
      float f = width;
      float f2 = i == 0 ? 0.2f : i == 1 ? 0.8f : 0.5f;
      float f3 = height;
      int i2 = iArr[i];
      paint.setShader(
          new RadialGradient(
              f * f2,
              f3 * ((i * 0.11f) + 0.34f),
              f * 0.66f,
              i2,
              i2 & 16777215,
              Shader.TileMode.CLAMP));
      canvas.drawRect(0.0f, 0.0f, f, f3, paint);
      i++;
    }
  }

  void reset() {
    this.chat = null;
    this.field.setText("");
    this.log.removeAllViews();
    this.log.setGravity(17);
    ImageView imageView = new ImageView(this.app);
    imageView.setImageResource(R.drawable.nexora);
    this.log.addView(imageView, new LinearLayout.LayoutParams(dp(146), dp(146)));
    int i = Calendar.getInstance().get(11);
    LinearLayout linearLayout = this.log;
    StringBuilder sb = new StringBuilder("Good ");
    sb.append((i < 5 || i >= 22) ? "Night" : i < 12 ? "Morning" : i < 17 ? "Afternoon" : "Evening");
    sb.append(", Srikanth.");
    linearLayout.addView(text(sb.toString(), 23, false));
    this.log.addView(
        text(
            "Basic offline chat is active.\n"
                + "For all tools, update Android System WebView and retry.",
            13,
            false));
  }

  void line(String str, String str2) {
    boolean equals = str.equals("me");
    if (!equals) {
      TextView text = text("SK NEXORA", 13, true);
      text.setGravity(8388611);
      text.setTextColor(-2175489);
      this.log.addView(text);
    }
    TextView text2 = text(str2, 16, false);
    this.reply = text2;
    text2.setTextIsSelectable(true);
    this.reply.setGravity(equals ? 8388613 : 8388611);
    this.log.addView(this.reply);
    bottom();
  }

  void showError(String str) {
    Main main = this.app;
    if (str == null) {
      str = "Could not open the chat";
    }
    Toast.makeText(main, str, 1).show();
  }

  void history() {
    Main.db.execute(
        new Runnable() {
          @Override
          public final void run() {
            LocalView.this.loadConversations();
          }
        });
  }

  void loadConversations() {
    try {
      JSONArray optJSONArray = this.app.v.state().optJSONArray("chats");
      final ArrayList<String> arrayList = new ArrayList<>();
      final ArrayList<JSONObject> arrayList2 = new ArrayList<>();
      if (optJSONArray != null) {
        for (int i = 0; i < optJSONArray.length(); i++) {
          JSONObject jSONObject = optJSONArray.getJSONObject(i);
          if (!jSONObject.optBoolean("private")) {
            arrayList2.add(jSONObject);
            arrayList.add(jSONObject.optString("title"));
          }
        }
      }
      this.app.h.post(
          new Runnable() {
            @Override
            public final void run() {
              LocalView.this.listConversations(arrayList2, arrayList);
            }
          });
    } catch (Exception e) {
      this.app.h.post(
          new Runnable() {
            @Override
            public final void run() {
              LocalView.this.showFailure(e);
            }
          });
    }
  }

  void listConversations(final List<JSONObject> list, List<String> list2) {
    if (this.app.active && this.app.unlocked) {
      if (list.isEmpty()) {
        showError("No saved chats yet");
      } else {
        new AlertDialog.Builder(this.app)
            .setTitle("Saved chats")
            .setItems(
                (CharSequence[]) list2.toArray(new String[0]),
                new DialogInterface.OnClickListener() {
                  @Override
                  public final void onClick(DialogInterface dialogInterface, int i) {
                    LocalView.this.showConversation(list, dialogInterface, i);
                  }
                })
            .show();
      }
    }
  }

  void showConversation(List list, DialogInterface dialogInterface, int i) {
    try {
      this.chat = (JSONObject) list.get(i);
      this.log.removeAllViews();
      this.log.setGravity(48);
      JSONArray jSONArray = this.chat.getJSONArray("msgs");
      for (int i2 = 0; i2 < jSONArray.length(); i2++) {
        JSONObject jSONObject = jSONArray.getJSONObject(i2);
        line(jSONObject.getString("who"), jSONObject.getString("text"));
      }
    } catch (Exception e) {
      showError(e.getMessage());
    }
  }

  void showFailure(Exception exc) {
    showError(exc.getMessage());
  }

  void submit() {
    int i;
    if (!this.app.unlocked) {
      return;
    }
    if (this.busy) {
      if (Engine.nativeOK) {
        Engine.cancel();
        return;
      }
      return;
    }
    String trim = this.field.getText().toString().trim();
    if (trim.isEmpty()) {
      return;
    }
    try {
      i =
          app.engine.bundled || app.engine.ready(0)
              ? 0
              : (app.engine.ready(1) ? 1 : app.engine.ready(2) ? 2 : -1);
      if (i < 0) {
        showError("Open the full interface and install a model");
        return;
      }
      if (this.chat == null) {
        this.chat =
            new JSONObject()
                .put("id", UUID.randomUUID().toString())
                .put("title", trim.substring(0, Math.min(60, trim.length())))
                .put("msgs", new JSONArray());
        this.log.removeAllViews();
        this.log.setGravity(48);
      }
      JSONArray jSONArray = this.chat.getJSONArray("msgs");
      jSONArray.put(
          new JSONObject()
              .put("text", trim)
              .put("who", "me")
              .put("at", System.currentTimeMillis()));
      StringBuilder sb =
          new StringBuilder(
              "<|im_start|>system\n"
                  + "You are SK NEXORA. Answer the user clearly and directly.<|im_end|>\n");
      for (int max = Math.max(0, jSONArray.length() - 6); max < jSONArray.length(); max++) {
        JSONObject jSONObject = jSONArray.getJSONObject(max);
        sb.append("<|im_start|>");
        sb.append(jSONObject.optString("who").equals("me") ? "user" : "assistant");
        sb.append("\n");
        sb.append(jSONObject.getString("text").replace("<|", "‹|"));
        sb.append("<|im_end|>\n");
      }
      sb.append("<|im_start|>assistant\n");
      if (i < 2) {
        sb.append("<think>\n\n</think>\n\n");
      }
      this.field.setText("");
      line("me", trim);
      line("ai", "Preparing the local model…");
      this.send.setText("Stop");
      this.busy = true;
      Engine engine = this.app.engine;
      int i2 = this.req - 1;
      this.req = i2;
      engine.generate(
          i2, new JSONObject().put("i", i).put("prompt", sb.toString()).put("max", 700));
    } catch (Exception e) {
      showError(e.getMessage());
    }
  }

  void event(String str, int i, Object obj) {
    if (i == this.req && this.busy) {
      if (str.equals("token")) {
        this.reply.setText(String.valueOf(obj));
        bottom();
        return;
      }
      this.busy = false;
      this.send.setText("Send");
      String optString =
          obj instanceof JSONObject ? ((JSONObject) obj).optString("text") : String.valueOf(obj);
      if (optString.isEmpty()) {
        optString = "Stopped.";
      }
      this.reply.setText(optString);
      bottom();
      try {
        this.chat
            .getJSONArray("msgs")
            .put(
                new JSONObject()
                    .put("who", "ai")
                    .put("text", optString)
                    .put("source", "Local chat")
                    .put("at", System.currentTimeMillis()));
        final JSONObject put =
            new JSONObject(this.chat.toString()).put("updated", System.currentTimeMillis());
        Main.db.execute(
            new Runnable() {
              @Override
              public final void run() {
                LocalView.this.writeConversation(put);
              }
            });
      } catch (Exception e) {
        showError(e.getMessage());
      }
    }
  }

  void writeConversation(JSONObject jSONObject) {
    try {
      JSONObject put = this.app.v.state().put("version", 1);
      JSONArray optJSONArray = put.optJSONArray("chats");
      JSONArray put2 = new JSONArray().put(jSONObject);
      if (optJSONArray != null) {
        for (int i = 0; i < optJSONArray.length(); i++) {
          if (!jSONObject.getString("id").equals(optJSONArray.getJSONObject(i).getString("id"))) {
            put2.put(optJSONArray.get(i));
          }
        }
      }
      this.app.v.put("state", Vault.bytes(put.put("chats", put2).toString()));
    } catch (Exception unused) {
      this.app.h.post(
          new Runnable() {
            @Override
            public final void run() {
              LocalView.this.writeError();
            }
          });
    }
  }

  void writeError() {
    showError("Unable to save this chat");
  }
}
