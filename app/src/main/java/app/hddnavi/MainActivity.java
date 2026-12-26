package app.hddnavi;
import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.hardware.*;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import java.util.Locale;
import android.view.WindowManager;
import android.webkit.*;
import android.widget.Toast;

public class MainActivity extends Activity implements SensorEventListener {
  WebView web; SensorManager sm; Boolean dark; TextToSpeech tts;

  @Override public void onCreate(Bundle b) {
    super.onCreate(b);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    web = new WebView(this);
    tts = new TextToSpeech(this, r -> { if (r == TextToSpeech.SUCCESS) tts.setLanguage(Locale.JAPAN); });
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true);
    s.setUserAgentString(s.getUserAgentString() + " HDDNavi/1.0");
    s.setMediaPlaybackRequiresUserGesture(false);
    web.setWebViewClient(new WebViewClient());
    web.setWebChromeClient(new WebChromeClient() {
      @Override public void onGeolocationPermissionsShowPrompt(String o, GeolocationPermissions.Callback c) { c.invoke(o, true, false); }
    });
    web.addJavascriptInterface(this, "App");
    setContentView(web);
    sm = (SensorManager) getSystemService(SENSOR_SERVICE);
    if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != 0)
      requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 1);
    else load();
  }
  void load() { web.loadUrl("file:///android_asset/index.html"); }
  @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) { load(); }

  @JavascriptInterface public void open(String pkg) {
    try { startActivity(getPackageManager().getLaunchIntentForPackage(pkg)); }
    catch (Exception e) { runOnUiThread(() -> Toast.makeText(this, "アプリを開けませんでした", Toast.LENGTH_LONG).show()); }
  }

  @JavascriptInterface public void speak(String t) { tts.speak(t, TextToSpeech.QUEUE_ADD, null, "n"); }
  @Override protected void onDestroy() { tts.shutdown(); super.onDestroy(); }

  @Override protected void onResume() {
    super.onResume(); dark = null;
    Sensor l = sm.getDefaultSensor(Sensor.TYPE_LIGHT);
    if (l != null) sm.registerListener(this, l, SensorManager.SENSOR_DELAY_NORMAL);
  }
  @Override protected void onPause() { super.onPause(); sm.unregisterListener(this); }
  @Override public void onSensorChanged(SensorEvent e) {
    float lux = e.values[0];
    boolean d = dark != null && dark ? lux < 40 : lux < 20;
    if (dark == null || d != dark) { dark = d; web.evaluateJavascript("window.night&&night(" + d + ")", null); }
  }
  @Override public void onAccuracyChanged(Sensor s, int a) {}
}
