package br.com.carvalloc.limpacontatos;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import br.com.carvalloc.limpacontatos.Contatos.Contato;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Limpa Contatos: mostra os repetidos, os sem nome, os sem número (ou todos), deixa marcar, salva um backup .vcf em
 * Downloads e só então apaga. Nada sai do celular: o app não usa internet.
 */
public class MainActivity extends Activity {

    private static final int PEDIDO_PERMISSAO = 1;
    private static final int VERDE = Color.rgb(30, 77, 82);

    private enum Filtro { REPETIDOS("Repetidos"), SEM_NOME("Sem nome"), SEM_NUMERO("Sem número"), TODOS("Todos");
        final String rotulo;
        Filtro(String rotulo) { this.rotulo = rotulo; }
    }

    /** Uma linha da lista: cabeçalho de um grupo de repetidos (contato nulo) ou um contato. */
    private static final class Linha {
        final String cabecalho;
        final Contato contato;
        final boolean fica;
        Linha(String cabecalho, Contato contato, boolean fica) {
            this.cabecalho = cabecalho;
            this.contato = contato;
            this.fica = fica;
        }
    }

    private List<Contato> todos = new ArrayList<>();
    private final List<Linha> linhas = new ArrayList<>();
    private final Set<Contato> marcados = new LinkedHashSet<>();
    private Filtro filtro = Filtro.REPETIDOS;
    private String busca = "";

    private TextView resumo;
    private Button botaoApagar;
    private Button botaoMarcar;
    private final List<Button> botoesFiltro = new ArrayList<>();
    private final Adaptador adaptador = new Adaptador();

    @Override
    protected void onCreate(Bundle salvo) {
        super.onCreate(salvo);
        montarTela();
        if (temPermissao()) carregar();
        else requestPermissions(new String[] {Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS}, PEDIDO_PERMISSAO);
    }

    private boolean temPermissao() {
        return checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int codigo, String[] permissoes, int[] resultados) {
        if (temPermissao()) carregar();
        else resumo.setText("Sem a permissão de contatos o app não consegue ler nem apagar. "
                + "Libere em Configurações → Apps → Limpa Contatos → Permissões.");
    }

    // ---- tela ----

    private int dp(int valor) {
        return Math.round(valor * getResources().getDisplayMetrics().density);
    }

    private void montarTela() {
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);

        HorizontalScrollView rolagem = new HorizontalScrollView(this);
        LinearLayout filtros = new LinearLayout(this);
        filtros.setPadding(dp(8), dp(8), dp(8), 0);
        for (Filtro f : Filtro.values()) {
            Button b = new Button(this);
            b.setAllCaps(false);
            b.setText(f.rotulo);
            b.setOnClickListener(v -> trocarFiltro(f));
            filtros.addView(b);
            botoesFiltro.add(b);
        }
        rolagem.addView(filtros);
        raiz.addView(rolagem);

