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
    s.setDomStorageEnabled(true);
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

  @JavascriptInterface public String apps() {
    android.content.pm.PackageManager pm = getPackageManager();
    java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<>();
    for (String p : new String[]{"com.spotify.music", "in.krosbits.musicolet"})
      if (pm.getLaunchIntentForPackage(p) != null) set.add(p);
    for (android.content.pm.ResolveInfo r : pm.queryIntentServices(new Intent("android.media.browse.MediaBrowserService"), 0)) set.add(r.serviceInfo.packageName);
    for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC), 0)) set.add(r.activityInfo.packageName);
    org.json.JSONArray out = new org.json.JSONArray();
    for (String p : set) {
      if (pm.getLaunchIntentForPackage(p) == null) continue;
      try { out.put(new org.json.JSONObject().put("pkg", p).put("name", pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString())); }
      catch (Exception e) {}
    }
    return out.toString();
  }
  @JavascriptInterface public String allApps() {
    android.content.pm.PackageManager pm = getPackageManager();
    org.json.JSONArray out = new org.json.JSONArray();
    java.util.HashSet<String> seen = new java.util.HashSet<>();
    for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
      String p = r.activityInfo.packageName;
      if (p.equals(getPackageName()) || !seen.add(p)) continue;
      try { out.put(new org.json.JSONObject().put("pkg", p).put("name", r.loadLabel(pm).toString())); }
      catch (org.json.JSONException e) {}
    }
    return out.toString();
  }
  @JavascriptInterface public String icon(String pkg) {
    try {
      android.graphics.drawable.Drawable d = getPackageManager().getApplicationIcon(pkg);
      android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888);
      d.setBounds(0, 0, 96, 96);
      d.draw(new android.graphics.Canvas(bm));
      java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
      bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o);
      return "data:image/png;base64," + android.util.Base64.encodeToString(o.toByteArray(), android.util.Base64.NO_WRAP);
    } catch (Exception e) { return ""; }
  }
  private android.media.session.MediaController current() {
    android.media.session.MediaSessionManager m = (android.media.session.MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
    java.util.List<android.media.session.MediaController> l = m.getActiveSessions(new android.content.ComponentName(this, NL.class));
    for (android.media.session.MediaController c : l) {
      android.media.session.PlaybackState s = c.getPlaybackState();
      if (s != null && s.getState() == android.media.session.PlaybackState.STATE_PLAYING) return c;
    }
    return l.isEmpty() ? null : l.get(0);
  }
  @JavascriptInterface public String now() {
    org.json.JSONObject o = new org.json.JSONObject();
    try {
      android.media.session.MediaController c;
      try { c = current(); } catch (SecurityException e) { return o.put("ok", false).toString(); }
      o.put("ok", true);
      if (c == null) return o.toString();
      android.media.MediaMetadata d = c.getMetadata();
      android.media.session.PlaybackState s = c.getPlaybackState();
      if (d != null) {
        o.put("title", d.getString("android.media.metadata.TITLE"));
        o.put("artist", d.getString("android.media.metadata.ARTIST"));
        o.put("album", d.getString("android.media.metadata.ALBUM"));
        o.put("dur", d.getLong("android.media.metadata.DURATION"));
      }
      if (s != null) {
        boolean playing = s.getState() == android.media.session.PlaybackState.STATE_PLAYING;
        long pos = s.getPosition();
        if (playing) pos += (long) ((android.os.SystemClock.elapsedRealtime() - s.getLastPositionUpdateTime()) * s.getPlaybackSpeed());
        o.put("playing", playing).put("pos", Math.max(0, pos));
      }
    } catch (org.json.JSONException e) {}
    return o.toString();
  }
  @JavascriptInterface public void playPause() {
    try {
      android.media.session.MediaController c = current();
      if (c != null) {
        android.media.session.PlaybackState s = c.getPlaybackState();
        if (s != null && s.getState() == android.media.session.PlaybackState.STATE_PLAYING) c.getTransportControls().pause();
        else c.getTransportControls().play();
        return;
      }
    } catch (SecurityException e) {}
    android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
    am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
    am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
  }
  @JavascriptInterface public void allow() {
    try { startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); }
    catch (Exception e) {}
  }
  @JavascriptInterface public void media(boolean next) {
    android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
    int k = next ? android.view.KeyEvent.KEYCODE_MEDIA_NEXT : android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS;
    am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, k));
    am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, k));
  }
  @JavascriptInterface public void screen(boolean on) {
    runOnUiThread(() -> { WindowManager.LayoutParams p = getWindow().getAttributes(); p.screenBrightness = on ? -1f : 0.01f; getWindow().setAttributes(p); });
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
