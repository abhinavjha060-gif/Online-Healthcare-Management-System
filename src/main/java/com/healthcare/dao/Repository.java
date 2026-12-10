package com.healthcare.dao;

import com.healthcare.exception.DataAccessException;

import java.util.List;
import java.util.Optional;

public interface Repository<T, ID> {
    //returns one entity by id
    Optional<T> findById(ID id) throws DataAccessException;

    //returns every entity
    List<T> findAll() throws DataAccessException;
}
