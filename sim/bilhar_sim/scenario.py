"""A cena do artigo: taco -> bola A (vermelha) -> bola B (branca) -> borda."""

from __future__ import annotations

from dataclasses import asdict, dataclass

import numpy as np
import pooltool as pt
from pooltool.objects.table.collection import TableName, prebuilt_specs

MAX_STROKE_SECONDS = 1.0
"""O pooltool corta a animacao do taco neste tanto antes do impacto (pooltool.objects.cue.render)."""

BALL_A = "red"
BALL_B = "white"
CUE_STICK = "cue_stick"


@dataclass(frozen=True)
class Scenario:
    """Parametros da tacada e da fisica.

    A bola A fica em (x0, y0) na mesa, em metros; a bola B a uma distancia
    ``distance`` de A, na direcao ``angle_deg`` medida a partir do eixo
    longo da mesa. O taco bate em A na direcao de B. Os valores padrao foram
    escolhidos para que A pare ao bater em B (tacada "stun", com leve efeito
    para tras, ``b < 0``) e B bata numa unica tabela e pare logo depois.
    """

    table: str = TableName.CAROM_TOURNAMENT.value
    x0: float = 0.5
    y0: float = 0.7
    distance: float = 0.4
    angle_deg: float = 50.0
    speed: float = 1.2
    """Velocidade do taco no impacto, em m/s (V0 do pooltool)."""
    backspin: float = -0.3
    """Altura do ponto de contato do taco na bola, em raios (b do pooltool)."""
    rolling_friction: float = 0.02
    """u_r do pooltool. O padrao do pooltool (0.01) deixa B rolando por varios segundos."""
    stroke_length: float = 0.30
    """Quanto o taco recua antes da tacada, em metros. Mais que isso e o taco some
    debaixo da tabela, que e mais alta que ele na cena vista de cima."""
    stroke_rest_seconds: float = 0.5
    """Quanto tempo o taco fica parado, recuado, antes de comecar a tacada."""
    seed: int = 0
    """Semente do numpy usada ao criar as bolas: o pooltool sorteia a orientacao
    inicial de cada bola (a posicao das marcas na textura). Com a semente fixa
    os frames saem identicos em qualquer maquina."""

    @property
    def stroke_accel_seconds(self) -> float:
        """Tempo em que o taco acelera do repouso ate a bola. Com aceleracao
        constante, a velocidade no impacto e 2 * stroke_length / esse tempo;
        ele sai de ``speed`` para o taco chegar na bola com a velocidade que a
        fisica aplica nela (0,30 m a 1,2 m/s: 0,5 s)."""
        return 2.0 * self.stroke_length / self.speed

    @property
    def stroke_rest_effective(self) -> float:
        """Repouso que de fato aparece: o pooltool anima no maximo
        MAX_STROKE_SECONDS (1 s) de taco antes do impacto, entao numa tacada
        fraca, de aceleracao longa, o repouso encolhe para caber."""
        return max(0.0, min(self.stroke_rest_seconds, MAX_STROKE_SECONDS - self.stroke_accel_seconds))

    @property
    def stroke_seconds(self) -> float:
        """Tempo de taco visivel antes do impacto: repouso mais aceleracao."""
        return self.stroke_rest_effective + self.stroke_accel_seconds

    def to_dict(self) -> dict:
        d = asdict(self)
        d["stroke_seconds"] = self.stroke_seconds
        d["stroke_rest_effective"] = self.stroke_rest_effective
        return d


def build_system(sc: Scenario) -> pt.System:
    """Monta o sistema do pooltool para o cenario (sem simular)."""
    table = pt.Table.from_table_specs(prebuilt_specs(TableName(sc.table)))
    ballset = pt.objects.BallSet("billiard")
    angle = np.deg2rad(sc.angle_deg)
    np.random.seed(sc.seed)
    ball_a = pt.Ball.create(BALL_A, xy=(sc.x0, sc.y0), ballset=ballset, u_r=sc.rolling_friction)
    ball_b = pt.Ball.create(
        BALL_B,
        xy=(sc.x0 + sc.distance * np.sin(angle), sc.y0 + sc.distance * np.cos(angle)),
        ballset=ballset,
        u_r=sc.rolling_friction,
    )
    system = pt.System(table=table, cue=pt.Cue(cue_ball_id=BALL_A), balls=(ball_a, ball_b))
    phi = pt.aim.at_ball(system, BALL_B, cut=0)
    system.cue.set_state(V0=sc.speed, phi=phi, theta=0, a=0, b=sc.backspin)
    return system


