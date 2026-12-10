# MediCare - Online Healthcare Management System

<img src="assets/icon.png" width="190" height="190">

MediCare is a JavaFX desktop application for managing patients, doctors and appointments. Admins, doctors and patients each get their own dashboard. It aims to make scheduling simpler and cut waiting time.

Built with Java 23, JavaFX 24.0.2, Maven, MySQL 8 (JDBC) and JUnit 5.

## Features

| Role    | What they can do |
| ------- | ---------------- |
| Admin   | **User Management** - add, edit, activate/deactivate and delete users (users with medical records cannot be deleted, deactivate them instead); generate password reset codes.<br>**Appointment Management** - view all appointments; schedule, reschedule, confirm, cancel and delete.<br>**System Settings** - system name, support e-mail, time zone, slot duration, turn booking and cancellation on or off, patient notifications on or off.<br>**Performance Analytics** - totals, appointments per status and doctor performance. |
| Doctor  | **Schedule** - weekly working hours and a calendar of booked appointments.<br>**Patient Records** - view patient history, add and update medical records and health notes.<br>**Appointments** - confirm, cancel or complete a visit (saves diagnosis and prescription).<br>**Patient Feedback** - ratings and comments from patients. |
| Patient | **Registration, login and forgot password.**<br>**Book Appointment** - free slots come from the doctor's working hours and the slot duration set by the admin.<br>**My Appointments** - history with status, cancel, rate a completed visit.<br>**Medical History** - records written by doctors.<br>**My Profile** - personal details, emergency contact, health notes and change password. |

## Requirements

- JDK 23
- Maven (it downloads JavaFX)
- A running MySQL 8 server

## Running

Always start the app with `com.healthcare.Launcher`. Do not run `Main` directly, most IDEs fail with "JavaFX runtime components are missing".

- **IntelliJ IDEA:** open the folder, wait for Maven to load, run `Launcher`.
- **VS Code:** install the Extension Pack for Java, open the folder, run `Launcher` (a `launch.json` is included).
- **Eclipse:** File > Import > Maven > Existing Maven Projects, then run `Launcher` as a Java Application.
- **Terminal:** `mvn javafx:run`

## Database setup

On the first start the app:

1. shows a splash screen and tries to log in to MySQL on `localhost:3306` as `root`;
2. opens a login dialog (host, port, user, password) if that fails, and keeps it open until the login works. Working values are saved to `~/.medicare/db.properties`;
3. creates the database `healthcare_db` and the tables from `schema.sql`;
4. loads the demo data from `seed.sql` when the `users` table is empty;
5. creates a limited MySQL account `medicare_app` (SELECT/INSERT/UPDATE/DELETE on `healthcare_db`, only SELECT/INSERT on `audit_log`) and uses it from then on.

Settings are read in this order: environment variables `DB_URL`, `DB_USER`, `DB_PASSWORD`, `DB_SSL_MODE`, then JVM options such as `-Ddb.url=...`, then `~/.medicare/db.properties`, then `./db.properties`, then a bundled `db.properties`, then the defaults.

`src/main/resources/db.properties` is git-ignored. Copy `db.properties.example` to create it. To test the connection without starting the app, run `com.healthcare.TestDB`.

To reset a development database, run `DROP DATABASE healthcare_db;` in MySQL and start the app again. After the first run the app uses the limited account, which cannot create databases, so the login dialog opens again; enter `root` once.

### Encryption key

Diagnosis, prescription, notes and health notes are encrypted with AES-256-GCM. The key comes from the environment variable `HEALTHCARE_DATA_KEY` (Base64 of 32 bytes, or any passphrase). If it is not set, a random key is created on the first run and stored in `~/.medicare/data.key`. Without the key the stored records cannot be read. To share one database between several PCs, set the same `HEALTHCARE_DATA_KEY` on each.

## Demo logins

| Role    | Email                     | Password    |
| ------- | ------------------------- | ----------- |
| Admin   | admin@healthcare.com      | admin123    |
| Doctor  | anil.verma@healthcare.com | password123 |
| Patient | rahul@gmail.com           | password123 |

