package com.tubeaio.personal;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.ResolveInfo;
import android.content.ComponentName;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.text.InputType;
import android.util.Base64;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** User-triggered updates from the fixed private repository; never holds a built-in credential. */
final class PrivateUpdates {
 private static final String API = "https://api.github.com/repos/dj5927/Tube-AIO";
 private static final String WEB = "https://github.com/dj5927/Tube-AIO/releases";
 private static final String KEY = "tube-aio-update-access-v1";
 private static final String PREF = "private_updates";
 private static final String APK_TYPE = "application/vnd.android.package-archive";
 private static final long APK_LIMIT = 128L * 1024 * 1024;
 private static final Pattern VERSION = Pattern.compile("(?:v)?(\\d{1,5})\\.(\\d{1,5})\\.(\\d{1,5})");
 private static final Pattern TOKEN = Pattern.compile("github_pat_[A-Za-z0-9_]{30,230}");
 private static final Pattern DIGEST = Pattern.compile("[0-9a-f]{64}");
 private static final ExecutorService IO = Executors.newSingleThreadExecutor();
 private static boolean busy;

 static void show(Activity activity) {
  if (busy || !alive(activity)) return;
  boolean configured = prefs(activity).contains("ciphertext");
  File ready = cached(activity);
  String[] options = ready == null
    ? new String[]{configured ? "최신 버전 확인" : "업데이트 액세스 설정", "GitHub 릴리스 열기", configured ? "액세스 설정 관리" : "비공개 업데이트 안내"}
    : new String[]{"받아 둔 업데이트 설치", configured ? "최신 버전 확인" : "업데이트 액세스 설정", "GitHub 릴리스 열기", configured ? "액세스 설정 관리" : "비공개 업데이트 안내"};
  new AlertDialog.Builder(activity).setTitle("Tube AIO 업데이트 · " + installedVersion(activity))
   .setItems(options, (dialog, position) -> {
    if (ready != null && position == 0) { installCached(activity, ready); return; }
    int item = position - (ready == null ? 0 : 1);
    if (item == 0) { if (configured) check(activity); else enterToken(activity); }
    else if (item == 1) openBrowser(activity, WEB);
    else if (configured) manage(activity);
    else enterToken(activity);
   }).setNegativeButton("닫기", null).show();
 }

 private static void manage(Activity activity) {
  new AlertDialog.Builder(activity).setTitle("업데이트 액세스")
   .setItems(new String[]{"액세스 토큰 교체", "이 기기에서 액세스 토큰 지우기"}, (d, which) -> {
    if (which == 0) enterToken(activity);
    else run(activity, "액세스 정보 삭제 중…", () -> {
     prefs(activity).edit().remove("ciphertext").apply();
     KeyStore ks = store();
     if (ks.containsAlias(KEY)) ks.deleteEntry(KEY);
     return () -> notice(activity, "업데이트 액세스", "이 기기의 액세스 토큰을 지웠어요.");
    });
   }).setNegativeButton("닫기", null).show();
 }

