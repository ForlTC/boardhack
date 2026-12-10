"""Мост между Kotlin-приложением и py-draughts для шашек.

Все вызовы stateless: позиция передаётся FEN-строкой в формате PDN
("W:W31,32:B1,2", дамки с префиксом K), ходы — UCI-строками нумерованных
тёмных полей ("31-27" — шаг, "4x27x38x15" — цепочка взятий с полным маршрутом).
Правила и поиск взяты из py-draughts (вендоренный пакет draughts):
SimpleEngine — встроенный alpha-beta движок библиотеки.
"""

from draughts.boards.american import Board as AmericanBoard
from draughts.boards.antidraughts import Board as AntidraughtsBoard
from draughts.boards.brazilian import Board as BrazilianBoard
from draughts.boards.breakthrough import Board as BreakthroughBoard
from draughts.boards.frisian import Board as FrisianBoard
from draughts.boards.frysk import Board as FryskBoard
from draughts.boards.russian import Board as RussianBoard
from draughts.boards.standard import Board as StandardBoard
from draughts.engines.simple import SimpleEngine
from draughts.engines.turbo import TurboEngine

_VARIANTS = {
    "russian": RussianBoard,
    "brazilian": BrazilianBoard,
    "english": AmericanBoard,
    "standard": StandardBoard,
    "frisian": FrisianBoard,
    "antidraughts": AntidraughtsBoard,
    "breakthrough": BreakthroughBoard,
    "frysk": FryskBoard,
}

_FEN_PREFIX = '[FEN "'
_FEN_SUFFIX = '"]'


def _board(fen, variant):
    if variant not in _VARIANTS:
        raise ValueError("unknown variant: %s" % variant)
    cls = _VARIANTS[variant]
    return cls.from_fen(fen) if fen else cls()


def _bare_fen(board):
    """Берём внутренний FEN без обёртки '[FEN "..."]'."""
    fen = board.fen
    if fen.startswith(_FEN_PREFIX):
        fen = fen[len(_FEN_PREFIX):-len(_FEN_SUFFIX)]
    return fen


def square_names(variant="russian"):
    """Алгебраические имена тёмных полей варианта.

    Возвращает список длиной в число тёмных полей: индекс i соответствует
    UCI-номеру i+1. Для 10×10-вариантов, у которых SQUARE_NAMES не задан,
    генерирует 50 имён в стандартном порядке PDN (b10..j10, a9..i9, ..., a1..i1).
    """
    if variant not in _VARIANTS:
        raise ValueError("unknown variant: %s" % variant)
    cls = _VARIANTS[variant]
    names = list(getattr(cls, "SQUARE_NAMES", []) or [])
    if names:
        return names
    result = []
    for rank in range(10, 0, -1):
        cols = (1, 3, 5, 7, 9) if rank % 2 == 0 else (0, 2, 4, 6, 8)
        for col in cols:
            result.append(chr(ord("a") + col) + str(rank))
    return result


def initial_fen(variant="russian"):
    """FEN начальной позиции варианта."""
    return _bare_fen(_board(None, variant))


def legal_moves(fen, variant="russian"):
    """Список легальных ходов в UCI-нотации."""
    return [str(move) for move in _board(fen, variant).legal_moves]


def make_move(fen, variant, uci):
    """Применить ход, вернуть новый FEN. Бросает ValueError на нелегальный ход."""
    board = _board(fen, variant)
    legal = [str(move) for move in board.legal_moves]
    if uci not in legal:
        raise ValueError("illegal move %s; legal: %s" % (uci, legal))
    board.push_uci(uci)
    return _bare_fen(board)


def status(fen, variant="russian"):
    """Статус позиции списком: [game_over, result, side_to_move, moves_count].

    Список вместо словаря — Kotlin-мост читает его по индексу через asList.
    """
    board = _board(fen, variant)
    return [
        bool(board.game_over),
        str(board.result),
        "W" if board.turn.name == "WHITE" else "B",
        len(board.legal_moves),
    ]


def best_move(fen, variant="russian", depth=6, time_limit=None, level=3):
    """Лучший ход движка в формате 'uci|depth', "" если игра окончена."""
    board = _board(fen, variant)
    if board.game_over:
        return ""
    lvl = max(1, min(5, int(level)))
    if variant == "standard" and lvl == 5:
        try:
            engine = TurboEngine(depth_limit=20, time_limit=time_limit)
            move = engine.get_best_move(board)
            return ("%s|%d" % (move, getattr(engine, "depth_limit", 20) or 0)) if move is not None else ""
        except Exception:
            pass

    if lvl == 1:
        engine = SimpleEngine(depth_limit=1, time_limit=None, qs_max_depth=0, noise=2.0)
    elif lvl == 2:
        engine = SimpleEngine(depth_limit=2, time_limit=None, qs_max_depth=2, noise=0.6)
    elif lvl == 3:
        engine = SimpleEngine(depth_limit=20, time_limit=time_limit, qs_max_depth=6, noise=0.22)
    elif lvl == 4:
        engine = SimpleEngine(depth_limit=20, time_limit=time_limit, qs_max_depth=8, noise=0.05)
    else:
        engine = SimpleEngine(depth_limit=20, time_limit=time_limit, qs_max_depth=8, noise=0.0)

    move = engine.get_best_move(board)
    if move is None:
        return ""
    return "%s|%d" % (move, engine.completed_depth)
