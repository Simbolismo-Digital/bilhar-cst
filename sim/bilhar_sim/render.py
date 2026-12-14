"""Renderizacao offscreen dos frames, com o taco animado antes da tacada.

O FrameStepper do pooltool nao anima o taco (comeca no impacto). Aqui o
taco fica recuado ``stroke_length`` durante ``stroke_rest_effective`` e depois
acelera do repouso ate a bola, chegando nela com ``speed``, a velocidade que
a fisica aplica na bola. Os frames comecam nesse recuo: t < 0 e o taco
parado ou em movimento, t = 0 o impacto. Alem da imagem, cada frame traz a projecao em pixels do centro das
bolas e das duas pontas do taco, lida direto da cena 3D, para a verdade de
campo.
"""

from __future__ import annotations

import math
from dataclasses import dataclass

import numpy as np
from panda3d.core import Point2, Point3

from pooltool.ani.animate import FBF_FBP, FrameStepper, ShowBaseConfig, _resize_offscreen_window
from pooltool.ani.camera import CameraState, cam, camera_states
from pooltool.ani.globals import Global
from pooltool.ani.hud import hud
from pooltool.ani.image import get_graphics_texture, image_array_from_texture
from pooltool.ani.scene import visual
from pooltool.objects.cue.render import StrokeRecording
from pooltool.system.datatypes import System, multisystem

from bilhar_sim.scenario import BALL_A, BALL_B, Scenario


@dataclass(frozen=True)
class RenderConfig:
    width: int = 960
    height: int = 600
    fps: float = 30.0
    camera_distance: float = 3.7
    """Distancia da camera ao centro da mesa, olhando para baixo, em metros.
    A 3,7 m a mesa inteira cabe no frame com as quatro tabelas e uma faixa
    de carpete; as bolas ficam com uns 8 px de raio em 960x600."""


@dataclass
class FrameRecord:
    index: int
    t: float
    image: np.ndarray
    balls_px: dict[str, tuple[float, float] | None]
    stick_px: tuple[tuple[float, float], tuple[float, float]] | None
    """(ponta, cabo) em pixels; None quando o taco esta escondido."""


class _StrokeFrameStepper(FrameStepper):
    def _iterator(self, system: System, size, fps, stroke: StrokeRecording):
        if not Global.render.find("scene").isEmpty():
            self.close_scene()
        multisystem.reset()
        multisystem.append(system)
        # O buffer offscreen ja nasce do tamanho pedido (_get_stepper). Redimensionar
        # so quando muda: com o pipe GLX de uma placa de video o buffer nao e
        # redimensionavel e o setSize do pooltool aborta (no software, passava).
        win = Global.base.win
        if (win.getXSize(), win.getYSize()) != tuple(int(d) for d in size):
            _resize_offscreen_window(size)
        self.create_scene()
        if cam.fixation_object is not None:
            cam.fixation_object.removeNode()
        visual.record_stroke(stroke)
        visual.build_shot_animation(animate_stroke=True)
        # O primeiro LerpPosInterval parte de onde o taco estiver; sem isto o
        # frame 0 mostraria o taco encostado na bola.
        visual.cue.get_node("cue_stick").setX(stroke.positions[0])
        playback = visual.playback
        assert playback is not None
        # Frames alem do fim: seek() satura em duration, entao os ultimos
        # frames mostram todas as bolas ja paradas, e a verdade de campo do
        # ultimo frame (t > duration) ja esta no estado final.
        frames = math.ceil((playback.duration - playback.start) * fps) + 2
        yield frames
        for frame in range(frames):
            playback.seek(playback.start + frame / fps)
            Global.task_mgr.step()
            yield frame


def _overhead_camera(system: System, distance: float) -> CameraState:
    base = camera_states["7_foot_overhead"]
    table = system.table
    ball_radius = next(iter(system.balls.values())).params.R
    return CameraState(
        cam_hpr=base.cam_hpr,
        cam_pos=(distance, 0.0, 0.0),
        fixation_hpr=base.fixation_hpr,
        fixation_pos=(table.w / 2, table.l / 2, ball_radius),
    )


def _project(node, width: int, height: int, local=Point3(0, 0, 0)) -> tuple[float, float] | None:
    """Projeta um ponto da cena em pixels. Pontos fora da imagem tambem sao
    devolvidos (coordenadas fora de [0, largura) x [0, altura)); so um ponto
    atras da camera devolve None."""
    point = Global.base.cam.getRelativePoint(node, local)
    out = Point2()
    inside = Global.base.camLens.project(point, out)
    if not inside and point.y <= 0:
        return None
    return ((out.x + 1) / 2 * width, (1 - out.y) / 2 * height)


_stepper: _StrokeFrameStepper | None = None


def _get_stepper(size: tuple[int, int]) -> _StrokeFrameStepper:
    # O Panda3D admite um unico ShowBase por processo. O buffer offscreen e criado
    # ja do tamanho dos frames, para nao precisar redimensionar (ver _iterator).
    global _stepper
    if _stepper is None:
        config = ShowBaseConfig(window_type="offscreen", window_size=size, fb_prop=FBF_FBP, monitor=False)
        _stepper = _StrokeFrameStepper(config)
        Global.base.setFrameRateMeter(False)
    return _stepper


def render_frames(system: System, sc: Scenario, rc: RenderConfig):
    """Gera os frames do sistema ja simulado. Um gerador de FrameRecord."""
    # Taco parado, recuado L, durante stroke_rest_seconds; depois acelera do
    # repouso ate a bola: x(t) = L (1 - (t'/T')^2), com t' contado do fim do
    # repouso e T' = 2L/V0. Velocidade no impacto 2L/T' = V0 (speed), para
    # qualquer --speed: L = 0,3 m e V0 = 1,2 m/s dao T' = 0,5 s.
    n = max(2, int(sc.stroke_seconds * 30) + 1)
    times = np.linspace(0.0, sc.stroke_seconds, n)
    moving = sc.stroke_accel_seconds
    positions = []
    for tt in times:
        if tt <= sc.stroke_rest_effective:
            positions.append(float(sc.stroke_length))
        else:
            positions.append(float(sc.stroke_length * (1.0 - ((tt - sc.stroke_rest_effective) / moving) ** 2)))
    stroke = StrokeRecording(positions=positions, times=[float(tt) for tt in times])
    stepper = _get_stepper((rc.width, rc.height))
    iterator, frames = stepper.iterator(system, (rc.width, rc.height), rc.fps, stroke)
    texture = get_graphics_texture()
    hud.destroy()
    cam.load_state(_overhead_camera(system, rc.camera_distance))

    stick = visual.cue.get_node("cue_stick")
    stick_length = visual.cue.get_length()
    start = visual.playback.start
    for index in range(frames):
        next(iterator)
        image = image_array_from_texture(texture)
        balls = {
            ball_id: _project(visual.balls[ball_id].get_node("pos"), rc.width, rc.height)
            for ball_id in (BALL_A, BALL_B)
        }
        stick_px = None
        if not stick.isHidden():
            tip = _project(stick, rc.width, rc.height)
            butt = _project(stick, rc.width, rc.height, Point3(stick_length, 0, 0))
            if tip is not None and butt is not None:
                stick_px = (tip, butt)
        yield FrameRecord(index=index, t=start + index / rc.fps, image=image, balls_px=balls, stick_px=stick_px)
