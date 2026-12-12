package cl.ipss.misionia.validation;

public final class DisponibilidadRespuesta {
    private DisponibilidadRespuesta() {}

    public static boolean esValida(String correcta, String opcionC, String opcionD) {
        if ("C".equals(correcta)) {
            return opcionC != null && !opcionC.isBlank();
        }
        if ("D".equals(correcta)) {
            return opcionD != null && !opcionD.isBlank();
        }
        return true;
    }
}