Other accounts: doctors `sneha.sharma@healthcare.com` and `rohan.mehta@healthcare.com`, patients `priya@gmail.com` and `aman@gmail.com` (all `password123`).

Users added by the admin get a random temporary password that is shown once. They must choose a new one at the first login. A new doctor has no working hours yet, so patients can only book after the doctor sets a schedule.

## Security

| Topic          | What the application does |
| -------------- | ------------------------- |
| Passwords      | PBKDF2-HMAC-SHA256, 600,000 iterations, random 16-byte salt, stored as `pbkdf2$iterations$salt$hash`. Old hashes are upgraded at login. Rules: 8+ characters, a letter and a digit. |
| Login          | One generic message for every failure. Five wrong passwords lock the account for 15 minutes. |
| Password reset | One-time 6-digit code (only its SHA-256 hash is stored), valid 10 minutes, 5 attempts, single use. A newer code invalidates older ones. |
| Access control | Checked inside the DAOs. A patient sees only their own data, a doctor only patients with a non-cancelled appointment, an admin no clinical content. Violations throw `AccessDeniedException` and are logged. |
| Audit log      | Table `audit_log` records logins, record reads and writes, password changes and resets, appointment status changes and denied access. It never stores clinical content. |
| Encryption     | AES-256-GCM, only `MedicalRecordDAO` and `PatientHealthDAO` encrypt or decrypt. |
| Sessions       | Automatic logout after 10 minutes without input. |
| Double booking | Decided by the database: the UNIQUE key `uq_doctor_slot` makes the second simultaneous INSERT fail (error 1062) and the patient sees "slot already booked". |

### Reset codes

There is no mail server. In *User Management* the admin selects a user and presses **Generate Reset Code**. The code is shown once and the admin passes it to the user. The user then opens *Forgot Password* and enters the email, the code and a new password. The screen gives the same answer whether the email exists or not.

## Threading

No database call runs on the JavaFX thread.

- `AsyncRunner` runs work as a JavaFX `Task` on a daemon pool of 4 threads, disables the given buttons while it runs and calls back on the FX thread.
- `BaseView.show()` loads a screen's data in the background first, then builds the controls.
- `NotificationBell` polls with a `ScheduledService` every 30 seconds and stops at logout.

## Tests

`mvn test` runs the JUnit 5 tests. The hasher, cipher and password rule tests need no database. The authorization, booking race (10 threads, one winner), lockout and reset tests need MySQL. They **drop and recreate** the database named in `DB_URL`, so they only run when that name ends with `_test`:

```
set DB_URL=jdbc:mysql://localhost:3306/healthcare_test
set DB_USER=root
set DB_PASSWORD=your_password
mvn test
```

Without `DB_URL` the database tests are skipped.

## Project structure

```
src/main/java/com/healthcare/
    Launcher.java, Main.java      start the app (use Launcher); Main shows the splash and sets up the database
    BaseView.java                 parent of every screen
    AsyncRunner.java              background tasks with UI callbacks
    *View.java, *Dashboard.java   JavaFX screens
    database/                     DatabaseConnection, DatabaseInitializer
    dao/                          BaseDAO, Repository, ClinicalAccess and the DAOs
    service/                      Auth, Reset, Booking, Record, Doctor, Admin, Notification, Settings ...
    model/                        User -> Patient, Doctor, Admin; Permission; UserFactory ...
    security/                     PasswordHasher, Pbkdf2PasswordHasher, FieldCipher
    exception/                    HealthcareException and its subclasses

src/main/resources/               schema.sql, seed.sql, styles.css, db.properties.example
src/test/java/com/healthcare/     JUnit 5 tests
```

## Team

| Role        | Responsibility     | Name             | Work done                                                  |
| ----------- | ------------------ | ---------------- | ---------------------------------------------------------- |
| Team Leader | Integration        | Abhinav Jha      | Integration, documentation, leadership, testing, debugging |
| Member      | Frontend developer | Nitesh Sharma    | Frontend development, frontend design                      |
| Member      | DBMS developer     | Sameer Malik     | DBMS development, DBMS design                              |
| Member      | Backend developer  | Rajkumar Rajpoot | Backend development                                        |
