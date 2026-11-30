# AVY v0.6.4 – Smart Direct Answer Engine

- Search results page keeps the existing Google-style source cards, tabs, and voice-search control.
- The “सभी” tab can show a sourced “सीधा जवाब” card above the result cards.
- Answer provider order: DuckDuckGo Instant Answer first, then a relevance-filtered Wikipedia extract fallback.
- The fallback requires meaningful query/page overlap and only displays sourced text with a Wikipedia source link; if relevance is insufficient, it leaves the direct-answer card hidden rather than inventing an answer.
- Capital questions prioritize the sentence containing “राजधानी” / “capital” when present in the source extract.
- No Gemini dependency or API key is required for search/direct answers.
- Version: 0.6.4 (versionCode 20).

Build and phone verification are still required on the Windows laptop. This source has not been device-tested in this environment.
