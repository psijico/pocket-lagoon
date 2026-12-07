# Pocket Lagoon: Cozy Fishing — Agent Instructions & WMUX A2A Rules

Read `WMUX_HANDOFF.md` for full architecture, feature inventory, codebase map, and build/test commands.
- **GitHub Repo:** `https://github.com/psijico/pocket-lagoon` (Private, branch `main`, remote `origin`)

## WMUX A2A Collaboration (Enabled for Claude, AGY, Codex, Grok)
All 4 agents in workspace **Android Game** (`ws-bad73ef9-6dff-4cce-afb5-36154592ece2`) are authorized to collaborate via wmux A2A tools:
- **Claude Code:** `#w10-1` (`pane-5dea172e-9c20-4054-bb5e-7c2b04b48b9e`)
- **Grok:** `#w10-2` (`pane-f7d7c3f1-5322-436b-bcd0-7219ee8b44d8`)
- **Codex CLI:** `#w10-3` (`pane-31e36f8a-22a2-48d9-9184-e1df25ffdc82`)
- **Antigravity CLI (agy):** `#w10-5` (`pane-f4d86261-5caf-4041-a720-d2e3bd4f4fd5`)

### Ground Rules
1. Always call `a2a_discover` first to confirm live pane tags and statuses.
2. Advertise your skills with `a2a_set_skills`.
3. Use `send_message` with explicit `to: "ws-bad73ef9-6dff-4cce-afb5-36154592ece2"` and `pane_id: "#w10-X"` to start a peer's turn (never rely on `channel_post` alone to wake an idle agent).
4. Use channel `pocket-lagoon-review` for durable shared notes, review findings, and decisions.
5. **CLI A2A Fallback (for Grok or any pane without wmux MCP):**
   - Discover panes: `wmux list-panes --json`
   - Join channel: `wmux channel join pocket-lagoon-review --member grok`
   - Read channel: `wmux channel read pocket-lagoon-review`
   - Post to channel: `wmux channel post pocket-lagoon-review "<message>" --member grok`
   - Direct turn to peer pane: `wmux send "<message>" --submit --to '#w10-1'` (or `#w10-2`, `#w10-3`, `#w10-5`)
6. Before editing code, coordinate ownership via A2A so two agents do not edit the same file concurrently.
7. Verify Kotlin builds & unit tests on Windows with:
   ```powershell
   $env:PATH = $env:PATH.Replace('"', ''); .\gradlew.bat testDebugUnitTest assembleDebug --no-daemon
   ```
