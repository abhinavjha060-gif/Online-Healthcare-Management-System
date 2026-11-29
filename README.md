# MediCare - Online Healthcare Management System
# Online-Healthcare-Management-System
<img src="assets/icon.png" width="190" height="190">
Our project optimizes healthcare scheduling to streamline appointment management, reduce wait times, and improve patient-care delivery<br>

MediCare is a JavaFX desktop application for managing patients, doctors, appointments and admin operations. Each user type (Admin, Doctor, Patient) has its own dashboard.

**Technologies used:** Java 23, JavaFX 24.0.2, Maven, MySQL 8 (JDBC), JUnit 5

## Features

| Role    | What they can do |
| ------- | ---------------- |
| Admin   | **User Management** - add, edit, activate/deactivate and delete users (Patient / Doctor / Admin).<br>**Appointment Management** - view all appointments; schedule, reschedule, confirm, cancel and delete.<br>**System Settings** - system name, support e-mail, time zone, slot duration, turn booking / cancellation on or off, notification options.<br>**Performance Analytics** - totals, appointment status graph and doctor performance (appointments, completed, average rating). |
| Doctor  | **Schedule Management** - weekly working hours, plus a calendar of booked appointments.<br>**Patient Records** - view patient history, add and update medical records.<br>**Appointments** - confirm, cancel, complete a visit (saves diagnosis and prescription).<br>**Patient Feedback** - ratings and comments from patients. |
| Patient | **Registration / Login / Forgot password**.<br>**Book Appointment** - free slots are generated from the doctor's working hours and the admin's slot duration.<br>**My Appointments** - history with status, cancel, rate a completed visit.<br>**Medical History** - records written by doctors (diagnosis, prescription, notes).<br>**My Profile** - personal details, emergency contact, health notes (conditions, allergies, medicines, vaccinations ...) and change password. |

## Database Setup / Pre-requisites

**Requirement:** a running **MySQL 8 service**.

On the first start MediCare:

1. shows a splash screen and tries to log in to MySQL on `localhost:3306` (user `root`);
2. if that login fails, opens the **database login dialog** (host, port, user, password). It tests the login on a background task and stays open until the login works; working values are saved to `~/.medicare/db.properties` (on Windows: `C:\Users\<you>\.medicare\db.properties`);
3. creates the database `healthcare_db` and all tables from `src/main/resources/schema.sql`
4. when the `users` table is empty, loads the demo data in one transaction (`seed.sql`, plus the users with PBKDF2 hashed passwords and one encrypted demo medical record);
5. creates a limited MySQL account `medicare_app` (SELECT/INSERT/UPDATE/DELETE on `healthcare_db` only, and only SELECT/INSERT on `audit_log`) and uses it from then on.

Where the settings come from : environment variables `DB_URL`, `DB_USER`, `DB_PASSWORD`, `DB_SSL_MODE` -> JVM options `-Ddb.url=...` -> `~/.medicare/db.properties` -> `./db.properties` -> the bundled `db.properties` (placeholder password) -> defaults. The connection uses `sslMode=PREFERRED`.

`src/main/resources/db.properties` is git-ignored (`**/db.properties`); only `db.properties.example` is committed. To check the connection without starting the app run `com.healthcare.TestDB`.

**Resetting a development database:** `DROP DATABASE healthcare_db;` in MySQL, then start the app again; the new schema is created automatically. (After the first run the app uses the limited account, which may not create databases, so the credentials dialog opens again - enter `root` once.)

### Encryption key

Clinical text (diagnosis, prescription, notes, health notes) is encrypted with AES-256-GCM. The key comes from the environment variable `HEALTHCARE_DATA_KEY` (Base64 of 32 bytes, or any passphrase). If it is not set, a random key is generated on the first run and stored in `~/.medicare/data.key` (owner-only permissions), so the .exe works with no setup.  without the key the stored records cannot be decrypted. To share one database between several PCs, set the same `HEALTHCARE_DATA_KEY` on each.

## Running the Application

**Requirements:** JDK 23 and Maven (JavaFX 24.0.2 is downloaded by Maven).

Always start the application with `com.healthcare.Launcher`. **Do not run `Main` directly** - it fails with a "JavaFX runtime components are missing" error in most IDEs.

### IntelliJ IDEA
Open the project folder and wait for Maven to finish loading. Then run `Launcher`.

### VS Code
Install the **Extension Pack for Java**, open the project folder and run `Launcher`. A `launch.json` file is already included.

### Eclipse
`File > Import > Maven > Existing Maven Projects`. Then run `Launcher` as a Java Application.

### Terminal
`mvn javafx:run` (the Maven plugin is already configured to start `Launcher`).

## Demo Login Details

| Role    | Email                     | Password    |
| ------- | ------------------------- | ----------- |
| Admin   | admin@healthcare.com      | admin123    |
| Doctor  | anil.verma@healthcare.com | password123 |
| Patient | rahul@gmail.com           | password123 |

All seven demo accounts: `admin@healthcare.com` (admin123); doctors `anil.verma@`, `sneha.sharma@`, `rohan.mehta@healthcare.com`; patients `rahul@gmail.com`, `priya@gmail.com`, `aman@gmail.com` (all `password123`).

Users created by the admin get a **random temporary password**, shown once to the admin. At the first login the user must choose a new password. A doctor added by the admin has no working hours yet, so the doctor must first set a schedule before patients can book.

## Security

