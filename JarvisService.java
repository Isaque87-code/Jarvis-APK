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
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.function.Consumer;

public class JarvisService extends Service {
    private static final String MODELO_IA = "gemini-3.8-flash";
    // Últimas perguntas e respostas, para entender a continuação da conversa
    private final List<JSONObject> conversa = new ArrayList<>();
    private final Handler fila = new Handler(Looper.getMainLooper());
    private Model modelo;
    private Recognizer leitor;
    private SpeechService vigia;
    private SpeechRecognizer ouvido;
    private TextToSpeech voz;
    private boolean iniciado, encerrado;
    private int tentativas;
    private PowerManager.WakeLock acordado;
    private ChatFlutuante chat;

    @Override
    public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        if (iniciado) {
            // Se a permissão foi dada depois, o botão aparece agora
            chat.mostrar();
            return START_NOT_STICKY;
        }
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

        // O chat funciona mesmo que o microfone ou o modelo de voz falhem
        chat = new ChatFlutuante(this, texto ->
                executar(texto, r -> {
                    if (!encerrado) chat.adicionar("Jarvis", r);
                }));
        chat.mostrar();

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
                    if (atalho(limpar(opcao), r2 -> falar(r2, "fim"))) return;
                }
                executar(f.get(0), r2 -> falar(r2, "fim"));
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

    // Abre WhatsApp ou email em pedidos de abrir ou frases bem curtas
    private boolean atalho(String o, Consumer<String> saida) {
        if (!o.matches("(abrir|abre|abra) .*") && o.split(" ").length > 2) return false;
        if (o.matches(".*(zap|whats|uats|wats|what's).*")) abrirApp("whatsapp", saida);
        else if (o.matches(".*(e-?mail|gmail|imeil).*")) abrirEmail(saida);
        else return false;
        return true;
    }

    private void executar(String original, Consumer<String> saida) {
        String p = limpar(original);
        if (atalho(p, saida)) return;
        if (p.matches("(abrir|abre|abra) .+")) {
            abrirApp(p.replaceFirst("(abrir|abre|abra) (o |a )?", ""), saida);
        } else if (p.matches("(me diz |diga )?que horas sao.*")) {
            saida.accept("Agora são " + new SimpleDateFormat("HH:mm", Locale.ROOT)
                    .format(new Date()));
        } else perguntar(original, saida);
    }

    // Envia a pergunta para a IA sem travar o app
    private void perguntar(String pergunta, Consumer<String> saida) {
        String chave = getSharedPreferences("jarvis", MODE_PRIVATE).getString("chave", "");
        if (chave.isEmpty()) {
            saida.accept("Salve a chave da IA no aplicativo.");
            return;
        }
        mostrar("Pensando...");
        new Thread(() -> {
            String resposta;
            try {
                resposta = consultar(chave, pergunta);
            } catch (Exception e) {
                resposta = "Não consegui falar com a inteligência artificial. " + e.getMessage();
            }
            String fala = resposta;
            fila.post(() -> { if (!encerrado) saida.accept(fala); });
        }).start();
    }

    private JSONObject mensagem(String papel, String texto) throws Exception {
        return new JSONObject().put("role", papel).put("parts",
                new JSONArray().put(new JSONObject().put("text", texto)));
    }

    private String consultar(String chave, String pergunta) throws Exception {
        JSONObject nova = mensagem("user", pergunta);
        JSONArray mensagens = new JSONArray();
        synchronized (conversa) {
            for (JSONObject m : conversa) mensagens.put(m);
        }
        mensagens.put(nova);

        String regras = "Você é Jarvis, um assistente de voz. Responda em português do Brasil, "
                + "em até três frases, sem markdown, listas ou emojis. Se não souber, diga. "
                + "Hoje é " + new SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).format(new Date()) + ".";
        JSONObject corpo = new JSONObject()
                .put("systemInstruction", new JSONObject().put("parts",
                        new JSONArray().put(new JSONObject().put("text", regras))))
                .put("contents", mensagens)
                // Pouco raciocínio para responder mais rápido
                .put("generationConfig", new JSONObject().put("thinkingConfig",
                        new JSONObject().put("thinkingLevel", "low")));

        HttpURLConnection c = (HttpURLConnection) new URL(
                "https://generativelanguage.googleapis.com/v1beta/models/"
                        + MODELO_IA + ":generateContent").openConnection();
        try {
            c.setRequestMethod("POST");
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("x-goog-api-key", chave);
            try (OutputStream saida = c.getOutputStream()) {
                saida.write(corpo.toString().getBytes(StandardCharsets.UTF_8));
            }
            int codigo = c.getResponseCode();
            if (codigo != 200) return "A inteligência artificial deu o erro " + codigo + ".";
            String json;
            try (InputStream entrada = c.getInputStream();
                 Scanner s = new Scanner(entrada, "UTF-8").useDelimiter("\\A")) {
                json = s.hasNext() ? s.next() : "";
            }
            JSONArray partes = new JSONObject(json).getJSONArray("candidates")
                    .getJSONObject(0).getJSONObject("content").getJSONArray("parts");
            StringBuilder texto = new StringBuilder();
            for (int i = 0; i < partes.length(); i++) {
                JSONObject parte = partes.getJSONObject(i);
                if (!parte.optBoolean("thought")) texto.append(parte.optString("text"));
            }
            String resposta = texto.toString().replaceAll("[*#`_]", "").trim();
            if (resposta.isEmpty()) return "Não recebi uma resposta.";
            synchronized (conversa) {
                conversa.add(nova);
                conversa.add(mensagem("model", resposta));
                while (conversa.size() > 10) conversa.remove(0);
            }
            return resposta;
        } finally {
            c.disconnect();
        }
    }

    private void abrirApp(String nome, Consumer<String> saida) {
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
            saida.accept("Não encontrei o aplicativo " + nome);
            return;
        }
        startActivity(pm.getLaunchIntentForPackage(achado.activityInfo.packageName));
        chat.fechar();
        saida.accept("Abrindo " + achado.loadLabel(pm));
    }

    private void abrirEmail(Consumer<String> saida) {
        Intent email = Intent.makeMainSelectorActivity(
                Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL);
        email.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(email);
            chat.fechar();
            saida.accept("Abrindo seu email");
        } catch (android.content.ActivityNotFoundException e) {
            saida.accept("Não encontrei um aplicativo de email");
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
        if (chat != null) chat.remover();
        parar();
        if (ouvido != null) ouvido.destroy();
        if (voz != null) voz.shutdown();
        if (acordado != null && acordado.isHeld()) acordado.release();
        super.onDestroy();
    }
}
