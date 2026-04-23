package com.example.safetysos;

import android.content.Context;
import android.content.SharedPreferences;
import okhttp3.*;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;

public class ApiClient {
    private static final String BASE_URL = "http://10.12.80.191:5000"; // Updated with latest server IP address
    private static final OkHttpClient client = new OkHttpClient();
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    public interface ApiCallback {
        void onSuccess(String response);
        void onFailure(String error);
    }

    public static void post(String endpoint, JSONObject data, String token, ApiCallback callback) {
        RequestBody body = RequestBody.create(data.toString(), JSON);
        Request.Builder builder = new Request.Builder()
                .url(BASE_URL + endpoint)
                .post(body);

        if (token != null && !token.isEmpty()) {
            builder.addHeader("Authorization", "Bearer " + token);
        }

        client.newCall(builder.build()).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                callback.onFailure(e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    callback.onSuccess(response.body().string());
                } else {
                    callback.onFailure("Error: " + response.code());
                }
            }
        });
    }

    public static void get(String endpoint, String token, ApiCallback callback) {
        Request.Builder builder = new Request.Builder()
                .url(BASE_URL + endpoint)
                .get();

        if (token != null && !token.isEmpty()) {
            builder.addHeader("Authorization", "Bearer " + token);
        }

        client.newCall(builder.build()).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                callback.onFailure(e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    callback.onSuccess(response.body().string());
                } else {
                    callback.onFailure("Error: " + response.code());
                }
            }
        });
    }

    public static void delete(String endpoint, String token, ApiCallback callback) {
        Request.Builder builder = new Request.Builder()
                .url(BASE_URL + endpoint)
                .delete();

        if (token != null) {
            builder.addHeader("Authorization", "Bearer " + token);
        }

        client.newCall(builder.build()).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                callback.onFailure(e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    callback.onSuccess(response.body().string());
                } else {
                    callback.onFailure("Error: " + response.code());
                }
            }
        });
    }
}
