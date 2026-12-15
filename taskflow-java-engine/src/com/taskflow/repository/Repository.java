package com.taskflow.repository;

import java.util.List;
import java.util.Optional;

/**
 * Generic Repository abstraction following the Repository Design Pattern.
 *
 * @param <T>  Domain entity type
 * @param <ID> Identifier type
 */
public interface Repository<T, ID> {

    T save(T entity);

    Optional<T> findById(ID id);

    List<T> findAll();

    boolean deleteById(ID id);
}