        EditText campoBusca = new EditText(this);
        campoBusca.setHint("🔍 Pesquisar por nome ou número");
        campoBusca.setSingleLine(true);
        campoBusca.setInputType(InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams pBusca = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pBusca.setMargins(dp(12), dp(4), dp(12), 0);
        campoBusca.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence t, int a, int b, int c) {}
            public void onTextChanged(CharSequence t, int a, int b, int c) {}
            public void afterTextChanged(Editable t) {
                busca = t.toString().trim();
                montarLinhas(false); // pesquisar não mexe no que já está marcado
            }
        });
        raiz.addView(campoBusca, pBusca);

        resumo = new TextView(this);
        resumo.setPadding(dp(16), dp(8), dp(16), dp(8));
        resumo.setText("Lendo os contatos…");
        raiz.addView(resumo);

        ListView lista = new ListView(this);
        lista.setAdapter(adaptador);
        lista.setOnItemClickListener((pai, v, posicao, id) -> {
            Linha l = linhas.get(posicao);
            if (l.contato != null) alternar(l.contato);
        });
        raiz.addView(lista, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout rodape = new LinearLayout(this);
        rodape.setPadding(dp(8), dp(4), dp(8), dp(8));
        botaoMarcar = new Button(this);
        botaoMarcar.setAllCaps(false);
        botaoMarcar.setOnClickListener(v -> marcarTodos());
        botaoApagar = new Button(this);
        botaoApagar.setAllCaps(false);
        botaoApagar.setTextColor(Color.WHITE);
        botaoApagar.setBackgroundColor(Color.rgb(198, 40, 40));
        botaoApagar.setOnClickListener(v -> confirmarApagar());
        rodape.addView(botaoMarcar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams pApagar = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        pApagar.leftMargin = dp(8);
        rodape.addView(botaoApagar, pApagar);
        raiz.addView(rodape);

        setContentView(raiz);
        atualizarBotoes();
    }

    private void carregar() {
        resumo.setText("Lendo os contatos…");
        new Thread(() -> {
            List<Contato> lidos = Contatos.ler(getContentResolver());
            runOnUiThread(() -> {
                todos = lidos;
                marcados.clear();
                trocarFiltro(filtro);
            });
        }).start();
    }

    private void trocarFiltro(Filtro novo) {
        filtro = novo;
        marcados.clear();
        montarLinhas(true);
    }

    /** Casa com a pesquisa: parte do nome (sem ligar para maiúscula) ou parte do número (só os dígitos). */
    private boolean casa(Contato c) {
        if (busca.isEmpty()) return true;
        if (c.nome != null && c.nome.toLowerCase(Locale.ROOT).contains(busca.toLowerCase(Locale.ROOT))) return true;
        String digitos = busca.replaceAll("\\D", "");
        if (digitos.isEmpty()) return false;
        for (String t : c.telefones) if (t.replaceAll("\\D", "").contains(digitos)) return true;
        return false;
    }

    private void montarLinhas(boolean sugerir) {
        linhas.clear();
        switch (filtro) {
            case REPETIDOS -> {
                List<List<Contato>> grupos = Contatos.repetidos(todos);
                grupos.removeIf(g -> g.stream().noneMatch(this::casa)); // mostra o grupo inteiro se alguém dele casa
                for (List<Contato> g : grupos) {
                    linhas.add(new Linha(g.get(0).detalhe(), null, false));
                    for (int i = 0; i < g.size(); i++) {
                        linhas.add(new Linha(null, g.get(i), i == 0));
                        if (sugerir && i > 0) marcados.add(g.get(i)); // sugestão: fica o mais completo, os outros já vêm marcados
                    }
                }
                resumo.setText(grupos.isEmpty() ? (busca.isEmpty() ? "Nenhum contato repetido. 👍" : "Nada encontrado na pesquisa.")
                        : grupos.size() + (grupos.size() == 1 ? " número repetido" : " números repetidos")
                        + ". Fica o mais completo (marcado com ★); os outros já vêm marcados para apagar — confira antes.");
            }
            case SEM_NOME -> preencher(c -> c.semNome(), "sem nome");
            case SEM_NUMERO -> preencher(c -> c.telefones.isEmpty(), "sem número");
            case TODOS -> preencher(c -> true, "no celular");
        }
        adaptador.notifyDataSetChanged();
        atualizarBotoes();
    }

    private interface Regra { boolean vale(Contato c); }

    private void preencher(Regra regra, String rotulo) {
        int n = 0;
        for (Contato c : todos) {
            if (regra.vale(c) && casa(c)) {
                linhas.add(new Linha(null, c, false));
                n++;
            }
        }
        resumo.setText(n == 0 ? (busca.isEmpty() ? "Nenhum contato " + rotulo + "." : "Nada encontrado na pesquisa.")
                : n + (n == 1 ? " contato " : " contatos ") + rotulo + ". Toque para marcar os que quer apagar.");
    }

    private void alternar(Contato c) {
        if (!marcados.remove(c)) marcados.add(c);
        adaptador.notifyDataSetChanged();
        atualizarBotoes();
    }

    private List<Contato> visiveis() {
        List<Contato> lista = new ArrayList<>();
        for (Linha l : linhas) if (l.contato != null) lista.add(l.contato);
        return lista;
    }

    private void marcarTodos() {
        List<Contato> lista = visiveis();
        if (marcados.containsAll(lista)) marcados.clear();
        else marcados.addAll(lista);
        adaptador.notifyDataSetChanged();
        atualizarBotoes();
    }

    private void atualizarBotoes() {
        for (int i = 0; i < botoesFiltro.size(); i++) {
            boolean ativo = Filtro.values()[i] == filtro;
            botoesFiltro.get(i).setTypeface(null, ativo ? Typeface.BOLD : Typeface.NORMAL);
            botoesFiltro.get(i).setTextColor(ativo ? VERDE : Color.DKGRAY);
        }
        List<Contato> lista = visiveis();
        botaoMarcar.setText(!lista.isEmpty() && marcados.containsAll(lista) ? "Desmarcar todos" : "Marcar todos");
        botaoMarcar.setEnabled(!lista.isEmpty());
        botaoApagar.setText(marcados.isEmpty() ? "Apagar" : "Apagar " + marcados.size());
        botaoApagar.setEnabled(!marcados.isEmpty());
        botaoApagar.setAlpha(marcados.isEmpty() ? 0.4f : 1f);
    }

    // ---- apagar (com backup antes) ----

    private void confirmarApagar() {
        if (marcados.isEmpty()) return;
        int n = marcados.size();
        new AlertDialog.Builder(this)
                .setTitle("Apagar " + n + (n == 1 ? " contato?" : " contatos?"))
                .setMessage("Antes de apagar, o app salva um backup (arquivo .vcf) na pasta Downloads. Se se arrepender, "
                        + "é só abrir esse arquivo no celular que os contatos voltam.\n\n"
                        + "Contato da conta Google também some dos outros aparelhos dessa conta (fica 30 dias na lixeira "
                        + "do Google Contatos).\n\n"
                        + "No WhatsApp as conversas continuam; só o nome some e aparece o número no lugar.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Fazer backup e apagar", (d, w) -> apagar())
                .show();
    }

    private void apagar() {
        List<Contato> lista = new ArrayList<>(marcados);
        botaoApagar.setEnabled(false);
        resumo.setText("Salvando o backup…");
        new Thread(() -> {
            String arquivo;
            try {
                arquivo = salvarBackup(Contatos.backup(getContentResolver(), lista));
            } catch (IOException | RuntimeException e) {
                runOnUiThread(() -> {
                    aviso("Não apaguei nada", "Não deu para salvar o backup, então nenhum contato foi apagado.\n\n" + e.getMessage());
                    atualizarBotoes();
                });
                return;
            }
            int apagados = Contatos.apagar(getContentResolver(), lista);
            runOnUiThread(() -> {
                aviso("Pronto", apagados + (apagados == 1 ? " contato apagado." : " contatos apagados.")
                        + "\n\nBackup salvo em Downloads: " + arquivo);
                carregar();
            });
        }).start();
    }

    private String salvarBackup(byte[] vcf) throws IOException {
        String nome = "contatos-backup-" + new SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.ROOT).format(new java.util.Date()) + ".vcf";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Downloads.DISPLAY_NAME, nome);
            v.put(MediaStore.Downloads.MIME_TYPE, "text/x-vcard");
            Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new IOException("a pasta Downloads não aceitou o arquivo");
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IOException("a pasta Downloads não aceitou o arquivo");
                out.write(vcf);
            }
        } else {
            if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[] {Manifest.permission.WRITE_EXTERNAL_STORAGE}, PEDIDO_PERMISSAO);
                throw new IOException("libere o acesso aos arquivos e toque em Apagar de novo");
            }
            File pasta = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (!pasta.exists() && !pasta.mkdirs()) throw new IOException("não achei a pasta Downloads");
            try (FileOutputStream out = new FileOutputStream(new File(pasta, nome))) {
                out.write(vcf);
            }
        }
        return nome;
    }

    private void aviso(String titulo, String texto) {
        new AlertDialog.Builder(this).setTitle(titulo).setMessage(texto).setPositiveButton("OK", null).show();
    }

    // ---- lista ----

    private final class Adaptador extends BaseAdapter {
        @Override public int getCount() { return linhas.size(); }
        @Override public Object getItem(int i) { return linhas.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int i) { return linhas.get(i).contato == null ? 0 : 1; }
        @Override public boolean isEnabled(int i) { return linhas.get(i).contato != null; }

        @Override
        public View getView(int i, View reaproveitar, ViewGroup pai) {
            Linha l = linhas.get(i);
            if (l.contato == null) {
                TextView t = reaproveitar instanceof TextView tv ? tv : new TextView(MainActivity.this);
                t.setPadding(dp(16), dp(14), dp(16), dp(4));
                t.setTypeface(null, Typeface.BOLD);
                t.setTextColor(VERDE);
                t.setText("Número " + l.cabecalho);
                return t;
            }
            LinearLayout linha;
            CheckBox caixa;
            TextView texto;
            if (reaproveitar instanceof LinearLayout ll) {
                linha = ll;
                caixa = (CheckBox) ll.getChildAt(0);
                texto = (TextView) ll.getChildAt(1);
            } else {
                linha = new LinearLayout(MainActivity.this);
                linha.setGravity(Gravity.CENTER_VERTICAL);
                linha.setPadding(dp(8), dp(6), dp(16), dp(6));
                caixa = new CheckBox(MainActivity.this);
                caixa.setClickable(false);
                caixa.setFocusable(false);
                texto = new TextView(MainActivity.this);
                linha.addView(caixa);
                linha.addView(texto, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            Contato c = l.contato;
            caixa.setChecked(marcados.contains(c));
            texto.setText((l.fica ? "★ " : "") + c.titulo() + "\n" + c.detalhe());
            return linha;
        }
    }
}
