# audy — Repository Guidelines

- **Performance first (highest priority)**: Optimize for low latency, minimal memory/CPU overhead, and instant responsiveness across every target before anything else.
- **Write less code and keep it simpler**: Prefer small, direct implementations over abstractions or boilerplate; remove unnecessary complexity whenever possible.
- **Keep [FEATURES.md](./FEATURES.md) always updated**: Whenever you add, move, change, or remove a feature in any target (`noctalia/`, `web/`, or native apps), update [FEATURES.md](./FEATURES.md) in the same change (`[x]` implemented, `[~]` changed for app target, `[ ]` planned).
- **Keep [GLOSSARY.md](./GLOSSARY.md) aligned**: Use the canonical terms (`Sidebar`, `Playlist`, `Track`, `Player`, `Bookmark`) across code, UI copy, and docs. Update [GLOSSARY.md](./GLOSSARY.md) whenever a new domain concept is introduced or refined.
