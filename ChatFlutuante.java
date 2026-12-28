package com.exemplo.jarvis;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.function.Consumer;

// Botão flutuante que abre um chat por cima de outros apps
class ChatFlutuante {
    private final Context tela;
    private final WindowManager janelas;
    private final TextView bolha;
    private final LinearLayout painel, mensagens;
    private final ScrollView rolagem;
    private final WindowManager.LayoutParams posBolha, posPainel;
    private boolean bolhaNaTela, painelNaTela;

    ChatFlutuante(Context contexto, Consumer<String> aoEnviar) {
        tela = new ContextThemeWrapper(contexto, android.R.style.Theme_DeviceDefault);
        janelas = contexto.getSystemService(WindowManager.class);

        bolha = new TextView(tela);
        bolha.setText("J");
        bolha.setTextSize(24);
        bolha.setTextColor(Color.WHITE);
        bolha.setGravity(Gravity.CENTER);
        GradientDrawable circulo = fundo(Color.rgb(126, 58, 242), 0);
        circulo.setShape(GradientDrawable.OVAL);
        bolha.setBackground(circulo);
        posBolha = posicao(dp(56), dp(56), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        posBolha.gravity = Gravity.TOP | Gravity.START;
        posBolha.y = dp(160);
        bolha.setOnClickListener(v -> abrir());
        arrastar();

        painel = new LinearLayout(tela);
        painel.setOrientation(LinearLayout.VERTICAL);
        painel.setPadding(dp(12), dp(8), dp(12), dp(8));
        painel.setBackground(fundo(Color.rgb(30, 14, 48), dp(16)));

        Button fechar = new Button(tela);
        fechar.setText("Fechar chat");
        fechar.setOnClickListener(v -> fechar());
        painel.addView(fechar);

        mensagens = new LinearLayout(tela);
        mensagens.setOrientation(LinearLayout.VERTICAL);
        rolagem = new ScrollView(tela);
        rolagem.addView(mensagens);
        painel.addView(rolagem, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout linha = new LinearLayout(tela);
        EditText campo = new EditText(tela);
        campo.setHint("Digite sua pergunta");
        campo.setTextColor(Color.WHITE);
        campo.setHintTextColor(Color.LTGRAY);
        campo.setMaxLines(3);
        linha.addView(campo, new LinearLayout.LayoutParams(0, -2, 1));
        Button enviar = new Button(tela);
        enviar.setText("Enviar");
        enviar.setOnClickListener(v -> {
            String texto = campo.getText().toString().trim();
            if (texto.isEmpty()) return;
            campo.setText("");
            adicionar("Você", texto);
            aoEnviar.accept(texto);
        });
        linha.addView(enviar);
        painel.addView(linha);

        int altura = tela.getResources().getDisplayMetrics().heightPixels / 2;
        posPainel = posicao(-1, altura, WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        posPainel.gravity = Gravity.TOP;
        posPainel.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
    }

    void mostrar() {
        // Precisa da permissão do botão 1 do aplicativo
        if (bolhaNaTela || painelNaTela || !Settings.canDrawOverlays(tela)) return;
        janelas.addView(bolha, posBolha);
        bolhaNaTela = true;
    }

    private void abrir() {
        remover();
        janelas.addView(painel, posPainel);
        painelNaTela = true;
    }

    void fechar() {
        if (!painelNaTela) return;
        remover();
        mostrar();
    }

    void remover() {
        if (bolhaNaTela) janelas.removeView(bolha);
        if (painelNaTela) janelas.removeView(painel);
        bolhaNaTela = painelNaTela = false;
    }

    void adicionar(String quem, String texto) {
        TextView t = new TextView(tela);
        t.setText(quem + ": " + texto);
        t.setTextSize(16);
        t.setTextColor(quem.equals("Jarvis") ? Color.rgb(255, 214, 170) : Color.WHITE);
        t.setPadding(0, dp(6), 0, dp(6));
        t.setTextIsSelectable(true);
        mensagens.addView(t);
        rolagem.post(() -> rolagem.fullScroll(ScrollView.FOCUS_DOWN));
    }

    // Permite mover a bolha com o dedo; um toque curto abre o chat
    private void arrastar() {
        final float[] inicio = new float[4];
        final boolean[] moveu = new boolean[1];
        bolha.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                inicio[0] = e.getRawX();
                inicio[1] = e.getRawY();
                inicio[2] = posBolha.x;
                inicio[3] = posBolha.y;
                moveu[0] = false;
            } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                float dx = e.getRawX() - inicio[0], dy = e.getRawY() - inicio[1];
                if (Math.abs(dx) > dp(8) || Math.abs(dy) > dp(8)) moveu[0] = true;
                if (moveu[0]) {
                    posBolha.x = (int) (inicio[2] + dx);
                    posBolha.y = (int) (inicio[3] + dy);
                    janelas.updateViewLayout(bolha, posBolha);
                }
            } else if (e.getAction() == MotionEvent.ACTION_UP && !moveu[0]) {
                v.performClick();
            }
            return true;
        });
    }

    private WindowManager.LayoutParams posicao(int largura, int altura, int opcoes) {
        return new WindowManager.LayoutParams(largura, altura,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                opcoes, PixelFormat.TRANSLUCENT);
    }

    private GradientDrawable fundo(int cor, int canto) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor);
        g.setCornerRadius(canto);
        return g;
    }

    private int dp(int valor) {
        return Math.round(valor * tela.getResources().getDisplayMetrics().density);
    }
}
