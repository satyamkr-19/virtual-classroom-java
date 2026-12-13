# Virtual Classroom — Project Report & Architecture Reference

## 1. Executive Summary
The **Virtual Classroom** project modernizes a traditional academic virtual-classroom specification (JSP/Servlet + JDBC portal) into a production-structured **Java 21 + Spring Boot 3.4.3** web application. It preserves the core campus hierarchy (**Student**, **Faculty**, **Admin**) while adding Spring Security (BCrypt + role authorization), interactive frontend components (**OriginButton**, **Fractal Dot Grid**, **Collapsible Sidebar Drawer + Quick Search**), real-time **STOMP WebSockets**, an **AI Study Workbench & 24/7 Tutor Chatbot**, **Browser Java 21 JShell Code Lab**, **Gamification**, and **CSV Gradebook/Attendance Exports**.

---

## 2. Legacy Report vs. Modernized Implementation

| Dimension | Original Report Design | Modernized Implementation (`com.virtualclassroom`) |
| :--- | :--- | :--- |
| **Runtime & Framework** | Legacy JSP / Servlets | **Java 21** + **Spring Boot 3.4.3** + **Spring MVC / Thymeleaf** |
| **Authentication & Security** | Plaintext / manual session checks | **Spring Security** with **BCrypt** password hashing, `@PreAuthorize`, CSRF tokens, and Admin approval queue (`PENDING` -> `APPROVED` / `REJECTED`) |
| **Database Layer** | Raw JDBC / manual SQL | **Spring Data JPA / Hibernate** + **H2** (`./data/virtual_classroom_db`) and **MySQL** profile (`application-mysql.properties`) |
| **Study Materials** | Basic URL/text notes | Local **Multipart uploads** (PDF/PPT/Video) + external links, inline viewers, search/filter, completion progress bars |
| **Doubt Solving** | Simple Q&A form | **Threaded Q&A forum** + upvotes + accepted answers + **Floating AI Tutor Chatbot** (`LOCAL` / `GEMINI` / `OPENAI` / `OLLAMA`) |
| **Assessments** | Basic or absent | **Auto-graded MCQ Quizzes**, **Assignments** (file/text submissions & grading), and **CSV exports** (`/faculty/export/*.csv`) |
| **Real-Time Features** | Polling / static pages | **SockJS + STOMP WebSockets** (`/ws`) for Live Subject Chat Rooms and Shared Whiteboard |
| **UI & UX** | Static HTML tables | **Bootstrap 5.3** + **OriginButton** + **Fractal Dot Grid** canvas + **Collapsible Sidebar (`Ctrl+K`)** + **Dark/Light theme** + custom `error.html` |

---

## 3. System Architecture & Data Model

```mermaid
erDiagram
    USER ||--o{ STUDY_MATERIAL : uploads
    USER ||--o{ DOUBT_QUESTION : asks
    USER ||--o{ DOUBT_ANSWER : answers
    USER ||--o{ QUIZ_ATTEMPT : submits
    USER ||--o{ ASSIGNMENT_SUBMISSION : submits
    USER ||--o{ ATTENDANCE_RECORD : checks_in
    USER ||--o{ CHATBOT_MESSAGE : chats
    SUBJECT ||--o{ STUDY_MATERIAL : organizes
    SUBJECT ||--o{ DOUBT_QUESTION : tags
    SUBJECT ||--o{ QUIZ : belongs_to
    SUBJECT ||--o{ ASSIGNMENT : belongs_to
    SUBJECT ||--o{ CHAT_MESSAGE : groups
    SUBJECT ||--o{ LIVE_SESSION : schedules
    QUIZ ||--o{ QUIZ_QUESTION : contains
    QUIZ ||--o{ QUIZ_ATTEMPT : records
    ASSIGNMENT ||--o{ ASSIGNMENT_SUBMISSION : collects
    LIVE_SESSION ||--o{ ATTENDANCE_RECORD : tracks
```

---

## 4. Role Capabilities Breakdown

