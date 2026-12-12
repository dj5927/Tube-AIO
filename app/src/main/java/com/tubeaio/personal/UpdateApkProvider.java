package com.tubeaio.personal;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

/** Non-exported provider, allowing an explicitly granted read of one verified cache APK. */
public final class UpdateApkProvider extends ContentProvider {
 @Override public boolean onCreate() { return true; }
 @Override public String getType(Uri uri) { return "application/vnd.android.package-archive"; }
 @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
  if (!"r".equals(mode)) throw new FileNotFoundException();
  File file = resolve(uri);
  if (file == null || !file.isFile()) throw new FileNotFoundException();
  return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
 }
 @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sortOrder) {
  File file = resolve(uri);
  if (file == null || !file.isFile()) return null;
  String[] columns = projection == null ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : projection;
  MatrixCursor cursor = new MatrixCursor(columns, 1);
  Object[] row = new Object[columns.length];
  for (int i = 0; i < columns.length; i++) {
   if (OpenableColumns.DISPLAY_NAME.equals(columns[i])) row[i] = "TubeAIO-update.apk";
   else if (OpenableColumns.SIZE.equals(columns[i])) row[i] = file.length();
  }
  cursor.addRow(row);
  return cursor;
 }
 private File resolve(Uri uri) {
  if (uri.getPathSegments().size() != 1 || getContext() == null) return null;
  String name = uri.getLastPathSegment();
  return name != null && name.matches("[0-9a-f]{64}\\.apk") ? new File(PrivateUpdates.folder(getContext()), name) : null;
 }
 @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
 @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
 @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
