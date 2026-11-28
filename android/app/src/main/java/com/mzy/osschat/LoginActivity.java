package com.mzy.osschat;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.Insets;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;

import org.json.JSONObject;

public class LoginActivity extends Activity {
    private MaterialButton btnLogin, btnRegister;
    private CheckBox cbAgree;
    private ProgressBar progress;
    private TextView tvStatus, tvHelp, tvAgreement, tvPrivacy;
    private EditText etEmail, etPassword;

    @Override protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(AppLanguage.wrap(newBase));
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_login);
        View root = findViewById(R.id.loginRoot);
        GlassUi.applyScreen(root);
        GlassUi.applyLoginFields(root);
        applyStatusBarPadding(root);

        btnLogin = findViewById(R.id.btnLogin);
        btnRegister = findViewById(R.id.btnRegister);
        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        cbAgree = findViewById(R.id.cbAgree);
        progress = findViewById(R.id.progress);
        tvStatus = findViewById(R.id.tvStatus);
        tvHelp = findViewById(R.id.tvHelp);
        tvAgreement = findViewById(R.id.tvAgreement);
        tvPrivacy = findViewById(R.id.tvPrivacy);

        etEmail.setText(Prefs.email(this));
        etPassword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submitLogin();
                return true;
            }
            return false;
        });
        btnLogin.setOnClickListener(v -> submitLogin());
        btnRegister.setOnClickListener(v -> {
            if (!requireAgree()) return;
            showRegisterDialog();
        });
        tvHelp.setOnClickListener(v -> openInfo("help"));
        tvAgreement.setOnClickListener(v -> openInfo("agreement"));
        tvPrivacy.setOnClickListener(v -> openInfo("privacy"));

        if (!Prefs.privacyAccepted(this)) {
            showFirstRunDialog();
            return;
        }
        if (!Prefs.token(this).isEmpty()) {
            startActivity(new Intent(this, ChatActivity.class));
            finish();
            return;
        }
        UpdateManager.check(this);
    }

    @Override protected void onResume() {
        super.onResume();
        if (Prefs.privacyAccepted(this) && Prefs.token(this).isEmpty()) UpdateManager.check(this);
    }

    private void showFirstRunDialog() {
        View view = getLayoutInflater().inflate(R.layout.dialog_first_run, null);
        TextView agreement = view.findViewById(R.id.tvFirstAgreement);
        TextView privacy = view.findViewById(R.id.tvFirstPrivacy);
        agreement.setOnClickListener(v -> openInfo("agreement"));
        privacy.setOnClickListener(v -> openInfo("privacy"));
        Dialog dialog = DsDialog.base(this, getString(R.string.ui_first_run_title), view,
                getString(R.string.ui_agree_continue), d -> {
                    Prefs.setPrivacyAccepted(this, true);
                    cbAgree.setChecked(true);
                    if (!Prefs.token(this).isEmpty()) {
                        startActivity(new Intent(this, ChatActivity.class));
                        finish();
                    }
                }, getString(R.string.ui_cancel_exit), false);
        dialog.setCancelable(false);
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnCancelListener(d -> finishAffinity());
    }

    private void applyStatusBarPadding(View root) {
        int pl = root.getPaddingLeft();
        int pt = root.getPaddingTop();
        int pr = root.getPaddingRight();
        int pb = root.getPaddingBottom();
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = WindowInsetsCompat.toWindowInsetsCompat(insets, v)
                    .getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(pl, pt + bars.top, pr, pb + bars.bottom);
            return insets;
        });
        root.requestApplyInsets();
    }

    private void openInfo(String type) {
        Intent i = new Intent(this, InfoActivity.class);
        i.putExtra(InfoActivity.EXTRA_TYPE, type);
        startActivity(i);
    }

    private boolean requireAgree() {
        if (!cbAgree.isChecked()) {
            Toast.makeText(this, R.string.ui_agree_required, Toast.LENGTH_SHORT).show();
            return false;
        }
        return true;
    }

    private void setLoading(boolean loading, String status) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnLogin.setEnabled(!loading);
        btnRegister.setEnabled(!loading);
        if (etEmail != null) etEmail.setEnabled(!loading);
        if (etPassword != null) etPassword.setEnabled(!loading);
        tvStatus.setText(status == null ? "" : status);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private LinearLayout dialogBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        box.setPadding(pad, pad, pad, 0);
        return box;
    }

    private EditText field(String hint, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextColor(Color.parseColor("#E8E8EA"));
        e.setHintTextColor(Color.parseColor("#8A8F98"));
        e.setTextSize(14);
        e.setInputType(inputType);
        e.setSingleLine(true);
        e.setBackgroundResource(R.drawable.bg_input);
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        e.setLayoutParams(lp);
        return e;
    }

    private void submitLogin() {
        if (!requireAgree()) return;
        String email = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString().trim();
        if (email.isEmpty()) {
            etEmail.requestFocus();
            Toast.makeText(this, R.string.ui_please_email, Toast.LENGTH_SHORT).show();
            return;
        }
        if (password.isEmpty()) {
            etPassword.requestFocus();
            Toast.makeText(this, R.string.ui_please_password, Toast.LENGTH_SHORT).show();
            return;
        }
        loginWithPassword(email, password);
    }

    private void showAccountDialog() {
        LinearLayout box = dialogBox();
        EditText email = field(getString(R.string.ui_email), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        email.setText(Prefs.email(this));
        EditText password = field(getString(R.string.ui_password), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.addView(email);
        box.addView(password);
        DsDialog.form(this, getString(R.string.ui_login_title), box, getString(R.string.ui_sign_in), d -> {
            String e = email.getText().toString().trim();
            String p = password.getText().toString().trim();
            if (e.isEmpty() || p.isEmpty()) {
                Toast.makeText(this, R.string.ui_please_email_password, Toast.LENGTH_SHORT).show();
                return false;
            }
            loginWithPassword(e, p);
            return true;
        });
    }

    private void showRegisterDialog() {
        LinearLayout box = dialogBox();
        EditText name = field(getString(R.string.ui_nickname), InputType.TYPE_CLASS_TEXT);
        EditText email = field(getString(R.string.ui_email), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText password = field(getString(R.string.ui_password), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText confirm = field("再次输入密码", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.addView(name);
        box.addView(email);
        box.addView(password);
        box.addView(confirm);
        TextView tip = new TextView(this);
        tip.setText(R.string.ui_register_tip);
        tip.setTextColor(Color.parseColor("#8A8F98"));
        tip.setTextSize(12);
        tip.setPadding(0, dp(10), 0, 0);
        box.addView(tip);
        DsDialog.form(this, getString(R.string.ui_register_title), box, getString(R.string.ui_register), d -> {
            String n = name.getText().toString().trim();
            String e = email.getText().toString().trim();
            String p = password.getText().toString().trim();
            String c = confirm.getText().toString().trim();
            if (n.isEmpty() || e.isEmpty() || p.isEmpty()) {
                Toast.makeText(this, R.string.ui_please_all, Toast.LENGTH_SHORT).show();
                return false;
            }
            if (!p.equals(c)) {
                Toast.makeText(this, R.string.ui_password_mismatch, Toast.LENGTH_SHORT).show();
                return false;
            }
            register(n, e, p);
            return true;
        });
    }

    private void register(String name, String email, String password) {
        setLoading(true, getString(R.string.ui_registering));
        Api.signup(Prefs.server(this), name, email, password, new Api.Cb() {
            @Override public void onSuccess(String body) {
                String token = tokenOf(body);
                if (token.isEmpty()) {
                    setLoading(false, getString(R.string.ui_register_no_token));
                    return;
                }
                Prefs.setToken(LoginActivity.this, token);
                Prefs.setEmail(LoginActivity.this, email);
                Prefs.setApiKeyMode(LoginActivity.this, false);
                afterLogin(Prefs.server(LoginActivity.this), token);
            }
            @Override public void onError(String message) {
                setLoading(false, message);
            }
        });
    }

    private void loginWithPassword(String email, String password) {
        setLoading(true, getString(R.string.ui_logging_in));
        Api.login(Prefs.server(this), email, password, new Api.Cb() {
            @Override public void onSuccess(String body) {
                String token = tokenOf(body);
                if (token.isEmpty()) {
                    setLoading(false, getString(R.string.ui_login_no_token));
                    return;
                }
                Prefs.setToken(LoginActivity.this, token);
                Prefs.setEmail(LoginActivity.this, email);
                Prefs.setApiKeyMode(LoginActivity.this, false);
                afterLogin(Prefs.server(LoginActivity.this), token);
            }
            @Override public void onError(String message) {
                setLoading(false, message);
            }
        });
    }

    private String tokenOf(String body) {
        try {
            JSONObject o = new JSONObject(body);
            String token = o.optString("token", "");
            if (token.isEmpty()) token = o.optString("access_token", "");
            return token;
        } catch (Exception e) {
            return "";
        }
    }

    private void afterLogin(String server, String token) {
        runOnUiThread(() -> {
            setLoading(true, getString(R.string.ui_login_loading_models));
            Api.getModels(server, token, new Api.Cb() {
                @Override public void onSuccess(String body) {
                    runOnUiThread(() -> {
                        setLoading(false, getString(R.string.ui_connected_ok));
                        startActivity(new Intent(LoginActivity.this, ChatActivity.class));
                        finish();
                    });
                }
                @Override public void onError(String message) {
                    runOnUiThread(() -> {
                        new ChatHistoryStore(LoginActivity.this).clearAll();
                        Prefs.logout(LoginActivity.this);
                        setLoading(false, getString(R.string.ui_connect_failed, message));
                        Toast.makeText(LoginActivity.this, R.string.ui_server_failed, Toast.LENGTH_LONG).show();
                    });
                }
            });
        });
    }
}
