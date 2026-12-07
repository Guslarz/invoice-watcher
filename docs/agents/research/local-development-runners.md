# Local development runners

## Recommendation

Prefer a project-owned Python CLI with port slots as the interface. It can reuse Gradle for
the application commands and Docker Compose for Kafka. For the fixed local stack, a small
Python supervisor is a candidate for `up`, `down`, `status` and `logs`. Process Compose
remains the tested alternative for process supervision if startup rollback or reliable
shutdown calls for more project-owned code than expected. Both options need the same
checkout-specific configuration to resolve service ports and URLs.

Keep the manual Gradle and Docker Compose commands as the baseline. Use Tilt if its resource UI
and file-triggered workflows are part of the desired experience. Consider Overmind only if the
project is willing to maintain its own dependency and readiness orchestration.

## Python CLI and port slots

`up --slot 9100` can select the block starting at port 9100, and `up` can reuse the
checkout's existing allocation or pick the available block with the lowest starting port.
The planned starting ports are 9000, 9100, 9200, 9300, 9400 and 9500. Compute each service
port by adding its fixed offset to the starting port, with offsets 0 through 5 for frontend,
backend, producer, Kafka, H2 and backend JDWP. Use the resulting ports to derive the frontend public base URL and proxy target,
Kafka's external advertised address and bootstrap URL, and the H2 JDBC URL. Each slot has a
predictable frontend origin for preconfigured OAuth callbacks.

Under a lock shared by worktrees, check the candidate listeners and record the slot owner
before starting any services. An unrelated program can still take a port after the check.
Handle a bind failure by stopping what the attempted start owns and releasing the slot when
cleanup is confirmed. Use a distinct Compose project and private data paths per checkout.
Keep the slot allocation and process identity available to subsequent invocations, so
`status`, `logs` and `down` resolve the right checkout. A stale PID or a port number alone
is insufficient to identify a process for shutdown.

The Python-only supervisor would own waiting for readiness, rolling back partial startup,
capturing per-service output and reaping host child processes. If it runs detached, verify what
happens when its parent terminal or the supervisor itself exits. The Process Compose trial
already demonstrated readiness gates, per-service logs and ordered shutdown while its control
socket was reachable. It also exposed the need for a recovery path when the socket disappears.
Port slots work with either supervisor. Neither a Python implementation nor slot allocation
was trialled during this research.

The proposed port mapping was tested separately with the existing research harness. The two
stacks ran concurrently on `9000–9005` and `9100–9105`. All services reached readiness with
the exact offsets above. Both frontend proxies reached their backends, both Kafka clients
listed the application topic via the host listener, and `jdb` connected on both debug ports.
The trial supplied the port values directly to the harness and used the temporary H2
initializer adapted to ports 9004 and 9104.

## Python CLI verification

The implemented CLI brought both stacks to readiness from two checkouts at the same time.
The host process and Docker port audit observed these exact TCP listener sets.

| Slot start | Host ports observed | Backend and producer Actuator ports |
| --- | --- | --- |
| 9000 with debug | 9000–9005 | 9001 and 9002 |
| 9100 | 9100–9104 | 9101 and 9102 |

Both frontends reached their own backend through the proxy. The Kafka protocol check returned
`all-mails` on each assigned host port. Both checkout overrides requested separate management
ports, and no listener was attributable to either stack outside its assigned set. A repeated
`up` reused the ready stack in slot 9000. After terminating the slot 9100 supervisor, `down`
recovered its host processes and Compose project. Slot 9000 stayed ready. Shutting down the
remaining stack closed its ports. Both Kafka volumes, H2 databases and logs remained available.

After retiring the IDE launchers, a fresh start through `config/local-stack/` again reached
readiness on exactly 9000–9005 with JDWP enabled. The standalone broker created `all-mails`
when the documented command ran the topic policy inside the broker. The supplemental dependency
snapshot attributes the pinned Kafka image to `config/local-stack/kafka.yml`.

## Entry points before the migration

