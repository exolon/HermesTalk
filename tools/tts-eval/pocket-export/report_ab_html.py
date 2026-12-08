"""Generates tools/tts-eval/output/listen_pocket_int8.html 4-way A/B comparison report."""

from __future__ import annotations

import html
from pathlib import Path
from typing import Any


def _render_voice_cards(utts: list[dict[str, Any]], show_cold_tag: bool = False) -> str:
    cards: list[str] = []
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


def _index_utterances(utts: list[dict[str, Any]], output_dir: Path) -> dict[str, list[dict[str, Any]]]:
    by_phrase: dict[str, list[dict[str, Any]]] = {}
    for u in utts:
        if (output_dir / u["wav_rel_path"]).exists():
            by_phrase.setdefault(u["phrase_id"], []).append(u)
    return by_phrase


def _render_file_breakdown(label: str, res: dict[str, Any] | None) -> str:
    if not res:
        return ""
    files = res.get("file_sizes", [])
    rows = "".join(
        f"<tr><td><code>{html.escape(f['path'])}</code></td><td>{f['mb']:.2f} MB</td><td>{f['bytes']:,} B</td></tr>"
        for f in files
    )
    return f"""
      <details>
        <summary>{html.escape(label)} File Breakdown ({len(files)} files, {res['model_disk_mb']:.2f} MB)</summary>
        <table>
          <thead><tr><th>File</th><th>Size (MB)</th><th>Bytes</th></tr></thead>
          <tbody>{rows}</tbody>
        </table>
      </details>
    """


