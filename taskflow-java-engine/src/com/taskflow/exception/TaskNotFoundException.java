package com.taskflow.exception;

/**
 * Thrown when a requested task ID does not exist in the repository.
 */
public class TaskNotFoundException extends RuntimeException {

    public TaskNotFoundException(long taskId) {
        super("Task not found with ID: " + taskId);
    }
}
