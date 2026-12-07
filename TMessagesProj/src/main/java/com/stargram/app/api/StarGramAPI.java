package com.stargram.app.api;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.MediaType;
import okhttp3.Response;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

public final class StarGramAPI {

    private static final MediaType JSON =
            MediaType.parse("application/json; charset=utf-8");

    private static final OkHttpClient CLIENT =
            new OkHttpClient.Builder()
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .writeTimeout(30, TimeUnit.SECONDS)
                    .build();

    private static String baseUrl;
    private static String token;

    private StarGramAPI() {
    }

    public static synchronized void configure(String serverUrl) {
        if (serverUrl == null || serverUrl.trim().isEmpty()) {
            throw new IllegalArgumentException("Server URL is empty");
        }

        baseUrl = serverUrl.trim().replaceAll("/+$", "");
    }

    public static synchronized void setToken(String accessToken) {
        token = accessToken;
    }

    public static synchronized void clearToken() {
        token = null;
    }

    public static void get(String path, Callback callback) {
        execute("GET", path, null, callback);
    }

    public static void post(String path, String json, Callback callback) {
        execute("POST", path, json, callback);
    }

    private static void execute(
            String method,
            String path,
            String json,
            Callback callback
    ) {
        String url;
        String accessToken;

        synchronized (StarGramAPI.class) {
            if (baseUrl == null) {
                callback.onError("StarGram server is not configured");
                return;
            }

            url = baseUrl + "/" + path.replaceFirst("^/+", "");
            accessToken = token;
        }

        Request.Builder builder = new Request.Builder().url(url);

        if (accessToken != null && !accessToken.isEmpty()) {
            builder.header("Authorization", "Bearer " + accessToken);
        }

        if ("POST".equals(method)) {
            RequestBody body = RequestBody.create(
                    json == null ? "{}" : json,
                    JSON
            );
            builder.post(body);
        } else {
            builder.get();
        }

        CLIENT.newCall(builder.build()).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(
                    okhttp3.Call call,
                    IOException e
            ) {
                callback.onError(e.getMessage());
            }

            @Override
            public void onResponse(
                    okhttp3.Call call,
                    Response response
            ) throws IOException {
                try (Response result = response) {
                    String body = result.body() != null
                            ? result.body().string()
                            : "";

                    if (result.isSuccessful()) {
                        callback.onSuccess(body);
                    } else {
                        callback.onError(
                                "HTTP " + result.code() + ": " + body
                        );
                    }
                }
            }
        });
    }

    public interface Callback {
        void onSuccess(String response);
        void onError(String error);
    }
}