 private static void enterToken(Activity activity) {
  LinearLayout column = new LinearLayout(activity);
  column.setOrientation(LinearLayout.VERTICAL);
  int padding = Math.round(24 * activity.getResources().getDisplayMetrics().density);
  column.setPadding(padding, padding / 2, padding, 0);
  TextView help = new TextView(activity);
  help.setText("저장소가 비공개라 처음 한 번만 GitHub 액세스를 연결해야 해요. Tube-AIO 저장소 하나에만 Contents: Read-only 권한을 준 Fine-grained 토큰을 입력해 주세요. 토큰 없이 브라우저에서 로그인한 뒤 릴리스를 받을 수도 있어요.");
  column.addView(help);
  EditText field = new EditText(activity);
  field.setSingleLine(true);
  field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
  field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
  field.setSaveEnabled(false);
  field.setHint("Fine-grained 액세스 토큰");
  column.addView(field);
  AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("비공개 업데이트 설정")
   .setView(column).setPositiveButton("연결", null).setNegativeButton("취소", null)
   .setNeutralButton("GitHub 토큰 설정", (d, i) -> openBrowser(activity, "https://github.com/settings/personal-access-tokens/new")).create();
  dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
  dialog.show();
  dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
   String value = field.getText().toString().trim();
   if (!TOKEN.matcher(value).matches()) { field.setError("github_pat_로 시작하는 Fine-grained 토큰을 입력해 주세요."); return; }
   field.getText().clear();
   dialog.dismiss();
   run(activity, "GitHub 연결 확인 중…", () -> {
    Release release = fetchLatest(value);
    saveToken(activity, value);
    return () -> offer(activity, release);
   });
  });
 }

 private static void check(Activity activity) {
  run(activity, "최신 버전 확인 중…", () -> {
   Release release = fetchLatest(readToken(activity));
   return () -> offer(activity, release);
  });
 }

 private static void offer(Activity activity, Release release) {
  String current = installedVersion(activity);
  try {
   if (compareVersions(release.version, current) <= 0) {
    notice(activity, "업데이트 확인", current + "이(가) 최신 버전이에요.");
    return;
   }
  } catch (IOException invalid) {
   notice(activity, "업데이트 확인", "버전 정보를 확인할 수 없어요.");
   return;
  }
  new AlertDialog.Builder(activity).setTitle("Tube AIO " + release.version + " 업데이트")
   .setMessage(current + " → " + release.version + "\n" + android.text.format.Formatter.formatFileSize(activity, release.size)
    + "\n다운로드할까요? 설치는 Android에서 따로 확인해요.")
   .setNegativeButton("나중에", null).setPositiveButton("다운로드", (d, i) -> {
    run(activity, "APK 다운로드 및 확인 중…", () -> {
     File ready = download(activity, release, readToken(activity));
     return () -> promptInstall(activity, ready, release.version);
    });
   }).show();
 }

 private static void promptInstall(Activity activity, File ready, String version) {
  new AlertDialog.Builder(activity).setTitle("업데이트 다운로드 완료")
   .setMessage(version + " APK의 해시와 앱 서명을 확인했어요.")
   .setPositiveButton("설치", (d, i) -> installCached(activity, ready))
   .setNegativeButton("나중에", null).show();
 }

 private static void installCached(Activity activity, File ready) {
  run(activity, "APK 확인 중…", () -> {
   if (!ready.isFile() || ready.length() > APK_LIMIT || !ready.getName().equals(hash(ready) + ".apk")) {
    throw new UpdateError("받아 둔 파일이 올바르지 않아요. 업데이트를 다시 받아 주세요.");
   }
   verifyPackage(activity, ready, null);
   return () -> {
    if (!activity.getPackageManager().canRequestPackageInstalls()) {
     new AlertDialog.Builder(activity).setTitle("설치 권한 필요")
      .setMessage("Tube AIO의 ‘이 출처 허용’을 켠 뒤, 앱으로 돌아와 ‘받아 둔 업데이트 설치’를 다시 눌러 주세요.")
      .setPositiveButton("Android 설정", (d, i) -> {
       try {
        activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
         Uri.parse("package:" + activity.getPackageName())));
       } catch (RuntimeException unavailable) { notice(activity, "설치 권한", "Android 설정에서 이 출처의 앱 설치 권한을 확인해 주세요."); }
      }).setNegativeButton("취소", null).show();
     return;
    }
    Uri uri = Uri.parse("content://" + activity.getPackageName() + ".updateapk/" + ready.getName());
    Intent intent = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, APK_TYPE)
     .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    intent.setClipData(ClipData.newRawUri("Tube AIO update", uri));
    try {
     for (ResolveInfo entry : activity.getPackageManager().queryIntentActivities(intent,
       PackageManager.MATCH_DEFAULT_ONLY | PackageManager.MATCH_SYSTEM_ONLY)) {
      if (entry.activityInfo == null) continue;
      Intent systemInstaller = new Intent(intent).setComponent(new ComponentName(
       entry.activityInfo.packageName, entry.activityInfo.name));
      try { activity.startActivity(systemInstaller); return; }
      catch (RuntimeException rejected) { /* try the next system handler */ }
     }
    } catch (RuntimeException unavailable) { /* no trusted handler */ }
    notice(activity, "설치할 수 없음", "Android 설치 관리자를 열 수 없어요. GitHub 릴리스에서 직접 설치해 주세요.");
   };
  });
 }

 private record Release(String version, long assetId, long size, String hash) {}

 private static Release fetchLatest(String token) throws Exception {
  if (!TOKEN.matcher(token).matches()) throw new UpdateError("업데이트 액세스 토큰을 다시 설정해 주세요.");
  HttpURLConnection request = connect(URI.create(API + "/releases/latest"), token, "application/vnd.github+json");
  try {
   int code = request.getResponseCode();
   if (code != 200) throw httpError(code);
   JSONObject json;
   try (InputStream in = request.getInputStream()) {
    ByteArrayOutputStream content = new ByteArrayOutputStream();
    byte[] buffer = new byte[8192];
    for (int n; (n = in.read(buffer)) >= 0;) {
     if (content.size() + n > 512 * 1024) throw new UpdateError("릴리스 정보가 너무 커요.");
     content.write(buffer, 0, n);
    }
    json = new JSONObject(new String(content.toByteArray(), StandardCharsets.UTF_8));
   }
   return parseRelease(json);
  } finally { request.disconnect(); }
 }

 private static Release parseRelease(JSONObject json) throws Exception {
  Matcher tag = VERSION.matcher(json.optString("tag_name"));
  if (!tag.matches() || json.optBoolean("draft") || json.optBoolean("prerelease")) {
   throw new UpdateError("설치 가능한 정식 릴리스가 아니에요.");
  }
  String version = tag.group(1) + "." + tag.group(2) + "." + tag.group(3);
  String expected = "TubeAIO-" + version + "-test.apk";
  JSONArray assets = json.optJSONArray("assets");
  Release selected = null;
  for (int i = 0; assets != null && i < assets.length(); i++) {
   JSONObject asset = assets.optJSONObject(i);
   if (asset == null || !expected.equals(asset.optString("name"))) continue;
   String digest = asset.optString("digest");
   long id = asset.optLong("id"), size = asset.optLong("size");
   if (selected != null || id <= 0 || size <= 0 || size > APK_LIMIT ||
       !digest.startsWith("sha256:") || !DIGEST.matcher(digest.substring(7)).matches()) {
    throw new UpdateError("APK 릴리스의 크기 또는 검증 정보가 올바르지 않아요.");
   }
   selected = new Release(version, id, size, digest.substring(7));
  }
  if (selected == null) throw new UpdateError("릴리스에서 이 앱의 APK를 찾을 수 없어요.");
  return selected;
 }

 private static File download(Activity activity, Release release, String token) throws Exception {
  File folder = folder(activity);
  if (!folder.isDirectory() && !folder.mkdirs()) throw new UpdateError("저장 공간을 사용할 수 없어요.");
  HttpURLConnection request = connect(URI.create(API + "/releases/assets/" + release.assetId), token, "application/octet-stream");
  File partial = null;
  try {
   int response = request.getResponseCode();
   if (isRedirect(response)) {
    URI next = checkedRedirect(request.getHeaderField("Location"));
    request.disconnect();
    // GitHub's signed CDN URL is already authorized. Never forward the PAT or follow arbitrary hosts.
    request = connect(next, null, "application/octet-stream");
    response = request.getResponseCode();
   }
   if (response != 200) throw httpError(response);
   partial = File.createTempFile("receive-", ".apk", folder);
   MessageDigest md = MessageDigest.getInstance("SHA-256");
   long total = 0;
   try (InputStream in = request.getInputStream(); FileOutputStream out = new FileOutputStream(partial)) {
    byte[] buffer = new byte[32768];
    for (int n; (n = in.read(buffer)) >= 0;) {
     total += n;
     if (total > release.size) throw new UpdateError("APK 파일 크기가 릴리스 정보와 달라요.");
     out.write(buffer, 0, n);
     md.update(buffer, 0, n);
    }
   }
   if (total != release.size || !hex(md.digest()).equals(release.hash))
    throw new UpdateError("APK가 릴리스의 SHA-256 검증을 통과하지 못했어요.");
   verifyPackage(activity, partial, release.version);
   File target = new File(folder, release.hash + ".apk");
   java.nio.file.Files.move(partial.toPath(), target.toPath(),
    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
   partial = null;
   prefs(activity).edit().putString("ready", target.getName()).putString("readyVersion", release.version).apply();
   File[] old = folder.listFiles();
   if (old != null) for (File file : old) {
    if (!file.equals(target) && file.getName().matches("[0-9a-f]{64}\\.apk")) file.delete();
   }
   return target;
  } finally {
   request.disconnect();
   if (partial != null) partial.delete();
  }
 }

 private static boolean isRedirect(int status) {
  return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
 }

 private static URI checkedRedirect(String location) throws IOException {
  try {
   URI url = URI.create(location);
   String host = url.getHost();
   if ("https".equalsIgnoreCase(url.getScheme()) && url.getRawUserInfo() == null &&
       (url.getPort() == -1 || url.getPort() == 443) &&
       ("release-assets.githubusercontent.com".equalsIgnoreCase(host)
        || "objects.githubusercontent.com".equalsIgnoreCase(host))) return url;
  } catch (RuntimeException invalid) { /* fail closed */ }
  throw new UpdateError("GitHub 배포 서버 주소를 확인할 수 없어요.");
 }

 private static HttpURLConnection connect(URI uri, String token, String accept) throws IOException {
  HttpURLConnection request = (HttpURLConnection) uri.toURL().openConnection();
  request.setInstanceFollowRedirects(false);
  request.setConnectTimeout(10000);
  request.setReadTimeout(15000);
  request.setUseCaches(false);
  request.setRequestProperty("User-Agent", "TubeAIO-update");
  request.setRequestProperty("Accept", accept);
  if (token != null) {
   if (!"api.github.com".equals(uri.getHost()) || !"https".equals(uri.getScheme())) throw new UpdateError("GitHub API 주소를 확인할 수 없어요.");
   request.setRequestProperty("Authorization", "Bearer " + token);
   request.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
  }
  return request;
 }

 private static IOException httpError(int code) {
  if (code == 401 || code == 403 || code == 404) return new UpdateError(
   "GitHub 릴리스에 접근할 수 없어요 (HTTP " + code + "). 토큰의 만료일, Tube-AIO 저장소 접근 권한, Contents: Read-only 권한을 확인해 주세요.");
  return new UpdateError("GitHub 응답 오류 (HTTP " + code + "). 잠시 뒤 다시 시도해 주세요.");
 }

 @SuppressWarnings("deprecation")
 private static void verifyPackage(Context context, File file, String expectedVersion) throws Exception {
  PackageManager pm = context.getPackageManager();
  int flags = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
  PackageInfo current = pm.getPackageInfo(context.getPackageName(), flags);
  PackageInfo update = pm.getPackageArchiveInfo(file.getAbsolutePath(), flags);
  if (update == null || !context.getPackageName().equals(update.packageName) ||
      (expectedVersion != null && !expectedVersion.equals(update.versionName)) ||
      !sameSigner(current, update))
   throw new UpdateError("설치된 Tube AIO와 앱 ID, 버전 또는 서명이 일치하지 않아요.");
  long currentCode = Build.VERSION.SDK_INT >= 28 ? current.getLongVersionCode() : current.versionCode;
  long updateCode = Build.VERSION.SDK_INT >= 28 ? update.getLongVersionCode() : update.versionCode;
  if (updateCode <= currentCode || compareVersions(update.versionName, current.versionName) <= 0)
   throw new UpdateError("현재 설치본보다 새 버전이 아니에요.");
 }

 @SuppressWarnings("deprecation")
 private static boolean sameSigner(PackageInfo installed, PackageInfo candidate) {
  Signature[] a = Build.VERSION.SDK_INT >= 28 ?
   (installed.signingInfo == null ? null : installed.signingInfo.getApkContentsSigners()) : installed.signatures;
  Signature[] b = Build.VERSION.SDK_INT >= 28 ?
   (candidate.signingInfo == null ? null : candidate.signingInfo.getApkContentsSigners()) : candidate.signatures;
  return a != null && b != null && a.length > 0 && a.length == b.length &&
   new HashSet<>(Arrays.asList(a)).equals(new HashSet<>(Arrays.asList(b)));
 }

 private static int compareVersions(String a, String b) throws IOException {
  Matcher x = VERSION.matcher(a == null ? "" : a), y = VERSION.matcher(b == null ? "" : b);
  if (!x.matches() || !y.matches()) throw new UpdateError("버전 정보를 확인할 수 없어요.");
  for (int i = 1; i <= 3; i++) {
   int result = Integer.compare(Integer.parseInt(x.group(i)), Integer.parseInt(y.group(i)));
   if (result != 0) return result;
  }
  return 0;
 }

 private static String installedVersion(Context context) {
  try { return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName; }
  catch (PackageManager.NameNotFoundException ignored) { return ""; }
 }

 static File folder(Context context) { return new File(context.getCacheDir(), "verified-updates"); }
 private static File cached(Context context) {
  String name = prefs(context).getString("ready", "");
  if (name == null || !name.matches("[0-9a-f]{64}\\.apk")) return null;
  try {
   if (compareVersions(prefs(context).getString("readyVersion", ""), installedVersion(context)) <= 0) return null;
  } catch (IOException invalid) { return null; }
  File file = new File(folder(context), name);
  return file.isFile() ? file : null;
 }
 private static SharedPreferences prefs(Context context) { return context.getSharedPreferences(PREF, Context.MODE_PRIVATE); }
 private static KeyStore store() throws Exception {
  KeyStore store = KeyStore.getInstance("AndroidKeyStore");
  store.load(null);
  return store;
 }
 private static void saveToken(Context context, String token) throws Exception {
  KeyStore ks = store();
  SecretKey key = (SecretKey) ks.getKey(KEY, null);
  if (key == null) {
   KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
   generator.init(new KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
    .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
   key = generator.generateKey();
  }
  Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
  cipher.init(Cipher.ENCRYPT_MODE, key);
  String encoded = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + ":" +
   Base64.encodeToString(cipher.doFinal(token.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
  if (!prefs(context).edit().putString("ciphertext", encoded).commit()) throw new UpdateError("토큰을 이 기기에 저장할 수 없어요.");
 }
 private static String readToken(Context context) throws IOException {
  try {
   String[] pieces = prefs(context).getString("ciphertext", "").split(":", -1);
   SecretKey key = (SecretKey) store().getKey(KEY, null);
   if (pieces.length != 2 || key == null) throw new IllegalStateException();
   Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
   cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, Base64.decode(pieces[0], Base64.NO_WRAP)));
   String token = new String(cipher.doFinal(Base64.decode(pieces[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
   if (!TOKEN.matcher(token).matches()) throw new IllegalStateException();
   return token;
  } catch (Exception failed) { throw new UpdateError("저장된 액세스 정보를 읽을 수 없어요. 토큰을 다시 연결해 주세요."); }
 }
 private static String hash(File file) throws Exception {
  MessageDigest md = MessageDigest.getInstance("SHA-256");
  try (InputStream in = new java.io.FileInputStream(file)) {
   byte[] buffer = new byte[32768];
   for (int count; (count = in.read(buffer)) >= 0;) md.update(buffer, 0, count);
  }
  return hex(md.digest());
 }
 private static String hex(byte[] value) {
  final char[] digits = "0123456789abcdef".toCharArray();
  char[] text = new char[value.length * 2];
  for (int i = 0; i < value.length; i++) {
   text[i * 2] = digits[(value[i] >>> 4) & 15];
   text[i * 2 + 1] = digits[value[i] & 15];
  }
  return new String(text);
 }
 private static boolean alive(Activity activity) { return !activity.isFinishing() && !activity.isDestroyed(); }
 private static void notice(Activity activity, String title, String message) {
  if (alive(activity)) new AlertDialog.Builder(activity).setTitle(title).setMessage(message).setPositiveButton("확인", null).show();
 }
 private static void openBrowser(Activity activity, String url) {
  try { activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
  catch (RuntimeException unavailable) { notice(activity, "GitHub", "브라우저를 열 수 없어요."); }
 }
 private static final class UpdateError extends IOException {
  private static final long serialVersionUID = 1L;
  UpdateError(String message) { super(message); }
 }
 private interface Work { Runnable run() throws Exception; }
 /** Network/library exception strings can contain signed URLs, so only show our vetted messages. */
 private static void run(Activity activity, String label, Work work) {
  if (busy || !alive(activity)) return;
  busy = true;
  AlertDialog progress = new AlertDialog.Builder(activity).setMessage(label).setCancelable(false).show();
  IO.execute(() -> {
   Runnable done;
   try { done = work.run(); }
   catch (Exception failure) {
    String message = failure instanceof UpdateError
     ? failure.getMessage() : "GitHub 연결, 저장 공간 또는 Android의 앱 검증을 확인한 뒤 다시 시도해 주세요.";
    done = () -> notice(activity, "업데이트를 진행할 수 없음", message);
   }
   Runnable result = done;
   activity.runOnUiThread(() -> {
    busy = false;
    if (!alive(activity)) return;
    progress.dismiss();
    result.run();
   });
  });
 }
}
