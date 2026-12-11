package com.sodepa.erp.share.password;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Politique de robustesse d'un mot de passe, contrôlée sur un objet qui expose
 * le mot de passe à vérifier ({@link StrongPasswordSubject}).
 *
 * <p>Se pose sur le type de la requête, jamais sur le paramètre d'un
 * contrôleur : la violation est rattachée au champ {@code password}, et Spring,
 * qui valide alors le paramètre comme un argument de méthode, échoue à
 * rattacher ce nœud ({@code NullPointerException} sur {@code parameterIndex}) :
 * l'utilisateur recevait 500 au lieu de 400 (#223). {@code PARAMETER} est donc
 * retiré des cibles, pour que l'erreur ne puisse plus revenir.</p>
 */
@Target({ElementType.FIELD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = StrongPasswordValidator.class)
public @interface StrongPassword {
    String message() default "INVALID_PASSWORD_STRONG";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