### Student (`ROLE_STUDENT`)
- Register with **Branch** (`COMP`, `IT`, `MECH`, `ENTC`) and **Year** (`FE`, `SE`, `TE`, `BE`); wait for Admin approval before login.
- Browse/search **Study Materials**, view inline PDF/Video lectures, track material completion progress.
- Ask questions in **Doubt Forum**, post replies, and upvote helpful answers.
- Take **MCQ Quizzes** (instant auto-grading & review), submit **Assignments**, and join **Live Subject Chat Rooms**.
- Use **2027 Lab & AI**: **AI Study Workbench** (summaries, flashcards, AI Q&A), **Live Classes** (1-click attendance check-in), **Collaborative Whiteboard**, **Java 21 Code Lab** (`JShell`), **Leaderboard & Badges**, and the persistent **AI Tutor Chatbot**.

### Faculty (`ROLE_FACULTY`)
- Self-register with assigned **Branch** and **Subject** (approved by Admin).
- Upload Study Materials, create/delete **MCQ Quizzes** and **Assignments**, grade student submissions with feedback.
- Generate **1-click AI Draft MCQ Quizzes** from uploaded materials and scan assignment submissions for text similarity.
- Schedule **Live Sessions**, track student attendance, inspect **Faculty Student Roster** (`/faculty/students`), and export **Grades CSV** (`/faculty/export/grades.csv`) and **Attendance CSV** (`/faculty/export/attendance.csv`).

### Administrator (`ROLE_ADMIN`)
- Approve or reject **Pending Signups** (`/admin/approvals`).
- Manage active/rejected users (`/admin/users`), **reset user passwords** inline (`POST /admin/users/{id}/reset-password`), manage subjects (`/admin/subjects`), and moderate materials/Q&A.
- Post campus-wide **Announcements** (`/announcements`), view platform **Analytics** (`/analytics`), and configure the **AI Tutor Chatbot** runtime provider (`AUTO`, `LOCAL`, `GEMINI`, `OPENAI`, `OLLAMA`) from `/future/ai` or `POST /api/v1/chatbot/config`.

---

## 5. Key Endpoints Reference

| Feature | Method & Path | Access |
| :--- | :--- | :--- |
| Dashboard | `GET /dashboard` | Authenticated |
| Materials & Viewer | `GET /materials`, `GET /materials/{id}`, `POST /materials` | Authenticated (`POST`: Faculty/Admin) |
| Quizzes & Assignments | `GET /quizzes/**`, `GET /assignments/**` | Authenticated (Create/Grade: Faculty/Admin) |
| Faculty Roster & CSV | `GET /faculty/students`, `GET /faculty/export/grades.csv`, `GET /faculty/export/attendance.csv` | `FACULTY`, `ADMIN` |
| Admin Approvals & Passwords | `GET /admin/approvals`, `GET /admin/users`, `POST /admin/users/{id}/reset-password` | `ADMIN` |
| 2027 Hub, AI, Live, Whiteboard, CodeLab | `GET /future`, `/future/ai`, `/future/live`, `/future/whiteboard`, `/future/codelab`, `/future/leaderboard` | Authenticated |
| Chatbot REST API | `GET /api/v1/chatbot/history`, `POST /api/v1/chatbot`, `DELETE /api/v1/chatbot/history`, `GET /api/v1/chatbot/status`, `POST /api/v1/chatbot/config` | Authenticated (`config`: `ADMIN`) |
| WebSocket Broker | `/ws` (STOMP `/app/**`, `/topic/**`) | Authenticated |

---

## 6. Verification & Viva Q&A Notes

1. **How are passwords secured?**
   - Passwords are never stored in plaintext. `UserService` encodes every registration, password change, and Admin password reset with Spring Security's `BCryptPasswordEncoder`.
2. **How does the AI Chatbot work without paying for an API key?**
   - `ChatbotService` runs in `LOCAL` mode by default: it inspects live database state (student quiz scores, assignments, study materials, live classes, XP/leaderboard, and `AiStudyService` knowledge matching). Admins can optionally switch to `GEMINI`, `OPENAI`, or `OLLAMA` at runtime in memory or via environment variables, with automatic fallback to `LOCAL` on errors.
3. **Is Java execution in Code Lab safe from crashing the Spring Boot server?**
   - `CodeLabService` executes user code in a constrained `JShell` instance with `ExecutionControl` timeout cancellation and stdout/stderr capture.
4. **How is the UI implemented without breaking Thymeleaf?**
   - Custom vanilla JS + CSS modules (`origin-button.js`, `fractal-bg.js`, `sidebar-nav.js`, `chatbot.js`, `app.css`) reproduce the React/shadcn animations directly on Bootstrap 5.3 + Thymeleaf templates.
