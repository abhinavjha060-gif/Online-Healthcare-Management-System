package com.healthcare.dao;

import com.healthcare.exception.DataAccessException;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Optional;

public class ResetTokenDAO extends BaseDAO {
    public static class Token {
        public final int tokenId;
        public final int userId;
        public final String codeHash;
        public final LocalDateTime expiresAt;
        public final int attempts;

        Token(int tokenId, int userId, String codeHash, LocalDateTime expiresAt, int attempts) {
            this.tokenId = tokenId;
            this.userId = userId;
            this.codeHash = codeHash;
            this.expiresAt = expiresAt;
            this.attempts = attempts;
        }
    }

    //stores a new reset code and invalidates older ones
    public void replaceToken(int userId, String codeHash, LocalDateTime expiresAt) throws DataAccessException {
        inTransaction(con -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "UPDATE password_reset_tokens SET used = TRUE WHERE user_id = ? AND used = FALSE")) {
                ps.setInt(1, userId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO password_reset_tokens (user_id, code_hash, expires_at) VALUES (?, ?, ?)")) {
                ps.setInt(1, userId);
                ps.setString(2, codeHash);
                ps.setTimestamp(3, Timestamp.valueOf(expiresAt));
                ps.executeUpdate();
            }
            return null;
        });
    }

    //finds the unused code of a user
    public Optional<Token> findActive(int userId) throws DataAccessException {
        return execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT token_id, user_id, code_hash, expires_at, attempts FROM password_reset_tokens "
                            + "WHERE user_id = ? AND used = FALSE ORDER BY token_id DESC LIMIT 1")) {
                ps.setInt(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return Optional.<Token>empty();
                    }
                    return Optional.of(new Token(rs.getInt(1), rs.getInt(2), rs.getString(3),
                            rs.getTimestamp(4).toLocalDateTime(), rs.getInt(5)));
                }
            }
        });
    }

    //counts one wrong code attempt
    public void recordWrongAttempt(int tokenId, int maxAttempts) throws DataAccessException {
        execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "UPDATE password_reset_tokens SET attempts = attempts + 1 WHERE token_id = ?")) {
                ps.setInt(1, tokenId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = con.prepareStatement(
                    "UPDATE password_reset_tokens SET used = TRUE WHERE token_id = ? AND attempts >= ?")) {
                ps.setInt(1, tokenId);
                ps.setInt(2, maxAttempts);
                ps.executeUpdate();
            }
            return null;
        });
    }

    //marks a code as used up
    public void invalidate(int tokenId) throws DataAccessException {
        execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "UPDATE password_reset_tokens SET used = TRUE WHERE token_id = ?")) {
                ps.setInt(1, tokenId);
                ps.executeUpdate();
            }
            return null;
        });
    }

    //uses the code and sets the new password in one transaction
    public boolean consumeAndSetPassword(int tokenId, int userId, String newHash) throws DataAccessException {
        return inTransaction(con -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "UPDATE password_reset_tokens SET used = TRUE WHERE token_id = ? AND used = FALSE")) {
                ps.setInt(1, tokenId);
                if (ps.executeUpdate() != 1) {
                    return false;
                }
            }
            return UserDAO.setPassword(con, userId, newHash, false);
        });
    }
}
