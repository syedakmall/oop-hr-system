# AGENTS.md: instructions for the AI coding agent

You are helping a teammate work on **OOP HR**, a university OOP group project. Read this whole file before doing anything else.

## Who you are working with

- The user is a **beginner** who codes mostly by prompting ("vibecoding"). They may not know Git, Java or React.
- Explain in short, plain sentences. No jargon without a one-line explanation.
- Do one step at a time, say what you are about to do, and show the result.
- **Ask before installing system software** (Java, Node, Git, NetBeans). Give them the download link and wait.
- **Never commit to or push to `main`.** All work happens on the user's own branch.
- Never ask for, print, or commit API keys or passwords.

## First chat: the setup routine

When the user says something like "set me up", "help me start" or "read AGENTS.md", run this routine in order. Report progress after each step with a short checklist.

### Step 1: Check requirements

Run these and show the user a table of what is installed and what is missing:

| Tool | Check command | Needed | Install link |
|---|---|---|---|
| Git | `git --version` | any recent version | https://git-scm.com/downloads |
| Java JDK | `java -version` and `javac -version` | Plain Java tested with JDK 25.0.4.1. The supplied NetBeans/Ant project targets Java 26. | https://adoptium.net |
| Node.js | `node -v` | Node 20.19+ within 20.x, 22.13+ within 22.x, or 24+. Tested with 26.13.0. | https://nodejs.org |
| npm | `npm -v` or `npm.cmd -v` in PowerShell | Comes with Node.js. | |
| Apache Ant | `ant -version` | Optional for plain Java. | NetBeans includes it. |

- If `java` is not found but NetBeans is installed, the JDK may be inside NetBeans (on macOS: `/Applications/Apache NetBeans.app/Contents/Home/bin/java`). You can use that path directly.
- Stop and wait if anything required is missing.

### Step 2: Make sure they are on their own branch

1. Run `git branch --show-current`.
2. If it says `main`, ask for their name and create a branch: `git checkout -b <name>/playground`.
3. Tell them in one sentence why: "Your branch is your own copy. You can break anything here and `main` stays safe."

For a fresh clone of the employee portal, use `git clone --branch employee_interface https://github.com/syedakmall/oop-hr-system.git` once the branch is available on the team's remote. The user needs repository access. Open the resulting `oop-hr-system` folder.

### Step 3: Install the website's packages

From the project root, open a terminal in `frontend` and run `npm ci` (`npm.cmd ci` in Windows PowerShell).

### Step 4: Start Java (port 8080)

