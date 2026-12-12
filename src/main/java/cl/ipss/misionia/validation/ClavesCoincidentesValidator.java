package cl.ipss.misionia.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import cl.ipss.misionia.controller.AccesoController.Registro;

public class ClavesCoincidentesValidator implements ConstraintValidator<ClavesCoincidentes, Registro> {
    @Override
    public boolean isValid(Registro datos, ConstraintValidatorContext contexto) {
        if (datos == null || datos.confirmacion() == null || datos.confirmacion().isBlank()
                || datos.confirmacion().length() > Registro.MAX_LONGITUD_CONFIRMACION
                || datos.confirmacion().equals(datos.clave())) {
            return true;
        }

        contexto.disableDefaultConstraintViolation();
        contexto.buildConstraintViolationWithTemplate(contexto.getDefaultConstraintMessageTemplate())
                .addPropertyNode("confirmacion").addConstraintViolation();
        return false;
    }
}
