# NXTLVL APP

NXTLVL APP is a web platform that combines a **learning management system** for students with a **CRM / back office** for the school.
Branding (logo, favicon) lives in `src/main/resources/static/img/` and the black theme in `static/css/app.css`.
Written in Java 21 with Spring Boot 4, Spring Security, Spring Data JPA and server-rendered Thymeleaf pages.

## What it does

There are two sides. **Students** (clients) only see the learning side. **Admins** see everything: the CRM and the LMS.

**Student side: learning portal** (`/student`)
- My courses: each enrolled course, laid out in sections (weeks / modules) with embedded YouTube videos,
  files to download, readings and assignments.
- Assignments: hand in a written answer, a file, or both; re-submit until it is graded; see score and feedback.
- My grades, color coded (green 80%+, yellow 60–79%, red below 60%).
- Profile: update phone and address, change password.
- No money or CRM data is shown to students.

**Admin side** (`/admin`)
- Dashboard: active students, open leads, revenue and profit this month, what students owe, what is due to teachers,
  hand-ins waiting for a grade, plus colored charts (revenue, payments by status, grades, students by status, sales pipeline).
- CRM
  - Students: status Active (green), Paused (yellow), Finished (blue), Cancelled (red); contact log, notes, CSV export.
  - Sales leads: a pipeline board. Need to message (gray), Client reached (yellow), Signed contract (green),
    Dismissed (red). A signed lead becomes a student in one click (and is enrolled in the course they chose).
  - Student payments: Due / Overdue (red), Partial / in process (yellow), Received (green), Refund due, Refunded.
  - Expenses & teacher pay: money going out, by category; unpaid teacher pay shows as "due to teachers".
  - Finance analytics by week, month, quarter or year: revenue, expenses, refunds paid, profit, a trend chart,
    and what is owed right now (by students, to teachers, refunds to students).
- LMS
  - Courses: sections, YouTube videos (any YouTube link works), files, readings and assignments (with an optional
    homework file, due date and maximum score). Reorder with the arrows.
  - To grade: every hand-in waiting for a grade. Each assignment also has a page with the whole class, so students
    who handed in on paper can be graded too.
  - Gradebook: manual grades for tests and exams, optionally tied to a section.
  - Performance analytics by week, month, quarter, year or all time, per course and section: every student's average
    and median, the group median, and results per course, section and test.
  - Announcements to all students or a single course.

Students can only open content of courses they are enrolled in, only see their own hand-ins, and can never open `/admin`.

### Upgrading an existing database
Tables and columns are added automatically on start. `SchemaUpgrade` also removes the database check constraints
Hibernate puts on status columns (they would reject new statuses such as Partial) and renames old student statuses
(Graduated becomes Finished, Dropped becomes Cancelled, Lead becomes Paused; leads now live in Sales leads).

## Run it

You need Java 21. Then, from this folder:

```bash
./mvnw spring-boot:run          # macOS / Linux
mvnw.cmd spring-boot:run        # Windows
```

Open http://localhost:8080 and sign in.

| Account | Email | Password |
|---|---|---|
| Admin | `admin@lms.local` | `admin123` |
| Demo students | `alice@student.local`, `bob@student.local`, `chen@student.local` | `student123` |

Change the admin password under **Account** after the first sign-in. To start with your own admin and no demo data:

```bash
ADMIN_EMAIL=you@school.com ADMIN_PASSWORD='a-strong-password' SEED_DEMO=false ./mvnw spring-boot:run
```

(These only apply when the database is empty. Delete the `data/` folder to start over.)

Data is kept in an H2 database file and uploaded files in `./data/uploads`, so nothing is lost on restart.

### Tests

```bash
./mvnw test
```

### Production: Vercel

The app is deployed on Vercel from GitHub: every push to `main` goes live. See [DEPLOY.md](DEPLOY.md) for the
one-time setup (PostgreSQL, file storage) and the everyday edit, commit, push workflow.

To run the production image yourself: `docker build -t nxtlvl-app . && docker run -p 8080:80 -e DATABASE_URL=postgres://... -e ADMIN_EMAIL=... -e ADMIN_PASSWORD=... nxtlvl-app`.

## Code layout

```
src/main/java/com/lmscrm/
  domain/        JPA entities: AppUser, Course, Enrollment, Material, Grade, Payment, Announcement, ContactNote
  repository/    Spring Data repositories
  service/       StorageService (uploads: LocalStorageService on disk, S3StorageService for R2/S3), AnalyticsService (dashboard + performance), StudentService, CourseService, DataSeeder
  config/        SecurityConfig (roles, login), storage and seed settings
  web/admin/     Business console controllers
  web/student/   Student portal controller
src/main/resources/templates/   Thymeleaf pages (admin/, student/, fragments/)
```

## Ideas for next steps

- Online payments (Stripe Checkout) so students can pay their balance from the portal.
- Email notifications for new materials, grades and overdue payments.
- Online quizzes and attendance.
- Teacher role with access to only their own courses.
- REST API (for a mobile app) alongside the web pages.
