"""Generates tools/tts-eval/output/listen_pocket_int8.html A/B comparison report."""

from __future__ import annotations

import html
from pathlib import Path
from typing import Any


def generate_pocket_ab_html(
    int8_results: dict[str, Any],
    baseline_results: dict[str, Any] | None,
    output_dir: Path,
    html_path: Path,
) -> Path:
    """Writes a self-contained HTML page comparing Pocket INT8 vs Pocket FP32 & Supertonic 3 INT8."""
    meta = int8_results.get("metadata", {})
    phrases: list[dict[str, Any]] = int8_results.get("phrases", [])
    int8_summary = int8_results.get("summary", {})
    bundle_files: list[dict[str, Any]] = int8_results.get("file_sizes", [])

    # Build top summary rows: Pocket INT8 + baseline engines if available
    summary_rows = [
        f"""
        <tr class="highlight-row">
          <td><strong>Pocket TTS Greek INT8 (6L)</strong><br>
              <span class="sub">{html.escape(str(int8_results.get('runtime', 'sherpa-onnx 2.0.3')))}</span></td>
          <td>{int8_results['model_disk_mb']:.1f} MB</td>
          <td>{int8_results['cold_start_ms']:.0f} ms</td>
          <td>{int8_summary.get('first_utterance_mean_ms', 0.0):.0f} ms</td>
          <td><strong>{int8_summary.get('warm_mean_latency_ms', 0.0):.1f} ms</strong></td>
          <td>{int8_summary.get('warm_p95_latency_ms', 0.0):.1f} ms</td>
          <td><strong>{int8_summary.get('warm_mean_rtf', 0.0):.3f}</strong></td>
          <td><strong>{int8_results['peak_rss_mb']:.1f} MB</strong></td>
        </tr>
        """
    ]

    baseline_by_phrase: dict[tuple[str, str], list[dict[str, Any]]] = {}
    baseline_engines: list[dict[str, Any]] = []
    if baseline_results:
        for eng in baseline_results.get("engines", []):
            baseline_engines.append(eng)
            s = eng.get("summary", {})
            summary_rows.append(
                f"""
                <tr>
                  <td><strong>{html.escape(eng['engine_name'])}</strong><br>
                      <span class="sub">{html.escape(eng['runtime'])}</span></td>
                  <td>{eng['model_disk_mb']:.1f} MB</td>
                  <td>{eng['cold_start_ms']:.0f} ms</td>
                  <td>{eng.get('voice_prep_ms', 0.0):.0f} ms (prep)</td>
                  <td>{s.get('mean_latency_ms', 0.0):.1f} ms</td>
                  <td>{s.get('p95_latency_ms', 0.0):.1f} ms</td>
                  <td>{s.get('mean_rtf', 0.0):.3f}</td>
                  <td>{eng['peak_rss_mb']:.1f} MB</td>
                </tr>
                """
            )
            for u in eng.get("utterances", []):
                wav_abs = output_dir / u["wav_rel_path"]
                if wav_abs.exists():
                    baseline_by_phrase.setdefault((u["phrase_id"], eng["engine_id"]), []).append(u)

    # Index Pocket INT8 utterances by phrase_id
    int8_by_phrase: dict[str, list[dict[str, Any]]] = {}
    for u in int8_results.get("utterances", []):
        int8_by_phrase.setdefault(u["phrase_id"], []).append(u)

    file_rows = "".join(
        f"<tr><td><code>{html.escape(f['path'])}</code></td><td>{f['mb']:.2f} MB</td><td>{f['bytes']:,} B</td></tr>"
        for f in bundle_files
    )

    phrase_blocks = []
    for phrase in phrases:
        pid = phrase["id"]
        ptext = phrase["text"]
        pcat = phrase.get("category", "")

        def render_cards(utts: list[dict[str, Any]], show_cold_tag: bool = False) -> str:
            cards = []
            for u in utts:
                gender_cls = "badge-female" if u["gender"] == "female" else "badge-male"
                rtf_cls = "badge-fast" if u["rtf"] <= 0.35 else ("badge-mid" if u["rtf"] <= 0.8 else "badge-slow")
                warm_badge = ""
                if show_cold_tag:
                    warm_badge = (
                        '<span class="badge badge-cold">1st (cold ref)</span>'
                        if u.get("is_first_for_voice")
                        else '<span class="badge badge-warm">warm cache</span>'
                    )
                cards.append(
                    f"""
                    <div class="voice-card">
                      <div class="voice-head">
                        <span class="voice-name">{html.escape(u['voice_name'])}</span>
                        <span class="badge {gender_cls}">{html.escape(u['gender'])}</span>
                      </div>
                      <audio controls preload="none" src="{html.escape(u['wav_rel_path'])}"></audio>
                      <div class="metrics-row">
                        {warm_badge}
                        <span class="badge badge-neutral">{u['latency_ms']:.0f} ms</span>
                        <span class="badge badge-neutral">dur {u['audio_duration_ms']:.0f} ms</span>
                        <span class="badge {rtf_cls}">RTF {u['rtf']:.3f}</span>
                      </div>
                    </div>
                    """
                )
            return "".join(cards)

        cols_html = [
            f"""
            <div class="engine-col primary-col">
              <h3>Pocket TTS Greek INT8 (sherpa-onnx 2.0.3)</h3>
              <div class="voice-grid">{render_cards(int8_by_phrase.get(pid, []), show_cold_tag=True)}</div>
            </div>
            """
        ]

        for eng in baseline_engines:
            utts = baseline_by_phrase.get((pid, eng["engine_id"]), [])
            if utts:
                cols_html.append(
                    f"""
                    <div class="engine-col">
                      <h3>{html.escape(eng['engine_name'])}</h3>
                      <div class="voice-grid">{render_cards(utts, show_cold_tag=False)}</div>
                    </div>
                    """
                )

        phrase_blocks.append(
            f"""
            <section class="phrase-block">
              <div class="phrase-header">
                <span class="phrase-id">{html.escape(pid)}</span>
                <h2>{html.escape(ptext)}</h2>
                <span class="phrase-cat">{html.escape(pcat)}</span>
              </div>
              <div class="engine-columns">{''.join(cols_html)}</div>
            </section>
            """
        )

    doc = f"""<!doctype html>
<html lang="el">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>HermesTalk — Pocket TTS Greek INT8 (sherpa-onnx) A/B Comparison</title>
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
    header, main {{ max-width: 1440px; margin: 0 auto; }}
    header {{ margin-bottom: 20px; }}
    h1 {{ margin: 0 0 6px; font-size: 1.6rem; }}
    .meta {{ color: var(--muted); font-size: 0.88rem; }}
    main {{ display: flex; flex-direction: column; gap: 18px; }}
    .card, .phrase-block {{
      background: var(--surface); border: 1px solid var(--border);
      border-radius: 14px; padding: 18px; overflow-x: auto;
    }}
    table {{ width: 100%; border-collapse: collapse; font-size: 0.9rem; }}
    th, td {{ text-align: left; padding: 9px 11px; border-bottom: 1px solid var(--border); }}
    th {{ background: #eef3f7; font-weight: 600; white-space: nowrap; }}
    .highlight-row {{ background: #f0fafa; }}
    .sub {{ font-size: 0.78rem; color: var(--muted); }}
    details {{ margin-top: 12px; }}
    summary {{ cursor: pointer; font-weight: 600; color: var(--accent); }}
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
      display: grid; grid-template-columns: repeat(auto-fit, minmax(320px, 1fr)); gap: 14px;
    }}
    .engine-col h3 {{ margin: 0 0 10px; font-size: 0.98rem; color: var(--accent); }}
    .primary-col {{ background: #f7fcfc; border-radius: 10px; padding: 10px; border: 1px solid #cce6e6; }}
    .voice-grid {{
      display: grid; grid-template-columns: repeat(auto-fit, minmax(210px, 1fr)); gap: 8px;
    }}
    .voice-card {{
      border: 1px solid var(--border); border-radius: 10px; padding: 9px;
      background: #ffffff; display: flex; flex-direction: column; gap: 6px;
    }}
    .voice-head {{ display: flex; justify-content: space-between; align-items: center; gap: 6px; }}
    .voice-name {{ font-weight: 600; font-size: 0.9rem; }}
    audio {{ width: 100%; height: 34px; }}
    .metrics-row {{ display: flex; flex-wrap: wrap; gap: 4px; }}
    .badge {{
      display: inline-block; padding: 2px 7px; border-radius: 999px;
      font-size: 0.72rem; font-weight: 600;
    }}
    .badge-female {{ background: #fce7f3; color: #9d174d; }}
    .badge-male {{ background: #dbeafe; color: #1e40af; }}
    .badge-neutral {{ background: #edf2f7; color: #334155; }}
    .badge-cold {{ background: #ffedd5; color: #9a3412; }}
    .badge-warm {{ background: #e0f2fe; color: #075985; }}
    .badge-fast {{ background: #dcfce7; color: #166534; }}
    .badge-mid {{ background: #fef9c3; color: #854d0e; }}
    .badge-slow {{ background: #fee2e2; color: #991b1b; }}
  </style>
</head>
<body>
  <header>
    <h1>HermesTalk — Pocket TTS Greek INT8 (sherpa-onnx) A/B Listening Report</h1>
    <div class="meta">
      Generated: {html.escape(str(meta.get('generated_at', '')))} &middot;
      Threads: {html.escape(str(meta.get('num_threads', 4)))} &middot;
      num_steps={html.escape(str(meta.get('num_steps', 1)))} &middot;
      temp={html.escape(str(meta.get('temperature', 0.3)))} &middot;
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
            <th>1st / Voice Prep</th>
            <th>Warm Mean ms</th>
            <th>Warm P95 ms</th>
            <th>Warm Mean RTF</th>
            <th>Peak RSS</th>
          </tr>
        </thead>
        <tbody>{''.join(summary_rows)}</tbody>
      </table>
      <details>
        <summary>Exported Bundle File Breakdown ({len(bundle_files)} files, {int8_results['model_disk_mb']:.2f} MB)</summary>
        <table>
          <thead><tr><th>File</th><th>Size (MB)</th><th>Bytes</th></tr></thead>
          <tbody>{file_rows}</tbody>
        </table>
      </details>
    </section>
    {''.join(phrase_blocks)}
  </main>
</body>
</html>
"""
    html_path.parent.mkdir(parents=True, exist_ok=True)
    html_path.write_text(doc, encoding="utf-8")
    return html_path
