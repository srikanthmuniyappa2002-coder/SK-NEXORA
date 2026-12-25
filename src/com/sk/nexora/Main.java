package com.sk.nexora;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Insets;
import android.graphics.drawable.ColorDrawable;
import android.hardware.biometrics.BiometricPrompt;
import android.net.Uri;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.util.Base64;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

public class Main extends Activity {
  static final String HOME = "https://nexora.invalid/";
  static final ExecutorService db = Executors.newSingleThreadExecutor();
  static final ExecutorService io = Executors.newFixedThreadPool(2);
  boolean active;
  boolean asking;
  FrameLayout base;
  LocalView basic;
  CancellationSignal biometric;
  Engine engine;
  final Handler h = new Handler(Looper.getMainLooper());
  Intent incoming;
  long left;
  JSONObject pending;
  int picker;
  AlertDialog pinDialog;
  String purpose;
  boolean ready;
  SpeechRecognizer rec;
  JSONObject rem;
  int remId;
  volatile boolean started;
  TextToSpeech tts;
  boolean ttsReady;
  volatile boolean unlocked;
  Vault v;
  View veil;
  int voiceId;
  WebView web;

  interface Op {
    Object get() throws Exception;
  }

  static void backToPin(DialogInterface dialogInterface, int i) {}

  @Override
  public void onCreate(Bundle bundle) {
    super.onCreate(bundle);
    this.v = new Vault(this);
    this.incoming = getIntent();
    try {
      this.web = new WebView(this);
    } catch (RuntimeException unused) {
      this.web = null;
    }
    FrameLayout frameLayout = new FrameLayout(this);
    this.base = frameLayout;
    frameLayout.setBackgroundColor(-16777216);
    WebView webView = this.web;
    if (webView != null) {
      this.base.addView(webView);
    }
    setContentView(this.base);
    getWindow().setBackgroundDrawable(new ColorDrawable(-16777216));
    if (Build.VERSION.SDK_INT >= 33) {
      setRecentsScreenshotEnabled(false);
    }
    if (Build.VERSION.SDK_INT >= 30) {
      getWindow().setDecorFitsSystemWindows(false);
      this.base.setOnApplyWindowInsetsListener(
          new View.OnApplyWindowInsetsListener() {
            @Override
            public final WindowInsets onApplyWindowInsets(View view, WindowInsets windowInsets) {
              return Main.applyInsets(view, windowInsets);
            }
          });
    }
    secure();
    WebView webView2 = this.web;
    if (webView2 != null) {
      webView2.setBackgroundColor(-16777216);
      WebSettings settings = this.web.getSettings();
      settings.setJavaScriptEnabled(true);
      settings.setAllowFileAccess(false);
      settings.setAllowContentAccess(false);
      settings.setAllowFileAccessFromFileURLs(false);
      settings.setAllowUniversalAccessFromFileURLs(false);
      settings.setMixedContentMode(1);
      settings.setCacheMode(2);
      settings.setSaveFormData(false);
      settings.setTextZoom(100);
      this.web.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
      this.web.setWebViewClient(
          new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(
                WebView webView3, WebResourceRequest webResourceRequest) {
              return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
              // A legacy WebView may fail to parse modern JS without reporting renderer death.
              if (view != web || !(HOME + "index.html").equals(url)) return;
              view.evaluateJavascript(
                  "typeof window.nx === 'function' && typeof boot === 'function'",
                  value -> {
                    if ("false".equals(value) && web == view && !isDestroyed()) useLocalView(view);
                  });
            }

            @Override
            public boolean onRenderProcessGone(
                WebView webView3, RenderProcessGoneDetail renderProcessGoneDetail) {
              useLocalView(webView3);
              return true;
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(
                WebView webView3, WebResourceRequest webResourceRequest) {
              String uri = webResourceRequest.getUrl().toString();
              if (uri.startsWith(Main.HOME)) {
                try {
                  String substring = uri.substring(HOME.length());
                  if (!substring.contains("..") && substring.matches("[A-Za-z0-9_./-]+")) {
                    WebResourceResponse webResourceResponse =
                        new WebResourceResponse(
                            substring.endsWith(".html")
                                ? "text/html"
                                : substring.endsWith(".css")
                                    ? "text/css"
                                    : substring.endsWith(".webp")
                                        ? "image/webp"
                                        : substring.endsWith(".json")
                                            ? "application/json"
                                            : "application/javascript",
                            "UTF-8",
                            Main.this.getAssets().open(substring));
                    webResourceResponse.setResponseHeaders(
                        Collections.singletonMap("Cache-Control", "no-store"));
                    return webResourceResponse;
                  }
                } catch (Exception unused2) {
                }
              }
              return new WebResourceResponse(
                  "text/plain",
                  "UTF-8",
                  404,
                  "Unavailable",
                  Collections.emptyMap(),
                  new ByteArrayInputStream(new byte[0]));
            }
          });
      this.web.addJavascriptInterface(new Bridge(), "Nexora");
    }
    try {
      this.engine = new Engine(this);
      try {
        this.tts =
            new TextToSpeech(
                this,
                new TextToSpeech.OnInitListener() {
                  @Override
                  public final void onInit(int i) {
                    Main.this.onTtsInit(i);
                  }
                });
      } catch (RuntimeException ignored) {
        this.ttsReady = false;
      }
      this.unlocked = !this.v.locked();
      if (this.unlocked) {
        start();
      } else {
        cover();
      }
    } catch (Exception unused2) {
      Toast.makeText(this, "Cannot load the model catalog", 1).show();
      finish();
    }
  }

