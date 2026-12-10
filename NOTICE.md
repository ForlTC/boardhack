# NOTICE — авторство и лицензии

## BoardHack

BoardHack распространяется под GNU General Public License v3; полный текст
лицензии — файл `LICENSE` в корне репозитория. Лицензии компонентов и
ассетов, которые остаются под собственными условиями, перечислены ниже.

## Компоненты и ассеты

## Шахматные фигуры (режим «SVG»)

Фигуры SVG-режима — набор **«JohnPablok's improved Cburnett»**
(производная от классического набора **Cburnett**):

- Автор: **JohnPablok** — <https://opengameart.org/content/chess-pieces-and-board-squares>
- Оригинальный набор: **Colin M.L. Burnett** — <https://en.wikipedia.org/wiki/User:Cburnett>, Wikimedia Commons
- Лицензия: **Creative Commons Attribution-ShareAlike 3.0** (CC BY-SA 3.0) — текст в `app/src/main/assets/licenses/CC-BY-SA-3.0.txt`
- Точная ссылка на используемую редакцию исходников: lichess PR #22045, `public/piece/john-pablok-cburnett-chess-v2/` (sha `fd3c8633d28b2e5d0587a807f0311d01c35d5e28`)

**Исходники хранятся локально:** 12 файлов `.svg` лежат в
`app/src/main/assets/licenses/chess-pieces/`. В APK они включены
как ассеты; для отрисовки используется сконвертированная в VectorDrawable
версия (`app/src/main/res/drawable/chess_piece_<тип>_<сторона>.xml`) —
сеть во время игры не используется. Конвертер: `/tmp/opencode/svg2vector.py`
(не входит в репозиторий, воспроизводится по описанию шагов ниже).

**Изменения, внесённые в набор (требование CC BY-SA 3.0 — указать изменения):**

1. Чёрные фигуры в оригинале рисуются только светлым контуром без заливки.
   Для читаемости на светлых клетках доски основному контуру чёрных
   фигур задана тёмная заливка `#292724` (цвет «чёрной» фигуры в этом
   приложении), обводка осталась светлой `#E6E6E6`.
2. SVG сконвертированы в формат Android VectorDrawable.

**Сведения об авторе и лицензии показываются в приложении:** раздел
«Настройки → Фигуры».

## Символы Unicode (режим «Unicode»)

- Шахматные символы Unicode U+265A…U+265F (♚♛♜♝♞♟).
- Шрифт: **DejaVu Sans** (subset из 12 глифов, `app/src/main/res/font/chess_symbols.ttf`).
- Лицензия: **Bitstream Vera Fonts Copyright + DejaVu changes in the public domain** — текст в `app/src/main/assets/licenses/DejaVu-LICENSE.txt`.

## Прочее

- Шахматные правила/FEN/PGN — chesslib (Apache-2.0), поиск — Stockfish (GPL-3.0), шашки — py-draughts (GPL-3.0, vendored под `app/src/main/python/draughts`).

## Как воспроизвести ассеты

1. Скачать 12 SVG из репозитория лицензиата (`raw.githubusercontent.com`, ref `fd3c8633d28b2e5d0587a807f0311d01c35d5e28`, папка `public/piece/john-pablok-cburnett-chess-v2/`).
2. `python3 svg2vector.py <папка-svg> app/src/main/res/drawable` — конвертация в VectorDrawable (группа `translate+scale`, пути и CSS-цветы переносятся как есть; чёрным добавляется тёмная заливка `#FF292724`).
3. `pyftsubset DejaVuSans.ttf --unicodes=U+2654..U+265F --output-file=app/src/main/res/font/chess_symbols.ttf` — subset шрифта.