-- Demo data, loaded once when the users table is empty (DatabaseInitializer).
-- Demo logins: admin@healthcare.com / admin123, everybody else / password123.

INSERT IGNORE INTO doctors (doctor_id, specialization, license_no) VALUES
 (2, 'General Physician', 'LIC-2'),
 (3, 'Dermatologist',     'LIC-3'),
 (4, 'Cardiologist',      'LIC-4');

INSERT IGNORE INTO patients (patient_id, date_of_birth, gender, blood_group, address, emergency_phone) VALUES
 (5, '2003-04-12', 'Male',   'B+', 'Delhi, India',   '9876501234'),
 (6, '1998-09-23', 'Female', 'O+', 'Noida, India',   '9876501235'),
 (7, '1990-01-05', 'Male',   'A+', 'Lucknow, India', '9876501236');

-- Monday-Saturday, 09:00-17:00 (a doctor can change this on the Schedule screen)
INSERT IGNORE INTO doctor_schedules (doctor_id, day_of_week, start_time, end_time)
SELECT d.doctor_id, w.day_name, '09:00:00', '17:00:00'
FROM doctors d
JOIN (SELECT 'Monday' AS day_name UNION SELECT 'Tuesday' UNION SELECT 'Wednesday'
      UNION SELECT 'Thursday' UNION SELECT 'Friday' UNION SELECT 'Saturday') w;

INSERT IGNORE INTO appointments (appointment_id, patient_id, doctor_id, appointment_date, appointment_time, reason, status) VALUES
 (1, 5, 2, CURDATE() - INTERVAL 14 DAY, '10:00:00', 'Fever and cold',    'Completed'),
 (2, 5, 2, CURDATE(),                   '11:00:00', 'Follow-up',         'Confirmed'),
 (3, 6, 2, CURDATE(),                   '10:00:00', 'Skin allergy',      'Pending'),
 (4, 7, 2, CURDATE() + INTERVAL 1 DAY,  '09:00:00', 'Routine check-up',  'Pending'),
 (5, 6, 3, CURDATE() + INTERVAL 2 DAY,  '10:00:00', 'Skin consultation', 'Confirmed');

INSERT IGNORE INTO feedback (appointment_id, patient_id, doctor_id, rating, comments) VALUES
 (1, 5, 2, 5, 'Very helpful and patient doctor.');

INSERT IGNORE INTO system_settings (setting_key, setting_value) VALUES
 ('system_name',          'Online Healthcare Management System'),
 ('support_email',        'support@healthcare.com'),
 ('timezone',             'India Standard Time (IST)'),
 ('booking_enabled',      'true'),
 ('cancellation_enabled', 'true'),
 ('slot_duration',        '30 minutes'),
 ('email_notifications',  'true'),
 ('appointment_alerts',   'true');
