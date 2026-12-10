package com.healthcare.exception;

import java.sql.SQLException;

public class DataAccessException extends HealthcareException {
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

    public boolean isDuplicateKey() {
        return sqlErrorCode == 1062;
    }
}
