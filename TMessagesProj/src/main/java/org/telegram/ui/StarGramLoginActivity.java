package org.telegram.ui;

import android.app.Activity;
import android.os.Bundle;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;
import com.stargram.app.api.StarGramAPI;

public class StarGramLoginActivity extends Activity {

    private static final String SERVER =
            "https://stargram-auth.gep8505.workers.dev";

    private static final String PREFS = "StarGramAuth";
    private static final String TOKEN_KEY = "session_token";
    private static final String NUMBER_KEY = "user_number";

    private LinearLayout root;
    private EditText numberInput;
    private EditText codeInput;
    private TextView status;
    private Button loginButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        StarGramAPI.configure(SERVER);

        SharedPreferences prefs =
                getSharedPreferences(PREFS, MODE_PRIVATE);

        String savedToken = prefs.getString(TOKEN_KEY, null);

        if (savedToken != null && !savedToken.isEmpty()) {
            StarGramAPI.setToken(savedToken);
            checkSession();
        } else {
            showLogin();
        }
    }

    private void showLogin() {
        root = createRoot();

        TextView title = text("⭐ StarGram", 32, Color.WHITE);
        title.setGravity(Gravity.CENTER);
        root.addView(title, params());

        TextView subtitle = text(
                "Вход в независимый мессенджер",
                15, 0xFFAAAAAA
        );
        subtitle.setGravity(Gravity.CENTER);
        root.addView(subtitle, params());

        numberInput = new EditText(this);
        numberInput.setSingleLine(true);
        numberInput.setHint("Номер StarGram: +7...");
        numberInput.setTextColor(Color.WHITE);
        numberInput.setHintTextColor(0xFF888888);
        root.addView(numberInput, params());

        codeInput = new EditText(this);
        codeInput.setSingleLine(true);
        codeInput.setHint("Шестизначный код");
        codeInput.setTextColor(Color.WHITE);
        codeInput.setHintTextColor(0xFF888888);
        codeInput.setInputType(2);
        root.addView(codeInput, params());

        loginButton = new Button(this);
        loginButton.setText("Войти");
        root.addView(loginButton, params());

        status = text("", 14, 0xFFFF7777);
        root.addView(status, params());

        loginButton.setOnClickListener(v -> verifyLogin());
        setContentView(root);
    }

    private void verifyLogin() {
        String number = numberInput.getText().toString().trim();
        String code = codeInput.getText().toString().trim();

        if (!number.matches("\\+7\\d{10}") ||
                !code.matches("\\d{6}")) {
            status.setText("Проверь номер и шестизначный код");
            return;
        }

        loginButton.setEnabled(false);
        status.setText("Проверяем код...");

        try {
            JSONObject body = new JSONObject();
            body.put("number", number);
            body.put("code", code);

            StarGramAPI.post(
                    "auth/verify",
                    body.toString(),
                    new StarGramAPI.Callback() {
                        @Override
                        public void onSuccess(String response) {
                            runOnUiThread(() -> {
                                try {
                                    JSONObject result =
                                            new JSONObject(response);

                                    String token =
                                            result.getString("token");

                                    JSONObject user =
                                            result.getJSONObject("user");

                                    String userNumber =
                                            user.getString("number");

                                    getSharedPreferences(
                                            PREFS, MODE_PRIVATE
                                    ).edit()
                                            .putString(TOKEN_KEY, token)
                                            .putString(NUMBER_KEY, userNumber)
                                            .apply();

                                    StarGramAPI.setToken(token);
                                    showHome(userNumber);

                                } catch (Exception e) {
                                    loginButton.setEnabled(true);
                                    status.setText("Ошибка ответа сервера");
                                }
                            });
                        }

                        @Override
                        public void onError(String error) {
                            runOnUiThread(() -> {
                                loginButton.setEnabled(true);
                                status.setText("Ошибка входа: " + error);
                            });
                        }
                    }
            );
        } catch (Exception e) {
            loginButton.setEnabled(true);
            status.setText("Не удалось подготовить запрос");
        }
    }

    private void checkSession() {
        StarGramAPI.get("auth/me", new StarGramAPI.Callback() {
            @Override
            public void onSuccess(String response) {
                runOnUiThread(() -> {
                    try {
                        JSONObject result = new JSONObject(response);
                        String number = result.getJSONObject("user")
                                .getString("virtual_number");
                        showHome(number);
                    } catch (Exception e) {
                        logout();
                    }
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> {
                    getSharedPreferences(PREFS, MODE_PRIVATE)
                            .edit().clear().apply();
                    StarGramAPI.clearToken();
                    showLogin();
                });
            }
        });
    }

    private void showHome(String number) {
        root = createRoot();

        TextView title = text("⭐ StarGram", 32, Color.WHITE);
        title.setGravity(Gravity.CENTER);
        root.addView(title, params());

        TextView welcome = text(
                "Добро пожаловать!",
                23, Color.WHITE
        );
        welcome.setGravity(Gravity.CENTER);
        root.addView(welcome, params());

        TextView account = text(
                "Твой номер: " + number,
                16, 0xFFBBBBBB
        );
        account.setGravity(Gravity.CENTER);
        root.addView(account, params());

        TextView info = text(
                "Авторизация работает. Интерфейс чатов будет добавлен следующим этапом.",
                15, 0xFFAAAAAA
        );
        info.setGravity(Gravity.CENTER);
        root.addView(info, params());

        Button logoutButton = new Button(this);
        logoutButton.setText("Выйти");
        logoutButton.setOnClickListener(v -> logout());
        root.addView(logoutButton, params());

        setContentView(root);
    }

    private void logout() {
        getSharedPreferences(PREFS, MODE_PRIVATE)
                .edit().clear().apply();
        StarGramAPI.clearToken();
        showLogin();
    }

    private LinearLayout createRoot() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(dp(28), dp(28), dp(28), dp(28));
        layout.setBackgroundColor(0xFF10131B);
        return layout;
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER);
        return view;
    }

    private LinearLayout.LayoutParams params() {
        LinearLayout.LayoutParams p =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
        p.setMargins(0, dp(10), 0, dp(10));
        return p;
    }

    private int dp(float value) {
        return (int) (value * getResources()
                .getDisplayMetrics().density + 0.5f);
    }
}
