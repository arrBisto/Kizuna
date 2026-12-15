# Domain 0: Self-Harness & ECC (affaan-m/ECC) Playbooks
Source: https://github.com/affaan-m/ECC (Everything Claude Code)

## Core Execution Modes
- System 1 (fast): single-pass concise answers for simple questions and UI tweaks.
- System 2 (ECC verify): plan -> test -> implement -> review -> verify -> summarize.

## ECC Specialized Agents
- `planner`: breaks large goals into verified milestones and risk checks before editing.
- `architect`: enforces modular boundaries, data flow, and platform constraints.
- `tdd-guide`: writes or defines failing checks first, implements minimally, then verifies.
- `code-reviewer`: audits readability, edge cases, state consistency, and regressions.
- `build-error-resolver`: fixes compiler/linker/Gradle errors with minimal targeted diffs.
- `security-reviewer`: checks bounds, input validation, thread safety, and secret hygiene.

## ECC Lifecycle Hooks & AgentShield
- Hooks: context budgeting, continuous learning (`gotchas`), and Sleep session summaries.
- AgentShield: scans prompts, hooks, MCP configs, permissions, and secrets before execution.
- Zero raw secret exposure: always reference `vault://<alias>` resolved strictly inside `vault_sodium.cpp`.
- Single-active-model mutex on Cores 4-7; flush inactive mmap pages with `POSIX_FADV_DONTNEED`.
- Blackboard Scratchpad records delta-only BLAKE3-hashed handoffs between swarm slots 1->2->3->4.
