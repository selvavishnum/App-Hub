package com.tulsigroups.apphub;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * The ONLY door to the internet. Every request of App Hub goes through here, and only to the hosts listed below.
 * Nothing from the phone is sent but what the request needs (a city name or its coordinates, rounded):
 * never notifications, steps, apps, notes or any id. No cookies, no redirects, no analytics, no ads.
 */
final class Net {
    /** Add a host only together with a line in the privacy policy that says what is sent to it. */
    private static final Set<String> HOSTS = new HashSet<>(Arrays.asList("api.open-meteo.com", "geocoding-api.open-meteo.com"));
    private static final int MAX_BYTES = 64 * 1024;

    private Net() {
    }

    static String get(String address) throws IOException {
        URL url = new URL(address);
        if (!"https".equals(url.getProtocol()) || !HOSTS.contains(url.getHost())) throw new IOException("host not allowed");
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        try {
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent", "AppHub");
            if (connection.getResponseCode() != 200) throw new IOException("http " + connection.getResponseCode());
            try (InputStream in = connection.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    out.write(buffer, 0, read);
                    if (out.size() > MAX_BYTES) throw new IOException("too large");
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            connection.disconnect();
        }
    }
}
