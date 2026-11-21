package com.oliveconnect.common.exception;

public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }

    public static ResourceNotFoundException of(String entity, String id) {
        return new ResourceNotFoundException(entity + " introuvable avec id=" + id);
    }
}
