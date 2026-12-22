# Technical Decisions (ADRs): Learnova

## ADR 001: Offline-First Architecture with Room
- **Context:** Students need reliable access to study materials and AI tutoring without internet connectivity (e.g. in lecture halls or transit).
- **Decision:** Use Room (SQLite) as the primary local data store with reactive Flow bindings.
- **Consequences:** All core features function offline; local storage management is required.

## ADR 002: On-Device AI as Default (LiteRT-LM / Needle3)
- **Context:** Privacy and zero-latency are paramount for academic notes and personal study queries.
- **Decision:** Make on-device LLM processing the default, with cloud AI strictly opt-in.
- **Consequences:** Requires handling hardware constraints (RAM, ARM64) and model weight downloads.

## ADR 003: Jetpack Compose for UI
- **Context:** Modern declarative UI framework required for responsive mobile and adaptive layout design.
- **Decision:** Adopt Jetpack Compose with Material 3 design system.
- **Consequences:** Consistent styling, reusable UI components, and seamless integration with Compose Multiplatform for future desktop support.
