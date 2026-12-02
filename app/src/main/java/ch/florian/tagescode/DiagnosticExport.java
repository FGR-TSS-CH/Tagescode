package ch.florian.tagescode;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

final class DiagnosticExport {
    static final int FILE_REQUEST = 2010;
    static final int FOLDER_REQUEST = 2011;
    private static final String FOLDER_KEY = "export_folder";
    private static final int ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private static final Uri VIDEOJET = DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents", "primary:DCIM/Videojet");
    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss", Locale.ROOT);
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor();

    private DiagnosticExport() { }

    static Intent chooseFolder() {
        return new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(ACCESS | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                        | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
                .putExtra(DocumentsContract.EXTRA_INITIAL_URI, VIDEOJET);
    }

    static Intent chooseFile() {
        return new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TITLE, fileName());
    }

    static boolean saveFolder(Context context, Intent result) {
        if (result == null || result.getData() == null || (result.getFlags() & ACCESS) != ACCESS) {
            return false;
        }
        Uri uri = result.getData();
        try {
            if (!VIDEOJET.getAuthority().equals(uri.getAuthority()) || !DocumentsContract.isTreeUri(uri)
                    || !DocumentsContract.getDocumentId(VIDEOJET).equals(DocumentsContract.getTreeDocumentId(uri))) {
                return false;
            }
            context.getContentResolver().takePersistableUriPermission(uri, ACCESS);
            preferences(context).edit().putString(FOLDER_KEY, uri.toString()).apply();
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    static boolean hasFolder(Context context) {
        return preferences(context).contains(FOLDER_KEY);
    }

    static void saveAfterFileIssue(Context context) {
        if (hasFolder(context)) saveToFolder(context, null);
    }

    static void saveToFolder(Context context, java.util.function.Consumer<Boolean> done) {
        enqueue(context, null, done);
    }

    static void saveToDocument(Context context, Uri destination, java.util.function.Consumer<Boolean> done) {
        enqueue(context, destination, done);
    }

    private static void enqueue(Context context, Uri document, java.util.function.Consumer<Boolean> done) {
        Context app = context.getApplicationContext();
        String folder = preferences(app).getString(FOLDER_KEY, null);
        String name = fileName();
        String report = DiagnosticLog.report(app);
        WRITER.execute(() -> {
            boolean saved = false;
            Uri destination = document;
            try {
                if (destination == null && folder != null) {
                    Uri tree = Uri.parse(folder);
                    Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
                    destination = DocumentsContract.createDocument(app.getContentResolver(), parent, "text/plain", name);
                }
                if (destination == null) throw new IOException("Kein Exportziel verfügbar");
                try (OutputStream output = app.getContentResolver().openOutputStream(destination, "wt")) {
                    if (output == null) throw new IOException("Kein Datenstrom verfügbar");
                    output.write(report.getBytes(StandardCharsets.UTF_8));
                }
                saved = true;
            } catch (IOException | RuntimeException exception) {
                DiagnosticLog.record(app, ImportDiagnostics.describe("Fehlerprotokoll speichern", exception));
                if (document == null && destination != null) {
                    try { DocumentsContract.deleteDocument(app.getContentResolver(), destination); }
                    catch (IOException | RuntimeException ignored) { }
                }
            }
            if (done != null) done.accept(saved);
        });
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("diagnostic_log", Context.MODE_PRIVATE);
    }

    private static String fileName() {
        return "Tagescode-Fehlerprotokoll-" + LocalDateTime.now().format(TIMESTAMP) + ".txt";
    }
}
