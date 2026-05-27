# BofA Demo Monorepo — Devin Test Coverage Pilot

Simulated monorepo for demonstrating Devin's test generation capabilities against compliance-critical banking services.

## Structure

```
services/
  transaction-processing/   Java 17 / Spring Boot 3 / JUnit 5 / Mockito
  auth-service/              TypeScript / Jest
  audit-service/             Python / pytest

playbooks/
  compliance-test-playbook.md   Devin playbook for test generation

devin-output-example/          Pre-completed test files (backup session)
```

## Current Coverage (Baseline)

| Service                 | Language   | Coverage | Compliance Paths |
|-------------------------|------------|----------|------------------|
| transaction-processing  | Java       | ~30%     | 12%              |
| auth-service            | TypeScript | 0%       | 0%               |
| audit-service           | Python     | 0%       | 0%               |

## Running Tests

### Java (transaction-processing)
```bash
cd services/transaction-processing
mvn test jacoco:report
# Coverage report: target/site/jacoco/index.html
```

### TypeScript (auth-service)
```bash
cd services/auth-service
npm install && npm test
```

### Python (audit-service)
```bash
cd services/audit-service
pip install -r requirements.txt
pytest --cov=. --cov-report=html
```
