# OOP HR

An HR management system: employees, quarterly reviews, leave, promotions and progress tracking, with an optional AI second opinion on promotions.

- **Backend:** Java (no external libraries), REST API on port 8080, data saved in text files
- **Frontend:** React + Vite on port 5173

## Requirements

- **JDK 26** (the one bundled with Apache NetBeans works)
- **Apache Ant** (bundled with NetBeans), or just use NetBeans
- **Node.js 20+** and npm

## 1. Run the backend

**With NetBeans:** open the `backend` folder as a project and press **Run**.

**From the terminal:**

```bash
cd backend
ant jar
java -jar dist/backend.jar
```

The API starts at `http://localhost:8080/api`. On the first run it creates `backend/data/` with sample data. Delete that folder to reset everything.

## 2. Run the frontend

In a second terminal:

```bash
cd frontend
npm install
npm run dev
```

Open http://localhost:5173 and sign in with:

- Username: `admin`
- Password: `admin123`

New users can open http://localhost:5173/tutorial for a short guide (no sign-in needed).

## 3. Turn on the AI (optional)

The AI features (promotion report and candidate comparison) use [Groq](https://console.groq.com). Without a key the app still works and shows a rule-based assessment instead.

```bash
cd backend
cp config.example.txt config.txt
```

Put your key in `config.txt`, then restart the backend:

```
GROQ_API_KEY=your-groq-api-key
GROQ_MODEL=openai/gpt-oss-20b
```

`config.txt` is ignored by git, so your key is never committed. Only anonymised performance data is sent to the AI, never names or personal details.

## Project structure

```
backend/
  src/backend/
    model/        Employee (abstract) with FullTime, Contract and Intern subclasses
    exception/    custom exceptions, returned to the frontend as JSON errors
    repository/   loading and saving the text files, plus the sample data
    service/      business rules, promotion checks, AI, progress tracking
    server/       REST API handlers
frontend/
  src/
    pages/        one file per screen
    components/   shared UI and charts
```
