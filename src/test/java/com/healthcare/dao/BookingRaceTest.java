package com.healthcare.dao;

import com.healthcare.DbTestBase;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Simultaneous booking is decided by the database's unique key, not by Java code. */
class BookingRaceTest extends DbTestBase {

    @Test
    void tenThreadsBookingOneSlotGetExactlyOneBooking() throws Exception {
        LocalDate day = LocalDate.now().plusDays(40);
        LocalTime time = LocalTime.of(9, 30);
        int threads = 10;

        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<String>> results = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            int patientId = 5 + (i % 3);
            results.add(pool.submit(() -> {
                ready.countDown();
                go.await();                                   // all threads are released together
                return new AppointmentDAO().book(patientId, 3, day, time, "race");
            }));
        }
        ready.await();
        go.countDown();

        int booked = 0;
        int refused = 0;
        for (Future<String> f : results) {
            String r = f.get(30, TimeUnit.SECONDS);
            if (AppointmentDAO.BOOKED.equals(r)) {
                booked++;
            } else if (AppointmentDAO.SLOT_TAKEN.equals(r)) {
                refused++;
            }
        }
        pool.shutdown();

        assertEquals(1, booked, "exactly one booking must win");
        assertEquals(threads - 1, refused);
        assertEquals(1, queryInt("SELECT COUNT(*) FROM appointments WHERE doctor_id = 3 "
                + "AND appointment_date = '" + day + "' AND appointment_time = '09:30:00'"));
    }

    @Test
    void cancelledSlotCanBeBookedAgain() throws Exception {
        LocalDate day = LocalDate.now().plusDays(41);
        LocalTime time = LocalTime.of(10, 0);
        AppointmentDAO dao = new AppointmentDAO();

        assertEquals(AppointmentDAO.BOOKED, dao.book(5, 4, day, time, "first"));
        assertEquals(AppointmentDAO.SLOT_TAKEN, dao.book(6, 4, day, time, "second"));

        int id = queryInt("SELECT appointment_id FROM appointments WHERE doctor_id = 4 AND appointment_date = '"
                + day + "' AND appointment_time = '10:00:00'");
        assertTrue(dao.cancel(id, 5));

        assertFalse(dao.getAvailableSlots(4, day, 30).isEmpty());
        assertTrue(dao.getAvailableSlots(4, day, 30).contains(time));
        assertEquals(AppointmentDAO.BOOKED, dao.book(6, 4, day, time, "after cancel"));
    }

    @Test
    void rescheduleOntoABookedSlotIsRefused() throws Exception {
        LocalDate day = LocalDate.now().plusDays(42);
        AppointmentDAO dao = new AppointmentDAO();
        assertEquals(AppointmentDAO.BOOKED, dao.book(5, 2, day, LocalTime.of(11, 0), "a"));
        assertEquals(AppointmentDAO.BOOKED, dao.book(6, 2, day, LocalTime.of(12, 0), "b"));

        int second = queryInt("SELECT appointment_id FROM appointments WHERE doctor_id = 2 AND appointment_date = '"
                + day + "' AND appointment_time = '12:00:00'");
        String problem = new AdminAppointmentDAO().reschedule(second, day, LocalTime.of(11, 0));
        assertNotNull(problem);
        assertTrue(problem.toLowerCase().contains("already booked") || problem.toLowerCase().contains("not available"));
    }
}
