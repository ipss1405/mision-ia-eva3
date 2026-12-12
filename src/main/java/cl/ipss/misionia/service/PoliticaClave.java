package cl.ipss.misionia.service;

import java.nio.charset.StandardCharsets;

public final class PoliticaClave {
    private PoliticaClave() {}

    public static boolean esValida(String clave) {
        return clave != null && !clave.isBlank() && clave.length() >= 8
                && clave.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
