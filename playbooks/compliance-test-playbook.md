# Compliance-Critical Test Generation Playbook

## Objective

Generate unit tests for compliance-critical code paths across our monorepo.
Target: increase coverage on transaction processing, authentication, PII handling,
and audit logging from current ~30% to 80%+ on each service.

## Context

This monorepo contains 12+ microservices in Java, TypeScript, and Python.
An upcoming OCC regulatory examination requires demonstrated test coverage on
compliance-critical paths, with focus on edge cases around error handling and
data validation. Prioritize compliance-critical paths over general coverage.

## Compliance-Critical Paths (Priority Order)

1. **Transaction validation** — amount limits, wire/ACH rules, sanctions screening,
   velocity checks, SAR threshold flagging
2. **PII handling** — masking of SSN, account numbers, email, names, IP addresses;
   verify PII never leaks into logs or error messages
3. **Audit logging** — all state changes produce audit records; audit write failures
   must throw (not be swallowed); PII in audit records must be masked
4. **Authentication** — lockout after failed attempts, MFA enforcement, risk-based
   step-up, session creation/revocation

## Testing Standards by Language

### Java (JUnit 5 + Mockito)

- Use `@ExtendWith(MockitoExtension.class)` on test classes
- Mock all external dependencies (database, message queue, external APIs) using
  `@Mock` and `@InjectMocks` or constructor injection
- Use `@BeforeEach` for test setup
- Naming convention: `should[ExpectedBehavior]_when[Condition]`
- Example: `shouldDeclineTransaction_whenAmountExceedsLimit`
- Assert using `assertEquals`, `assertTrue`, `assertThrows` — not Hamcrest
- Verify mock interactions with `verify(mock).method(args)` for critical side effects
- Use `BigDecimal` for all monetary assertions (never `double`)

### TypeScript (Jest)

- Use `jest.fn()` for mocking, `jest.spyOn()` for partial mocks
- Use `describe` / `it` blocks with descriptive names
- Mock async dependencies with `jest.fn().mockResolvedValue()` / `.mockRejectedValue()`
- Naming: `it('should [behavior] when [condition]')`
- Assert with `expect().toBe()`, `expect().toThrow()`, `expect().toHaveBeenCalledWith()`

### Python (pytest)

- Use `unittest.mock.MagicMock` and `unittest.mock.patch` for dependencies
- Use `pytest.raises` for exception testing
- Naming: `test_should_[behavior]_when_[condition]`
- Use fixtures for shared setup via `@pytest.fixture`

## Edge Cases to Cover (REQUIRED)

For each compliance-critical class/module, generate tests for:

1. **Null/missing inputs** — null transaction, missing required fields, empty strings
2. **Boundary values** — exact limit amounts ($50,000.00), zero, negative, one cent
3. **Error handling** — external service unavailable, timeout, unexpected exception
4. **Security boundaries** — sanctions screening failure MUST block (not pass through);
   audit write failure MUST throw (not be swallowed)
5. **PII leakage** — verify masked output never contains original SSN, account number,
   or email in unmasked form
6. **State transitions** — verify transaction status changes (PENDING → APPROVED,
   PENDING → DECLINED, PENDING → FLAGGED) and that each produces an audit record

## Verification

After generating tests:

1. Run the full test suite — all tests must pass
2. Generate a coverage report
3. Verify coverage on compliance-critical classes is 80%+
4. If below 80%, identify uncovered branches and add tests

## What NOT to Do

- Do not write tests that assert trivial behavior (e.g., getter/setter tests)
- Do not test framework behavior (e.g., Spring DI, JUnit lifecycle)
- Do not use real database connections or external services — always mock
- Do not include PII (even fake) in test names or descriptions visible in CI logs
- Do not modify the source code — only add test files
