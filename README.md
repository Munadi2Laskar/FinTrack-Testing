# FinTrack – Smart Expense Tracker

A web-based personal finance app built for the **Software Verification and Testing (SVT)** course.

## Features
- Add income and expense transactions
- Choose a category and date
- View total income, total expenses and remaining balance
- View the 10 most recent transactions
- Dashboard UI: sidebar, search, income/expense stat cards with month-over-month badges, income-vs-expenses line chart, spending-by-category donut, light/dark theme
- Delete transactions
- Server-side validation (amount > 0; type, category and date required)

## Tech stack
Java 21 · Spring Boot 3.4.5 · Spring MVC · Spring Data JPA · H2 · Thymeleaf · HTML/CSS · Maven · JUnit 5 · Mockito

## Run
```bash
mvn spring-boot:run
```
Open http://localhost:8080
H2 console: http://localhost:8080/h2-console (JDBC URL `jdbc:h2:mem:fintrackdb`, user `sa`, empty password)

## Build / test
```bash
mvn clean package
mvn test
```

## Structure
```
src/main/java/com/fintrack
  model/        Transaction, TransactionType
  repository/   TransactionRepository
  service/      TransactionService, MonthlySummary
  controller/   DashboardController
src/main/resources/templates/dashboard.html
src/main/resources/static/   css/style.css, js/app.js (Chart.js is loaded from a CDN)
docs/           test plan, test cases, browser checklist (to be filled)
```
