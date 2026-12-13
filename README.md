# Virtual Classroom (Java 21 + Spring Boot 3)

A full-stack **Virtual Classroom** web application built with **Java 21**, **Spring Boot 3.4.3**, **Thymeleaf**, **Spring Security**, **WebSockets (STOMP)**, and **H2 / MySQL**. Designed around the original Virtual Classroom academic specification (Student, Faculty, and Admin portals; signup approvals; branch/year subject organization; study materials; Q&A doubts) and upgraded with modern security, interactive UI components, 2027 AI/collaboration modules, CSV gradebook exports, and an AI Tutor Chatbot.

## Key Modules Implemented

### 1. Core Classroom & Role Portals
- **Role-Based Authentication & Approval Queue (`/login`, `/register`, `/admin/approvals`)**: Student and Faculty self-registrations start as `PENDING` until an **Admin** approves or rejects them. Passwords are stored using **BCrypt** (`SecurityConfig`).
- **Admin User Control (`/admin/users`, `/admin/subjects`, `/admin/users/{id}/reset-password`)**: Manage students, faculty, rejected accounts, subjects, inline password resets, and delete/moderate Q&A or materials.
- **Faculty Student Roster & CSV Exports (`/faculty/students`, `/faculty/export/grades.csv`, `/faculty/export/attendance.csv`)**: View student branch/year rosters, quiz/assignment counts, and download **CSV** gradebook and attendance sheets.
- **Profile & Password Management (`/profile`, `/profile/avatar`)**: Students (`Branch`, `Year`) and Faculty (`Branch`, `Assigned Subject`) update details, upload profile avatars, and change passwords.
- **Study Materials & Built-in Viewers (`/materials`, `/materials/{id}`)**: Upload PDFs, PPT/PPTX, documents, or MP4 videos (plus external links) with inline preview, downloads, search/filtering, and completion progress tracking.
- **Doubt Forum (Q&A) (`/doubts`, `/doubts/{id}`)**: Subject-tagged threaded questions, upvotes, and accepted answers.
- **MCQ Quizzes & Assignments (`/quizzes`, `/assignments`)**: Auto-graded timed MCQ quizzes and file/text assignment submissions with faculty grading & feedback.
- **Announcements, Notifications & Analytics (`/announcements`, `/analytics`, WebSocket `/ws`)**: Branch-targeted notices, unread notification bell, Chart.js analytics, and real-time STOMP subject chat rooms.

### 2. 2027 Lab, Collaboration & AI Tutor Chatbot (`/future/**`, `/api/v1/chatbot/**`)
- **AI Study & Teaching Workbench (`/future/ai`)**: Extractive lecture summarizer, flip flashcards, 1-click AI draft MCQ quiz generator, submission similarity checker, course-grounded Q&A, and **Live LLM Engine Status & Admin Runtime Config** (`AUTO`, `LOCAL`, `GEMINI`, `OPENAI`, `OLLAMA`).
- **Floating AI Tutor Chatbot (`/api/v1/chatbot`, `/api/v1/chatbot/status`, `/api/v1/chatbot/config`)**: Persistent per-user tutor drawer available on every authenticated page (`chatbot.js`), supporting optional Gemini (`GEMINI_API_KEY`), OpenAI (`OPENAI_API_KEY`), or Ollama (`OLLAMA_MODEL`, `OLLAMA_URL`) with automatic fallback to the offline `LOCAL` engine.
- **Live Classes & Attendance (`/future/live`)**: Scheduled virtual classes with 1-click student attendance check-in and CSV attendance export.
- **Collaborative Whiteboard (`/future/whiteboard`)**: Shared STOMP WebSocket canvas for live drawing.
- **Browser Java 21 Code Lab (`/future/codelab`)**: Execute Java 21 snippets safely in-browser via **JShell** with an isolated classpath (`CodeLabService`).
- **Gamification & PWA (`/future/leaderboard`, `/future-pwa/manifest.json`)**: XP points, badges, student leaderboard, and installable PWA manifest/service worker.

### 3. Modern Interactive UI Architecture
- **Fractal Dot Grid Background (`static/js/fractal-bg.js`)**: Mouse-reactive canvas dot grid overlay with light/dark theme awareness.
- **OriginButton (`static/js/origin-button.js`)**: Cursor-origin radial fill animation automatically applied across `.btn` action buttons.
- **Collapsible Sidebar Drawer & Command Search (`fragments/layout.html`, `static/js/sidebar-nav.js`)**: Sliding navigation drawer (`☰` toggle + workspace switcher + `Ctrl+K` / `⌘K` quick command search).
- **Custom Error Page (`templates/error.html`)**: Styled 403 / 404 / 500 error recovery screen.

## Quick Start

```bash
mvn spring-boot:run
```

Open **http://localhost:8080** in your browser.

### Seeded Demo Accounts
| Role | Username | Password |
| :--- | :--- | :--- |
| **Admin** | `admin` | `admin123` |
| **Faculty (COMP)** | `prof_sharma` | `faculty123` |
| **Faculty (IT)** | `prof_patel` | `faculty123` |
| **Student (COMP TE)** | `rahul_k` | `student123` |
| **Student (IT SE)** | `priya_s` | `student123` |

*Pending test accounts (`neha_d`, `dr_mehta`) are also seeded for testing Admin Signup Approvals.*

## Optional AI Chatbot Environment Variables
By default, the chatbot runs offline in `LOCAL` mode with zero external API keys required. To enable an external LLM at startup (or configure it live at runtime as **Admin** under **AI Study Workbench**):

```powershell
$env:GEMINI_API_KEY="your-gemini-key"
# or
$env:OPENAI_API_KEY="your-openai-key"
# or local Ollama
$env:OLLAMA_MODEL="llama3.2"
$env:OLLAMA_URL="http://localhost:11434/api/chat"
mvn spring-boot:run
```

## Switching to MySQL
1. Update datasource settings in `src/main/resources/application-mysql.properties`.
2. Run with:
   ```bash
   mvn spring-boot:run -Dspring-boot.run.profiles=mysql
   ```

## Running Tests

```bash
mvn test
```
