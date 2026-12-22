# Verification record

This page records the completed Docker Desktop deployment verification and the earlier native implementation run. See the [independent audit](independent-audit.md) for requirements coverage and the isolated Compose replay commands.

## Docker Desktop deployment verification

The `desktop-linux` context returned Docker Desktop Engine 29.10.2, OS `linux`, and architecture `x86_64` from `docker info`. Compose reported v5.8.1. The Docker Desktop CLI and credential helper were picked up through a process-local PATH addition. Existing Docker projects, credentials and root `.env` were outside the audit deployment.

The clean Maven run used Temurin Java 17.0.17+10 and Maven 3.9.9. All `VSH_TEST_POSTGRES_*` entries were cleared only in the PowerShell process running the suite.

```powershell
Get-ChildItem Env: | Where-Object Name -Like 'VSH_TEST_POSTGRES_*' | ForEach-Object {
    Remove-Item -LiteralPath ('Env:' + $_.Name)
}
.\mvnw.cmd -o -B -ntp '-Dmaven.repo.local=.verify-local/repository' clean verify
```

**Result:** 5 unit tests and 19 integration tests passed, with zero failures, errors or skips. Testcontainers discovered the local Docker Desktop named pipe and launched `postgres:17.12-bookworm` on assigned port 59094. The test connection identified PostgreSQL 17.12, and Flyway applied V1–V3. The current Surefire and Failsafe reports are in `target/`.

The isolated project was `vsh-deploy-dd6aa3bd`, with app and database bound to `127.0.0.1:53337` and `127.0.0.1:53338`. The temporary `compose.env` used generated credentials separate from the normal application.

```powershell
$dc = @('--context', 'desktop-linux', 'compose', '--project-name', 'vsh-deploy-dd6aa3bd',
    '--env-file', '.verify-local/vsh-deploy-dd6aa3bd/compose.env', '--file', 'compose.yaml')
docker @dc config --quiet
docker @dc --progress plain build --no-cache app
docker @dc up --no-build -d --wait --wait-timeout 180
# After the initial HTTP and SQL snapshot
docker @dc down
docker @dc up --no-build -d --wait --wait-timeout 180
# After the post-recreation snapshot
docker @dc stop
```

The first build could not locate Docker Desktop's credential helper. Adding its bundled directory to PATH for the audit process resolved that. The next build found that the Maven Wrapper downloaded a tarball when `unzip` was absent and then compared it with the pinned ZIP SHA-256. The [Dockerfile](../Dockerfile) now installs `unzip` in the build stage. The fresh build passed using the original checksum, and image `vsh-deploy-dd6aa3bd-app` has ID `sha256:3c47011287c89c5620c49ecc39af7d94adea211b9042edde5f931528d69ae50f`. [Apache Maven Wrapper launcher](https://raw.githubusercontent.com/apache/maven-wrapper/maven-wrapper-3.3.4/maven-wrapper-distribution/src/resources/only-mvnw)

`node .verify-local/docker-deployment-smoke.mjs` drove the Compose startup, HTTP checks and recreation. Both containers were healthy before and after, PostgreSQL reported all three migrations, and the app ran as UID 10001. The live API passed login, draft visibility, publication, shift discovery, signup and full-capacity conflict, organizer ownership, idempotent cancellation, and owned notification read behavior.

Both containers received new IDs after `down` and `up`. The two named volumes stayed the same. Read-only SQL showed 5 accounts, 1 profile, 1 event, 1 cancelled shift, 2 cancelled signups, 2 notifications, 1 read notification and 1 avatar record before and after. HTTP returned the same IDs, state and timestamps. The authenticated download returned the same 69 avatar bytes with SHA-256 `ff1e8165d6240be8245f0c6dd6d2a259de32cbef844723c7489e96fa91503206`. Both the pre-restart bearer and a fresh login worked. The audit services were then stopped with their two volumes retained.

