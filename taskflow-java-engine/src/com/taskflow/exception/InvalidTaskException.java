package com.taskflow.exception;

/**
 * Thrown when submitted task parameters violate domain validation rules.
 */
public class InvalidTaskException extends RuntimeException {

    public InvalidTaskException(String message) {
        super(message);
    }
}