  static WindowInsets applyInsets(View view, WindowInsets windowInsets) {
    Insets insets =
        windowInsets.getInsets(
            WindowInsets.Type.systemBars()
                | WindowInsets.Type.ime()
                | WindowInsets.Type.displayCutout());
    view.setPadding(insets.left, insets.top, insets.right, insets.bottom);
    return WindowInsets.CONSUMED;
  }

  void onTtsInit(int i) {
    this.ttsReady = i == 0;
  }

  void secure() {
    if (this.v.pref.getBoolean("screens", true)) {
      getWindow().addFlags(8192);
    } else {
      getWindow().clearFlags(8192);
    }
  }

  void cover() {
    if (this.veil == null) {
      View view = new View(this);
      this.veil = view;
      view.setBackgroundColor(-16777216);
      this.veil.setClickable(true);
      this.base.addView(this.veil, -1, -1);
      WebView webView = this.web;
      if (webView != null) {
        webView.setVisibility(4);
      }
    }
  }

  private void useLocalView(WebView failed) {
    if (failed != web) return;
    ready = false;
    started = false;
    base.removeView(failed);
    web = null;
    failed.destroy();
    if (!isFinishing() && !isDestroyed() && unlocked) start();
  }

  void start() {
    if (!this.started) {
      this.started = true;
      WebView webView = this.web;
      if (webView != null) {
        webView.loadUrl("https://nexora.invalid/index.html");
        return;
      }
      LocalView localView = new LocalView(this);
      this.basic = localView;
      this.base.addView(localView, 0, new FrameLayout.LayoutParams(-1, -1));
      return;
    }
    handle();
  }

  void reveal() {
    View view = this.veil;
    if (view != null) {
      this.base.removeView(view);
      this.veil = null;
    }
    WebView webView = this.web;
    if (webView != null) {
      webView.setVisibility(0);
    }
  }

  void lock() {
    if (this.v.locked()) {
      this.unlocked = false;
      cover();
      TextToSpeech textToSpeech = this.tts;
      if (textToSpeech != null) {
        textToSpeech.stop();
      }
      if (!this.active || this.asking) {
        return;
      }
      unlockPrompt();
    }
  }

