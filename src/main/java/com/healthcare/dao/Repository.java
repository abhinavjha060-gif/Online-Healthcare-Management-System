package com.healthcare.dao;

import com.healthcare.exception.DataAccessException;

import java.util.List;
import java.util.Optional;

/**
 * Generic read contract shared by the DAOs that map one table to one type.
 *
 * @param <T>  the entity type
 * @param <ID> the primary-key type
 */
public interface Repository<T, ID> {

    /** @return the entity, or {@link Optional#empty()} when there is no such row (never null) */
    Optional<T> findById(ID id) throws DataAccessException;

    /** @return every entity (possibly an empty list, never null) */
    List<T> findAll() throws DataAccessException;
}