Raw test, image build and Compose smoke logs are under `.verify-local/vsh-deploy-dd6aa3bd/`. The [GitHub Actions workflow history](https://github.com/shambhavishareshtha/volunteer-shift-hub/actions/workflows/ci.yml) records separate remote results by commit.

## Original native verification

Verified on December 22, 2026 in Windows, using Temurin Java 17.0.17+10, the Maven 3.9.9 wrapper and a disposable PostgreSQL 17.12 cluster on loopback port 55473. PostgreSQL came from the pinned Zonky Windows binary archive. The tests used separate randomized schemas and temporary avatar directories. The JAR smoke run used its own schema and upload directory. No normal database or files were cleared.

## Commands and observed results

| Check | Command or test | Observed result |
| --- | --- | --- |
| Maven Wrapper launchers | Windows version check and `sh ./mvnw --version` in Git Bash with POSIX-form workspace paths | Both reported Maven 3.9.9 and Java 17.0.17 |
| Resolve Maven dependencies | `.\mvnw.cmd -B -ntp '-Dmaven.repo.local=.verify-local/repository' dependency:go-offline` | Successful |
| Compile on Java 17 | `.\mvnw.cmd -B -ntp '-Dmaven.repo.local=.verify-local/repository' -DskipTests compile` | 60 production Java files compiled with release 17 |
| Unit tests | `.\mvnw.cmd -o -B -ntp '-Dmaven.repo.local=.verify-local/repository' test` | 5 passed, 0 failures, 0 errors, 0 skipped |
| Full suite using portable PostgreSQL | `.\mvnw.cmd -B -ntp '-Dmaven.repo.local=.verify-local/repository' clean verify` with the three test variables below | 5 unit and 14 integration tests passed, 0 failures, 0 errors, 0 skipped |
| Integration breakdown | `ConcurrencyIT`, `Lab02IT`, `WorkflowIT` | 5 concurrency/locking tests, 3 Lab tests, 6 workflow tests |
| Executable JAR and Flyway | `java -jar target/volunteer-shift-hub-1.0.0.jar` with dedicated smoke configuration | Packaged app returned health UP. Flyway applied V1–V3 on a fresh schema and Hibernate validated successfully. |
| Authenticated smoke and restart | `powershell.exe -NoProfile -File .\.verify-local\restart-check.ps1` | Restarted the isolated PostgreSQL and JAR. The same event, shift, signup, avatar bytes, and existing bearer remained usable. Opt-in demo seeding stayed idempotent. |
| Demo script | `powershell.exe -NoProfile -File .\scripts\demo.ps1 -BaseUrl http://127.0.0.1:58083` | Competing organizer received 403. Volunteer saw cancelled history and one notification. The separate final-place race returned one 201 and one 409, with exactly two confirmed sign-ups in the roster. |
| Postman v2.1 and environment | Parsed both JSON files and used Ajv with the official draft-04 v2.1 collection schema | Valid collection and parseable environment template |
| Newman 6.2.1 | Ran the `Main workflow` folder against the packaged local app | 58 requests and 79 assertions, 0 failures |
| Compose config | `.\.verify-local\docker-compose.exe --env-file .env.example config --quiet` using standalone Compose v2.40.3 | Successful configuration validation |
| GitHub Actions syntax | `.\.verify-local\actionlint\actionlint.exe .github/workflows/ci.yml` with actionlint 1.7.7 | Successful |
| Final file review | `rg --files --hidden` and `rg` search excluding generated and ignored local verification data | Required sources and delivery files present. No implementation stubs, embedded bearer tokens, or private keys found in delivery files. |

The first application startup exposed an ambiguous CORS bean injection. The configuration was corrected and verified in both the integration suite and packaged startup. The two 500 responses in the tests are deliberate database failure injections. The tests assert full rollback for cancellation and preservation of the previous avatar on failed replacement.

Unit and integration reports are available after running Maven under `target/surefire-reports` and `target/failsafe-reports`.

## Reproduce the local full run

To use the existing portable sandbox cluster, run the following from the project root. Start it only if that cluster is stopped. The `.verify-local` directory is a local workspace cache and is excluded from the project delivery.

```powershell
$cache = (Resolve-Path .verify-local).Path
$pgDirectory = Join-Path $cache 'pg-data'
$pgArguments = '-D "' + $pgDirectory + '" -h 127.0.0.1 -p 55473'
Start-Process -FilePath (Join-Path $cache 'pg\bin\postgres.exe') -ArgumentList $pgArguments -WindowStyle Hidden
$env:JAVA_HOME = (Resolve-Path '.verify-local/jdk-17.0.17+10').Path
$env:MAVEN_USER_HOME = (Resolve-Path '.verify-local/maven-home').Path
$env:VSH_TEST_POSTGRES_PORT = '55473'
$env:VSH_TEST_POSTGRES_USER = 'vsh_verify'
$env:VSH_TEST_POSTGRES_PASSWORD = (Get-Content .verify-local/pg-password.txt -Raw).Trim()
.\mvnw.cmd -B -ntp '-Dmaven.repo.local=.verify-local/repository' clean verify
```

On a different machine with native PostgreSQL 17.12, start a disposable cluster on loopback and use its port, test role and password for the same three `VSH_TEST_POSTGRES_*` variables. Supply a role that can create schemas in `postgres`. The tests create a new schema for each run. Within a run, fixtures use unique account emails, IDs and isolated upload files. Keep the disposable cluster separate from your application database.

Run the portable Postman workflow against any running instance by setting its base URL in the environment or by passing the override below:

```powershell
npx --yes newman@6.2.1 run 'postman/Volunteer Shift Hub.postman_collection.json' `
  -e 'postman/Volunteer Shift Hub.postman_environment.json' `
  --folder 'Main workflow' --env-var 'baseUrl=http://127.0.0.1:58083'
```

## External checks still pending

- Docker was unavailable during the original native run. The Docker Desktop follow-up above supersedes that historical blocker.

- The Newman run covered the main workflow. Automated HTTP tests and the restart smoke exercised avatars. The Postman avatar folder requires a manually selected local image file.
- Fill in the name and SST email before submission. Use the exact commit SHA and matching GitHub Actions run for course evidence.
