package cl.ipss.misionia.repository;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;

public final class BusquedaDocente {
    private static final Pattern DIACRITICOS = Pattern.compile("\\p{M}+");
    private static final String ORIGEN;
    private static final String DESTINO;

    static {
        var origen = new StringBuilder();
        var destino = new StringBuilder();
        for (char letra = '\u00c0'; letra <= '\u024f'; letra++) {
            String normalizada = normalizar(String.valueOf(letra));
            if (normalizada.length() == 1 && normalizada.charAt(0) >= 'a'
                    && normalizada.charAt(0) <= 'z' && letra != normalizada.charAt(0)) {
                origen.append(letra);
                destino.append(normalizada);
            }
        }
        // TRANSLATE elimina los caracteres del origen sin posición equivalente en el destino.
        for (char marca = '\u0300'; marca <= '\u036f'; marca++) origen.append(marca);
        ORIGEN = origen.toString();
        DESTINO = destino.toString();
    }

    private BusquedaDocente() {}

    public static String normalizar(String texto) {
        return DIACRITICOS.matcher(Normalizer.normalize(texto, Normalizer.Form.NFD)).replaceAll("")
                .strip().toLowerCase(Locale.ROOT);
    }

    public static List<String> terminos(String buscar) {
        String texto = normalizar(buscar);
        return texto.isEmpty() ? List.of() : List.of(texto.split("(?U)\\s+"));
    }

    public static Predicate contiene(CriteriaBuilder cb, Expression<String> texto, String buscar) {
        var terminos = terminos(buscar);
        if (terminos.isEmpty()) return cb.conjunction();
        var plegado = cb.function("translate", String.class, cb.lower(texto), cb.literal(ORIGEN), cb.literal(DESTINO));
        return cb.and(terminos.stream().map(termino -> cb.gt(cb.locate(plegado, termino), 0))
                .toArray(Predicate[]::new));
    }
}
