package com.healthcare.dao;

import com.healthcare.database.DatabaseConnection;
import com.healthcare.exception.DataAccessException;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Parent of every DAO. It owns the one place where a connection is opened, so the
 * "database is not reachable" check is written once instead of in every method.
 */
public abstract class BaseDAO {

    /** A piece of JDBC work that may throw SQLException. */
    @FunctionalInterface
    protected interface SqlWork<T> {
        T run(Connection con) throws SQLException;
    }

    /** @throws DataAccessException when the connection cannot be opened (message = reason) */
    protected Connection open() throws DataAccessException {
        Connection con = DatabaseConnection.getConnection();
        if (con == null) {
            throw new DataAccessException("Could not connect to the database: "
                    + DatabaseConnection.getLastError(), DatabaseConnection.getLastException());
        }
        return con;
    }

    /** Runs the work on a fresh connection (auto-commit) and wraps any SQLException. */
    protected <T> T execute(SqlWork<T> work) throws DataAccessException {
        try (Connection con = open()) {
            return work.run(con);
        } catch (SQLException e) {
            throw new DataAccessException("Database error: " + e.getMessage(), e);
        }
    }

    /** Runs the work in ONE transaction: commit when it returns, rollback when it throws. */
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

    /** Rolls back and ignores a failure of the rollback itself (used inside catch blocks). */
    protected static void rollbackQuietly(Connection con) {
        try {
            con.rollback();
        } catch (SQLException ignored) {
            // nothing more we can do
        }
    }
}
