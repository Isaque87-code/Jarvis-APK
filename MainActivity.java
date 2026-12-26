package com.exemplo.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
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
        layout.setPadding(64, 48, 64, 48);
        layout.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.rgb(38, 16, 64), Color.rgb(10, 6, 20)}));
        layout.addView(new Ondas(this), new LinearLayout.LayoutParams(-1, 420));
        TextView texto = new TextView(this);
        texto.setTextSize(18);
        texto.setTextColor(Color.WHITE);
        texto.setGravity(Gravity.CENTER);
        texto.setPadding(0, 32, 0, 32);
        texto.setText("Seu assistente está às ordens");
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
        b.setTextColor(Color.WHITE);
        GradientDrawable fundo = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.rgb(124, 58, 237), Color.rgb(234, 88, 12)});
        fundo.setCornerRadius(80);
        b.setBackground(fundo);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, 16, 0, 16);
        layout.addView(b, p);
    }

    private void pedir() {
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO,
                "android.permission.POST_NOTIFICATIONS"}, 1);
    }

    // Barras animadas, como uma onda de voz
    static class Ondas extends View {
        private final Paint tinta = new Paint(Paint.ANTI_ALIAS_FLAG);

        Ondas(Activity tela) {
            super(tela);
            tinta.setStrokeCap(Paint.Cap.ROUND);
            tinta.setStrokeWidth(24);
        }

        @Override
        protected void onDraw(Canvas c) {
            double tempo = System.currentTimeMillis() / 350.0;
            for (int i = 0; i < 11; i++) {
                float x = getWidth() / 12f * (i + 1);
                float alto = (float) (40 + (150 - Math.abs(i - 5) * 22)
                        * Math.abs(Math.sin(tempo + i * 0.7)));
                tinta.setColor(Color.rgb(167 + i * 8, 110, 250 - i * 20));
                c.drawLine(x, getHeight() / 2f - alto, x, getHeight() / 2f + alto, tinta);
            }
            postInvalidateDelayed(40);
        }
    }
}
