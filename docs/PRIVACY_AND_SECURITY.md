# Privacy & Security Architecture: Learnova

## 1. Privacy-First Principles
1. **Local-First Default:** All documents, embeddings, chat logs, and quiz results remain on the device by default.
2. **No Mandatory Account:** Users can use all core offline learning features without registration or cloud login.
3. **Explicit Cloud Consent:** Cloud AI assistance (Gemini API) is strictly opt-in and requires explicit user consent per query or session. No academic documents are ever silently uploaded.
4. **Data Purge:** Users retain full control to delete all local database records, cached models, and downloaded files instantly.

## 2. Data Flow Diagram
```mermaid
graph LR
    User[User / Student] -->|Import PDF/Notes| App[Local App Sandbox]
    App -->|Store Chunks| Room[(Room Database)]
    App -->|Embed & Retrieve| LocalAI[On-Device LiteRT-LM / BGE]
    LocalAI -->|Generate Answer| App
    App -->|Display to User| User
    
    subgraph Optional Cloud
        User -.->|Opt-In Toggle| CloudConsent{Explicit Consent?}
        CloudConsent -->|Yes| Gemini[Google Gemini API]
    end
```

## 3. Credential & Secret Management
- API keys (e.g., Firebase, Gemini) are injected via the Secrets Gradle Plugin (`.env`) and excluded from version control.
- Release signing keys are read from secure environment variables.
