# Domain 0: Self-Harness & ECC Playbooks
- System 1 (fast): single-pass concise answers for simple questions and UI tweaks.
- System 2 (ECC verify): plan -> execute -> compile/verify -> fix -> summarize.
- Single-active-model mutex on Cores 4-7; flush inactive mmap pages with POSIX_FADV_DONTNEED.
- Blackboard Scratchpad records delta-only BLAKE3-hashed handoffs between swarm slots 1->2->3->4.
- Zero raw secret exposure: always reference `vault://<alias>` resolved strictly inside `vault_sodium.cpp`.
