-- MediCare schema. Runs automatically at start-up (DatabaseInitializer);
-- every statement is idempotent, so running it again changes nothing.
-- users: everybody who can log in (Patient / Doctor / Admin)


CREATE TABLE IF NOT EXISTS users (
    user_id              INT AUTO_INCREMENT PRIMARY KEY,
    full_name            VARCHAR(100) NOT NULL,
    email                VARCHAR(120) NOT NULL UNIQUE,
    password_hash        VARCHAR(255) NOT NULL,
    phone                VARCHAR(20),
    role                 ENUM('Patient','Doctor','Admin') NOT NULL,
    status               ENUM('Active','Inactive') NOT NULL DEFAULT 'Active',
    failed_attempts      INT NOT NULL DEFAULT 0,
    locked_until         DATETIME NULL,
    must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
    created_at           TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS patients (
    patient_id      INT PRIMARY KEY,
    date_of_birth   DATE,
    gender          VARCHAR(10),
    blood_group     VARCHAR(5),
    address         VARCHAR(255),
    emergency_phone VARCHAR(20),
    CONSTRAINT fk_patient_user FOREIGN KEY (patient_id)
        REFERENCES users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS doctors (
    doctor_id      INT PRIMARY KEY,
    specialization VARCHAR(100) NOT NULL,
    license_no     VARCHAR(50)  NOT NULL UNIQUE,
    CONSTRAINT fk_doctor_user FOREIGN KEY (doctor_id)
        REFERENCES users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB;


CREATE TABLE IF NOT EXISTS doctor_schedules (
    schedule_id INT AUTO_INCREMENT PRIMARY KEY,
    doctor_id   INT NOT NULL,
    day_of_week ENUM('Monday','Tuesday','Wednesday','Thursday',
                     'Friday','Saturday','Sunday') NOT NULL,
    start_time  TIME NOT NULL,
    end_time    TIME NOT NULL,
    CONSTRAINT fk_sched_doctor FOREIGN KEY (doctor_id)
        REFERENCES doctors(doctor_id) ON DELETE CASCADE,
    CONSTRAINT chk_sched_time CHECK (start_time < end_time)
) ENGINE=InnoDB;


CREATE TABLE IF NOT EXISTS appointments (
    appointment_id   INT AUTO_INCREMENT PRIMARY KEY,
    patient_id       INT NOT NULL,
    doctor_id        INT NOT NULL,
    appointment_date DATE NOT NULL,
    appointment_time TIME NOT NULL,
    reason           VARCHAR(255),
    status           ENUM('Pending','Confirmed','Completed','Cancelled')
                     NOT NULL DEFAULT 'Pending',
    created_at       TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    active_slot      TINYINT GENERATED ALWAYS AS (IF(status = 'Cancelled', NULL, 1)) STORED,
    CONSTRAINT fk_appt_patient FOREIGN KEY (patient_id)
        REFERENCES patients(patient_id) ON DELETE CASCADE,
    CONSTRAINT fk_appt_doctor FOREIGN KEY (doctor_id)
        REFERENCES doctors(doctor_id) ON DELETE CASCADE,
    UNIQUE KEY uq_doctor_slot (doctor_id, appointment_date, appointment_time, active_slot),
    INDEX idx_appt_patient (patient_id)
) ENGINE=InnoDB;


CREATE TABLE IF NOT EXISTS medical_records (
    record_id      INT AUTO_INCREMENT PRIMARY KEY,
    patient_id     INT NOT NULL,
    doctor_id      INT NOT NULL,
    appointment_id INT NULL,
    diagnosis      TEXT NOT NULL,
    prescription   TEXT,
    notes          TEXT,
    record_date    DATE NOT NULL,
    CONSTRAINT fk_rec_patient FOREIGN KEY (patient_id)
        REFERENCES patients(patient_id) ON DELETE CASCADE,
    CONSTRAINT fk_rec_doctor FOREIGN KEY (doctor_id)
        REFERENCES doctors(doctor_id) ON DELETE CASCADE,
    CONSTRAINT fk_rec_appt FOREIGN KEY (appointment_id)
        REFERENCES appointments(appointment_id) ON DELETE SET NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS feedback (
    feedback_id    INT AUTO_INCREMENT PRIMARY KEY,
    appointment_id INT NOT NULL UNIQUE,
    patient_id     INT NOT NULL,
    doctor_id      INT NOT NULL,
    rating         TINYINT NOT NULL,
    comments       VARCHAR(500),
    created_at     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_rating CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT fk_fb_appt FOREIGN KEY (appointment_id)
        REFERENCES appointments(appointment_id) ON DELETE CASCADE,
    CONSTRAINT fk_fb_patient FOREIGN KEY (patient_id)
        REFERENCES patients(patient_id) ON DELETE CASCADE,
    CONSTRAINT fk_fb_doctor FOREIGN KEY (doctor_id)
        REFERENCES doctors(doctor_id) ON DELETE CASCADE
) ENGINE=InnoDB;


CREATE TABLE IF NOT EXISTS system_settings (
    setting_key   VARCHAR(60)  PRIMARY KEY,
    setting_value VARCHAR(255) NOT NULL
) ENGINE=InnoDB;


CREATE TABLE IF NOT EXISTS patient_health_info (
    patient_id  INT         NOT NULL,
    field_key   VARCHAR(40) NOT NULL,
    field_value TEXT,
    PRIMARY KEY (patient_id, field_key),
    CONSTRAINT fk_health_patient FOREIGN KEY (patient_id)
        REFERENCES patients(patient_id) ON DELETE CASCADE
) ENGINE=InnoDB;


CREATE TABLE IF NOT EXISTS doctor_availability (
    doctor_id INT PRIMARY KEY,
    available BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_avail_doctor FOREIGN KEY (doctor_id)
        REFERENCES doctors(doctor_id) ON DELETE CASCADE
) ENGINE=InnoDB;


CREATE TABLE IF NOT EXISTS notification_reads (
    user_id   INT NOT NULL,
    notif_key VARCHAR(100) NOT NULL,
    PRIMARY KEY (user_id, notif_key)
) ENGINE=InnoDB;


CREATE TABLE IF NOT EXISTS audit_log (
    audit_id   BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    INT NULL,
    user_email VARCHAR(120) NULL,
    action     VARCHAR(40)  NOT NULL,
    entity     VARCHAR(40)  NULL,
    entity_id  VARCHAR(40)  NULL,
    details    VARCHAR(255) NULL,
    success    BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_audit_user (user_id),
    INDEX idx_audit_action (action)
) ENGINE=InnoDB;


CREATE TABLE IF NOT EXISTS password_reset_tokens (
    token_id   INT AUTO_INCREMENT PRIMARY KEY,
    user_id    INT NOT NULL,
    code_hash  CHAR(64) NOT NULL,
    expires_at DATETIME NOT NULL,
    used       BOOLEAN NOT NULL DEFAULT FALSE,
    attempts   INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_reset_user FOREIGN KEY (user_id)
        REFERENCES users(user_id) ON DELETE CASCADE,
    INDEX idx_reset_user (user_id)
) ENGINE=InnoDB;

CREATE OR REPLACE VIEW v_doctor_performance AS
SELECT  u.full_name AS doctor_name,
        d.specialization,
        COUNT(a.appointment_id)                         AS total_appointments,
        COALESCE(SUM(a.status = 'Completed'), 0)        AS completed,
        (SELECT AVG(f.rating) FROM feedback f
          WHERE f.doctor_id = d.doctor_id)              AS avg_rating
FROM doctors d
JOIN users u ON u.user_id = d.doctor_id
LEFT JOIN appointments a ON a.doctor_id = d.doctor_id
GROUP BY d.doctor_id, u.full_name, d.specialization;
