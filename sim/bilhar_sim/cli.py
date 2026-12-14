"""Linha de comando: ``bilhar-sim view``, ``bilhar-sim record`` e ``bilhar-sim random``."""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

from bilhar_sim.scenario import Scenario


def _add_scenario_args(p: argparse.ArgumentParser) -> None:
    d = Scenario()
    p.add_argument("--speed", type=float, default=d.speed, help=f"velocidade do taco em m/s (padrao {d.speed})")
    p.add_argument("--distance", type=float, default=d.distance, help=f"distancia A-B em m (padrao {d.distance})")
    p.add_argument("--angle", type=float, default=d.angle_deg, help=f"direcao A->B em graus (padrao {d.angle_deg})")
    p.add_argument("--backspin", type=float, default=d.backspin, help=f"ponto de contato b (padrao {d.backspin})")
    p.add_argument("--x0", type=float, default=d.x0, help=f"posicao x de A em m (padrao {d.x0})")
    p.add_argument("--y0", type=float, default=d.y0, help=f"posicao y de A em m (padrao {d.y0})")


def _scenario(args) -> Scenario:
    return Scenario(speed=args.speed, distance=args.distance, angle_deg=args.angle, backspin=args.backspin,
                    x0=args.x0, y0=args.y0)


def cmd_view(args) -> int:
    import pooltool as pt

    from bilhar_sim.scenario import simulate

    system = simulate(_scenario(args))
    print("eventos:")
    for e in system.events:
        if str(e.event_type) != "none":
            print(f"  t={e.time:6.3f}s  {e.event_type:22s} {e.ids}")
    print("abrindo o visualizador 3D do pooltool (ESC fecha; o taco e mostrado so na tacada)")
    pt.show(system)
    return 0


def cmd_record(args) -> int:
    from bilhar_sim.record import record
    from bilhar_sim.render import RenderConfig

    rc = RenderConfig(width=args.width, height=args.height, fps=args.fps, camera_distance=args.camera)
    record(Path(args.out), _scenario(args), rc)
    return 0


def cmd_random(args) -> int:
    import json

    from bilhar_sim.record import record
    from bilhar_sim.render import RenderConfig
    from bilhar_sim.scenario import random_scenario

    sc = random_scenario(args.seed)
    print("jogada sorteada:", json.dumps({"shot_seed": args.seed, **sc.to_dict()}))
    out = Path(args.out)
    record(out, sc, RenderConfig())
    # a semente do sorteio vai junto da jogada: a mesma semente refaz a mesma gravacao
    meta_path = out / "meta.json"
    meta = json.loads(meta_path.read_text())
    meta["shot_seed"] = args.seed
    meta_path.write_text(json.dumps(meta, indent=2))
    return 0


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(prog="bilhar-sim", description=__doc__)
    sub = parser.add_subparsers(dest="cmd", required=True)

    p_view = sub.add_parser("view", help="simula e abre o visualizador 3D interativo do pooltool")
    _add_scenario_args(p_view)
    p_view.set_defaults(fn=cmd_view)

    p_rec = sub.add_parser("record", help="simula, renderiza offscreen e grava frames + verdade de campo")
    _add_scenario_args(p_rec)
    p_rec.add_argument("--out", required=True, help="pasta de saida (apagada se existir)")
    p_rec.add_argument("--width", type=int, default=960)
    p_rec.add_argument("--height", type=int, default=600)
    p_rec.add_argument("--fps", type=float, default=30.0)
    p_rec.add_argument("--camera", type=float, default=3.7, help="distancia da camera ao centro da mesa, em m")
    p_rec.set_defaults(fn=cmd_record)

    p_rnd = sub.add_parser("random", help="sorteia uma jogada valida (semente) e grava como o record")
    p_rnd.add_argument("--seed", type=int, required=True, help="semente do sorteio: a mesma semente da a mesma jogada")
    p_rnd.add_argument("--out", required=True, help="pasta de saida (apagada se existir)")
    p_rnd.set_defaults(fn=cmd_random)

    args = parser.parse_args(argv)
    return args.fn(args)


if __name__ == "__main__":
    sys.exit(main())
