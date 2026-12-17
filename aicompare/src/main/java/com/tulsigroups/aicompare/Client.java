package com.tulsigroups.aicompare;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;

/** One question to one service. Blocks: never call it on the main thread. */
final class Client {
    static final class Reply {
        String text = "";
        boolean searched;
        String error;
    }

    private static final class Raw {
        int status;
        String body;
    }

    private Client() {
    }

    static Reply ask(Ai ai, String key, String model, String prompt, boolean search) {
        Reply reply = new Reply();
        reply.searched = search;
        try {
            Raw raw = post(ai, key, model, prompt, search);
            // Some plans and models have no web search: then take the plain answer, and say so.
            if (search && ai == Ai.GEMINI && (raw.status == 400 || raw.status == 403 || raw.status == 429)) {
                reply.searched = false;
                raw = post(ai, key, model, prompt, false);
            }
            if (raw.status != 200) reply.error = Ai.error(raw.status, raw.body);
            else reply.text = ai.read(new JSONObject(raw.body)).whole();
        } catch (SocketTimeoutException e) {
            reply.error = "It took too long and no answer came";
        } catch (IOException e) {
            reply.error = "No internet connection";
        } catch (Exception e) {
            reply.error = "The answer could not be read";
        }
        return reply;
    }

    private static Raw post(Ai ai, String key, String model, String prompt, boolean search) throws Exception {
        HttpURLConnection http = (HttpURLConnection) new URL(ai.url(model)).openConnection();
        try {
            http.setConnectTimeout(20000);
            http.setReadTimeout(180000);
            http.setInstanceFollowRedirects(false); // a key goes to its own host alone
            http.setRequestMethod("POST");
            http.setDoOutput(true);
            http.setRequestProperty("Content-Type", "application/json");
            for (String[] header : ai.headers(key)) http.setRequestProperty(header[0], header[1]);
            OutputStream out = http.getOutputStream();
            out.write(ai.body(model, prompt, search).toString().getBytes("UTF-8"));
            out.close();
            Raw raw = new Raw();
            raw.status = http.getResponseCode();
            InputStream in = raw.status < 400 ? http.getInputStream() : http.getErrorStream();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] part = new byte[8192];
            for (int n; in != null && (n = in.read(part)) > 0 && bytes.size() < 4000000; ) bytes.write(part, 0, n);
            raw.body = bytes.toString("UTF-8");
            return raw;
        } finally {
            http.disconnect();
        }
    }
}
