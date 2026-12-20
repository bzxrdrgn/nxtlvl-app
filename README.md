# NXTLVL APP

NXTLVL APP is a web platform that combines a **learning management system** for students with a **CRM / back office** for the school.
Branding (logo, favicon) lives in `src/main/resources/static/img/` and the black theme in `static/css/app.css`.
Written in Java 21 with Spring Boot 4, Spring Security, Spring Data JPA and server-rendered Thymeleaf pages.

## What it does

**Student portal** (`/student`)
- My courses: every course the student is enrolled in, with announcements.
- Course page: download learning materials (PDFs, slides, videos, zips, anything) and see grades and feedback for that course.
- My grades, with overall average and letter grades.
- My payments: what is paid, what is due, what is overdue.
- Profile: update phone and address, change password.

**Business console** (`/admin`)
- Dashboard: student counts, leads, revenue collected, outstanding balance, overdue payments, average grade,
  a 6-month revenue chart, average grade per course, and a list of students who need attention
  (average below 60% or an overdue payment).
- Students (CRM): search and filter by status (Lead, Active, Paused, Graduated, Dropped), add/edit, enroll in courses,
  contact log (calls, emails, meetings), internal notes, CSV export.
- Performance: one table with every student's courses, average, paid and outstanding amounts, and an at-risk flag.
- Courses & materials: create courses, upload and delete learning materials, post course announcements.
- Grades: record, edit and delete grades per student and course (score, max score, feedback). Only enrolled students can be graded.
- Payments: record payments, mark as paid, filter by status, flag past-due payments as overdue.
- Announcements to all students or a single course.

Students can only download materials from courses they are enrolled in, and can never open `/admin`.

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
- Assignments with student submissions, quizzes, and attendance.
- Teacher role with access to only their own courses.
- REST API (for a mobile app) alongside the web pages.
