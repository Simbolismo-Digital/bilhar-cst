"""Verdade de campo: estado real das bolas e eventos da simulacao.

So para os testes. O codigo de percepcao e de interpretacao nunca le isto.
"""

from __future__ import annotations

import numpy as np
import pooltool as pt
from pooltool.objects.table.collection import TableName, prebuilt_specs
from pooltool.system.datatypes import System

from bilhar_sim.scenario import BALL_A, BALL_B, Scenario

STATE_NAMES = {
    pt.constants.stationary: "stationary",
    pt.constants.spinning: "spinning",
    pt.constants.sliding: "sliding",
    pt.constants.rolling: "rolling",
    pt.constants.pocketed: "pocketed",
    pt.constants.airborne: "airborne",
}


def events(system: System) -> list[dict]:
    """Eventos do pooltool, sem os marcadores 'none' de inicio e fim."""
    out = []
    for event in system.events:
        kind = str(event.event_type)
        if kind == "none":
            continue
        out.append({"t": float(event.time), "type": kind, "ids": list(event.ids)})
    return out


def ball_states_at(system: System, times: list[float]) -> list[dict]:
    """Posicao, velocidade e estado de cada bola nos instantes pedidos.

    Instantes antes do impacto (t < 0) repetem o estado inicial. A historia
    continua do pooltool e amostrada a 1 ms e interpolada no instante mais
    proximo.
    """
    pt.continuize(system, dt=0.001, inplace=True)
    series = {}
    for ball_id in (BALL_A, BALL_B):
        rvw, states, t = system.balls[ball_id].history_cts.vectorize()
        series[ball_id] = (rvw, states, np.asarray(t))
    out = []
    for time in times:
        entry = {}
        for ball_id, (rvw, states, t) in series.items():
            i = int(np.clip(np.searchsorted(t, max(time, 0.0)), 0, len(t) - 1))
            pos = rvw[i, 0]
            vel = rvw[i, 1]
            entry[ball_id] = {
                "x": float(pos[0]),
                "y": float(pos[1]),
                "vx": float(vel[0]),
                "vy": float(vel[1]),
                "speed": float(np.hypot(vel[0], vel[1])),
                "state": STATE_NAMES.get(int(states[i]), str(int(states[i]))),
            }
        out.append(entry)
    return out


def table_info(system: System, sc: Scenario) -> dict:
    """Dimensoes da area de jogo (entre as tabelas), largura da tabela e raio da bola, em metros."""
    table = system.table
    specs = prebuilt_specs(TableName(sc.table))
    ball_radius = next(iter(system.balls.values())).params.R
    return {
        "w": float(table.w),
        "l": float(table.l),
        "cushion_width": float(specs.cushion_width),
        "ball_radius": float(ball_radius),
    }
