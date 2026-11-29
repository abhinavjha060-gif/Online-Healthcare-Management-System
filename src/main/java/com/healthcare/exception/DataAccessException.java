package com.healthcare.exception;

import java.sql.SQLException;

/** The database could not be reached or a statement failed. Wraps the original {@link SQLException}. */
public class DataAccessException extends HealthcareException {

    /** Error code of the wrapped SQLException, or 0 when there is none (e.g. connection is null). */
    private final int sqlErrorCode;

    public DataAccessException(String message) {
        super(message);
        this.sqlErrorCode = 0;
    }

    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
        this.sqlErrorCode = cause instanceof SQLException s ? s.getErrorCode() : 0;
    }

    public int getSqlErrorCode() {
        return sqlErrorCode;
    }

    /** MySQL error 1062: a UNIQUE / PRIMARY KEY value already exists. */
    public boolean isDuplicateKey() {
        return sqlErrorCode == 1062;
    }

    /** MySQL error 1045: wrong user name or password for the server. */
    public boolean isAccessDenied() {
        return sqlErrorCode == 1045;
    }
}