def simulate(sc: Scenario) -> pt.System:
    """Simula a tacada em 2D (bolas sempre no pano) e devolve o sistema com a historia."""
    system = build_system(sc)
    engine = pt.evolution.SimulationEngine(is_3d=False)
    pt.simulate(system, engine=engine, inplace=True)
    return system


# Faixas da jogada aleatoria (F8 e Adicional): onde A esta, onde B esta em
# relacao a A, a forca da tacada e o efeito vertical.
RANDOM_SPEED = (0.7, 1.9)
"""Velocidade do taco no impacto, m/s."""
RANDOM_SPIN = (-0.5, 0.5)
"""Efeito vertical (b, ponto de contato do taco, em raios): para baixo a bola volta depois do
choque, para cima ela segue; perto de -0,3, numa distancia curta, para ("stun"). Adicional."""
RANDOM_DISTANCE = (0.25, 0.70)
"""Distancia A-B, m."""
RANDOM_MARGIN = 0.12
"""Distancia minima das bolas as tabelas, m: longe da borda a percepcao separa bola e tabela."""
STICK_VISIBLE = 0.15
"""Trecho do taco recuado que precisa estar sobre o pano, m: a percepcao so ve o taco no pano."""
RANDOM_MAX_SECONDS = 6.0
"""Duracao maxima da jogada depois do impacto, s."""


def _inside(x: float, y: float, w: float, l: float, margin: float) -> bool:
    return margin <= x <= w - margin and margin <= y <= l - margin


def check(sc: Scenario) -> str | None:
    """Motivo pelo qual a jogada nao serve, ou None se serve: geometria e simulacao."""
    table = pt.Table.from_table_specs(prebuilt_specs(TableName(sc.table)))
    w, l = float(table.w), float(table.l)
    angle = np.deg2rad(sc.angle_deg)
    xb, yb = sc.x0 + sc.distance * np.sin(angle), sc.y0 + sc.distance * np.cos(angle)
    if not _inside(sc.x0, sc.y0, w, l, RANDOM_MARGIN) or not _inside(xb, yb, w, l, RANDOM_MARGIN):
        return "bola perto demais da tabela"
    # o taco fica atras de A, na direcao oposta a B; a ponta recuada e um trecho dele precisam estar no pano
    r = 0.028575
    back = r + sc.stroke_length + STICK_VISIBLE
    xs, ys = sc.x0 - back * np.sin(angle), sc.y0 - back * np.cos(angle)
    if not _inside(xs, ys, w, l, 0.0):
        return "taco recuado fora do pano"
    system = simulate(sc)
    types = [str(e.event_type) for e in system.events]
    if not any("ball_ball" in t for t in types):
        return "A nao bate em B"
    end = max(e.time for e in system.events)
    if end > RANDOM_MAX_SECONDS:
        return f"jogada longa demais ({end:.1f} s)"
    return None


def random_scenario(seed: int) -> Scenario:
    """Sorteia uma jogada que serve (check), deterministica pela semente."""
    rng = np.random.default_rng(seed)
    table = pt.Table.from_table_specs(prebuilt_specs(TableName(Scenario().table)))
    w, l = float(table.w), float(table.l)
    for _ in range(1000):
        sc = Scenario(
            x0=float(rng.uniform(RANDOM_MARGIN, w - RANDOM_MARGIN)),
            y0=float(rng.uniform(RANDOM_MARGIN, l - RANDOM_MARGIN)),
            distance=float(rng.uniform(*RANDOM_DISTANCE)),
            angle_deg=float(rng.uniform(0.0, 360.0)),
            speed=float(rng.uniform(*RANDOM_SPEED)),
            backspin=float(rng.uniform(*RANDOM_SPIN)),
        )
        if check(sc) is None:
            return sc
    raise RuntimeError(f"nenhuma jogada valida em 1000 sorteios (semente {seed})")
