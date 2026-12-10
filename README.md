# OOP HR

An HR system for a small company, built for the Fundamentals of Programming (FOP) project at Universiti Malaya.

**Live demo: [oop.gelung.dev](https://oop.gelung.dev)**

HR managers keep track of employees, quarterly reviews, leave and promotions. Employees sign in to see their own record. AI features give HR a second opinion and help employees understand their path to promotion.

## How it works

```text
React website  --JSON over HTTP-->  Java backend  --reads/writes-->  .txt files
(frontend/)                         (backend/)                      (backend/data/)
```

- **Java does all the work.** Every rule, calculation, file save and error lives in the Java backend. The website only shows data and sends clicks to Java.
- **Data is saved in text files.** Each change is written straight away to a comma-separated file in `backend/data/`, and everything is loaded again when Java restarts.
- **Plain arrays, no Java Collections.** Records are kept in arrays such as `Employee[]` with a separate counter. `Data.java` has its own add, find and grow code.
- **Inheritance and polymorphism.** `Employee` is an abstract class. `FullTimeEmployee`, `ContractEmployee` and `Intern` each override pay, leave days and promotion rules.
- **Custom exceptions.** Errors such as `InsufficientLeaveBalanceException` are caught in one place (`Main.handle`) and shown as a clear message on the website.
- **AI through one class.** Every AI request goes through `AIHelper.ask(String prompt)`. Only anonymised data is sent, never names or emails. If the AI is not connected, the website says so and everything else keeps working. Every AI reply is saved to `backend/data/ai_log.txt`.

### Main features

| HR manager | Employee |
|---|---|
| Add, edit and deactivate employees | See own profile, leave balance and reviews |
| Record quarterly reviews and leave | Performance chart over 8 quarters |
| Check promotion rules and a 0 to 100 readiness score | Path to promotion with an AI coach |
| AI promotion report and candidate comparison | Ask the AI about their own record |
| Dashboard and "Ask about your people" AI chat | Change their password |

## Setup

### 1. Install

- **Java JDK 25 or newer** ([download](https://adoptium.net)). NetBeans also comes with one.
- **Node.js 22 or newer** ([download](https://nodejs.org)).

### 2. Start the Java backend

Open a terminal in the project folder:

```sh
cd backend
mkdir -p build/manual-classes
javac -encoding UTF-8 -d build/manual-classes src/backend/*.java
java -cp build/manual-classes backend.Main
```

You should see `Server running at http://localhost:8080/api`. Leave this terminal open.

On Windows PowerShell, use `New-Item -ItemType Directory -Force build/manual-classes` in place of the `mkdir` line. In NetBeans, open the `backend` folder as a project and choose **Run Project**.

### 3. Start the website

Open a second terminal in the project folder:

```sh
cd frontend
npm ci
npm run dev
```

Then open [localhost:5173](http://localhost:5173). On Windows PowerShell, type `npm.cmd` in place of `npm`.

### 4. Sign in

On the first run, Java creates sample data and two demo logins:

- **HR manager:** username `admin`, password `admin123`
- **Employee:** username `e013`, password `user013`

Change these passwords in **Account Settings**. Other employees get an activation code from HR (open the employee, then **Account access**) and use **Activate your account** on the sign-in page. Delete `backend/data/` to start again with fresh sample data.

### 5. Connect the AI

The AI features need an ILMU API key. Open `backend/config.txt` and replace the placeholder with your key:

```text
ILMU_API_KEY=your-key-here
```

`config.txt` is in Git with a placeholder only. **Do not commit your real key.** To stop Git from picking up your change, run this once:

```sh
git update-index --skip-worktree backend/config.txt
```

Without a key, the AI panels show "AI is not connected" and the rest of the app works normally.

## Run the test

One test starts the backend on a temporary data folder and calls every URL the website uses. From `backend`, after step 2:

```sh
javac -encoding UTF-8 -cp build/manual-classes -d build/test-classes test/backend/ApiTest.java
java -cp build/manual-classes:build/test-classes backend.ApiTest
```

On Windows, write the classpath with `;` in place of `:`. It should end with `All checks passed.`

## Project structure

```text
backend/src/backend/
  Main.java            starts the server on port 8080; every URL is in route()
  Employee.java        abstract parent class (+ FullTimeEmployee, ContractEmployee, Intern)
  HrException.java     all custom exceptions
  Data.java            arrays with counters; loads and saves the .txt files
  Hr.java              employees, reviews and leave rules
  Promotions.java      promotion rules, readiness score, promoting
  Reports.java         dashboard and employee portal pages
  Accounts.java        sign-in, sessions and passwords
  AIHelper.java        the only class that talks to the AI
  Ai.java, AiChat.java the AI features
  Json.java            builds and reads JSON by hand
backend/data/          the .txt data files (created on first run)
frontend/src/          the React website (pages, components, api.js)
```
