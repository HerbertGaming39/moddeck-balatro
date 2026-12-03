package dev.moddeck.balatro;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Map;

/** Tiny blocking HTTP helper with timing logged for every request. Background threads only. */
final class Http {

    private static final String UA = "ModDeck/" + MainActivity.VERSION + " (Android; +https://github.com/"
        + Report.OWNER + "/" + Report.REPO + ")";

    /** Progress sink for large downloads. Both methods are called from the worker thread. */
    interface Sink {
        void progress(long read, long total);

        boolean cancelled();
    }

    private Http() {
    }

    static String getText(String url) throws IOException {
        return new String(getBytes(url, "application/json"), "UTF-8");
    }

    static byte[] getBytes(String url, String accept) throws IOException {
        return download(url, accept, null);
    }

    /** Streams the response into memory, reporting bytes as they arrive. */
    static byte[] download(String url, String accept, Sink sink) throws IOException {
        long started = System.currentTimeMillis();
        HttpURLConnection connection = null;
        try {
            connection = open(url, accept);
            int code = connection.getResponseCode();
            if (code >= 400) throw new IOException("HTTP " + code);
            long total = length(connection);
            InputStream stream = connection.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream(total > 0 && total < Integer.MAX_VALUE
                ? (int) total : 32768);
            try {
                copy(stream, out, total, sink);
            } finally {
                stream.close();
            }
            byte[] data = out.toByteArray();
            Logs.d("http", "GET " + code + " " + data.length + "b " + (System.currentTimeMillis() - started) + "ms "
                + shortUrl(url));
            return data;
        } catch (IOException error) {
            Logs.e("http", "GET failed after " + (System.currentTimeMillis() - started) + "ms " + shortUrl(url), error);
            throw error;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    /** Streams the response into a file, reporting bytes as they arrive. */
    static void downloadTo(String url, File file, String accept, Sink sink) throws IOException {
        long started = System.currentTimeMillis();
        HttpURLConnection connection = null;
        File partial = new File(file.getAbsolutePath() + ".part");
        try {
            connection = open(url, accept);
            int code = connection.getResponseCode();
            if (code >= 400) throw new IOException("HTTP " + code);
            long total = length(connection);
            InputStream stream = connection.getInputStream();
            FileOutputStream out = new FileOutputStream(partial);
            try {
                copy(stream, out, total, sink);
                out.flush();
            } finally {
                stream.close();
                out.close();
            }
            if (file.exists()) file.delete();
            if (!partial.renameTo(file)) throw new IOException("Could not save the download");
            Logs.d("http", "GET " + code + " \u2192 " + file.getName() + " " + file.length() + "b "
                + (System.currentTimeMillis() - started) + "ms");
        } catch (IOException error) {
            partial.delete();
            Logs.e("http", "download failed after " + (System.currentTimeMillis() - started) + "ms " + shortUrl(url),
                error);
            throw error;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static HttpURLConnection open(String url, String accept) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(20000);
        connection.setReadTimeout(120000);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("User-Agent", UA);
        connection.setRequestProperty("Accept", accept == null ? "*/*" : accept);
        connection.setRequestProperty("Accept-Encoding", "identity");
        return connection;
    }

    private static long length(HttpURLConnection connection) {
        try {
            long value = connection.getContentLengthLong();
            return value > 0 ? value : -1;
        } catch (Exception error) {
            return -1;
        }
    }

    private static void copy(InputStream stream, OutputStream out, long total, Sink sink) throws IOException {
        byte[] buffer = new byte[32768];
        long read = 0;
        long reported = 0;
        long reportedAt = 0;
        int taken;
        while ((taken = stream.read(buffer)) != -1) {
            out.write(buffer, 0, taken);
            read += taken;
            if (sink == null) continue;
            if (sink.cancelled()) throw new IOException("Cancelled");
            long now = System.currentTimeMillis();
            if (now - reportedAt > 120 || read == total) {
                reportedAt = now;
                reported = read;
                sink.progress(read, total);
            }
        }
        if (sink != null && read != reported) sink.progress(read, total);
    }

    static String postJson(String url, String json, Map<String, String> headers) throws IOException {
        long started = System.currentTimeMillis();
        HttpURLConnection connection = null;
        try {
            byte[] payload = json.getBytes("UTF-8");
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(30000);
            connection.setRequestProperty("User-Agent", UA);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            if (headers != null) {
                for (Map.Entry<String, String> header : headers.entrySet()) {
                    connection.setRequestProperty(header.getKey(), header.getValue());
                }
            }
            connection.setFixedLengthStreamingMode(payload.length);
            OutputStream out = connection.getOutputStream();
            try {
                out.write(payload);
            } finally {
                out.close();
            }

            int code = connection.getResponseCode();
            InputStream stream = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String body = stream == null ? "" : new String(read(stream), "UTF-8");
            Logs.d("http", "POST " + code + " " + (System.currentTimeMillis() - started) + "ms " + shortUrl(url));
            if (code >= 400) throw new IOException(code + " " + message(body));
            return body;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static byte[] read(InputStream stream) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16384];
            int read;
            while ((read = stream.read(buffer)) != -1) out.write(buffer, 0, read);
            return out.toByteArray();
        } finally {
            stream.close();
        }
    }

    static String decode(byte[] data) {
        try {
            return new String(data, "UTF-8");
        } catch (IOException error) {
            return "";
        }
    }

    private static String message(String body) {
        try {
            String text = new JSONObject(body).optString("message", "");
            if (text.length() > 0) return text;
        } catch (Exception ignored) {
            // not JSON, fall through
        }
        String flat = body.replace('\n', ' ').trim();
        return flat.length() > 200 ? flat.substring(0, 200) : flat;
    }

    private static String shortUrl(String url) {
        int cut = url.indexOf('?');
        String clean = cut > 0 ? url.substring(0, cut) : url;
        return clean.length() > 110 ? "\u2026" + clean.substring(clean.length() - 110) : clean;
    }
}
