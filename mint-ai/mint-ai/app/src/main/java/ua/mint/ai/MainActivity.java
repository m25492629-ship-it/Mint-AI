package ua.mint.ai;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.webkit.*;
import android.widget.Toast;
import java.io.InputStream;
import java.util.*;
import org.json.JSONObject;

public class MainActivity extends Activity {
  private WebView w;
  private TextToSpeech tts;
  private ValueCallback<Uri[]> files;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    getWindow().setStatusBarColor(0xFFDFF7FF);
    getWindow().setNavigationBarColor(0xFFE9E4FF);
    getWindow().getDecorView().setSystemUiVisibility(8192 | 16);
    tts = new TextToSpeech(this, s -> { if (s == TextToSpeech.SUCCESS) tts.setLanguage(new Locale("uk", "UA")); });
    w = new WebView(this);
    w.setBackgroundColor(0xFFE9E4FF);
    w.getSettings().setJavaScriptEnabled(true);
    w.getSettings().setDomStorageEnabled(true);
    w.getSettings().setMediaPlaybackRequiresUserGesture(false);
    w.addJavascriptInterface(this, "Android");
    w.setWebChromeClient(new WebChromeClient() {
      @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
        if (files != null) files.onReceiveValue(null);
        files = cb;
        try { startActivityForResult(p.createIntent(), 1); }
        catch (Exception e) { files = null; return false; }
        return true;
      }
    });
    setContentView(w);
    try (InputStream in = getAssets().open("index.html")) {
      String html = new Scanner(in, "UTF-8").useDelimiter("\\A").next();
      w.loadDataWithBaseURL("https://mint.local/", html, "text/html", "UTF-8", null);
    } catch (Exception e) { throw new RuntimeException(e); }
  }

  @JavascriptInterface public void speak(String t) { tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "m"); }
  @JavascriptInterface public void stop() { tts.stop(); }
  @JavascriptInterface public void listen() {
    runOnUiThread(() -> {
      Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
      i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
      i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uk-UA");
      try { startActivityForResult(i, 2); }
      catch (Exception e) { Toast.makeText(this, "Голосове введення недоступне", Toast.LENGTH_SHORT).show(); }
    });
  }

  @Override protected void onActivityResult(int req, int res, Intent data) {
    if (req == 1 && files != null) {
      files.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
      files = null;
    } else if (req == 2 && res == RESULT_OK && data != null) {
      ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
      if (r != null && !r.isEmpty()) w.evaluateJavascript("heard(" + JSONObject.quote(r.get(0)) + ")", null);
    }
  }

  @JavascriptInterface public void shareVideo(String data, boolean mp4) {
    if (android.os.Build.VERSION.SDK_INT < 29) return;
    try {
      String type = mp4 ? "video/mp4" : "video/webm";
      android.content.ContentValues v = new android.content.ContentValues();
      v.put("_display_name", "mintik-" + System.currentTimeMillis() + (mp4 ? ".mp4" : ".webm"));
      v.put("mime_type", type);
      Uri u = getContentResolver().insert(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
      try (java.io.OutputStream o = getContentResolver().openOutputStream(u)) { o.write(android.util.Base64.decode(data, 0)); }
      Intent i = new Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      startActivity(Intent.createChooser(i, "Надіслати"));
    } catch (Exception e) { runOnUiThread(() -> Toast.makeText(this, "Не вдалося зберегти відео", Toast.LENGTH_SHORT).show()); }
  }

  @Override protected void onDestroy() { tts.shutdown(); super.onDestroy(); }
}
