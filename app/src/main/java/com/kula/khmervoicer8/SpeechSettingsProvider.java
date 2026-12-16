package com.kula.khmervoicer8;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

/**
 * Main-process bridge for settings consumed by the isolated Android TTS process.
 * SharedPreferences are not reliably coherent across processes; a provider call
 * executes in the app process and returns the latest user-selected speech rate.
 */
public final class SpeechSettingsProvider extends ContentProvider {
    public static final String AUTHORITY = "com.kula.khmervoicer8.settings";
    public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY);
    public static final String METHOD_GET_SPEECH_RATE = "getSpeechRatePercent";

    @Override public boolean onCreate() { return true; }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        if (METHOD_GET_SPEECH_RATE.equals(method)) {
            int rate = 100;
            if (getContext() != null) {
                rate = getContext().getSharedPreferences("khmer_tts_settings", 0)
                        .getInt("speech_rate_percent", 100);
            }
            Bundle result = new Bundle();
            result.putInt("speech_rate_percent", Math.max(50, Math.min(200, rate)));
            return result;
        }
        return super.call(method, arg, extras);
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection,
                                  String[] selectionArgs, String sortOrder) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("Read-only settings provider");
    }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read-only settings provider");
    }
    @Override public int update(Uri uri, ContentValues values, String selection,
                                String[] selectionArgs) {
        throw new UnsupportedOperationException("Read-only settings provider");
    }
}
