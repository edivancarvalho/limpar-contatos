package br.com.carvalloc.limpacontatos;

import android.content.ContentResolver;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Lê, agrupa, faz o backup (.vcf) e apaga os contatos do aparelho. */
final class Contatos {

    private Contatos() {}

    /** Um contato do aparelho (o "agregado" que o app Contatos mostra). */
    static final class Contato {
        final long id;
        final String lookup;
        final String nome;
        final List<String> telefones = new ArrayList<>();
        /** Quantos dados ele tem (telefones, e-mails, endereço…): o mais completo fica nos repetidos. */
        int dados;

        Contato(long id, String lookup, String nome) {
            this.id = id;
            this.lookup = lookup;
            this.nome = nome;
        }

        boolean semNome() {
            return nome == null || nome.trim().isEmpty() || apenasNumero(nome);
        }

        String titulo() {
            return semNome() ? "(sem nome)" : nome.trim();
        }

        String detalhe() {
            if (telefones.isEmpty()) return "sem número";
            return String.join(" · ", new LinkedHashSet<>(telefones));
        }
    }

    /** Nome que é só um número (o Android mostra o telefone no lugar do nome). */
    static boolean apenasNumero(String texto) {
        return texto.replaceAll("[\\s()+\\-.]", "").matches("\\d+");
    }

    static List<Contato> ler(ContentResolver cr) {
        Map<Long, Contato> porId = new LinkedHashMap<>();
        try (Cursor c = cr.query(ContactsContract.Contacts.CONTENT_URI,
                new String[] {ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY,
                        ContactsContract.Contacts.DISPLAY_NAME_PRIMARY},
                null, null, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY + " COLLATE LOCALIZED ASC")) {
            while (c != null && c.moveToNext()) {
                long id = c.getLong(0);
                porId.put(id, new Contato(id, c.getString(1), c.getString(2)));
            }
        }
        try (Cursor c = cr.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[] {ContactsContract.CommonDataKinds.Phone.CONTACT_ID, ContactsContract.CommonDataKinds.Phone.NUMBER},
                null, null, null)) {
            while (c != null && c.moveToNext()) {
                Contato contato = porId.get(c.getLong(0));
                String numero = c.getString(1);
                if (contato != null && numero != null && !numero.trim().isEmpty()) contato.telefones.add(numero.trim());
            }
        }
        try (Cursor c = cr.query(ContactsContract.Data.CONTENT_URI, new String[] {ContactsContract.Data.CONTACT_ID},
                null, null, null)) {
            while (c != null && c.moveToNext()) {
                Contato contato = porId.get(c.getLong(0));
                if (contato != null) contato.dados++;
            }
        }
        return new ArrayList<>(porId.values());
    }

    /**
     * O número "do jeito que importa" pra achar repetido: só dígitos, sem o 55 do Brasil e sem o 0 da operadora, e
     * sem o 9 a mais do celular (assim 62 99999-0000 e 62 9999-0000 são o mesmo). Com DDD: DDD + 8 últimos; sem DDD:
     * os 8 últimos. Menos de 8 dígitos (ex.: *144, 190) não entra.
     */
    static String chave(String numero) {
        String d = numero.replaceAll("\\D", "");
        if (d.startsWith("55") && d.length() >= 12) d = d.substring(2);
        while (d.startsWith("0") && d.length() > 10) d = d.substring(1);
        if (d.length() < 8) return null;
        if (d.length() == 11 && d.charAt(2) == '9') d = d.substring(0, 2) + d.substring(3);
        if (d.length() == 9 && d.charAt(0) == '9') d = d.substring(1);
        if (d.length() >= 10) return d.substring(0, 2) + d.substring(d.length() - 8);
        return d.substring(d.length() - 8);
    }

    /** Grupos de contatos com algum número em comum (cada contato num grupo só). */
    static List<List<Contato>> repetidos(List<Contato> todos) {
        Map<String, Integer> grupoDaChave = new HashMap<>();
        List<Set<Contato>> grupos = new ArrayList<>();
        for (Contato c : todos) {
            Integer grupo = null;
            for (String t : c.telefones) {
                String k = chave(t);
                if (k != null && grupoDaChave.containsKey(k)) {
                    grupo = grupoDaChave.get(k);
                    break;
                }
            }
            if (grupo == null) {
                grupos.add(new LinkedHashSet<>());
                grupo = grupos.size() - 1;
            }
            grupos.get(grupo).add(c);
            for (String t : c.telefones) {
                String k = chave(t);
                if (k != null) grupoDaChave.putIfAbsent(k, grupo);
            }
        }
        List<List<Contato>> repetidos = new ArrayList<>();
        for (Set<Contato> g : grupos) {
            if (g.size() > 1) {
                List<Contato> lista = new ArrayList<>(g);
                // o mais completo primeiro (com nome, mais dados): é o que fica
                lista.sort((a, b) -> {
                    if (a.semNome() != b.semNome()) return a.semNome() ? 1 : -1;
                    return Integer.compare(b.dados, a.dados);
                });
                repetidos.add(lista);
            }
        }
        return repetidos;
    }

    /** O cartão (.vcf) de cada contato, um atrás do outro: é o backup que volta tudo se abrir no celular. */
    static byte[] backup(ContentResolver cr, Collection<Contato> contatos) throws IOException {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        for (Contato c : contatos) {
            Uri uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, c.lookup);
            try (AssetFileDescriptor fd = cr.openAssetFileDescriptor(uri, "r")) {
                if (fd == null) throw new IOException("não deu pra ler " + c.titulo());
                try (InputStream in = fd.createInputStream()) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) saida.write(buf, 0, n);
                }
            }
        }
        return saida.toByteArray();
    }

    /** Apaga (o contato da conta Google vai pra lixeira do Google Contatos por 30 dias). Devolve quantos saíram. */
    static int apagar(ContentResolver cr, Collection<Contato> contatos) {
        int apagados = 0;
        for (Contato c : contatos) {
            Uri uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_LOOKUP_URI, c.lookup);
            if (cr.delete(uri, null, null) > 0) apagados++;
        }
        return apagados;
    }
}
