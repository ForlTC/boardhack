package com.ugolki.assistant.game

import com.ugolki.assistant.engine.Move

/** Ход в нотации пользователя: `b2 → b4`. */
fun Move.toUserNotation(seat: Seat): String =
    "${seat.userSquareName(from)} → ${seat.userSquareName(to)}"
