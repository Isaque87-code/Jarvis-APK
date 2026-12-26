package com.exemplo.jarvis;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int OUVIR = 1;
    private TextToSpeech voz;
    private TextView tela;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(48, 48, 48, 48);

        tela = new TextView(this);
        tela.setTextSize(20);
        tela.setGravity(Gravity.CENTER);
        tela.setText("Toque em Falar e diga: abrir WhatsApp");

        Button botao = new Button(this);
        botao.setText("Falar");
        botao.setOnClickListener(v -> ouvir());

        layout.addView(tela);
        layout.addView(botao);
        setContentView(layout);

        voz = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                voz.setLanguage(new Locale("pt", "BR"));
            }
        });
    }

    private void ouvir() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR");
        try {
            startActivityForResult(intent, OUVIR);
        } catch (ActivityNotFoundException e) {
            responder("Não encontrei o reconhecimento de voz neste celular.");
        }
    }

    @Override
    protected void onActivityResult(int codigo, int resultado, Intent dados) {
        super.onActivityResult(codigo, resultado, dados);
        if (codigo != OUVIR || resultado != RESULT_OK || dados == null) return;
        ArrayList<String> frases =
                dados.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (frases != null && !frases.isEmpty()) executar(frases.get(0));
    }

    private void executar(String frase) {
        String pedido = limpar(frase).replaceFirst("^jarvis[ ,]*", "");
        if (pedido.matches("^(abrir|abre|abra) .+")) {
            abrirApp(pedido.replaceFirst("^(abrir|abre|abra) (o |a )?", ""));
        } else if (pedido.contains("que horas")) {
            responder("Agora são " + new SimpleDateFormat("HH:mm",
                    new Locale("pt", "BR")).format(new Date()));
        } else {
            responder("Ainda não sei fazer isso. Você disse: " + frase);
        }
    }

    private void abrirApp(String nome) {
        PackageManager pm = getPackageManager();
        Intent filtro = new Intent(Intent.ACTION_MAIN);
        filtro.addCategory(Intent.CATEGORY_LAUNCHER);

        ResolveInfo escolhido = null;
        for (ResolveInfo app : pm.queryIntentActivities(filtro, 0)) {
            String rotulo = limpar(app.loadLabel(pm).toString());
            if (rotulo.equals(nome)) {
                escolhido = app;
                break;
            }
            if (escolhido == null && rotulo.contains(nome)) escolhido = app;
        }

        if (escolhido == null) {
            responder("Não encontrei o aplicativo " + nome);
            return;
        }
        responder("Abrindo " + escolhido.loadLabel(pm));
        startActivity(pm.getLaunchIntentForPackage(escolhido.activityInfo.packageName));
    }

    private String limpar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .trim();
    }

    private void responder(String texto) {
        tela.setText(texto);
        voz.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "jarvis");
    }

    @Override
    protected void onDestroy() {
        if (voz != null) voz.shutdown();
        super.onDestroy();
    }
}
