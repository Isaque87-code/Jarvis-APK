package com.exemplo.jarvis;

import android.app.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.os.*;
import android.speech.*;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.SpeechService;
import org.vosk.android.StorageService;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.*;

public class JarvisService extends Service {
    private final Handler fila = new Handler(Looper.getMainLooper());
    private Model modelo;
    private Recognizer leitor;
    private SpeechService vigia;
    private SpeechRecognizer ouvido;
    private TextToSpeech voz;
    private boolean iniciado, encerrado;
    private int tentativas;
    private PowerManager.WakeLock acordado;

    @Override
    public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        if (iniciado) return START_NOT_STICKY;
        iniciado = true;
        // Mantém o processador ativo com a tela apagada
        acordado = getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jarvis:escuta");
        acordado.acquire();
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("jarvis", "Jarvis", NotificationManager.IMPORTANCE_LOW));
        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(1, aviso("Carregando..."),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else startForeground(1, aviso("Carregando..."));

        voz = new TextToSpeech(this, s -> {
            voz.setLanguage(new Locale("pt", "BR"));
            voz.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String u) { }
                @Override public void onError(String u) { fila.post(() -> vigiar()); }
                @Override public void onDone(String u) {
                    fila.post(() -> { if (u.equals("sim")) { tentativas = 0; pedido(); }
                        else if (u.equals("repetir")) pedido();
                        else vigiar(); });
                }
            });
        });
        StorageService.unpack(this, "model-pt", "model", m -> {
            modelo = m;
            vigiar();
        }, e -> mostrar("Erro no modelo: " + e.getMessage()));
        return START_NOT_STICKY;
    }

    private Notification aviso(String texto) {
        PendingIntent abrir = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "jarvis")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("Jarvis").setContentText(texto)
                .setContentIntent(abrir).build();
    }

    private void mostrar(String texto) {
        getSystemService(NotificationManager.class).notify(1, aviso(texto));
    }

    // Espera o chamado, sem usar a internet
    private void vigiar() {
        if (encerrado || modelo == null) return;
        parar();
        try {
            leitor = new Recognizer(modelo, 16000f);
            vigia = new SpeechService(leitor, 16000f);
            vigia.startListening(new org.vosk.android.RecognitionListener() {
                @Override public void onPartialResult(String h) { conferir(h); }
                @Override public void onResult(String h) { conferir(h); }
                @Override public void onFinalResult(String h) { }
                @Override public void onError(Exception e) { mostrar("Erro no microfone"); }
                @Override public void onTimeout() { }
            });
        } catch (Exception e) {
            mostrar("Erro: " + e.getMessage());
        }
    }

    private void conferir(String json) {
        if (vigia == null) return;
        String ouvi = limpar(json.replaceAll("[{}\":]|partial|text", " "));
        if (ouvi.isEmpty()) return;
        mostrar("Ouvi: " + ouvi);
        if (ouvi.matches("(?s).*\\b(jarvis|jarbas|jarves|javis|jardim|charles)\\b.*")) {
            parar();
            falar("Sim?", "sim");
        }
    }

    private void parar() {
        if (vigia != null) {
            vigia.stop();
            vigia.shutdown();
            vigia = null;
            leitor.close();
        }
    }

    // Depois do chamado, usa o reconhecimento de voz do Android
    private void pedido() {
        if (encerrado) return;
        if (ouvido != null) ouvido.destroy();
        ouvido = SpeechRecognizer.createSpeechRecognizer(this);
        ouvido.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle b) { mostrar("Pode falar"); }
            @Override public void onBeginningOfSpeech() { }
            @Override public void onRmsChanged(float v) { }
            @Override public void onBufferReceived(byte[] b) { }
            @Override public void onEndOfSpeech() { }
            @Override public void onPartialResults(Bundle b) { }
            @Override public void onEvent(int t, Bundle b) { }
            @Override public void onError(int erro) {
                // 6 = silêncio, 7 = não entendeu: dá mais uma chance
                if ((erro == 6 || erro == 7) && tentativas++ < 1) {
                    falar("Não entendi, repita.", "repetir");
                } else {
                    mostrar("Erro de voz " + erro);
                    vigiar();
                }
            }
            @Override public void onResults(Bundle r) {
                ArrayList<String> f = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (f == null || f.isEmpty()) { vigiar(); return; }
                // Procura o WhatsApp em todas as versões que o Android entendeu
                for (String opcao : f) {
                    if (limpar(opcao).matches(".*(zap|whats|uats|wats|what's).*")) {
                        abrirApp("whatsapp");
                        return;
                    }
                    if (limpar(opcao).matches(".*(e-?mail|gmail|imeil).*")) {
                        abrirEmail();
                        return;
                    }
                }
                executar(limpar(f.get(0)));
            }
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR");
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
        if (Build.VERSION.SDK_INT >= 33) {
            i.putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS,
                    new ArrayList<>(Arrays.asList("WhatsApp", "abrir WhatsApp",
                            "abrir zap", "abrir email", "abrir YouTube", "que horas são")));
        }
        ouvido.startListening(i);
    }

    private void executar(String p) {
        if (p.matches("(abrir|abre|abra) .+")) {
            abrirApp(p.replaceFirst("(abrir|abre|abra) (o |a )?", ""));
        } else if (p.contains("que horas")) {
            falar("Agora são " + new SimpleDateFormat("HH:mm", Locale.ROOT)
                    .format(new Date()), "fim");
        } else falar("Ouvi " + p + ". Ainda não sei fazer isso.", "fim");
    }

    private void abrirApp(String nome) {
        PackageManager pm = getPackageManager();
        Intent filtro = new Intent(Intent.ACTION_MAIN);
        filtro.addCategory(Intent.CATEGORY_LAUNCHER);
        ResolveInfo achado = null;
        for (ResolveInfo app : pm.queryIntentActivities(filtro, 0)) {
            String rotulo = limpar(app.loadLabel(pm).toString());
            if (rotulo.equals(nome)) { achado = app; break; }
            if (achado == null && rotulo.contains(nome)) achado = app;
        }
        if (achado == null) {
            falar("Não encontrei o aplicativo " + nome, "fim");
            return;
        }
        startActivity(pm.getLaunchIntentForPackage(achado.activityInfo.packageName));
        falar("Abrindo " + achado.loadLabel(pm), "fim");
    }

    private void abrirEmail() {
        Intent email = Intent.makeMainSelectorActivity(
                Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL);
        email.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(email);
            falar("Abrindo seu email", "fim");
        } catch (android.content.ActivityNotFoundException e) {
            falar("Não encontrei um aplicativo de email", "fim");
        }
    }

    private String limpar(String t) {
        return Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).trim();
    }

    private void falar(String texto, String id) {
        mostrar(texto);
        voz.speak(texto, TextToSpeech.QUEUE_FLUSH, null, id);
    }

    @Override
    public void onDestroy() {
        encerrado = true;
        parar();
        if (ouvido != null) ouvido.destroy();
        if (voz != null) voz.shutdown();
        if (acordado != null && acordado.isHeld()) acordado.release();
        super.onDestroy();
    }
}
