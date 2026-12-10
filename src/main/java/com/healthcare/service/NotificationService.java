package com.healthcare.service;

import com.healthcare.dao.NotificationDAO;
import com.healthcare.exception.DataAccessException;

import java.util.List;

public class NotificationService {
    private final NotificationDAO dao = new NotificationDAO();

    //returns the notifications of a patient
    public List<NotificationDAO.Item> forPatient(int patientId) throws DataAccessException {
        return dao.getForPatient(patientId);
    }

    //returns the number of unread notifications
    public int unreadCount(int patientId) throws DataAccessException {
        return dao.countUnread(patientId);
    }

    //marks notifications as read
    public void markRead(int patientId, List<String> keys) throws DataAccessException {
        dao.markRead(patientId, keys);
    }
}
