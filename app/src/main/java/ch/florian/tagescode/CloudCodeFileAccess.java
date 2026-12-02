package ch.florian.tagescode;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;

final class CloudCodeFileAccess {
    static final int REQUEST_CLOUD_CODE_FILE = 2002;
    private static final String KEY_URI = "cloud_code_file_uri";
    private static final long[] OPEN_RETRY_DELAYS_MILLIS = {1_000L, 3_000L};

    private CloudCodeFileAccess() { }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("tagescode_cloud_storage", Context.MODE_PRIVATE);
    }

    static boolean hasSavedFile(Context context) {
        // An offline provider must not cause the selection to be forgotten.
        return preferences(context).contains(KEY_URI);
    }

    static Intent createFilePickerIntent() {
        return new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/plain")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
    }

    static boolean saveFileAccess(Context context, Intent data) {
        if (data == null || data.getData() == null
                || (data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) == 0) return false;
        Uri uri = data.getData();
        try {
            context.getContentResolver().takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            String oldUri = preferences(context).getString(KEY_URI, null);
            preferences(context).edit().putString(KEY_URI, uri.toString()).remove("display_name").apply();
            if (oldUri != null && !oldUri.equals(uri.toString())) {
                try {
                    context.getContentResolver().releasePersistableUriPermission(
                            Uri.parse(oldUri), Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (SecurityException ignored) { }
            }
            DiagnosticLog.record(context,"TXT-Datei neu ausgewählt; dauerhafter Lesezugriff gespeichert");
            return true;
        } catch (SecurityException | IllegalArgumentException exception) {
            return false;
        }
    }

    static String savedDisplayName(Context context) {
        return hasSavedFile(context) ? preferences(context).getString("display_name", "Gespeicherte TXT-Datei") : "Keine Datei ausgewählt";
    }

    /** Called only by the background importer, never while opening a dialog. */
    static void cacheDisplayName(Context context) {
        String value=preferences(context).getString(KEY_URI,null);
        if(value==null || preferences(context).contains("display_name")) return;
        try(android.database.Cursor cursor=context.getContentResolver().query(Uri.parse(value),
                new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if(cursor!=null && cursor.moveToFirst() && value.equals(preferences(context).getString(KEY_URI,null))) {
                String name=cursor.getString(0);
                if(name!=null && !name.isEmpty()) preferences(context).edit().putString("display_name",name).apply();
            }
        } catch(RuntimeException ignored) { }
    }

    static String permissionDiagnostic(Context context) {
        String value=preferences(context).getString(KEY_URI,null);
        if(value==null)return "Keine Datei gewählt";
        try {
            Uri selected=Uri.parse(value);
            for(android.content.UriPermission permission:context.getContentResolver().getPersistedUriPermissions())
                if(selected.equals(permission.getUri()) && permission.isReadPermission())return "Dauerhafte Leseberechtigung vorhanden";
            return "Keine dauerhafte Leseberechtigung gefunden";
        } catch(RuntimeException ignored){return "Berechtigung nicht prüfbar";}
    }

    static OpenedCodeFile openCodeFile(Context context) throws IOException {
        String value = preferences(context).getString(KEY_URI, null);
        if (value == null) return null;

        ContentResolver resolver = context.getContentResolver();
        Uri uri = Uri.parse(value);
        refreshProvider(context, resolver, uri);

        for (int attempt = 0; ; attempt++) {
            checkInterrupted();
            IOException unavailable;
            try {
                InputStream input = resolver.openInputStream(uri);
                if (input != null) return new OpenedCodeFile(input, attempt + 1);
                unavailable = new ProviderStreamUnavailableException();
            } catch (FileNotFoundException exception) {
                unavailable = exception;
            }

            if (attempt == OPEN_RETRY_DELAYS_MILLIS.length) throw unavailable;
            long delay = OPEN_RETRY_DELAYS_MILLIS[attempt];
            DiagnosticLog.record(context, ImportDiagnostics.describe("Datei öffnen", unavailable)
                    + " | Versuch " + (attempt + 1) + " von " + (OPEN_RETRY_DELAYS_MILLIS.length + 1)
                    + " | Nächster Versuch in " + delay / 1000 + " s");
            try {
                Thread.sleep(delay);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new InterruptedIOException("Dateiprüfung abgebrochen");
            }
            if (!value.equals(preferences(context).getString(KEY_URI, null))) {
                throw new IOException("Dateiauswahl geändert");
            }
        }
    }

    private static void refreshProvider(Context context, ContentResolver resolver, Uri uri)
            throws InterruptedIOException {
        checkInterrupted();
        try {
            boolean refreshed = resolver.refresh(uri, null, null);
            DiagnosticLog.record(context, refreshed
                    ? "Anbieter aktualisieren: Anbieter meldet erfolgreiche Aktualisierung"
                    : "Anbieter aktualisieren: Anbieter bestätigt keine Aktualisierung");
        } catch (RuntimeException exception) {
            // A provider can reject refresh and still allow reading the file.
            DiagnosticLog.record(context, ImportDiagnostics.describe("Anbieter aktualisieren", exception));
        }
    }

    private static void checkInterrupted() throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedIOException("Dateiprüfung abgebrochen");
        }
    }

    static final class ProviderStreamUnavailableException extends IOException { }

    record OpenedCodeFile(InputStream stream, int attempts) { }
}
