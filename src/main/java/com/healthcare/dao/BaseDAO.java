package com.healthcare.dao;

import com.healthcare.database.DatabaseConnection;
import com.healthcare.exception.DataAccessException;

import java.sql.Connection;
import java.sql.SQLException;

public abstract class BaseDAO {
    @FunctionalInterface
    protected interface SqlWork<T> {
        //runs the database work on the given connection
        T run(Connection con) throws SQLException;
    }

    //opens a connection or throws with the reason
    protected Connection open() throws DataAccessException {
        Connection con = DatabaseConnection.getConnection();
        if (con == null) {
            throw new DataAccessException("Could not connect to the database: "
                    + DatabaseConnection.getLastError(), DatabaseConnection.getLastException());
        }
        return con;
    }

    //runs the work on a new connection
    protected <T> T execute(SqlWork<T> work) throws DataAccessException {
        try (Connection con = open()) {
            return work.run(con);
        } catch (SQLException e) {
            throw new DataAccessException("Database error: " + e.getMessage(), e);
        }
    }

    //runs the work in one transaction, rolls back on failure
    protected <T> T inTransaction(SqlWork<T> work) throws DataAccessException {
        try (Connection con = open()) {
            con.setAutoCommit(false);
            try {
                T result = work.run(con);
                con.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                con.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DataAccessException("Database error: " + e.getMessage(), e);
        }
    }
}
