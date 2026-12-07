# OOP HR

OOP HR is a university HR management project. Administrators manage employees, quarterly reviews, leave and promotions. Employees can see their own leave balance, performance history and career progression. Java handles the business rules and saves records in text files. React provides the website.

## Software requirements

- **Java JDK** with `java` and `javac`. The PowerShell instructions below were tested with JDK 25.0.4.1. The supplied NetBeans/Ant build targets Java 26.
- **Node.js and npm.** Node.js 26.13.0 and npm 11.20.0 were tested. See [AGENTS.md](AGENTS.md) for other supported Node versions and installation links.

## Backend setup and launch

Open PowerShell in the project root and compile Java. For macOS, Linux, NetBeans or Ant, see [alternative builds](AGENTS.md#alternative-backend-builds).

```powershell
cd backend
New-Item -ItemType Directory -Force build/manual-classes | Out-Null
$sources = (Get-ChildItem src -Recurse -Filter '*.java').FullName
javac -encoding UTF-8 -d build/manual-classes $sources
```

Start the backend from the same `backend` directory and leave it running on port 8080.

```powershell
java -cp build/manual-classes backend.Main
```

## Backend test

One test starts the backend on a throw-away data folder (your real data is never touched) and calls every URL the website uses. It picks its own free port, so the normal backend can keep running. From `backend`, after compiling as above:

```powershell
javac -encoding UTF-8 -cp build/manual-classes -d build/test-classes test/backend/ApiTest.java
java -cp "build/manual-classes;build/test-classes" backend.ApiTest
```

On macOS or Linux, write the classpath with `:` instead of `;`. The last line should say `All checks passed.`

## Frontend setup and launch

Open a second PowerShell window in the project root. Install the dependencies on the first run, then start Vite.

```powershell
cd frontend
npm.cmd ci
npm.cmd run dev
```

Open [the sign-in page](http://localhost:5173/login). If Vite displays another port, use its URL. On macOS or Linux, use `npm` in place of `npm.cmd`.

## Administrator and employee sign-in

- **Administrators:** For a fresh local demonstration, sign in with username `admin` and password `admin123`. Java creates this login only when `backend/data/admin.txt` is missing. If the file already exists, use your existing credentials.
- **Sample employee:** A fresh demonstration also creates an active employee login, username `e013` and password `user013`.
- **Employee access:** In **Employees**, open an active employee's details. Under **Account Access**, choose **Generate activation code** and share the code privately.
- **First-time employees** choose **Activate your account**, enter their employee ID, registered email and code, then create a password. Codes expire after 24 hours and lock after five failed attempts. HR can issue a replacement.
- **Activated employees** sign in with their employee ID and password. Use **Account Settings** to change a known password, then sign in again. For a forgotten password, HR chooses **Reset password with new code** and the employee activates again with that code. Both roles have a [quick tutorial](http://localhost:5173/tutorial).

## ILMU AI configuration (required for AI features)

The AI features (promotion report, candidate comparison, Ask HR, promotion coach and Ask about my record) need an ILMU key. Without one, they show: "AI is not connected. Add ILMU_API_KEY=your-key to backend/config.txt, then try again." The rest of the system works without a key. HR makes the promotion decision.

To connect the ILMU AI, create `backend/config.txt` from `backend/config.example.txt` if the private file does not already exist. Set `ILMU_API_KEY` privately in that file. Keep keys, credentials and runtime data out of Git. Use fictional records for demonstrations.

## Project structure

```text
backend/src/backend/   Java backend: Main (server and URLs), Employee classes, Data (text files), rules, AI
backend/test/          One API test
backend/data/          Local HR records and credentials (Git-ignored)
frontend/src/pages/    Administrator and employee screens
frontend/src/components/  Shared interface elements and charts
```
