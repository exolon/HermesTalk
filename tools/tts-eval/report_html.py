"""Generates self-contained tools/tts-eval/output/listen.html listening & benchmark report."""

from __future__ import annotations

import html
from pathlib import Path
from typing import Any


def generate_listen_html(results: dict[str, Any], output_path: Path) -> Path:
    """Writes a self-contained HTML page grouping all voices side-by-side per Greek phrase."""
    engines: list[dict[str, Any]] = results.get("engines", [])
    phrases: list[dict[str, Any]] = results.get("phrases", [])
    meta: dict[str, Any] = results.get("metadata", {})

    summary_rows_html = []
    for eng in engines:
        s = eng.get("summary", {})
        voices_count = len(eng.get("voices", []))
        summary_rows_html.append(
            f"""
            <tr>
              <td><strong>{html.escape(eng['engine_name'])}</strong><br>
                  <span class="sub">{html.escape(eng['runtime'])}</span></td>
              <td>{eng['model_disk_mb']:.1f} MB</td>
              <td>{eng['cold_start_ms']:.0f} ms</td>
              <td>{eng.get('voice_prep_ms', 0.0):.0f} ms</td>
              <td>{s.get('mean_latency_ms', 0.0):.1f} ms</td>
              <td>{s.get('p95_latency_ms', 0.0):.1f} ms</td>
              <td><strong>{s.get('mean_rtf', 0.0):.3f}</strong></td>
              <td>{eng['peak_rss_mb']:.1f} MB</td>
              <td>{eng['sample_rate']} Hz ({voices_count} voices)</td>
            </tr>
            """
        )

    # Index utterances by (phrase_id, engine_id)
    by_phrase_engine: dict[tuple[str, str], list[dict[str, Any]]] = {}
    for eng in engines:
        eng_id = eng["engine_id"]
        for utt in eng.get("utterances", []):
            key = (utt["phrase_id"], eng_id)
            by_phrase_engine.setdefault(key, []).append(utt)

    phrase_sections = []
    for phrase in phrases:
        pid = phrase["id"]
        ptext = phrase["text"]
        pcat = phrase.get("category", "")

        engine_columns = []
        for eng in engines:
            eng_id = eng["engine_id"]
            utts = by_phrase_engine.get((pid, eng_id), [])
            cards = []
            for u in utts:
                gender_cls = "badge-female" if u["gender"] == "female" else "badge-male"
                rtf_cls = "badge-fast" if u["rtf"] <= 0.35 else ("badge-mid" if u["rtf"] <= 0.8 else "badge-slow")
                cards.append(
                    f"""
                    <div class="voice-card">
                      <div class="voice-head">
                        <span class="voice-name">{html.escape(u['voice_name'])}</span>
                        <span class="badge {gender_cls}">{html.escape(u['gender'])}</span>
                      </div>
                      <audio controls preload="none" src="{html.escape(u['wav_rel_path'])}"></audio>
                      <div class="metrics-row">
                        <span class="badge badge-neutral">{u['latency_ms']:.0f} ms</span>
                        <span class="badge badge-neutral">dur {u['audio_duration_ms']:.0f} ms</span>
                        <span class="badge {rtf_cls}">RTF {u['rtf']:.3f}</span>
                      </div>
                    </div>
                    """
                )
            engine_columns.append(
                f"""
                <div class="engine-col">
                  <h3>{html.escape(eng['engine_name'])}</h3>
                  <div class="voice-grid">{''.join(cards)}</div>
                </div>
                """
            )

        phrase_sections.append(
            f"""
            <section class="phrase-block">
              <div class="phrase-header">
                <span class="phrase-id">{html.escape(pid)}</span>
                <h2>{html.escape(ptext)}</h2>
                <span class="phrase-cat">{html.escape(pcat)}</span>
              </div>
              <div class="engine-columns">
                {''.join(engine_columns)}
              </div>
            </section>
            """
        )

    notes_items = "".join(
        f"<li><strong>{html.escape(eng['engine_name'])}:</strong> {html.escape(eng.get('notes', ''))}</li>"
        for eng in engines
        if eng.get("notes")
    )

    doc = f"""<!doctype html>
<html lang="el">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>HermesTalk — Greek Offline TTS CPU Evaluation</title>
  <style>
    :root {{
      --bg: #f5f7fa; --surface: #ffffff; --border: #dce3ec;
      --text: #14202b; --muted: #58697a; --accent: #1b6b6d;
    }}
    * {{ box-sizing: border-box; }}
    body {{
      margin: 0; padding: 24px; background: var(--bg); color: var(--text);
      font-family: system-ui, -apple-system, "Segoe UI", Roboto, sans-serif;
      line-height: 1.45;
    }}
    header {{ max-width: 1360px; margin: 0 auto 24px; }}
    h1 {{ margin: 0 0 6px; font-size: 1.65rem; }}
    .meta {{ color: var(--muted); font-size: 0.9rem; }}
    main {{ max-width: 1360px; margin: 0 auto; display: flex; flex-direction: column; gap: 20px; }}
    .card {{
      background: var(--surface); border: 1px solid var(--border);
      border-radius: 14px; padding: 18px; overflow-x: auto;
    }}
    table {{ width: 100%; border-collapse: collapse; font-size: 0.92rem; }}
    th, td {{ text-align: left; padding: 10px 12px; border-bottom: 1px solid var(--border); }}
    th {{ background: #eef3f7; font-weight: 600; white-space: nowrap; }}
    .sub {{ font-size: 0.8rem; color: var(--muted); }}
    .notes {{ margin: 12px 0 0; padding-left: 18px; color: var(--muted); font-size: 0.86rem; }}
    .phrase-block {{
      background: var(--surface); border: 1px solid var(--border);
      border-radius: 14px; padding: 18px;
    }}
    .phrase-header {{
      display: flex; align-items: baseline; gap: 10px; flex-wrap: wrap;
      margin-bottom: 14px; padding-bottom: 10px; border-bottom: 1px solid var(--border);
    }}
    .phrase-header h2 {{ margin: 0; font-size: 1.35rem; }}
    .phrase-id {{
      background: #e6f2f2; color: var(--accent); font-weight: 700;
      padding: 2px 8px; border-radius: 6px; font-size: 0.82rem;
    }}
    .phrase-cat {{ color: var(--muted); font-size: 0.82rem; margin-left: auto; }}
    .engine-columns {{
      display: grid; grid-template-columns: repeat(auto-fit, minmax(360px, 1fr)); gap: 16px;
    }}
    .engine-col h3 {{
      margin: 0 0 10px; font-size: 1rem; color: var(--accent);
    }}
    .voice-grid {{
      display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 10px;
    }}
    .voice-card {{
      border: 1px solid var(--border); border-radius: 10px; padding: 10px;
      background: #fafcfd; display: flex; flex-direction: column; gap: 8px;
    }}
    .voice-head {{ display: flex; justify-content: space-between; align-items: center; gap: 6px; }}
    .voice-name {{ font-weight: 600; font-size: 0.92rem; }}
    audio {{ width: 100%; height: 36px; }}
    .metrics-row {{ display: flex; flex-wrap: wrap; gap: 5px; }}
    .badge {{
      display: inline-block; padding: 2px 7px; border-radius: 999px;
      font-size: 0.74rem; font-weight: 600;
    }}
    .badge-female {{ background: #fce7f3; color: #9d174d; }}
    .badge-male {{ background: #dbeafe; color: #1e40af; }}
    .badge-neutral {{ background: #edf2f7; color: #334155; }}
    .badge-fast {{ background: #dcfce7; color: #166534; }}
    .badge-mid {{ background: #fef9c3; color: #854d0e; }}
    .badge-slow {{ background: #fee2e2; color: #991b1b; }}
  </style>
</head>
<body>
  <header>
    <h1>HermesTalk — Offline Greek Multi-Voice TTS Evaluation</h1>
    <div class="meta">
      Generated: {html.escape(str(meta.get('generated_at', '')))} &middot;
      CPU: {html.escape(str(meta.get('cpu', '')))} &middot;
      Threads: {html.escape(str(meta.get('num_threads', 4)))} &middot;
      Platform: {html.escape(str(meta.get('platform', '')))}
    </div>
  </header>
  <main>
    <section class="card">
      <table>
        <thead>
          <tr>
            <th>Engine</th>
            <th>Model Disk</th>
            <th>Cold Start</th>
            <th>Voice Prep</th>
            <th>Mean Latency</th>
            <th>P95 Latency</th>
            <th>Mean RTF</th>
            <th>Peak RSS</th>
            <th>Audio</th>
          </tr>
        </thead>
        <tbody>
          {''.join(summary_rows_html)}
        </tbody>
      </table>
      <ul class="notes">{notes_items}</ul>
    </section>
    {''.join(phrase_sections)}
  </main>
</body>
</html>
"""
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_text(doc, encoding="utf-8")
    return output_path
