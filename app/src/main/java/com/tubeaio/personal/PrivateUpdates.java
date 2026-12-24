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
    ? new String[]{configured ? UiText.t(R.string.ui_check_latest_version) : UiText.t(R.string.ui_update_access_settings), UiText.t(R.string.ui_open_github_releases), configured ? UiText.t(R.string.ui_manage_access_settings) : UiText.t(R.string.ui_private_update_information)}
    : new String[]{UiText.t(R.string.ui_install_downloaded_update), configured ? UiText.t(R.string.ui_check_latest_version) : UiText.t(R.string.ui_update_access_settings), UiText.t(R.string.ui_open_github_releases), configured ? UiText.t(R.string.ui_manage_access_settings) : UiText.t(R.string.ui_private_update_information)};
  new AlertDialog.Builder(activity).setTitle(UiText.t(R.string.ui_tube_aio_update) + installedVersion(activity))
   .setItems(options, (dialog, position) -> {
    if (ready != null && position == 0) { installCached(activity, ready); return; }
    int item = position - (ready == null ? 0 : 1);
    if (item == 0) { if (configured) check(activity); else enterToken(activity); }
    else if (item == 1) openBrowser(activity, WEB);
    else if (configured) manage(activity);
    else enterToken(activity);
   }).setNegativeButton(UiText.t(R.string.ui_close), null).show();
 }

 private static void manage(Activity activity) {
  new AlertDialog.Builder(activity).setTitle(UiText.t(R.string.ui_update_access))
   .setItems(new String[]{UiText.t(R.string.ui_replace_access_token), UiText.t(R.string.ui_remove_access_token_from_this_device)}, (d, which) -> {
    if (which == 0) enterToken(activity);
    else run(activity, UiText.t(R.string.ui_removing_access_information), () -> {
     prefs(activity).edit().remove("ciphertext").apply();
     KeyStore ks = store();
     if (ks.containsAlias(KEY)) ks.deleteEntry(KEY);
     return () -> notice(activity, UiText.t(R.string.ui_update_access), UiText.t(R.string.ui_access_token_removed_from_this_device));
    });
   }).setNegativeButton(UiText.t(R.string.ui_close), null).show();
 }

 private static void enterToken(Activity activity) {
  LinearLayout column = new LinearLayout(activity);
  column.setOrientation(LinearLayout.VERTICAL);
  int padding = Math.round(24 * activity.getResources().getDisplayMetrics().density);
  column.setPadding(padding, padding / 2, padding, 0);
  TextView help = new TextView(activity);
  help.setText(UiText.t(R.string.ui_this_private_repository_requires_a_one_time_github_access_setup_e));
  column.addView(help);
  EditText field = new EditText(activity);
  field.setSingleLine(true);
  field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
  field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
  field.setSaveEnabled(false);
  field.setHint(UiText.t(R.string.ui_fine_grained_access_token));
  column.addView(field);
  AlertDialog dialog = new AlertDialog.Builder(activity).setTitle(UiText.t(R.string.ui_private_update_settings))
   .setView(column).setPositiveButton(UiText.t(R.string.ui_connect), null).setNegativeButton(UiText.t(R.string.ui_cancel), null)
   .setNeutralButton(UiText.t(R.string.ui_github_token_settings), (d, i) -> openBrowser(activity, "https://github.com/settings/personal-access-tokens/new")).create();
  dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
  dialog.show();
  dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
   String value = field.getText().toString().trim();
   if (!TOKEN.matcher(value).matches()) { field.setError(UiText.t(R.string.ui_enter_a_fine_grained_token_starting_with_github_pat)); return; }
   field.getText().clear();
   dialog.dismiss();
   run(activity, UiText.t(R.string.ui_checking_github_connection), () -> {
    Release release = fetchLatest(value);
    saveToken(activity, value);
    return () -> offer(activity, release);
   });
  });
 }

 private static void check(Activity activity) {
  run(activity, UiText.t(R.string.ui_checking_latest_version), () -> {
   Release release = fetchLatest(readToken(activity));
   return () -> offer(activity, release);
  });
 }

 private static void offer(Activity activity, Release release) {
  String current = installedVersion(activity);
  try {
   if (compareVersions(release.version, current) <= 0) {
    notice(activity, UiText.t(R.string.ui_check_for_updates), current + UiText.t(R.string.ui_is_the_latest_version));
    return;
   }
  } catch (IOException invalid) {
   notice(activity, UiText.t(R.string.ui_check_for_updates), UiText.t(R.string.ui_couldn_t_check_version_information));
   return;
  }
  new AlertDialog.Builder(activity).setTitle("Tube AIO " + release.version + UiText.t(R.string.ui_update))
   .setMessage(current + " → " + release.version + "\n" + android.text.format.Formatter.formatFileSize(activity, release.size)
    + UiText.t(R.string.ui_ndownload_android_will_separately_ask_to_confirm_installation))
   .setNegativeButton(UiText.t(R.string.ui_later), null).setPositiveButton(UiText.t(R.string.ui_download), (d, i) -> {
    run(activity, UiText.t(R.string.ui_downloading_and_verifying_apk), () -> {
     File ready = download(activity, release, readToken(activity));
     return () -> promptInstall(activity, ready, release.version);
    });
   }).show();
 }

 private static void promptInstall(Activity activity, File ready, String version) {
  new AlertDialog.Builder(activity).setTitle(UiText.t(R.string.ui_update_downloaded))
   .setMessage(version + UiText.t(R.string.ui_apk_hash_and_app_signature_verified))
   .setPositiveButton(UiText.t(R.string.ui_install), (d, i) -> installCached(activity, ready))
   .setNegativeButton(UiText.t(R.string.ui_later), null).show();
 }

 private static void installCached(Activity activity, File ready) {
  run(activity, UiText.t(R.string.ui_verifying_apk), () -> {
   if (!ready.isFile() || ready.length() > APK_LIMIT || !ready.getName().equals(hash(ready) + ".apk")) {
    throw new UpdateError(UiText.t(R.string.ui_the_downloaded_file_is_invalid_download_the_update_again));
   }
   verifyPackage(activity, ready, null);
   return () -> {
    if (!activity.getPackageManager().canRequestPackageInstalls()) {
     new AlertDialog.Builder(activity).setTitle(UiText.t(R.string.ui_installation_permission_required))
      .setMessage(UiText.t(R.string.ui_enable_allow_from_this_source_for_tube_aio_return_to_the_app_and))
      .setPositiveButton(UiText.t(R.string.ui_android_settings), (d, i) -> {
       try {
        activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
         Uri.parse("package:" + activity.getPackageName())));
       } catch (RuntimeException unavailable) { notice(activity, UiText.t(R.string.ui_installation_permission), UiText.t(R.string.ui_check_installation_permission_for_this_source_in_android_settings)); }
      }).setNegativeButton(UiText.t(R.string.ui_cancel), null).show();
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
    notice(activity, UiText.t(R.string.ui_unable_to_install), UiText.t(R.string.ui_couldn_t_open_android_installer_install_directly_from_github_rele));
   };
  });
 }

 private record Release(String version, long assetId, long size, String hash) {}

 private static Release fetchLatest(String token) throws Exception {
  if (!TOKEN.matcher(token).matches()) throw new UpdateError(UiText.t(R.string.ui_set_the_update_access_token_again));
  HttpURLConnection request = connect(URI.create(API + "/releases/latest"), token, "application/vnd.github+json");
  try {
   int code = request.getResponseCode();
   if (code != 200) throw httpError(code);
   JSONObject json;
   try (InputStream in = request.getInputStream()) {
    ByteArrayOutputStream content = new ByteArrayOutputStream();
    byte[] buffer = new byte[8192];
    for (int n; (n = in.read(buffer)) >= 0;) {
     if (content.size() + n > 512 * 1024) throw new UpdateError(UiText.t(R.string.ui_release_information_is_too_large));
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
   throw new UpdateError(UiText.t(R.string.ui_not_an_installable_stable_release));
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
    throw new UpdateError(UiText.t(R.string.ui_the_release_apk_size_or_verification_data_is_invalid));
   }
   selected = new Release(version, id, size, digest.substring(7));
  }
  if (selected == null) throw new UpdateError(UiText.t(R.string.ui_couldn_t_find_this_app_s_apk_in_the_release));
  return selected;
 }

 private static File download(Activity activity, Release release, String token) throws Exception {
  File folder = folder(activity);
  if (!folder.isDirectory() && !folder.mkdirs()) throw new UpdateError(UiText.t(R.string.ui_storage_is_unavailable));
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
     if (total > release.size) throw new UpdateError(UiText.t(R.string.ui_apk_file_size_doesn_t_match_the_release));
     out.write(buffer, 0, n);
     md.update(buffer, 0, n);
    }
   }
   if (total != release.size || !hex(md.digest()).equals(release.hash))
    throw new UpdateError(UiText.t(R.string.ui_apk_failed_the_release_sha_256_check));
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
  throw new UpdateError(UiText.t(R.string.ui_couldn_t_verify_github_s_download_server_url));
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
   if (!"api.github.com".equals(uri.getHost()) || !"https".equals(uri.getScheme())) throw new UpdateError(UiText.t(R.string.ui_couldn_t_verify_the_github_api_url));
   request.setRequestProperty("Authorization", "Bearer " + token);
   request.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
  }
  return request;
 }

 private static IOException httpError(int code) {
  if (code == 401 || code == 403 || code == 404) return new UpdateError(
   UiText.t(R.string.ui_cannot_access_github_release_http) + code + UiText.t(R.string.ui_check_token_expiry_tube_aio_repository_access_and_contents_read_o));
  return new UpdateError(UiText.t(R.string.ui_github_response_error_http) + code + UiText.t(R.string.ui_try_again_shortly));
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
   throw new UpdateError(UiText.t(R.string.ui_app_id_version_or_signature_doesn_t_match_the_installed_tube_aio));
  long currentCode = Build.VERSION.SDK_INT >= 28 ? current.getLongVersionCode() : current.versionCode;
  long updateCode = Build.VERSION.SDK_INT >= 28 ? update.getLongVersionCode() : update.versionCode;
  if (updateCode <= currentCode || compareVersions(update.versionName, current.versionName) <= 0)
   throw new UpdateError(UiText.t(R.string.ui_this_version_is_not_newer_than_the_installed_app));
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
  if (!x.matches() || !y.matches()) throw new UpdateError(UiText.t(R.string.ui_couldn_t_check_version_information));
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
  if (!prefs(context).edit().putString("ciphertext", encoded).commit()) throw new UpdateError(UiText.t(R.string.ui_couldn_t_save_the_token_on_this_device));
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
  } catch (Exception failed) { throw new UpdateError(UiText.t(R.string.ui_couldn_t_read_saved_access_information_reconnect_the_token)); }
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
  if (alive(activity)) new AlertDialog.Builder(activity).setTitle(title).setMessage(message).setPositiveButton(UiText.t(R.string.ui_ok), null).show();
 }
 private static void openBrowser(Activity activity, String url) {
  try { activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
  catch (RuntimeException unavailable) { notice(activity, "GitHub", UiText.t(R.string.ui_couldn_t_open_browser)); }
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
     ? failure.getMessage() : UiText.t(R.string.ui_check_github_connection_available_storage_or_android_app_verifica);
    done = () -> notice(activity, UiText.t(R.string.ui_unable_to_update), message);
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
