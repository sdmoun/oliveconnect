package com.oliveconnect.common.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * IllegalArgumentException est une exception technique générique, levée par
 * n'importe quel code bugué (y compris hors de nos classes métier) — elle ne
 * doit PAS avoir de handler dédié qui la classerait en « 400 requête
 * invalide » : un vrai bug doit remonter en 500, visible comme tel. Les
 * validations métier volontaires (rôle non autorisé, champ incohérent avec
 * un autre) utilisent RequeteInvalideException à la place, qui a son propre
 * handler → 400.
 */
class GlobalExceptionHandlerTest {

    @Test
    void illegalArgumentException_nAPasDeHandlerDedie() {
        boolean handlerDedie = Arrays.stream(GlobalExceptionHandler.class.getMethods())
                .filter(m -> m.isAnnotationPresent(ExceptionHandler.class))
                .flatMap(m -> Arrays.stream(m.getAnnotation(ExceptionHandler.class).value()))
                .anyMatch(type -> type.equals(IllegalArgumentException.class));

        assertFalse(handlerDedie,
                "IllegalArgumentException ne doit pas avoir de handler dédié, sinon un vrai bug serait masqué en 400");
    }

    @Test
    void illegalArgumentException_nonGeree_tombeSurLeHandlerGenerique_500() {
        ResponseEntity<ErrorResponse> reponse = new GlobalExceptionHandler().handleGeneric(new IllegalArgumentException("bug"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, reponse.getStatusCode());
    }

    @Test
    void requeteInvalideException_aSonPropreHandler_400() {
        ResponseEntity<ErrorResponse> reponse = new GlobalExceptionHandler()
                .handleRequeteInvalide(new RequeteInvalideException("motif métier"));

        assertEquals(HttpStatus.BAD_REQUEST, reponse.getStatusCode());
    }
}
