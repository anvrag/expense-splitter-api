# Expense Splitter API (Mini-Splitwise)

A Spring Boot REST API for managing shared groups, logging expenses with **equal or exact custom splits**, and calculating **who owes whom** using an optimal settlement algorithm.

## Tech Stack
- **Java 21** + **Spring Boot 3.4**
- **Spring Data JPA / Hibernate** (H2 default, MySQL 8.0 profile ready)
- **Docker & Docker Compose** (multi-stage build + MySQL container)
- **JUnit 5, Mockito & JaCoCo** (11 unit tests)
- **Java Collections** (`HashMap`, `PriorityQueue` greedy debt simplification)
- **DTO Pattern (Java Records)**, **Bean Validation**, **Global Exception Handling** (`@RestControllerAdvice`)
- **Swagger / OpenAPI UI**

## Quick Start

### Option 1: Docker Compose (API + MySQL 8.0)
```bash
docker compose up --build
```

### Option 2: Local Maven (H2 in-memory DB)
```bash
mvn spring-boot:run
```
Run tests and generate the JaCoCo coverage report:
```bash
mvn test
```
Open **Swagger UI**: http://localhost:8081/swagger-ui.html

Switch to MySQL:
```bash
mvn spring-boot:run -Dspring-boot.run.profiles=mysql
```

## API Endpoints
| Method | Endpoint | Purpose |
|---|---|---|
| `POST` | `/api/groups` | Create an expense group (`201 Created`) |
| `GET` | `/api/groups/{groupId}` | Fetch group details and members |
| `POST` | `/api/groups/{groupId}/members` | Add a member to a group (`201 Created`) |
| `POST` | `/api/groups/{groupId}/expenses` | Add an `EQUAL` or `EXACT` split expense (`201 Created`) |
| `GET` | `/api/groups/{groupId}/expenses` | List all expenses in a group |
| `GET` | `/api/groups/{groupId}/balances` | Compute net balances and minimum settlement transactions |

## How Settlement Works
1. For each expense, add `amount` to `payer` and subtract each member's `shareAmount` in a `HashMap<Long, BigDecimal>`.
2. Separate members into two max-heaps (`PriorityQueue`): **creditors** (`+`) and **debtors** (`-`).
3. Greedily match the largest debtor with the largest creditor until all balances reach `0.00`.
