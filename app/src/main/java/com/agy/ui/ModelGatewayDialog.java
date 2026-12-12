package com.agy.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.text.InputType;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.agy.core.CoreServerService;
import com.agy.core.GatewayConfig;
import com.agy.core.ModelGateway;

/** The WebView can open this dialog but cannot read or change its fields. */
public final class ModelGatewayDialog {
    private ModelGatewayDialog() {}

    private static EditText field(LinearLayout form, String label, String hint, int type) {
        TextView title = new TextView(form.getContext());
        title.setText(label);
        form.addView(title);
        EditText input = new EditText(form.getContext());
        input.setId(android.view.View.generateViewId());
        title.setLabelFor(input.getId());
        input.setHint(hint);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | type);
        input.setSaveEnabled(false);
        form.addView(input);
        return input;
    }

    public static void show(Activity host) {
        if (host.isFinishing() || host.isDestroyed()) return;
        ModelGateway gateway = new ModelGateway(host);
        ScrollView scroll = new ScrollView(host);
        LinearLayout form = new LinearLayout(host);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * host.getResources().getDisplayMetrics().density);
        form.setPadding(pad, pad, pad, 0);
        scroll.addView(form);
        EditText url = field(form, "Base URL", "https://api.openai.com/v1", InputType.TYPE_TEXT_VARIATION_URI);
        url.setText(gateway.url());
        EditText key = field(form, "API key", gateway.configured() ? "Blank keeps the key for this URL" : "API key",
                InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText models = field(form, "Model IDs (optional)", "Comma-separated or one per line",
                InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        models.setText(gateway.models());
        EditText headers = field(form, "Extra headers (optional)",
                "Name: value, separated by commas or new lines", InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        headers.setText(gateway.headers());
        TextView info = new TextView(host);
        info.setText("Leave model IDs blank to discover models. This provider replaces the built-in catalog "
                + "and receives agent requests, including relevant workspace content. Saving restarts the agent. "
                + "Headers carry tokens, so they are stored encrypted. OpenCode hosts get a session header automatically.");
        form.addView(info);
        AlertDialog.Builder builder = new AlertDialog.Builder(host)
                .setTitle("OpenAI-compatible models").setView(scroll)
                .setPositiveButton("Save", null).setNegativeButton(android.R.string.cancel, null);
        if (gateway.configured()) builder.setNeutralButton("Remove", null);
        AlertDialog dialog = builder.create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v ->
                update(host, dialog, gateway, info, url.getText().toString(),
                        models.getText().toString(), headers.getText().toString(),
                        key.getText().toString().trim()));
        if (gateway.configured()) {
            dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(v ->
                    new AlertDialog.Builder(host).setMessage("Delete the saved API key and restart with built-in models?")
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton("Remove", (d, which) ->
                                    update(host, dialog, gateway, info, null, null, null, null)).show());
        }
    }

    private static void update(Activity host, AlertDialog dialog, ModelGateway gateway, TextView info,
                               String url, String models, String headers, String key) {
        dialog.setCancelable(false);
        setButtonsEnabled(dialog, false);
        new Thread(() -> {
            try {
                if (url == null) gateway.clear();
                else gateway.save(new GatewayConfig(url, models, headers), key, headers);
                host.runOnUiThread(() -> {
                    if (dialog.isShowing()) dialog.dismiss();
                    CoreServerService.requestRelaunch(host.getApplicationContext());
                });
            } catch (Exception e) {
                String error = e instanceof IllegalArgumentException ? e.getMessage()
                        : "Could not save settings. Re-enter the key and try again.";
                host.runOnUiThread(() -> {
                    if (!dialog.isShowing()) return;
                    info.setText(error);
                    info.announceForAccessibility(error);
                    dialog.setCancelable(true);
                    setButtonsEnabled(dialog, true);
                });
            }
        }, "model-gateway-settings").start();
    }

    private static void setButtonsEnabled(AlertDialog dialog, boolean enabled) {
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(enabled);
        dialog.getButton(DialogInterface.BUTTON_NEGATIVE).setEnabled(enabled);
        if (dialog.getButton(DialogInterface.BUTTON_NEUTRAL) != null) {
            dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setEnabled(enabled);
        }
    }
}
