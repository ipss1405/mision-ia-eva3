package cl.ipss.misionia.controller;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Exporta los informes de texto paginados con una fuente estándar de PDF. */
final class InformeDocentePdf {
    private static final Charset TEXTO = Charset.forName("windows-1252");
    private static final int LINEAS_POR_PAGINA = 51;

    private InformeDocentePdf() {}

    static byte[] generar(String titulo, List<String> contenido) {
        var lineas = new ArrayList<String>();
        contenido.forEach(linea -> envolver(linea, lineas));
        if (lineas.isEmpty()) lineas.add("Sin registros.");
        var objetos = new ArrayList<String>();
        objetos.add("<< /Type /Catalog /Pages 2 0 R >>");
        objetos.add("");
        objetos.add("<< /Type /Font /Subtype /Type1 /BaseFont /Courier /Encoding /WinAnsiEncoding >>");
        StringBuilder paginas = new StringBuilder();
        for (int inicio = 0; inicio < lineas.size(); inicio += LINEAS_POR_PAGINA) {
            int pagina = objetos.size() + 1;
            paginas.append(pagina).append(" 0 R ");
            objetos.add("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] "
                    + "/Resources << /Font << /F1 3 0 R >> >> /Contents " + (pagina + 1) + " 0 R >>");
            var flujo = new StringBuilder("BT /F1 16 Tf 42 794 Td ")
                    .append(literal(titulo)).append(" Tj /F1 10 Tf 0 -26 Td 13 TL ");
            for (var linea : lineas.subList(inicio, Math.min(inicio + LINEAS_POR_PAGINA, lineas.size()))) {
                flujo.append(literal(linea)).append(" Tj T* ");
            }
            flujo.append("ET");
            String paginaTexto = flujo.toString();
            objetos.add("<< /Length " + paginaTexto.getBytes(TEXTO).length + " >>\nstream\n"
                    + paginaTexto + "\nendstream");
        }
        objetos.set(1, "<< /Type /Pages /Kids [" + paginas + "] /Count " + (objetos.size() - 3) / 2 + " >>");
        var salida = new ByteArrayOutputStream();
        escribir(salida, "%PDF-1.4\n");
        var posiciones = new ArrayList<Integer>();
        for (int i = 0; i < objetos.size(); i++) {
            posiciones.add(salida.size());
            escribir(salida, (i + 1) + " 0 obj\n" + objetos.get(i) + "\nendobj\n");
        }
        int indice = salida.size();
        escribir(salida, "xref\n0 " + (objetos.size() + 1) + "\n0000000000 65535 f \n");
        posiciones.forEach(pos -> escribir(salida, String.format(Locale.ROOT, "%010d 00000 n \n", pos)));
        escribir(salida, "trailer\n<< /Size " + (objetos.size() + 1) + " /Root 1 0 R >>\nstartxref\n" + indice + "\n%%EOF\n");
        return salida.toByteArray();
    }

    private static void envolver(String contenido, List<String> lineas) {
        String resto = contenido.replaceAll("\\s+", " ").strip();
        while (resto.length() > 84) {
            int corte = resto.lastIndexOf(' ', 84);
            if (corte <= 0) corte = 84;
            lineas.add(resto.substring(0, corte));
            resto = resto.substring(corte).stripLeading();
        }
        lineas.add(resto);
    }

    private static String literal(String valor) {
        return "(" + valor.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)") + ")";
    }

    private static void escribir(ByteArrayOutputStream salida, String texto) {
        salida.writeBytes(texto.getBytes(TEXTO));
    }
}