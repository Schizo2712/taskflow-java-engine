package com.taskflow.model;

/**
 * Defines task execution priorities.
 * Higher numeric weight runs first in the PriorityBlockingQueue.
 */
public enum TaskPriority {
    LOW(1),
    MEDIUM(2),
    HIGH(3),
    CRITICAL(4);

    private final int weight;

    TaskPriority(int weight) {
        this.weight = weight;
    }

    public int getWeight() {
        return weight;
    }
}
