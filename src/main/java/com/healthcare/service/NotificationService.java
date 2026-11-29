package com.healthcare.service;

import com.healthcare.dao.NotificationDAO;
import com.healthcare.exception.DataAccessException;

import java.util.List;

/** Patient notifications (read in the background by NotificationBell). */
public class NotificationService {

    private final NotificationDAO dao = new NotificationDAO();

    public List<NotificationDAO.Item> forPatient(int patientId) throws DataAccessException {
        return dao.getForPatient(patientId);
    }

    public int unreadCount(int patientId) throws DataAccessException {
        return dao.countUnread(patientId);
    }

    public void markRead(int patientId, List<String> keys) throws DataAccessException {
        dao.markRead(patientId, keys);
    }
}