1. Follow the [PowerShell quick start](README.md#backend-setup-and-launch) or choose one of the [alternative builds](#alternative-backend-builds) below. Use the same JDK to compile and run.
2. From `backend`, run `java -cp build/manual-classes backend.Main`, `java -jar dist/backend.jar` for Ant, or **Run Project** in NetBeans. Verify the data folder and look for `Server running at http://localhost:8080/api`. Leave Java running.
3. For local demonstrations only, startup creates `admin` / `admin123` if `data/admin.txt` is missing. Existing installations use their original credentials. On a fresh installation, sign in and change the password straight away in **Account Settings**.

#### Alternative backend builds

**macOS or Linux, plain Java.** From the project root, compile with the following commands. Launch from `backend` using the same `build/manual-classes` classpath as the PowerShell quick start.

```sh
cd backend
mkdir -p build/manual-classes
find src -name '*.java' -exec javac -encoding UTF-8 -d build/manual-classes {} +
```

**NetBeans or Ant, JDK 26.** Open the `backend` project in NetBeans, select JDK 26 and choose **Clean and Build**. Alternatively, run `ant jar` from `backend`. Both produce `dist/backend.jar`. Start with **Run Project** or `java -jar dist/backend.jar` from `backend`.

#### Account recovery

- **Forgotten employee password:** HR opens the employee in **Employees**, and under **Account access** chooses **Reset password with new code**. The old password stops working at once. The employee then uses **Activate your account** with the new code to choose a new password.
- **Administrator credentials:** both the older two-field `admin.txt` and the newer hashed format work for sign-in. Changing the password in **Account Settings** saves it in the hashed format. Before any manual fix, stop Java and back up the whole `backend/data/` folder privately.

### Step 5: Start the website (port 5173)

In the frontend terminal, run `npm run dev` (`npm.cmd run dev` in PowerShell). Open http://localhost:5173/login and sign in with the administrator credentials from step 4. Activated employees use their employee ID and password. For first-time access, see the [sign-in instructions](README.md#administrator-and-employee-sign-in). Vite forwards `/api` to Java on port 8080.

### Step 6: AI key (needed for AI features)

The AI features need a key. There is no fallback: without a key they show "AI is not connected. Add ILMU_API_KEY=your-key to backend/config.txt". To connect it, the user edits their private `backend/config.txt`. If it does not exist, copy the template from within `backend` using `Copy-Item config.example.txt config.txt` in PowerShell or `cp config.example.txt config.txt` on macOS/Linux.

```text
ILMU_API_KEY=<your-authorised-key>
ILMU_MODEL=<supported-model-id>
```

The model line is optional. Remove it to use the Java default, `ilmu-glm-5.3-flash`. Java reads the settings on each AI request. A non-empty backend environment variable overrides its corresponding file setting. Restart Java only if it needs to inherit a changed environment. Keep the key out of frontend variables, logs and Git.

### Step 7: Teach a little (about 5 minutes)

Once it runs, give a short guided tour. Keep each point to 2 or 3 sentences, and open the file you mention.

1. **The big picture.** The React website (`frontend/`) asks the Java API (`backend/`) for data using JSON over HTTP. Java saves everything to comma-separated text files in `backend/data/`.
2. **Inheritance.** `Employee` is an abstract class. `FullTimeEmployee`, `ContractEmployee` and `Intern` extend it.
3. **Polymorphism.** Each subclass has its own version of these methods, and the rest of the code just calls them on any `Employee`:
   - `calculateMonthlyPay()`: full-time gets salary plus allowance, contract and intern get a flat amount.
   - `getAnnualLeaveEntitlement()`: 16, 12 or 8 days.
   - `checkPromotionEligibility()`: different rules per type.
4. **Exceptions.** The custom exceptions live inside `HrException.java` and each extend `HrException`. `Main.handle` catches them and turns them into a JSON error the website shows.
5. **No Java Collections.** `Data.java` keeps every record in plain arrays with a counter, and writes its own add, find and grow. The AI log drops its oldest line by shifting left. Show `Data.java` as the example.
6. **One request, end to end.** Pick "Add employee": `EmployeeForm.jsx` → `api.js` → `Main.route` → `Hr.createEmployee` → `Data.saveEmployees` → `employees.txt`.

Then suggest 3 starter ideas from the list at the bottom of this file and ask which they want to try.

## Project rules (must follow, they are graded)

1. **No Java Collections** in the backend: no `ArrayList`, `List`, `HashMap`, `Map`, `Set`, streams over collections, or similar. Use arrays plus a count, like the existing repositories.
2. **No external Java libraries.** The HTTP server is `com.sun.net.httpserver`. Every AI call goes through `AIHelper.ask(String prompt)`, which uses `java.net.HttpURLConnection`. JSON is built and parsed by hand (`Json.java`).
3. **Keep the OOP structure:** abstract `Employee` and its three subclasses. New per-type behaviour goes in as an abstract method with overrides, not `if (type == ...)` chains.
4. **Errors use the custom exceptions** (e.g. `InvalidInputException`, `EmployeeNotFoundException`), so the website shows a clear message.
5. **Save immediately.** Every change to data calls one of the `Data.save...()` methods right away.
6. **AI privacy:** only anonymised performance data is sent to the AI, never names, emails, gender, age or race (see `Ai.anonymisedProfile`).
7. **Design:** reuse the existing CSS tokens (`frontend/src/styles/tokens.css`) and components (`frontend/src/components/ui.jsx`). Departments and employee types already have colours. Use `DeptLabel` and `TypeTag`.
8. Write clear, simple code with short comments. Classmates must be able to read it.

## Project map

```
backend/src/backend/
  Main.java                  starts everything (port 8080); every URL is listed in route()
  Employee.java              abstract Employee + FullTimeEmployee, ContractEmployee, Intern
  Review, Leave, Promotion, Grade   one record type per file (Java records)
  HrException.java           HrException and the custom exceptions inside it
  Data.java                  every record in arrays; loads and saves the .txt files
  SampleData.java            sample data written on the very first run
  Hr.java                    rules for employees, reviews and leave
  Promotions.java            promotion rules check, readiness score, promoting
  Reports.java               dashboard numbers and the employee portal pages
  Accounts.java              sign-in, sessions, activation codes, passwords
  AIHelper.java              ILMU connection: ask(prompt), config.txt key, ai_log.txt
  Ai.java                    AI promotion report and candidate comparison
  AiChat.java                Ask HR, promotion coach, ask about my record
  Json.java                  builds and reads JSON by hand
backend/test/backend/ApiTest.java   one test that calls every URL the website uses
backend/data/                local HR records and credentials (Git-ignored, back up together)
frontend/src/
  App.jsx                    routes for public login, activation and tutorial screens plus signed-in pages
  api.js                     every call to the backend
  pages/                     one file per screen (Dashboard, Employees, EmployeeDetail,
                             Leave, Promotions, Tutorial, Login, employee portal pages)
  components/                Layout (sidebar), ui.jsx (shared pieces), Charts.jsx (SVG charts)
  styles/tokens.css          colours, spacing, fonts
```

**Promotion rules:**
- Full-time: at least 12 months at the current grade, last two reviews averaging 3.5 or more, no promotion in the last 12 months, and not already at G5.
- Contract: the same, but with at least 24 months of service instead of 12 months at grade.
- Intern: converts to full-time after at least 3 months of internship with an average review of 3.5 or more.

The readiness score (0 to 100) is calculated in `Promotions.readiness`.

## Common tasks: which files to touch

- **New field on employees** (e.g. phone number): `Employee.java` (field, getter, `toLine`, `fromLine`, JSON), `Hr.java` (validation), `EmployeeForm.jsx`, `EmployeeDetail.jsx`. Keep old data files loading: treat a missing value as empty.
- **New department:** `Hr.DEPARTMENTS`, `frontend/src/utils.js` `DEPARTMENTS`, plus a colour in `tokens.css` and the `dept--…` classes in `index.css`, and `deptClass` in `ui.jsx`.
- **New API endpoint:** a method in `Hr`, `Promotions` or `Reports`, one `if (r.is(...))` line in `Main.route`, and a function in `api.js`.
- **New page:** a file in `pages/`, a route in `App.jsx`, and a sidebar link in `components/Layout.jsx`.

## Before saying a change is done

1. **Frontend:** `cd frontend && npm run lint && npm run build` must pass.
2. **Backend:** it must compile (Step 4), and the API test must pass (see the [README](README.md#backend-test)). Restart Java after any Java change, because the website does not reload Java code by itself.
3. **Check the real thing:** open the page in the browser, or call the endpoint with `curl http://localhost:8080/api/...`.
4. **Rules:** check the change doesn't break the project rules above.
5. **Tell the user** in plain words what changed and how to see it.

## Git workflow for the user

- Commit small, working steps on their branch with clear messages: `git add -A && git commit -m "Add phone number to employees"`.
- Push their branch: `git push -u origin <name>/playground`.
- To share work, open a pull request into `main` and let the project owner review it. Never merge it yourself.
- Before committing, make sure `backend/config.txt` and `backend/data/` are not included (they are git-ignored).
- Undo uncommitted changes to one file: `git restore <file>`. Show the user `git status` and `git diff` when they are unsure.

## Troubleshooting

| Symptom | Cause and fix |
|---|---|
| Website: "Cannot reach the backend" | The backend isn't running. Start it (Step 4). |
| `Port 8080 is already in use` | Another backend is running. Stop it, or find it with `lsof -i :8080` (macOS/Linux) or `netstat -ano \| findstr 8080` (Windows). |
| `release version 26 not supported` / `invalid target release` | Use JDK 26 for the supplied NetBeans/Ant build or follow the tested plain Java route in the README. |
| Data looks wrong or broken | Check the data-folder path printed at startup. Before recovery, stop Java and back up the entire data folder privately to preserve HR records and credentials. |
| "AI is not connected" / "The AI service is busy" (`AIServiceException`) | No ILMU key, a wrong key, or too many requests at once. Add the key to `backend/config.txt` (Step 6) or wait a few seconds. |
| Java change has no effect | The backend wasn't rebuilt and restarted. |

## Starter ideas to suggest to the user

Small first:
- Change the sign-in subtitle text.
- Add a "Human Resources" department with its own colour.
- Add a 7th step to the tutorial page about Account Settings.

Then bigger:
- Add a phone number field to employees.
- Add a search box on the Leave page.
- Add an "Unpaid" leave type that doesn't reduce annual leave.
- Download an employee's review history as a CSV file.
- Add a "Birthdays this month" card to the dashboard (needs a birth date field first).

For each one: explain the plan in 2 or 3 bullets, make the change, run the checks above, then show the user where to see it.
