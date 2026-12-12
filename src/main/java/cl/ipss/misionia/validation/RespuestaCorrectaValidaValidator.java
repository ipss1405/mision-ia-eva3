package cl.ipss.misionia.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import cl.ipss.misionia.dto.DesafioFormulario;

public class RespuestaCorrectaValidaValidator implements ConstraintValidator<RespuestaCorrectaValida, DesafioFormulario> {
    @Override
    public boolean isValid(DesafioFormulario datos, ConstraintValidatorContext contexto) {
        if (datos == null || datos.isRespuestaDisponible()) {
            return true;
        }

        contexto.disableDefaultConstraintViolation();
        contexto.buildConstraintViolationWithTemplate(contexto.getDefaultConstraintMessageTemplate())
                .addPropertyNode("respuestaDisponible").addConstraintViolation();
        return false;
    }
}