  void unlockPrompt() {
    if (this.asking || this.unlocked || !this.active || isFinishing()) {
      return;
    }
    this.asking = true;
    final EditText editText = new EditText(this);
    editText.setHint("Enter your PIN");
    editText.setInputType(18);
    editText.setImportantForAutofill(2);
    AlertDialog.Builder negativeButton =
        new AlertDialog.Builder(this)
            .setTitle("SK NEXORA")
            .setIcon(R.drawable.nexora)
            .setView(editText)
            .setCancelable(false)
            .setPositiveButton("Unlock", (DialogInterface.OnClickListener) null)
            .setNegativeButton(
                "Exit",
                new DialogInterface.OnClickListener() {
                  @Override
                  public final void onClick(DialogInterface dialogInterface, int i) {
                    Main.this.cancelUnlock(dialogInterface, i);
                  }
                });
    if (this.v.pref.getBoolean("bio", false)) {
      negativeButton.setNeutralButton("Biometrics", (DialogInterface.OnClickListener) null);
    }
    AlertDialog create = negativeButton.create();
    this.pinDialog = create;
    create.getWindow().addFlags(8192);
    this.pinDialog.show();
    final Button button = this.pinDialog.getButton(-1);
    button.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public final void onClick(View view) {
            Main.this.onUnlock(editText, button, view);
          }
        });
    if (this.v.pref.getBoolean("bio", false)) {
      this.pinDialog
          .getButton(-3)
          .setOnClickListener(
              new View.OnClickListener() {
                @Override
                public final void onClick(View view) {
                  Main.this.onBiometric(editText, view);
                }
              });
    }
  }

  void cancelUnlock(DialogInterface dialogInterface, int i) {
    finish();
  }

  void onUnlock(final EditText editText, final Button button, View view) {
    final String obj = editText.getText().toString();
    button.setEnabled(false);
    db.execute(
        new Runnable() {
          @Override
          public final void run() {
            Main.this.checkPasscode(obj, button, editText);
          }
        });
  }

  static void showPinError(Button button, EditText editText, Exception exc) {
    button.setEnabled(true);
    editText.setText("");
    editText.setError(exc.getMessage());
  }

  void checkPasscode(String str, final Button button, final EditText editText) {
    try {
      this.v.checkPin(str);
      this.h.post(
          new Runnable() {
            @Override
            public final void run() {
              Main.this.grant();
            }
          });
    } catch (Exception e) {
      this.h.post(
          new Runnable() {
            @Override
            public final void run() {
              Main.showPinError(button, editText, e);
            }
          });
    }
  }

  void onBiometric(EditText editText, View view) {
    try {
      this.biometric = new CancellationSignal();
      new BiometricPrompt.Builder(this)
          .setTitle("SK NEXORA")
          .setNegativeButton(
              "PIN",
              getMainExecutor(),
              new DialogInterface.OnClickListener() {
                @Override
                public final void onClick(DialogInterface dialogInterface, int i) {
                  Main.backToPin(dialogInterface, i);
                }
              })
          .build()
          .authenticate(
              this.biometric,
              getMainExecutor(),
              new BiometricPrompt.AuthenticationCallback() {
                @Override
                public void onAuthenticationSucceeded(
                    BiometricPrompt.AuthenticationResult authenticationResult) {
                  Main.this.grant();
                }

                @Override
                public void onAuthenticationError(int i, CharSequence charSequence) {
                  if (Main.this.active) {
                    Toast.makeText(Main.this, charSequence, 0).show();
                  }
                }
              });
    } catch (Exception unused) {
      editText.setError("Use your PIN on this device");
    }
  }

  void grant() {
    if (!this.active || isFinishing()) {
      return;
    }
    AlertDialog alertDialog = this.pinDialog;
    if (alertDialog != null) {
      alertDialog.dismiss();
    }
    this.asking = false;
    this.unlocked = true;
    this.left = 0L;
    reveal();
    start();
  }

  @Override
  protected void onResume() {
    super.onResume();
    this.active = true;
    if (this.left != 0
        && this.v.locked()
        && SystemClock.elapsedRealtime() - this.left >= this.v.pref.getInt("timeout", 0) * 1000) {
      this.unlocked = false;
    }
    this.left = 0L;
    if (this.unlocked) {
      reveal();
      start();
    } else {
      cover();
      unlockPrompt();
    }
  }

  @Override
  protected void onPause() {
    this.active = false;
    if (this.v.locked()) {
      cover();
      TextToSpeech textToSpeech = this.tts;
      if (textToSpeech != null) {
        textToSpeech.stop();
      }
    }
    super.onPause();
  }

  @Override
  protected void onStop() {
    super.onStop();
    this.left = SystemClock.elapsedRealtime();
    if (this.started) {
      event("background", 0, "");
    }
    if (this.v.locked() && this.v.pref.getInt("timeout", 0) == 0) {
      this.unlocked = false;
    }
  }

  @Override
  protected void onDestroy() {
    TextToSpeech textToSpeech = this.tts;
    if (textToSpeech != null) {
      textToSpeech.shutdown();
    }
    SpeechRecognizer speechRecognizer = this.rec;
    if (speechRecognizer != null) {
      speechRecognizer.destroy();
    }
    CancellationSignal cancellationSignal = this.biometric;
    if (cancellationSignal != null) {
      cancellationSignal.cancel();
    }
    WebView webView = this.web;
    if (webView != null) {
      webView.removeJavascriptInterface("Nexora");
      this.web.destroy();
    }
    super.onDestroy();
  }

  @Override
  public void onBackPressed() {
    if (this.unlocked && this.ready) {
      event("back", 0, "");
    } else {
      super.onBackPressed();
    }
  }

  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    this.incoming = intent;
    if (this.active && this.unlocked) {
      handle();
    }
  }

  void handle() {
    Intent intent;
    if (this.ready && this.active && this.unlocked && (intent = this.incoming) != null) {
      this.incoming = null;
      try {
        String action = intent.getAction();
        if (action == null) {
          return;
        }
        if (action.startsWith("nexora.") && Widget.isShortcut(this, intent)) {
          event("quick", 0, action.substring(7));
        }
        if (action.equals("android.intent.action.PROCESS_TEXT")
            || action.equals("android.intent.action.SEND")) {
          CharSequence charSequenceExtra =
              intent.getCharSequenceExtra(
                  action.equals("android.intent.action.SEND")
                      ? "android.intent.extra.TEXT"
                      : "android.intent.extra.PROCESS_TEXT");
          if (charSequenceExtra != null) {
            event(
                "shared",
                0,
                charSequenceExtra
                    .subSequence(0, Math.min(50000, charSequenceExtra.length()))
                    .toString());
          }
          final Uri uri = (Uri) intent.getParcelableExtra("android.intent.extra.STREAM");
          if (uri != null
              && "content".equals(uri.getScheme())
              && checkUriPermission(uri, Binder.getCallingPid(), Binder.getCallingUid(), 1) == 0) {
            io.execute(
                new Runnable() {
                  @Override
                  public final void run() {
                    Main.this.openShare(uri);
                  }
                });
          }
        }
      } catch (Exception unused) {
        event("notice", 0, "Could not read this share");
      }
    }
  }

  void openShare(Uri uri) {
    try {
      event("attachment", 0, Files.incoming(this, uri));
    } catch (Exception unused) {
      event("notice", 0, "Could not open this file");
    }
  }

  void event(final String str, final int i, final Object obj) {
    if (i < 0) {
      this.h.post(
          new Runnable() {
            @Override
            public final void run() {
              Main.this.handleNativeEvent(str, i, obj);
            }
          });
      return;
    }
    String str2 =
        "window.nx&&nx("
            + JSONObject.quote(str)
            + ","
            + i
            + ","
            + String.valueOf(JSONObject.wrap(obj))
            + ")";
    if (obj instanceof String) {
      str2 =
          "window.nx&&nx("
              + JSONObject.quote(str)
              + ","
              + i
              + ","
              + JSONObject.quote((String) obj)
              + ")";
    }
    final String replace = str2.replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
    this.h.post(
        new Runnable() {
          @Override
          public final void run() {
            Main.this.renderScript(replace);
          }
        });
  }

  void handleNativeEvent(String str, int i, Object obj) {
    if (this.basic == null || isDestroyed()) {
      return;
    }
    this.basic.event(str, i, obj);
  }

  void renderScript(String str) {
    if (this.web == null || isDestroyed() || isFinishing()) {
      return;
    }
    this.web.evaluateJavascript(str, null);
  }

  void reply(int i, Object obj) {
    event("ok", i, obj);
  }

  void fail(int i, String str) {
    if (str == null) {
      str = "This action could not be completed.";
    }
    event("error", i, str);
  }

  void runTask(int i, Op op) {
    try {
      reply(i, op.get());
    } catch (Exception e) {
      fail(i, e.getMessage());
    }
  }

  void work(Executor executor, final int i, final Op op) {
    executor.execute(
        new Runnable() {
          @Override
          public final void run() {
            Main.this.runTask(i, op);
          }
        });
  }

  JSONObject security() throws Exception {
    SharedPreferences sharedPreferences = this.v.pref;
    return new JSONObject()
        .put("lock", this.v.locked())
        .put("bio", sharedPreferences.getBoolean("bio", false))
        .put("screens", sharedPreferences.getBoolean("screens", true))
        .put("hide", sharedPreferences.getBoolean("hide", true))
        .put("timeout", sharedPreferences.getInt("timeout", 0))
        .put("backup", sharedPreferences.getInt("weekly", 0))
        .put("last", sharedPreferences.getLong("lastBackup", 0L))
        .put("backupError", sharedPreferences.getBoolean("backupError", false));
  }

  // Web content is restricted to bundled assets. Each operation has a narrow JSON contract.
  final class Bridge {
    @JavascriptInterface
    public void call(int id, String op, String raw) {
      if (!unlocked && !"save".equals(op)) {
        fail(id, "Unlock the app to continue");
        return;
      }
      try {
        JSONObject request = new JSONObject(raw);
        switch (op) {
          case "get":
            work(db, id, () -> v.state());
            break;
          case "save":
            work(
                db,
                id,
                () -> {
                  if (request.optInt("version") != 1) throw new IOException("Data format error");
                  v.put("state", Vault.bytes(raw));
                  return true;
                });
            break;
          case "clean":
            work(
                db,
                id,
                () -> {
                  v.clean(v.state());
                  return true;
                });
            break;
          case "putMedia":
            work(db, id, () -> v.media(Base64.decode(request.getString("data"), Base64.DEFAULT)));
            break;
          case "media":
            work(
                db,
                id,
                () -> Base64.encodeToString(v.media(request.getString("id")), Base64.NO_WRAP));
            break;
          case "pin":
            work(
                db,
                id,
                () -> {
                  if (v.locked()) v.checkPin(request.optString("old"));
                  v.newPin(request.getString("pin"));
                  return security();
                });
            break;
          case "verify":
            work(
                db,
                id,
                () -> {
                  v.checkPin(request.optString("pin"));
                  return true;
                });
            break;
          case "security":
            reply(id, security());
            break;
          case "config":
            work(
                db,
                id,
                () -> {
                  if (v.locked()) v.checkPin(request.optString("pin"));
                  v.pref
                      .edit()
                      .putBoolean("bio", v.locked() && request.optBoolean("bio"))
                      .putBoolean("hide", request.optBoolean("hide"))
                      .putBoolean("screens", request.optBoolean("screens"))
                      .putInt("timeout", request.optInt("timeout"))
                      .apply();
                  h.post(Main.this::secure);
                  return security();
                });
            break;
          case "unschedule":
            work(
                db,
                id,
                () -> {
                  v.schedule(null, request);
                  return true;
                });
            break;
          case "status":
            reply(id, engine.status());
            break;
          case "install":
            engine.download(id, request.getInt("i"), null);
            break;
          case "remove":
            work(
                Engine.ai,
                id,
                () -> {
                  engine.remove(request.getInt("i"));
                  return true;
                });
            break;
          case "pause":
            Engine.paused = true;
            reply(id, true);
            break;
          case "run":
            engine.generate(id, request);
            break;
          case "stop":
            if (Engine.nativeOK) Engine.cancel();
            reply(id, true);
            break;
          case "news":
            work(io, id, () -> Files.news(request.getString("q"), request.optBoolean("wiki")));
            break;
          default:
            h.post(
                () -> {
                  try {
                    ui(id, op, request);
                  } catch (Exception e) {
                    fail(id, e.getMessage());
                  }
                });
        }
      } catch (Exception e) {
        fail(id, e.getMessage());
      }
    }
  }

  void ui(int i, String str, JSONObject jSONObject) throws Exception {
    if (!this.unlocked && !str.equals("save")) {
      fail(i, "Unlock the app to continue");
      return;
    }
    switch (str) {
      case "modelFile":
      case "attach":
      case "backup":
      case "export":
      case "folder":
      case "restore":
        if (this.picker != 0) {
          throw new IOException("Finish selecting your file first");
        }
        boolean z = str.equals("backup") || str.equals("export");
        boolean equals = str.equals("folder");
        Intent intent =
            new Intent(
                equals
                    ? "android.intent.action.OPEN_DOCUMENT_TREE"
                    : z
                        ? "android.intent.action.CREATE_DOCUMENT"
                        : "android.intent.action.OPEN_DOCUMENT");
        if (!equals) {
          intent.addCategory("android.intent.category.OPENABLE");
          intent.setType(z ? jSONObject.optString("mime", "application/octet-stream") : "*/*");
        }
        if (z) {
          intent.putExtra("android.intent.extra.TITLE", jSONObject.getString("name"));
        }
        this.purpose = str;
        this.pending = jSONObject;
        try {
          startActivityForResult(intent, 9);
        } catch (RuntimeException e) {
          pending = null;
          throw e;
        }
        this.picker = i;
        return;
      case "reminder":
        if (Build.VERSION.SDK_INT >= 33
            && jSONObject.optLong("at") > 0
            && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0) {
          this.rem = jSONObject;
          this.remId = i;
          requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 8);
          return;
        }
        Reminder.set(this, jSONObject.getInt("id"), jSONObject.getLong("at"));
        break;
      case "app":
        Intent launchIntentForPackage =
            getPackageManager()
                .getLaunchIntentForPackage(
                    new String[] {
                          "in.sk.shift", "in.sk.lifeos.home", "in.sk.vault", "com.skspeak.practice"
                        }
                        [jSONObject.getInt("i")]);
        if (launchIntentForPackage == null) {
          throw new IOException("That app was not found on this device.");
        }
        startActivity(launchIntentForPackage);
        break;
      case "mic":
        if (this.voiceId != 0) {
          throw new IOException("Already listening");
        }
        this.voiceId = i;
        if (checkSelfPermission("android.permission.RECORD_AUDIO") != 0) {
          requestPermissions(new String[] {"android.permission.RECORD_AUDIO"}, 7);
          return;
        } else {
          listen();
          return;
        }
      case "copy":
        ((ClipboardManager) getSystemService(ClipboardManager.class))
            .setPrimaryClip(ClipData.newPlainText("SK NEXORA", jSONObject.getString("text")));
        break;
      case "home":
        moveTaskToBack(true);
        break;
      case "lock":
        lock();
        break;
      case "open":
        Uri parse = Uri.parse(jSONObject.getString("url"));
        if (!"https".equals(parse.getScheme()) || parse.getHost() == null) {
          throw new IOException("Invalid source");
        }
        startActivity(new Intent("android.intent.action.VIEW", parse));
        break;
      case "awake":
        if (!jSONObject.optBoolean("on")) {
          getWindow().clearFlags(128);
          break;
        } else {
          getWindow().addFlags(128);
          break;
        }
      case "quiet":
        TextToSpeech textToSpeech = this.tts;
        if (textToSpeech != null) {
          textToSpeech.stop();
        }
        if (this.rec != null) {
          voiceEnd("Cancelled", null);
          break;
        }
        break;
      case "ready":
        this.ready = true;
        handle();
        break;
      case "share":
        startActivity(
            Intent.createChooser(
                new Intent("android.intent.action.SEND")
                    .setType("text/plain")
                    .putExtra("android.intent.extra.TEXT", jSONObject.getString("text")),
                "Share using"));
        break;
      case "speak":
        speak(jSONObject.getString("text"));
        break;
      default:
        throw new IOException("Unknown operation");
    }
    reply(i, true);
  }

  @Override
  protected void onActivityResult(int i, int i2, Intent intent) {
    super.onActivityResult(i, i2, intent);
    if (i != 9) {
      return;
    }
    int i3 = this.picker;
    this.picker = 0;
    final JSONObject jSONObject = this.pending;
    this.pending = null;
    final String str = this.purpose;
    if (i3 == 0) {
      return;
    }
    if (i2 != -1 || intent == null || intent.getData() == null) {
      fail(i3, "Cancelled");
      return;
    }
    final Uri data = intent.getData();
    if (!"content".equals(data.getScheme())) {
      fail(i3, "Select a file in Files");
    } else if (str.equals("modelFile")) {
      this.engine.download(i3, jSONObject.optInt("i"), data);
    } else {
      work(
          io,
          i3,
          new Op() {
            @Override
            public final Object get() throws Exception {
              return Main.this.finishPicker(str, data, jSONObject);
            }
          });
    }
  }

  Object finishPicker(String str, Uri uri, JSONObject jSONObject) throws Exception {
    switch (str) {
      case "attach":
        return Files.incoming(this, uri);
      case "backup":
        this.v.writeBackup(
            uri, jSONObject.getString("password"), jSONObject.getJSONObject("include"));
        break;
      case "export":
        Files.export(this, uri, jSONObject);
        break;
      case "folder":
        this.v.schedule(uri, jSONObject);
        break;
      case "restore":
        return this.v.restore(uri, jSONObject.getString("password"));
    }
    return true;
  }

  @Override
  public void onRequestPermissionsResult(int i, String[] strArr, int[] iArr) {
    boolean z = false;
    if (iArr.length > 0 && iArr[0] == 0) {
      z = true;
    }
    if (i == 7) {
      if (z) {
        listen();
      } else {
        voiceEnd("Allow microphone access to dictate.", null);
      }
    }
    if (i == 8) {
      if (z) {
        Reminder.set(this, this.rem.optInt("id"), this.rem.optLong("at"));
        reply(this.remId, true);
      } else {
        fail(this.remId, "Notifications are disabled");
      }
      this.rem = null;
    }
  }

  void voiceEnd(String str, String str2) {
    int i = this.voiceId;
    if (i == 0) {
      return;
    }
    if (str2 != null) {
      reply(i, str2);
    } else {
      fail(i, str);
    }
    this.voiceId = 0;
    SpeechRecognizer speechRecognizer = this.rec;
    if (speechRecognizer != null) {
      speechRecognizer.destroy();
      this.rec = null;
    }
  }

  void listen() {
    try {
      if (Build.VERSION.SDK_INT < 31 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
        throw new Exception();
      }
      SpeechRecognizer createOnDeviceSpeechRecognizer =
          SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
      this.rec = createOnDeviceSpeechRecognizer;
      createOnDeviceSpeechRecognizer.setRecognitionListener(
          new RecognitionListener() {
            @Override
            public void onBeginningOfSpeech() {}

            @Override
            public void onBufferReceived(byte[] bArr) {}

            @Override
            public void onEndOfSpeech() {}

            @Override
            public void onEvent(int i, Bundle bundle) {}

            @Override
            public void onPartialResults(Bundle bundle) {}

            @Override
            public void onReadyForSpeech(Bundle bundle) {}

            @Override
            public void onRmsChanged(float f) {}

            @Override
            public void onError(int i) {
              Main.this.voiceEnd(
                  "No speech captured. Check your offline speech pack (" + i + ").", null);
            }

            @Override
            public void onResults(Bundle bundle) {
              ArrayList<String> stringArrayList = bundle.getStringArrayList("results_recognition");
              Main.this.voiceEnd(
                  "No speech recognised",
                  (stringArrayList == null || stringArrayList.isEmpty())
                      ? null
                      : stringArrayList.get(0));
            }
          });
      this.rec.startListening(
          new Intent("android.speech.action.RECOGNIZE_SPEECH")
              .putExtra("android.speech.extra.LANGUAGE_MODEL", "free_form")
              .putExtra("android.speech.extra.PREFER_OFFLINE", true));
    } catch (Exception unused) {
      voiceEnd(
          "On-device speech recognition needs Android 12+ and a compatible offline speech pack.",
          null);
    }
  }

  void speak(String str) throws Exception {
    if (!this.ttsReady) {
      throw new IOException("The speech engine is unavailable");
    }
    String str2 = str.matches("(?s).*[\\u0C80-\\u0CFF].*") ? "kn" : "en";
    Iterator<Voice> it = this.tts.getVoices().iterator();
    Voice voice = null;
    while (true) {
      if (!it.hasNext()) {
        break;
      }
      Voice next = it.next();
      if (!next.isNetworkConnectionRequired()
          && str2.equals(next.getLocale().getLanguage())
          && !next.getFeatures().contains("notInstalled")) {
        if ("IN".equals(next.getLocale().getCountry())) {
          voice = next;
          break;
        }
        voice = next;
      }
    }
    if (voice == null || this.tts.setVoice(voice) < 0) {
      throw new IOException("Install an offline " + str2 + " voice in Android settings.");
    }
    this.tts.stop();
    this.tts.setOnUtteranceProgressListener(
        new UtteranceProgressListener() {
          @Override
          public void onStart(String str3) {}

          @Override
          public void onDone(String str3) {
            if (str3.equals("end")) {
              Main.this.event("spoken", 0, "");
            }
          }

          @Override
          public void onError(String str3) {
            Main.this.event("notice", 0, "Speech playback failed");
          }
        });
    int i = 0;
    while (i < str.length()) {
      int i2 = i + 3200;
      int min = Math.min(i2, str.length());
      if (this.tts.speak(str.substring(i, min), 1, null, min == str.length() ? "end" : "part")
          == TextToSpeech.ERROR) throw new IOException("Cannot start this voice");
      i = i2;
    }
  }
}
