# Virtual Classroom (Java 21 + Spring Boot 3)

**Live Demo:** [https://virtual-classroom-java.onrender.com/](https://virtual-classroom-java.onrender.com/)  
*(Note: On Render's Free tier, the instance may take ~40 seconds to wake up on the first request after inactivity.)*

---

## 1. Project Overview

### What This Project Does
**Virtual Classroom** is a full-stack academic learning management and collaboration platform built with **Java 21** and **Spring Boot 3.4.3**. It brings together **Students**, **Faculty**, and **Administrators** in one unified web portal organized by engineering branch (`COMP`, `IT`, `MECH`, `ENTC`) and academic year (`FE`, `SE`, `TE`, `BE`).

From lecture uploads, threaded Q&A doubts, and timed MCQ quizzes to **real-time WebSocket subject chat rooms**, **collaborative whiteboards**, **in-browser Java 21 auto-graded coding labs**, **Pomodoro focus tracking**, **PDF transcripts**, and a **real-time streaming AI Tutor chatbot**, every academic workflow lives in a single cohesive application.

### Problems It Solves
1. **Scattered Course Materials & Deadlines:** Replaces fragmented WhatsApp/Drive links with branch- and subject-organized PPTs, PDFs, MP4 video lectures, pinned announcements, `.ics` calendar exports, and student completion tracking.
2. **Slow Doubt Resolution:** Combines a peer/faculty threaded **Doubt Forum** (with upvotes and accepted solutions) with an instant **24/7 AI Tutor Chatbot** (`SSE` streaming, course-note grounding, and real-time web knowledge lookup) so students aren't blocked outside class hours.
3. **Manual Coding & Quiz Grading:** Automates MCQ grading and compiles/runs student `Java 21` code against multi-case `stdin => expected` test suites inside an isolated sandbox, awarding proportional marks immediately.
4. **Unverified Self-Signups & Accountability:** Enforces an **Admin Signup Approval Queue** (`PENDING` -> `APPROVED`/`REJECTED`), BCrypt password security, role-based access control, CSV gradebook/attendance exports, and downloadable **PDF Completion Certificates & Transcripts**.

---

## 2. Features & Tech Stack

### Key Features

#### Role Portals & Core Classroom
* **Role-Based Auth & Approval Workflow (`/login`, `/register`, `/admin/approvals`)**: Self-registered students and faculty wait in `PENDING` status until approved by an Admin. Passwords are encrypted with **BCrypt**.
* **Admin Control Center (`/admin/users`, `/admin/subjects`, `/admin/users/{id}/reset-password`)**: Manage active/rejected users, add subjects, reset user passwords inline, and moderate study materials or Q&A threads.
* **Study Materials & Built-in Viewers (`/materials`, `/materials/{id}`)**: Upload PDFs, PPT/PPTX, documents, or MP4 videos (or attach YouTube/external links) with inline browser preview, search/type filtering, and completion progress bars.
* **Doubt Forum (`/doubts`, `/doubts/{id}`)**: Subject-tagged threaded questions, duplicate-safe upvotes, and accepted answers.
* **Auto-Graded Quizzes & Coding Assignments (`/quizzes`, `/assignments`)**:
  * Multi-question timed MCQ quizzes with instant auto-grading and attempt history.
  * Standard text/file assignments **plus** **Java 21 Auto-Graded Coding Assignments** (`stdin => expected` test cases with live sandbox execution and per-test feedback).
* **Faculty Roster & CSV Exports (`/faculty/students`, `/faculty/export/grades.csv`, `/faculty/export/attendance.csv`)**: Filter students by branch/year and export quiz/assignment grades and live attendance records as `.csv` files.
* **Live Subject Chat & Analytics (`/chat`, `/analytics`, `/announcements`)**: Real-time SockJS + STOMP WebSocket subject chat rooms, unread notification bell, and Chart.js visualizations.

#### 2027 Lab, Real-Time AI & Focus Suite (`/future/**`)
* **Real-Time Streaming AI Tutor Chatbot (`/api/v1/chatbot/**`)**: Persistent drawer across every page featuring `POST /api/v1/chatbot/stream` (Server-Sent Events), live classroom database queries (deadlines, materials, live classes, XP), arithmetic evaluation, curated CS concept guides, real-time Wikipedia + DuckDuckGo knowledge lookup (`LIVE_WEB`), and Admin runtime switching for **Gemini**, **OpenAI**, **OpenRouter**, or **Ollama**.
* **AI Study & Teaching Workbench (`/future/ai`)**: Lecture summarizer, flip flashcards, 1-click AI MCQ draft quiz generator, assignment similarity detector, and course-grounded doubt solver.
* **In-Browser Java 21 Code Lab (`/future/codelab`)**: Write, compile, and run `Java 21` programs directly in the browser via `ToolProvider.getSystemJavaCompiler()` in a timeout-guarded sandbox.
* **Live Classes & Shared Whiteboard (`/future/live`, `/future/whiteboard`)**: Scheduled virtual classes with 1-click attendance check-in and real-time STOMP WebSocket collaborative drawing canvas.
* **Focus Mode & Syllabus Planner (`/future/planner`)**: Interactive 25/15/5 Pomodoro focus timer logging study minutes for **+15 XP**, coupled with a subject syllabus checklist and synced deadlines.
* **Gamification & PDF Transcripts (`/future/gamification`, `/future/certificate.pdf`)**: XP levels, achievement badges (`Deep Focus Scholar`, `Java Coder`, `Quiz Ace`, etc.), campus leaderboard, at-risk student alerts, and 1-click **PDF Completion Certificate & Transcript** generation.

#### Interactive UI & Theme Architecture
* **Dual Editorial Themes ([app.css](src/main/resources/static/css/app.css))**: Warm stone & alabaster Light Mode and monochrome obsidian Dark Mode, with synchronized Chart.js styling and custom [error.html](src/main/resources/templates/error.html).
* **Interactive Canvas & Controls**: Mouse-reactive [fractal-bg.js](src/main/resources/static/js/fractal-bg.js) dot grid, [origin-button.js](src/main/resources/static/js/origin-button.js) radial fill buttons, and [sidebar-nav.js](src/main/resources/static/js/sidebar-nav.js) collapsible drawer with `Ctrl+K` / `Cmd+K` quick command search.

---

### Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **Language & Runtime** | Java 21 (JDK `ToolProvider` compiler + sandboxed runner) |
| **Backend Framework** | Spring Boot `3.4.3` (Web, Thymeleaf, Data JPA, Security, Validation, WebSocket STOMP) |
| **Database** | Embedded H2 file database (`./data/virtual_classroom_db`) by default; MySQL (`mysql-connector-j`) via `mysql` profile |
| **Frontend** | Thymeleaf (`thymeleaf-extras-springsecurity6`), Bootstrap `5.3.3`, Bootstrap Icons `1.11.3`, Chart.js `4.4.3`, SockJS `1.5.1`, STOMP `2.3.4` (bundled locally via WebJars) + Vanilla JS |
| **PDF & Exports** | Custom pure-Java `%PDF-1.4` certificate/transcript generator, UTF-8 CSV exporters, `.ics` calendar feed |
| **Build & Containerization** | Apache Maven `3.9+`, Multi-stage `Dockerfile` (`eclipse-temurin:21-jdk`), `docker-compose.yml` |
| **Testing** | JUnit 5, Spring Boot Test, Spring Security Test, MockMvc |

---

## 3. Installation & Setup Instructions (Step-by-Step)

### Prerequisites
Make sure the following are installed on your machine:
* **Java Development Kit (JDK) 21** (`java -version` and `javac -version` must both report 21 — a full JDK is required for the Java Code Lab & Coding Auto-Grader, not just a JRE)
* **Apache Maven 3.9+** (`mvn -version`)
* **Git** (`git --version`)

### Step 1: Clone the Repository
```bash
git clone https://github.com/Satyam1193737374hrhdhd/virtual-classroom-java.git
cd virtual-classroom-java
```

### Step 2: Run the Application Locally (Zero-Config H2 Database)
```bash
mvn spring-boot:run
```
Spring Boot automatically initializes the embedded H2 database (`./data/virtual_classroom_db`), creates sample subjects, PDF study material, MCQ quiz, coding assignment, and demo user accounts on startup.

Open **http://localhost:8080** in your browser.

### Step 3: Run the Automated Test Suite
```bash
mvn test
```
Runs integration tests under the isolated `test` profile (`jdbc:h2:mem:vc_test_db` in [application-test.properties](src/test/resources/application-test.properties)) without affecting local data.

### Step 4: Optional Configuration

#### A) Enable External Generative LLMs for AI Tutor
By default, the AI Tutor uses `LIVE_WEB` (Wikipedia + DuckDuckGo) + `LOCAL` Classroom AI with zero keys needed. To enable Gemini, OpenAI, OpenRouter, or local Ollama at startup (or switch live at runtime as **Admin** under **2027 Lab -> AI Study Workbench**):

```powershell
# PowerShell example
$env:GEMINI_API_KEY="your-gemini-key"
# OR
$env:OPENAI_API_KEY="your-openai-key"
# OR
$env:OPENROUTER_API_KEY="your-openrouter-key"
# OR local Ollama
$env:OLLAMA_MODEL="llama3.2"
$env:OLLAMA_URL="http://localhost:11434/api/chat"

mvn spring-boot:run
```

#### B) Switch to MySQL
1. Edit datasource credentials in `src/main/resources/application-mysql.properties`.
2. Start with the `mysql` profile:
   ```bash
   mvn spring-boot:run -Dspring-boot.run.profiles=mysql
   ```

#### C) Run via Docker / Docker Compose
```bash
docker compose up --build
```
Or build and run the standalone container from [Dockerfile](Dockerfile):
```bash
docker build -t virtual-classroom .
docker run -p 8080:8080 virtual-classroom
```

---

## 4. Screenshots & Demo

### Live Demo & Seeded Accounts
* **Live URL:** [https://virtual-classroom-java.onrender.com/](https://virtual-classroom-java.onrender.com/)

| Role | Username | Password |
| :--- | :--- | :--- |
| **Admin** | `admin` | `admin123` |
| **Faculty (COMP)** | `prof_sharma` | `faculty123` |
| **Faculty (IT)** | `prof_patel` | `faculty123` |
| **Student (COMP TE)** | `rahul_k` | `student123` |
| **Student (IT SE)** | `priya_s` | `student123` |

*Pending accounts (`neha_d` and `dr_mehta`) are also pre-seeded so you can immediately test **Admin -> Signup Approvals**.*

### Application Screenshots

#### Landing Page
![Landing Page](docs/screenshots/landing-page.png)

#### Login Portal (With Quick Demo Roles)
![Login Portal](docs/screenshots/login-portal.png)

#### Student Dashboard — Warm Light Mode
![Student Dashboard Light Mode](docs/screenshots/dashboard-light.png)

#### Student Dashboard — Dark Mode & Real-Time AI Tutor Drawer
![Student Dashboard Dark Mode and AI Tutor](docs/screenshots/dashboard-dark-chatbot.png)

#### Focus Mode (Pomodoro Timer) & Syllabus Study Planner
![Focus and Study Planner](docs/screenshots/focus-study-planner.png)

#### Assignments & Auto-Graded Java 21 Coding Lab
![Assignments and Java Auto-Grader](docs/screenshots/assignments-coding.png)