| Topic          | What the application does                                                                                                                                                                            |
| -------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Passwords      | PBKDF2-HMAC-SHA256, 600,000 iterations, random 16-byte salt, stored as `pbkdf2$iterations$salt$hash`. old hashes are upgraded at login. Rules: 8+ characters, a letter and a digit.                  |
| Login          | One generic message ("Invalid email, password or role.") for every failure. Five wrong passwords lock the account for 15 minutes.                                                                    |
| Password reset | One-time 6-digit code (only its SHA-256 hash is stored), valid 10 minutes, 5 attempts, single use, a newer code invalidates older ones. Screens: email -> code -> new password.                      |
| Access control | Inside the DAOs: a patient sees only their own data; a doctor only patients with a non-cancelled appointment; an admin no clinical content. Violations throw `AccessDeniedException` and are logged. |
| Audit log      | Table `audit_log`: logins (success/failure), record reads and writes, password changes and resets, appointment status changes, access denied. It never stores clinical content.                      |
| Encryption     | AES-256-GCM for `diagnosis`, `prescription`, `notes` and the health notes; only `MedicalRecordDAO` and `PatientHealthDAO` encrypt or decrypt.                                                        |
| Sessions       | Automatic logout after 10 minutes without input.                                                                                                                                                     |
| Database       | `sslMode` in the JDBC URL; least-privilege account after the first run; record contents are never logged.                                                                                            |
| Double booking | Decided by the database: UNIQUE key `uq_doctor_slot (doctor, date, time, active_slot)`; the second simultaneous INSERT fails with error 1062 and the patient sees "slot already booked".             |

### Reset code delivery

The delivery option chosen is the **administrator-generated code**: in *User Management* the admin selects the user and presses **Generate Reset Code**; the code is shown once and the admin tells it to the user (in person / by phone after checking identity). The user then opens *Forgot Password*, enters the email, the code and a new password. No e-mail server is needed, which keeps the demo self-contained. The "Forgot password" screen always shows the same text whether the e-mail exists or not.

## Threading

No database call runs on the JavaFX Application Thread:

* `AsyncRunner` runs work as a JavaFX `Task` on a daemon pool of 4 threads, disables the given buttons while it runs and calls back on the FX thread (`onSuccess` / `onError`). A spinner shows while jobs run.
* `BaseView.show()` loads a screen's data through `loader()` in the background (spinner), then builds the controls from that data.
* `NotificationBell` polls with a `ScheduledService` and sets the badge in `setOnSucceeded`; the service is cancelled at logout.
* Shared state is documented where it lives: `UserSession` (volatile), `SettingsService` (synchronized, cache-only on the UI thread), `DatabaseConnection` (volatile config), `FieldCipher` (double-checked, volatile), `AsyncRunner` (FX-thread only counters).

## Tests

`mvn test` runs the JUnit 5 tests in `src/test/java/com/healthcare`: hasher, cipher, password rules (no database needed) and the authorization, booking-race (10 threads, one winner), lockout and reset tests, which need MySQL. The database tests **drop and recreate** the database named in `DB_URL`, so they only run when that name ends with `_test`:

```
set DB_URL=jdbc:mysql://localhost:3306/healthcare_test
set DB_USER=root
set DB_PASSWORD=your_password
mvn test
```

Without `DB_URL` the database tests are skipped, not failed.

## Building the executable (Windows)

Requirements: JDK 23 on PATH (`jpackage` is part of it), Maven. Close the IDE, then run `build-exe.bat` in the project folder. It runs Maven (`copy-dependencies` puts all libraries in `target/libs`), collects the jar and libraries and calls `jpackage`. Result: `dist\MediCare\MediCare.exe` with the icon `assets/icon.ico`. If nothing opens, run `build-exe.bat console` to see the error in a console window. To share the app zip the whole `dist\MediCare` folder (it is built with the placeholder database password, so no secret is inside); the first start on the other PC asks for its MySQL login.

## Project Structure

```
src/main/java/com/healthcare/
    Launcher.java, Main.java      start the app (use Launcher); Main = splash + database set-up
    BaseView.java                 parent of every screen (template method)
    AsyncRunner.java              background tasks, UI callbacks
    *View.java, *Dashboard.java   JavaFX screens
    database/                     DatabaseConnection, DatabaseInitializer
    dao/                          BaseDAO, Repository<T,ID>, 17 DAOs, ClinicalAccess
    service/                      Auth, Reset, Booking, Record, Doctor, Admin, Notification, Settings ...
    model/                        User (abstract) -> Patient, Doctor, Admin; Permission; UserFactory ...
    security/                     PasswordHasher, Pbkdf2PasswordHasher, FieldCipher
    exception/                    HealthcareException and 4 subclasses

src/main/resources/
    schema.sql, seed.sql          created / loaded automatically
    db.properties(.example), styles.css

src/test/java/com/healthcare/     JUnit 5 tests
docs/                             class diagram, threading diagram, demo script, viva answers
build-exe.bat, assets/icon.ico    executable build
```

Class diagram: `docs/class-diagram.png`. Threading diagram: `docs/threading.png`.

## Team Composition

| Role        | Responsibility     | Name             | Workdone                                                   |
| ----------- | ------------------ | ---------------- | ---------------------------------------------------------- |
| Team Leader | Integration        | Abhinav Jha      | Integration, documentation, leadership, testing, debugging |
| Member      | Frontend developer | Nitesh Sharma    | Frontend development, frontend design                      |
| Member      | DBMS developer     | Sameer Malik     | DBMS development, DBMS design                              |
| Member      | Backend developer  | Rajkumar Rajpoot | Backend development                                        |
