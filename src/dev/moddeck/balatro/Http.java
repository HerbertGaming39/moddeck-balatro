package dev.moddeck.balatro;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Map;

/** Tiny blocking HTTP helper with timing logged for every request. Background threads only. */
final class Http {

    private static final String UA = "ModDeck/1.3 (Android; +https://github.com/" + Report.OWNER + "/" + Report.REPO + ")";

    private Http() {
    }

    static String getText(String url) throws IOException {
        return new String(getBytes(url, "application/json"), "UTF-8");
    }

    static byte[] getBytes(String url, String accept) throws IOException {
        long started = System.currentTimeMillis();
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(120000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", UA);
            connection.setRequestProperty("Accept", accept == null ? "*/*" : accept);

            int code = connection.getResponseCode();
            if (code >= 400) throw new IOException("HTTP " + code);
            byte[] data = read(connection.getInputStream());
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
            if (text.length() > 0) {
                String errors = new JSONObject(body).optString("documentation_url", "");
                return text + (errors.length() > 0 ? "" : "");
            }
        } catch (Exception ignored) {
            // not JSON, fall through
        }
        String flat = body.replace('\n', ' ').trim();
        return flat.length() > 160 ? flat.substring(0, 160) : flat;
    }

    private static String shortUrl(String url) {
        int cut = url.indexOf('?');
        String clean = cut > 0 ? url.substring(0, cut) : url;
        return clean.length() > 110 ? "…" + clean.substring(clean.length() - 110) : clean;
    }
}
