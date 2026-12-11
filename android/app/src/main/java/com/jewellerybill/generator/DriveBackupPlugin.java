package com.jewellerybill.generator;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintJob;
import android.print.PrintManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.core.content.FileProvider;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import androidx.activity.result.ActivityResult;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/** Drive access is limited to the folder the user explicitly selects in Android's picker. */
@CapacitorPlugin(name = "DriveBackup")
public class DriveBackupPlugin extends Plugin {

    private static final String PREFS = "jbg_drive_sync";
    private static final String TREE_KEY = "folder_uri";
    private static final String SYNC_FILE = "jewellery-bill-autosync.json";
    private final Handler printHandler = new Handler(Looper.getMainLooper());
    private WebView activePrintWebView;
    private PrintJob activePrintJob;

    @PluginMethod
    public void connectDrive(PluginCall call) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        startActivityForResult(call, intent, "connectDriveResult");
    }

    @ActivityCallback
    private void connectDriveResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null || result.getData().getData() == null) {
            call.reject("Drive folder selection cancelled");
            return;
        }
        Uri treeUri = result.getData().getData();
        int access = result.getData().getFlags()
            & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            getContext().getContentResolver().takePersistableUriPermission(treeUri, access);
            android.content.SharedPreferences prefs = getContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String previous = prefs.getString(TREE_KEY, null);
            int previousFlags = prefs.getInt("access_flags", 0);
            if (previous != null && !previous.equals(treeUri.toString())) {
                try {
                    getContext().getContentResolver().releasePersistableUriPermission(Uri.parse(previous), previousFlags);
                } catch (Exception ignored) {
                    // The old folder permission may have already been revoked.
                }
            }
            prefs.edit().putString(TREE_KEY, treeUri.toString()).putInt("access_flags", access).apply();
            JSObject response = new JSObject();
            response.put("connected", true);
            response.put("folder", displayName(treeUri));
            call.resolve(response);
        } catch (Exception e) {
            call.reject("Could not keep access to this folder. Choose a Drive folder again.", e);
        }
    }

    @PluginMethod
    public void getSyncStatus(PluginCall call) {
        Uri folder = getConnectedFolder();
        JSObject response = new JSObject();
        response.put("connected", folder != null);
        response.put("folder", folder == null ? "" : displayName(folder));
        call.resolve(response);
    }

    @PluginMethod
    public void disconnectDrive(PluginCall call) {
        android.content.SharedPreferences prefs = getContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String saved = prefs.getString(TREE_KEY, null);
        int flags = prefs.getInt("access_flags", Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        if (saved != null) {
            try {
                getContext().getContentResolver().releasePersistableUriPermission(Uri.parse(saved), flags);
            } catch (Exception ignored) {
                // The user may already have revoked access in Android settings.
            }
        }
        prefs.edit().remove(TREE_KEY).remove("access_flags").apply();
        call.resolve(new JSObject());
    }

    @PluginMethod
    public void readSyncBackup(PluginCall call) {
        Uri folder = getConnectedFolder();
        if (folder == null) {
            call.reject("Connect a Drive folder first");
            return;
        }
        try {
            Uri file = findSyncFile(folder);
            JSObject response = new JSObject();
            response.put("exists", file != null);
            if (file != null) {
                try (InputStream input = getContext().getContentResolver().openInputStream(file);
                     ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                    if (input == null) throw new IllegalStateException("Could not open the sync backup");
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                    response.put("json", output.toString(StandardCharsets.UTF_8.name()));
                }
            }
            call.resolve(response);
        } catch (Exception e) {
            call.reject("Could not read the Drive backup: " + e.getMessage(), e);
        }
    }

    @PluginMethod
    public void uploadSyncBackup(PluginCall call) {
        Uri folder = getConnectedFolder();
        if (folder == null) {
            call.reject("Connect a Drive folder first");
            return;
        }
        String json = call.getString("json");
        if (json == null) {
            call.reject("No backup data was provided");
            return;
        }
        try {
            Uri file = findSyncFile(folder);
            if (file == null) {
                String treeDocumentId = DocumentsContract.getTreeDocumentId(folder);
                Uri directory = DocumentsContract.buildDocumentUriUsingTree(folder, treeDocumentId);
                file = DocumentsContract.createDocument(
                    getContext().getContentResolver(), directory, "application/json", SYNC_FILE);
            }
            if (file == null) throw new IllegalStateException("The selected provider could not create a backup file");
            try (OutputStream output = getContext().getContentResolver().openOutputStream(file, "wt")) {
                if (output == null) throw new IllegalStateException("Could not write the backup file");
                output.write(json.getBytes(StandardCharsets.UTF_8));
                output.flush();
            }
            JSObject response = new JSObject();
            response.put("name", SYNC_FILE);
            response.put("syncedAt", System.currentTimeMillis());
            call.resolve(response);
        } catch (Exception e) {
            call.reject("Drive sync failed: " + e.getMessage(), e);
        }
    }

    private Uri getConnectedFolder() {
        String value = getContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(TREE_KEY, null);
        return value == null ? null : Uri.parse(value);
    }

    private Uri findSyncFile(Uri treeUri) {
        String rootId = DocumentsContract.getTreeDocumentId(treeUri);
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootId);
        String[] projection = { DocumentsContract.Document.COLUMN_DOCUMENT_ID, OpenableColumns.DISPLAY_NAME };
        try (Cursor cursor = getContext().getContentResolver().query(children, projection, null, null, null)) {
            if (cursor == null) return null;
            int idIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID);
            int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
            while (cursor.moveToNext()) {
                if (nameIndex >= 0 && SYNC_FILE.equals(cursor.getString(nameIndex))) {
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(idIndex));
                }
            }
        }
        return null;
    }

    @PluginMethod
    public void saveBackup(PluginCall call) {
        String filename = call.getString("filename");
        if (filename == null || filename.isEmpty()) filename = "jewellery-bills-backup.json";
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, filename);
        startActivityForResult(call, intent, "saveBackupResult");
    }

    @ActivityCallback
    private void saveBackupResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null || result.getData().getData() == null) {
            call.reject("Backup cancelled");
            return;
        }
        Uri uri = result.getData().getData();
        try {
            String json = call.getString("json");
            if (json == null) json = "{}";
            try (OutputStream output = getContext().getContentResolver().openOutputStream(uri)) {
                if (output == null) throw new IllegalStateException("Could not open the selected location");
                output.write(json.getBytes(StandardCharsets.UTF_8));
                output.flush();
            }
            JSObject response = new JSObject();
            response.put("name", displayName(uri));
            call.resolve(response);
        } catch (Exception e) {
            call.reject("Could not save backup: " + e.getMessage(), e);
        }
    }

    @PluginMethod
    public void openBackup(PluginCall call) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(call, intent, "openBackupResult");
    }

    @ActivityCallback
    private void openBackupResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null || result.getData().getData() == null) {
            call.reject("Restore cancelled");
            return;
        }
        Uri uri = result.getData().getData();
        try (InputStream input = getContext().getContentResolver().openInputStream(uri);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (input == null) throw new IllegalStateException("Could not read the selected file");
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            JSObject response = new JSObject();
            response.put("json", output.toString(StandardCharsets.UTF_8.name()));
            response.put("name", displayName(uri));
            call.resolve(response);
        } catch (Exception e) {
            call.reject("Could not read backup: " + e.getMessage(), e);
        }
    }

    @PluginMethod
    public void printInvoice(PluginCall call) {
        String html = call.getString("html");
        String jobName = call.getString("jobName");
        String paper = call.getString("paper");
        if (html == null || html.isEmpty()) {
            call.reject("No invoice content was provided");
            return;
        }
        if (jobName == null || jobName.trim().isEmpty()) jobName = "Jewellery invoice";
        final String document = html;
        final String safeJobName = jobName.replaceAll("[^A-Za-z0-9 ._-]", "_");
        final String paperSize = paper == null ? "a4" : paper;
        getActivity().runOnUiThread(() -> startSystemPrint(call, document, safeJobName, paperSize));
    }

    private void startSystemPrint(PluginCall call, String html, String jobName, String paper) {
        if (activePrintJob != null && !activePrintJob.isCompleted()
                && !activePrintJob.isCancelled() && !activePrintJob.isFailed()) {
            call.reject("A print job is already open");
            return;
        }
        releasePrintWebView(activePrintWebView);
        activePrintWebView = null;
        activePrintJob = null;

        WebView webView = new WebView(getContext());
        webView.getSettings().setJavaScriptEnabled(false);
        webView.setBackgroundColor(Color.WHITE);
        webView.setAlpha(0.01f);
        webView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(900, 1200);
        ViewGroup content = getActivity().findViewById(android.R.id.content);
        content.addView(webView, params);
        activePrintWebView = webView;

        webView.setWebViewClient(new WebViewClient() {
            private boolean submitted;

            @Override
            public void onPageFinished(WebView view, String url) {
                if (submitted) return;
                submitted = true;
                try {
                    PrintManager printManager = (PrintManager) getActivity().getSystemService(Context.PRINT_SERVICE);
                    if (printManager == null) throw new IllegalStateException("Android printing is unavailable on this device");
                    PrintDocumentAdapter adapter = view.createPrintDocumentAdapter(jobName);
                    PrintAttributes attributes = new PrintAttributes.Builder()
                        .setMediaSize(printMediaSize(paper))
                        .setResolution(new PrintAttributes.Resolution("invoice", "Invoice", 300, 300))
                        .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                        .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                        .build();
                    activePrintJob = printManager.print(jobName, adapter, attributes);
                    JSObject response = new JSObject();
                    response.put("jobName", jobName);
                    call.resolve(response);
                    monitorPrintJob(activePrintJob, view);
                } catch (Exception e) {
                    releasePrintWebView(view);
                    if (activePrintWebView == view) activePrintWebView = null;
                    call.reject("Could not open Android printer selection: " + e.getMessage(), e);
                }
            }
        });
        webView.loadDataWithBaseURL("https://localhost/", html, "text/html", "UTF-8", null);
    }

    private PrintAttributes.MediaSize printMediaSize(String paper) {
        if ("a5".equals(paper)) return PrintAttributes.MediaSize.ISO_A5;
        if ("letter".equals(paper)) return PrintAttributes.MediaSize.NA_LETTER;
        if ("thermal".equals(paper)) {
            return new PrintAttributes.MediaSize("jbg_thermal", "80 mm thermal", 3150, 11693);
        }
        return PrintAttributes.MediaSize.ISO_A4;
    }

    private void monitorPrintJob(PrintJob job, WebView webView) {
        printHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (webView != activePrintWebView) return;
                if (job.isCompleted() || job.isCancelled() || job.isFailed()) {
                    releasePrintWebView(webView);
                    activePrintWebView = null;
                    activePrintJob = null;
                } else {
                    printHandler.postDelayed(this, 1000);
                }
            }
        }, 1000);
    }

    private void releasePrintWebView(WebView webView) {
        if (webView == null) return;
        if (webView.getParent() instanceof ViewGroup) {
            ((ViewGroup) webView.getParent()).removeView(webView);
        }
        webView.stopLoading();
        webView.destroy();
    }

    @PluginMethod
    public void sharePdf(PluginCall call) {
        String base64 = call.getString("base64");
        String filename = call.getString("filename");
        if (base64 == null || base64.isEmpty()) {
            call.reject("No PDF data was provided");
            return;
        }
        if (filename == null || filename.isEmpty()) filename = "invoice.pdf";
        final String safeName = filename.replaceAll("[^A-Za-z0-9._-]", "_");
        try {
            byte[] pdfBytes = Base64.decode(base64, Base64.DEFAULT);
            if (pdfBytes.length < 5 || pdfBytes[0] != '%' || pdfBytes[1] != 'P' || pdfBytes[2] != 'D' || pdfBytes[3] != 'F' || pdfBytes[4] != '-') {
                throw new IllegalArgumentException("The generated file is not a valid PDF");
            }
            File pdfFile = new File(getContext().getCacheDir(), safeName);
            try (FileOutputStream output = new FileOutputStream(pdfFile)) {
                output.write(pdfBytes);
                output.flush();
            }
            sendPdf(call, pdfFile, safeName);
        } catch (Exception e) {
            call.reject("Could not share invoice PDF: " + e.getMessage(), e);
        }
    }

    private void sendPdf(PluginCall call, File pdfFile, String filename) {
        try {
            Uri uri = FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", pdfFile);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("application/pdf");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.setClipData(ClipData.newUri(getContext().getContentResolver(), "Invoice PDF", uri));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getActivity().startActivity(Intent.createChooser(send, "Send invoice PDF"));
            JSObject response = new JSObject();
            response.put("filename", filename);
            call.resolve(response);
        } catch (Exception e) {
            call.reject("Could not share invoice PDF: " + e.getMessage(), e);
        }
    }

    private String displayName(Uri uri) {
        try (Cursor cursor = getContext().getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return cursor.getString(index);
            }
        } catch (Exception ignored) {
            // Some document providers do not expose a display name.
        }
        return uri.getLastPathSegment() == null ? "backup.json" : uri.getLastPathSegment();
    }
}
