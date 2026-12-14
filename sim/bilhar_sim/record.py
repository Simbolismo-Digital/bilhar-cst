"""Grava uma sequencia: frames JPEG numerados + meta.json + truth.json."""

from __future__ import annotations

import json
import shutil
from pathlib import Path

import pooltool as pt
from PIL import Image

from bilhar_sim.render import RenderConfig, render_frames
from bilhar_sim.scenario import Scenario, simulate
from bilhar_sim.truth import ball_states_at, events, table_info

JPEG_QUALITY = 85


def record(out: Path, sc: Scenario, rc: RenderConfig, progress=print) -> dict:
    """Simula, renderiza e grava em ``out``. Devolve o meta.json como dict.

    Grava numa pasta temporaria ao lado de ``out`` e so troca no fim, para
    uma renderizacao interrompida nao deixar ``out`` (que e versionada) vazia.
    """
    system = simulate(sc)
    tmp = out.with_name(out.name + ".tmp")
    if tmp.exists():
        shutil.rmtree(tmp)
    frames_dir = tmp / "frames"
    frames_dir.mkdir(parents=True)

    times: list[float] = []
    balls_px: list[dict] = []
    stick_px: list = []
    count = 0
    for frame in render_frames(system, sc, rc):
        Image.fromarray(frame.image).save(frames_dir / f"{frame.index:04d}.jpg", quality=JPEG_QUALITY)
        times.append(frame.t)
        balls_px.append(frame.balls_px)
        stick_px.append(frame.stick_px)
        count += 1
        if count % 30 == 0:
            progress(f"  {count} frames (t={frame.t:.2f}s)")

    states = ball_states_at(system, times)
    truth = {
        "events": events(system),
        "table": table_info(system, sc),
        "frames": [
            {
                "index": i,
                "t": times[i],
                "balls": states[i],
                "balls_px": balls_px[i],
                "stick_px": stick_px[i],
            }
            for i in range(count)
        ],
    }
    (tmp / "truth.json").write_text(json.dumps(truth, indent=1))

    meta = {
        "frames": count,
        "fps": rc.fps,
        "width": rc.width,
        "height": rc.height,
        "camera_distance": rc.camera_distance,
        "jpeg_quality": JPEG_QUALITY,
        "t_first": times[0],
        "t_last": times[-1],
        "scenario": sc.to_dict(),
        "pooltool": pt.__version__,
    }
    (tmp / "meta.json").write_text(json.dumps(meta, indent=1))
    if out.exists():
        shutil.rmtree(out)
    tmp.rename(out)
    progress(f"gravado em {out}: {count} frames, {rc.width}x{rc.height} a {rc.fps:g} fps")
    return meta
