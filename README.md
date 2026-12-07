# InvoiceWatcher

InvoiceWatcher scans mailboxes on a schedule and publishes every new e-mail as an event to Kafka,
so invoices can be picked up and processed automatically.

📖 **Documentation: https://guslarz.github.io/invoice-watcher/**

- [System](docs/system/index.md) · [Setup](docs/setup/index.md) ·
  [In action](docs/results/index.md) · [Reference](docs/reference/index.md)
- For contributors: [Specifications](docs/agents/specs/index.md) ·
  [Decisions](docs/agents/adr/index.md) · [`AGENTS.md`](AGENTS.md)

## Quick start

Start the full local stack after preparing its [local configuration](docs/setup/local.md#run-a-stack-per-worktree).

```shell
python3 scripts/local-stack.py up
```

Build and verify the project with Gradle.

```shell
./gradlew build analyze
```

## Contributing

Development is spec-driven and every change goes through a pull request to `master`.
The rules — for AI agents and humans alike — are in [AGENTS.md](AGENTS.md). Ideas and TODOs for
later are collected in [docs/agents/backlog](docs/agents/backlog/README.md).

## License

[MIT](LICENSE)
