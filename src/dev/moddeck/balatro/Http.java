package dev.moddeck.balatro;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Tiny blocking HTTP helper used from background threads only. */
final class Http {

    private static final String UA = "ModDeck/1.0 (Android; +https://gamebanana.com)";

    private Http() {
    }

    static String getText(String url) throws IOException {
        return new String(getBytes(url, "application/json"), "UTF-8");
    }

    static byte[] getBytes(String url, String accept) throws IOException {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(120000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", UA);
            connection.setRequestProperty("Accept", accept == null ? "*/*" : accept);

            int code = connection.getResponseCode();
            if (code >= 400) {
                throw new IOException("HTTP " + code);
            }
            InputStream stream = connection.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16384];
            int read;
            while ((read = stream.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            stream.close();
            return out.toByteArray();
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    static String decode(byte[] data) {
        try {
            return new String(data, "UTF-8");
        } catch (IOException e) {
            return "";
        }
    }
}
