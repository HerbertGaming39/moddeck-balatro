package dev.moddeck.balatro;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.provider.DocumentsContract;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Folder access through the Storage Access Framework.
 *
 * Android 11+ forbids writing into another app's Android/data folder by path: all-files
 * access does not cover it and the document picker refuses to grant it from the root.
 * The one rootless route is a folder the user grants with ACTION_OPEN_DOCUMENT_TREE,
 * started inside the game folder, which the system then lets them confirm. Everything
 * here works on that granted tree URI.
 */
final class Storage {

    private static final String PREFS = "moddeck";
    private static final String KEY_TREE = "mods_tree";
    private static final String EXTERNAL_AUTHORITY = "com.android.externalstorage.documents";
    private static final String EXTRA_INITIAL_URI = "android.provider.extra.INITIAL_URI";

    private static final String[] CHILD_PROJECTION = {
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
    };

    private Storage() {
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ------------------------------------------------------------------ picker

    /**
     * Folder picker aimed at the game folder, so the user lands in Android/data instead of
     * having to navigate there by hand (the root of that tree is hidden otherwise).
     */
    static Intent picker(Context context, String startPath) {
        Intent intent = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                StorageManager manager = (StorageManager) context.getSystemService(Context.STORAGE_SERVICE);
                if (manager != null) {
                    intent = manager.getPrimaryStorageVolume().createOpenDocumentTreeIntent();
                }
            } catch (Exception error) {
                Logs.e("storage", "volume picker unavailable", error);
            }
        }
        if (intent == null) intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            intent.putExtra("android.content.extra.SHOW_ADVANCED", true);
        } catch (Exception ignored) {
            // cosmetic only
        }

        String documentId = documentId(startPath);
        if (documentId != null) {
            try {
                intent.putExtra(EXTRA_INITIAL_URI,
                    DocumentsContract.buildDocumentUri(EXTERNAL_AUTHORITY, documentId));
            } catch (Exception error) {
                Logs.e("storage", "could not aim the picker at " + startPath, error);
            }
        }
        Logs.d("storage", "opening folder picker at " + startPath);
        return intent;
    }

    /** "primary:Android/data/<pkg>/files/save" for a path on the primary volume. */
    static String documentId(String path) {
        if (path == null || path.length() == 0) return null;
        String root = Environment.getExternalStorageDirectory().getAbsolutePath();
        if (!path.startsWith(root)) return null;
        String relative = path.substring(root.length());
        while (relative.startsWith("/")) relative = relative.substring(1);
        if (relative.length() == 0) return null;
        return "primary:" + relative;
    }

    /** Keeps the folder permission the picker returned. */
    static Uri accept(Context context, Intent data) {
        if (data == null || data.getData() == null) return null;
        Uri tree = data.getData();
        int flags = data.getFlags()
            & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        if ((flags & Intent.FLAG_GRANT_READ_URI_PERMISSION) == 0) {
            flags |= Intent.FLAG_GRANT_READ_URI_PERMISSION;
        }
        try {
            context.getContentResolver().takePersistableUriPermission(tree, flags);
        } catch (Exception error) {
            Logs.e("storage", "could not keep the folder permission", error);
        }
        prefs(context).edit().putString(KEY_TREE, tree.toString()).apply();
        Logs.d("storage", "folder granted " + label(tree) + " flags=" + flags);
        return tree;
    }

    static void clear(Context context) {
        String saved = prefs(context).getString(KEY_TREE, null);
        if (saved != null && saved.length() > 0) {
            try {
                context.getContentResolver().releasePersistableUriPermission(Uri.parse(saved),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Exception error) {
                Logs.e("storage", "could not release the folder permission", error);
            }
        }
        prefs(context).edit().remove(KEY_TREE).apply();
        Logs.d("storage", "folder permission cleared");
    }

    /** The granted folder, or null when nothing is granted (or the grant was revoked). */
    static Uri tree(Context context) {
        String saved = prefs(context).getString(KEY_TREE, null);
        if (saved == null || saved.length() == 0) return null;
        Uri uri;
        try {
            uri = Uri.parse(saved);
        } catch (Exception error) {
            return null;
        }
        try {
            ContentResolver resolver = context.getContentResolver();
            for (UriPermission held : resolver.getPersistedUriPermissions()) {
                if (held.getUri().equals(uri) && held.isReadPermission()) return uri;
            }
        } catch (Exception error) {
            Logs.e("storage", "could not read folder permissions", error);
            return uri;
        }
        Logs.d("storage", "folder permission for " + saved + " is gone");
        return null;
    }

    /** "/Android/data/systems.shorty.lmm.mmbalatro2/files/save" for a granted tree. */
    static String label(Uri tree) {
        if (tree == null) return "";
        try {
            String documentId = DocumentsContract.getTreeDocumentId(tree);
            int colon = documentId.indexOf(':');
            String path = colon < 0 ? documentId : documentId.substring(colon + 1);
            return "/" + path;
        } catch (Exception error) {
            return tree.toString();
        }
    }

    // ------------------------------------------------------------ documents

    static Uri document(Context context, Uri tree) {
        return DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
    }

    static Uri child(Context context, Uri tree, Uri parent, String name) {
        if (parent == null || name == null) return null;
        Cursor cursor = null;
        try {
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree,
                DocumentsContract.getDocumentId(parent));
            cursor = context.getContentResolver().query(children, CHILD_PROJECTION, null, null, null);
            while (cursor != null && cursor.moveToNext()) {
                String display = cursor.getString(0);
                if (name.equals(display)) {
                    return DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(1));
                }
            }
        } catch (Exception error) {
            Logs.e("storage", "cannot look up " + name, error);
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Exception ignored) {
                    // nothing to do
                }
            }
        }
        return null;
    }

    static List<Uri> children(Context context, Uri tree, Uri parent) {
        List<Uri> found = new ArrayList<Uri>();
        if (parent == null) return found;
        Cursor cursor = null;
        try {
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree,
                DocumentsContract.getDocumentId(parent));
            cursor = context.getContentResolver().query(children, CHILD_PROJECTION, null, null, null);
            while (cursor != null && cursor.moveToNext()) {
                found.add(DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(1)));
            }
        } catch (Exception error) {
            Logs.e("storage", "cannot list a folder", error);
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Exception ignored) {
                    // nothing to do
                }
            }
        }
        return found;
    }

    static boolean isDirectory(Context context, Uri document) {
        Cursor cursor = null;
        try {
            cursor = context.getContentResolver().query(document,
                new String[]{DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                return DocumentsContract.Document.MIME_TYPE_DIR.equals(cursor.getString(0));
            }
        } catch (Exception error) {
            Logs.e("storage", "cannot read a document type", error);
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Exception ignored) {
                    // nothing to do
                }
            }
        }
        return false;
    }

    static Uri directory(Context context, Uri tree, Uri parent, String name) throws IOException {
        Uri found = child(context, tree, parent, name);
        if (found != null) {
            if (!isDirectory(context, found)) {
                throw new IOException(name + " already exists and is a file, not a folder");
            }
            return found;
        }
        Uri created;
        try {
            created = DocumentsContract.createDocument(context.getContentResolver(), parent,
                DocumentsContract.Document.MIME_TYPE_DIR, name);
        } catch (Exception error) {
            throw new IOException("Could not create the folder " + name + " (" + message(error) + ")");
        }
        if (created == null) {
            throw new IOException("Could not create the folder " + name + " — the granted folder may be read-only");
        }
        return created;
    }

    static void writeFile(Context context, Uri tree, Uri parent, String name, byte[] data) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        Uri existing = child(context, tree, parent, name);
        if (existing != null) {
            try {
                DocumentsContract.deleteDocument(resolver, existing);
            } catch (Exception error) {
                Logs.e("storage", "could not replace " + name, error);
            }
        }
        Uri file;
        try {
            file = DocumentsContract.createDocument(resolver, parent, mime(name), name);
        } catch (Exception error) {
            throw new IOException("Could not create " + name + " (" + message(error) + ")");
        }
        if (file == null) {
            throw new IOException("Could not create " + name + " — the granted folder may be read-only");
        }
        OutputStream out = null;
        try {
            out = resolver.openOutputStream(file, "wt");
            if (out == null) out = resolver.openOutputStream(file);
            if (out == null) throw new IOException("Could not open " + name + " for writing");
            out.write(data);
            try {
                out.flush();
            } catch (Exception ignored) {
                // providers without buffering
            }
        } catch (IOException error) {
            throw error;
        } catch (Exception error) {
            throw new IOException("Could not write " + name + " (" + message(error) + ")");
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (Exception ignored) {
                    // nothing to do
                }
            }
        }
    }

    static List<String> folders(Context context, Uri tree, Uri parent) {
        List<String> names = new ArrayList<String>();
        if (parent == null) return names;
        Cursor cursor = null;
        try {
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree,
                DocumentsContract.getDocumentId(parent));
            cursor = context.getContentResolver().query(children, CHILD_PROJECTION, null, null, null);
            while (cursor != null && cursor.moveToNext()) {
                String name = cursor.getString(0);
                String mime = cursor.getString(2);
                if (name == null || name.startsWith(".")) continue;
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) names.add(name);
            }
        } catch (Exception error) {
            Logs.e("storage", "cannot list folders", error);
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Exception ignored) {
                    // nothing to do
                }
            }
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    static int countFiles(Context context, Uri tree, Uri folder) {
        int count = 0;
        for (Uri child : children(context, tree, folder)) {
            if (isDirectory(context, child)) {
                count += countFiles(context, tree, child);
            } else {
                count++;
            }
        }
        return count;
    }

    static boolean delete(Context context, Uri tree, Uri document) {
        boolean ok = true;
        for (Uri child : children(context, tree, document)) {
            if (!delete(context, tree, child)) ok = false;
        }
        try {
            if (!DocumentsContract.deleteDocument(context.getContentResolver(), document)) ok = false;
        } catch (Exception error) {
            Logs.e("storage", "delete failed", error);
            ok = false;
        }
        return ok;
    }

    /** One entry of a folder: its name, its document, and whether it is a folder. */
    static final class Entry {
        final String name;
        final Uri uri;
        final boolean dir;

        Entry(String name, Uri uri, boolean dir) {
            this.name = name;
            this.uri = uri;
            this.dir = dir;
        }
    }

    static List<Entry> entries(Context context, Uri tree, Uri parent) {
        List<Entry> found = new ArrayList<Entry>();
        if (parent == null) return found;
        Cursor cursor = null;
        try {
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree,
                DocumentsContract.getDocumentId(parent));
            cursor = context.getContentResolver().query(children, CHILD_PROJECTION, null, null, null);
            while (cursor != null && cursor.moveToNext()) {
                String name = cursor.getString(0);
                if (name == null) continue;
                boolean dir = DocumentsContract.Document.MIME_TYPE_DIR.equals(cursor.getString(2));
                found.add(new Entry(name, DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(1)), dir));
            }
        } catch (Exception error) {
            Logs.e("storage", "cannot list a folder", error);
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Exception ignored) {
                    // nothing to do
                }
            }
        }
        return found;
    }

    static InputStream openRead(Context context, Uri document) throws IOException {
        if (document == null) throw new IOException("No file to read");
        try {
            InputStream stream = context.getContentResolver().openInputStream(document);
            if (stream == null) throw new IOException("Could not open " + document);
            return stream;
        } catch (IOException error) {
            throw error;
        } catch (Exception error) {
            throw new IOException("Could not read a file (" + message(error) + ")");
        }
    }

    /** Opens a document for writing, replacing whatever was there. */
    static OutputStream openWrite(Context context, Uri tree, Uri parent, String name) throws IOException {
        if (parent == null) throw new IOException("The folder for " + name + " is gone");
        ContentResolver resolver = context.getContentResolver();
        Uri existing = child(context, tree, parent, name);
        if (existing != null) {
            try {
                DocumentsContract.deleteDocument(resolver, existing);
            } catch (Exception error) {
                Logs.e("storage", "could not replace " + name, error);
            }
        }
        Uri file;
        try {
            file = DocumentsContract.createDocument(resolver, parent, mime(name), name);
        } catch (Exception error) {
            throw new IOException("Could not create " + name + " (" + message(error) + ")");
        }
        if (file == null) {
            throw new IOException("Could not create " + name + " \u2014 the granted folder may be read-only");
        }
        OutputStream out = null;
        try {
            out = resolver.openOutputStream(file, "wt");
            if (out == null) out = resolver.openOutputStream(file);
            if (out == null) throw new IOException("Could not open " + name + " for writing");
            return out;
        } catch (IOException error) {
            throw error;
        } catch (Exception error) {
            throw new IOException("Could not write " + name + " (" + message(error) + ")");
        }
    }

    static String message(Throwable error) {
        if (error == null) return "unknown error";
        String text = error.getMessage();
        return text == null || text.length() == 0 ? error.getClass().getSimpleName() : text;
    }

    private static String mime(String name) {
        String lower = name == null ? "" : name.toLowerCase(Locale.US);
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".ogg")) return "audio/ogg";
        if (lower.endsWith(".zip")) return "application/zip";
        if (lower.endsWith(".json")) return "application/json";
        if (lower.endsWith(".txt") || lower.endsWith(".lua") || lower.endsWith(".md")
            || lower.endsWith(".toml") || lower.endsWith(".cfg") || lower.endsWith(".yaml")
            || lower.endsWith(".yml") || lower.endsWith(".xml")) return "text/plain";
        return "application/octet-stream";
    }
}
