# Bank Spring Boot test review

[Public report](Testing_Report.pdf) · [JUnit source](src/test/java/com/example/demo/service/AccountServiceTest.java) · [Case results](evidence/BSBT-25-results.csv) · [Project status](evidence/issue-index.csv)

This review covers the application at commit `cbc2365`. The isolated Maven module compiles the repository's production Java sources and runs ten JUnit 5 methods selected from the [contributed suite](https://github.com/MawadaMohamed9/Bank-Spring-Boot/tree/80b557e5e1f11d65c3f5b5e5f9b4c7860e2598b6). The root application build is unchanged.

## Reproduce the results

Use JDK 17 and run these commands separately from the repository root. On Windows, use a simple checkout path without an ampersand, such as `C:\BSBT`.

```powershell
.\mvnw.cmd -f Coursework_Review/pom.xml clean test
.\mvnw.cmd -f Coursework_Review/pom.xml jacoco:report
```

On macOS or Linux replace `.\mvnw.cmd` with `sh ./mvnw`. The wrapper downloads dependencies on first use.

The baseline test command exits with two assertion failures. Eight tests pass. Both failures expose the acceptance of negative amounts. Run the coverage command even after that exit, keeping the existing test data in `target`. Open `Coursework_Review/target/site/jacoco/index.html`.

## Evidence from 17 December 2026

- [Surefire output](evidence/JUnit-results.txt) and [JUnit screenshot](evidence/JUnit-results.png)
- [JaCoCo package view](evidence/JaCoCo-packages.png), [service view](evidence/JaCoCo-service.png) and [coverage counts](evidence/jacoco.csv)
- [Supplementary registration check](evidence/AC-01C.csv) with two failing empty-field checks and a passing control

The status index contains only issue keys, types, workflow states, sprint, priority and the presence of automated verification notes. Jira workflow status and Xray outcomes are separate. The full submission, student identifiers, account metadata, raw Jira export and private screenshots stay outside this public folder.
