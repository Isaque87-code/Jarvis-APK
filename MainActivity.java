package com.exemplo.jarvis;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.widget.EditText;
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
                new int[]{Color.rgb(30, 14, 48), Color.rgb(8, 4, 16)}));
        layout.addView(new Nucleo(this), new LinearLayout.LayoutParams(-1, 0, 1));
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
            else {
                startForegroundService(new Intent(this, JarvisService.class));
                liberarBateria();
            }
        });
        botao(layout, "3. Chave da IA", this::pedirChave);
        botao(layout, "Desligar", () ->
                stopService(new Intent(this, JarvisService.class)));
        setContentView(layout);
        pedir();
    }

    private void botao(LinearLayout layout, String nome, Runnable acao) {
        Button b = new Button(this);
        b.setText(nome);
        b.setOnClickListener(v -> acao.run());
        b.setTextColor(Color.rgb(255, 214, 170));
        b.setLetterSpacing(0.08f);
        GradientDrawable fundo = new GradientDrawable();
        fundo.setColor(Color.argb(45, 168, 85, 247));
        fundo.setStroke(3, Color.rgb(251, 146, 60));
        fundo.setCornerRadius(16);
        b.setBackground(fundo);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, 16, 0, 16);
        layout.addView(b, p);
    }

    // A chave fica guardada só no celular, fora do código
    private void pedirChave() {
        EditText campo = new EditText(this);
        campo.setHint("Cole a chave do Gemini");
        campo.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        new AlertDialog.Builder(this)
                .setTitle("Chave da IA")
                .setView(campo)
                .setPositiveButton("Salvar", (d, w) -> {
                    String chave = campo.getText().toString().trim();
                    if (!chave.isEmpty()) getSharedPreferences("jarvis", MODE_PRIVATE)
                            .edit().putString("chave", chave).apply();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // Pede para o Android não pausar o Jarvis para poupar bateria
    private void liberarBateria() {
        android.os.PowerManager energia = getSystemService(android.os.PowerManager.class);
        if (!energia.isIgnoringBatteryOptimizations(getPackageName())) {
            startActivity(new Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        }
    }

    private void pedir() {
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO,
                "android.permission.POST_NOTIFICATIONS"}, 1);
    }

    // Núcleo animado: anéis que giram e raios que pulsam como voz
    static class Nucleo extends View {
        private final Paint tinta = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int laranja = Color.rgb(251, 146, 60);
        private final int violeta = Color.rgb(168, 85, 247);
        private final int rosa = Color.rgb(244, 114, 182);

        Nucleo(Activity tela) {
            super(tela);
        }

        // Desenha um anel dividido em partes iguais
        private void anel(Canvas c, float raio, float grossura, int cor,
                          int partes, float cheio, float giro) {
            tinta.setStyle(Paint.Style.STROKE);
            tinta.setStrokeWidth(grossura);
            tinta.setColor(cor);
            float passo = 360f / partes;
            for (int i = 0; i < partes; i++) {
                c.drawArc(-raio, -raio, raio, raio,
                        giro + i * passo, passo * cheio, false, tinta);
            }
        }

        @Override
        protected void onDraw(Canvas c) {
            float t = (android.os.SystemClock.uptimeMillis() % 360000) / 1000f;
            float r = Math.min(getWidth(), getHeight()) * 0.48f;
            c.save();
            c.translate(getWidth() / 2f, getHeight() / 2f);

            anel(c, r, r * 0.012f, violeta, 72, 0.3f, t * 4);
            anel(c, r * 0.90f, r * 0.07f, laranja, 3, 0.55f, t * 25);
            anel(c, r * 0.79f, r * 0.02f, rosa, 2, 0.8f, -t * 40);
            anel(c, r * 0.70f, r * 0.05f, violeta, 24, 0.6f, -t * 10);

            // Raios ao redor do centro
            tinta.setStrokeWidth(r * 0.018f);
            for (int i = 0; i < 48; i++) {
                double ang = Math.PI * 2 * i / 48;
                float onda = (float) Math.abs(Math.sin(t * 3 + i * 0.8));
                float dentro = r * 0.46f;
                float fora = dentro + r * (0.03f + 0.14f * onda);
                float x = (float) Math.cos(ang), y = (float) Math.sin(ang);
                tinta.setColor(i % 4 == 0 ? laranja : rosa);
                c.drawLine(x * dentro, y * dentro, x * fora, y * fora, tinta);
            }

            anel(c, r * 0.41f, r * 0.01f, laranja, 1, 1f, 0);

            tinta.setStyle(Paint.Style.FILL);
            tinta.setColor(Color.WHITE);
            tinta.setTextAlign(Paint.Align.CENTER);
            tinta.setTextSize(r * 0.15f);
            tinta.setLetterSpacing(0.2f);
            c.drawText("JARVIS", 0, r * 0.05f, tinta);
            tinta.setLetterSpacing(0);

            c.restore();
            postInvalidateDelayed(33);
        }
    }
}