| IntelliJ configuration | Command-line counterpart and dependencies |
| --- | --- |
| `local` | Compound of `kafka` and `MailProducerApp`. Start the broker, apply the existing `kafka-topics` policy and start the producer with the local profile. |
| `kafka` | `docker compose -p iw-local-kafka -f config/local-stack/kafka.yml up kafka`. Follow the separate [topic initialization step](../../setup/local.md#preparing-application-topics-and-attachment-storage) using the same project. |
| `MailProducerApp` | `./gradlew :apps:mail-producer-app:bootRun --args=--spring.profiles.active=local`. With registration on the same host, allocate its own HTTP port and use the same registration DAO as the backend in its stack. |
| `registration` | Compound of `UserRegistrationBackendApp` and `registration-frontend`. Both children start independently in IntelliJ. Prepare the database separately. |
| `UserRegistrationBackendApp` | `./gradlew :apps:user-registration-backend-app:bootRun` with the local profile, backend port, frontend public base URL and secure cookies disabled for local HTTP. |
| `registration-frontend` | `./gradlew :apps:user-registration-frontend-app:frontendServe`. Override the served port with `frontendPort` and supply an ignored proxy file using `frontendProxyConfig`. |
| `registration-h2` | `./gradlew :libs:dao-user-configuration-jpa-impl:localH2Server`. The current task fixes the TCP port at 9093 and stores the database under the module's `build/local-h2`. |
| `registration-h2-initialize` | `./gradlew :libs:dao-user-configuration-jpa-impl:localH2Initialize`. One-time setup for an empty disposable database after H2 is reachable. The initializer checks for existing tables. |
| `SecretHelperApp - generate-key`, `SecretHelperApp - encrypt`, `SecretHelperApp - decrypt` | Build the secret-helper JAR and run the matching command. Encryption and decryption use interactive input. Keep them as CLI commands, outside the long-running stack. |
| `docs` | `.venv-docs/bin/zensical serve` after provisioning the existing docs environment. Change the socket with `--dev-addr` for a second preview. |

[Local setup](../../setup/local.md) · [Secret helper](../../setup/keys-and-users.md)

## Candidates

| Option | Startup and readiness | Shutdown and logs | Overrides and debugger | Evidence |
| --- | --- | --- | --- | --- |
| Gradle and Docker Compose, Apache-2.0 | Existing tasks cover Java and Angular. Compose can gate containers using health checks and one-shot jobs. Host processes still need a shell or manual sequencing. | Compose handles its own containers and logs. Each host process is stopped and inspected separately in the baseline. | Explicit Compose project, later env files and Compose overrides handle Kafka. Host port, proxy and JDWP configuration are passed through separately. | Built all three apps from both checkouts. Ran Kafka topic setup and checked the Compose override and broker from the host. |
| Process Compose 1.124.0, Apache-2.0 | Single binary. Supports process readiness probes and dependencies on health or successful completion. The trial used protocol probes and the existing Kafka setup step. | `down` with ordered shutdown, process status and process-specific logs. Foreground Compose keeps the broker reachable by the process manager for shutdown. | Can merge YAML and load env files. The trial resolved a shared env file and local override through the same wrapper for Java, Angular and Compose. Each instance had its own Unix socket. IntelliJ can target a JVM debug port independently of the runner. | Ran the full two-checkout stack with local OAuth fixture values. |
| Tilt 0.37.9, Apache-2.0 | Single binary and Starlark Tiltfile. Local resources support probes and readiness dependencies. Tilt's native Compose resources treat a started container as ready. For Kafka, add a protocol probe or an explicit initialization command that waits. | Resource logs in the web UI or CLI, local processes under `tilt up`, and `tilt down` for its managed deployment resources. A foreground Compose wrapper still owns the broker lifecycle in the local-resource design. | Read checkout settings into the Tiltfile from environment or config. Assign each instance a distinct Tilt UI port and Compose project. Configure JVM debug ports in the launch commands. | Ran the full stack on A while B was running under Process Compose. |
| Overmind 2.5.1, MIT | Procfile and tmux. The documented interface launches processes together and has no built-in protocol readiness dependency graph. Waiting for Kafka/H2 and guarding one-shot steps would be shell code. | `quit`, process controls, multiplexed output and per-process tmux attach. | Supports additional env files, a distinct control socket, and automatic per-process `PORT` values. Declare explicit ports where the project needs URLs derived from them. JVM debugging uses the same JDWP launch flags. | Upstream docs only. |

[Compose license](https://github.com/docker/compose/blob/main/LICENSE) · [Compose startup order](https://docs.docker.com/compose/how-tos/startup-order/) · [Compose project names](https://docs.docker.com/compose/how-tos/project-name/) · [Compose variable interpolation](https://docs.docker.com/compose/how-tos/environment-variables/variable-interpolation/) · [Compose merge](https://docs.docker.com/reference/compose-file/merge/)

[Process Compose 1.124.0](https://github.com/F1bonacc1/process-compose/releases/tag/v1.124.0) · [Process lifetime](https://f1bonacc1.github.io/process-compose/launcher/) · [Process Compose configuration merge](https://f1bonacc1.github.io/process-compose/merge/) · [Process Compose client](https://f1bonacc1.github.io/process-compose/client/)

[Tilt 0.37.9](https://github.com/tilt-dev/tilt/releases/tag/v0.37.9) · [Tilt license](https://github.com/tilt-dev/tilt/blob/master/LICENSE) · [Tilt dependencies and readiness](https://docs.tilt.dev/resource_dependencies.html) · [Tilt local resources](https://docs.tilt.dev/local_resource.html) · [Tilt CLI](https://docs.tilt.dev/cli/tilt_up.html)

[Overmind 2.5.1](https://github.com/DarthSim/overmind/releases/tag/v2.5.1) · [Overmind license](https://github.com/DarthSim/overmind/blob/master/LICENSE) · [Overmind configuration and lifecycle](https://github.com/DarthSim/overmind) · [IntelliJ remote JVM debugging](https://www.jetbrains.com/help/idea/attach-to-process.html)

## Two-checkout trial

Linux, Temurin 25.0.3, the Gradle wrapper 9.9.2, Docker Engine 29.8.2, Docker Compose 5.6.0,
Kafka 4.3.1, H2 2.5.252 and repository revision `c064473`. Stack A used the assigned worktree
and B used a temporary detached clone of the same commit, with independent build outputs.
The prototype lived under the worktree's ignored `build/runner-research/`. The runtime
acceptance criterion was that both stacks start and reach readiness using local OAuth fixtures.

| Setting | A | B |
| --- | --- | --- |
| Frontend and OAuth public base URL | `http://localhost:14200` | `http://localhost:14300` |
| Backend and Angular proxy target | `127.0.0.1:18080` | `127.0.0.1:18180` |
| Producer HTTP | `127.0.0.1:18081` | `127.0.0.1:18181` |
| Host Kafka bootstrap and advertised address | `127.0.0.1:19092` | `127.0.0.1:19192` |
| User DAO H2 TCP port | `19093` | `19193` |
| Backend JDWP | `127.0.0.1:15005` | `127.0.0.1:15105` |
| Docker Compose project | `iw-runner-research-a` | `iw-runner-research-b` |

### Reproduce the checks

1. Build `:apps:user-registration-backend-app:bootJar`,
   `:apps:mail-producer-app:bootJar` and `:apps:user-registration-frontend-app:frontendBuild`
   in both checkouts. Start the JVM artifacts on their respective ports and use `frontendServe`
   to serve Angular with the generated proxy. For each JVM, load a shared Spring config and
   the local OAuth config using `spring.config.additional-location`.
2. Read a shared set of ports and then the checkout-specific overrides. Generate the frontend
   proxy, application public base URL, H2 JDBC URL and Kafka listener and client settings from
   those effective values. Use `-p <project>` consistently for Compose config, start, topic setup,
   logs and teardown. Check the rendered project name and ports with `docker compose config`
   before starting. The trial used `!override` to replace the fixed host port, a dedicated
   external listener, an internal `kafka:9092` listener for topic setup and a project-scoped
   named volume mounted at `KAFKA_LOG_DIRS`.
3. Give H2 a different loopback port and base directory for each checkout. Initialize the
   disposable databases using a temporary copy of the initializer with the same naming
   strategy as the runtime DAO. Each backend and producer used `ddl-auto=validate` against its
   own JDBC URL. Each producer also had private paths for the attachment database and files.
4. Probe Kafka with `kafka-topics.sh --list` and H2 with `SELECT 1`. Run the repository's existing
   Kafka topic policy after broker readiness. Wait for H2 setup before starting both Java
   apps, and for Kafka topic setup before starting the producer. Probe the two Spring readiness
   endpoints and the frontend HTTP endpoint. Check runner status and the backend process log.
5. Call `/api/session` through each frontend and inspect the `redirect_uri` parameter in its Google
   authorization response without following the redirect. Put a marker table in one H2 instance
   and check for it in both. Put a distinct topic marker in each broker and list topics on each
   host bootstrap port so the check also exercises advertised listeners. Attach to the backend
   with `jdb -attach 127.0.0.1:<port>` or IntelliJ Remote JVM Debug.
6. Stop one project. Verify that its application and debugger sockets are closed, its broker
   is stopped, and the other frontend, Spring readiness endpoints, H2 and Kafka still respond.

### Results

- Both Process Compose instances reported all long-running services ready and both one-shot jobs
  completed. Both frontend proxies returned the backend session response. The Google sign-in
  redirects named their own frontend callback ports.
- A separate Process Compose check loaded two YAML files with repeated `-f` and two dotenv files
  with repeated `-e`. The second YAML changed the process command, and the process saw the local
  port override while retaining a shared-only value.
- H2 marker query returned 1 for A and 0 for B. Each broker returned `all-mails` and its own
  marker topic. Docker showed distinct Kafka container and volume names. Separate H2 user
  and attachment databases existed in the two instance directories. The H2 marker and Kafka
  topic persisted when A was restarted.
- Process Compose returned the selected backend's log, and `down` closed A's frontend, backend,
  producer, H2, Kafka and JDWP listeners. A's Kafka container exited while B's stayed running.
- Tilt reused the A configuration and foreground Kafka wrapper, with executable probes for the
  local resources and a separate control UI port. Both initialization jobs completed and all
  services reached runtime status `ok`. The Tilt logs showed the expected frontend port. SIGINT
  closed A's service ports and stopped its broker. B's frontend, readiness endpoints, H2 query
  and Kafka topic listing still succeeded.
- `jdb` attached to both JVMs externally and listed application threads. IntelliJ attach was
  reviewed using JetBrains' documented Remote JVM Debug workflow.
- On the final cleanup, neither Process Compose control socket accepted connections while
  the trial services were still running. The cleanup used the trial's host-process identity
  and explicit Compose project names. The cause of the supervisor exit was undetermined.

### Issues found during research

- The Kafka Compose file uses `files` as its default project name because it is under
  `.run/files/`. The first trial supplied an interpolation variable called `COMPOSE_PROJECT`
  without passing `-p`. Compose selected `files` and recreated an existing, stopped
  InvoiceWatcher Kafka container from the former `imap-session-properties` checkout. Docker
  events identified the removed container and the earlier checkout path, which no longer exists.
  The trial container and newly created trial volume were removed. The previous container
  could not be faithfully restored. The trial then rendered and checked the explicitly scoped
  A and B projects before starting them.
- Both H2 Gradle tasks use port 9093 and the initializer also rejects URLs for alternate ports.
  The initializer references the former Spring Boot implicit naming strategy. The trial
  failed to load that class, then succeeded with the DAO's existing `JpaNamingStrategy` in the
  temporary initializer. [H2 initializer follow-up](../backlog/fix-local-h2-schema-initializer.md)
