package br.edu.unespar.trabalho.util;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Gera a forma de comparação de textos nos filtros de busca. */
public final class PesquisaTextual {
    private static final Pattern MARCAS = Pattern.compile("\\p{M}+");

    private PesquisaTextual() { }

    public static String normalizar(String texto) {
        if (texto == null) return "";
        String decomposto = Normalizer.normalize(texto, Normalizer.Form.NFD);
        return MARCAS.matcher(decomposto).replaceAll("").toLowerCase(Locale.ROOT);
    }
}
