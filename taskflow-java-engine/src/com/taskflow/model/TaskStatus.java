package com.taskflow.model;

/**
 * Lifecycle states of a scheduled background task.
 */
public enum TaskStatus {
    QUEUED,
    RUNNING,
    COMPLETED,
    RETRYING,
    FAILED
}
