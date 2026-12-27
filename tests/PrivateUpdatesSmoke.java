import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URI;
import org.json.JSONArray;
import org.json.JSONObject;

/** JVM smoke for the OTA parser/policy; does not perform network I/O or use a token. */
public final class PrivateUpdatesSmoke {
 private static final String HASH = "1".repeat(64);
 private static final String CANDIDATE = "TubeAIO-0.27.0-test.apk";
 private static int checks;

 public static void main(String[] args) throws Exception {
  Class<?> updater = Class.forName("com.tubeaio.personal.PrivateUpdates");
  Method version = method(updater, "compareVersions", String.class, String.class);
  Method redirect = method(updater, "checkedRedirect", String.class);
  Method parser = method(updater, "parseRelease", JSONObject.class);
  pass((int) version.invoke(null, "v0.27.0", "0.26.0") > 0);
  pass((int) version.invoke(null, "0.9.10", "0.10.0") < 0);
  pass((int) version.invoke(null, "0.26.0", "v0.26.0") == 0);
  pass((int) version.invoke(null, "1.0.1", "1.0.0") > 0);
  pass((int) version.invoke(null, "v1.0.16", "1.0.15") > 0);
  pass(parser.invoke(null,new JSONObject().put("tag_name","v1.0.16").put("assets",new JSONArray().put(asset("TubeAIO-1.0.16-test.apk","sha256:"+HASH,77842097))))!=null);
  pass(parser.invoke(null,new JSONObject().put("tag_name","v1.0.1").put("assets",new JSONArray().put(asset("TubeAIO-1.0.1-test.apk","sha256:"+HASH,77769913))))!=null);
  reject(version, "0.26.0-test", "0.26.0");
  pass(((URI) redirect.invoke(null, "https://release-assets.githubusercontent.com/assets?sig=synthetic")).getHost()
   .equals("release-assets.githubusercontent.com"));
  pass(((URI) redirect.invoke(null, "https://objects.githubusercontent.com/assets/1")).getHost()
   .equals("objects.githubusercontent.com"));
  reject(redirect, "http://release-assets.githubusercontent.com/assets");
  reject(redirect, "https://release-assets.githubusercontent.com.example.org/assets");
  reject(redirect, "https://release-assets.githubusercontent.com:444/assets");
  reject(redirect, "https://user@release-assets.githubusercontent.com/assets");
  reject(redirect, "/assets");
  pass(parser.invoke(null, release(asset(CANDIDATE, "sha256:" + HASH, 100))) != null);
  reject(parser, release(asset("TubeAIO-0.25.0-test.apk", "sha256:" + HASH, 100)));
  reject(parser, release(asset(CANDIDATE, null, 100)));
  reject(parser, release(asset(CANDIDATE, "sha256:" + HASH, 0)));
  reject(parser, release(asset(CANDIDATE, "sha256:" + HASH, 128L * 1024 * 1024 + 1)));
  reject(parser, release(asset(CANDIDATE, "sha256:" + HASH, 100)).put("draft", true));
  reject(parser, release(asset(CANDIDATE, "sha256:" + HASH, 100)).put("prerelease", true));
  JSONObject duplicate = release(asset(CANDIDATE, "sha256:" + HASH, 100));
  duplicate.getJSONArray("assets").put(asset(CANDIDATE, "sha256:" + HASH, 100));
  reject(parser, duplicate);
  System.out.println("PrivateUpdates policy smoke: " + checks + " passed");
 }

 private static JSONObject asset(String file, String digest, long size) {
  return new JSONObject().put("id", 42).put("name", file).put("digest", digest).put("size", size);
 }
 private static JSONObject release(JSONObject asset) {
  return new JSONObject().put("tag_name", "v0.27.0").put("assets", new JSONArray().put(asset));
 }
 private static Method method(Class<?> type, String name, Class<?>... params) throws Exception {
  Method method = type.getDeclaredMethod(name, params);
  method.setAccessible(true);
  return method;
 }
 private static void pass(boolean condition) {
  if (!condition) throw new AssertionError("check " + checks);
  checks++;
 }
 private static void reject(Method method, Object... args) throws Exception {
  try {
   method.invoke(null, args);
   throw new AssertionError("unsafe input accepted by " + method.getName());
  } catch (InvocationTargetException e) { pass(e.getCause() instanceof IOException); }
 }
}
