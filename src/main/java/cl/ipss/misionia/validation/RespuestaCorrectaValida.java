package cl.ipss.misionia.validation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = RespuestaCorrectaValidaValidator.class)
public @interface RespuestaCorrectaValida {
    String message() default "La alternativa correcta debe tener texto.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