def generate_pocket_ab_html(
    mixed_results: dict[str, Any] | None,
    int8_results: dict[str, Any] | None,
    baseline_results: dict[str, Any] | None,
    output_dir: Path,
    html_path: Path,
) -> Path:
    """Writes a 4-way A/B HTML page comparing Pocket Mixed vs Full INT8 vs PyTorch FP32 vs Supertonic 3."""
    primary = mixed_results or int8_results
    if primary is None:
        raise ValueError("At least one of mixed_results or int8_results must be provided.")

    meta = primary.get("metadata", {})
    phrases: list[dict[str, Any]] = primary.get("phrases", [])

    # Ordered engine specs for summary table + side-by-side phrase columns
    columns: list[dict[str, Any]] = []
    if mixed_results:
        columns.append(
            {
                "title": "Pocket Mixed (FP32 decoder/flow)",
                "runtime": str(mixed_results.get("runtime", "sherpa-onnx 2.0.3")),
                "disk_mb": mixed_results["model_disk_mb"],
                "cold_ms": mixed_results["cold_start_ms"],
                "first_label": f"{mixed_results['summary'].get('first_utterance_mean_ms', 0.0):.0f} ms (1st)",
                "warm_ms": mixed_results["summary"].get("warm_mean_latency_ms", 0.0),
                "p95_ms": mixed_results["summary"].get("warm_p95_latency_ms", 0.0),
                "rtf": mixed_results["summary"].get("warm_mean_rtf", 0.0),
                "rss_mb": mixed_results["peak_rss_mb"],
                "by_phrase": _index_utterances(mixed_results.get("utterances", []), output_dir),
                "show_cold_tag": True,
                "highlight": True,
            }
        )

    if int8_results:
        columns.append(
            {
                "title": "Pocket Full INT8",
                "runtime": str(int8_results.get("runtime", "sherpa-onnx 2.0.3")),
                "disk_mb": int8_results["model_disk_mb"],
                "cold_ms": int8_results["cold_start_ms"],
                "first_label": f"{int8_results['summary'].get('first_utterance_mean_ms', 0.0):.0f} ms (1st)",
                "warm_ms": int8_results["summary"].get("warm_mean_latency_ms", 0.0),
                "p95_ms": int8_results["summary"].get("warm_p95_latency_ms", 0.0),
                "rtf": int8_results["summary"].get("warm_mean_rtf", 0.0),
                "rss_mb": int8_results["peak_rss_mb"],
                "by_phrase": _index_utterances(int8_results.get("utterances", []), output_dir),
                "show_cold_tag": True,
                "highlight": mixed_results is None,
            }
        )

    if baseline_results:
        # Order Pocket PyTorch FP32 before Supertonic 3 INT8 for direct A/B adjacency
        order = {"pocket": 0, "supertonic": 1}
        engines = sorted(
            baseline_results.get("engines", []),
            key=lambda e: order.get(e.get("engine_id", ""), 99),
        )
        for eng in engines:
            s = eng.get("summary", {})
            title = "Pocket PyTorch FP32" if eng.get("engine_id") == "pocket" else eng["engine_name"]
            columns.append(
                {
                    "title": title,
                    "runtime": eng["runtime"],
                    "disk_mb": eng["model_disk_mb"],
                    "cold_ms": eng["cold_start_ms"],
                    "first_label": f"{eng.get('voice_prep_ms', 0.0):.0f} ms (prep)",
                    "warm_ms": s.get("mean_latency_ms", 0.0),
                    "p95_ms": s.get("p95_latency_ms", 0.0),
                    "rtf": s.get("mean_rtf", 0.0),
                    "rss_mb": eng["peak_rss_mb"],
                    "by_phrase": _index_utterances(eng.get("utterances", []), output_dir),
                    "show_cold_tag": False,
                    "highlight": False,
                }
            )

    summary_rows = []
    for col in columns:
        row_cls = ' class="highlight-row"' if col["highlight"] else ""
        summary_rows.append(
            f"""
            <tr{row_cls}>
              <td><strong>{html.escape(col['title'])}</strong><br>
                  <span class="sub">{html.escape(col['runtime'])}</span></td>
              <td>{col['disk_mb']:.2f} MB</td>
              <td>{col['cold_ms']:.0f} ms</td>
              <td>{html.escape(col['first_label'])}</td>
              <td><strong>{col['warm_ms']:.1f} ms</strong></td>
              <td>{col['p95_ms']:.1f} ms</td>
              <td><strong>{col['rtf']:.3f}</strong></td>
              <td>{col['rss_mb']:.1f} MB</td>
            </tr>
            """
        )

    phrase_blocks = []
    for phrase in phrases:
        pid = phrase["id"]
        ptext = phrase["text"]
        pcat = phrase.get("category", "")
        cols_html = []
        for col in columns:
            utts = col["by_phrase"].get(pid, [])
            if not utts:
                continue
            col_cls = "engine-col primary-col" if col["highlight"] else "engine-col"
            cols_html.append(
                f"""
                <div class="{col_cls}">
                  <h3>{html.escape(col['title'])}</h3>
                  <div class="voice-grid">{_render_voice_cards(utts, show_cold_tag=col['show_cold_tag'])}</div>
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

    breakdowns_html = _render_file_breakdown(
        "Pocket Mixed (FP32 decoder/flow)", mixed_results
    ) + _render_file_breakdown("Pocket Full INT8", int8_results)

    doc = f"""<!doctype html>
<html lang="el">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>HermesTalk — Pocket TTS Greek Mixed vs INT8 vs FP32 vs Supertonic 3</title>
  <style>
    :root {{
      --bg: #f5f7fa; --surface: #ffffff; --border: #dce3ec;
      --text: #14202b; --muted: #58697a; --accent: #1b6b6d;
    }}
    * {{ box-sizing: border-box; }}
    body {{
      margin: 0; padding: 20px; background: var(--bg); color: var(--text);
      font-family: system-ui, -apple-system, "Segoe UI", Roboto, sans-serif;
      line-height: 1.45;
    }}
    header, main {{ max-width: 1720px; margin: 0 auto; }}
    header {{ margin-bottom: 18px; }}
    h1 {{ margin: 0 0 6px; font-size: 1.55rem; }}
    .meta {{ color: var(--muted); font-size: 0.88rem; }}
    main {{ display: flex; flex-direction: column; gap: 18px; }}
    .card, .phrase-block {{
      background: var(--surface); border: 1px solid var(--border);
      border-radius: 14px; padding: 16px; overflow-x: auto;
    }}
    table {{ width: 100%; border-collapse: collapse; font-size: 0.88rem; }}
    th, td {{ text-align: left; padding: 9px 11px; border-bottom: 1px solid var(--border); }}
    th {{ background: #eef3f7; font-weight: 600; white-space: nowrap; }}
    .highlight-row {{ background: #f0fafa; }}
    .sub {{ font-size: 0.76rem; color: var(--muted); }}
    details {{ margin-top: 10px; }}
    summary {{ cursor: pointer; font-weight: 600; color: var(--accent); }}
    .phrase-header {{
      display: flex; align-items: baseline; gap: 10px; flex-wrap: wrap;
      margin-bottom: 14px; padding-bottom: 10px; border-bottom: 1px solid var(--border);
    }}
    .phrase-header h2 {{ margin: 0; font-size: 1.3rem; }}
    .phrase-id {{
      background: #e6f2f2; color: var(--accent); font-weight: 700;
      padding: 2px 8px; border-radius: 6px; font-size: 0.82rem;
    }}
    .phrase-cat {{ color: var(--muted); font-size: 0.82rem; margin-left: auto; }}
    .engine-columns {{
      display: grid; grid-template-columns: repeat(auto-fit, minmax(300px, 1fr)); gap: 12px;
    }}
    .engine-col {{ border: 1px solid #edf2f7; border-radius: 10px; padding: 10px; background: #fafbfd; }}
    .engine-col h3 {{ margin: 0 0 10px; font-size: 0.94rem; color: var(--accent); }}
    .primary-col {{ background: #f2fbfb; border-color: #b7dfdf; }}
    .voice-grid {{
      display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 8px;
    }}
    .voice-card {{
      border: 1px solid var(--border); border-radius: 10px; padding: 8px;
      background: #ffffff; display: flex; flex-direction: column; gap: 6px;
    }}
    .voice-head {{ display: flex; justify-content: space-between; align-items: center; gap: 6px; }}
    .voice-name {{ font-weight: 600; font-size: 0.86rem; }}
    audio {{ width: 100%; height: 32px; }}
    .metrics-row {{ display: flex; flex-wrap: wrap; gap: 4px; }}
    .badge {{
      display: inline-block; padding: 2px 7px; border-radius: 999px;
      font-size: 0.71rem; font-weight: 600;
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
    <h1>HermesTalk — Pocket TTS Greek 4-Way A/B Listening Report</h1>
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
      {breakdowns_html}
    </section>
    {''.join(phrase_blocks)}
  </main>
</body>
</html>
"""
    html_path.parent.mkdir(parents=True, exist_ok=True)
    html_path.write_text(doc, encoding="utf-8")
    return html_path
