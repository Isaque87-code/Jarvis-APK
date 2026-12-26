package com.exemplo.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(48, 48, 48, 48);
        TextView texto = new TextView(this);
        texto.setTextSize(18);
        texto.setText("1. Permita abrir apps (sobrepor).\n2. Ligue o Jarvis.");
        layout.addView(texto);

        botao(layout, "1. Permitir abrir apps", () -> startActivity(new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName()))));
        botao(layout, "2. Ligar Jarvis", () -> {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED) pedir();
            else startForegroundService(new Intent(this, JarvisService.class));
        });
        botao(layout, "Desligar", () ->
                stopService(new Intent(this, JarvisService.class)));
        setContentView(layout);
        pedir();
    }

    private void botao(LinearLayout layout, String nome, Runnable acao) {
        Button b = new Button(this);
        b.setText(nome);
        b.setOnClickListener(v -> acao.run());
        layout.addView(b);
    }

    private void pedir() {
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO,
                "android.permission.POST_NOTIFICATIONS"}, 1);
    }
}
